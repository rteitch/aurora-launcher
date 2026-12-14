package app.aurora.launcher

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.roundToInt
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.AuroraLauncherTheme
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.ProceduralWallpaperCanvas
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.DoubleTapAction
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.ShellOverlay
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.SystemWallpaperParallax
import app.aurora.launcher.core.platform.rememberDepthTiltState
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
import app.aurora.launcher.feature.widgets.WidgetHostSlot
import app.aurora.launcher.feature.widgets.WidgetPickerOverlay
import app.aurora.launcher.feature.widgets.WidgetStackSlot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class LauncherActivity : AppCompatActivity() {

    @Inject
    lateinit var appWidgetHostManager: AppWidgetHostManager

    @Inject
    lateinit var biometricAuthGateway: BiometricAuthGateway

    private val shellViewModel: LauncherShellViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(appWidgetHostManager)

        setContent {
            LauncherShell(
                activity = this,
                viewModel = shellViewModel,
                biometricAuthGateway = biometricAuthGateway,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Validate HOME intent action before mutating navigation state (E30).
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

@Composable
private fun LauncherShell(
    activity: AppCompatActivity,
    viewModel: LauncherShellViewModel,
    biometricAuthGateway: BiometricAuthGateway,
) {
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        viewModel.onActivityResumed()
        resumeTick += 1
        onPauseOrDispose {}
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val config = LocalConfiguration.current
    val resources = LocalResources.current
    val isTabletViewport = ViewportClassifier.isTabletViewport(
        smallestScreenWidthDp = config.smallestScreenWidthDp,
        screenWidthDp = config.screenWidthDp,
        screenHeightDp = config.screenHeightDp,
    )
    val isLandscapeCompactHeight = ViewportClassifier.isLandscapeCompactHeight(
        screenWidthDp = config.screenWidthDp,
        screenHeightDp = config.screenHeightDp,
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
        viewModel.onActivityResumed()
    }

    val biometricRequest by viewModel.biometricPromptFlow.collectAsStateWithLifecycle()
    LaunchedEffect(biometricRequest) {
        val req = biometricRequest ?: return@LaunchedEffect
        val authenticated = biometricAuthGateway.authenticate(
            activity = activity,
            title = req.title,
            subtitle = req.subtitle,
        )
        val matchedEntry = when (val target = req.target) {
            is LaunchTarget.Component -> state.catalogByKey[target.key]
            else -> state.catalogByKey.values.firstOrNull { it.key.packageName == target.packageName }
        }
        val targetLabel = matchedEntry?.let { state.settings.effectiveAppLabel(it) } ?: req.target.packageName
        val failedNotice = resources.getString(R.string.home_launch_failed_notice, targetLabel)
        viewModel.onBiometricAuthResult(req.target, authenticated, failedNotice)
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
                if (dpm != null && dpm.isAdminActive(adminComponent)) {
                    dpm.lockNow()
                } else {
                    val promptIntent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                        putExtra(
                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            resources.getString(R.string.device_admin_lock_explanation),
                        )
                    }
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
        if (biometricAuthGateway.isAuthenticationAvailable()) {
            biometricAuthGateway.authenticate(
                activity = activity,
                title = title,
                subtitle = subtitle,
            )
        } else {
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
        var wallpaperParallaxFraction by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(state.settings.wallpaperParallaxEnabled) {
            if (!state.settings.wallpaperParallaxEnabled) {
                wallpaperParallaxFraction = 0f
            }
        }

        val isSystemWallpaper = state.settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER
        val overlayBlurDp = state.settings.resolveOverlayBlurDp()
        val isBlurOverlayOpen = state.overlay is ShellOverlay.Folder ||
            state.overlay is ShellOverlay.Spotlight ||
            state.overlay is ShellOverlay.ControlPanel ||
            state.overlay is ShellOverlay.WidgetPicker

        val depthTilt = rememberDepthTiltState(
            enabled = state.isReady &&
                state.settings.onboardingCompleted &&
                state.settings.depthEffectEnabled &&
                state.settings.depthTiltParallaxEnabled &&
                !state.settings.potatoModeEnabled &&
                !reduceMotion &&
                state.overlay == ShellOverlay.None &&
                !isOnAppLibraryPage,
        )

        LaunchedEffect(state.settings.wallpaperStyle) {
            if (isSystemWallpaper) {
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
            // Keyed effects avoid re-applying window flags/drawables on every tilt sensor frame.
            LaunchedEffect(view, useDarkBarIcons, shouldHideStatusBar, resumeTick) {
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

            LaunchedEffect(showSystemWallpaper, palette.background, resumeTick) {
                val win = activity.window
                if (showSystemWallpaper) {
                    win.setFormat(PixelFormat.TRANSLUCENT)
                    win.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                    win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                } else {
                    win.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                    win.setBackgroundDrawable(ColorDrawable(palette.background.toArgb()))
                }
            }

            val visibleSystemWallpaperPages = remember(state.workspace, state.settings.hiddenPageIds) {
                val pages = state.workspace?.pages.orEmpty()
                val visible = pages.count { it.id.value !in state.settings.hiddenPageIds }
                visible.coerceAtLeast(1)
            }
            LaunchedEffect(
                showSystemWallpaper,
                visibleSystemWallpaperPages,
                wallpaperParallaxFraction,
                state.settings.wallpaperParallaxEnabled,
                resumeTick,
            ) {
                if (showSystemWallpaper) {
                    SystemWallpaperParallax.dispatchOffset(
                        context = activity,
                        windowToken = activity.window?.decorView?.windowToken,
                        pageCount = visibleSystemWallpaperPages,
                        parallaxFraction = wallpaperParallaxFraction,
                        parallaxEnabled = state.settings.wallpaperParallaxEnabled,
                    )
                }
            }

            LaunchedEffect(
                showSystemWallpaper,
                isBlurOverlayOpen,
                state.glassTier,
                overlayBlurDp,
                density.density,
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val win = activity.window
                    val blurRadiusPx = if (
                        showSystemWallpaper &&
                        isBlurOverlayOpen &&
                        state.glassTier != GlassTier.TIER_C_SOLID &&
                        overlayBlurDp > 0 &&
                        runCatching { activity.windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
                    ) {
                        (overlayBlurDp * density.density).roundToInt()
                    } else {
                        0
                    }
                    runCatching { win.setBackgroundBlurRadius(blurRadiusPx) }
                }
            }
        }

        if (!state.isReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background),
            )
            return@AuroraLauncherTheme
        }

        if (!state.settings.onboardingCompleted) {
            OnboardingScreen(
                onFinished = { viewModel.onOnboardingCompleted(isTabletViewport) },
            )
            return@AuroraLauncherTheme
        }

        val backdropBlurModifier = if (
            !isSystemWallpaper &&
            isBlurOverlayOpen &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            state.glassTier != GlassTier.TIER_C_SOLID &&
            overlayBlurDp > 0
        ) {
            Modifier.blur(overlayBlurDp.dp)
        } else {
            Modifier
        }

        val shouldRecessHome = state.settings.depthEffectEnabled &&
            !reduceMotion &&
            !state.settings.potatoModeEnabled &&
            isBlurOverlayOpen
        val homeDepthScale by animateFloatAsState(
            targetValue = if (shouldRecessHome) 0.955f else 1f,
            animationSpec = tween(durationMillis = 200),
            label = "homeDepthScale",
        )
        val homeDepthScrimAlpha by animateFloatAsState(
            targetValue = if (shouldRecessHome) 0.14f else 0f,
            animationSpec = tween(durationMillis = 200),
            label = "homeDepthScrimAlpha",
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(backdropBlurModifier),
            ) {
                ProceduralWallpaperCanvas(
                    style = state.settings.wallpaperStyle,
                    customWallpaperPath = state.settings.customWallpaperPath,
                    potatoMode = state.settings.potatoModeEnabled,
                    dimAlpha = state.settings.wallpaperDimAlpha,
                    parallaxFraction = if (state.settings.wallpaperParallaxEnabled) wallpaperParallaxFraction else 0f,
                    tiltX = depthTilt.tiltX,
                    tiltY = depthTilt.tiltY,
                    depthEffectEnabled = state.settings.depthEffectEnabled,
                    onCustomWallpaperMissing = {
                        viewModel.handleCustomWallpaperMissing(
                            resources.getString(R.string.settings_wallpaper_missing_fallback),
                        )
                    },
                )

                val currentGridSpec = state.workspace?.gridSpec ?: GridSpec(4, 6, 4)

                // Keep wallpaper full-bleed while recessing the Home workspace layer behind modal overlays.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = homeDepthScale
                            scaleY = homeDepthScale
                        },
                ) {
                    HomeScreen(
                        isTabletViewport = isTabletViewport,
                        isDefaultHome = state.isDefaultHome,
                        glassTier = state.glassTier,
                        badgeCounts = state.badgeCounts,
                        homeButtonSignal = state.homeButtonSignal,
                        depthTiltX = depthTilt.tiltX,
                        depthTiltY = depthTilt.tiltY,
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
                            wallpaperParallaxFraction = if (state.settings.wallpaperParallaxEnabled) fraction else 0f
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
                            )
                        },
                        widgetStackSlot = { stack, isEditMode, isDragging, onEnterEdit, mod ->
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
                                onReorderStack = viewModel::reorderWidgetStack,
                                onUnstackWidget = { stackId, childWidgetId ->
                                    viewModel.unstackWidget(
                                        stackId = stackId,
                                        childWidgetId = childWidgetId,
                                        unstackedNotice = resources.getString(R.string.widget_stack_unstacked_notice),
                                        noSpaceNotice = resources.getString(R.string.widget_stack_unstack_no_space),
                                    )
                                },
                            )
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
                    )
                }
            }

            if (homeDepthScrimAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = homeDepthScrimAlpha)),
                )
            }

            // Modal overlays
            val activeFolder = (state.overlay as? ShellOverlay.Folder)?.let {
                viewModel.resolveFolderById(it.folderId)
            }
            if (state.overlay is ShellOverlay.Folder && activeFolder == null) {
                LaunchedEffect(state.overlay) {
                    viewModel.closeOverlay()
                }
            }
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
                onRenameFolder = viewModel::renameFolder,
                onAppClick = launchHandler,
                onRemoveChildFromFolder = viewModel::removeChildFromFolder,
                onSortAlphabetically = { folderId ->
                    viewModel.sortFolderAlphabetically(folderId)
                    viewModel.showMessage(resources.getString(R.string.folder_sorted_notice))
                },
                onAddAppsToFolder = if (state.settings.desktopLocked) {
                    null
                } else {
                    { folderId, components ->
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
                onToggleAppLocked = viewModel::setAppLocked,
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
            )

            AnimatedVisibility(
                visible = state.overlay is ShellOverlay.AppLibrary,
                enter = fadeIn(animationSpec = tween(180)),
                exit = fadeOut(animationSpec = tween(150)),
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
            )

            val installedVersionName = remember(activity) {
                runCatching {
                    @Suppress("DEPRECATION")
                    activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
                }.getOrNull() ?: "2.3.0"
            }

            SettingsOverlay(
                visible = state.overlay is ShellOverlay.Settings,
                isTabletViewport = isTabletViewport,
                versionName = installedVersionName,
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
