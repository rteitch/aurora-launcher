package app.aurora.launcher.core.designsystem

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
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

    @Test
    fun `computeDepthPlaneOffsets returns Zero when disabled, idle, or given invalid bounds`() {
        assertEquals(
            DepthPlaneOffsets.Zero,
            computeDepthPlaneOffsets(
                parallaxFraction = 0.5f,
                tiltX = 0.8f,
                tiltY = -0.6f,
                widthPx = 1080f,
                heightPx = 2400f,
                density = 3f,
                depthEffectEnabled = false,
            ),
        )
        assertEquals(
            DepthPlaneOffsets.Zero,
            computeDepthPlaneOffsets(
                parallaxFraction = 0f,
                tiltX = 0f,
                tiltY = 0f,
                widthPx = 1080f,
                heightPx = 2400f,
                density = 3f,
            ),
        )
        assertEquals(
            DepthPlaneOffsets.Zero,
            computeDepthPlaneOffsets(
                parallaxFraction = 0.5f,
                tiltX = 0.5f,
                tiltY = 0.5f,
                widthPx = 0f,
                heightPx = 800f,
                density = 1f,
            ),
        )
        assertEquals(
            DepthPlaneOffsets.Zero,
            computeDepthPlaneOffsets(
                parallaxFraction = 0.5f,
                tiltX = 0.5f,
                tiltY = 0.5f,
                widthPx = 1280f,
                heightPx = -10f,
                density = 1f,
            ),
        )
    }

    @Test
    fun `computeDepthPlaneOffsets enforces 2D tilt depth ordering on phones and VistaTab 10 tablets`() {
        // 3x density phone
        val phone = computeDepthPlaneOffsets(
            parallaxFraction = 0f,
            tiltX = 1f,
            tiltY = -1f,
            widthPx = 1080f,
            heightPx = 2400f,
            density = 3f,
        )
        assertEquals(TILT_BACK_MAX_DP * 3f, abs(phone.backX), 0.01f)
        assertEquals(TILT_MID_MAX_DP * 3f, abs(phone.midX), 0.01f)
        assertEquals(TILT_FOREGROUND_MAX_DP * 3f, abs(phone.foregroundX), 0.01f)
        assertEquals(TILT_BACK_MAX_DP * 3f, abs(phone.backY), 0.01f)
        assertEquals(TILT_MID_MAX_DP * 3f, abs(phone.midY), 0.01f)
        assertEquals(TILT_FOREGROUND_MAX_DP * 3f, abs(phone.foregroundY), 0.01f)
        assertTrue(abs(phone.backX) < abs(phone.midX) && abs(phone.midX) < abs(phone.foregroundX))
        assertTrue(phone.overscanX > abs(phone.foregroundX))
        assertTrue(phone.overscanY > abs(phone.foregroundY))

        // 1x mdpi VistaTab 10 landscape tablet (1280x800)
        val tablet = computeDepthPlaneOffsets(
            parallaxFraction = 0.5f,
            tiltX = 3.0f, // clamps to 1f
            tiltY = -4.0f, // clamps to -1f
            widthPx = 1280f,
            heightPx = 800f,
            density = 1f,
        )
        val exactTablet = computeDepthPlaneOffsets(
            parallaxFraction = 0.5f,
            tiltX = 1f,
            tiltY = -1f,
            widthPx = 1280f,
            heightPx = 800f,
            density = 1f,
        )
        assertEquals(exactTablet, tablet)
        assertTrue(tablet.overscanX > abs(tablet.foregroundX))
        assertTrue(tablet.overscanY > abs(tablet.foregroundY))
    }

    @Test
    fun `computeDepthPlaneOffsets keeps 2D custom image shift strictly inside 1_08x overscan margin`() {
        val viewports = listOf(1080f to 2400f, 1280f to 800f, 2560f to 1600f, 360f to 640f)
        for ((w, h) in viewports) {
            for (p in listOf(-1f, 0f, 1f)) {
                for (tx in listOf(-1f, 0f, 1f)) {
                    for (ty in listOf(-1f, 0f, 1f)) {
                        if (p == 0f && tx == 0f && ty == 0f) continue
                        val offsets = computeDepthPlaneOffsets(
                            parallaxFraction = p,
                            tiltX = tx,
                            tiltY = ty,
                            widthPx = w,
                            heightPx = h,
                            density = 2f,
                        )
                        assertEquals(CUSTOM_IMAGE_PARALLAX_SCALE, offsets.customImageScale, 0.0001f)
                        val maxSafeX = w * (offsets.customImageScale - 1f) * 0.5f
                        val maxSafeY = h * (offsets.customImageScale - 1f) * 0.5f
                        assertTrue(abs(offsets.customImageTranslationX) < maxSafeX)
                        assertTrue(abs(offsets.customImageTranslationY) < maxSafeY)
                    }
                }
            }
        }
    }

    @Test
    fun `sanitizeRenameTextFieldValue preserves cursor on middle edits, max length, and line breaks`() {
        // Normal edit preserves exact incoming value and selection
        val prev = TextFieldValue("Aurora", selection = TextRange(6))
        val normal = TextFieldValue("Aurora Notes", selection = TextRange(12))
        assertEquals(normal, sanitizeRenameTextFieldValue(prev, normal, maxLength = 40))

        // Typing at max length in middle does not jump cursor to end or drop trailing characters
        val full = TextFieldValue("1234567890", selection = TextRange(4))
        val typedAtMax = TextFieldValue("1234X567890", selection = TextRange(5))
        val sanitizedAtMax = sanitizeRenameTextFieldValue(full, typedAtMax, maxLength = 10)
        assertEquals("1234567890", sanitizedAtMax.text)
        assertEquals(TextRange(4), sanitizedAtMax.selection)

        // Stripping line breaks adjusts cursor position accurately
        val pastedLineBreak = TextFieldValue("My\nApp", selection = TextRange(3))
        val sanitizedBreak = sanitizeRenameTextFieldValue(prev, pastedLineBreak, maxLength = 40)
        assertEquals("MyApp", sanitizedBreak.text)
        assertEquals(TextRange(2), sanitizedBreak.selection)

        // Verify LauncherSettings depth defaults
        val defaults = LauncherSettings()
        assertTrue(defaults.depthEffectEnabled)
        assertTrue(defaults.depthTiltParallaxEnabled)
    }

    @Test
    fun `all 12 curated presets define unique luminous potato specs and bottom-28-percent depth crests`() {
        val presets = WallpaperStyle.curatedPresets
        assertEquals(12, presets.size)

        val potatoSpecs = presets.map { potatoWallpaperSpecFor(it) }
        assertEquals(12, potatoSpecs.toSet().size)
        for ((preset, spec) in presets.zip(potatoSpecs)) {
            assertTrue("$preset should have multi-stop base colors", spec.baseColors.size >= 4)
            assertTrue("$preset bloom color should be visible", spec.bloomColor.alpha > 0.4f)
            assertTrue("$preset bloom X in bounds", spec.bloomX in 0f..1f)
            assertTrue("$preset bloom Y in bounds", spec.bloomY in 0f..1f)
        }

        val depthSpecs = presets.map { foregroundDepthCrestSpecFor(it, isDarkPalette = !it.isLightBackdrop) }
        assertEquals(12, depthSpecs.toSet().size)
        for ((preset, spec) in presets.zip(depthSpecs)) {
            assertTrue("$preset rim should be luminous", spec.rimColor.alpha >= 0.5f)
            assertTrue("$preset glow should be visible", spec.glowColor.alpha >= 0.2f)
            assertTrue("$preset y0 in bottom 28%", spec.y0 in 0.72f..0.95f)
            assertTrue("$preset y1 in bottom 28%", spec.y1 in 0.72f..0.95f)
            assertTrue("$preset y2 in bottom 28%", spec.y2 in 0.72f..0.95f)
            assertTrue("$preset y3 in bottom 28%", spec.y3 in 0.72f..0.95f)
        }
    }

    @Test
    fun `prominent foreground depth crest rises smoothly into bottom 32 percent with richer translucent veil for all 12 presets`() {
        val presets = WallpaperStyle.curatedPresets
        val prominentSpecs = presets.map {
            foregroundDepthCrestSpecFor(it, isDarkPalette = !it.isLightBackdrop, prominent = true)
        }
        assertEquals(12, prominentSpecs.toSet().size)

        for (preset in presets) {
            val isDark = !preset.isLightBackdrop
            val subtle = foregroundDepthCrestSpecFor(preset, isDarkPalette = isDark, prominent = false)
            val prominent = foregroundDepthCrestSpecFor(preset, isDarkPalette = isDark, prominent = true)

            assertTrue("$preset prominent peak should rise above subtle crest", prominent.y1 < subtle.y1)
            assertTrue("$preset prominent y0 should rise above subtle y0", prominent.y0 < subtle.y0)
            assertTrue("$preset prominent peak stays inside bottom ~32%", prominent.y1 in 0.67f..0.74f)
            assertTrue("$preset prominent ridge stays inside bottom ~32%", prominent.y0 in 0.68f..0.88f)
            assertTrue("$preset prominent ridge stays inside bottom ~32%", prominent.y2 in 0.72f..0.88f)
            assertTrue("$preset prominent ridge stays inside bottom ~32%", prominent.y3 in 0.68f..0.86f)
            assertTrue("$preset prominent fill richer than subtle", prominent.topColor.alpha > subtle.topColor.alpha)
            assertTrue("$preset prominent fill keeps clock legible", prominent.topColor.alpha <= 0.70f)
            assertTrue("$preset prominent rim luminous", prominent.rimColor.alpha >= subtle.rimColor.alpha)
            assertTrue("$preset prominent glow richer", prominent.glowColor.alpha > subtle.glowColor.alpha)
        }
    }

    @Test
    fun `computeDepthCrestFeatherAlpha melts left right and bottom edges to zero for prominent crests`() {
        val feather = PROMINENT_DEPTH_CREST_FEATHER
        assertEquals(0.14f, feather.horizontalFadeStartFraction, 0.0001f)
        assertEquals(0.86f, feather.horizontalFadeEndFraction, 0.0001f)

        // Subtle (non-prominent) crests pass through untouched.
        assertEquals(1f, computeDepthCrestFeatherAlpha(0f, 1f, prominent = false), 0.0001f)
        assertEquals(1f, computeDepthCrestFeatherAlpha(1f, 0.5f, prominent = false), 0.0001f)

        // Prominent crest edges dissolve completely to transparent.
        assertEquals(0f, computeDepthCrestFeatherAlpha(0f, 0.72f, prominent = true), 0.0001f)
        assertEquals(0f, computeDepthCrestFeatherAlpha(1f, 0.72f, prominent = true), 0.0001f)
        assertEquals(0f, computeDepthCrestFeatherAlpha(0.5f, 1f, prominent = true), 0.0001f)
        assertEquals(0f, computeDepthCrestFeatherAlpha(0f, 1f, prominent = true), 0.0001f)
        assertEquals(0f, computeDepthCrestFeatherAlpha(Float.NaN, 0.5f, prominent = true), 0.0001f)

        // Interior stays crisp at full opacity and ramps symmetrically on left/right edges.
        assertEquals(1f, computeDepthCrestFeatherAlpha(0.5f, 0.72f, prominent = true), 0.0001f)
        assertEquals(1f, computeDepthCrestFeatherAlpha(0.14f, 0.78f, prominent = true), 0.0001f)
        assertEquals(1f, computeDepthCrestFeatherAlpha(0.86f, 0.78f, prominent = true), 0.0001f)
        val leftMid = computeDepthCrestFeatherAlpha(0.07f, 0.72f, prominent = true)
        val rightMid = computeDepthCrestFeatherAlpha(0.93f, 0.72f, prominent = true)
        assertEquals(0.5f, leftMid, 0.001f)
        assertEquals(leftMid, rightMid, 0.001f)

        // Bottom edge fades monotonically down to 0.
        val bottomUpper = computeDepthCrestFeatherAlpha(0.5f, 0.85f, prominent = true)
        val bottomMid = computeDepthCrestFeatherAlpha(0.5f, 0.92f, prominent = true)
        val bottomLower = computeDepthCrestFeatherAlpha(0.5f, 0.96f, prominent = true)
        assertTrue(bottomUpper in 0f..1f && bottomUpper < 1f)
        assertTrue(bottomMid < bottomUpper)
        assertTrue(bottomLower < bottomMid && bottomLower > 0f)
    }

    @Test
    fun `resolveAppIconPressScale compresses only when pressed enabled outside edit mode and motion allowed`() {
        assertEquals(
            APP_ICON_PRESSED_SCALE,
            resolveAppIconPressScale(isPressed = true, enabled = true, isEditMode = false, reduceMotion = false),
            0.0001f,
        )
        assertEquals(
            1f,
            resolveAppIconPressScale(isPressed = false, enabled = true, isEditMode = false, reduceMotion = false),
            0.0001f,
        )
        assertEquals(
            1f,
            resolveAppIconPressScale(isPressed = true, enabled = false, isEditMode = false, reduceMotion = false),
            0.0001f,
        )
        assertEquals(
            1f,
            resolveAppIconPressScale(isPressed = true, enabled = true, isEditMode = true, reduceMotion = false),
            0.0001f,
        )
        assertEquals(
            1f,
            resolveAppIconPressScale(isPressed = true, enabled = true, isEditMode = false, reduceMotion = true),
            0.0001f,
        )
    }

    @Test
    fun `shouldShowSwipeUpIndicator shows only when swipe-up gesture is configured outside edit mode`() {
        assertTrue(shouldShowSwipeUpIndicator(hasSwipeUpGesture = true, isEditMode = false))
        assertFalse(shouldShowSwipeUpIndicator(hasSwipeUpGesture = true, isEditMode = true))
        assertFalse(shouldShowSwipeUpIndicator(hasSwipeUpGesture = false, isEditMode = false))
        assertFalse(shouldShowSwipeUpIndicator(hasSwipeUpGesture = false, isEditMode = true))
    }

    @Test
    fun `live home preview helpers resolve dock, bottom search pill, grid counts, and label resources`() {
        assertTrue(shouldShowPreviewDock(HomeLayoutStyle.CLASSIC_GRID, showDock = true))
        assertFalse(shouldShowPreviewDock(HomeLayoutStyle.CLASSIC_GRID, showDock = false))
        assertTrue(shouldShowPreviewDock(HomeLayoutStyle.THUMB_REACH, showDock = true))
        assertFalse(shouldShowPreviewDock(HomeLayoutStyle.THUMB_REACH, showDock = false))
        assertFalse(shouldShowPreviewDock(HomeLayoutStyle.FOCUS_LIST, showDock = true))
        assertFalse(shouldShowPreviewDock(HomeLayoutStyle.FOCUS_LIST, showDock = false))

        assertTrue(shouldShowPreviewDock(LauncherSettings(homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID, showDock = true)))
        assertFalse(shouldShowPreviewDock(LauncherSettings(homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST, showDock = true)))

        assertFalse(shouldShowPreviewBottomSearchPill(HomeLayoutStyle.CLASSIC_GRID, showBottomSearchPill = false))
        assertTrue(shouldShowPreviewBottomSearchPill(HomeLayoutStyle.CLASSIC_GRID, showBottomSearchPill = true))
        assertTrue(shouldShowPreviewBottomSearchPill(HomeLayoutStyle.THUMB_REACH, showBottomSearchPill = false))
        assertTrue(shouldShowPreviewBottomSearchPill(HomeLayoutStyle.FOCUS_LIST, showBottomSearchPill = false))

        assertEquals(PreviewGridCounts(columns = 4, classicRows = 2), resolvePreviewGridCounts(GridPreset.GRID_4X5, compact = false))
        assertEquals(PreviewGridCounts(columns = 4, classicRows = 3), resolvePreviewGridCounts(GridPreset.GRID_4X6, compact = false))
        assertEquals(PreviewGridCounts(columns = 5, classicRows = 2), resolvePreviewGridCounts(GridPreset.GRID_5X5, compact = false))
        assertEquals(PreviewGridCounts(columns = 5, classicRows = 3), resolvePreviewGridCounts(GridPreset.GRID_5X6, compact = false))
        assertEquals(PreviewGridCounts(columns = 5, classicRows = 2), resolvePreviewGridCounts(GridPreset.GRID_5X6, compact = true))
        assertEquals(PreviewGridCounts(columns = 5, classicRows = 2), resolvePreviewGridCounts(GridPreset.TABLET_6X5, compact = false))

        assertEquals(WallpaperStyle.entries.size, WallpaperStyle.entries.map { wallpaperStyleLabelRes(it) }.toSet().size)
        assertTrue(WallpaperStyle.entries.all { wallpaperStyleLabelRes(it) != 0 })
        assertEquals(HomeLayoutStyle.entries.size, HomeLayoutStyle.entries.map { homeLayoutLabelRes(it) }.toSet().size)
        assertTrue(HomeLayoutStyle.entries.all { homeLayoutLabelRes(it) != 0 })
        assertEquals(IconVisualStyle.entries.size, IconVisualStyle.entries.map { iconVisualStyleLabelRes(it) }.toSet().size)
        assertTrue(IconVisualStyle.entries.all { iconVisualStyleLabelRes(it) != 0 })
        assertEquals(FolderCoverStyle.entries.size, FolderCoverStyle.entries.map { folderCoverStyleLabelRes(it) }.toSet().size)
        assertTrue(FolderCoverStyle.entries.all { folderCoverStyleLabelRes(it) != 0 })
        assertEquals(ThemeMode.entries.size, ThemeMode.entries.map { themeModeLabelRes(it) }.toSet().size)
        assertTrue(ThemeMode.entries.all { themeModeLabelRes(it) != 0 })
    }

    @Test
    fun `AuroraSearchPill helpers preserve single-line selection and resolve compact metrics`() {
        assertEquals(48, resolveAuroraSearchPillMinHeightDp(compact = false))
        assertEquals(44, resolveAuroraSearchPillMinHeightDp(compact = true))
        assertEquals(0.78f, resolveAuroraSearchPillFillAlpha(isDark = true), 0.0001f)
        assertEquals(0.92f, resolveAuroraSearchPillFillAlpha(isDark = false), 0.0001f)

        val plain = TextFieldValue(
            text = "clock widget",
            selection = TextRange(2, 5),
            composition = TextRange(0, 5),
        )
        assertEquals(plain, sanitizeSingleLineSearchValue(plain))

        val multiline = TextFieldValue(
            text = "hello\r\nworld\n!",
            selection = TextRange(9, 13),
        )
        val sanitized = sanitizeSingleLineSearchValue(multiline)
        assertEquals("helloworld!", sanitized.text)
        assertEquals(TextRange(7, 10), sanitized.selection)

        val onlyBreaks = TextFieldValue(text = "\n\r\n", selection = TextRange(3))
        val empty = sanitizeSingleLineSearchValue(onlyBreaks)
        assertEquals("", empty.text)
        assertEquals(TextRange(0), empty.selection)
    }

    @Test
    fun `shouldShowOpenIconSettingsAction triggers only when no icon pack is selected and callback is provided`() {
        assertTrue(shouldShowOpenIconSettingsAction(activeIconPackPackage = null, hasOpenIconSettingsCallback = true))
        assertTrue(shouldShowOpenIconSettingsAction(activeIconPackPackage = "", hasOpenIconSettingsCallback = true))
        assertTrue(shouldShowOpenIconSettingsAction(activeIconPackPackage = "   ", hasOpenIconSettingsCallback = true))

        assertFalse(shouldShowOpenIconSettingsAction(activeIconPackPackage = null, hasOpenIconSettingsCallback = false))
        assertFalse(shouldShowOpenIconSettingsAction(activeIconPackPackage = "", hasOpenIconSettingsCallback = false))
        assertFalse(shouldShowOpenIconSettingsAction(activeIconPackPackage = "com.example.iconpack", hasOpenIconSettingsCallback = true))
        assertFalse(shouldShowOpenIconSettingsAction(activeIconPackPackage = "com.example.iconpack", hasOpenIconSettingsCallback = false))
    }

    @Test
    fun `AuroraMotion exposes tuned iOS spring specs for sheets recess snappy controls and pager fling`() {
        val defaultSpec = AuroraMotion.defaultSpring<Float>()
        assertEquals(0.8f, defaultSpec.dampingRatio, 0.0001f)
        assertEquals(320f, defaultSpec.stiffness, 0.0001f)

        val folderSpec = AuroraMotion.folderSpring<Float>()
        assertEquals(0.82f, folderSpec.dampingRatio, 0.0001f)
        assertEquals(340f, folderSpec.stiffness, 0.0001f)

        val sheetSpec = AuroraMotion.sheetSpring<Float>()
        assertEquals(0.88f, sheetSpec.dampingRatio, 0.0001f)
        assertEquals(420f, sheetSpec.stiffness, 0.0001f)

        val recessSpec = AuroraMotion.recessSpring()
        assertEquals(0.92f, recessSpec.dampingRatio, 0.0001f)
        assertEquals(380f, recessSpec.stiffness, 0.0001f)

        val snappySpec = AuroraMotion.snappySpring<Float>()
        assertEquals(0.85f, snappySpec.dampingRatio, 0.0001f)
        assertEquals(520f, snappySpec.stiffness, 0.0001f)

        val pagerSpec = AuroraMotion.pagerFlingSnapSpec()
        assertEquals(0.90f, pagerSpec.dampingRatio, 0.0001f)
        assertEquals(340f, pagerSpec.stiffness, 0.0001f)
    }
}
