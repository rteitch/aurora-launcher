package app.aurora.launcher

import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.UserManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.designsystem.AuroraLauncherTheme
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspaceSnapshot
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

internal const val KEY_PENDING_CONFIG_WIDGET_ID = "pending_config_widget_id"
internal const val KEY_PENDING_CONFIG_ITEM_ID = "pending_config_item_id"

internal data class PinConfigRestoreResult(
    val shouldFinishInvalid: Boolean,
    val restoredPendingConfigWidgetId: Int?,
)

internal sealed interface PinWidgetOutcome {
    data object Invalid : PinWidgetOutcome
    data object NoSpace : PinWidgetOutcome
    data class Placed(
        val allocatedId: Int,
        val placedId: ItemId,
        val needsConfiguration: Boolean,
    ) : PinWidgetOutcome
}

internal object PinWidgetCoordinator {
    private const val MAX_PIN_LABEL_LEN = 64
    private const val MAX_SHORTCUT_ID_LEN = 128

    fun sanitizePinText(raw: String?, maxLength: Int = MAX_PIN_LABEL_LEN): String =
        raw.orEmpty()
            .filterNot { it.isISOControl() }
            .trim()
            .take(maxLength)

    fun isValidShortcutId(raw: String?): Boolean {
        if (raw.isNullOrBlank() || raw.length > MAX_SHORTCUT_ID_LEN) return false
        return raw.none { it.isISOControl() }
    }

    fun hasSpaceForWidget(
        snapshot: WorkspaceSnapshot,
        spanX: Int,
        spanY: Int,
        reservePage0TopRow: Boolean,
    ): Boolean {
        val gridSpec = snapshot.gridSpec
        val sx = spanX.coerceIn(1, gridSpec.columns)
        val sy = spanY.coerceIn(1, gridSpec.rows)
        val orderedPages = snapshot.pages.sortedBy { it.position }
        for (page in orderedPages) {
            val minRow = if (page.position == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
            if (GridOccupancyEngine.findFirstFreeSpan(
                    items = page.items,
                    columns = gridSpec.columns,
                    rows = gridSpec.rows,
                    spanX = sx,
                    spanY = sy,
                    minRow = minRow,
                ) != null
            ) {
                return true
            }
        }
        return snapshot.pages.size < GridOccupancyEngine.MAX_PAGES
    }

    fun resolveStartupRestore(
        savedPendingConfigWidgetId: Int?,
        hasValidPinRequest: Boolean,
    ): PinConfigRestoreResult {
        val validSavedId = savedPendingConfigWidgetId?.takeIf { it > 0 }
        if (validSavedId != null) {
            return PinConfigRestoreResult(
                shouldFinishInvalid = false,
                restoredPendingConfigWidgetId = validSavedId,
            )
        }
        return PinConfigRestoreResult(
            shouldFinishInvalid = !hasValidPinRequest,
            restoredPendingConfigWidgetId = null,
        )
    }

    suspend fun executeWidgetPin(
        canPlaceWidget: suspend () -> Boolean = { true },
        allocateWidgetId: suspend () -> Int,
        acceptPinRequest: suspend (allocatedId: Int) -> Boolean,
        placeWidget: suspend (allocatedId: Int) -> ItemId?,
        deleteWidgetId: suspend (allocatedId: Int) -> Unit,
        hasConfigurationActivity: Boolean,
    ): PinWidgetOutcome {
        if (!canPlaceWidget()) return PinWidgetOutcome.NoSpace
        val allocatedId = allocateWidgetId()
        if (allocatedId <= 0) return PinWidgetOutcome.Invalid
        // Bind widget ID via system pinRequest.accept(extras) BEFORE inserting ACTIVE widget into workspace.
        val accepted = acceptPinRequest(allocatedId)
        if (!accepted) {
            deleteWidgetId(allocatedId)
            return PinWidgetOutcome.Invalid
        }
        val placedId = placeWidget(allocatedId)
        if (placedId == null) {
            deleteWidgetId(allocatedId)
            return PinWidgetOutcome.NoSpace
        }
        return PinWidgetOutcome.Placed(
            allocatedId = allocatedId,
            placedId = placedId,
            needsConfiguration = hasConfigurationActivity,
        )
    }
}

@AndroidEntryPoint
class PinRequestActivity : ComponentActivity() {

    internal data class ActivePinKey(
        val requestType: Int,
        val packageName: String,
        val itemId: String,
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
    private var pendingConfigPlacedItemId: ItemId? = null
    private val submitGuard = AtomicBoolean(false)

    private val widgetConfigLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val widgetId = pendingConfigWidgetId
        val placedId = pendingConfigPlacedItemId
        pendingConfigWidgetId = null
        pendingConfigPlacedItemId = null
        if (result.resultCode == RESULT_OK && widgetId != null && widgetId > 0) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    workspaceRepository.markWidgetConfigured(AppWidgetId(widgetId))
                }
                finish()
            }
        } else if (widgetId != null && widgetId > 0) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    if (placedId != null) {
                        val settings = settingsRepository.currentSettingsOrNull()
                            ?: settingsRepository.settings.first()
                        val config = resources.configuration
                        val isTablet = ViewportClassifier.isTabletViewport(
                            smallestScreenWidthDp = config.smallestScreenWidthDp,
                            screenWidthDp = config.screenWidthDp,
                            screenHeightDp = config.screenHeightDp,
                        )
                        val gridSpec = settings.effectiveGridSpec(isTabletViewport = isTablet)
                        workspaceRepository.removeItemFromHome(placedId, gridSpec)
                    }
                    appWidgetHostManager.deleteWidgetId(widgetId)
                }
                finish()
            }
        } else {
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingConfigWidgetId?.takeIf { it > 0 }?.let { widgetId ->
            outState.putInt(KEY_PENDING_CONFIG_WIDGET_ID, widgetId)
        }
        pendingConfigPlacedItemId?.let { itemId ->
            outState.putLong(KEY_PENDING_CONFIG_ITEM_ID, itemId.value)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Block tapjacking overlays on external pin confirmation prompts.
        window.decorView.filterTouchesWhenObscured = true

        val launcherApps = getSystemService(LauncherApps::class.java)
        val userManager = getSystemService(UserManager::class.java)
        val pinRequest = safeSystemCall { launcherApps?.getPinItemRequest(intent) }.getOrNull()
        val savedPendingConfigId = savedInstanceState?.getInt(KEY_PENDING_CONFIG_WIDGET_ID, 0)?.takeIf { it > 0 }
        val restoreResult = PinWidgetCoordinator.resolveStartupRestore(
            savedPendingConfigWidgetId = savedPendingConfigId,
            hasValidPinRequest = pinRequest != null && pinRequest.isValid,
        )
        pendingConfigWidgetId = restoreResult.restoredPendingConfigWidgetId
        if (restoreResult.restoredPendingConfigWidgetId != null) {
            val savedItemId = savedInstanceState?.getLong(KEY_PENDING_CONFIG_ITEM_ID, -1L) ?: -1L
            pendingConfigPlacedItemId = savedItemId.takeIf { it > 0L }?.let(::ItemId)
        }

        if (restoreResult.shouldFinishInvalid) {
            Toast.makeText(this, getString(R.string.pin_request_invalid), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (pinRequest == null || !pinRequest.isValid) {
            return
        }

        val shortcutInfo = pinRequest.shortcutInfo
        val widgetInfo = if (pinRequest.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET) {
            safeSystemCall { pinRequest.getAppWidgetProviderInfo(this) }.getOrNull()
        } else {
            null
        }
        if (shortcutInfo == null && widgetInfo == null) {
            Toast.makeText(this, getString(R.string.pin_request_invalid), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (shortcutInfo != null && !PinWidgetCoordinator.isValidShortcutId(shortcutInfo.id)) {
            Toast.makeText(this, getString(R.string.pin_request_invalid), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val pinPackageName = PinWidgetCoordinator.sanitizePinText(
            shortcutInfo?.`package`
                ?: safeSystemCall { widgetInfo?.provider?.packageName }.getOrNull(),
            maxLength = 256,
        )
        val pinItemId = if (shortcutInfo != null) {
            shortcutInfo.id
        } else {
            PinWidgetCoordinator.sanitizePinText(
                safeSystemCall { widgetInfo?.provider?.className }.getOrNull(),
                maxLength = 256,
            )
        }
        if (pinPackageName.isEmpty() || pinItemId.isEmpty()) {
            Toast.makeText(this, getString(R.string.pin_request_invalid), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val pinKey = ActivePinKey(
            requestType = pinRequest.requestType,
            packageName = pinPackageName,
            itemId = pinItemId,
        )
        if (!activePins.add(pinKey)) {
            finish()
            return
        }
        acquiredPinKey = pinKey

        val rawLabel = shortcutInfo?.shortLabel?.toString()
            ?: shortcutInfo?.longLabel?.toString()
            ?: safeSystemCall { widgetInfo?.loadLabel(packageManager) }.getOrNull()
        val itemLabel = PinWidgetCoordinator.sanitizePinText(rawLabel)
            .ifEmpty { getString(R.string.aurora_app_name) }

        setContent {
            val currentSettings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = LauncherSettings(),
            )
            var isSubmitting by remember { mutableStateOf(false) }

            AuroraLauncherTheme(themeMode = currentSettings.themeMode) {
                val buttonShape = RoundedCornerShape(AuroraRadii.input)
                AlertDialog(
                    onDismissRequest = {
                        if (!isSubmitting) finish()
                    },
                    properties = DialogProperties(usePlatformDefaultWidth = false),
                    modifier = Modifier
                        .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth(),
                    title = {
                        val dialogView = LocalView.current
                        DisposableEffect(dialogView) {
                            val previous = dialogView.filterTouchesWhenObscured
                            dialogView.filterTouchesWhenObscured = true
                            onDispose { dialogView.filterTouchesWhenObscured = previous }
                        }
                        Text(stringResource(R.string.pin_request_title))
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(stringResource(R.string.pin_request_body, itemLabel))
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !isSubmitting,
                            shape = buttonShape,
                            modifier = Modifier
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(buttonShape),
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
                                                    val alreadyPinned = withContext(Dispatchers.IO) {
                                                        val snap = workspaceRepository.observeWorkspace(
                                                            MutableStateFlow(gridSpec),
                                                        ).first()
                                                        (snap.pages.flatMap { it.items } + snap.dockItems)
                                                            .filterIsInstance<WorkspaceItem.PinnedShortcut>()
                                                            .any {
                                                                it.shortcutId == shortcutInfo.id &&
                                                                    it.packageName == shortcutInfo.`package` &&
                                                                    it.userSerial == serial
                                                            }
                                                    }
                                                    if (alreadyPinned) {
                                                        withContext(Dispatchers.IO) {
                                                            safeSystemCall { pinRequest.accept() }
                                                        }
                                                    } else {
                                                        Toast.makeText(
                                                            this@PinRequestActivity,
                                                            getString(R.string.home_grid_full_notice),
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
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
                                                val rawCandidate = withContext(Dispatchers.IO) {
                                                    appWidgetHostManager.toWidgetCandidate(widgetInfo, gridSpec)
                                                }
                                                val candidate = rawCandidate?.copy(
                                                    appLabel = PinWidgetCoordinator.sanitizePinText(rawCandidate.appLabel)
                                                        .ifEmpty { getString(R.string.aurora_app_name) },
                                                    widgetLabel = PinWidgetCoordinator.sanitizePinText(rawCandidate.widgetLabel)
                                                        .ifEmpty { itemLabel },
                                                )
                                                if (candidate == null) {
                                                    Toast.makeText(
                                                        this@PinRequestActivity,
                                                        getString(R.string.pin_request_invalid),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    return@launch
                                                }
                                                val outcome = PinWidgetCoordinator.executeWidgetPin(
                                                    canPlaceWidget = {
                                                        withContext(Dispatchers.IO) {
                                                            val snap = workspaceRepository.observeWorkspace(
                                                                MutableStateFlow(gridSpec),
                                                            ).first()
                                                            PinWidgetCoordinator.hasSpaceForWidget(
                                                                snapshot = snap,
                                                                spanX = candidate.defaultSpanX,
                                                                spanY = candidate.defaultSpanY,
                                                                reservePage0TopRow = reserveTopRow,
                                                            )
                                                        }
                                                    },
                                                    allocateWidgetId = {
                                                        withContext(Dispatchers.IO) {
                                                            appWidgetHostManager.allocateWidgetId()
                                                        }
                                                    },
                                                    acceptPinRequest = { allocatedId ->
                                                        val extras = Bundle().apply {
                                                            putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, allocatedId)
                                                        }
                                                        withContext(Dispatchers.IO) {
                                                            safeSystemCall { pinRequest.accept(extras) }.getOrNull() ?: false
                                                        }
                                                    },
                                                    placeWidget = { allocatedId ->
                                                        withContext(Dispatchers.IO) {
                                                            workspaceRepository.placeWidget(
                                                                candidate = candidate,
                                                                appWidgetId = AppWidgetId(allocatedId),
                                                                preferredPageId = null,
                                                                gridSpec = gridSpec,
                                                                needsConfig = candidate.hasConfigurationActivity,
                                                                reservePage0TopRow = reserveTopRow,
                                                            )
                                                        }
                                                    },
                                                    deleteWidgetId = { allocatedId ->
                                                        withContext(Dispatchers.IO) {
                                                            appWidgetHostManager.deleteWidgetId(allocatedId)
                                                        }
                                                    },
                                                    hasConfigurationActivity = candidate.hasConfigurationActivity,
                                                )
                                                when (outcome) {
                                                    PinWidgetOutcome.Invalid -> {
                                                        Toast.makeText(
                                                            this@PinRequestActivity,
                                                            getString(R.string.pin_request_invalid),
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                        return@launch
                                                    }
                                                    PinWidgetOutcome.NoSpace -> {
                                                        Toast.makeText(
                                                            this@PinRequestActivity,
                                                            getString(R.string.home_grid_full_notice),
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                        return@launch
                                                    }
                                                    is PinWidgetOutcome.Placed -> {
                                                        if (outcome.needsConfiguration) {
                                                            val configIntent = withContext(Dispatchers.IO) {
                                                                appWidgetHostManager.createConfigurationIntent(
                                                                    outcome.allocatedId,
                                                                )
                                                            }
                                                            if (configIntent != null) {
                                                                pendingConfigWidgetId = outcome.allocatedId
                                                                pendingConfigPlacedItemId = outcome.placedId
                                                                val launched = runCatching {
                                                                    widgetConfigLauncher.launch(configIntent)
                                                                    true
                                                                }.getOrDefault(false)
                                                                if (launched) {
                                                                    launchConfigPending = true
                                                                } else {
                                                                    pendingConfigWidgetId = null
                                                                    pendingConfigPlacedItemId = null
                                                                    withContext(Dispatchers.IO) {
                                                                        workspaceRepository.removeItemFromHome(
                                                                            outcome.placedId,
                                                                            gridSpec,
                                                                        )
                                                                        appWidgetHostManager.deleteWidgetId(
                                                                            outcome.allocatedId,
                                                                        )
                                                                    }
                                                                }
                                                            } else {
                                                                withContext(Dispatchers.IO) {
                                                                    workspaceRepository.markWidgetConfigured(
                                                                        AppWidgetId(outcome.allocatedId),
                                                                    )
                                                                }
                                                            }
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
                            shape = buttonShape,
                            modifier = Modifier
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(buttonShape),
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
