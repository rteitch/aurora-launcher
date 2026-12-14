package app.aurora.launcher.core.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemWallpaperParallaxTest {

    @Test
    fun `computeStepX returns 1f for single or invalid page counts and inverse span for multi-page`() {
        assertEquals(1f, SystemWallpaperParallax.computeStepX(0), 0.0001f)
        assertEquals(1f, SystemWallpaperParallax.computeStepX(1), 0.0001f)
        assertEquals(1f, SystemWallpaperParallax.computeStepX(2), 0.0001f)
        assertEquals(0.5f, SystemWallpaperParallax.computeStepX(3), 0.0001f)
        assertEquals(0.25f, SystemWallpaperParallax.computeStepX(5), 0.0001f)
    }

    @Test
    fun `resolveOffsetX centers when disabled or single page and clamps multi-page fraction`() {
        assertEquals(0.5f, SystemWallpaperParallax.resolveOffsetX(0.2f, pageCount = 3, parallaxEnabled = false), 0.0001f)
        assertEquals(0.5f, SystemWallpaperParallax.resolveOffsetX(0.9f, pageCount = 1, parallaxEnabled = true), 0.0001f)
        assertEquals(0.5f, SystemWallpaperParallax.resolveOffsetX(Float.NaN, pageCount = 3, parallaxEnabled = true), 0.0001f)
        assertEquals(0f, SystemWallpaperParallax.resolveOffsetX(-0.4f, pageCount = 3, parallaxEnabled = true), 0.0001f)
        assertEquals(0.37f, SystemWallpaperParallax.resolveOffsetX(0.37f, pageCount = 3, parallaxEnabled = true), 0.0001f)
        assertEquals(1f, SystemWallpaperParallax.resolveOffsetX(1.6f, pageCount = 3, parallaxEnabled = true), 0.0001f)
    }
}
