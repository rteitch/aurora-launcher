package app.aurora.launcher.core.model

sealed interface DropTarget {
    data class DesktopCell(
        val pageId: PageId,
        val cellX: Int,
        val cellY: Int,
    ) : DropTarget

    data class DockSlot(
        val rank: Int,
    ) : DropTarget

    data class HoverItem(
        val targetItemId: ItemId,
    ) : DropTarget
}

sealed interface DropResolution {
    data class MoveToDesktop(
        val itemId: ItemId,
        val pageId: PageId,
        val cellX: Int,
        val cellY: Int,
    ) : DropResolution

    data class MoveToDock(
        val itemId: ItemId,
        val rank: Int,
    ) : DropResolution

    data class CreateFolder(
        val draggedAppId: ItemId,
        val targetAppId: ItemId,
        val placement: ContainerPlacement,
        val defaultTitle: String,
    ) : DropResolution

    data class AddToFolder(
        val draggedAppId: ItemId,
        val folderId: ItemId,
    ) : DropResolution

    data class MergeIntoWidgetStack(
        val draggedWidgetId: ItemId,
        val targetItemId: ItemId,
    ) : DropResolution

    data class SwapItems(
        val movedItemId: ItemId,
        val movedPageId: PageId,
        val movedCellX: Int,
        val movedCellY: Int,
        val displacedItemId: ItemId,
        val displacedPageId: PageId,
        val displacedCellX: Int,
        val displacedCellY: Int,
    ) : DropResolution

    data class SwapDesktopAndDock(
        val draggedItemId: ItemId,
        val targetDockRank: Int,
        val displacedDockItemId: ItemId,
        val displacedPageId: PageId,
        val displacedCellX: Int,
        val displacedCellY: Int,
    ) : DropResolution

    data class Reject(
        val reason: String,
    ) : DropResolution
}

enum class PageSortOrder {
    NAME_ASC,
    NAME_DESC,
    CATEGORY,
    COMPACT_GAPS,
}

object GridOccupancyEngine {
    const val MAX_PAGES: Int = 15
    const val ORPHAN_RETENTION_MS: Long = 7L * 24 * 60 * 60 * 1000

    fun buildOccupancyGrid(
        items: List<WorkspaceItem>,
        columns: Int,
        rows: Int,
        ignoreItemId: ItemId? = null,
    ): Array<Array<ItemId?>> {
        val grid = Array(rows) { arrayOfNulls<ItemId>(columns) }
        for (item in items) {
            if (item.id == ignoreItemId) continue
            val (cellX, cellY, spanX, spanY) = itemDesktopBounds(item) ?: continue
            for (dy in 0 until spanY) {
                for (dx in 0 until spanX) {
                    val x = cellX + dx
                    val y = cellY + dy
                    if (x in 0 until columns && y in 0 until rows) {
                        grid[y][x] = item.id
                    }
                }
            }
        }
        return grid
    }

    fun buildOccupancyBitmask(
        items: List<WorkspaceItem>,
        columns: Int,
        rows: Int,
        ignoreItemId: ItemId? = null,
    ): Long {
        if (columns * rows > 64) return 0L
        var mask = 0L
        for (item in items) {
            if (item.id == ignoreItemId) continue
            val (cellX, cellY, spanX, spanY) = itemDesktopBounds(item) ?: continue
            for (dy in 0 until spanY) {
                val y = cellY + dy
                if (y !in 0 until rows) continue
                for (dx in 0 until spanX) {
                    val x = cellX + dx
                    if (x in 0 until columns) {
                        mask = mask or (1L shl (y * columns + x))
                    }
                }
            }
        }
        return mask
    }

    fun canFit(
        items: List<WorkspaceItem>,
        columns: Int,
        rows: Int,
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
        ignoreItemId: ItemId? = null,
    ): Boolean {
        if (cellX < 0 || cellY < 0 || spanX <= 0 || spanY <= 0) return false
        if (cellX + spanX > columns || cellY + spanY > rows) return false
        if (columns * rows <= 64) {
            val occupiedMask = buildOccupancyBitmask(items, columns, rows, ignoreItemId)
            var targetMask = 0L
            for (dy in 0 until spanY) {
                val y = cellY + dy
                for (dx in 0 until spanX) {
                    val x = cellX + dx
                    targetMask = targetMask or (1L shl (y * columns + x))
                }
            }
            return (occupiedMask and targetMask) == 0L
        }
        val grid = buildOccupancyGrid(items, columns, rows, ignoreItemId)
        for (dy in 0 until spanY) {
            for (dx in 0 until spanX) {
                if (grid[cellY + dy][cellX + dx] != null) return false
            }
        }
        return true
    }

    fun findFirstFreeSpan(
        items: List<WorkspaceItem>,
        columns: Int,
        rows: Int,
        spanX: Int,
        spanY: Int,
        ignoreItemId: ItemId? = null,
        minRow: Int = 0,
    ): Pair<Int, Int>? {
        val startRow = minRow.coerceAtLeast(0)
        if (spanX > columns || spanY > rows || startRow > rows - spanY) return null
        if (columns * rows <= 64) {
            val occupiedMask = buildOccupancyBitmask(items, columns, rows, ignoreItemId)
            for (y in startRow..(rows - spanY)) {
                for (x in 0..(columns - spanX)) {
                    var targetMask = 0L
                    for (dy in 0 until spanY) {
                        for (dx in 0 until spanX) {
                            targetMask = targetMask or (1L shl ((y + dy) * columns + (x + dx)))
                        }
                    }
                    if ((occupiedMask and targetMask) == 0L) {
                        return x to y
                    }
                }
            }
            return null
        }
        val grid = buildOccupancyGrid(items, columns, rows, ignoreItemId)
        for (y in startRow..(rows - spanY)) {
            for (x in 0..(columns - spanX)) {
                var free = true
                for (dy in 0 until spanY) {
                    for (dx in 0 until spanX) {
                        if (grid[y + dy][x + dx] != null) {
                            free = false
                            break
                        }
                    }
                    if (!free) break
                }
                if (free) return x to y
            }
        }
        return null
    }

    fun resolveDrop(
        snapshot: WorkspaceSnapshot,
        draggedItemId: ItemId,
        target: DropTarget,
        defaultFolderTitle: String = "Folder",
        reservePage0TopRow: Boolean = false,
        smartHeaderPageId: PageId? = null,
    ): DropResolution {
        val allItems = snapshot.pages.flatMap { it.items } +
            snapshot.dockItems +
            snapshot.pages.flatMap { it.items }.filterIsInstance<WorkspaceItem.Folder>().flatMap { it.children } +
            snapshot.dockItems.filterIsInstance<WorkspaceItem.Folder>().flatMap { it.children }
        val dragged = allItems.firstOrNull { it.id == draggedItemId }
            ?: return DropResolution.Reject("Dragged item no longer exists")

        return when (target) {
            is DropTarget.DesktopCell -> {
                val page = snapshot.pages.firstOrNull { it.id == target.pageId }
                    ?: return DropResolution.Reject("Target page missing")
                val isSmartHeaderPage = if (smartHeaderPageId != null) {
                    page.id == smartHeaderPageId
                } else {
                    page.position == 0
                }
                val minRow = if (reservePage0TopRow && snapshot.gridSpec.rows > 1 && isSmartHeaderPage) 1 else 0
                if (minRow > 0 && target.cellY < minRow) {
                    return DropResolution.Reject("Top row is reserved for Smart Glance")
                }
                val (spanX, spanY) = itemSpan(dragged)
                if (canFit(page.items, snapshot.gridSpec.columns, snapshot.gridSpec.rows, target.cellX, target.cellY, spanX, spanY, dragged.id)) {
                    DropResolution.MoveToDesktop(dragged.id, page.id, target.cellX, target.cellY)
                } else if (spanX == 1 && spanY == 1) {
                    val colliding = page.items.firstOrNull { other ->
                        if (other.id == dragged.id) return@firstOrNull false
                        val bounds = itemDesktopBounds(other) ?: return@firstOrNull false
                        val (sx, sy) = itemSpan(other)
                        target.cellX in bounds.first until (bounds.first + sx) &&
                            target.cellY in bounds.second until (bounds.second + sy)
                    }
                    if (colliding != null && itemSpan(colliding) == (1 to 1)) {
                        val draggedOriginal = itemDesktopBounds(dragged)
                        val draggedPageId: PageId? = when (val p = (dragged as? WorkspaceItem.App)?.placement ?: (dragged as? WorkspaceItem.PinnedShortcut)?.placement) {
                            is LeafPlacement.Desktop -> p.pageId
                            else -> when (val cp = (dragged as? WorkspaceItem.Folder)?.placement) {
                                is ContainerPlacement.Desktop -> cp.pageId
                                else -> null
                            }
                        }
                        val draggedIsReservedTopRow = draggedOriginal != null && draggedPageId != null &&
                            isSmartHeaderReservedTopRow(
                                snapshot = snapshot,
                                pageId = draggedPageId,
                                cellY = draggedOriginal.second,
                                reservePage0TopRow = reservePage0TopRow,
                                smartHeaderPageId = smartHeaderPageId,
                            )
                        if (draggedOriginal != null && draggedPageId != null && !draggedIsReservedTopRow) {
                            DropResolution.SwapItems(
                                movedItemId = dragged.id,
                                movedPageId = page.id,
                                movedCellX = target.cellX,
                                movedCellY = target.cellY,
                                displacedItemId = colliding.id,
                                displacedPageId = draggedPageId,
                                displacedCellX = draggedOriginal.first,
                                displacedCellY = draggedOriginal.second,
                            )
                        } else {
                            val freeOnThisPage = findFirstFreeSpan(
                                items = page.items,
                                columns = snapshot.gridSpec.columns,
                                rows = snapshot.gridSpec.rows,
                                spanX = 1,
                                spanY = 1,
                                minRow = minRow,
                            )
                            if (freeOnThisPage != null) {
                                DropResolution.SwapItems(
                                    movedItemId = dragged.id,
                                    movedPageId = page.id,
                                    movedCellX = target.cellX,
                                    movedCellY = target.cellY,
                                    displacedItemId = colliding.id,
                                    displacedPageId = page.id,
                                    displacedCellX = freeOnThisPage.first,
                                    displacedCellY = freeOnThisPage.second,
                                )
                            } else {
                                DropResolution.Reject("Target cell range is occupied or out of bounds")
                            }
                        }
                    } else {
                        DropResolution.Reject("Target cell range is occupied or out of bounds")
                    }
                } else {
                    DropResolution.Reject("Target cell range is occupied or out of bounds")
                }
            }

            is DropTarget.DockSlot -> {
                if (dragged is WorkspaceItem.Widget || dragged is WorkspaceItem.WidgetStack) {
                    return DropResolution.Reject("Widgets cannot be placed inside the dock")
                }
                val alreadyInDock = snapshot.dockItems.any { it.id == dragged.id }
                if (!alreadyInDock && snapshot.dockItems.size >= snapshot.gridSpec.dockSlots) {
                    val sortedDock = snapshot.dockItems.sortedBy { dockRank(it) }
                    val draggedDesktop: Triple<PageId, Int, Int>? = when (dragged) {
                        is WorkspaceItem.App -> (dragged.placement as? LeafPlacement.Desktop)?.let { Triple(it.pageId, it.cellX, it.cellY) }
                        is WorkspaceItem.PinnedShortcut -> (dragged.placement as? LeafPlacement.Desktop)?.let { Triple(it.pageId, it.cellX, it.cellY) }
                        is WorkspaceItem.Folder -> (dragged.placement as? ContainerPlacement.Desktop)?.let { Triple(it.pageId, it.cellX, it.cellY) }
                        is WorkspaceItem.Widget, is WorkspaceItem.WidgetStack -> null
                    }
                    if (draggedDesktop != null && sortedDock.isNotEmpty()) {
                        val clampedRank = target.rank.coerceIn(0, sortedDock.lastIndex)
                        val displaced = sortedDock[clampedRank]
                        val (draggedPageId, draggedCellX, draggedCellY) = draggedDesktop
                        val displacedCoords: Pair<Int, Int>? = if (
                            isSmartHeaderReservedTopRow(
                                snapshot = snapshot,
                                pageId = draggedPageId,
                                cellY = draggedCellY,
                                reservePage0TopRow = reservePage0TopRow,
                                smartHeaderPageId = smartHeaderPageId,
                            )
                        ) {
                            val page = snapshot.pages.firstOrNull { it.id == draggedPageId }
                            if (page != null) {
                                findFirstFreeSpan(
                                    items = page.items,
                                    columns = snapshot.gridSpec.columns,
                                    rows = snapshot.gridSpec.rows,
                                    spanX = 1,
                                    spanY = 1,
                                    minRow = 1,
                                    ignoreItemId = dragged.id,
                                )
                            } else {
                                null
                            }
                        } else {
                            draggedCellX to draggedCellY
                        }
                        if (displacedCoords == null) {
                            DropResolution.Reject("No space below Smart Glance for displaced dock item")
                        } else {
                            DropResolution.SwapDesktopAndDock(
                                draggedItemId = dragged.id,
                                targetDockRank = clampedRank,
                                displacedDockItemId = displaced.id,
                                displacedPageId = draggedPageId,
                                displacedCellX = displacedCoords.first,
                                displacedCellY = displacedCoords.second,
                            )
                        }
                    } else {
                        DropResolution.Reject("Dock is at capacity")
                    }
                } else {
                    DropResolution.MoveToDock(dragged.id, target.rank.coerceIn(0, snapshot.gridSpec.dockSlots - 1))
                }
            }

            is DropTarget.HoverItem -> {
                if (target.targetItemId == dragged.id) {
                    return DropResolution.Reject("Cannot merge an item onto itself")
                }
                val targetItem = (snapshot.pages.flatMap { it.items } + snapshot.dockItems)
                    .firstOrNull { it.id == target.targetItemId }
                    ?: return DropResolution.Reject("Hover target not found")

                when {
                    dragged is WorkspaceItem.App && targetItem is WorkspaceItem.App -> {
                        val containerPlacement = when (val p = targetItem.placement) {
                            is LeafPlacement.Desktop -> ContainerPlacement.Desktop(p.pageId, p.cellX, p.cellY)
                            is LeafPlacement.Dock -> ContainerPlacement.Dock(p.rank)
                            is LeafPlacement.InFolder -> return DropResolution.Reject("Cannot nest folders")
                        }
                        DropResolution.CreateFolder(
                            draggedAppId = dragged.id,
                            targetAppId = targetItem.id,
                            placement = containerPlacement,
                            defaultTitle = defaultFolderTitle,
                        )
                    }

                    dragged is WorkspaceItem.App && targetItem is WorkspaceItem.Folder -> {
                        DropResolution.AddToFolder(dragged.id, targetItem.id)
                    }

                    dragged is WorkspaceItem.Widget && targetItem is WorkspaceItem.Widget -> {
                        if (dragged.spanX == targetItem.spanX && dragged.spanY == targetItem.spanY) {
                            DropResolution.MergeIntoWidgetStack(dragged.id, targetItem.id)
                        } else {
                            DropResolution.Reject("Widget stack requires matching grid dimensions")
                        }
                    }

                    dragged is WorkspaceItem.Widget && targetItem is WorkspaceItem.WidgetStack -> {
                        if (dragged.spanX == targetItem.spanX && dragged.spanY == targetItem.spanY) {
                            DropResolution.MergeIntoWidgetStack(dragged.id, targetItem.id)
                        } else {
                            DropResolution.Reject("Widget stack requires matching grid dimensions")
                        }
                    }

                    else -> DropResolution.Reject("Unsupported merge combination")
                }
            }
        }
    }

    /**
     * Enforces E17 (1-item folder/stack auto-dissolution) and optional E19 empty page pruning.
     * Intentional empty pages are preserved unless [pruneEmptyPages] is true, and non-empty pages
     * beyond [MAX_PAGES] are never silently discarded.
     */
    fun normalizeSnapshot(
        snapshot: WorkspaceSnapshot,
        pruneEmptyPages: Boolean = false,
    ): WorkspaceSnapshot {
        val normalizedDock = snapshot.dockItems
            .mapNotNull { normalizeContainerItem(it) }
            .sortedBy { dockRank(it) }
            .mapIndexed { idx, item -> rebindDockRank(item, idx) }

        val normalizedPages = snapshot.pages
            .sortedBy { it.position }
            .map { page ->
                page.copy(items = page.items.mapNotNull { normalizeContainerItem(it) })
            }
            .let { pages ->
                if (pruneEmptyPages) {
                    pages.filter { it.items.isNotEmpty() }
                } else {
                    pages
                }
            }

        val cappedPages = if (normalizedPages.size <= MAX_PAGES) {
            normalizedPages
        } else {
            val head = normalizedPages.take(MAX_PAGES)
            val nonEmptyTail = normalizedPages.drop(MAX_PAGES).filter { it.items.isNotEmpty() }
            head + nonEmptyTail
        }

        val finalPages = if (cappedPages.isEmpty()) {
            val fallbackId = snapshot.pages.firstOrNull()?.id ?: PageId(1L)
            listOf(WorkspacePage(id = fallbackId, position = 0, items = emptyList()))
        } else {
            cappedPages.mapIndexed { idx, page -> page.copy(position = idx) }
        }

        return snapshot.copy(
            pages = finalPages,
            dockItems = normalizedDock,
        )
    }

    /**
     * Deterministic row-major reflow when changing grid dimensions (E15, E16).
     * Clamps oversized widget spans and spills overflow items onto subsequent pages in stable order.
     */
    fun reflowWorkspace(
        snapshot: WorkspaceSnapshot,
        targetSpec: GridSpec,
        nextPageIdGenerator: (Int) -> PageId,
        reservePage0TopRow: Boolean = false,
    ): WorkspaceSnapshot {
        val orderedSourceItems = snapshot.pages
            .sortedBy { it.position }
            .flatMap { page ->
                page.items.sortedWith(
                    compareBy<WorkspaceItem>(
                        { itemDesktopBounds(it)?.second ?: 0 },
                        { itemDesktopBounds(it)?.first ?: 0 },
                        { it.id.value },
                    ),
                )
            }

        val existingPageIds = snapshot.pages.sortedBy { it.position }.map { it.id }
        val builtPages = mutableListOf<MutableList<WorkspaceItem>>()
        val pageIds = mutableListOf<PageId>()

        fun ensurePage(index: Int): Pair<PageId, MutableList<WorkspaceItem>> {
            while (builtPages.size <= index) {
                val id = existingPageIds.getOrElse(builtPages.size) { nextPageIdGenerator(builtPages.size) }
                pageIds.add(id)
                builtPages.add(mutableListOf())
            }
            return pageIds[index] to builtPages[index]
        }

        ensurePage(0)

        for (rawItem in orderedSourceItems) {
            val clamped = clampSpanToGrid(rawItem, targetSpec.columns, targetSpec.rows)
            val (spanX, spanY) = itemSpan(clamped)
            var placed = false
            var pageIdx = 0
            while (!placed && pageIdx < MAX_PAGES) {
                val (pageId, pageItems) = ensurePage(pageIdx)
                val minRow = if (pageIdx == 0 && reservePage0TopRow && targetSpec.rows > 1) 1 else 0
                val free = findFirstFreeSpan(
                    items = pageItems,
                    columns = targetSpec.columns,
                    rows = targetSpec.rows,
                    spanX = spanX,
                    spanY = spanY,
                    minRow = minRow,
                )
                if (free != null) {
                    pageItems.add(rebindDesktopPosition(clamped, pageId, free.first, free.second))
                    placed = true
                } else {
                    pageIdx++
                }
            }
        }

        // Spill excess dock items onto desktop if dockSlots shrank
        val keptDock = snapshot.dockItems
            .sortedBy { dockRank(it) }
            .take(targetSpec.dockSlots)
            .mapIndexed { idx, item -> rebindDockRank(item, idx) }

        val spilledDock = snapshot.dockItems
            .sortedBy { dockRank(it) }
            .drop(targetSpec.dockSlots)

        for (spilled in spilledDock) {
            var placed = false
            var pageIdx = 0
            while (!placed && pageIdx < MAX_PAGES) {
                val (pageId, pageItems) = ensurePage(pageIdx)
                val minRow = if (pageIdx == 0 && reservePage0TopRow && targetSpec.rows > 1) 1 else 0
                val free = findFirstFreeSpan(
                    items = pageItems,
                    columns = targetSpec.columns,
                    rows = targetSpec.rows,
                    spanX = 1,
                    spanY = 1,
                    minRow = minRow,
                )
                if (free != null) {
                    pageItems.add(rebindDesktopPosition(spilled, pageId, free.first, free.second))
                    placed = true
                } else {
                    pageIdx++
                }
            }
        }

        val resultPages = builtPages.mapIndexed { idx, items ->
            WorkspacePage(id = pageIds[idx], position = idx, items = items)
        }

        return normalizeSnapshot(
            snapshot = WorkspaceSnapshot(
                pages = resultPages,
                dockItems = keptDock,
                gridSpec = targetSpec,
            ),
            pruneEmptyPages = true,
        )
    }

    /**
     * Compacts all desktop items across pages in row-major continuous flow (iOS style).
     * Fills all empty gaps by shifting subsequent items forward and pruning trailing empty pages.
     */
    fun packWorkspace(
        snapshot: WorkspaceSnapshot,
        reservePage0TopRow: Boolean = false,
        nextPageIdGenerator: ((Int) -> PageId)? = null,
        smartHeaderPageId: PageId? = null,
    ): WorkspaceSnapshot {
        val targetSpec = snapshot.gridSpec
        val cols = targetSpec.columns
        val rows = targetSpec.rows

        val allDesktopItems = snapshot.pages
            .sortedBy { it.position }
            .flatMap { page ->
                page.items.sortedWith(
                    compareBy(
                        { itemDesktopBounds(it)?.second ?: 0 },
                        { itemDesktopBounds(it)?.first ?: 0 },
                        { it.id.value },
                    ),
                )
            }

        val existingPageIds = snapshot.pages.sortedBy { it.position }.map { it.id }
        val maxExistingId = existingPageIds.maxOfOrNull { it.value } ?: 0L
        val builtPages = mutableListOf<MutableList<WorkspaceItem>>()
        val pageIds = mutableListOf<PageId>()

        fun ensurePage(index: Int): Pair<PageId, MutableList<WorkspaceItem>> {
            while (builtPages.size <= index) {
                val id = existingPageIds.getOrElse(builtPages.size) {
                    nextPageIdGenerator?.invoke(builtPages.size)
                        ?: PageId(maxExistingId + builtPages.size + 1L)
                }
                pageIds.add(id)
                builtPages.add(mutableListOf())
            }
            return pageIds[index] to builtPages[index]
        }

        ensurePage(0)

        for (rawItem in allDesktopItems) {
            val clamped = clampSpanToGrid(rawItem, cols, rows)
            val (spanX, spanY) = itemSpan(clamped)
            var placed = false
            var pageIdx = 0
            while (!placed && pageIdx < MAX_PAGES) {
                val (pageId, pageItems) = ensurePage(pageIdx)
                val isSmartHeaderPage = if (smartHeaderPageId != null) {
                    pageId == smartHeaderPageId
                } else {
                    pageIdx == 0
                }
                val minRow = if (isSmartHeaderPage && reservePage0TopRow && rows > 1) 1 else 0
                val free = findFirstFreeSpan(
                    items = pageItems,
                    columns = cols,
                    rows = rows,
                    spanX = spanX,
                    spanY = spanY,
                    minRow = minRow,
                )
                if (free != null) {
                    pageItems.add(rebindDesktopPosition(clamped, pageId, free.first, free.second))
                    placed = true
                } else {
                    pageIdx++
                }
            }
        }

        val resultPages = builtPages.mapIndexed { idx, items ->
            WorkspacePage(id = pageIds[idx], position = idx, items = items)
        }

        return normalizeSnapshot(
            snapshot = snapshot.copy(
                pages = resultPages,
            ),
            pruneEmptyPages = true,
        )
    }

    private fun isSmartHeaderReservedTopRow(
        snapshot: WorkspaceSnapshot,
        pageId: PageId,
        cellY: Int,
        reservePage0TopRow: Boolean,
        smartHeaderPageId: PageId?,
    ): Boolean {
        if (!reservePage0TopRow || snapshot.gridSpec.rows <= 1 || cellY != 0) return false
        return if (smartHeaderPageId != null) {
            pageId == smartHeaderPageId
        } else {
            snapshot.pages.firstOrNull { it.id == pageId }?.position == 0
        }
    }

    /**
     * Shifts any items currently occupying row 0 on the active Smart Glance page down to free
     * cells (or subsequent pages) so the Smart Glance Header can be restored without colliding
     * with existing items.
     */
    fun shiftPage0TopRowDown(
        snapshot: WorkspaceSnapshot,
        nextPageIdGenerator: ((Int) -> PageId)? = null,
        smartHeaderPageId: PageId? = null,
    ): WorkspaceSnapshot {
        val orderedPages = snapshot.pages.sortedBy { it.position }
        val targetPageIdx = if (smartHeaderPageId != null) {
            orderedPages.indexOfFirst { it.id == smartHeaderPageId }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }
        val targetPage = orderedPages.getOrNull(targetPageIdx) ?: return snapshot
        val cols = snapshot.gridSpec.columns
        val rows = snapshot.gridSpec.rows
        if (rows <= 1) return snapshot

        val (topRowItems, keptTargetItems) = targetPage.items.partition { item ->
            val bounds = itemDesktopBounds(item)
            bounds != null && bounds.second == 0
        }
        if (topRowItems.isEmpty()) return snapshot

        val sortedDisplaced = topRowItems.sortedWith(
            compareBy<WorkspaceItem>(
                { itemDesktopBounds(it)?.first ?: 0 },
                { it.id.value },
            ),
        )

        val mutablePages = orderedPages.mapIndexed { idx, page ->
            val items = if (idx == targetPageIdx) keptTargetItems.toMutableList() else page.items.toMutableList()
            page.id to items
        }.toMutableList()
        val maxExistingId = orderedPages.maxOfOrNull { it.id.value } ?: 0L

        for (rawItem in sortedDisplaced) {
            val clamped = clampSpanToGrid(rawItem, cols, rows)
            val (spanX, spanY) = itemSpan(clamped)
            var placed = false

            // Prefer free cells below row 0 on the Smart Glance page, then other pages.
            val searchOrder = buildList {
                add(targetPageIdx)
                for (i in targetPageIdx + 1 until mutablePages.size) add(i)
                for (i in 0 until targetPageIdx) add(i)
            }
            for (pIdx in searchOrder) {
                val (pId, pItems) = mutablePages[pIdx]
                val minRow = if (pIdx == targetPageIdx) 1 else 0
                val free = findFirstFreeSpan(
                    items = pItems,
                    columns = cols,
                    rows = rows,
                    spanX = spanX,
                    spanY = spanY,
                    minRow = minRow,
                )
                if (free != null) {
                    pItems.add(rebindDesktopPosition(clamped, pId, free.first, free.second))
                    placed = true
                    break
                }
            }

            if (!placed && mutablePages.size < MAX_PAGES) {
                val newPageId = nextPageIdGenerator?.invoke(mutablePages.size)
                    ?: PageId(maxExistingId + mutablePages.size + 1L)
                val newItems = mutableListOf(rebindDesktopPosition(clamped, newPageId, 0, 0))
                mutablePages.add(newPageId to newItems)
                placed = true
            }

            // Never drop an item if already at MAX_PAGES with zero free slots anywhere.
            if (!placed) {
                mutablePages[targetPageIdx].second.add(rawItem)
            }
        }

        val updatedPages = mutablePages.mapIndexed { idx, (pId, items) ->
            WorkspacePage(id = pId, position = idx, items = items)
        }
        return normalizeSnapshot(
            snapshot = snapshot.copy(pages = updatedPages),
            pruneEmptyPages = false,
        )
    }

    /**
     * Reorders child widgets inside a [WorkspaceItem.WidgetStack], keeping the previously active
     * widget focused at its updated index. Returns [snapshot] unchanged if indices or stackId are invalid.
     */
    fun reorderWidgetStack(
        snapshot: WorkspaceSnapshot,
        stackId: ItemId,
        fromIndex: Int,
        toIndex: Int,
    ): WorkspaceSnapshot {
        if (fromIndex == toIndex) return snapshot
        var anyChanged = false
        val updatedPages = snapshot.pages.map { page ->
            var pageChanged = false
            val updatedItems = page.items.map { item ->
                if (item is WorkspaceItem.WidgetStack && item.id == stackId) {
                    if (fromIndex !in item.widgets.indices || toIndex !in item.widgets.indices) {
                        item
                    } else {
                        val activeWidgetId = item.widgets.getOrNull(item.activeIndex)?.id
                        val reordered = item.widgets.toMutableList()
                        val moved = reordered.removeAt(fromIndex)
                        reordered.add(toIndex, moved)
                        val nextActive = activeWidgetId?.let { id ->
                            reordered.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                        } ?: item.activeIndex.coerceIn(0, reordered.lastIndex)
                        pageChanged = true
                        anyChanged = true
                        item.copy(
                            widgets = reordered,
                            activeIndex = nextActive,
                        )
                    }
                } else {
                    item
                }
            }
            if (pageChanged) page.copy(items = updatedItems) else page
        }
        return if (anyChanged) snapshot.copy(pages = updatedPages) else snapshot
    }

    /**
     * Extracts [childWidgetId] from [stackId] and places it into the first free span on the stack's
     * current page, another existing page, or a newly created page (up to [MAX_PAGES]).
     * Automatically dissolves the stack into a standalone [WorkspaceItem.Widget] when only 1 child remains.
     * Returns `null` if the stack/child cannot be found or no free space exists anywhere.
     */
    fun unstackWidget(
        snapshot: WorkspaceSnapshot,
        stackId: ItemId,
        childWidgetId: ItemId,
        reservePage0TopRow: Boolean = false,
        nextPageIdGenerator: ((Int) -> PageId)? = null,
    ): WorkspaceSnapshot? {
        val orderedPages = snapshot.pages.sortedBy { it.position }
        val hostPage = orderedPages.firstOrNull { page ->
            page.items.any { it is WorkspaceItem.WidgetStack && it.id == stackId }
        } ?: return null
        val stack = hostPage.items.firstOrNull { it is WorkspaceItem.WidgetStack && it.id == stackId }
            as? WorkspaceItem.WidgetStack ?: return null
        val extracted = stack.widgets.firstOrNull { it.id == childWidgetId } ?: return null

        val cols = snapshot.gridSpec.columns
        val rows = snapshot.gridSpec.rows
        val spanX = stack.spanX.coerceIn(1, cols)
        val spanY = stack.spanY.coerceIn(1, rows)

        val activeWidgetId = stack.widgets.getOrNull(stack.activeIndex)?.id
        val remainingWidgets = stack.widgets.filterNot { it.id == childWidgetId }
        val replacementItem: WorkspaceItem? = when (remainingWidgets.size) {
            0 -> null
            1 -> remainingWidgets.first().copy(
                pageId = stack.pageId,
                cellX = stack.cellX,
                cellY = stack.cellY,
                spanX = spanX,
                spanY = spanY,
            )
            else -> {
                val nextActive = activeWidgetId?.let { id ->
                    remainingWidgets.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                } ?: stack.activeIndex.coerceIn(0, remainingWidgets.lastIndex)
                stack.copy(
                    spanX = spanX,
                    spanY = spanY,
                    activeIndex = nextActive,
                    widgets = remainingWidgets.map { it.copy(spanX = spanX, spanY = spanY) },
                )
            }
        }

        val pagesAfterRemoval = orderedPages.map { page ->
            if (page.id != hostPage.id) {
                page
            } else {
                val updatedItems = page.items.mapNotNull { item ->
                    if (item.id == stackId) replacementItem else item
                }
                page.copy(items = updatedItems)
            }
        }

        val searchOrder = buildList {
            pagesAfterRemoval.firstOrNull { it.id == hostPage.id }?.let { add(it) }
            pagesAfterRemoval.filter { it.id != hostPage.id }.forEach { add(it) }
        }

        for (candidate in searchOrder) {
            val minRow = if (candidate.position == 0 && reservePage0TopRow && rows > 1) 1 else 0
            val free = findFirstFreeSpan(
                items = candidate.items,
                columns = cols,
                rows = rows,
                spanX = spanX,
                spanY = spanY,
                minRow = minRow,
            )
            if (free != null) {
                val placedWidget = extracted.copy(
                    pageId = candidate.id,
                    cellX = free.first,
                    cellY = free.second,
                    spanX = spanX,
                    spanY = spanY,
                )
                val updatedPages = pagesAfterRemoval.map { page ->
                    if (page.id == candidate.id) page.copy(items = page.items + placedWidget) else page
                }
                return normalizeSnapshot(
                    snapshot = snapshot.copy(pages = updatedPages),
                    pruneEmptyPages = false,
                )
            }
        }

        if (pagesAfterRemoval.size >= MAX_PAGES) {
            return null
        }

        val maxExistingId = pagesAfterRemoval.maxOfOrNull { it.id.value } ?: 0L
        val newPageId = nextPageIdGenerator?.invoke(pagesAfterRemoval.size)
            ?: PageId(maxExistingId + 1L)
        val placedWidget = extracted.copy(
            pageId = newPageId,
            cellX = 0,
            cellY = 0,
            spanX = spanX,
            spanY = spanY,
        )
        val newPage = WorkspacePage(
            id = newPageId,
            position = pagesAfterRemoval.size,
            items = listOf(placedWidget),
        )
        return normalizeSnapshot(
            snapshot = snapshot.copy(pages = pagesAfterRemoval + newPage),
            pruneEmptyPages = false,
        )
    }

    /**
     * Moves [pageId] to [targetIndex] (clamped to `0..pages.lastIndex`) and reindexes each page's
     * position sequentially from `0` to `lastIndex`. Returns [snapshot] unchanged if the page does
     * not exist or is already at the clamped target index.
     */
    fun reorderPage(
        snapshot: WorkspaceSnapshot,
        pageId: PageId,
        targetIndex: Int,
    ): WorkspaceSnapshot {
        if (snapshot.pages.size <= 1) return snapshot
        val ordered = snapshot.pages.sortedBy { it.position }
        val currentIndex = ordered.indexOfFirst { it.id == pageId }
        if (currentIndex < 0) return snapshot
        val clampedTarget = targetIndex.coerceIn(0, ordered.lastIndex)
        if (currentIndex == clampedTarget) return snapshot
        val reordered = ordered.toMutableList()
        val moved = reordered.removeAt(currentIndex)
        reordered.add(clampedTarget, moved)
        val reindexed = reordered.mapIndexed { idx, page -> page.copy(position = idx) }
        return snapshot.copy(pages = reindexed)
    }

    fun intersectWidgetStackResizeBounds(
        widgets: List<WorkspaceItem.Widget>,
        gridSpec: GridSpec,
    ): Pair<IntRange, IntRange> {
        if (widgets.isEmpty()) {
            return (1..gridSpec.columns) to (1..gridSpec.rows)
        }
        var minW = 1
        var maxW = gridSpec.columns
        var minH = 1
        var maxH = gridSpec.rows
        for (widget in widgets) {
            val wMinX = widget.minSpanX.coerceIn(1, gridSpec.columns)
            val wMaxX = widget.maxSpanX.coerceIn(wMinX, gridSpec.columns)
            val wMinY = widget.minSpanY.coerceIn(1, gridSpec.rows)
            val wMaxY = widget.maxSpanY.coerceIn(wMinY, gridSpec.rows)
            if (wMinX > minW) minW = wMinX
            if (wMaxX < maxW) maxW = wMaxX
            if (wMinY > minH) minH = wMinY
            if (wMaxY < maxH) maxH = wMaxY
        }
        val widthRange = if (minW <= maxW) {
            minW..maxW
        } else {
            val anchor = widgets.first().spanX.coerceIn(1, gridSpec.columns)
            anchor..anchor
        }
        val heightRange = if (minH <= maxH) {
            minH..maxH
        } else {
            val anchor = widgets.first().spanY.coerceIn(1, gridSpec.rows)
            anchor..anchor
        }
        return widthRange to heightRange
    }

    /**
     * Sorts 1x1 movable items (apps, shortcuts, folders) on [pageId] according to [order] while
     * keeping all widgets and widget stacks anchored in place and leaving all other pages and the
     * dock untouched. Returns [snapshot] unchanged if no item's cell coordinates change.
     */
    fun sortPageItems(
        snapshot: WorkspaceSnapshot,
        pageId: PageId,
        order: PageSortOrder,
        labelByItemId: Map<ItemId, String> = emptyMap(),
        categoryByItemId: Map<ItemId, String> = emptyMap(),
        reservePage0TopRow: Boolean = false,
        smartHeaderPageId: PageId? = null,
    ): WorkspaceSnapshot {
        val targetPage = snapshot.pages.firstOrNull { it.id == pageId } ?: return snapshot
        val (anchored, movable) = targetPage.items.partition { item ->
            item is WorkspaceItem.Widget || item is WorkspaceItem.WidgetStack
        }
        if (movable.isEmpty()) return snapshot

        fun fallbackLabel(item: WorkspaceItem): String = when (item) {
            is WorkspaceItem.Folder -> item.title
            is WorkspaceItem.PinnedShortcut -> item.label
            is WorkspaceItem.App -> item.component.packageName.substringAfterLast('.')
            else -> ""
        }

        fun resolvedLabel(item: WorkspaceItem): String =
            labelByItemId[item.id]?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackLabel(item)

        val comparator: Comparator<WorkspaceItem> = when (order) {
            PageSortOrder.NAME_ASC -> {
                compareBy<WorkspaceItem, String>(String.CASE_INSENSITIVE_ORDER) { resolvedLabel(it) }
                    .thenBy { it.id.value }
            }
            PageSortOrder.NAME_DESC -> {
                compareByDescending<WorkspaceItem, String>(String.CASE_INSENSITIVE_ORDER) { resolvedLabel(it) }
                    .thenBy { it.id.value }
            }
            PageSortOrder.CATEGORY -> {
                compareBy<WorkspaceItem, String>(String.CASE_INSENSITIVE_ORDER) { item ->
                    categoryByItemId[item.id]?.trim()?.ifEmpty { "ZZZ" }
                        ?: if (item is WorkspaceItem.Folder) "0_FOLDERS" else "ZZZ"
                }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { resolvedLabel(it) }
                    .thenBy { it.id.value }
            }
            PageSortOrder.COMPACT_GAPS -> {
                compareBy<WorkspaceItem>(
                    { itemDesktopBounds(it)?.second ?: 0 },
                    { itemDesktopBounds(it)?.first ?: 0 },
                    { it.id.value },
                )
            }
        }

        val sortedMovable = movable.sortedWith(comparator)
        val cols = snapshot.gridSpec.columns
        val rows = snapshot.gridSpec.rows
        val isSmartHeaderPage = if (smartHeaderPageId != null) {
            targetPage.id == smartHeaderPageId
        } else {
            targetPage.position == 0
        }
        val startRow = if (isSmartHeaderPage && reservePage0TopRow && rows > 1) 1 else 0

        val placed = anchored.toMutableList()
        for (item in sortedMovable) {
            val free = findFirstFreeSpan(
                items = placed,
                columns = cols,
                rows = rows,
                spanX = 1,
                spanY = 1,
                minRow = startRow,
            ) ?: if (startRow > 0) {
                findFirstFreeSpan(
                    items = placed,
                    columns = cols,
                    rows = rows,
                    spanX = 1,
                    spanY = 1,
                    minRow = 0,
                )
            } else {
                null
            }
            if (free != null) {
                placed.add(rebindDesktopPosition(item, targetPage.id, free.first, free.second))
            } else {
                // Page has more items than available cells in gridSpec; never collide onto an occupied cell.
                return snapshot
            }
        }

        val originalCoordsById = targetPage.items.associate { item ->
            val bounds = itemDesktopBounds(item)
            item.id to bounds?.let { it.first to it.second }
        }
        val anyPositionChanged = placed.any { item ->
            val bounds = itemDesktopBounds(item)
            val nextCoords = bounds?.let { it.first to it.second }
            originalCoordsById[item.id] != nextCoords
        }
        if (!anyPositionChanged) return snapshot

        return snapshot.copy(
            pages = snapshot.pages.map { page ->
                if (page.id == pageId) page.copy(items = placed) else page
            },
        )
    }

    private fun normalizeContainerItem(item: WorkspaceItem): WorkspaceItem? = when (item) {
        is WorkspaceItem.Folder -> when (item.children.size) {
            0 -> null
            1 -> {
                val soleChild = item.children.first()
                val leafPlacement = when (val p = item.placement) {
                    is ContainerPlacement.Desktop -> LeafPlacement.Desktop(p.pageId, p.cellX, p.cellY)
                    is ContainerPlacement.Dock -> LeafPlacement.Dock(p.rank)
                }
                soleChild.copy(placement = leafPlacement)
            }
            else -> item.copy(
                children = item.children.mapIndexed { idx, app ->
                    app.copy(placement = LeafPlacement.InFolder(item.id, idx))
                },
            )
        }

        is WorkspaceItem.WidgetStack -> when (item.widgets.size) {
            0 -> null
            1 -> item.widgets.first().copy(
                pageId = item.pageId,
                cellX = item.cellX,
                cellY = item.cellY,
                spanX = item.spanX,
                spanY = item.spanY,
            )
            else -> item.copy(
                activeIndex = item.activeIndex.coerceIn(0, item.widgets.lastIndex),
            )
        }

        else -> item
    }

    private fun clampSpanToGrid(item: WorkspaceItem, columns: Int, rows: Int): WorkspaceItem = when (item) {
        is WorkspaceItem.Widget -> item.copy(
            spanX = item.spanX.coerceIn(1, columns),
            spanY = item.spanY.coerceIn(1, rows),
        )
        is WorkspaceItem.WidgetStack -> {
            val sx = item.spanX.coerceIn(1, columns)
            val sy = item.spanY.coerceIn(1, rows)
            item.copy(
                spanX = sx,
                spanY = sy,
                widgets = item.widgets.map { it.copy(spanX = sx, spanY = sy) },
            )
        }
        else -> item
    }

    fun rebindDesktopPosition(
        item: WorkspaceItem,
        pageId: PageId,
        cellX: Int,
        cellY: Int,
    ): WorkspaceItem = when (item) {
        is WorkspaceItem.App -> item.copy(placement = LeafPlacement.Desktop(pageId, cellX, cellY))
        is WorkspaceItem.PinnedShortcut -> item.copy(placement = LeafPlacement.Desktop(pageId, cellX, cellY))
        is WorkspaceItem.Folder -> item.copy(placement = ContainerPlacement.Desktop(pageId, cellX, cellY))
        is WorkspaceItem.Widget -> item.copy(pageId = pageId, cellX = cellX, cellY = cellY)
        is WorkspaceItem.WidgetStack -> item.copy(
            pageId = pageId,
            cellX = cellX,
            cellY = cellY,
            widgets = item.widgets.map { it.copy(pageId = pageId, cellX = cellX, cellY = cellY) },
        )
    }

    private fun rebindDockRank(item: WorkspaceItem, rank: Int): WorkspaceItem = when (item) {
        is WorkspaceItem.App -> item.copy(placement = LeafPlacement.Dock(rank))
        is WorkspaceItem.PinnedShortcut -> item.copy(placement = LeafPlacement.Dock(rank))
        is WorkspaceItem.Folder -> item.copy(placement = ContainerPlacement.Dock(rank))
        is WorkspaceItem.Widget, is WorkspaceItem.WidgetStack -> item
    }

    fun dockRank(item: WorkspaceItem): Int = when (item) {
        is WorkspaceItem.App -> (item.placement as? LeafPlacement.Dock)?.rank ?: 0
        is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Dock)?.rank ?: 0
        is WorkspaceItem.Folder -> (item.placement as? ContainerPlacement.Dock)?.rank ?: 0
        is WorkspaceItem.Widget, is WorkspaceItem.WidgetStack -> Int.MAX_VALUE
    }

    fun itemSpan(item: WorkspaceItem): Pair<Int, Int> = when (item) {
        is WorkspaceItem.Widget -> item.spanX to item.spanY
        is WorkspaceItem.WidgetStack -> item.spanX to item.spanY
        is WorkspaceItem.App, is WorkspaceItem.PinnedShortcut, is WorkspaceItem.Folder -> 1 to 1
    }

    fun itemDesktopBounds(item: WorkspaceItem): Quadruple? = when (item) {
        is WorkspaceItem.App -> (item.placement as? LeafPlacement.Desktop)?.let { Quadruple(it.cellX, it.cellY, 1, 1) }
        is WorkspaceItem.PinnedShortcut -> (item.placement as? LeafPlacement.Desktop)?.let { Quadruple(it.cellX, it.cellY, 1, 1) }
        is WorkspaceItem.Folder -> (item.placement as? ContainerPlacement.Desktop)?.let { Quadruple(it.cellX, it.cellY, 1, 1) }
        is WorkspaceItem.Widget -> Quadruple(item.cellX, item.cellY, item.spanX, item.spanY)
        is WorkspaceItem.WidgetStack -> Quadruple(item.cellX, item.cellY, item.spanX, item.spanY)
    }

    data class Quadruple(
        val first: Int,
        val second: Int,
        val third: Int,
        val fourth: Int,
    )
}
