package app.aurora.launcher.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
