package app.aurora.launcher.core.data.repository

import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.db.AppEntryEntity
import app.aurora.launcher.core.data.db.AppUsageDailyEntity
import app.aurora.launcher.core.data.db.AppUsageSlotEntity
import app.aurora.launcher.core.data.db.AuroraDao
import app.aurora.launcher.core.data.db.IconOverrideEntity
import app.aurora.launcher.core.data.db.LayoutSnapshotEntity
import app.aurora.launcher.core.data.db.SearchHistoryEntity
import app.aurora.launcher.core.data.db.ShortcutPinEntity
import app.aurora.launcher.core.data.db.WidgetInstanceEntity
import app.aurora.launcher.core.data.db.WorkspaceItemEntity
import app.aurora.launcher.core.data.db.WorkspacePageEntity
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.testing.FakeWorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class PageSortRepositoryTest {

    private val spec = GridSpec(columns = 4, rows = 6, dockSlots = 4)
    private val page0Id = PageId(1L)
    private val page1Id = PageId(2L)

    @Test
    fun `WorkspaceRepositoryImpl sortPage persists sorted order, records snapshot, supports undo, and returns false on no-op`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_page_sort_repo_").toFile()
        val dao = InMemoryWorkspaceDao()
        val txCount = AtomicInteger(0)
        val dispatchers = AuroraDispatchers(
            io = Dispatchers.Default,
            default = Dispatchers.Default,
            main = Dispatchers.Default,
        )
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = dispatchers,
            transactionExecutor = { block ->
                txCount.incrementAndGet()
                block()
            },
        )

        try {
            val anchoredWidget = WorkspaceItem.Widget(
                id = ItemId(10L),
                pageId = page0Id,
                cellX = 0,
                cellY = 1,
                spanX = 2,
                spanY = 2,
                appWidgetId = AppWidgetId(101),
                provider = ComponentKey("pkg.clock", "ClockWidget", 0L),
                label = "Clock",
            )
            val appZ = WorkspaceItem.App(
                id = ItemId(11L),
                placement = LeafPlacement.Desktop(page0Id, 2, 1),
                component = ComponentKey("pkg.zebra", "Main", 0L),
            )
            val appA = WorkspaceItem.App(
                id = ItemId(12L),
                placement = LeafPlacement.Desktop(page0Id, 3, 1),
                component = ComponentKey("pkg.alpha", "Main", 0L),
            )
            val folderTools = WorkspaceItem.Folder(
                id = ItemId(13L),
                placement = ContainerPlacement.Desktop(page0Id, 0, 3),
                title = "Tools",
                children = listOf(
                    WorkspaceItem.App(
                        id = ItemId(131L),
                        placement = LeafPlacement.InFolder(ItemId(13L), 0),
                        component = ComponentKey("pkg.tool.one", "Main", 0L),
                    ),
                    WorkspaceItem.App(
                        id = ItemId(132L),
                        placement = LeafPlacement.InFolder(ItemId(13L), 1),
                        component = ComponentKey("pkg.tool.two", "Main", 0L),
                    ),
                ),
            )
            val page1App = WorkspaceItem.App(
                id = ItemId(21L),
                placement = LeafPlacement.Desktop(page1Id, 2, 2),
                component = ComponentKey("pkg.page2", "Main", 0L),
            )
            val dockApp = WorkspaceItem.App(
                id = ItemId(31L),
                placement = LeafPlacement.Dock(0),
                component = ComponentKey("pkg.dock", "Main", 0L),
            )

            val initial = WorkspaceSnapshot(
                pages = listOf(
                    WorkspacePage(page0Id, 0, listOf(anchoredWidget, appZ, appA, folderTools)),
                    WorkspacePage(page1Id, 1, listOf(page1App)),
                ),
                dockItems = listOf(dockApp),
                gridSpec = spec,
            )
            repo.persistSnapshotInternal(initial)

            val labels = mapOf(
                appZ.id to "Zebra",
                appA.id to "Alpha",
            )

            val changed = repo.sortPage(
                pageId = page0Id,
                order = PageSortOrder.NAME_ASC,
                labelByItemId = labels,
                reservePage0TopRow = true,
            )
            assertTrue(changed)
            assertEquals(1, txCount.get())

            // Persisted DB reflects sorted coordinates around the anchored 2x2 widget at (0, 1)
            val persisted = repo.loadCurrentSnapshot(spec)
            val p0Bounds = persisted.pages[0].items.associate { item ->
                val b = GridOccupancyEngine.itemDesktopBounds(item)!!
                item.id to (b.first to b.second)
            }
            assertEquals(0 to 1, p0Bounds[anchoredWidget.id])
            assertEquals(2 to 1, p0Bounds[appA.id])
            assertEquals(3 to 1, p0Bounds[folderTools.id])
            assertEquals(2 to 2, p0Bounds[appZ.id])

            // Other pages and dock remain untouched
            assertEquals(listOf(page1App), persisted.pages[1].items)
            assertEquals(listOf(dockApp), persisted.dockItems)

            // Snapshot recorded prior to sort
            val latestSnapshot = dao.getLatestSnapshot()
            assertNotNull(latestSnapshot)
            assertEquals("Before page sort", latestSnapshot!!.reason)
            assertEquals(1, dao.snapshotCount())

            // Re-running identical sort is a no-op returning false and writing no extra snapshot
            val secondChanged = repo.sortPage(
                pageId = page0Id,
                order = PageSortOrder.NAME_ASC,
                labelByItemId = labels,
                reservePage0TopRow = true,
            )
            assertFalse(secondChanged)
            assertEquals(2, txCount.get())
            assertEquals(1, dao.snapshotCount())

            // Undo via restoreLatestSnapshot restores exact pre-sort placement
            assertTrue(repo.restoreLatestSnapshot())
            val restored = repo.loadCurrentSnapshot(spec)
            val restoredBounds = restored.pages[0].items.associate { item ->
                val b = GridOccupancyEngine.itemDesktopBounds(item)!!
                item.id to (b.first to b.second)
            }
            assertEquals(2 to 1, restoredBounds[appZ.id])
            assertEquals(3 to 1, restoredBounds[appA.id])
            assertEquals(0 to 3, restoredBounds[folderTools.id])
        } finally {
            repo.clearCloudLayoutMirror()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `FakeWorkspaceRepository sortPage sorts in-place and returns false when already sorted`() = runBlocking {
        val appZ = WorkspaceItem.App(
            id = ItemId(1L),
            placement = LeafPlacement.Desktop(page0Id, 0, 0),
            component = ComponentKey("pkg.z", "Main", 0L),
        )
        val appA = WorkspaceItem.App(
            id = ItemId(2L),
            placement = LeafPlacement.Desktop(page0Id, 2, 1),
            component = ComponentKey("pkg.a", "Main", 0L),
        )
        val repo = FakeWorkspaceRepository(
            WorkspaceSnapshot(
                pages = listOf(WorkspacePage(page0Id, 0, listOf(appZ, appA))),
                dockItems = emptyList(),
                gridSpec = spec,
            ),
        )

        val labels = mapOf(appZ.id to "Zebra", appA.id to "Alpha")
        val categories = mapOf(appZ.id to "Utilities", appA.id to "Games")

        assertTrue(
            repo.sortPage(
                pageId = page0Id,
                order = PageSortOrder.CATEGORY,
                labelByItemId = labels,
                categoryByItemId = categories,
            ),
        )
        val afterSort = repo.current.value.pages.single().items.associate { item ->
            val b = GridOccupancyEngine.itemDesktopBounds(item)!!
            item.id to (b.first to b.second)
        }
        assertEquals(0 to 0, afterSort[appA.id])
        assertEquals(1 to 0, afterSort[appZ.id])

        assertFalse(
            repo.sortPage(
                pageId = page0Id,
                order = PageSortOrder.CATEGORY,
                labelByItemId = labels,
                categoryByItemId = categories,
            ),
        )
    }

    private class InMemoryWorkspaceDao : AuroraDao {
        private val idSeq = AtomicLong(1_000L)
        private val pages = LinkedHashMap<Long, WorkspacePageEntity>()
        private val items = LinkedHashMap<Long, WorkspaceItemEntity>()
        private val widgets = LinkedHashMap<Int, WidgetInstanceEntity>()
        private val shortcuts = LinkedHashMap<Long, ShortcutPinEntity>()
        private val snapshotsList = mutableListOf<LayoutSnapshotEntity>()

        private val pagesFlow = MutableStateFlow<List<WorkspacePageEntity>>(emptyList())
        private val itemsFlow = MutableStateFlow<List<WorkspaceItemEntity>>(emptyList())
        private val widgetsFlow = MutableStateFlow<List<WidgetInstanceEntity>>(emptyList())
        private val shortcutsFlow = MutableStateFlow<List<ShortcutPinEntity>>(emptyList())
        private val snapshotsFlow = MutableStateFlow<List<LayoutSnapshotEntity>>(emptyList())

        fun snapshotCount(): Int = synchronized(snapshotsList) { snapshotsList.size }

        override fun observePages(): Flow<List<WorkspacePageEntity>> = pagesFlow
        override suspend fun getPages(): List<WorkspacePageEntity> = synchronized(pages) {
            pages.values.sortedBy { it.position }
        }
        override suspend fun insertPage(page: WorkspacePageEntity): Long = synchronized(pages) {
            val id = if (page.id > 0L) page.id else idSeq.incrementAndGet()
            pages[id] = page.copy(id = id)
            pagesFlow.value = pages.values.sortedBy { it.position }
            id
        }
        override suspend fun deleteAllPages() = synchronized(pages) {
            pages.clear()
            pagesFlow.value = emptyList()
        }
        override suspend fun deletePagesExcept(retainedIds: List<Long>) = synchronized(pages) {
            val keep = retainedIds.toSet()
            pages.keys.retainAll(keep)
            pagesFlow.value = pages.values.sortedBy { it.position }
        }
        override suspend fun deletePageById(pageId: Long) = synchronized(pages) {
            pages.remove(pageId)
            pagesFlow.value = pages.values.sortedBy { it.position }
        }

        override fun observeWorkspaceItems(): Flow<List<WorkspaceItemEntity>> = itemsFlow
        override suspend fun getWorkspaceItems(): List<WorkspaceItemEntity> = synchronized(items) {
            items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
        }
        override suspend fun insertWorkspaceItem(item: WorkspaceItemEntity): Long = synchronized(items) {
            val id = if (item.id > 0L) item.id else idSeq.incrementAndGet()
            items[id] = item.copy(id = id)
            itemsFlow.value = items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
            id
        }
        override suspend fun updateWorkspaceItem(item: WorkspaceItemEntity) = synchronized(items) {
            items[item.id] = item
            itemsFlow.value = items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
        }
        override suspend fun deleteWorkspaceItemById(itemId: Long) = synchronized(items) {
            items.remove(itemId)
            itemsFlow.value = items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
        }
        override suspend fun deleteChildrenOfContainer(containerId: Long) = synchronized(items) {
            items.entries.removeAll { it.value.containerId == containerId && (it.value.container == "FOLDER" || it.value.container == "STACK") }
            itemsFlow.value = items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
        }
        override suspend fun deleteAllWorkspaceItems() = synchronized(items) {
            items.clear()
            itemsFlow.value = emptyList()
        }
        override suspend fun deleteWorkspaceItemsExcept(retainedIds: List<Long>) = synchronized(items) {
            val keep = retainedIds.toSet()
            items.keys.retainAll(keep)
            itemsFlow.value = items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
        }

        override fun observeWidgetInstances(): Flow<List<WidgetInstanceEntity>> = widgetsFlow
        override suspend fun getWidgetInstances(): List<WidgetInstanceEntity> = synchronized(widgets) { widgets.values.toList() }
        override suspend fun upsertWidgetInstance(entity: WidgetInstanceEntity) = synchronized(widgets) {
            widgets[entity.appWidgetId] = entity
            widgetsFlow.value = widgets.values.toList()
        }
        override suspend fun deleteAllWidgets() = synchronized(widgets) {
            widgets.clear()
            widgetsFlow.value = emptyList()
        }
        override suspend fun deleteWidgetsExcept(retainedIds: List<Int>) = synchronized(widgets) {
            val keep = retainedIds.toSet()
            widgets.keys.retainAll(keep)
            widgetsFlow.value = widgets.values.toList()
        }

        override fun observeShortcutPins(): Flow<List<ShortcutPinEntity>> = shortcutsFlow
        override suspend fun getShortcutPins(): List<ShortcutPinEntity> = synchronized(shortcuts) { shortcuts.values.toList() }
        override suspend fun upsertShortcutPin(pin: ShortcutPinEntity) = synchronized(shortcuts) {
            shortcuts[pin.itemId] = pin
            shortcutsFlow.value = shortcuts.values.toList()
        }
        override suspend fun deleteAllShortcuts() = synchronized(shortcuts) {
            shortcuts.clear()
            shortcutsFlow.value = emptyList()
        }
        override suspend fun deleteShortcutsExcept(retainedIds: List<String>) = synchronized(shortcuts) {
            val keep = retainedIds.toSet()
            shortcuts.entries.removeAll { it.value.shortcutId !in keep }
            shortcutsFlow.value = shortcuts.values.toList()
        }

        override fun observeSnapshots(): Flow<List<LayoutSnapshotEntity>> = snapshotsFlow
        override suspend fun getLatestSnapshot(): LayoutSnapshotEntity? = synchronized(snapshotsList) {
            snapshotsList.maxWithOrNull(compareBy<LayoutSnapshotEntity>({ it.createdAt }, { it.id }))
        }
        override suspend fun getSnapshotById(id: Long): LayoutSnapshotEntity? = synchronized(snapshotsList) {
            snapshotsList.firstOrNull { it.id == id }
        }
        override suspend fun insertSnapshot(snapshot: LayoutSnapshotEntity): Long = synchronized(snapshotsList) {
            val id = if (snapshot.id > 0L) snapshot.id else idSeq.incrementAndGet()
            snapshotsList.removeAll { it.id == id }
            snapshotsList.add(snapshot.copy(id = id))
            snapshotsFlow.value = snapshotsList.sortedByDescending { it.createdAt }.take(5)
            id
        }
        override suspend fun trimSnapshotsTo5() = synchronized(snapshotsList) {
            val keep = snapshotsList.sortedByDescending { it.createdAt }.take(5).map { it.id }.toSet()
            snapshotsList.retainAll { it.id in keep }
            snapshotsFlow.value = snapshotsList.sortedByDescending { it.createdAt }.take(5)
        }
        override suspend fun deleteAllSnapshots() = synchronized(snapshotsList) {
            snapshotsList.clear()
            snapshotsFlow.value = emptyList()
        }

        // Unused DAO members
        override fun observeApps(): Flow<List<AppEntryEntity>> = emptyFlow()
        override suspend fun getApps(): List<AppEntryEntity> = emptyList()
        override suspend fun upsertApps(entries: List<AppEntryEntity>) = Unit
        override suspend fun deleteAppEntry(pkg: String, cls: String, userSerial: Long) = Unit
        override suspend fun deletePrivateSpaceApps() = Unit
        override suspend fun deleteAllAppEntries() = Unit
        override suspend fun incrementLaunchCount(pkg: String, cls: String, userSerial: Long, epochMs: Long) = Unit
        override suspend fun updateAppHidden(pkg: String, cls: String, userSerial: Long, hidden: Boolean) = Unit
        override suspend fun updateAppLocked(pkg: String, cls: String, userSerial: Long, locked: Boolean) = Unit
        override suspend fun updateAppCategoryOverride(pkg: String, cls: String, userSerial: Long, overrideGroup: String?) = Unit
        override fun observeIconOverrides(): Flow<List<IconOverrideEntity>> = emptyFlow()
        override suspend fun getIconOverrides(): List<IconOverrideEntity> = emptyList()
        override suspend fun upsertIconOverride(override: IconOverrideEntity) = Unit
        override suspend fun deleteIconOverride(pkg: String, cls: String, userSerial: Long) = Unit
        override suspend fun deleteAllIconOverrides() = Unit
        override suspend fun getDailyUsage(pkg: String, epochDay: Long): AppUsageDailyEntity? = null
        override suspend fun upsertDailyUsage(entity: AppUsageDailyEntity) = Unit
        override suspend fun pruneDailyUsageBefore(cutoffEpochDay: Long) = Unit
        override suspend fun deleteAllDailyUsage() = Unit
        override fun observeUsageSlots(): Flow<List<AppUsageSlotEntity>> = emptyFlow()
        override suspend fun getUsageSlot(pkg: String, cls: String, userSerial: Long, bucket: String): AppUsageSlotEntity? = null
        override suspend fun upsertUsageSlot(entity: AppUsageSlotEntity) = Unit
        override suspend fun pruneUsageSlotsBefore(cutoffEpochMs: Long) = Unit
        override suspend fun deleteUsageSlotsForApp(pkg: String, cls: String, userSerial: Long) = Unit
        override suspend fun deleteAllUsageSlots() = Unit
        override fun observeSearchHistory(): Flow<List<SearchHistoryEntity>> = emptyFlow()
        override suspend fun deleteSearchQuery(query: String) = Unit
        override suspend fun insertSearchHistory(entry: SearchHistoryEntity) = Unit
        override suspend fun trimSearchHistoryTo50() = Unit
        override suspend fun clearSearchHistory() = Unit
    }
}
