package app.aurora.launcher.core.data.backup

import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.db.AppEntryEntity
import app.aurora.launcher.core.data.db.ShortcutPinEntity
import app.aurora.launcher.core.data.db.WidgetInstanceEntity
import app.aurora.launcher.core.data.db.WorkspaceItemEntity
import app.aurora.launcher.core.data.db.WorkspacePageEntity
import app.aurora.launcher.core.data.repository.BackupRepositoryImpl
import app.aurora.launcher.core.data.repository.WorkspaceRepositoryImpl
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.QuickNoteItem
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndSnapshotAssemblyTest {

    @Test
    fun `BackupPayloadCodec round-trips valid payload and strips unknown JSON fields`() {
        val pageId = PageId(1L)
        val app = WorkspaceItem.App(
            id = ItemId(10L),
            placement = LeafPlacement.Desktop(pageId, 2, 3),
            component = ComponentKey("com.whatsapp", "com.whatsapp.Main", 0L),
        )
        val original = AuroraBackupPayload(
            exportedAtEpochMs = 1_760_000_000_000L,
            gridColumns = 4,
            gridRows = 6,
            dockSlots = 4,
            pages = listOf(BackupPageDto(1L, 0, listOf(app))),
            dockItems = emptyList(),
            settings = LauncherSettings(themeMode = ThemeMode.DARK),
        )
        val raw = BackupPayloadCodec.encode(original)
        val withUnknownField = raw.dropLast(1) + ",\"unexpectedFutureField\":\"ignored\"}"

        val result = BackupPayloadCodec.decodeAndValidate(withUnknownField)
        assertTrue(result is SystemResult.Success)
        val decoded = (result as SystemResult.Success).data
        assertEquals(original, decoded)
    }

    @Test
    fun `BackupPayloadCodec rejects corrupt JSON, unsupported schema, and oversized payloads`() {
        assertTrue(BackupPayloadCodec.decodeAndValidate("") is SystemResult.Failure)
        assertTrue(BackupPayloadCodec.decodeAndValidate("{not valid json") is SystemResult.Failure)
        assertTrue(
            BackupPayloadCodec.decodeAndValidate(
                """{"schemaVersion":99,"exportedAtEpochMs":1,"gridColumns":4,"gridRows":6,"dockSlots":4,"pages":[],"dockItems":[]}""",
            ) is SystemResult.Failure,
        )
        val over5Mb = "a".repeat(AuroraBackupPayload.MAX_BACKUP_BYTES + 32)
        assertTrue(BackupPayloadCodec.decodeAndValidate(over5Mb) is SystemResult.Failure)

        val deepNested = "[".repeat(250) + "]".repeat(250)
        assertTrue(BackupPayloadCodec.decodeAndValidate(deepNested) is SystemResult.Failure)
    }

    @Test
    fun `BackupRepositoryImpl sanitizeImportedItems and sanitizeImportedSettings harden crafted payloads`() {
        val pageId = PageId(1L)
        val gridSpec = GridSpec(4, 6, 4)
        val state = BackupRepositoryImpl.ImportSanitizeState(
            ownedSystemWidgetIds = setOf(77),
            nextSyntheticItemId = 500L,
        )
        val craftedBuiltIn1 = WorkspaceItem.Widget(
            id = ItemId(10L),
            pageId = pageId,
            cellX = 99,
            cellY = -5,
            spanX = 0,
            spanY = 99,
            appWidgetId = AppWidgetId(-1000),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_CLOCK),
            label = "A".repeat(200) + "\u0000bad",
        )
        val craftedBuiltIn2 = craftedBuiltIn1.copy(
            id = ItemId(10L), // Duplicate ItemId
            appWidgetId = AppWidgetId(-1000), // Duplicate built-in appWidgetId
        )
        val unownedSystemWidget = WorkspaceItem.Widget(
            id = ItemId(11L),
            pageId = pageId,
            cellX = 1,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(999), // Not owned by host
            provider = ComponentKey("com.vendor.evil", "Widget", 0L),
            label = "Evil",
        )
        val sanitized = BackupRepositoryImpl.sanitizeImportedItems(
            items = listOf(craftedBuiltIn1, craftedBuiltIn2, unownedSystemWidget),
            installedKeys = emptySet(),
            nowEpochMs = 1_000L,
            gridSpec = gridSpec,
            state = state,
        )
        assertEquals(3, sanitized.size)
        val ids = sanitized.map { it.id.value }
        assertEquals("ItemIds must be unique", 3, ids.toSet().size)

        val w1 = sanitized[0] as WorkspaceItem.Widget
        val w2 = sanitized[1] as WorkspaceItem.Widget
        val w3 = sanitized[2] as WorkspaceItem.Widget
        assertEquals(1, w1.spanX)
        assertEquals(6, w1.spanY)
        assertEquals(3, w1.cellX)
        assertEquals(0, w1.cellY)
        assertTrue(w1.label.length <= 64 && '\u0000' !in w1.label)
        assertTrue("Duplicate built-in widget ID must be remapped", w1.appWidgetId != w2.appWidgetId)
        assertTrue(AuroraBuiltInWidget.isBuiltInId(w2.appWidgetId))
        assertEquals(WidgetStatus.PROVIDER_MISSING, w3.status)
        assertTrue("Unowned positive system widget ID must be remapped", w3.appWidgetId.value != 999)

        val craftedSettings = LauncherSettings(
            quickNotes = (1..80).map { QuickNoteItem("id_$it", "N".repeat(300)) },
            customAppLabels = (1..600).associate { "pkg$it/Main@0" to "L".repeat(80) },
            worldClockZones = listOf("Asia/Jakarta", "Asia/Jakarta", "UTC", "Asia/Tokyo", "Europe/London", "America/New_York"),
        )
        val safeSettings = BackupRepositoryImpl.sanitizeImportedSettings(
            importedSettings = craftedSettings,
            prev = LauncherSettings(),
            restoredPageIds = setOf(1L),
            existingCustomPath = null,
        )
        assertEquals(50, safeSettings.quickNotes.size)
        assertTrue(safeSettings.quickNotes.all { it.text.length <= 160 })
        assertEquals(500, safeSettings.customAppLabels.size)
        assertTrue(safeSettings.customAppLabels.values.all { it.length <= 40 })
        assertEquals(4, safeSettings.worldClockZones.size)
    }

    @Test
    fun `assembleSnapshot reconstructs desktop folders, widgets, widget stacks, and dock items in order`() {
        val pages = listOf(WorkspacePageEntity(id = 1L, position = 0, createdAt = 100L))
        val items = listOf(
            WorkspaceItemEntity(
                id = 10L,
                type = "FOLDER",
                container = "DESKTOP",
                containerId = 1L,
                cellX = 1,
                cellY = 2,
                title = "Kerja",
                createdAt = 100L,
                updatedAt = 100L,
            ),
            WorkspaceItemEntity(
                id = 11L,
                type = "APP",
                container = "FOLDER",
                containerId = 10L,
                rank = 0,
                packageName = "com.slack",
                activityClass = "Main",
                createdAt = 100L,
                updatedAt = 100L,
            ),
            WorkspaceItemEntity(
                id = 20L,
                type = "WIDGET_STACK",
                container = "DESKTOP",
                containerId = 1L,
                cellX = 0,
                cellY = 0,
                spanX = 2,
                spanY = 2,
                rank = 1,
                createdAt = 100L,
                updatedAt = 100L,
            ),
            WorkspaceItemEntity(
                id = 21L,
                type = "WIDGET",
                container = "STACK",
                containerId = 20L,
                spanX = 2,
                spanY = 2,
                rank = 0,
                createdAt = 100L,
                updatedAt = 100L,
            ),
            WorkspaceItemEntity(
                id = 22L,
                type = "WIDGET",
                container = "STACK",
                containerId = 20L,
                spanX = 2,
                spanY = 2,
                rank = 1,
                createdAt = 100L,
                updatedAt = 100L,
            ),
            WorkspaceItemEntity(
                id = 30L,
                type = "APP",
                container = "DOCK",
                rank = 0,
                packageName = "com.android.dialer",
                activityClass = "DialtactsActivity",
                createdAt = 100L,
                updatedAt = 100L,
            ),
        )
        val widgets = listOf(
            WidgetInstanceEntity(appWidgetId = 501, itemId = 21L, providerPackage = "pkg.clock", providerClass = "Clock"),
            WidgetInstanceEntity(appWidgetId = 502, itemId = 22L, providerPackage = "pkg.weather", providerClass = "Weather"),
        )

        val snapshot = WorkspaceRepositoryImpl.assembleSnapshot(
            pages = pages,
            items = items,
            widgets = widgets,
            shortcuts = emptyList<ShortcutPinEntity>(),
            gridSpec = GridSpec(4, 6, 4),
        )

        assertEquals(1, snapshot.pages.size)
        val folder = snapshot.pages[0].items.filterIsInstance<WorkspaceItem.Folder>().single()
        assertEquals("Kerja", folder.title)
        assertEquals(ContainerPlacement.Desktop(PageId(1L), 1, 2), folder.placement)
        assertEquals(1, folder.children.size)

        val stack = snapshot.pages[0].items.filterIsInstance<WorkspaceItem.WidgetStack>().single()
        assertEquals(1, stack.activeIndex)
        assertEquals(listOf(501, 502), stack.widgets.map { it.appWidgetId.value })

        assertEquals(1, snapshot.dockItems.size)
    }
}
