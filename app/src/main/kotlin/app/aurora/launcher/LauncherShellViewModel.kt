package app.aurora.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.ProfileEnvironmentState
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.data.usecase.LaunchAppResult
import app.aurora.launcher.core.data.usecase.LaunchAppUseCase
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.evictWallpaperBitmapCache
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ShellOverlay
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.ControlPanelGateway
import app.aurora.launcher.core.platform.HardwareEnvironmentSignals
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.LauncherAppsGateway
import app.aurora.launcher.core.platform.NotificationBadgeGateway
import app.aurora.launcher.core.platform.NotificationBadgeStore
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.platform.WallpaperGateway
import app.aurora.launcher.feature.settings.SettingsSection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val overlay: ShellOverlay = ShellOverlay.None,
    val preferredWidgetPageId: PageId? = null,
    val workspace: WorkspaceSnapshot? = null,
    val catalogByKey: Map<ComponentKey, AppEntry> = emptyMap(),
    val badgeCounts: Map<String, Int> = emptyMap(),
    val badgeRevokedNoticePending: Boolean = false,
    val homeButtonSignal: Int = 0,
    val snackbarMessage: String? = null,
    val systemWallpaperIsLight: Boolean? = null,
    val isCustomWallpaperAvailable: Boolean = false,
    val iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    val settingsInitialSection: SettingsSection? = null,
) {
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

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LauncherShellViewModel @Inject constructor(
    private val settingsRepository: LauncherSettingsRepository,
    private val appCatalogRepository: AppCatalogRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val launcherAppsGateway: LauncherAppsGateway,
    private val wallpaperGateway: WallpaperGateway,
    private val roleGateway: RoleGateway,
    private val launchAppUseCase: LaunchAppUseCase,
    private val badgeStore: NotificationBadgeStore,
    private val badgeGateway: NotificationBadgeGateway,
    val widgetHostManager: AppWidgetHostManager,
    val iconLoader: IconCacheAndLoader,
    val iconPackGateway: IconPackGateway,
    val controlPanelGateway: ControlPanelGateway,
) : ViewModel() {

    private val isTabletFlow = MutableStateFlow(false)
    private val overlayFlow = MutableStateFlow<ShellOverlay>(ShellOverlay.None)
    private val widgetPageFlow = MutableStateFlow<PageId?>(null)
    private val envSignalsFlow = MutableStateFlow(wallpaperGateway.readEnvironmentSignals())
    private val systemWallpaperIsLightFlow = MutableStateFlow(wallpaperGateway.readSystemWallpaperIsLight())
    private val isDefaultFlow = MutableStateFlow(roleGateway.isDefaultHomeLauncher())
    private val homeSignalFlow = MutableStateFlow(0)
    private val snackbarFlow = MutableStateFlow<String?>(null)
    private val settingsInitialSectionFlow = MutableStateFlow<SettingsSection?>(null)
    private val reflowMutex = Mutex()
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

    private data class CoreSlice(
        val settings: LauncherSettings,
        val workspace: WorkspaceSnapshot,
        val apps: List<AppEntry>,
        val env: HardwareEnvironmentSignals,
        val isDefault: Boolean,
    )

    private val coreSliceFlow = combine(
        settingsRepository.settings,
        workspaceFlow,
        appCatalogRepository.allApps,
        envSignalsFlow,
        isDefaultFlow,
    ) { settings, workspace, apps, env, isDefault ->
        CoreSlice(settings, workspace, apps, env, isDefault)
    }

    private data class UiSlice(
        val overlay: ShellOverlay,
        val widgetPageId: PageId?,
        val badges: Map<String, Int>,
        val badgeRevoked: Boolean,
        val homeSignal: Int,
        val settingsInitialSection: SettingsSection?,
    )

    private val uiSliceFlow = combine(
        overlayFlow,
        widgetPageFlow,
        badgeStore.countsByPackage,
        badgeStore.listenerRevokedNoticePending,
        homeSignalFlow,
        settingsInitialSectionFlow,
    ) { args: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        UiSlice(
            overlay = args[0] as ShellOverlay,
            widgetPageId = args[1] as PageId?,
            badges = args[2] as Map<String, Int>,
            badgeRevoked = args[3] as Boolean,
            homeSignal = args[4] as Int,
            settingsInitialSection = args[5] as SettingsSection?,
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
        val customAvailable = wallpaperGateway.isCustomWallpaperPresent(core.settings.customWallpaperPath)
        ShellUiState(
            isReady = true,
            settings = core.settings,
            glassTier = tier,
            isDefaultHome = core.isDefault,
            overlay = ui.overlay,
            preferredWidgetPageId = ui.widgetPageId,
            workspace = core.workspace,
            catalogByKey = core.apps.associateBy { it.key },
            badgeCounts = if (core.settings.notificationBadgesEnabled) ui.badges else emptyMap(),
            badgeRevokedNoticePending = ui.badgeRevoked,
            homeButtonSignal = ui.homeSignal,
            snackbarMessage = snack,
            systemWallpaperIsLight = sysWallLight,
            isCustomWallpaperAvailable = customAvailable,
            iconOverrides = overrides,
            settingsInitialSection = ui.settingsInitialSection,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ShellUiState(),
    )

    init {
        syncCatalogAndWorkspace(uninstalledPackages = emptySet())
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
            launcherAppsGateway.catalogInvalidations.collect { removedPackages ->
                iconLoader.invalidateAll()
                syncCatalogAndWorkspace(uninstalledPackages = removedPackages)
            }
        }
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
        reflowMutex.withLock {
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

    private suspend fun reflowIfOutOfBounds(
        targetSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ) {
        reflowMutex.withLock {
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
    }

    private fun syncCatalogAndWorkspace(
        uninstalledPackages: Set<String>,
        overrideSpec: GridSpec? = null,
        reflowIfMismatch: Boolean = false,
    ) {
        viewModelScope.launch {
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
            if (catalog.isPrivateSpaceLocked) {
                appCatalogRepository.purgePrivateSpaceApps()
            }
            workspaceRepository.seedInitialWorkspaceIfEmpty(
                installedApps = catalog.apps,
                gridSpec = currentTargetSpec,
                reservePage0TopRow = settings.showSmartHeaderOnPage1,
            )
            if (reflowIfMismatch) {
                reflowIfOutOfBounds(
                    targetSpec = currentTargetSpec,
                    reservePage0TopRow = settings.showSmartHeaderOnPage1,
                )
            }
            val removedWidgetIds = workspaceRepository.reconcileInstalledPackages(
                presentKeys = catalog.apps.mapTo(HashSet()) { it.key },
                uninstalledPackages = uninstalledPackages,
            )
            removedWidgetIds.forEach { widgetHostManager.deleteWidgetId(it.value) }
            if (newlyInstalled.isNotEmpty() && settings.autoAddNewAppsToHome && !settings.desktopLocked) {
                newlyInstalled.forEach { key ->
                    workspaceRepository.addAppToHome(
                        component = key,
                        gridSpec = currentTargetSpec,
                        reservePage0TopRow = settings.showSmartHeaderOnPage1,
                    )
                }
            }
        }
    }

    fun onOnboardingCompleted(isTabletViewport: Boolean) {
        isTabletFlow.value = isTabletViewport
        onActivityResumed()
        syncCatalogAndWorkspace(
            uninstalledPackages = emptySet(),
            overrideSpec = null,
            reflowIfMismatch = true,
        )
    }

    fun onActivityResumed() {
        envSignalsFlow.value = wallpaperGateway.readEnvironmentSignals()
        systemWallpaperIsLightFlow.value = wallpaperGateway.readSystemWallpaperIsLight()
        isDefaultFlow.value = roleGateway.isDefaultHomeLauncher()
        if (uiState.value.isReady) {
            if (uiState.value.settings.notificationBadgesEnabled && badgeGateway.isNotificationAccessGranted()) {
                badgeGateway.requestRebindService()
            }
        } else {
            viewModelScope.launch {
                val persisted = settingsRepository.settings.first()
                if (persisted.notificationBadgesEnabled && badgeGateway.isNotificationAccessGranted()) {
                    badgeGateway.requestRebindService()
                }
            }
        }
    }

    fun refreshSystemWallpaperPolarity() {
        systemWallpaperIsLightFlow.value = wallpaperGateway.readSystemWallpaperIsLight()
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
        evictWallpaperBitmapCache()
    }

    fun buildRequestRoleIntent() = roleGateway.createRequestDefaultHomeIntent()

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
        if (!controlPanelGateway.expandNotificationShade() && unavailableNotice.isNotBlank()) {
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

    fun renameFolder(folderId: ItemId, title: String) {
        if (uiState.value.settings.desktopLocked) return
        viewModelScope.launch {
            workspaceRepository.renameFolder(folderId, title)
        }
    }

    fun sortFolderAlphabetically(folderId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        viewModelScope.launch {
            workspaceRepository.sortFolderAlphabetically(folderId)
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
        viewModelScope.launch {
            val added = workspaceRepository.addAppsToFolder(folderId, components)
            onResult(added)
        }
    }

    fun removeChildFromFolder(childItemId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            workspaceRepository.extractChildFromFolder(
                childItemId = childItemId,
                reservePage0TopRow = reserveTopRow,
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

    fun removeWidgetItem(itemId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        viewModelScope.launch {
            val ids = workspaceRepository.removeItemFromHome(itemId)
            ids.forEach { widgetHostManager.deleteWidgetId(it.value) }
        }
    }

    fun updateWidgetStackActiveIndex(stackId: ItemId, index: Int) {
        viewModelScope.launch {
            workspaceRepository.setWidgetStackActiveIndex(stackId, index)
        }
    }

    fun reorderWidgetStack(stackId: ItemId, fromIndex: Int, toIndex: Int) {
        if (uiState.value.settings.desktopLocked) return
        viewModelScope.launch {
            workspaceRepository.reorderWidgetStack(stackId, fromIndex, toIndex)
        }
    }

    fun unstackWidget(
        stackId: ItemId,
        childWidgetId: ItemId,
        unstackedNotice: String,
        noSpaceNotice: String,
    ) {
        if (uiState.value.settings.desktopLocked) return
        val spec = uiState.value.workspace?.gridSpec ?: return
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

    fun setAppLocked(key: ComponentKey, locked: Boolean) {
        viewModelScope.launch {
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
            when (val result = launchAppUseCase.prepareLaunch(target)) {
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

    fun onBiometricAuthResult(target: LaunchTarget, authenticated: Boolean, failedNotice: String) {
        _biometricPromptFlow.value = null
        if (authenticated) {
            viewModelScope.launch {
                when (launchAppUseCase.executeLaunch(target)) {
                    is LaunchAppResult.Success -> {
                        if (overlayFlow.value != ShellOverlay.None) {
                            overlayFlow.value = ShellOverlay.None
                        }
                    }
                    is LaunchAppResult.Failed -> {
                        snackbarFlow.value = failedNotice
                    }
                    is LaunchAppResult.QuietModeUnpausing -> Unit
                    else -> Unit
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
