package app.aurora.launcher

import android.content.ComponentCallbacks2
import android.graphics.PixelFormat
import android.view.WindowManager
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.data.usecase.LaunchAppUseCase
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.CatalogInvalidationEvent
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.CountdownWidgetConfig
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PhotoWidgetConfig
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.ShellOverlay
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ControlPanelGateway
import app.aurora.launcher.core.platform.DefaultAppResolver
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.InstalledCatalogSnapshot
import app.aurora.launcher.core.platform.LauncherAppsGateway
import app.aurora.launcher.core.platform.NotificationBadgeGateway
import app.aurora.launcher.core.platform.NotificationBadgeStore
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.platform.SystemWallpaperPreviewInfo
import app.aurora.launcher.core.platform.WallpaperGateway
import app.aurora.launcher.core.testing.FakeAppCatalogRepository
import app.aurora.launcher.core.testing.FakeLauncherAppsGateway
import app.aurora.launcher.core.testing.FakeSettingsRepository
import app.aurora.launcher.core.testing.FakeWorkspaceRepository
import dagger.Lazy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class LauncherShellViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testDispatchers = AuroraDispatchers(
        main = testDispatcher,
        io = testDispatcher,
        default = testDispatcher,
    )

    private val settingsRepository = FakeSettingsRepository()
    private val appCatalogRepository = FakeAppCatalogRepository()
    private val workspaceRepository = FakeWorkspaceRepository()
    private val launcherAppsGateway = FakeLauncherAppsGateway()
    private val wallpaperGateway = WallpaperGateway(null, testDispatchers)
    private val roleGateway = RoleGateway(null)
    private val defaultAppResolver = DefaultAppResolver(null)
    private val launchAppUseCase = LaunchAppUseCase(appCatalogRepository, settingsRepository, launcherAppsGateway)
    private val badgeStore = NotificationBadgeStore()

    private var rebindRequested = false
    private val badgeGateway = object : NotificationBadgeGateway(null) {
        override fun isNotificationAccessGranted(): Boolean = true
        override fun requestRebindService(): Boolean {
            rebindRequested = true
            return true
        }
    }

    private var widgetTrimmedLevel: Int? = null
    private val widgetHostManager = object : AppWidgetHostManager(null, testDispatchers) {
        override fun onTrimMemory(level: Int) {
            widgetTrimmedLevel = level
        }
    }
    private val iconPackGateway = IconPackGateway(null, testDispatchers)

    private var nextExpandNotificationShadeResult = true
    private var expandNotificationShadeCalls = 0
    private val controlPanelGateway = object : ControlPanelGateway(null) {
        override fun expandNotificationShade(): Boolean {
            expandNotificationShadeCalls++
            return nextExpandNotificationShadeResult
        }
    }

    private var trimmedLevel: Int? = null
    private val deletedCustomIconPaths = mutableListOf<String>()
    private val evictedIconKeys = mutableListOf<ComponentKey>()
    private val iconLoader = object : IconCacheAndLoader(null, iconPackGateway, testDispatchers) {
        override fun trimMemory(level: Int) {
            trimmedLevel = level
        }

        override fun deleteCustomIconOverrideFile(path: String?) {
            if (!path.isNullOrBlank()) {
                deletedCustomIconPaths.add(path)
            }
        }

        override fun evict(
            key: ComponentKey,
            iconPackPackage: String?,
            overrideSpec: IconOverrideSpec?,
        ) {
            evictedIconKeys.add(key)
        }
    }

    private lateinit var viewModel: LauncherShellViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        deletedCustomIconPaths.clear()
        evictedIconKeys.clear()
        trimmedLevel = null
        widgetTrimmedLevel = null
        expandNotificationShadeCalls = 0
        nextExpandNotificationShadeResult = true
        viewModel = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `onActivityResumed requests rebind when notification access is granted and badges are enabled`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        settingsRepository.updateSettings { it.copy(notificationBadgesEnabled = true) }
        advanceUntilIdle()
        rebindRequested = false

        viewModel.onActivityResumed(force = true)
        advanceUntilIdle()
        assertTrue(rebindRequested)
    }

    @Test
    fun `onTrimMemory forwards memory level to icon cache loader`() = runTest {
        viewModel.onTrimMemory(80)
        assertEquals(80, trimmedLevel)
        assertNull(widgetTrimmedLevel)

        viewModel.widgetHostManager
        viewModel.onTrimMemory(80)
        assertEquals(80, widgetTrimmedLevel)
    }

    @Test
    fun `overlay navigation transitions correctly between sheets and closes`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        assertEquals(ShellOverlay.None, viewModel.uiState.value.overlay)

        viewModel.openSpotlight()
        advanceUntilIdle()
        assertEquals(ShellOverlay.Spotlight(), viewModel.uiState.value.overlay)

        viewModel.openSpotlight("app")
        advanceUntilIdle()
        assertEquals(ShellOverlay.Spotlight("app"), viewModel.uiState.value.overlay)

        viewModel.openControlPanel()
        advanceUntilIdle()
        assertEquals(ShellOverlay.ControlPanel, viewModel.uiState.value.overlay)

        viewModel.openFolder(ItemId(42L))
        advanceUntilIdle()
        assertEquals(ShellOverlay.Folder(ItemId(42L)), viewModel.uiState.value.overlay)

        viewModel.closeOverlay()
        advanceUntilIdle()
        assertEquals(ShellOverlay.None, viewModel.uiState.value.overlay)
    }

    @Test
    fun `onHomeIntentReceived closes active overlay or increments signal counter`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        viewModel.openSpotlight()
        advanceUntilIdle()
        assertEquals(ShellOverlay.Spotlight(), viewModel.uiState.value.overlay)

        viewModel.onHomeIntentReceived()
        advanceUntilIdle()
        assertEquals(ShellOverlay.None, viewModel.uiState.value.overlay)

        val currentSignal = viewModel.uiState.value.homeButtonSignal
        viewModel.onHomeIntentReceived()
        advanceUntilIdle()
        assertEquals(currentSignal + 1, viewModel.uiState.value.homeButtonSignal)
    }

    @Test
    fun `removeChildFromFolder delegates to extractChildFromFolder in workspace repository`() = runTest {
        val extractedCalls = mutableListOf<ItemId>()
        val delegateWorkspace = FakeWorkspaceRepository()
        val spyWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun extractChildFromFolder(
                childItemId: ItemId,
                reservePage0TopRow: Boolean,
                gridSpec: GridSpec?,
            ): Boolean {
                extractedCalls.add(childItemId)
                return delegateWorkspace.extractChildFromFolder(childItemId, reservePage0TopRow, gridSpec)
            }
        }
        val localSettings = FakeSettingsRepository()
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.removeChildFromFolder(ItemId(101L))
        advanceUntilIdle()
        assertEquals(listOf(ItemId(101L)), extractedCalls)

        localSettings.updateSettings { it.copy(desktopLocked = true) }
        advanceUntilIdle()
        vm.removeChildFromFolder(ItemId(202L))
        advanceUntilIdle()
        assertEquals(listOf(ItemId(101L)), extractedCalls)
    }

    @Test
    fun `openWidgetPicker is blocked when desktop is locked`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        settingsRepository.updateSettings { it.copy(desktopLocked = true) }
        advanceUntilIdle()

        viewModel.openWidgetPicker(null)
        advanceUntilIdle()
        assertEquals(ShellOverlay.None, viewModel.uiState.value.overlay)
    }

    @Test
    fun `onOnboardingCompleted syncs catalog profile environment and seeds workspace`() = runTest {
        val sampleApp = AppEntry(
            key = ComponentKey("app.aurora.demo", "Main", 0L),
            label = "Demo",
            sortKey = "demo",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val seededGateway = object : LauncherAppsGateway() {
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                return InstalledCatalogSnapshot(
                    apps = listOf(sampleApp),
                    isPrivateSpaceLocked = false,
                    hasWorkProfile = true,
                    workProfileUserSerial = 10L,
                    isWorkProfilePaused = true,
                )
            }
        }
        val localCatalog = FakeAppCatalogRepository()
        val localWorkspace = FakeWorkspaceRepository()
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = localCatalog,
            workspaceRepository = localWorkspace,
            launcherAppsGateway = seededGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, settingsRepository, seededGateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.onOnboardingCompleted(isTabletViewport = false)
        advanceUntilIdle()

        val env = localCatalog.profileEnvironment.first()
        assertTrue(env.hasWorkProfile)
        assertEquals(10L, env.workProfileUserSerial)
        assertTrue(env.isWorkProfilePaused)
        assertTrue(localWorkspace.current.value.dockItems.isNotEmpty() || localWorkspace.current.value.pages.any { it.items.isNotEmpty() })
    }

    @Test
    fun `resizeWidget emits no-space notice when resize fails and blocks when desktop locked`() = runTest {
        var resizeCalls = 0
        val rejectingWorkspace = object : WorkspaceRepository by FakeWorkspaceRepository() {
            override suspend fun resizeWidget(itemId: ItemId, newSpanX: Int, newSpanY: Int, gridSpec: GridSpec): Boolean {
                resizeCalls++
                return false
            }
        }
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = rejectingWorkspace,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.resizeWidget(ItemId(7L), 4, 4, noSpaceNotice = "No space")
        advanceUntilIdle()
        assertEquals(1, resizeCalls)
        assertEquals("No space", vm.uiState.value.snackbarMessage)

        vm.clearMessage()
        settingsRepository.updateSettings { it.copy(desktopLocked = true) }
        advanceUntilIdle()
        vm.resizeWidget(ItemId(7L), 2, 2, noSpaceNotice = "No space")
        advanceUntilIdle()
        assertEquals(1, resizeCalls)
        assertNull(vm.uiState.value.snackbarMessage)
    }

    @Test
    fun `launchTarget keeps overlay open on QuietModeUnpausing`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        launcherAppsGateway.nextLaunchResult = SystemResult.Failure(LauncherAppsGateway.QUIET_MODE_UNPAUSING_REASON)
        viewModel.openSpotlight("work")
        advanceUntilIdle()

        viewModel.launchAppWithGate(
            key = ComponentKey("app.work.mail", "Main", 10L),
            biometricTitle = "Unlock",
            biometricSubtitle = "Verify",
            suspendedNotice = "Suspended",
            failedNotice = "Failed",
        )
        advanceUntilIdle()

        assertEquals(ShellOverlay.Spotlight("work"), viewModel.uiState.value.overlay)
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `handleCustomWallpaperMissing resets to BOREALIS_TWILIGHT and posts notice`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        settingsRepository.updateSettings {
            it.copy(
                wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                customWallpaperPath = "/nonexistent/wallpaper.jpg",
                customWallpaperIsLight = true,
            )
        }
        advanceUntilIdle()

        viewModel.handleCustomWallpaperMissing("Custom wallpaper missing")
        advanceUntilIdle()

        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, settingsRepository.currentSettings.wallpaperStyle)
        assertNull(settingsRepository.currentSettings.customWallpaperPath)
        assertEquals("Custom wallpaper missing", viewModel.uiState.value.snackbarMessage)

        // Subsequent callbacks after fallback must not re-emit duplicate snackbar notices.
        viewModel.clearMessage()
        advanceUntilIdle()
        viewModel.handleCustomWallpaperMissing("Custom wallpaper missing")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `onActivityResumed requests badge rebind on cold start before uiState becomes ready`() = runTest {
        settingsRepository.updateSettings { it.copy(notificationBadgesEnabled = true) }
        rebindRequested = false

        // Do not collect uiState yet so uiState.value.isReady stays false.
        assertFalse(viewModel.uiState.value.isReady)
        viewModel.onActivityResumed(force = true)
        advanceUntilIdle()

        assertTrue(rebindRequested)
    }

    @Test
    fun `openAppLibraryModal sets AppLibrary overlay and home intent closes it`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openAppLibraryModal()
        advanceUntilIdle()
        assertEquals(ShellOverlay.AppLibrary, viewModel.uiState.value.overlay)

        viewModel.onHomeIntentReceived()
        advanceUntilIdle()
        assertEquals(ShellOverlay.None, viewModel.uiState.value.overlay)
    }

    @Test
    fun `reorderWidgetStack and unstackWidget update stack state and emit feedback notices`() = runTest {
        val pageId = PageId(1L)
        val w1 = WorkspaceItem.Widget(
            id = ItemId(11L),
            pageId = pageId,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(101),
            provider = ComponentKey("app.clock", "ClockWidget", 0L),
            label = "Clock",
        )
        val w2 = WorkspaceItem.Widget(
            id = ItemId(12L),
            pageId = pageId,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(102),
            provider = ComponentKey("app.weather", "WeatherWidget", 0L),
            label = "Weather",
        )
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(10L),
            pageId = pageId,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(w1, w2),
        )
        workspaceRepository.current.value = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(stack))),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.reorderWidgetStack(stackId = stack.id, fromIndex = 0, toIndex = 1)
        advanceUntilIdle()
        val reordered = workspaceRepository.current.value.pages.first().items
            .filterIsInstance<WorkspaceItem.WidgetStack>()
            .first()
        assertEquals(listOf(w2.id, w1.id), reordered.widgets.map { it.id })

        viewModel.unstackWidget(
            stackId = stack.id,
            childWidgetId = w1.id,
            unstackedNotice = "Widget moved out of stack.",
            noSpaceNotice = "No space.",
        )
        advanceUntilIdle()
        assertEquals("Widget moved out of stack.", viewModel.uiState.value.snackbarMessage)
        assertTrue(workspaceRepository.current.value.pages.first().items.any { it.id == w1.id })
    }

    @Test
    fun `setIconOverride and clearIconOverride persist overrides delete old files and evict cache`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val key = ComponentKey("app.aurora.notes", "MainActivity", 0L)
        val photoSpec = IconOverrideSpec(component = key, customImagePath = "/files/custom_icons/notes_1.png")
        viewModel.setIconOverride(photoSpec)
        advanceUntilIdle()
        assertEquals(photoSpec, viewModel.uiState.value.iconOverrides[key])
        assertTrue(evictedIconKeys.contains(key))

        val packSpec = IconOverrideSpec(component = key, iconPackPackage = "com.pack.nordic", drawableName = "ic_notes")
        viewModel.setIconOverride(packSpec)
        advanceUntilIdle()
        assertEquals(packSpec, viewModel.uiState.value.iconOverrides[key])
        assertTrue(deletedCustomIconPaths.contains("/files/custom_icons/notes_1.png"))

        viewModel.clearIconOverride(key)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.iconOverrides[key])
    }

    @Test
    fun `shareApp and folder app quick action helpers delegate cleanly`() = runTest {
        val key = ComponentKey("app.aurora.mail", "MainActivity", 0L)
        launcherAppsGateway.stubShortcutsByPackage = mapOf(
            key.packageName to listOf(
                AppShortcutItem(
                    id = "compose",
                    packageName = key.packageName,
                    userSerial = 0L,
                    shortLabel = "Compose",
                    longLabel = "Compose Email",
                    isDynamic = true,
                ),
            ),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        appCatalogRepository.syncInstalledApps(
            listOf(
                AppEntry(
                    key = key,
                    label = "Aurora Mail",
                    sortKey = "aurora mail",
                    libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
                ),
            ),
        )
        advanceUntilIdle()

        viewModel.shareApp(key, "Aurora Mail", "Check out Aurora Mail: https://play.google.com/store/apps/details?id=app.aurora.mail")
        assertEquals(listOf(key to "Aurora Mail"), launcherAppsGateway.sharedApps)

        viewModel.openAppInfo(key)
        assertEquals(listOf(key), launcherAppsGateway.openedAppInfos)

        viewModel.uninstallApp(key)
        assertEquals(listOf(key), launcherAppsGateway.requestedUninstalls)

        val shortcuts = viewModel.queryShortcutsForApp(key)
        assertEquals(1, shortcuts.size)
        assertEquals("compose", shortcuts.first().id)

        viewModel.setAppHidden(key, true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.catalogByKey[key]?.isHidden == true)

        viewModel.setAppLocked(key, true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.catalogByKey[key]?.isLocked == true)
        assertTrue(settingsRepository.currentSettings.biometricAppLockEnabled)
    }

    @Test
    fun `expandNotificationShade invokes gateway and posts notice only when unavailable`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        nextExpandNotificationShadeResult = true
        viewModel.expandNotificationShade("Notifications unavailable")
        advanceUntilIdle()
        assertEquals(1, expandNotificationShadeCalls)
        assertNull(viewModel.uiState.value.snackbarMessage)

        nextExpandNotificationShadeResult = false
        viewModel.expandNotificationShade("Notifications unavailable")
        advanceUntilIdle()
        assertEquals(2, expandNotificationShadeCalls)
        assertEquals("Notifications unavailable", viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `setCustomAppLabel persists trimmed custom labels and clears on blank or null`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val key = ComponentKey("app.aurora.notes", "MainActivity", 0L)
        viewModel.setCustomAppLabel(key, "  My Notes  ")
        advanceUntilIdle()
        assertEquals("My Notes", settingsRepository.currentSettings.customAppLabels[key.asCompactKey()])
        assertEquals("My Notes", viewModel.uiState.value.settings.effectiveAppLabel(key, "Notes"))

        viewModel.setCustomAppLabel(key, "   ")
        advanceUntilIdle()
        assertFalse(settingsRepository.currentSettings.customAppLabels.containsKey(key.asCompactKey()))
        assertEquals("Notes", viewModel.uiState.value.settings.effectiveAppLabel(key, "Notes"))

        viewModel.setCustomAppLabel(key, "Scratchpad")
        advanceUntilIdle()
        assertEquals("Scratchpad", settingsRepository.currentSettings.customAppLabels[key.asCompactKey()])

        viewModel.setCustomAppLabel(key, null)
        advanceUntilIdle()
        assertFalse(settingsRepository.currentSettings.customAppLabels.containsKey(key.asCompactKey()))
    }

    @Test
    fun `autoAddNewAppsToHome places newly installed apps unless disabled or desktop locked`() = runTest {
        val existingApp = AppEntry(
            key = ComponentKey("app.aurora.existing", "MainActivity", 0L),
            label = "Existing",
            sortKey = "existing",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val firstNewApp = AppEntry(
            key = ComponentKey("app.aurora.newone", "MainActivity", 0L),
            label = "New One",
            sortKey = "new one",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val secondNewApp = AppEntry(
            key = ComponentKey("app.aurora.newtwo", "MainActivity", 0L),
            label = "New Two",
            sortKey = "new two",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val thirdNewApp = AppEntry(
            key = ComponentKey("app.aurora.newthree", "MainActivity", 0L),
            label = "New Three",
            sortKey = "new three",
            libraryGroup = LibraryGroup.UTILITIES,
        )

        val invalidations = MutableSharedFlow<CatalogInvalidationEvent>()
        var installedApps = listOf(existingApp)
        val dynamicGateway = object : LauncherAppsGateway() {
            override val catalogInvalidationEvents: Flow<CatalogInvalidationEvent> = invalidations
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                return InstalledCatalogSnapshot(apps = installedApps, isPrivateSpaceLocked = false)
            }
        }

        val addedToHome = mutableListOf<Pair<ComponentKey, Boolean>>()
        val delegateWorkspace = FakeWorkspaceRepository()
        val spyWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun addAppToHome(
                component: ComponentKey,
                gridSpec: GridSpec,
                reservePage0TopRow: Boolean,
                allowDuplicate: Boolean,
                isPrivateSpace: Boolean,
            ): Boolean {
                addedToHome.add(component to reservePage0TopRow)
                return true
            }
        }

        val localCatalog = FakeAppCatalogRepository()
        val localSettings = FakeSettingsRepository()
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = dynamicGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, dynamicGateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        // Cold initial sync must not auto-add as newly installed delta.
        assertTrue(addedToHome.isEmpty())

        // New app arrives with autoAddNewAppsToHome = true & desktopLocked = false -> auto-placed.
        installedApps = listOf(existingApp, firstNewApp)
        invalidations.emit(CatalogInvalidationEvent(changedPackages = setOf(firstNewApp.key.packageName)))
        advanceUntilIdle()
        assertEquals(listOf(firstNewApp.key to true), addedToHome)

        // With autoAddNewAppsToHome = false -> skipped.
        localSettings.updateSettings { it.copy(autoAddNewAppsToHome = false) }
        advanceUntilIdle()
        installedApps = listOf(existingApp, firstNewApp, secondNewApp)
        invalidations.emit(CatalogInvalidationEvent(changedPackages = setOf(secondNewApp.key.packageName)))
        advanceUntilIdle()
        assertEquals(1, addedToHome.size)

        // With autoAddNewAppsToHome = true & desktopLocked = true -> skipped.
        localSettings.updateSettings { it.copy(autoAddNewAppsToHome = true, desktopLocked = true) }
        advanceUntilIdle()
        installedApps = listOf(existingApp, firstNewApp, secondNewApp, thirdNewApp)
        invalidations.emit(CatalogInvalidationEvent(changedPackages = setOf(thirdNewApp.key.packageName)))
        advanceUntilIdle()
        assertEquals(1, addedToHome.size)
    }

    @Test
    fun `updateTabletViewport reflows out-of-bounds 6x5 items and 5th dock slot when switching to 4x6 phone`() = runTest {
        val pageId = PageId(1L)
        val inBoundsKey = ComponentKey("app.aurora.calc", "MainActivity", 0L)
        val outOfBoundsKey = ComponentKey("app.aurora.voice", "MainActivity", 0L)
        val dockKeys = (0 until 5).map { idx ->
            ComponentKey("app.aurora.dock$idx", "MainActivity", 0L)
        }
        val tabletSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = pageId,
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(pageId, 0, 1), inBoundsKey),
                        WorkspaceItem.App(ItemId(2L), LeafPlacement.Desktop(pageId, 4, 1), outOfBoundsKey),
                    ),
                ),
            ),
            dockItems = dockKeys.mapIndexed { idx, key ->
                WorkspaceItem.App(ItemId(10L + idx), LeafPlacement.Dock(idx), key)
            },
            gridSpec = GridSpec(columns = 6, rows = 5, dockSlots = 5),
        )

        val localWorkspace = FakeWorkspaceRepository(tabletSnapshot)
        val reflowCalls = mutableListOf<Pair<GridSpec, GridSpec>>()
        val spyWorkspace = object : WorkspaceRepository by localWorkspace {
            override suspend fun reflowToGrid(
                currentSpec: GridSpec,
                targetSpec: GridSpec,
                reservePage0TopRow: Boolean,
            ) {
                reflowCalls.add(currentSpec to targetSpec)
                if (currentSpec == targetSpec) return
                localWorkspace.reflowToGrid(currentSpec, targetSpec, reservePage0TopRow)
            }
        }
        val localSettings = FakeSettingsRepository()
        val localCatalog = FakeAppCatalogRepository()
        val allEntries = (listOf(inBoundsKey, outOfBoundsKey) + dockKeys).mapIndexed { i, key ->
            AppEntry(key = key, label = "App $i", sortKey = "app $i", libraryGroup = LibraryGroup.UTILITIES)
        }
        val gateway = object : LauncherAppsGateway() {
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                return InstalledCatalogSnapshot(apps = allEntries, isPrivateSpaceLocked = false)
            }
        }

        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = gateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, gateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        // Start in 6x5 tablet viewport before collecting so initial layout stays tablet-sized.
        vm.updateTabletViewport(true)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()
        assertEquals(GridSpec(6, 5, 5), vm.uiState.value.workspace?.gridSpec)
        assertTrue(reflowCalls.isEmpty())

        // Transition from 6x5 tablet -> 4x6 phone viewport.
        vm.updateTabletViewport(false)
        advanceUntilIdle()

        val phoneWorkspace = vm.uiState.value.workspace
        assertEquals(GridSpec(4, 6, 4), phoneWorkspace?.gridSpec)
        assertTrue("reflowToGrid must execute with currentSpec != targetSpec", reflowCalls.any { (cur, target) ->
            cur != target && target == GridSpec(4, 6, 4)
        })
        assertTrue("Dock must be trimmed to <= 4 slots", (phoneWorkspace?.dockItems?.size ?: 0) <= 4)
        val allDesktopItems = phoneWorkspace?.pages?.flatMap { it.items }.orEmpty()
        assertTrue(
            "Out-of-bounds col-4 app must be reflowed into 0..3 columns",
            allDesktopItems.any { (it as? WorkspaceItem.App)?.component == outOfBoundsKey },
        )
        assertTrue(
            "Every desktop item must fit within 4x6 bounds",
            allDesktopItems.all { item ->
                val coords = GridOccupancyEngine.itemDesktopBounds(item) ?: return@all true
                val (sx, sy) = GridOccupancyEngine.itemSpan(item)
                coords.first + sx <= 4 && coords.second + sy <= 6
            },
        )
    }

    @Test
    fun `folderUnreadCount sums distinct visible child packages and respects notificationBadgesEnabled`() {
        val pageId = PageId(1L)
        val folderId = ItemId(99L)
        val keyMailMain = ComponentKey("app.aurora.mail", "MainActivity", 0L)
        val keyMailCompose = ComponentKey("app.aurora.mail", "ComposeActivity", 0L)
        val keyChat = ComponentKey("app.aurora.chat", "MainActivity", 0L)
        val keyHidden = ComponentKey("app.aurora.secret", "MainActivity", 0L)
        val folder = WorkspaceItem.Folder(
            id = folderId,
            placement = ContainerPlacement.Desktop(pageId, 0, 1),
            title = "Comms",
            children = listOf(
                WorkspaceItem.App(ItemId(1L), LeafPlacement.InFolder(folderId, 0), keyMailMain),
                WorkspaceItem.App(ItemId(2L), LeafPlacement.InFolder(folderId, 1), keyMailCompose),
                WorkspaceItem.App(ItemId(3L), LeafPlacement.InFolder(folderId, 2), keyChat),
                WorkspaceItem.App(ItemId(4L), LeafPlacement.InFolder(folderId, 3), keyHidden),
            ),
        )
        val catalog = mapOf(
            keyMailMain to AppEntry(key = keyMailMain, label = "Mail", sortKey = "mail", libraryGroup = LibraryGroup.SOCIAL, isHidden = false),
            keyMailCompose to AppEntry(key = keyMailCompose, label = "Compose", sortKey = "compose", libraryGroup = LibraryGroup.SOCIAL, isHidden = false),
            keyChat to AppEntry(key = keyChat, label = "Chat", sortKey = "chat", libraryGroup = LibraryGroup.SOCIAL, isHidden = false),
            keyHidden to AppEntry(key = keyHidden, label = "Secret", sortKey = "secret", libraryGroup = LibraryGroup.SOCIAL, isHidden = true),
        )
        val badges = mapOf(
            "app.aurora.mail" to 3,
            "app.aurora.chat" to 5,
            "app.aurora.secret" to 12,
        )

        val disabledState = ShellUiState(
            settings = LauncherSettings(notificationBadgesEnabled = false),
            catalogByKey = catalog,
            badgeCounts = badges,
        )
        assertEquals(0, disabledState.folderUnreadCount(folder))

        val enabledState = disabledState.copy(
            settings = LauncherSettings(notificationBadgesEnabled = true),
        )
        assertEquals(8, enabledState.folderUnreadCount(folder))
    }

    @Test
    fun `uiState propagates v2_3 adaptive accent, home layout, liquid glass, and folder cover settings`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        settingsRepository.updateSettings {
            it.copy(
                wallpaperStyle = WallpaperStyle.SOLAR_FLARE,
                wallpaperAdaptiveAccent = true,
                homeLayoutStyle = HomeLayoutStyle.THUMB_REACH,
                iconVisualStyle = IconVisualStyle.LIQUID_GLASS,
                folderCoverStyle = FolderCoverStyle.COVER_FIRST_APP,
                showBottomSearchPill = true,
            )
        }
        advanceUntilIdle()

        val settings = viewModel.uiState.value.settings
        assertEquals(WallpaperStyle.SOLAR_FLARE, settings.wallpaperStyle)
        assertTrue(settings.wallpaperAdaptiveAccent)
        assertEquals(HomeLayoutStyle.THUMB_REACH, settings.homeLayoutStyle)
        assertEquals(IconVisualStyle.LIQUID_GLASS, settings.effectiveIconVisualStyle())
        assertEquals(FolderCoverStyle.COVER_FIRST_APP, settings.folderCoverStyle)
        assertTrue(settings.showBottomSearchPill)
    }

    @Test
    fun `updateTabletViewport reflows left-skewed 4x6 phone layout symmetrically across 6 columns when unlocked`() = runTest {
        val pageId = PageId(1L)
        val keys = (0 until 8).map { idx ->
            ComponentKey("app.aurora.phone$idx", "MainActivity", 0L)
        }
        val phoneItems = keys.mapIndexed { idx, key ->
            WorkspaceItem.App(
                id = ItemId(100L + idx),
                placement = LeafPlacement.Desktop(pageId, cellX = idx % 4, cellY = 1 + idx / 4),
                component = key,
            )
        }
        val phoneSnapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(id = pageId, position = 0, items = phoneItems)),
            dockItems = emptyList(),
            gridSpec = GridSpec(columns = 4, rows = 6, dockSlots = 4),
        )
        val localWorkspace = FakeWorkspaceRepository(phoneSnapshot)
        val reflowCalls = mutableListOf<Pair<GridSpec, GridSpec>>()
        val spyWorkspace = object : WorkspaceRepository by localWorkspace {
            override suspend fun reflowToGrid(
                currentSpec: GridSpec,
                targetSpec: GridSpec,
                reservePage0TopRow: Boolean,
            ) {
                reflowCalls.add(currentSpec to targetSpec)
                if (currentSpec == targetSpec) return
                localWorkspace.reflowToGrid(currentSpec, targetSpec, reservePage0TopRow)
            }
        }
        val localSettings = FakeSettingsRepository()
        val localCatalog = FakeAppCatalogRepository()
        val entries = keys.mapIndexed { i, key ->
            AppEntry(key = key, label = "Phone $i", sortKey = "phone $i", libraryGroup = LibraryGroup.UTILITIES)
        }
        val gateway = object : LauncherAppsGateway() {
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                return InstalledCatalogSnapshot(apps = entries, isPrivateSpaceLocked = false)
            }
        }
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = gateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, gateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()
        assertEquals(GridSpec(4, 6, 4), vm.uiState.value.workspace?.gridSpec)
        assertTrue(reflowCalls.isEmpty())

        // Transition from 4x6 phone -> 6x5 tablet viewport.
        vm.updateTabletViewport(true)
        advanceUntilIdle()

        val tabletWorkspace = vm.uiState.value.workspace
        assertEquals(GridSpec(6, 5, 5), tabletWorkspace?.gridSpec)
        assertTrue(
            "Expected symmetrical widening reflow from 4x6 to 6x5",
            reflowCalls.any { (cur, target) ->
                cur == GridSpec(4, 6, 4) && target == GridSpec(6, 5, 5)
            },
        )
        val page0Cols = tabletWorkspace?.pages?.firstOrNull()?.items.orEmpty()
            .mapNotNull { GridOccupancyEngine.itemDesktopBounds(it)?.first }
            .toSet()
        assertTrue("Expected columns 4 and 5 to be filled symmetrically on 6-col tablet", 4 in page0Cols && 5 in page0Cols)
    }

    @Test
    fun `updateTabletViewport skips symmetrical widening reflow when desktopLocked is true`() = runTest {
        val pageId = PageId(1L)
        val keys = (0 until 8).map { idx ->
            ComponentKey("app.aurora.locked$idx", "MainActivity", 0L)
        }
        val phoneItems = keys.mapIndexed { idx, key ->
            WorkspaceItem.App(
                id = ItemId(200L + idx),
                placement = LeafPlacement.Desktop(pageId, cellX = idx % 4, cellY = 1 + idx / 4),
                component = key,
            )
        }
        val phoneSnapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(id = pageId, position = 0, items = phoneItems)),
            dockItems = emptyList(),
            gridSpec = GridSpec(columns = 4, rows = 6, dockSlots = 4),
        )
        val localWorkspace = FakeWorkspaceRepository(phoneSnapshot)
        val reflowCalls = mutableListOf<Pair<GridSpec, GridSpec>>()
        val spyWorkspace = object : WorkspaceRepository by localWorkspace {
            override suspend fun reflowToGrid(
                currentSpec: GridSpec,
                targetSpec: GridSpec,
                reservePage0TopRow: Boolean,
            ) {
                reflowCalls.add(currentSpec to targetSpec)
                if (currentSpec == targetSpec) return
                localWorkspace.reflowToGrid(currentSpec, targetSpec, reservePage0TopRow)
            }
        }
        val localSettings = FakeSettingsRepository()
        localSettings.updateSettings { it.copy(desktopLocked = true) }
        val localCatalog = FakeAppCatalogRepository()
        val entries = keys.mapIndexed { i, key ->
            AppEntry(key = key, label = "Locked $i", sortKey = "locked $i", libraryGroup = LibraryGroup.UTILITIES)
        }
        val gateway = object : LauncherAppsGateway() {
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                return InstalledCatalogSnapshot(apps = entries, isPrivateSpaceLocked = false)
            }
        }
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = gateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, gateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.updateTabletViewport(true)
        advanceUntilIdle()

        assertTrue("Desktop locked must block widening reflow", reflowCalls.isEmpty())
        val maxCol = vm.uiState.value.workspace?.pages?.firstOrNull()?.items.orEmpty()
            .mapNotNull { GridOccupancyEngine.itemDesktopBounds(it)?.first }
            .maxOrNull() ?: -1
        assertEquals(3, maxCol)
    }

    @Test
    fun `openIconSettings deep-links settingsInitialSection to ICONS and clears on consume or close`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openIconSettings()
        advanceUntilIdle()

        assertEquals(ShellOverlay.Settings, viewModel.uiState.value.overlay)
        assertEquals(
            app.aurora.launcher.feature.settings.SettingsSection.ICONS,
            viewModel.uiState.value.settingsInitialSection,
        )

        viewModel.consumeSettingsInitialSection()
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.settingsInitialSection)

        viewModel.openIconSettings()
        advanceUntilIdle()
        viewModel.closeOverlay()
        advanceUntilIdle()
        assertEquals(ShellOverlay.None, viewModel.uiState.value.overlay)
        assertEquals(null, viewModel.uiState.value.settingsInitialSection)
    }

    @Test
    fun `uiState tracks isDefaultHomeResolved after initial platform probe completes`() = runTest {
        assertFalse(viewModel.uiState.value.isDefaultHomeResolved)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isReady)
        assertTrue(viewModel.uiState.value.isDefaultHomeResolved)
    }

    @Test
    fun `addQuickNote toggleQuickNote and deleteQuickNote persist checklist updates cleanly`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Blank notes are ignored.
        viewModel.addQuickNote("   ")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.quickNotes.isEmpty())

        viewModel.addQuickNote("  Buy oat milk  ")
        advanceUntilIdle()
        viewModel.addQuickNote("Review v2.9.0 springs")
        advanceUntilIdle()

        val notesAfterAdd = viewModel.uiState.value.settings.quickNotes
        assertEquals(2, notesAfterAdd.size)
        assertEquals("Review v2.9.0 springs", notesAfterAdd[0].text)
        assertFalse(notesAfterAdd[0].completed)
        assertEquals("Buy oat milk", notesAfterAdd[1].text)
        assertFalse(notesAfterAdd[1].completed)

        val targetId = notesAfterAdd[0].id
        viewModel.toggleQuickNote(targetId)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.quickNotes.first { it.id == targetId }.completed)

        viewModel.toggleQuickNote(targetId)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.quickNotes.first { it.id == targetId }.completed)

        // Deleting an unknown ID is a no-op.
        viewModel.deleteQuickNote("non-existent-id")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.settings.quickNotes.size)

        viewModel.deleteQuickNote(targetId)
        advanceUntilIdle()
        val remaining = viewModel.uiState.value.settings.quickNotes
        assertEquals(1, remaining.size)
        assertEquals("Buy oat milk", remaining.single().text)
    }

    @Test
    fun `uiState suggestedApps prioritizes launched apps falls back to catalog and filters hidden or private apps`() = runTest {
        val visibleApps = (1..14).map { idx ->
            AppEntry(
                key = ComponentKey("app.aurora.app$idx", "MainActivity", 0L),
                label = "App ${idx.toString().padStart(2, '0')}",
                sortKey = "app ${idx.toString().padStart(2, '0')}",
                libraryGroup = LibraryGroup.UTILITIES,
            )
        }
        val hiddenApp = AppEntry(
            key = ComponentKey("app.aurora.hidden", "MainActivity", 0L),
            label = "Hidden",
            sortKey = "hidden",
            libraryGroup = LibraryGroup.UTILITIES,
            isHidden = true,
            launchCount = 50,
        )
        val privateApp = AppEntry(
            key = ComponentKey("app.aurora.private", "MainActivity", 20L),
            label = "Private Vault",
            sortKey = "private vault",
            libraryGroup = LibraryGroup.UTILITIES,
            profileBadge = ProfileBadge.PRIVATE,
            launchCount = 40,
        )

        val localCatalog = FakeAppCatalogRepository()
        val gateway = object : LauncherAppsGateway() {
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                return InstalledCatalogSnapshot(
                    apps = visibleApps + hiddenApp + privateApp,
                    isPrivateSpaceLocked = false,
                )
            }
        }
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = localCatalog,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = gateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, settingsRepository, gateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        // Falls back to visible catalog apps even before any launch history exists, capped at 12.
        val fallbackSuggested = vm.uiState.value.suggestedApps
        assertEquals(12, fallbackSuggested.size)
        assertTrue(fallbackSuggested.none { it.key == hiddenApp.key || it.key == privateApp.key })

        // Recording launches promotes that app to the front via contextualRecommendedApps / frequentlyUsedApps.
        val promoted = visibleApps.last()
        localCatalog.recordAppLaunch(promoted.key)
        localCatalog.recordAppLaunch(promoted.key)
        advanceUntilIdle()

        val afterLaunch = vm.uiState.value.suggestedApps
        assertEquals(12, afterLaunch.size)
        assertEquals(promoted.key, afterLaunch.first().key)
        assertTrue(afterLaunch.none { it.key == hiddenApp.key || it.key == privateApp.key })
    }

    @Test
    fun `workspaceHasSystemAppWidgets ignores built-in iOS widgets and detects Android system widgets`() {
        val pageId = PageId(1L)
        val builtInClock = WorkspaceItem.Widget(
            id = ItemId(1L),
            pageId = pageId,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(-1000),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_CLOCK),
            label = "Clock",
        )
        val builtInNotes = WorkspaceItem.Widget(
            id = ItemId(2L),
            pageId = pageId,
            cellX = 2,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(-1001),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_NOTES),
            label = "Quick Notes",
        )
        val systemWeather = WorkspaceItem.Widget(
            id = ItemId(3L),
            pageId = pageId,
            cellX = 0,
            cellY = 3,
            spanX = 4,
            spanY = 2,
            appWidgetId = AppWidgetId(42),
            provider = ComponentKey("com.example.weather", "WeatherWidget", 0L),
            label = "Weather",
        )
        val builtInOnlyStack = WorkspaceItem.WidgetStack(
            id = ItemId(10L),
            pageId = pageId,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(builtInClock, builtInNotes),
        )
        val mixedStack = builtInOnlyStack.copy(widgets = listOf(builtInClock, systemWeather))

        assertFalse(workspaceHasSystemAppWidgets(null))
        assertFalse(
            workspaceHasSystemAppWidgets(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(pageId, 0, listOf(builtInClock, builtInOnlyStack))),
                    dockItems = emptyList(),
                    gridSpec = GridSpec(4, 6, 4),
                ),
            ),
        )
        assertTrue(
            workspaceHasSystemAppWidgets(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(pageId, 0, listOf(builtInClock, systemWeather))),
                    dockItems = emptyList(),
                    gridSpec = GridSpec(4, 6, 4),
                ),
            ),
        )
        assertTrue(
            workspaceHasSystemAppWidgets(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(pageId, 0, listOf(mixedStack))),
                    dockItems = emptyList(),
                    gridSpec = GridSpec(4, 6, 4),
                ),
            ),
        )
    }

    @Test
    fun `freshlySeeded workspace skips duplicate autoAddNewAppsToHome and passes OEM preferredDockKeys`() = runTest {
        val dialerApp = AppEntry(
            key = ComponentKey("com.transsion.dialer", "DialerActivity", 0L),
            label = "Phone",
            sortKey = "phone",
            libraryGroup = LibraryGroup.SOCIAL,
            isSystemApp = true,
        )
        val smsApp = AppEntry(
            key = ComponentKey("com.transsion.messaging", "SmsActivity", 0L),
            label = "Messages",
            sortKey = "messages",
            libraryGroup = LibraryGroup.SOCIAL,
            isSystemApp = true,
        )
        val browserApp = AppEntry(
            key = ComponentKey("com.transsion.phoenix", "BrowserActivity", 0L),
            label = "Phoenix",
            sortKey = "phoenix",
            libraryGroup = LibraryGroup.UTILITIES,
            isSystemApp = true,
        )
        val cameraApp = AppEntry(
            key = ComponentKey("com.transsion.camera", "CameraActivity", 0L),
            label = "Camera",
            sortKey = "camera",
            libraryGroup = LibraryGroup.PHOTO_VIDEO,
            isSystemApp = true,
        )
        val extraApp = AppEntry(
            key = ComponentKey("com.example.notes", "MainActivity", 0L),
            label = "Notes",
            sortKey = "notes",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
        )
        val allApps = listOf(extraApp, dialerApp, smsApp, browserApp, cameraApp)

        val gateway = object : LauncherAppsGateway() {
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot =
                InstalledCatalogSnapshot(apps = allApps, isPrivateSpaceLocked = false)
        }
        // Pre-populate catalog with only one app so syncInstalledApps returns non-empty newlyInstalled
        // while workspace is still empty (freshlySeeded == true).
        val localCatalog = FakeAppCatalogRepository(initialApps = listOf(extraApp))
        val localSettings = FakeSettingsRepository()
        val delegateWorkspace = FakeWorkspaceRepository()
        var addAppToHomeCalls = 0
        var capturedPreferredDockKeys: List<ComponentKey> = emptyList()
        val spyWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun seedInitialWorkspaceIfEmpty(
                installedApps: List<AppEntry>,
                gridSpec: GridSpec,
                reservePage0TopRow: Boolean,
                preferredDockKeys: List<ComponentKey>,
                preferredDockKeysProvider: (suspend () -> List<ComponentKey>)?,
            ): Boolean {
                val resolved = preferredDockKeys.ifEmpty {
                    preferredDockKeysProvider?.invoke().orEmpty()
                }
                capturedPreferredDockKeys = resolved
                return delegateWorkspace.seedInitialWorkspaceIfEmpty(
                    installedApps = installedApps,
                    gridSpec = gridSpec,
                    reservePage0TopRow = reservePage0TopRow,
                    preferredDockKeys = resolved,
                    preferredDockKeysProvider = null,
                )
            }

            override suspend fun addAppToHome(
                component: ComponentKey,
                gridSpec: GridSpec,
                reservePage0TopRow: Boolean,
                allowDuplicate: Boolean,
                isPrivateSpace: Boolean,
            ): Boolean {
                addAppToHomeCalls++
                return delegateWorkspace.addAppToHome(
                    component = component,
                    gridSpec = gridSpec,
                    reservePage0TopRow = reservePage0TopRow,
                    allowDuplicate = allowDuplicate,
                    isPrivateSpace = isPrivateSpace,
                )
            }
        }

        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = gateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, gateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(
            "freshlySeeded == true must skip auto-add loop so freshly seeded apps are never duplicated",
            0,
            addAppToHomeCalls,
        )
        assertEquals(
            listOf(dialerApp.key, smsApp.key, browserApp.key, cameraApp.key),
            capturedPreferredDockKeys,
        )
        val dockKeys = delegateWorkspace.current.value.dockItems
            .filterIsInstance<WorkspaceItem.App>()
            .map { it.component }
        assertEquals(
            listOf(dialerApp.key, smsApp.key, browserApp.key, cameraApp.key),
            dockKeys,
        )
    }

    @Test
    fun `overlapping package install invalidations serialize via catalogSyncMutex and never duplicate icons`() = runTest {
        val existingApp = AppEntry(
            key = ComponentKey("app.aurora.existing", "MainActivity", 0L),
            label = "Existing",
            sortKey = "existing",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val playStoreApp = AppEntry(
            key = ComponentKey("com.example.playstoreapp", "MainActivity", 0L),
            label = "Play Store App",
            sortKey = "play store app",
            libraryGroup = LibraryGroup.UTILITIES,
        )

        val invalidations = MutableSharedFlow<CatalogInvalidationEvent>(extraBufferCapacity = 4)
        var installedApps = listOf(existingApp)
        var gate: CompletableDeferred<Unit>? = null
        val racingGateway = object : LauncherAppsGateway() {
            override val catalogInvalidationEvents: Flow<CatalogInvalidationEvent> = invalidations
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot {
                gate?.await()
                return InstalledCatalogSnapshot(apps = installedApps, isPrivateSpaceLocked = false)
            }
        }

        val localCatalog = FakeAppCatalogRepository()
        val localSettings = FakeSettingsRepository()
        val localWorkspace = FakeWorkspaceRepository()

        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = localWorkspace,
            launcherAppsGateway = racingGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, racingGateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        // Simulate back-to-back Play Store onPackageAdded + onPackageChanged overlapping syncs.
        val release = CompletableDeferred<Unit>()
        gate = release
        installedApps = listOf(existingApp, playStoreApp)
        invalidations.emit(CatalogInvalidationEvent(changedPackages = setOf(playStoreApp.key.packageName)))
        invalidations.emit(CatalogInvalidationEvent(changedPackages = setOf(playStoreApp.key.packageName)))
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()

        val snap = localWorkspace.current.value
        val allComponents = snap.pages.flatMap { it.items }.filterIsInstance<WorkspaceItem.App>().map { it.component } +
            snap.dockItems.filterIsInstance<WorkspaceItem.App>().map { it.component }
        assertEquals(
            "Play Store app must appear exactly once after overlapping invalidations",
            1,
            allComponents.count { it == playStoreApp.key },
        )
    }

    @Test
    fun `refreshPlatformProbes populates systemWallpaperPreview on uiState`() = runTest {
        val expectedPreview = SystemWallpaperPreviewInfo(
            isLiveWallpaper = true,
            liveWallpaperLabel = "HiOS Live Forest",
            primaryColorArgb = 0xFF1A2B3C.toInt(),
            secondaryColorArgb = 0xFF2B3C4D.toInt(),
            tertiaryColorArgb = 0xFF3C4D5E.toInt(),
        )
        val previewWallpaperGateway = object : WallpaperGateway(null, testDispatchers) {
            override fun readSystemWallpaperPreviewInfo(): SystemWallpaperPreviewInfo = expectedPreview
        }
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = previewWallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(expectedPreview, vm.uiState.value.systemWallpaperPreview)
    }

    @Test
    fun `updateWorldClockZones countdownWidget and photoWidget sanitize and persist settings`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.updateWorldClockZones(
            listOf(
                " Asia/Jakarta ",
                "",
                "Asia/Tokyo",
                "Asia/Jakarta",
                "Europe/London",
                "America/New_York",
                "Australia/Sydney",
            ),
        )
        advanceUntilIdle()
        assertEquals(
            listOf("Asia/Jakarta", "Asia/Tokyo", "Europe/London", "America/New_York"),
            viewModel.uiState.value.settings.worldClockZones,
        )

        viewModel.updateCountdownWidget(
            CountdownWidgetConfig(
                title = "  Launch Day  ",
                targetEpochDay = 20_820L,
                accentIndex = 5,
            ),
        )
        advanceUntilIdle()
        assertEquals(
            CountdownWidgetConfig(
                title = "Launch Day",
                targetEpochDay = 20_820L,
                accentIndex = 1,
            ),
            viewModel.uiState.value.settings.countdownWidget,
        )

        viewModel.updateCountdownWidget(
            CountdownWidgetConfig(
                title = "   ",
                targetEpochDay = 20_850L,
                accentIndex = -1,
            ),
        )
        advanceUntilIdle()
        assertEquals(
            CountdownWidgetConfig(
                title = "",
                targetEpochDay = 20_850L,
                accentIndex = 3,
            ),
            viewModel.uiState.value.settings.countdownWidget,
        )

        viewModel.updatePhotoWidget(
            PhotoWidgetConfig(
                imagePath = " /files/widget_photos/ios_photo_widget.jpg ",
                caption = "  Sunset Ridge  ",
            ),
        )
        advanceUntilIdle()
        assertEquals(
            PhotoWidgetConfig(
                imagePath = "/files/widget_photos/ios_photo_widget.jpg",
                caption = "Sunset Ridge",
            ),
            viewModel.uiState.value.settings.photoWidget,
        )

        viewModel.updatePhotoWidget(
            PhotoWidgetConfig(
                imagePath = "   ",
                caption = "",
            ),
        )
        advanceUntilIdle()
        assertEquals(
            PhotoWidgetConfig(
                imagePath = null,
                caption = "",
            ),
            viewModel.uiState.value.settings.photoWidget,
        )
    }

    @Test
    fun `targeted CatalogInvalidationEvent evicts only changed or removed packages and forwards RemovedPackage userSerial`() = runTest {
        val baseApp = AppEntry(
            key = ComponentKey("com.example.chat", "MainActivity", 0L),
            label = "Chat",
            sortKey = "chat",
            libraryGroup = LibraryGroup.SOCIAL,
        )
        val events = MutableSharedFlow<CatalogInvalidationEvent>(extraBufferCapacity = 4)
        val gateway = object : LauncherAppsGateway() {
            override val catalogInvalidationEvents: Flow<CatalogInvalidationEvent> = events
            override suspend fun queryInstalledCatalog(): InstalledCatalogSnapshot =
                InstalledCatalogSnapshot(apps = listOf(baseApp), isPrivateSpaceLocked = false)
        }

        val evictedPackages = mutableListOf<String>()
        var invalidateAllCalls = 0
        val recordingIconLoader = object : IconCacheAndLoader(null, iconPackGateway, testDispatchers) {
            override fun evictPackage(packageName: String) {
                evictedPackages.add(packageName)
            }

            override fun invalidateAll() {
                invalidateAllCalls++
            }
        }

        val capturedRemovedPackages = mutableListOf<Set<RemovedPackage>>()
        val capturedReconcileSpecs = mutableListOf<GridSpec?>()
        val delegateWorkspace = FakeWorkspaceRepository()
        val spyWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun reconcileInstalledPackages(
                presentKeys: Set<ComponentKey>,
                uninstalledPackages: Set<String>,
                nowEpochMs: Long,
                removedPackages: Set<RemovedPackage>,
                gridSpec: GridSpec?,
            ): List<AppWidgetId> {
                capturedRemovedPackages.add(removedPackages)
                capturedReconcileSpecs.add(gridSpec)
                return emptyList()
            }
        }

        val localSettings = FakeSettingsRepository(
            LauncherSettings(selectedIconPackPackage = "com.pack.active"),
        )
        val localCatalog = FakeAppCatalogRepository()
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = gateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, gateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = recordingIconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        // 1. Ordinary app update -> evictPackage only, zero invalidateAll().
        events.emit(CatalogInvalidationEvent(changedPackages = setOf("com.example.chat")))
        advanceUntilIdle()
        assertEquals(listOf("com.example.chat"), evictedPackages)
        assertEquals(0, invalidateAllCalls)

        // 2. Work-profile uninstall -> evictPackage only + RemovedPackage(pkg, userSerial=10L) + explicit GridSpec.
        val removedWorkPkg = RemovedPackage("com.work.removed", userSerial = 10L)
        events.emit(CatalogInvalidationEvent(removed = setOf(removedWorkPkg)))
        advanceUntilIdle()
        assertTrue("com.work.removed" in evictedPackages)
        assertEquals(0, invalidateAllCalls)
        assertEquals(setOf(removedWorkPkg), capturedRemovedPackages.last())
        assertEquals(GridSpec(4, 6, 4), capturedReconcileSpecs.last())

        // 3. Active icon pack updated -> triggers full invalidateAll().
        events.emit(CatalogInvalidationEvent(changedPackages = setOf("com.pack.active")))
        advanceUntilIdle()
        assertEquals(1, invalidateAllCalls)

        // 4. Locale/profile full invalidation -> triggers full invalidateAll().
        events.emit(CatalogInvalidationEvent(fullInvalidation = true))
        advanceUntilIdle()
        assertEquals(2, invalidateAllCalls)
    }

    @Test
    fun `already-seeded workspace skips invoking lazy preferredDockKeysProvider on startup sync`() = runTest {
        val pageId = PageId(1L)
        val appKey = ComponentKey("com.example.seeded", "MainActivity", 0L)
        val seededSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = pageId,
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(pageId, 0, 1), appKey),
                    ),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val preSeededWorkspace = FakeWorkspaceRepository(seededSnapshot)
        var resolverCalls = 0
        val countingResolver = object : DefaultAppResolver(null) {
            override fun resolvePreferredDockKeys(installedApps: List<AppEntry>, maxSlots: Int): List<ComponentKey> {
                resolverCalls++
                return super.resolvePreferredDockKeys(installedApps, maxSlots)
            }
        }
        val localCatalog = FakeAppCatalogRepository()
        val localSettings = FakeSettingsRepository()
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = preSeededWorkspace,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = countingResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, launcherAppsGateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(0, resolverCalls)
    }

    @Test
    fun `markWidgetConfigured delegates to workspaceRepository with widget id`() = runTest {
        val widgetId = AppWidgetId(77)
        val configuredIds = mutableListOf<AppWidgetId>()
        val delegateWorkspace = FakeWorkspaceRepository()
        val spyWorkspace = object : WorkspaceRepository by delegateWorkspace {
            override suspend fun markWidgetConfigured(appWidgetId: AppWidgetId) {
                configuredIds.add(appWidgetId)
            }
        }
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = spyWorkspace,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.markWidgetConfigured(widgetId)
        advanceUntilIdle()

        assertEquals(listOf(widgetId), configuredIds)
    }

    @Test
    fun `updatePhotoWidget preserves updatedAtEpochMs and deletes superseded or cleared widget_photos files`() = runTest {
        val tempRoot = Files.createTempDirectory("aurora_photo_widget_test").toFile()
        val photosDir = File(tempRoot, "widget_photos").apply { mkdirs() }
        val firstPhoto = File(photosDir, "widget_photo_1.jpg").apply { writeText("photo-1") }
        val secondPhoto = File(photosDir, "widget_photo_2.jpg").apply { writeText("photo-2") }
        val tempWallpaperGateway = object : WallpaperGateway(null, testDispatchers) {
            override fun filesDirOrNull(): File = tempRoot
        }
        val localVm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = tempWallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        try {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                localVm.uiState.collect()
            }
            advanceUntilIdle()

            localVm.updatePhotoWidget(
                PhotoWidgetConfig(
                    imagePath = firstPhoto.absolutePath,
                    caption = "Morning",
                    updatedAtEpochMs = 1_000L,
                ),
            )
            advanceUntilIdle()
            assertTrue(firstPhoto.exists())
            assertEquals(1_000L, localVm.uiState.value.settings.photoWidget.updatedAtEpochMs)

            // Replace with second photo -> old firstPhoto must be deleted off-Main.
            localVm.updatePhotoWidget(
                PhotoWidgetConfig(
                    imagePath = secondPhoto.absolutePath,
                    caption = "Evening",
                    updatedAtEpochMs = 2_000L,
                ),
            )
            advanceUntilIdle()
            assertFalse("Superseded photo file should be deleted", firstPhoto.exists())
            assertTrue("New photo file must remain", secondPhoto.exists())
            assertEquals(2_000L, localVm.uiState.value.settings.photoWidget.updatedAtEpochMs)

            // Clear photo widget -> secondPhoto must be deleted.
            localVm.updatePhotoWidget(
                PhotoWidgetConfig(
                    imagePath = null,
                    caption = "",
                    updatedAtEpochMs = 3_000L,
                ),
            )
            advanceUntilIdle()
            assertFalse("Cleared photo file should be deleted", secondPhoto.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `setAppLocked refuses locking and posts notice when biometric auth is unavailable`() = runTest {
        val unavailableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = false
        }
        val key = ComponentKey("com.example.vault", "MainActivity", 0L)
        val localCatalog = FakeAppCatalogRepository(
            initialApps = listOf(
                AppEntry(
                    key = key,
                    label = "Vault",
                    sortKey = "vault",
                    libraryGroup = LibraryGroup.UTILITIES,
                ),
            ),
        )
        val localSettings = FakeSettingsRepository()
        val vm = LauncherShellViewModel(
            settingsRepository = localSettings,
            appCatalogRepository = localCatalog,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { LaunchAppUseCase(localCatalog, localSettings, launcherAppsGateway) },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
            biometricAuthGatewayProvider = Lazy { unavailableBiometric },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.setAppLocked(key, locked = true, unavailableNotice = "Set screen lock first")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.catalogByKey[key]?.isLocked == true)
        assertFalse(localSettings.currentSettings.biometricAppLockEnabled)
        assertEquals("Set screen lock first", vm.uiState.value.snackbarMessage)
    }

    @Test
    fun `resolveLauncherWindowSurfaceConfig uses opaque surface for procedural wallpapers and translucent only for system wallpaper`() {
        val bgArgb = 0xFF0E131B.toInt()

        val procedural = resolveLauncherWindowSurfaceConfig(
            showSystemWallpaper = false,
            backgroundArgb = bgArgb,
        )
        assertEquals(android.graphics.PixelFormat.OPAQUE, procedural.pixelFormat)
        assertFalse(procedural.showWallpaperFlag)
        assertEquals(bgArgb, procedural.backgroundColorArgb)

        val systemWallpaper = resolveLauncherWindowSurfaceConfig(
            showSystemWallpaper = true,
            backgroundArgb = bgArgb,
        )
        assertEquals(android.graphics.PixelFormat.TRANSLUCENT, systemWallpaper.pixelFormat)
        assertTrue(systemWallpaper.showWallpaperFlag)
        assertEquals(android.graphics.Color.TRANSPARENT, systemWallpaper.backgroundColorArgb)
    }

    @Test
    fun `applyLauncherWindowSurfaceConfig applies procedural and system wallpaper flags in strict order`() {
        val bgArgb = 0xFF0E131B.toInt()
        val proceduralCalls = mutableListOf<String>()
        val proceduralConfig = resolveLauncherWindowSurfaceConfig(
            showSystemWallpaper = false,
            backgroundArgb = bgArgb,
        )
        applyLauncherWindowSurfaceConfig(
            target = proceduralConfig,
            setFormat = { fmt -> proceduralCalls.add("setFormat:$fmt") },
            addFlags = { flags -> proceduralCalls.add("addFlags:$flags") },
            clearFlags = { flags -> proceduralCalls.add("clearFlags:$flags") },
            setBackgroundColor = { color -> proceduralCalls.add("setBackgroundColor:$color") },
        )
        assertEquals(
            listOf(
                "clearFlags:${WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER}",
                "setFormat:${PixelFormat.OPAQUE}",
                "setBackgroundColor:$bgArgb",
            ),
            proceduralCalls,
        )

        val systemCalls = mutableListOf<String>()
        val systemConfig = resolveLauncherWindowSurfaceConfig(
            showSystemWallpaper = true,
            backgroundArgb = bgArgb,
        )
        applyLauncherWindowSurfaceConfig(
            target = systemConfig,
            setFormat = { fmt -> systemCalls.add("setFormat:$fmt") },
            addFlags = { flags -> systemCalls.add("addFlags:$flags") },
            clearFlags = { flags -> systemCalls.add("clearFlags:$flags") },
            setBackgroundColor = { color -> systemCalls.add("setBackgroundColor:$color") },
        )
        assertEquals(
            listOf(
                "setFormat:${PixelFormat.TRANSLUCENT}",
                "addFlags:${WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER}",
                "setBackgroundColor:${android.graphics.Color.TRANSPARENT}",
            ),
            systemCalls,
        )
    }

    @Test
    fun `resolveWindowBackgroundBlurRadiusPx returns 0 when activity is not resumed`() {
        val activeRadius = resolveWindowBackgroundBlurRadiusPx(
            showSystemWallpaper = true,
            isBlurOverlayOpen = true,
            isActivityResumed = true,
            glassTier = GlassTier.TIER_A_AGSL,
            overlayBlurDp = 8,
            density = 2f,
            crossWindowBlurEnabled = true,
        )
        assertEquals(16, activeRadius)

        val pausedRadius = resolveWindowBackgroundBlurRadiusPx(
            showSystemWallpaper = true,
            isBlurOverlayOpen = true,
            isActivityResumed = false,
            glassTier = GlassTier.TIER_A_AGSL,
            overlayBlurDp = 8,
            density = 2f,
            crossWindowBlurEnabled = true,
        )
        assertEquals(0, pausedRadius)
    }

    @Test
    fun `shouldPaintOpaqueLoadingScrim returns false for System Wallpaper cold start`() {
        assertTrue(
            shouldPaintOpaqueLoadingScrim(
                isReady = false,
                wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
            ),
        )
        assertFalse(
            shouldPaintOpaqueLoadingScrim(
                isReady = false,
                wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER,
            ),
        )
        assertFalse(
            shouldPaintOpaqueLoadingScrim(
                isReady = true,
                wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
            ),
        )
    }

    @Test
    fun `PinWidgetCoordinator preserves pendingConfigWidgetId across config change when pinRequest becomes invalid`() {
        val restored = PinWidgetCoordinator.resolveStartupRestore(
            savedPendingConfigWidgetId = 42,
            hasValidPinRequest = false,
        )
        assertFalse(restored.shouldFinishInvalid)
        assertEquals(42, restored.restoredPendingConfigWidgetId)

        val invalidWithoutSaved = PinWidgetCoordinator.resolveStartupRestore(
            savedPendingConfigWidgetId = null,
            hasValidPinRequest = false,
        )
        assertTrue(invalidWithoutSaved.shouldFinishInvalid)
        assertNull(invalidWithoutSaved.restoredPendingConfigWidgetId)
    }

    @Test
    fun `PinWidgetCoordinator executes acceptPinRequest before placeWidget emits ACTIVE item`() = runTest {
        val events = mutableListOf<String>()
        val outcome = PinWidgetCoordinator.executeWidgetPin(
            canPlaceWidget = {
                events.add("canPlace:true")
                true
            },
            allocateWidgetId = {
                events.add("allocate:77")
                77
            },
            acceptPinRequest = { allocatedId ->
                events.add("accept:$allocatedId")
                true
            },
            placeWidget = { allocatedId ->
                events.add("place:$allocatedId")
                ItemId(901L)
            },
            deleteWidgetId = { allocatedId ->
                events.add("delete:$allocatedId")
            },
            hasConfigurationActivity = false,
        )
        assertTrue(outcome is PinWidgetOutcome.Placed)
        assertEquals(listOf("canPlace:true", "allocate:77", "accept:77", "place:77"), events)
    }

    @Test
    fun `PinWidgetCoordinator rejects NoSpace before allocate or accept and sanitizes untrusted pin inputs`() = runTest {
        val events = mutableListOf<String>()
        val outcome = PinWidgetCoordinator.executeWidgetPin(
            canPlaceWidget = {
                events.add("canPlace:false")
                false
            },
            allocateWidgetId = {
                events.add("allocate")
                99
            },
            acceptPinRequest = {
                events.add("accept")
                true
            },
            placeWidget = {
                events.add("place")
                ItemId(999L)
            },
            deleteWidgetId = {
                events.add("delete")
            },
            hasConfigurationActivity = false,
        )
        assertEquals(PinWidgetOutcome.NoSpace, outcome)
        assertEquals(listOf("canPlace:false"), events)

        val hugeLabel = "  Hello\u0000\u0007 " + "X".repeat(200)
        val sanitized = PinWidgetCoordinator.sanitizePinText(hugeLabel)
        assertEquals(64, sanitized.length)
        assertTrue('\u0000' !in sanitized && '\u0007' !in sanitized)

        assertFalse(PinWidgetCoordinator.isValidShortcutId(""))
        assertFalse(PinWidgetCoordinator.isValidShortcutId("bad\nid"))
        assertFalse(PinWidgetCoordinator.isValidShortcutId("a".repeat(200)))
        assertTrue(PinWidgetCoordinator.isValidShortcutId("chat_alice_1"))

        val gridSpec = GridSpec(4, 6, 4)
        val fullPages = (0 until GridOccupancyEngine.MAX_PAGES).map { pageIdx ->
            WorkspacePage(
                id = PageId(pageIdx + 1L),
                position = pageIdx,
                items = listOf(
                    WorkspaceItem.Widget(
                        id = ItemId(1_000L + pageIdx),
                        pageId = PageId(pageIdx + 1L),
                        cellX = 0,
                        cellY = 0,
                        spanX = 4,
                        spanY = 6,
                        appWidgetId = AppWidgetId(100 + pageIdx),
                        provider = ComponentKey("com.example", "BigWidget", 0L),
                    ),
                ),
            )
        }
        assertFalse(
            PinWidgetCoordinator.hasSpaceForWidget(
                snapshot = WorkspaceSnapshot(fullPages, emptyList(), gridSpec),
                spanX = 2,
                spanY = 2,
                reservePage0TopRow = false,
            ),
        )
    }

    @Test
    fun `onBiometricAuthResult does not loop biometricPromptFlow when executeLaunch returns BiometricRequired`() = runTest {
        val key = ComponentKey("com.secure.bank", "Main", 0L)
        appCatalogRepository.syncInstalledApps(
            listOf(AppEntry(key = key, label = "Bank", sortKey = "bank", isLocked = true)),
        )
        val loopingLaunchUseCase = object : LaunchAppUseCase(appCatalogRepository, settingsRepository, launcherAppsGateway) {
            override suspend fun executeLaunch(
                target: app.aurora.launcher.core.data.usecase.LaunchTarget,
                cachedEntry: AppEntry?,
            ): app.aurora.launcher.core.data.usecase.LaunchAppResult =
                app.aurora.launcher.core.data.usecase.LaunchAppResult.BiometricRequired(
                    target = target,
                    appLabel = "Bank",
                )
        }
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { loopingLaunchUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        vm.onBiometricAuthResult(
            target = app.aurora.launcher.core.data.usecase.LaunchTarget.Component(key),
            authenticated = true,
            failedNotice = "Launch failed",
        )
        advanceUntilIdle()
        assertNull("biometricPromptFlow must not re-emit in a loop", vm.biometricPromptFlow.value)
        assertEquals("Launch failed", vm.uiState.value.snackbarMessage)
    }

    @Test
    fun `removeWidgetItem clears FocusTimer prefs for direct widget and WidgetStack children`() = runTest {
        val clearedTimerIds = mutableListOf<Int>()
        val cleaner = object : FocusTimerPrefsCleaner() {
            override fun clearWidgetTimer(widgetId: Int) {
                clearedTimerIds.add(widgetId)
            }
        }
        val pageId = PageId(1L)
        val timer1 = WorkspaceItem.Widget(
            id = ItemId(50L),
            pageId = pageId,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(-1000),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_FOCUS_TIMER),
        )
        val timer2 = timer1.copy(id = ItemId(51L), appWidgetId = AppWidgetId(-1001))
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(60L),
            pageId = pageId,
            cellX = 2,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            widgets = listOf(timer2),
        )
        workspaceRepository.restoreSnapshot(
            WorkspaceSnapshot(
                pages = listOf(WorkspacePage(pageId, 0, listOf(timer1, stack))),
                dockItems = emptyList(),
                gridSpec = GridSpec(4, 6, 4),
            ),
        )
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = Lazy { widgetHostManager },
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
            focusTimerPrefsCleaner = cleaner,
        )
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.removeWidgetItem(ItemId(50L))
        vm.removeWidgetItem(ItemId(60L))
        advanceUntilIdle()

        assertEquals(listOf(-1000, -1001), clearedTimerIds)
        collectJob.cancel()
    }

    @Test
    fun `onTrimMemory does not invoke widgetHostManagerProvider when widgetHostManager was never initialized`() = runTest {
        var providerCalls = 0
        val countingWidgetProvider: Lazy<AppWidgetHostManager> = Lazy {
            providerCalls++
            widgetHostManager
        }
        val vm = LauncherShellViewModel(
            settingsRepository = settingsRepository,
            appCatalogRepository = appCatalogRepository,
            workspaceRepository = workspaceRepository,
            launcherAppsGateway = launcherAppsGateway,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            defaultAppResolver = defaultAppResolver,
            launchAppUseCaseProvider = Lazy { launchAppUseCase },
            badgeStore = badgeStore,
            badgeGateway = badgeGateway,
            widgetHostManagerProvider = countingWidgetProvider,
            iconLoader = iconLoader,
            iconPackGatewayProvider = Lazy { iconPackGateway },
            controlPanelGatewayProvider = Lazy { controlPanelGateway },
            dispatchers = testDispatchers,
        )

        vm.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(0, providerCalls)
    }

    @Test
    fun `deleteManagedWidgetPhotoFile deletes only canonical children of owned widget_photos dir`() {
        val tempRoot = Files.createTempDirectory("aurora_shell_photo_test_").toFile()
        val ownedDir = File(tempRoot, "widget_photos").apply { mkdirs() }
        val ownedPhoto = File(ownedDir, "owned.jpg").apply { writeText("ok") }
        val spoofedRoot = Files.createTempDirectory("aurora_spoofed_photo_test_").toFile()
        val spoofedDir = File(spoofedRoot, "widget_photos").apply { mkdirs() }
        val spoofedPhoto = File(spoofedDir, "spoofed.jpg").apply { writeText("keep") }
        val outsidePhoto = File(tempRoot, "outside.jpg").apply { writeText("keep") }
        try {
            assertFalse(
                "Must not delete file in an unowned folder merely named widget_photos",
                viewModel.deleteManagedWidgetPhotoFile(spoofedPhoto.absolutePath, photosDirOverride = ownedDir),
            )
            assertTrue(spoofedPhoto.exists())

            assertFalse(
                "Must not delete file outside widget_photos directory",
                viewModel.deleteManagedWidgetPhotoFile(outsidePhoto.absolutePath, photosDirOverride = ownedDir),
            )
            assertTrue(outsidePhoto.exists())

            assertFalse(
                "Must fail closed when no owned widget_photos dir is available",
                viewModel.deleteManagedWidgetPhotoFile(ownedPhoto.absolutePath, photosDirOverride = null),
            )
            assertTrue(ownedPhoto.exists())

            assertTrue(
                viewModel.deleteManagedWidgetPhotoFile(ownedPhoto.absolutePath, photosDirOverride = ownedDir),
            )
            assertFalse(ownedPhoto.exists())
        } finally {
            tempRoot.deleteRecursively()
            spoofedRoot.deleteRecursively()
        }
    }
}
