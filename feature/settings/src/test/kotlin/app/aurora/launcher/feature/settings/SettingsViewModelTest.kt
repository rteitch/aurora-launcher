package app.aurora.launcher.feature.settings

import android.net.Uri
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LauncherStylePreset
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.SwipeDownAction
import app.aurora.launcher.core.model.SwipeUpAction
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ContactsAndSettingsSearchGateway
import app.aurora.launcher.core.platform.CustomWallpaperImportResult
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.NotificationBadgeGateway
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.platform.SystemWallpaperPreviewInfo
import app.aurora.launcher.core.platform.WallpaperGateway
import app.aurora.launcher.core.testing.FakeAppCatalogRepository
import app.aurora.launcher.core.testing.FakeBackupRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val auroraDispatchers = AuroraDispatchers(
        main = testDispatcher,
        io = testDispatcher,
        default = testDispatcher,
    )

    private val hiddenApp = AppEntry(
        key = ComponentKey("app.vault", "MainActivity", 0L),
        label = "Private Vault",
        sortKey = "private vault",
        libraryGroup = LibraryGroup.UTILITIES,
        isHidden = true,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class TestWallpaperGateway(
        var importResult: SystemResult<CustomWallpaperImportResult> = SystemResult.Failure("Decode failed"),
        var presentPaths: MutableSet<String> = mutableSetOf(),
        var previewInfo: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
        dispatchers: AuroraDispatchers? = null,
    ) : WallpaperGateway(context = null, dispatchers = dispatchers) {
        var deleteCalls: Int = 0
        var colorListener: ((SystemWallpaperPreviewInfo, Boolean?) -> Unit)? = null
        var colorListenerClosed: Boolean = false

        override suspend fun importCustomWallpaperFromUri(uri: Uri): SystemResult<CustomWallpaperImportResult> = importResult

        override fun deleteCustomWallpapers() {
            deleteCalls++
            presentPaths.clear()
        }

        override fun isCustomWallpaperPresent(path: String?): Boolean = path != null && path in presentPaths

        override fun readSystemWallpaperPreviewInfo(): SystemWallpaperPreviewInfo = previewInfo

        override fun observeSystemWallpaperColors(
            onChanged: (SystemWallpaperPreviewInfo, Boolean?) -> Unit,
        ): AutoCloseable {
            colorListener = onChanged
            return AutoCloseable {
                colorListenerClosed = true
                colorListener = null
            }
        }
    }

    private class TestRoleGateway(
        var defaultHome: Boolean = false,
    ) : RoleGateway() {
        override fun isDefaultHomeLauncher(): Boolean = defaultHome
    }

    private class TestBiometricGateway(
        private val available: Boolean,
    ) : BiometricAuthGateway() {
        override fun isAuthenticationAvailable(): Boolean = available
    }

    private fun createViewModel(
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
        appCatalogRepo: FakeAppCatalogRepository = FakeAppCatalogRepository(listOf(hiddenApp)),
        workspaceRepo: WorkspaceRepository = FakeWorkspaceRepository(),
        backupRepo: FakeBackupRepository = FakeBackupRepository(),
        wallpaperGateway: WallpaperGateway = WallpaperGateway(null, auroraDispatchers),
        roleGateway: RoleGateway = RoleGateway(),
        biometricGateway: BiometricAuthGateway = BiometricAuthGateway(),
    ): SettingsViewModel {
        return SettingsViewModel(
            context = null,
            settingsRepository = settingsRepo,
            appCatalogRepository = appCatalogRepo,
            workspaceRepository = workspaceRepo,
            backupRepository = backupRepo,
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
            iconPackGateway = IconPackGateway(null, auroraDispatchers),
            iconLoader = IconCacheAndLoader(null, null, auroraDispatchers),
            badgeGateway = NotificationBadgeGateway(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(null, auroraDispatchers),
            biometricGateway = biometricGateway,
            widgetHostManager = AppWidgetHostManager(null, auroraDispatchers),
            dispatchers = auroraDispatchers,
        )
    }

    @Test
    fun `uiState initializes with settings and hidden apps`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ThemeMode.SYSTEM, state.settings.themeMode)
        assertEquals(1, state.hiddenApps.size)
        assertEquals("Private Vault", state.hiddenApps.first().label)
        assertNull(state.statusBanner)
        assertFalse(state.canUndoLastGridChange)
    }

    @Test
    fun `updateSettings modifies theme mode and wallpaper style`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.updateSettings {
            it.copy(
                themeMode = ThemeMode.DARK,
                wallpaperStyle = WallpaperStyle.SLATE_HORIZON,
            )
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ThemeMode.DARK, state.settings.themeMode)
        assertEquals(WallpaperStyle.SLATE_HORIZON, state.settings.wallpaperStyle)
    }

    @Test
    fun `changeGridPreset updates preset and presents undo banner`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(GridPreset.GRID_4X6, viewModel.uiState.value.settings.gridPreset)

        viewModel.changeGridPreset(GridPreset.GRID_5X5, isTablet = false, noticeMessage = "Grid updated")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(GridPreset.GRID_5X5, state.settings.gridPreset)
        assertEquals("Grid updated", state.statusBanner)
        assertTrue(state.canUndoLastGridChange)

        viewModel.dismissBanner()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.statusBanner)
        assertFalse(viewModel.uiState.value.canUndoLastGridChange)
    }

    @Test
    fun `selectIconPack updates pack in settings`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.settings.selectedIconPackPackage)

        viewModel.selectIconPack("com.test.iconpack")
        advanceUntilIdle()

        assertEquals("com.test.iconpack", viewModel.uiState.value.settings.selectedIconPackPackage)
    }

    @Test
    fun `desktopLocked and potatoMode toggles update settings state`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.settings.desktopLocked)
        assertFalse(viewModel.uiState.value.settings.potatoModeEnabled)

        viewModel.updateSettings { it.copy(desktopLocked = true, potatoModeEnabled = true) }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.settings.desktopLocked)
        assertTrue(viewModel.uiState.value.settings.potatoModeEnabled)
    }

    @Test
    fun `importBackupRawJson updates banner with restored count`() = runTest(testDispatcher) {
        val backupRepo = FakeBackupRepository()
        val viewModel = createViewModel(backupRepo = backupRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.importBackupRawJson(
            rawJson = """{"schemaVersion":1}""",
            passphrase = "test-passphrase",
            onSuccessFormat = { "Restored $it items" },
            onErrorFormat = { "Error: $it" },
        )
        advanceUntilIdle()

        assertEquals("Restored 0 items", viewModel.uiState.value.statusBanner)
        assertEquals("test-passphrase", backupRepo.lastImportPassphrase)
    }

    @Test
    fun `clearCustomWallpaper and handleMissingCustomWallpaper reset custom wallpaper state cleanly`() = runTest(testDispatcher) {
        val gateway = TestWallpaperGateway(presentPaths = mutableSetOf("/files/wallpaper_custom_1.jpg"))
        val settingsRepo = FakeSettingsRepository(
            LauncherSettings(
                wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                customWallpaperPath = "/files/wallpaper_custom_1.jpg",
                customWallpaperIsLight = true,
            ),
        )
        val viewModel = createViewModel(settingsRepo = settingsRepo, wallpaperGateway = gateway)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasValidCustomWallpaper)
        assertFalse(viewModel.uiState.value.isCustomWallpaperMissing)

        viewModel.clearCustomWallpaper()
        advanceUntilIdle()

        assertEquals(1, gateway.deleteCalls)
        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, viewModel.uiState.value.settings.wallpaperStyle)
        assertNull(viewModel.uiState.value.settings.customWallpaperPath)
        assertFalse(viewModel.uiState.value.settings.customWallpaperIsLight)

        // Simulate missing custom file fallback
        settingsRepo.updateSettings {
            it.copy(
                wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                customWallpaperPath = "/files/deleted.jpg",
                customWallpaperIsLight = true,
            )
        }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isCustomWallpaperMissing)

        viewModel.handleMissingCustomWallpaper("Custom wallpaper missing")
        advanceUntilIdle()
        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, viewModel.uiState.value.settings.wallpaperStyle)
        assertNull(viewModel.uiState.value.settings.customWallpaperPath)
        assertEquals("Custom wallpaper missing", viewModel.uiState.value.statusBanner)
    }

    @Test
    fun `changeDockSlots, changeAdaptiveTabletGrid, and restoreSnapshot sync workspace GridSpec`() = runTest(testDispatcher) {
        val workspaceRepo = FakeWorkspaceRepository(
            WorkspaceSnapshot(
                pages = listOf(WorkspacePage(PageId(1L), 0, emptyList())),
                dockItems = emptyList(),
                gridSpec = GridSpec(columns = 5, rows = 5, dockSlots = 5),
            ),
        )
        val viewModel = createViewModel(workspaceRepo = workspaceRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.changeDockSlots(5, isTablet = false)
        advanceUntilIdle()
        assertEquals(5, viewModel.uiState.value.settings.dockSlots)
        assertEquals(5, workspaceRepo.current.value.gridSpec.dockSlots)

        viewModel.changeAdaptiveTabletGrid(false, isTablet = true)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.adaptiveTabletGrid)

        // Restore snapshot whose GridSpec is 5x5 with 5 dock slots -> syncs settings + shows notice
        workspaceRepo.current.value = workspaceRepo.current.value.copy(
            gridSpec = GridSpec(columns = 5, rows = 5, dockSlots = 5),
        )
        viewModel.restoreSnapshot(snapshotId = 1L, restoredNotice = "Snapshot restored.")
        advanceUntilIdle()
        assertEquals(GridPreset.GRID_5X5, viewModel.uiState.value.settings.gridPreset)
        assertEquals(5, viewModel.uiState.value.settings.dockSlots)
        assertEquals("Snapshot restored.", viewModel.uiState.value.statusBanner)
    }

    @Test
    fun `authenticateForProtectedAction allows when unavailable and blocks null activity when available`() = runTest(testDispatcher) {
        var grantedWhenUnavailable = false
        val unlockedVm = createViewModel(biometricGateway = TestBiometricGateway(available = false))
        unlockedVm.authenticateForProtectedAction(
            activity = null,
            title = "Verify",
            subtitle = "Confirm",
            onGranted = { grantedWhenUnavailable = true },
        )
        advanceUntilIdle()
        assertTrue(grantedWhenUnavailable)

        var grantedWithoutActivity = false
        val lockedVm = createViewModel(biometricGateway = TestBiometricGateway(available = true))
        lockedVm.authenticateForProtectedAction(
            activity = null,
            title = "Verify",
            subtitle = "Confirm",
            onGranted = { grantedWithoutActivity = true },
        )
        advanceUntilIdle()
        assertFalse(grantedWithoutActivity)
    }

    @Test
    fun `swipeUpAction and wallpaperDimAlpha update cleanly`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.updateSettings {
            it.copy(
                swipeUpAction = SwipeUpAction.SPOTLIGHT,
                wallpaperDimAlpha = 0.35f,
            )
        }
        advanceUntilIdle()

        assertEquals(SwipeUpAction.SPOTLIGHT, viewModel.uiState.value.settings.swipeUpAction)
        assertEquals(0.35f, viewModel.uiState.value.settings.wallpaperDimAlpha, 0.0001f)
    }

    @Test
    fun `wallpaperParallaxEnabled and contextualRecommendationsEnabled toggle cleanly`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.settings.wallpaperParallaxEnabled)
        assertTrue(viewModel.uiState.value.settings.contextualRecommendationsEnabled)

        viewModel.updateSettings {
            it.copy(
                wallpaperParallaxEnabled = false,
                contextualRecommendationsEnabled = false,
            )
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.settings.wallpaperParallaxEnabled)
        assertFalse(viewModel.uiState.value.settings.contextualRecommendationsEnabled)
    }

    @Test
    fun `lockedApps populates from catalog and unlockApp removes locked state`() = runTest(testDispatcher) {
        val lockedApp = AppEntry(
            key = ComponentKey("app.bank", "MainActivity", 0L),
            label = "Nordic Bank",
            sortKey = "nordic bank",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
            isLocked = true,
        )
        val appCatalogRepo = FakeAppCatalogRepository(listOf(hiddenApp, lockedApp))
        val viewModel = createViewModel(appCatalogRepo = appCatalogRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(listOf(lockedApp.key), viewModel.uiState.value.lockedApps.map { it.key })

        viewModel.unlockApp(lockedApp.key)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.lockedApps.isEmpty())
    }

    @Test
    fun `swipeDownAction showDock showDockLabels hideStatusBarOnHome and autoAddNewAppsToHome update cleanly`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Verify defaults
        assertEquals(SwipeDownAction.SPOTLIGHT, viewModel.uiState.value.settings.effectiveSwipeDownAction())
        assertTrue(viewModel.uiState.value.settings.showDock)
        assertFalse(viewModel.uiState.value.settings.showDockLabels)
        assertFalse(viewModel.uiState.value.settings.hideStatusBarOnHome)
        assertTrue(viewModel.uiState.value.settings.autoAddNewAppsToHome)

        viewModel.updateSettings {
            it.copy(
                swipeDownAction = SwipeDownAction.NOTIFICATION_SHADE,
                swipeDownSpotlightEnabled = false,
                showDock = false,
                showDockLabels = true,
                hideStatusBarOnHome = true,
                autoAddNewAppsToHome = false,
            )
        }
        advanceUntilIdle()

        val updated = viewModel.uiState.value.settings
        assertEquals(SwipeDownAction.NOTIFICATION_SHADE, updated.swipeDownAction)
        assertEquals(SwipeDownAction.NOTIFICATION_SHADE, updated.effectiveSwipeDownAction())
        assertFalse(updated.swipeDownSpotlightEnabled)
        assertFalse(updated.showDock)
        assertTrue(updated.showDockLabels)
        assertTrue(updated.hideStatusBarOnHome)
        assertFalse(updated.autoAddNewAppsToHome)

        viewModel.updateSettings {
            it.copy(
                swipeDownAction = SwipeDownAction.CONTROL_PANEL,
                swipeDownSpotlightEnabled = false,
            )
        }
        advanceUntilIdle()
        assertEquals(SwipeDownAction.CONTROL_PANEL, viewModel.uiState.value.settings.effectiveSwipeDownAction())

        viewModel.updateSettings {
            it.copy(
                swipeDownAction = SwipeDownAction.NONE,
                swipeDownSpotlightEnabled = false,
            )
        }
        advanceUntilIdle()
        assertEquals(SwipeDownAction.NONE, viewModel.uiState.value.settings.effectiveSwipeDownAction())
    }

    @Test
    fun `depthEffectEnabled and depthTiltParallaxEnabled default true and toggle cleanly`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.settings.depthEffectEnabled)
        assertTrue(viewModel.uiState.value.settings.depthTiltParallaxEnabled)

        viewModel.updateSettings { it.copy(depthTiltParallaxEnabled = false) }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.depthEffectEnabled)
        assertFalse(viewModel.uiState.value.settings.depthTiltParallaxEnabled)

        viewModel.updateSettings { it.copy(depthEffectEnabled = false) }
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.depthEffectEnabled)
        assertFalse(viewModel.uiState.value.settings.depthTiltParallaxEnabled)

        viewModel.updateSettings { it.copy(depthEffectEnabled = true, depthTiltParallaxEnabled = true) }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.depthEffectEnabled)
        assertTrue(viewModel.uiState.value.settings.depthTiltParallaxEnabled)
    }

    @Test
    fun `v2_3 adaptive accent, layout style, search pill, icon visual style, and folder cover settings persist cleanly`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val initial = viewModel.uiState.value.settings
        assertTrue(initial.wallpaperAdaptiveAccent)
        assertEquals(HomeLayoutStyle.CLASSIC_GRID, initial.homeLayoutStyle)
        assertFalse(initial.showBottomSearchPill)
        assertEquals(IconVisualStyle.ORIGINAL, initial.effectiveIconVisualStyle())
        assertEquals(FolderCoverStyle.GRID_3X3, initial.folderCoverStyle)

        viewModel.updateSettings {
            it.copy(
                wallpaperStyle = WallpaperStyle.MIDNIGHT_AURORA,
                wallpaperAdaptiveAccent = false,
                homeLayoutStyle = HomeLayoutStyle.THUMB_REACH,
                showBottomSearchPill = true,
                iconVisualStyle = IconVisualStyle.LIQUID_GLASS,
                monochromeIcons = false,
                folderCoverStyle = FolderCoverStyle.LARGE_2X2,
            )
        }
        advanceUntilIdle()

        val firstUpdate = viewModel.uiState.value.settings
        assertEquals(WallpaperStyle.MIDNIGHT_AURORA, firstUpdate.wallpaperStyle)
        assertFalse(firstUpdate.wallpaperAdaptiveAccent)
        assertEquals(HomeLayoutStyle.THUMB_REACH, firstUpdate.homeLayoutStyle)
        assertTrue(firstUpdate.showBottomSearchPill)
        assertEquals(IconVisualStyle.LIQUID_GLASS, firstUpdate.iconVisualStyle)
        assertEquals(IconVisualStyle.LIQUID_GLASS, firstUpdate.effectiveIconVisualStyle())
        assertFalse(firstUpdate.monochromeIcons)
        assertEquals(FolderCoverStyle.LARGE_2X2, firstUpdate.folderCoverStyle)

        viewModel.updateSettings {
            it.copy(
                wallpaperStyle = WallpaperStyle.PASTEL_SILK,
                wallpaperAdaptiveAccent = true,
                homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST,
                iconVisualStyle = IconVisualStyle.MONOCHROME,
                monochromeIcons = true,
                folderCoverStyle = FolderCoverStyle.COVER_FIRST_APP,
            )
        }
        advanceUntilIdle()

        val secondUpdate = viewModel.uiState.value.settings
        assertEquals(WallpaperStyle.PASTEL_SILK, secondUpdate.wallpaperStyle)
        assertTrue(secondUpdate.wallpaperAdaptiveAccent)
        assertEquals(HomeLayoutStyle.FOCUS_LIST, secondUpdate.homeLayoutStyle)
        assertEquals(IconVisualStyle.MONOCHROME, secondUpdate.effectiveIconVisualStyle())
        assertTrue(secondUpdate.monochromeIcons)
        assertEquals(FolderCoverStyle.COVER_FIRST_APP, secondUpdate.folderCoverStyle)

        viewModel.updateSettings {
            it.copy(
                wallpaperStyle = WallpaperStyle.SOLAR_FLARE,
                iconVisualStyle = IconVisualStyle.ORIGINAL,
                monochromeIcons = false,
            )
        }
        advanceUntilIdle()
        val thirdUpdate = viewModel.uiState.value.settings
        assertEquals(WallpaperStyle.SOLAR_FLARE, thirdUpdate.wallpaperStyle)
        assertEquals(IconVisualStyle.ORIGINAL, thirdUpdate.effectiveIconVisualStyle())
        assertFalse(thirdUpdate.monochromeIcons)
    }

    @Test
    fun `wallpaperLabelRes maps all 12 curated presets and special wallpaper styles cleanly`() {
        assertEquals(12, WallpaperStyle.curatedPresets.size)
        val curatedResIds = WallpaperStyle.curatedPresets.map { wallpaperLabelRes(it) }
        assertTrue(curatedResIds.all { it != 0 })
        assertEquals(12, curatedResIds.toSet().size)
        WallpaperStyle.entries.forEach { style ->
            assertTrue("Expected valid label res for $style", wallpaperLabelRes(style) != 0)
        }
    }

    @Test
    fun `filterSettingsSections matches English and Indonesian keywords across all 8 sections`() {
        assertEquals(SettingsSection.entries, filterSettingsSections(""))
        assertEquals(SettingsSection.entries, filterSettingsSections("   "))
        assertEquals(8, SettingsSection.entries.size)
        assertTrue(SettingsSection.entries.all { it.jumpLabelRes != 0 })

        // English queries
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("wallpaper"))
        assertTrue(SettingsSection.GRID in filterSettingsSections("dock"))
        assertEquals(listOf(SettingsSection.ICONS), filterSettingsSections("liquid glass"))
        assertTrue(SettingsSection.GESTURES in filterSettingsSections("double tap"))
        assertTrue(SettingsSection.PRIVACY in filterSettingsSections("biometric"))
        assertTrue(SettingsSection.BACKUP in filterSettingsSections("snapshot"))
        assertTrue(SettingsSection.ADVANCED in filterSettingsSections("potato"))
        assertTrue(SettingsSection.ABOUT in filterSettingsSections("licenses"))

        // Indonesian queries
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("paralaks"))
        assertTrue(SettingsSection.GRID in filterSettingsSections("daftar fokus"))
        assertTrue(SettingsSection.ICONS in filterSettingsSections("monokrom"))
        assertTrue(SettingsSection.GESTURES in filterSettingsSections("ketuk dua kali"))
        assertTrue(SettingsSection.PRIVACY in filterSettingsSections("tersembunyi"))
        assertTrue(SettingsSection.BACKUP in filterSettingsSections("cadangan"))
        assertTrue(SettingsSection.ADVANCED in filterSettingsSections("baterai"))
        assertTrue(SettingsSection.ABOUT in filterSettingsSections("lisensi"))

        // Non-matching query returns empty list
        assertTrue(filterSettingsSections("nonexistent_xyz_setting").isEmpty())
    }

    @Test
    fun `live home preview hides dock in focus list and maps all summary labels cleanly`() {
        assertTrue(
            shouldShowPreviewDock(
                LauncherSettings(showDock = true, homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID),
            ),
        )
        assertFalse(
            shouldShowPreviewDock(
                LauncherSettings(showDock = false, homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID),
            ),
        )
        assertTrue(
            shouldShowPreviewDock(
                LauncherSettings(showDock = true, homeLayoutStyle = HomeLayoutStyle.THUMB_REACH),
            ),
        )
        assertFalse(
            shouldShowPreviewDock(
                LauncherSettings(showDock = true, homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST),
            ),
        )
        assertFalse(
            shouldShowPreviewDock(
                LauncherSettings(showDock = false, homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST),
            ),
        )

        assertFalse(
            shouldShowPreviewBottomSearchPill(
                LauncherSettings(homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID, showBottomSearchPill = false),
            ),
        )
        assertTrue(
            shouldShowPreviewBottomSearchPill(
                LauncherSettings(homeLayoutStyle = HomeLayoutStyle.CLASSIC_GRID, showBottomSearchPill = true),
            ),
        )
        assertTrue(
            shouldShowPreviewBottomSearchPill(
                LauncherSettings(homeLayoutStyle = HomeLayoutStyle.THUMB_REACH, showBottomSearchPill = false),
            ),
        )
        assertTrue(
            shouldShowPreviewBottomSearchPill(
                LauncherSettings(homeLayoutStyle = HomeLayoutStyle.FOCUS_LIST, showBottomSearchPill = false),
            ),
        )

        val layoutResIds = HomeLayoutStyle.entries.map { homeLayoutLabelRes(it) }
        assertEquals(HomeLayoutStyle.entries.size, layoutResIds.toSet().size)
        assertTrue(layoutResIds.all { it != 0 })

        val iconStyleResIds = IconVisualStyle.entries.map { iconVisualStyleLabelRes(it) }
        assertEquals(IconVisualStyle.entries.size, iconStyleResIds.toSet().size)
        assertTrue(iconStyleResIds.all { it != 0 })

        val folderStyleResIds = FolderCoverStyle.entries.map { folderCoverStyleLabelRes(it) }
        assertEquals(FolderCoverStyle.entries.size, folderStyleResIds.toSet().size)
        assertTrue(folderStyleResIds.all { it != 0 })
    }

    @Test
    fun `applyStylePreset updates settings cleanly across all presets and maps distinct labels`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val labelResIds = LauncherStylePreset.entries.map { stylePresetLabelRes(it) }
        assertEquals(5, LauncherStylePreset.entries.size)
        assertEquals(5, labelResIds.toSet().size)
        assertTrue(labelResIds.all { it != 0 })

        LauncherStylePreset.entries.forEach { preset ->
            viewModel.applyStylePreset(preset)
            advanceUntilIdle()
            val updated = viewModel.uiState.value.settings
            assertEquals("Expected matchingStylePreset() == $preset", preset, updated.matchingStylePreset())
            assertTrue(updated.showBottomSearchPill)
            assertTrue(updated.depthEffectEnabled)
            assertTrue(updated.wallpaperAdaptiveAccent)
        }

        viewModel.applyStylePreset(LauncherStylePreset.OBSIDIAN_MINIMAL)
        advanceUntilIdle()
        val obsidian = viewModel.uiState.value.settings
        assertEquals(WallpaperStyle.MIDNIGHT_AURORA, obsidian.wallpaperStyle)
        assertEquals(HomeLayoutStyle.THUMB_REACH, obsidian.homeLayoutStyle)
        assertEquals(IconVisualStyle.MONOCHROME, obsidian.effectiveIconVisualStyle())
        assertTrue(obsidian.monochromeIcons)
        assertEquals(FolderCoverStyle.COVER_FIRST_APP, obsidian.folderCoverStyle)
        assertEquals(ThemeMode.DARK, obsidian.themeMode)

        viewModel.applyStylePreset(LauncherStylePreset.DAYLIGHT_SILK)
        advanceUntilIdle()
        val daylight = viewModel.uiState.value.settings
        assertEquals(WallpaperStyle.PASTEL_SILK, daylight.wallpaperStyle)
        assertEquals(HomeLayoutStyle.CLASSIC_GRID, daylight.homeLayoutStyle)
        assertEquals(IconVisualStyle.ORIGINAL, daylight.effectiveIconVisualStyle())
        assertFalse(daylight.monochromeIcons)
        assertEquals(ThemeMode.LIGHT, daylight.themeMode)
    }

    @Test
    fun `filterSettingsSections indexes preset style theme and pinch gesture keywords in EN and ID`() {
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("preset"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("style"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("theme"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("quick style"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("gaya"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("tema"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("preset gaya"))
        assertTrue(SettingsSection.GESTURES in filterSettingsSections("pinch"))
        assertTrue(SettingsSection.GESTURES in filterSettingsSections("cubit"))
        assertTrue(SettingsSection.GESTURES in filterSettingsSections("guide"))
        assertTrue(SettingsSection.GESTURES in filterSettingsSections("panduan"))
        assertTrue(SettingsSection.APPEARANCE in filterSettingsSections("live wallpaper"))
    }

    @Test
    fun `refreshExternalState exposes systemWallpaperPreview on uiState`() = runTest(testDispatcher) {
        val expectedPreview = SystemWallpaperPreviewInfo(
            isLiveWallpaper = true,
            liveWallpaperLabel = "Aurora Waves",
            primaryColorArgb = 0xFF102030.toInt(),
            secondaryColorArgb = 0xFF203040.toInt(),
            tertiaryColorArgb = 0xFF304050.toInt(),
        )
        val gateway = TestWallpaperGateway(
            previewInfo = expectedPreview,
            dispatchers = auroraDispatchers,
        )
        val viewModel = createViewModel(wallpaperGateway = gateway)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(expectedPreview, viewModel.uiState.value.systemWallpaperPreview)

        val updatedPreview = SystemWallpaperPreviewInfo(
            isLiveWallpaper = false,
            liveWallpaperLabel = null,
            primaryColorArgb = 0xFFCCDDEE.toInt(),
        )
        gateway.previewInfo = updatedPreview
        viewModel.refreshExternalState(force = true)
        advanceUntilIdle()

        assertEquals(updatedPreview, viewModel.uiState.value.systemWallpaperPreview)
    }

    @Test
    fun `desktopLocked blocks grid, dock, tablet grid, snapshot restore, undo, and backup import`() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository(
            LauncherSettings(
                desktopLocked = true,
                gridPreset = GridPreset.GRID_4X6,
                dockSlots = 4,
                adaptiveTabletGrid = true,
            ),
        )
        val workspaceRepo = FakeWorkspaceRepository(
            WorkspaceSnapshot(
                pages = listOf(WorkspacePage(PageId(1L), 0, emptyList())),
                dockItems = emptyList(),
                gridSpec = GridSpec(columns = 5, rows = 5, dockSlots = 5),
            ),
        )
        val backupRepo = FakeBackupRepository()
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            workspaceRepo = workspaceRepo,
            backupRepo = backupRepo,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.changeGridPreset(
            newPreset = GridPreset.GRID_5X5,
            isTablet = false,
            noticeMessage = "Updated",
            lockedNotice = "Layout locked",
        )
        advanceUntilIdle()
        assertEquals(GridPreset.GRID_4X6, viewModel.uiState.value.settings.gridPreset)
        assertEquals("Layout locked", viewModel.uiState.value.statusBanner)
        assertFalse(viewModel.uiState.value.canUndoLastGridChange)

        viewModel.dismissBanner()
        viewModel.changeDockSlots(newSlots = 5, isTablet = false, lockedNotice = "Layout locked")
        advanceUntilIdle()
        assertEquals(4, viewModel.uiState.value.settings.dockSlots)
        assertEquals("Layout locked", viewModel.uiState.value.statusBanner)

        viewModel.dismissBanner()
        viewModel.changeAdaptiveTabletGrid(enabled = false, isTablet = true, lockedNotice = "Layout locked")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.adaptiveTabletGrid)
        assertEquals("Layout locked", viewModel.uiState.value.statusBanner)

        viewModel.dismissBanner()
        viewModel.restoreSnapshot(snapshotId = 1L, restoredNotice = "Restored", lockedNotice = "Layout locked")
        advanceUntilIdle()
        assertEquals(GridPreset.GRID_4X6, viewModel.uiState.value.settings.gridPreset)
        assertEquals("Layout locked", viewModel.uiState.value.statusBanner)

        viewModel.dismissBanner()
        viewModel.undoLatestSnapshot(restoredNotice = "Undone", lockedNotice = "Layout locked")
        advanceUntilIdle()
        assertEquals(GridPreset.GRID_4X6, viewModel.uiState.value.settings.gridPreset)
        assertEquals("Layout locked", viewModel.uiState.value.statusBanner)

        viewModel.dismissBanner()
        viewModel.importBackupRawJson(
            rawJson = """{"schemaVersion":1}""",
            passphrase = "secret",
            onSuccessFormat = { "Imported $it" },
            onErrorFormat = { "Failed: $it" },
            lockedNotice = "Layout locked",
        )
        advanceUntilIdle()
        assertNull(backupRepo.lastImportPassphrase)
        assertEquals("Layout locked", viewModel.uiState.value.statusBanner)
    }

    @Test
    fun `pendingExportPassphrase persists in ViewModel and clears upon consumption`() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        assertEquals("", viewModel.pendingExportPassphrase.value)
        viewModel.setPendingExportPassphrase("vault-pass-123")
        assertEquals("vault-pass-123", viewModel.pendingExportPassphrase.value)

        val consumed = viewModel.consumePendingExportPassphrase()
        assertEquals("vault-pass-123", consumed)
        assertEquals("", viewModel.pendingExportPassphrase.value)

        viewModel.setPendingExportPassphrase("   ")
        assertNull(viewModel.consumePendingExportPassphrase())
        assertEquals("", viewModel.pendingExportPassphrase.value)
    }

    @Test
    fun `default home status and reactive wallpaper color observer update uiState`() = runTest(testDispatcher) {
        val roleGateway = TestRoleGateway(defaultHome = false)
        val wallpaperGateway = TestWallpaperGateway(dispatchers = auroraDispatchers)
        val viewModel = createViewModel(
            wallpaperGateway = wallpaperGateway,
            roleGateway = roleGateway,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isDefaultHome)

        roleGateway.defaultHome = true
        viewModel.refreshExternalState(force = true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isDefaultHome)

        val subscription = viewModel.observeSystemWallpaperColors()
        val livePreview = SystemWallpaperPreviewInfo(
            isLiveWallpaper = true,
            liveWallpaperLabel = "Live Ocean",
            primaryColorArgb = 0xFFEEEFF0.toInt(),
            isLight = true,
        )
        wallpaperGateway.colorListener?.invoke(livePreview, true)
        advanceUntilIdle()

        assertEquals(livePreview, viewModel.uiState.value.systemWallpaperPreview)
        assertEquals(true, viewModel.uiState.value.systemWallpaperPreview.isLight)

        subscription.close()
        assertTrue(wallpaperGateway.colorListenerClosed)
    }

    @Test
    fun `enabling showSmartHeaderOnPage1 calls clearPage0TopRowForSmartHeader and moves row-0 items down`() = runTest(testDispatcher) {
        val page0 = PageId(1L)
        val page1 = PageId(2L)
        val row0Item = WorkspaceItem.App(
            id = ItemId(10L),
            placement = LeafPlacement.Desktop(page0, 0, 0),
            component = ComponentKey("app.top", "MainActivity", 0L),
        )
        val initialSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page0, 0, listOf(row0Item)),
                WorkspacePage(page1, 1, emptyList()),
            ),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val delegate = FakeWorkspaceRepository(initialSnapshot)
        var clearCalls = 0
        val capturedHeaderPages = mutableListOf<PageId?>()
        val workspaceSpy = object : WorkspaceRepository by delegate {
            override suspend fun clearPage0TopRowForSmartHeader(gridSpec: GridSpec, smartHeaderPageId: PageId?) {
                clearCalls++
                capturedHeaderPages.add(smartHeaderPageId)
                delegate.clearPage0TopRowForSmartHeader(gridSpec, smartHeaderPageId)
            }
        }
        val settingsRepo = FakeSettingsRepository(LauncherSettings(showSmartHeaderOnPage1 = false))
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            workspaceRepo = workspaceSpy,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setShowSmartHeaderOnPage1(enabled = true, isTablet = false)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.settings.showSmartHeaderOnPage1)
        assertTrue("Enabling showSmartHeaderOnPage1 must invoke clearPage0TopRowForSmartHeader", clearCalls >= 1)
        assertEquals(listOf<PageId?>(page0), capturedHeaderPages)
        val movedItem = delegate.current.value.pages.first { it.id == page0 }.items.single() as WorkspaceItem.App
        val placement = movedItem.placement as LeafPlacement.Desktop
        assertTrue("Row-0 item must be shifted to row >= 1, was ${placement.cellY}", placement.cellY >= 1)

        // When Page 0 is hidden, re-enabling Smart Glance targets Page 1 (first visible page).
        viewModel.setShowSmartHeaderOnPage1(enabled = false, isTablet = false)
        advanceUntilIdle()
        val page1Row0 = WorkspaceItem.App(
            id = ItemId(11L),
            placement = LeafPlacement.Desktop(page1, 2, 0),
            component = ComponentKey("app.top2", "MainActivity", 0L),
        )
        delegate.current.value = delegate.current.value.copy(
            pages = listOf(
                delegate.current.value.pages[0],
                WorkspacePage(page1, 1, listOf(page1Row0)),
            ),
        )
        settingsRepo.updateSettings { it.copy(hiddenPageIds = setOf(page0.value)) }
        advanceUntilIdle()

        viewModel.setShowSmartHeaderOnPage1(enabled = true, isTablet = false)
        advanceUntilIdle()

        assertEquals(page1, capturedHeaderPages.last())
        val movedPage1Item = delegate.current.value.pages.first { it.id == page1 }.items.single() as WorkspaceItem.App
        val p1Placement = movedPage1Item.placement as LeafPlacement.Desktop
        assertTrue("Row-0 item on first visible page1 must shift to row >= 1, was ${p1Placement.cellY}", p1Placement.cellY >= 1)
    }
}

