package app.aurora.launcher.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherSettingsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `LauncherStylePreset exposes all 5 curated presets with expected configurations`() {
        assertEquals(
            listOf(
                LauncherStylePreset.AURORA_FLAGSHIP,
                LauncherStylePreset.SOLAR_THUMB,
                LauncherStylePreset.CALM_FOCUS,
                LauncherStylePreset.DAYLIGHT_SILK,
                LauncherStylePreset.OBSIDIAN_MINIMAL,
            ),
            LauncherStylePreset.entries,
        )

        with(LauncherStylePreset.AURORA_FLAGSHIP) {
            assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, wallpaperStyle)
            assertEquals(HomeLayoutStyle.CLASSIC_GRID, homeLayoutStyle)
            assertEquals(IconVisualStyle.ORIGINAL, iconVisualStyle)
            assertEquals(FolderCoverStyle.GRID_3X3, folderCoverStyle)
            assertEquals(ThemeMode.SYSTEM, themeMode)
            assertTrue(showBottomSearchPill)
            assertTrue(depthEffectEnabled)
            assertTrue(wallpaperAdaptiveAccent)
        }
        with(LauncherStylePreset.SOLAR_THUMB) {
            assertEquals(WallpaperStyle.SOLAR_FLARE, wallpaperStyle)
            assertEquals(HomeLayoutStyle.THUMB_REACH, homeLayoutStyle)
            assertEquals(IconVisualStyle.LIQUID_GLASS, iconVisualStyle)
            assertEquals(FolderCoverStyle.LARGE_2X2, folderCoverStyle)
            assertEquals(ThemeMode.DARK, themeMode)
            assertTrue(showBottomSearchPill)
            assertTrue(depthEffectEnabled)
            assertTrue(wallpaperAdaptiveAccent)
        }
        with(LauncherStylePreset.CALM_FOCUS) {
            assertEquals(WallpaperStyle.AURA_FLOW, wallpaperStyle)
            assertEquals(HomeLayoutStyle.FOCUS_LIST, homeLayoutStyle)
            assertEquals(IconVisualStyle.LIQUID_GLASS, iconVisualStyle)
            assertEquals(FolderCoverStyle.COVER_FIRST_APP, folderCoverStyle)
            assertEquals(ThemeMode.DARK, themeMode)
            assertTrue(showBottomSearchPill)
            assertTrue(depthEffectEnabled)
            assertTrue(wallpaperAdaptiveAccent)
        }
        with(LauncherStylePreset.DAYLIGHT_SILK) {
            assertEquals(WallpaperStyle.PASTEL_SILK, wallpaperStyle)
            assertEquals(HomeLayoutStyle.CLASSIC_GRID, homeLayoutStyle)
            assertEquals(IconVisualStyle.ORIGINAL, iconVisualStyle)
            assertEquals(FolderCoverStyle.GRID_3X3, folderCoverStyle)
            assertEquals(ThemeMode.LIGHT, themeMode)
            assertTrue(showBottomSearchPill)
            assertTrue(depthEffectEnabled)
            assertTrue(wallpaperAdaptiveAccent)
        }
        with(LauncherStylePreset.OBSIDIAN_MINIMAL) {
            assertEquals(WallpaperStyle.MIDNIGHT_AURORA, wallpaperStyle)
            assertEquals(HomeLayoutStyle.THUMB_REACH, homeLayoutStyle)
            assertEquals(IconVisualStyle.MONOCHROME, iconVisualStyle)
            assertEquals(FolderCoverStyle.COVER_FIRST_APP, folderCoverStyle)
            assertEquals(ThemeMode.DARK, themeMode)
            assertTrue(showBottomSearchPill)
            assertTrue(depthEffectEnabled)
            assertTrue(wallpaperAdaptiveAccent)
        }
    }

    @Test
    fun `applyStylePreset round-trips through matchingStylePreset and syncs monochromeIcons for all 5 presets`() {
        val baseWithMonochrome = LauncherSettings(
            onboardingCompleted = true,
            gridPreset = GridPreset.GRID_5X6,
            dockSlots = 5,
            monochromeIcons = true,
            selectedIconPackPackage = "com.example.pack",
            depthEffectEnabled = false,
            wallpaperAdaptiveAccent = false,
            showBottomSearchPill = false,
            customAppLabels = mapOf("com.example/Main#0" to "Notes"),
            desktopLocked = true,
        )

        for (preset in LauncherStylePreset.entries) {
            val applied = baseWithMonochrome.applyStylePreset(preset)
            assertEquals(preset, applied.matchingStylePreset())
            assertEquals(preset.wallpaperStyle, applied.wallpaperStyle)
            assertEquals(preset.homeLayoutStyle, applied.homeLayoutStyle)
            assertEquals(preset.iconVisualStyle, applied.iconVisualStyle)
            assertEquals(preset.iconVisualStyle, applied.effectiveIconVisualStyle())
            assertEquals(preset.iconVisualStyle == IconVisualStyle.MONOCHROME, applied.monochromeIcons)
            assertEquals(preset.folderCoverStyle, applied.folderCoverStyle)
            assertEquals(preset.themeMode, applied.themeMode)
            assertEquals(preset.showBottomSearchPill, applied.showBottomSearchPill)
            assertEquals(preset.depthEffectEnabled, applied.depthEffectEnabled)
            assertEquals(preset.wallpaperAdaptiveAccent, applied.wallpaperAdaptiveAccent)

            // Unrelated user preferences remain untouched.
            assertTrue(applied.onboardingCompleted)
            assertEquals(GridPreset.GRID_5X6, applied.gridPreset)
            assertEquals(5, applied.dockSlots)
            assertEquals("com.example.pack", applied.selectedIconPackPackage)
            assertEquals(mapOf("com.example/Main#0" to "Notes"), applied.customAppLabels)
            assertTrue(applied.desktopLocked)

            // JSON round-trip preserves exact match.
            val decoded = json.decodeFromString<LauncherSettings>(json.encodeToString(applied))
            assertEquals(applied, decoded)
            assertEquals(preset, decoded.matchingStylePreset())
        }
    }

    @Test
    fun `switching sequentially across presets updates monochromeIcons cleanly`() {
        var current = LauncherSettings()
        assertNull(current.matchingStylePreset())

        current = current.applyStylePreset(LauncherStylePreset.OBSIDIAN_MINIMAL)
        assertTrue(current.monochromeIcons)
        assertEquals(LauncherStylePreset.OBSIDIAN_MINIMAL, current.matchingStylePreset())

        current = current.applyStylePreset(LauncherStylePreset.SOLAR_THUMB)
        assertFalse(current.monochromeIcons)
        assertEquals(LauncherStylePreset.SOLAR_THUMB, current.matchingStylePreset())

        current = current.applyStylePreset(LauncherStylePreset.CALM_FOCUS)
        assertFalse(current.monochromeIcons)
        assertEquals(LauncherStylePreset.CALM_FOCUS, current.matchingStylePreset())

        current = current.applyStylePreset(LauncherStylePreset.DAYLIGHT_SILK)
        assertFalse(current.monochromeIcons)
        assertEquals(LauncherStylePreset.DAYLIGHT_SILK, current.matchingStylePreset())

        current = current.applyStylePreset(LauncherStylePreset.AURORA_FLAGSHIP)
        assertFalse(current.monochromeIcons)
        assertEquals(LauncherStylePreset.AURORA_FLAGSHIP, current.matchingStylePreset())
    }

    @Test
    fun `matchingStylePreset returns null when any matched property diverges and honors legacy monochromeIcons`() {
        val flagship = LauncherSettings().applyStylePreset(LauncherStylePreset.AURORA_FLAGSHIP)
        assertEquals(LauncherStylePreset.AURORA_FLAGSHIP, flagship.matchingStylePreset())
        assertNull(flagship.copy(wallpaperStyle = WallpaperStyle.SLATE_HORIZON).matchingStylePreset())
        assertNull(flagship.copy(homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST).matchingStylePreset())
        assertNull(flagship.copy(iconVisualStyle = IconVisualStyle.LIQUID_GLASS).matchingStylePreset())
        assertNull(flagship.copy(folderCoverStyle = FolderCoverStyle.LARGE_2X2).matchingStylePreset())
        assertNull(flagship.copy(showBottomSearchPill = false).matchingStylePreset())

        // Legacy settings with iconVisualStyle = null fall back via effectiveIconVisualStyle().
        val legacyObsidian = LauncherSettings(
            wallpaperStyle = WallpaperStyle.MIDNIGHT_AURORA,
            homeLayoutStyle = HomeLayoutStyle.THUMB_REACH,
            iconVisualStyle = null,
            monochromeIcons = true,
            folderCoverStyle = FolderCoverStyle.COVER_FIRST_APP,
            showBottomSearchPill = true,
        )
        assertEquals(LauncherStylePreset.OBSIDIAN_MINIMAL, legacyObsidian.matchingStylePreset())

        val legacyFlagship = LauncherSettings(
            wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
            homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID,
            iconVisualStyle = null,
            monochromeIcons = false,
            folderCoverStyle = FolderCoverStyle.GRID_3X3,
            showBottomSearchPill = true,
        )
        assertEquals(LauncherStylePreset.AURORA_FLAGSHIP, legacyFlagship.matchingStylePreset())
    }
}
