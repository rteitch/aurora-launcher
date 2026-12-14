package app.aurora.launcher.core.data.repository

import app.aurora.launcher.core.data.db.WorkspaceItemEntity
import app.aurora.launcher.core.data.db.WorkspacePageEntity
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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderExtractionTest {

    private val pageId = PageId(1L)
    private val app1 = WorkspaceItem.App(
        id = ItemId(101L),
        placement = LeafPlacement.InFolder(ItemId(10L), 0),
        component = ComponentKey("app.one", "app.one.Main", 0L),
    )
    private val app2 = WorkspaceItem.App(
        id = ItemId(102L),
        placement = LeafPlacement.InFolder(ItemId(10L), 1),
        component = ComponentKey("app.two", "app.two.Main", 0L),
    )
    private val app3 = WorkspaceItem.App(
        id = ItemId(103L),
        placement = LeafPlacement.InFolder(ItemId(10L), 2),
        component = ComponentKey("app.three", "app.three.Main", 0L),
    )

    @Test
    fun `extracting item from 3-item folder keeps folder with 2 remaining children and places extracted app on desktop`() = runTest {
        val folder = WorkspaceItem.Folder(
            id = ItemId(10L),
            placement = ContainerPlacement.Desktop(pageId, 0, 0),
            title = "Work",
            children = listOf(app1, app2, app3),
        )
        val initial = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(folder))),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val repository = FakeWorkspaceRepository(initial)

        val success = repository.extractChildFromFolder(app3.id)
        assertTrue(success)

        val updated = repository.current.value
        val items = updated.pages.first().items
        assertEquals(2, items.size)

        val remainingFolder = items.filterIsInstance<WorkspaceItem.Folder>().single()
        assertEquals(2, remainingFolder.children.size)
        assertEquals(listOf(app1.id, app2.id), remainingFolder.children.map { it.id })

        val extracted = items.filterIsInstance<WorkspaceItem.App>().single()
        assertEquals(app3.id, extracted.id)
        assertTrue(extracted.placement is LeafPlacement.Desktop)
    }

    @Test
    fun `extracting item from 2-item folder dissolves folder into single remaining item at folder position`() = runTest {
        val folder = WorkspaceItem.Folder(
            id = ItemId(10L),
            placement = ContainerPlacement.Desktop(pageId, 1, 1),
            title = "Social",
            children = listOf(app1, app2),
        )
        val initial = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(folder))),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val repository = FakeWorkspaceRepository(initial)

        val success = repository.extractChildFromFolder(app2.id)
        assertTrue(success)

        val updated = repository.current.value
        val items = updated.pages.first().items
        // Folder must be completely dissolved, leaving exactly 2 single Apps on the desktop
        assertTrue(items.none { it is WorkspaceItem.Folder })
        assertEquals(2, items.size)

        val dissolvedChild = items.first { it.id == app1.id }
        val extractedChild = items.first { it.id == app2.id }

        // Dissolved child must inherit the folder's coordinates (1, 1)
        val dissolvedPlacement = (dissolvedChild as WorkspaceItem.App).placement as LeafPlacement.Desktop
        assertEquals(1, dissolvedPlacement.cellX)
        assertEquals(1, dissolvedPlacement.cellY)

        assertTrue((extractedChild as WorkspaceItem.App).placement is LeafPlacement.Desktop)
    }

    @Test
    fun `extracting non-existent child returns false`() = runTest {
        val folder = WorkspaceItem.Folder(
            id = ItemId(10L),
            placement = ContainerPlacement.Desktop(pageId, 0, 0),
            title = "Tools",
            children = listOf(app1, app2),
        )
        val initial = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(folder))),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val repository = FakeWorkspaceRepository(initial)

        val success = repository.extractChildFromFolder(ItemId(999L))
        assertFalse(success)
    }

    @Test
    fun `sorting folder alphabetically reorders children in repository`() = runTest {
        val folder = WorkspaceItem.Folder(
            id = ItemId(10L),
            placement = ContainerPlacement.Desktop(pageId, 0, 0),
            title = "Utilities",
            children = listOf(app3, app1, app2), // app.three, app.one, app.two
        )
        val initial = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageId, 0, listOf(folder))),
            dockItems = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val repository = FakeWorkspaceRepository(initial)

        repository.sortFolderAlphabetically(folder.id)

        val updated = repository.current.value
        val updatedFolder = updated.pages.first().items.filterIsInstance<WorkspaceItem.Folder>().single()
        assertEquals(listOf("app.one", "app.three", "app.two"), updatedFolder.children.map { it.component.packageName })
    }

    @Test
    fun `computeNewFolderChildEntities appends non-duplicates with sequential ranks and preserves order`() {
        val now = 1_750_000_000_000L
        val folderEntity = WorkspaceItemEntity(
            id = 10L,
            type = "FOLDER",
            container = "DESKTOP",
            containerId = 1L,
            cellX = 0,
            cellY = 0,
            rank = 0,
            title = "Tools",
            createdAt = now,
            updatedAt = now,
        )
        val existingChild0 = WorkspaceItemEntity(
            id = 101L,
            type = "APP",
            container = "FOLDER",
            containerId = 10L,
            rank = 0,
            packageName = app1.component.packageName,
            activityClass = app1.component.activityClass,
            userSerial = app1.component.userSerial,
            createdAt = now,
            updatedAt = now,
        )
        val existingChild2 = WorkspaceItemEntity(
            id = 102L,
            type = "APP",
            container = "FOLDER",
            containerId = 10L,
            rank = 2,
            packageName = app2.component.packageName,
            activityClass = app2.component.activityClass,
            userSerial = app2.component.userSerial,
            createdAt = now,
            updatedAt = now,
        )
        val app4Key = ComponentKey("app.four", "app.four.Main", 0L)

        // Includes existing app1, duplicate app3, and new app4
        val toInsert = WorkspaceRepositoryImpl.computeNewFolderChildEntities(
            folderId = 10L,
            existingChildren = listOf(existingChild0, existingChild2),
            components = listOf(app1.component, app3.component, app3.component, app4Key),
            nowEpochMs = now,
        )

        assertEquals(2, toInsert.size)
        assertEquals(3, toInsert[0].rank)
        assertEquals(app3.component.packageName, toInsert[0].packageName)
        assertEquals("FOLDER", toInsert[0].container)
        assertEquals(10L, toInsert[0].containerId)
        assertEquals(4, toInsert[1].rank)
        assertEquals(app4Key.packageName, toInsert[1].packageName)

        // Verify assembleSnapshot respects appended ordering
        val persistedNew = toInsert.mapIndexed { idx, entity -> entity.copy(id = 200L + idx) }
        val snapshot = WorkspaceRepositoryImpl.assembleSnapshot(
            pages = listOf(WorkspacePageEntity(id = 1L, position = 0, createdAt = now)),
            items = listOf(folderEntity, existingChild0, existingChild2) + persistedNew,
            widgets = emptyList(),
            shortcuts = emptyList(),
            gridSpec = GridSpec(4, 6, 4),
        )
        val assembledFolder = snapshot.pages.first().items.filterIsInstance<WorkspaceItem.Folder>().single()
        assertEquals(
            listOf(app1.component, app2.component, app3.component, app4Key),
            assembledFolder.children.map { it.component },
        )

        // Empty or all-existing input returns empty list
        assertTrue(
            WorkspaceRepositoryImpl.computeNewFolderChildEntities(
                folderId = 10L,
                existingChildren = listOf(existingChild0, existingChild2),
                components = listOf(app1.component, app2.component),
                nowEpochMs = now,
            ).isEmpty(),
        )
        assertTrue(
            WorkspaceRepositoryImpl.computeNewFolderChildEntities(
                folderId = 10L,
                existingChildren = emptyList(),
                components = emptyList(),
                nowEpochMs = now,
            ).isEmpty(),
        )
    }
}
