package app.aurora.launcher.feature.widgets

import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.WidgetPlacementResult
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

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

    private data class PlacedWidgetCall(
        val candidate: WidgetProviderCandidate,
        val appWidgetId: AppWidgetId,
        val preferredPageId: PageId?,
        val needsConfig: Boolean,
    )

    private class TestAppWidgetHostManager(
        private val list: List<WidgetProviderCandidate> = emptyList(),
        private val shouldThrow: Boolean = false,
    ) : AppWidgetHostManager() {
        var throwOnLoad: Boolean = shouldThrow

        override suspend fun listInstalledProviders(gridSpec: GridSpec): List<WidgetProviderCandidate> {
            if (throwOnLoad) throw IllegalStateException("provider failure")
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
        assertEquals("Widget 3", resolveWidgetStackDisplayLabel(base.copy(label = ""), 2, null, fallbackLabel = "Widget 3"))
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

    @Test
    fun `built-in widgets filter accurately by search query and category in ViewModel`() = runTest(testDispatcher) {
        val viewModel = WidgetPickerViewModel(
            hostManager = TestAppWidgetHostManager(),
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(11, BuiltInWidgetKind.entries.size)
        assertEquals(BuiltInWidgetKind.entries, viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("clock")
        advanceUntilIdle()
        assertEquals(
            listOf(BuiltInWidgetKind.IOS_CLOCK, BuiltInWidgetKind.IOS_WORLD_CLOCK),
            viewModel.uiState.value.builtInWidgets,
        )

        viewModel.updateQuery("world clock")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_WORLD_CLOCK), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("jam dunia")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_WORLD_CLOCK), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("photos")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_PHOTOS), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("musik")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_MEDIA_CONTROLS), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("timer")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_FOCUS_TIMER), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("countdown")
        advanceUntilIdle()
        assertTrue(BuiltInWidgetKind.IOS_COUNTDOWN in viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("hitung mundur")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_COUNTDOWN), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("senter")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_SHORTCUTS), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("RAM")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_BATTERIES), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("notes")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_NOTES), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("frequent")
        advanceUntilIdle()
        assertEquals(listOf(BuiltInWidgetKind.IOS_APP_SUGGESTIONS), viewModel.uiState.value.builtInWidgets)

        viewModel.updateQuery("no_matching_widget_xyz")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.builtInWidgets.isEmpty())

        assertEquals(
            listOf(
                BuiltInWidgetKind.IOS_CLOCK,
                BuiltInWidgetKind.IOS_CALENDAR,
                BuiltInWidgetKind.IOS_WORLD_CLOCK,
                BuiltInWidgetKind.IOS_FOCUS_TIMER,
                BuiltInWidgetKind.IOS_COUNTDOWN,
            ),
            filterBuiltInWidgetKinds("", WidgetCategoryFilter.CLOCK),
        )
        assertEquals(
            listOf(
                BuiltInWidgetKind.IOS_BATTERIES,
                BuiltInWidgetKind.IOS_APP_SUGGESTIONS,
                BuiltInWidgetKind.IOS_SHORTCUTS,
            ),
            filterBuiltInWidgetKinds("", WidgetCategoryFilter.SYSTEM),
        )
        assertEquals(
            listOf(
                BuiltInWidgetKind.IOS_NOTES,
                BuiltInWidgetKind.IOS_PHOTOS,
                BuiltInWidgetKind.IOS_MEDIA_CONTROLS,
            ),
            filterBuiltInWidgetKinds("", WidgetCategoryFilter.OTHER),
        )
    }

    @Test
    fun `placeBuiltInWidget allocates unique negative ids and skips system AppWidgetHost IPC`() = runTest(testDispatcher) {
        val page1 = PageId(1L)
        val gridSpec = GridSpec(4, 6, 4)
        val existingSingle = WorkspaceItem.Widget(
            id = ItemId(1L),
            pageId = page1,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(-1000),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_CLOCK),
            label = "Clock",
        )
        val existingStacked = WorkspaceItem.WidgetStack(
            id = ItemId(2L),
            pageId = page1,
            cellX = 2,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(
                WorkspaceItem.Widget(
                    id = ItemId(3L),
                    pageId = page1,
                    cellX = 2,
                    cellY = 1,
                    spanX = 2,
                    spanY = 2,
                    appWidgetId = AppWidgetId(-1001),
                    provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_NOTES),
                    label = "Quick Notes",
                ),
            ),
        )

        val placedCalls = mutableListOf<PlacedWidgetCall>()
        val delegateWorkspace = FakeWorkspaceRepository(
            initialSnapshot = WorkspaceSnapshot(
                pages = listOf(WorkspacePage(page1, 0, listOf(existingSingle, existingStacked))),
                dockItems = emptyList(),
                gridSpec = gridSpec,
            ),
        )
        val recordingWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun placeWidget(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): ItemId? {
                placedCalls.add(PlacedWidgetCall(candidate, appWidgetId, preferredPageId, needsConfig))
                return ItemId(900L + placedCalls.size)
            }

            override suspend fun placeWidgetWithResult(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): WidgetPlacementResult? {
                val itemId = placeWidget(
                    candidate = candidate,
                    appWidgetId = appWidgetId,
                    preferredPageId = preferredPageId,
                    gridSpec = gridSpec,
                    needsConfig = needsConfig,
                    reservePage0TopRow = reservePage0TopRow,
                ) ?: return null
                return WidgetPlacementResult(
                    itemId = itemId,
                    pageId = preferredPageId ?: page1,
                    pageIndex = 0,
                )
            }
        }

        var deleteCalled = false
        val spyHostManager = object : AppWidgetHostManager() {
            override fun deleteWidgetId(appWidgetId: Int) {
                deleteCalled = true
            }
        }

        val viewModel = WidgetPickerViewModel(
            hostManager = spyHostManager,
            workspaceRepository = recordingWorkspace,
            settingsRepository = FakeSettingsRepository(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var firstPlaced: Boolean? = null
        viewModel.placeBuiltInWidget(
            kind = BuiltInWidgetKind.IOS_CALENDAR,
            spanX = 4,
            spanY = 4,
            preferredPageId = page1,
            gridSpec = gridSpec,
        ) { ok -> firstPlaced = ok }
        advanceUntilIdle()

        assertTrue(firstPlaced == true)
        assertFalse(deleteCalled)
        assertEquals(1, placedCalls.size)
        val first = placedCalls[0]
        assertEquals(AppWidgetId(-1002), first.appWidgetId)
        assertTrue(AuroraBuiltInWidget.isBuiltInId(first.appWidgetId))
        assertTrue(AuroraBuiltInWidget.isBuiltIn(first.candidate.provider))
        assertFalse(first.needsConfig)
        assertEquals(4, first.candidate.defaultSpanX)
        assertEquals(4, first.candidate.defaultSpanY)
        assertEquals(page1, first.preferredPageId)

        var secondPlaced: Boolean? = null
        viewModel.placeBuiltInWidget(
            kind = BuiltInWidgetKind.IOS_BATTERIES,
            spanX = 4,
            spanY = 2,
            preferredPageId = page1,
            gridSpec = gridSpec,
        ) { ok -> secondPlaced = ok }
        advanceUntilIdle()

        assertTrue(secondPlaced == true)
        assertEquals(2, placedCalls.size)
        assertEquals(AppWidgetId(-1003), placedCalls[1].appWidgetId)
        assertNotEquals(placedCalls[0].appWidgetId, placedCalls[1].appWidgetId)
    }

    @Test
    fun `placeBuiltInWidget blocks placement when desktopLocked and handles full grid without host deletion`() = runTest(testDispatcher) {
        var deleteCalled = false
        val spyHostManager = object : AppWidgetHostManager() {
            override fun deleteWidgetId(appWidgetId: Int) {
                deleteCalled = true
            }
        }
        var placeInvocations = 0
        val delegateFullWorkspace = FakeWorkspaceRepository()
        val fullWorkspace = object : WorkspaceRepository by delegateFullWorkspace {
            override suspend fun placeWidget(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): ItemId? {
                placeInvocations += 1
                return null
            }

            override suspend fun placeWidgetWithResult(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): WidgetPlacementResult? {
                placeInvocations += 1
                return null
            }
        }

        val lockedViewModel = WidgetPickerViewModel(
            hostManager = spyHostManager,
            workspaceRepository = fullWorkspace,
            settingsRepository = FakeSettingsRepository(LauncherSettings(desktopLocked = true)),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            lockedViewModel.uiState.collect()
        }
        advanceUntilIdle()

        var lockedResult: Boolean? = null
        lockedViewModel.placeBuiltInWidget(
            kind = BuiltInWidgetKind.IOS_CLOCK,
            preferredPageId = null,
            gridSpec = GridSpec(4, 6, 4),
        ) { ok -> lockedResult = ok }
        advanceUntilIdle()

        assertEquals(false, lockedResult)
        assertEquals(0, placeInvocations)
        assertFalse(deleteCalled)

        val unlockedFullViewModel = WidgetPickerViewModel(
            hostManager = spyHostManager,
            workspaceRepository = fullWorkspace,
            settingsRepository = FakeSettingsRepository(LauncherSettings(desktopLocked = false)),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            unlockedFullViewModel.uiState.collect()
        }
        advanceUntilIdle()

        var fullResult: Boolean? = null
        unlockedFullViewModel.placeBuiltInWidget(
            kind = BuiltInWidgetKind.IOS_NOTES,
            preferredPageId = null,
            gridSpec = GridSpec(4, 6, 4),
        ) { ok -> fullResult = ok }
        advanceUntilIdle()

        assertEquals(false, fullResult)
        assertEquals(1, placeInvocations)
        assertFalse(deleteCalled)
    }

    @Test
    fun `resolveBuiltInSizePresets and clampBuiltInSpan respect widget and grid limits`() {
        val standardGrid = GridSpec(4, 6, 4)
        assertEquals(11, BuiltInWidgetKind.entries.size)
        BuiltInWidgetKind.entries.forEach { kind ->
            val presets = resolveBuiltInSizePresets(kind, standardGrid)
            assertEquals(kind.sizePresets, presets)
            presets.forEach { (w, h) ->
                assertTrue(w in kind.minSpanX..kind.maxSpanX)
                assertTrue(h in kind.minSpanY..kind.maxSpanY)
                assertTrue(w <= standardGrid.columns && h <= standardGrid.rows)
            }
        }

        assertEquals(listOf(2 to 2, 4 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_WORLD_CLOCK, standardGrid))
        assertEquals(listOf(2 to 2, 4 to 2, 4 to 4), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_PHOTOS, standardGrid))
        assertEquals(listOf(2 to 2, 4 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_MEDIA_CONTROLS, standardGrid))
        assertEquals(listOf(2 to 2, 4 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_FOCUS_TIMER, standardGrid))
        assertEquals(listOf(2 to 2, 4 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_COUNTDOWN, standardGrid))
        assertEquals(listOf(2 to 2, 4 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_SHORTCUTS, standardGrid))

        val compactGrid = GridSpec(3, 3, 4)
        assertEquals(listOf(2 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_CALENDAR, compactGrid))
        assertEquals(listOf(2 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_PHOTOS, compactGrid))
        assertEquals(listOf(3 to 2), resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_APP_SUGGESTIONS, compactGrid))
        assertEquals(4 to 2, clampBuiltInSpan(BuiltInWidgetKind.IOS_CLOCK, spanX = 6, spanY = 4, gridSpec = GridSpec(5, 6, 4)))
    }

    @Test
    fun `built-in widget pure helpers compute clock angles calendar grid and telemetry accurately`() {
        assertEquals(0f to 0f, computeClockHandAngles(0, 0))
        assertEquals(90f to 0f, computeClockHandAngles(3, 0))
        assertEquals(285f to 180f, computeClockHandAngles(9, 30))
        assertEquals(187.5f to 90f, computeClockHandAngles(18, 15))

        // December 2026 starts on Tuesday (index 2 in Sunday-first grid) and has 31 days.
        val decCells = buildMonthCalendarCells(YearMonth.of(2026, 12))
        assertEquals(35, decCells.size)
        assertEquals(null, decCells[0])
        assertEquals(null, decCells[1])
        assertEquals(1, decCells[2])
        assertEquals(31, decCells[32])
        assertEquals(null, decCells[33])

        assertNotEquals(batteryRingColor(75, isDark = true), batteryRingColor(35, isDark = true))
        assertNotEquals(batteryRingColor(35, isDark = true), batteryRingColor(12, isDark = true))
        assertEquals(batteryRingColor(50, isDark = false), batteryRingColor(100, isDark = false))

        assertEquals("0 MB", formatBytesCompact(0L))
        assertEquals("512 MB", formatBytesCompact(512L * 1024L * 1024L))
        assertEquals("4.2 GB", formatBytesCompact((4.2 * 1024.0 * 1024.0 * 1024.0).toLong()))
        assertEquals("68 GB", formatBytesCompact(68L * 1024L * 1024L * 1024L))
    }

    @Test
    fun `classifyWidgetCategory recognizes OEM system prefixes and uses whole-word tokens`() {
        val oemPrefixes = listOf(
            "com.transsion.launcher",
            "com.tecno.smartpanel",
            "com.infinix.xclub",
            "com.itel.assistant",
            "com.samsung.android.devicecare",
            "com.sec.android.daemonapp",
            "com.miui.securitycenter",
            "com.xiaomi.midrop",
            "com.coloros.smartdrive",
            "com.oplus.battery",
            "com.oneplus.desk",
            "com.vivo.upslide",
            "com.bbk.account",
            "com.huawei.health",
            "com.hihonor.tips",
        )
        oemPrefixes.forEach { pkg ->
            val oemCand = candidate1.copy(
                provider = ComponentKey(pkg, "QuickWidget", 0L),
                appLabel = "Device Helper",
                widgetLabel = "Quick Card",
                description = "OEM utility card",
            )
            assertEquals("Expected SYSTEM for $pkg", WidgetCategoryFilter.SYSTEM, classifyWidgetCategory(oemCand))
        }

        // Whole-word positive matches
        val dateCand = candidate1.copy(
            provider = ComponentKey("com.example.planner", "DayWidget", 0L),
            appLabel = "Planner",
            widgetLabel = "Today's Date",
            description = "Current date display",
        )
        val jamCand = candidate1.copy(
            provider = ComponentKey("com.example.idapp", "JamWidget", 0L),
            appLabel = "Penunjuk",
            widgetLabel = "Jam Digital",
            description = "Menampilkan jam sekarang",
        )
        val systemWordCand = candidate1.copy(
            provider = ComponentKey("com.example.monitor", "SysWidget", 0L),
            appLabel = "Monitor",
            widgetLabel = "System Status",
            description = "CPU and memory usage",
        )
        assertEquals(WidgetCategoryFilter.CLOCK, classifyWidgetCategory(dateCand))
        assertEquals(WidgetCategoryFilter.CLOCK, classifyWidgetCategory(jamCand))
        assertEquals(WidgetCategoryFilter.SYSTEM, classifyWidgetCategory(systemWordCand))

        // Substring false-positive guards ("updates" != "date", "Jamboard" != "jam", "ecosystem" != "system")
        val updatesCand = candidate1.copy(
            provider = ComponentKey("com.example.news", "NewsWidget", 0L),
            appLabel = "Daily News",
            widgetLabel = "Latest Updates",
            description = "Breaking headlines and updates",
        )
        val jamboardCand = candidate1.copy(
            provider = ComponentKey("com.google.android.apps.jamboard", "BoardWidget", 0L),
            appLabel = "Jamboard",
            widgetLabel = "Recent Jamboard",
            description = "Collaborative whiteboard",
        )
        val ecosystemCand = candidate1.copy(
            provider = ComponentKey("com.example.nature", "EcoWidget", 0L),
            appLabel = "Nature",
            widgetLabel = "Forest Ecosystem",
            description = "Systematic wildlife tracker",
        )
        assertEquals(WidgetCategoryFilter.OTHER, classifyWidgetCategory(updatesCand))
        assertEquals(WidgetCategoryFilter.OTHER, classifyWidgetCategory(jamboardCand))
        assertEquals(WidgetCategoryFilter.OTHER, classifyWidgetCategory(ecosystemCand))
    }

    @Test
    fun `viewModel pending widget placement survives lookup and releases uncommitted id on cancel or failure`() = runTest(testDispatcher) {
        val releasedCalls = mutableListOf<Pair<Int, Boolean>>()
        val spyHostManager = object : AppWidgetHostManager() {
            override fun releaseUncommittedWidgetId(
                appWidgetId: Int,
                hasRemainingSystemWidgets: Boolean,
            ) {
                releasedCalls.add(appWidgetId to hasRemainingSystemWidgets)
                super.releaseUncommittedWidgetId(appWidgetId, hasRemainingSystemWidgets)
            }
        }
        val delegateWorkspace = FakeWorkspaceRepository()
        val failingWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun placeWidget(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): ItemId? = null

            override suspend fun placeWidgetWithResult(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): WidgetPlacementResult? = null
        }

        val viewModel = WidgetPickerViewModel(
            hostManager = spyHostManager,
            workspaceRepository = failingWorkspace,
            settingsRepository = FakeSettingsRepository(),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // 1. Set pending placement, verify peek preserves state (Activity recreation survival)
        viewModel.setPendingWidgetPlacement(candidate1, appWidgetId = 42, hasSystemAppWidgets = false)
        assertEquals(PendingWidgetPlacement(candidate1, 42), viewModel.peekPendingWidgetPlacement())
        assertEquals(42, viewModel.pendingWidgetId)

        // 2. Replacing pending placement releases the prior uncommitted widget ID
        val candidate2 = candidate1.copy(
            provider = ComponentKey("com.example.other", "OtherWidget", 0L),
            widgetLabel = "Other",
        )
        viewModel.setPendingWidgetPlacement(candidate2, appWidgetId = 43, hasSystemAppWidgets = true)
        assertEquals(listOf(42 to false), releasedCalls)
        assertEquals(PendingWidgetPlacement(candidate2, 43), viewModel.peekPendingWidgetPlacement())

        // 3. Cancel pending placement releases uncommitted ID with passed flag and clears state
        viewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets = true)
        assertEquals(listOf(42 to false, 43 to true), releasedCalls)
        assertNull(viewModel.peekPendingWidgetPlacement())
        assertEquals(-1, viewModel.pendingWidgetId)

        // 4. Consume pending placement clears state without releasing ID, then failed commit releases it
        viewModel.setPendingWidgetPlacement(candidate1, appWidgetId = 44, hasSystemAppWidgets = false)
        val consumed = viewModel.consumePendingWidgetPlacement()
        assertEquals(PendingWidgetPlacement(candidate1, 44), consumed)
        assertNull(viewModel.peekPendingWidgetPlacement())
        assertEquals(2, releasedCalls.size)

        var commitResult: Boolean? = null
        viewModel.commitPlacedWidget(
            candidate = candidate1,
            appWidgetId = 44,
            preferredPageId = null,
            gridSpec = GridSpec(4, 6, 4),
            hasSystemAppWidgets = false,
        ) { ok -> commitResult = ok }
        advanceUntilIdle()

        assertEquals(false, commitResult)
        assertEquals(listOf(42 to false, 43 to true, 44 to false), releasedCalls)
    }

    @Test
    fun `effective resize bounds and default built-in preset index respect stack intersection and defaults`() {
        val gridSpec = GridSpec(4, 6, 4)
        val widgetA = WorkspaceItem.Widget(
            id = ItemId(1L),
            pageId = PageId(1L),
            cellX = 0,
            cellY = 0,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(10),
            provider = ComponentKey("com.example.a", "WidgetA", 0L),
            label = "A",
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 3,
        )
        val widgetB = widgetA.copy(
            id = ItemId(2L),
            appWidgetId = AppWidgetId(11),
            provider = ComponentKey("com.example.b", "WidgetB", 0L),
            label = "B",
            minSpanX = 2,
            minSpanY = 1,
            maxSpanX = 3,
            maxSpanY = 2,
        )
        val intersected = GridOccupancyEngine.intersectWidgetStackResizeBounds(listOf(widgetA, widgetB), gridSpec)
        val effectiveBounds = computeEffectiveWidgetResizeBounds(widgetA, gridSpec, intersected)
        assertEquals(WidgetResizeBounds(minW = 2, maxW = 3, minH = 2, maxH = 2), effectiveBounds)

        val worldClockPresets = resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_WORLD_CLOCK, gridSpec)
        assertEquals(1, resolveDefaultBuiltInPresetIndex(BuiltInWidgetKind.IOS_WORLD_CLOCK, worldClockPresets))
        val mediaPresets = resolveBuiltInSizePresets(BuiltInWidgetKind.IOS_MEDIA_CONTROLS, gridSpec)
        assertEquals(1, resolveDefaultBuiltInPresetIndex(BuiltInWidgetKind.IOS_MEDIA_CONTROLS, mediaPresets))
        assertEquals(0, resolveDefaultBuiltInPresetIndex(BuiltInWidgetKind.IOS_WORLD_CLOCK, listOf(2 to 2)))
    }

    @Test
    fun `loadProviders exposes loadError on failure and clears it on retry`() = runTest(testDispatcher) {
        val hostManager = TestAppWidgetHostManager(list = listOf(candidate1), shouldThrow = true)
        val viewModel = WidgetPickerViewModel(
            hostManager = hostManager,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.loadProviders(GridSpec(4, 6, 4))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.loadError)

        hostManager.throwOnLoad = false
        viewModel.loadProviders(GridSpec(4, 6, 4))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.loadError)
        assertEquals(1, viewModel.uiState.value.candidates.size)
    }

    @Test
    fun `builtInWidgetSearchKeywords excludes trademark siri term`() {
        assertFalse(
            builtInWidgetSearchKeywords(BuiltInWidgetKind.IOS_APP_SUGGESTIONS)
                .contains("siri", ignoreCase = true),
        )
    }

    @Test
    fun `placeBuiltInWidgetWithResult and commitPlacedWidgetWithResult report placed pageIndex`() = runTest(testDispatcher) {
        val page1 = PageId(1L)
        val page2 = PageId(2L)
        val gridSpec = GridSpec(4, 6, 4)
        val delegateWorkspace = FakeWorkspaceRepository(
            initialSnapshot = WorkspaceSnapshot(
                pages = listOf(
                    WorkspacePage(page1, 0, emptyList()),
                    WorkspacePage(page2, 1, emptyList()),
                ),
                dockItems = emptyList(),
                gridSpec = gridSpec,
            ),
        )
        val multiPageWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun placeWidgetWithResult(
                candidate: WidgetProviderCandidate,
                appWidgetId: AppWidgetId,
                preferredPageId: PageId?,
                gridSpec: GridSpec,
                needsConfig: Boolean,
                reservePage0TopRow: Boolean,
            ): WidgetPlacementResult = WidgetPlacementResult(
                itemId = ItemId(77L),
                pageId = page2,
                pageIndex = 1,
            )
        }
        val viewModel = WidgetPickerViewModel(
            hostManager = TestAppWidgetHostManager(listOf(candidate1)),
            workspaceRepository = multiPageWorkspace,
            settingsRepository = FakeSettingsRepository(),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var builtInPlacement: WidgetPlacementResult? = null
        viewModel.placeBuiltInWidgetWithResult(
            kind = BuiltInWidgetKind.IOS_CLOCK,
            preferredPageId = page1,
            gridSpec = gridSpec,
        ) { result -> builtInPlacement = result }
        advanceUntilIdle()

        assertEquals(WidgetPlacementResult(ItemId(77L), page2, 1), builtInPlacement)

        var systemPlacement: WidgetPlacementResult? = null
        viewModel.commitPlacedWidgetWithResult(
            candidate = candidate1,
            appWidgetId = 55,
            preferredPageId = page1,
            gridSpec = gridSpec,
        ) { result -> systemPlacement = result }
        advanceUntilIdle()

        assertEquals(WidgetPlacementResult(ItemId(77L), page2, 1), systemPlacement)
    }
}
