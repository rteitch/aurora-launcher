package app.aurora.launcher.feature.home

import kotlin.math.min

enum class DockPlacement {
    BOTTOM,
    END,
}

enum class SmartGlanceLayoutMode {
    STACKED,
    COMPACT_ROW,
}

data class HomeDockMetrics(
    val placement: DockPlacement,
    val iconSizeDp: Float,
    val containerPaddingHorizontalDp: Float,
    val containerPaddingVerticalDp: Float,
    val workspaceReserveBottomDp: Float,
    val workspaceReserveEndDp: Float,
)

data class HomeGridCellMetrics(
    val cellWidthDp: Float,
    val cellHeightDp: Float,
    val iconSizeDp: Float,
    val showLabels: Boolean,
    val smartGlanceMode: SmartGlanceLayoutMode,
    val hoverHaloSizeDp: Float,
)

object HomeLayoutMetricsCalculator {
    private const val TILE_HORIZONTAL_PAD_DP = 4f
    private const val TILE_VERTICAL_PAD_DP = 4f
    private const val COMPACT_ROW_VERTICAL_BREATHING_DP = 8f
    private const val LABEL_BASE_LINE_HEIGHT_DP = 14f
    private const val LABEL_SCRIM_VERTICAL_PAD_DP = 2f
    private const val MIN_ICON_WITH_LABEL_DP = 36f
    private const val MIN_ICON_DP = 24f

    fun computeDockMetrics(
        safeWidthDp: Float,
        safeHeightDp: Float,
        preferredIconSizeDp: Int,
        dockSlotCount: Int,
        isTabletViewport: Boolean,
        isLandscapeCompactHeight: Boolean,
    ): HomeDockMetrics {
        val slots = dockSlotCount.coerceIn(1, 6)
        if (isLandscapeCompactHeight) {
            val containerPadH = 10f
            val containerPadV = 14f
            val slotGap = 4f
            val availableDockHeight = (safeHeightDp - 16f).coerceAtLeast(160f)
            val maxVerticalIcon = (
                availableDockHeight -
                    containerPadV * 2f -
                    TILE_VERTICAL_PAD_DP * slots -
                    slotGap * (slots - 1)
                ) / slots
            val iconSize = min(
                preferredIconSizeDp.coerceIn(44, 52).toFloat(),
                maxVerticalIcon,
            ).coerceIn(32f, 52f)
            val dockWidth = iconSize + TILE_HORIZONTAL_PAD_DP + containerPadH * 2f
            return HomeDockMetrics(
                placement = DockPlacement.END,
                iconSizeDp = iconSize,
                containerPaddingHorizontalDp = containerPadH,
                containerPaddingVerticalDp = containerPadV,
                workspaceReserveBottomDp = 28f,
                workspaceReserveEndDp = dockWidth + 16f,
            )
        }

        val containerPadH = 8f
        val containerPadV = 10f
        val rawDockWidth = (safeWidthDp - 32f).coerceAtLeast(200f)
        val availableDockWidth = if (isTabletViewport) min(rawDockWidth, 520f) else rawDockWidth
        val maxHorizontalIcon = (
            availableDockWidth -
                containerPadH * 2f -
                TILE_HORIZONTAL_PAD_DP * slots
            ) / slots
        val iconSize = min(
            preferredIconSizeDp.coerceIn(52, 64).toFloat(),
            maxHorizontalIcon,
        ).coerceIn(36f, 64f)
        val dockHeight = iconSize + TILE_VERTICAL_PAD_DP + containerPadV * 2f
        val indicatorAndGaps = 38f
        return HomeDockMetrics(
            placement = DockPlacement.BOTTOM,
            iconSizeDp = iconSize,
            containerPaddingHorizontalDp = containerPadH,
            containerPaddingVerticalDp = containerPadV,
            workspaceReserveBottomDp = (dockHeight + indicatorAndGaps).coerceAtLeast(118f),
            workspaceReserveEndDp = 0f,
        )
    }

    fun computeGridCellMetrics(
        gridWidthDp: Float,
        gridHeightDp: Float,
        columns: Int,
        rows: Int,
        preferredIconSizeDp: Int,
        showLabelsRequested: Boolean,
        fontScale: Float = 1f,
    ): HomeGridCellMetrics {
        val safeCols = columns.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val cellWidth = (gridWidthDp / safeCols).coerceAtLeast(1f)
        val cellHeight = (gridHeightDp / safeRows).coerceAtLeast(1f)
        val clampedFontScale = fontScale.coerceIn(0.85f, 2.5f)
        val prefIcon = preferredIconSizeDp.coerceIn(52, 68).toFloat()

        val labelSpacer = if (cellHeight < 72f) 2f else 4f
        val labelReserve = LABEL_BASE_LINE_HEIGHT_DP * clampedFontScale +
            LABEL_SCRIM_VERTICAL_PAD_DP +
            labelSpacer

        val maxWidthBound = (cellWidth - TILE_HORIZONTAL_PAD_DP).coerceAtLeast(MIN_ICON_DP)
        val maxHeightWithoutLabel = (cellHeight - COMPACT_ROW_VERTICAL_BREATHING_DP).coerceAtLeast(MIN_ICON_DP)
        val maxHeightWithLabel = cellHeight - TILE_VERTICAL_PAD_DP - labelReserve

        val showLabels = showLabelsRequested && maxHeightWithLabel >= MIN_ICON_WITH_LABEL_DP
        val heightBound = if (showLabels) maxHeightWithLabel else maxHeightWithoutLabel
        val iconSize = min(prefIcon, min(maxWidthBound, heightBound)).coerceAtLeast(MIN_ICON_DP)

        val stackedThresholdDp = 26f + 40f * clampedFontScale
        val smartGlanceMode = if (cellHeight >= stackedThresholdDp) {
            SmartGlanceLayoutMode.STACKED
        } else {
            SmartGlanceLayoutMode.COMPACT_ROW
        }

        val maxCellAxis = min(cellWidth, cellHeight)
        val hoverHalo = min(iconSize + 14f, (maxCellAxis - 2f).coerceAtLeast(iconSize))
            .coerceAtLeast(iconSize)

        return HomeGridCellMetrics(
            cellWidthDp = cellWidth,
            cellHeightDp = cellHeight,
            iconSizeDp = iconSize,
            showLabels = showLabels,
            smartGlanceMode = smartGlanceMode,
            hoverHaloSizeDp = hoverHalo,
        )
    }
}
