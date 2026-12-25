package app.aurora.launcher.feature.home

import app.aurora.launcher.core.designsystem.WallpaperLabelBackdropMode
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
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

data class ThumbReachLayoutMetrics(
    val headerHeightDp: Float,
    val lowerZoneHeightDp: Float,
    val gridRowsUsed: Int,
    val topBreathingOffsetDp: Float,
    val cellMetrics: HomeGridCellMetrics,
)

data class FocusListAlphabetSection(
    val letter: String,
    val apps: List<AppEntry>,
    val listItemIndex: Int,
)

data class FocusListAlphabetIndex(
    val sections: List<FocusListAlphabetSection>,
    val sectionIndexByLetter: Map<String, Int>,
)

object HomeLayoutMetricsCalculator {
    const val WIDE_TABLET_MIN_WIDTH_DP = 960f
    const val TABLET_GRID_MAX_WIDTH_DP = 960f
    const val TABLET_SMART_GLANCE_MAX_WIDTH_DP = 860f
    const val TABLET_DOCK_MAX_WIDTH_DP = 620f
    const val BOTTOM_SEARCH_PILL_HEIGHT_DP = 48f
    const val BOTTOM_SEARCH_PILL_RESERVE_DP = 58f
    const val BOTTOM_SEARCH_PILL_MAX_WIDTH_DP = 520f
    const val PAGE_INDICATOR_VISUAL_HEIGHT_DP = 18f
    const val PAGE_INDICATOR_TOUCH_HEIGHT_DP = 44f
    const val PAGE_INDICATOR_AND_GAPS_RESERVE_DP = 62f
    const val EDIT_BOTTOM_BAR_HEIGHT_DP = 56f
    const val EDIT_BOTTOM_BAR_RESERVE_DP = 66f
    const val LANDSCAPE_CELL_MAX_WIDTH_DP = 148
    const val LANDSCAPE_MIN_GRID_WIDTH_DP = 360
    const val FOCUS_LIST_MAX_WIDTH_DP = 560f
    const val THUMB_REACH_HEADER_RATIO = 0.31f
    const val PINCH_TO_EDIT_PAGES_ZOOM_THRESHOLD = 0.84f

    val FOCUS_LIST_ALPHABET_LETTERS: List<String> = ('A'..'Z').map { it.toString() } + "#"

    private val FOCUS_LIST_COMPACT_LETTERS: List<String> = listOf(
        "A", "C", "E", "G", "I", "K", "M", "O", "Q", "S", "U", "W", "Y", "#",
    )

    private const val TILE_HORIZONTAL_PAD_DP = 4f
    private const val TILE_VERTICAL_PAD_DP = 4f
    private const val COMPACT_ROW_VERTICAL_BREATHING_DP = 8f
    private const val LABEL_BASE_LINE_HEIGHT_DP = 14f
    private const val LABEL_SCRIM_VERTICAL_PAD_DP = 2f
    private const val MIN_ICON_WITH_LABEL_DP = 36f
    private const val MIN_ICON_DP = 24f

    fun computeWorkspaceGridMaxWidthDp(availableWidthDp: Float): Float =
        if (availableWidthDp >= WIDE_TABLET_MIN_WIDTH_DP) {
            TABLET_GRID_MAX_WIDTH_DP
        } else {
            availableWidthDp.coerceAtLeast(1f)
        }

    fun resolveLandscapeDesktopMaxWidthDp(
        screenWidthDp: Int,
        columns: Int,
    ): Int {
        val safeAvailableWidth = screenWidthDp.coerceAtLeast(1)
        val safeColumns = columns.coerceAtLeast(1)
        val proportionalWidth = safeColumns * LANDSCAPE_CELL_MAX_WIDTH_DP
        val minFloor = min(safeAvailableWidth, LANDSCAPE_MIN_GRID_WIDTH_DP)
        val maxCeiling = min(safeAvailableWidth, TABLET_GRID_MAX_WIDTH_DP.toInt())
        return proportionalWidth.coerceIn(minFloor, maxCeiling)
    }

    fun shouldShowEditChrome(
        isEditMode: Boolean,
        showPageManagement: Boolean,
    ): Boolean = isEditMode && !showPageManagement

    fun shouldTriggerPinchToEditPages(
        cumulativeZoom: Float,
        isEditMode: Boolean,
        hasOpenOverlay: Boolean,
    ): Boolean = !isEditMode &&
        !hasOpenOverlay &&
        cumulativeZoom.isFinite() &&
        cumulativeZoom > 0f &&
        cumulativeZoom <= PINCH_TO_EDIT_PAGES_ZOOM_THRESHOLD

    fun resolveSmartGlanceDateSkeleton(
        availableWidthDp: Float,
        isCompactRow: Boolean,
    ): String = if (availableWidthDp < 440f || (isCompactRow && availableWidthDp < 600f)) {
        "EEEMMMd"
    } else {
        "EEEEdMMMM"
    }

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
            val containerPadV = 12f
            val slotGap = 4f
            val availableDockHeight = (safeHeightDp - 24f).coerceAtLeast(160f)
            val maxVerticalIcon = (
                availableDockHeight -
                    containerPadV * 2f -
                    TILE_VERTICAL_PAD_DP * slots -
                    slotGap * (slots - 1)
                ) / slots
            val iconSize = min(
                preferredIconSizeDp.coerceIn(40, 48).toFloat(),
                maxVerticalIcon,
            ).coerceIn(32f, 48f)
            val dockWidth = iconSize + TILE_HORIZONTAL_PAD_DP + containerPadH * 2f
            return HomeDockMetrics(
                placement = DockPlacement.END,
                iconSizeDp = iconSize,
                containerPaddingHorizontalDp = containerPadH,
                containerPaddingVerticalDp = containerPadV,
                workspaceReserveBottomDp = 34f,
                workspaceReserveEndDp = dockWidth + 16f,
            )
        }

        val isSpaciousTablet = isTabletViewport &&
            safeWidthDp >= WIDE_TABLET_MIN_WIDTH_DP &&
            safeHeightDp >= 640f
        val containerPadH = if (isSpaciousTablet) 12f else 8f
        val containerPadV = 10f
        val rawDockWidth = (safeWidthDp - 32f).coerceAtLeast(200f)
        val availableDockWidth = if (isTabletViewport) min(rawDockWidth, TABLET_DOCK_MAX_WIDTH_DP) else rawDockWidth
        val maxHorizontalIcon = (
            availableDockWidth -
                containerPadH * 2f -
                TILE_HORIZONTAL_PAD_DP * slots
            ) / slots
        val targetPreferredIcon = if (isSpaciousTablet) {
            (preferredIconSizeDp + 4).coerceIn(56, 68).toFloat()
        } else {
            preferredIconSizeDp.coerceIn(52, 64).toFloat()
        }
        val iconSize = min(
            targetPreferredIcon,
            maxHorizontalIcon,
        ).coerceIn(36f, 68f)
        val dockHeight = iconSize + TILE_VERTICAL_PAD_DP + containerPadV * 2f
        val indicatorAndGaps = PAGE_INDICATOR_AND_GAPS_RESERVE_DP
        return HomeDockMetrics(
            placement = DockPlacement.BOTTOM,
            iconSizeDp = iconSize,
            containerPaddingHorizontalDp = containerPadH,
            containerPaddingVerticalDp = containerPadV,
            workspaceReserveBottomDp = (dockHeight + indicatorAndGaps).coerceAtLeast(126f),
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
        isTabletViewport: Boolean = false,
    ): HomeGridCellMetrics {
        val safeCols = columns.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val cellWidth = (gridWidthDp / safeCols).coerceAtLeast(1f)
        val cellHeight = (gridHeightDp / safeRows).coerceAtLeast(1f)
        val clampedFontScale = fontScale.coerceIn(0.85f, 2.5f)
        val prefIcon = if (isTabletViewport && cellWidth >= 120f && cellHeight >= 100f) {
            (preferredIconSizeDp + 4).coerceIn(56, 68).toFloat()
        } else {
            preferredIconSizeDp.coerceIn(52, 68).toFloat()
        }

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

    fun resolveEffectivePageLayoutStyle(
        requestedStyle: HomeLayoutStyle,
        pageIndex: Int,
        isEditMode: Boolean,
        isLandscapeCompactHeight: Boolean,
    ): HomeLayoutStyle {
        if (pageIndex != 0 || isEditMode || isLandscapeCompactHeight) {
            return HomeLayoutStyle.CLASSIC_GRID
        }
        return requestedStyle
    }

    fun shouldShowBottomSearchPill(
        layoutStyle: HomeLayoutStyle,
        showBottomSearchPillSetting: Boolean,
        isEditMode: Boolean,
        isLandscapeCompactHeight: Boolean,
    ): Boolean {
        if (isEditMode || isLandscapeCompactHeight) return false
        return when (layoutStyle) {
            HomeLayoutStyle.CLASSIC_GRID -> showBottomSearchPillSetting
            HomeLayoutStyle.THUMB_REACH,
            HomeLayoutStyle.FOCUS_LIST,
            -> true
        }
    }

    fun shouldShowHomePageIndicator(
        pageCount: Int,
        homeLayoutStyle: HomeLayoutStyle,
    ): Boolean = homeLayoutStyle != HomeLayoutStyle.FOCUS_LIST && pageCount > 1

    fun computeWorkspaceBottomReserveDp(
        dockMetrics: HomeDockMetrics,
        showDock: Boolean,
        showDockLabels: Boolean,
        showBottomSearchPill: Boolean,
        hasPageIndicator: Boolean,
        isLandscapeCompactHeight: Boolean,
        showEditBottomBar: Boolean = false,
    ): Float {
        if (dockMetrics.placement == DockPlacement.END) {
            return when {
                showEditBottomBar -> EDIT_BOTTOM_BAR_HEIGHT_DP + 10f
                showDock -> dockMetrics.workspaceReserveBottomDp
                hasPageIndicator -> 56f
                else -> 4f
            }
        }
        val extraBarReserve = when {
            showEditBottomBar -> EDIT_BOTTOM_BAR_RESERVE_DP
            showBottomSearchPill -> BOTTOM_SEARCH_PILL_RESERVE_DP
            else -> 0f
        }
        return if (showDock) {
            dockMetrics.workspaceReserveBottomDp +
                (if (showDockLabels) 18f else 0f) +
                extraBarReserve
        } else if (showEditBottomBar) {
            val indicatorReserve = if (hasPageIndicator) 56f else 0f
            indicatorReserve + EDIT_BOTTOM_BAR_HEIGHT_DP + 20f
        } else if (showBottomSearchPill) {
            val indicatorReserve = if (hasPageIndicator) 56f else 0f
            indicatorReserve + BOTTOM_SEARCH_PILL_HEIGHT_DP + 20f
        } else {
            when {
                hasPageIndicator -> if (isLandscapeCompactHeight) 52f else 56f
                isLandscapeCompactHeight -> 4f
                else -> 16f
            }
        }
    }

    fun computeThumbReachMetrics(
        workspaceWidthDp: Float,
        workspaceHeightDp: Float,
        columns: Int,
        rows: Int,
        minOccupiedRow: Int,
        maxOccupiedRowExclusive: Int,
        preferredIconSizeDp: Int,
        showLabelsRequested: Boolean,
        fontScale: Float = 1f,
        isTabletViewport: Boolean = false,
    ): ThumbReachLayoutMetrics {
        val safeHeight = workspaceHeightDp.coerceAtLeast(1f)
        val maxHeaderCap = safeHeight * 0.33f
        val rawHeader = (safeHeight * THUMB_REACH_HEADER_RATIO).coerceIn(124f, 240f)
        val headerHeight = min(rawHeader, maxHeaderCap).coerceAtLeast(min(88f, maxHeaderCap))
        val lowerZoneHeight = (safeHeight - headerHeight).coerceAtLeast(1f)
        val occupiedSpan = (maxOccupiedRowExclusive - minOccupiedRow).coerceIn(1, rows.coerceAtLeast(1))
        val effectiveGridRows = maxOf(occupiedSpan, (rows - 1).coerceAtLeast(4))
        val clampedFontScale = fontScale.coerceIn(0.85f, 2.5f)
        val basePrefIcon = if (isTabletViewport) {
            (preferredIconSizeDp + 4).coerceIn(56, 68).toFloat()
        } else {
            preferredIconSizeDp.coerceIn(52, 68).toFloat()
        }
        val thumbTargetIcon = if (occupiedSpan >= 5 && !isTabletViewport) {
            min(basePrefIcon, 54f)
        } else {
            basePrefIcon
        }
        val labelAllowance = if (showLabelsRequested) {
            LABEL_BASE_LINE_HEIGHT_DP * clampedFontScale + LABEL_SCRIM_VERTICAL_PAD_DP + 4f
        } else {
            COMPACT_ROW_VERTICAL_BREATHING_DP
        }
        val snugRowHeightDp = thumbTargetIcon + TILE_VERTICAL_PAD_DP + labelAllowance + 2f
        val effectiveGridHeight = min(lowerZoneHeight, snugRowHeightDp * effectiveGridRows)
        val cellMetrics = computeGridCellMetrics(
            gridWidthDp = workspaceWidthDp,
            gridHeightDp = effectiveGridHeight,
            columns = columns,
            rows = effectiveGridRows,
            preferredIconSizeDp = preferredIconSizeDp,
            showLabelsRequested = showLabelsRequested,
            fontScale = fontScale,
            isTabletViewport = isTabletViewport,
        )
        val occupiedBlockHeight = cellMetrics.cellHeightDp * occupiedSpan
        val topBreathingOffset = (lowerZoneHeight - occupiedBlockHeight).coerceAtLeast(0f)
        return ThumbReachLayoutMetrics(
            headerHeightDp = headerHeight,
            lowerZoneHeightDp = lowerZoneHeight,
            gridRowsUsed = effectiveGridRows,
            topBreathingOffsetDp = topBreathingOffset,
            cellMetrics = cellMetrics,
        )
    }

    fun resolveHomeChromeIsLight(
        settings: LauncherSettings,
        customWallpaperAvailable: Boolean = !settings.customWallpaperPath.isNullOrBlank(),
        systemWallpaperIsLight: Boolean = false,
    ): Boolean = settings.resolveUseDarkStatusBarIcons(
        isLightTheme = false,
        systemWallpaperIsLight = systemWallpaperIsLight,
        customWallpaperAvailable = customWallpaperAvailable,
    )

    fun resolveWallpaperLabelBackdropMode(
        style: WallpaperStyle,
        dimAlpha: Float = 0f,
    ): WallpaperLabelBackdropMode = when {
        style == WallpaperStyle.SYSTEM_WALLPAPER || style == WallpaperStyle.CUSTOM_IMAGE ->
            WallpaperLabelBackdropMode.SCRIM_PILL
        style.isLightBackdrop && dimAlpha.coerceIn(0f, 0.55f) < 0.45f ->
            WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW
        else ->
            WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW
    }

    fun compactOccupiedRowMapping(
        rowRanges: List<IntRange>,
    ): Pair<Map<Int, Int>, Int> {
        if (rowRanges.isEmpty()) return emptyMap<Int, Int>() to 1
        val occupiedRows = sortedSetOf<Int>()
        for (range in rowRanges) {
            for (r in range) {
                if (r >= 0) occupiedRows.add(r)
            }
        }
        if (occupiedRows.isEmpty()) return emptyMap<Int, Int>() to 1
        val mapping = LinkedHashMap<Int, Int>(occupiedRows.size)
        occupiedRows.forEachIndexed { compactIndex, originalRow ->
            mapping[originalRow] = compactIndex
        }
        return mapping to occupiedRows.size
    }

    fun collectFocusListItems(
        dockItems: List<WorkspaceItem>,
        page1Items: List<WorkspaceItem>,
        catalogByKey: Map<ComponentKey, AppEntry>,
    ): List<WorkspaceItem> {
        val seenIds = HashSet<ItemId>()
        val seenComponents = HashSet<ComponentKey>()
        val ordered = mutableListOf<WorkspaceItem>()

        fun accept(item: WorkspaceItem) {
            if (!seenIds.add(item.id)) return
            when (item) {
                is WorkspaceItem.App -> {
                    if (catalogByKey[item.component]?.isHidden == true) return
                    if (!seenComponents.add(item.component)) return
                    ordered.add(item)
                }
                is WorkspaceItem.PinnedShortcut -> ordered.add(item)
                is WorkspaceItem.Folder -> ordered.add(item)
                is WorkspaceItem.Widget,
                is WorkspaceItem.WidgetStack,
                -> Unit
            }
        }

        dockItems
            .sortedBy { item ->
                when (item) {
                    is WorkspaceItem.App -> (item.placement as? LeafPlacement.Dock)?.rank ?: Int.MAX_VALUE
                    is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Dock)?.rank ?: Int.MAX_VALUE
                    is WorkspaceItem.Folder -> (item.placement as? ContainerPlacement.Dock)?.rank ?: Int.MAX_VALUE
                    else -> Int.MAX_VALUE
                }
            }
            .forEach(::accept)

        page1Items
            .sortedWith(
                compareBy<WorkspaceItem>(
                    { item ->
                        when (item) {
                            is WorkspaceItem.App -> (item.placement as? LeafPlacement.Desktop)?.cellY ?: Int.MAX_VALUE
                            is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Desktop)?.cellY ?: Int.MAX_VALUE
                            is WorkspaceItem.Folder -> (item.placement as? ContainerPlacement.Desktop)?.cellY ?: Int.MAX_VALUE
                            else -> Int.MAX_VALUE
                        }
                    },
                    { item ->
                        when (item) {
                            is WorkspaceItem.App -> (item.placement as? LeafPlacement.Desktop)?.cellX ?: Int.MAX_VALUE
                            is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Desktop)?.cellX ?: Int.MAX_VALUE
                            is WorkspaceItem.Folder -> (item.placement as? ContainerPlacement.Desktop)?.cellX ?: Int.MAX_VALUE
                            else -> Int.MAX_VALUE
                        }
                    },
                ),
            )
            .forEach(::accept)

        return ordered
    }

    fun buildFocusListAlphabetIndex(
        apps: List<AppEntry>,
        labelOf: (AppEntry) -> String = { it.label },
        headerItemOffset: Int = 0,
    ): FocusListAlphabetIndex {
        val visible = apps.filter { !it.isHidden }
        if (visible.isEmpty()) {
            return FocusListAlphabetIndex(
                sections = emptyList(),
                sectionIndexByLetter = emptyMap(),
            )
        }
        val sorted = visible.sortedWith(
            compareBy<AppEntry>(
                { AppLibraryClassifier.buildSortKey(labelOf(it)) },
                { labelOf(it).lowercase() },
                { it.key.asCompactKey() },
            ),
        )
        val grouped = LinkedHashMap<String, MutableList<AppEntry>>()
        for (app in sorted) {
            val raw = AppLibraryClassifier.sectionInitial(labelOf(app))
            val letter = if (raw.length == 1 && raw[0] in 'A'..'Z') raw else "#"
            grouped.getOrPut(letter) { mutableListOf() }.add(app)
        }
        val sections = mutableListOf<FocusListAlphabetSection>()
        val indexByLetter = LinkedHashMap<String, Int>()
        var cursor = headerItemOffset.coerceAtLeast(0)
        for (letter in FOCUS_LIST_ALPHABET_LETTERS) {
            val bucket = grouped[letter] ?: continue
            sections.add(
                FocusListAlphabetSection(
                    letter = letter,
                    apps = bucket,
                    listItemIndex = cursor,
                ),
            )
            indexByLetter[letter] = cursor
            cursor += 1 + bucket.size
        }
        return FocusListAlphabetIndex(
            sections = sections,
            sectionIndexByLetter = indexByLetter,
        )
    }

    fun resolveFocusListSectionIndex(
        letter: String,
        sections: List<FocusListAlphabetSection>,
    ): Int? {
        if (sections.isEmpty()) return null
        val normalized = letter.trim().uppercase()
        val byLetter = sections.associateBy { it.letter }
        byLetter[normalized]?.let { return it.listItemIndex }
        val targetIndex = FOCUS_LIST_ALPHABET_LETTERS.indexOf(normalized)
        if (targetIndex < 0) return sections.first().listItemIndex
        for (offset in 1 until FOCUS_LIST_ALPHABET_LETTERS.size) {
            val forward = targetIndex + offset
            if (forward < FOCUS_LIST_ALPHABET_LETTERS.size) {
                byLetter[FOCUS_LIST_ALPHABET_LETTERS[forward]]?.let { return it.listItemIndex }
            }
            val backward = targetIndex - offset
            if (backward >= 0) {
                byLetter[FOCUS_LIST_ALPHABET_LETTERS[backward]]?.let { return it.listItemIndex }
            }
        }
        return sections.first().listItemIndex
    }

    fun selectFocusListRailLetters(
        maxHeightDp: Int,
        populatedLetters: Set<String>,
    ): List<String> {
        if (maxHeightDp >= 300) return FOCUS_LIST_ALPHABET_LETTERS
        if (populatedLetters.isNotEmpty() && populatedLetters.size <= 16) {
            val ordered = FOCUS_LIST_ALPHABET_LETTERS.filter { it in populatedLetters }
            if (ordered.isNotEmpty()) return ordered
        }
        return FOCUS_LIST_COMPACT_LETTERS
    }
}
