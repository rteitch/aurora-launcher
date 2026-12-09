package app.aurora.launcher.core.designsystem

import app.aurora.launcher.core.model.GlassTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ParallaxAndGlassTest {

    @Test
    fun `computeParallaxOffsets returns Zero for zero fraction non-finite inputs or invalid viewport`() {
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = 0f, widthPx = 1080f, density = 3f))
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = Float.NaN, widthPx = 1080f))
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = Float.POSITIVE_INFINITY, widthPx = 1080f))
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = Float.NEGATIVE_INFINITY, widthPx = 1080f))
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = 0.5f, widthPx = 0f))
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = 0.5f, widthPx = -400f))
        assertEquals(ParallaxOffsets.Zero, computeParallaxOffsets(fraction = 0.5f, widthPx = 1080f, density = 0f))
        assertEquals(1f, ParallaxOffsets.Zero.customImageScale, 0.0001f)
    }

    @Test
    fun `computeParallaxOffsets clamps out-of-range fractions to negative one through one`() {
        val clampedHigh = computeParallaxOffsets(fraction = 3.5f, widthPx = 1080f, density = 3f)
        val exactHigh = computeParallaxOffsets(fraction = 1f, widthPx = 1080f, density = 3f)
        assertEquals(exactHigh, clampedHigh)

        val clampedLow = computeParallaxOffsets(fraction = -2.75f, widthPx = 1080f, density = 3f)
        val exactLow = computeParallaxOffsets(fraction = -1f, widthPx = 1080f, density = 3f)
        assertEquals(exactLow, clampedLow)
    }

    @Test
    fun `computeParallaxOffsets enforces multi-plane depth ordering and overscan safety margin`() {
        val density = 3f
        val widthPx = 1176f
        val positive = computeParallaxOffsets(fraction = 1f, widthPx = widthPx, density = density)
        val negative = computeParallaxOffsets(fraction = -1f, widthPx = widthPx, density = density)

        assertEquals(PARALLAX_BACK_MAX_DP * density, abs(positive.backPx), 0.01f)
        assertEquals(PARALLAX_MID_MAX_DP * density, abs(positive.midPx), 0.01f)
        assertEquals(PARALLAX_FOREGROUND_MAX_DP * density, abs(positive.foregroundPx), 0.01f)

        assertTrue(abs(positive.backPx) > 0f)
        assertTrue(abs(positive.backPx) < abs(positive.midPx))
        assertTrue(abs(positive.midPx) < abs(positive.foregroundPx))
        assertTrue(positive.overscanPx > abs(positive.foregroundPx))

        // Swiping in opposite directions produces mirror-symmetric shifts.
        assertEquals(-positive.backPx, negative.backPx, 0.001f)
        assertEquals(-positive.midPx, negative.midPx, 0.001f)
        assertEquals(-positive.foregroundPx, negative.foregroundPx, 0.001f)
        assertEquals(-positive.customImageTranslationPx, negative.customImageTranslationPx, 0.001f)
    }

    @Test
    fun `computeParallaxOffsets supports two-argument call and scales linearly with fraction`() {
        val half = computeParallaxOffsets(fraction = 0.5f, widthPx = 1080f)
        val full = computeParallaxOffsets(fraction = 1f, widthPx = 1080f)

        assertEquals(full.backPx * 0.5f, half.backPx, 0.001f)
        assertEquals(full.midPx * 0.5f, half.midPx, 0.001f)
        assertEquals(full.foregroundPx * 0.5f, half.foregroundPx, 0.001f)
        assertEquals(full.customImageTranslationPx * 0.5f, half.customImageTranslationPx, 0.001f)
    }

    @Test
    fun `computeParallaxOffsets keeps custom image translation strictly within 1_08x overscan margin`() {
        val widths = listOf(360f, 1080f, 1440f, 2560f)
        val fractions = listOf(-1f, -0.5f, 0.25f, 1f)

        for (width in widths) {
            for (fraction in fractions) {
                val offsets = computeParallaxOffsets(fraction = fraction, widthPx = width, density = 3f)
                assertEquals(CUSTOM_IMAGE_PARALLAX_SCALE, offsets.customImageScale, 0.0001f)
                val maxEdgeSafeShift = width * (offsets.customImageScale - 1f) * 0.5f
                assertTrue(
                    "Translation ${offsets.customImageTranslationPx} exceeded edge-safe margin $maxEdgeSafeShift for width=$width",
                    abs(offsets.customImageTranslationPx) < maxEdgeSafeShift,
                )
            }
        }
    }

    @Test
    fun `computeParallaxOffsets stays proportional on compact preview widths`() {
        val offsets = computeParallaxOffsets(fraction = 1f, widthPx = 120f, density = 1f)
        assertTrue(abs(offsets.backPx) > 0f)
        assertTrue(abs(offsets.backPx) < abs(offsets.midPx))
        assertTrue(abs(offsets.midPx) < abs(offsets.foregroundPx))
        assertTrue(abs(offsets.foregroundPx) <= 120f * 0.17f + 0.01f)
        assertTrue(offsets.overscanPx > abs(offsets.foregroundPx))
    }

    @Test
    fun `shouldRenderGlassBackdropBlur gates on backdrop content positive radius API 31 and non-solid tier`() {
        assertTrue(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = true,
                blurRadiusDp = 28,
                sdkInt = 33,
                tier = GlassTier.TIER_A_AGSL,
            ),
        )
        assertTrue(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = true,
                blurRadiusDp = 24,
                sdkInt = 31,
                tier = GlassTier.TIER_B_BLUR,
            ),
        )
        assertFalse(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = true,
                blurRadiusDp = 28,
                sdkInt = 34,
                tier = GlassTier.TIER_C_SOLID,
            ),
        )
        assertFalse(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = true,
                blurRadiusDp = 24,
                sdkInt = 30,
                tier = GlassTier.TIER_B_BLUR,
            ),
        )
        assertFalse(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = true,
                blurRadiusDp = 0,
                sdkInt = 34,
                tier = GlassTier.TIER_A_AGSL,
            ),
        )
        assertFalse(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = true,
                blurRadiusDp = -12,
                sdkInt = 34,
                tier = GlassTier.TIER_A_AGSL,
            ),
        )
        assertFalse(
            shouldRenderGlassBackdropBlur(
                hasBackdropContent = false,
                blurRadiusDp = 28,
                sdkInt = 34,
                tier = GlassTier.TIER_A_AGSL,
            ),
        )
    }

    @Test
    fun `AURORA_GLASS_AGSL defines optical rim refraction uniforms and premultiplied output`() {
        val shaderCodeWithoutComments = AURORA_GLASS_AGSL
            .lineSequence()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(shaderCodeWithoutComments.contains("uniform float2 resolution;"))
        assertTrue(shaderCodeWithoutComments.contains("uniform float cornerRadiusPx;"))
        assertTrue(shaderCodeWithoutComments.contains("uniform half4 baseTint;"))
        assertTrue(shaderCodeWithoutComments.contains("uniform half4 edgeTint;"))
        assertTrue(shaderCodeWithoutComments.contains("uniform half4 accentTint;"))
        assertTrue(shaderCodeWithoutComments.contains("half4 main(float2 fragCoord)"))
        assertTrue(shaderCodeWithoutComments.contains("surfaceRgb * outAlpha"))
        assertFalse(shaderCodeWithoutComments.contains("pow("))
    }
}
