package app.aurora.launcher.core.platform

import android.util.DisplayMetrics
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DepthAndCrispIconTest {

    @Test
    fun `resolveIconRequestDensityDpi upgrades 160dpi VistaTab 10 tablet to xxhdpi and xxxhdpi`() {
        // itel VistaTab 10 (1280x800 mdpi 160dpi low-RAM tablet)
        assertEquals(
            DisplayMetrics.DENSITY_XXHIGH,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 160, targetSizePx = 144),
        )
        assertEquals(
            DisplayMetrics.DENSITY_XXHIGH,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 160, targetSizePx = 168),
        )
        assertEquals(
            DisplayMetrics.DENSITY_XXXHIGH,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 160, targetSizePx = 192),
        )
        assertEquals(
            DisplayMetrics.DENSITY_XXXHIGH,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 160, targetSizePx = 256),
        )
        // High-DPI phones retain native DPI when higher than xxhdpi floor, and bump to xxxhdpi at >=192px.
        assertEquals(
            560,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 560, targetSizePx = 160),
        )
        assertEquals(
            DisplayMetrics.DENSITY_XXXHIGH,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 560, targetSizePx = 192),
        )
        // Zero / unknown density still enforces crisp xxhdpi/xxxhdpi floor.
        assertEquals(
            DisplayMetrics.DENSITY_XXHIGH,
            IconCacheAndLoader.resolveIconRequestDensityDpi(deviceDensityDpi = 0, targetSizePx = 128),
        )
    }

    @Test
    fun `IconCacheAndLoader v2 cache keys invalidate legacy disk cache entries`() {
        val key = ComponentKey("com.example.browser", "MainActivity", 0L)
        assertTrue(IconCacheAndLoader.buildCacheKey(key, null, null).startsWith("v2||"))
        assertTrue(IconCacheAndLoader.buildCacheKey(key, "com.example.pack", null).startsWith("v2|com.example.pack|"))
        assertTrue(
            IconCacheAndLoader.buildShortcutCacheKey("com.example.chat", "dm_1", 0L, null)
                .startsWith("v2|sc||"),
        )
        assertTrue(
            IconCacheAndLoader.buildShortcutCacheKey("com.example.chat", "dm_1", 0L, "com.example.pack")
                .startsWith("v2|sc|com.example.pack|"),
        )
    }

    @Test
    fun `stepDepthTilt suppresses small sensor noise inside deadzone`() {
        val steady = stepDepthTilt(
            current = DepthTiltState.Zero,
            rawX = 0.015f,
            rawY = -0.025f,
            smoothing = 0.14f,
            deadzone = 0.025f,
        )
        assertEquals(DepthTiltState.Zero, steady)
    }

    @Test
    fun `stepDepthTilt clamps out-of-range inputs and converges smoothly`() {
        val firstStep = stepDepthTilt(
            current = DepthTiltState.Zero,
            rawX = 3.5f,
            rawY = -5.0f,
            smoothing = 0.14f,
            deadzone = 0.025f,
        )
        assertEquals(0.14f, firstStep.tiltX, 0.0001f)
        assertEquals(-0.14f, firstStep.tiltY, 0.0001f)

        var state = firstStep
        repeat(60) {
            val next = stepDepthTilt(state, rawX = 1f, rawY = -1f, smoothing = 0.14f, deadzone = 0.025f)
            assertTrue(next.tiltX >= state.tiltX)
            assertTrue(next.tiltY <= state.tiltY)
            assertTrue(next.tiltX in -1f..1f)
            assertTrue(next.tiltY in -1f..1f)
            state = next
        }
        assertTrue(state.tiltX > 0.99f)
        assertTrue(state.tiltY < -0.99f)

        // Returning to neutral converges cleanly back to exact Zero.
        repeat(80) {
            state = stepDepthTilt(state, rawX = 0f, rawY = 0f, smoothing = 0.14f, deadzone = 0.025f)
        }
        assertEquals(DepthTiltState.Zero, state)
    }

    @Test
    fun `stepDepthTilt handles non-finite inputs safely without corrupting state`() {
        val current = DepthTiltState(tiltX = 0.35f, tiltY = -0.2f)
        assertEquals(current, stepDepthTilt(current, rawX = Float.NaN, rawY = 0.5f))
        assertEquals(current, stepDepthTilt(current, rawX = 0.5f, rawY = Float.POSITIVE_INFINITY))
        assertEquals(current, stepDepthTilt(current, rawX = Float.NEGATIVE_INFINITY, rawY = 0f))

        val recovered = stepDepthTilt(
            current = DepthTiltState(Float.NaN, Float.POSITIVE_INFINITY),
            rawX = 0.5f,
            rawY = -0.5f,
        )
        assertTrue(recovered.tiltX.isFinite() && abs(recovered.tiltX) > 0f)
        assertTrue(recovered.tiltY.isFinite() && abs(recovered.tiltY) > 0f)
    }

    @Test
    fun `LauncherSettings enables depth effect and tilt parallax by default`() {
        val defaults = LauncherSettings()
        assertTrue(defaults.depthEffectEnabled)
        assertTrue(defaults.depthTiltParallaxEnabled)

        val disabled = defaults.copy(
            depthEffectEnabled = false,
            depthTiltParallaxEnabled = false,
        )
        assertFalse(disabled.depthEffectEnabled)
        assertFalse(disabled.depthTiltParallaxEnabled)
    }
}
