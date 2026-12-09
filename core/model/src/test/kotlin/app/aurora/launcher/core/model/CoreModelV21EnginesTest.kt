package app.aurora.launcher.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreModelV21EnginesTest {

    private val pageOne = PageId(1L)
    private val pageTwo = PageId(2L)
    private val pageThree = PageId(3L)
    private val spec4x6 = GridSpec(columns = 4, rows = 6, dockSlots = 4)

    @Test
    fun `effectiveSwipeDownAction respects explicit SwipeDownAction and legacy fallback`() {
        assertEquals(
            SwipeDownAction.SPOTLIGHT,
            LauncherSettings().effectiveSwipeDownAction(),
        )
        assertEquals(
            SwipeDownAction.NONE,
            LauncherSettings(
                swipeDownSpotlightEnabled = false,
                swipeDownAction = null,
            ).effectiveSwipeDownAction(),
        )
        assertEquals(
            SwipeDownAction.NONE,
            LauncherSettings(
                swipeDownSpotlightEnabled = true,
                swipeDownAction = SwipeDownAction.NONE,
            ).effectiveSwipeDownAction(),
        )
        assertEquals(
            SwipeDownAction.NOTIFICATION_SHADE,
            LauncherSettings(
                swipeDownSpotlightEnabled = false,
                swipeDownAction = SwipeDownAction.NOTIFICATION_SHADE,
            ).effectiveSwipeDownAction(),
        )
        assertEquals(
            SwipeDownAction.CONTROL_PANEL,
            LauncherSettings(
                swipeDownAction = SwipeDownAction.CONTROL_PANEL,
            ).effectiveSwipeDownAction(),
        )
        assertEquals(
            SwipeDownAction.SPOTLIGHT,
            LauncherSettings(
                swipeDownSpotlightEnabled = false,
                swipeDownAction = SwipeDownAction.SPOTLIGHT,
            ).effectiveSwipeDownAction(),
        )
    }

    @Test
    fun `effectiveAppLabel resolves trimmed custom alias, ignores blanks, and isolates work profiles`() {
        val personalMailKey = ComponentKey("com.google.android.gm", "Main", 0L)
        val workMailKey = ComponentKey("com.google.android.gm", "Main", 10L)
        val notesKey = ComponentKey("com.example.notes", "Main", 0L)

        val personalMail = AppEntry(personalMailKey, "Gmail", "gmail")
        val workMail = AppEntry(workMailKey, "Gmail", "gmail", profileBadge = ProfileBadge.WORK)
        val notes = AppEntry(notesKey, "Notes", "notes")

        val settings = LauncherSettings(
            customAppLabels = mapOf(
                personalMailKey.asCompactKey() to "  Inbox Zero  ",
                notesKey.asCompactKey() to "   ",
            ),
        )

        assertEquals("Inbox Zero", settings.effectiveAppLabel(personalMail))
        assertEquals("Inbox Zero", settings.effectiveAppLabel(personalMailKey, "Fallback"))
        assertEquals("Gmail", settings.effectiveAppLabel(workMail))
        assertEquals("Notes", settings.effectiveAppLabel(notes))
        assertEquals("Fallback", settings.effectiveAppLabel(notesKey, "Fallback"))
    }

    @Test
    fun `LauncherSettings v2_1 fields have safe defaults and round-trip cleanly with legacy compatibility`() {
        val defaults = LauncherSettings()
        assertNull(defaults.swipeDownAction)
        assertTrue(defaults.showDock)
        assertFalse(defaults.showDockLabels)
        assertFalse(defaults.hideStatusBarOnHome)
        assertTrue(defaults.autoAddNewAppsToHome)
        assertNull(defaults.defaultHomePageId)
        assertTrue(defaults.customAppLabels.isEmpty())

        val mailKey = ComponentKey("com.example.mail", "Main", 0L)
        val custom = LauncherSettings(
            swipeDownAction = SwipeDownAction.NOTIFICATION_SHADE,
            showDock = false,
            showDockLabels = true,
            hideStatusBarOnHome = true,
            autoAddNewAppsToHome = false,
            defaultHomePageId = 2L,
            customAppLabels = mapOf(mailKey.asCompactKey() to "Work Mail"),
        )
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<LauncherSettings>(json.encodeToString(custom))
        assertEquals(custom, decoded)

        val legacyJson = """{"onboardingCompleted":true,"swipeDownSpotlightEnabled":false}"""
        val legacyDecoded = json.decodeFromString<LauncherSettings>(legacyJson)
        assertNull(legacyDecoded.swipeDownAction)
        assertEquals(SwipeDownAction.NONE, legacyDecoded.effectiveSwipeDownAction())
        assertTrue(legacyDecoded.showDock)
        assertTrue(legacyDecoded.autoAddNewAppsToHome)
    }

    @Test
    fun `GridOccupancyEngine reorderPage moves pages, reindexes sequentially, clamps bounds, and no-ops safely`() {
        val app1 = WorkspaceItem.App(
            id = ItemId(101L),
            placement = LeafPlacement.Desktop(pageOne, 0, 1),
            component = ComponentKey("pkg.one", "Main", 0L),
        )
        val app2 = WorkspaceItem.App(
            id = ItemId(102L),
            placement = LeafPlacement.Desktop(pageTwo, 1, 1),
            component = ComponentKey("pkg.two", "Main", 0L),
        )
        val app3 = WorkspaceItem.App(
            id = ItemId(103L),
            placement = LeafPlacement.Desktop(pageThree, 2, 1),
            component = ComponentKey("pkg.three", "Main", 0L),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(pageOne, 0, listOf(app1)),
                WorkspacePage(pageTwo, 1, listOf(app2)),
                WorkspacePage(pageThree, 2, listOf(app3)),
            ),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        // Move last page to index 0
        val movedFirst = GridOccupancyEngine.reorderPage(snapshot, pageThree, 0)
        assertEquals(listOf(pageThree, pageOne, pageTwo), movedFirst.pages.map { it.id })
        assertEquals(listOf(0, 1, 2), movedFirst.pages.map { it.position })
        assertEquals(listOf(app3), movedFirst.pages[0].items)
        assertEquals(listOf(app1), movedFirst.pages[1].items)
        assertEquals(listOf(app2), movedFirst.pages[2].items)

        // Clamp negative and overflowing indices
        val clampedHigh = GridOccupancyEngine.reorderPage(snapshot, pageOne, 99)
        assertEquals(listOf(pageTwo, pageThree, pageOne), clampedHigh.pages.map { it.id })
        assertEquals(listOf(0, 1, 2), clampedHigh.pages.map { it.position })

        val clampedLow = GridOccupancyEngine.reorderPage(snapshot, pageTwo, -10)
        assertEquals(listOf(pageTwo, pageOne, pageThree), clampedLow.pages.map { it.id })
        assertEquals(listOf(0, 1, 2), clampedLow.pages.map { it.position })

        // No-ops return original snapshot unchanged
        assertSame(snapshot, GridOccupancyEngine.reorderPage(snapshot, pageTwo, 1))
        assertSame(snapshot, GridOccupancyEngine.reorderPage(snapshot, PageId(999L), 0))

        val singlePage = snapshot.copy(pages = listOf(snapshot.pages.first()))
        assertSame(singlePage, GridOccupancyEngine.reorderPage(singlePage, pageOne, 0))

        val emptyPages = snapshot.copy(pages = emptyList())
        assertSame(emptyPages, GridOccupancyEngine.reorderPage(emptyPages, pageOne, 0))
    }

    @Test
    fun `SpotlightSearchEngine matches both custom alias and original app label while excluding hidden apps`() {
        val mail = AppEntry(
            key = ComponentKey("com.google.android.gm", "Main", 0L),
            label = "Gmail",
            sortKey = "gmail",
            launchCount = 5,
        )
        val notes = AppEntry(
            key = ComponentKey("com.example.notes", "Main", 0L),
            label = "Notes",
            sortKey = "notes",
            launchCount = 1,
        )
        val hidden = AppEntry(
            key = ComponentKey("com.secret.vault", "Main", 0L),
            label = "Vault",
            sortKey = "vault",
            isHidden = true,
        )
        val customLabels = mapOf(
            mail.key.asCompactKey() to "Work Inbox",
            notes.key.asCompactKey() to "   ",
            hidden.key.asCompactKey() to "Work Secret",
        )

        // Matches by custom alias
        val byAlias = SpotlightSearchEngine.search(
            query = "Work Inbox",
            apps = listOf(mail, notes, hidden),
            customLabels = customLabels,
        )
        assertEquals(listOf(mail), byAlias.matchingApps)

        // Matches by initials of custom alias
        val byAliasInitials = SpotlightSearchEngine.search(
            query = "wi",
            apps = listOf(mail, notes, hidden),
            customLabels = customLabels,
        )
        assertEquals(listOf(mail), byAliasInitials.matchingApps)

        // Still matches by original label
        val byOriginal = SpotlightSearchEngine.search(
            query = "gmail",
            apps = listOf(mail, notes, hidden),
            customLabels = customLabels,
        )
        assertEquals(listOf(mail), byOriginal.matchingApps)

        // Blank custom label falls back cleanly to original label
        val byBlankFallback = SpotlightSearchEngine.search(
            query = "notes",
            apps = listOf(mail, notes, hidden),
            customLabels = customLabels,
        )
        assertEquals(listOf(notes), byBlankFallback.matchingApps)

        // Hidden app remains excluded even if its custom alias matches
        val hiddenQuery = SpotlightSearchEngine.search(
            query = "Work Secret",
            apps = listOf(mail, notes, hidden),
            customLabels = customLabels,
        )
        assertTrue(hiddenQuery.matchingApps.isEmpty())
    }
}
