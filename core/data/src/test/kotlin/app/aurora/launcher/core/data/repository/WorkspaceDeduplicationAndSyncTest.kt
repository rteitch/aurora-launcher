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
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.testing.FakeWorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

class WorkspaceDeduplicationAndSyncTest {

    private val spec = GridSpec(columns = 4, rows = 6, dockSlots = 4)
    private val pageOne = PageId(1L)

    @Test
    fun `addAppToHome with allowDuplicate false blocks duplicates on Desktop, Dock, and inside Desktop or Dock Folders`() = runBlocking {
        val desktopKey = ComponentKey("com.example.desktop", "Main", 0L)
        val dockKey = ComponentKey("com.example.dock", "Main", 0L)
        val desktopFolderChildKey = ComponentKey("com.example.folder.desk", "Main", 0L)
        val dockFolderChildKey = ComponentKey("com.example.folder.dock", "Main", 0L)
        val brandNewKey = ComponentKey("com.example.fresh", "Main", 0L)
        val workProfileSamePkgKey = ComponentKey("com.example.desktop", "Main", 10L)

        val desktopFolderId = ItemId(20L)
        val dockFolderId = ItemId(30L)
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = pageOne,
                    position = 0,
                    items = listOf(
                        WorkspaceItem.App(
                            id = ItemId(1L),
                            placement = LeafPlacement.Desktop(pageOne, 0, 1),
                            component = desktopKey,
                        ),
                        WorkspaceItem.Folder(
                            id = desktopFolderId,
                            placement = ContainerPlacement.Desktop(pageOne, 1, 1),
                            title = "Desk Folder",
                            children = listOf(
                                WorkspaceItem.App(
                                    id = ItemId(21L),
                                    placement = LeafPlacement.InFolder(desktopFolderId, 0),
                                    component = desktopFolderChildKey,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            dockItems = listOf(
                WorkspaceItem.App(
                    id = ItemId(2L),
                    placement = LeafPlacement.Dock(0),
                    component = dockKey,
                ),
                WorkspaceItem.Folder(
                    id = dockFolderId,
                    placement = ContainerPlacement.Dock(1),
                    title = "Dock Folder",
                    children = listOf(
                        WorkspaceItem.App(
                            id = ItemId(31L),
                            placement = LeafPlacement.InFolder(dockFolderId, 0),
                            component = dockFolderChildKey,
                        ),
                    ),
                ),
            ),
            gridSpec = spec,
        )

        val idSeq = AtomicLong(100L)
        val nextId = { ItemId(idSeq.incrementAndGet()) }

        // Production WorkspaceRepositoryImpl.computeAddAppToHome rejects all 4 existing locations
        assertNull(WorkspaceRepositoryImpl.computeAddAppToHome(snapshot, desktopKey, spec, true, false, nextId))
        assertNull(WorkspaceRepositoryImpl.computeAddAppToHome(snapshot, dockKey, spec, true, false, nextId))
        assertNull(WorkspaceRepositoryImpl.computeAddAppToHome(snapshot, desktopFolderChildKey, spec, true, false, nextId))
        assertNull(WorkspaceRepositoryImpl.computeAddAppToHome(snapshot, dockFolderChildKey, spec, true, false, nextId))

        // Distinct new app and work-profile copy with different userSerial are placed cleanly
        val withNew = WorkspaceRepositoryImpl.computeAddAppToHome(snapshot, brandNewKey, spec, true, false, nextId)
        assertNotNull(withNew)
        assertTrue(WorkspaceRepositoryImpl.containsComponent(withNew!!, brandNewKey))

        val withWork = WorkspaceRepositoryImpl.computeAddAppToHome(withNew, workProfileSamePkgKey, spec, true, false, nextId)
        assertNotNull(withWork)
        assertTrue(WorkspaceRepositoryImpl.containsComponent(withWork!!, workProfileSamePkgKey))

        // Explicit allowDuplicate = true permits adding a second copy
        val withDuplicate = WorkspaceRepositoryImpl.computeAddAppToHome(snapshot, desktopKey, spec, true, true, nextId)
        assertNotNull(withDuplicate)
        assertEquals(
            2,
            withDuplicate!!.pages[0].items.filterIsInstance<WorkspaceItem.App>().count { it.component == desktopKey },
        )

        // FakeWorkspaceRepository enforces the exact same deduplication contract
        val fakeRepo = FakeWorkspaceRepository(snapshot)
        assertFalse(fakeRepo.addAppToHome(desktopKey, spec))
        assertFalse(fakeRepo.addAppToHome(dockKey, spec))
        assertFalse(fakeRepo.addAppToHome(desktopFolderChildKey, spec))
        assertFalse(fakeRepo.addAppToHome(dockFolderChildKey, spec))
        assertTrue(fakeRepo.addAppToHome(brandNewKey, spec))
        assertFalse(fakeRepo.addAppToHome(brandNewKey, spec))
        assertTrue(fakeRepo.addAppToHome(desktopKey, spec, allowDuplicate = true))
    }

    @Test
    fun `seedInitialWorkspaceIfEmpty returns true once then false and honors preferredDockKeys and OEM fallbacks`() = runBlocking {
        val caller = AppEntry(ComponentKey("com.sh.smart.caller", "Main", 0L), "Phone", "phone")
        val messaging = AppEntry(ComponentKey("com.transsion.messaging", "Main", 0L), "Messages", "messages")
        val phoenix = AppEntry(ComponentKey("com.transsion.phoenix", "Main", 0L), "Phoenix", "phoenix")
        val camera = AppEntry(ComponentKey("com.transsion.camera", "Main", 0L), "Camera", "camera")
        val gallery = AppEntry(ComponentKey("com.gallery20", "Main", 0L), "Gallery", "gallery")
        val notes = AppEntry(ComponentKey("com.example.notes", "Main", 0L), "Notes", "notes")
        val hiddenDialer = AppEntry(
            ComponentKey("com.hidden.dialer", "Main", 0L),
            "Hidden Phone",
            "hidden phone",
            isHidden = true,
        )

        val installed = listOf(hiddenDialer, notes, gallery, camera, phoenix, messaging, caller)

        // 1. preferredDockKeys wins in exact requested order
        val preferred = listOf(caller.key, messaging.key, phoenix.key, camera.key)
        val selectedWithPreferred = WorkspaceRepositoryImpl.selectInitialDockApps(
            visibleApps = installed,
            dockSlots = 4,
            preferredDockKeys = preferred,
        )
        assertEquals(preferred, selectedWithPreferred.map { it.key })

        // 2. Empty preferredDockKeys uses expanded Tecno/OEM fallback keywords cleanly
        val selectedWithFallback = WorkspaceRepositoryImpl.selectInitialDockApps(
            visibleApps = installed,
            dockSlots = 5,
            preferredDockKeys = emptyList(),
        )
        assertEquals(
            listOf(caller.key, messaging.key, phoenix.key, camera.key, gallery.key),
            selectedWithFallback.map { it.key },
        )

        // 3. Apps without any dock keywords still fill dock slots so Dock is never empty
        val genericApps = (1..5).map { idx ->
            AppEntry(ComponentKey("org.generic.app$idx", "Main", 0L), "App $idx", "app $idx")
        }
        val genericDock = WorkspaceRepositoryImpl.selectInitialDockApps(
            visibleApps = genericApps,
            dockSlots = 4,
        )
        assertEquals(4, genericDock.size)

        // 4. FakeWorkspaceRepository returns true on first seed and false on repeat calls
        val repo = FakeWorkspaceRepository()
        val firstSeed = repo.seedInitialWorkspaceIfEmpty(
            installedApps = installed,
            gridSpec = spec,
            reservePage0TopRow = true,
            preferredDockKeys = preferred,
        )
        assertTrue(firstSeed)
        assertEquals(
            preferred,
            repo.current.value.dockItems.filterIsInstance<WorkspaceItem.App>().map { it.component },
        )

        val secondSeed = repo.seedInitialWorkspaceIfEmpty(
            installedApps = installed,
            gridSpec = spec,
            reservePage0TopRow = true,
            preferredDockKeys = listOf(notes.key),
        )
        assertFalse(secondSeed)
        assertEquals(
            preferred,
            repo.current.value.dockItems.filterIsInstance<WorkspaceItem.App>().map { it.component },
        )
    }

    @Test
    fun `pinShortcut deduplicates identical package shortcutId and userSerial while allowing distinct shortcuts`() = runBlocking {
        val emptySnapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageOne, 0, emptyList())),
            dockItems = emptyList(),
            gridSpec = spec,
        )
        val idSeq = AtomicLong(200L)
        val nextId = { ItemId(idSeq.incrementAndGet()) }

        val firstPin = WorkspaceRepositoryImpl.computePinShortcut(
            current = emptySnapshot,
            shortcutId = "chat_alice",
            packageName = "com.whatsapp",
            userSerial = 0L,
            label = "Alice",
            gridSpec = spec,
            reservePage0TopRow = true,
            nextItemId = nextId,
        )
        assertNotNull(firstPin)
        assertEquals(1, firstPin!!.pages[0].items.size)

        // Duplicate pin broadcast with identical (packageName, shortcutId, userSerial) is rejected
        val duplicatePin = WorkspaceRepositoryImpl.computePinShortcut(
            current = firstPin,
            shortcutId = "chat_alice",
            packageName = "com.whatsapp",
            userSerial = 0L,
            label = "Alice",
            gridSpec = spec,
            reservePage0TopRow = true,
            nextItemId = nextId,
        )
        assertNull(duplicatePin)

        // Different shortcutId or different userSerial is allowed
        val secondShortcut = WorkspaceRepositoryImpl.computePinShortcut(
            current = firstPin,
            shortcutId = "chat_bob",
            packageName = "com.whatsapp",
            userSerial = 0L,
            label = "Bob",
            gridSpec = spec,
            reservePage0TopRow = true,
            nextItemId = nextId,
        )
        assertNotNull(secondShortcut)
        assertEquals(2, secondShortcut!!.pages[0].items.size)

        val workProfileSameShortcut = WorkspaceRepositoryImpl.computePinShortcut(
            current = secondShortcut,
            shortcutId = "chat_alice",
            packageName = "com.whatsapp",
            userSerial = 10L,
            label = "Alice (Work)",
            gridSpec = spec,
            reservePage0TopRow = true,
            nextItemId = nextId,
        )
        assertNotNull(workProfileSameShortcut)
        assertEquals(3, workProfileSameShortcut!!.pages[0].items.size)

        // FakeWorkspaceRepository matches production pinShortcut deduplication
        val fakeRepo = FakeWorkspaceRepository(emptySnapshot)
        assertTrue(fakeRepo.pinShortcut("chat_alice", "com.whatsapp", 0L, "Alice", spec, true))
        assertFalse(fakeRepo.pinShortcut("chat_alice", "com.whatsapp", 0L, "Alice", spec, true))
        assertTrue(fakeRepo.pinShortcut("chat_bob", "com.whatsapp", 0L, "Bob", spec, true))
    }

    @Test
    fun `AppCatalogRepositoryImpl syncInstalledApps serializes concurrent syncs so newlyAdded is emitted once`() = runBlocking {
        val dao = InMemorySlowCatalogDao(upsertDelayMs = 30L)
        val dispatchers = AuroraDispatchers(
            io = Dispatchers.Default,
            default = Dispatchers.Default,
            main = Dispatchers.Default,
        )
        val repo = AppCatalogRepositoryImpl(
            dao = dao,
            dispatchers = dispatchers,
            transactionExecutor = { block -> block() },
        )

        val existing = AppEntry(ComponentKey("com.example.existing", "Main", 0L), "Existing", "existing")
        val newlyInstalled = AppEntry(ComponentKey("com.example.playstore.new", "Main", 0L), "New App", "new app")

        // Initial cold seed populates Room with 1 app
        val coldDelta = repo.syncInstalledApps(listOf(existing))
        assertTrue(coldDelta.isEmpty())

        // Fire 3 overlapping sync calls with the newly installed app before the first upsert commits
        val results = listOf(
            async(Dispatchers.Default) { repo.syncInstalledApps(listOf(existing, newlyInstalled)) },
            async(Dispatchers.Default) { repo.syncInstalledApps(listOf(existing, newlyInstalled)) },
            async(Dispatchers.Default) { repo.syncInstalledApps(listOf(existing, newlyInstalled)) },
        ).awaitAll()

        val allReportedNewKeys = results.flatten()
        assertEquals(listOf(newlyInstalled.key), allReportedNewKeys)
        assertEquals(1, results.count { it == listOf(newlyInstalled.key) })
        assertEquals(2, results.count { it.isEmpty() })
    }

    private class InMemorySlowCatalogDao(
        private val upsertDelayMs: Long,
    ) : AuroraDao {
        private val apps = LinkedHashMap<ComponentKey, AppEntryEntity>()
        private val appsFlow = MutableStateFlow<List<AppEntryEntity>>(emptyList())

        override fun observeApps(): Flow<List<AppEntryEntity>> = appsFlow
        override suspend fun getApps(): List<AppEntryEntity> = synchronized(apps) { apps.values.toList() }
        override suspend fun upsertApps(entries: List<AppEntryEntity>) {
            delay(upsertDelayMs)
            synchronized(apps) {
                for (entry in entries) {
                    val key = ComponentKey(entry.packageName, entry.activityClass, entry.userSerial)
                    apps[key] = entry
                }
                appsFlow.value = apps.values.toList()
            }
        }
        override suspend fun deleteAppEntry(pkg: String, cls: String, userSerial: Long) {
            synchronized(apps) {
                apps.remove(ComponentKey(pkg, cls, userSerial))
                appsFlow.value = apps.values.toList()
            }
        }
        override suspend fun deletePrivateSpaceApps() {
            synchronized(apps) {
                apps.entries.removeAll { it.value.profileBadge == "PRIVATE" }
                appsFlow.value = apps.values.toList()
            }
        }
        override suspend fun deleteAllAppEntries() {
            synchronized(apps) {
                apps.clear()
                appsFlow.value = emptyList()
            }
        }

        // Unused DAO members for AppCatalogRepositoryImpl sync test
        override fun observePages(): Flow<List<WorkspacePageEntity>> = emptyFlow()
        override suspend fun getPages(): List<WorkspacePageEntity> = emptyList()
        override suspend fun insertPage(page: WorkspacePageEntity): Long = 0L
        override suspend fun deleteAllPages() = Unit
        override suspend fun deletePagesExcept(retainedIds: List<Long>) = Unit
        override suspend fun deletePageById(pageId: Long) = Unit
        override fun observeWorkspaceItems(): Flow<List<WorkspaceItemEntity>> = emptyFlow()
        override suspend fun getWorkspaceItems(): List<WorkspaceItemEntity> = emptyList()
        override suspend fun insertWorkspaceItem(item: WorkspaceItemEntity): Long = 0L
        override suspend fun updateWorkspaceItem(item: WorkspaceItemEntity) = Unit
        override suspend fun deleteWorkspaceItemById(itemId: Long) = Unit
        override suspend fun deleteChildrenOfContainer(containerId: Long) = Unit
        override suspend fun deleteAllWorkspaceItems() = Unit
        override suspend fun deleteWorkspaceItemsExcept(retainedIds: List<Long>) = Unit
        override suspend fun incrementLaunchCount(pkg: String, cls: String, userSerial: Long, epochMs: Long) = Unit
        override suspend fun updateAppHidden(pkg: String, cls: String, userSerial: Long, hidden: Boolean) = Unit
        override suspend fun updateAppLocked(pkg: String, cls: String, userSerial: Long, locked: Boolean) = Unit
        override suspend fun updateAppCategoryOverride(pkg: String, cls: String, userSerial: Long, overrideGroup: String?) = Unit
        override fun observeWidgetInstances(): Flow<List<WidgetInstanceEntity>> = emptyFlow()
        override suspend fun getWidgetInstances(): List<WidgetInstanceEntity> = emptyList()
        override suspend fun upsertWidgetInstance(entity: WidgetInstanceEntity) = Unit
        override suspend fun deleteAllWidgets() = Unit
        override suspend fun deleteWidgetsExcept(retainedIds: List<Int>) = Unit
        override fun observeShortcutPins(): Flow<List<ShortcutPinEntity>> = emptyFlow()
        override suspend fun getShortcutPins(): List<ShortcutPinEntity> = emptyList()
        override suspend fun upsertShortcutPin(pin: ShortcutPinEntity) = Unit
        override suspend fun deleteAllShortcuts() = Unit
        override suspend fun deleteShortcutsExcept(retainedIds: List<String>) = Unit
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
        override fun observeSnapshots(): Flow<List<LayoutSnapshotEntity>> = emptyFlow()
        override suspend fun getLatestSnapshot(): LayoutSnapshotEntity? = null
        override suspend fun getSnapshotById(id: Long): LayoutSnapshotEntity? = null
        override suspend fun insertSnapshot(snapshot: LayoutSnapshotEntity): Long = 0L
        override suspend fun trimSnapshotsTo5() = Unit
        override suspend fun deleteAllSnapshots() = Unit
    }
}
