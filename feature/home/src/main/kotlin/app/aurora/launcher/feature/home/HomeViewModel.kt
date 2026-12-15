package app.aurora.launcher.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.AppSwipeActionType
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.DropResolution
import app.aurora.launcher.core.model.DropTarget
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.HomeUiMode
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LauncherStylePreset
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
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.LauncherAppsGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class QuickActionsTarget(
    val item: WorkspaceItem,
    val appEntry: AppEntry?,
    val shortcuts: List<AppShortcutItem> = emptyList(),
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val workspace: WorkspaceSnapshot = WorkspaceSnapshot(
        pages = listOf(WorkspacePage(PageId(1L), 0, emptyList())),
        dockItems = emptyList(),
        gridSpec = GridSpec(4, 6, 4),
    ),
    val catalogByKey: Map<ComponentKey, AppEntry> = emptyMap(),
    val settings: LauncherSettings = LauncherSettings(),
    val mode: HomeUiMode = HomeUiMode.Normal,
    val quickActionsTarget: QuickActionsTarget? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val workspaceRepository: WorkspaceRepository,
    private val appCatalogRepository: AppCatalogRepository,
    private val settingsRepository: LauncherSettingsRepository,
    private val launcherAppsGateway: LauncherAppsGateway,
    private val widgetHostManager: AppWidgetHostManager,
    val iconLoader: IconCacheAndLoader,
    val iconPackGateway: IconPackGateway,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
) : ViewModel() {

    private val isTabletFlow = MutableStateFlow(false)
    private val modeFlow = MutableStateFlow<HomeUiMode>(HomeUiMode.Normal)
    private val quickActionsFlow = MutableStateFlow<QuickActionsTarget?>(null)

    private val undoStack = ArrayDeque<WorkspaceSnapshot>()
    private val redoStack = ArrayDeque<WorkspaceSnapshot>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun updateHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun pushUndo(snapshot: WorkspaceSnapshot) {
        if (undoStack.size >= 20) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
        updateHistoryFlags()
    }

    fun undo() {
        if (uiState.value.settings.desktopLocked || undoStack.isEmpty()) return
        val current = uiState.value.workspace
        val target = undoStack.removeLast()
        redoStack.addLast(current)
        updateHistoryFlags()
        viewModelScope.launch {
            workspaceRepository.restoreSnapshot(target)
        }
    }

    fun redo() {
        if (uiState.value.settings.desktopLocked || redoStack.isEmpty()) return
        val current = uiState.value.workspace
        val target = redoStack.removeLast()
        undoStack.addLast(current)
        updateHistoryFlags()
        viewModelScope.launch {
            workspaceRepository.restoreSnapshot(target)
        }
    }

    fun removeSmartHeader() {
        if (uiState.value.settings.desktopLocked) return
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(showSmartHeaderOnPage1 = false) }
        }
    }

    fun addNewPage(
        onCreated: ((Int) -> Unit)? = null,
        onCreatedPageId: ((PageId) -> Unit)? = null,
        onLimitReached: (() -> Unit)? = null,
    ) {
        if (uiState.value.settings.desktopLocked) return
        val currentSnap = uiState.value.workspace
        viewModelScope.launch {
            val spec = currentSnap.gridSpec
            val newPageId = workspaceRepository.addPageIfBelowLimit(spec)
            if (newPageId == null) {
                onLimitReached?.invoke()
            } else {
                pushUndo(currentSnap)
                onCreatedPageId?.invoke(newPageId)
                onCreated?.invoke(currentSnap.pages.size)
            }
        }
    }
    private var activeDragLease: AutoCloseable? = null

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

    private fun buildInitialUiState(): HomeUiState {
        val cachedSettings = settingsRepository.currentSettingsOrNull() ?: return HomeUiState()
        val cachedApps = appCatalogRepository.cachedAppsOrNull() ?: return HomeUiState()
        val gridSpec = cachedSettings.effectiveGridSpec(isTabletFlow.value)
        val cachedWorkspace = workspaceRepository.cachedSnapshotOrNull(gridSpec) ?: return HomeUiState()
        return HomeUiState(
            isLoading = false,
            workspace = cachedWorkspace,
            catalogByKey = cachedApps.associateBy { it.key },
            settings = cachedSettings,
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        workspaceFlow,
        catalogByKeyFlow,
        settingsRepository.settings,
        modeFlow,
        quickActionsFlow,
        _canUndo,
        _canRedo,
        appCatalogRepository.iconOverrides,
    ) { args: Array<Any?> ->
        val workspace = args[0] as WorkspaceSnapshot
        @Suppress("UNCHECKED_CAST")
        val catalogByKey = args[1] as Map<ComponentKey, AppEntry>
        val settings = args[2] as LauncherSettings
        val mode = args[3] as HomeUiMode
        val quickActions = args[4] as? QuickActionsTarget
        val canUndo = args[5] as Boolean
        val canRedo = args[6] as Boolean
        @Suppress("UNCHECKED_CAST")
        val iconOverrides = args[7] as Map<ComponentKey, IconOverrideSpec>
        HomeUiState(
            isLoading = false,
            workspace = workspace,
            catalogByKey = catalogByKey,
            settings = settings,
            mode = mode,
            quickActionsTarget = quickActions,
            canUndo = canUndo,
            canRedo = canRedo,
            iconOverrides = iconOverrides,
        )
    }.flowOn(dispatchers.default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = buildInitialUiState(),
    )

    fun updateViewportTabletFlag(isTablet: Boolean) {
        isTabletFlow.value = isTablet
    }

    fun enterEditMode(): Boolean {
        if (uiState.value.settings.desktopLocked) return false
        quickActionsFlow.value = null
        modeFlow.value = HomeUiMode.EditMode(dragSession = null)
        return true
    }

    fun exitEditMode() {
        releaseDragLease()
        modeFlow.value = HomeUiMode.Normal
    }

    fun beginDrag(item: WorkspaceItem, pageIndex: Int) {
        if (uiState.value.settings.desktopLocked) return
        releaseDragLease()
        val comp = (item as? WorkspaceItem.App)?.component
        activeDragLease = workspaceRepository.acquireDragLease(
            draggedKey = comp,
            onDraggedSourceRemoved = {
                cancelDrag()
            },
        )
        modeFlow.value = HomeUiMode.EditMode(
            dragSession = app.aurora.launcher.core.model.DragSessionState(
                draggedItemId = item.id,
                sourceComponent = comp,
                originPageIndex = pageIndex,
            ),
        )
    }

    fun cancelDrag() {
        releaseDragLease()
        if (modeFlow.value is HomeUiMode.EditMode) {
            modeFlow.value = HomeUiMode.EditMode(dragSession = null)
        }
    }

    fun completeDrop(
        draggedItemId: ItemId,
        target: DropTarget,
        defaultFolderTitle: String,
        onRejected: () -> Unit,
    ) {
        if (uiState.value.settings.desktopLocked) {
            releaseDragLease()
            modeFlow.value = HomeUiMode.Normal
            onRejected()
            return
        }
        val snapshot = uiState.value.workspace
        val resolution = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = draggedItemId,
            target = target,
            defaultFolderTitle = defaultFolderTitle,
        )
        releaseDragLease()
        modeFlow.value = HomeUiMode.EditMode(dragSession = null)

        if (resolution is DropResolution.Reject) {
            onRejected()
            return
        }

        pushUndo(snapshot)

        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            workspaceRepository.applyDropAndPack(
                snapshot = snapshot,
                resolution = resolution,
                autoReflow = uiState.value.settings.autoReflowGrid,
                reservePage0TopRow = reserveTopRow,
            )
        }
    }

    fun moveItemByAccessibility(
        item: WorkspaceItem,
        dx: Int,
        dy: Int,
        defaultFolderTitle: String,
    ) {
        if (uiState.value.settings.desktopLocked) return
        val snapshot = uiState.value.workspace
        val (pageId, curX, curY) = when (item) {
            is WorkspaceItem.App -> {
                val p = item.placement as? LeafPlacement.Desktop ?: return
                Triple(p.pageId, p.cellX, p.cellY)
            }
            is WorkspaceItem.PinnedShortcut -> {
                val p = item.placement as? LeafPlacement.Desktop ?: return
                Triple(p.pageId, p.cellX, p.cellY)
            }
            is WorkspaceItem.Folder -> {
                val p = item.placement as? app.aurora.launcher.core.model.ContainerPlacement.Desktop ?: return
                Triple(p.pageId, p.cellX, p.cellY)
            }
            is WorkspaceItem.Widget -> Triple(item.pageId, item.cellX, item.cellY)
            is WorkspaceItem.WidgetStack -> Triple(item.pageId, item.cellX, item.cellY)
        }
        val (spanX, spanY) = GridOccupancyEngine.itemSpan(item)
        val targetX = (curX + dx).coerceIn(0, (snapshot.gridSpec.columns - spanX).coerceAtLeast(0))
        val targetY = (curY + dy).coerceIn(0, (snapshot.gridSpec.rows - spanY).coerceAtLeast(0))
        val target = DropTarget.DesktopCell(pageId = pageId, cellX = targetX, cellY = targetY)
        val resolution = GridOccupancyEngine.resolveDrop(snapshot, item.id, target, defaultFolderTitle)
        if (resolution !is DropResolution.Reject) {
            pushUndo(snapshot)
            val autoReflow = uiState.value.settings.autoReflowGrid
            val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
            viewModelScope.launch {
                workspaceRepository.applyDropAndPack(
                    snapshot = snapshot,
                    resolution = resolution,
                    autoReflow = autoReflow,
                    reservePage0TopRow = reserveTopRow,
                )
            }
        }
    }

    fun moveItemToNextPageByAccessibility(
        item: WorkspaceItem,
        defaultFolderTitle: String,
        onLimitReached: (() -> Unit)? = null,
    ) {
        if (uiState.value.settings.desktopLocked) return
        val snapshot = uiState.value.workspace
        val settings = uiState.value.settings
        val currentPageId = when (item) {
            is WorkspaceItem.App -> (item.placement as? LeafPlacement.Desktop)?.pageId
            is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Desktop)?.pageId
            is WorkspaceItem.Folder -> (item.placement as? app.aurora.launcher.core.model.ContainerPlacement.Desktop)?.pageId
            is WorkspaceItem.Widget -> item.pageId
            is WorkspaceItem.WidgetStack -> item.pageId
        } ?: return

        val visiblePages = snapshot.pages.filter { it.id.value !in settings.hiddenPageIds }.ifEmpty { snapshot.pages }
        val curIdx = visiblePages.indexOfFirst { it.id == currentPageId }
        if (curIdx < 0) return

        val (spanX, spanY) = GridOccupancyEngine.itemSpan(item)
        viewModelScope.launch {
            val nextPage = visiblePages.getOrNull(curIdx + 1)
            val targetPageId: PageId
            val targetCell: Pair<Int, Int>
            val effectiveSnapshot: WorkspaceSnapshot
            if (nextPage != null) {
                val minRow = if (nextPage.position == 0 && settings.showSmartHeaderOnPage1 && snapshot.gridSpec.rows > 1) 1 else 0
                val free = GridOccupancyEngine.findFirstFreeSpan(
                    items = nextPage.items,
                    columns = snapshot.gridSpec.columns,
                    rows = snapshot.gridSpec.rows,
                    spanX = spanX,
                    spanY = spanY,
                    minRow = minRow,
                ) ?: (0 to minRow)
                targetPageId = nextPage.id
                targetCell = free
                effectiveSnapshot = snapshot
            } else {
                val createdPageId = workspaceRepository.addPageIfBelowLimit(snapshot.gridSpec)
                if (createdPageId == null) {
                    onLimitReached?.invoke()
                    return@launch
                }
                targetPageId = createdPageId
                targetCell = 0 to 0
                val updatedPages = if (snapshot.pages.any { it.id == createdPageId }) {
                    snapshot.pages
                } else {
                    snapshot.pages + WorkspacePage(createdPageId, snapshot.pages.size, emptyList())
                }
                effectiveSnapshot = snapshot.copy(pages = updatedPages)
            }

            val target = DropTarget.DesktopCell(
                pageId = targetPageId,
                cellX = targetCell.first,
                cellY = targetCell.second,
            )
            val resolution = GridOccupancyEngine.resolveDrop(effectiveSnapshot, item.id, target, defaultFolderTitle)
            if (resolution !is DropResolution.Reject) {
                pushUndo(snapshot)
                workspaceRepository.applyDropAndPack(
                    snapshot = effectiveSnapshot,
                    resolution = resolution,
                    autoReflow = settings.autoReflowGrid,
                    reservePage0TopRow = settings.showSmartHeaderOnPage1,
                )
            }
        }
    }

    fun moveItemToExplicitDestination(
        itemId: ItemId,
        target: DropTarget,
        defaultFolderTitle: String,
    ) {
        if (uiState.value.settings.desktopLocked) return
        val snapshot = uiState.value.workspace
        val resolution = GridOccupancyEngine.resolveDrop(snapshot, itemId, target, defaultFolderTitle)
        if (resolution !is DropResolution.Reject) {
            pushUndo(snapshot)
            val autoReflow = uiState.value.settings.autoReflowGrid
            val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
            viewModelScope.launch {
                workspaceRepository.applyDropAndPack(
                    snapshot = snapshot,
                    resolution = resolution,
                    autoReflow = autoReflow,
                    reservePage0TopRow = reserveTopRow,
                )
            }
        }
    }

    fun openQuickActions(item: WorkspaceItem) {
        val appEntry = (item as? WorkspaceItem.App)?.let { uiState.value.catalogByKey[it.component] }
        quickActionsFlow.value = QuickActionsTarget(
            item = item,
            appEntry = appEntry,
            shortcuts = emptyList(),
        )
        modeFlow.value = HomeUiMode.QuickActions(item.id)
        if (item is WorkspaceItem.App) {
            viewModelScope.launch {
                val loadedShortcuts = launcherAppsGateway.queryAppShortcuts(item.component)
                val current = quickActionsFlow.value
                if (current?.item?.id == item.id) {
                    quickActionsFlow.value = current.copy(shortcuts = loadedShortcuts)
                }
            }
        }
    }

    fun dismissQuickActions() {
        quickActionsFlow.value = null
        if (modeFlow.value is HomeUiMode.QuickActions) {
            modeFlow.value = HomeUiMode.Normal
        }
    }

    fun removeItemFromHome(itemId: ItemId) {
        if (uiState.value.settings.desktopLocked) return
        dismissQuickActions()
        pushUndo(uiState.value.workspace)
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            val removedWidgetIds = workspaceRepository.removeItemFromHome(itemId)
            removedWidgetIds.forEach { widgetHostManager.deleteWidgetId(it.value) }
            if (uiState.value.settings.autoReflowGrid) {
                workspaceRepository.packWorkspace(
                    gridSpec = uiState.value.workspace.gridSpec,
                    reservePage0TopRow = reserveTopRow,
                )
            }
        }
    }

    fun pinAppShortcut(shortcut: AppShortcutItem, onResult: (Boolean) -> Unit) {
        if (uiState.value.settings.desktopLocked) {
            onResult(false)
            return
        }
        dismissQuickActions()
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            val ok = workspaceRepository.pinShortcut(
                shortcutId = shortcut.id,
                packageName = shortcut.packageName,
                userSerial = shortcut.userSerial,
                label = shortcut.shortLabel,
                gridSpec = uiState.value.workspace.gridSpec,
                reservePage0TopRow = reserveTopRow,
            )
            onResult(ok)
        }
    }

    fun launchPinnedShortcut(item: WorkspaceItem.PinnedShortcut) {
        launcherAppsGateway.launchShortcut(
            packageName = item.packageName,
            shortcutId = item.shortcutId,
            userSerial = item.userSerial,
        )
    }

    fun launchDynamicShortcut(shortcut: AppShortcutItem) {
        dismissQuickActions()
        launcherAppsGateway.launchShortcut(
            packageName = shortcut.packageName,
            shortcutId = shortcut.id,
            userSerial = shortcut.userSerial,
        )
    }

    fun toggleLockApp(key: ComponentKey, currentlyLocked: Boolean) {
        dismissQuickActions()
        val targetLocked = !currentlyLocked
        viewModelScope.launch {
            appCatalogRepository.setAppLocked(key, targetLocked)
            if (targetLocked && !uiState.value.settings.biometricAppLockEnabled) {
                settingsRepository.updateSettings { it.copy(biometricAppLockEnabled = true) }
            }
        }
    }

    fun hideApp(key: ComponentKey) {
        dismissQuickActions()
        viewModelScope.launch {
            appCatalogRepository.setAppHidden(key, true)
        }
    }

    fun openAppInfo(key: ComponentKey) {
        dismissQuickActions()
        launcherAppsGateway.openAppInfo(key)
    }

    fun requestUninstall(key: ComponentKey) {
        dismissQuickActions()
        launcherAppsGateway.requestUninstall(key)
    }

    fun shareApp(key: ComponentKey, label: String, formattedMessage: String) {
        dismissQuickActions()
        launcherAppsGateway.shareApp(
            key = key,
            label = label,
            formattedMessage = formattedMessage,
        )
    }

    fun setIconOverride(spec: IconOverrideSpec) {
        val previous = uiState.value.iconOverrides[spec.component]
        val activePack = uiState.value.settings.selectedIconPackPackage
        viewModelScope.launch {
            appCatalogRepository.setIconOverride(spec)
            val oldPath = previous?.customImagePath
            withContext(dispatchers.io) {
                if (!oldPath.isNullOrBlank() && oldPath != spec.customImagePath) {
                    iconLoader.deleteCustomIconOverrideFile(oldPath)
                }
                iconLoader.evict(spec.component, activePack, previous)
                iconLoader.evict(spec.component, activePack, spec)
            }
        }
    }

    fun clearIconOverride(key: ComponentKey) {
        val previous = uiState.value.iconOverrides[key]
        val activePack = uiState.value.settings.selectedIconPackPackage
        viewModelScope.launch {
            appCatalogRepository.clearIconOverride(key)
            withContext(dispatchers.io) {
                iconLoader.deleteCustomIconOverrideFile(previous?.customImagePath)
                iconLoader.evict(key, activePack, previous)
            }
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

    fun setPerAppSwipeAction(key: ComponentKey, action: PerAppSwipeAction?) {
        val compactKey = key.asCompactKey()
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val updated = cur.perAppSwipeUpActions.toMutableMap()
                if (action == null || action.type == AppSwipeActionType.NONE) {
                    updated.remove(compactKey)
                } else {
                    updated[compactKey] = action
                }
                cur.copy(perAppSwipeUpActions = updated)
            }
        }
    }

    fun setWallpaperStyle(style: WallpaperStyle) {
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                if (cur.wallpaperStyle == style) cur else cur.copy(wallpaperStyle = style)
            }
        }
    }

    fun applyStylePreset(preset: LauncherStylePreset) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.applyStylePreset(preset) }
        }
    }

    fun setHomeLayoutStyle(style: HomeLayoutStyle) {
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                if (cur.homeLayoutStyle == style) cur else cur.copy(homeLayoutStyle = style)
            }
        }
    }

    fun setIconVisualStyle(style: IconVisualStyle) {
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val mono = style == IconVisualStyle.MONOCHROME
                if (cur.iconVisualStyle == style && cur.monochromeIcons == mono) {
                    cur
                } else {
                    cur.copy(
                        iconVisualStyle = style,
                        monochromeIcons = mono,
                    )
                }
            }
        }
    }

    fun cycleWallpaperStyle(onChanged: ((WallpaperStyle) -> Unit)? = null) {
        viewModelScope.launch {
            val customPath = uiState.value.settings.customWallpaperPath
            val hasValidCustom = if (!customPath.isNullOrBlank()) {
                withContext(dispatchers.io) {
                    runCatching { File(customPath).let { it.isFile && it.length() > 0L } }.getOrDefault(false)
                }
            } else {
                false
            }
            var selectedNext: WallpaperStyle? = null
            settingsRepository.updateSettings { cur ->
                val next = cur.nextWallpaperStyleInCycle(hasValidCustomWallpaper = hasValidCustom)
                selectedNext = next
                cur.copy(wallpaperStyle = next)
            }
            selectedNext?.let { onChanged?.invoke(it) }
        }
    }

    fun packWorkspace() {
        if (uiState.value.settings.desktopLocked) return
        val spec = uiState.value.workspace.gridSpec
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        pushUndo(uiState.value.workspace)
        viewModelScope.launch {
            workspaceRepository.packWorkspace(spec, reservePage0TopRow = reserveTopRow)
        }
    }

    fun sortCurrentPage(
        pageId: PageId,
        order: PageSortOrder,
        onResult: ((Boolean) -> Unit)? = null,
    ) {
        if (uiState.value.settings.desktopLocked) {
            onResult?.invoke(false)
            return
        }
        val currentSnap = uiState.value.workspace
        val settings = uiState.value.settings
        val catalog = uiState.value.catalogByKey
        val targetPage = currentSnap.pages.firstOrNull { it.id == pageId }
        if (targetPage == null) {
            onResult?.invoke(false)
            return
        }

        val labelByItemId = HashMap<ItemId, String>(targetPage.items.size)
        val categoryByItemId = HashMap<ItemId, String>(targetPage.items.size)
        for (item in targetPage.items) {
            when (item) {
                is WorkspaceItem.App -> {
                    val entry = catalog[item.component]
                    val fallbackLabel = entry?.label ?: item.component.packageName.substringAfterLast('.')
                    labelByItemId[item.id] = settings.effectiveAppLabel(item.component, fallbackLabel)
                    val userOverride = entry?.userGroupOverride
                    val group = when {
                        entry == null -> AppLibraryClassifier.classify(packageName = item.component.packageName)
                        userOverride != null -> userOverride
                        entry.libraryGroup != LibraryGroup.OTHER -> entry.libraryGroup
                        else -> AppLibraryClassifier.classify(
                            packageName = item.component.packageName,
                            userOverride = null,
                            systemCategory = entry.systemCategory,
                        )
                    }
                    categoryByItemId[item.id] = group.name
                }
                is WorkspaceItem.Folder -> {
                    labelByItemId[item.id] = item.title
                    categoryByItemId[item.id] = "0_FOLDERS"
                }
                is WorkspaceItem.PinnedShortcut -> {
                    labelByItemId[item.id] = item.label
                    categoryByItemId[item.id] = "SHORTCUTS"
                }
                is WorkspaceItem.Widget,
                is WorkspaceItem.WidgetStack,
                -> Unit
            }
        }

        val reserveTopRow = settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            val changed = workspaceRepository.sortPage(
                pageId = pageId,
                order = order,
                labelByItemId = labelByItemId,
                categoryByItemId = categoryByItemId,
                reservePage0TopRow = reserveTopRow,
            )
            if (changed) {
                pushUndo(currentSnap)
            }
            onResult?.invoke(changed)
        }
    }

    fun togglePageVisibility(pageId: PageId) {
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                val hidden = cur.hiddenPageIds.toMutableSet()
                if (pageId.value in hidden) {
                    hidden.remove(pageId.value)
                } else {
                    val allPageIds = uiState.value.workspace.pages.map { it.id.value }.toSet()
                    val remainingVisible = allPageIds - hidden - setOf(pageId.value)
                    if (remainingVisible.isNotEmpty()) {
                        hidden.add(pageId.value)
                    }
                }
                cur.copy(hiddenPageIds = hidden)
            }
        }
    }

    fun reorderPage(pageId: PageId, targetIndex: Int) {
        if (uiState.value.settings.desktopLocked) return
        val prevSnap = uiState.value.workspace
        viewModelScope.launch {
            val reordered = workspaceRepository.reorderPage(pageId, targetIndex)
            if (reordered) {
                pushUndo(prevSnap)
            }
        }
    }

    fun setDefaultHomePage(pageId: PageId) {
        viewModelScope.launch {
            settingsRepository.updateSettings { cur ->
                cur.copy(
                    defaultHomePageId = pageId.value,
                    hiddenPageIds = cur.hiddenPageIds - setOf(pageId.value),
                )
            }
        }
    }

    fun deletePage(pageId: PageId, onResult: (Boolean) -> Unit = {}) {
        if (uiState.value.settings.desktopLocked) {
            onResult(false)
            return
        }
        val prevSnap = uiState.value.workspace
        val spec = prevSnap.gridSpec
        val reserveTopRow = uiState.value.settings.showSmartHeaderOnPage1
        viewModelScope.launch {
            val ok = workspaceRepository.deletePage(
                pageId = pageId,
                gridSpec = spec,
                reservePage0TopRow = reserveTopRow,
            )
            if (ok) {
                pushUndo(prevSnap)
                settingsRepository.updateSettings { cur ->
                    val updatedHidden = if (pageId.value in cur.hiddenPageIds) {
                        cur.hiddenPageIds - setOf(pageId.value)
                    } else {
                        cur.hiddenPageIds
                    }
                    val updatedDefault = if (cur.defaultHomePageId == pageId.value) {
                        null
                    } else {
                        cur.defaultHomePageId
                    }
                    if (updatedHidden != cur.hiddenPageIds || updatedDefault != cur.defaultHomePageId) {
                        cur.copy(hiddenPageIds = updatedHidden, defaultHomePageId = updatedDefault)
                    } else {
                        cur
                    }
                }
            }
            onResult(ok)
        }
    }

    private fun releaseDragLease() {
        activeDragLease?.close()
        activeDragLease = null
    }

    override fun onCleared() {
        releaseDragLease()
        super.onCleared()
    }
}
