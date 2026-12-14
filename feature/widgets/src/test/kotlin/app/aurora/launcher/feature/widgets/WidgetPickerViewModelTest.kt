package app.aurora.launcher.feature.widgets

import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.WidgetSpanCalculator
import app.aurora.launcher.core.testing.FakeSettingsRepository
import app.aurora.launcher.core.testing.FakeWorkspaceRepository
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
class WidgetPickerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val candidate1 = WidgetProviderCandidate(
        provider = ComponentKey("com.example.clock", "ClockWidgetProvider", 0L),
        appLabel = "Clock",
        widgetLabel = "Analog Clock",
        description = "Displays the current time",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 4,
        hasConfigurationActivity = false,
    )

    private class TestAppWidgetHostManager(
        private val list: List<WidgetProviderCandidate> = emptyList(),
    ) : AppWidgetHostManager() {
        override suspend fun listInstalledProviders(gridSpec: GridSpec): List<WidgetProviderCandidate> {
            return list
        }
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
    fun `loadProviders sets loading state and populates candidates`() = runTest(testDispatcher) {
        val hostManager = TestAppWidgetHostManager(listOf(candidate1))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()

        val viewModel = WidgetPickerViewModel(
            hostManager = hostManager,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.loadProviders(GridSpec(4, 6, 4))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1, state.candidates.size)
        assertEquals("Analog Clock", state.candidates.first().widgetLabel)
    }

    @Test
    fun `query update and restoreSmartHeader reflect in state`() = runTest(testDispatcher) {
        val hostManager = TestAppWidgetHostManager()
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository(LauncherSettings(showSmartHeaderOnPage1 = false))

        val viewModel = WidgetPickerViewModel(
            hostManager = hostManager,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showSmartGlanceCandidate)

        viewModel.updateQuery("calendar")
        advanceUntilIdle()
        assertEquals("calendar", viewModel.uiState.value.query)

        var restored = false
        viewModel.restoreSmartHeader { restored = true }
        advanceUntilIdle()

        assertTrue(restored)
        assertFalse(viewModel.uiState.value.showSmartGlanceCandidate)
    }

    @Test
    fun `widget span calculator computes appropriate cell spans`() {
        assertEquals(1, WidgetSpanCalculator.dpToCells(40, 4))
        assertEquals(2, WidgetSpanCalculator.dpToCells(110, 4))
        assertEquals(3, WidgetSpanCalculator.dpToCells(180, 4))
        assertEquals(4, WidgetSpanCalculator.dpToCells(250, 4))
        assertEquals(4, WidgetSpanCalculator.dpToCells(350, 4)) // clamped to maxCells
    }

    @Test
    fun `desktopLocked prevents widget placement and smart header restoration`() = runTest(testDispatcher) {
        val hostManager = TestAppWidgetHostManager(listOf(candidate1))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository(LauncherSettings(desktopLocked = true, showSmartHeaderOnPage1 = false))

        val viewModel = WidgetPickerViewModel(
            hostManager = hostManager,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.desktopLocked)

        var placeResult: Boolean? = null
        viewModel.commitPlacedWidget(candidate1, 101, null, GridSpec(4, 6, 4)) { ok ->
            placeResult = ok
        }
        advanceUntilIdle()

        assertFalse(placeResult == true)

        viewModel.restoreSmartHeader {}
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.showSmartHeaderOnPage1)
    }

    @Test
    fun `restoreSmartHeader clears page 0 top row atomically`() = runTest(testDispatcher) {
        val gridSpec = GridSpec(4, 6, 4)
        val page1 = PageId(1L)
        val topRowApp = WorkspaceItem.App(
            id = ItemId(10L),
            placement = LeafPlacement.Desktop(page1, cellX = 0, cellY = 0),
            component = ComponentKey("com.example.top", "Main", 0L),
        )
        val workspaceRepo = FakeWorkspaceRepository(
            initialSnapshot = WorkspaceSnapshot(
                pages = listOf(WorkspacePage(page1, 0, listOf(topRowApp))),
                dockItems = emptyList(),
                gridSpec = gridSpec,
            ),
        )
        val settingsRepo = FakeSettingsRepository(LauncherSettings(showSmartHeaderOnPage1 = false))
        val viewModel = WidgetPickerViewModel(
            hostManager = TestAppWidgetHostManager(),
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var finished = false
        viewModel.restoreSmartHeader(gridSpec) { finished = true }
        advanceUntilIdle()

        assertTrue(finished)
        assertTrue(settingsRepo.currentSettings.showSmartHeaderOnPage1)
        val shiftedItems = workspaceRepo.current.value.pages.first().items
        assertTrue(
            shiftedItems.none { item ->
                item is WorkspaceItem.App && (item.placement as? LeafPlacement.Desktop)?.cellY == 0
            },
        )
    }

    @Test
    fun `classifyWidgetCategory separates clock system and third-party widgets`() {
        val systemCand = candidate1.copy(
            provider = ComponentKey("com.android.settings", "BatteryWidget", 0L),
            appLabel = "Settings",
            widgetLabel = "Battery",
            description = "Battery status",
        )
        val appCand = candidate1.copy(
            provider = ComponentKey("com.spotify.music", "PlayerWidget", 0L),
            appLabel = "Spotify",
            widgetLabel = "Now Playing",
            description = "Music player controls",
        )

        assertEquals(WidgetCategoryFilter.CLOCK, classifyWidgetCategory(candidate1))
        assertEquals(WidgetCategoryFilter.SYSTEM, classifyWidgetCategory(systemCand))
        assertEquals(WidgetCategoryFilter.OTHER, classifyWidgetCategory(appCand))
    }

    @Test
    fun `computeWidgetResizeBounds clamps widget dimensions to widget and grid limits`() {
        val widget = WorkspaceItem.Widget(
            id = ItemId(1L),
            pageId = PageId(1L),
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(7),
            provider = candidate1.provider,
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 5,
            maxSpanY = 3,
        )
        val bounds = computeWidgetResizeBounds(widget, GridSpec(4, 6, 4))

        assertEquals(2, bounds.minW)
        assertEquals(4, bounds.maxW) // clamped by gridSpec.columns = 4
        assertEquals(2, bounds.minH)
        assertEquals(3, bounds.maxH) // clamped by widget.maxSpanY = 3
        assertFalse(bounds.allowsPreset(4, 1))
        assertFalse(bounds.allowsPreset(4, 4))
        assertTrue(bounds.allowsPreset(2, 2))
        assertTrue(bounds.allowsPreset(4, 3))
    }

    @Test
    fun `resolveWidgetStackDisplayLabel prefers widget label then provider label then numbered fallback`() {
        val base = WorkspaceItem.Widget(
            id = ItemId(1L),
            pageId = PageId(1L),
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(7),
            provider = candidate1.provider,
            label = "World Clock",
        )
        assertEquals("World Clock", resolveWidgetStackDisplayLabel(base, 0, "Provider Clock"))
        assertEquals("Provider Clock", resolveWidgetStackDisplayLabel(base.copy(label = "  "), 1, "Provider Clock"))
        assertEquals("Widget #3", resolveWidgetStackDisplayLabel(base.copy(label = ""), 2, null))
    }

    @Test
    fun `resolveWidgetPickerColumns uses 3 columns in wide landscape and 2 columns otherwise`() {
        assertEquals(2, resolveWidgetPickerColumns(screenWidthDp = 411, screenHeightDp = 915))
        assertEquals(2, resolveWidgetPickerColumns(screenWidthDp = 673, screenHeightDp = 841))
        assertEquals(2, resolveWidgetPickerColumns(screenWidthDp = 540, screenHeightDp = 360))
        assertEquals(3, resolveWidgetPickerColumns(screenWidthDp = 800, screenHeightDp = 360))
        assertEquals(3, resolveWidgetPickerColumns(screenWidthDp = 915, screenHeightDp = 411))
        assertEquals(3, resolveWidgetPickerColumns(screenWidthDp = 1280, screenHeightDp = 800))
        assertEquals(3, resolveWidgetPickerColumns(screenWidthDp = 840, screenHeightDp = 1280))
    }

    @Test
    fun `resolveWidgetPickerMaxWidthDp centers wide tablet sheets at 820dp`() {
        assertEquals(640, resolveWidgetPickerMaxWidthDp(screenWidthDp = 411, screenHeightDp = 915))
        assertEquals(760, resolveWidgetPickerMaxWidthDp(screenWidthDp = 800, screenHeightDp = 360))
        assertEquals(820, resolveWidgetPickerMaxWidthDp(screenWidthDp = 1280, screenHeightDp = 800))
        assertEquals(820, resolveWidgetPickerMaxWidthDp(screenWidthDp = 840, screenHeightDp = 1280))
    }

    @Test
    fun `rapid query updates remain intact while providers load`() = runTest(testDispatcher) {
        val hostManager = TestAppWidgetHostManager(listOf(candidate1))
        val viewModel = WidgetPickerViewModel(
            hostManager = hostManager,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        viewModel.loadProviders(GridSpec(4, 6, 4))
        viewModel.updateQuery("c")
        viewModel.updateQuery("cl")
        viewModel.updateQuery("clo")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals("clo", state.query)
        assertEquals(1, state.candidates.size)
    }

    @Test
    fun `loadProviders recovers cleanly with empty list when host manager throws`() = runTest(testDispatcher) {
        val failingHostManager = object : AppWidgetHostManager() {
            override suspend fun listInstalledProviders(gridSpec: GridSpec): List<WidgetProviderCandidate> {
                throw IllegalStateException("AppWidgetService unavailable")
            }
        }
        val viewModel = WidgetPickerViewModel(
            hostManager = failingHostManager,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        viewModel.loadProviders(GridSpec(4, 6, 4))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.candidates.isEmpty())
    }

    @Test
    fun `groupAndFilterWidgetCandidates deduplicates providers and falls back to package name on blank app label`() {
        val blankLabelCandidate = candidate1.copy(
            provider = ComponentKey("com.oem.notes", "NotesWidget", 0L),
            appLabel = "   ",
            widgetLabel = "Quick Note",
            description = "Sticky note",
        )
        val duplicateClock = candidate1.copy(widgetLabel = "Analog Clock Duplicate")

        val grouped = groupAndFilterWidgetCandidates(
            candidates = listOf(candidate1, duplicateClock, blankLabelCandidate),
            query = "",
            category = WidgetCategoryFilter.ALL,
        )

        assertEquals(2, grouped.size)
        assertEquals(1, grouped["Clock"]?.size)
        assertEquals(1, grouped["com.oem.notes"]?.size)

        val searchedByPkg = groupAndFilterWidgetCandidates(
            candidates = listOf(candidate1, blankLabelCandidate),
            query = "oem.notes",
            category = WidgetCategoryFilter.ALL,
        )
        assertEquals(listOf("com.oem.notes"), searchedByPkg.keys.toList())
    }

    @Test
    fun `shouldDismissWidgetPickerSwipeDown validates vertical threshold accurately`() {
        assertFalse(shouldDismissWidgetPickerSwipeDown(dragOffsetPx = -16f, thresholdPx = 72f))
        assertFalse(shouldDismissWidgetPickerSwipeDown(dragOffsetPx = 0f, thresholdPx = 72f))
        assertFalse(shouldDismissWidgetPickerSwipeDown(dragOffsetPx = 71.9f, thresholdPx = 72f))
        assertTrue(shouldDismissWidgetPickerSwipeDown(dragOffsetPx = 72f, thresholdPx = 72f))
        assertTrue(shouldDismissWidgetPickerSwipeDown(dragOffsetPx = 144f, thresholdPx = 72f))
    }
}
