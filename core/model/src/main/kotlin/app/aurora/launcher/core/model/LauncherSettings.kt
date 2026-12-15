package app.aurora.launcher.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
enum class GlassIntensity {
    AUTO,
    OFF,
    LOW,
    MEDIUM,
    HIGH,
}

@Serializable
enum class GlassTier {
    TIER_A_AGSL,
    TIER_B_BLUR,
    TIER_C_SOLID,
}

@Serializable
enum class WallpaperStyle(val isLightBackdrop: Boolean) {
    BOREALIS_TWILIGHT(isLightBackdrop = false),
    SOLAR_FLARE(isLightBackdrop = false),
    MIDNIGHT_AURORA(isLightBackdrop = false),
    IVORY_MIST(isLightBackdrop = true),
    SLATE_HORIZON(isLightBackdrop = false),
    AURA_FLOW(isLightBackdrop = false),
    IRIDESCENT_STRATA(isLightBackdrop = false),
    NORDIC_PINE(isLightBackdrop = false),
    OBSIDIAN_EMBER(isLightBackdrop = false),
    GLACIER_MORNING(isLightBackdrop = true),
    NORDIC_DUNE(isLightBackdrop = true),
    PASTEL_SILK(isLightBackdrop = true),
    SYSTEM_WALLPAPER(isLightBackdrop = false),
    CUSTOM_IMAGE(isLightBackdrop = false);

    companion object {
        val curatedPresets: List<WallpaperStyle> = listOf(
            BOREALIS_TWILIGHT,
            SOLAR_FLARE,
            IVORY_MIST,
            AURA_FLOW,
            MIDNIGHT_AURORA,
            GLACIER_MORNING,
            IRIDESCENT_STRATA,
            OBSIDIAN_EMBER,
            NORDIC_DUNE,
            NORDIC_PINE,
            SLATE_HORIZON,
            PASTEL_SILK,
        )
    }
}

@Serializable
enum class HomeLayoutStyle {
    CLASSIC_GRID,
    THUMB_REACH,
    FOCUS_LIST,
}

@Serializable
enum class IconVisualStyle {
    ORIGINAL,
    MONOCHROME,
    LIQUID_GLASS,
}

@Serializable
enum class FolderCoverStyle {
    GRID_3X3,
    LARGE_2X2,
    COVER_FIRST_APP,
}

@Serializable
enum class LauncherStylePreset(
    val wallpaperStyle: WallpaperStyle,
    val homeLayoutStyle: HomeLayoutStyle,
    val iconVisualStyle: IconVisualStyle,
    val folderCoverStyle: FolderCoverStyle,
    val themeMode: ThemeMode,
    val showBottomSearchPill: Boolean,
    val depthEffectEnabled: Boolean,
    val wallpaperAdaptiveAccent: Boolean,
) {
    AURORA_FLAGSHIP(
        wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
        homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID,
        iconVisualStyle = IconVisualStyle.ORIGINAL,
        folderCoverStyle = FolderCoverStyle.GRID_3X3,
        themeMode = ThemeMode.SYSTEM,
        showBottomSearchPill = true,
        depthEffectEnabled = true,
        wallpaperAdaptiveAccent = true,
    ),
    SOLAR_THUMB(
        wallpaperStyle = WallpaperStyle.SOLAR_FLARE,
        homeLayoutStyle = HomeLayoutStyle.THUMB_REACH,
        iconVisualStyle = IconVisualStyle.LIQUID_GLASS,
        folderCoverStyle = FolderCoverStyle.LARGE_2X2,
        themeMode = ThemeMode.DARK,
        showBottomSearchPill = true,
        depthEffectEnabled = true,
        wallpaperAdaptiveAccent = true,
    ),
    CALM_FOCUS(
        wallpaperStyle = WallpaperStyle.AURA_FLOW,
        homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST,
        iconVisualStyle = IconVisualStyle.LIQUID_GLASS,
        folderCoverStyle = FolderCoverStyle.COVER_FIRST_APP,
        themeMode = ThemeMode.DARK,
        showBottomSearchPill = true,
        depthEffectEnabled = true,
        wallpaperAdaptiveAccent = true,
    ),
    DAYLIGHT_SILK(
        wallpaperStyle = WallpaperStyle.PASTEL_SILK,
        homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID,
        iconVisualStyle = IconVisualStyle.ORIGINAL,
        folderCoverStyle = FolderCoverStyle.GRID_3X3,
        themeMode = ThemeMode.LIGHT,
        showBottomSearchPill = true,
        depthEffectEnabled = true,
        wallpaperAdaptiveAccent = true,
    ),
    OBSIDIAN_MINIMAL(
        wallpaperStyle = WallpaperStyle.MIDNIGHT_AURORA,
        homeLayoutStyle = HomeLayoutStyle.THUMB_REACH,
        iconVisualStyle = IconVisualStyle.MONOCHROME,
        folderCoverStyle = FolderCoverStyle.COVER_FIRST_APP,
        themeMode = ThemeMode.DARK,
        showBottomSearchPill = true,
        depthEffectEnabled = true,
        wallpaperAdaptiveAccent = true,
    ),
}

@Serializable
enum class GridPreset(val columns: Int, val rows: Int) {
    GRID_4X5(4, 5),
    GRID_4X6(4, 6),
    GRID_5X5(5, 5),
    GRID_5X6(5, 6),
    TABLET_6X5(6, 5),
}

@Serializable
enum class IconShapeOption {
    SQUIRCLE,
    CIRCLE,
    ROUNDED_SQUARE,
}

@Serializable
enum class SwipeUpAction {
    APP_LIBRARY,
    SPOTLIGHT,
    NONE,
}

@Serializable
enum class SwipeDownAction {
    SPOTLIGHT,
    NOTIFICATION_SHADE,
    CONTROL_PANEL,
    NONE,
}

@Serializable
enum class DoubleTapAction {
    NONE,
    LOCK_SCREEN,
    SPOTLIGHT,
    CONTROL_PANEL,
    SETTINGS,
    APP_LIBRARY,
}

@Serializable
enum class AppSwipeActionType {
    NONE,
    OPEN_APP_INFO,
    OPEN_SPOTLIGHT,
    LAUNCH_APP,
}

@Serializable
data class PerAppSwipeAction(
    val type: AppSwipeActionType = AppSwipeActionType.NONE,
    val targetPackage: String? = null,
    val targetActivity: String? = null,
    val targetUserSerial: Long = 0L,
) {
    fun targetComponentKey(): ComponentKey? {
        val pkg = targetPackage?.takeIf { it.isNotBlank() } ?: return null
        val cls = targetActivity?.takeIf { it.isNotBlank() } ?: return null
        return ComponentKey(pkg, cls, targetUserSerial)
    }
}

@Serializable
data class LauncherSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val glassIntensity: GlassIntensity = GlassIntensity.AUTO,
    val wallpaperStyle: WallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
    val customWallpaperPath: String? = null,
    val gridPreset: GridPreset = GridPreset.GRID_4X6,
    val adaptiveTabletGrid: Boolean = true,
    val iconSizeDp: Int = 60,
    val showIconLabels: Boolean = true,
    val iconShape: IconShapeOption = IconShapeOption.SQUIRCLE,
    val monochromeIcons: Boolean = false,
    val selectedIconPackPackage: String? = null,
    val dockSlots: Int = 4,
    val showAppLibraryPage: Boolean = true,
    val swipeDownSpotlightEnabled: Boolean = true,
    val topRightControlPanelEnabled: Boolean = true,
    val swipeUpAction: SwipeUpAction = SwipeUpAction.APP_LIBRARY,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.NONE,
    val autoReflowGrid: Boolean = false,
    val hiddenPageIds: Set<Long> = emptySet(),
    val showSmartHeaderOnPage1: Boolean = true,
    val includeSettingsInSearch: Boolean = false,
    val includeContactsInSearch: Boolean = false,
    val saveSearchHistory: Boolean = false,
    val notificationBadgesEnabled: Boolean = false,
    val biometricAppLockEnabled: Boolean = false,
    val lightModeForced: Boolean = false,
    val reduceMotionOverride: Boolean? = null,
    val desktopLocked: Boolean = false,
    val potatoModeEnabled: Boolean = false,
    val wallpaperDimAlpha: Float = 0f,
    val customWallpaperIsLight: Boolean = false,
    val wallpaperParallaxEnabled: Boolean = true,
    val depthEffectEnabled: Boolean = true,
    val depthTiltParallaxEnabled: Boolean = true,
    val contextualRecommendationsEnabled: Boolean = true,
    val perAppSwipeUpActions: Map<String, PerAppSwipeAction> = emptyMap(),
    val swipeDownAction: SwipeDownAction? = null,
    val showDock: Boolean = true,
    val showDockLabels: Boolean = false,
    val hideStatusBarOnHome: Boolean = false,
    val autoAddNewAppsToHome: Boolean = true,
    val defaultHomePageId: Long? = null,
    val customAppLabels: Map<String, String> = emptyMap(),
    val homeLayoutStyle: HomeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID,
    val iconVisualStyle: IconVisualStyle? = null,
    val folderCoverStyle: FolderCoverStyle = FolderCoverStyle.GRID_3X3,
    val showBottomSearchPill: Boolean = false,
    val wallpaperAdaptiveAccent: Boolean = true,
    val quickNotes: List<QuickNoteItem> = emptyList(),
    val worldClockZones: List<String> = emptyList(),
    val countdownWidget: CountdownWidgetConfig = CountdownWidgetConfig(),
    val photoWidget: PhotoWidgetConfig = PhotoWidgetConfig(),
) {
    fun effectiveIconVisualStyle(): IconVisualStyle =
        iconVisualStyle ?: if (monochromeIcons) IconVisualStyle.MONOCHROME else IconVisualStyle.ORIGINAL

    fun applyStylePreset(preset: LauncherStylePreset): LauncherSettings = copy(
        wallpaperStyle = preset.wallpaperStyle,
        homeLayoutStyle = preset.homeLayoutStyle,
        iconVisualStyle = preset.iconVisualStyle,
        monochromeIcons = preset.iconVisualStyle == IconVisualStyle.MONOCHROME,
        folderCoverStyle = preset.folderCoverStyle,
        themeMode = preset.themeMode,
        showBottomSearchPill = preset.showBottomSearchPill,
        depthEffectEnabled = preset.depthEffectEnabled,
        wallpaperAdaptiveAccent = preset.wallpaperAdaptiveAccent,
    )

    fun matchingStylePreset(): LauncherStylePreset? {
        val resolvedIconVisualStyle = effectiveIconVisualStyle()
        return LauncherStylePreset.entries.firstOrNull { preset ->
            wallpaperStyle == preset.wallpaperStyle &&
                homeLayoutStyle == preset.homeLayoutStyle &&
                resolvedIconVisualStyle == preset.iconVisualStyle &&
                folderCoverStyle == preset.folderCoverStyle &&
                showBottomSearchPill == preset.showBottomSearchPill
        }
    }

    fun effectiveSwipeDownAction(): SwipeDownAction =
        swipeDownAction ?: if (swipeDownSpotlightEnabled) SwipeDownAction.SPOTLIGHT else SwipeDownAction.NONE

    fun effectiveAppLabel(key: ComponentKey, fallbackLabel: String): String =
        customAppLabels[key.asCompactKey()]?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackLabel

    fun effectiveAppLabel(app: AppEntry): String = effectiveAppLabel(app.key, app.label)
    fun effectiveGridSpec(isTabletViewport: Boolean): GridSpec {
        val preset = if (isTabletViewport && adaptiveTabletGrid && gridPreset == GridPreset.GRID_4X6) {
            GridPreset.TABLET_6X5
        } else {
            gridPreset
        }
        val effectiveDock = if (isTabletViewport) maxOf(dockSlots, 5) else dockSlots
        return GridSpec(
            columns = preset.columns,
            rows = preset.rows,
            dockSlots = effectiveDock.coerceIn(4, 6),
        )
    }

    fun resolveGlassTier(
        sdkInt: Int,
        isLowRamDevice: Boolean,
        isPowerSaveMode: Boolean,
        isLiveWallpaperActive: Boolean,
    ): GlassTier {
        val liveWallpaperBlocksBlur = isLiveWallpaperActive && wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER
        if (potatoModeEnabled || lightModeForced || glassIntensity == GlassIntensity.OFF || isLowRamDevice || isPowerSaveMode || liveWallpaperBlocksBlur) {
            return GlassTier.TIER_C_SOLID
        }
        return when {
            sdkInt >= 33 && glassIntensity != GlassIntensity.LOW -> GlassTier.TIER_A_AGSL
            sdkInt >= 31 -> GlassTier.TIER_B_BLUR
            else -> GlassTier.TIER_C_SOLID
        }
    }

    /**
     * Resolves backdrop blur radius (dp) for modal overlays (Folder, Spotlight, ControlPanel, WidgetPicker).
     */
    fun resolveOverlayBlurDp(): Int {
        if (potatoModeEnabled || lightModeForced) return 0
        return when (glassIntensity) {
            GlassIntensity.OFF -> 0
            GlassIntensity.LOW -> 10
            GlassIntensity.MEDIUM -> 18
            GlassIntensity.AUTO -> 20
            GlassIntensity.HIGH -> 28
        }
    }

    /**
     * Resolves backdrop blur radius (dp) for the floating Home Dock surface.
     */
    fun resolveDockBlurDp(): Int {
        if (potatoModeEnabled || lightModeForced) return 0
        return when (glassIntensity) {
            GlassIntensity.OFF -> 0
            GlassIntensity.LOW -> 10
            GlassIntensity.MEDIUM -> 18
            GlassIntensity.AUTO -> 20
            GlassIntensity.HIGH -> 28
        }
    }

    /**
     * Determines whether status and navigation bar icons should be dark over the Home wallpaper.
     */
    fun resolveUseDarkStatusBarIcons(
        isLightTheme: Boolean,
        systemWallpaperIsLight: Boolean? = null,
        customWallpaperAvailable: Boolean = !customWallpaperPath.isNullOrBlank(),
    ): Boolean {
        if (wallpaperDimAlpha.coerceIn(0f, 0.55f) >= 0.45f) return false
        return when (wallpaperStyle) {
            WallpaperStyle.CUSTOM_IMAGE -> {
                if (customWallpaperAvailable) {
                    customWallpaperIsLight
                } else {
                    WallpaperStyle.BOREALIS_TWILIGHT.isLightBackdrop
                }
            }
            WallpaperStyle.SYSTEM_WALLPAPER -> systemWallpaperIsLight ?: isLightTheme
            else -> wallpaperStyle.isLightBackdrop
        }
    }

    /**
     * Returns the next wallpaper style when cycling in Edit Mode across all curated presets,
     * system wallpaper, and an active custom photo when present.
     */
    fun nextWallpaperStyleInCycle(hasValidCustomWallpaper: Boolean): WallpaperStyle {
        val cycle = buildList {
            addAll(WallpaperStyle.curatedPresets)
            add(WallpaperStyle.SYSTEM_WALLPAPER)
            if (hasValidCustomWallpaper) add(WallpaperStyle.CUSTOM_IMAGE)
        }
        val idx = cycle.indexOf(wallpaperStyle)
        return if (idx < 0) cycle.first() else cycle[(idx + 1) % cycle.size]
    }
}
