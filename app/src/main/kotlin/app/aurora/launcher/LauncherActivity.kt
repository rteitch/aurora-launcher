package app.aurora.launcher

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import androidx.core.graphics.drawable.toDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.abs
import kotlin.math.roundToInt
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.AuroraLauncherTheme
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.ProceduralWallpaperCanvas
import app.aurora.launcher.core.designsystem.ProceduralWallpaperModalBackdrop
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.DoubleTapAction
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.ShellOverlay
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.LocalIconCacheEpoch
import app.aurora.launcher.core.platform.SystemWallpaperParallax
import app.aurora.launcher.core.platform.rememberDepthTiltStateHolder
import app.aurora.launcher.receiver.AuroraDeviceAdminReceiver
import app.aurora.launcher.feature.applibrary.AppLibraryPage
import app.aurora.launcher.feature.controlpanel.ControlPanelOverlay
import app.aurora.launcher.feature.folder.FolderOverlayModal
import app.aurora.launcher.feature.folder.FolderTilePreview
import app.aurora.launcher.feature.home.HomeLayoutMetricsCalculator
import app.aurora.launcher.feature.home.HomeScreen
import app.aurora.launcher.feature.onboarding.OnboardingScreen
import app.aurora.launcher.feature.settings.SettingsOverlay
import app.aurora.launcher.feature.spotlight.SpotlightOverlay
import app.aurora.launcher.feature.widgets.LocalWidgetIsLightChrome
import app.aurora.launcher.feature.widgets.WidgetHostSlot
import app.aurora.launcher.feature.widgets.WidgetPickerOverlay
import app.aurora.launcher.feature.widgets.WidgetStackSlot
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class LauncherActivity : FragmentActivity() {

    @Inject
    lateinit var appWidgetHostManagerProvider: Lazy<AppWidgetHostManager>

    @Inject
    lateinit var biometricAuthGatewayProvider: Lazy<BiometricAuthGateway>

    private val shellViewModel: LauncherShellViewModel by viewModels()
    private val widgetHostLifecycleAttached = AtomicBoolean(false)

    internal fun updateWidgetHostActive(hasWidgets: Boolean) {
        if (!hasWidgets && !widgetHostLifecycleAttached.get()) return
        val manager = appWidgetHostManagerProvider.get()
        if (widgetHostLifecycleAttached.compareAndSet(false, true)) {
            lifecycle.addObserver(manager)
        }
        manager.setDefaultErrorLabel(getString(R.string.widget_unavailable_label))
        manager.setHasActiveWidgets(hasWidgets)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            LauncherShell(
                activity = this,
                viewModel = shellViewModel,
                biometricAuthGatewayProvider = biometricAuthGatewayProvider,
                onWorkspaceHasWidgetsChanged = ::updateWidgetHostActive,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Validate HOME intent action before mutating navigation state.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.hide(WindowInsetsCompat.Type.ime())
            shellViewModel.onHomeIntentReceived()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        shellViewModel.onTrimMemory(level)
    }
}

internal data class LauncherWindowSurfaceConfig(
    val pixelFormat: Int,
    val showWallpaperFlag: Boolean,
    val backgroundColorArgb: Int,
)

internal fun resolveLauncherWindowSurfaceConfig(
    showSystemWallpaper: Boolean,
    backgroundArgb: Int,
): LauncherWindowSurfaceConfig = if (showSystemWallpaper) {
    LauncherWindowSurfaceConfig(
        pixelFormat = PixelFormat.TRANSLUCENT,
        showWallpaperFlag = true,
        backgroundColorArgb = android.graphics.Color.TRANSPARENT,
    )
} else {
    LauncherWindowSurfaceConfig(
        pixelFormat = PixelFormat.OPAQUE,
        showWallpaperFlag = false,
        backgroundColorArgb = backgroundArgb,
    )
}

internal fun applyLauncherWindowSurfaceConfig(
    target: LauncherWindowSurfaceConfig,
    setFormat: (Int) -> Unit,
    addFlags: (Int) -> Unit,
    clearFlags: (Int) -> Unit,
    setBackgroundColor: (Int) -> Unit,
) {
    if (target.showWallpaperFlag) {
        setFormat(target.pixelFormat)
        addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    } else {
        clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        setFormat(target.pixelFormat)
    }
    setBackgroundColor(target.backgroundColorArgb)
}

internal fun resolveWindowBackgroundBlurRadiusPx(
    showSystemWallpaper: Boolean,
    isBlurOverlayOpen: Boolean,
    isActivityResumed: Boolean,
    glassTier: GlassTier,
    overlayBlurDp: Int,
    density: Float,
    crossWindowBlurEnabled: Boolean,
): Int {
    if (!isActivityResumed || !showSystemWallpaper || !isBlurOverlayOpen) return 0
    if (glassTier == GlassTier.TIER_C_SOLID || !crossWindowBlurEnabled) return 0
    val cappedBlurDp = overlayBlurDp.coerceAtMost(10)
    if (cappedBlurDp <= 0) return 0
    return (cappedBlurDp * density).roundToInt()
}

internal fun shouldPaintOpaqueLoadingScrim(
    isReady: Boolean,
    wallpaperStyle: WallpaperStyle,
): Boolean = !isReady && wallpaperStyle != WallpaperStyle.SYSTEM_WALLPAPER

internal fun workspaceHasSystemAppWidgets(workspace: WorkspaceSnapshot?): Boolean =
    workspace?.pages?.any { page ->
        page.items.any { item ->
            when (item) {
                is WorkspaceItem.Widget -> !AuroraBuiltInWidget.isBuiltIn(item.provider)
                is WorkspaceItem.WidgetStack -> item.widgets.any { !AuroraBuiltInWidget.isBuiltIn(it.provider) }
                else -> false
            }
        }
    } == true

@Composable
private fun LauncherShell(
    activity: FragmentActivity,
    viewModel: LauncherShellViewModel,
    biometricAuthGatewayProvider: Lazy<BiometricAuthGateway>,
    onWorkspaceHasWidgetsChanged: (Boolean) -> Unit,
) {
    var isActivityResumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        isActivityResumed = true
        viewModel.onActivityResumed()
        onPauseOrDispose {
            isActivityResumed = false
            // Clear cross-window blur synchronously on pause so Recents never snapshots a blurred Home leash.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { activity.window.setBackgroundBlurRadius(0) }
            }
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val hasSystemAppWidgets = state.hasSystemAppWidgets
    LaunchedEffect(hasSystemAppWidgets) {
        onWorkspaceHasWidgetsChanged(hasSystemAppWidgets)
    }
    val config = LocalConfiguration.current
    val resources = LocalResources.current
    val windowSize = LocalWindowInfo.current.containerSize
    val windowDensity = LocalDensity.current
    val windowWidthDp = if (windowSize.width > 0) {
        with(windowDensity) { windowSize.width.toDp().value.roundToInt() }.coerceAtLeast(1)
    } else {
        config.smallestScreenWidthDp
    }
    val windowHeightDp = if (windowSize.height > 0) {
        with(windowDensity) { windowSize.height.toDp().value.roundToInt() }.coerceAtLeast(1)
    } else {
        config.smallestScreenWidthDp
    }
    val isTabletViewport = ViewportClassifier.isTabletViewport(
        smallestScreenWidthDp = config.smallestScreenWidthDp,
        screenWidthDp = windowWidthDp,
        screenHeightDp = windowHeightDp,
    )
    val isLandscapeCompactHeight = ViewportClassifier.isLandscapeCompactHeight(
        screenWidthDp = windowWidthDp,
        screenHeightDp = windowHeightDp,
    )

    LaunchedEffect(isTabletViewport) {
        viewModel.updateTabletViewport(isTabletViewport)
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val revokedMessage = resources.getString(R.string.home_badge_revoked_notice)
    LaunchedEffect(state.badgeRevokedNoticePending) {
        if (state.badgeRevokedNoticePending) {
            viewModel.consumeBadgeRevokedNotice(revokedMessage)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onActivityResumed(force = true)
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onActivityResumed(force = true)
    }

    val wallpaperChooserTitle = resources.getString(R.string.wallpaper_chooser_title)
    val openSystemWallpaperPicker: () -> Unit = {
        val chooserIntent = viewModel.buildSystemWallpaperChooserIntent(wallpaperChooserTitle)
        val launched = runCatching {
            wallpaperPickerLauncher.launch(chooserIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            runCatching {
                activity.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
            }
        }
    }
    val openLiveWallpaperPicker: () -> Unit = {
        val liveIntent = viewModel.buildLiveWallpaperChooserIntent()
        val launched = runCatching {
            wallpaperPickerLauncher.launch(liveIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            openSystemWallpaperPicker()
        }
    }

    var biometricRemovedNoticeShown by rememberSaveable { mutableStateOf(false) }
    val biometricRemovedNotice = resources.getString(R.string.settings_biometric_removed_notice)

    val biometricRequest by viewModel.biometricPromptFlow.collectAsStateWithLifecycle()
    LaunchedEffect(biometricRequest) {
        val req = biometricRequest ?: return@LaunchedEffect
        val gateway = biometricAuthGatewayProvider.get()
        val authenticated = if (gateway.isAuthenticationAvailable()) {
            biometricRemovedNoticeShown = false
            gateway.authenticate(
                activity = activity,
                title = req.title,
                subtitle = req.subtitle,
            )
        } else {
            if (!biometricRemovedNoticeShown) {
                biometricRemovedNoticeShown = true
                viewModel.showMessage(biometricRemovedNotice)
            }
            true
        }
        val matchedEntry = when (val target = req.target) {
            is LaunchTarget.Component -> state.catalogByKey[target.key]
            else -> state.catalogByKey.values.firstOrNull { it.key.packageName == target.packageName }
        }
        val targetLabel = matchedEntry?.let { state.settings.effectiveAppLabel(it) } ?: req.target.packageName
        val failedNotice = resources.getString(R.string.home_launch_failed_notice, targetLabel)
        val suspendedNotice = resources.getString(R.string.home_suspended_app_notice, targetLabel)
        viewModel.onBiometricAuthResult(
            target = req.target,
            authenticated = authenticated,
            failedNotice = failedNotice,
            suspendedNotice = suspendedNotice,
        )
    }

    val launchTargetHandler: (LaunchTarget) -> Unit = { target ->
        val matchedEntry = when (target) {
            is LaunchTarget.Component -> state.catalogByKey[target.key]
            else -> state.catalogByKey.values.firstOrNull { it.key.packageName == target.packageName }
        }
        val label = matchedEntry?.let { state.settings.effectiveAppLabel(it) } ?: target.packageName
        viewModel.launchTarget(
            target = target,
            biometricTitle = resources.getString(R.string.biometric_prompt_title, label),
            biometricSubtitle = resources.getString(R.string.biometric_prompt_subtitle),
            suspendedNotice = resources.getString(R.string.home_suspended_app_notice, label),
            failedNotice = resources.getString(R.string.home_launch_failed_notice, label),
        )
    }

    val launchWithBoundsHandler: (ComponentKey, Rect?) -> Unit = { key, bounds ->
        launchTargetHandler(LaunchTarget.Component(key, bounds))
    }

    val launchHandler: (ComponentKey) -> Unit = { key ->
        launchWithBoundsHandler(key, null)
    }

    val handleDoubleTapAction: (DoubleTapAction) -> Unit = { action ->
        when (action) {
            DoubleTapAction.NONE -> Unit
            DoubleTapAction.LOCK_SCREEN -> {
                val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                val adminComponent = ComponentName(activity, AuroraDeviceAdminReceiver::class.java)
                val promptIntent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        resources.getString(R.string.device_admin_lock_explanation),
                    )
                }
                val locked = if (dpm != null && dpm.isAdminActive(adminComponent)) {
                    runCatching {
                        dpm.lockNow()
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                if (!locked) {
                    runCatching { activity.startActivity(promptIntent) }
                }
            }
            DoubleTapAction.SPOTLIGHT -> viewModel.openSpotlight()
            DoubleTapAction.CONTROL_PANEL -> viewModel.openControlPanel()
            DoubleTapAction.SETTINGS -> viewModel.openSettings()
            DoubleTapAction.APP_LIBRARY -> {
                if (!state.settings.showAppLibraryPage) {
                    viewModel.openAppLibraryModal()
                }
            }
        }
    }

    val authenticateBiometric: suspend (String, String) -> Boolean = { title, subtitle ->
        val gateway = biometricAuthGatewayProvider.get()
        if (gateway.isAuthenticationAvailable()) {
            biometricRemovedNoticeShown = false
            gateway.authenticate(
                activity = activity,
                title = title,
                subtitle = subtitle,
            )
        } else {
            if (!biometricRemovedNoticeShown) {
                biometricRemovedNoticeShown = true
                viewModel.showMessage(biometricRemovedNotice)
            }
            true
        }
    }

    AuroraLauncherTheme(
        themeMode = state.settings.themeMode,
        reduceMotionOverride = if (state.settings.potatoModeEnabled) true else state.settings.reduceMotionOverride,
        wallpaperStyle = state.settings.wallpaperStyle,
        wallpaperAdaptiveAccent = state.settings.wallpaperAdaptiveAccent,
    ) {
        val palette = AuroraTheme.palette
        val reduceMotion = AuroraTheme.reduceMotion
        val view = LocalView.current
        val density = LocalDensity.current
        var isOnAppLibraryPage by remember { mutableStateOf(false) }
        var pendingScrollToPageIndex by remember { mutableStateOf<Int?>(null) }
        val wallpaperParallaxState = remember { mutableFloatStateOf(0f) }

        LaunchedEffect(state.settings.wallpaperParallaxEnabled) {
            if (!state.settings.wallpaperParallaxEnabled) {
                wallpaperParallaxState.floatValue = 0f
            }
        }

        val isSystemWallpaper = state.settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER
        val overlayBlurDp = state.settings.resolveOverlayBlurDp()
        val isBlurOverlayOpen = state.overlay is ShellOverlay.Folder ||
            state.overlay is ShellOverlay.Spotlight ||
            state.overlay is ShellOverlay.ControlPanel ||
            state.overlay is ShellOverlay.WidgetPicker

        val depthTiltState = rememberDepthTiltStateHolder(
            enabled = state.isReady &&
                state.settings.onboardingCompleted &&
                state.settings.depthEffectEnabled &&
                state.settings.depthTiltParallaxEnabled &&
                !state.settings.potatoModeEnabled &&
                !reduceMotion &&
                state.overlay == ShellOverlay.None &&
                !isBlurOverlayOpen &&
                !isOnAppLibraryPage,
        )

        var previousWallpaperStyle by remember { mutableStateOf<WallpaperStyle?>(null) }
        LaunchedEffect(state.settings.wallpaperStyle) {
            val prev = previousWallpaperStyle
            previousWallpaperStyle = state.settings.wallpaperStyle
            if (prev != null && prev != WallpaperStyle.SYSTEM_WALLPAPER && isSystemWallpaper) {
                viewModel.refreshSystemWallpaperPolarity()
            }
        }

        val useDarkBarIcons = when {
            !state.settings.onboardingCompleted -> !palette.isDark
            state.overlay is ShellOverlay.Settings -> !palette.isDark
            state.overlay is ShellOverlay.AppLibrary -> !palette.isDark
            state.overlay != ShellOverlay.None -> false
            isOnAppLibraryPage -> !palette.isDark
            else -> state.settings.resolveUseDarkStatusBarIcons(
                isLightTheme = !palette.isDark,
                systemWallpaperIsLight = state.systemWallpaperIsLight,
                customWallpaperAvailable = state.isCustomWallpaperAvailable,
            )
        }

        val shouldHideStatusBar = state.isReady &&
            state.settings.onboardingCompleted &&
            state.settings.hideStatusBarOnHome &&
            state.overlay == ShellOverlay.None &&
            !isOnAppLibraryPage

        val showSystemWallpaper = state.isReady && state.settings.onboardingCompleted && isSystemWallpaper

        if (!view.isInEditMode) {
            // Re-apply on config uiMode/resume changes because Android may reset DecorView bar flags dynamically.
            val currentUiMode = LocalConfiguration.current.uiMode
            LaunchedEffect(view, useDarkBarIcons, shouldHideStatusBar, currentUiMode, isActivityResumed) {
                if (!isActivityResumed) return@LaunchedEffect
                val controller = WindowCompat.getInsetsController(activity.window, view)
                controller.isAppearanceLightStatusBars = useDarkBarIcons
                controller.isAppearanceLightNavigationBars = useDarkBarIcons
                if (shouldHideStatusBar) {
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }

            LaunchedEffect(view, state.overlay) {
                if (
                    state.overlay == ShellOverlay.None ||
                    state.overlay == ShellOverlay.ControlPanel ||
                    state.overlay == ShellOverlay.Settings
                ) {
                    WindowCompat.getInsetsController(activity.window, view)
                        .hide(WindowInsetsCompat.Type.ime())
                }
            }

            val lastAppliedWindowBg = remember { arrayOfNulls<LauncherWindowSurfaceConfig>(1) }
            val backgroundArgb = palette.background.toArgb()
            LaunchedEffect(state.isReady, showSystemWallpaper, backgroundArgb) {
                if (!state.isReady) return@LaunchedEffect
                val target = resolveLauncherWindowSurfaceConfig(
                    showSystemWallpaper = showSystemWallpaper,
                    backgroundArgb = backgroundArgb,
                )
                if (lastAppliedWindowBg[0] == target) return@LaunchedEffect
                lastAppliedWindowBg[0] = target
                val win = activity.window
                applyLauncherWindowSurfaceConfig(
                    target = target,
                    setFormat = win::setFormat,
                    addFlags = win::addFlags,
                    clearFlags = win::clearFlags,
                    setBackgroundColor = { color -> win.setBackgroundDrawable(color.toDrawable()) },
                )
            }

            val visibleSystemWallpaperPages = remember(state.workspace, state.settings.hiddenPageIds) {
                val pages = state.workspace?.pages.orEmpty()
                val visible = pages.count { it.id.value !in state.settings.hiddenPageIds }
                visible.coerceAtLeast(1)
            }
            var attachedWindowToken by remember(view) {
                mutableStateOf(view.windowToken ?: activity.window?.decorView?.windowToken)
            }
            DisposableEffect(view) {
                val attachListener = object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        attachedWindowToken = v.windowToken ?: activity.window?.decorView?.windowToken
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        attachedWindowToken = null
                    }
                }
                view.addOnAttachStateChangeListener(attachListener)
                if (view.isAttachedToWindow) {
                    attachedWindowToken = view.windowToken ?: activity.window?.decorView?.windowToken
                }
                onDispose {
                    view.removeOnAttachStateChangeListener(attachListener)
                }
            }
            LaunchedEffect(
                showSystemWallpaper,
                state.settings.wallpaperParallaxEnabled,
                visibleSystemWallpaperPages,
            ) {
                if (showSystemWallpaper) {
                    withContext(Dispatchers.IO) {
                        SystemWallpaperParallax.updateOffsetSteps(
                            context = activity,
                            pageCount = visibleSystemWallpaperPages,
                        )
                    }
                }
            }
            LaunchedEffect(
                showSystemWallpaper,
                state.settings.wallpaperParallaxEnabled,
                visibleSystemWallpaperPages,
                attachedWindowToken,
            ) {
                if (!showSystemWallpaper) return@LaunchedEffect
                val token = attachedWindowToken ?: return@LaunchedEffect
                val parallaxEnabled = state.settings.wallpaperParallaxEnabled
                var lastDispatched = Float.NaN
                snapshotFlow { wallpaperParallaxState.floatValue }.collect { rawFraction ->
                    val normalizedOffset = ((rawFraction + 1f) * 0.5f).coerceIn(0f, 1f)
                    val isInitialDispatch = !lastDispatched.isFinite()
                    if (isInitialDispatch || abs(normalizedOffset - lastDispatched) >= 0.002f) {
                        lastDispatched = normalizedOffset
                        withContext(Dispatchers.IO) {
                            if (isInitialDispatch) {
                                SystemWallpaperParallax.dispatchOffset(
                                    context = activity,
                                    windowToken = token,
                                    pageCount = visibleSystemWallpaperPages,
                                    parallaxFraction = normalizedOffset,
                                    parallaxEnabled = parallaxEnabled,
                                )
                            } else {
                                SystemWallpaperParallax.dispatchOffsetOnly(
                                    context = activity,
                                    windowToken = token,
                                    pageCount = visibleSystemWallpaperPages,
                                    parallaxFraction = normalizedOffset,
                                    parallaxEnabled = parallaxEnabled,
                                )
                            }
                        }
                    }
                }
            }

            LaunchedEffect(
                showSystemWallpaper,
                isBlurOverlayOpen,
                isActivityResumed,
                state.glassTier,
                overlayBlurDp,
                density.density,
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val win = activity.window
                    val blurRadiusPx = resolveWindowBackgroundBlurRadiusPx(
                        showSystemWallpaper = showSystemWallpaper,
                        isBlurOverlayOpen = isBlurOverlayOpen,
                        isActivityResumed = isActivityResumed,
                        glassTier = state.glassTier,
                        overlayBlurDp = overlayBlurDp,
                        density = density.density,
                        crossWindowBlurEnabled = runCatching {
                            activity.windowManager.isCrossWindowBlurEnabled
                        }.getOrDefault(false),
                    )
                    runCatching { win.setBackgroundBlurRadius(blurRadiusPx) }
                }
            }
        }

        if (!state.isReady) {
            if (shouldPaintOpaqueLoadingScrim(isReady = state.isReady, wallpaperStyle = state.settings.wallpaperStyle)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.background),
                )
            }
            return@AuroraLauncherTheme
        }

        if (!state.settings.onboardingCompleted) {
            OnboardingScreen(
                onFinished = { viewModel.onOnboardingCompleted(isTabletViewport) },
            )
            return@AuroraLauncherTheme
        }

        val shouldRecessHome = state.settings.depthEffectEnabled &&
            !reduceMotion &&
            !state.settings.potatoModeEnabled &&
            isBlurOverlayOpen
        val homeDepthScaleState = animateFloatAsState(
            targetValue = if (shouldRecessHome) 0.955f else 1f,
            animationSpec = when {
                reduceMotion -> tween(80)
                shouldRecessHome -> AuroraMotion.recessSpring()
                else -> AuroraMotion.recessExitTween()
            },
            label = "homeDepthScale",
        )
        val homeDepthScrimAlphaState = animateFloatAsState(
            targetValue = if (shouldRecessHome) 0.14f else 0f,
            animationSpec = when {
                reduceMotion -> tween(80)
                shouldRecessHome -> AuroraMotion.recessSpring()
                else -> AuroraMotion.recessExitTween()
            },
            label = "homeDepthScrimAlpha",
        )
        val modalBackdropBlurAllowed = !isSystemWallpaper &&
            !state.settings.potatoModeEnabled &&
            state.glassTier != GlassTier.TIER_C_SOLID &&
            overlayBlurDp > 0
        val modalBackdropBlurAllowedState = rememberUpdatedState(modalBackdropBlurAllowed)
        val isBlurOverlayOpenState = rememberUpdatedState(isBlurOverlayOpen)
        val isControlPanelOpenState = rememberUpdatedState(state.overlay is ShellOverlay.ControlPanel)
        val shouldRecessHomeState = rememberUpdatedState(shouldRecessHome)
        val modalBackdropAlphaProvider = remember(homeDepthScrimAlphaState) {
            {
                val targetAlpha = if (isControlPanelOpenState.value) 1.0f else 0.90f
                if (!modalBackdropBlurAllowedState.value) {
                    0f
                } else if (shouldRecessHomeState.value || homeDepthScrimAlphaState.value > 0.001f) {
                    (homeDepthScrimAlphaState.value / 0.14f).coerceIn(0f, 1f) * targetAlpha
                } else if (isBlurOverlayOpenState.value) {
                    targetAlpha
                } else {
                    0f
                }
            }
        }

        val parallaxEnabledState = rememberUpdatedState(state.settings.wallpaperParallaxEnabled)
        val parallaxFractionProvider = remember(wallpaperParallaxState) {
            { if (parallaxEnabledState.value) wallpaperParallaxState.floatValue else 0f }
        }
        val tiltXProvider = remember(depthTiltState) {
            { depthTiltState.value.tiltX }
        }
        val tiltYProvider = remember(depthTiltState) {
            { depthTiltState.value.tiltY }
        }

        val iconCacheEpoch by viewModel.iconLoader.cacheEpoch.collectAsState()

        CompositionLocalProvider(LocalIconCacheEpoch provides iconCacheEpoch.toLong()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                ProceduralWallpaperCanvas(
                    style = state.settings.wallpaperStyle,
                    customWallpaperPath = state.settings.customWallpaperPath,
                    potatoMode = state.settings.potatoModeEnabled,
                    dimAlpha = state.settings.wallpaperDimAlpha,
                    depthEffectEnabled = state.settings.depthEffectEnabled,
                    onCustomWallpaperMissing = {
                        viewModel.handleCustomWallpaperMissing(
                            resources.getString(R.string.settings_wallpaper_missing_fallback),
                        )
                    },
                    parallaxFractionProvider = parallaxFractionProvider,
                    tiltXProvider = tiltXProvider,
                    tiltYProvider = tiltYProvider,
                )

                val currentGridSpec = state.workspace?.gridSpec ?: GridSpec(4, 6, 4)
                val isLightHomeChrome = HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                    settings = state.settings,
                    customWallpaperAvailable = state.isCustomWallpaperAvailable,
                    systemWallpaperIsLight = state.systemWallpaperIsLight == true,
                )

                // Keep wallpaper full-bleed while recessing the Home workspace layer behind modal overlays.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = homeDepthScaleState.value
                            scaleX = s
                            scaleY = s
                        },
                ) {
                    HomeScreen(
                        isTabletViewport = isTabletViewport,
                        isDefaultHome = if (state.isDefaultHomeResolved) state.isDefaultHome else true,
                        glassTier = state.glassTier,
                        badgeCounts = state.badgeCounts,
                        homeButtonSignal = state.homeButtonSignal,
                        onRequestSetDefaultHome = {
                            val intent = viewModel.buildRequestRoleIntent()
                            if (intent != null) {
                                runCatching { roleLauncher.launch(intent) }
                            }
                        },
                        onLaunchApp = launchWithBoundsHandler,
                        onLaunchShortcut = launchTargetHandler,
                        onOpenFolder = viewModel::openFolder,
                        onOpenSpotlight = viewModel::openSpotlight,
                        onOpenControlPanel = viewModel::openControlPanel,
                        onExpandNotificationShade = {
                            viewModel.expandNotificationShade(
                                resources.getString(R.string.notification_shade_unavailable_notice),
                            )
                        },
                        onOpenWidgetPicker = viewModel::openWidgetPicker,
                        onOpenSettings = viewModel::openSettings,
                        onOpenIconSettings = viewModel::openIconSettings,
                        onShowMessage = viewModel::showMessage,
                        onDoubleTapAction = handleDoubleTapAction,
                        onAppLibraryPageChanged = { isOnAppLibraryPage = it },
                        onWallpaperParallaxChanged = { fraction ->
                            wallpaperParallaxState.floatValue = if (parallaxEnabledState.value) fraction else 0f
                        },
                        onOpenAppLibraryModal = viewModel::openAppLibraryModal,
                        iconOverrides = state.iconOverrides,
                        onAuthenticateBiometric = authenticateBiometric,
                        folderTileSlot = { folder, iconSize, showLabel, isEditMode, scrim, a11y, onClick, onLongClick, onRemoveClick ->
                            FolderTilePreview(
                                folder = folder,
                                iconSize = iconSize,
                                showLabel = showLabel,
                                iconShape = state.settings.iconShape,
                                isEditMode = isEditMode,
                                useWallpaperScrimForLabel = scrim,
                                wallpaperLabelBackdropMode = HomeLayoutMetricsCalculator.resolveWallpaperLabelBackdropMode(
                                    style = state.settings.wallpaperStyle,
                                    dimAlpha = state.settings.wallpaperDimAlpha,
                                ),
                                iconLoader = viewModel.iconLoader,
                                iconPackPackage = state.settings.selectedIconPackPackage,
                                monochromeIcons = state.settings.monochromeIcons,
                                badgeCount = state.folderUnreadCount(folder),
                                iconOverrides = state.iconOverrides,
                                folderCoverStyle = state.settings.folderCoverStyle,
                                iconVisualStyle = state.settings.effectiveIconVisualStyle(),
                                accessibilityActions = a11y,
                                onClick = onClick,
                                onLongClick = onLongClick,
                                onRemoveClick = onRemoveClick,
                            )
                        },
                        widgetSlot = { widget, isEditMode, isDragging, onEnterEdit, mod ->
                            CompositionLocalProvider(LocalWidgetIsLightChrome provides isLightHomeChrome) {
                                WidgetHostSlot(
                                    widget = widget,
                                    hostManager = viewModel.widgetHostManager,
                                    isEditMode = isEditMode,
                                    isDragging = isDragging,
                                    gridSpec = currentGridSpec,
                                    onResize = { id, w, h ->
                                        viewModel.resizeWidget(
                                            itemId = id,
                                            newSpanX = w,
                                            newSpanY = h,
                                            noSpaceNotice = resources.getString(R.string.widgets_resize_no_space),
                                        )
                                    },
                                    onRemove = viewModel::removeWidgetItem,
                                    onLongPressEnterEdit = onEnterEdit,
                                    modifier = mod,
                                    onShowMessage = viewModel::showMessage,
                                    onWidgetConfigured = viewModel::markWidgetConfigured,
                                    suggestedApps = state.suggestedApps,
                                    iconLoader = viewModel.iconLoader,
                                    iconPackPackage = state.settings.selectedIconPackPackage,
                                    iconOverrides = state.iconOverrides,
                                    quickNotes = state.settings.quickNotes,
                                    onLaunchApp = launchWithBoundsHandler,
                                    onToggleQuickNote = viewModel::toggleQuickNote,
                                    onAddQuickNote = viewModel::addQuickNote,
                                    onDeleteQuickNote = viewModel::deleteQuickNote,
                                    worldClockZones = state.settings.worldClockZones,
                                    countdownWidget = state.settings.countdownWidget,
                                    photoWidget = state.settings.photoWidget,
                                    onUpdateWorldClockZones = viewModel::updateWorldClockZones,
                                    onUpdateCountdownWidget = viewModel::updateCountdownWidget,
                                    onUpdatePhotoWidget = viewModel::updatePhotoWidget,
                                    customAppLabels = state.settings.customAppLabels,
                                )
                            }
                        },
                        widgetStackSlot = { stack, isEditMode, isDragging, onEnterEdit, mod ->
                            CompositionLocalProvider(LocalWidgetIsLightChrome provides isLightHomeChrome) {
                                WidgetStackSlot(
                                    stack = stack,
                                    hostManager = viewModel.widgetHostManager,
                                    isEditMode = isEditMode,
                                    isDragging = isDragging,
                                    gridSpec = currentGridSpec,
                                    onActiveIndexChange = viewModel::updateWidgetStackActiveIndex,
                                    onResize = { id, w, h ->
                                        viewModel.resizeWidget(
                                            itemId = id,
                                            newSpanX = w,
                                            newSpanY = h,
                                            noSpaceNotice = resources.getString(R.string.widgets_resize_no_space),
                                        )
                                    },
                                    onRemove = viewModel::removeWidgetItem,
                                    onLongPressEnterEdit = onEnterEdit,
                                    modifier = mod,
                                    onShowMessage = viewModel::showMessage,
                                    onWidgetConfigured = viewModel::markWidgetConfigured,
                                    onReorderStack = viewModel::reorderWidgetStack,
                                    onUnstackWidget = { stackId, childWidgetId ->
                                        viewModel.unstackWidget(
                                            stackId = stackId,
                                            childWidgetId = childWidgetId,
                                            unstackedNotice = resources.getString(R.string.widget_stack_unstacked_notice),
                                            noSpaceNotice = resources.getString(R.string.widget_stack_unstack_no_space),
                                        )
                                    },
                                    suggestedApps = state.suggestedApps,
                                    iconLoader = viewModel.iconLoader,
                                    iconPackPackage = state.settings.selectedIconPackPackage,
                                    iconOverrides = state.iconOverrides,
                                    quickNotes = state.settings.quickNotes,
                                    onLaunchApp = launchWithBoundsHandler,
                                    onToggleQuickNote = viewModel::toggleQuickNote,
                                    onAddQuickNote = viewModel::addQuickNote,
                                    onDeleteQuickNote = viewModel::deleteQuickNote,
                                    worldClockZones = state.settings.worldClockZones,
                                    countdownWidget = state.settings.countdownWidget,
                                    photoWidget = state.settings.photoWidget,
                                    onUpdateWorldClockZones = viewModel::updateWorldClockZones,
                                    onUpdateCountdownWidget = viewModel::updateCountdownWidget,
                                    onUpdatePhotoWidget = viewModel::updatePhotoWidget,
                                    customAppLabels = state.settings.customAppLabels,
                                )
                            }
                        },
                        appLibrarySlot = {
                            AppLibraryPage(
                                isTabletViewport = isTabletViewport,
                                badgeCounts = state.badgeCounts,
                                onLaunchApp = launchHandler,
                                onShowMessage = viewModel::showMessage,
                                onOpenIconSettings = viewModel::openIconSettings,
                                onLaunchAppWithBounds = launchWithBoundsHandler,
                            )
                        },
                        depthTiltState = depthTiltState,
                        wallpaperParallaxState = wallpaperParallaxState,
                        isCustomWallpaperAvailable = state.isCustomWallpaperAvailable,
                        systemWallpaperIsLight = state.systemWallpaperIsLight,
                        systemWallpaperPreview = state.systemWallpaperPreview,
                        onOpenSystemWallpaperPicker = openSystemWallpaperPicker,
                        onOpenLiveWallpaperPicker = openLiveWallpaperPicker,
                        suppressDockBackdropBlur = isBlurOverlayOpen,
                        requestedScrollPageIndex = pendingScrollToPageIndex,
                        onRequestedScrollHandled = { pendingScrollToPageIndex = null },
                    )
                }
            }

            ProceduralWallpaperModalBackdrop(
                style = state.settings.wallpaperStyle,
                dimAlpha = state.settings.wallpaperDimAlpha,
                alphaProvider = modalBackdropAlphaProvider,
                modifier = Modifier.fillMaxSize(),
                customWallpaperPath = state.settings.customWallpaperPath,
                potatoMode = state.settings.potatoModeEnabled,
                parallaxFractionProvider = parallaxFractionProvider,
                tiltXProvider = tiltXProvider,
                tiltYProvider = tiltYProvider,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val a = homeDepthScrimAlphaState.value
                        if (a > 0.001f) {
                            drawRect(Color.Black.copy(alpha = a))
                        }
                    },
            )

            // Modal overlays are gated so hidden overlays do not instantiate ViewModels at cold start.
            val activeFolder = (state.overlay as? ShellOverlay.Folder)?.let {
                viewModel.resolveFolderById(it.folderId)
            }
            if (state.overlay is ShellOverlay.Folder && activeFolder == null) {
                LaunchedEffect(state.overlay) {
                    viewModel.closeOverlay()
                }
            }
            val homeGridLockedNotice = resources.getString(R.string.home_grid_locked_notice)
            val biometricUnavailableLockNotice = resources.getString(R.string.biometric_unavailable_lock_notice)
            FolderOverlayModal(
                folder = activeFolder,
                catalogByKey = state.catalogByKey,
                badgeCounts = state.badgeCounts,
                glassTier = state.glassTier,
                iconSize = state.settings.iconSizeDp.coerceIn(52, 64).dp,
                iconShape = state.settings.iconShape,
                monochromeIcons = state.settings.monochromeIcons,
                iconVisualStyle = state.settings.effectiveIconVisualStyle(),
                iconPackPackage = state.settings.selectedIconPackPackage,
                iconLoader = viewModel.iconLoader,
                onDismiss = viewModel::closeOverlay,
                onRenameFolder = { folderId, title ->
                    if (state.settings.desktopLocked) {
                        viewModel.showMessage(homeGridLockedNotice)
                    } else {
                        viewModel.renameFolder(folderId, title)
                    }
                },
                onAppClick = launchHandler,
                onRemoveChildFromFolder = { childItemId ->
                    if (state.settings.desktopLocked) {
                        viewModel.showMessage(homeGridLockedNotice)
                    } else {
                        viewModel.removeChildFromFolder(childItemId)
                    }
                },
                onSortAlphabetically = { folderId ->
                    if (state.settings.desktopLocked) {
                        viewModel.showMessage(homeGridLockedNotice)
                    } else {
                        viewModel.sortFolderAlphabetically(folderId)
                        viewModel.showMessage(resources.getString(R.string.folder_sorted_notice))
                    }
                },
                onAddAppsToFolder = { folderId, components ->
                    if (state.settings.desktopLocked) {
                        viewModel.showMessage(homeGridLockedNotice)
                    } else {
                        viewModel.addAppsToFolder(folderId, components) { added ->
                            if (added > 0) {
                                viewModel.showMessage(
                                    resources.getString(R.string.folder_added_apps_notice, added),
                                )
                            }
                        }
                    }
                },
                iconOverrides = state.iconOverrides,
                onOpenAppInfo = viewModel::openAppInfo,
                onToggleAppHidden = viewModel::setAppHidden,
                onToggleAppLocked = { key, locked ->
                    viewModel.setAppLocked(
                        key = key,
                        locked = locked,
                        unavailableNotice = biometricUnavailableLockNotice,
                    )
                },
                onShareApp = { key, label ->
                    viewModel.shareApp(
                        key = key,
                        label = label,
                        formattedMessage = resources.getString(
                            R.string.share_app_message,
                            label,
                            key.packageName,
                        ),
                    )
                },
                onUninstallApp = viewModel::uninstallApp,
                onSetIconOverride = viewModel::setIconOverride,
                onClearIconOverride = viewModel::clearIconOverride,
                onQueryShortcuts = viewModel::queryShortcutsForApp,
                onLaunchShortcut = launchTargetHandler,
                onShowMessage = viewModel::showMessage,
                iconPackGateway = viewModel.iconPackGateway,
                onAuthenticateBiometric = authenticateBiometric,
                customAppLabels = state.settings.customAppLabels,
                onRenameApp = viewModel::setCustomAppLabel,
                onOpenIconSettings = viewModel::openIconSettings,
                onAppClickWithBounds = launchWithBoundsHandler,
                desktopLocked = state.settings.desktopLocked,
                isBiometricAvailable = state.isBiometricAvailable,
            )

            val activeSpotlight = state.overlay as? ShellOverlay.Spotlight
            SpotlightOverlay(
                visible = activeSpotlight != null,
                initialQuery = activeSpotlight?.initialQuery.orEmpty(),
                glassTier = state.glassTier,
                badgeCounts = state.badgeCounts,
                onDismiss = viewModel::closeOverlay,
                onLaunchApp = launchHandler,
                onLaunchShortcut = launchTargetHandler,
                onShowMessage = viewModel::showMessage,
                onOpenIconSettings = viewModel::openIconSettings,
                onLaunchAppWithBounds = launchWithBoundsHandler,
                anchorBottomHint = state.settings.showBottomSearchPill && !isLandscapeCompactHeight,
            )

            AnimatedVisibility(
                visible = state.overlay is ShellOverlay.AppLibrary,
                enter = if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { it }
                },
                exit = if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutVertically(animationSpec = AuroraMotion.exitTween(150)) { it }
                },
            ) {
                AppLibraryPage(
                    isTabletViewport = isTabletViewport,
                    badgeCounts = state.badgeCounts,
                    onLaunchApp = launchHandler,
                    onShowMessage = viewModel::showMessage,
                    onDismissModal = viewModel::closeOverlay,
                    onOpenIconSettings = viewModel::openIconSettings,
                    onLaunchAppWithBounds = launchWithBoundsHandler,
                )
            }

            ControlPanelOverlay(
                visible = state.overlay is ShellOverlay.ControlPanel,
                glassTier = state.glassTier,
                onDismiss = viewModel::closeOverlay,
                onOpenLauncherSettings = viewModel::openSettings,
                onShowMessage = viewModel::showMessage,
            )

            WidgetPickerOverlay(
                visible = state.overlay is ShellOverlay.WidgetPicker,
                glassTier = state.glassTier,
                gridSpec = state.workspace?.gridSpec ?: GridSpec(4, 6, 4),
                preferredPageId = state.preferredWidgetPageId,
                onDismiss = viewModel::closeOverlay,
                onShowMessage = viewModel::showMessage,
                suggestedApps = state.suggestedApps,
                iconLoader = viewModel.iconLoader,
                iconPackPackage = state.settings.selectedIconPackPackage,
                iconOverrides = state.iconOverrides,
                quickNotes = state.settings.quickNotes,
                worldClockZones = state.settings.worldClockZones,
                countdownWidget = state.settings.countdownWidget,
                photoWidget = state.settings.photoWidget,
                customAppLabels = state.settings.customAppLabels,
                hasSystemAppWidgets = hasSystemAppWidgets,
                onWidgetPlacedOnPage = { pageIndex ->
                    pendingScrollToPageIndex = pageIndex
                },
            )

            SettingsOverlay(
                visible = state.overlay is ShellOverlay.Settings,
                isTabletViewport = isTabletViewport,
                versionName = BuildConfig.VERSION_NAME,
                initialSection = state.settingsInitialSection,
                onInitialSectionConsumed = viewModel::consumeSettingsInitialSection,
                onClose = viewModel::closeOverlay,
            )

            val hasBottomSearchPill = !isLandscapeCompactHeight && (
                state.settings.homeLayoutStyle != HomeLayoutStyle.CLASSIC_GRID ||
                    state.settings.showBottomSearchPill
            )
            val snackbarBottomPadding = when {
                isLandscapeCompactHeight -> 32.dp
                state.settings.showDock && hasBottomSearchPill -> 168.dp
                state.settings.showDock -> 112.dp
                hasBottomSearchPill -> 96.dp
                else -> 48.dp
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = snackbarBottomPadding),
            )
        }
        }
    }
}
