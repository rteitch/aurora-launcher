package app.aurora.launcher.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class Wave1ACoreModelRemediationTest {

    private val page0 = PageId(1L)
    private val page1 = PageId(2L)
    private val spec4x6 = GridSpec(columns = 4, rows = 6, dockSlots = 4)

    @Test
    fun `sortPageItems never creates duplicate cell coordinates when page has more items than grid capacity`() {
        // Simulate a 3x3 grid (9 cells) containing an anchored 2x2 widget (4 cells) + 6 apps (10 cells needed).
        val smallSpec = GridSpec(columns = 3, rows = 3, dockSlots = 4)
        val widget = WorkspaceItem.Widget(
            id = ItemId(100L),
            pageId = page0,
            cellX = 0,
            cellY = 0,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(50),
            provider = ComponentKey("pkg.clock", "Clock", 0L),
        )
        val apps = listOf(
            WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(page0, 2, 0), ComponentKey("pkg.z", "Main", 0L)),
            WorkspaceItem.App(ItemId(2L), LeafPlacement.Desktop(page0, 2, 1), ComponentKey("pkg.y", "Main", 0L)),
            WorkspaceItem.App(ItemId(3L), LeafPlacement.Desktop(page0, 0, 2), ComponentKey("pkg.x", "Main", 0L)),
            WorkspaceItem.App(ItemId(4L), LeafPlacement.Desktop(page0, 1, 2), ComponentKey("pkg.w", "Main", 0L)),
            WorkspaceItem.App(ItemId(5L), LeafPlacement.Desktop(page0, 2, 2), ComponentKey("pkg.v", "Main", 0L)),
            // 6th app sitting out-of-bounds from a wider grid before reflow
            WorkspaceItem.App(ItemId(6L), LeafPlacement.Desktop(page0, 3, 0), ComponentKey("pkg.a", "Main", 0L)),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(page0, 0, listOf(widget) + apps)),
            dockItems = emptyList(),
            gridSpec = smallSpec,
        )

        val result = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page0,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(
                ItemId(1L) to "Zebra",
                ItemId(2L) to "Yankee",
                ItemId(3L) to "Xray",
                ItemId(4L) to "Whiskey",
                ItemId(5L) to "Victor",
                ItemId(6L) to "Alpha",
            ),
            reservePage0TopRow = false,
        )

        // Must safely keep original valid placements without creating any duplicate (cellX, cellY)
        assertSame(snapshot, result)
        val allCoords = result.pages.single().items.map {
            val b = GridOccupancyEngine.itemDesktopBounds(it)!!
            b.first to b.second
        }
        assertEquals(allCoords.size, allCoords.toSet().size)
    }

    @Test
    fun `sortPageItems and packWorkspace respect smartHeaderPageId when page 0 is hidden`() {
        val p0App = WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(page0, 0, 0), ComponentKey("pkg.p0", "Main", 0L))
        val p1AppZ = WorkspaceItem.App(ItemId(2L), LeafPlacement.Desktop(page1, 0, 0), ComponentKey("pkg.z", "Main", 0L))
        val p1AppA = WorkspaceItem.App(ItemId(3L), LeafPlacement.Desktop(page1, 1, 0), ComponentKey("pkg.a", "Main", 0L))
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page0, 0, listOf(p0App)),
                WorkspacePage(page1, 1, listOf(p1AppZ, p1AppA)),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val sorted = GridOccupancyEngine.sortPageItems(
            snapshot = snapshot,
            pageId = page1,
            order = PageSortOrder.NAME_ASC,
            labelByItemId = mapOf(p1AppZ.id to "Zebra", p1AppA.id to "Alpha"),
            reservePage0TopRow = true,
            smartHeaderPageId = page1,
        )
        val p1Coords = sorted.pages[1].items.associate {
            val b = GridOccupancyEngine.itemDesktopBounds(it)!!
            it.id to (b.first to b.second)
        }
        assertEquals(0 to 1, p1Coords[p1AppA.id])
        assertEquals(1 to 1, p1Coords[p1AppZ.id])
    }

    @Test
    fun `resolveDrop rejects row-0 desktop drop when Smart Glance reserves top row`() {
        val app = WorkspaceItem.App(ItemId(1L), LeafPlacement.Desktop(page0, 0, 2), ComponentKey("pkg.a", "Main", 0L))
        val page1App = WorkspaceItem.App(ItemId(2L), LeafPlacement.Desktop(page1, 0, 2), ComponentKey("pkg.b", "Main", 0L))
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(page0, 0, listOf(app)),
                WorkspacePage(page1, 1, listOf(page1App)),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val rejectedRow0 = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = app.id,
            target = DropTarget.DesktopCell(page0, 1, 0),
            reservePage0TopRow = true,
        )
        assertTrue(rejectedRow0 is DropResolution.Reject)

        // Non-Smart-Glance page still permits row 0
        val allowedPage1Row0 = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = page1App.id,
            target = DropTarget.DesktopCell(page1, 1, 0),
            reservePage0TopRow = true,
        )
        assertEquals(DropResolution.MoveToDesktop(page1App.id, page1, 1, 0), allowedPage1Row0)

        // Explicit smartHeaderPageId shifts row-0 protection to page1 (when page0 is hidden)
        val rejectedPage1AsSmartHeader = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = page1App.id,
            target = DropTarget.DesktopCell(page1, 1, 0),
            reservePage0TopRow = true,
            smartHeaderPageId = page1,
        )
        assertTrue(rejectedPage1AsSmartHeader is DropResolution.Reject)
    }

    @Test
    fun `resolveDrop returns SwapDesktopAndDock when dragging Desktop 1x1 item onto full Dock`() {
        val desktopApp = WorkspaceItem.App(
            id = ItemId(10L),
            placement = LeafPlacement.Desktop(page0, 2, 3),
            component = ComponentKey("pkg.desk", "Main", 0L),
        )
        val folderChild = WorkspaceItem.App(
            id = ItemId(21L),
            placement = LeafPlacement.InFolder(ItemId(20L), 0),
            component = ComponentKey("pkg.child", "Main", 0L),
        )
        val folder = WorkspaceItem.Folder(
            id = ItemId(20L),
            placement = ContainerPlacement.Desktop(page0, 1, 2),
            title = "Tools",
            children = listOf(
                folderChild,
                WorkspaceItem.App(ItemId(22L), LeafPlacement.InFolder(ItemId(20L), 1), ComponentKey("pkg.c2", "Main", 0L)),
            ),
        )
        val fullDock = (0 until 4).map { rank ->
            WorkspaceItem.App(
                id = ItemId(100L + rank),
                placement = LeafPlacement.Dock(rank),
                component = ComponentKey("pkg.dock$rank", "Main", 0L),
            )
        }
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(page0, 0, listOf(desktopApp, folder))),
            dockItems = fullDock,
            gridSpec = spec4x6,
        )

        val resolution = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = desktopApp.id,
            target = DropTarget.DockSlot(rank = 2),
        )
        assertEquals(
            DropResolution.SwapDesktopAndDock(
                draggedItemId = desktopApp.id,
                targetDockRank = 2,
                displacedDockItemId = ItemId(102L),
                displacedPageId = page0,
                displacedCellX = 2,
                displacedCellY = 3,
            ),
            resolution,
        )

        // Desktop Folder can also swap cleanly with full Dock
        val folderSwap = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = folder.id,
            target = DropTarget.DockSlot(rank = 0),
        )
        assertEquals(
            DropResolution.SwapDesktopAndDock(
                draggedItemId = folder.id,
                targetDockRank = 0,
                displacedDockItemId = ItemId(100L),
                displacedPageId = page0,
                displacedCellX = 1,
                displacedCellY = 2,
            ),
            folderSwap,
        )

        // Item dragged from inside a folder has no desktop cell to place displaced dock item -> reject
        val childReject = GridOccupancyEngine.resolveDrop(
            snapshot = snapshot,
            draggedItemId = folderChild.id,
            target = DropTarget.DockSlot(rank = 1),
        )
        assertTrue(childReject is DropResolution.Reject)
    }

    @Test
    fun `intersectWidgetStackResizeBounds intersects child min and max spans clamped to gridSpec`() {
        val clock = WorkspaceItem.Widget(
            id = ItemId(1L),
            pageId = page0,
            cellX = 0,
            cellY = 1,
            spanX = 4,
            spanY = 2,
            appWidgetId = AppWidgetId(-1000),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_CLOCK),
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 2,
        )
        val appSuggestions = WorkspaceItem.Widget(
            id = ItemId(2L),
            pageId = page0,
            cellX = 0,
            cellY = 1,
            spanX = 4,
            spanY = 2,
            appWidgetId = AppWidgetId(-1001),
            provider = AuroraBuiltInWidget.providerFor(BuiltInWidgetKind.IOS_APP_SUGGESTIONS),
            minSpanX = 4,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 4,
        )

        val (widthRange, heightRange) = GridOccupancyEngine.intersectWidgetStackResizeBounds(
            widgets = listOf(clock, appSuggestions),
            gridSpec = spec4x6,
        )
        assertEquals(4..4, widthRange)
        assertEquals(2..2, heightRange)

        // Disjoint bounds collapse safely to non-empty anchor range rather than throwing
        val wideOnly = clock.copy(minSpanX = 3, maxSpanX = 4, spanX = 3)
        val narrowOnly = appSuggestions.copy(minSpanX = 1, maxSpanX = 2, spanX = 2)
        val (disjointW, disjointH) = GridOccupancyEngine.intersectWidgetStackResizeBounds(
            widgets = listOf(wideOnly, narrowOnly),
            gridSpec = spec4x6,
        )
        assertEquals(3..3, disjointW)
        assertEquals(2..2, disjointH)
    }

    @Test
    fun `PhotoWidgetConfig updatedAtEpochMs defaults to 0L and distinguishes photo replacements`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<PhotoWidgetConfig>("""{"imagePath":"/a.jpg","caption":"Trip"}""")
        assertEquals(0L, legacy.updatedAtEpochMs)

        val first = PhotoWidgetConfig(imagePath = "/files/widget_photos/p1.jpg", caption = "Trip", updatedAtEpochMs = 100L)
        val replaced = first.copy(updatedAtEpochMs = 200L)
        assertNotEquals(first, replaced)
        assertEquals(replaced, json.decodeFromString<PhotoWidgetConfig>(json.encodeToString(replaced)))
    }

    @Test
    fun `AppLibraryClassifier prioritizes exactPackageMap over systemCategory, uses token checks, and normalizes non-ASCII initials`() {
        // exactPackageMap overrides Android's CATEGORY_PRODUCTIVITY for Chrome, Files, Clock, Calculator
        assertEquals(
            LibraryGroup.UTILITIES,
            AppLibraryClassifier.classify("com.android.chrome", systemCategory = AppLibraryClassifier.CATEGORY_PRODUCTIVITY),
        )
        assertEquals(
            LibraryGroup.UTILITIES,
            AppLibraryClassifier.classify("com.google.android.apps.nbu.files", systemCategory = AppLibraryClassifier.CATEGORY_PRODUCTIVITY),
        )
        assertEquals(
            LibraryGroup.UTILITIES,
            AppLibraryClassifier.classify("com.google.android.deskclock", systemCategory = AppLibraryClassifier.CATEGORY_PRODUCTIVITY),
        )
        assertEquals(
            LibraryGroup.UTILITIES,
            AppLibraryClassifier.classify("com.google.android.calculator", systemCategory = AppLibraryClassifier.CATEGORY_PRODUCTIVITY),
        )

        // Token checks prevent *restore*, *firestore*, and *profile* misclassification
        assertEquals(LibraryGroup.OTHER, AppLibraryClassifier.classify("com.google.android.apps.restore"))
        assertEquals(LibraryGroup.OTHER, AppLibraryClassifier.classify("com.example.firestore"))
        assertEquals(LibraryGroup.OTHER, AppLibraryClassifier.classify("com.example.userprofile"))
        assertEquals(LibraryGroup.OTHER, AppLibraryClassifier.classify("com.example.profiler"))

        // True store/file tokens still classify accurately
        assertEquals(LibraryGroup.SHOPPING, AppLibraryClassifier.classify("com.brand.store"))
        assertEquals(LibraryGroup.SHOPPING, AppLibraryClassifier.classify("com.brand.online_store"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.vendor.filemanager"))
        assertEquals(LibraryGroup.UTILITIES, AppLibraryClassifier.classify("com.vendor.myfiles"))

        // Non-ASCII initials normalize cleanly to "#" for A-Z scrubber reachability
        assertEquals("#", AppLibraryClassifier.sectionInitial("微信", Locale.US))
        assertEquals("#", AppLibraryClassifier.sectionInitial("Телеграм", Locale.US))
        assertEquals("#", AppLibraryClassifier.sectionInitial("العربية", Locale.US))
        assertEquals("#", AppLibraryClassifier.sectionInitial("1Password", Locale.US))
        assertEquals("E", AppLibraryClassifier.sectionInitial("✨ École", Locale.FRENCH))
    }

    @Test
    fun `resolveDrop onto full DockSlot from reserved row 0 never places displaced dock item at cellY 0`() {
        val row0App = WorkspaceItem.App(
            id = ItemId(10L),
            placement = LeafPlacement.Desktop(page0, 0, 0),
            component = ComponentKey("pkg.row0", "Main", 0L),
        )
        val fullDock = (0 until 4).map { rank ->
            WorkspaceItem.App(
                id = ItemId(100L + rank),
                placement = LeafPlacement.Dock(rank),
                component = ComponentKey("pkg.dock$rank", "Main", 0L),
            )
        }
        val snapshotWithFreeSpace = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(page0, 0, listOf(row0App))),
            dockItems = fullDock,
            gridSpec = spec4x6,
        )

        val resolution = GridOccupancyEngine.resolveDrop(
            snapshot = snapshotWithFreeSpace,
            draggedItemId = row0App.id,
            target = DropTarget.DockSlot(rank = 1),
            reservePage0TopRow = true,
            smartHeaderPageId = page0,
        )
        assertTrue(
            "Expected SwapDesktopAndDock onto a non-reserved cell (>= row 1), got $resolution",
            resolution is DropResolution.SwapDesktopAndDock && resolution.displacedCellY >= 1,
        )

        // When no cell exists below row 0 on Smart Glance page, swapping a row-0 item into full dock must be rejected.
        val nonTopRowFillers = buildList {
            var nextId = 200L
            for (y in 1 until spec4x6.rows) {
                for (x in 0 until spec4x6.columns) {
                    add(
                        WorkspaceItem.App(
                            id = ItemId(nextId++),
                            placement = LeafPlacement.Desktop(page0, x, y),
                            component = ComponentKey("pkg.fill_$x.$y", "Main", 0L),
                        ),
                    )
                }
            }
        }
        val fullNonReservedSnapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(page0, 0, listOf(row0App) + nonTopRowFillers)),
            dockItems = fullDock,
            gridSpec = spec4x6,
        )
        val fullPageResolution = GridOccupancyEngine.resolveDrop(
            snapshot = fullNonReservedSnapshot,
            draggedItemId = row0App.id,
            target = DropTarget.DockSlot(rank = 1),
            reservePage0TopRow = true,
            smartHeaderPageId = page0,
        )
        assertTrue(
            "Expected DropResolution.Reject when Smart Glance page has no free cell outside reserved row 0, got $fullPageResolution",
            fullPageResolution is DropResolution.Reject,
        )
    }
}
