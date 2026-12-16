package app.aurora.launcher.feature.folder

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.WorkspaceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderComponentsTest {

    private val pageOne = PageId(1L)
    private val folderId = ItemId(100L)

    private val childApp1 = WorkspaceItem.App(
        id = ItemId(101L),
        placement = LeafPlacement.InFolder(folderId, 0),
        component = ComponentKey("com.example.app1", "MainActivity", 0L),
    )
    private val childApp2 = WorkspaceItem.App(
        id = ItemId(102L),
        placement = LeafPlacement.InFolder(folderId, 1),
        component = ComponentKey("com.example.app2", "MainActivity", 0L),
    )
    private val childApp3 = WorkspaceItem.App(
        id = ItemId(103L),
        placement = LeafPlacement.InFolder(folderId, 2),
        component = ComponentKey("com.example.app3", "MainActivity", 0L),
    )

    private val testFolder = WorkspaceItem.Folder(
        id = folderId,
        placement = ContainerPlacement.Desktop(pageOne, 0, 0),
        title = "Social Hub",
        children = listOf(childApp1, childApp2, childApp3),
    )

    @Test
    fun folderPreviewTakesAtMostNineChildren() {
        val manyChildren = (1..15).map { idx ->
            WorkspaceItem.App(
                id = ItemId(idx.toLong()),
                placement = LeafPlacement.InFolder(folderId, idx),
                component = ComponentKey("pkg.$idx", "Main", 0L),
            )
        }
        val largeFolder = testFolder.copy(children = manyChildren)
        val preview = largeFolder.children.take(9)

        assertEquals(9, preview.size)
        assertEquals(ItemId(1L), preview.first().id)
        assertEquals(ItemId(9L), preview.last().id)
    }

    @Test
    fun folderTitleTrimmingAndFallback() {
        val fallback = "Folder"

        val blankTitle = "    "
        val resolvedBlank = blankTitle.trim().ifBlank { fallback }
        assertEquals("Folder", resolvedBlank)

        val normalTitle = "  Productivity  "
        val resolvedNormal = normalTitle.trim().ifBlank { fallback }
        assertEquals("Productivity", resolvedNormal)

        val overlyLongTitle = "A".repeat(50)
        val clampedTitle = overlyLongTitle.take(MAX_FOLDER_TITLE_LENGTH)
        assertEquals(32, clampedTitle.length)
        assertEquals("A".repeat(32), clampedTitle)
    }

    @Test
    fun folderExtractionActionTargetSelection() {
        var selectedChildForAction: WorkspaceItem.App? = null
        assertNull(selectedChildForAction)

        selectedChildForAction = childApp2
        assertEquals(ItemId(102L), selectedChildForAction.id)
        assertEquals("com.example.app2", selectedChildForAction.component.packageName)

        var extractedChildId: ItemId? = null
        val onRemoveChildFromFolder: (ItemId) -> Unit = { id ->
            extractedChildId = id
        }

        val target = selectedChildForAction
        selectedChildForAction = null
        target?.let { onRemoveChildFromFolder(it.id) }

        assertNull(selectedChildForAction)
        assertEquals(ItemId(102L), extractedChildId)
    }

    @Test
    fun folderRenameCallbackInvokedWithTrimmedTitle() {
        var renamedFolderId: ItemId? = null
        var renamedTitle: String? = null

        val onRenameFolder: (ItemId, String) -> Unit = { id, title ->
            renamedFolderId = id
            renamedTitle = title
        }

        val draft = "  Finance Apps  "
        val fallback = "Folder"
        onRenameFolder(testFolder.id, draft.trim().ifBlank { fallback })

        assertEquals(folderId, renamedFolderId)
        assertEquals("Finance Apps", renamedTitle)
    }

    @Test
    fun folderRemoveCallbackInvokedInEditMode() {
        var removedFolderId: ItemId? = null
        val onRemoveClick: () -> Unit = {
            removedFolderId = testFolder.id
        }
        onRemoveClick()
        assertEquals(folderId, removedFolderId)
    }

    @Test
    fun folderSortAlphabeticalCallbackInvoked() {
        var sortedFolderId: ItemId? = null
        val onSortAlphabetically: (ItemId) -> Unit = { id ->
            sortedFolderId = id
        }
        onSortAlphabetically(testFolder.id)
        assertEquals(folderId, sortedFolderId)
    }

    @Test
    fun folderChildrenAlphabeticalOrderingLogic() {
        val unsortedChildren = listOf(
            childApp2.copy(component = ComponentKey("com.example.zebra", "Main", 0L)),
            childApp1.copy(component = ComponentKey("com.example.apple", "Main", 0L)),
            childApp3.copy(component = ComponentKey("com.example.mango", "Main", 0L)),
        )
        val sorted = unsortedChildren.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.component.packageName }
        )
        assertEquals("com.example.apple", sorted[0].component.packageName)
        assertEquals("com.example.mango", sorted[1].component.packageName)
        assertEquals("com.example.zebra", sorted[2].component.packageName)
    }

    @Test
    fun filterVisibleFolderChildrenExcludesHiddenAppsAndKeepsUnknownEntries() {
        val catalog = mapOf(
            childApp1.component to AppEntry(
                key = childApp1.component,
                label = "Visible App",
                sortKey = "visible app",
                isHidden = false,
            ),
            childApp2.component to AppEntry(
                key = childApp2.component,
                label = "Hidden App",
                sortKey = "hidden app",
                isHidden = true,
            ),
            // childApp3 intentionally absent from catalog (e.g. pending sync / orphan)
        )

        val visible = filterVisibleFolderChildren(testFolder.children, catalog)

        assertEquals(2, visible.size)
        assertTrue(visible.any { it.id == childApp1.id })
        assertFalse(visible.any { it.id == childApp2.id })
        assertTrue(visible.any { it.id == childApp3.id })
    }

    @Test
    fun folderIconOverrideLookupMatchesChildComponentKey() {
        val spec = IconOverrideSpec(
            component = childApp1.component,
            iconPackPackage = "com.pack.nordic",
            drawableName = "ic_app1",
        )
        val overrides = mapOf(childApp1.component to spec)
        assertEquals(spec, overrides[childApp1.component])
        assertNull(overrides[childApp2.component])
    }

    @Test
    fun computeFolderModalLayoutMetricsAdaptsColumnsAndWidthForLandscape() {
        val portraitPhone = computeFolderModalLayoutMetrics(screenWidthDp = 411, screenHeightDp = 915)
        assertFalse(portraitPhone.isLandscape)
        assertFalse(portraitPhone.isCompactHeight)
        assertEquals(3, portraitPhone.columns)
        assertEquals(360, portraitPhone.maxWidthDp)

        val landscapePhone = computeFolderModalLayoutMetrics(screenWidthDp = 800, screenHeightDp = 360)
        assertTrue(landscapePhone.isLandscape)
        assertTrue(landscapePhone.isCompactHeight)
        assertEquals(5, landscapePhone.columns)
        assertEquals(560, landscapePhone.maxWidthDp)

        val tabletLandscape = computeFolderModalLayoutMetrics(screenWidthDp = 1280, screenHeightDp = 800)
        assertTrue(tabletLandscape.isLandscape)
        assertFalse(tabletLandscape.isCompactHeight)
        assertEquals(5, tabletLandscape.columns)
        assertEquals(560, tabletLandscape.maxWidthDp)

        val foldablePortrait = computeFolderModalLayoutMetrics(screenWidthDp = 673, screenHeightDp = 841)
        assertFalse(foldablePortrait.isLandscape)
        assertEquals(3, foldablePortrait.columns)
        assertEquals(360, foldablePortrait.maxWidthDp)

        val tabletPortrait = computeFolderModalLayoutMetrics(screenWidthDp = 800, screenHeightDp = 1280)
        assertFalse(tabletPortrait.isLandscape)
        assertFalse(tabletPortrait.isCompactHeight)
        assertEquals(4, tabletPortrait.columns)
        assertEquals(460, tabletPortrait.maxWidthDp)
    }

    @Test
    fun clampFolderTitleDraftPreservesCursorAndSafelyBoundsLongInput() {
        val normal = TextFieldValue(text = "Social", selection = TextRange(6), composition = TextRange(0, 6))
        assertEquals(normal, clampFolderTitleDraft(normal))

        val exactMax = TextFieldValue(text = "B".repeat(32), selection = TextRange(32))
        assertEquals(exactMax, clampFolderTitleDraft(exactMax))

        val tooLongText = "A".repeat(42)
        val clamped = clampFolderTitleDraft(
            TextFieldValue(text = tooLongText, selection = TextRange(42), composition = TextRange(30, 42)),
        )
        assertEquals(32, clamped.text.length)
        assertEquals(TextRange(32), clamped.selection)
        assertEquals(TextRange(30, 32), clamped.composition)
    }

    @Test
    fun resolveFolderChildLabelUsesCustomLabelWithFallback() {
        val entry = AppEntry(
            key = childApp1.component,
            label = "Original App",
            sortKey = "original app",
        )
        val customLabels = mapOf(
            childApp1.component.asCompactKey() to "  Work Chat  ",
            childApp2.component.asCompactKey() to "   ",
        )

        assertEquals("Work Chat", resolveFolderChildLabel(childApp1.component, entry, customLabels))
        assertEquals("Original App", resolveFolderChildLabel(childApp1.component, entry, emptyMap()))
        assertEquals("com.example.app2", resolveFolderChildLabel(childApp2.component, null, customLabels))
    }

    @Test
    fun previewChildrenForCoverStyleSelectsExpectedSlicesAndHandlesEmptyAndSingleChild() {
        val manyChildren = (1..12).map { idx ->
            WorkspaceItem.App(
                id = ItemId(idx.toLong()),
                placement = LeafPlacement.InFolder(folderId, idx - 1),
                component = ComponentKey("pkg.$idx", "Main", 0L),
            )
        }
        assertEquals(9, previewChildrenForCoverStyle(manyChildren, FolderCoverStyle.GRID_3X3).size)
        assertEquals(4, previewChildrenForCoverStyle(manyChildren, FolderCoverStyle.LARGE_2X2).size)
        assertEquals(1, previewChildrenForCoverStyle(manyChildren, FolderCoverStyle.COVER_FIRST_APP).size)
        assertEquals(ItemId(1L), previewChildrenForCoverStyle(manyChildren, FolderCoverStyle.COVER_FIRST_APP).first().id)

        assertTrue(previewChildrenForCoverStyle(emptyList(), FolderCoverStyle.GRID_3X3).isEmpty())
        assertTrue(previewChildrenForCoverStyle(emptyList(), FolderCoverStyle.LARGE_2X2).isEmpty())
        assertTrue(previewChildrenForCoverStyle(emptyList(), FolderCoverStyle.COVER_FIRST_APP).isEmpty())

        val single = listOf(childApp1)
        assertEquals(single, previewChildrenForCoverStyle(single, FolderCoverStyle.LARGE_2X2))
        assertEquals(single, previewChildrenForCoverStyle(single, FolderCoverStyle.COVER_FIRST_APP))
    }

    @Test
    fun resolveEffectiveIconVisualStyleRespectsExplicitStyleAndLegacyMonochromeFallback() {
        assertEquals(
            IconVisualStyle.LIQUID_GLASS,
            resolveEffectiveIconVisualStyle(IconVisualStyle.LIQUID_GLASS, monochromeIcons = true),
        )
        assertEquals(
            IconVisualStyle.ORIGINAL,
            resolveEffectiveIconVisualStyle(IconVisualStyle.ORIGINAL, monochromeIcons = true),
        )
        assertEquals(
            IconVisualStyle.MONOCHROME,
            resolveEffectiveIconVisualStyle(null, monochromeIcons = true),
        )
        assertEquals(
            IconVisualStyle.ORIGINAL,
            resolveEffectiveIconVisualStyle(null, monochromeIcons = false),
        )
    }

    @Test
    fun formatFolderCountBadgeHandlesZeroNormalAndOverflowCounts() {
        assertNull(formatFolderCountBadge(0))
        assertNull(formatFolderCountBadge(-1))
        assertEquals("1", formatFolderCountBadge(1))
        assertEquals("12", formatFolderCountBadge(12))
        assertEquals("99", formatFolderCountBadge(99))
        assertEquals("99+", formatFolderCountBadge(100))
    }

    @Test
    fun clampFolderTitleDraftSanitizesPastedLineBreaks() {
        val pasted = TextFieldValue(
            text = "Work\nTools\rDesk",
            selection = TextRange(15),
        )
        val clamped = clampFolderTitleDraft(pasted)
        assertEquals("Work Tools Desk", clamped.text)
        assertEquals(TextRange(15), clamped.selection)
    }

    @Test
    fun filterEligibleAppsForFolderExcludesExistingHiddenAndPrivateAndFiltersByQuery() {
        val candidateA = AppEntry(
            key = ComponentKey("com.example.notes", "Main", 0L),
            label = "Notes",
            sortKey = "notes",
        )
        val candidateB = AppEntry(
            key = ComponentKey("com.example.calendar", "Main", 0L),
            label = "Calendar",
            sortKey = "calendar",
        )
        val hiddenApp = AppEntry(
            key = ComponentKey("com.example.secret", "Main", 0L),
            label = "Secret",
            sortKey = "secret",
            isHidden = true,
        )
        val privateApp = AppEntry(
            key = ComponentKey("com.example.vault", "Main", 20L),
            label = "Vault",
            sortKey = "vault",
            profileBadge = ProfileBadge.PRIVATE,
        )
        val existingEntry = AppEntry(
            key = childApp1.component,
            label = "Already In Folder",
            sortKey = "already in folder",
        )
        val catalog = listOf(existingEntry, candidateA, candidateB, hiddenApp, privateApp)
            .associateBy { it.key }
        val customLabels = mapOf(candidateA.key.asCompactKey() to "Alpha Notes")

        val allEligible = filterEligibleAppsForFolder(
            catalogByKey = catalog,
            existingChildren = listOf(childApp1),
            customAppLabels = customLabels,
        )
        assertEquals(listOf(candidateA.key, candidateB.key), allEligible.map { it.key })

        val byCustom = filterEligibleAppsForFolder(
            catalogByKey = catalog,
            existingChildren = listOf(childApp1),
            customAppLabels = customLabels,
            query = "alpha",
        )
        assertEquals(listOf(candidateA.key), byCustom.map { it.key })

        val byPackage = filterEligibleAppsForFolder(
            catalogByKey = catalog,
            existingChildren = listOf(childApp1),
            customAppLabels = customLabels,
            query = "calendar",
        )
        assertEquals(listOf(candidateB.key), byPackage.map { it.key })
    }

    @Test
    fun shouldDismissFolderSwipeDownValidatesThreshold() {
        assertFalse(shouldDismissFolderSwipeDown(dragOffsetPx = 0f, thresholdPx = 72f))
        assertFalse(shouldDismissFolderSwipeDown(dragOffsetPx = 71.9f, thresholdPx = 72f))
        assertTrue(shouldDismissFolderSwipeDown(dragOffsetPx = 72f, thresholdPx = 72f))
        assertTrue(shouldDismissFolderSwipeDown(dragOffsetPx = 140f, thresholdPx = 72f))
    }

    @Test
    fun runFolderLayoutMutationBlocksAllMutationsAndShowsLockedNoticeWhenDesktopLocked() {
        val messages = mutableListOf<String>()
        var sorted = false
        var renamed = false
        var addedApps = false
        var removedChild = false

        assertFalse(
            runFolderLayoutMutation(
                desktopLocked = true,
                lockedNotice = "Home screen layout is locked in Settings.",
                onShowMessage = { messages += it },
            ) {
                sorted = true
                messages += "Folder sorted alphabetically"
            },
        )
        assertFalse(
            runFolderLayoutMutation(
                desktopLocked = true,
                lockedNotice = "Home screen layout is locked in Settings.",
                onShowMessage = { messages += it },
            ) {
                renamed = true
            },
        )
        assertFalse(
            runFolderLayoutMutation(
                desktopLocked = true,
                lockedNotice = "Home screen layout is locked in Settings.",
                onShowMessage = { messages += it },
            ) {
                addedApps = true
            },
        )
        assertFalse(
            runFolderLayoutMutation(
                desktopLocked = true,
                lockedNotice = "Home screen layout is locked in Settings.",
                onShowMessage = { messages += it },
            ) {
                removedChild = true
            },
        )

        assertFalse(sorted)
        assertFalse(renamed)
        assertFalse(addedApps)
        assertFalse(removedChild)
        assertEquals(4, messages.size)
        assertTrue(messages.all { it == "Home screen layout is locked in Settings." })

        // Unlocked desktop executes mutation cleanly without emitting locked notice.
        messages.clear()
        assertTrue(
            runFolderLayoutMutation(
                desktopLocked = false,
                lockedNotice = "Home screen layout is locked in Settings.",
                onShowMessage = { messages += it },
            ) {
                sorted = true
            },
        )
        assertTrue(sorted)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun canLockFolderAppWithBiometricPreventsLockoutWhenUnavailableAndAllowsUnlock() {
        assertFalse(canLockFolderAppWithBiometric(currentlyLocked = false, isBiometricAvailable = false))
        assertTrue(canLockFolderAppWithBiometric(currentlyLocked = false, isBiometricAvailable = true))
        assertTrue(canLockFolderAppWithBiometric(currentlyLocked = true, isBiometricAvailable = false))
        assertTrue(canLockFolderAppWithBiometric(currentlyLocked = true, isBiometricAvailable = true))
    }

    @Test
    fun resolveFolderRemoveBadgeOffsetYDpAlignsFlushWithCoverFirstAppTopCard() {
        assertEquals(-8f, resolveFolderRemoveBadgeOffsetYDp(FolderCoverStyle.GRID_3X3, iconSizeDp = 56f), 0.001f)
        assertEquals(-8f, resolveFolderRemoveBadgeOffsetYDp(FolderCoverStyle.LARGE_2X2, iconSizeDp = 56f), 0.001f)

        val topOffset56 = resolveFolderCoverTopCardOffsetDp(56f)
        assertEquals(4.48f, topOffset56, 0.001f)
        assertEquals(-8f + topOffset56, resolveFolderRemoveBadgeOffsetYDp(FolderCoverStyle.COVER_FIRST_APP, iconSizeDp = 56f), 0.001f)

        // Clamped extremes: 3dp min at small icon sizes, 5dp max at large icon sizes
        assertEquals(-5f, resolveFolderRemoveBadgeOffsetYDp(FolderCoverStyle.COVER_FIRST_APP, iconSizeDp = 32f), 0.001f)
        assertEquals(-3f, resolveFolderRemoveBadgeOffsetYDp(FolderCoverStyle.COVER_FIRST_APP, iconSizeDp = 72f), 0.001f)
    }
}
