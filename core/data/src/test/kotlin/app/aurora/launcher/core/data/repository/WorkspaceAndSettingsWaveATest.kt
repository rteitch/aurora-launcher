package app.aurora.launcher.core.data.repository

import app.aurora.launcher.core.data.db.WorkspaceItemEntity
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceAndSettingsWaveATest {

    @Test
    fun `selectFolderChildrenForSort filters strictly by FOLDER container and ignores desktop apps on same numeric pageId`() {
        val items = listOf(
            WorkspaceItemEntity(
                id = 10L,
                type = "APP",
                container = "DESKTOP",
                containerId = 1L,
                cellX = 0,
                cellY = 1,
                packageName = "pkg.desktop",
                activityClass = "Main",
                createdAt = 1L,
                updatedAt = 1L,
            ),
            WorkspaceItemEntity(
                id = 11L,
                type = "APP",
                container = "FOLDER",
                containerId = 1L,
                rank = 0,
                packageName = "pkg.folder.z",
                activityClass = "Main",
                createdAt = 1L,
                updatedAt = 1L,
            ),
            WorkspaceItemEntity(
                id = 12L,
                type = "APP",
                container = "FOLDER",
                containerId = 1L,
                rank = 1,
                packageName = "pkg.folder.a",
                activityClass = "Main",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )

        val selected = WorkspaceRepositoryImpl.selectFolderChildrenForSort(items, folderId = 1L)
        assertEquals(listOf(11L, 12L), selected.map { it.id })
    }

    @Test
    fun `relocatePageForDeletion returns null with zero data loss when remaining pages are full`() {
        val spec = GridSpec(columns = 3, rows = 3, dockSlots = 4)
        val page1Id = PageId(1L)
        val page2Id = PageId(2L)

        // Completely fill page 1 (9 cells)
        val fullPage1Items = (0 until 9).map { idx ->
            WorkspaceItem.App(
                id = ItemId(100L + idx),
                placement = LeafPlacement.Desktop(page1Id, idx % 3, idx / 3),
                component = ComponentKey("pkg.p1.$idx", "Main", 0L),
            )
        }
        val page2App = WorkspaceItem.App(
            id = ItemId(200L),
            placement = LeafPlacement.Desktop(page2Id, 0, 0),
            component = ComponentKey("pkg.p2.0", "Main", 0L),
        )

        val fullSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page1Id, 0, fullPage1Items),
                WorkspacePage(page2Id, 1, listOf(page2App)),
            ),
            dockItems = emptyList(),
            gridSpec = spec,
        )

        assertNull(WorkspaceRepositoryImpl.relocatePageForDeletion(fullSnapshot, page2Id, spec))
    }

    @Test
    fun `relocatePageForDeletion relocates WidgetStack and preserves page 0 top row when Smart Glance enabled`() {
        val spec = GridSpec(columns = 4, rows = 5, dockSlots = 4)
        val page1Id = PageId(1L)
        val page2Id = PageId(2L)

        val childW = WorkspaceItem.Widget(
            id = ItemId(51L),
            pageId = page2Id,
            cellX = 0,
            cellY = 0,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(701),
            provider = ComponentKey("pkg.w", "W", 0L),
        )
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(50L),
            pageId = page2Id,
            cellX = 0,
            cellY = 0,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(childW, childW.copy(id = ItemId(52L), appWidgetId = AppWidgetId(702))),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page1Id, 0, emptyList()),
                WorkspacePage(page2Id, 1, listOf(stack)),
            ),
            dockItems = emptyList(),
            gridSpec = spec,
        )

        val result = WorkspaceRepositoryImpl.relocatePageForDeletion(
            current = snapshot,
            pageId = page2Id,
            gridSpec = spec,
            reservePage0TopRow = true,
        )
        assertNotNull(result)
        assertEquals(1, result!!.pages.size)
        val relocated = result.pages[0].items.filterIsInstance<WorkspaceItem.WidgetStack>().single()
        assertEquals(page1Id, relocated.pageId)
        assertTrue(relocated.cellY >= 1)
        assertTrue(relocated.widgets.all { it.pageId == page1Id && it.cellX == relocated.cellX && it.cellY == relocated.cellY })
    }

    @Test
    fun `decodeSettingsResilient keeps valid settings when a single enum field has an unknown future value`() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
        }
        val corruptJson = """
            {
              "onboardingCompleted": true,
              "themeMode": "DARK",
              "wallpaperStyle": "FUTURE_UNKNOWN_WALLPAPER_2030",
              "gridPreset": "GRID_5X5",
              "dockSlots": 5
            }
        """.trimIndent()

        val decoded = LauncherSettingsRepositoryImpl.decodeSettingsResilient(corruptJson, json)
        assertTrue(decoded.onboardingCompleted)
        assertEquals(ThemeMode.DARK, decoded.themeMode)
        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, decoded.wallpaperStyle)
        assertEquals(GridPreset.GRID_5X5, decoded.gridPreset)
        assertEquals(5, decoded.dockSlots)
    }
}
