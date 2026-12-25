package app.aurora.launcher.feature.onboarding

import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.designsystem.PreviewGridCounts
import app.aurora.launcher.core.designsystem.resolvePreviewGridCounts
import app.aurora.launcher.core.designsystem.shouldShowPreviewBottomSearchPill
import app.aurora.launcher.core.designsystem.shouldShowPreviewDock
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LauncherStylePreset
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testDispatchers = AuroraDispatchers(
        main = testDispatcher,
        io = testDispatcher,
        default = testDispatcher,
    )

    private class TestRoleGateway(var defaultLauncher: Boolean = false) : RoleGateway() {
        override fun isDefaultHomeLauncher(): Boolean = defaultLauncher
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `theme and grid selection update settings repository`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.selectTheme(ThemeMode.DARK)
        advanceUntilIdle()
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.settings.themeMode)

        viewModel.selectGridPreset(GridPreset.GRID_5X6)
        advanceUntilIdle()
        assertEquals(GridPreset.GRID_5X6, viewModel.uiState.value.settings.gridPreset)
    }

    @Test
    fun `completeOnboarding marks settings completed and calls onDone callback`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = true)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.settings.onboardingCompleted)

        var completed = false
        viewModel.completeOnboarding { completed = true }
        advanceUntilIdle()

        assertTrue(completed)
        assertTrue(viewModel.uiState.value.settings.onboardingCompleted)
        assertTrue(viewModel.uiState.value.settings.showBottomSearchPill)
        assertEquals(
            LauncherStylePreset.AURORA_FLAGSHIP,
            viewModel.uiState.value.settings.matchingStylePreset(),
        )
        assertTrue(viewModel.uiState.value.isDefaultHome)
    }

    @Test
    fun `refreshDefaultRoleState updates state when launcher role changes`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isDefaultHome)

        roleGateway.defaultLauncher = true
        viewModel.refreshDefaultRoleState()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDefaultHome)
    }

    @Test
    fun `selectTheme pairs LIGHT with IVORY_MIST and DARK or SYSTEM with BOREALIS_TWILIGHT unless customized`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.selectTheme(ThemeMode.LIGHT)
        advanceUntilIdle()
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.settings.themeMode)
        assertEquals(WallpaperStyle.IVORY_MIST, viewModel.uiState.value.settings.wallpaperStyle)

        viewModel.selectTheme(ThemeMode.DARK)
        advanceUntilIdle()
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.settings.themeMode)
        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, viewModel.uiState.value.settings.wallpaperStyle)

        viewModel.selectTheme(ThemeMode.LIGHT)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.IVORY_MIST, viewModel.uiState.value.settings.wallpaperStyle)

        viewModel.selectTheme(ThemeMode.SYSTEM)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, viewModel.uiState.value.settings.wallpaperStyle)

        // Customized wallpaper must not be overridden when toggling theme
        settingsRepo.updateSettings { it.copy(wallpaperStyle = WallpaperStyle.NORDIC_PINE) }
        advanceUntilIdle()

        viewModel.selectTheme(ThemeMode.LIGHT)
        advanceUntilIdle()
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.settings.themeMode)
        assertEquals(WallpaperStyle.NORDIC_PINE, viewModel.uiState.value.settings.wallpaperStyle)
    }

    @Test
    fun `selectHomeLayoutStyle and selectWallpaperStyle persist selections and preserve explicit wallpaper choice`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(HomeLayoutStyle.CLASSIC_GRID, viewModel.uiState.value.settings.homeLayoutStyle)

        viewModel.selectHomeLayoutStyle(HomeLayoutStyle.THUMB_REACH)
        advanceUntilIdle()
        assertEquals(HomeLayoutStyle.THUMB_REACH, viewModel.uiState.value.settings.homeLayoutStyle)

        viewModel.selectHomeLayoutStyle(HomeLayoutStyle.FOCUS_LIST)
        advanceUntilIdle()
        assertEquals(HomeLayoutStyle.FOCUS_LIST, viewModel.uiState.value.settings.homeLayoutStyle)

        viewModel.selectWallpaperStyle(WallpaperStyle.SOLAR_FLARE)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.SOLAR_FLARE, viewModel.uiState.value.settings.wallpaperStyle)

        // Picking IVORY_MIST explicitly must not be overwritten when changing theme later
        viewModel.selectWallpaperStyle(WallpaperStyle.IVORY_MIST)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.IVORY_MIST, viewModel.uiState.value.settings.wallpaperStyle)

        viewModel.selectTheme(ThemeMode.DARK)
        advanceUntilIdle()
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.settings.themeMode)
        assertEquals(WallpaperStyle.IVORY_MIST, viewModel.uiState.value.settings.wallpaperStyle)
    }

    @Test
    fun `completeOnboarding guards against duplicate callback dispatches`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        var callbackCount = 0
        viewModel.completeOnboarding { callbackCount++ }
        viewModel.completeOnboarding { callbackCount++ }
        advanceUntilIdle()

        assertEquals(1, callbackCount)
        assertTrue(settingsRepo.currentSettings.onboardingCompleted)
    }

    @Test
    fun `computeOnboardingLayoutMetrics adapts action bar and card sizing for portrait, compact landscape, and tablet`() {
        val portrait = computeOnboardingLayoutMetrics(screenWidthDp = 411, screenHeightDp = 915)
        assertFalse(portrait.isCompactLandscape)
        assertFalse(portrait.isTablet)
        assertFalse(portrait.useHorizontalActionBar)
        assertFalse(portrait.useCompactLivePreview)
        assertEquals(560, portrait.maxContentWidthDp)
        assertEquals(12, portrait.topPaddingDp)
        assertEquals(12, portrait.sectionSpacingDp)

        val compactLandscape = computeOnboardingLayoutMetrics(screenWidthDp = 800, screenHeightDp = 360)
        assertTrue(compactLandscape.isCompactLandscape)
        assertFalse(compactLandscape.isTablet)
        assertTrue(compactLandscape.useHorizontalActionBar)
        assertTrue(compactLandscape.useCompactLivePreview)
        assertEquals(720, compactLandscape.maxContentWidthDp)
        assertEquals(10, compactLandscape.topPaddingDp)
        assertEquals(10, compactLandscape.sectionSpacingDp)
        assertTrue(compactLandscape.wallpaperCardHeightDp < portrait.wallpaperCardHeightDp)

        val tablet = computeOnboardingLayoutMetrics(screenWidthDp = 1280, screenHeightDp = 800)
        assertFalse(tablet.isCompactLandscape)
        assertTrue(tablet.isTablet)
        assertTrue(tablet.useHorizontalActionBar)
        assertFalse(tablet.useCompactLivePreview)
        assertEquals(760, tablet.maxContentWidthDp)
        assertEquals(12, tablet.topPaddingDp)
        assertEquals(12, tablet.sectionSpacingDp)
        assertTrue(ONBOARDING_FEATURED_WALLPAPERS.contains(WallpaperStyle.SOLAR_FLARE))
        assertTrue(ONBOARDING_FEATURED_WALLPAPERS.contains(WallpaperStyle.MIDNIGHT_AURORA))
        assertTrue(ONBOARDING_FEATURED_WALLPAPERS.contains(WallpaperStyle.IVORY_MIST))
    }

    @Test
    fun `onboarding live preview updates reactively across layout, grid, and label mappings`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(shouldShowPreviewDock(viewModel.uiState.value.settings))
        assertFalse(shouldShowPreviewBottomSearchPill(viewModel.uiState.value.settings))
        assertEquals(
            PreviewGridCounts(columns = 4, classicRows = 3),
            resolvePreviewGridCounts(viewModel.uiState.value.settings.gridPreset, compact = false),
        )

        viewModel.selectHomeLayoutStyle(HomeLayoutStyle.FOCUS_LIST)
        viewModel.selectGridPreset(GridPreset.GRID_5X5)
        advanceUntilIdle()

        assertFalse(shouldShowPreviewDock(viewModel.uiState.value.settings))
        assertTrue(shouldShowPreviewBottomSearchPill(viewModel.uiState.value.settings))
        assertEquals(
            PreviewGridCounts(columns = 5, classicRows = 2),
            resolvePreviewGridCounts(viewModel.uiState.value.settings.gridPreset, compact = false),
        )

        assertTrue(HomeLayoutStyle.entries.all { onboardingHomeLayoutLabelRes(it) != 0 })
        assertTrue(HomeLayoutStyle.entries.all { onboardingHomeLayoutDescRes(it) != 0 })
        assertTrue(WallpaperStyle.entries.all { onboardingWallpaperLabelRes(it) != 0 })

        val syncedPreview = resolveOnboardingPreviewSettings(LauncherSettings())
        assertTrue(syncedPreview.showBottomSearchPill)
        assertTrue(shouldShowPreviewBottomSearchPill(syncedPreview))
    }

    @Test
    fun `completeOnboarding works again after local wipe resets onboardingCompleted to false`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val roleGateway = TestRoleGateway(defaultLauncher = false)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var completionCount = 0
        viewModel.selectWallpaperStyle(WallpaperStyle.SOLAR_FLARE)
        viewModel.completeOnboarding { completionCount++ }
        advanceUntilIdle()
        assertEquals(1, completionCount)
        assertTrue(settingsRepo.currentSettings.onboardingCompleted)

        // Simulate Settings -> Wipe All Local Data resetting persisted settings while Activity-scoped VM survives.
        settingsRepo.resetToDefaults()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.onboardingCompleted)

        // Theme auto-pairing should also work cleanly again after a wipe.
        viewModel.selectTheme(ThemeMode.LIGHT)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.IVORY_MIST, viewModel.uiState.value.settings.wallpaperStyle)

        viewModel.completeOnboarding { completionCount++ }
        advanceUntilIdle()
        assertEquals(2, completionCount)
        assertTrue(settingsRepo.currentSettings.onboardingCompleted)
        assertTrue(settingsRepo.currentSettings.showBottomSearchPill)
    }

    @Test
    fun `completeOnboarding invokes onDone even when onboardingCompleted is already true`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository(
            LauncherSettings(onboardingCompleted = true, showBottomSearchPill = true),
        )
        val roleGateway = TestRoleGateway(defaultLauncher = true)
        val viewModel = OnboardingViewModel(settingsRepo, roleGateway, testDispatchers)

        var called = false
        viewModel.completeOnboarding { called = true }
        advanceUntilIdle()

        assertTrue(called)
        assertTrue(settingsRepo.currentSettings.onboardingCompleted)
    }
}
