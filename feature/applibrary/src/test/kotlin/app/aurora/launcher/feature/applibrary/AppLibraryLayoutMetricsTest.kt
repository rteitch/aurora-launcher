package app.aurora.launcher.feature.applibrary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLibraryLayoutMetricsTest {

    @Test
    fun `portrait phone uses 2 cluster columns and full two-row header`() {
        val metrics = computeAppLibraryLayoutMetrics(
            screenWidthDp = 411,
            screenHeightDp = 915,
            isTabletViewport = false,
        )

        assertFalse(metrics.isLandscapeCompactHeight)
        assertFalse(metrics.useCompactSingleRowHeader)
        assertEquals(2, metrics.clusterColumns)
        assertEquals(184, metrics.maxClusterCardWidthDp)
        assertEquals(14, metrics.clusterCardPaddingDp)
        assertEquals(8, metrics.clusterInnerSpacingDp)
        assertEquals(4, metrics.expandedClusterColumns)
        assertEquals(4, metrics.privateSpaceColumns)
    }

    @Test
    fun `wide landscape phone 915x411 uses 5 compact cluster columns and single-row header`() {
        val metrics = computeAppLibraryLayoutMetrics(
            screenWidthDp = 915,
            screenHeightDp = 411,
            isTabletViewport = false,
        )

        assertTrue(metrics.isLandscapeCompactHeight)
        assertTrue(metrics.useCompactSingleRowHeader)
        assertEquals(5, metrics.clusterColumns)
        assertEquals(168, metrics.maxClusterCardWidthDp)
        assertEquals(10, metrics.clusterCardPaddingDp)
        assertEquals(6, metrics.clusterInnerSpacingDp)
        assertEquals(7, metrics.expandedClusterColumns)
        assertEquals(6, metrics.privateSpaceColumns)
        assertEquals(1040, metrics.maxContentWidthDp)
    }

    @Test
    fun `compact landscape phone 800x360 uses 4 compact cluster columns and 6 expanded columns`() {
        val metrics = computeAppLibraryLayoutMetrics(
            screenWidthDp = 800,
            screenHeightDp = 360,
            isTabletViewport = false,
        )

        assertTrue(metrics.isLandscapeCompactHeight)
        assertTrue(metrics.useCompactSingleRowHeader)
        assertEquals(4, metrics.clusterColumns)
        assertEquals(168, metrics.maxClusterCardWidthDp)
        assertEquals(10, metrics.clusterCardPaddingDp)
        assertEquals(6, metrics.clusterInnerSpacingDp)
        assertEquals(6, metrics.expandedClusterColumns)
        assertEquals(6, metrics.privateSpaceColumns)
    }

    @Test
    fun `foldable 673x841 uses 3 cluster columns and portrait private space density`() {
        val metrics = computeAppLibraryLayoutMetrics(
            screenWidthDp = 673,
            screenHeightDp = 841,
            isTabletViewport = true,
        )

        assertFalse(metrics.isLandscapeCompactHeight)
        assertFalse(metrics.useCompactSingleRowHeader)
        assertEquals(3, metrics.clusterColumns)
        assertEquals(184, metrics.maxClusterCardWidthDp)
        assertEquals(14, metrics.clusterCardPaddingDp)
        assertEquals(8, metrics.clusterInnerSpacingDp)
        assertEquals(6, metrics.expandedClusterColumns)
        assertEquals(4, metrics.privateSpaceColumns)
    }

    @Test
    fun `tablet 1280x800 uses 5 cluster columns, 7 expanded columns, and full header`() {
        val metrics = computeAppLibraryLayoutMetrics(
            screenWidthDp = 1280,
            screenHeightDp = 800,
            isTabletViewport = true,
        )

        assertFalse(metrics.isLandscapeCompactHeight)
        assertFalse(metrics.useCompactSingleRowHeader)
        assertEquals(5, metrics.clusterColumns)
        assertEquals(184, metrics.maxClusterCardWidthDp)
        assertEquals(14, metrics.clusterCardPaddingDp)
        assertEquals(8, metrics.clusterInnerSpacingDp)
        assertEquals(7, metrics.expandedClusterColumns)
        assertEquals(6, metrics.privateSpaceColumns)
        assertEquals(1040, metrics.maxContentWidthDp)
    }

    @Test
    fun `resolveScrubberScrollIndex finds exact section or nearest neighbor`() {
        val sections = mapOf("A" to 0, "D" to 4, "M" to 12, "#" to 20)

        assertEquals(0, resolveScrubberScrollIndex("A", sections))
        assertEquals(4, resolveScrubberScrollIndex("D", sections))
        assertEquals(20, resolveScrubberScrollIndex("#", sections))
        assertEquals(4, resolveScrubberScrollIndex("C", sections))
        assertEquals(0, resolveScrubberScrollIndex("B", sections))
        assertNull(resolveScrubberScrollIndex("A", emptyMap()))
    }

    @Test
    fun `selectDisplayedScrubberLetters adapts to compact landscape heights without overflow`() {
        val full = selectDisplayedScrubberLetters(maxHeightDp = 600, populatedLetters = setOf("A", "M"))
        assertEquals(27, full.size)
        assertEquals("A", full.first())
        assertEquals("#", full.last())

        val compactPopulated = selectDisplayedScrubberLetters(maxHeightDp = 240, populatedLetters = setOf("M", "A", "#"))
        assertEquals(listOf("A", "M", "#"), compactPopulated)

        val allLetters = ALPHABET_SCRUBBER_LETTERS.toSet()
        val compactFull = selectDisplayedScrubberLetters(maxHeightDp = 240, populatedLetters = allLetters)
        assertTrue(compactFull.size <= 16)
        assertEquals("A", compactFull.first())
        assertEquals("#", compactFull.last())

        val largeFont = selectDisplayedScrubberLetters(maxHeightDp = 600, populatedLetters = allLetters, fontScale = 1.5f)
        assertTrue(largeFont.size <= 16)
        assertEquals("A", largeFont.first())
        assertEquals("#", largeFont.last())
    }

    @Test
    fun `shouldCenterCompactCategoryCluster centers only 1 or 2 app clusters`() {
        assertFalse(shouldCenterCompactCategoryCluster(0))
        assertTrue(shouldCenterCompactCategoryCluster(1))
        assertTrue(shouldCenterCompactCategoryCluster(2))
        assertFalse(shouldCenterCompactCategoryCluster(3))
        assertFalse(shouldCenterCompactCategoryCluster(4))
        assertFalse(shouldCenterCompactCategoryCluster(8))
    }

    @Test
    fun `shouldDismissModalPullDown checks drag threshold cleanly`() {
        assertFalse(shouldDismissModalPullDown(dragOffsetPx = -12f, thresholdPx = 72f))
        assertFalse(shouldDismissModalPullDown(dragOffsetPx = 71.5f, thresholdPx = 72f))
        assertTrue(shouldDismissModalPullDown(dragOffsetPx = 72f, thresholdPx = 72f))
        assertTrue(shouldDismissModalPullDown(dragOffsetPx = 100f, thresholdPx = 72f))
    }

    @Test
    fun `shouldShowAlphabeticalRowDivider renders hairline only between adjacent rows in a section`() {
        assertFalse(shouldShowAlphabeticalRowDivider(itemIndex = 0, sectionSize = 0))
        assertFalse(shouldShowAlphabeticalRowDivider(itemIndex = 0, sectionSize = 1))
        assertFalse(shouldShowAlphabeticalRowDivider(itemIndex = -1, sectionSize = 3))
        assertTrue(shouldShowAlphabeticalRowDivider(itemIndex = 0, sectionSize = 3))
        assertTrue(shouldShowAlphabeticalRowDivider(itemIndex = 1, sectionSize = 3))
        assertFalse(shouldShowAlphabeticalRowDivider(itemIndex = 2, sectionSize = 3))
    }

    @Test
    fun `buildAlphabeticalSectionIndexMap keeps scrubber header indices exact with inline row dividers`() {
        val sections = listOf(
            "A" to listOf("Alpha", "Aurora"),
            "C" to listOf("Calendar"),
            "M" to listOf("Maps", "Music", "Messages"),
        )
        val indexMap = buildAlphabeticalSectionIndexMap(sections)

        assertEquals(mapOf("A" to 0, "C" to 3, "M" to 5), indexMap)
        assertEquals(0, resolveScrubberScrollIndex("A", indexMap))
        assertEquals(3, resolveScrubberScrollIndex("C", indexMap))
        assertEquals(5, resolveScrubberScrollIndex("M", indexMap))
        assertEquals(3, resolveScrubberScrollIndex("B", indexMap))
    }

    @Test
    fun `resolveCompactHeaderPlan guarantees at least 180dp for search pill across widths and font scales`() {
        // Wide compact landscape phone (e.g. 800x360 minus insets = ~720dp): single row with title + >=180dp search pill
        val wide = resolveCompactHeaderPlan(availableWidthDp = 720, hasCloseButton = true, fontScale = 1.0f)
        assertFalse(wide.useTwoRowFallback)
        assertTrue(wide.showTitle)
        assertTrue(wide.maxTitleWidthDp >= 96)

        // Medium compact landscape with localized title & 1.15x font scale: drops title to keep search pill >= 180dp
        val medium = resolveCompactHeaderPlan(availableWidthDp = 450, hasCloseButton = true, fontScale = 1.15f)
        assertFalse(medium.useTwoRowFallback)
        assertFalse(medium.showTitle)

        // Very narrow landscape / split screen with large font scale: falls back to 2-row compact header
        val narrow = resolveCompactHeaderPlan(availableWidthDp = 380, hasCloseButton = true, fontScale = 1.3f)
        assertTrue(narrow.useTwoRowFallback)
        assertTrue(narrow.showTitle)
    }
}
