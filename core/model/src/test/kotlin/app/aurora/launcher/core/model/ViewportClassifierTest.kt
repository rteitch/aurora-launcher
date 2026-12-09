package app.aurora.launcher.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewportClassifierTest {

    @Test
    fun `portrait phone is neither tablet nor landscape compact height`() {
        assertFalse(ViewportClassifier.isTabletViewport(360, 360, 800))
        assertFalse(ViewportClassifier.isLandscapeCompactHeight(360, 800))
    }

    @Test
    fun `landscape phone is not falsely classified as tablet and triggers compact landscape mode`() {
        assertFalse(ViewportClassifier.isTabletViewport(360, 800, 360))
        assertTrue(ViewportClassifier.isLandscapeCompactHeight(800, 360))

        assertFalse(ViewportClassifier.isTabletViewport(412, 915, 412))
        assertTrue(ViewportClassifier.isLandscapeCompactHeight(915, 412))
    }

    @Test
    fun `high-dpi tablet in landscape classifies as tablet and not compact phone landscape`() {
        assertTrue(ViewportClassifier.isTabletViewport(533, 853, 533))
        assertFalse(ViewportClassifier.isLandscapeCompactHeight(853, 533))
    }

    @Test
    fun `standard tablet and unfolded foldable classify as tablet in both orientations`() {
        assertTrue(ViewportClassifier.isTabletViewport(600, 600, 960))
        assertTrue(ViewportClassifier.isTabletViewport(600, 960, 600))
        assertTrue(ViewportClassifier.isTabletViewport(673, 673, 841))
        assertFalse(ViewportClassifier.isLandscapeCompactHeight(960, 600))
    }
}
