package app.aurora.launcher.feature.spotlight

import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.CalculationResult
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.ProfileBadge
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

        viewModel.setAppLocked(app1.key, true)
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
}

