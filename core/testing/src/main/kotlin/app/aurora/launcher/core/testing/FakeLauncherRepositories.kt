package app.aurora.launcher.core.testing

import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.BackupRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.ProfileEnvironmentState
import app.aurora.launcher.core.data.repository.SearchHistoryRepository
import app.aurora.launcher.core.data.repository.SnapshotSummary
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.ContextualRecommendationEngine
import app.aurora.launcher.core.model.DropResolution
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.UsageSlotSignal
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FakeSettingsRepository(
    initial: LauncherSettings = LauncherSettings(),
) : LauncherSettingsRepository {
    private val state = MutableStateFlow(initial)
    val currentSettings: LauncherSettings get() = state.value
    override val settings: Flow<LauncherSettings> = state
    override suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        state.update(transform)
    }
    override suspend fun resetToDefaults() {
        state.value = LauncherSettings()
    }
}

class FakeAppCatalogRepository(
    initialApps: List<AppEntry> = emptyList(),
) : AppCatalogRepository {
    private val state = MutableStateFlow(initialApps)
    private val privateSpaceLockedFlow = MutableStateFlow(false)
    private val profileEnvironmentFlow = MutableStateFlow(ProfileEnvironmentState())
    private val iconOverridesState = MutableStateFlow<Map<ComponentKey, IconOverrideSpec>>(emptyMap())
    private val usageSlotsState = MutableStateFlow<List<UsageSlotSignal>>(emptyList())
    private val syncMutex = Mutex()

    override val allApps: Flow<List<AppEntry>> = state
    override val recentlyAddedApps: Flow<List<AppEntry>> = state.map { it.filter { a -> !a.isHidden }.take(8) }
    override val frequentlyUsedApps: Flow<List<AppEntry>> = state.map { it.filter { a -> !a.isHidden && a.launchCount > 0 }.take(8) }
    override val contextualRecommendedApps: Flow<List<AppEntry>> = combine(state, usageSlotsState) { apps, signals ->
        val now = System.currentTimeMillis()
        ContextualRecommendationEngine.rankRecommendations(
            apps = apps,
            slotSignals = signals,
            currentBucket = ContextualRecommendationEngine.bucketForEpochMs(now),
            nowEpochMs = now,
            limit = 8,
        )
    }
    override val iconOverrides: Flow<Map<ComponentKey, IconOverrideSpec>> = iconOverridesState
    override val isPrivateSpaceLocked: Flow<Boolean> = privateSpaceLockedFlow
    override val profileEnvironment: Flow<ProfileEnvironmentState> = profileEnvironmentFlow

    override suspend fun syncInstalledApps(
        installed: List<AppEntry>,
        isPrivateSpaceLocked: Boolean,
        profileEnvironment: ProfileEnvironmentState,
    ): List<ComponentKey> = syncMutex.withLock {
        val priorKeys = state.value.map { it.key }.toSet()
        val newlyAdded = if (priorKeys.isEmpty()) {
            emptyList()
        } else {
            installed
                .asSequence()
                .filter { it.profileBadge != ProfileBadge.PRIVATE && it.key !in priorKeys }
                .map { it.key }
                .distinct()
                .toList()
        }
        state.value = installed
        val effectivePrivateLocked = isPrivateSpaceLocked || profileEnvironment.isPrivateSpaceLocked
        privateSpaceLockedFlow.value = effectivePrivateLocked
        profileEnvironmentFlow.value = profileEnvironment.copy(isPrivateSpaceLocked = effectivePrivateLocked)
        newlyAdded
    }
    override suspend fun purgePrivateSpaceApps(): Boolean {
        val hadPrivate = state.value.any { it.profileBadge == ProfileBadge.PRIVATE }
        if (!hadPrivate) return false
        state.update { list -> list.filter { it.profileBadge != ProfileBadge.PRIVATE } }
        return true
    }
    override suspend fun recordAppLaunch(key: ComponentKey, epochMs: Long) {
        state.update { list ->
            list.map { if (it.key == key) it.copy(launchCount = it.launchCount + 1, lastLaunchEpochMs = epochMs) else it }
        }
        val bucket = ContextualRecommendationEngine.bucketForEpochMs(epochMs)
        usageSlotsState.update { slots ->
            val existing = slots.firstOrNull { it.key == key && it.timeBucket == bucket }
            val updated = UsageSlotSignal(
                key = key,
                timeBucket = bucket,
                launchCount = (existing?.launchCount ?: 0) + 1,
                lastLaunchEpochMs = epochMs,
            )
            slots.filterNot { it.key == key && it.timeBucket == bucket } + updated
        }
    }
    override suspend fun setAppHidden(key: ComponentKey, hidden: Boolean) {
        state.update { list -> list.map { if (it.key == key) it.copy(isHidden = hidden) else it } }
    }
    override suspend fun setAppLocked(key: ComponentKey, locked: Boolean) {
        state.update { list -> list.map { if (it.key == key) it.copy(isLocked = locked) else it } }
    }
    override suspend fun setCategoryOverride(key: ComponentKey, group: LibraryGroup?) {
        state.update { list -> list.map { if (it.key == key) it.copy(userGroupOverride = group) else it } }
    }
    override suspend fun setIconOverride(spec: IconOverrideSpec) {
        iconOverridesState.update { it + (spec.component to spec) }
    }
    override suspend fun clearIconOverride(key: ComponentKey) {
        iconOverridesState.update { it - key }
    }
}

class FakeSearchHistoryRepository(
    initialQueries: List<String> = emptyList(),
) : SearchHistoryRepository {
    private val queries = MutableStateFlow<List<String>>(initialQueries)
    override val recentQueries: Flow<List<String>> = queries
    override suspend fun recordQuery(query: String) {
        val t = query.trim()
        if (t.isNotEmpty()) queries.update { (listOf(t) + it.filter { q -> q != t }).take(50) }
    }
    override suspend fun clearHistory() {
        queries.value = emptyList()
    }
}

class FakeWorkspaceRepository(
    initialSnapshot: WorkspaceSnapshot = WorkspaceSnapshot(
        pages = listOf(WorkspacePage(PageId(1L), 0, emptyList())),
        dockItems = emptyList(),
        gridSpec = GridSpec(4, 6, 4),
    ),
) : WorkspaceRepository {
    val current = MutableStateFlow(initialSnapshot)
    private var hasSeededOrInitialized: Boolean =
        initialSnapshot.pages.any { it.items.isNotEmpty() } || initialSnapshot.dockItems.isNotEmpty()
    override val snapshots: Flow<List<SnapshotSummary>> = MutableStateFlow(emptyList())

    override fun observeWorkspace(gridSpecFlow: Flow<GridSpec>): Flow<WorkspaceSnapshot> =
        combine(current, gridSpecFlow) { snap, spec -> snap.copy(gridSpec = spec) }

    override suspend fun seedInitialWorkspaceIfEmpty(
        installedApps: List<AppEntry>,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
        preferredDockKeys: List<ComponentKey>,
        preferredDockKeysProvider: (suspend () -> List<ComponentKey>)?,
    ): Boolean {
        if (hasSeededOrInitialized) return false
        if (current.value.pages.all { it.items.isEmpty() } && current.value.dockItems.isEmpty()) {
            hasSeededOrInitialized = true
            val effectivePreferred = preferredDockKeys.ifEmpty {
                preferredDockKeysProvider?.invoke().orEmpty()
            }
            val visible = installedApps.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }
            val dockApps = ArrayList<AppEntry>(minOf(gridSpec.dockSlots, visible.size))
            val usedKeys = HashSet<ComponentKey>()
            val usedPackages = HashSet<String>()
            val visibleByKey = visible.associateBy { it.key }
            for (prefKey in effectivePreferred) {
                if (dockApps.size >= gridSpec.dockSlots) break
                val match = visibleByKey[prefKey] ?: visible.firstOrNull {
                    it.key !in usedKeys &&
                        it.key.packageName == prefKey.packageName &&
                        it.key.userSerial == prefKey.userSerial
                }
                if (match != null && match.key.packageName !in usedPackages && usedKeys.add(match.key)) {
                    usedPackages.add(match.key.packageName)
                    dockApps.add(match)
                }
            }
            for (app in visible) {
                if (dockApps.size >= gridSpec.dockSlots) break
                if (app.key.packageName !in usedPackages && usedKeys.add(app.key)) {
                    usedPackages.add(app.key.packageName)
                    dockApps.add(app)
                }
            }
            val dock = dockApps.mapIndexed { i, app ->
                WorkspaceItem.App(ItemId(100L + i), LeafPlacement.Dock(i), app.key)
            }
            val startRow = if (reservePage0TopRow && gridSpec.rows > 1) 1 else 0
            val capacity = gridSpec.columns * (gridSpec.rows - startRow).coerceAtLeast(1)
            val desk = visible.filter { it.key !in usedKeys }.take(capacity).mapIndexed { i, app ->
                WorkspaceItem.App(
                    ItemId(200L + i),
                    LeafPlacement.Desktop(PageId(1L), i % gridSpec.columns, startRow + i / gridSpec.columns),
                    app.key,
                )
            }
            current.value = WorkspaceSnapshot(
                pages = listOf(WorkspacePage(PageId(1L), 0, desk)),
                dockItems = dock,
                gridSpec = gridSpec,
            )
            return true
        }
        return false
    }

    var dropAndPackCallCount = 0
    val addedAppsToHome: MutableList<ComponentKey> = mutableListOf()
    private var nextSyntheticId: Long = 1_000L

    override suspend fun applyDrop(snapshot: WorkspaceSnapshot, resolution: DropResolution) {
        if (resolution is DropResolution.Reject) return
        val draggedId = when (resolution) {
            is DropResolution.MoveToDesktop -> resolution.itemId
            is DropResolution.MoveToDock -> resolution.itemId
            is DropResolution.CreateFolder -> resolution.draggedAppId
            is DropResolution.AddToFolder -> resolution.draggedAppId
            is DropResolution.MergeIntoWidgetStack -> resolution.draggedWidgetId
            is DropResolution.SwapItems -> resolution.movedItemId
            is DropResolution.SwapDesktopAndDock -> resolution.draggedItemId
            is DropResolution.Reject -> return
        }
        var dragged: WorkspaceItem? = null
        fun strip(items: List<WorkspaceItem>): List<WorkspaceItem> = items.mapNotNull { item ->
            when {
                item.id == draggedId -> {
                    dragged = item
                    null
                }
                item is WorkspaceItem.Folder -> {
                    val hit = item.children.firstOrNull { it.id == draggedId }
                    if (hit != null) {
                        dragged = hit
                        item.copy(children = item.children.filter { it.id != draggedId })
                    } else {
                        item
                    }
                }
                else -> item
            }
        }
        val withoutDragged = snapshot.copy(
            pages = snapshot.pages.map { it.copy(items = strip(it.items)) },
            dockItems = strip(snapshot.dockItems),
        )
        val draggedItem = dragged ?: return
        val updated = when (resolution) {
            is DropResolution.MoveToDesktop -> {
                val moved = GridOccupancyEngine.rebindDesktopPosition(
                    draggedItem,
                    resolution.pageId,
                    resolution.cellX,
                    resolution.cellY,
                )
                withoutDragged.copy(
                    pages = withoutDragged.pages.map { p ->
                        if (p.id == resolution.pageId) p.copy(items = p.items + moved) else p
                    },
                )
            }
            is DropResolution.MoveToDock -> {
                val dockList = withoutDragged.dockItems.toMutableList()
                val idx = resolution.rank.coerceIn(0, dockList.size)
                val moved = when (draggedItem) {
                    is WorkspaceItem.App -> draggedItem.copy(placement = LeafPlacement.Dock(idx))
                    is WorkspaceItem.PinnedShortcut -> draggedItem.copy(placement = LeafPlacement.Dock(idx))
                    is WorkspaceItem.Folder -> draggedItem.copy(placement = ContainerPlacement.Dock(idx))
                    else -> return
                }
                dockList.add(idx, moved)
                withoutDragged.copy(dockItems = dockList)
            }
            is DropResolution.SwapItems -> {
                val moved = GridOccupancyEngine.rebindDesktopPosition(
                    draggedItem,
                    resolution.movedPageId,
                    resolution.movedCellX,
                    resolution.movedCellY,
                )
                val displaced = (snapshot.pages.flatMap { it.items } + snapshot.dockItems)
                    .firstOrNull { it.id == resolution.displacedItemId } ?: return
                val displacedMoved = GridOccupancyEngine.rebindDesktopPosition(
                    displaced,
                    resolution.displacedPageId,
                    resolution.displacedCellX,
                    resolution.displacedCellY,
                )
                val cleaned = snapshot.copy(
                    pages = snapshot.pages.map { p ->
                        p.copy(items = p.items.filterNot { it.id == draggedItem.id || it.id == displaced.id })
                    },
                    dockItems = snapshot.dockItems.filterNot { it.id == draggedItem.id || it.id == displaced.id },
                )
                cleaned.copy(
                    pages = cleaned.pages.map { p ->
                        val add = mutableListOf<WorkspaceItem>()
                        if (p.id == resolution.movedPageId) add.add(moved)
                        if (p.id == resolution.displacedPageId) add.add(displacedMoved)
                        if (add.isNotEmpty()) p.copy(items = p.items + add) else p
                    },
                )
            }
            is DropResolution.SwapDesktopAndDock -> {
                val movedToDock = when (draggedItem) {
                    is WorkspaceItem.App -> draggedItem.copy(placement = LeafPlacement.Dock(resolution.targetDockRank))
                    is WorkspaceItem.PinnedShortcut -> draggedItem.copy(placement = LeafPlacement.Dock(resolution.targetDockRank))
                    is WorkspaceItem.Folder -> draggedItem.copy(placement = ContainerPlacement.Dock(resolution.targetDockRank))
                    else -> return
                }
                val displaced = withoutDragged.dockItems.firstOrNull { it.id == resolution.displacedDockItemId } ?: return
                val displacedDesktop = GridOccupancyEngine.rebindDesktopPosition(
                    displaced,
                    resolution.displacedPageId,
                    resolution.displacedCellX,
                    resolution.displacedCellY,
                )
                val nextDock = withoutDragged.dockItems.map { if (it.id == displaced.id) movedToDock else it }
                val nextPages = withoutDragged.pages.map { p ->
                    if (p.id == resolution.displacedPageId) p.copy(items = p.items + displacedDesktop) else p
                }
                withoutDragged.copy(pages = nextPages, dockItems = nextDock)
            }
            else -> snapshot
        }
        current.value = GridOccupancyEngine.normalizeSnapshot(updated, pruneEmptyPages = false)
    }
    override suspend fun applyDropAndPack(
        snapshot: WorkspaceSnapshot,
        resolution: DropResolution,
        autoReflow: Boolean,
        reservePage0TopRow: Boolean,
        smartHeaderPageId: PageId?,
    ) {
        dropAndPackCallCount++
        applyDrop(snapshot, resolution)
        if (autoReflow) {
            packWorkspace(snapshot.gridSpec, reservePage0TopRow, smartHeaderPageId)
        }
    }
    private fun snapshotContainsComponent(snap: WorkspaceSnapshot, component: ComponentKey): Boolean {
        fun listContains(items: List<WorkspaceItem>): Boolean = items.any { item ->
            when (item) {
                is WorkspaceItem.App -> item.component == component
                is WorkspaceItem.Folder -> item.children.any { it.component == component }
                else -> false
            }
        }
        return snap.pages.any { listContains(it.items) } || listContains(snap.dockItems)
    }

    override suspend fun addAppToHome(
        component: ComponentKey,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
        allowDuplicate: Boolean,
        isPrivateSpace: Boolean,
    ): Boolean {
        if (isPrivateSpace) return false
        val snap = current.value
        if (!allowDuplicate && snapshotContainsComponent(snap, component)) {
            return false
        }
        for (page in snap.pages.sortedBy { it.position }) {
            val minRow = if (page.position == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
            val free = GridOccupancyEngine.findFirstFreeSpan(
                items = page.items,
                columns = gridSpec.columns,
                rows = gridSpec.rows,
                spanX = 1,
                spanY = 1,
                minRow = minRow,
            )
            if (free != null) {
                val newItem = WorkspaceItem.App(
                    id = ItemId(nextSyntheticId++),
                    placement = LeafPlacement.Desktop(page.id, free.first, free.second),
                    component = component,
                )
                val updatedPages = snap.pages.map {
                    if (it.id == page.id) it.copy(items = it.items + newItem) else it
                }
                current.value = snap.copy(pages = updatedPages)
                addedAppsToHome.add(component)
                return true
            }
        }
        if (snap.pages.size >= GridOccupancyEngine.MAX_PAGES) return false
        val newPageId = PageId(nextSyntheticId++)
        val newApp = WorkspaceItem.App(
            id = ItemId(nextSyntheticId++),
            placement = LeafPlacement.Desktop(newPageId, 0, 0),
            component = component,
        )
        val newPage = WorkspacePage(newPageId, snap.pages.size, listOf(newApp))
        current.value = snap.copy(pages = snap.pages + newPage)
        addedAppsToHome.add(component)
        return true
    }
    override suspend fun removeItemFromHome(
        itemId: ItemId,
        gridSpec: GridSpec?,
    ): List<AppWidgetId> = emptyList()
    override suspend fun extractChildFromFolder(
        childItemId: ItemId,
        reservePage0TopRow: Boolean,
        gridSpec: GridSpec?,
    ): Boolean {
        val effectiveSpec = gridSpec ?: current.value.gridSpec
        var foundChild: WorkspaceItem.App? = null
        var foundFolder: WorkspaceItem.Folder? = null
        for (p in current.value.pages) {
            for (item in p.items) {
                if (item is WorkspaceItem.Folder) {
                    val c = item.children.firstOrNull { it.id == childItemId }
                    if (c != null) {
                        foundFolder = item
                        foundChild = c
                        break
                    }
                }
            }
            if (foundFolder != null) break
        }
        if (foundFolder == null || foundChild == null) return false

        val strippedPages = current.value.pages.map { p ->
            p.copy(
                items = p.items.map { item ->
                    if (item is WorkspaceItem.Folder && item.id == foundFolder.id) {
                        item.copy(children = item.children.filter { it.id != childItemId })
                    } else {
                        item
                    }
                },
            )
        }

        val targetPageId = when (val p = foundFolder.placement) {
            is ContainerPlacement.Desktop -> p.pageId
            is ContainerPlacement.Dock -> strippedPages.firstOrNull()?.id ?: PageId(1L)
        }
        val targetPage = strippedPages.firstOrNull { it.id == targetPageId } ?: strippedPages.first()
        val minRow = if (targetPage.position == 0 && reservePage0TopRow && effectiveSpec.rows > 1) 1 else 0
        val free = GridOccupancyEngine.findFirstFreeSpan(
            items = targetPage.items,
            columns = effectiveSpec.columns,
            rows = effectiveSpec.rows,
            spanX = 1,
            spanY = 1,
            minRow = minRow,
        ) ?: (0 to 0)
        val extractedApp = foundChild.copy(placement = LeafPlacement.Desktop(targetPage.id, free.first, free.second))

        val placedPages = strippedPages.map { p ->
            if (p.id == targetPage.id) p.copy(items = p.items + extractedApp) else p
        }
        val updated = current.value.copy(pages = placedPages)
        current.value = GridOccupancyEngine.normalizeSnapshot(updated, pruneEmptyPages = false)
        return true
    }
    override suspend fun renameFolder(folderId: ItemId, newTitle: String) {}
    override suspend fun sortFolderAlphabetically(
        folderId: ItemId,
        customAppLabels: Map<String, String>,
        gridSpec: GridSpec?,
    ) {
        val snap = current.value
        fun sortChildren(children: List<WorkspaceItem.App>): List<WorkspaceItem.App> =
            children.sortedWith(
                compareBy<WorkspaceItem.App>(
                    { child ->
                        val effectiveLabel = customAppLabels[child.component.asCompactKey()]
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?: child.component.packageName
                        AppLibraryClassifier.buildSortKey(effectiveLabel)
                    },
                    { it.id.value },
                ),
            ).mapIndexed { idx, child ->
                child.copy(placement = LeafPlacement.InFolder(folderId, idx))
            }
        val updatedPages = snap.pages.map { page ->
            page.copy(
                items = page.items.map { item ->
                    if (item is WorkspaceItem.Folder && item.id == folderId) {
                        item.copy(children = sortChildren(item.children))
                    } else item
                }
            )
        }
        val updatedDock = snap.dockItems.map { item ->
            if (item is WorkspaceItem.Folder && item.id == folderId) {
                item.copy(children = sortChildren(item.children))
            } else item
        }
        current.value = snap.copy(pages = updatedPages, dockItems = updatedDock)
    }
    override suspend fun placeWidget(
        candidate: WidgetProviderCandidate,
        appWidgetId: AppWidgetId,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        needsConfig: Boolean,
        reservePage0TopRow: Boolean,
    ): ItemId = ItemId(900L)
    override suspend fun markWidgetConfigured(appWidgetId: AppWidgetId) {}
    override suspend fun resizeWidget(itemId: ItemId, newSpanX: Int, newSpanY: Int, gridSpec: GridSpec): Boolean = true
    override suspend fun setWidgetStackActiveIndex(stackId: ItemId, activeIndex: Int) {}
    override suspend fun reorderWidgetStack(
        stackId: ItemId,
        fromIndex: Int,
        toIndex: Int,
        gridSpec: GridSpec?,
    ): Boolean {
        val before = gridSpec?.let { current.value.copy(gridSpec = it) } ?: current.value
        val after = GridOccupancyEngine.reorderWidgetStack(before, stackId, fromIndex, toIndex)
        if (after == before) return false
        current.value = after
        return true
    }
    override suspend fun unstackWidget(
        stackId: ItemId,
        childWidgetId: ItemId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        val before = current.value.copy(gridSpec = gridSpec)
        val after = GridOccupancyEngine.unstackWidget(
            snapshot = before,
            stackId = stackId,
            childWidgetId = childWidgetId,
            reservePage0TopRow = reservePage0TopRow,
        ) ?: return false
        current.value = after
        return true
    }
    override suspend fun pinShortcut(
        shortcutId: String,
        packageName: String,
        userSerial: Long,
        label: String,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        val snap = current.value
        val exists = snap.pages.any { page ->
            page.items.any {
                it is WorkspaceItem.PinnedShortcut &&
                    it.packageName == packageName &&
                    it.shortcutId == shortcutId &&
                    it.userSerial == userSerial
            }
        } || snap.dockItems.any {
            it is WorkspaceItem.PinnedShortcut &&
                it.packageName == packageName &&
                it.shortcutId == shortcutId &&
                it.userSerial == userSerial
        }
        if (exists) return false

        for (page in snap.pages.sortedBy { it.position }) {
            val minRow = if (page.position == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
            val free = GridOccupancyEngine.findFirstFreeSpan(
                items = page.items,
                columns = gridSpec.columns,
                rows = gridSpec.rows,
                spanX = 1,
                spanY = 1,
                minRow = minRow,
            )
            if (free != null) {
                val item = WorkspaceItem.PinnedShortcut(
                    id = ItemId(nextSyntheticId++),
                    placement = LeafPlacement.Desktop(page.id, free.first, free.second),
                    shortcutId = shortcutId,
                    packageName = packageName,
                    userSerial = userSerial,
                    label = label,
                )
                val updatedPages = snap.pages.map {
                    if (it.id == page.id) it.copy(items = it.items + item) else it
                }
                current.value = snap.copy(pages = updatedPages)
                return true
            }
        }
        if (snap.pages.size >= GridOccupancyEngine.MAX_PAGES) return false
        val newPageId = PageId(nextSyntheticId++)
        val item = WorkspaceItem.PinnedShortcut(
            id = ItemId(nextSyntheticId++),
            placement = LeafPlacement.Desktop(newPageId, 0, 0),
            shortcutId = shortcutId,
            packageName = packageName,
            userSerial = userSerial,
            label = label,
        )
        current.value = snap.copy(pages = snap.pages + WorkspacePage(newPageId, snap.pages.size, listOf(item)))
        return true
    }
    override suspend fun packWorkspace(
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
        smartHeaderPageId: PageId?,
    ): Boolean {
        val before = current.value.copy(gridSpec = gridSpec)
        val after = GridOccupancyEngine.packWorkspace(
            snapshot = before,
            reservePage0TopRow = reservePage0TopRow,
            smartHeaderPageId = smartHeaderPageId,
        )
        if (after == before) return false
        current.value = after
        return true
    }
    override suspend fun sortPage(
        pageId: PageId,
        order: PageSortOrder,
        labelByItemId: Map<ItemId, String>,
        categoryByItemId: Map<ItemId, String>,
        reservePage0TopRow: Boolean,
        gridSpec: GridSpec?,
        smartHeaderPageId: PageId?,
    ): Boolean {
        val before = gridSpec?.let { current.value.copy(gridSpec = it) } ?: current.value
        val after = GridOccupancyEngine.sortPageItems(
            snapshot = before,
            pageId = pageId,
            order = order,
            labelByItemId = labelByItemId,
            categoryByItemId = categoryByItemId,
            reservePage0TopRow = reservePage0TopRow,
            smartHeaderPageId = smartHeaderPageId,
        )
        if (after == before) return false
        current.value = after
        return true
    }
    override suspend fun clearPage0TopRowForSmartHeader(
        gridSpec: GridSpec,
        smartHeaderPageId: PageId?,
    ) {
        current.update {
            GridOccupancyEngine.shiftPage0TopRowDown(
                snapshot = it,
                smartHeaderPageId = smartHeaderPageId,
            )
        }
    }
    override suspend fun addPage(gridSpec: GridSpec): PageId {
        return addPageIfBelowLimit(gridSpec) ?: current.value.pages.last().id
    }
    override suspend fun addPageIfBelowLimit(gridSpec: GridSpec): PageId? {
        if (current.value.pages.size >= GridOccupancyEngine.MAX_PAGES) return null
        val newId = PageId(current.value.pages.size + 10L)
        current.update { snap ->
            snap.copy(pages = snap.pages + WorkspacePage(newId, snap.pages.size, emptyList()))
        }
        return newId
    }
    override suspend fun deletePage(
        pageId: PageId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        val snap = current.value
        if (snap.pages.size <= 1) return false
        val target = snap.pages.firstOrNull { it.id == pageId } ?: return false
        val remaining = snap.pages.filter { it.id != pageId }.sortedBy { it.position }.toMutableList()
        for (item in target.items) {
            var placed = false
            for (idx in remaining.indices) {
                val p = remaining[idx]
                val span = GridOccupancyEngine.itemSpan(item)
                val minRow = if (idx == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
                val free = GridOccupancyEngine.findFirstFreeSpan(
                    items = p.items,
                    columns = gridSpec.columns,
                    rows = gridSpec.rows,
                    spanX = span.first,
                    spanY = span.second,
                    minRow = minRow,
                )
                if (free != null) {
                    val moved = GridOccupancyEngine.rebindDesktopPosition(item, p.id, free.first, free.second)
                    remaining[idx] = p.copy(items = p.items + moved)
                    placed = true
                    break
                }
            }
            if (!placed) return false
        }
        current.value = snap.copy(pages = remaining.mapIndexed { idx, p -> p.copy(position = idx) })
        return true
    }
    override suspend fun reorderPage(
        pageId: PageId,
        targetIndex: Int,
        gridSpec: GridSpec?,
    ): Boolean {
        val before = gridSpec?.let { current.value.copy(gridSpec = it) } ?: current.value
        val after = GridOccupancyEngine.reorderPage(before, pageId, targetIndex)
        if (after == before) return false
        current.value = after
        return true
    }
    override suspend fun addAppToSpecificPage(
        component: ComponentKey,
        pageId: PageId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean = true
    override suspend fun restoreSnapshot(snapshot: WorkspaceSnapshot): Boolean {
        current.value = snapshot
        return true
    }
    override suspend fun reflowToGrid(
        currentSpec: GridSpec,
        targetSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ) {
        current.update {
            GridOccupancyEngine.reflowWorkspace(
                snapshot = it,
                targetSpec = targetSpec,
                nextPageIdGenerator = { pos -> PageId(50L + pos) },
                reservePage0TopRow = reservePage0TopRow,
            )
        }
    }
    override suspend fun restoreLatestSnapshot(): Boolean = true
    override suspend fun restoreLatestSnapshotWithSpec(): GridSpec? = current.value.gridSpec
    override suspend fun restoreSnapshotById(snapshotId: Long): Boolean = true
    override suspend fun restoreSnapshotByIdWithSpec(snapshotId: Long): GridSpec? = current.value.gridSpec
    override fun acquireDragLease(
        draggedKey: ComponentKey?,
        onDraggedSourceRemoved: () -> Unit,
        onDeferredOrphanedWidgetIds: ((List<AppWidgetId>) -> Unit)?,
    ): AutoCloseable = AutoCloseable {}
    override suspend fun reconcileInstalledPackages(
        presentKeys: Set<ComponentKey>,
        uninstalledPackages: Set<String>,
        nowEpochMs: Long,
        removedPackages: Set<RemovedPackage>,
        gridSpec: GridSpec?,
    ): List<AppWidgetId> = emptyList()
}

class FakeBackupRepository : BackupRepository {
    var lastExportPassphrase: String? = null
    var lastExportIsTablet: Boolean = false
    var lastImportPassphrase: String? = null

    override suspend fun exportBackupJson(
        currentSettings: LauncherSettings,
        passphrase: String?,
        isTabletViewport: Boolean,
    ): String {
        lastExportPassphrase = passphrase
        lastExportIsTablet = isTabletViewport
        return "{}"
    }

    override suspend fun importBackupJson(rawJson: String, passphrase: String?): SystemResult<Int> {
        lastImportPassphrase = passphrase
        return SystemResult.Success(0)
    }

    override suspend fun wipeAllLocalData(): List<AppWidgetId> = emptyList()
}

class FakeLauncherAppsGateway(
    val launchedActivities: MutableList<ComponentKey> = mutableListOf(),
    val launchedShortcuts: MutableList<Triple<String, String, Long>> = mutableListOf(),
    val launchedBounds: MutableList<android.graphics.Rect?> = mutableListOf(),
    val openedAppInfos: MutableList<ComponentKey> = mutableListOf(),
    val requestedUninstalls: MutableList<ComponentKey> = mutableListOf(),
    val sharedApps: MutableList<Pair<ComponentKey, String>> = mutableListOf(),
    val requestedQuietModeUnpauses: MutableList<Long> = mutableListOf(),
    val quietModeSettings: MutableList<Pair<Long, Boolean>> = mutableListOf(),
    var nextLaunchResult: SystemResult<Unit>? = null,
    var stubShortcutsByPackage: Map<String, List<app.aurora.launcher.core.model.AppShortcutItem>> = emptyMap(),
) : app.aurora.launcher.core.platform.LauncherAppsGateway() {
    var lockPrivateSpaceCallCount: Int = 0
    var unlockPrivateSpaceCallCount: Int = 0

    override fun requestUnlockPrivateSpace(): Boolean {
        unlockPrivateSpaceCallCount++
        return true
    }

    override fun lockPrivateSpace(): Boolean {
        lockPrivateSpaceCallCount++
        return true
    }

    override fun setQuietModeEnabled(userSerial: Long, enabled: Boolean): Boolean {
        quietModeSettings.add(userSerial to enabled)
        if (!enabled) requestedQuietModeUnpauses.add(userSerial)
        return true
    }

    override fun requestUnpauseQuietMode(userSerial: Long): Boolean {
        return setQuietModeEnabled(userSerial, false)
    }

    override fun launchActivity(key: ComponentKey, sourceBounds: android.graphics.Rect?): SystemResult<Unit> {
        launchedActivities.add(key)
        launchedBounds.add(sourceBounds)
        return nextLaunchResult ?: SystemResult.Success(Unit)
    }

    override fun launchShortcut(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        sourceBounds: android.graphics.Rect?,
    ): SystemResult<Unit> {
        launchedShortcuts.add(Triple(packageName, shortcutId, userSerial))
        launchedBounds.add(sourceBounds)
        return nextLaunchResult ?: SystemResult.Success(Unit)
    }

    override fun openAppInfo(key: ComponentKey, sourceBounds: android.graphics.Rect?): SystemResult<Unit> {
        openedAppInfos.add(key)
        return SystemResult.Success(Unit)
    }

    override fun requestUninstall(key: ComponentKey): SystemResult<Unit> {
        requestedUninstalls.add(key)
        return SystemResult.Success(Unit)
    }

    override suspend fun queryAppShortcuts(key: ComponentKey): List<app.aurora.launcher.core.model.AppShortcutItem> {
        return stubShortcutsByPackage[key.packageName].orEmpty()
    }

    override suspend fun queryAllAppShortcuts(
        apps: List<AppEntry>,
        maxApps: Int,
    ): List<app.aurora.launcher.core.model.AppShortcutItem> {
        return apps.filter { !it.isHidden }.take(maxApps.coerceAtLeast(0))
            .flatMap { stubShortcutsByPackage[it.key.packageName].orEmpty() }
            .distinctBy { "${it.packageName}|${it.userSerial}|${it.id}" }
    }

    override fun shareApp(
        key: ComponentKey,
        label: String,
        formattedMessage: String?,
    ): Boolean {
        sharedApps.add(key to label)
        return true
    }

    override suspend fun queryInstalledCatalog(): app.aurora.launcher.core.platform.InstalledCatalogSnapshot {
        return app.aurora.launcher.core.platform.InstalledCatalogSnapshot(emptyList(), false)
    }
}
