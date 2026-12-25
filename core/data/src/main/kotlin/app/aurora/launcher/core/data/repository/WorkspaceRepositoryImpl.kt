package app.aurora.launcher.core.data.repository

import android.content.Context
import androidx.room.withTransaction
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.backup.AuroraBackupPayload
import app.aurora.launcher.core.data.backup.BackupPageDto
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
import app.aurora.launcher.core.data.db.AuroraDao
import app.aurora.launcher.core.data.db.AuroraDatabase
import app.aurora.launcher.core.data.db.LayoutSnapshotEntity
import app.aurora.launcher.core.data.db.ShortcutPinEntity
import app.aurora.launcher.core.data.db.WidgetInstanceEntity
import app.aurora.launcher.core.data.db.WorkspaceItemEntity
import app.aurora.launcher.core.data.db.WorkspacePageEntity
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.DropResolution
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.WidgetPlacementResult
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkspaceRepositoryImpl internal constructor(
    private val cloudBackupFileProvider: () -> File,
    private val dao: AuroraDao,
    private val dispatchers: AuroraDispatchers,
    private val transactionExecutor: suspend (suspend () -> Unit) -> Unit,
) : WorkspaceRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        database: AuroraDatabase,
        dao: AuroraDao,
        dispatchers: AuroraDispatchers,
    ) : this(
        cloudBackupFileProvider = { File(context.filesDir, "cloud_backup/workspace_layout.json") },
        dao = dao,
        dispatchers = dispatchers,
        transactionExecutor = { block -> database.withTransaction { block() } },
    )

    private val cloudBackupFile: File
        get() = cloudBackupFileProvider()

    private suspend fun <T> withTransaction(block: suspend () -> T): T {
        var result: Any? = null
        transactionExecutor {
            result = block()
        }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private val repoScope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val reconciliationFlushMutex = Mutex()
    private val cloudSyncMutex = Mutex()
    private val cloudMirrorScheduleLock = Any()
    private val cloudMirrorFileLock = Any()
    private val cloudMirrorGeneration = AtomicLong(0L)
    private var pendingCloudMirrorJob: Job? = null
    @Volatile private var lastPersistedGridSpec: GridSpec = GridSpec(4, 6, 4)
    private val activeDragLease = AtomicReference<ActiveDragLease?>(null)
    private val pendingReconciliationLock = Any()
    private var pendingReconciliation: PendingReconciliation? = null
    private val syntheticIdCounter = AtomicLong(System.currentTimeMillis())

    private data class RawWorkspaceData(
        val pages: List<WorkspacePageEntity>,
        val items: List<WorkspaceItemEntity>,
        val widgets: List<WidgetInstanceEntity>,
        val shortcuts: List<ShortcutPinEntity>,
    )

    private val rawWorkspaceData: SharedFlow<RawWorkspaceData> = combine(
        dao.observePages(),
        dao.observeWorkspaceItems(),
        dao.observeWidgetInstances(),
        dao.observeShortcutPins(),
    ) { pages, items, widgets, shortcuts ->
        RawWorkspaceData(pages, items, widgets, shortcuts)
    }
        .distinctUntilChanged()
        .flowOn(dispatchers.io)
        .shareIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 60_000L),
            replay = 1,
        )

    private val sharedSnapshotsBySpec = ConcurrentHashMap<GridSpec, SharedFlow<WorkspaceSnapshot>>()
    private val latestSnapshotsBySpec = ConcurrentHashMap<GridSpec, WorkspaceSnapshot>()

    override fun cachedSnapshotOrNull(gridSpec: GridSpec): WorkspaceSnapshot? = latestSnapshotsBySpec[gridSpec]

    private data class ActiveDragLease(
        val id: Long,
        val draggedKey: ComponentKey?,
        val onDraggedSourceRemoved: () -> Unit,
        val onDeferredOrphanedWidgetIds: ((List<AppWidgetId>) -> Unit)?,
    )

    private data class PendingReconciliation(
        val presentKeys: Set<ComponentKey>,
        val uninstalledPackages: Set<String>,
        val removedPackages: Set<RemovedPackage>,
        val nowEpochMs: Long,
        val gridSpec: GridSpec?,
    )

    override val snapshots: Flow<List<SnapshotSummary>> = dao.observeSnapshots()
        .map { list ->
            list.map { SnapshotSummary(id = it.id, reason = it.reason, createdAtEpochMs = it.createdAt) }
        }
        .distinctUntilChanged()
        .flowOn(dispatchers.default)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeWorkspace(gridSpecFlow: Flow<GridSpec>): Flow<WorkspaceSnapshot> {
        return gridSpecFlow
            .distinctUntilChanged()
            .flatMapLatest { spec ->
                sharedSnapshotsBySpec.computeIfAbsent(spec) { targetSpec ->
                    rawWorkspaceData
                        .map { raw ->
                            assembleSnapshot(raw.pages, raw.items, raw.widgets, raw.shortcuts, targetSpec)
                        }
                        .distinctUntilChanged()
                        .onEach { snapshot -> latestSnapshotsBySpec[targetSpec] = snapshot }
                        .flowOn(dispatchers.default)
                        .shareIn(
                            scope = repoScope,
                            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 60_000L),
                            replay = 1,
                        )
                }
            }
            .distinctUntilChanged()
    }

    private fun scheduleCloudLayoutMirror(
        snapshot: WorkspaceSnapshot? = null,
        gridSpec: GridSpec? = null,
    ) {
        synchronized(cloudMirrorScheduleLock) {
            pendingCloudMirrorJob?.cancel()
            val expectedGeneration = cloudMirrorGeneration.get()
            pendingCloudMirrorJob = repoScope.launch {
                delay(CLOUD_MIRROR_DEBOUNCE_MS)
                val target = snapshot ?: loadCurrentSnapshotWithFallback(gridSpec)
                if (target.pages.any { it.items.isNotEmpty() } || target.dockItems.isNotEmpty()) {
                    cloudSyncMutex.withLock {
                        if (cloudMirrorGeneration.get() == expectedGeneration) {
                            syncCloudLayoutMirror(target, expectedGeneration)
                        }
                    }
                }
            }
        }
    }

    internal fun syncCloudLayoutMirror(
        snapshot: WorkspaceSnapshot,
        expectedGeneration: Long = cloudMirrorGeneration.get(),
    ) {
        runCatching {
            val payload = AuroraBackupPayload(
                exportedAtEpochMs = System.currentTimeMillis(),
                gridColumns = snapshot.gridSpec.columns,
                gridRows = snapshot.gridSpec.rows,
                dockSlots = snapshot.gridSpec.dockSlots,
                pages = snapshot.pages.map { BackupPageDto(it.id.value, it.position, it.items) },
                dockItems = snapshot.dockItems,
                settings = null,
            )
            val parent = cloudBackupFile.parentFile
            parent?.mkdirs()
            val tmpFile = File(parent, "${cloudBackupFile.name}.${System.nanoTime()}.tmp")
            try {
                if (cloudMirrorGeneration.get() != expectedGeneration) return
                tmpFile.writeText(BackupPayloadCodec.encode(payload), Charsets.UTF_8)
                synchronized(cloudMirrorFileLock) {
                    if (cloudMirrorGeneration.get() != expectedGeneration) return
                    if (!tmpFile.renameTo(cloudBackupFile)) {
                        tmpFile.copyTo(cloudBackupFile, overwrite = true)
                    }
                }
            } finally {
                if (tmpFile.exists()) {
                    runCatching { tmpFile.delete() }
                }
            }
        }
    }

    internal suspend fun clearCloudLayoutMirror() {
        cloudMirrorGeneration.incrementAndGet()
        synchronized(cloudMirrorScheduleLock) {
            pendingCloudMirrorJob?.cancel()
            pendingCloudMirrorJob = null
        }
        cloudSyncMutex.withLock {
            synchronized(cloudMirrorFileLock) {
                runCatching { cloudBackupFile.delete() }
            }
        }
    }

    override suspend fun seedInitialWorkspaceIfEmpty(
        installedApps: List<AppEntry>,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
        preferredDockKeys: List<ComponentKey>,
        preferredDockKeysProvider: (suspend () -> List<ComponentKey>)?,
    ): Boolean {
        if (dao.getPages().isNotEmpty()) {
            return false
        }
        val cloudJson = withContext(dispatchers.io) {
            if (cloudBackupFile.exists()) {
                runCatching { cloudBackupFile.readText(Charsets.UTF_8) }.getOrNull()
            } else {
                null
            }
        }
        if (cloudJson != null) {
            val restored = runCatching { restoreFromJsonBlobWithSpec(cloudJson) != null }
                .getOrDefault(false)
            if (restored) return false
        }
        val effectivePreferredDockKeys = preferredDockKeys.ifEmpty {
            preferredDockKeysProvider?.invoke().orEmpty()
        }
        var seeded = false
        withTransaction {
            if (dao.getPages().isNotEmpty()) {
                return@withTransaction
            }
            seeded = true
            lastPersistedGridSpec = gridSpec
            val now = System.currentTimeMillis()
            val visible = installedApps.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }

            val dockCandidates = selectInitialDockApps(
                visibleApps = visible,
                dockSlots = gridSpec.dockSlots,
                preferredDockKeys = effectivePreferredDockKeys,
            )
            val dockKeys = dockCandidates.mapTo(HashSet(dockCandidates.size * 2)) { it.key }
            val desktopApps = visible.filter { it.key !in dockKeys }
            val reserveTopRow = reservePage0TopRow && gridSpec.rows > 1
            val page0Capacity = gridSpec.columns * if (reserveTopRow) (gridSpec.rows - 1) else gridSpec.rows
            val subsequentCapacity = gridSpec.columns * gridSpec.rows
            val chunks = mutableListOf<List<AppEntry>>()
            var remainingApps = desktopApps
            if (remainingApps.isNotEmpty()) {
                val page0Apps = remainingApps.take(page0Capacity)
                chunks.add(page0Apps)
                remainingApps = remainingApps.drop(page0Capacity)
            }
            while (remainingApps.isNotEmpty() && chunks.size < GridOccupancyEngine.MAX_PAGES) {
                val pageApps = remainingApps.take(subsequentCapacity)
                chunks.add(pageApps)
                remainingApps = remainingApps.drop(subsequentCapacity)
            }
            if (chunks.isEmpty()) chunks.add(emptyList())

            dao.deleteAllWorkspaceItems()
            dao.deleteAllPages()

            chunks.forEachIndexed { pageIndex, pageApps ->
                val pageId = dao.insertPage(
                    WorkspacePageEntity(position = pageIndex, createdAt = now),
                )
                pageApps.forEachIndexed { idx, app ->
                    val cellX = idx % gridSpec.columns
                    val cellY = if (pageIndex == 0 && reserveTopRow) {
                        1 + (idx / gridSpec.columns)
                    } else {
                        idx / gridSpec.columns
                    }
                    dao.insertWorkspaceItem(
                        WorkspaceItemEntity(
                            type = "APP",
                            container = "DESKTOP",
                            containerId = pageId,
                            cellX = cellX,
                            cellY = cellY,
                            rank = idx,
                            packageName = app.key.packageName,
                            activityClass = app.key.activityClass,
                            userSerial = app.key.userSerial,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                }
            }

            dockCandidates.forEachIndexed { rank, app ->
                dao.insertWorkspaceItem(
                    WorkspaceItemEntity(
                        type = "APP",
                        container = "DOCK",
                        containerId = null,
                        rank = rank,
                        packageName = app.key.packageName,
                        activityClass = app.key.activityClass,
                        userSerial = app.key.userSerial,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
        if (seeded) {
            scheduleCloudLayoutMirror(gridSpec = gridSpec)
        }
        return seeded
    }

    override suspend fun applyDrop(snapshot: WorkspaceSnapshot, resolution: DropResolution) {
        if (resolution is DropResolution.Reject) return
        withTransaction {
            saveSnapshotInternal(snapshot, reason = "Before layout edit")
            val updated = applyDropToSnapshot(snapshot, resolution)
            persistSnapshotInternal(GridOccupancyEngine.normalizeSnapshot(updated, pruneEmptyPages = false))
        }
    }

    override suspend fun applyDropAndPack(
        snapshot: WorkspaceSnapshot,
        resolution: DropResolution,
        autoReflow: Boolean,
        reservePage0TopRow: Boolean,
        smartHeaderPageId: PageId?,
    ) {
        if (resolution is DropResolution.Reject) return
        withTransaction {
            saveSnapshotInternal(snapshot, reason = "Before layout edit")
            val updated = applyDropToSnapshot(snapshot, resolution)
            val normalized = GridOccupancyEngine.normalizeSnapshot(updated, pruneEmptyPages = false)
            val finalSnapshot = if (autoReflow) {
                GridOccupancyEngine.packWorkspace(
                    snapshot = normalized,
                    reservePage0TopRow = reservePage0TopRow,
                    nextPageIdGenerator = { PageId(nextItemId().value) },
                    smartHeaderPageId = smartHeaderPageId,
                )
            } else {
                normalized
            }
            persistSnapshotInternal(finalSnapshot)
        }
    }

    override suspend fun addAppToHome(
        component: ComponentKey,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
        allowDuplicate: Boolean,
        isPrivateSpace: Boolean,
    ): Boolean {
        if (isPrivateSpace) return false
        return withTransaction {
            val isPrivateInDb = dao.getApps().any {
                it.packageName == component.packageName &&
                    it.activityClass == component.activityClass &&
                    it.userSerial == component.userSerial &&
                    it.profileBadge == ProfileBadge.PRIVATE.name
            }
            if (isPrivateInDb) return@withTransaction false
            val current = loadCurrentSnapshot(gridSpec)
            val updated = computeAddAppToHome(
                current = current,
                component = component,
                gridSpec = gridSpec,
                reservePage0TopRow = reservePage0TopRow,
                allowDuplicate = allowDuplicate,
                nextItemId = ::nextItemId,
            ) ?: return@withTransaction false
            persistSnapshotInternal(updated)
            true
        }
    }

    override suspend fun removeItemFromHome(
        itemId: ItemId,
        gridSpec: GridSpec?,
    ): List<AppWidgetId> {
        return withTransaction {
            val current = loadCurrentSnapshotWithFallback(gridSpec)
            saveSnapshotInternal(current, reason = "Before item removal")
            val (normalized, removedSystemWidgetIds) = computeItemRemoval(current, itemId)
            persistSnapshotInternal(normalized)
            removedSystemWidgetIds
        }
    }

    override suspend fun extractChildFromFolder(
        childItemId: ItemId,
        reservePage0TopRow: Boolean,
        gridSpec: GridSpec?,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshotWithFallback(gridSpec)
            var parentFolder: WorkspaceItem.Folder? = null
            var targetChild: WorkspaceItem.App? = null
            for (p in current.pages) {
                for (item in p.items) {
                    if (item is WorkspaceItem.Folder) {
                        val c = item.children.firstOrNull { it.id == childItemId }
                        if (c != null) {
                            parentFolder = item
                            targetChild = c
                            break
                        }
                    }
                }
                if (parentFolder != null) break
            }
            if (parentFolder == null) {
                for (item in current.dockItems) {
                    if (item is WorkspaceItem.Folder) {
                        val c = item.children.firstOrNull { it.id == childItemId }
                        if (c != null) {
                            parentFolder = item
                            targetChild = c
                            break
                        }
                    }
                }
            }
            if (parentFolder == null || targetChild == null) return@withTransaction false

            saveSnapshotInternal(current, reason = "Before extracting child from folder")

            val extractionResult = extractItemFromSnapshot(current, childItemId) ?: return@withTransaction false
            val extracted = extractionResult.first
            val strippedSnapshot = extractionResult.second

            val targetPageId = when (val p = parentFolder.placement) {
                is ContainerPlacement.Desktop -> p.pageId
                is ContainerPlacement.Dock -> strippedSnapshot.pages.firstOrNull()?.id ?: PageId(1L)
            }

            val candidatePages = strippedSnapshot.pages.sortedBy {
                if (it.id == targetPageId) -1 else it.position
            }

            var placedSnapshot: WorkspaceSnapshot? = null
            for (candidatePage in candidatePages) {
                val minRow = if (candidatePage.position == 0 && reservePage0TopRow && current.gridSpec.rows > 1) 1 else 0
                val freeSlot = GridOccupancyEngine.findFirstFreeSpan(
                    items = candidatePage.items,
                    columns = current.gridSpec.columns,
                    rows = current.gridSpec.rows,
                    spanX = 1,
                    spanY = 1,
                    minRow = minRow,
                )
                if (freeSlot != null) {
                    val placedApp = (extracted as? WorkspaceItem.App ?: targetChild).copy(
                        placement = LeafPlacement.Desktop(candidatePage.id, freeSlot.first, freeSlot.second),
                    )
                    val updatedPages = strippedSnapshot.pages.map { p ->
                        if (p.id == candidatePage.id) p.copy(items = p.items + placedApp) else p
                    }
                    placedSnapshot = strippedSnapshot.copy(pages = updatedPages)
                    break
                }
            }

            if (placedSnapshot == null) {
                if (strippedSnapshot.pages.size >= GridOccupancyEngine.MAX_PAGES) {
                    return@withTransaction false
                }
                val newPageId = PageId(nextItemId().value)
                val placedApp = (extracted as? WorkspaceItem.App ?: targetChild).copy(
                    placement = LeafPlacement.Desktop(newPageId, 0, 0),
                )
                val newPage = WorkspacePage(newPageId, strippedSnapshot.pages.size, listOf(placedApp))
                placedSnapshot = strippedSnapshot.copy(pages = strippedSnapshot.pages + newPage)
            }

            val normalized = GridOccupancyEngine.normalizeSnapshot(placedSnapshot, pruneEmptyPages = false)
            persistSnapshotInternal(normalized)
            true
        }
    }

    override suspend fun renameFolder(folderId: ItemId, newTitle: String) {
        val sanitized = newTitle.trim().take(32).ifEmpty { "Folder" }
        val existing = dao.getWorkspaceItems().firstOrNull { it.id == folderId.value && it.type == "FOLDER" } ?: return
        if (existing.title == sanitized) return
        dao.updateWorkspaceItem(existing.copy(title = sanitized, updatedAt = System.currentTimeMillis()))
        scheduleCloudLayoutMirror()
    }

    override suspend fun sortFolderAlphabetically(
        folderId: ItemId,
        customAppLabels: Map<String, String>,
        gridSpec: GridSpec?,
    ) {
        var changed = false
        var effectiveSpec: GridSpec? = gridSpec
        withTransaction {
            val allItems = dao.getWorkspaceItems()
            val folderChildren = selectFolderChildrenForSort(allItems, folderId.value)
            if (folderChildren.size <= 1) return@withTransaction

            val apps = dao.getApps().associateBy { "${it.packageName}|${it.activityClass}|${it.userSerial}" }
            val sorted = folderChildren.sortedWith(
                compareBy<WorkspaceItemEntity>(
                    { item ->
                        val pkg = item.packageName.orEmpty()
                        val cls = item.activityClass.orEmpty()
                        val compactKey = ComponentKey(pkg, cls, item.userSerial).asCompactKey()
                        val appKey = "$pkg|$cls|${item.userSerial}"
                        val effectiveLabel = customAppLabels[compactKey]?.trim()?.takeIf { it.isNotEmpty() }
                            ?: apps[appKey]?.label
                            ?: item.title
                            ?: pkg
                        AppLibraryClassifier.buildSortKey(effectiveLabel)
                    },
                    { it.id },
                ),
            )

            val anyRankChanges = sorted.withIndex().any { (index, child) -> child.rank != index }
            if (!anyRankChanges) return@withTransaction

            val current = loadCurrentSnapshotWithFallback(gridSpec)
            effectiveSpec = current.gridSpec
            saveSnapshotInternal(current, reason = "Before folder sort")
            val now = System.currentTimeMillis()
            sorted.forEachIndexed { index, child ->
                if (child.rank != index) {
                    changed = true
                    dao.updateWorkspaceItem(child.copy(rank = index, updatedAt = now))
                }
            }
        }
        if (changed) {
            scheduleCloudLayoutMirror(gridSpec = effectiveSpec)
        }
    }

    override suspend fun addAppsToFolder(
        folderId: ItemId,
        components: List<ComponentKey>,
        gridSpec: GridSpec?,
    ): Int {
        if (components.isEmpty()) return 0
        var effectiveSpec: GridSpec? = gridSpec
        val addedCount = withTransaction {
            val allItems = dao.getWorkspaceItems()
            val folderExists = allItems.any { it.id == folderId.value && it.type == "FOLDER" }
            if (!folderExists) return@withTransaction 0

            val existingChildren = selectFolderChildrenForSort(allItems, folderId.value)
            val now = System.currentTimeMillis()
            val newEntities = computeNewFolderChildEntities(
                folderId = folderId.value,
                existingChildren = existingChildren,
                components = components,
                nowEpochMs = now,
            )
            if (newEntities.isEmpty()) return@withTransaction 0

            val current = loadCurrentSnapshotWithFallback(gridSpec)
            effectiveSpec = current.gridSpec
            saveSnapshotInternal(current, reason = "Add apps to folder ${folderId.value}")
            newEntities.forEach { entity ->
                dao.insertWorkspaceItem(entity)
            }
            newEntities.size
        }
        if (addedCount > 0) {
            scheduleCloudLayoutMirror(gridSpec = effectiveSpec)
        }
        return addedCount
    }

    override suspend fun placeWidget(
        candidate: WidgetProviderCandidate,
        appWidgetId: AppWidgetId,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        needsConfig: Boolean,
        reservePage0TopRow: Boolean,
    ): ItemId? = placeWidgetWithResult(
        candidate = candidate,
        appWidgetId = appWidgetId,
        preferredPageId = preferredPageId,
        gridSpec = gridSpec,
        needsConfig = needsConfig,
        reservePage0TopRow = reservePage0TopRow,
    )?.itemId

    override suspend fun placeWidgetWithResult(
        candidate: WidgetProviderCandidate,
        appWidgetId: AppWidgetId,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        needsConfig: Boolean,
        reservePage0TopRow: Boolean,
    ): WidgetPlacementResult? {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            saveSnapshotInternal(current, reason = "Before widget placement")
            val isBuiltIn = AuroraBuiltInWidget.isBuiltIn(candidate.provider)
            val resolvedAppWidgetId = resolveAppWidgetIdForPlacement(current, candidate, appWidgetId)
            val resolvedStatus = if (needsConfig && !isBuiltIn) WidgetStatus.NEEDS_CONFIG else WidgetStatus.ACTIVE
            val sx = candidate.defaultSpanX.coerceIn(1, gridSpec.columns)
            val sy = candidate.defaultSpanY.coerceIn(1, gridSpec.rows)

            val sortedByPosition = current.pages.sortedBy { it.position }
            val orderedPages = if (preferredPageId != null) {
                sortedByPosition.sortedBy { if (it.id == preferredPageId) 0 else 1 + it.position }
            } else {
                sortedByPosition
            }

            for (page in orderedPages) {
                val minRow = if (page.position == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
                val free = GridOccupancyEngine.findFirstFreeSpan(
                    items = page.items,
                    columns = gridSpec.columns,
                    rows = gridSpec.rows,
                    spanX = sx,
                    spanY = sy,
                    minRow = minRow,
                )
                if (free != null) {
                    val widgetItemId = nextItemId()
                    val widget = WorkspaceItem.Widget(
                        id = widgetItemId,
                        pageId = page.id,
                        cellX = free.first,
                        cellY = free.second,
                        spanX = sx,
                        spanY = sy,
                        appWidgetId = resolvedAppWidgetId,
                        provider = candidate.provider,
                        label = candidate.widgetLabel,
                        minSpanX = candidate.minSpanX.coerceAtLeast(1),
                        minSpanY = candidate.minSpanY.coerceAtLeast(1),
                        maxSpanX = candidate.maxSpanX.coerceAtLeast(sx),
                        maxSpanY = candidate.maxSpanY.coerceAtLeast(sy),
                        status = resolvedStatus,
                    )
                    val updatedPages = current.pages.map {
                        if (it.id == page.id) it.copy(items = it.items + widget) else it
                    }
                    persistSnapshotInternal(current.copy(pages = updatedPages))
                    val placedPageIndex = sortedByPosition.indexOfFirst { it.id == page.id }.coerceAtLeast(0)
                    return@withTransaction WidgetPlacementResult(
                        itemId = widgetItemId,
                        pageId = page.id,
                        pageIndex = placedPageIndex,
                    )
                }
            }

            if (current.pages.size >= GridOccupancyEngine.MAX_PAGES) {
                return@withTransaction null
            }

            val newPageId = PageId(nextItemId().value)
            val newPageIndex = current.pages.size
            val widgetItemId = nextItemId()
            val widget = WorkspaceItem.Widget(
                id = widgetItemId,
                pageId = newPageId,
                cellX = 0,
                cellY = 0,
                spanX = sx,
                spanY = sy,
                appWidgetId = resolvedAppWidgetId,
                provider = candidate.provider,
                label = candidate.widgetLabel,
                minSpanX = candidate.minSpanX.coerceAtLeast(1),
                minSpanY = candidate.minSpanY.coerceAtLeast(1),
                maxSpanX = candidate.maxSpanX.coerceAtLeast(sx),
                maxSpanY = candidate.maxSpanY.coerceAtLeast(sy),
                status = resolvedStatus,
            )
            val newPage = WorkspacePage(
                id = newPageId,
                position = newPageIndex,
                items = listOf(widget),
            )
            persistSnapshotInternal(current.copy(pages = current.pages + newPage))
            WidgetPlacementResult(
                itemId = widgetItemId,
                pageId = newPageId,
                pageIndex = newPageIndex,
            )
        }
    }

    override suspend fun markWidgetConfigured(appWidgetId: AppWidgetId) {
        val instance = dao.getWidgetInstances().firstOrNull { it.appWidgetId == appWidgetId.value } ?: return
        if (!instance.needsConfig && instance.status == WidgetStatus.ACTIVE.name) return
        dao.upsertWidgetInstance(instance.copy(needsConfig = false, status = WidgetStatus.ACTIVE.name))
        scheduleCloudLayoutMirror()
    }

    override suspend fun resizeWidget(
        itemId: ItemId,
        newSpanX: Int,
        newSpanY: Int,
        gridSpec: GridSpec,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val page = current.pages.firstOrNull { p -> p.items.any { it.id == itemId } } ?: return@withTransaction false
            val target = page.items.first { it.id == itemId }
            val (cellX, cellY, sx, sy) = when (target) {
                is WorkspaceItem.Widget -> {
                    val minW = target.minSpanX.coerceIn(1, gridSpec.columns)
                    val maxW = target.maxSpanX.coerceIn(minW, gridSpec.columns)
                    val minH = target.minSpanY.coerceIn(1, gridSpec.rows)
                    val maxH = target.maxSpanY.coerceIn(minH, gridSpec.rows)
                    GridOccupancyEngine.Quadruple(
                        target.cellX,
                        target.cellY,
                        newSpanX.coerceIn(minW, maxW),
                        newSpanY.coerceIn(minH, maxH),
                    )
                }
                is WorkspaceItem.WidgetStack -> {
                    val (widthRange, heightRange) = GridOccupancyEngine.intersectWidgetStackResizeBounds(
                        widgets = target.widgets,
                        gridSpec = gridSpec,
                    )
                    GridOccupancyEngine.Quadruple(
                        target.cellX,
                        target.cellY,
                        newSpanX.coerceIn(widthRange),
                        newSpanY.coerceIn(heightRange),
                    )
                }
                else -> return@withTransaction false
            }
            val currentSpan = GridOccupancyEngine.itemSpan(target)
            if (sx == currentSpan.first && sy == currentSpan.second) {
                return@withTransaction true
            }
            if (!GridOccupancyEngine.canFit(page.items, gridSpec.columns, gridSpec.rows, cellX, cellY, sx, sy, itemId)) {
                return@withTransaction false
            }
            saveSnapshotInternal(current, reason = "Before widget resize")
            val resized = when (target) {
                is WorkspaceItem.Widget -> target.copy(spanX = sx, spanY = sy)
                is WorkspaceItem.WidgetStack -> target.copy(
                    spanX = sx,
                    spanY = sy,
                    widgets = target.widgets.map { it.copy(spanX = sx, spanY = sy) },
                )
                else -> target
            }
            val updatedPages = current.pages.map { p ->
                if (p.id == page.id) p.copy(items = p.items.map { if (it.id == itemId) resized else it }) else p
            }
            persistSnapshotInternal(current.copy(pages = updatedPages))
            true
        }
    }

    override suspend fun setWidgetStackActiveIndex(stackId: ItemId, activeIndex: Int) {
        val existing = dao.getWorkspaceItems().firstOrNull { it.id == stackId.value && it.type == "WIDGET_STACK" } ?: return
        val clamped = activeIndex.coerceAtLeast(0)
        if (existing.rank == clamped) return
        dao.updateWorkspaceItem(existing.copy(rank = clamped, updatedAt = System.currentTimeMillis()))
        scheduleCloudLayoutMirror()
    }

    override suspend fun reorderWidgetStack(
        stackId: ItemId,
        fromIndex: Int,
        toIndex: Int,
        gridSpec: GridSpec?,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshotWithFallback(gridSpec)
            val updated = GridOccupancyEngine.reorderWidgetStack(
                snapshot = current,
                stackId = stackId,
                fromIndex = fromIndex,
                toIndex = toIndex,
            )
            if (updated == current) return@withTransaction false
            saveSnapshotInternal(current, reason = "Before widget stack reorder")
            persistSnapshotInternal(updated)
            true
        }
    }

    override suspend fun unstackWidget(
        stackId: ItemId,
        childWidgetId: ItemId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val updated = GridOccupancyEngine.unstackWidget(
                snapshot = current,
                stackId = stackId,
                childWidgetId = childWidgetId,
                reservePage0TopRow = reservePage0TopRow,
                nextPageIdGenerator = { PageId(nextItemId().value) },
            ) ?: return@withTransaction false
            saveSnapshotInternal(current, reason = "Before widget unstack")
            persistSnapshotInternal(updated)
            true
        }
    }

    override suspend fun pinShortcut(
        shortcutId: String,
        packageName: String,
        userSerial: Long,
        label: String,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val updated = computePinShortcut(
                current = current,
                shortcutId = shortcutId,
                packageName = packageName,
                userSerial = userSerial,
                label = label,
                gridSpec = gridSpec,
                reservePage0TopRow = reservePage0TopRow,
                nextItemId = ::nextItemId,
            ) ?: return@withTransaction false
            persistSnapshotInternal(updated)
            true
        }
    }

    override suspend fun packWorkspace(
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
        smartHeaderPageId: PageId?,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val packed = GridOccupancyEngine.packWorkspace(
                snapshot = current,
                reservePage0TopRow = reservePage0TopRow,
                nextPageIdGenerator = { PageId(nextItemId().value) },
                smartHeaderPageId = smartHeaderPageId,
            )
            if (packed == current) return@withTransaction false
            saveSnapshotInternal(current, reason = "Before workspace tidy")
            persistSnapshotInternal(packed)
            true
        }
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
        return withTransaction {
            val current = loadCurrentSnapshotWithFallback(gridSpec)
            val sorted = GridOccupancyEngine.sortPageItems(
                snapshot = current,
                pageId = pageId,
                order = order,
                labelByItemId = labelByItemId,
                categoryByItemId = categoryByItemId,
                reservePage0TopRow = reservePage0TopRow,
                smartHeaderPageId = smartHeaderPageId,
            )
            if (sorted == current) return@withTransaction false
            saveSnapshotInternal(current, reason = "Before page sort")
            persistSnapshotInternal(sorted)
            true
        }
    }

    override suspend fun clearPage0TopRowForSmartHeader(
        gridSpec: GridSpec,
        smartHeaderPageId: PageId?,
    ) {
        withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val shifted = GridOccupancyEngine.shiftPage0TopRowDown(
                snapshot = current,
                nextPageIdGenerator = { PageId(nextItemId().value) },
                smartHeaderPageId = smartHeaderPageId,
            )
            if (shifted != current) {
                saveSnapshotInternal(current, reason = "Before restoring Smart Glance")
                persistSnapshotInternal(shifted)
            }
        }
    }

    override suspend fun addPage(gridSpec: GridSpec): PageId {
        return addPageIfBelowLimit(gridSpec)
            ?: loadCurrentSnapshot(gridSpec).pages.lastOrNull()?.id
            ?: PageId(1L)
    }

    override suspend fun addPageIfBelowLimit(gridSpec: GridSpec): PageId? {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            if (current.pages.size >= GridOccupancyEngine.MAX_PAGES) {
                return@withTransaction null
            }
            val newPageId = PageId(nextItemId().value)
            val newPage = WorkspacePage(
                id = newPageId,
                position = current.pages.size,
                items = emptyList(),
            )
            saveSnapshotInternal(current, reason = "Add page ${newPageId.value}")
            persistSnapshotInternal(current.copy(pages = current.pages + newPage))
            newPageId
        }
    }

    override suspend fun deletePage(
        pageId: PageId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val updated = relocatePageForDeletion(
                current = current,
                pageId = pageId,
                gridSpec = gridSpec,
                reservePage0TopRow = reservePage0TopRow,
            ) ?: return@withTransaction false
            saveSnapshotInternal(current, reason = "Delete page ${pageId.value}")
            persistSnapshotInternal(updated)
            true
        }
    }

    override suspend fun reorderPage(
        pageId: PageId,
        targetIndex: Int,
        gridSpec: GridSpec?,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshotWithFallback(gridSpec)
            val updated = computeReorderedSnapshot(current, pageId, targetIndex)
                ?: return@withTransaction false
            saveSnapshotInternal(current, reason = "Before page reorder")
            persistSnapshotInternal(updated)
            true
        }
    }

    override suspend fun addAppToSpecificPage(
        component: ComponentKey,
        pageId: PageId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ): Boolean {
        return withTransaction {
            val current = loadCurrentSnapshot(gridSpec)
            val targetPage = current.pages.firstOrNull { it.id == pageId } ?: return@withTransaction false
            val minRow = if (targetPage.position == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
            val free = GridOccupancyEngine.findFirstFreeSpan(
                items = targetPage.items,
                columns = gridSpec.columns,
                rows = gridSpec.rows,
                spanX = 1,
                spanY = 1,
                minRow = minRow,
            ) ?: return@withTransaction false

            val newItem = WorkspaceItem.App(
                id = nextItemId(),
                placement = LeafPlacement.Desktop(targetPage.id, free.first, free.second),
                component = component,
            )
            saveSnapshotInternal(current, reason = "Add app to page ${pageId.value}")
            val updatedPages = current.pages.map {
                if (it.id == targetPage.id) it.copy(items = it.items + newItem) else it
            }
            persistSnapshotInternal(current.copy(pages = updatedPages))
            true
        }
    }

    override suspend fun restoreSnapshot(snapshot: WorkspaceSnapshot): Boolean {
        return withTransaction {
            persistSnapshotInternal(snapshot)
            true
        }
    }

    override suspend fun reflowToGrid(
        currentSpec: GridSpec,
        targetSpec: GridSpec,
        reservePage0TopRow: Boolean,
    ) {
        if (currentSpec == targetSpec) return
        withTransaction {
            val current = loadCurrentSnapshot(currentSpec)
            saveSnapshotInternal(current, reason = "Grid reflow ${currentSpec.columns}x${currentSpec.rows} to ${targetSpec.columns}x${targetSpec.rows}")
            val reflowed = GridOccupancyEngine.reflowWorkspace(
                snapshot = current,
                targetSpec = targetSpec,
                nextPageIdGenerator = { PageId(nextItemId().value) },
                reservePage0TopRow = reservePage0TopRow,
            )
            persistSnapshotInternal(reflowed)
        }
    }

    override suspend fun restoreLatestSnapshot(): Boolean {
        return restoreLatestSnapshotWithSpec() != null
    }

    override suspend fun restoreLatestSnapshotWithSpec(): GridSpec? {
        val latest = dao.getLatestSnapshot() ?: return null
        return restoreFromJsonBlobWithSpec(latest.jsonBlob)
    }

    override suspend fun restoreSnapshotById(snapshotId: Long): Boolean {
        return restoreSnapshotByIdWithSpec(snapshotId) != null
    }

    override suspend fun restoreSnapshotByIdWithSpec(snapshotId: Long): GridSpec? {
        val target = dao.getSnapshotById(snapshotId) ?: return null
        return restoreFromJsonBlobWithSpec(target.jsonBlob)
    }

    override fun acquireDragLease(
        draggedKey: ComponentKey?,
        onDraggedSourceRemoved: () -> Unit,
        onDeferredOrphanedWidgetIds: ((List<AppWidgetId>) -> Unit)?,
    ): AutoCloseable {
        val lease = ActiveDragLease(
            id = syntheticIdCounter.incrementAndGet(),
            draggedKey = draggedKey,
            onDraggedSourceRemoved = onDraggedSourceRemoved,
            onDeferredOrphanedWidgetIds = onDeferredOrphanedWidgetIds,
        )
        activeDragLease.set(lease)
        val closed = AtomicBoolean(false)
        return AutoCloseable {
            if (!closed.compareAndSet(false, true)) return@AutoCloseable
            val wasCurrent = activeDragLease.compareAndSet(lease, null)
            val pending = synchronized(pendingReconciliationLock) {
                if (wasCurrent || activeDragLease.get() == null) {
                    val p = pendingReconciliation
                    pendingReconciliation = null
                    p
                } else {
                    null
                }
            }
            if (pending != null) {
                repoScope.launch {
                    val orphaned = reconciliationFlushMutex.withLock {
                        executeReconciliationNow(
                            presentKeys = pending.presentKeys,
                            uninstalledPackages = pending.uninstalledPackages,
                            nowEpochMs = pending.nowEpochMs,
                            removedPackages = pending.removedPackages,
                            gridSpec = pending.gridSpec,
                        )
                    }
                    if (orphaned.isNotEmpty()) {
                        lease.onDeferredOrphanedWidgetIds?.invoke(orphaned)
                    }
                }
            }
        }
    }

    override suspend fun reconcileInstalledPackages(
        presentKeys: Set<ComponentKey>,
        uninstalledPackages: Set<String>,
        nowEpochMs: Long,
        removedPackages: Set<RemovedPackage>,
        gridSpec: GridSpec?,
    ): List<AppWidgetId> {
        var removedSourceCallback: (() -> Unit)? = null
        val shouldDefer = synchronized(pendingReconciliationLock) {
            val lease = activeDragLease.get()
            if (lease != null) {
                val draggedKey = lease.draggedKey
                val draggedRemoved = draggedKey != null && (
                    draggedKey !in presentKeys ||
                        RemovedPackage(draggedKey.packageName, draggedKey.userSerial) in removedPackages ||
                        (removedPackages.isEmpty() && draggedKey.packageName in uninstalledPackages)
                    )
                if (draggedRemoved) {
                    if (activeDragLease.compareAndSet(lease, null)) {
                        removedSourceCallback = lease.onDraggedSourceRemoved
                    }
                    false
                } else {
                    val prev = pendingReconciliation
                    pendingReconciliation = PendingReconciliation(
                        presentKeys = presentKeys,
                        uninstalledPackages = (prev?.uninstalledPackages ?: emptySet()) + uninstalledPackages,
                        removedPackages = (prev?.removedPackages ?: emptySet()) + removedPackages,
                        nowEpochMs = nowEpochMs,
                        gridSpec = gridSpec ?: prev?.gridSpec,
                    )
                    true
                }
            } else {
                false
            }
        }

        removedSourceCallback?.let { callback ->
            withContext(dispatchers.main) {
                callback()
            }
        }

        if (shouldDefer) return emptyList()

        val mergedPending = synchronized(pendingReconciliationLock) {
            val p = pendingReconciliation
            pendingReconciliation = null
            p
        }
        val effectiveUninstalled = (mergedPending?.uninstalledPackages ?: emptySet()) + uninstalledPackages
        val effectiveRemoved = (mergedPending?.removedPackages ?: emptySet()) + removedPackages
        val effectiveGridSpec = gridSpec ?: mergedPending?.gridSpec

        return reconciliationFlushMutex.withLock {
            executeReconciliationNow(
                presentKeys = presentKeys,
                uninstalledPackages = effectiveUninstalled,
                nowEpochMs = nowEpochMs,
                removedPackages = effectiveRemoved,
                gridSpec = effectiveGridSpec,
            )
        }
    }

    private suspend fun executeReconciliationNow(
        presentKeys: Set<ComponentKey>,
        uninstalledPackages: Set<String>,
        nowEpochMs: Long,
        removedPackages: Set<RemovedPackage>,
        gridSpec: GridSpec?,
    ): List<AppWidgetId> {
        // Compute diff with read-only queries first so normal cold starts with zero changes never acquire a SQLite write lock.
        val readSnapshot = loadCurrentSnapshotWithFallback(gridSpec)
        val (readNormalized, readOrphaned) = computeReconciliation(
            current = readSnapshot,
            presentKeys = presentKeys,
            uninstalledPackages = uninstalledPackages,
            nowEpochMs = nowEpochMs,
            removedPackages = removedPackages,
        )
        if (readNormalized == readSnapshot) {
            return readOrphaned
        }
        return withTransaction {
            val current = loadCurrentSnapshotWithFallback(gridSpec)
            val (normalized, orphanedWidgetIds) = computeReconciliation(
                current = current,
                presentKeys = presentKeys,
                uninstalledPackages = uninstalledPackages,
                nowEpochMs = nowEpochMs,
                removedPackages = removedPackages,
            )
            if (normalized != current) {
                persistSnapshotInternal(normalized)
            }
            orphanedWidgetIds
        }
    }

    private suspend fun restoreFromJsonBlobWithSpec(jsonBlob: String): GridSpec? {
        val parsed = BackupPayloadCodec.decodeAndValidate(jsonBlob).getOrNull() ?: return null
        val restoredSpec = GridSpec(parsed.gridColumns, parsed.gridRows, parsed.dockSlots)
        withTransaction {
            val restored = WorkspaceSnapshot(
                pages = parsed.pages.map { WorkspacePage(PageId(it.id), it.position, it.items) },
                dockItems = parsed.dockItems,
                gridSpec = restoredSpec,
            )
            persistSnapshotInternal(GridOccupancyEngine.normalizeSnapshot(restored, pruneEmptyPages = false))
        }
        return restoredSpec
    }

    internal suspend fun saveSnapshotInternal(snapshot: WorkspaceSnapshot, reason: String) {
        val now = System.currentTimeMillis()
        val payload = AuroraBackupPayload(
            exportedAtEpochMs = now,
            gridColumns = snapshot.gridSpec.columns,
            gridRows = snapshot.gridSpec.rows,
            dockSlots = snapshot.gridSpec.dockSlots,
            pages = snapshot.pages.map { BackupPageDto(it.id.value, it.position, it.items) },
            dockItems = snapshot.dockItems,
            settings = null,
        )
        dao.insertSnapshot(
            LayoutSnapshotEntity(
                schemaVersion = AuroraBackupPayload.CURRENT_SCHEMA_VERSION,
                reason = reason,
                createdAt = now,
                jsonBlob = BackupPayloadCodec.encode(payload),
            ),
        )
        dao.trimSnapshotsTo5()
    }

    internal suspend fun loadCurrentSnapshot(gridSpec: GridSpec): WorkspaceSnapshot {
        return assembleSnapshot(
            pages = dao.getPages(),
            items = dao.getWorkspaceItems(),
            widgets = dao.getWidgetInstances(),
            shortcuts = dao.getShortcutPins(),
            gridSpec = gridSpec,
        )
    }

    private suspend fun loadCurrentSnapshotWithFallback(explicitGridSpec: GridSpec?): WorkspaceSnapshot {
        val pages = dao.getPages()
        val items = dao.getWorkspaceItems()
        val widgets = dao.getWidgetInstances()
        val shortcuts = dao.getShortcutPins()
        val resolvedSpec = explicitGridSpec ?: inferGridSpecFromEntities(items)
        return assembleSnapshot(
            pages = pages,
            items = items,
            widgets = widgets,
            shortcuts = shortcuts,
            gridSpec = resolvedSpec,
        )
    }

    private fun inferGridSpecFromEntities(items: List<WorkspaceItemEntity>): GridSpec {
        val base = lastPersistedGridSpec
        val desktopItems = items.filter { it.container == "DESKTOP" }
        val maxCols = (desktopItems.maxOfOrNull { it.cellX + it.spanX } ?: base.columns).coerceIn(3, 8)
        val maxRows = (desktopItems.maxOfOrNull { it.cellY + it.spanY } ?: base.rows).coerceIn(3, 8)
        val dockCount = items.count { it.container == "DOCK" }.coerceIn(3, 7)
        return GridSpec(
            columns = maxOf(base.columns, maxCols),
            rows = maxOf(base.rows, maxRows),
            dockSlots = maxOf(base.dockSlots, dockCount),
        )
    }

    private class PersistenceTracker {
        val itemIds = mutableListOf<Long>()
        val widgetIds = mutableListOf<Int>()
        val shortcutIds = mutableListOf<String>()
    }

    internal suspend fun persistSnapshotInternal(snapshot: WorkspaceSnapshot) {
        lastPersistedGridSpec = snapshot.gridSpec
        val now = System.currentTimeMillis()
        val tracker = PersistenceTracker()

        val pageIdMap = mutableMapOf<PageId, Long>()
        snapshot.pages.sortedBy { it.position }.forEachIndexed { idx, page ->
            val insertedPageId = dao.insertPage(
                WorkspacePageEntity(
                    id = if (page.id.value > 0L) page.id.value else 0L,
                    position = idx,
                    createdAt = now,
                ),
            )
            pageIdMap[page.id] = insertedPageId
        }

        val activePageIds = pageIdMap.values.toList()
        if (activePageIds.isEmpty()) {
            dao.deleteAllPages()
        } else {
            dao.deletePagesExcept(activePageIds)
        }

        for (page in snapshot.pages) {
            val dbPageId = pageIdMap[page.id] ?: continue
            page.items.forEachIndexed { rank, item ->
                insertDomainItem(item, container = "DESKTOP", containerId = dbPageId, fallbackRank = rank, now = now, tracker = tracker)
            }
        }

        snapshot.dockItems.forEachIndexed { rank, item ->
            insertDomainItem(item, container = "DOCK", containerId = null, fallbackRank = rank, now = now, tracker = tracker)
        }

        if (tracker.itemIds.isEmpty()) {
            dao.deleteAllWorkspaceItems()
        } else {
            dao.deleteWorkspaceItemsExcept(tracker.itemIds)
        }

        if (tracker.widgetIds.isEmpty()) {
            dao.deleteAllWidgets()
        } else {
            dao.deleteWidgetsExcept(tracker.widgetIds)
        }

        if (tracker.shortcutIds.isEmpty()) {
            dao.deleteAllShortcuts()
        } else {
            dao.deleteShortcutsExcept(tracker.shortcutIds)
        }
        scheduleCloudLayoutMirror(snapshot)
    }

    private suspend fun insertDomainItem(
        item: WorkspaceItem,
        container: String,
        containerId: Long?,
        fallbackRank: Int,
        now: Long,
        tracker: PersistenceTracker,
    ) {
        when (item) {
            is WorkspaceItem.App -> {
                val (cx, cy, r) = when (val p = item.placement) {
                    is LeafPlacement.Desktop -> Triple(p.cellX, p.cellY, fallbackRank)
                    is LeafPlacement.Dock -> Triple(0, 0, p.rank)
                    is LeafPlacement.InFolder -> Triple(0, 0, p.rank)
                }
                val rowId = dao.insertWorkspaceItem(
                    WorkspaceItemEntity(
                        id = if (item.id.value > 0L) item.id.value else 0L,
                        type = "APP",
                        container = container,
                        containerId = containerId,
                        cellX = cx,
                        cellY = cy,
                        rank = r,
                        packageName = item.component.packageName,
                        activityClass = item.component.activityClass,
                        userSerial = item.component.userSerial,
                        orphanSince = item.orphanSinceEpochMs,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                tracker.itemIds.add(rowId)
            }

            is WorkspaceItem.PinnedShortcut -> {
                val (cx, cy, r) = when (val p = item.placement) {
                    is LeafPlacement.Desktop -> Triple(p.cellX, p.cellY, fallbackRank)
                    is LeafPlacement.Dock -> Triple(0, 0, p.rank)
                    is LeafPlacement.InFolder -> Triple(0, 0, p.rank)
                }
                val rowId = dao.insertWorkspaceItem(
                    WorkspaceItemEntity(
                        id = if (item.id.value > 0L) item.id.value else 0L,
                        type = "SHORTCUT",
                        container = container,
                        containerId = containerId,
                        cellX = cx,
                        cellY = cy,
                        rank = r,
                        title = item.label,
                        packageName = item.packageName,
                        userSerial = item.userSerial,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                tracker.itemIds.add(rowId)
                dao.upsertShortcutPin(
                    ShortcutPinEntity(
                        itemId = rowId,
                        shortcutId = item.shortcutId,
                        packageName = item.packageName,
                        userSerial = item.userSerial,
                        label = item.label,
                    ),
                )
                tracker.shortcutIds.add(item.shortcutId)
            }

            is WorkspaceItem.Folder -> {
                val (cx, cy, r) = when (val p = item.placement) {
                    is ContainerPlacement.Desktop -> Triple(p.cellX, p.cellY, fallbackRank)
                    is ContainerPlacement.Dock -> Triple(0, 0, p.rank)
                }
                val folderRowId = dao.insertWorkspaceItem(
                    WorkspaceItemEntity(
                        id = if (item.id.value > 0L) item.id.value else 0L,
                        type = "FOLDER",
                        container = container,
                        containerId = containerId,
                        cellX = cx,
                        cellY = cy,
                        rank = r,
                        title = item.title,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                tracker.itemIds.add(folderRowId)
                item.children.forEachIndexed { childIdx, child ->
                    val childRowId = dao.insertWorkspaceItem(
                        WorkspaceItemEntity(
                            id = if (child.id.value > 0L) child.id.value else 0L,
                            type = "APP",
                            container = "FOLDER",
                            containerId = folderRowId,
                            rank = childIdx,
                            packageName = child.component.packageName,
                            activityClass = child.component.activityClass,
                            userSerial = child.component.userSerial,
                            orphanSince = child.orphanSinceEpochMs,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    tracker.itemIds.add(childRowId)
                }
            }

            is WorkspaceItem.Widget -> {
                val rowId = dao.insertWorkspaceItem(
                    WorkspaceItemEntity(
                        id = if (item.id.value > 0L) item.id.value else 0L,
                        type = "WIDGET",
                        container = container,
                        containerId = containerId,
                        cellX = item.cellX,
                        cellY = item.cellY,
                        spanX = item.spanX,
                        spanY = item.spanY,
                        rank = fallbackRank,
                        title = item.label,
                        packageName = item.provider.packageName,
                        activityClass = item.provider.activityClass,
                        userSerial = item.provider.userSerial,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                tracker.itemIds.add(rowId)
                dao.upsertWidgetInstance(
                    WidgetInstanceEntity(
                        appWidgetId = item.appWidgetId.value,
                        itemId = rowId,
                        providerPackage = item.provider.packageName,
                        providerClass = item.provider.activityClass,
                        userSerial = item.provider.userSerial,
                        label = item.label,
                        minSpanX = item.minSpanX,
                        minSpanY = item.minSpanY,
                        maxSpanX = item.maxSpanX,
                        maxSpanY = item.maxSpanY,
                        needsConfig = item.status == WidgetStatus.NEEDS_CONFIG,
                        status = item.status.name,
                    ),
                )
                tracker.widgetIds.add(item.appWidgetId.value)
            }

            is WorkspaceItem.WidgetStack -> {
                val stackRowId = dao.insertWorkspaceItem(
                    WorkspaceItemEntity(
                        id = if (item.id.value > 0L) item.id.value else 0L,
                        type = "WIDGET_STACK",
                        container = container,
                        containerId = containerId,
                        cellX = item.cellX,
                        cellY = item.cellY,
                        spanX = item.spanX,
                        spanY = item.spanY,
                        rank = item.activeIndex,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                tracker.itemIds.add(stackRowId)
                item.widgets.forEachIndexed { idx, w ->
                    insertDomainItem(
                        item = w.copy(spanX = item.spanX, spanY = item.spanY),
                        container = "STACK",
                        containerId = stackRowId,
                        fallbackRank = idx,
                        now = now,
                        tracker = tracker,
                    )
                }
            }
        }
    }

    private fun applyDropToSnapshot(
        snapshot: WorkspaceSnapshot,
        resolution: DropResolution,
    ): WorkspaceSnapshot {
        val extracted = extractItemFromSnapshot(snapshot, resolutionDraggedId(resolution)) ?: return snapshot
        val (draggedItem, withoutDragged) = extracted

        return when (resolution) {
            is DropResolution.MoveToDesktop -> {
                val moved = GridOccupancyEngine.rebindDesktopPosition(
                    item = draggedItem,
                    pageId = resolution.pageId,
                    cellX = resolution.cellX,
                    cellY = resolution.cellY,
                )
                withoutDragged.copy(
                    pages = withoutDragged.pages.map { p ->
                        if (p.id == resolution.pageId) p.copy(items = p.items + moved) else p
                    },
                )
            }

            is DropResolution.MoveToDock -> {
                val dockList = withoutDragged.dockItems.toMutableList()
                val targetIndex = resolution.rank.coerceIn(0, dockList.size)
                val moved = when (draggedItem) {
                    is WorkspaceItem.App -> draggedItem.copy(placement = LeafPlacement.Dock(targetIndex))
                    is WorkspaceItem.PinnedShortcut -> draggedItem.copy(placement = LeafPlacement.Dock(targetIndex))
                    is WorkspaceItem.Folder -> draggedItem.copy(placement = ContainerPlacement.Dock(targetIndex))
                    else -> return snapshot
                }
                dockList.add(targetIndex, moved)
                withoutDragged.copy(dockItems = dockList)
            }

            is DropResolution.CreateFolder -> {
                if (draggedItem !is WorkspaceItem.App) return snapshot
                val newFolderId = nextItemId()
                fun replaceTarget(list: List<WorkspaceItem>): List<WorkspaceItem> = list.map { item ->
                    if (item.id == resolution.targetAppId && item is WorkspaceItem.App) {
                        WorkspaceItem.Folder(
                            id = newFolderId,
                            placement = resolution.placement,
                            title = resolution.defaultTitle,
                            children = listOf(
                                item.copy(placement = LeafPlacement.InFolder(newFolderId, 0)),
                                draggedItem.copy(placement = LeafPlacement.InFolder(newFolderId, 1)),
                            ),
                        )
                    } else {
                        item
                    }
                }
                withoutDragged.copy(
                    pages = withoutDragged.pages.map { it.copy(items = replaceTarget(it.items)) },
                    dockItems = replaceTarget(withoutDragged.dockItems),
                )
            }

            is DropResolution.AddToFolder -> {
                if (draggedItem !is WorkspaceItem.App) return snapshot
                fun appendToFolder(list: List<WorkspaceItem>): List<WorkspaceItem> = list.map { item ->
                    if (item.id == resolution.folderId && item is WorkspaceItem.Folder) {
                        val appended = draggedItem.copy(
                            placement = LeafPlacement.InFolder(item.id, item.children.size),
                        )
                        item.copy(children = item.children + appended)
                    } else {
                        item
                    }
                }
                withoutDragged.copy(
                    pages = withoutDragged.pages.map { it.copy(items = appendToFolder(it.items)) },
                    dockItems = appendToFolder(withoutDragged.dockItems),
                )
            }

            is DropResolution.MergeIntoWidgetStack -> {
                if (draggedItem !is WorkspaceItem.Widget) return snapshot
                val stackId = nextItemId()
                withoutDragged.copy(
                    pages = withoutDragged.pages.map { page ->
                        page.copy(
                            items = page.items.map { item ->
                                when {
                                    item.id == resolution.targetItemId && item is WorkspaceItem.Widget -> {
                                        WorkspaceItem.WidgetStack(
                                            id = stackId,
                                            pageId = item.pageId,
                                            cellX = item.cellX,
                                            cellY = item.cellY,
                                            spanX = item.spanX,
                                            spanY = item.spanY,
                                            activeIndex = 1,
                                            widgets = listOf(item, draggedItem),
                                        )
                                    }
                                    item.id == resolution.targetItemId && item is WorkspaceItem.WidgetStack -> {
                                        item.copy(
                                            activeIndex = item.widgets.size,
                                            widgets = item.widgets + draggedItem,
                                        )
                                    }
                                    else -> item
                                }
                            },
                        )
                    },
                )
            }

            is DropResolution.SwapItems -> {
                val moved = when (draggedItem) {
                    is WorkspaceItem.App -> draggedItem.copy(
                        placement = LeafPlacement.Desktop(resolution.movedPageId, resolution.movedCellX, resolution.movedCellY),
                    )
                    is WorkspaceItem.PinnedShortcut -> draggedItem.copy(
                        placement = LeafPlacement.Desktop(resolution.movedPageId, resolution.movedCellX, resolution.movedCellY),
                    )
                    is WorkspaceItem.Folder -> draggedItem.copy(
                        placement = ContainerPlacement.Desktop(resolution.movedPageId, resolution.movedCellX, resolution.movedCellY),
                    )
                    else -> return snapshot
                }
                val allItems = snapshot.pages.flatMap { it.items } + snapshot.dockItems
                val displacedItem = allItems.firstOrNull { it.id == resolution.displacedItemId } ?: return snapshot
                val displacedMoved = when (displacedItem) {
                    is WorkspaceItem.App -> displacedItem.copy(
                        placement = LeafPlacement.Desktop(resolution.displacedPageId, resolution.displacedCellX, resolution.displacedCellY),
                    )
                    is WorkspaceItem.PinnedShortcut -> displacedItem.copy(
                        placement = LeafPlacement.Desktop(resolution.displacedPageId, resolution.displacedCellX, resolution.displacedCellY),
                    )
                    is WorkspaceItem.Folder -> displacedItem.copy(
                        placement = ContainerPlacement.Desktop(resolution.displacedPageId, resolution.displacedCellX, resolution.displacedCellY),
                    )
                    else -> return snapshot
                }
                val cleaned = snapshot.copy(
                    pages = snapshot.pages.map { p ->
                        p.copy(items = p.items.filterNot { it.id == draggedItem.id || it.id == displacedItem.id })
                    },
                    dockItems = snapshot.dockItems.filterNot { it.id == draggedItem.id || it.id == displacedItem.id },
                )
                cleaned.copy(
                    pages = cleaned.pages.map { p ->
                        val toAdd = mutableListOf<WorkspaceItem>()
                        if (p.id == resolution.movedPageId) toAdd.add(moved)
                        if (p.id == resolution.displacedPageId) toAdd.add(displacedMoved)
                        if (toAdd.isNotEmpty()) p.copy(items = p.items + toAdd) else p
                    },
                )
            }

            is DropResolution.SwapDesktopAndDock -> {
                val movedToDock = when (draggedItem) {
                    is WorkspaceItem.App -> draggedItem.copy(placement = LeafPlacement.Dock(resolution.targetDockRank))
                    is WorkspaceItem.PinnedShortcut -> draggedItem.copy(placement = LeafPlacement.Dock(resolution.targetDockRank))
                    is WorkspaceItem.Folder -> draggedItem.copy(placement = ContainerPlacement.Dock(resolution.targetDockRank))
                    else -> return snapshot
                }
                val displacedDockItem = withoutDragged.dockItems.firstOrNull { it.id == resolution.displacedDockItemId }
                    ?: return snapshot
                val displacedToDesktop = GridOccupancyEngine.rebindDesktopPosition(
                    item = displacedDockItem,
                    pageId = resolution.displacedPageId,
                    cellX = resolution.displacedCellX,
                    cellY = resolution.displacedCellY,
                )
                val updatedDock = withoutDragged.dockItems
                    .sortedBy { dockItemRank(it) }
                    .map { item -> if (item.id == displacedDockItem.id) movedToDock else item }
                    .mapIndexed { idx, item -> rebindDockItemRank(item, idx) }
                val updatedPages = withoutDragged.pages.map { page ->
                    if (page.id == resolution.displacedPageId) {
                        page.copy(items = page.items + displacedToDesktop)
                    } else {
                        page
                    }
                }
                withoutDragged.copy(
                    pages = updatedPages,
                    dockItems = updatedDock,
                )
            }

            is DropResolution.Reject -> snapshot
        }
    }

    private fun dockItemRank(item: WorkspaceItem): Int = when (item) {
        is WorkspaceItem.App -> (item.placement as? LeafPlacement.Dock)?.rank ?: 0
        is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Dock)?.rank ?: 0
        is WorkspaceItem.Folder -> (item.placement as? ContainerPlacement.Dock)?.rank ?: 0
        is WorkspaceItem.Widget, is WorkspaceItem.WidgetStack -> Int.MAX_VALUE
    }

    private fun rebindDockItemRank(item: WorkspaceItem, rank: Int): WorkspaceItem = when (item) {
        is WorkspaceItem.App -> item.copy(placement = LeafPlacement.Dock(rank))
        is WorkspaceItem.PinnedShortcut -> item.copy(placement = LeafPlacement.Dock(rank))
        is WorkspaceItem.Folder -> item.copy(placement = ContainerPlacement.Dock(rank))
        is WorkspaceItem.Widget, is WorkspaceItem.WidgetStack -> item
    }

    private fun extractItemFromSnapshot(
        snapshot: WorkspaceSnapshot,
        itemId: ItemId,
    ): Pair<WorkspaceItem, WorkspaceSnapshot>? {
        var found: WorkspaceItem? = null

        fun stripFrom(items: List<WorkspaceItem>): List<WorkspaceItem> {
            return items.mapNotNull { item ->
                when {
                    item.id == itemId -> {
                        found = item
                        null
                    }
                    item is WorkspaceItem.Folder -> {
                        val hit = item.children.firstOrNull { it.id == itemId }
                        if (hit != null) {
                            found = hit
                            item.copy(children = item.children.filter { it.id != itemId })
                        } else {
                            item
                        }
                    }
                    else -> item
                }
            }
        }

        val nextPages = snapshot.pages.map { it.copy(items = stripFrom(it.items)) }
        val nextDock = stripFrom(snapshot.dockItems)
        val target = found ?: return null
        return target to snapshot.copy(pages = nextPages, dockItems = nextDock)
    }

    private fun resolutionDraggedId(resolution: DropResolution): ItemId = when (resolution) {
        is DropResolution.MoveToDesktop -> resolution.itemId
        is DropResolution.MoveToDock -> resolution.itemId
        is DropResolution.CreateFolder -> resolution.draggedAppId
        is DropResolution.AddToFolder -> resolution.draggedAppId
        is DropResolution.MergeIntoWidgetStack -> resolution.draggedWidgetId
        is DropResolution.SwapItems -> resolution.movedItemId
        is DropResolution.SwapDesktopAndDock -> resolution.draggedItemId
        is DropResolution.Reject -> ItemId(-1L)
    }

    private fun nextItemId(): ItemId = ItemId(syntheticIdCounter.incrementAndGet())

    companion object {
        private const val CLOUD_MIRROR_DEBOUNCE_MS = 2_000L

        private val DOCK_FALLBACK_ROLE_BUCKETS: List<List<String>> = listOf(
            listOf("caller", "dialer", "phone"),
            listOf("mms", "messaging", "sms", "whatsapp"),
            listOf("phoenix", "chrome", "browser"),
            listOf("camera"),
            listOf("gallery"),
        )

        private val DOCK_PRIORITY_KEYWORDS: List<String> = listOf(
            "caller",
            "dialer",
            "phone",
            "mms",
            "messaging",
            "sms",
            "whatsapp",
            "phoenix",
            "chrome",
            "browser",
            "camera",
            "gallery",
        )

        internal fun selectInitialDockApps(
            visibleApps: List<AppEntry>,
            dockSlots: Int,
            preferredDockKeys: List<ComponentKey> = emptyList(),
        ): List<AppEntry> {
            val visible = visibleApps.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }
            if (dockSlots <= 0 || visible.isEmpty()) return emptyList()

            val dockCandidates = ArrayList<AppEntry>(minOf(dockSlots, visible.size))
            val usedKeys = HashSet<ComponentKey>()
            val usedPackages = HashSet<String>()

            fun tryAdd(app: AppEntry?, allowDuplicatePackage: Boolean = false): Boolean {
                if (app == null || dockCandidates.size >= dockSlots) return false
                if (!allowDuplicatePackage && app.key.packageName in usedPackages) return false
                if (!usedKeys.add(app.key)) return false
                usedPackages.add(app.key.packageName)
                dockCandidates.add(app)
                return true
            }

            val visibleByKey = visible.associateBy { it.key }
            for (preferredKey in preferredDockKeys) {
                if (dockCandidates.size >= dockSlots) break
                val exact = visibleByKey[preferredKey]
                val resolved = exact ?: visible.firstOrNull { candidate ->
                    candidate.key !in usedKeys &&
                        candidate.key.packageName == preferredKey.packageName &&
                        candidate.key.userSerial == preferredKey.userSerial
                }
                tryAdd(resolved)
            }

            for (bucket in DOCK_FALLBACK_ROLE_BUCKETS) {
                if (dockCandidates.size >= dockSlots) break
                val roleAlreadyCovered = dockCandidates.any { existing ->
                    val pkg = existing.key.packageName.lowercase(Locale.ROOT)
                    bucket.any { keyword -> pkg.contains(keyword) }
                }
                if (roleAlreadyCovered) continue
                for (keyword in bucket) {
                    val match = visible.firstOrNull { app ->
                        app.key !in usedKeys &&
                            app.key.packageName !in usedPackages &&
                            app.key.packageName.lowercase(Locale.ROOT).contains(keyword)
                    }
                    if (tryAdd(match)) break
                }
            }

            for (keyword in DOCK_PRIORITY_KEYWORDS) {
                if (dockCandidates.size >= dockSlots) break
                val match = visible.firstOrNull { app ->
                    app.key !in usedKeys &&
                        app.key.packageName !in usedPackages &&
                        app.key.packageName.lowercase(Locale.ROOT).contains(keyword)
                }
                tryAdd(match)
            }

            for (app in visible) {
                if (dockCandidates.size >= dockSlots) break
                tryAdd(app)
            }

            return dockCandidates
        }

        internal fun containsComponent(
            snapshot: WorkspaceSnapshot,
            component: ComponentKey,
        ): Boolean {
            fun listContains(items: List<WorkspaceItem>): Boolean = items.any { item ->
                when (item) {
                    is WorkspaceItem.App -> item.component == component
                    is WorkspaceItem.Folder -> item.children.any { it.component == component }
                    else -> false
                }
            }
            return snapshot.pages.any { listContains(it.items) } || listContains(snapshot.dockItems)
        }

        internal fun containsPinnedShortcut(
            snapshot: WorkspaceSnapshot,
            packageName: String,
            shortcutId: String,
            userSerial: Long,
        ): Boolean {
            fun listContains(items: List<WorkspaceItem>): Boolean = items.any { item ->
                item is WorkspaceItem.PinnedShortcut &&
                    item.packageName == packageName &&
                    item.shortcutId == shortcutId &&
                    item.userSerial == userSerial
            }
            return snapshot.pages.any { listContains(it.items) } || listContains(snapshot.dockItems)
        }

        internal fun computeAddAppToHome(
            current: WorkspaceSnapshot,
            component: ComponentKey,
            gridSpec: GridSpec,
            reservePage0TopRow: Boolean,
            allowDuplicate: Boolean,
            nextItemId: () -> ItemId,
        ): WorkspaceSnapshot? {
            if (!allowDuplicate && containsComponent(current, component)) {
                return null
            }

            for (page in current.pages.sortedBy { it.position }) {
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
                        id = nextItemId(),
                        placement = LeafPlacement.Desktop(page.id, free.first, free.second),
                        component = component,
                    )
                    val updatedPages = current.pages.map {
                        if (it.id == page.id) it.copy(items = it.items + newItem) else it
                    }
                    return current.copy(pages = updatedPages)
                }
            }

            if (current.pages.size >= GridOccupancyEngine.MAX_PAGES) {
                return null
            }

            val newPageId = PageId(nextItemId().value)
            val newApp = WorkspaceItem.App(
                id = nextItemId(),
                placement = LeafPlacement.Desktop(newPageId, 0, 0),
                component = component,
            )
            val newPage = WorkspacePage(
                id = newPageId,
                position = current.pages.size,
                items = listOf(newApp),
            )
            return current.copy(pages = current.pages + newPage)
        }

        internal fun computePinShortcut(
            current: WorkspaceSnapshot,
            shortcutId: String,
            packageName: String,
            userSerial: Long,
            label: String,
            gridSpec: GridSpec,
            reservePage0TopRow: Boolean,
            nextItemId: () -> ItemId,
        ): WorkspaceSnapshot? {
            if (containsPinnedShortcut(current, packageName, shortcutId, userSerial)) {
                return null
            }

            for (page in current.pages.sortedBy { it.position }) {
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
                        id = nextItemId(),
                        placement = LeafPlacement.Desktop(page.id, free.first, free.second),
                        shortcutId = shortcutId,
                        packageName = packageName,
                        userSerial = userSerial,
                        label = label,
                    )
                    val updatedPages = current.pages.map {
                        if (it.id == page.id) it.copy(items = it.items + item) else it
                    }
                    return current.copy(pages = updatedPages)
                }
            }

            if (current.pages.size >= GridOccupancyEngine.MAX_PAGES) return null
            val newPageId = PageId(nextItemId().value)
            val item = WorkspaceItem.PinnedShortcut(
                id = nextItemId(),
                placement = LeafPlacement.Desktop(newPageId, 0, 0),
                shortcutId = shortcutId,
                packageName = packageName,
                userSerial = userSerial,
                label = label,
            )
            val newPage = WorkspacePage(newPageId, current.pages.size, listOf(item))
            return current.copy(pages = current.pages + newPage)
        }

        internal fun collectAllWidgetIds(snapshot: WorkspaceSnapshot): Set<Int> {
            val ids = HashSet<Int>()
            for (page in snapshot.pages) {
                for (item in page.items) {
                    when (item) {
                        is WorkspaceItem.Widget -> ids.add(item.appWidgetId.value)
                        is WorkspaceItem.WidgetStack -> item.widgets.forEach { ids.add(it.appWidgetId.value) }
                        else -> Unit
                    }
                }
            }
            return ids
        }

        internal fun resolveAppWidgetIdForPlacement(
            snapshot: WorkspaceSnapshot,
            candidate: WidgetProviderCandidate,
            requestedId: AppWidgetId,
        ): AppWidgetId {
            if (!AuroraBuiltInWidget.isBuiltIn(candidate.provider)) return requestedId
            val existingIds = collectAllWidgetIds(snapshot)
            return if (AuroraBuiltInWidget.isBuiltInId(requestedId) && requestedId.value !in existingIds) {
                requestedId
            } else {
                AuroraBuiltInWidget.allocateBuiltInWidgetId(existingIds)
            }
        }

        internal fun computeItemRemoval(
            current: WorkspaceSnapshot,
            itemId: ItemId,
        ): Pair<WorkspaceSnapshot, List<AppWidgetId>> {
            val removedSystemWidgetIds = mutableListOf<AppWidgetId>()

            fun collectSystemWidgetId(widget: WorkspaceItem.Widget) {
                if (!AuroraBuiltInWidget.isBuiltIn(widget.provider) && !AuroraBuiltInWidget.isBuiltInId(widget.appWidgetId)) {
                    removedSystemWidgetIds.add(widget.appWidgetId)
                }
            }

            fun filterList(items: List<WorkspaceItem>): List<WorkspaceItem> {
                return items.mapNotNull { item ->
                    when {
                        item.id == itemId -> {
                            if (item is WorkspaceItem.Widget) collectSystemWidgetId(item)
                            if (item is WorkspaceItem.WidgetStack) {
                                item.widgets.forEach { collectSystemWidgetId(it) }
                            }
                            null
                        }
                        item is WorkspaceItem.Folder -> {
                            item.copy(children = item.children.filter { it.id != itemId })
                        }
                        item is WorkspaceItem.WidgetStack -> {
                            val removedChild = item.widgets.firstOrNull { it.id == itemId }
                            if (removedChild != null) collectSystemWidgetId(removedChild)
                            item.copy(widgets = item.widgets.filter { it.id != itemId })
                        }
                        else -> item
                    }
                }
            }

            val next = WorkspaceSnapshot(
                pages = current.pages.map { it.copy(items = filterList(it.items)) },
                dockItems = filterList(current.dockItems),
                gridSpec = current.gridSpec,
            )
            return GridOccupancyEngine.normalizeSnapshot(next, pruneEmptyPages = false) to removedSystemWidgetIds
        }

        internal fun computeReconciliation(
            current: WorkspaceSnapshot,
            presentKeys: Set<ComponentKey>,
            uninstalledPackages: Set<String>,
            nowEpochMs: Long,
            removedPackages: Set<RemovedPackage> = emptySet(),
        ): Pair<WorkspaceSnapshot, List<AppWidgetId>> {
            val presentPackagesByUser = presentKeys.mapTo(HashSet(presentKeys.size * 2)) {
                RemovedPackage(it.packageName, it.userSerial)
            }
            val removedByPkgName = removedPackages.mapTo(HashSet(removedPackages.size * 2)) { it.packageName }
            val orphanedWidgetIds = mutableListOf<AppWidgetId>()

            fun isPackageRemovedForUser(packageName: String, userSerial: Long): Boolean {
                val target = RemovedPackage(packageName, userSerial)
                if (target in presentPackagesByUser) return false
                if (removedPackages.isNotEmpty()) {
                    if (packageName in removedByPkgName) {
                        return target in removedPackages
                    }
                    return packageName in uninstalledPackages
                }
                return packageName in uninstalledPackages
            }

            fun reconcileApp(app: WorkspaceItem.App): WorkspaceItem.App? {
                if (app.component in presentKeys) {
                    return if (app.orphanSinceEpochMs != null) app.copy(orphanSinceEpochMs = null) else app
                }
                if (isPackageRemovedForUser(app.component.packageName, app.component.userSerial)) {
                    return null
                }
                val since = app.orphanSinceEpochMs ?: nowEpochMs
                return if (nowEpochMs - since > GridOccupancyEngine.ORPHAN_RETENTION_MS) {
                    null
                } else {
                    app.copy(orphanSinceEpochMs = since)
                }
            }

            fun reconcileWidget(widget: WorkspaceItem.Widget): WorkspaceItem.Widget {
                if (AuroraBuiltInWidget.isBuiltIn(widget.provider)) {
                    return if (widget.status == WidgetStatus.ACTIVE) {
                        widget
                    } else {
                        widget.copy(status = WidgetStatus.ACTIVE)
                    }
                }
                return if (isPackageRemovedForUser(widget.provider.packageName, widget.provider.userSerial)) {
                    if (widget.status != WidgetStatus.PROVIDER_MISSING && !AuroraBuiltInWidget.isBuiltInId(widget.appWidgetId)) {
                        orphanedWidgetIds.add(widget.appWidgetId)
                    }
                    widget.copy(status = WidgetStatus.PROVIDER_MISSING)
                } else {
                    widget
                }
            }

            fun reconcileItem(item: WorkspaceItem): WorkspaceItem? = when (item) {
                is WorkspaceItem.App -> reconcileApp(item)
                is WorkspaceItem.PinnedShortcut -> {
                    if (isPackageRemovedForUser(item.packageName, item.userSerial)) null else item
                }
                is WorkspaceItem.Folder -> {
                    item.copy(children = item.children.mapNotNull { reconcileApp(it) })
                }
                is WorkspaceItem.Widget -> reconcileWidget(item)
                is WorkspaceItem.WidgetStack -> {
                    item.copy(widgets = item.widgets.map { reconcileWidget(it) })
                }
            }

            val reconciled = WorkspaceSnapshot(
                pages = current.pages.map { p -> p.copy(items = p.items.mapNotNull { reconcileItem(it) }) },
                dockItems = current.dockItems.mapNotNull { reconcileItem(it) },
                gridSpec = current.gridSpec,
            )
            val normalized = GridOccupancyEngine.normalizeSnapshot(reconciled, pruneEmptyPages = false)
            return normalized to orphanedWidgetIds
        }

        internal fun computeReorderedSnapshot(
            current: WorkspaceSnapshot,
            pageId: PageId,
            targetIndex: Int,
        ): WorkspaceSnapshot? {
            val updated = GridOccupancyEngine.reorderPage(current, pageId, targetIndex)
            return if (updated == current) null else updated
        }

        internal fun selectFolderChildrenForSort(
            allItems: List<WorkspaceItemEntity>,
            folderId: Long,
        ): List<WorkspaceItemEntity> = allItems.filter {
            it.container == "FOLDER" && it.containerId == folderId && it.type == "APP"
        }

        internal fun computeNewFolderChildEntities(
            folderId: Long,
            existingChildren: List<WorkspaceItemEntity>,
            components: List<ComponentKey>,
            nowEpochMs: Long,
        ): List<WorkspaceItemEntity> {
            if (components.isEmpty()) return emptyList()
            val existingKeys = existingChildren.mapNotNull { child ->
                val pkg = child.packageName ?: return@mapNotNull null
                val cls = child.activityClass ?: return@mapNotNull null
                ComponentKey(pkg, cls, child.userSerial)
            }.toMutableSet()
            var nextRank = (existingChildren.maxOfOrNull { it.rank } ?: -1) + 1
            val toInsert = mutableListOf<WorkspaceItemEntity>()
            for (component in components) {
                if (existingKeys.add(component)) {
                    toInsert.add(
                        WorkspaceItemEntity(
                            id = 0L,
                            type = "APP",
                            container = "FOLDER",
                            containerId = folderId,
                            rank = nextRank++,
                            packageName = component.packageName,
                            activityClass = component.activityClass,
                            userSerial = component.userSerial,
                            createdAt = nowEpochMs,
                            updatedAt = nowEpochMs,
                        ),
                    )
                }
            }
            return toInsert
        }

        internal fun relocatePageForDeletion(
            current: WorkspaceSnapshot,
            pageId: PageId,
            gridSpec: GridSpec,
            reservePage0TopRow: Boolean = false,
        ): WorkspaceSnapshot? {
            if (current.pages.size <= 1) return null
            val targetPage = current.pages.firstOrNull { it.id == pageId } ?: return null
            val remainingPages = current.pages
                .filter { it.id != pageId }
                .sortedBy { it.position }
            val targetItems = targetPage.items
            val relocatedPages = if (targetItems.isNotEmpty()) {
                val tempPages = remainingPages.toMutableList()
                for (item in targetItems) {
                    var placed = false
                    for (pIdx in tempPages.indices) {
                        val p = tempPages[pIdx]
                        val span = GridOccupancyEngine.itemSpan(item)
                        val minRow = if (pIdx == 0 && reservePage0TopRow && gridSpec.rows > 1) 1 else 0
                        val free = GridOccupancyEngine.findFirstFreeSpan(
                            items = p.items,
                            columns = gridSpec.columns,
                            rows = gridSpec.rows,
                            spanX = span.first,
                            spanY = span.second,
                            minRow = minRow,
                        )
                        if (free != null) {
                            placed = true
                            val relocatedItem = GridOccupancyEngine.rebindDesktopPosition(
                                item = item,
                                pageId = p.id,
                                cellX = free.first,
                                cellY = free.second,
                            )
                            tempPages[pIdx] = p.copy(items = p.items + relocatedItem)
                            break
                        }
                    }
                    if (!placed) return null
                }
                tempPages
            } else {
                remainingPages
            }
            val normalizedPages = relocatedPages.mapIndexed { idx, p -> p.copy(position = idx) }
            return current.copy(pages = normalizedPages)
        }

        internal fun assembleSnapshot(
            pages: List<WorkspacePageEntity>,
            items: List<WorkspaceItemEntity>,
            widgets: List<WidgetInstanceEntity>,
            shortcuts: List<ShortcutPinEntity>,
            gridSpec: GridSpec,
        ): WorkspaceSnapshot {
            val widgetByItemId = widgets.associateBy { it.itemId }
            val shortcutByItemId = shortcuts.associateBy { it.itemId }
            val folderChildrenByFolderId = items
                .filter { it.container == "FOLDER" && it.type == "APP" && it.containerId != null }
                .groupBy { it.containerId!! }
            val stackChildrenByStackId = items
                .filter { it.container == "STACK" && it.type == "WIDGET" && it.containerId != null }
                .groupBy { it.containerId!! }

            fun toDomainItem(entity: WorkspaceItemEntity, pageId: PageId?): WorkspaceItem? {
                return when (entity.type) {
                    "APP" -> {
                        val pkg = entity.packageName ?: return null
                        val cls = entity.activityClass ?: return null
                        val placement = if (entity.container == "DOCK") {
                            LeafPlacement.Dock(entity.rank)
                        } else {
                            LeafPlacement.Desktop(pageId ?: return null, entity.cellX, entity.cellY)
                        }
                        WorkspaceItem.App(
                            id = ItemId(entity.id),
                            placement = placement,
                            component = ComponentKey(pkg, cls, entity.userSerial),
                            orphanSinceEpochMs = entity.orphanSince,
                        )
                    }

                    "SHORTCUT" -> {
                        val pin = shortcutByItemId[entity.id]
                        val pkg = pin?.packageName ?: entity.packageName ?: return null
                        val placement = if (entity.container == "DOCK") {
                            LeafPlacement.Dock(entity.rank)
                        } else {
                            LeafPlacement.Desktop(pageId ?: return null, entity.cellX, entity.cellY)
                        }
                        WorkspaceItem.PinnedShortcut(
                            id = ItemId(entity.id),
                            placement = placement,
                            shortcutId = pin?.shortcutId ?: "",
                            packageName = pkg,
                            userSerial = pin?.userSerial ?: entity.userSerial,
                            label = pin?.label ?: entity.title ?: "Shortcut",
                        )
                    }

                    "FOLDER" -> {
                        val placement = if (entity.container == "DOCK") {
                            ContainerPlacement.Dock(entity.rank)
                        } else {
                            ContainerPlacement.Desktop(pageId ?: return null, entity.cellX, entity.cellY)
                        }
                        val children = folderChildrenByFolderId[entity.id].orEmpty()
                            .sortedBy { it.rank }
                            .mapNotNull { child ->
                                val pkg = child.packageName ?: return@mapNotNull null
                                val cls = child.activityClass ?: return@mapNotNull null
                                WorkspaceItem.App(
                                    id = ItemId(child.id),
                                    placement = LeafPlacement.InFolder(ItemId(entity.id), child.rank),
                                    component = ComponentKey(pkg, cls, child.userSerial),
                                    orphanSinceEpochMs = child.orphanSince,
                                )
                            }
                        WorkspaceItem.Folder(
                            id = ItemId(entity.id),
                            placement = placement,
                            title = entity.title ?: "Folder",
                            children = children,
                        )
                    }

                    "WIDGET" -> {
                        val pId = pageId ?: return null
                        val wInst = widgetByItemId[entity.id] ?: return null
                        val status = runCatching { WidgetStatus.valueOf(wInst.status) }
                            .getOrDefault(WidgetStatus.ACTIVE)
                        WorkspaceItem.Widget(
                            id = ItemId(entity.id),
                            pageId = pId,
                            cellX = entity.cellX,
                            cellY = entity.cellY,
                            spanX = entity.spanX,
                            spanY = entity.spanY,
                            appWidgetId = AppWidgetId(wInst.appWidgetId),
                            provider = ComponentKey(wInst.providerPackage, wInst.providerClass, wInst.userSerial),
                            label = wInst.label,
                            minSpanX = wInst.minSpanX,
                            minSpanY = wInst.minSpanY,
                            maxSpanX = wInst.maxSpanX,
                            maxSpanY = wInst.maxSpanY,
                            status = status,
                        )
                    }

                    "WIDGET_STACK" -> {
                        val pId = pageId ?: return null
                        val childWidgets = stackChildrenByStackId[entity.id].orEmpty()
                            .sortedBy { it.rank }
                            .mapNotNull { child -> toDomainItem(child, pId) as? WorkspaceItem.Widget }
                        WorkspaceItem.WidgetStack(
                            id = ItemId(entity.id),
                            pageId = pId,
                            cellX = entity.cellX,
                            cellY = entity.cellY,
                            spanX = entity.spanX,
                            spanY = entity.spanY,
                            activeIndex = entity.rank.coerceIn(0, (childWidgets.size - 1).coerceAtLeast(0)),
                            widgets = childWidgets,
                        )
                    }

                    else -> null
                }
            }

            val desktopByPage = items.filter { it.container == "DESKTOP" && it.containerId != null }
                .groupBy { it.containerId!! }

            val builtPages = if (pages.isEmpty()) {
                listOf(WorkspacePage(PageId(1L), 0, emptyList()))
            } else {
                pages.sortedBy { it.position }.map { pageEntity ->
                    val pageId = PageId(pageEntity.id)
                    val pageItems = desktopByPage[pageEntity.id].orEmpty()
                        .mapNotNull { toDomainItem(it, pageId) }
                    WorkspacePage(
                        id = pageId,
                        position = pageEntity.position,
                        items = pageItems,
                    )
                }
            }

            val dockDomain = items.filter { it.container == "DOCK" }
                .sortedBy { it.rank }
                .mapNotNull { toDomainItem(it, null) }

            return WorkspaceSnapshot(
                pages = builtPages,
                dockItems = dockDomain,
                gridSpec = gridSpec,
            )
        }
    }
}
