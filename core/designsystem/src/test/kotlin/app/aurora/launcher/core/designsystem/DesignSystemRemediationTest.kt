package app.aurora.launcher.core.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesignSystemRemediationTest {

    @Test
    fun `resolveSystemWallpaperPreviewGradient handles empty, single, and multi-stop system colors`() {
        val fallback = listOf(Color(0xFF111111), Color(0xFF222222))

        assertEquals(
            fallback,
            resolveSystemWallpaperPreviewGradient(emptyList(), fallback),
        )

        val single = resolveSystemWallpaperPreviewGradient(listOf(0xFF336699.toInt()), fallback)
        assertEquals(3, single.size)
        assertEquals(Color(0xFF336699), single[1])

        val multi = resolveSystemWallpaperPreviewGradient(
            listOf(0x80102030.toInt(), 0xFF405060.toInt(), 0xFF708090.toInt()),
            fallback,
        )
        assertEquals(3, multi.size)
        assertEquals(1f, multi[0].alpha, 0.001f)
        assertEquals(Color(0xFF405060), multi[1])
        assertEquals(Color(0xFF708090), multi[2])
    }

    @Test
    fun `AuroraSystemClockBatteryState defaults preserve lightweight immutable fields`() {
        val state = AuroraSystemClockBatteryState(
            epochMinute = 29_000_000L,
            epochDay = 20_100L,
            batteryPercent = null,
        )
        assertEquals(29_000_000L, state.epochMinute)
        assertEquals(20_100L, state.epochDay)
        assertNull(state.batteryPercent)
        assertEquals(false, state.isCharging)
        assertEquals(0, state.refreshNonce)
    }
}
