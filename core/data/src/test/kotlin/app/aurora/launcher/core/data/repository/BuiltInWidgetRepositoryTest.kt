package app.aurora.launcher.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.backup.AuroraBackupPayload
import app.aurora.launcher.core.data.backup.BackupPageDto
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
import app.aurora.launcher.core.data.db.WidgetInstanceEntity
import app.aurora.launcher.core.data.db.WorkspaceItemEntity
import app.aurora.launcher.core.data.db.WorkspacePageEntity
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.CountdownWidgetConfig
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PhotoWidgetConfig
import app.aurora.launcher.core.model.QuickNoteItem
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BuiltInWidgetRepositoryTest {

    private val gridSpec = GridSpec(4, 6, 4)
    private val pageId = PageId(1L)

    private fun builtInWidget(
        itemId: Long,
        widgetId: Int,
        kind: BuiltInWidgetKind,
        status: WidgetStatus = WidgetStatus.ACTIVE,
        cellX: Int = 0,
        cellY: Int = 1,
    ): WorkspaceItem.Widget = WorkspaceItem.Widget(
        id = ItemId(itemId),
        pageId = pageId,
        cellX = cellX,
        cellY = cellY,
        spanX = kind.defaultSpanX,
        spanY = kind.defaultSpanY,
        appWidgetId = AppWidgetId(widgetId),
        provider = AuroraBuiltInWidget.providerFor(kind),
        label = kind.defaultLabel,
        minSpanX = kind.minSpanX,
        minSpanY = kind.minSpanY,
        maxSpanX = kind.maxSpanX,
        maxSpanY = kind.maxSpanY,
        status = status,
    )

    private fun systemWidget(
        itemId: Long,
        widgetId: Int,
        pkg: String,
        status: WidgetStatus = WidgetStatus.ACTIVE,
        cellX: Int = 2,
        cellY: Int = 1,
    ): WorkspaceItem.Widget = WorkspaceItem.Widget(
        id = ItemId(itemId),
        pageId = pageId,
        cellX = cellX,
        cellY = cellY,
        spanX = 2,
        spanY = 2,
        appWidgetId = AppWidgetId(widgetId),
        provider = ComponentKey(pkg, "WidgetProvider", 0L),
        label = "System Widget",
        status = status,
    )

    @Test
    fun `computeReconciliation keeps built-in widgets ACTIVE even when provider package is absent or listed uninstalled`() {
        val clockWidget = builtInWidget(10L, -1000, BuiltInWidgetKind.IOS_CLOCK, status = WidgetStatus.ACTIVE)
        val healedCalendar = builtInWidget(
            11L,
            -1001,
            BuiltInWidgetKind.IOS_CALENDAR,
            status = WidgetStatus.PROVIDER_MISSING,
            cellX = 2,
            cellY = 1,
        )
        val stackedNotes = builtInWidget(12L, -1002, BuiltInWidgetKind.IOS_NOTES, status = WidgetStatus.PROVIDER_MISSING)
        val removedSystem = systemWidget(13L, 501, "com.removed.app", status = WidgetStatus.ACTIVE)
        val stackedSystem = systemWidget(14L, 502, "com.removed.app", status = WidgetStatus.ACTIVE)
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(20L),
            pageId = pageId,
            cellX = 0,
            cellY = 3,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(stackedNotes, stackedSystem),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(clockWidget, healedCalendar, removedSystem, stack))),
            dockItems = emptyList(),
            gridSpec = gridSpec,
        )

        val (reconciled, orphanedIds) = WorkspaceRepositoryImpl.computeReconciliation(
            current = snapshot,
            presentKeys = setOf(ComponentKey("com.other.app", "Main", 0L)),
            uninstalledPackages = setOf("com.removed.app", AuroraBuiltInWidget.PROVIDER_PACKAGE),
            nowEpochMs = 1_750_000_000_000L,
        )

        val items = reconciled.pages.single().items
        val reconciledClock = items.filterIsInstance<WorkspaceItem.Widget>().first { it.id == ItemId(10L) }
        val reconciledCal = items.filterIsInstance<WorkspaceItem.Widget>().first { it.id == ItemId(11L) }
        val reconciledRemoved = items.filterIsInstance<WorkspaceItem.Widget>().first { it.id == ItemId(13L) }
        val reconciledStack = items.filterIsInstance<WorkspaceItem.WidgetStack>().single()

        assertEquals(WidgetStatus.ACTIVE, reconciledClock.status)
        assertEquals(WidgetStatus.ACTIVE, reconciledCal.status)
        assertEquals(WidgetStatus.PROVIDER_MISSING, reconciledRemoved.status)
        assertEquals(WidgetStatus.ACTIVE, reconciledStack.widgets[0].status)
        assertEquals(WidgetStatus.PROVIDER_MISSING, reconciledStack.widgets[1].status)
        assertEquals(listOf(AppWidgetId(501), AppWidgetId(502)), orphanedIds)
        assertTrue(orphanedIds.none { AuroraBuiltInWidget.isBuiltInId(it) })
    }

    @Test
    fun `computeItemRemoval skips negative built-in widget IDs and returns only positive system IDs`() {
        val clockWidget = builtInWidget(10L, -1000, BuiltInWidgetKind.IOS_CLOCK)
        val stackedBattery = builtInWidget(11L, -1001, BuiltInWidgetKind.IOS_BATTERIES)
        val stackedSystem = systemWidget(12L, 777, "com.example.weather")
        val mixedStack = WorkspaceItem.WidgetStack(
            id = ItemId(30L),
            pageId = pageId,
            cellX = 2,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(stackedBattery, stackedSystem),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(clockWidget, mixedStack))),
            dockItems = emptyList(),
            gridSpec = gridSpec,
        )

        val (afterClockRemoval, clockRemovedIds) = WorkspaceRepositoryImpl.computeItemRemoval(snapshot, ItemId(10L))
        assertTrue(clockRemovedIds.isEmpty())
        assertEquals(1, afterClockRemoval.pages.single().items.size)

        val (afterStackChildRemoval, childRemovedIds) = WorkspaceRepositoryImpl.computeItemRemoval(snapshot, ItemId(11L))
        assertTrue(childRemovedIds.isEmpty())
        assertTrue(afterStackChildRemoval.pages.single().items.any { it is WorkspaceItem.Widget && it.id == ItemId(12L) })

        val (afterWholeStackRemoval, wholeStackRemovedIds) = WorkspaceRepositoryImpl.computeItemRemoval(snapshot, ItemId(30L))
        assertEquals(listOf(AppWidgetId(777)), wholeStackRemovedIds)
        assertEquals(listOf(ItemId(10L)), afterWholeStackRemoval.pages.single().items.map { it.id })
    }

    @Test
    fun `resolveAppWidgetIdForPlacement avoids collisions and assembleSnapshot restores negative IDs as ACTIVE`() {
        val existingBuiltIn = builtInWidget(10L, -1000, BuiltInWidgetKind.IOS_CLOCK)
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(existingBuiltIn))),
            dockItems = emptyList(),
            gridSpec = gridSpec,
        )

        val calendarCandidate = AuroraBuiltInWidget.candidateFor(BuiltInWidgetKind.IOS_CALENDAR)
        assertEquals(
            AppWidgetId(-1005),
            WorkspaceRepositoryImpl.resolveAppWidgetIdForPlacement(snapshot, calendarCandidate, AppWidgetId(-1005)),
        )
        assertEquals(
            AppWidgetId(-1001),
            WorkspaceRepositoryImpl.resolveAppWidgetIdForPlacement(snapshot, calendarCandidate, AppWidgetId(-1000)),
        )
        assertEquals(
            AppWidgetId(-1001),
            WorkspaceRepositoryImpl.resolveAppWidgetIdForPlacement(snapshot, calendarCandidate, AppWidgetId(55)),
        )

        val pages = listOf(WorkspacePageEntity(id = 1L, position = 0, createdAt = 100L))
        val items = listOf(
            WorkspaceItemEntity(
                id = 40L,
                type = "WIDGET",
                container = "DESKTOP",
                containerId = 1L,
                cellX = 0,
                cellY = 1,
                spanX = 2,
                spanY = 2,
                title = "Clock",
                packageName = AuroraBuiltInWidget.PROVIDER_PACKAGE,
                activityClass = BuiltInWidgetKind.IOS_CLOCK.className,
                createdAt = 100L,
                updatedAt = 100L,
            ),
        )
        val widgets = listOf(
            WidgetInstanceEntity(
                appWidgetId = -1000,
                itemId = 40L,
                providerPackage = AuroraBuiltInWidget.PROVIDER_PACKAGE,
                providerClass = BuiltInWidgetKind.IOS_CLOCK.className,
                label = "Clock",
                minSpanX = 2,
                minSpanY = 2,
                maxSpanX = 4,
                maxSpanY = 2,
                needsConfig = false,
                status = WidgetStatus.ACTIVE.name,
            ),
        )

        val assembled = WorkspaceRepositoryImpl.assembleSnapshot(pages, items, widgets, emptyList(), gridSpec)
        val restored = assembled.pages.single().items.single() as WorkspaceItem.Widget
        assertEquals(AppWidgetId(-1000), restored.appWidgetId)
        assertEquals(BuiltInWidgetKind.IOS_CLOCK, AuroraBuiltInWidget.fromProvider(restored.provider))
        assertEquals(WidgetStatus.ACTIVE, restored.status)
    }

    @Test
    fun `BackupRepositoryImpl sanitizeImportedItems keeps built-in widgets ACTIVE and marks system widgets missing`() {
        val builtIn = builtInWidget(10L, -1000, BuiltInWidgetKind.IOS_NOTES, status = WidgetStatus.ACTIVE)
        val system = systemWidget(11L, 404, "com.vendor.weather", status = WidgetStatus.ACTIVE)
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(20L),
            pageId = pageId,
            cellX = 0,
            cellY = 3,
            spanX = 2,
            spanY = 2,
            widgets = listOf(
                builtInWidget(12L, -1001, BuiltInWidgetKind.IOS_CLOCK),
                systemWidget(13L, 405, "com.vendor.clock"),
            ),
        )

        val sanitized = BackupRepositoryImpl.sanitizeImportedItems(
            items = listOf(builtIn, system, stack),
            installedKeys = emptySet(),
            nowEpochMs = 1_750_000_000_000L,
        )

        val outBuiltIn = sanitized[0] as WorkspaceItem.Widget
        val outSystem = sanitized[1] as WorkspaceItem.Widget
        val outStack = sanitized[2] as WorkspaceItem.WidgetStack

        assertEquals(WidgetStatus.ACTIVE, outBuiltIn.status)
        assertEquals(WidgetStatus.PROVIDER_MISSING, outSystem.status)
        assertEquals(WidgetStatus.ACTIVE, outStack.widgets[0].status)
        assertEquals(WidgetStatus.PROVIDER_MISSING, outStack.widgets[1].status)
    }

    @Test
    fun `LauncherSettingsRepositoryImpl and BackupPayloadCodec persist quickNotes cleanly`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_ds_quicknotes_").toFile()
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
            val repo = LauncherSettingsRepositoryImpl(cloudStore, localStore)
            val notes = listOf(
                QuickNoteItem(id = "q1", text = "Milk", completed = false, updatedAtEpochMs = 1000L),
                QuickNoteItem(id = "q2", text = "Call Mom", completed = true, updatedAtEpochMs = 2000L),
            )

            repo.updateSettings { it.copy(quickNotes = notes) }
            val persisted = repo.settings.first()
            assertEquals(notes, persisted.quickNotes)

            val payload = AuroraBackupPayload(
                exportedAtEpochMs = 1_790_000_000_000L,
                gridColumns = 4,
                gridRows = 6,
                dockSlots = 4,
                pages = listOf(BackupPageDto(1L, 0, emptyList())),
                dockItems = emptyList(),
                settings = persisted,
            )
            val decoded = BackupPayloadCodec.decodeAndValidate(BackupPayloadCodec.encode(payload))
            assertTrue(decoded is SystemResult.Success)
            assertEquals(notes, (decoded as SystemResult.Success).data.settings?.quickNotes)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LauncherSettingsRepositoryImpl and BackupPayloadCodec persist worldClockZones, countdownWidget, and photoWidget`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_ds_ios_widgets_").toFile()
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
            val repo = LauncherSettingsRepositoryImpl(cloudStore, localStore)
            val zones = listOf("Asia/Jakarta", "Asia/Tokyo", "Europe/London", "America/New_York")
            val countdown = CountdownWidgetConfig(
                title = "New Year",
                targetEpochDay = 20_819L,
                accentIndex = 3,
            )
            val photo = PhotoWidgetConfig(
                imagePath = "/files/widget_photos/featured.jpg",
                caption = "Borealis",
            )

            repo.updateSettings {
                it.copy(
                    worldClockZones = zones,
                    countdownWidget = countdown,
                    photoWidget = photo,
                )
            }
            val persisted = repo.settings.first()
            assertEquals(zones, persisted.worldClockZones)
            assertEquals(countdown, persisted.countdownWidget)
            assertEquals(photo, persisted.photoWidget)

            val payload = AuroraBackupPayload(
                exportedAtEpochMs = 1_795_000_000_000L,
                gridColumns = 4,
                gridRows = 6,
                dockSlots = 4,
                pages = listOf(BackupPageDto(1L, 0, emptyList())),
                dockItems = emptyList(),
                settings = persisted,
            )
            val decoded = BackupPayloadCodec.decodeAndValidate(BackupPayloadCodec.encode(payload))
            assertTrue(decoded is SystemResult.Success)
            val decodedSettings = (decoded as SystemResult.Success).data.settings
            assertEquals(zones, decodedSettings?.worldClockZones)
            assertEquals(countdown, decodedSettings?.countdownWidget)
            assertEquals(photo, decodedSettings?.photoWidget)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }
}
