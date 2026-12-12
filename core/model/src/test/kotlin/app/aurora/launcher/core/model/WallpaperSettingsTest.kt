package app.aurora.launcher.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperSettingsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `WallpaperStyle curatedPresets exposes all 12 light and dark curated mesh presets`() {
        val presets = WallpaperStyle.curatedPresets
        assertEquals(12, presets.size)
        assertEquals(12, presets.toSet().size)
        assertFalse(WallpaperStyle.CUSTOM_IMAGE in presets)
        assertFalse(WallpaperStyle.SYSTEM_WALLPAPER in presets)

        val lightPresets = presets.filter { it.isLightBackdrop }
        val darkPresets = presets.filterNot { it.isLightBackdrop }
        assertEquals(
            setOf(
                WallpaperStyle.IVORY_MIST,
                WallpaperStyle.GLACIER_MORNING,
                WallpaperStyle.NORDIC_DUNE,
                WallpaperStyle.PASTEL_SILK,
            ),
            lightPresets.toSet(),
        )
        assertEquals(
            setOf(
                WallpaperStyle.BOREALIS_TWILIGHT,
                WallpaperStyle.SOLAR_FLARE,
                WallpaperStyle.MIDNIGHT_AURORA,
                WallpaperStyle.SLATE_HORIZON,
                WallpaperStyle.NORDIC_PINE,
                WallpaperStyle.OBSIDIAN_EMBER,
                WallpaperStyle.AURA_FLOW,
                WallpaperStyle.IRIDESCENT_STRATA,
            ),
            darkPresets.toSet(),
        )
    }

    @Test
    fun `resolveGlassTier only downgrades on live wallpaper when SYSTEM_WALLPAPER is selected`() {
        val strategyASettings = LauncherSettings(
            wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
            glassIntensity = GlassIntensity.AUTO,
        )
        assertEquals(
            GlassTier.TIER_A_AGSL,
            strategyASettings.resolveGlassTier(
                sdkInt = 34,
                isLowRamDevice = false,
                isPowerSaveMode = false,
                isLiveWallpaperActive = true,
            ),
        )

        val strategyBSettings = strategyASettings.copy(wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER)
        assertEquals(
            GlassTier.TIER_C_SOLID,
            strategyBSettings.resolveGlassTier(
                sdkInt = 34,
                isLowRamDevice = false,
                isPowerSaveMode = false,
                isLiveWallpaperActive = true,
            ),
        )
        assertEquals(
            GlassTier.TIER_A_AGSL,
            strategyBSettings.resolveGlassTier(
                sdkInt = 34,
                isLowRamDevice = false,
                isPowerSaveMode = false,
                isLiveWallpaperActive = false,
            ),
        )
        assertEquals(
            GlassTier.TIER_B_BLUR,
            strategyASettings.copy(glassIntensity = GlassIntensity.LOW).resolveGlassTier(
                sdkInt = 34,
                isLowRamDevice = false,
                isPowerSaveMode = false,
                isLiveWallpaperActive = false,
            ),
        )
        assertEquals(
            GlassTier.TIER_C_SOLID,
            strategyASettings.copy(potatoModeEnabled = true).resolveGlassTier(
                sdkInt = 34,
                isLowRamDevice = false,
                isPowerSaveMode = false,
                isLiveWallpaperActive = false,
            ),
        )
    }

    @Test
    fun `resolveOverlayBlurDp and resolveDockBlurDp map each GlassIntensity distinctly`() {
        val expected = mapOf(
            GlassIntensity.OFF to 0,
            GlassIntensity.LOW to 10,
            GlassIntensity.MEDIUM to 18,
            GlassIntensity.AUTO to 20,
            GlassIntensity.HIGH to 28,
        )
        expected.forEach { (intensity, expectedDp) ->
            val settings = LauncherSettings(glassIntensity = intensity)
            assertEquals(expectedDp, settings.resolveOverlayBlurDp())
            assertEquals(expectedDp, settings.resolveDockBlurDp())
        }

        val potatoSettings = LauncherSettings(glassIntensity = GlassIntensity.HIGH, potatoModeEnabled = true)
        assertEquals(0, potatoSettings.resolveOverlayBlurDp())
        assertEquals(0, potatoSettings.resolveDockBlurDp())

        val lightForcedSettings = LauncherSettings(glassIntensity = GlassIntensity.HIGH, lightModeForced = true)
        assertEquals(0, lightForcedSettings.resolveOverlayBlurDp())
        assertEquals(0, lightForcedSettings.resolveDockBlurDp())
    }

    @Test
    fun `resolveUseDarkStatusBarIcons handles light presets, stale custom path, dim scrim, custom, and system`() {
        // Light preset remains dark-icon even if stale customWallpaperPath is still stored
        val ivoryWithStalePath = LauncherSettings(
            wallpaperStyle = WallpaperStyle.IVORY_MIST,
            customWallpaperPath = "/data/user/0/app.aurora.launcher/files/wallpaper_custom_old.jpg",
        )
        assertTrue(ivoryWithStalePath.resolveUseDarkStatusBarIcons(isLightTheme = false))

        // Heavy dimming flips light preset back to white icons
        assertFalse(ivoryWithStalePath.copy(wallpaperDimAlpha = 0.50f).resolveUseDarkStatusBarIcons(isLightTheme = true))

        // Custom photo honors sampled luminance when present, and falls back to dark Borealis when missing
        val brightCustom = LauncherSettings(
            wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
            customWallpaperPath = "/tmp/bright.jpg",
            customWallpaperIsLight = true,
        )
        assertTrue(brightCustom.resolveUseDarkStatusBarIcons(isLightTheme = false, customWallpaperAvailable = true))
        assertFalse(brightCustom.resolveUseDarkStatusBarIcons(isLightTheme = true, customWallpaperAvailable = false))

        // System wallpaper honors WallpaperColors hint when available, else falls back to theme polarity
        val systemStyle = LauncherSettings(wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER)
        assertTrue(systemStyle.resolveUseDarkStatusBarIcons(isLightTheme = false, systemWallpaperIsLight = true))
        assertFalse(systemStyle.resolveUseDarkStatusBarIcons(isLightTheme = true, systemWallpaperIsLight = false))
        assertTrue(systemStyle.resolveUseDarkStatusBarIcons(isLightTheme = true, systemWallpaperIsLight = null))
        assertFalse(systemStyle.resolveUseDarkStatusBarIcons(isLightTheme = false, systemWallpaperIsLight = null))
    }

    @Test
    fun `nextWallpaperStyleInCycle visits curated presets, system wallpaper, and optional custom photo`() {
        val withoutCustom = buildList {
            var cur = LauncherSettings(wallpaperStyle = WallpaperStyle.curatedPresets.first())
            repeat(WallpaperStyle.curatedPresets.size + 1) {
                add(cur.wallpaperStyle)
                cur = cur.copy(wallpaperStyle = cur.nextWallpaperStyleInCycle(hasValidCustomWallpaper = false))
            }
        }
        assertEquals(WallpaperStyle.curatedPresets + WallpaperStyle.SYSTEM_WALLPAPER, withoutCustom)

        val fromSystemWithCustom = LauncherSettings(wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER)
            .nextWallpaperStyleInCycle(hasValidCustomWallpaper = true)
        assertEquals(WallpaperStyle.CUSTOM_IMAGE, fromSystemWithCustom)

        val wrapFromCustom = LauncherSettings(wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE)
            .nextWallpaperStyleInCycle(hasValidCustomWallpaper = true)
        assertEquals(WallpaperStyle.curatedPresets.first(), wrapFromCustom)
    }

    @Test
    fun `LauncherSettings deserializes legacy JSON without new wallpaper fields and preserves new enum names`() {
        val legacyJson = """
            {
              "onboardingCompleted": true,
              "themeMode": "DARK",
              "wallpaperStyle": "IRIDESCENT_STRATA",
              "customWallpaperPath": null
            }
        """.trimIndent()
        val decodedLegacy = json.decodeFromString<LauncherSettings>(legacyJson)
        assertEquals(WallpaperStyle.IRIDESCENT_STRATA, decodedLegacy.wallpaperStyle)
        assertEquals(0f, decodedLegacy.wallpaperDimAlpha, 0.0001f)
        assertFalse(decodedLegacy.customWallpaperIsLight)

        val modern = LauncherSettings(
            wallpaperStyle = WallpaperStyle.SOLAR_FLARE,
            wallpaperDimAlpha = 0.25f,
            customWallpaperIsLight = true,
            homeLayoutStyle = HomeLayoutStyle.THUMB_REACH,
            iconVisualStyle = IconVisualStyle.LIQUID_GLASS,
            folderCoverStyle = FolderCoverStyle.COVER_FIRST_APP,
            showBottomSearchPill = true,
            wallpaperAdaptiveAccent = false,
        )
        val roundTripped = json.decodeFromString<LauncherSettings>(json.encodeToString(modern))
        assertEquals(modern, roundTripped)

        // Legacy JSON defaults for v2.3 fields
        assertEquals(HomeLayoutStyle.CLASSIC_GRID, decodedLegacy.homeLayoutStyle)
        assertEquals(null, decodedLegacy.iconVisualStyle)
        assertEquals(IconVisualStyle.ORIGINAL, decodedLegacy.effectiveIconVisualStyle())
        assertEquals(FolderCoverStyle.GRID_3X3, decodedLegacy.folderCoverStyle)
        assertFalse(decodedLegacy.showBottomSearchPill)
        assertTrue(decodedLegacy.wallpaperAdaptiveAccent)
    }

    @Test
    fun `effectiveIconVisualStyle falls back to monochromeIcons when iconVisualStyle is null`() {
        assertEquals(
            IconVisualStyle.ORIGINAL,
            LauncherSettings(monochromeIcons = false, iconVisualStyle = null).effectiveIconVisualStyle(),
        )
        assertEquals(
            IconVisualStyle.MONOCHROME,
            LauncherSettings(monochromeIcons = true, iconVisualStyle = null).effectiveIconVisualStyle(),
        )
        assertEquals(
            IconVisualStyle.LIQUID_GLASS,
            LauncherSettings(monochromeIcons = false, iconVisualStyle = IconVisualStyle.LIQUID_GLASS).effectiveIconVisualStyle(),
        )
        assertEquals(
            IconVisualStyle.ORIGINAL,
            LauncherSettings(monochromeIcons = true, iconVisualStyle = IconVisualStyle.ORIGINAL).effectiveIconVisualStyle(),
        )
    }

    @Test
    fun `resolveUseDarkStatusBarIcons handles new v2_3 dark and light wallpaper presets`() {
        assertFalse(LauncherSettings(wallpaperStyle = WallpaperStyle.SOLAR_FLARE).resolveUseDarkStatusBarIcons(isLightTheme = true))
        assertFalse(LauncherSettings(wallpaperStyle = WallpaperStyle.MIDNIGHT_AURORA).resolveUseDarkStatusBarIcons(isLightTheme = true))
        assertTrue(LauncherSettings(wallpaperStyle = WallpaperStyle.PASTEL_SILK).resolveUseDarkStatusBarIcons(isLightTheme = false))
    }
}
