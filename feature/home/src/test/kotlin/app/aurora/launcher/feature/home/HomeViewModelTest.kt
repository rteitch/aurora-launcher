package app.aurora.launcher.feature.home

import androidx.compose.runtime.mutableFloatStateOf
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppSwipeActionType
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.DropResolution
import app.aurora.launcher.core.model.DropTarget
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.HomeUiMode
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.PerAppSwipeAction
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.testing.FakeAppCatalogRepository
import app.aurora.launcher.core.testing.FakeLauncherAppsGateway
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testDispatchers = AuroraDispatchers(
        io = testDispatcher,
        default = testDispatcher,
        main = testDispatcher,
    )

    private val keyA = ComponentKey("app.test.a", "MainActivity", 0L)
    private val keyB = ComponentKey("app.test.b", "MainActivity", 0L)

    private val appA = AppEntry(
        key = keyA,
        label = "Test App A",
        sortKey = "test app a",
        libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
        isHidden = false,
    )
    private val appB = AppEntry(
        key = keyB,
        label = "Test App B",
        sortKey = "test app b",
        libraryGroup = LibraryGroup.UTILITIES,
        isHidden = false,
    )

    private val sampleSnapshot = WorkspaceSnapshot(
        pages = listOf(
            WorkspacePage(
                id = PageId(1L),
                position = 0,
                items = listOf(
                    WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 0), keyA),
                ),
            ),
        ),
        dockItems = listOf(
            WorkspaceItem.App(ItemId(20L), LeafPlacement.Dock(0), keyB),
        ),
        gridSpec = GridSpec(4, 6, 4),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        workspaceRepo: WorkspaceRepository = FakeWorkspaceRepository(sampleSnapshot),
        appCatalogRepo: FakeAppCatalogRepository = FakeAppCatalogRepository(listOf(appA, appB)),
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
        gateway: FakeLauncherAppsGateway = FakeLauncherAppsGateway(),
        widgetHostManager: AppWidgetHostManager = AppWidgetHostManager(),
        iconLoader: IconCacheAndLoader = IconCacheAndLoader(),
        iconPackGateway: IconPackGateway = IconPackGateway(),
        biometricAuthGateway: BiometricAuthGateway = BiometricAuthGateway(),
    ): HomeViewModel {
        return HomeViewModel(
            workspaceRepository = workspaceRepo,
            appCatalogRepository = appCatalogRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            widgetHostManager = widgetHostManager,
            iconLoader = iconLoader,
            iconPackGateway = iconPackGateway,
            dispatchers = testDispatchers,
            biometricAuthGateway = biometricAuthGateway,
        )
    }

    @Test
    fun `uiState initializes with snapshot and catalog mapping`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1, state.workspace.pages.size)
        assertEquals(1, state.workspace.dockItems.size)
        assertTrue(state.catalogByKey.containsKey(keyA))
        assertTrue(state.catalogByKey.containsKey(keyB))
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun `edit mode transitions correctly`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.enterEditMode()
        advanceUntilIdle()
        assertEquals(HomeUiMode.EditMode(dragSession = null), viewModel.uiState.value.mode)

        viewModel.exitEditMode()
        advanceUntilIdle()
        assertEquals(HomeUiMode.Normal, viewModel.uiState.value.mode)
    }

    @Test
    fun `undo and redo stack updates upon packing workspace`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)

        viewModel.packWorkspace()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)

        viewModel.undo()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canUndo)
        assertTrue(viewModel.uiState.value.canRedo)

        viewModel.redo()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)
    }

    @Test
    fun `quick actions can be opened and dismissed`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val item = sampleSnapshot.pages[0].items[0]
        viewModel.openQuickActions(item)
        advanceUntilIdle()

        val target = viewModel.uiState.value.quickActionsTarget
        assertNotNull(target)
        assertEquals(item.id, target?.item?.id)

        viewModel.dismissQuickActions()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.quickActionsTarget)
    }

    @Test
    fun `addNewPage and deletePage update workspace pages`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.workspace.pages.size)

        viewModel.addNewPage()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.workspace.pages.size)

        val newPageId = viewModel.uiState.value.workspace.pages.last().id
        viewModel.deletePage(newPageId)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.workspace.pages.size)
    }

    @Test
    fun `completeDrop invokes applyDropAndPack with atomic single transaction`() = runTest(testDispatcher) {
        val workspaceRepo = FakeWorkspaceRepository(sampleSnapshot)
        val viewModel = createViewModel(workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val item = sampleSnapshot.pages[0].items[0]
        viewModel.completeDrop(
            draggedItemId = item.id,
            target = DropTarget.DesktopCell(PageId(1L), 1, 1),
            defaultFolderTitle = "Folder",
            onRejected = {},
        )
        advanceUntilIdle()

        assertTrue(workspaceRepo.dropAndPackCallCount >= 1)
    }

    @Test
    fun `desktopLocked prevents enterEditMode beginDrag and page modifications`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(desktopLocked = true) }
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(HomeUiMode.Normal, viewModel.uiState.value.mode)
        viewModel.enterEditMode()
        advanceUntilIdle()
        assertEquals(HomeUiMode.Normal, viewModel.uiState.value.mode)

        val item = sampleSnapshot.pages[0].items[0]
        viewModel.beginDrag(item, 0)
        advanceUntilIdle()
        assertEquals(HomeUiMode.Normal, viewModel.uiState.value.mode)

        viewModel.addNewPage()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.workspace.pages.size)
    }

    @Test
    fun `desktopLocked prevents completeDrop undo redo and removeSmartHeader`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(desktopLocked = true, showSmartHeaderOnPage1 = true) }
        val workspaceRepo = FakeWorkspaceRepository(sampleSnapshot)
        val viewModel = createViewModel(settingsRepo = settingsRepo, workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var dropRejected = false
        val item = sampleSnapshot.pages[0].items[0]
        viewModel.completeDrop(
            draggedItemId = item.id,
            target = DropTarget.DesktopCell(PageId(1L), 3, 3),
            defaultFolderTitle = "Folder",
            onRejected = { dropRejected = true },
        )
        advanceUntilIdle()
        assertTrue(dropRejected)

        viewModel.removeSmartHeader()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.showSmartHeaderOnPage1)
    }

    @Test
    fun `cycleWallpaperStyle advances curated cycle and notifies callback`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val initialStyle = settingsRepo.currentSettings.wallpaperStyle
        val expectedNext = settingsRepo.currentSettings.nextWallpaperStyleInCycle(hasValidCustomWallpaper = false)
        var reportedStyle: WallpaperStyle? = null
        viewModel.cycleWallpaperStyle { reportedStyle = it }
        advanceUntilIdle()

        assertNotEquals(initialStyle, reportedStyle)
        assertEquals(expectedNext, reportedStyle)
        assertEquals(expectedNext, settingsRepo.currentSettings.wallpaperStyle)
    }

    @Test
    fun `toggleLockApp auto-enables biometricAppLockEnabled when locking an app`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val availableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = true
        }
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            biometricAuthGateway = availableBiometric,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.biometricAppLockEnabled)

        assertTrue(viewModel.toggleLockApp(keyA, currentlyLocked = false))
        advanceUntilIdle()

        assertTrue(settingsRepo.currentSettings.biometricAppLockEnabled)
        assertTrue(viewModel.uiState.value.catalogByKey[keyA]?.isLocked == true)
    }

    @Test
    fun `moveItemByAccessibility pushes undo and uses applyDropAndPack`() = runTest(testDispatcher) {
        val workspaceRepo = FakeWorkspaceRepository(sampleSnapshot)
        val viewModel = createViewModel(workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val item = sampleSnapshot.pages[0].items[0]
        viewModel.moveItemByAccessibility(item, 1, 0, "Folder")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canUndo)
        assertTrue(workspaceRepo.dropAndPackCallCount >= 1)
    }

    @Test
    fun `addNewPage respects MAX_PAGES limit and reports onLimitReached`() = runTest(testDispatcher) {
        val maxPages = List(GridOccupancyEngine.MAX_PAGES) { idx ->
            WorkspacePage(PageId(idx + 1L), idx, emptyList())
        }
        val workspaceRepo = FakeWorkspaceRepository(
            WorkspaceSnapshot(pages = maxPages, dockItems = emptyList(), gridSpec = GridSpec(4, 6, 4)),
        )
        val viewModel = createViewModel(workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var limitReached = false
        viewModel.addNewPage(onLimitReached = { limitReached = true })
        advanceUntilIdle()

        assertTrue(limitReached)
        assertEquals(GridOccupancyEngine.MAX_PAGES, viewModel.uiState.value.workspace.pages.size)
        assertFalse(viewModel.uiState.value.canUndo)
    }

    @Test
    fun `deletePage returns false and skips undo when remaining pages have no free space`() = runTest(testDispatcher) {
        val fullPage0Items = buildList {
            var id = 100L
            for (y in 0 until 6) {
                for (x in 0 until 4) {
                    add(WorkspaceItem.App(ItemId(id++), LeafPlacement.Desktop(PageId(1L), x, y), keyA))
                }
            }
        }
        val page1Item = WorkspaceItem.App(ItemId(500L), LeafPlacement.Desktop(PageId(2L), 0, 0), keyB)
        val workspaceRepo = FakeWorkspaceRepository(
            WorkspaceSnapshot(
                pages = listOf(
                    WorkspacePage(PageId(1L), 0, fullPage0Items),
                    WorkspacePage(PageId(2L), 1, listOf(page1Item)),
                ),
                dockItems = emptyList(),
                gridSpec = GridSpec(4, 6, 4),
            ),
        )
        val viewModel = createViewModel(workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var deleted: Boolean? = null
        viewModel.deletePage(PageId(2L)) { deleted = it }
        advanceUntilIdle()

        assertEquals(false, deleted)
        assertEquals(2, viewModel.uiState.value.workspace.pages.size)
        assertFalse(viewModel.uiState.value.canUndo)
    }

    @Test
    fun `setPerAppSwipeAction stores updates and clears per-app swipe gestures using compact key`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val launchTargetAction = PerAppSwipeAction(
            type = AppSwipeActionType.LAUNCH_APP,
            targetPackage = keyB.packageName,
            targetActivity = keyB.activityClass,
            targetUserSerial = keyB.userSerial,
        )
        viewModel.setPerAppSwipeAction(keyA, launchTargetAction)
        advanceUntilIdle()
        assertEquals(launchTargetAction, settingsRepo.currentSettings.perAppSwipeUpActions[keyA.asCompactKey()])

        val spotlightAction = PerAppSwipeAction(type = AppSwipeActionType.OPEN_SPOTLIGHT)
        viewModel.setPerAppSwipeAction(keyA, spotlightAction)
        advanceUntilIdle()
        assertEquals(spotlightAction, settingsRepo.currentSettings.perAppSwipeUpActions[keyA.asCompactKey()])

        viewModel.setPerAppSwipeAction(keyA, PerAppSwipeAction(type = AppSwipeActionType.NONE))
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.perAppSwipeUpActions.containsKey(keyA.asCompactKey()))

        viewModel.setPerAppSwipeAction(keyA, spotlightAction)
        advanceUntilIdle()
        viewModel.setPerAppSwipeAction(keyA, null)
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.perAppSwipeUpActions.containsKey(keyA.asCompactKey()))
    }

    @Test
    fun `setIconOverride and clearIconOverride update state delete previous file and evict icon cache`() = runTest(testDispatcher) {
        val deletedPaths = mutableListOf<String>()
        val evictedKeys = mutableListOf<ComponentKey>()
        val spyLoader = object : IconCacheAndLoader() {
            override fun deleteCustomIconOverrideFile(path: String?) {
                if (!path.isNullOrBlank()) deletedPaths.add(path)
            }

            override fun evict(
                key: ComponentKey,
                iconPackPackage: String?,
                overrideSpec: IconOverrideSpec?,
            ) {
                evictedKeys.add(key)
            }
        }
        val viewModel = createViewModel(iconLoader = spyLoader)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val firstSpec = IconOverrideSpec(component = keyA, customImagePath = "/files/custom_icons/a_1.png")
        viewModel.setIconOverride(firstSpec)
        advanceUntilIdle()
        assertEquals(firstSpec, viewModel.uiState.value.iconOverrides[keyA])
        assertTrue(evictedKeys.contains(keyA))

        val secondSpec = IconOverrideSpec(component = keyA, iconPackPackage = "com.pack.aurora", drawableName = "ic_a")
        viewModel.setIconOverride(secondSpec)
        advanceUntilIdle()
        assertEquals(secondSpec, viewModel.uiState.value.iconOverrides[keyA])
        assertEquals(listOf("/files/custom_icons/a_1.png"), deletedPaths)

        viewModel.clearIconOverride(keyA)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.iconOverrides[keyA])
    }

    @Test
    fun `shareApp delegates to launcherAppsGateway and dismisses quick actions`() = runTest(testDispatcher) {
        val gateway = FakeLauncherAppsGateway()
        val viewModel = createViewModel(gateway = gateway)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val item = sampleSnapshot.pages[0].items[0]
        viewModel.openQuickActions(item)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.quickActionsTarget)

        viewModel.shareApp(keyA, "Test App A", "Check out Test App A: https://play.google.com/store/apps/details?id=app.test.a")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.quickActionsTarget)
        assertEquals(listOf(keyA to "Test App A"), gateway.sharedApps)
    }

    @Test
    fun `reorderPage updates page order pushes undo and respects desktopLocked`() = runTest(testDispatcher) {
        val multiPageSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(PageId(1L), 0, emptyList()),
                WorkspacePage(PageId(2L), 1, emptyList()),
                WorkspacePage(PageId(3L), 2, emptyList()),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val workspaceRepo = FakeWorkspaceRepository(multiPageSnapshot)
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(workspaceRepo = workspaceRepo, settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.reorderPage(PageId(3L), 0)
        advanceUntilIdle()

        assertEquals(listOf(PageId(3L), PageId(1L), PageId(2L)), viewModel.uiState.value.workspace.pages.map { it.id })
        assertTrue(viewModel.uiState.value.canUndo)

        settingsRepo.updateSettings { it.copy(desktopLocked = true) }
        advanceUntilIdle()

        viewModel.reorderPage(PageId(2L), 0)
        advanceUntilIdle()
        assertEquals(listOf(PageId(3L), PageId(1L), PageId(2L)), viewModel.uiState.value.workspace.pages.map { it.id })
    }

    @Test
    fun `setDefaultHomePage persists page id unhides target and clears on delete`() = runTest(testDispatcher) {
        val multiPageSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(PageId(1L), 0, emptyList()),
                WorkspacePage(PageId(2L), 1, emptyList()),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val workspaceRepo = FakeWorkspaceRepository(multiPageSnapshot)
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(hiddenPageIds = setOf(2L)) }
        val viewModel = createViewModel(workspaceRepo = workspaceRepo, settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setDefaultHomePage(PageId(2L))
        advanceUntilIdle()

        assertEquals(2L, settingsRepo.currentSettings.defaultHomePageId)
        assertFalse(2L in settingsRepo.currentSettings.hiddenPageIds)

        viewModel.deletePage(PageId(2L))
        advanceUntilIdle()
        assertNull(settingsRepo.currentSettings.defaultHomePageId)
    }

    @Test
    fun `setCustomAppLabel stores updates and clears custom app labels`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setCustomAppLabel(keyA, "  Work Mail  ")
        advanceUntilIdle()
        assertEquals("Work Mail", settingsRepo.currentSettings.customAppLabels[keyA.asCompactKey()])
        assertEquals("Work Mail", viewModel.uiState.value.settings.effectiveAppLabel(appA))

        viewModel.setCustomAppLabel(keyA, "   ")
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.customAppLabels.containsKey(keyA.asCompactKey()))

        viewModel.setCustomAppLabel(keyA, "Inbox")
        advanceUntilIdle()
        assertEquals("Inbox", settingsRepo.currentSettings.customAppLabels[keyA.asCompactKey()])

        viewModel.setCustomAppLabel(keyA, null)
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.customAppLabels.containsKey(keyA.asCompactKey()))
    }

    @Test
    fun `wallpaperStyleLabelRes maps every WallpaperStyle entry including v2_3 presets`() {
        val curatedLabels = WallpaperStyle.curatedPresets.map { style ->
            val resId = wallpaperStyleLabelRes(style)
            assertTrue("Expected valid string res for $style", resId != 0)
            resId
        }
        assertEquals(12, WallpaperStyle.curatedPresets.size)
        assertEquals(
            "Every curated wallpaper preset must have a distinct label resource",
            WallpaperStyle.curatedPresets.size,
            curatedLabels.toSet().size,
        )
        assertTrue(WallpaperStyle.SOLAR_FLARE in WallpaperStyle.curatedPresets)
        assertTrue(WallpaperStyle.MIDNIGHT_AURORA in WallpaperStyle.curatedPresets)
        assertTrue(WallpaperStyle.PASTEL_SILK in WallpaperStyle.curatedPresets)
        WallpaperStyle.entries.forEach { style ->
            assertTrue("Expected valid string res for $style", wallpaperStyleLabelRes(style) != 0)
        }
    }

    @Test
    fun `setWallpaperStyle setHomeLayoutStyle and setIconVisualStyle persist live quick gallery selections`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setWallpaperStyle(WallpaperStyle.SOLAR_FLARE)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.SOLAR_FLARE, settingsRepo.currentSettings.wallpaperStyle)
        assertEquals(WallpaperStyle.SOLAR_FLARE, viewModel.uiState.value.settings.wallpaperStyle)

        viewModel.setWallpaperStyle(WallpaperStyle.SYSTEM_WALLPAPER)
        advanceUntilIdle()
        assertEquals(WallpaperStyle.SYSTEM_WALLPAPER, settingsRepo.currentSettings.wallpaperStyle)

        viewModel.setHomeLayoutStyle(HomeLayoutStyle.THUMB_REACH)
        advanceUntilIdle()
        assertEquals(HomeLayoutStyle.THUMB_REACH, settingsRepo.currentSettings.homeLayoutStyle)

        viewModel.setHomeLayoutStyle(HomeLayoutStyle.FOCUS_LIST)
        advanceUntilIdle()
        assertEquals(HomeLayoutStyle.FOCUS_LIST, viewModel.uiState.value.settings.homeLayoutStyle)

        viewModel.setIconVisualStyle(IconVisualStyle.LIQUID_GLASS)
        advanceUntilIdle()
        assertEquals(IconVisualStyle.LIQUID_GLASS, settingsRepo.currentSettings.effectiveIconVisualStyle())
        assertFalse(settingsRepo.currentSettings.monochromeIcons)

        viewModel.setIconVisualStyle(IconVisualStyle.MONOCHROME)
        advanceUntilIdle()
        assertEquals(IconVisualStyle.MONOCHROME, settingsRepo.currentSettings.effectiveIconVisualStyle())
        assertTrue(settingsRepo.currentSettings.monochromeIcons)

        viewModel.setIconVisualStyle(IconVisualStyle.ORIGINAL)
        advanceUntilIdle()
        assertEquals(IconVisualStyle.ORIGINAL, settingsRepo.currentSettings.effectiveIconVisualStyle())
        assertFalse(settingsRepo.currentSettings.monochromeIcons)
    }

    @Test
    fun `sortCurrentPage sorts NAME_ASC respecting custom labels and leaves other pages untouched`() = runTest(testDispatcher) {
        val keyZebra = ComponentKey("app.test.zebra", "MainActivity", 0L)
        val keyBeta = ComponentKey("app.test.beta", "MainActivity", 0L)
        val keyGamma = ComponentKey("app.test.gamma", "MainActivity", 0L)
        val keyOtherPage = ComponentKey("app.test.other", "MainActivity", 0L)

        val apps = listOf(
            AppEntry(key = keyZebra, label = "Zebra", sortKey = "zebra", libraryGroup = LibraryGroup.UTILITIES),
            AppEntry(key = keyBeta, label = "Beta", sortKey = "beta", libraryGroup = LibraryGroup.SOCIAL),
            AppEntry(key = keyGamma, label = "Gamma", sortKey = "gamma", libraryGroup = LibraryGroup.GAMES),
            AppEntry(key = keyOtherPage, label = "Other Page App", sortKey = "other page app", libraryGroup = LibraryGroup.OTHER),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(101L), LeafPlacement.Desktop(PageId(1L), 2, 2), keyGamma),
                        WorkspaceItem.App(ItemId(102L), LeafPlacement.Desktop(PageId(1L), 1, 1), keyBeta),
                        WorkspaceItem.App(ItemId(103L), LeafPlacement.Desktop(PageId(1L), 3, 1), keyZebra),
                    ),
                ),
                WorkspacePage(
                    id = PageId(2L),
                    position = 1,
                    items = listOf(
                        WorkspaceItem.App(ItemId(201L), LeafPlacement.Desktop(PageId(2L), 2, 3), keyOtherPage),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        // Rename Zebra -> Alpha so custom label drives alphabetical sorting; keep smart header active on page 1
        settingsRepo.updateSettings {
            it.copy(
                showSmartHeaderOnPage1 = true,
                customAppLabels = mapOf(keyZebra.asCompactKey() to "Alpha"),
            )
        }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(snapshot),
            appCatalogRepo = FakeAppCatalogRepository(apps),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var changed: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.NAME_ASC) { changed = it }
        advanceUntilIdle()

        assertEquals(true, changed)
        val page1Coords = viewModel.uiState.value.workspace.pages[0].items.associate { item ->
            val p = (item as WorkspaceItem.App).placement as LeafPlacement.Desktop
            item.id to (p.cellX to p.cellY)
        }
        // Row 0 is reserved for Smart Glance on page 1, so sorted items begin on row 1: Alpha, Beta, Gamma
        assertEquals(0 to 1, page1Coords[ItemId(103L)])
        assertEquals(1 to 1, page1Coords[ItemId(102L)])
        assertEquals(2 to 1, page1Coords[ItemId(101L)])

        // Page 2 remains untouched
        val page2Item = viewModel.uiState.value.workspace.pages[1].items.single() as WorkspaceItem.App
        assertEquals(LeafPlacement.Desktop(PageId(2L), 2, 3), page2Item.placement)
    }

    @Test
    fun `sortCurrentPage supports NAME_DESC, CATEGORY, and COMPACT_GAPS`() = runTest(testDispatcher) {
        val keySocial = ComponentKey("app.test.social", "MainActivity", 0L)
        val keyGame = ComponentKey("app.test.game", "MainActivity", 0L)
        val keyUtil = ComponentKey("app.test.util", "MainActivity", 0L)
        val folderChild1 = WorkspaceItem.App(ItemId(301L), LeafPlacement.InFolder(ItemId(300L), 0), keyA)
        val folderChild2 = WorkspaceItem.App(ItemId(302L), LeafPlacement.InFolder(ItemId(300L), 1), keyB)

        val apps = listOf(
            AppEntry(key = keySocial, label = "Chat", sortKey = "chat", libraryGroup = LibraryGroup.SOCIAL),
            AppEntry(key = keyGame, label = "Arcade", sortKey = "arcade", libraryGroup = LibraryGroup.GAMES),
            AppEntry(key = keyUtil, label = "Toolbox", sortKey = "toolbox", libraryGroup = LibraryGroup.UTILITIES),
            appA,
            appB,
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(11L), LeafPlacement.Desktop(PageId(1L), 3, 0), keyUtil),
                        WorkspaceItem.App(ItemId(12L), LeafPlacement.Desktop(PageId(1L), 1, 2), keyGame),
                        WorkspaceItem.PinnedShortcut(
                            id = ItemId(13L),
                            placement = LeafPlacement.Desktop(PageId(1L), 0, 3),
                            shortcutId = "sc_1",
                            packageName = "app.test.shortcut",
                            userSerial = 0L,
                            label = "Direct Call",
                        ),
                        WorkspaceItem.Folder(
                            id = ItemId(300L),
                            placement = ContainerPlacement.Desktop(PageId(1L), 2, 4),
                            title = "Work Folder",
                            children = listOf(folderChild1, folderChild2),
                        ),
                        WorkspaceItem.App(ItemId(14L), LeafPlacement.Desktop(PageId(1L), 3, 4), keySocial),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(showSmartHeaderOnPage1 = false) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(snapshot),
            appCatalogRepo = FakeAppCatalogRepository(apps),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        fun coordsById(): Map<ItemId, Pair<Int, Int>> = viewModel.uiState.value.workspace.pages[0].items.associate { item ->
            val bounds = GridOccupancyEngine.itemDesktopBounds(item)!!
            item.id to (bounds.first to bounds.second)
        }

        // 1. COMPACT_GAPS keeps reading order (11, 12, 13, 300, 14) and closes all gaps starting at (0, 0)
        var compactChanged: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.COMPACT_GAPS) { compactChanged = it }
        advanceUntilIdle()
        assertEquals(true, compactChanged)
        val afterCompact = coordsById()
        assertEquals(0 to 0, afterCompact[ItemId(11L)])
        assertEquals(1 to 0, afterCompact[ItemId(12L)])
        assertEquals(2 to 0, afterCompact[ItemId(13L)])
        assertEquals(3 to 0, afterCompact[ItemId(300L)])
        assertEquals(0 to 1, afterCompact[ItemId(14L)])

        // 2. NAME_DESC sorts Z -> A: Work Folder, Toolbox, Direct Call, Chat, Arcade
        var descChanged: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.NAME_DESC) { descChanged = it }
        advanceUntilIdle()
        assertEquals(true, descChanged)
        val afterDesc = coordsById()
        assertEquals(0 to 0, afterDesc[ItemId(300L)])
        assertEquals(1 to 0, afterDesc[ItemId(11L)])
        assertEquals(2 to 0, afterDesc[ItemId(13L)])
        assertEquals(3 to 0, afterDesc[ItemId(14L)])
        assertEquals(0 to 1, afterDesc[ItemId(12L)])

        // 3. CATEGORY groups: 0_FOLDERS (300) -> GAMES (12) -> SHORTCUTS (13) -> SOCIAL (14) -> UTILITIES (11)
        var categoryChanged: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.CATEGORY) { categoryChanged = it }
        advanceUntilIdle()
        assertEquals(true, categoryChanged)
        val afterCategory = coordsById()
        assertEquals(0 to 0, afterCategory[ItemId(300L)])
        assertEquals(1 to 0, afterCategory[ItemId(12L)])
        assertEquals(2 to 0, afterCategory[ItemId(13L)])
        assertEquals(3 to 0, afterCategory[ItemId(14L)])
        assertEquals(0 to 1, afterCategory[ItemId(11L)])
    }

    @Test
    fun `sortCurrentPage pushes undo history so undo restores pre-sort layout`() = runTest(testDispatcher) {
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 3, 2), keyB),
                        WorkspaceItem.App(ItemId(11L), LeafPlacement.Desktop(PageId(1L), 1, 4), keyA),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(showSmartHeaderOnPage1 = false) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(snapshot),
            appCatalogRepo = FakeAppCatalogRepository(listOf(appA, appB)),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canUndo)

        var changed: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.NAME_ASC) { changed = it }
        advanceUntilIdle()

        assertEquals(true, changed)
        assertTrue(viewModel.uiState.value.canUndo)
        val sortedCoords = viewModel.uiState.value.workspace.pages[0].items.associate { item ->
            val p = (item as WorkspaceItem.App).placement as LeafPlacement.Desktop
            item.id to (p.cellX to p.cellY)
        }
        assertEquals(0 to 0, sortedCoords[ItemId(11L)])
        assertEquals(1 to 0, sortedCoords[ItemId(10L)])

        viewModel.undo()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canUndo)
        assertTrue(viewModel.uiState.value.canRedo)
        val restoredCoords = viewModel.uiState.value.workspace.pages[0].items.associate { item ->
            val p = (item as WorkspaceItem.App).placement as LeafPlacement.Desktop
            item.id to (p.cellX to p.cellY)
        }
        assertEquals(3 to 2, restoredCoords[ItemId(10L)])
        assertEquals(1 to 4, restoredCoords[ItemId(11L)])
    }

    @Test
    fun `sortCurrentPage returns false and skips undo when already sorted or desktopLocked`() = runTest(testDispatcher) {
        val alreadySortedSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 0), keyA),
                        WorkspaceItem.App(ItemId(11L), LeafPlacement.Desktop(PageId(1L), 1, 0), keyB),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(showSmartHeaderOnPage1 = false) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(alreadySortedSnapshot),
            appCatalogRepo = FakeAppCatalogRepository(listOf(appA, appB)),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var alreadySortedResult: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.NAME_ASC) { alreadySortedResult = it }
        advanceUntilIdle()

        assertEquals(false, alreadySortedResult)
        assertFalse(viewModel.uiState.value.canUndo)

        // Lock desktop and request a real change (NAME_DESC): must be blocked without pushing undo
        settingsRepo.updateSettings { it.copy(desktopLocked = true) }
        advanceUntilIdle()

        var lockedResult: Boolean? = null
        viewModel.sortCurrentPage(PageId(1L), PageSortOrder.NAME_DESC) { lockedResult = it }
        advanceUntilIdle()

        assertEquals(false, lockedResult)
        assertFalse(viewModel.uiState.value.canUndo)
        val coordsAfterLock = viewModel.uiState.value.workspace.pages[0].items.associate { item ->
            val p = (item as WorkspaceItem.App).placement as LeafPlacement.Desktop
            item.id to (p.cellX to p.cellY)
        }
        assertEquals(0 to 0, coordsAfterLock[ItemId(10L)])
        assertEquals(1 to 0, coordsAfterLock[ItemId(11L)])
    }

    @Test
    fun `multi-step moveItemByAccessibility reads live coordinates and respects Smart Glance row 0`() = runTest(testDispatcher) {
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 1), keyA),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(showSmartHeaderOnPage1 = true, autoReflowGrid = false) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(snapshot),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Step 1: move right (0,1) -> (1,1)
        viewModel.moveItemByAccessibility(ItemId(10L), dx = 1, dy = 0, defaultFolderTitle = "Folder", smartHeaderPageId = PageId(1L))
        advanceUntilIdle()
        // Step 2: move right again using ItemId -> must advance from live (1,1) to (2,1), not repeat (0,1) -> (1,1)
        viewModel.moveItemByAccessibility(ItemId(10L), dx = 1, dy = 0, defaultFolderTitle = "Folder", smartHeaderPageId = PageId(1L))
        advanceUntilIdle()
        // Step 3: attempt to move up into Smart Glance row 0 -> must stay clamped at row 1
        viewModel.moveItemByAccessibility(ItemId(10L), dx = 0, dy = -1, defaultFolderTitle = "Folder", smartHeaderPageId = PageId(1L))
        advanceUntilIdle()

        val moved = viewModel.uiState.value.workspace.pages[0].items.first { it.id == ItemId(10L) } as WorkspaceItem.App
        val placement = moved.placement as LeafPlacement.Desktop
        assertEquals(2, placement.cellX)
        assertEquals(1, placement.cellY)
    }

    @Test
    fun `completeDrop protects Smart Glance row 0 on active smartHeaderPageId`() = runTest(testDispatcher) {
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(id = PageId(1L), position = 0, items = emptyList()),
                WorkspacePage(
                    id = PageId(2L),
                    position = 1,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(2L), 1, 2), keyA),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        // Page 1 is hidden so Page 2 is the first visible page hosting Smart Glance
        settingsRepo.updateSettings {
            it.copy(
                showSmartHeaderOnPage1 = true,
                hiddenPageIds = setOf(1L),
                autoReflowGrid = false,
            )
        }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(snapshot),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var rejected = false
        viewModel.completeDrop(
            draggedItemId = ItemId(10L),
            target = DropTarget.DesktopCell(PageId(2L), 0, 0),
            defaultFolderTitle = "Folder",
            onRejected = { rejected = true },
            smartHeaderPageId = PageId(2L),
        )
        advanceUntilIdle()

        assertTrue(rejected)
        assertFalse(viewModel.uiState.value.canUndo)
        val untouched = viewModel.uiState.value.workspace.pages[1].items.first() as WorkspaceItem.App
        val p = untouched.placement as LeafPlacement.Desktop
        assertEquals(1, p.cellX)
        assertEquals(2, p.cellY)
    }

    @Test
    fun `completeDrop swaps Desktop item with full Dock slot and pushes undo`() = runTest(testDispatcher) {
        val keyC = ComponentKey("app.test.c", "MainActivity", 0L)
        val keyD = ComponentKey("app.test.d", "MainActivity", 0L)
        val keyE = ComponentKey("app.test.e", "MainActivity", 0L)
        val fullDockSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 2, 3), keyA),
                    ),
                ),
            ),
            dockItems = listOf(
                WorkspaceItem.App(ItemId(20L), LeafPlacement.Dock(0), keyB),
                WorkspaceItem.App(ItemId(21L), LeafPlacement.Dock(1), keyC),
                WorkspaceItem.App(ItemId(22L), LeafPlacement.Dock(2), keyD),
                WorkspaceItem.App(ItemId(23L), LeafPlacement.Dock(3), keyE),
            ),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(autoReflowGrid = false) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(fullDockSnapshot),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var rejected = false
        viewModel.completeDrop(
            draggedItemId = ItemId(10L),
            target = DropTarget.DockSlot(1),
            defaultFolderTitle = "Folder",
            onRejected = { rejected = true },
        )
        advanceUntilIdle()

        assertFalse(rejected)
        assertTrue(viewModel.uiState.value.canUndo)
        val dockAt1 = viewModel.uiState.value.workspace.dockItems
            .firstOrNull { (it as? WorkspaceItem.App)?.placement == LeafPlacement.Dock(1) }
        assertEquals(ItemId(10L), dockAt1?.id)
        val displaced = viewModel.uiState.value.workspace.pages[0].items
            .firstOrNull { it.id == ItemId(21L) } as? WorkspaceItem.App
        assertEquals(LeafPlacement.Desktop(PageId(1L), 2, 3), displaced?.placement)
    }

    @Test
    fun `packWorkspace no-op returns false without pushing undo`() = runTest(testDispatcher) {
        val alreadyPacked = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 1), keyA),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(showSmartHeaderOnPage1 = true) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(alreadyPacked),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var reportedChanged: Boolean? = null
        viewModel.packWorkspace(smartHeaderPageId = PageId(1L)) { reportedChanged = it }
        advanceUntilIdle()

        assertEquals(false, reportedChanged)
        assertFalse(viewModel.uiState.value.canUndo)
    }

    @Test
    fun `removeItemFromHome for system widget deletes widget id and purges dead undo history`() = runTest(testDispatcher) {
        val systemWidget = WorkspaceItem.Widget(
            id = ItemId(30L),
            pageId = PageId(1L),
            cellX = 0,
            cellY = 2,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(77),
            provider = ComponentKey("app.widget.provider", "WidgetReceiver", 0L),
            label = "Weather",
        )
        val initial = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = PageId(1L),
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 1), keyA),
                        systemWidget,
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val delegate = FakeWorkspaceRepository(initial)
        val repoWithWidgetRemoval = object : WorkspaceRepository by delegate {
            override suspend fun removeItemFromHome(itemId: ItemId, gridSpec: GridSpec?): List<AppWidgetId> {
                val cur = delegate.current.value
                val removedIds = mutableListOf<AppWidgetId>()
                val nextPages = cur.pages.map { p ->
                    val kept = p.items.filter { item ->
                        if (item.id == itemId) {
                            if (item is WorkspaceItem.Widget && item.appWidgetId.value > 0) {
                                removedIds.add(item.appWidgetId)
                            }
                            false
                        } else {
                            true
                        }
                    }
                    p.copy(items = kept)
                }
                delegate.current.value = cur.copy(pages = nextPages)
                return removedIds
            }
        }
        val deletedIds = mutableListOf<Int>()
        val spyWidgetHost = object : AppWidgetHostManager() {
            override fun deleteWidgetId(appWidgetId: Int) {
                deletedIds.add(appWidgetId)
            }
        }
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(autoReflowGrid = false) }
        val viewModel = createViewModel(
            workspaceRepo = repoWithWidgetRemoval,
            settingsRepo = settingsRepo,
            widgetHostManager = spyWidgetHost,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Create a prior undo snapshot that contains the live system widget
        viewModel.moveItemByAccessibility(ItemId(10L), dx = 1, dy = 0, defaultFolderTitle = "Folder")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canUndo)

        // Now remove the system widget: must delete its ID and purge undo entries referencing ID 77
        viewModel.removeItemFromHome(ItemId(30L))
        advanceUntilIdle()

        assertEquals(listOf(77), deletedIds)
        assertFalse(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)
    }

    @Test
    fun `resolveEditJiggleAngleState returns non-null pausedZeroState when edit mode is active and jiggle is paused`() {
        val activeAnim = mutableFloatStateOf(1.25f)
        val pausedZero = mutableFloatStateOf(0f)

        assertNull(
            resolveEditJiggleAngleState(
                isEditMode = false,
                jiggleActive = false,
                activeAnimState = activeAnim,
                pausedZeroState = pausedZero,
            ),
        )
        assertSame(
            activeAnim,
            resolveEditJiggleAngleState(
                isEditMode = true,
                jiggleActive = true,
                activeAnimState = activeAnim,
                pausedZeroState = pausedZero,
            ),
        )
        val pausedResult = resolveEditJiggleAngleState(
            isEditMode = true,
            jiggleActive = false,
            activeAnimState = activeAnim,
            pausedZeroState = pausedZero,
        )
        assertNotNull("Edit mode with paused jiggle must provide non-null 0f state so tiles do not spawn local transitions", pausedResult)
        assertSame(pausedZero, pausedResult)
        assertEquals(0f, pausedResult!!.value, 0.0001f)
    }

    @Test
    fun `beginDrag wires onDeferredOrphanedWidgetIds to delete widget ids and purge undo redo history`() = runTest(testDispatcher) {
        val systemWidget = WorkspaceItem.Widget(
            id = ItemId(30L),
            pageId = PageId(1L),
            cellX = 0,
            cellY = 2,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(77),
            provider = ComponentKey("app.widget.provider", "WidgetReceiver", 0L),
            label = "Weather",
        )
        val appItem = WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 1), keyA)
        val initial = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(PageId(1L), 0, listOf(appItem, systemWidget))),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val delegate = FakeWorkspaceRepository(initial)
        var capturedOrphanedCallback: ((List<AppWidgetId>) -> Unit)? = null
        val repoSpy = object : WorkspaceRepository by delegate {
            override fun acquireDragLease(
                draggedKey: ComponentKey?,
                onDraggedSourceRemoved: () -> Unit,
                onDeferredOrphanedWidgetIds: ((List<AppWidgetId>) -> Unit)?,
            ): AutoCloseable {
                capturedOrphanedCallback = onDeferredOrphanedWidgetIds
                return AutoCloseable {
                    capturedOrphanedCallback?.invoke(listOf(AppWidgetId(77)))
                }
            }
        }
        val deletedIds = mutableListOf<Int>()
        val spyWidgetHost = object : AppWidgetHostManager() {
            override fun deleteWidgetId(appWidgetId: Int) {
                deletedIds.add(appWidgetId)
            }
        }
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(autoReflowGrid = false) }
        val viewModel = createViewModel(
            workspaceRepo = repoSpy,
            settingsRepo = settingsRepo,
            widgetHostManager = spyWidgetHost,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.moveItemByAccessibility(ItemId(10L), dx = 1, dy = 0, defaultFolderTitle = "Folder")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canUndo)

        viewModel.enterEditMode()
        viewModel.beginDrag(appItem, 0)
        viewModel.cancelDrag()
        advanceUntilIdle()

        assertNotNull("beginDrag must pass onDeferredOrphanedWidgetIds to acquireDragLease", capturedOrphanedCallback)
        assertEquals(listOf(77), deletedIds)
        assertFalse(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)
    }

    @Test
    fun `completeDrop executes applyDropAndPack before releasing the drag lease`() = runTest(testDispatcher) {
        val events = mutableListOf<String>()
        val delegate = FakeWorkspaceRepository(sampleSnapshot)
        val repoSpy = object : WorkspaceRepository by delegate {
            override fun acquireDragLease(
                draggedKey: ComponentKey?,
                onDraggedSourceRemoved: () -> Unit,
                onDeferredOrphanedWidgetIds: ((List<AppWidgetId>) -> Unit)?,
            ): AutoCloseable = AutoCloseable {
                events.add("lease_released")
            }

            override suspend fun applyDropAndPack(
                snapshot: WorkspaceSnapshot,
                resolution: DropResolution,
                autoReflow: Boolean,
                reservePage0TopRow: Boolean,
                smartHeaderPageId: PageId?,
            ) {
                delegate.applyDropAndPack(snapshot, resolution, autoReflow, reservePage0TopRow, smartHeaderPageId)
                events.add("apply_drop_and_pack")
            }
        }
        val viewModel = createViewModel(workspaceRepo = repoSpy)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val item = sampleSnapshot.pages[0].items[0]
        viewModel.enterEditMode()
        viewModel.beginDrag(item, 0)
        viewModel.completeDrop(
            draggedItemId = item.id,
            target = DropTarget.DesktopCell(PageId(1L), 1, 1),
            defaultFolderTitle = "Folder",
            onRejected = {},
        )
        advanceUntilIdle()

        assertEquals(listOf("apply_drop_and_pack", "lease_released"), events)
    }

    @Test
    fun `toggleLockApp refuses to lock when biometric authentication is unavailable and keeps biometricAppLockEnabled false`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val unavailableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = false
        }
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            biometricAuthGateway = unavailableBiometric,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.biometricAppLockEnabled)

        val locked = viewModel.toggleLockApp(keyA, currentlyLocked = false)
        advanceUntilIdle()

        assertFalse(locked)
        assertFalse(settingsRepo.currentSettings.biometricAppLockEnabled)
        assertFalse(viewModel.uiState.value.catalogByKey[keyA]?.isLocked == true)
    }

    @Test
    fun `resolveActualDockRankForVisualSlot maps visual dock slot over hidden items to actual rank`() {
        val keyC = ComponentKey("app.test.c", "MainActivity", 0L)
        val keyD = ComponentKey("app.test.d", "MainActivity", 0L)
        val itemA = WorkspaceItem.App(ItemId(20L), LeafPlacement.Dock(0), keyA)
        val hiddenB = WorkspaceItem.App(ItemId(21L), LeafPlacement.Dock(1), keyB)
        val itemC = WorkspaceItem.App(ItemId(22L), LeafPlacement.Dock(2), keyC)
        val itemD = WorkspaceItem.App(ItemId(23L), LeafPlacement.Dock(3), keyD)
        val allDock = listOf(itemA, hiddenB, itemC, itemD)
        val visibleDock = listOf(itemA, itemC, itemD)

        // Visual slot 1 displays C (actual rank 2), NOT hidden B (actual rank 1).
        assertEquals(2, resolveActualDockRankForVisualSlot(visibleDock, allDock, visualSlotIndex = 1))
        assertEquals(3, resolveActualDockRankForVisualSlot(visibleDock, allDock, visualSlotIndex = 2))

        // Visual slot 3 is visually empty: must not evict visible D (actual rank 3).
        val emptySlotRank = resolveActualDockRankForVisualSlot(visibleDock, allDock, visualSlotIndex = 3)
        assertTrue(
            "Dropping on visually empty slot 3 must target hidden slot (1) or append rank (4), not visible D (3); got $emptySlotRank",
            emptySlotRank == 1 || emptySlotRank == 4,
        )
    }

    @Test
    fun `togglePageVisibility refuses to hide the active defaultHomePageId`() = runTest(testDispatcher) {
        val multiPageSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(PageId(1L), 0, emptyList()),
                WorkspacePage(PageId(2L), 1, emptyList()),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(defaultHomePageId = 2L) }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(multiPageSnapshot),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.togglePageVisibility(PageId(2L))
        advanceUntilIdle()
        assertFalse(2L in settingsRepo.currentSettings.hiddenPageIds)

        viewModel.togglePageVisibility(PageId(1L))
        advanceUntilIdle()
        assertTrue(1L in settingsRepo.currentSettings.hiddenPageIds)
    }

    @Test
    fun `undo and redo after deletePage restore hiddenPageIds and defaultHomePageId`() = runTest(testDispatcher) {
        val multiPageSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(PageId(1L), 0, emptyList()),
                WorkspacePage(PageId(2L), 1, emptyList()),
                WorkspacePage(PageId(3L), 2, emptyList()),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings {
            it.copy(
                defaultHomePageId = 2L,
                hiddenPageIds = setOf(3L),
            )
        }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(multiPageSnapshot),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.deletePage(PageId(2L))
        advanceUntilIdle()
        assertNull(settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(3L), settingsRepo.currentSettings.hiddenPageIds)

        viewModel.undo()
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.workspace.pages.size)
        assertEquals(2L, settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(3L), settingsRepo.currentSettings.hiddenPageIds)

        viewModel.redo()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.workspace.pages.size)
        assertNull(settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(3L), settingsRepo.currentSettings.hiddenPageIds)
    }

    @Test
    fun `moveItemToNextPageByAccessibility invokes onLimitReached instead of overlapping when next page is full`() = runTest(testDispatcher) {
        val fullPage2Items = buildList {
            var id = 200L
            for (y in 0 until 6) {
                for (x in 0 until 4) {
                    add(WorkspaceItem.App(ItemId(id++), LeafPlacement.Desktop(PageId(2L), x, y), keyB))
                }
            }
        }
        val movingItem = WorkspaceItem.App(ItemId(10L), LeafPlacement.Desktop(PageId(1L), 0, 1), keyA)
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(PageId(1L), 0, listOf(movingItem)),
                WorkspacePage(PageId(2L), 1, fullPage2Items),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val workspaceRepo = FakeWorkspaceRepository(snapshot)
        val viewModel = createViewModel(workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var limitHit = false
        viewModel.moveItemToNextPageByAccessibility(
            itemId = movingItem.id,
            defaultFolderTitle = "Folder",
            onLimitReached = { limitHit = true },
        )
        advanceUntilIdle()

        assertTrue(limitHit)
        assertEquals(0, workspaceRepo.dropAndPackCallCount)
        assertFalse(viewModel.uiState.value.canUndo)
        assertEquals(1, viewModel.uiState.value.workspace.pages[0].items.size)
        assertEquals(24, viewModel.uiState.value.workspace.pages[1].items.size)
    }

    @Test
    fun `undo and redo after deletePage preserve unrelated hidden and default page toggles`() = runTest(testDispatcher) {
        val multiPageSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(PageId(1L), 0, emptyList()),
                WorkspacePage(PageId(2L), 1, emptyList()),
                WorkspacePage(PageId(3L), 2, emptyList()),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings {
            it.copy(
                defaultHomePageId = 2L,
                hiddenPageIds = setOf(3L),
            )
        }
        val viewModel = createViewModel(
            workspaceRepo = FakeWorkspaceRepository(multiPageSnapshot),
            settingsRepo = settingsRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.deletePage(PageId(2L))
        advanceUntilIdle()
        assertNull(settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(3L), settingsRepo.currentSettings.hiddenPageIds)

        // Toggle Page 3 visible and hide Page 1 between delete and undo.
        settingsRepo.updateSettings { it.copy(hiddenPageIds = setOf(1L)) }
        advanceUntilIdle()

        viewModel.undo()
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.workspace.pages.size)
        assertEquals(2L, settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(1L), settingsRepo.currentSettings.hiddenPageIds)

        // Assigning Page 1 as default before deleting undo should also keep Page 1 on undo.
        viewModel.redo()
        advanceUntilIdle()
        assertNull(settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(1L), settingsRepo.currentSettings.hiddenPageIds)

        settingsRepo.updateSettings { it.copy(defaultHomePageId = 1L) }
        advanceUntilIdle()

        viewModel.undo()
        advanceUntilIdle()
        assertEquals(1L, settingsRepo.currentSettings.defaultHomePageId)
        assertEquals(setOf(1L), settingsRepo.currentSettings.hiddenPageIds)
    }
}

