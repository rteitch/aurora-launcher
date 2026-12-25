package app.aurora.launcher.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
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
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.DropResolution
import app.aurora.launcher.core.model.DropTarget
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.PhotoWidgetConfig
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.testing.FakeSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext

class CoreDataWave1ARemediationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private fun testDispatchers(): AuroraDispatchers = AuroraDispatchers(
        io = Dispatchers.Default,
        default = Dispatchers.Default,
        main = Dispatchers.Default,
    )

    @Test
    fun `WorkspaceRepositoryImpl sortPage with explicit 5x6 gridSpec sorts 28 items with zero uq_item_cell collision`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_sort_5x6_").toFile()
        val dao = InMemoryFullAuroraDao(enforceDesktopCellUniqueIndex = true)
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block -> block() },
        )
        try {
            val spec5x6 = GridSpec(columns = 5, rows = 6, dockSlots = 5)
            val page0 = PageId(1L)
            // 28 items exceeds default 4x6 (24 cells); without explicit gridSpec this would collide!
            val items = (0 until 28).map { idx ->
                WorkspaceItem.App(
                    id = ItemId(100L + idx),
                    placement = LeafPlacement.Desktop(page0, idx % 5, idx / 5),
                    component = ComponentKey("pkg.app_${28 - idx}", "Main", 0L),
                )
            }
            val labels = items.associate { it.id to "App_${(200 - it.id.value).toString().padStart(3, '0')}" }
            repo.persistSnapshotInternal(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(page0, 0, items)),
                    dockItems = emptyList(),
                    gridSpec = spec5x6,
                ),
            )

            val changed = repo.sortPage(
                pageId = page0,
                order = PageSortOrder.NAME_ASC,
                labelByItemId = labels,
                reservePage0TopRow = false,
                gridSpec = spec5x6,
            )
            assertTrue(changed)

            val persisted = repo.loadCurrentSnapshot(spec5x6)
            assertEquals(28, persisted.pages.single().items.size)
            val coords = persisted.pages.single().items.map {
                val b = GridOccupancyEngine.itemDesktopBounds(it)!!
                b.first to b.second
            }
            assertEquals(28, coords.toSet().size)
        } finally {
            repo.clearCloudLayoutMirror()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `WorkspaceRepositoryImpl applyDrop handles SwapDesktopAndDock atomically`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_swap_dock_").toFile()
        val dao = InMemoryFullAuroraDao(enforceDesktopCellUniqueIndex = true)
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block -> block() },
        )
        try {
            val spec = GridSpec(4, 6, 4)
            val page0 = PageId(1L)
            val deskApp = WorkspaceItem.App(
                id = ItemId(10L),
                placement = LeafPlacement.Desktop(page0, 2, 3),
                component = ComponentKey("pkg.desk", "Main", 0L),
            )
            val dockApps = (0 until 4).map { rank ->
                WorkspaceItem.App(
                    id = ItemId(100L + rank),
                    placement = LeafPlacement.Dock(rank),
                    component = ComponentKey("pkg.dock$rank", "Main", 0L),
                )
            }
            val initial = WorkspaceSnapshot(
                pages = listOf(WorkspacePage(page0, 0, listOf(deskApp))),
                dockItems = dockApps,
                gridSpec = spec,
            )
            repo.persistSnapshotInternal(initial)

            val resolution = GridOccupancyEngine.resolveDrop(
                snapshot = initial,
                draggedItemId = deskApp.id,
                target = DropTarget.DockSlot(rank = 1),
            )
            assertTrue(resolution is DropResolution.SwapDesktopAndDock)

            repo.applyDrop(initial, resolution)

            val after = repo.loadCurrentSnapshot(spec)
            assertEquals(4, after.dockItems.size)
            assertEquals(
                listOf("pkg.dock0", "pkg.desk", "pkg.dock2", "pkg.dock3"),
                after.dockItems.filterIsInstance<WorkspaceItem.App>().map { it.component.packageName },
            )
            val displacedDesktop = after.pages.single().items.single() as WorkspaceItem.App
            assertEquals("pkg.dock1", displacedDesktop.component.packageName)
            assertEquals(LeafPlacement.Desktop(page0, 2, 3), displacedDesktop.placement)
        } finally {
            repo.clearCloudLayoutMirror()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `WorkspaceRepositoryImpl clearPage0TopRowForSmartHeader targets explicit smartHeaderPageId`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_smart_header_page_").toFile()
        val dao = InMemoryFullAuroraDao(enforceDesktopCellUniqueIndex = true)
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block -> block() },
        )
        try {
            val spec = GridSpec(4, 6, 4)
            val page0 = PageId(1L)
            val page1 = PageId(2L)
            val p0App = WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(page0, 0, 0), ComponentKey("pkg.p0", "Main", 0L))
            val p1App = WorkspaceItem.App(ItemId(2L), LeafPlacement.Desktop(page1, 1, 0), ComponentKey("pkg.p1", "Main", 0L))
            repo.persistSnapshotInternal(
                WorkspaceSnapshot(
                    pages = listOf(
                        WorkspacePage(page0, 0, listOf(p0App)),
                        WorkspacePage(page1, 1, listOf(p1App)),
                    ),
                    dockItems = emptyList(),
                    gridSpec = spec,
                ),
            )

            repo.clearPage0TopRowForSmartHeader(gridSpec = spec, smartHeaderPageId = page1)

            val after = repo.loadCurrentSnapshot(spec)
            val afterP0 = after.pages[0].items.single() as WorkspaceItem.App
            val afterP1 = after.pages[1].items.single() as WorkspaceItem.App
            assertEquals(LeafPlacement.Desktop(page0, 0, 0), afterP0.placement)
            assertTrue((afterP1.placement as LeafPlacement.Desktop).cellY >= 1)
        } finally {
            repo.clearCloudLayoutMirror()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `computeReconciliation preserves Personal Profile items on Work Profile uninstall and keeps PROVIDER_MISSING widgets missing on reinstall`() {
        val spec = GridSpec(4, 6, 4)
        val page0 = PageId(1L)
        val personalKey = ComponentKey("com.slack", "Main", 0L)
        val workKey = ComponentKey("com.slack", "Main", 10L)

        val personalApp = WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(page0, 0, 1), personalKey)
        val workApp = WorkspaceItem.App(ItemId(2L), LeafPlacement.Desktop(page0, 1, 1), workKey)
        val personalShortcut = WorkspaceItem.PinnedShortcut(ItemId(3L), LeafPlacement.Desktop(page0, 2, 1), "s1", "com.slack", 0L, "Personal")
        val workShortcut = WorkspaceItem.PinnedShortcut(ItemId(4L), LeafPlacement.Desktop(page0, 3, 1), "s2", "com.slack", 10L, "Work")
        val personalWidget = WorkspaceItem.Widget(
            id = ItemId(5L),
            pageId = page0,
            cellX = 0,
            cellY = 2,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(501),
            provider = ComponentKey("com.slack", "SlackWidget", 0L),
            status = WidgetStatus.ACTIVE,
        )
        val workWidget = WorkspaceItem.Widget(
            id = ItemId(6L),
            pageId = page0,
            cellX = 2,
            cellY = 2,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(502),
            provider = ComponentKey("com.slack", "SlackWidget", 10L),
            status = WidgetStatus.ACTIVE,
        )
        val previouslyDeletedWidget = WorkspaceItem.Widget(
            id = ItemId(7L),
            pageId = page0,
            cellX = 0,
            cellY = 4,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(503),
            provider = ComponentKey("com.reinstalled.app", "OldWidget", 0L),
            status = WidgetStatus.PROVIDER_MISSING,
        )

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    page0,
                    0,
                    listOf(personalApp, workApp, personalShortcut, workShortcut, personalWidget, workWidget, previouslyDeletedWidget),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = spec,
        )

        // Uninstall Work Profile copy (userSerial = 10L) while Personal Profile copy (0L) & reinstalled app remain present
        val (reconciled, orphanedWidgetIds) = WorkspaceRepositoryImpl.computeReconciliation(
            current = snapshot,
            presentKeys = setOf(
                personalKey,
                ComponentKey("com.reinstalled.app", "Main", 0L),
            ),
            uninstalledPackages = emptySet(),
            nowEpochMs = 1_800_000_000_000L,
            removedPackages = setOf(RemovedPackage("com.slack", 10L)),
        )

        val remainingItems = reconciled.pages.single().items
        // Personal app, shortcut, and active widget survive intact
        assertTrue(remainingItems.any { it.id == personalApp.id })
        assertTrue(remainingItems.any { it.id == personalShortcut.id })
        val keptPersonalWidget = remainingItems.first { it.id == personalWidget.id } as WorkspaceItem.Widget
        assertEquals(WidgetStatus.ACTIVE, keptPersonalWidget.status)

        // Work app and shortcut are removed; Work widget becomes PROVIDER_MISSING and only its ID is orphaned
        assertFalse(remainingItems.any { it.id == workApp.id })
        assertFalse(remainingItems.any { it.id == workShortcut.id })
        val markedWorkWidget = remainingItems.first { it.id == workWidget.id } as WorkspaceItem.Widget
        assertEquals(WidgetStatus.PROVIDER_MISSING, markedWorkWidget.status)
        assertEquals(listOf(AppWidgetId(502)), orphanedWidgetIds)

        // Previously deleted PROVIDER_MISSING widget stays PROVIDER_MISSING even though its package is reinstalled
        val stillMissing = remainingItems.first { it.id == previouslyDeletedWidget.id } as WorkspaceItem.Widget
        assertEquals(WidgetStatus.PROVIDER_MISSING, stillMissing.status)
    }

    @Test
    fun `seedInitialWorkspaceIfEmpty excludes PRIVATE apps, deduplicates dock packages, skips provider when seeded, and preserves intentionally empty Home`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_seed_privacy_").toFile()
        val dao = InMemoryFullAuroraDao()
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block -> block() },
        )
        try {
            val spec = GridSpec(4, 6, 4)
            val personalPhone = AppEntry(ComponentKey("com.android.dialer", "Main", 0L), "Phone", "phone")
            val workPhone = AppEntry(ComponentKey("com.android.dialer", "Main", 10L), "Phone Work", "phone work", profileBadge = ProfileBadge.WORK)
            val privateVault = AppEntry(ComponentKey("com.secret.vault", "Main", 15L), "Vault", "vault", profileBadge = ProfileBadge.PRIVATE)
            val browser = AppEntry(ComponentKey("com.android.chrome", "Main", 0L), "Chrome", "chrome")
            val camera = AppEntry(ComponentKey("com.android.camera", "Main", 0L), "Camera", "camera")
            val notes = AppEntry(ComponentKey("com.example.notes", "Main", 0L), "Notes", "notes")

            val providerCalls = AtomicInteger(0)
            val firstSeed = repo.seedInitialWorkspaceIfEmpty(
                installedApps = listOf(privateVault, personalPhone, workPhone, browser, camera, notes),
                gridSpec = spec,
                reservePage0TopRow = true,
                preferredDockKeysProvider = {
                    providerCalls.incrementAndGet()
                    listOf(personalPhone.key, browser.key)
                },
            )
            assertTrue(firstSeed)
            assertEquals(1, providerCalls.get())

            val seeded = repo.loadCurrentSnapshot(spec)
            val allKeys = (seeded.pages.flatMap { it.items } + seeded.dockItems)
                .filterIsInstance<WorkspaceItem.App>()
                .map { it.component }
            assertFalse("Private Space app must never be seeded onto Home", privateVault.key in allKeys)

            val dockPackages = seeded.dockItems.filterIsInstance<WorkspaceItem.App>().map { it.component.packageName }
            assertEquals("Dock must deduplicate fallback candidates by packageName", dockPackages.size, dockPackages.toSet().size)

            // addAppToHome rejects Private Space apps explicitly and via DB profileBadge guard
            assertFalse(repo.addAppToHome(privateVault.key, spec, isPrivateSpace = true))
            dao.upsertApps(
                listOf(
                    AppEntryEntity(
                        packageName = privateVault.key.packageName,
                        activityClass = privateVault.key.activityClass,
                        userSerial = privateVault.key.userSerial,
                        label = privateVault.label,
                        labelSortKey = privateVault.sortKey,
                        libraryGroup = privateVault.libraryGroup.name,
                        profileBadge = ProfileBadge.PRIVATE.name,
                    ),
                ),
            )
            assertFalse(repo.addAppToHome(privateVault.key, spec, isPrivateSpace = false))

            // Intentionally remove all items from Home (leaving an empty page 0)
            for (item in seeded.pages.flatMap { it.items } + seeded.dockItems) {
                repo.removeItemFromHome(item.id, gridSpec = spec)
            }
            val emptied = repo.loadCurrentSnapshot(spec)
            assertTrue(emptied.pages.all { it.items.isEmpty() } && emptied.dockItems.isEmpty())
            assertTrue(dao.getPages().isNotEmpty())

            // Re-calling seedInitialWorkspaceIfEmpty on next cold start MUST NOT re-seed or invoke preferredDockKeysProvider!
            val secondSeed = repo.seedInitialWorkspaceIfEmpty(
                installedApps = listOf(personalPhone, browser, camera, notes),
                gridSpec = spec,
                reservePage0TopRow = true,
                preferredDockKeysProvider = {
                    providerCalls.incrementAndGet()
                    listOf(personalPhone.key)
                },
            )
            assertFalse(secondSeed)
            assertEquals(1, providerCalls.get())
            val afterRestart = repo.loadCurrentSnapshot(spec)
            assertTrue(afterRestart.pages.all { it.items.isEmpty() } && afterRestart.dockItems.isEmpty())
        } finally {
            repo.clearCloudLayoutMirror()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `acquireDragLease is synchronous on close, forwards deferred orphaned widget IDs, and dispatches removal callback on Main`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_drag_lease_").toFile()
        val dao = InMemoryFullAuroraDao()
        val mainExecutor = Executors.newSingleThreadExecutor { Thread(it, "aurora-main-test-thread") }
        val mainDispatcher = mainExecutor.asCoroutineDispatcher()
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = AuroraDispatchers(
                io = Dispatchers.Default,
                default = Dispatchers.Default,
                main = mainDispatcher,
            ),
            transactionExecutor = { block -> block() },
        )
        try {
            val spec = GridSpec(4, 6, 4)
            val page0 = PageId(1L)
            val draggedKey = ComponentKey("com.dragged.app", "Main", 0L)
            val otherWidget = WorkspaceItem.Widget(
                id = ItemId(50L),
                pageId = page0,
                cellX = 0,
                cellY = 1,
                spanX = 2,
                spanY = 2,
                appWidgetId = AppWidgetId(777),
                provider = ComponentKey("com.other.widget", "Provider", 0L),
            )
            val draggedApp = WorkspaceItem.App(ItemId(51L), LeafPlacement.Desktop(page0, 2, 1), draggedKey)
            repo.persistSnapshotInternal(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(page0, 0, listOf(otherWidget, draggedApp))),
                    dockItems = emptyList(),
                    gridSpec = spec,
                ),
            )

            // 1. Immediate close right after acquire must never leak the lease
            val immediateLease = repo.acquireDragLease(draggedKey, onDraggedSourceRemoved = {})
            immediateLease.close()

            // 2. Active drag defers unrelated package uninstall and forwards orphaned widget IDs upon close
            val orphanedLatch = CountDownLatch(1)
            val deliveredOrphaned = AtomicReference<List<AppWidgetId>>(emptyList())
            val activeLease = repo.acquireDragLease(
                draggedKey = draggedKey,
                onDraggedSourceRemoved = {},
                onDeferredOrphanedWidgetIds = { ids ->
                    deliveredOrphaned.set(ids)
                    orphanedLatch.countDown()
                },
            )
            val immediateOrphaned = repo.reconcileInstalledPackages(
                presentKeys = setOf(draggedKey),
                removedPackages = setOf(RemovedPackage("com.other.widget", 0L)),
                gridSpec = spec,
            )
            assertTrue("Should defer while drag lease active", immediateOrphaned.isEmpty())

            activeLease.close()
            assertTrue(orphanedLatch.await(3, TimeUnit.SECONDS))
            assertEquals(listOf(AppWidgetId(777)), deliveredOrphaned.get())

            // 3. Uninstalling the dragged app itself invokes onDraggedSourceRemoved on Main dispatcher
            val callbackThread = AtomicReference<String?>(null)
            val cancelCalled = AtomicBoolean(false)
            val lease2 = repo.acquireDragLease(
                draggedKey = draggedKey,
                onDraggedSourceRemoved = {
                    callbackThread.set(Thread.currentThread().name)
                    cancelCalled.set(true)
                },
            )
            repo.reconcileInstalledPackages(
                presentKeys = emptySet(),
                removedPackages = setOf(RemovedPackage(draggedKey.packageName, 0L)),
                gridSpec = spec,
            )
            lease2.close()
            assertTrue(cancelCalled.get())
            assertTrue(
                "Expected callback on main test thread, was: ${callbackThread.get()}",
                callbackThread.get()?.startsWith("aurora-main-test-thread") == true,
            )
        } finally {
            repo.clearCloudLayoutMirror()
            mainExecutor.shutdownNow()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `resizeWidget intersects WidgetStack bounds and sortFolderAlphabetically honors customAppLabels with snapshot`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_stack_folder_").toFile()
        val dao = InMemoryFullAuroraDao()
        val repo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block -> block() },
        )
        try {
            val spec = GridSpec(4, 6, 4)
            val page0 = PageId(1L)
            val clock = WorkspaceItem.Widget(
                id = ItemId(11L),
                pageId = page0,
                cellX = 0,
                cellY = 1,
                spanX = 2,
                spanY = 2,
                appWidgetId = AppWidgetId(-1000),
                provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_CLOCK),
                minSpanX = 2,
                minSpanY = 2,
                maxSpanX = 4,
                maxSpanY = 2,
            )
            val calendar = WorkspaceItem.Widget(
                id = ItemId(12L),
                pageId = page0,
                cellX = 0,
                cellY = 1,
                spanX = 2,
                spanY = 2,
                appWidgetId = AppWidgetId(-1001),
                provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_CALENDAR),
                minSpanX = 2,
                minSpanY = 2,
                maxSpanX = 4,
                maxSpanY = 4,
            )
            val stack = WorkspaceItem.WidgetStack(
                id = ItemId(10L),
                pageId = page0,
                cellX = 0,
                cellY = 1,
                spanX = 2,
                spanY = 2,
                activeIndex = 0,
                widgets = listOf(clock, calendar),
            )
            val keyZ = ComponentKey("pkg.z", "Main", 0L)
            val keyA = ComponentKey("pkg.a", "Main", 0L)
            val folder = WorkspaceItem.Folder(
                id = ItemId(20L),
                placement = ContainerPlacement.Desktop(page0, 0, 4),
                title = "Apps",
                children = listOf(
                    WorkspaceItem.App(ItemId(21L), LeafPlacement.InFolder(ItemId(20L), 0), keyA),
                    WorkspaceItem.App(ItemId(22L), LeafPlacement.InFolder(ItemId(20L), 1), keyZ),
                ),
            )
            dao.upsertApps(
                listOf(
                    AppEntryEntity("pkg.a", "Main", 0L, "Alpha", "alpha", null, "OTHER"),
                    AppEntryEntity("pkg.z", "Main", 0L, "Zebra", "zebra", null, "OTHER"),
                ),
            )
            repo.persistSnapshotInternal(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(page0, 0, listOf(stack, folder))),
                    dockItems = emptyList(),
                    gridSpec = spec,
                ),
            )

            // Request 4x4 resize on stack; clock's maxSpanY = 2 clamps result cleanly to 4x2!
            assertTrue(repo.resizeWidget(stack.id, newSpanX = 4, newSpanY = 4, gridSpec = spec))
            val resizedStack = repo.loadCurrentSnapshot(spec).pages.single().items
                .filterIsInstance<WorkspaceItem.WidgetStack>().single()
            assertEquals(4, resizedStack.spanX)
            assertEquals(2, resizedStack.spanY)
            assertTrue(resizedStack.widgets.all { it.spanX == 4 && it.spanY == 2 })

            // Rename pkg.z to "✨ Aardvark" -> must sort BEFORE "Alpha" and record a snapshot
            val snapshotsBefore = dao.snapshotCount()
            repo.sortFolderAlphabetically(
                folderId = folder.id,
                customAppLabels = mapOf(keyZ.asCompactKey() to "✨ Aardvark"),
                gridSpec = spec,
            )
            val sortedFolder = repo.loadCurrentSnapshot(spec).pages.single().items
                .filterIsInstance<WorkspaceItem.Folder>().single()
            assertEquals(listOf(keyZ, keyA), sortedFolder.children.map { it.component })
            assertEquals(snapshotsBefore + 1, dao.snapshotCount())
            assertEquals("Before folder sort", dao.getLatestSnapshot()?.reason)

            // packWorkspace returns true when compacting gaps and false on idempotent repeat
            assertTrue(repo.packWorkspace(spec, reservePage0TopRow = true))
            val snapshotsAfterPack = dao.snapshotCount()
            assertFalse(repo.packWorkspace(spec, reservePage0TopRow = true))
            assertEquals(snapshotsAfterPack, dao.snapshotCount())
        } finally {
            repo.clearCloudLayoutMirror()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LauncherSettingsRepositoryImpl isolates photoWidget imagePath into local-only DataStore and prevents torn dual-store emissions`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_photo_local_").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val cloudStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "aurora_launcher_settings.preferences_pb") },
            )
            val localStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "aurora_local_only.preferences_pb") },
            )

            // Seed legacy v2.10.0 state: base LOCAL_MIGRATED_KEY = true, but photoWidget.imagePath still in cloud
            localStore.edit { prefs ->
                prefs[LauncherSettingsRepositoryImpl.LOCAL_MIGRATED_KEY] = true
            }
            cloudStore.edit { prefs ->
                prefs[LauncherSettingsRepositoryImpl.SETTINGS_JSON_KEY] = json.encodeToString(
                    LauncherSettings(
                        photoWidget = PhotoWidgetConfig(
                            imagePath = "/files/widget_photos/legacy.jpg",
                            caption = "Legacy",
                            updatedAtEpochMs = 1234L,
                        ),
                    ),
                )
            }

            val repo = LauncherSettingsRepositoryImpl(cloudStore, localStore)
            val observed = CopyOnWriteArrayList<LauncherSettings>()
            val collectorJob = launch {
                repo.settings.collect { observed.add(it) }
            }

            val migrated = repo.settings.first()
            assertEquals("/files/widget_photos/legacy.jpg", migrated.photoWidget.imagePath)
            assertEquals("Legacy", migrated.photoWidget.caption)
            assertEquals(1234L, migrated.photoWidget.updatedAtEpochMs)

            // Cloud JSON must be scrubbed of photoWidget.imagePath & updatedAtEpochMs while keeping caption
            val scrubbedCloud = json.decodeFromString<LauncherSettings>(
                cloudStore.data.first()[LauncherSettingsRepositoryImpl.SETTINGS_JSON_KEY]!!,
            )
            assertNull(scrubbedCloud.photoWidget.imagePath)
            assertEquals(0L, scrubbedCloud.photoWidget.updatedAtEpochMs)
            assertEquals("Legacy", scrubbedCloud.photoWidget.caption)

            // Update BOTH cloud wallpaperStyle=CUSTOM_IMAGE + local customWallpaperPath + photoWidget together
            repeat(5) { idx ->
                repo.updateSettings {
                    it.copy(
                        wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                        customWallpaperPath = "/files/wallpaper_custom_$idx.jpg",
                        customWallpaperIsLight = idx % 2 == 0,
                        photoWidget = PhotoWidgetConfig(
                            imagePath = "/files/widget_photos/photo_$idx.jpg",
                            caption = "Cap $idx",
                            updatedAtEpochMs = 5000L + idx,
                        ),
                    )
                }
            }
            delay(50L)
            collectorJob.cancel()

            // No emitted state may ever have CUSTOM_IMAGE with a null customWallpaperPath (zero torn reads!)
            assertTrue(
                "Detected torn dual-DataStore emission: $observed",
                observed.none { it.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && it.customWallpaperPath == null },
            )
            val latest = repo.settings.first()
            assertEquals("/files/widget_photos/photo_4.jpg", latest.photoWidget.imagePath)
            assertEquals(5004L, latest.photoWidget.updatedAtEpochMs)
            assertEquals(
                "/files/widget_photos/photo_4.jpg",
                localStore.data.first()[LauncherSettingsRepositoryImpl.LOCAL_PHOTO_WIDGET_PATH_KEY],
            )
            assertEquals(
                5004L,
                localStore.data.first()[LauncherSettingsRepositoryImpl.LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY],
            )
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `BackupRepositoryImpl executes PBKDF2 off caller thread, saves Before-backup-import using currentGridSpec, strips photoWidget path, and wipes widget_photos`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_backup_p0_").toFile()
        val dao = InMemoryFullAuroraDao()
        val defaultExecutor = Executors.newSingleThreadExecutor { Thread(it, "aurora-default-pbkf2-worker") }
        val ioExecutor = Executors.newSingleThreadExecutor { Thread(it, "aurora-io-worker") }
        val defaultDispatchCount = AtomicInteger(0)
        val ioDispatchCount = AtomicInteger(0)

        val countingDefault = object : CoroutineDispatcher() {
            private val delegate = defaultExecutor.asCoroutineDispatcher()
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                defaultDispatchCount.incrementAndGet()
                delegate.dispatch(context, block)
            }
        }
        val countingIo = object : CoroutineDispatcher() {
            private val delegate = ioExecutor.asCoroutineDispatcher()
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                ioDispatchCount.incrementAndGet()
                delegate.dispatch(context, block)
            }
        }
        val dispatchers = AuroraDispatchers(
            io = countingIo,
            default = countingDefault,
            main = Dispatchers.Default,
        )
        val workspaceRepo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = dispatchers,
            transactionExecutor = { block -> block() },
        )
        val localPhotoFile = File(tempDir, "widget_photos/local_photo.jpg").apply {
            parentFile?.mkdirs()
            writeText("jpg-bytes")
        }
        val settingsRepo = FakeSettingsRepository(
            LauncherSettings(
                gridPreset = GridPreset.GRID_5X5,
                dockSlots = 5,
                photoWidget = PhotoWidgetConfig(
                    imagePath = localPhotoFile.absolutePath,
                    caption = "Home Photo",
                    updatedAtEpochMs = 999L,
                ),
            ),
        )
        val backupRepo = BackupRepositoryImpl(
            filesDirProvider = { tempDir },
            dao = dao,
            workspaceRepository = workspaceRepo,
            settingsRepository = settingsRepo,
            dispatchers = dispatchers,
            transactionExecutor = { block -> block() },
        )

        try {
            // Current workspace is 5x5
            workspaceRepo.persistSnapshotInternal(
                WorkspaceSnapshot(
                    pages = listOf(WorkspacePage(PageId(1L), 0, emptyList())),
                    dockItems = emptyList(),
                    gridSpec = GridSpec(5, 5, 5),
                ),
            )

            // Export encrypted backup on 4x6 settings -> must dispatch to default + strip photoWidget.imagePath
            val exportedSettings = LauncherSettings(
                gridPreset = GridPreset.GRID_4X6,
                dockSlots = 4,
                photoWidget = PhotoWidgetConfig(
                    imagePath = "/secret/device/path/photo.jpg",
                    caption = "Shared Caption",
                    updatedAtEpochMs = 42L,
                ),
            )
            val encrypted = backupRepo.exportBackupJson(exportedSettings, passphrase = "strong-test-passphrase")
            assertTrue(BackupCryptoEngine.isEncrypted(encrypted))
            assertTrue("exportBackupJson must dispatch onto dispatchers.default", defaultDispatchCount.get() >= 1)
            assertTrue("exportBackupJson must dispatch DB read onto dispatchers.io", ioDispatchCount.get() >= 1)

            // Decrypt and confirm photoWidget.imagePath was stripped while caption was preserved
            val decrypted = BackupCryptoEngine.decrypt(encrypted, "strong-test-passphrase".toCharArray())
            assertTrue(decrypted is SystemResult.Success)
            val decodedPayload = BackupPayloadCodec.decodeAndValidate((decrypted as SystemResult.Success).data)
            assertTrue(decodedPayload is SystemResult.Success)
            val exportedPhoto = (decodedPayload as SystemResult.Success).data.settings!!.photoWidget
            assertNull(exportedPhoto.imagePath)
            assertEquals(0L, exportedPhoto.updatedAtEpochMs)
            assertEquals("Shared Caption", exportedPhoto.caption)

            // Import 4x6 encrypted backup while current settings are 5x5
            val defaultBeforeImport = defaultDispatchCount.get()
            val importRes = backupRepo.importBackupJson(encrypted, passphrase = "strong-test-passphrase")
            assertTrue(importRes is SystemResult.Success)
            assertTrue("importBackupJson must dispatch PBKDF2 onto dispatchers.default", defaultDispatchCount.get() > defaultBeforeImport)

            // "Before backup import" snapshot must have captured currentGridSpec (5x5), NOT imported targetSpec (4x6)!
            val preImportSnapshot = dao.getLatestSnapshot()
            assertNotNull(preImportSnapshot)
            assertEquals("Before backup import", preImportSnapshot!!.reason)
            val parsedPreImport = BackupPayloadCodec.decodeAndValidate(preImportSnapshot.jsonBlob).getOrNull()!!
            assertEquals(5, parsedPreImport.gridColumns)
            assertEquals(5, parsedPreImport.gridRows)
            assertEquals(5, parsedPreImport.dockSlots)

            // Local existing valid photoWidget.imagePath is preserved on import while caption updates
            assertEquals(localPhotoFile.canonicalPath, settingsRepo.currentSettings.photoWidget.imagePath?.let { File(it).canonicalPath })
            assertEquals(999L, settingsRepo.currentSettings.photoWidget.updatedAtEpochMs)
            assertEquals("Shared Caption", settingsRepo.currentSettings.photoWidget.caption)

            // wipeAllLocalData deletes widget_photos/ directory
            assertTrue(localPhotoFile.exists())
            backupRepo.wipeAllLocalData()
            assertFalse(File(tempDir, "widget_photos").exists())
        } finally {
            workspaceRepo.clearCloudLayoutMirror()
            defaultExecutor.shutdownNow()
            ioExecutor.shutdownNow()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `AppCatalogRepositoryImpl cleans usage slots on app removal and skips DB write when no private apps exist`() = runBlocking {
        val dao = InMemoryFullAuroraDao()
        val txCount = AtomicInteger(0)
        val repo = AppCatalogRepositoryImpl(
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block ->
                txCount.incrementAndGet()
                block()
            },
        )

        val personal = AppEntry(ComponentKey("com.example.one", "Main", 0L), "One", "one")
        val privateApp = AppEntry(ComponentKey("com.example.priv", "Main", 15L), "Priv", "priv", profileBadge = ProfileBadge.PRIVATE)

        repo.syncInstalledApps(listOf(personal))
        assertEquals(1, txCount.get())

        // No private apps exist -> purgePrivateSpaceApps skips transaction and returns false
        assertFalse(repo.purgePrivateSpaceApps())
        assertEquals(1, txCount.get())

        // Add private app, then purge -> runs transaction, deletes private app + its usage slots, returns true
        repo.syncInstalledApps(listOf(personal, privateApp))
        assertTrue(repo.purgePrivateSpaceApps())
        assertTrue(dao.deletedUsageSlotKeys.contains(privateApp.key))

        // Removing personal app also deletes its usage slots
        repo.syncInstalledApps(emptyList())
        assertTrue(dao.deletedUsageSlotKeys.contains(personal.key))
    }

    @Test
    fun `AppCatalogRepositoryImpl retains custom metadata across temporary disappearance and prunes icon overrides on confirmed uninstall`() = runBlocking {
        val dao = InMemoryFullAuroraDao()
        val repo = AppCatalogRepositoryImpl(
            dao = dao,
            dispatchers = testDispatchers(),
            transactionExecutor = { block -> block() },
        )
        val key = ComponentKey("com.example.hidden", "Main", 0L)
        val entry = AppEntry(
            key = key,
            label = "Hidden",
            sortKey = "hidden",
            isHidden = true,
            isLocked = true,
            launchCount = 7,
            lastLaunchEpochMs = 1_234L,
        )
        repo.syncInstalledApps(listOf(entry))
        repo.setIconOverride(
            IconOverrideSpec(component = key, customImagePath = "/files/custom_icons/hidden.png"),
        )

        // Simulate temporary disable/replacing race: disappears then returns in next sync.
        repo.syncInstalledApps(emptyList())
        repo.syncInstalledApps(listOf(AppEntry(key = key, label = "Hidden", sortKey = "hidden")))
        val restored = dao.getApps().single { it.packageName == key.packageName }
        assertTrue(restored.isHidden)
        assertTrue(restored.isLocked)
        assertEquals(7, restored.launchCount)
        assertEquals(1_234L, restored.lastLaunchAt)

        // Confirmed permanent uninstall prunes icon_override and returns custom icon path for deletion.
        val prunedPaths = repo.pruneIconOverridesForRemovedPackages(setOf(RemovedPackage(key.packageName, 0L)))
        assertEquals(listOf("/files/custom_icons/hidden.png"), prunedPaths)
        assertTrue(dao.getIconOverrides().isEmpty())
    }

    @Test
    fun `wipeAllLocalData prevents stale syncCloudLayoutMirror resurrection and clears caches, prefs, and tmp files`() = runBlocking {
        val tempFilesDir = Files.createTempDirectory("aurora_wipe_files_").toFile()
        val tempCacheDir = Files.createTempDirectory("aurora_wipe_cache_").toFile()
        val dao = InMemoryFullAuroraDao()
        val dispatchers = testDispatchers()
        val workspaceRepo = WorkspaceRepositoryImpl(
            cloudBackupFileProvider = { File(tempFilesDir, "cloud_backup/workspace_layout.json") },
            dao = dao,
            dispatchers = dispatchers,
            transactionExecutor = { block -> block() },
        )
        val badgeStore = app.aurora.launcher.core.platform.NotificationBadgeStore()
        badgeStore.onConnected(
            listOf(app.aurora.launcher.core.platform.RawBadgeEntry("com.chat", false, false, 3)),
        )
        var focusPrefsDeleted = false
        var additionalWipeCalled = false
        val backupRepo = BackupRepositoryImpl(
            filesDirProvider = { tempFilesDir },
            dao = dao,
            workspaceRepository = workspaceRepo,
            settingsRepository = FakeSettingsRepository(),
            dispatchers = dispatchers,
            transactionExecutor = { block -> block() },
            cacheDirProvider = { tempCacheDir },
            deleteFocusTimersPrefs = { focusPrefsDeleted = true },
            badgeStore = badgeStore,
            appCatalogRepository = AppCatalogRepositoryImpl(dao, dispatchers) { it() },
        )
        backupRepo.setAdditionalWipeCallback { additionalWipeCalled = true }

        val tmpStaging = File(tempCacheDir, "wallpaper_staging_123.tmp").apply { writeText("tmp") }
        val keepCache = File(tempCacheDir, "icons_keep.png").apply { writeText("png") }
        val staleSnapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(PageId(1L), 0, emptyList())),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        try {
            val staleGen = 0L
            backupRepo.wipeAllLocalData()
            // Late stale mirror write captured before wipe must NOT resurrect workspace_layout.json
            workspaceRepo.syncCloudLayoutMirror(staleSnapshot, expectedGeneration = staleGen)

            assertFalse(File(tempFilesDir, "cloud_backup/workspace_layout.json").exists())
            assertTrue(focusPrefsDeleted)
            assertTrue(additionalWipeCalled)
            assertTrue(badgeStore.countsByPackage.value.isEmpty())
            assertFalse(badgeStore.listenerConnected.value)
            assertFalse(tmpStaging.exists())
            assertTrue(keepCache.exists())
            // Canonical path rejection on untrusted wallpaper path
            val spoofDir = Files.createTempDirectory("aurora_spoof_wp_").toFile()
            val spoofFile = File(spoofDir, "wallpaper_custom_999.jpg").apply { writeText("x") }
            try {
                assertNull(BackupRepositoryImpl.resolveOwnedCustomWallpaperPath(spoofFile.absolutePath, tempFilesDir))
            } finally {
                spoofDir.deleteRecursively()
            }
        } finally {
            workspaceRepo.clearCloudLayoutMirror()
            tempFilesDir.deleteRecursively()
            tempCacheDir.deleteRecursively()
        }
    }

    private class InMemoryFullAuroraDao(
        private val enforceDesktopCellUniqueIndex: Boolean = false,
    ) : AuroraDao {
        private val idSeq = AtomicLong(1_000L)
        private val pages = LinkedHashMap<Long, WorkspacePageEntity>()
        private val items = LinkedHashMap<Long, WorkspaceItemEntity>()
        private val apps = LinkedHashMap<ComponentKey, AppEntryEntity>()
        private val widgets = LinkedHashMap<Int, WidgetInstanceEntity>()
        private val shortcuts = LinkedHashMap<Long, ShortcutPinEntity>()
        private val snapshotsList = mutableListOf<LayoutSnapshotEntity>()
        val deletedUsageSlotKeys = CopyOnWriteArrayList<ComponentKey>()

        private val pagesFlow = MutableStateFlow<List<WorkspacePageEntity>>(emptyList())
        private val itemsFlow = MutableStateFlow<List<WorkspaceItemEntity>>(emptyList())
        private val appsFlow = MutableStateFlow<List<AppEntryEntity>>(emptyList())
        private val widgetsFlow = MutableStateFlow<List<WidgetInstanceEntity>>(emptyList())
        private val shortcutsFlow = MutableStateFlow<List<ShortcutPinEntity>>(emptyList())
        private val snapshotsFlow = MutableStateFlow<List<LayoutSnapshotEntity>>(emptyList())

        fun snapshotCount(): Int = synchronized(snapshotsList) { snapshotsList.size }

        override fun observePages(): Flow<List<WorkspacePageEntity>> = pagesFlow
        override suspend fun getPages(): List<WorkspacePageEntity> = synchronized(pages) { pages.values.sortedBy { it.position } }
        override suspend fun insertPage(page: WorkspacePageEntity): Long = synchronized(pages) {
            val id = if (page.id > 0L) page.id else idSeq.incrementAndGet()
            pages[id] = page.copy(id = id)
            pagesFlow.value = pages.values.sortedBy { it.position }
            id
        }
        override suspend fun deleteAllPages() = synchronized(pages) { pages.clear(); pagesFlow.value = emptyList() }
        override suspend fun deletePagesExcept(retainedIds: List<Long>) = synchronized(pages) {
            pages.keys.retainAll(retainedIds.toSet())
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
            if (enforceDesktopCellUniqueIndex && item.container == "DESKTOP" && item.spanX == 1 && item.spanY == 1) {
                items.entries.removeAll { (_, existing) ->
                    existing.id != id &&
                        existing.container == "DESKTOP" &&
                        existing.containerId == item.containerId &&
                        existing.spanX == 1 &&
                        existing.spanY == 1 &&
                        existing.cellX == item.cellX &&
                        existing.cellY == item.cellY
                }
            }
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
        override suspend fun deleteAllWorkspaceItems() = synchronized(items) { items.clear(); itemsFlow.value = emptyList() }
        override suspend fun deleteWorkspaceItemsExcept(retainedIds: List<Long>) = synchronized(items) {
            items.keys.retainAll(retainedIds.toSet())
            itemsFlow.value = items.values.sortedWith(compareBy<WorkspaceItemEntity>({ it.rank }, { it.id }))
        }

        override fun observeApps(): Flow<List<AppEntryEntity>> = appsFlow
        override suspend fun getApps(): List<AppEntryEntity> = synchronized(apps) { apps.values.toList() }
        override suspend fun upsertApps(entries: List<AppEntryEntity>) = synchronized(apps) {
            for (e in entries) {
                apps[ComponentKey(e.packageName, e.activityClass, e.userSerial)] = e
            }
            appsFlow.value = apps.values.toList()
        }
        override suspend fun deleteAppEntry(pkg: String, cls: String, userSerial: Long) = synchronized(apps) {
            apps.remove(ComponentKey(pkg, cls, userSerial))
            appsFlow.value = apps.values.toList()
        }
        override suspend fun deletePrivateSpaceApps() = synchronized(apps) {
            apps.entries.removeAll { it.value.profileBadge == "PRIVATE" }
            appsFlow.value = apps.values.toList()
        }
        override suspend fun deleteAllAppEntries() = synchronized(apps) { apps.clear(); appsFlow.value = emptyList() }
        override suspend fun incrementLaunchCount(pkg: String, cls: String, userSerial: Long, epochMs: Long) = Unit
        override suspend fun updateAppHidden(pkg: String, cls: String, userSerial: Long, hidden: Boolean) = Unit
        override suspend fun updateAppLocked(pkg: String, cls: String, userSerial: Long, locked: Boolean) = Unit
        override suspend fun updateAppCategoryOverride(pkg: String, cls: String, userSerial: Long, overrideGroup: String?) = Unit

        override fun observeWidgetInstances(): Flow<List<WidgetInstanceEntity>> = widgetsFlow
        override suspend fun getWidgetInstances(): List<WidgetInstanceEntity> = synchronized(widgets) { widgets.values.toList() }
        override suspend fun upsertWidgetInstance(entity: WidgetInstanceEntity) = synchronized(widgets) {
            widgets[entity.appWidgetId] = entity
            widgetsFlow.value = widgets.values.toList()
        }
        override suspend fun deleteAllWidgets() = synchronized(widgets) { widgets.clear(); widgetsFlow.value = emptyList() }
        override suspend fun deleteWidgetsExcept(retainedIds: List<Int>) = synchronized(widgets) {
            widgets.keys.retainAll(retainedIds.toSet())
            widgetsFlow.value = widgets.values.toList()
        }

        override fun observeShortcutPins(): Flow<List<ShortcutPinEntity>> = shortcutsFlow
        override suspend fun getShortcutPins(): List<ShortcutPinEntity> = synchronized(shortcuts) { shortcuts.values.toList() }
        override suspend fun upsertShortcutPin(pin: ShortcutPinEntity) = synchronized(shortcuts) {
            shortcuts[pin.itemId] = pin
            shortcutsFlow.value = shortcuts.values.toList()
        }
        override suspend fun deleteAllShortcuts() = synchronized(shortcuts) { shortcuts.clear(); shortcutsFlow.value = emptyList() }
        override suspend fun deleteShortcutsExcept(retainedIds: List<String>) = synchronized(shortcuts) {
            shortcuts.entries.removeAll { it.value.shortcutId !in retainedIds.toSet() }
            shortcutsFlow.value = shortcuts.values.toList()
        }

        private val iconOverridesMap = LinkedHashMap<ComponentKey, IconOverrideEntity>()
        override fun observeIconOverrides(): Flow<List<IconOverrideEntity>> = emptyFlow()
        override suspend fun getIconOverrides(): List<IconOverrideEntity> = synchronized(iconOverridesMap) { iconOverridesMap.values.toList() }
        override suspend fun upsertIconOverride(override: IconOverrideEntity) = synchronized(iconOverridesMap) {
            iconOverridesMap[ComponentKey(override.packageName, override.activityClass, override.userSerial)] = override
        }
        override suspend fun deleteIconOverride(pkg: String, cls: String, userSerial: Long) = synchronized(iconOverridesMap) {
            iconOverridesMap.remove(ComponentKey(pkg, cls, userSerial))
            Unit
        }
        override suspend fun deleteAllIconOverrides() = synchronized(iconOverridesMap) { iconOverridesMap.clear() }

        override suspend fun getDailyUsage(pkg: String, epochDay: Long): AppUsageDailyEntity? = null
        override suspend fun upsertDailyUsage(entity: AppUsageDailyEntity) = Unit
        override suspend fun pruneDailyUsageBefore(cutoffEpochDay: Long) = Unit
        override suspend fun deleteAllDailyUsage() = Unit

        override fun observeUsageSlots(): Flow<List<AppUsageSlotEntity>> = emptyFlow()
        override suspend fun getUsageSlot(pkg: String, cls: String, userSerial: Long, bucket: String): AppUsageSlotEntity? = null
        override suspend fun upsertUsageSlot(entity: AppUsageSlotEntity) = Unit
        override suspend fun pruneUsageSlotsBefore(cutoffEpochMs: Long) = Unit
        override suspend fun deleteUsageSlotsForApp(pkg: String, cls: String, userSerial: Long) {
            deletedUsageSlotKeys.add(ComponentKey(pkg, cls, userSerial))
        }
        override suspend fun deleteAllUsageSlots() = Unit

        override fun observeSearchHistory(): Flow<List<SearchHistoryEntity>> = emptyFlow()
        override suspend fun deleteSearchQuery(query: String) = Unit
        override suspend fun insertSearchHistory(entry: SearchHistoryEntity) = Unit
        override suspend fun trimSearchHistoryTo50() = Unit
        override suspend fun clearSearchHistory() = Unit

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
    }
}
