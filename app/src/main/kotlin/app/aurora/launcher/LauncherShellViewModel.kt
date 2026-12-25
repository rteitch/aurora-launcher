package app.aurora.launcher

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.ProfileEnvironmentState
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.data.usecase.LaunchAppResult
import app.aurora.launcher.core.data.usecase.LaunchAppUseCase
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.clearProceduralWallpaperCaches
import app.aurora.launcher.core.designsystem.evictWallpaperBitmapCache
import app.aurora.launcher.feature.widgets.evictWidgetPhotoBitmapCache
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.CatalogInvalidationEvent
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.CountdownWidgetConfig
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PhotoWidgetConfig
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.QuickNoteItem
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.ShellOverlay
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ControlPanelGateway
import app.aurora.launcher.core.platform.DefaultAppResolver
import app.aurora.launcher.core.platform.HardwareEnvironmentSignals
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.LauncherAppsGateway
import app.aurora.launcher.core.platform.NotificationBadgeGateway
import app.aurora.launcher.core.platform.NotificationBadgeStore
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.platform.SystemWallpaperPreviewInfo
import app.aurora.launcher.core.platform.WallpaperGateway
import app.aurora.launcher.feature.settings.SettingsSection
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class BiometricPromptRequest(
    val target: LaunchTarget,
    val title: String,
    val subtitle: String,
)

data class ShellUiState(
    val isReady: Boolean = false,
    val settings: LauncherSettings = LauncherSettings(),
    val glassTier: GlassTier = GlassTier.TIER_C_SOLID,
    val isDefaultHome: Boolean = false,
    val isDefaultHomeResolved: Boolean = false,
    val overlay: ShellOverlay = ShellOverlay.None,
    val preferredWidgetPageId: PageId? = null,
    val workspace: WorkspaceSnapshot? = null,
    val catalogByKey: Map<ComponentKey, AppEntry> = emptyMap(),
    val badgeCounts: Map<String, Int> = emptyMap(),
    val badgeRevokedNoticePending: Boolean = false,
    val homeButtonSignal: Int = 0,
    val snackbarMessage: String? = null,
    val systemWallpaperIsLight: Boolean? = null,
    val systemWallpaperPreview: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
    val isCustomWallpaperAvailable: Boolean = false,
    val isBiometricAvailable: Boolean = true,
    val iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    val settingsInitialSection: SettingsSection? = null,
    val suggestedApps: List<AppEntry> = emptyList(),
) {
    val hasSystemAppWidgets: Boolean
        get() = workspaceHasSystemAppWidgets(workspace)

    fun folderUnreadCount(folder: WorkspaceItem.Folder): Int {
        if (!settings.notificationBadgesEnabled) return 0
        return folder.children
            .asSequence()
            .filter { catalogByKey[it.component]?.isHidden != true }
            .map { it.component.packageName }
            .distinct()
            .sumOf { badgeCounts[it] ?: 0 }
    }
}

@Singleton
open class FocusTimerPrefsCleaner private constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") testMarker: Boolean,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, false)

    constructor() : this(null, true)

    open fun clearWidgetTimer(widgetId: Int) {
        if (!AuroraBuiltInWidget.isBuiltInId(AppWidgetId(widgetId))) return
        val ctx = context ?: return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val prefix = "timer_${widgetId}_"
            val keysToRemove = prefs.all.keys.filter { it.startsWith(prefix) }
            if (keysToRemove.isNotEmpty()) {
                val editor = prefs.edit()
                keysToRemove.forEach(editor::remove)
                editor.apply()
            }
        }
    }

    companion object {
        const val PREFS_NAME = "aurora_focus_timers"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LauncherShellViewModel @Inject constructor(
    private val settingsRepository: LauncherSettingsRepository,
    private val appCatalogRepository: AppCatalogRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val launcherAppsGateway: LauncherAppsGateway,
    private val wallpaperGateway: WallpaperGateway,
    private val roleGateway: RoleGateway,
    private val defaultAppResolver: DefaultAppResolver = DefaultAppResolver(),
    private val launchAppUseCaseProvider: Lazy<LaunchAppUseCase>,
    private val badgeStore: NotificationBadgeStore,
    private val badgeGateway: NotificationBadgeGateway,
    private val widgetHostManagerProvider: Lazy<AppWidgetHostManager>,
    val iconLoader: IconCacheAndLoader,
    private val iconPackGatewayProvider: Lazy<IconPackGateway>,
    private val controlPanelGatewayProvider: Lazy<ControlPanelGateway>,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
    private val biometricAuthGatewayProvider: Lazy<BiometricAuthGateway> = Lazy {
        object : BiometricAuthGateway() {
            override fun isAuthenticationAvailable(): Boolean = true
        }
    },
    private val focusTimerPrefsCleaner: FocusTimerPrefsCleaner = FocusTimerPrefsCleaner(),
) : ViewModel() {

    @Volatile
    private var widgetHostInitialized: Boolean = false

    val widgetHostManager: AppWidgetHostManager
        get() {
            widgetHostInitialized = true
            return widgetHostManagerProvider.get()
        }

    val iconPackGateway: IconPackGateway
        get() = iconPackGatewayProvider.get()

    companion object {
        private const val RESUME_PROBE_DEBOUNCE_MS = 500L
        private const val STARTUP_CATALOG_SYNC_DELAY_MS = 450L
        private const val MAX_SUGGESTED_APPS = 12
        private const val MAX_QUICK_NOTES = 50
    }

    private data class PlatformProbeSnapshot(
        val envSignals: HardwareEnvironmentSignals,
        val systemWallpaperIsLight: Boolean?,
        val systemWallpaperPreview: SystemWallpaperPreviewInfo,
        val isDefaultHome: Boolean,
        val isCustomWallpaperAvailable: Boolean,
        val isBiometricAvailable: Boolean,
    )

    internal var monotonicClockMs: () -> Long = { System.nanoTime() / 1_000_000L }
    private val cachedIsLowRamDevice: Boolean = iconLoader.isLowRamDevice
    private var lastResumeProbeMs: Long = Long.MIN_VALUE
    private var resumeProbeJob: Job? = null
    private var wallpaperColorSubscription: AutoCloseable? = null
    private var privateSpacePurgedSinceUnlock: Boolean = false

    private val isTabletFlow = MutableStateFlow(false)
    private val overlayFlow = MutableStateFlow<ShellOverlay>(ShellOverlay.None)
    private val widgetPageFlow = MutableStateFlow<PageId?>(null)
    private val envSignalsFlow = MutableStateFlow(
        HardwareEnvironmentSignals(
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = cachedIsLowRamDevice,
            isPowerSaveMode = false,
            isLiveWallpaperActive = false,
            systemReduceMotionEnabled = false,
        ),
    )
    private val systemWallpaperIsLightFlow = MutableStateFlow<Boolean?>(null)
    private val systemWallpaperPreviewFlow = MutableStateFlow(SystemWallpaperPreviewInfo())
    private val defaultHomeStateFlow = MutableStateFlow(false to false)
    private val customWallpaperAvailableFlow = MutableStateFlow(false)
    private val biometricAvailableFlow = MutableStateFlow(true)
    private val homeSignalFlow = MutableStateFlow(0)
    private val snackbarFlow = MutableStateFlow<String?>(null)
    private val settingsInitialSectionFlow = MutableStateFlow<SettingsSection?>(null)
    private val workspaceSyncMutex = Mutex()
    private val _biometricPromptFlow = MutableStateFlow<BiometricPromptRequest?>(null)
    val biometricPromptFlow: StateFlow<BiometricPromptRequest?> = _biometricPromptFlow.asStateFlow()

    private val gridSpecFlow = combine(
        settingsRepository.settings,
        isTabletFlow,
    ) { settings, isTablet ->
        settings.effectiveGridSpec(isTablet)
    }.distinctUntilChanged()

    private val workspaceFlow = gridSpecFlow.flatMapLatest { spec ->
        workspaceRepository.observeWorkspace(MutableStateFlow(spec))
    }

    private val catalogByKeyFlow = appCatalogRepository.allApps
        .map { apps -> apps.associateBy { it.key } }
        .distinctUntilChanged()
        .flowOn(dispatchers.default)

    private val sharedContextualRecommendedApps = appCatalogRepository.contextualRecommendedApps
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1,
        )

    private val suggestedAppsFlow = combine(
        sharedContextualRecommendedApps,
        appCatalogRepository.frequentlyUsedApps,
        appCatalogRepository.allApps,
    ) { recommended, frequent, all ->
        buildList(MAX_SUGGESTED_APPS) {
            val seen = HashSet<ComponentKey>(MAX_SUGGESTED_APPS)
            fun appendEligible(source: Iterable<AppEntry>) {
                for (app in source) {
                    if (size >= MAX_SUGGESTED_APPS) return
                    if (!app.isHidden && app.profileBadge != ProfileBadge.PRIVATE && seen.add(app.key)) {
                        add(app)
                    }
                }
            }
            appendEligible(recommended)
            if (size < MAX_SUGGESTED_APPS) {
                appendEligible(frequent)
            }
            if (size < MAX_SUGGESTED_APPS) {
                val fallback = all
                    .asSequence()
                    .filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE && it.key !in seen }
                    .sortedWith(
                        compareByDescending<AppEntry> { it.launchCount }
                            .thenByDescending { it.lastLaunchEpochMs ?: 0L }
                            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.sortKey.ifBlank { it.label } }
                            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
                    )
                    .take(MAX_SUGGESTED_APPS - size)
                    .toList()
                appendEligible(fallback)
            }
        }
    }.conflate().distinctUntilChanged().flowOn(dispatchers.default)

    private data class CoreSlice(
        val settings: LauncherSettings,
        val workspace: WorkspaceSnapshot,
        val catalogByKey: Map<ComponentKey, AppEntry>,
        val env: HardwareEnvironmentSignals,
        val isDefault: Boolean,
        val isDefaultResolved: Boolean,
        val isCustomWallpaperAvailable: Boolean,
        val suggestedApps: List<AppEntry>,
        val systemWallpaperPreview: SystemWallpaperPreviewInfo,
    )

    private val coreSliceFlow = combine(
        settingsRepository.settings,
        workspaceFlow,
        catalogByKeyFlow,
        envSignalsFlow,
        defaultHomeStateFlow,
        customWallpaperAvailableFlow,
        suggestedAppsFlow,
        systemWallpaperPreviewFlow,
    ) { args: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        val defaultPair = args[4] as Pair<Boolean, Boolean>
        @Suppress("UNCHECKED_CAST")
        CoreSlice(
            settings = args[0] as LauncherSettings,
            workspace = args[1] as WorkspaceSnapshot,
            catalogByKey = args[2] as Map<ComponentKey, AppEntry>,
            env = args[3] as HardwareEnvironmentSignals,
            isDefault = defaultPair.first,
            isDefaultResolved = defaultPair.second,
            isCustomWallpaperAvailable = args[5] as Boolean,
            suggestedApps = args[6] as List<AppEntry>,
            systemWallpaperPreview = args[7] as SystemWallpaperPreviewInfo,
        )
    }

    private data class UiSlice(
        val overlay: ShellOverlay,
        val widgetPageId: PageId?,
        val badges: Map<String, Int>,
        val badgeRevoked: Boolean,
        val homeSignal: Int,
        val settingsInitialSection: SettingsSection?,
        val isBiometricAvailable: Boolean,
    )

    private val uiSliceFlow = combine(
        overlayFlow,
        widgetPageFlow,
        badgeStore.countsByPackage,
        badgeStore.listenerRevokedNoticePending,
        homeSignalFlow,
        settingsInitialSectionFlow,
        biometricAvailableFlow,
    ) { args: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        UiSlice(
            overlay = args[0] as ShellOverlay,
            widgetPageId = args[1] as PageId?,
            badges = args[2] as Map<String, Int>,
            badgeRevoked = args[3] as Boolean,
            homeSignal = args[4] as Int,
            settingsInitialSection = args[5] as SettingsSection?,
            isBiometricAvailable = args[6] as Boolean,
        )
    }

    val uiState: StateFlow<ShellUiState> = combine(
        coreSliceFlow,
        uiSliceFlow,
        snackbarFlow,
        systemWallpaperIsLightFlow,
        appCatalogRepository.iconOverrides,
    ) { core, ui, snack, sysWallLight, overrides ->
        val tier = core.settings.resolveGlassTier(
            sdkInt = core.env.sdkInt,
            isLowRamDevice = core.env.isLowRamDevice,
            isPowerSaveMode = core.env.isPowerSaveMode,
            isLiveWallpaperActive = core.env.isLiveWallpaperActive,
        )
        ShellUiState(
            isReady = true,
            settings = core.settings,
            glassTier = tier,
            isDefaultHome = core.isDefault,
            isDefaultHomeResolved = core.isDefaultResolved,
            overlay = ui.overlay,
            preferredWidgetPageId = ui.widgetPageId,
            workspace = core.workspace,
            catalogByKey = core.catalogByKey,
            badgeCounts = if (core.settings.notificationBadgesEnabled) ui.badges else emptyMap(),
            badgeRevokedNoticePending = ui.badgeRevoked,
            homeButtonSignal = ui.homeSignal,
            snackbarMessage = snack,
            systemWallpaperIsLight = sysWallLight,
            systemWallpaperPreview = core.systemWallpaperPreview,
            isCustomWallpaperAvailable = core.isCustomWallpaperAvailable,
            isBiometricAvailable = ui.isBiometricAvailable,
            iconOverrides = overrides,
            settingsInitialSection = ui.settingsInitialSection,
            suggestedApps = core.suggestedApps,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = ShellUiState(),
    )

    init {
        refreshPlatformProbesAsync(force = true)
        wallpaperColorSubscription = wallpaperGateway.observeSystemWallpaperColors { preview, isLight ->
            val resolvedIsLight = isLight ?: preview.isLight
            val updatedPreview = if (preview.isLight == null && resolvedIsLight != null) {
                preview.copy(isLight = resolvedIsLight)
            } else {
                preview
            }
            systemWallpaperPreviewFlow.value = updatedPreview
            systemWallpaperIsLightFlow.value = resolvedIsLight
            envSignalsFlow.update { cur ->
                cur.copy(isLiveWallpaperActive = updatedPreview.isLiveWallpaper)
            }
        }
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            val initialSpec = settings.effectiveGridSpec(isTabletFlow.value)
            val existingWorkspace = workspaceRepository.cachedSnapshotOrNull(initialSpec)
                ?: workspaceRepository.observeWorkspace(MutableStateFlow(initialSpec)).first()
            val hasSeededWorkspace = existingWorkspace.pages.any { it.items.isNotEmpty() } ||
                existingWorkspace.dockItems.isNotEmpty()
            if (hasSeededWorkspace) {
                launch {
                    prewarmFirstScreenIcons(settings, existingWorkspace)
                }
                delay(STARTUP_CATALOG_SYNC_DELAY_MS)
            }
            syncCatalogAndWorkspaceNow(uninstalledPackages = emptySet())
        }
        viewModelScope.launch {
            settingsRepository.settings
                .map { it.customWallpaperPath }
                .distinctUntilChanged()
                .collect { path ->
                    customWallpaperAvailableFlow.value = withContext(dispatchers.io) {
                        wallpaperGateway.isCustomWallpaperPresent(path)
                    }
                }
        }
        viewModelScope.launch {
            var previousSpec: GridSpec? = null
            gridSpecFlow.collect { targetSpec ->
                val settings = settingsRepository.settings.first()
                reflowForGridSpecChange(
                    previousSpec = previousSpec,
                    targetSpec = targetSpec,
                    reservePage0TopRow = settings.showSmartHeaderOnPage1,
                    desktopLocked = settings.desktopLocked,
                )
                previousSpec = targetSpec
            }
        }
        viewModelScope.launch {
            val pendingLock = Any()
            val pendingRemoved = LinkedHashSet<RemovedPackage>()
            val pendingChanged = LinkedHashSet<String>()
            var pendingFullInvalidation = false
            val syncTrigger = Channel<Unit>(Channel.CONFLATED)

            launch {
                while (true) {
                    syncTrigger.receive()
                    val event = synchronized(pendingLock) {
                        val removed = if (pendingRemoved.isEmpty()) {
                            emptySet()
                        } else {
                            LinkedHashSet(pendingRemoved).also { pendingRemoved.clear() }
                        }
                        val changed = if (pendingChanged.isEmpty()) {
                            emptySet()
                        } else {
                            LinkedHashSet(pendingChanged).also { pendingChanged.clear() }
                        }
                        val full = pendingFullInvalidation
                        pendingFullInvalidation = false
                        CatalogInvalidationEvent(
                            removed = removed,
                            changedPackages = changed,
                            fullInvalidation = full,
                        )
                    }
                    val activeIconPack = (settingsRepository.currentSettingsOrNull()
                        ?: settingsRepository.settings.first()).selectedIconPackPackage
                    val affectedPackages = LinkedHashSet<String>(
                        event.removed.size + event.changedPackages.size,
                    ).apply {
                        event.removed.forEach { add(it.packageName) }
                        addAll(event.changedPackages)
                    }
                    val iconPackAffected = !activeIconPack.isNullOrBlank() &&
                        activeIconPack in affectedPackages
                    if (event.fullInvalidation || iconPackAffected) {
                        iconLoader.invalidateAll()
                    } else {
                        affectedPackages.forEach { pkg -> iconLoader.evictPackage(pkg) }
                    }
                    val removedPkgNames = event.removed.mapTo(LinkedHashSet()) { it.packageName }
                    syncCatalogAndWorkspaceNow(
                        uninstalledPackages = removedPkgNames,
                        removedPackages = event.removed,
                    )
                }
            }

            launcherAppsGateway.catalogInvalidationEvents.collect { event ->
                synchronized(pendingLock) {
                    pendingRemoved.addAll(event.removed)
                    pendingChanged.addAll(event.changedPackages)
                    if (event.fullInvalidation) {
                        pendingFullInvalidation = true
                    }
                }
                syncTrigger.trySend(Unit)
            }
        }
    }

    override fun onCleared() {
        wallpaperColorSubscription?.close()
        wallpaperColorSubscription = null
        super.onCleared()
    }

    private fun computeRequiredBoundingSpec(
        snapshot: WorkspaceSnapshot,
        targetSpec: GridSpec,
    ): GridSpec {
        var maxColBound = targetSpec.columns
        var maxRowBound = targetSpec.rows
        for (page in snapshot.pages) {
            for (item in page.items) {
                val coords = GridOccupancyEngine.itemDesktopBounds(item) ?: continue
                val (sx, sy) = GridOccupancyEngine.itemSpan(item)
                maxColBound = maxOf(maxColBound, coords.first + sx)
                maxRowBound = maxOf(maxRowBound, coords.second + sy)
            }
        }
        val maxDockBound = maxOf(targetSpec.dockSlots, snapshot.dockItems.size)
        return GridSpec(
            columns = maxColBound,
            rows = maxRowBound,
            dockSlots = maxDockBound,
        )
    }

    internal fun isLeftSkewedWiderGridLayout(
        snapshot: WorkspaceSnapshot,
        previousSpec: GridSpec?,
        targetSpec: GridSpec,
    ): Boolean {
        if (previousSpec == null || targetSpec.columns <= previousSpec.columns) return false
        val orderedPages = snapshot.pages.sortedBy { it.position }
        val page0 = orderedPages.firstOrNull() ?: return false
        val page0RightEdges = page0.items.mapNotNull { item ->
            val coords = GridOccupancyEngine.itemDesktopBounds(item) ?: return@mapNotNull null
            val (sx, _) = GridOccupancyEngine.itemSpan(item)
            coords.first + sx
        }
        if (page0RightEdges.isEmpty()) return false
        if (page0RightEdges.max() > previousSpec.columns) return false
        val totalDesktopItems = orderedPages.sumOf { page ->
            page.items.count { GridOccupancyEngine.itemDesktopBounds(it) != null }
        }
        val minItemsForSymmetricalReflow = maxOf(6, targetSpec.columns)
        return page0RightEdges.size >= minItemsForSymmetricalReflow ||
            (orderedPages.size > 1 && totalDesktopItems >= minItemsForSymmetricalReflow)
    }

    private suspend fun reflowForGridSpecChange(
        previousSpec: GridSpec?,
        targetSpec: GridSpec,
        reservePage0TopRow: Boolean,
        desktopLocked: Boolean,
    ) {
        workspaceSyncMutex.withLock {
            val existing = workspaceRepository.observeWorkspace(MutableStateFlow(targetSpec)).first()
            val requiredSpec = computeRequiredBoundingSpec(existing, targetSpec)
            if (requiredSpec != targetSpec) {
                workspaceRepository.reflowToGrid(
                    currentSpec = requiredSpec,
                    targetSpec = targetSpec,
                    reservePage0TopRow = reservePage0TopRow,
                )
            } else if (
                !desktopLocked &&
                previousSpec != null &&
                isLeftSkewedWiderGridLayout(existing, previousSpec, targetSpec)
            ) {
                workspaceRepository.reflowToGrid(
                    currentSpec = previousSpec,
                    targetSpec = targetSpec,
                    reservePage0TopRow = reservePage0TopRow,
                )
            }
        }
    }

    private suspend fun reflowIfOutOfBoundsLocked(
        targetSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ) {
        val existing = workspaceRepository.observeWorkspace(MutableStateFlow(targetSpec)).first()
        val requiredSpec = computeRequiredBoundingSpec(existing, targetSpec)
        if (requiredSpec != targetSpec) {
            workspaceRepository.reflowToGrid(
                currentSpec = requiredSpec,
                targetSpec = targetSpec,
                reservePage0TopRow = reservePage0TopRow,
            )
        }
    }

    private fun syncCatalogAndWorkspace(
        uninstalledPackages: Set<String>,
        removedPackages: Set<RemovedPackage> = emptySet(),
        overrideSpec: GridSpec? = null,
        reflowIfMismatch: Boolean = false,
    ) {
        viewModelScope.launch {
            syncCatalogAndWorkspaceNow(
                uninstalledPackages = uninstalledPackages,
                removedPackages = removedPackages,
                overrideSpec = overrideSpec,
                reflowIfMismatch = reflowIfMismatch,
            )
        }
    }

    private suspend fun syncCatalogAndWorkspaceNow(
        uninstalledPackages: Set<String>,
        removedPackages: Set<RemovedPackage> = emptySet(),
        overrideSpec: GridSpec? = null,
        reflowIfMismatch: Boolean = false,
    ) = workspaceSyncMutex.withLock {
        val settings = settingsRepository.settings.first()
        val catalog = launcherAppsGateway.queryInstalledCatalog()
        val currentTargetSpec = overrideSpec ?: settings.effectiveGridSpec(isTabletFlow.value)
        val profileEnv = ProfileEnvironmentState(
            hasWorkProfile = catalog.hasWorkProfile,
            workProfileUserSerial = catalog.workProfileUserSerial,
            isWorkProfilePaused = catalog.isWorkProfilePaused,
            hasPrivateSpace = catalog.hasPrivateSpace,
            privateSpaceUserSerial = catalog.privateSpaceUserSerial,
            isPrivateSpaceLocked = catalog.isPrivateSpaceLocked,
        )
        val newlyInstalled = appCatalogRepository.syncInstalledApps(
            installed = catalog.apps,
            isPrivateSpaceLocked = catalog.isPrivateSpaceLocked,
            profileEnvironment = profileEnv,
        )
        val shouldPurgePrivate = catalog.isPrivateSpaceLocked && (
            !privateSpacePurgedSinceUnlock ||
                appCatalogRepository.cachedAppsOrNull()?.any { it.profileBadge == ProfileBadge.PRIVATE } == true
            )
        if (shouldPurgePrivate) {
            appCatalogRepository.purgePrivateSpaceApps()
            privateSpacePurgedSinceUnlock = true
        } else if (!catalog.isPrivateSpaceLocked) {
            privateSpacePurgedSinceUnlock = false
        }
        val freshlySeeded = workspaceRepository.seedInitialWorkspaceIfEmpty(
            installedApps = catalog.apps,
            gridSpec = currentTargetSpec,
            reservePage0TopRow = settings.showSmartHeaderOnPage1,
            preferredDockKeysProvider = {
                withContext(dispatchers.io) {
                    defaultAppResolver.resolvePreferredDockKeys(
                        installedApps = catalog.apps,
                        maxSlots = currentTargetSpec.dockSlots,
                    )
                }
            },
        )
        if (reflowIfMismatch) {
            reflowIfOutOfBoundsLocked(
                targetSpec = currentTargetSpec,
                reservePage0TopRow = settings.showSmartHeaderOnPage1,
            )
        }
        val removedWidgetIds = workspaceRepository.reconcileInstalledPackages(
            presentKeys = catalog.apps.mapTo(HashSet()) { it.key },
            uninstalledPackages = uninstalledPackages,
            removedPackages = removedPackages,
            gridSpec = currentTargetSpec,
        )
        removedWidgetIds
            .filterNot(AuroraBuiltInWidget::isBuiltInId)
            .forEach { widgetHostManager.deleteWidgetId(it.value) }
        if (removedPackages.isNotEmpty()) {
            val orphanedCustomIconPaths = appCatalogRepository.pruneIconOverridesForRemovedPackages(removedPackages)
            orphanedCustomIconPaths.forEach { path ->
                iconLoader.deleteCustomIconOverrideFile(path)
            }
        }
        if (!freshlySeeded && newlyInstalled.isNotEmpty() && settings.autoAddNewAppsToHome && !settings.desktopLocked) {
            newlyInstalled.forEach { key ->
                workspaceRepository.addAppToHome(
                    component = key,
                    gridSpec = currentTargetSpec,
                    reservePage0TopRow = settings.showSmartHeaderOnPage1,
                    allowDuplicate = false,
                )
            }
        }
    }

    private suspend fun prewarmFirstScreenIcons(
        settings: LauncherSettings,
        snapshot: WorkspaceSnapshot,
    ) = withContext(dispatchers.io) {
        val overrides = appCatalogRepository.iconOverrides.first()
        val visiblePages = snapshot.pages.filter { it.id.value !in settings.hiddenPageIds }
        val targetPage = visiblePages.firstOrNull { it.id.value == settings.defaultHomePageId }
            ?: visiblePages.firstOrNull()
        val iconPack = settings.selectedIconPackPackage
        val keys = LinkedHashSet<ComponentKey>()
        for (item in snapshot.dockItems) {
            when (item) {
                is WorkspaceItem.App -> keys.add(item.component)
                is WorkspaceItem.Folder -> item.children.take(4).forEach { keys.add(it.component) }
                else -> Unit
            }
        }
        targetPage?.items?.forEach { item ->
            when (item) {
                is WorkspaceItem.App -> keys.add(item.component)
                is WorkspaceItem.Folder -> item.children.take(4).forEach { keys.add(it.component) }
                else -> Unit
            }
        }
        if (keys.isEmpty()) return@withContext
        val boundedIo = runCatching { dispatchers.io.limitedParallelism(4) }.getOrElse { dispatchers.io }
        coroutineScope {
            keys.map { key ->
                async(boundedIo) {
                    iconLoader.loadAppIcon(
                        key = key,
                        iconPackPackage = iconPack,
                        overrideSpec = overrides[key],
                    )
                }
            }.awaitAll()
        }
    }

    fun onOnboardingCompleted(isTabletViewport: Boolean) {
        isTabletFlow.value = isTabletViewport
        onActivityResumed(force = true)
        syncCatalogAndWorkspace(
            uninstalledPackages = emptySet(),
            overrideSpec = null,
            reflowIfMismatch = true,
        )
    }

    fun onActivityResumed(force: Boolean = false) {
        refreshPlatformProbesAsync(force = force)
    }

    private fun refreshPlatformProbesAsync(force: Boolean) {
        val nowMs = monotonicClockMs()
        if (!force && lastResumeProbeMs != Long.MIN_VALUE && (nowMs - lastResumeProbeMs) < RESUME_PROBE_DEBOUNCE_MS) {
            return
        }
        lastResumeProbeMs = nowMs
        resumeProbeJob?.cancel()
        resumeProbeJob = viewModelScope.launch {
            val currentSettings = if (uiState.value.isReady) {
                uiState.value.settings
            } else {
                settingsRepository.settings.first()
            }
            val probe = withContext(dispatchers.io) {
                val rawEnv = wallpaperGateway.readEnvironmentSignals()
                val env = if (rawEnv.isLowRamDevice == cachedIsLowRamDevice) {
                    rawEnv
                } else {
                    rawEnv.copy(isLowRamDevice = cachedIsLowRamDevice || rawEnv.isLowRamDevice)
                }
                val sysPreview = wallpaperGateway.readSystemWallpaperPreviewInfo()
                val sysLight = sysPreview.isLight
                val isDefault = roleGateway.isDefaultHomeLauncher()
                val customAvail = wallpaperGateway.isCustomWallpaperPresent(currentSettings.customWallpaperPath)
                val biometricAvail = biometricAuthGatewayProvider.get().isAuthenticationAvailable()
                if (
                    currentSettings.notificationBadgesEnabled &&
                    !badgeStore.listenerConnected.value &&
                    badgeGateway.isNotificationAccessGranted()
                ) {
                    badgeGateway.requestRebindService()
                }
                PlatformProbeSnapshot(
                    envSignals = env,
                    systemWallpaperIsLight = sysLight,
                    systemWallpaperPreview = sysPreview,
                    isDefaultHome = isDefault,
                    isCustomWallpaperAvailable = customAvail,
                    isBiometricAvailable = biometricAvail,
                )
            }
            envSignalsFlow.value = probe.envSignals
            systemWallpaperIsLightFlow.value = probe.systemWallpaperIsLight
            systemWallpaperPreviewFlow.value = probe.systemWallpaperPreview
            defaultHomeStateFlow.value = probe.isDefaultHome to true
            customWallpaperAvailableFlow.value = probe.isCustomWallpaperAvailable
            biometricAvailableFlow.value = probe.isBiometricAvailable
        }
    }

    fun refreshSystemWallpaperPolarity() {
        viewModelScope.launch {
            val preview = withContext(dispatchers.io) {
                wallpaperGateway.readSystemWallpaperPreviewInfo()
            }
            systemWallpaperIsLightFlow.value = preview.isLight
            systemWallpaperPreviewFlow.value = preview
        }
    }

    fun handleCustomWallpaperMissing(fallbackNotice: String) {
        viewModelScope.launch {
            var resetPerformed = false
            settingsRepository.updateSettings { cur ->
                if (cur.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE) {
                    resetPerformed = true
                    cur.copy(
                        wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
                        customWallpaperPath = null,
                        customWallpaperIsLight = false,
                    )
                } else {
                    cur
                }
            }
            if (resetPerformed) {
                snackbarFlow.value = fallbackNotice
            }
        }
    }

    fun updateTabletViewport(isTablet: Boolean) {
        isTabletFlow.value = isTablet
    }

    fun onHomeIntentReceived() {
        if (overlayFlow.value != ShellOverlay.None) {
            overlayFlow.value = ShellOverlay.None
        } else {
            homeSignalFlow.value += 1
        }
    }

    fun onTrimMemory(level: Int) {
        iconLoader.trimMemory(level)
        if (widgetHostInitialized) {
            widgetHostManagerProvider.get().onTrimMemory(level)
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            evictWidgetPhotoBitmapCache()
        }
        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            evictWallpaperBitmapCache()
            clearProceduralWallpaperCaches()
        }
    }

    fun buildRequestRoleIntent() = roleGateway.createRequestDefaultHomeIntent()

    fun buildSystemWallpaperChooserIntent(chooserTitle: String): Intent =
        wallpaperGateway.createSystemWallpaperChooserIntent(chooserTitle)

    fun buildLiveWallpaperChooserIntent(): Intent =
        wallpaperGateway.createLiveWallpaperChooserIntent()

    fun openFolder(folderId: ItemId) {
        overlayFlow.value = ShellOverlay.Folder(folderId)
    }

    fun openSpotlight(initialQuery: String = "") {
        overlayFlow.value = ShellOverlay.Spotlight(initialQuery)
    }

    fun openControlPanel() {
        overlayFlow.value = ShellOverlay.ControlPanel
    }

    fun expandNotificationShade(unavailableNotice: String) {
        if (!controlPanelGatewayProvider.get().expandNotificationShade() && unavailableNotice.isNotBlank()) {
            snackbarFlow.value = unavailableNotice
        }
    }

    fun setCustomAppLabel(key: ComponentKey, customLabel: String?) {
        val compactKey = key.asCompactKey()
        val trimmed = customLabel?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val updated = cur.customAppLabels.toMutableMap()
                if (trimmed == null) {
                    updated.remove(compactKey)
                } else {
                    updated[compactKey] = trimmed
                }
                cur.copy(customAppLabels = updated)
            }
        }
    }

    fun openWidgetPicker(preferredPageId: PageId?) {
        if (uiState.value.settings.desktopLocked) return
        widgetPageFlow.value = preferredPageId
        overlayFlow.value = ShellOverlay.WidgetPicker
    }

    fun openSettings() {
        settingsInitialSectionFlow.value = null
        overlayFlow.value = ShellOverlay.Settings
    }

    fun openSettings(initialSection: SettingsSection?) {
        settingsInitialSectionFlow.value = initialSection
        overlayFlow.value = ShellOverlay.Settings
    }

    fun openIconSettings() {
        openSettings(SettingsSection.ICONS)
    }

    fun consumeSettingsInitialSection() {
        settingsInitialSectionFlow.value = null
    }

    fun openAppLibraryModal() {
        overlayFlow.value = ShellOverlay.AppLibrary
    }

    fun closeOverlay() {
        settingsInitialSectionFlow.value = null
        overlayFlow.value = ShellOverlay.None
    }

    fun showMessage(msg: String) {
        snackbarFlow.value = msg
    }

    fun clearMessage() {
        snackbarFlow.value = null
    }

    fun consumeBadgeRevokedNotice(message: String) {
        badgeStore.consumeRevokedNotice()
        snackbarFlow.value = message
    }

    private fun currentGridSpec(): GridSpec =
        uiState.value.workspace?.gridSpec ?: uiState.value.settings.effectiveGridSpec(isTabletFlow.value)

    fun markWidgetConfigured(appWidgetId: AppWidgetId) {
        viewModelScope.launch {
            workspaceRepository.markWidgetConfigured(appWidgetId)
        }
    }

    fun renameFolder(folderId: ItemId, title: String) {
        if (uiState.value.settings.desktopLocked) return
        viewModelScope.launch {
            workspaceRepository.renameFolder(folderId, title)
        }
    }

    fun sortFolderAlphabetically(folderId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        val customLabels = uiState.value.settings.customAppLabels
        val spec = currentGridSpec()
        viewModelScope.launch {
            workspaceRepository.sortFolderAlphabetically(
                folderId = folderId,
                customAppLabels = customLabels,
                gridSpec = spec,
            )
        }
    }

    fun addAppsToFolder(
        folderId: ItemId,
        components: List<ComponentKey>,
        onResult: (Int) -> Unit = {},
    ) {
        if (uiState.value.settings.desktopLocked || components.isEmpty()) {
            onResult(0)
            return
        }
        val spec = currentGridSpec()
        viewModelScope.launch {
            val added = workspaceRepository.addAppsToFolder(
                folderId = folderId,
                components = components,
                gridSpec = spec,
            )
            onResult(added)
        }
    }

    fun removeChildFromFolder(childItemId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        val spec = currentGridSpec()
        viewModelScope.launch {
            workspaceRepository.extractChildFromFolder(
                childItemId = childItemId,
                reservePage0TopRow = reserveTopRow,
                gridSpec = spec,
            )
        }
    }

    fun resizeWidget(itemId: ItemId, newSpanX: Int, newSpanY: Int, noSpaceNotice: String? = null) {
        if (uiState.value.settings.desktopLocked) return
        val spec = uiState.value.workspace?.gridSpec ?: return
        viewModelScope.launch {
            val resized = workspaceRepository.resizeWidget(itemId, newSpanX, newSpanY, spec)
            if (!resized && !noSpaceNotice.isNullOrBlank()) {
                snackbarFlow.value = noSpaceNotice
            }
        }
    }

    internal fun collectRemovedFocusTimerWidgetIds(
        snapshot: WorkspaceSnapshot?,
        itemId: ItemId,
    ): List<Int> {
        if (snapshot == null) return emptyList()
        val ids = mutableListOf<Int>()
        fun collectIfFocusTimer(widget: WorkspaceItem.Widget) {
            if (AuroraBuiltInWidget.fromProvider(widget.provider) == BuiltInWidgetKind.IOS_FOCUS_TIMER &&
                AuroraBuiltInWidget.isBuiltInId(widget.appWidgetId)
            ) {
                ids.add(widget.appWidgetId.value)
            }
        }
        for (page in snapshot.pages) {
            for (item in page.items) {
                when {
                    item.id == itemId && item is WorkspaceItem.Widget -> collectIfFocusTimer(item)
                    item.id == itemId && item is WorkspaceItem.WidgetStack -> item.widgets.forEach(::collectIfFocusTimer)
                    item is WorkspaceItem.WidgetStack -> {
                        item.widgets.firstOrNull { it.id == itemId }?.let(::collectIfFocusTimer)
                    }
                }
            }
        }
        return ids
    }

    fun removeWidgetItem(itemId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        val spec = currentGridSpec()
        val removedFocusTimerIds = collectRemovedFocusTimerWidgetIds(uiState.value.workspace, itemId)
        viewModelScope.launch {
            val ids = workspaceRepository.removeItemFromHome(
                itemId = itemId,
                gridSpec = spec,
            )
            ids
                .filterNot(AuroraBuiltInWidget::isBuiltInId)
                .forEach { widgetHostManager.deleteWidgetId(it.value) }
            if (removedFocusTimerIds.isNotEmpty()) {
                withContext(dispatchers.io) {
                    removedFocusTimerIds.forEach(focusTimerPrefsCleaner::clearWidgetTimer)
                }
            }
        }
    }

    fun addQuickNote(text: String) {
        val trimmed = text.trim().take(160)
        if (trimmed.isEmpty()) return
        val newNote = QuickNoteItem(
            id = UUID.randomUUID().toString(),
            text = trimmed,
            completed = false,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val updated = (listOf(newNote) + cur.quickNotes).take(MAX_QUICK_NOTES)
                cur.copy(quickNotes = updated)
            }
        }
    }

    fun toggleQuickNote(noteId: String) {
        if (noteId.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            settingsRepository.updateSettings { cur ->
                var changed = false
                val updated = cur.quickNotes.map { note ->
                    if (note.id == noteId) {
                        changed = true
                        note.copy(completed = !note.completed, updatedAtEpochMs = now)
                    } else {
                        note
                    }
                }
                if (changed) cur.copy(quickNotes = updated) else cur
            }
        }
    }

    fun deleteQuickNote(noteId: String) {
        if (noteId.isBlank()) return
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val updated = cur.quickNotes.filterNot { it.id == noteId }
                if (updated.size != cur.quickNotes.size) {
                    cur.copy(quickNotes = updated)
                } else {
                    cur
                }
            }
        }
    }

    fun updateWorldClockZones(zones: List<String>) {
        val cleaned = zones
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                if (cur.worldClockZones == cleaned) cur else cur.copy(worldClockZones = cleaned)
            }
        }
    }

    fun updateCountdownWidget(config: CountdownWidgetConfig) {
        val cleaned = CountdownWidgetConfig(
            title = config.title.trim().take(48),
            targetEpochDay = config.targetEpochDay,
            accentIndex = ((config.accentIndex % 4) + 4) % 4,
        )
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                if (cur.countdownWidget == cleaned) cur else cur.copy(countdownWidget = cleaned)
            }
        }
    }

    internal fun deleteManagedWidgetPhotoFile(
        path: String,
        photosDirOverride: File? = null,
    ): Boolean = runCatching {
        val rawDir = photosDirOverride ?: wallpaperGateway.filesDirOrNull()?.let { File(it, "widget_photos") }
            ?: return@runCatching false
        val photosDir = rawDir.canonicalFile
        val candidate = File(path).canonicalFile
        if (candidate.parentFile == photosDir && candidate.isFile) {
            candidate.delete()
        } else {
            false
        }
    }.getOrDefault(false)

    fun updatePhotoWidget(config: PhotoWidgetConfig) {
        val cleaned = PhotoWidgetConfig(
            imagePath = config.imagePath?.trim()?.takeIf { it.isNotEmpty() },
            caption = config.caption.trim().take(60),
            updatedAtEpochMs = config.updatedAtEpochMs.coerceAtLeast(0L),
        )
        viewModelScope.launch {
            var supersededPath: String? = null
            settingsRepository.updateSettings { cur ->
                val prevPath = cur.photoWidget.imagePath?.trim()?.takeIf { it.isNotEmpty() }
                if (prevPath != null && prevPath != cleaned.imagePath) {
                    supersededPath = prevPath
                }
                if (cur.photoWidget == cleaned) cur else cur.copy(photoWidget = cleaned)
            }
            val oldPath = supersededPath
            if (oldPath != null) {
                withContext(dispatchers.io) {
                    deleteManagedWidgetPhotoFile(oldPath)
                }
            }
        }
    }

    fun updateWidgetStackActiveIndex(stackId: ItemId, index: Int) {
        viewModelScope.launch {
            workspaceRepository.setWidgetStackActiveIndex(stackId, index)
        }
    }

    fun reorderWidgetStack(stackId: ItemId, fromIndex: Int, toIndex: Int) {
        if (uiState.value.settings.desktopLocked) return
        val spec = currentGridSpec()
        viewModelScope.launch {
            workspaceRepository.reorderWidgetStack(
                stackId = stackId,
                fromIndex = fromIndex,
                toIndex = toIndex,
                gridSpec = spec,
            )
        }
    }

    fun unstackWidget(
        stackId: ItemId,
        childWidgetId: ItemId,
        unstackedNotice: String,
        noSpaceNotice: String,
    ) {
        if (uiState.value.settings.desktopLocked) return
        val spec = currentGridSpec()
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            val ok = workspaceRepository.unstackWidget(
                stackId = stackId,
                childWidgetId = childWidgetId,
                gridSpec = spec,
                reservePage0TopRow = reserveTopRow,
            )
            snackbarFlow.value = if (ok) unstackedNotice else noSpaceNotice
        }
    }

    fun setIconOverride(spec: IconOverrideSpec) {
        val previous = uiState.value.iconOverrides[spec.component]
        val activePack = uiState.value.settings.selectedIconPackPackage
        viewModelScope.launch {
            appCatalogRepository.setIconOverride(spec)
            val oldPath = previous?.customImagePath
            if (!oldPath.isNullOrBlank() && oldPath != spec.customImagePath) {
                iconLoader.deleteCustomIconOverrideFile(oldPath)
            }
            iconLoader.evict(spec.component, activePack, previous)
            iconLoader.evict(spec.component, activePack, spec)
        }
    }

    fun clearIconOverride(key: ComponentKey) {
        val previous = uiState.value.iconOverrides[key]
        val activePack = uiState.value.settings.selectedIconPackPackage
        viewModelScope.launch {
            appCatalogRepository.clearIconOverride(key)
            iconLoader.deleteCustomIconOverrideFile(previous?.customImagePath)
            iconLoader.evict(key, activePack, previous)
        }
    }

    fun shareApp(key: ComponentKey, label: String, formattedMessage: String) {
        launcherAppsGateway.shareApp(
            key = key,
            label = label,
            formattedMessage = formattedMessage,
        )
    }

    suspend fun queryShortcutsForApp(key: ComponentKey): List<AppShortcutItem> {
        return launcherAppsGateway.queryAppShortcuts(key)
    }

    fun openAppInfo(key: ComponentKey) {
        launcherAppsGateway.openAppInfo(key)
    }

    fun setAppHidden(key: ComponentKey, hidden: Boolean) {
        viewModelScope.launch {
            appCatalogRepository.setAppHidden(key, hidden)
        }
    }

    fun setAppLocked(
        key: ComponentKey,
        locked: Boolean,
        unavailableNotice: String? = null,
    ) {
        viewModelScope.launch {
            if (locked) {
                val canAuth = withContext(dispatchers.io) {
                    biometricAuthGatewayProvider.get().isAuthenticationAvailable()
                }
                if (!canAuth) {
                    if (!unavailableNotice.isNullOrBlank()) {
                        snackbarFlow.value = unavailableNotice
                    }
                    return@launch
                }
            }
            appCatalogRepository.setAppLocked(key, locked)
            if (locked && !uiState.value.settings.biometricAppLockEnabled) {
                settingsRepository.updateSettings { it.copy(biometricAppLockEnabled = true) }
            }
        }
    }

    fun uninstallApp(key: ComponentKey) {
        launcherAppsGateway.requestUninstall(key)
    }

    fun launchTarget(
        target: LaunchTarget,
        biometricTitle: String,
        biometricSubtitle: String,
        suspendedNotice: String,
        failedNotice: String,
    ) {
        viewModelScope.launch {
            val result = launchAppUseCaseProvider.get().prepareLaunch(
                target = target,
                isBiometricAvailable = { biometricAuthGatewayProvider.get().isAuthenticationAvailable() },
            )
            when (result) {
                is LaunchAppResult.Success -> {
                    if (overlayFlow.value != ShellOverlay.None) {
                        overlayFlow.value = ShellOverlay.None
                    }
                }
                is LaunchAppResult.Suspended -> {
                    snackbarFlow.value = suspendedNotice
                }
                is LaunchAppResult.QuietModeUnpausing -> Unit
                is LaunchAppResult.BiometricRequired -> {
                    _biometricPromptFlow.value = BiometricPromptRequest(
                        target = target,
                        title = biometricTitle,
                        subtitle = biometricSubtitle,
                    )
                }
                is LaunchAppResult.Failed -> {
                    snackbarFlow.value = failedNotice
                }
            }
        }
    }

    fun onBiometricAuthResult(
        target: LaunchTarget,
        authenticated: Boolean,
        failedNotice: String,
        suspendedNotice: String? = null,
    ) {
        _biometricPromptFlow.value = null
        if (authenticated) {
            viewModelScope.launch {
                when (launchAppUseCaseProvider.get().executeLaunch(target)) {
                    is LaunchAppResult.Success -> {
                        if (overlayFlow.value != ShellOverlay.None) {
                            overlayFlow.value = ShellOverlay.None
                        }
                    }
                    is LaunchAppResult.Suspended -> {
                        snackbarFlow.value = suspendedNotice ?: failedNotice
                    }
                    is LaunchAppResult.BiometricRequired -> {
                        snackbarFlow.value = failedNotice
                    }
                    is LaunchAppResult.Failed -> {
                        snackbarFlow.value = failedNotice
                    }
                    is LaunchAppResult.QuietModeUnpausing -> Unit
                }
            }
        }
    }

    fun launchAppWithGate(
        key: ComponentKey,
        biometricTitle: String,
        biometricSubtitle: String,
        suspendedNotice: String,
        failedNotice: String,
    ) {
        launchTarget(
            target = LaunchTarget.Component(key),
            biometricTitle = biometricTitle,
            biometricSubtitle = biometricSubtitle,
            suspendedNotice = suspendedNotice,
            failedNotice = failedNotice,
        )
    }

    fun resolveFolderById(folderId: ItemId): WorkspaceItem.Folder? {
        val ws = uiState.value.workspace ?: return null
        val all = ws.pages.flatMap { it.items } + ws.dockItems
        return all.filterIsInstance<WorkspaceItem.Folder>().firstOrNull { it.id == folderId }
    }
}
