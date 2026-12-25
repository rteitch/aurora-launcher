package app.aurora.launcher.feature.home

import app.aurora.launcher.core.designsystem.WallpaperLabelBackdropMode
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutMetricsTest {

    @Test
    fun `portrait phone keeps bottom dock, full square icon, labels, and stacked smart header`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 360f,
            safeHeightDp = 748f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = false,
        )
        assertEquals(DockPlacement.BOTTOM, dock.placement)
        assertEquals(60f, dock.iconSizeDp, 0.01f)
        assertEquals(0f, dock.workspaceReserveEndDp, 0.01f)

        val gridHeight = 748f - 8f - dock.workspaceReserveBottomDp
        val cells = HomeLayoutMetricsCalculator.computeGridCellMetrics(
            gridWidthDp = 360f - 40f,
            gridHeightDp = gridHeight,
            columns = 4,
            rows = 6,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
        )
        assertEquals(60f, cells.iconSizeDp, 0.01f)
        assertTrue(cells.showLabels)
        assertEquals(SmartGlanceLayoutMode.STACKED, cells.smartGlanceMode)
    }

    @Test
    fun `landscape phone 4x5 moves dock to end edge and keeps icons square with visible labels`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 752f,
            safeHeightDp = 336f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = true,
        )
        assertEquals(DockPlacement.END, dock.placement)
        assertTrue("Vertical dock icon should be comfortably sized", dock.iconSizeDp in 44f..54f)
        assertTrue("Workspace must reserve width for side dock", dock.workspaceReserveEndDp > dock.iconSizeDp)

        val gridWidth = 752f - 16f - dock.workspaceReserveEndDp
        val gridHeight = 336f - 4f - dock.workspaceReserveBottomDp
        val cells = HomeLayoutMetricsCalculator.computeGridCellMetrics(
            gridWidthDp = gridWidth,
            gridHeightDp = gridHeight,
            columns = 4,
            rows = 5,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
        )

        assertEquals(SmartGlanceLayoutMode.COMPACT_ROW, cells.smartGlanceMode)
        assertTrue("4x5 landscape cells should preserve labels", cells.showLabels)
        assertTrue("Icon plus label must fit inside cell height", cells.iconSizeDp + 22f <= cells.cellHeightDp + 0.1f)
        assertTrue("Icon must fit inside cell width", cells.iconSizeDp <= cells.cellWidthDp - 4f)
        assertTrue("Icon must remain legible", cells.iconSizeDp >= 36f)
    }

    @Test
    fun `landscape phone 4x6 omits cramped labels to preserve large square icons without clipping`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 752f,
            safeHeightDp = 336f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = true,
        )
        val gridWidth = 752f - 16f - dock.workspaceReserveEndDp
        val gridHeight = 336f - 4f - dock.workspaceReserveBottomDp
        val cells = HomeLayoutMetricsCalculator.computeGridCellMetrics(
            gridWidthDp = gridWidth,
            gridHeightDp = gridHeight,
            columns = 4,
            rows = 6,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
        )

        assertEquals(SmartGlanceLayoutMode.COMPACT_ROW, cells.smartGlanceMode)
        assertFalse("Tight 4x6 landscape cell hides labels to prevent clipping", cells.showLabels)
        assertTrue("Square icon stays >= 40dp", cells.iconSizeDp >= 40f)
        assertTrue("Square icon preserves >= 8dp vertical breathing room", cells.iconSizeDp <= cells.cellHeightDp - 8f + 0.01f)
        assertTrue("Hover halo stays bounded within cell", cells.hoverHaloSizeDp <= cells.cellHeightDp)
    }

    @Test
    fun `vertical side dock scales down cleanly when holding 6 slots on short landscape screen`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 720f,
            safeHeightDp = 312f,
            preferredIconSizeDp = 64,
            dockSlotCount = 6,
            isTabletViewport = false,
            isLandscapeCompactHeight = true,
        )
        val totalSlotHeight = dock.iconSizeDp * 6f + 4f * 6f + 4f * 5f + dock.containerPaddingVerticalDp * 2f
        assertTrue("6 vertical dock slots must fit within safe height", totalSlotHeight <= 312f - 16f + 0.1f)
        assertTrue("Dock icons stay above minimum floor", dock.iconSizeDp >= 32f)
    }

    @Test
    fun `accessibility 200 percent font scale adapts smart header and reserves taller label height`() {
        val cells = HomeLayoutMetricsCalculator.computeGridCellMetrics(
            gridWidthDp = 320f,
            gridHeightDp = 560f,
            columns = 4,
            rows = 6,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 2.0f,
        )
        assertEquals(SmartGlanceLayoutMode.COMPACT_ROW, cells.smartGlanceMode)
        assertTrue(cells.showLabels)
        // Label at 2.0x scale needs ~34dp + 4dp padding -> icon must shrink to leave full room
        assertTrue(cells.iconSizeDp + 38f <= cells.cellHeightDp + 0.1f)
    }

    @Test
    fun `tablet landscape keeps centered bottom dock and square icons with labels`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 853f,
            safeHeightDp = 485f,
            preferredIconSizeDp = 60,
            dockSlotCount = 5,
            isTabletViewport = true,
            isLandscapeCompactHeight = false,
        )
        assertEquals(DockPlacement.BOTTOM, dock.placement)
        assertEquals(60f, dock.iconSizeDp, 0.01f)

        val cells = HomeLayoutMetricsCalculator.computeGridCellMetrics(
            gridWidthDp = 853f - 40f,
            gridHeightDp = 485f - 8f - dock.workspaceReserveBottomDp,
            columns = 6,
            rows = 5,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
        )
        assertTrue(cells.showLabels)
        assertTrue(cells.iconSizeDp in 44f..60f)
        assertTrue(cells.iconSizeDp + 22f <= cells.cellHeightDp + 0.1f)
    }

    @Test
    fun `wide 1280x800 tablet caps grid width to 960dp and keeps generous 62 to 68dp icons`() {
        assertEquals(
            HomeLayoutMetricsCalculator.TABLET_GRID_MAX_WIDTH_DP,
            HomeLayoutMetricsCalculator.computeWorkspaceGridMaxWidthDp(1280f),
            0.01f,
        )
        assertEquals(
            800f,
            HomeLayoutMetricsCalculator.computeWorkspaceGridMaxWidthDp(800f),
            0.01f,
        )

        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 1280f,
            safeHeightDp = 728f,
            preferredIconSizeDp = 60,
            dockSlotCount = 5,
            isTabletViewport = true,
            isLandscapeCompactHeight = false,
        )
        assertEquals(DockPlacement.BOTTOM, dock.placement)
        assertTrue("1280x800 tablet dock icon stays generous (62..68dp)", dock.iconSizeDp in 62f..68f)

        val gridWidth = HomeLayoutMetricsCalculator.computeWorkspaceGridMaxWidthDp(1280f - 40f)
        val gridHeight = 728f - 8f - dock.workspaceReserveBottomDp
        val cells = HomeLayoutMetricsCalculator.computeGridCellMetrics(
            gridWidthDp = gridWidth,
            gridHeightDp = gridHeight,
            columns = 6,
            rows = 5,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
            isTabletViewport = true,
        )
        assertEquals(160f, cells.cellWidthDp, 0.01f)
        assertTrue("1280x800 tablet grid icon stays generous (62..68dp)", cells.iconSizeDp in 62f..68f)
        assertTrue(cells.showLabels)
        assertEquals(SmartGlanceLayoutMode.STACKED, cells.smartGlanceMode)
        assertTrue(cells.iconSizeDp + 22f <= cells.cellHeightDp + 0.1f)
    }

    @Test
    fun `smart glance date skeleton uses compact format on narrow phones and full format on wide viewports`() {
        assertEquals(
            "EEEMMMd",
            HomeLayoutMetricsCalculator.resolveSmartGlanceDateSkeleton(availableWidthDp = 360f, isCompactRow = false),
        )
        assertEquals(
            "EEEMMMd",
            HomeLayoutMetricsCalculator.resolveSmartGlanceDateSkeleton(availableWidthDp = 412f, isCompactRow = false),
        )
        assertEquals(
            "EEEMMMd",
            HomeLayoutMetricsCalculator.resolveSmartGlanceDateSkeleton(availableWidthDp = 540f, isCompactRow = true),
        )
        assertEquals(
            "EEEEdMMMM",
            HomeLayoutMetricsCalculator.resolveSmartGlanceDateSkeleton(availableWidthDp = 440f, isCompactRow = false),
        )
        assertEquals(
            "EEEEdMMMM",
            HomeLayoutMetricsCalculator.resolveSmartGlanceDateSkeleton(availableWidthDp = 860f, isCompactRow = false),
        )
    }

    @Test
    fun `resolveEffectivePageLayoutStyle restricts new layouts to page 1 outside edit mode and compact landscape`() {
        assertEquals(
            HomeLayoutStyle.THUMB_REACH,
            HomeLayoutMetricsCalculator.resolveEffectivePageLayoutStyle(
                requestedStyle = HomeLayoutStyle.THUMB_REACH,
                pageIndex = 0,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertEquals(
            HomeLayoutStyle.FOCUS_LIST,
            HomeLayoutMetricsCalculator.resolveEffectivePageLayoutStyle(
                requestedStyle = HomeLayoutStyle.FOCUS_LIST,
                pageIndex = 0,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertEquals(
            HomeLayoutStyle.CLASSIC_GRID,
            HomeLayoutMetricsCalculator.resolveEffectivePageLayoutStyle(
                requestedStyle = HomeLayoutStyle.THUMB_REACH,
                pageIndex = 1,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertEquals(
            HomeLayoutStyle.CLASSIC_GRID,
            HomeLayoutMetricsCalculator.resolveEffectivePageLayoutStyle(
                requestedStyle = HomeLayoutStyle.FOCUS_LIST,
                pageIndex = 0,
                isEditMode = true,
                isLandscapeCompactHeight = false,
            ),
        )
        assertEquals(
            HomeLayoutStyle.CLASSIC_GRID,
            HomeLayoutMetricsCalculator.resolveEffectivePageLayoutStyle(
                requestedStyle = HomeLayoutStyle.THUMB_REACH,
                pageIndex = 0,
                isEditMode = false,
                isLandscapeCompactHeight = true,
            ),
        )
    }

    @Test
    fun `shouldShowBottomSearchPill obeys classic setting and defaults on for thumb reach and focus list`() {
        assertFalse(
            HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
                layoutStyle = HomeLayoutStyle.CLASSIC_GRID,
                showBottomSearchPillSetting = false,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertTrue(
            HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
                layoutStyle = HomeLayoutStyle.CLASSIC_GRID,
                showBottomSearchPillSetting = true,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertTrue(
            HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
                layoutStyle = HomeLayoutStyle.THUMB_REACH,
                showBottomSearchPillSetting = false,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertTrue(
            HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
                layoutStyle = HomeLayoutStyle.FOCUS_LIST,
                showBottomSearchPillSetting = false,
                isEditMode = false,
                isLandscapeCompactHeight = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
                layoutStyle = HomeLayoutStyle.THUMB_REACH,
                showBottomSearchPillSetting = true,
                isEditMode = true,
                isLandscapeCompactHeight = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
                layoutStyle = HomeLayoutStyle.FOCUS_LIST,
                showBottomSearchPillSetting = true,
                isEditMode = false,
                isLandscapeCompactHeight = true,
            ),
        )
    }

    @Test
    fun `computeWorkspaceBottomReserveDp accounts for bottom search pill with and without dock`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 360f,
            safeHeightDp = 748f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = false,
        )
        val withoutPill = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = dock,
            showDock = true,
            showDockLabels = false,
            showBottomSearchPill = false,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
        )
        val withPill = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = dock,
            showDock = true,
            showDockLabels = false,
            showBottomSearchPill = true,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
        )
        assertEquals(
            withoutPill + HomeLayoutMetricsCalculator.BOTTOM_SEARCH_PILL_RESERVE_DP,
            withPill,
            0.01f,
        )

        val focusListNoDockReserve = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = dock,
            showDock = false,
            showDockLabels = false,
            showBottomSearchPill = true,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
        )
        assertTrue(
            "Focus list without dock must still clear search pill and page dots",
            focusListNoDockReserve >= 100f,
        )
    }

    @Test
    fun `computeThumbReachMetrics reserves editorial top header and anchors sparse icons to thumb zone`() {
        val sparse = HomeLayoutMetricsCalculator.computeThumbReachMetrics(
            workspaceWidthDp = 360f - 40f,
            workspaceHeightDp = 560f,
            columns = 4,
            rows = 6,
            minOccupiedRow = 1,
            maxOccupiedRowExclusive = 3,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
            isTabletViewport = false,
        )
        val headerRatio = sparse.headerHeightDp / 560f
        assertTrue("Header ratio should sit in 28..33% breathing range", headerRatio in 0.28f..0.33f)
        assertTrue("Sparse rows should push downward with top breathing space", sparse.topBreathingOffsetDp > 150f)
        assertTrue(sparse.cellMetrics.showLabels)
        assertTrue(sparse.cellMetrics.iconSizeDp >= 52f)
        assertTrue(
            "Occupied rows plus breathing space must stay inside lower zone",
            sparse.topBreathingOffsetDp + sparse.cellMetrics.cellHeightDp * 2f <= sparse.lowerZoneHeightDp + 0.1f,
        )

        val fullFiveRows = HomeLayoutMetricsCalculator.computeThumbReachMetrics(
            workspaceWidthDp = 412f - 40f,
            workspaceHeightDp = 660f,
            columns = 4,
            rows = 6,
            minOccupiedRow = 0,
            maxOccupiedRowExclusive = 5,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
            isTabletViewport = false,
        )
        val fiveRowHeaderRatio = fullFiveRows.headerHeightDp / 660f
        assertTrue("Full 5-row header ratio should sit in 28..33%", fiveRowHeaderRatio in 0.28f..0.33f)
        assertTrue(
            "Tighter 5-row cadence should add top breathing space to anchor icons in thumb reach",
            fullFiveRows.topBreathingOffsetDp >= 40f,
        )
        assertTrue("5-row thumb-reach cells stay snug", fullFiveRows.cellMetrics.cellHeightDp <= 82f)
        assertTrue(fullFiveRows.cellMetrics.showLabels)
        assertTrue(fullFiveRows.cellMetrics.iconSizeDp >= 52f)
        assertTrue(
            "5 occupied rows plus breathing offset fit inside lower zone",
            fullFiveRows.topBreathingOffsetDp + fullFiveRows.cellMetrics.cellHeightDp * 5f <=
                fullFiveRows.lowerZoneHeightDp + 0.1f,
        )

        val packed = HomeLayoutMetricsCalculator.computeThumbReachMetrics(
            workspaceWidthDp = 360f - 40f,
            workspaceHeightDp = 560f,
            columns = 4,
            rows = 6,
            minOccupiedRow = 0,
            maxOccupiedRowExclusive = 6,
            preferredIconSizeDp = 60,
            showLabelsRequested = true,
            fontScale = 1f,
            isTabletViewport = false,
        )
        assertEquals(0f, packed.topBreathingOffsetDp, 0.01f)
        assertEquals(6, packed.gridRowsUsed)
        assertTrue(packed.cellMetrics.cellHeightDp * 6f <= packed.lowerZoneHeightDp + 0.1f)
    }

    @Test
    fun `resolveHomeChromeIsLight follows wallpaper brightness regardless of light or dark theme mode`() {
        val darkBorealisLightTheme = LauncherSettings(
            themeMode = ThemeMode.LIGHT,
            wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
        )
        assertFalse(
            "Dark Borealis wallpaper with Light theme must keep dark frosted Home chrome",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = darkBorealisLightTheme,
                customWallpaperAvailable = false,
                systemWallpaperIsLight = true,
            ),
        )

        val lightPastelDarkTheme = LauncherSettings(
            themeMode = ThemeMode.DARK,
            wallpaperStyle = WallpaperStyle.PASTEL_SILK,
        )
        assertTrue(
            "Light Pastel Silk wallpaper with Dark theme must use light frosted Home chrome",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = lightPastelDarkTheme,
                customWallpaperAvailable = false,
                systemWallpaperIsLight = false,
            ),
        )

        val dimmedLightWallpaper = LauncherSettings(
            themeMode = ThemeMode.LIGHT,
            wallpaperStyle = WallpaperStyle.IVORY_MIST,
            wallpaperDimAlpha = 0.50f,
        )
        assertFalse(
            "Strongly dimmed light wallpaper switches back to dark Home chrome",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = dimmedLightWallpaper,
                customWallpaperAvailable = false,
                systemWallpaperIsLight = true,
            ),
        )

        val systemWallpaperSettings = LauncherSettings(
            themeMode = ThemeMode.LIGHT,
            wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER,
        )
        assertFalse(
            "Dark system wallpaper keeps dark Home chrome even in Light theme",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = systemWallpaperSettings,
                customWallpaperAvailable = false,
                systemWallpaperIsLight = false,
            ),
        )
        assertTrue(
            "Light system wallpaper uses light Home chrome",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = systemWallpaperSettings,
                customWallpaperAvailable = false,
                systemWallpaperIsLight = true,
            ),
        )

        val customLightPhoto = LauncherSettings(
            themeMode = ThemeMode.DARK,
            wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
            customWallpaperPath = "/tmp/daylight.jpg",
            customWallpaperIsLight = true,
        )
        assertTrue(
            "Available light custom photo uses light Home chrome",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = customLightPhoto,
                customWallpaperAvailable = true,
                systemWallpaperIsLight = false,
            ),
        )
        assertFalse(
            "Missing custom photo falls back to dark default wallpaper chrome",
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = customLightPhoto,
                customWallpaperAvailable = false,
                systemWallpaperIsLight = true,
            ),
        )
    }

    @Test
    fun `collectFocusListItems orders dock first then page 1 reading order while filtering widgets and hidden apps`() {
        val pageId = PageId(1L)
        val dockKey0 = ComponentKey("app.dock.phone", "Main", 0L)
        val dockKey1 = ComponentKey("app.dock.msg", "Main", 0L)
        val pageKeyTop = ComponentKey("app.page.notes", "Main", 0L)
        val pageKeyBottom = ComponentKey("app.page.music", "Main", 0L)
        val hiddenKey = ComponentKey("app.hidden.vault", "Main", 0L)

        val dockItem1 = WorkspaceItem.App(ItemId(2L), LeafPlacement.Dock(1), dockKey1)
        val dockItem0 = WorkspaceItem.App(ItemId(1L), LeafPlacement.Dock(0), dockKey0)
        val pageBottom = WorkspaceItem.App(ItemId(3L), LeafPlacement.Desktop(pageId, 0, 2), pageKeyBottom)
        val pageTop = WorkspaceItem.App(ItemId(4L), LeafPlacement.Desktop(pageId, 2, 1), pageKeyTop)
        val pageDuplicateDock = WorkspaceItem.App(ItemId(5L), LeafPlacement.Desktop(pageId, 0, 1), dockKey0)
        val pageHidden = WorkspaceItem.App(ItemId(6L), LeafPlacement.Desktop(pageId, 1, 1), hiddenKey)
        val pageFolder = WorkspaceItem.Folder(
            id = ItemId(7L),
            placement = ContainerPlacement.Desktop(pageId, 1, 2),
            title = "Tools",
            children = emptyList(),
        )
        val pageWidget = WorkspaceItem.Widget(
            id = ItemId(8L),
            pageId = pageId,
            cellX = 0,
            cellY = 3,
            spanX = 4,
            spanY = 2,
            appWidgetId = AppWidgetId(77),
            provider = ComponentKey("app.clock", "Widget", 0L),
            label = "Clock",
        )

        val catalog = mapOf(
            dockKey0 to AppEntry(key = dockKey0, label = "Phone", sortKey = "phone", libraryGroup = LibraryGroup.SOCIAL),
            dockKey1 to AppEntry(key = dockKey1, label = "Messages", sortKey = "messages", libraryGroup = LibraryGroup.SOCIAL),
            pageKeyTop to AppEntry(key = pageKeyTop, label = "Notes", sortKey = "notes", libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE),
            pageKeyBottom to AppEntry(key = pageKeyBottom, label = "Music", sortKey = "music", libraryGroup = LibraryGroup.ENTERTAINMENT),
            hiddenKey to AppEntry(key = hiddenKey, label = "Vault", sortKey = "vault", libraryGroup = LibraryGroup.UTILITIES, isHidden = true),
        )

        val ordered = HomeLayoutMetricsCalculator.collectFocusListItems(
            dockItems = listOf(dockItem1, dockItem0),
            page1Items = listOf(pageBottom, pageTop, pageDuplicateDock, pageHidden, pageFolder, pageWidget),
            catalogByKey = catalog,
        )

        assertEquals(
            listOf(dockItem0.id, dockItem1.id, pageTop.id, pageBottom.id, pageFolder.id),
            ordered.map { it.id },
        )
    }

    @Test
    fun `resolveWallpaperLabelBackdropMode selects shadow modes for procedural presets and scrim pill for system or custom photos`() {
        assertEquals(
            WallpaperLabelBackdropMode.SCRIM_PILL,
            HomeLayoutMetricsCalculator.resolveWallpaperLabelBackdropMode(WallpaperStyle.SYSTEM_WALLPAPER),
        )
        assertEquals(
            WallpaperLabelBackdropMode.SCRIM_PILL,
            HomeLayoutMetricsCalculator.resolveWallpaperLabelBackdropMode(WallpaperStyle.CUSTOM_IMAGE),
        )

        WallpaperStyle.curatedPresets.forEach { preset ->
            val expected = if (preset.isLightBackdrop) {
                WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW
            } else {
                WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW
            }
            assertEquals(
                "Preset $preset should map to $expected",
                expected,
                HomeLayoutMetricsCalculator.resolveWallpaperLabelBackdropMode(preset),
            )
        }

        // Strongly dimmed light procedural preset switches cleanly to dark-wallpaper white shadow.
        assertEquals(
            WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW,
            HomeLayoutMetricsCalculator.resolveWallpaperLabelBackdropMode(
                style = WallpaperStyle.IVORY_MIST,
                dimAlpha = 0.50f,
            ),
        )
    }

    @Test
    fun `compactOccupiedRowMapping collapses empty interior rows while preserving multi-row spans`() {
        val (emptyMap, emptySpan) = HomeLayoutMetricsCalculator.compactOccupiedRowMapping(emptyList())
        assertTrue(emptyMap.isEmpty())
        assertEquals(1, emptySpan)

        val (sparseMap, sparseSpan) = HomeLayoutMetricsCalculator.compactOccupiedRowMapping(
            listOf(1..1, 4..4),
        )
        assertEquals(mapOf(1 to 0, 4 to 1), sparseMap)
        assertEquals(2, sparseSpan)

        val (widgetMap, widgetSpan) = HomeLayoutMetricsCalculator.compactOccupiedRowMapping(
            listOf(1..2, 4..4),
        )
        assertEquals(mapOf(1 to 0, 2 to 1, 4 to 2), widgetMap)
        assertEquals(3, widgetSpan)
    }

    @Test
    fun `shouldShowHomePageIndicator hides dots in focus list and single-page modes`() {
        assertFalse(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(1, HomeLayoutStyle.FOCUS_LIST))
        assertFalse(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(2, HomeLayoutStyle.FOCUS_LIST))
        assertFalse(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(5, HomeLayoutStyle.FOCUS_LIST))

        assertFalse(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(0, HomeLayoutStyle.CLASSIC_GRID))
        assertFalse(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(1, HomeLayoutStyle.CLASSIC_GRID))
        assertTrue(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(2, HomeLayoutStyle.CLASSIC_GRID))
        assertTrue(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(4, HomeLayoutStyle.CLASSIC_GRID))

        assertFalse(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(1, HomeLayoutStyle.THUMB_REACH))
        assertTrue(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(2, HomeLayoutStyle.THUMB_REACH))
        assertTrue(HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(3, HomeLayoutStyle.THUMB_REACH))
    }

    @Test
    fun `buildFocusListAlphabetIndex groups visible apps by effective label with accurate list offsets`() {
        val empty = HomeLayoutMetricsCalculator.buildFocusListAlphabetIndex(emptyList())
        assertTrue(empty.sections.isEmpty())
        assertTrue(empty.sectionIndexByLetter.isEmpty())

        val camera = AppEntry(
            key = ComponentKey("app.camera", "Main", 0L),
            label = "Camera",
            sortKey = "camera",
            libraryGroup = LibraryGroup.PHOTO_VIDEO,
        )
        val calendar = AppEntry(
            key = ComponentKey("app.calendar", "Main", 0L),
            label = "Calendar",
            sortKey = "calendar",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
        )
        val eclair = AppEntry(
            key = ComponentKey("app.eclair", "Main", 0L),
            label = "Éclair Notes",
            sortKey = "eclair notes",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
        )
        val onePass = AppEntry(
            key = ComponentKey("app.onepass", "Main", 0L),
            label = "1Password",
            sortKey = "1password",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val hiddenVault = AppEntry(
            key = ComponentKey("app.vault", "Main", 0L),
            label = "Vault",
            sortKey = "vault",
            libraryGroup = LibraryGroup.UTILITIES,
            isHidden = true,
        )
        val renamed = AppEntry(
            key = ComponentKey("app.spotify", "Main", 0L),
            label = "Spotify",
            sortKey = "spotify",
            libraryGroup = LibraryGroup.ENTERTAINMENT,
        )

        val index = HomeLayoutMetricsCalculator.buildFocusListAlphabetIndex(
            apps = listOf(onePass, camera, hiddenVault, eclair, calendar, renamed),
            labelOf = { entry -> if (entry.key == renamed.key) "Aura Music" else entry.label },
        )

        assertEquals(listOf("A", "C", "E", "#"), index.sections.map { it.letter })
        assertEquals(listOf(renamed.key), index.sections[0].apps.map { it.key })
        assertEquals(0, index.sections[0].listItemIndex)

        assertEquals(listOf(calendar.key, camera.key), index.sections[1].apps.map { it.key })
        assertEquals(2, index.sections[1].listItemIndex)

        assertEquals(listOf(eclair.key), index.sections[2].apps.map { it.key })
        assertEquals(5, index.sections[2].listItemIndex)

        assertEquals(listOf(onePass.key), index.sections[3].apps.map { it.key })
        assertEquals(7, index.sections[3].listItemIndex)

        assertEquals(mapOf("A" to 0, "C" to 2, "E" to 5, "#" to 7), index.sectionIndexByLetter)

        val offsetIndex = HomeLayoutMetricsCalculator.buildFocusListAlphabetIndex(
            apps = listOf(calendar, onePass),
            headerItemOffset = 1,
        )
        assertEquals(mapOf("C" to 1, "#" to 3), offsetIndex.sectionIndexByLetter)
    }

    @Test
    fun `resolveFocusListSectionIndex returns exact section or nearest populated fallback`() {
        assertNull(HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("A", emptyList()))

        val apps = listOf(
            AppEntry(
                key = ComponentKey("app.cal", "Main", 0L),
                label = "Calendar",
                sortKey = "calendar",
                libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
            ),
            AppEntry(
                key = ComponentKey("app.cam", "Main", 0L),
                label = "Camera",
                sortKey = "camera",
                libraryGroup = LibraryGroup.PHOTO_VIDEO,
            ),
            AppEntry(
                key = ComponentKey("app.spot", "Main", 0L),
                label = "Spotify",
                sortKey = "spotify",
                libraryGroup = LibraryGroup.ENTERTAINMENT,
            ),
            AppEntry(
                key = ComponentKey("app.num", "Main", 0L),
                label = "1Password",
                sortKey = "1password",
                libraryGroup = LibraryGroup.UTILITIES,
            ),
        )
        val sections = HomeLayoutMetricsCalculator.buildFocusListAlphabetIndex(apps).sections
        // Sections: C -> 0 (header + 2 apps), S -> 3 (header + 1 app), # -> 5 (header + 1 app)
        assertEquals(0, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("C", sections))
        assertEquals(0, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex(" c ", sections))
        assertEquals(3, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("S", sections))
        assertEquals(5, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("#", sections))

        // Nearest neighbor fallbacks
        assertEquals(0, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("A", sections))
        assertEquals(0, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("D", sections))
        assertEquals(3, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("R", sections))
        assertEquals(5, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("Z", sections))
        assertEquals(0, HomeLayoutMetricsCalculator.resolveFocusListSectionIndex("?", sections))
    }

    @Test
    fun `selectFocusListRailLetters returns full alphabet when tall and compact subset when short`() {
        val full = HomeLayoutMetricsCalculator.selectFocusListRailLetters(
            maxHeightDp = 360,
            populatedLetters = setOf("A", "C"),
        )
        assertEquals(27, full.size)
        assertEquals("A", full.first())
        assertEquals("#", full.last())

        val sparseShort = HomeLayoutMetricsCalculator.selectFocusListRailLetters(
            maxHeightDp = 220,
            populatedLetters = setOf("M", "A", "#"),
        )
        assertEquals(listOf("A", "M", "#"), sparseShort)

        val densePopulated = ('A'..'T').map { it.toString() }.toSet()
        val denseShort = HomeLayoutMetricsCalculator.selectFocusListRailLetters(
            maxHeightDp = 220,
            populatedLetters = densePopulated,
        )
        assertTrue(denseShort.size <= 16)
        assertEquals("A", denseShort.first())
        assertEquals("#", denseShort.last())
    }

    @Test
    fun `shouldShowEditChrome hides edit bars whenever page management overlay is open`() {
        assertFalse(
            HomeLayoutMetricsCalculator.shouldShowEditChrome(
                isEditMode = false,
                showPageManagement = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldShowEditChrome(
                isEditMode = false,
                showPageManagement = true,
            ),
        )
        assertTrue(
            HomeLayoutMetricsCalculator.shouldShowEditChrome(
                isEditMode = true,
                showPageManagement = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldShowEditChrome(
                isEditMode = true,
                showPageManagement = true,
            ),
        )
    }

    @Test
    fun `resolveLandscapeDesktopMaxWidthDp constrains landscape grid proportionally and clamps safely`() {
        assertEquals(
            592,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 752,
                columns = 4,
            ),
        )
        assertEquals(
            740,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 915,
                columns = 5,
            ),
        )
        assertEquals(
            888,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 915,
                columns = 6,
            ),
        )
        // Narrower available width clamps cleanly without exceeding available space
        assertEquals(
            420,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 420,
                columns = 4,
            ),
        )
        assertEquals(
            320,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 320,
                columns = 4,
            ),
        )
        // Small column count respects minimum floor; huge column count caps at tablet grid max width
        assertEquals(
            HomeLayoutMetricsCalculator.LANDSCAPE_MIN_GRID_WIDTH_DP,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 800,
                columns = 2,
            ),
        )
        assertEquals(
            HomeLayoutMetricsCalculator.TABLET_GRID_MAX_WIDTH_DP.toInt(),
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 1280,
                columns = 10,
            ),
        )
        // Defensive non-positive bounds never throw
        assertEquals(
            1,
            HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                screenWidthDp = 0,
                columns = 0,
            ),
        )
    }

    @Test
    fun `computeWorkspaceBottomReserveDp accounts for edit mode bottom bar in portrait and landscape`() {
        val portraitDock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 360f,
            safeHeightDp = 748f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = false,
        )
        val portraitBaseline = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = portraitDock,
            showDock = true,
            showDockLabels = false,
            showBottomSearchPill = false,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
            showEditBottomBar = false,
        )
        val portraitWithEditBar = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = portraitDock,
            showDock = true,
            showDockLabels = false,
            showBottomSearchPill = false,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
            showEditBottomBar = true,
        )
        assertEquals(
            portraitBaseline + HomeLayoutMetricsCalculator.EDIT_BOTTOM_BAR_RESERVE_DP,
            portraitWithEditBar,
            0.01f,
        )

        val portraitNoDockEditBar = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = portraitDock,
            showDock = false,
            showDockLabels = false,
            showBottomSearchPill = false,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
            showEditBottomBar = true,
        )
        assertEquals(
            56f + HomeLayoutMetricsCalculator.EDIT_BOTTOM_BAR_HEIGHT_DP + 20f,
            portraitNoDockEditBar,
            0.01f,
        )

        val landscapeDock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 752f,
            safeHeightDp = 336f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = true,
        )
        val landscapeEditReserve = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = landscapeDock,
            showDock = true,
            showDockLabels = false,
            showBottomSearchPill = false,
            hasPageIndicator = true,
            isLandscapeCompactHeight = true,
            showEditBottomBar = true,
        )
        assertEquals(
            HomeLayoutMetricsCalculator.EDIT_BOTTOM_BAR_HEIGHT_DP + 10f,
            landscapeEditReserve,
            0.01f,
        )
    }

    @Test
    fun `shouldTriggerPinchToEditPages fires only on inward pinch outside edit mode and overlays`() {
        assertTrue(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0.84f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertTrue(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0.72f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0.85f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 1.0f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 1.25f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0.72f,
                isEditMode = true,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0.72f,
                isEditMode = false,
                hasOpenOverlay = true,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0.72f,
                isEditMode = true,
                hasOpenOverlay = true,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = Float.NaN,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = 0f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
        assertFalse(
            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                cumulativeZoom = -0.5f,
                isEditMode = false,
                hasOpenOverlay = false,
            ),
        )
    }

    @Test
    fun `bottom workspace reserve clears dock, search pill, and sleek page indicator without overlap`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 411f,
            safeHeightDp = 840f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = false,
        )
        val actualDockHeight = dock.iconSizeDp + 4f + dock.containerPaddingVerticalDp * 2f
        val actualBottomStackHeight = actualDockHeight +
            6f + HomeLayoutMetricsCalculator.BOTTOM_SEARCH_PILL_HEIGHT_DP +
            6f + HomeLayoutMetricsCalculator.PAGE_INDICATOR_TOUCH_HEIGHT_DP +
            10f // top 4dp + bottom 6dp padding

        val reserved = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
            dockMetrics = dock,
            showDock = true,
            showDockLabels = false,
            showBottomSearchPill = true,
            hasPageIndicator = true,
            isLandscapeCompactHeight = false,
            showEditBottomBar = false,
        )
        assertTrue(
            "Bottom reserve ($reserved dp) must exceed full bottom stack ($actualBottomStackHeight dp) so page indicator never overlaps bottom icons",
            reserved >= actualBottomStackHeight + 4f,
        )
        assertTrue(
            "Page indicator visual capsule stays sleek (<= 20dp)",
            HomeLayoutMetricsCalculator.PAGE_INDICATOR_VISUAL_HEIGHT_DP <= 20f,
        )
    }

    @Test
    fun `landscape 2400x1080 balances wider 4-col grid with matched vertical dock icons`() {
        val dock = HomeLayoutMetricsCalculator.computeDockMetrics(
            safeWidthDp = 866f,
            safeHeightDp = 387f,
            preferredIconSizeDp = 60,
            dockSlotCount = 4,
            isTabletViewport = false,
            isLandscapeCompactHeight = true,
        )
        assertEquals(DockPlacement.END, dock.placement)
        assertTrue(
            "Vertical dock icon (${dock.iconSizeDp}dp) should sit in balanced 40..48dp range",
            dock.iconSizeDp in 40f..48f,
        )
        assertEquals(12f, dock.containerPaddingVerticalDp, 0.01f)
        val gridMaxWidth = HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
            screenWidthDp = (866f - dock.workspaceReserveEndDp).toInt(),
            columns = 4,
        )
        assertEquals(592, gridMaxWidth)
    }
}
