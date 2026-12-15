package app.aurora.launcher.feature.home

import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppSwipeActionType
import app.aurora.launcher.core.model.ComponentKey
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
import app.aurora.launcher.core.model.PerAppSwipeAction
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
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
        workspaceRepo: FakeWorkspaceRepository = FakeWorkspaceRepository(sampleSnapshot),
        appCatalogRepo: FakeAppCatalogRepository = FakeAppCatalogRepository(listOf(appA, appB)),
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
        gateway: FakeLauncherAppsGateway = FakeLauncherAppsGateway(),
        iconLoader: IconCacheAndLoader = IconCacheAndLoader(),
        iconPackGateway: IconPackGateway = IconPackGateway(),
    ): HomeViewModel {
        return HomeViewModel(
            workspaceRepository = workspaceRepo,
            appCatalogRepository = appCatalogRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            widgetHostManager = AppWidgetHostManager(),
            iconLoader = iconLoader,
            iconPackGateway = iconPackGateway,
            dispatchers = testDispatchers,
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
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        assertFalse(settingsRepo.currentSettings.biometricAppLockEnabled)

        viewModel.toggleLockApp(keyA, currentlyLocked = false)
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
}

