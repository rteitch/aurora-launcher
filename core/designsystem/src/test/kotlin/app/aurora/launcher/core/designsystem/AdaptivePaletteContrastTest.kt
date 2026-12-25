package app.aurora.launcher.core.designsystem

import androidx.compose.ui.graphics.Color
import app.aurora.launcher.core.model.WallpaperStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class AdaptivePaletteContrastTest {

    private fun linearizeChannel(channel: Float): Double {
        val c = channel.toDouble().coerceIn(0.0, 1.0)
        return if (c <= 0.04045) {
            c / 12.92
        } else {
            ((c + 0.055) / 1.055).pow(2.4)
        }
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearizeChannel(color.red) +
            0.7152 * linearizeChannel(color.green) +
            0.0722 * linearizeChannel(color.blue)

    private fun wcagContrastRatio(a: Color, b: Color): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val lighter = max(la, lb)
        val darker = min(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun `resolveWallpaperAdaptivePalette meets WCAG AA 4_5 contrast for all WallpaperStyle values in dark and light modes`() {
        val bases = listOf("Dark" to AuroraDarkPalette, "Light" to AuroraLightPalette)

        for ((modeName, base) in bases) {
            for (style in WallpaperStyle.entries) {
                val resolved = resolveWallpaperAdaptivePalette(
                    base = base,
                    style = style,
                    enabled = true,
                )

                val accentOnBg = wcagContrastRatio(resolved.accent, resolved.background)
                val accentOnSurface = wcagContrastRatio(resolved.accent, resolved.surface)
                val onAccentOnAccent = wcagContrastRatio(resolved.onAccent, resolved.accent)

                assertTrue(
                    "$modeName/$style accent on background contrast $accentOnBg < 4.5",
                    accentOnBg >= 4.5,
                )
                assertTrue(
                    "$modeName/$style accent on surface contrast $accentOnSurface < 4.5",
                    accentOnSurface >= 4.5,
                )
                assertTrue(
                    "$modeName/$style onAccent on accent contrast $onAccentOnAccent < 4.5",
                    onAccentOnAccent >= 4.5,
                )
                assertTrue(
                    "$modeName/$style glassFill alpha ${resolved.glassFill.alpha} should remain translucent",
                    resolved.glassFill.alpha in 0.15f..0.45f,
                )
            }
        }
    }

    @Test
    fun `resolveWallpaperAdaptivePalette returns base unchanged when disabled or for system and custom styles`() {
        for (style in WallpaperStyle.entries) {
            assertEquals(
                AuroraDarkPalette,
                resolveWallpaperAdaptivePalette(AuroraDarkPalette, style, enabled = false),
            )
            assertEquals(
                AuroraLightPalette,
                resolveWallpaperAdaptivePalette(AuroraLightPalette, style, enabled = false),
            )
        }

        for (passthroughStyle in listOf(WallpaperStyle.SYSTEM_WALLPAPER, WallpaperStyle.CUSTOM_IMAGE)) {
            assertEquals(
                AuroraDarkPalette,
                resolveWallpaperAdaptivePalette(AuroraDarkPalette, passthroughStyle, enabled = true),
            )
            assertEquals(
                AuroraLightPalette,
                resolveWallpaperAdaptivePalette(AuroraLightPalette, passthroughStyle, enabled = true),
            )
        }
    }

    @Test
    fun `resolveWallpaperAdaptivePalette produces distinct curated accents across wallpaper families`() {
        val representativeStyles = listOf(
            WallpaperStyle.BOREALIS_TWILIGHT,
            WallpaperStyle.SOLAR_FLARE,
            WallpaperStyle.MIDNIGHT_AURORA,
            WallpaperStyle.AURA_FLOW,
            WallpaperStyle.NORDIC_PINE,
            WallpaperStyle.PASTEL_SILK,
        )
        val darkAccents = representativeStyles.map {
            resolveWallpaperAdaptivePalette(AuroraDarkPalette, it, enabled = true).accent
        }.toSet()
        val lightAccents = representativeStyles.map {
            resolveWallpaperAdaptivePalette(AuroraLightPalette, it, enabled = true).accent
        }.toSet()

        assertEquals(representativeStyles.size, darkAccents.size)
        assertEquals(representativeStyles.size, lightAccents.size)
    }

    @Test
    fun `outline tokens meet WCAG 3_0 non-text contrast on surface and surfaceVariant`() {
        val palettes = listOf("Dark" to AuroraDarkPalette, "Light" to AuroraLightPalette)
        for ((name, palette) in palettes) {
            val onSurface = wcagContrastRatio(palette.outline, palette.surface)
            val onSurfaceVariant = wcagContrastRatio(palette.outline, palette.surfaceVariant)
            val onBackground = wcagContrastRatio(palette.outline, palette.background)
            assertTrue("$name outline on surface $onSurface < 3.0", onSurface >= 3.0)
            assertTrue("$name outline on surfaceVariant $onSurfaceVariant < 3.0", onSurfaceVariant >= 3.0)
            assertTrue("$name outline on background $onBackground < 3.0", onBackground >= 3.0)
        }
        assertTrue(wcagContrastRatio(AuroraDarkPalette.badgeRed, Color.White) >= 4.5)
    }
}
