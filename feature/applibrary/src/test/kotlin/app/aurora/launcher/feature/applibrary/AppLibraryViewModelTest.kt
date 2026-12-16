package app.aurora.launcher.feature.applibrary

import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.repository.ProfileEnvironmentState
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ProfileBadge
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLibraryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testDispatchers = AuroraDispatchers(
        main = testDispatcher,
        io = testDispatcher,
        default = testDispatcher,
    )

    private val appA = AppEntry(
        key = ComponentKey("com.alpha", "Main", 0L),
        label = "Alpha Chat",
        sortKey = "alpha chat",
        libraryGroup = LibraryGroup.SOCIAL,
        isHidden = false,
    )
    private val appB = AppEntry(
        key = ComponentKey("com.beta", "Main", 0L),
        label = "Beta Game",
        sortKey = "beta game",
        libraryGroup = LibraryGroup.GAMES,
        isHidden = false,
    )
    private val hiddenApp = AppEntry(
        key = ComponentKey("com.hidden", "Main", 0L),
        label = "Secret Vault",
        sortKey = "secret vault",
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

    @Test
    fun `uiState filters out hidden apps and groups apps alphabetically`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA, appB, hiddenApp))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        assertTrue(viewModel.uiState.value.isLoading)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.visibleApps.size)
        assertTrue(state.visibleApps.none { it.isHidden })
        assertTrue(state.grouped.containsKey(LibraryGroup.SOCIAL))
        assertTrue(state.grouped.containsKey(LibraryGroup.GAMES))
        assertFalse(state.grouped.containsKey(LibraryGroup.UTILITIES))
    }

    @Test
    fun `setTabletViewport adjusts effective grid spec in workspace observation`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository(LauncherSettings(adaptiveTabletGrid = true))
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.workspacePages.collect()
        }
        viewModel.setTabletViewport(true)
        advanceUntilIdle()

        val pages = viewModel.workspacePages.value
        assertTrue(pages.isNotEmpty())
    }

    @Test
    fun `isPrivateSpaceLocked updates uiState and unlockPrivateSpace delegates to gateway`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isPrivateSpaceLocked)

        appCatalog.syncInstalledApps(listOf(appA), isPrivateSpaceLocked = true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isPrivateSpaceLocked)
        assertTrue(viewModel.unlockPrivateSpace())
        assertEquals(1, gateway.unlockPrivateSpaceCallCount)
    }

    @Test
    fun `work profile apps activate hasWorkProfile and quiet mode toggles workProfileQuietMode`() = runTest(testDispatcher) {
        val workApp = appA.copy(
            key = ComponentKey("com.work.app", "Main", 10L),
            profileBadge = ProfileBadge.WORK,
        )
        val appCatalog = FakeAppCatalogRepository(listOf(appA, workApp))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasWorkProfile)

        val success = viewModel.setWorkQuietMode(true)
        advanceUntilIdle()
        assertTrue(success)
        assertEquals(1, gateway.quietModeSettings.size)
        assertEquals(10L to true, gateway.quietModeSettings.first())
    }

    @Test
    fun `addAppToWorkspace fails when desktop is locked`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(desktopLocked = true) }
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var addResult: Boolean? = null
        viewModel.addAppToWorkspace(appA, isTablet = false) { ok ->
            addResult = ok
        }
        advanceUntilIdle()

        assertFalse(addResult == true)
    }

    @Test
    fun `profileEnvironment exposes paused work profile even with zero work apps and separates unlocked private space`() = runTest(testDispatcher) {
        val privateApp = appA.copy(
            key = ComponentKey("com.private.vault", "Main", 20L),
            label = "Private Notes",
            sortKey = "private notes",
            profileBadge = ProfileBadge.PRIVATE,
        )
        val appCatalog = FakeAppCatalogRepository(listOf(appA, privateApp))
        appCatalog.syncInstalledApps(
            installed = listOf(appA, privateApp),
            isPrivateSpaceLocked = false,
            profileEnvironment = ProfileEnvironmentState(
                hasWorkProfile = true,
                workProfileUserSerial = 10L,
                isWorkProfilePaused = true,
                hasPrivateSpace = true,
                privateSpaceUserSerial = 20L,
                isPrivateSpaceLocked = false,
            ),
        )
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasWorkProfile)
        assertTrue(state.isWorkProfilePaused)
        assertEquals(10L, state.workProfileUserSerial)
        assertTrue(state.hasPrivateSpace)
        assertFalse(state.isPrivateSpaceLocked)
        assertEquals(1, state.visibleApps.size)
        assertEquals(appA.key, state.visibleApps.first().key)
        assertEquals(1, state.privateSpaceApps.size)
        assertEquals(privateApp.key, state.privateSpaceApps.first().key)

        assertTrue(viewModel.lockPrivateSpace())
        assertEquals(1, gateway.lockPrivateSpaceCallCount)
        assertTrue(viewModel.setWorkProfileQuietMode(false))
        assertEquals(10L to false, gateway.quietModeSettings.first())
    }

    @Test
    fun `locking an app automatically enables biometricAppLockEnabled setting`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository(LauncherSettings(biometricAppLockEnabled = false))
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val availableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = true
        }
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = availableBiometric,
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        assertTrue(viewModel.setAppLocked(appA.key, true))
        advanceUntilIdle()

        assertTrue(settingsRepo.currentSettings.biometricAppLockEnabled)
    }

    @Test
    fun `contextualRecommended, iconOverrides, and shareApp work end-to-end in AppLibraryViewModel`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA, appB))
        val workspaceRepo = FakeWorkspaceRepository()
        val settingsRepo = FakeSettingsRepository()
        val gateway = FakeLauncherAppsGateway()
        val iconLoader = IconCacheAndLoader()

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            launcherAppsGateway = gateway,
            iconLoader = iconLoader,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val now = System.currentTimeMillis()
        appCatalog.recordAppLaunch(appB.key, now)
        advanceUntilIdle()
        assertEquals(listOf(appB.key, appA.key), viewModel.uiState.value.contextualRecommended.map { it.key })

        val spec = IconOverrideSpec(component = appA.key, iconPackPackage = "com.pack", drawableName = "ic_alpha")
        viewModel.setIconOverride(spec)
        advanceUntilIdle()
        assertEquals(spec, viewModel.uiState.value.iconOverrides[appA.key])

        viewModel.clearIconOverride(appA.key)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.iconOverrides.containsKey(appA.key))

        assertTrue(viewModel.shareApp(appA, "Check out Alpha Chat: https://play.google.com/store/apps/details?id=com.alpha"))
        assertEquals(listOf(appA.key to appA.label), gateway.sharedApps)
    }

    @Test
    fun `setSortOrder switches sortedApps between alphabetical, newest, and most used`() = runTest(testDispatcher) {
        val olderFrequent = appA.copy(
            label = "Zeta Mail",
            sortKey = "zeta mail",
            installTimeEpochMs = 1_000L,
            launchCount = 25,
        )
        val newestRare = appB.copy(
            label = "Beta Game",
            sortKey = "beta game",
            installTimeEpochMs = 5_000L,
            launchCount = 2,
        )
        val tieAlpha = AppEntry(
            key = ComponentKey("com.alpha.notes", "Main", 0L),
            label = "Alpha Notes",
            sortKey = "alpha notes",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
            installTimeEpochMs = 3_000L,
            launchCount = 25,
        )

        val viewModel = AppLibraryViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(olderFrequent, newestRare, tieAlpha)),
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(AppLibrarySortOrder.ALPHABETICAL, viewModel.uiState.value.sortOrder)
        assertEquals(
            listOf(tieAlpha.key, newestRare.key, olderFrequent.key),
            viewModel.uiState.value.sortedApps.map { it.key },
        )

        viewModel.setSortOrder(AppLibrarySortOrder.NEWEST)
        advanceUntilIdle()
        assertEquals(AppLibrarySortOrder.NEWEST, viewModel.uiState.value.sortOrder)
        assertEquals(
            listOf(newestRare.key, tieAlpha.key, olderFrequent.key),
            viewModel.uiState.value.sortedApps.map { it.key },
        )

        viewModel.setSortOrder(AppLibrarySortOrder.MOST_USED)
        advanceUntilIdle()
        assertEquals(AppLibrarySortOrder.MOST_USED, viewModel.uiState.value.sortOrder)
        assertEquals(
            listOf(tieAlpha.key, olderFrequent.key, newestRare.key),
            viewModel.uiState.value.sortedApps.map { it.key },
        )
    }

    @Test
    fun `setCustomAppLabel updates customAppLabels, re-buckets alphabetical sections, and matches filter`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(appA, appB))
        val settingsRepo = FakeSettingsRepository()
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = settingsRepo,
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setCustomAppLabel(appA.key, "  Zebra Messenger  ")
        advanceUntilIdle()

        val renamedState = viewModel.uiState.value
        assertEquals("Zebra Messenger", renamedState.settings.customAppLabels[appA.key.asCompactKey()])
        assertEquals("Zebra Messenger", renamedState.settings.effectiveAppLabel(appA))
        assertEquals(listOf("B", "Z"), renamedState.alphabeticalSections.map { it.first })

        viewModel.updateFilter("Zebra")
        advanceUntilIdle()
        assertEquals(listOf(appA.key), viewModel.uiState.value.visibleApps.map { it.key })

        viewModel.updateFilter("")
        viewModel.setCustomAppLabel(appA.key, null)
        advanceUntilIdle()

        val resetState = viewModel.uiState.value
        assertFalse(resetState.settings.customAppLabels.containsKey(appA.key.asCompactKey()))
        assertEquals(listOf("A", "B"), resetState.alphabeticalSections.map { it.first })
    }

    @Test
    fun `paused work apps surface isWorkProfilePaused and banner condition even when work list is non-empty`() = runTest(testDispatcher) {
        val pausedWorkApp = appA.copy(
            key = ComponentKey("com.work.docs", "Main", 10L),
            label = "Work Docs",
            sortKey = "work docs",
            profileBadge = ProfileBadge.WORK,
            isQuietModePaused = true,
        )
        val activeWorkApp = appB.copy(
            key = ComponentKey("com.work.mail", "Main", 10L),
            label = "Work Mail",
            sortKey = "work mail",
            profileBadge = ProfileBadge.WORK,
            isQuietModePaused = false,
        )
        val settingsRepo = FakeSettingsRepository(
            LauncherSettings(iconVisualStyle = IconVisualStyle.LIQUID_GLASS),
        )
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(appA, activeWorkApp, pausedWorkApp)),
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = settingsRepo,
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasWorkProfile)
        assertTrue(state.isWorkProfilePaused)
        assertEquals(IconVisualStyle.LIQUID_GLASS, state.settings.effectiveIconVisualStyle())
        assertTrue(shouldShowWorkProfilePausedBanner(selectedProfileTab = 1, isWorkProfilePaused = state.isWorkProfilePaused))
        assertFalse(shouldShowWorkProfilePausedBanner(selectedProfileTab = 0, isWorkProfilePaused = state.isWorkProfilePaused))
        assertFalse(shouldShowWorkProfilePausedBanner(selectedProfileTab = 1, isWorkProfilePaused = false))
    }

    @Test
    fun `locking private space clears privateSpaceApps while keeping hasPrivateSpace visible`() = runTest(testDispatcher) {
        val privateApp = appA.copy(
            key = ComponentKey("com.private.wallet", "Main", 20L),
            label = "Private Wallet",
            sortKey = "private wallet",
            profileBadge = ProfileBadge.PRIVATE,
        )
        val appCatalog = FakeAppCatalogRepository(listOf(appA, privateApp))
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasPrivateSpace)
        assertFalse(viewModel.uiState.value.isPrivateSpaceLocked)
        assertEquals(1, viewModel.uiState.value.privateSpaceApps.size)

        appCatalog.syncInstalledApps(listOf(appA, privateApp), isPrivateSpaceLocked = true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasPrivateSpace)
        assertTrue(viewModel.uiState.value.isPrivateSpaceLocked)
        assertTrue(viewModel.uiState.value.privateSpaceApps.isEmpty())
    }

    @Test
    fun `privateSpaceApps follow active sortOrder across alphabetical, newest, and most used`() = runTest(testDispatcher) {
        val privateZeta = AppEntry(
            key = ComponentKey("com.private.zeta", "Main", 20L),
            label = "Zeta Vault",
            sortKey = "zeta vault",
            libraryGroup = LibraryGroup.UTILITIES,
            profileBadge = ProfileBadge.PRIVATE,
            installTimeEpochMs = 1_000L,
            launchCount = 40,
        )
        val privateBeta = AppEntry(
            key = ComponentKey("com.private.beta", "Main", 20L),
            label = "Beta Bank",
            sortKey = "beta bank",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
            profileBadge = ProfileBadge.PRIVATE,
            installTimeEpochMs = 9_000L,
            launchCount = 3,
        )
        val privateAlpha = AppEntry(
            key = ComponentKey("com.private.alpha", "Main", 20L),
            label = "Alpha Docs",
            sortKey = "alpha docs",
            libraryGroup = LibraryGroup.PRODUCTIVITY_FINANCE,
            profileBadge = ProfileBadge.PRIVATE,
            installTimeEpochMs = 5_000L,
            launchCount = 40,
        )
        val appCatalog = FakeAppCatalogRepository(listOf(appA, privateZeta, privateBeta, privateAlpha))
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(
            listOf(privateAlpha.key, privateBeta.key, privateZeta.key),
            viewModel.uiState.value.privateSpaceApps.map { it.key },
        )

        viewModel.setSortOrder(AppLibrarySortOrder.NEWEST)
        advanceUntilIdle()
        assertEquals(
            listOf(privateBeta.key, privateAlpha.key, privateZeta.key),
            viewModel.uiState.value.privateSpaceApps.map { it.key },
        )

        viewModel.setSortOrder(AppLibrarySortOrder.MOST_USED)
        advanceUntilIdle()
        assertEquals(
            listOf(privateAlpha.key, privateZeta.key, privateBeta.key),
            viewModel.uiState.value.privateSpaceApps.map { it.key },
        )
    }

    @Test
    fun `private space apps are rejected when attempting to add to Home`() = runTest(testDispatcher) {
        val privateApp = AppEntry(
            key = ComponentKey("com.private.vault", "Main", 20L),
            label = "Private Vault",
            sortKey = "private vault",
            profileBadge = ProfileBadge.PRIVATE,
        )
        val workspaceRepo = FakeWorkspaceRepository()
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(appA, privateApp)),
            workspaceRepository = workspaceRepo,
            settingsRepository = FakeSettingsRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var homeResult: Boolean? = null
        viewModel.addAppToWorkspace(privateApp, isTablet = false) { homeResult = it }
        var pageResult: Boolean? = null
        viewModel.addAppToSpecificPage(privateApp, PageId(1L), isTablet = false) { pageResult = it }
        var newPageResult: Boolean? = null
        viewModel.addAppToNewPage(privateApp, isTablet = false) { newPageResult = it }
        advanceUntilIdle()

        assertEquals(false, homeResult)
        assertEquals(false, pageResult)
        assertEquals(false, newPageResult)
        assertTrue(workspaceRepo.addedAppsToHome.isEmpty())
    }

    @Test
    fun `setAppLocked prevents locking when biometric authentication is unavailable while permitting unlock`() = runTest(testDispatcher) {
        val preLocked = appB.copy(isLocked = true)
        val appCatalog = FakeAppCatalogRepository(listOf(appA, preLocked))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(biometricAppLockEnabled = false))
        val unavailableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = false
        }
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = appCatalog,
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = settingsRepo,
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = unavailableBiometric,
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        assertFalse(viewModel.setAppLocked(appA.key, true))
        advanceUntilIdle()
        assertFalse(appCatalog.allApps.first().first { it.key == appA.key }.isLocked)
        assertFalse(settingsRepo.currentSettings.biometricAppLockEnabled)

        assertTrue(viewModel.setAppLocked(preLocked.key, false))
        advanceUntilIdle()
        assertFalse(appCatalog.allApps.first().first { it.key == preLocked.key }.isLocked)
    }

    @Test
    fun `non-ASCII app labels bucket cleanly into # section for fast scrubber and filter debounces 60ms`() = runTest(testDispatcher) {
        val cjkApp = AppEntry(
            key = ComponentKey("com.tencent.mm", "Main", 0L),
            label = "微信",
            sortKey = "微信",
            libraryGroup = LibraryGroup.SOCIAL,
        )
        val cyrillicApp = AppEntry(
            key = ComponentKey("ru.yandex.search", "Main", 0L),
            label = "Яндекс",
            sortKey = "яндекс",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val numericApp = AppEntry(
            key = ComponentKey("com.agilebits.onepassword", "Main", 0L),
            label = "1Password",
            sortKey = "1password",
            libraryGroup = LibraryGroup.UTILITIES,
        )
        val accentedApp = AppEntry(
            key = ComponentKey("fr.ecole.app", "Main", 0L),
            label = "✨ École",
            sortKey = "ecole",
            libraryGroup = LibraryGroup.OTHER,
        )
        val viewModel = AppLibraryViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(cjkApp, cyrillicApp, numericApp, accentedApp, appA)),
            workspaceRepository = FakeWorkspaceRepository(),
            settingsRepository = FakeSettingsRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            iconLoader = IconCacheAndLoader(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
            dispatchers = testDispatchers,
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val sectionKeys = viewModel.uiState.value.alphabeticalSections.map { it.first }
        assertEquals(listOf("A", "E", "#"), sectionKeys)
        val hashBucket = viewModel.uiState.value.alphabeticalSections.first { it.first == "#" }.second
        assertEquals(setOf(cjkApp.key, cyrillicApp.key, numericApp.key), hashBucket.map { it.key }.toSet())

        val sectionIndexMap = buildAlphabeticalSectionIndexMap(viewModel.uiState.value.alphabeticalSections)
        assertEquals(sectionIndexMap["#"], resolveScrubberScrollIndex("#", sectionIndexMap))

        // Typing debounces 60ms before updating filtered apps; clearing to blank updates immediately.
        viewModel.updateFilter("Alpha")
        advanceTimeBy(30L)
        runCurrent()
        assertEquals("", viewModel.uiState.value.filterQuery)

        advanceTimeBy(40L)
        runCurrent()
        assertEquals("Alpha", viewModel.uiState.value.filterQuery)
        assertEquals(listOf(appA.key), viewModel.uiState.value.visibleApps.map { it.key })

        viewModel.updateFilter("")
        advanceTimeBy(1L)
        runCurrent()
        assertEquals("", viewModel.uiState.value.filterQuery)
        assertEquals(5, viewModel.uiState.value.visibleApps.size)
    }
}


