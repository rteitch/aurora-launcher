package app.aurora.launcher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSortEngineTest {

    private val page0Id = PageId(1L)
    private val page1Id = PageId(2L)
    private val spec4x6 = GridSpec(columns = 4, rows = 6, dockSlots = 4)

    private fun appItem(
        id: Long,
        pageId: PageId,
        cellX: Int,
        cellY: Int,
        pkg: String,
    ): WorkspaceItem.App = WorkspaceItem.App(
        id = ItemId(id),
        placement = LeafPlacement.Desktop(pageId, cellX, cellY),
        component = ComponentKey(pkg, "MainActivity", 0L),
    )

    private fun folderItem(
        id: Long,
        pageId: PageId,
        cellX: Int,
        cellY: Int,
        title: String,
    ): WorkspaceItem.Folder = WorkspaceItem.Folder(
        id = ItemId(id),
        placement = ContainerPlacement.Desktop(pageId, cellX, cellY),
        title = title,
        children = listOf(
            WorkspaceItem.App(
                id = ItemId(id * 100L + 1L),
                placement = LeafPlacement.InFolder(ItemId(id), 0),
                component = ComponentKey("pkg.child.$id.a", "Main", 0L),
            ),
            WorkspaceItem.App(
                id = ItemId(id * 100L + 2L),
                placement = LeafPlacement.InFolder(ItemId(id), 1),
                component = ComponentKey("pkg.child.$id.b", "Main", 0L),
            ),
        ),
    )

    private fun shortcutItem(
        id: Long,
        pageId: PageId,
        cellX: Int,
        cellY: Int,
        label: String,
    ): WorkspaceItem.PinnedShortcut = WorkspaceItem.PinnedShortcut(
        id = ItemId(id),
        placement = LeafPlacement.Desktop(pageId, cellX, cellY),
        shortcutId = "shortcut_$id",
        packageName = "pkg.shortcut.$id",
        userSerial = 0L,
        label = label,
    )

    private fun widgetItem(
        id: Long,
        pageId: PageId,
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
        appWidgetId: Int = id.toInt(),
    ): WorkspaceItem.Widget = WorkspaceItem.Widget(
        id = ItemId(id),
        pageId = pageId,
        cellX = cellX,
        cellY = cellY,
        spanX = spanX,
        spanY = spanY,
        appWidgetId = AppWidgetId(appWidgetId),
        provider = ComponentKey("pkg.widget.$id", "WidgetProvider", 0L),
        label = "Widget $id",
    )

    private fun coordsById(page: WorkspacePage): Map<ItemId, Pair<Int, Int>> =
        page.items.associate { item ->
            val bounds = GridOccupancyEngine.itemDesktopBounds(item)!!
            item.id to (bounds.first to bounds.second)
        }

    @Test
    fun `NAME_ASC sorts apps, folders, and shortcuts case-insensitively with fallbacks and ItemId tie-breaker`() {
        val appZ = appItem(10L, page0Id, 0, 0, "com.example.zebra")
        val appA2 = appItem(20L, page0Id, 1, 0, "com.example.alphaTwo")
        val appA1 = appItem(5L, page0Id, 2, 0, "com.example.alphaOne")
        val folderTools = folderItem(30L, page0Id, 3, 0, "Tools")
        val shortcutChat = shortcutItem(40L, page0Id, 0, 1, "Chat")
        val appPkgFallback = appItem(50L, page0Id, 1, 1, "com.vendor.notes")

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = page0Id,
                    position = 0,
                    items = listOf(appZ, appA2, appA1, folderTools, shortcutChat, appPkgFallback),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sorted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(
                appZ.id to "Zebra",
                appA2.id to "alpha",
                appA1.id to "  Alpha  ",
                appPkgFallback.id to "   ",
            ),
            reservePage0TopRow = false,
        )

        val coords = coordsById(sorted.pages.single())
        assertEquals(0 to 0, coords[appA1.id])
        assertEquals(1 to 0, coords[appA2.id])
        assertEquals(2 to 0, coords[shortcutChat.id])
        assertEquals(3 to 0, coords[appPkgFallback.id])
        assertEquals(0 to 1, coords[folderTools.id])
        assertEquals(1 to 1, coords[appZ.id])
    }

    @Test
    fun `NAME_DESC reverses alphabetical order while keeping ascending ItemId tie-breaker`() {
        val appAlpha1 = appItem(10L, page0Id, 0, 0, "com.example.a1")
        val appAlpha2 = appItem(20L, page0Id, 1, 0, "com.example.a2")
        val appMiddle = appItem(30L, page0Id, 2, 0, "com.example.mid")
        val appZebra = appItem(40L, page0Id, 3, 0, "com.example.z")

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = page0Id,
                    position = 0,
                    items = listOf(appAlpha1, appAlpha2, appMiddle, appZebra),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sorted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0Id,
            order = PageSortOrder.NAME_DESC,
            labelByItemId = mapOf(
                appAlpha1.id to "Alpha",
                appAlpha2.id to "alpha",
                appMiddle.id to "Middle",
                appZebra.id to "Zebra",
            ),
        )

        val coords = coordsById(sorted.pages.single())
        assertEquals(0 to 0, coords[appZebra.id])
        assertEquals(1 to 0, coords[appMiddle.id])
        assertEquals(2 to 0, coords[appAlpha1.id])
        assertEquals(3 to 0, coords[appAlpha2.id])
    }

    @Test
    fun `CATEGORY groups folders first, then app categories alphabetically, then uncategorized items`() {
        val uncatApp = appItem(1L, page0Id, 0, 0, "com.example.uncat")
        val blankCatApp = appItem(2L, page0Id, 1, 0, "com.example.blank")
        val socialZ = appItem(3L, page0Id, 2, 0, "com.example.zchat")
        val socialA = appItem(4L, page0Id, 3, 0, "com.example.achat")
        val gamesApp = appItem(5L, page0Id, 0, 1, "com.example.chess")
        val folderWork = folderItem(6L, page0Id, 1, 1, "Work")
        val folderMedia = folderItem(7L, page0Id, 2, 1, "Media")

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = page0Id,
                    position = 0,
                    items = listOf(uncatApp, blankCatApp, socialZ, socialA, gamesApp, folderWork, folderMedia),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sorted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0Id,
            order = PageSortOrder.CATEGORY,
            labelByItemId = mapOf(
                uncatApp.id to "Alpha Uncat",
                blankCatApp.id to "Beta Blank",
                socialZ.id to "ZChat",
                socialA.id to "AChat",
                gamesApp.id to "Chess",
            ),
            categoryByItemId = mapOf(
                blankCatApp.id to "   ",
                socialZ.id to "Social",
                socialA.id to "social",
                gamesApp.id to "Games",
            ),
        )

        val coords = coordsById(sorted.pages.single())
        assertEquals(0 to 0, coords[folderMedia.id])
        assertEquals(1 to 0, coords[folderWork.id])
        assertEquals(2 to 0, coords[gamesApp.id])
        assertEquals(3 to 0, coords[socialA.id])
        assertEquals(0 to 1, coords[socialZ.id])
        assertEquals(1 to 1, coords[uncatApp.id])
        assertEquals(2 to 1, coords[blankCatApp.id])
    }

    @Test
    fun `COMPACT_GAPS closes empty spaces while preserving current visual row-major order`() {
        val firstVisual = appItem(100L, page0Id, 2, 0, "com.example.zebra")
        val secondVisual = appItem(50L, page0Id, 3, 1, "com.example.alpha")
        val thirdVisual = appItem(10L, page0Id, 1, 3, "com.example.middle")

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = page0Id,
                    position = 0,
                    items = listOf(thirdVisual, secondVisual, firstVisual),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val compacted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0Id,
            order = PageSortOrder.COMPACT_GAPS,
            labelByItemId = mapOf(
                firstVisual.id to "Zebra",
                secondVisual.id to "Alpha",
                thirdVisual.id to "Middle",
            ),
        )

        val coords = coordsById(compacted.pages.single())
        assertEquals(0 to 0, coords[firstVisual.id])
        assertEquals(1 to 0, coords[secondVisual.id])
        assertEquals(2 to 0, coords[thirdVisual.id])
    }

    @Test
    fun `widgets and widget stacks remain anchored while 1x1 items flow cleanly around them`() {
        val anchoredWidget = widgetItem(id = 100L, pageId = page0Id, cellX = 0, cellY = 0, spanX = 2, spanY = 2)
        val stackChildA = widgetItem(id = 201L, pageId = page0Id, cellX = 2, cellY = 1, spanX = 2, spanY = 1, appWidgetId = 201)
        val stackChildB = widgetItem(id = 202L, pageId = page0Id, cellX = 2, cellY = 1, spanX = 2, spanY = 1, appWidgetId = 202)
        val anchoredStack = WorkspaceItem.WidgetStack(
            id = ItemId(200L),
            pageId = page0Id,
            cellX = 2,
            cellY = 1,
            spanX = 2,
            spanY = 1,
            activeIndex = 0,
            widgets = listOf(stackChildA, stackChildB),
        )

        val appCharlie = appItem(3L, page0Id, 3, 5, "com.example.charlie")
        val appAlpha = appItem(1L, page0Id, 2, 5, "com.example.alpha")
        val appBravo = appItem(2L, page0Id, 1, 5, "com.example.bravo")
        val appDelta = appItem(4L, page0Id, 0, 5, "com.example.delta")

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(
                    id = page0Id,
                    position = 0,
                    items = listOf(appCharlie, anchoredWidget, appAlpha, anchoredStack, appBravo, appDelta),
                ),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sorted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(
                appAlpha.id to "Alpha",
                appBravo.id to "Bravo",
                appCharlie.id to "Charlie",
                appDelta.id to "Delta",
            ),
        )

        val page = sorted.pages.single()
        val keptWidget = page.items.filterIsInstance<WorkspaceItem.Widget>().single()
        val keptStack = page.items.filterIsInstance<WorkspaceItem.WidgetStack>().single()
        assertEquals(anchoredWidget, keptWidget)
        assertEquals(anchoredStack, keptStack)

        val coords = coordsById(page)
        assertEquals(2 to 0, coords[appAlpha.id])
        assertEquals(3 to 0, coords[appBravo.id])
        assertEquals(0 to 2, coords[appCharlie.id])
        assertEquals(1 to 2, coords[appDelta.id])
    }

    @Test
    fun `reservePage0TopRow is respected on page 0, ignored on other pages, and falls back to row 0 without item loss`() {
        val page0AppB = appItem(1L, page0Id, 0, 0, "com.example.bravo")
        val page0AppA = appItem(2L, page0Id, 1, 0, "com.example.alpha")
        val page1AppB = appItem(3L, page1Id, 2, 2, "com.example.bravo")
        val page1AppA = appItem(4L, page1Id, 3, 2, "com.example.alpha")

        val multiPageSnapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page0Id, 0, listOf(page0AppB, page0AppA)),
                WorkspacePage(page1Id, 1, listOf(page1AppB, page1AppA)),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sortedPage0 = GridOccupancyEngine.sortPageItems(
            snapshot = multiPageSnapshot,
            pageId = page0Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(
                page0AppA.id to "Alpha",
                page0AppB.id to "Bravo",
            ),
            reservePage0TopRow = true,
        )
        val p0Coords = coordsById(sortedPage0.pages[0])
        assertEquals(0 to 1, p0Coords[page0AppA.id])
        assertEquals(1 to 1, p0Coords[page0AppB.id])

        val sortedPage1 = GridOccupancyEngine.sortPageItems(
            snapshot = multiPageSnapshot,
            pageId = page1Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(
                page1AppA.id to "Alpha",
                page1AppB.id to "Bravo",
            ),
            reservePage0TopRow = true,
        )
        val p1Coords = coordsById(sortedPage1.pages[1])
        assertEquals(0 to 0, p1Coords[page1AppA.id])
        assertEquals(1 to 0, p1Coords[page1AppB.id])

        // Full 3x3 page (6 slots in rows 1..2, 8 movable items) must spill safely into row 0 with zero item loss
        val spec3x3 = GridSpec(columns = 3, rows = 3, dockSlots = 4)
        val names = listOf("Hotel", "Golf", "Foxtrot", "Echo", "Delta", "Charlie", "Bravo", "Alpha")
        val denseItems = names.mapIndexed { idx, name ->
            appItem(
                id = 500L + idx,
                pageId = page0Id,
                cellX = idx % 3,
                cellY = idx / 3,
                pkg = "com.example.${name.lowercase()}",
            )
        }
        val labels = denseItems.zip(names).associate { (item, name) -> item.id to name }
        val denseSnapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(page0Id, 0, denseItems)),
            dockItems = emptyList(),
            gridSpec = spec3x3,
        )

        val sortedDense = GridOccupancyEngine.sortPageItems(
            snapshot = denseSnapshot,
            pageId = page0Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = labels,
            reservePage0TopRow = true,
        )
        val denseResultPage = sortedDense.pages.single()
        assertEquals(8, denseResultPage.items.size)
        val denseCoords = coordsById(denseResultPage)
        assertEquals(8, denseCoords.values.toSet().size)
        // Alpha..Foxtrot occupy rows 1..2; Golf and Hotel fall back cleanly to row 0
        assertEquals(0 to 1, denseCoords[denseItems[7].id]) // Alpha
        assertEquals(2 to 2, denseCoords[denseItems[2].id]) // Foxtrot
        assertEquals(0 to 0, denseCoords[denseItems[1].id]) // Golf
        assertEquals(1 to 0, denseCoords[denseItems[0].id]) // Hotel
    }

    @Test
    fun `sorting one page leaves other pages and dock completely untouched`() {
        val page0Z = appItem(1L, page0Id, 0, 0, "com.example.z")
        val page0A = appItem(2L, page0Id, 1, 0, "com.example.a")
        val page1Item1 = appItem(3L, page1Id, 3, 4, "com.example.p2z")
        val page1Item2 = appItem(4L, page1Id, 1, 2, "com.example.p2a")
        val dock0 = WorkspaceItem.App(
            id = ItemId(10L),
            placement = LeafPlacement.Dock(0),
            component = ComponentKey("com.example.dock.z", "Main", 0L),
        )
        val dock1 = WorkspaceItem.App(
            id = ItemId(11L),
            placement = LeafPlacement.Dock(1),
            component = ComponentKey("com.example.dock.a", "Main", 0L),
        )

        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page0Id, 0, listOf(page0Z, page0A)),
                WorkspacePage(page1Id, 1, listOf(page1Item1, page1Item2)),
            ),
            dockItems = listOf(dock0, dock1),
            gridSpec = spec4x6,
        )

        val sorted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(page0Z.id to "Zebra", page0A.id to "Alpha"),
        )

        assertEquals(snapshot.pages[1], sorted.pages[1])
        assertEquals(snapshot.dockItems, sorted.dockItems)
        val p0Coords = coordsById(sorted.pages[0])
        assertEquals(0 to 0, p0Coords[page0A.id])
        assertEquals(1 to 0, p0Coords[page0Z.id])
    }

    @Test
    fun `idempotent sort, widget-only page, and unknown pageId return original snapshot unchanged`() {
        val appA = appItem(1L, page0Id, 0, 0, "com.example.a")
        val widget = widgetItem(id = 50L, pageId = page0Id, cellX = 2, cellY = 0, spanX = 2, spanY = 2)
        val appB = appItem(2L, page0Id, 1, 0, "com.example.b")

        val alreadySorted = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page0Id, 0, listOf(appA, widget, appB)),
                WorkspacePage(page1Id, 1, listOf(widgetItem(id = 60L, pageId = page1Id, cellX = 0, cellY = 0, spanX = 2, spanY = 2))),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sameAfterSort = GridOccupancyEngine.sortPageItems(
            snapshot = alreadySorted,
            pageId = page0Id,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(appA.id to "Alpha", appB.id to "Bravo"),
        )
        assertSame(alreadySorted, sameAfterSort)

        val sameWidgetOnly = GridOccupancyEngine.sortPageItems(
            snapshot = alreadySorted,
            pageId = page1Id,
            order = PageSortOrder.NAME_ASC,
        )
        assertSame(alreadySorted, sameWidgetOnly)

        val sameUnknownPage = GridOccupancyEngine.sortPageItems(
            snapshot = alreadySorted,
            pageId = PageId(999L),
            order = PageSortOrder.NAME_ASC,
        )
        assertSame(alreadySorted, sameUnknownPage)
        assertTrue(sameAfterSort.pages[0].items.size == 3)
    }
}
