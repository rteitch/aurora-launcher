package app.aurora.launcher

import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.UserManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.designsystem.AuroraLauncherTheme
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.platform.AppWidgetHostManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class PinRequestActivity : ComponentActivity() {

    internal data class ActivePinKey(
        val requestType: Int,
        val packageName: String,
        val itemId: String,
    )

    private data class WidgetPinPrep(
        val candidate: WidgetProviderCandidate,
        val allocatedId: Int,
        val placedId: ItemId?,
    )

    companion object {
        private val activePins = ConcurrentHashMap.newKeySet<ActivePinKey>()
    }

    @Inject
    lateinit var workspaceRepository: WorkspaceRepository

    @Inject
    lateinit var settingsRepository: LauncherSettingsRepository

    @Inject
    lateinit var appWidgetHostManager: AppWidgetHostManager

    private var acquiredPinKey: ActivePinKey? = null
    private var pendingConfigWidgetId: Int? = null
    private val submitGuard = AtomicBoolean(false)

    private val widgetConfigLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val widgetId = pendingConfigWidgetId
        pendingConfigWidgetId = null
        if (result.resultCode == RESULT_OK && widgetId != null && widgetId > 0) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    workspaceRepository.markWidgetConfigured(AppWidgetId(widgetId))
                }
                finish()
            }
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Block tapjacking overlays on external pin confirmation prompts (section 11.3).
        window.decorView.filterTouchesWhenObscured = true

        val launcherApps = getSystemService(LauncherApps::class.java)
        val userManager = getSystemService(UserManager::class.java)
        val pinRequest = safeSystemCall { launcherApps?.getPinItemRequest(intent) }.getOrNull()

        if (pinRequest == null || !pinRequest.isValid) {
            Toast.makeText(this, getString(R.string.pin_request_invalid), Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val shortcutInfo = pinRequest.shortcutInfo
        val widgetInfo = if (pinRequest.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET) {
            safeSystemCall { pinRequest.getAppWidgetProviderInfo(this) }.getOrNull()
        } else {
            null
        }
        val pinKey = ActivePinKey(
            requestType = pinRequest.requestType,
            packageName = shortcutInfo?.`package`
                ?: safeSystemCall { widgetInfo?.provider?.packageName }.getOrNull()
                ?: "",
            itemId = shortcutInfo?.id
                ?: safeSystemCall { widgetInfo?.provider?.className }.getOrNull()
                ?: "",
        )
        if (!activePins.add(pinKey)) {
            finish()
            return
        }
        acquiredPinKey = pinKey

        val itemLabel = shortcutInfo?.shortLabel?.toString()
            ?: shortcutInfo?.longLabel?.toString()
            ?: safeSystemCall { widgetInfo?.loadLabel(packageManager) }.getOrNull()
            ?: getString(R.string.aurora_app_name)

        setContent {
            val currentSettings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = LauncherSettings(),
            )
            var isSubmitting by remember { mutableStateOf(false) }

            AuroraLauncherTheme(themeMode = currentSettings.themeMode) {
                AlertDialog(
                    onDismissRequest = {
                        if (!isSubmitting) finish()
                    },
                    title = {
                        val dialogView = LocalView.current
                        DisposableEffect(dialogView) {
                            val previous = dialogView.filterTouchesWhenObscured
                            dialogView.filterTouchesWhenObscured = true
                            onDispose { dialogView.filterTouchesWhenObscured = previous }
                        }
                        Text(stringResource(R.string.pin_request_title))
                    },
                    text = { Text(stringResource(R.string.pin_request_body, itemLabel)) },
                    confirmButton = {
                        TextButton(
                            enabled = !isSubmitting,
                            onClick = {
                                if (!submitGuard.compareAndSet(false, true)) return@TextButton
                                isSubmitting = true
                                lifecycleScope.launch {
                                    var launchConfigPending = false
                                    try {
                                        val settings = settingsRepository.currentSettingsOrNull()
                                            ?: settingsRepository.settings.first()
                                        if (settings.desktopLocked) {
                                            Toast.makeText(
                                                this@PinRequestActivity,
                                                getString(R.string.home_grid_locked_notice),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            return@launch
                                        }
                                        val config = resources.configuration
                                        val isTablet = ViewportClassifier.isTabletViewport(
                                            smallestScreenWidthDp = config.smallestScreenWidthDp,
                                            screenWidthDp = config.screenWidthDp,
                                            screenHeightDp = config.screenHeightDp,
                                        )
                                        val gridSpec = settings.effectiveGridSpec(isTabletViewport = isTablet)
                                        val reserveTopRow = settings.showSmartHeaderOnPage1

                                        when {
                                            shortcutInfo != null -> {
                                                val serial = withContext(Dispatchers.IO) {
                                                    safeSystemCall {
                                                        userManager?.getSerialNumberForUser(shortcutInfo.userHandle)
                                                    }.getOrNull() ?: 0L
                                                }
                                                val pinned = withContext(Dispatchers.IO) {
                                                    workspaceRepository.pinShortcut(
                                                        shortcutId = shortcutInfo.id,
                                                        packageName = shortcutInfo.`package`,
                                                        userSerial = serial,
                                                        label = itemLabel,
                                                        gridSpec = gridSpec,
                                                        reservePage0TopRow = reserveTopRow,
                                                    )
                                                }
                                                if (!pinned) {
                                                    Toast.makeText(
                                                        this@PinRequestActivity,
                                                        getString(R.string.home_grid_full_notice),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    return@launch
                                                }
                                                val accepted = withContext(Dispatchers.IO) {
                                                    safeSystemCall { pinRequest.accept() }.getOrNull() ?: false
                                                }
                                                if (!accepted) {
                                                    withContext(Dispatchers.IO) {
                                                        val snap = workspaceRepository.observeWorkspace(
                                                            MutableStateFlow(gridSpec),
                                                        ).first()
                                                        val inserted = (snap.pages.flatMap { it.items } + snap.dockItems)
                                                            .filterIsInstance<WorkspaceItem.PinnedShortcut>()
                                                            .firstOrNull {
                                                                it.shortcutId == shortcutInfo.id &&
                                                                    it.packageName == shortcutInfo.`package` &&
                                                                    it.userSerial == serial
                                                            }
                                                        if (inserted != null) {
                                                            workspaceRepository.removeItemFromHome(inserted.id, gridSpec)
                                                        }
                                                    }
                                                    Toast.makeText(
                                                        this@PinRequestActivity,
                                                        getString(R.string.pin_request_invalid),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                            widgetInfo != null -> {
                                                val prepResult = withContext(Dispatchers.IO) {
                                                    val candidate = appWidgetHostManager.toWidgetCandidate(
                                                        widgetInfo,
                                                        gridSpec,
                                                    ) ?: return@withContext null
                                                    val allocatedId = appWidgetHostManager.allocateWidgetId()
                                                    if (allocatedId <= 0) return@withContext null
                                                    val placedId = workspaceRepository.placeWidget(
                                                        candidate = candidate,
                                                        appWidgetId = AppWidgetId(allocatedId),
                                                        preferredPageId = null,
                                                        gridSpec = gridSpec,
                                                        needsConfig = candidate.hasConfigurationActivity,
                                                        reservePage0TopRow = reserveTopRow,
                                                    )
                                                    if (placedId == null) {
                                                        appWidgetHostManager.deleteWidgetId(allocatedId)
                                                        return@withContext WidgetPinPrep(candidate, -1, null)
                                                    }
                                                    WidgetPinPrep(candidate, allocatedId, placedId)
                                                }
                                                if (prepResult == null) {
                                                    Toast.makeText(
                                                        this@PinRequestActivity,
                                                        getString(R.string.pin_request_invalid),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    return@launch
                                                }
                                                val (candidate, allocatedId, placedId) = prepResult
                                                if (allocatedId <= 0 || placedId == null) {
                                                    Toast.makeText(
                                                        this@PinRequestActivity,
                                                        getString(R.string.home_grid_full_notice),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    return@launch
                                                }
                                                val extras = Bundle().apply {
                                                    putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, allocatedId)
                                                }
                                                val accepted = withContext(Dispatchers.IO) {
                                                    safeSystemCall { pinRequest.accept(extras) }.getOrNull() ?: false
                                                }
                                                if (!accepted) {
                                                    withContext(Dispatchers.IO) {
                                                        workspaceRepository.removeItemFromHome(placedId, gridSpec)
                                                        appWidgetHostManager.deleteWidgetId(allocatedId)
                                                    }
                                                    Toast.makeText(
                                                        this@PinRequestActivity,
                                                        getString(R.string.pin_request_invalid),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    return@launch
                                                }
                                                if (candidate.hasConfigurationActivity) {
                                                    val configIntent = withContext(Dispatchers.IO) {
                                                        appWidgetHostManager.createConfigurationIntent(allocatedId)
                                                    }
                                                    if (configIntent != null) {
                                                        pendingConfigWidgetId = allocatedId
                                                        val launched = runCatching {
                                                            widgetConfigLauncher.launch(configIntent)
                                                            true
                                                        }.getOrDefault(false)
                                                        if (launched) {
                                                            launchConfigPending = true
                                                        } else {
                                                            pendingConfigWidgetId = null
                                                        }
                                                    } else {
                                                        withContext(Dispatchers.IO) {
                                                            workspaceRepository.markWidgetConfigured(
                                                                AppWidgetId(allocatedId),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } finally {
                                        if (!launchConfigPending) {
                                            finish()
                                        }
                                    }
                                }
                            },
                        ) {
                            Text(stringResource(R.string.pin_request_accept))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !isSubmitting,
                            onClick = { finish() },
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        acquiredPinKey?.let { activePins.remove(it) }
        acquiredPinKey = null
        super.onDestroy()
    }
}
