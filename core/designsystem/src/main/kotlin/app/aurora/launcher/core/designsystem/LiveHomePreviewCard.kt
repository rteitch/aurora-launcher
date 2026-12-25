package app.aurora.launcher.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle

data class PreviewGridCounts(
    val columns: Int,
    val classicRows: Int,
)

fun shouldShowPreviewDock(
    homeLayoutStyle: HomeLayoutStyle,
    showDock: Boolean,
): Boolean = showDock && homeLayoutStyle != HomeLayoutStyle.FOCUS_LIST

fun shouldShowPreviewDock(settings: LauncherSettings): Boolean =
    shouldShowPreviewDock(
        homeLayoutStyle = settings.homeLayoutStyle,
        showDock = settings.showDock,
    )

fun shouldShowPreviewBottomSearchPill(
    homeLayoutStyle: HomeLayoutStyle,
    showBottomSearchPill: Boolean,
): Boolean = when (homeLayoutStyle) {
    HomeLayoutStyle.CLASSIC_GRID -> showBottomSearchPill
    HomeLayoutStyle.THUMB_REACH,
    HomeLayoutStyle.FOCUS_LIST,
    -> true
}

fun shouldShowPreviewBottomSearchPill(settings: LauncherSettings): Boolean =
    shouldShowPreviewBottomSearchPill(
        homeLayoutStyle = settings.homeLayoutStyle,
        showBottomSearchPill = settings.showBottomSearchPill,
    )

fun resolvePreviewGridCounts(
    gridPreset: GridPreset,
    compact: Boolean = false,
): PreviewGridCounts = PreviewGridCounts(
    columns = gridPreset.columns.coerceIn(4, 5),
    classicRows = if (!compact && gridPreset.rows >= 6) 3 else 2,
)

fun wallpaperStyleLabelRes(style: WallpaperStyle): Int = when (style) {
    WallpaperStyle.BOREALIS_TWILIGHT -> R.string.settings_wallpaper_borealis
    WallpaperStyle.SOLAR_FLARE -> R.string.wallpaper_style_solar_flare
    WallpaperStyle.MIDNIGHT_AURORA -> R.string.wallpaper_style_midnight_aurora
    WallpaperStyle.PASTEL_SILK -> R.string.wallpaper_style_pastel_silk
    WallpaperStyle.IVORY_MIST -> R.string.settings_wallpaper_ivory
    WallpaperStyle.SLATE_HORIZON -> R.string.settings_wallpaper_slate
    WallpaperStyle.GLACIER_MORNING -> R.string.settings_wallpaper_glacier_morning
    WallpaperStyle.NORDIC_PINE -> R.string.settings_wallpaper_nordic_pine
    WallpaperStyle.NORDIC_DUNE -> R.string.settings_wallpaper_nordic_dune
    WallpaperStyle.OBSIDIAN_EMBER -> R.string.settings_wallpaper_obsidian_ember
    WallpaperStyle.AURA_FLOW -> R.string.settings_wallpaper_aura_flow
    WallpaperStyle.IRIDESCENT_STRATA -> R.string.settings_wallpaper_iridescent_strata
    WallpaperStyle.SYSTEM_WALLPAPER -> R.string.settings_wallpaper_system
    WallpaperStyle.CUSTOM_IMAGE -> R.string.settings_wallpaper_pick_photo
}

fun homeLayoutLabelRes(style: HomeLayoutStyle): Int = when (style) {
    HomeLayoutStyle.CLASSIC_GRID -> R.string.settings_home_layout_classic
    HomeLayoutStyle.THUMB_REACH -> R.string.settings_home_layout_thumb_reach
    HomeLayoutStyle.FOCUS_LIST -> R.string.settings_home_layout_focus_list
}

fun iconVisualStyleLabelRes(style: IconVisualStyle): Int = when (style) {
    IconVisualStyle.ORIGINAL -> R.string.settings_icon_style_original
    IconVisualStyle.MONOCHROME -> R.string.settings_icon_style_monochrome
    IconVisualStyle.LIQUID_GLASS -> R.string.settings_icon_style_liquid_glass
}

fun folderCoverStyleLabelRes(style: FolderCoverStyle): Int = when (style) {
    FolderCoverStyle.GRID_3X3 -> R.string.settings_folder_style_grid_3x3
    FolderCoverStyle.LARGE_2X2 -> R.string.settings_folder_style_large_2x2
    FolderCoverStyle.COVER_FIRST_APP -> R.string.settings_folder_style_cover
}

fun themeModeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

internal fun resolveSystemWallpaperPreviewGradient(
    systemWallpaperColors: List<Int>,
    fallbackColors: List<Color>,
): List<Color> = when {
    systemWallpaperColors.size >= 2 -> systemWallpaperColors.map { argb -> Color(argb).copy(alpha = 1f) }
    systemWallpaperColors.size == 1 -> {
        val base = Color(systemWallpaperColors.first()).copy(alpha = 1f)
        listOf(
            lerp(base, Color.White, 0.14f),
            base,
            lerp(base, Color.Black, 0.22f),
        )
    }
    else -> fallbackColors
}

@Composable
fun LiveHomePreviewCard(
    settings: LauncherSettings,
    modifier: Modifier = Modifier,
    hasValidCustomWallpaper: Boolean = !settings.customWallpaperPath.isNullOrBlank(),
    title: String? = stringResource(R.string.settings_preview_title),
    caption: String? = null,
    compact: Boolean = false,
    showGridAndThemeSummary: Boolean = false,
    systemWallpaperColors: List<Int> = emptyList(),
    systemWallpaperIsLight: Boolean? = null,
) {
    val palette = AuroraTheme.palette
    val defaultPreviewTitle = stringResource(R.string.settings_preview_title)
    val previewCd = title ?: caption ?: defaultPreviewTitle
    val containerShape = remember { RoundedCornerShape(AuroraRadii.card) }
    val phoneWidth = if (compact) 90.dp else 114.dp
    val phoneHeight = if (compact) 156.dp else 204.dp
    val phoneShape = remember(compact) { RoundedCornerShape(if (compact) 16.dp else 20.dp) }
    val iconShape = remember(settings.iconShape) { resolveIconShape(settings.iconShape) }
    val visualStyle = settings.effectiveIconVisualStyle()
    val showPreviewDock = shouldShowPreviewDock(settings)
    val showBottomSearchPill = shouldShowPreviewBottomSearchPill(settings)
    val gridCounts = remember(settings.gridPreset, compact) {
        resolvePreviewGridCounts(gridPreset = settings.gridPreset, compact = compact)
    }
    val dockSlots = settings.dockSlots.coerceIn(4, 5)
    val dockIconSize = when {
        compact && dockSlots >= 5 -> 11.dp
        compact -> 12.dp
        dockSlots >= 5 -> 13.dp
        else -> 14.5.dp
    }
    val classicIconSize = when {
        compact && gridCounts.columns >= 5 -> 11.dp
        compact -> 12.5.dp
        gridCounts.columns >= 5 && gridCounts.classicRows >= 3 -> 12.5.dp
        gridCounts.columns >= 5 -> 13.5.dp
        gridCounts.classicRows >= 3 -> 14.5.dp
        else -> 16.dp
    }
    val thumbReachIconSize = when {
        compact && gridCounts.columns >= 5 -> 11.dp
        compact -> 12.dp
        gridCounts.columns >= 5 -> 13.dp
        else -> 15.dp
    }
    val searchPillHeight = if (compact) 9.dp else 11.dp
    val isLightBackdrop = settings.resolveUseDarkStatusBarIcons(
        isLightTheme = !palette.isDark,
        systemWallpaperIsLight = systemWallpaperIsLight,
        customWallpaperAvailable = hasValidCustomWallpaper,
    )
    val resolvedWallpaperStyle =
        if (settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !hasValidCustomWallpaper) {
            WallpaperStyle.BOREALIS_TWILIGHT
        } else {
            settings.wallpaperStyle
        }
    val wallpaperTextColor = if (isLightBackdrop) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val statusPillColor = if (isLightBackdrop) {
        Color(0xFF11161F).copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.34f)
    }
    val wallpaperTextShadow = remember(isLightBackdrop) {
        if (isLightBackdrop) {
            Shadow(color = Color(0xD9FFFFFF), offset = Offset(0f, 1f), blurRadius = 3f)
        } else {
            Shadow(color = Color(0xCC060A12), offset = Offset(0f, 1.5f), blurRadius = 4f)
        }
    }
    val sampleAppColors = remember {
        listOf(
            Color(0xFF2F80ED),
            Color(0xFF27AE60),
            Color(0xFFF2994A),
            Color(0xFF9B51E0),
            Color(0xFFEB5757),
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(if (compact) AuroraSpacing.xs else AuroraSpacing.sm),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (title != null || caption != null) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (title != null) {
                    Text(
                        text = title,
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurfaceSecondary,
                    )
                }
                if (caption != null) {
                    Text(
                        text = caption,
                        style = AuroraTypography.labelMedium,
                        color = palette.accent,
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(containerShape)
                .background(palette.surfaceVariant.copy(alpha = 0.45f))
                .border(1.dp, palette.outline.copy(alpha = 0.22f), containerShape)
                .padding(if (compact) 8.dp else 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(phoneWidth)
                    .height(phoneHeight)
                    .clip(phoneShape)
                    .border(
                        width = 1.5.dp,
                        color = palette.outline.copy(alpha = if (palette.isDark) 0.58f else 0.48f),
                        shape = phoneShape,
                    )
                    .clearAndSetSemantics { contentDescription = previewCd },
            ) {
                if (settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER) {
                    val systemGradientColors = remember(
                        systemWallpaperColors,
                        palette.surfaceVariant,
                        palette.accent,
                        palette.surface,
                    ) {
                        resolveSystemWallpaperPreviewGradient(
                            systemWallpaperColors = systemWallpaperColors,
                            fallbackColors = listOf(
                                palette.surfaceVariant,
                                palette.accent.copy(alpha = 0.28f),
                                palette.surface,
                            ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(colors = systemGradientColors),
                            ),
                    )
                    if (settings.wallpaperDimAlpha > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Color.Black.copy(
                                        alpha = settings.wallpaperDimAlpha.coerceIn(0f, 0.55f),
                                    ),
                                ),
                        )
                    }
                } else {
                    ProceduralWallpaperCanvas(
                        style = resolvedWallpaperStyle,
                        customWallpaperPath = if (hasValidCustomWallpaper) settings.customWallpaperPath else null,
                        potatoMode = settings.potatoModeEnabled,
                        dimAlpha = settings.wallpaperDimAlpha,
                        maxDecodeDimension = 480,
                        depthEffectEnabled = settings.depthEffectEnabled,
                        thumbnailMode = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = if (compact) 6.dp else 8.dp,
                            end = if (compact) 6.dp else 8.dp,
                            top = if (compact) 5.dp else 6.dp,
                            bottom = if (compact) 4.dp else 5.dp,
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (compact) 20.dp else 24.dp)
                            .height(if (compact) 3.dp else 3.5.dp)
                            .clip(CircleShape)
                            .background(statusPillColor),
                    )

                    when (settings.homeLayoutStyle) {
                        HomeLayoutStyle.CLASSIC_GRID -> {
                            if (settings.showSmartHeaderOnPage1) {
                                val glanceShape = remember(compact) {
                                    RoundedCornerShape(if (compact) 7.dp else 9.dp)
                                }
                                val glanceFill = if (isLightBackdrop) {
                                    Color(0xD9F6F5F0)
                                } else {
                                    Color(0xBF121824)
                                }
                                val glanceBorder = if (isLightBackdrop) {
                                    Color(0x2B11161F)
                                } else {
                                    Color(0x30FFFFFF)
                                }
                                val glanceText = if (isLightBackdrop) {
                                    Color(0xFF11161F)
                                } else {
                                    Color(0xFFF8FAFC)
                                }
                                val batteryPillFill = if (isLightBackdrop) {
                                    Color(0xCCEAE8E0)
                                } else {
                                    Color(0xB8141A24)
                                }
                                val batteryPillBorder = if (isLightBackdrop) {
                                    Color(0x2E11161F)
                                } else {
                                    Color(0x33FFFFFF)
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(glanceShape)
                                        .background(glanceFill)
                                        .border(0.75.dp, glanceBorder, glanceShape)
                                        .padding(
                                            horizontal = if (compact) 5.dp else 6.dp,
                                            vertical = if (compact) 3.dp else 4.dp,
                                        ),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = "08:30",
                                                style = AuroraTypography.titleSmall.copy(
                                                    fontSize = if (compact) 9.5.sp else 11.sp,
                                                    lineHeight = if (compact) 11.sp else 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = glanceText,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(if (compact) 10.dp else 14.dp)
                                                    .height(2.dp)
                                                    .clip(CircleShape)
                                                    .background(glanceText.copy(alpha = 0.48f)),
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(batteryPillFill)
                                                .border(0.5.dp, batteryPillBorder, CircleShape)
                                                .padding(
                                                    horizontal = if (compact) 3.dp else 4.dp,
                                                    vertical = if (compact) 1.5.dp else 2.dp,
                                                ),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(if (compact) 6.dp else 8.dp)
                                                    .height(if (compact) 3.5.dp else 4.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(if (isLightBackdrop) Color(0xFF1F7A3E) else Color(0xFF4ADE80)),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(if (compact) 7.dp else 9.dp)
                                                    .height(2.dp)
                                                    .clip(CircleShape)
                                                    .background(glanceText.copy(alpha = 0.72f)),
                                            )
                                        }
                                    }
                                    if (!showBottomSearchPill) {
                                        MiniPreviewSearchPill(
                                            isLightBackdrop = isLightBackdrop,
                                            pillHeight = searchPillHeight,
                                        )
                                    }
                                }
                            }

                            repeat(gridCounts.classicRows) { rowIndex ->
                                MiniPreviewIconGridRow(
                                    columnCount = gridCounts.columns,
                                    colors = sampleAppColors,
                                    startIndex = rowIndex * 2,
                                    includeFolderAtEnd = rowIndex == gridCounts.classicRows - 1,
                                    coverStyle = settings.folderCoverStyle,
                                    iconShape = iconShape,
                                    visualStyle = visualStyle,
                                    isLightBackdrop = isLightBackdrop,
                                    showLabels = settings.showIconLabels,
                                    wallpaperTextColor = wallpaperTextColor,
                                    iconSize = classicIconSize,
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            if (showBottomSearchPill) {
                                MiniPreviewSearchPill(
                                    isLightBackdrop = isLightBackdrop,
                                    pillHeight = searchPillHeight,
                                )
                            }
                            if (showPreviewDock) {
                                MiniPreviewDock(
                                    slots = dockSlots,
                                    colors = sampleAppColors,
                                    iconShape = iconShape,
                                    visualStyle = visualStyle,
                                    isLightBackdrop = isLightBackdrop,
                                    iconSize = dockIconSize,
                                )
                            }
                        }

                        HomeLayoutStyle.THUMB_REACH -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (compact) 38.dp else 54.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(if (compact) 22.dp else 28.dp)
                                            .height(2.5.dp)
                                            .clip(CircleShape)
                                            .background(wallpaperTextColor.copy(alpha = 0.72f)),
                                    )
                                    Text(
                                        text = "08:30",
                                        style = AuroraTypography.headlineMedium.copy(
                                            fontSize = if (compact) 17.sp else 22.sp,
                                            lineHeight = if (compact) 19.sp else 24.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            shadow = wallpaperTextShadow,
                                        ),
                                        color = wallpaperTextColor,
                                    )
                                }
                                if (settings.depthEffectEnabled && !settings.potatoModeEnabled) {
                                    ProceduralWallpaperForegroundDepthLayer(
                                        style = resolvedWallpaperStyle,
                                        potatoMode = false,
                                        prominentDepthCrest = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            MiniPreviewIconGridRow(
                                columnCount = gridCounts.columns,
                                colors = sampleAppColors,
                                startIndex = 0,
                                includeFolderAtEnd = false,
                                coverStyle = settings.folderCoverStyle,
                                iconShape = iconShape,
                                visualStyle = visualStyle,
                                isLightBackdrop = isLightBackdrop,
                                showLabels = settings.showIconLabels,
                                wallpaperTextColor = wallpaperTextColor,
                                iconSize = thumbReachIconSize,
                            )
                            MiniPreviewIconGridRow(
                                columnCount = gridCounts.columns,
                                colors = sampleAppColors,
                                startIndex = 2,
                                includeFolderAtEnd = true,
                                coverStyle = settings.folderCoverStyle,
                                iconShape = iconShape,
                                visualStyle = visualStyle,
                                isLightBackdrop = isLightBackdrop,
                                showLabels = settings.showIconLabels,
                                wallpaperTextColor = wallpaperTextColor,
                                iconSize = thumbReachIconSize,
                            )

                            MiniPreviewSearchPill(
                                isLightBackdrop = isLightBackdrop,
                                pillHeight = searchPillHeight,
                            )

                            if (showPreviewDock) {
                                MiniPreviewDock(
                                    slots = dockSlots,
                                    colors = sampleAppColors,
                                    iconShape = iconShape,
                                    visualStyle = visualStyle,
                                    isLightBackdrop = isLightBackdrop,
                                    iconSize = dockIconSize,
                                )
                            }
                        }

                        HomeLayoutStyle.FOCUS_LIST -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (compact) 32.dp else 42.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(if (compact) 20.dp else 24.dp)
                                            .height(2.5.dp)
                                            .clip(CircleShape)
                                            .background(wallpaperTextColor.copy(alpha = 0.70f)),
                                    )
                                    Text(
                                        text = "08:30",
                                        style = AuroraTypography.titleLarge.copy(
                                            fontSize = if (compact) 15.sp else 18.sp,
                                            lineHeight = if (compact) 17.sp else 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            shadow = wallpaperTextShadow,
                                        ),
                                        color = wallpaperTextColor,
                                    )
                                }
                                if (settings.depthEffectEnabled && !settings.potatoModeEnabled) {
                                    ProceduralWallpaperForegroundDepthLayer(
                                        style = resolvedWallpaperStyle,
                                        potatoMode = false,
                                        prominentDepthCrest = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            val focusIconSize = if (compact) 11.5.dp else 14.dp
                            val focusLabelSize = if (compact) 7.5.sp else 9.sp
                            Column(
                                verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 5.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                listOf(
                                    "Mail" to sampleAppColors[0],
                                    "Notes" to sampleAppColors[1],
                                    "Maps" to sampleAppColors[2],
                                ).forEach { (previewLabel, tint) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
                                    ) {
                                        MiniPreviewAppIcon(
                                            accentColor = tint,
                                            iconShape = iconShape,
                                            visualStyle = visualStyle,
                                            isLightBackdrop = isLightBackdrop,
                                            size = focusIconSize,
                                        )
                                        Text(
                                            text = previewLabel,
                                            style = AuroraTypography.labelSmall.copy(
                                                fontSize = focusLabelSize,
                                                lineHeight = focusLabelSize,
                                                fontWeight = FontWeight.Medium,
                                                shadow = wallpaperTextShadow,
                                            ),
                                            color = wallpaperTextColor.copy(alpha = 0.92f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
                                ) {
                                    MiniPreviewFolderTile(
                                        coverStyle = settings.folderCoverStyle,
                                        iconShape = iconShape,
                                        visualStyle = visualStyle,
                                        isLightBackdrop = isLightBackdrop,
                                        size = focusIconSize,
                                    )
                                    Text(
                                        text = "Work",
                                        style = AuroraTypography.labelSmall.copy(
                                            fontSize = focusLabelSize,
                                            lineHeight = focusLabelSize,
                                            fontWeight = FontWeight.Medium,
                                            shadow = wallpaperTextShadow,
                                        ),
                                        color = wallpaperTextColor.copy(alpha = 0.92f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            MiniPreviewSearchPill(
                                isLightBackdrop = isLightBackdrop,
                                pillHeight = searchPillHeight,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(if (compact) 22.dp else 28.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(wallpaperTextColor.copy(alpha = 0.45f)),
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 10.dp),
                modifier = Modifier.weight(1f),
            ) {
                LivePreviewSummaryItem(
                    label = stringResource(R.string.settings_wallpaper_label),
                    value = stringResource(wallpaperStyleLabelRes(settings.wallpaperStyle)),
                )
                LivePreviewSummaryItem(
                    label = stringResource(R.string.settings_home_layout_title),
                    value = stringResource(homeLayoutLabelRes(settings.homeLayoutStyle)),
                )
                if (showGridAndThemeSummary) {
                    LivePreviewSummaryItem(
                        label = stringResource(R.string.onboarding_theme_label),
                        value = stringResource(themeModeLabelRes(settings.themeMode)),
                    )
                    LivePreviewSummaryItem(
                        label = stringResource(R.string.onboarding_grid_label),
                        value = "${settings.gridPreset.columns} x ${settings.gridPreset.rows}",
                    )
                } else {
                    LivePreviewSummaryItem(
                        label = stringResource(R.string.settings_icon_style_title),
                        value = stringResource(iconVisualStyleLabelRes(visualStyle)),
                    )
                    LivePreviewSummaryItem(
                        label = stringResource(R.string.settings_folder_style_title),
                        value = stringResource(folderCoverStyleLabelRes(settings.folderCoverStyle)),
                    )
                }
            }
        }
    }
}

@Composable
private fun LivePreviewSummaryItem(
    label: String,
    value: String,
) {
    val palette = AuroraTheme.palette
    Column(
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = AuroraTypography.labelSmall,
            color = palette.onSurfaceSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = AuroraTypography.titleSmall,
            color = palette.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniPreviewIconGridRow(
    columnCount: Int,
    colors: List<Color>,
    startIndex: Int,
    includeFolderAtEnd: Boolean,
    coverStyle: FolderCoverStyle,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    showLabels: Boolean,
    wallpaperTextColor: Color,
    iconSize: Dp,
) {
    val clampedCols = columnCount.coerceIn(4, 5)
    val appCount = if (includeFolderAtEnd) clampedCols - 1 else clampedCols
    val labelBarWidth = if (iconSize <= 13.dp) 10.dp else 12.dp
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (i in 0 until appCount) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MiniPreviewAppIcon(
                    accentColor = colors[(startIndex + i) % colors.size],
                    iconShape = iconShape,
                    visualStyle = visualStyle,
                    isLightBackdrop = isLightBackdrop,
                    size = iconSize,
                )
                if (showLabels) {
                    Box(
                        modifier = Modifier
                            .width(labelBarWidth)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(wallpaperTextColor.copy(alpha = 0.72f)),
                    )
                }
            }
        }
        if (includeFolderAtEnd) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MiniPreviewFolderTile(
                    coverStyle = coverStyle,
                    iconShape = iconShape,
                    visualStyle = visualStyle,
                    isLightBackdrop = isLightBackdrop,
                    size = iconSize,
                )
                if (showLabels) {
                    Box(
                        modifier = Modifier
                            .width(labelBarWidth)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(wallpaperTextColor.copy(alpha = 0.72f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPreviewAppIcon(
    accentColor: Color,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    size: Dp,
) {
    val palette = AuroraTheme.palette
    val coreColor = when (visualStyle) {
        IconVisualStyle.ORIGINAL -> accentColor
        IconVisualStyle.MONOCHROME -> if (isLightBackdrop) Color(0xFF334155) else Color(0xFFDDE5F0)
        IconVisualStyle.LIQUID_GLASS -> lerp(accentColor, palette.accent, 0.25f)
    }
    val isLiquidGlass = visualStyle == IconVisualStyle.LIQUID_GLASS
    val glassFillBrush = if (isLiquidGlass) {
        remember(palette.glassFill, palette.accent, palette.surface) {
            Brush.linearGradient(
                0f to lerp(palette.glassFill, palette.accent, 0.24f).copy(alpha = 0.56f),
                1f to lerp(palette.glassFill, palette.surface, 0.20f).copy(alpha = 0.42f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
    } else {
        null
    }
    val glassBorderBrush = if (isLiquidGlass) {
        remember(palette.accent) {
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.88f),
                1f to palette.accent.copy(alpha = 0.56f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
    } else {
        null
    }
    val glassSheenBrush = if (isLiquidGlass) {
        remember(palette.accent) {
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.36f),
                0.45f to Color.White.copy(alpha = 0.08f),
                0.65f to Color.Transparent,
                1f to palette.accent.copy(alpha = 0.22f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
    } else {
        null
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(iconShape)
            .then(
                if (glassFillBrush != null && glassBorderBrush != null) {
                    Modifier
                        .background(glassFillBrush)
                        .border(
                            width = 1.dp,
                            brush = glassBorderBrush,
                            shape = iconShape,
                        )
                } else {
                    Modifier
                        .background(coreColor)
                        .border(0.5.dp, Color.White.copy(alpha = 0.28f), iconShape)
                },
            ),
    ) {
        if (glassSheenBrush != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.76f)
                    .clip(iconShape)
                    .background(coreColor.copy(alpha = 0.86f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(glassSheenBrush),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.42f)
                    .clip(CircleShape)
                    .background(
                        if (visualStyle == IconVisualStyle.MONOCHROME) {
                            if (isLightBackdrop) Color.White.copy(alpha = 0.82f) else Color(0xFF0F172A).copy(alpha = 0.72f)
                        } else {
                            Color.White.copy(alpha = 0.82f)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun MiniPreviewFolderTile(
    coverStyle: FolderCoverStyle,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    size: Dp,
) {
    val palette = AuroraTheme.palette
    val isLiquidGlass = visualStyle == IconVisualStyle.LIQUID_GLASS
    val isMonochrome = visualStyle == IconVisualStyle.MONOCHROME
    val containerBg = when {
        isLiquidGlass -> lerp(palette.glassFill, palette.accent, 0.20f).copy(alpha = 0.56f)
        isLightBackdrop -> Color.White.copy(alpha = 0.68f)
        else -> Color(0xFF161D29).copy(alpha = 0.72f)
    }
    val dotTintPrimary = when {
        isMonochrome -> if (isLightBackdrop) Color(0xFF334155) else Color(0xFFDDE5F0)
        else -> Color(0xFF38BDF8)
    }
    val dotTintSecondary = when {
        isMonochrome -> if (isLightBackdrop) Color(0xFF64748B) else Color(0xFF94A3B8)
        else -> Color(0xFFF59E0B)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(iconShape)
            .background(containerBg)
            .border(
                width = if (isLiquidGlass) 1.dp else 0.6.dp,
                color = if (isLiquidGlass) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.35f),
                shape = iconShape,
            )
            .padding(if (size <= 13.dp) 2.dp else 2.5.dp),
    ) {
        when (coverStyle) {
            FolderCoverStyle.GRID_3X3 -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    repeat(3) { r ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            repeat(3) { c ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(if ((r + c) % 2 == 0) dotTintPrimary else dotTintSecondary),
                                )
                            }
                        }
                    }
                }
            }
            FolderCoverStyle.LARGE_2X2 -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.5.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    repeat(2) { r ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            repeat(2) { c ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if ((r + c) % 2 == 0) dotTintPrimary else dotTintSecondary),
                                )
                            }
                        }
                    }
                }
            }
            FolderCoverStyle.COVER_FIRST_APP -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.75f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.65f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 2.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(dotTintPrimary),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(if (size <= 13.dp) 4.dp else 5.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }
        }
        if (isLiquidGlass) {
            val folderGlassSheenBrush = remember(palette.accent) {
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.30f),
                    0.55f to Color.Transparent,
                    1f to palette.accent.copy(alpha = 0.20f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(folderGlassSheenBrush),
            )
        }
    }
}

@Composable
private fun MiniPreviewSearchPill(
    isLightBackdrop: Boolean,
    pillHeight: Dp = 11.dp,
) {
    val pillBg = if (isLightBackdrop) {
        Color(0xE6F6F5F0)
    } else {
        Color(0xCC141C2B)
    }
    val contentTint = if (isLightBackdrop) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val pillShape = remember { RoundedCornerShape(6.dp) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(pillHeight)
            .clip(pillShape)
            .background(pillBg)
            .border(0.6.dp, Color.White.copy(alpha = 0.34f), pillShape)
            .padding(horizontal = 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (pillHeight <= 9.dp) 3.5.dp else 4.dp)
                .clip(CircleShape)
                .background(contentTint.copy(alpha = 0.78f)),
        )
        Box(
            modifier = Modifier
                .width(if (pillHeight <= 9.dp) 30.dp else 38.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(contentTint.copy(alpha = 0.44f)),
        )
    }
}

@Composable
private fun MiniPreviewDock(
    slots: Int,
    colors: List<Color>,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    iconSize: Dp = 14.5.dp,
) {
    val dockShape = remember { RoundedCornerShape(10.dp) }
    val dockBg = if (isLightBackdrop) {
        Color(0xCCF6F5F0)
    } else {
        Color(0xB8141C2B)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(dockBg)
            .border(0.75.dp, Color.White.copy(alpha = 0.36f), dockShape)
            .padding(horizontal = 4.dp, vertical = 3.5.dp),
    ) {
        for (i in 0 until slots) {
            MiniPreviewAppIcon(
                accentColor = colors[i % colors.size],
                iconShape = iconShape,
                visualStyle = visualStyle,
                isLightBackdrop = isLightBackdrop,
                size = iconSize,
            )
        }
    }
}
