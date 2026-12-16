package app.aurora.launcher.feature.spotlight

import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.CalculationResult
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContactSearchResult
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.SpotlightResults
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ContactSearchResult as PlatformContactSearchResult
import app.aurora.launcher.core.platform.ContactsAndSettingsSearchGateway
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.testing.FakeAppCatalogRepository
import app.aurora.launcher.core.testing.FakeLauncherAppsGateway
import app.aurora.launcher.core.testing.FakeSearchHistoryRepository
import app.aurora.launcher.core.testing.FakeSettingsRepository
import app.aurora.launcher.core.testing.FakeWorkspaceRepository
import kotlinx.coroutines.CompletableDeferred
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
class SpotlightViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val auroraDispatchers = AuroraDispatchers(
        main = testDispatcher,
        io = testDispatcher,
        default = testDispatcher,
    )

    private val app1 = AppEntry(
        key = ComponentKey("com.spotify.music", "MainActivity", 0L),
        label = "Spotify",
        sortKey = "spotify",
        libraryGroup = LibraryGroup.ENTERTAINMENT,
        isHidden = false,
    )
    private val app2 = AppEntry(
        key = ComponentKey("com.google.android.youtube", "MainActivity", 0L),
        label = "YouTube",
        sortKey = "youtube",
        libraryGroup = LibraryGroup.ENTERTAINMENT,
        isHidden = false,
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
    fun `searching queries filter apps by debounced query`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository()
        val searchHistory = FakeSearchHistoryRepository()
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.rawQuery)
        assertTrue(viewModel.uiState.value.results.matchingApps.isEmpty())

        viewModel.updateQuery("Spot")
        advanceTimeBy(100L)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Spot", state.rawQuery)
        assertEquals(1, state.results.matchingApps.size)
        assertEquals("Spotify", state.results.matchingApps.first().label)
    }

    @Test
    fun `recent search queries populate into uiState`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(saveSearchHistory = true))
        val searchHistory = FakeSearchHistoryRepository(listOf("Reddit", "Twitter"))
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.recentQueries.size)
        assertTrue(state.recentQueries.contains("Reddit"))
        assertTrue(state.recentQueries.contains("Twitter"))
    }

    @Test
    fun `addAppToWorkspace invokes workspaceRepository addAppToHome`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository()
        val searchHistory = FakeSearchHistoryRepository()
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var addResult: Boolean? = null
        viewModel.addAppToWorkspace(app1, isTablet = false) { result ->
            addResult = result
        }
        advanceUntilIdle()

        assertEquals(true, addResult)
    }

    @Test
    fun `openAppInfo delegates to launcherAppsGateway`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository()
        val searchHistory = FakeSearchHistoryRepository()
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        viewModel.openAppInfo(app1.key)
        assertEquals(1, launcherGateway.openedAppInfos.size)
        assertEquals(app1.key, launcherGateway.openedAppInfos.first())
    }

    @Test
    fun `uninstallApp delegates to launcherAppsGateway`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository()
        val searchHistory = FakeSearchHistoryRepository()
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        viewModel.uninstallApp(app1.key)
        assertEquals(1, launcherGateway.requestedUninstalls.size)
        assertEquals(app1.key, launcherGateway.requestedUninstalls.first())
    }

    @Test
    fun `setAppLocked and setAppHidden update appCatalogRepository and auto-enable biometric lock`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(biometricAppLockEnabled = false))
        val searchHistory = FakeSearchHistoryRepository()
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val availableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = true
        }
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = availableBiometric,
            iconPackGateway = IconPackGateway(),
        )

        assertTrue(viewModel.setAppLocked(app1.key, true))
        advanceUntilIdle()
        val lockedApp = appCatalog.allApps.first().first { it.key == app1.key }
        assertTrue(lockedApp.isLocked)
        assertTrue(settingsRepo.currentSettings.biometricAppLockEnabled)

        viewModel.setAppHidden(app1.key, true)
        advanceUntilIdle()
        val hiddenApp = appCatalog.allApps.first().first { it.key == app1.key }
        assertTrue(hiddenApp.isHidden)
    }

    @Test
    fun `addAppToWorkspace returns false when desktop is locked`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository()
        settingsRepo.updateSettings { it.copy(desktopLocked = true) }
        val searchHistory = FakeSearchHistoryRepository()
        val gateway = ContactsAndSettingsSearchGateway()
        val iconLoader = IconCacheAndLoader()
        val workspaceRepo = FakeWorkspaceRepository()
        val launcherGateway = FakeLauncherAppsGateway()

        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = gateway,
            iconLoader = iconLoader,
            dispatchers = auroraDispatchers,
            workspaceRepository = workspaceRepo,
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        var addSuccess: Boolean? = null
        viewModel.addAppToWorkspace(app1, isTablet = false) { success ->
            addSuccess = success
        }
        advanceUntilIdle()

        assertEquals(false, addSuccess)
    }

    @Test
    fun `refreshPermissions immediately refreshes contacts search results`() = runTest(testDispatcher) {
        var granted = false
        val fakeContactsGateway = object : ContactsAndSettingsSearchGateway() {
            override fun isContactsPermissionDeclaredInPackage(): Boolean = true
            override fun hasContactsPermission(): Boolean = granted
            override suspend fun searchContacts(query: String, limit: Int): List<PlatformContactSearchResult> {
                return if (granted && query.contains("ali", ignoreCase = true)) {
                    listOf(PlatformContactSearchResult(1L, "Alice", "content://contacts/1"))
                } else {
                    emptyList()
                }
            }
        }

        val appCatalog = FakeAppCatalogRepository(listOf(app1))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(includeContactsInSearch = true))
        val searchHistory = FakeSearchHistoryRepository()
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = searchHistory,
            contactsAndSettingsGateway = fakeContactsGateway,
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        viewModel.updateQuery("Alice")
        advanceTimeBy(100L)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasContactsPermission)
        assertTrue(viewModel.uiState.value.results.matchingContacts.isEmpty())

        granted = true
        viewModel.refreshPermissions()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasContactsPermission)
        assertEquals(1, viewModel.uiState.value.results.matchingContacts.size)
        assertEquals("Alice", viewModel.uiState.value.results.matchingContacts.first().displayName)
    }

    @Test
    fun `quick settings results carry human-readable titles instead of raw ids`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(includeSettingsInSearch = true))
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        viewModel.updateQuery("wifi settings")
        advanceTimeBy(100L)
        advanceUntilIdle()

        val settingsMatches = viewModel.uiState.value.results.matchingSettings
        assertTrue(settingsMatches.isNotEmpty())
        assertEquals("wifi", settingsMatches.first().id)
        assertEquals("Wi-Fi & Internet", settingsMatches.first().title)
    }

    @Test
    fun `refreshShortcuts populates matchingShortcuts and v2 actions work in SpotlightViewModel`() = runTest(testDispatcher) {
        val shortcut = AppShortcutItem(
            id = "liked_songs",
            packageName = app1.key.packageName,
            userSerial = 0L,
            shortLabel = "Liked Songs",
            longLabel = "Play Liked Songs",
            isDynamic = true,
        )
        val launcherGateway = FakeLauncherAppsGateway(
            stubShortcutsByPackage = mapOf(app1.key.packageName to listOf(shortcut)),
        )
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = FakeSettingsRepository(),
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.refreshShortcuts()
        viewModel.updateQuery("liked")
        advanceTimeBy(100L)
        advanceUntilIdle()

        val shortcutMatches = viewModel.uiState.value.results.matchingShortcuts
        assertEquals(1, shortcutMatches.size)
        assertEquals("liked_songs", shortcutMatches.first().shortcut.id)
        assertEquals("Spotify", shortcutMatches.first().appLabel)

        viewModel.launchShortcut(shortcut)
        assertEquals(1, launcherGateway.launchedShortcuts.size)
        assertEquals(Triple(app1.key.packageName, "liked_songs", 0L), launcherGateway.launchedShortcuts.first())

        val now = System.currentTimeMillis()
        appCatalog.recordAppLaunch(app2.key, now)
        advanceUntilIdle()
        assertEquals(listOf(app2.key, app1.key), viewModel.uiState.value.contextualRecommended.map { it.key })

        val spec = IconOverrideSpec(component = app1.key, customImagePath = "/tmp/spot.png")
        viewModel.setIconOverride(spec)
        advanceUntilIdle()
        assertEquals(spec, viewModel.uiState.value.iconOverrides[app1.key])

        viewModel.clearIconOverride(app1.key)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.iconOverrides.containsKey(app1.key))

        assertTrue(viewModel.shareApp(app1, "Check out Spotify: https://play.google.com/store/apps/details?id=com.spotify.music"))
        assertEquals(listOf(app1.key to app1.label), launcherGateway.sharedApps)
    }

    @Test
    fun `setCustomAppLabel persists custom label and matches Spotlight search query`() = runTest(testDispatcher) {
        val appCatalog = FakeAppCatalogRepository(listOf(app1, app2))
        val settingsRepo = FakeSettingsRepository()
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setCustomAppLabel(app1.key, "  Music Hub  ")
        advanceUntilIdle()

        assertEquals("Music Hub", viewModel.uiState.value.settings.customAppLabels[app1.key.asCompactKey()])
        assertEquals("Music Hub", viewModel.uiState.value.settings.effectiveAppLabel(app1))

        viewModel.updateQuery("Music Hub")
        advanceTimeBy(100L)
        advanceUntilIdle()

        val matches = viewModel.uiState.value.results.matchingApps
        assertEquals(1, matches.size)
        assertEquals(app1.key, matches.first().key)

        viewModel.setCustomAppLabel(app1.key, null)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.customAppLabels.containsKey(app1.key.asCompactKey()))
    }

    @Test
    fun `computeSpotlightLayoutMetrics adapts sheet width and suggested grid for compact landscape`() {
        val portrait = computeSpotlightLayoutMetrics(screenWidthDp = 411, screenHeightDp = 915)
        assertFalse(portrait.isCompactLandscape)
        assertEquals(560, portrait.maxSheetWidthDp)
        assertEquals(4, portrait.suggestedColumns)

        val landscape = computeSpotlightLayoutMetrics(screenWidthDp = 915, screenHeightDp = 411)
        assertTrue(landscape.isCompactLandscape)
        assertEquals(640, landscape.maxSheetWidthDp)
        assertEquals(6, landscape.suggestedColumns)
        assertEquals(44, landscape.maxSuggestedIconDp)

        val tablet = computeSpotlightLayoutMetrics(screenWidthDp = 1280, screenHeightDp = 800)
        assertFalse(tablet.isCompactLandscape)
        assertEquals(580, tablet.maxSheetWidthDp)
        assertEquals(4, tablet.suggestedColumns)
        assertEquals(64, tablet.maxSuggestedIconDp)
    }

    @Test
    fun `rapid sequential query updates settle on latest query without reverting`() = runTest(testDispatcher) {
        val shopApp = AppEntry(
            key = ComponentKey("com.shopee.id", "MainActivity", 0L),
            label = "Shopee",
            sortKey = "shopee",
            libraryGroup = LibraryGroup.SHOPPING,
            isHidden = false,
        )
        val viewModel = SpotlightViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(app1, app2, shopApp)),
            settingsRepository = FakeSettingsRepository(),
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.updateQuery("s")
        viewModel.updateQuery("sh")
        viewModel.updateQuery("sho")
        advanceTimeBy(100L)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("sho", state.rawQuery)
        assertEquals("sho", state.results.query)
        assertEquals(listOf(shopApp.key), state.results.matchingApps.map { it.key })
    }

    @Test
    fun `formatCalculationCardSubtitle cleanly strips redundant result suffix for unit conversions and arithmetic`() {
        val unitCalc = CalculationResult(
            query = "100 km to mi",
            result = "62.1371 mi",
            formattedDisplay = "100 km = 62.1371 mi",
        )
        assertEquals("100 km =", formatCalculationCardSubtitle(unitCalc))

        val mathCalc = CalculationResult(
            query = "24 * 7",
            result = "168",
            formattedDisplay = "24 * 7 = 168",
        )
        assertEquals("24 * 7 =", formatCalculationCardSubtitle(mathCalc))

        val fallbackCalc = CalculationResult(
            query = "  50%  ",
            result = "0.5",
            formattedDisplay = "50%",
        )
        assertEquals("50%", formatCalculationCardSubtitle(fallbackCalc))
    }

    @Test
    fun `clearing query immediately restores suggestions and refreshShortcuts deduplicates safely`() = runTest(testDispatcher) {
        val dupShortcut = AppShortcutItem(
            id = "compose",
            packageName = app1.key.packageName,
            userSerial = 0L,
            shortLabel = "New Playlist",
            longLabel = "Create New Playlist",
            isDynamic = true,
        )
        val launcherGateway = FakeLauncherAppsGateway(
            stubShortcutsByPackage = mapOf(app1.key.packageName to listOf(dupShortcut, dupShortcut)),
        )
        val viewModel = SpotlightViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(app1, app2)),
            settingsRepository = FakeSettingsRepository(
                LauncherSettings(iconVisualStyle = IconVisualStyle.LIQUID_GLASS),
            ),
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(IconVisualStyle.LIQUID_GLASS, viewModel.uiState.value.settings.effectiveIconVisualStyle())

        viewModel.refreshShortcuts()
        viewModel.updateQuery("playlist")
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.results.matchingShortcuts.size)

        // Clearing query to blank should emit immediately without waiting for 90ms debounce
        viewModel.updateQuery("")
        advanceTimeBy(1L)
        assertEquals("", viewModel.uiState.value.results.query)
        assertEquals(2, viewModel.uiState.value.results.suggestedApps.size)
    }

    @Test
    fun `contextualRecommended fills balanced 8-app grid with zero or one launch and excludes hidden or private apps`() = runTest(testDispatcher) {
        val catalog = (1..10).map { idx ->
            val label = "App ${('A' + idx - 1)}"
            AppEntry(
                key = ComponentKey("com.sample.app$idx", "MainActivity", 0L),
                label = label,
                sortKey = label.lowercase(),
                libraryGroup = LibraryGroup.UTILITIES,
            )
        } + listOf(
            AppEntry(
                key = ComponentKey("com.sample.hidden", "MainActivity", 0L),
                label = "Hidden",
                sortKey = "a_hidden",
                isHidden = true,
            ),
            AppEntry(
                key = ComponentKey("com.sample.private", "MainActivity", 20L),
                label = "Private",
                sortKey = "a_private",
                profileBadge = ProfileBadge.PRIVATE,
            ),
        )
        val appCatalog = FakeAppCatalogRepository(catalog)
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = FakeSettingsRepository(),
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Zero launches -> full 8-app balanced grid, excluding hidden and private apps
        val initialRecs = viewModel.uiState.value.contextualRecommended
        assertEquals(8, initialRecs.size)
        assertTrue(initialRecs.none { it.isHidden || it.profileBadge == ProfileBadge.PRIVATE })
        assertEquals(8, selectBalancedRecommendationGrid(initialRecs, columns = 4).size)
        assertEquals(6, selectBalancedRecommendationGrid(initialRecs, columns = 6).size)

        // Single launch -> launched app ranks #1, still topped up to full 8-app grid
        val target = catalog[9] // App J
        appCatalog.recordAppLaunch(target.key, System.currentTimeMillis())
        advanceUntilIdle()

        val afterOneLaunch = viewModel.uiState.value.contextualRecommended
        assertEquals(8, afterOneLaunch.size)
        assertEquals(target.key, afterOneLaunch.first().key)
        assertEquals(8, selectBalancedRecommendationGrid(afterOneLaunch, columns = 4).size)

        // Fewer than 8 eligible apps (e.g. 5) trims to clean 4-app row so there is no lonely 1-icon row
        assertEquals(4, selectBalancedRecommendationGrid(catalog.take(5), columns = 4).size)
        assertEquals(3, selectBalancedRecommendationGrid(catalog.take(3), columns = 4).size)
    }

    @Test
    fun `shouldAnchorSpotlightBottom enables bottom anchoring only when pill is enabled outside compact landscape`() {
        assertTrue(shouldAnchorSpotlightBottom(showBottomSearchPill = true, isCompactLandscape = false))
        assertFalse(shouldAnchorSpotlightBottom(showBottomSearchPill = false, isCompactLandscape = false))
        assertFalse(shouldAnchorSpotlightBottom(showBottomSearchPill = true, isCompactLandscape = true))
        assertFalse(shouldAnchorSpotlightBottom(showBottomSearchPill = false, isCompactLandscape = true))
    }

    @Test
    fun `shouldDismissSpotlightSwipeDown checks vertical threshold accurately`() {
        assertFalse(shouldDismissSpotlightSwipeDown(dragOffsetPx = -10f, thresholdPx = 72f))
        assertFalse(shouldDismissSpotlightSwipeDown(dragOffsetPx = 71.9f, thresholdPx = 72f))
        assertTrue(shouldDismissSpotlightSwipeDown(dragOffsetPx = 72f, thresholdPx = 72f))
        assertTrue(shouldDismissSpotlightSwipeDown(dragOffsetPx = 120f, thresholdPx = 72f))
    }

    @Test
    fun `locking Private Space immediately purges cached Private Space shortcuts without waiting for 60s TTL`() = runTest(testDispatcher) {
        val privateApp = AppEntry(
            key = ComponentKey("com.private.vault", "MainActivity", 20L),
            label = "Private Vault",
            sortKey = "private vault",
            libraryGroup = LibraryGroup.UTILITIES,
            profileBadge = ProfileBadge.PRIVATE,
        )
        val personalShortcut = AppShortcutItem(
            id = "play_personal",
            packageName = app1.key.packageName,
            userSerial = 0L,
            shortLabel = "Secret Playlist",
            longLabel = "Play Secret Playlist",
            isDynamic = true,
        )
        val privateShortcut = AppShortcutItem(
            id = "open_vault",
            packageName = privateApp.key.packageName,
            userSerial = 20L,
            shortLabel = "Secret Note",
            longLabel = "Open Secret Note",
            isDynamic = true,
        )
        val launcherGateway = FakeLauncherAppsGateway(
            stubShortcutsByPackage = mapOf(
                app1.key.packageName to listOf(personalShortcut),
                privateApp.key.packageName to listOf(privateShortcut),
            ),
        )
        val appCatalog = FakeAppCatalogRepository(listOf(app1, privateApp))
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = FakeSettingsRepository(),
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = launcherGateway,
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.refreshShortcuts()
        viewModel.updateQuery("secret")
        advanceTimeBy(100L)
        advanceUntilIdle()

        assertEquals(
            setOf("play_personal", "open_vault"),
            viewModel.uiState.value.results.matchingShortcuts.map { it.shortcut.id }.toSet(),
        )

        // Lock Private Space — private shortcuts must vanish immediately without waiting 60s
        appCatalog.syncInstalledApps(listOf(app1), isPrivateSpaceLocked = true)
        advanceUntilIdle()

        assertEquals(
            listOf("play_personal"),
            viewModel.uiState.value.results.matchingShortcuts.map { it.shortcut.id },
        )
    }

    @Test
    fun `resolveImmediateResults computes exact match before 90ms debounce settles and handles settings, contacts, and web fallback`() = runTest(testDispatcher) {
        val calendar = AppEntry(
            key = ComponentKey("com.google.android.calendar", "Main", 0L),
            label = "Calendar",
            sortKey = "calendar",
        )
        val chrome = AppEntry(
            key = ComponentKey("com.android.chrome", "Main", 0L),
            label = "Chrome",
            sortKey = "chrome",
        )
        val appCatalog = FakeAppCatalogRepository(listOf(calendar, chrome))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(includeSettingsInSearch = true))
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // First query settles on Calendar ("c" -> Calendar comes before Chrome alphabetically)
        viewModel.updateQuery("c")
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(calendar.key, viewModel.uiState.value.results.matchingApps.first().key)

        // User rapidly types "chr" and hits Enter in <90ms — uiState.results is still stale ("c")
        viewModel.updateQuery("chr")
        advanceTimeBy(20L)
        assertEquals("c", viewModel.uiState.value.results.query)

        val immediateChrome = viewModel.resolveImmediateResults("chr")
        val chromeAction = resolveSpotlightEnterAction("chr", immediateChrome)
        assertEquals(SpotlightEnterAction.LaunchApp(chrome), chromeAction)

        // Quick setting Enter match before debounce
        val immediateWifi = viewModel.resolveImmediateResults("wifi")
        val wifiAction = resolveSpotlightEnterAction("wifi", immediateWifi)
        assertTrue(wifiAction is SpotlightEnterAction.OpenSetting)
        assertEquals("wifi", (wifiAction as SpotlightEnterAction.OpenSetting).action.id)

        // Zero-match falls back cleanly to web search
        val immediateWeb = viewModel.resolveImmediateResults("weather tomorrow")
        assertEquals(
            SpotlightEnterAction.SearchWeb("weather tomorrow"),
            resolveSpotlightEnterAction("weather tomorrow", immediateWeb),
        )

        // Contact Enter match when contact is present and no app/shortcut/setting matched
        val contact = ContactSearchResult(99L, "Alice Tan", "content://contacts/99")
        val contactResults = SpotlightResults(
            query = "0812",
            suggestedApps = emptyList(),
            matchingApps = emptyList(),
            matchingSettings = emptyList(),
            matchingContacts = listOf(contact),
        )
        assertEquals(
            SpotlightEnterAction.OpenContact(contact),
            resolveSpotlightEnterAction("0812", contactResults),
        )
    }

    @Test
    fun `slow Contacts ContentProvider never blocks local app results and preserves phone or nickname matches`() = runTest(testDispatcher) {
        val contactsGate = CompletableDeferred<Unit>()
        val fakeContactsGateway = object : ContactsAndSettingsSearchGateway() {
            override fun isContactsPermissionDeclaredInPackage(): Boolean = true
            override fun hasContactsPermission(): Boolean = true
            override suspend fun searchContacts(query: String, limit: Int): List<PlatformContactSearchResult> {
                contactsGate.await()
                return listOf(
                    PlatformContactSearchResult(7L, "Budi Santoso", "content://contacts/7"),
                )
            }
        }
        val viewModel = SpotlightViewModel(
            appCatalogRepository = FakeAppCatalogRepository(listOf(app1, app2)),
            settingsRepository = FakeSettingsRepository(LauncherSettings(includeContactsInSearch = true)),
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = fakeContactsGateway,
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = BiometricAuthGateway(),
            iconPackGateway = IconPackGateway(),
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Search by nickname / phone number while Contacts provider is stalled
        viewModel.updateQuery("Spot")
        advanceTimeBy(100L)
        runCurrent()
        // Local app match MUST arrive immediately while contactsGate is still suspended!
        assertEquals(listOf(app1.key), viewModel.uiState.value.results.matchingApps.map { it.key })
        assertTrue(viewModel.uiState.value.results.matchingContacts.isEmpty())

        // Once Contacts provider resolves (even for a non-displayName phone/nickname hit), contact merges in
        contactsGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.results.matchingContacts.size)
        assertEquals("Budi Santoso", viewModel.uiState.value.results.matchingContacts.first().displayName)
    }

    @Test
    fun `setAppLocked blocks locking when biometric authentication is unavailable while still allowing unlock`() = runTest(testDispatcher) {
        val preLockedApp = app2.copy(isLocked = true)
        val appCatalog = FakeAppCatalogRepository(listOf(app1, preLockedApp))
        val settingsRepo = FakeSettingsRepository(LauncherSettings(biometricAppLockEnabled = false))
        val unavailableBiometric = object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = false
        }
        val viewModel = SpotlightViewModel(
            appCatalogRepository = appCatalog,
            settingsRepository = settingsRepo,
            searchHistoryRepository = FakeSearchHistoryRepository(),
            contactsAndSettingsGateway = ContactsAndSettingsSearchGateway(),
            iconLoader = IconCacheAndLoader(),
            dispatchers = auroraDispatchers,
            workspaceRepository = FakeWorkspaceRepository(),
            launcherAppsGateway = FakeLauncherAppsGateway(),
            biometricAuthGateway = unavailableBiometric,
            iconPackGateway = IconPackGateway(),
        )

        assertFalse(viewModel.setAppLocked(app1.key, true))
        advanceUntilIdle()
        assertFalse(appCatalog.allApps.first().first { it.key == app1.key }.isLocked)
        assertFalse(settingsRepo.currentSettings.biometricAppLockEnabled)

        assertTrue(viewModel.setAppLocked(preLockedApp.key, false))
        advanceUntilIdle()
        assertFalse(appCatalog.allApps.first().first { it.key == preLockedApp.key }.isLocked)
    }

    @Test
    fun `resolveEffectiveSpotlightAnchorBottom uses anchorBottomHint on frame 1 and mergeSpotlightInitialQuery keeps fast keystrokes`() {
        assertTrue(
            resolveEffectiveSpotlightAnchorBottom(
                settingsLoaded = false,
                showBottomSearchPill = false,
                anchorBottomHint = true,
                isCompactLandscape = false,
            ),
        )
        assertFalse(
            resolveEffectiveSpotlightAnchorBottom(
                settingsLoaded = false,
                showBottomSearchPill = false,
                anchorBottomHint = true,
                isCompactLandscape = true,
            ),
        )
        assertFalse(
            resolveEffectiveSpotlightAnchorBottom(
                settingsLoaded = true,
                showBottomSearchPill = false,
                anchorBottomHint = true,
                isCompactLandscape = false,
            ),
        )

        // Rapid physical typing "g" then "m" before Spotlight takes focus appends cleanly
        assertEquals("gm", mergeSpotlightInitialQuery(currentQuery = "g", previousInitialQuery = "g", newInitialQuery = "m"))
        // User already typed ahead in Spotlight: do not overwrite back to initialQuery
        assertEquals("gm", mergeSpotlightInitialQuery(currentQuery = "gm", previousInitialQuery = "", newInitialQuery = "g"))
        // Cumulative external update expands cleanly
        assertEquals("gma", mergeSpotlightInitialQuery(currentQuery = "gm", previousInitialQuery = "g", newInitialQuery = "gma"))
    }
}

