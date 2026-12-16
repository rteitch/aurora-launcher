package app.aurora.launcher.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class CoreModelV2EnginesTest {

    private val pageOne = PageId(1L)
    private val pageTwo = PageId(2L)
    private val spec4x6 = GridSpec(columns = 4, rows = 6, dockSlots = 4)

    @Test
    fun `DayTimeBucket bucketForHour maps all 24 hours and handles wraparound`() {
        for (h in 5..11) {
            assertEquals(DayTimeBucket.MORNING, ContextualRecommendationEngine.bucketForHour(h))
        }
        for (h in 12..16) {
            assertEquals(DayTimeBucket.AFTERNOON, ContextualRecommendationEngine.bucketForHour(h))
        }
        for (h in 17..21) {
            assertEquals(DayTimeBucket.EVENING, ContextualRecommendationEngine.bucketForHour(h))
        }
        for (h in listOf(22, 23, 0, 1, 2, 3, 4)) {
            assertEquals(DayTimeBucket.NIGHT, ContextualRecommendationEngine.bucketForHour(h))
        }
        assertEquals(DayTimeBucket.NIGHT, ContextualRecommendationEngine.bucketForHour(-1))
        assertEquals(DayTimeBucket.MORNING, ContextualRecommendationEngine.bucketForHour(32))

        val morningInstantMs = ZonedDateTime.of(2026, 6, 15, 8, 30, 0, 0, ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        assertEquals(
            DayTimeBucket.MORNING,
            ContextualRecommendationEngine.bucketForEpochMs(morningInstantMs, ZoneOffset.UTC),
        )
    }

    @Test
    fun `ContextualRecommendationEngine prioritizes current time bucket affinity, recency, and excludes hidden apps`() {
        val nowMs = 1_780_000_000_000L
        val oneHourAgo = nowMs - 3_600_000L
        val tenDaysAgo = nowMs - 10L * 24 * 3_600_000L

        val morningNews = AppEntry(
            key = ComponentKey("com.news.morning", "Main", 0L),
            label = "Morning News",
            sortKey = "morning news",
            launchCount = 5,
            lastLaunchEpochMs = oneHourAgo,
        )
        val nightGame = AppEntry(
            key = ComponentKey("com.game.night", "Main", 0L),
            label = "Night Game",
            sortKey = "night game",
            launchCount = 20,
            lastLaunchEpochMs = oneHourAgo,
        )
        val staleMorning = AppEntry(
            key = ComponentKey("com.calendar.stale", "Main", 0L),
            label = "Old Calendar",
            sortKey = "old calendar",
            launchCount = 5,
            lastLaunchEpochMs = tenDaysAgo,
        )
        val hiddenTop = AppEntry(
            key = ComponentKey("com.secret.top", "Main", 0L),
            label = "Secret App",
            sortKey = "secret app",
            isHidden = true,
            launchCount = 100,
            lastLaunchEpochMs = nowMs,
        )
        val unusedApp = AppEntry(
            key = ComponentKey("com.unused.app", "Main", 0L),
            label = "Unused",
            sortKey = "unused",
            launchCount = 0,
        )

        val privateTop = AppEntry(
            key = ComponentKey("com.private.vault", "Main", 20L),
            label = "Private Vault",
            sortKey = "private vault",
            profileBadge = ProfileBadge.PRIVATE,
            launchCount = 50,
            lastLaunchEpochMs = nowMs,
        )

        val signals = listOf(
            UsageSlotSignal(morningNews.key, DayTimeBucket.MORNING, launchCount = 5, lastLaunchEpochMs = oneHourAgo),
            UsageSlotSignal(nightGame.key, DayTimeBucket.NIGHT, launchCount = 20, lastLaunchEpochMs = oneHourAgo),
            UsageSlotSignal(staleMorning.key, DayTimeBucket.MORNING, launchCount = 5, lastLaunchEpochMs = tenDaysAgo),
            UsageSlotSignal(hiddenTop.key, DayTimeBucket.MORNING, launchCount = 100, lastLaunchEpochMs = nowMs),
            UsageSlotSignal(privateTop.key, DayTimeBucket.MORNING, launchCount = 50, lastLaunchEpochMs = nowMs),
        )

        val rankedMorning = ContextualRecommendationEngine.rankRecommendations(
            apps = listOf(unusedApp, nightGame, staleMorning, morningNews, hiddenTop, privateTop),
            slotSignals = signals,
            currentBucket = DayTimeBucket.MORNING,
            nowEpochMs = nowMs,
            limit = 8,
        )

        assertEquals(listOf(morningNews, staleMorning, nightGame, unusedApp), rankedMorning)
        assertFalse(rankedMorning.any { it.isHidden })
        assertFalse(rankedMorning.any { it.profileBadge == ProfileBadge.PRIVATE })

        val rankedNight = ContextualRecommendationEngine.rankRecommendations(
            apps = listOf(morningNews, nightGame, staleMorning),
            slotSignals = signals,
            currentBucket = DayTimeBucket.NIGHT,
            nowEpochMs = nowMs,
            limit = 2,
        )
        assertEquals(2, rankedNight.size)
        assertEquals(listOf(nightGame, morningNews), rankedNight)
    }

    @Test
    fun `ContextualRecommendationEngine tops up to full balanced grid with zero or one usage slot`() {
        val nowMs = 1_780_000_000_000L
        val catalog = (1..10).map { idx ->
            val name = "App ${('A' + idx - 1)}"
            AppEntry(
                key = ComponentKey("com.example.app$idx", "Main", 0L),
                label = name,
                sortKey = name.lowercase(),
                launchCount = if (idx == 9) 12 else if (idx == 8) 6 else 0,
                lastLaunchEpochMs = if (idx == 9) nowMs - 7_200_000L else if (idx == 8) nowMs - 3_600_000L else null,
            )
        } + listOf(
            AppEntry(
                key = ComponentKey("com.example.hidden", "Main", 0L),
                label = "Hidden",
                sortKey = "a_hidden",
                isHidden = true,
                launchCount = 99,
            ),
            AppEntry(
                key = ComponentKey("com.example.private", "Main", 20L),
                label = "Private",
                sortKey = "a_private",
                profileBadge = ProfileBadge.PRIVATE,
                launchCount = 99,
            ),
        )

        // 0 usage slots -> frequent apps first (App I, App H), then remaining eligible alphabetically up to 8
        val zeroSlotRecs = ContextualRecommendationEngine.rankRecommendations(
            apps = catalog,
            slotSignals = emptyList(),
            currentBucket = DayTimeBucket.AFTERNOON,
            nowEpochMs = nowMs,
            limit = 8,
        )
        assertEquals(8, zeroSlotRecs.size)
        assertEquals("App I", zeroSlotRecs[0].label)
        assertEquals("App H", zeroSlotRecs[1].label)
        assertEquals("App A", zeroSlotRecs[2].label)
        assertEquals("App F", zeroSlotRecs[7].label)
        assertTrue(zeroSlotRecs.none { it.isHidden || it.profileBadge == ProfileBadge.PRIVATE })

        // 1 usage slot -> current-bucket app first, then overall frequent, then remaining eligible up to 8
        val oneSlotSignal = listOf(
            UsageSlotSignal(
                key = ComponentKey("com.example.app10", "Main", 0L),
                timeBucket = DayTimeBucket.AFTERNOON,
                launchCount = 1,
                lastLaunchEpochMs = nowMs - 60_000L,
            ),
        )
        val oneSlotRecs = ContextualRecommendationEngine.rankRecommendations(
            apps = catalog,
            slotSignals = oneSlotSignal,
            currentBucket = DayTimeBucket.AFTERNOON,
            nowEpochMs = nowMs,
            limit = 8,
        )
        assertEquals(8, oneSlotRecs.size)
        assertEquals("App J", oneSlotRecs[0].label)
        assertEquals("App I", oneSlotRecs[1].label)
        assertEquals("App H", oneSlotRecs[2].label)
        assertEquals("App A", oneSlotRecs[3].label)
        assertEquals(8, oneSlotRecs.map { it.key }.toSet().size)
    }

    @Test
    fun `SpotlightSearchEngine matches and ranks app shortcuts and excludes shortcuts of hidden apps`() {
        val mail = AppEntry(ComponentKey("com.google.android.gm", "Main", 0L), "Gmail", "gmail", launchCount = 5)
        val vault = AppEntry(ComponentKey("com.secret.vault", "Main", 0L), "Vault", "vault", isHidden = true)

        val compose = ShortcutSearchResult(
            shortcut = AppShortcutItem(
                id = "compose",
                packageName = "com.google.android.gm",
                userSerial = 0L,
                shortLabel = "Compose",
                longLabel = "Compose new email",
                isDynamic = false,
            ),
            appLabel = "Gmail",
        )
        val inbox = ShortcutSearchResult(
            shortcut = AppShortcutItem(
                id = "inbox",
                packageName = "com.google.android.gm",
                userSerial = 0L,
                shortLabel = "Primary Inbox",
                longLabel = "Open Primary Inbox",
                isDynamic = true,
            ),
            appLabel = "Gmail",
        )
        val secretShortcut = ShortcutSearchResult(
            shortcut = AppShortcutItem(
                id = "unlock_compose",
                packageName = "com.secret.vault",
                userSerial = 0L,
                shortLabel = "Compose Secret",
                longLabel = "Compose Secret Note",
                isDynamic = true,
            ),
            appLabel = "Vault",
        )

        val emptyQuery = SpotlightSearchEngine.search(
            query = "",
            apps = listOf(mail, vault),
            shortcuts = listOf(compose, inbox, secretShortcut),
        )
        assertTrue(emptyQuery.matchingShortcuts.isEmpty())

        val byShortLabel = SpotlightSearchEngine.search(
            query = "compose",
            apps = listOf(mail, vault),
            shortcuts = listOf(inbox, compose, secretShortcut),
        )
        assertEquals(listOf(compose), byShortLabel.matchingShortcuts)

        val byAppAndShortcut = SpotlightSearchEngine.search(
            query = "gmail compose",
            apps = listOf(mail, vault),
            shortcuts = listOf(inbox, compose, secretShortcut),
        )
        assertEquals(listOf(compose), byAppAndShortcut.matchingShortcuts)
    }

    @Test
    fun `reorderWidgetStack moves child widget and keeps active widget focus synchronized`() {
        val w1 = sampleWidget(101L, 1, "Clock")
        val w2 = sampleWidget(102L, 2, "Weather")
        val w3 = sampleWidget(103L, 3, "Calendar")
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(50L),
            pageId = pageOne,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(w1, w2, w3),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageOne, 0, listOf(stack))),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val moved = GridOccupancyEngine.reorderWidgetStack(snapshot, ItemId(50L), fromIndex = 0, toIndex = 2)
        val updatedStack = moved.pages[0].items.single() as WorkspaceItem.WidgetStack
        assertEquals(listOf(w2.id, w3.id, w1.id), updatedStack.widgets.map { it.id })
        assertEquals(2, updatedStack.activeIndex)

        // Invalid bounds return snapshot unchanged
        assertEquals(snapshot, GridOccupancyEngine.reorderWidgetStack(snapshot, ItemId(50L), -1, 2))
        assertEquals(snapshot, GridOccupancyEngine.reorderWidgetStack(snapshot, ItemId(50L), 1, 9))
        assertEquals(snapshot, GridOccupancyEngine.reorderWidgetStack(snapshot, ItemId(999L), 0, 1))
    }

    @Test
    fun `unstackWidget dissolves 2-widget stack into standalone widget and places extracted widget on free span`() {
        val w1 = sampleWidget(101L, 1, "Clock")
        val w2 = sampleWidget(102L, 2, "Weather")
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(50L),
            pageId = pageOne,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 1,
            widgets = listOf(w1, w2),
        )
        val snapshot = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageOne, 0, listOf(stack))),
            dockItems = emptyList(),
            gridSpec = spec4x6,
        )

        val unstacked = GridOccupancyEngine.unstackWidget(
            snapshot = snapshot,
            stackId = ItemId(50L),
            childWidgetId = w2.id,
            reservePage0TopRow = true,
        )
        assertNotNull(unstacked)
        val widgets = unstacked!!.pages[0].items.filterIsInstance<WorkspaceItem.Widget>()
        assertEquals(2, widgets.size)
        assertTrue(unstacked.pages[0].items.none { it is WorkspaceItem.WidgetStack })

        val kept = widgets.first { it.id == w1.id }
        val extracted = widgets.first { it.id == w2.id }
        assertEquals(0 to 1, kept.cellX to kept.cellY)
        assertEquals(2 to 1, extracted.cellX to extracted.cellY)
        assertTrue(extracted.cellY >= 1)
    }

    @Test
    fun `unstackWidget preserves 2 remaining widgets in stack and spills to new page or returns null at MAX_PAGES`() {
        val spec2x2 = GridSpec(columns = 3, rows = 3, dockSlots = 4)
        val w1 = sampleWidget(101L, 1, "Clock", spanX = 3, spanY = 3, cellY = 0)
        val w2 = sampleWidget(102L, 2, "Weather", spanX = 3, spanY = 3, cellY = 0)
        val w3 = sampleWidget(103L, 3, "Notes", spanX = 3, spanY = 3, cellY = 0)
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(50L),
            pageId = pageOne,
            cellX = 0,
            cellY = 0,
            spanX = 3,
            spanY = 3,
            activeIndex = 2,
            widgets = listOf(w1, w2, w3),
        )

        val oneFullPage = WorkspaceSnapshot(
            pages = listOf(WorkspacePage(pageOne, 0, listOf(stack))),
            dockItems = emptyList(),
            gridSpec = spec2x2,
        )

        val spilled = GridOccupancyEngine.unstackWidget(
            snapshot = oneFullPage,
            stackId = ItemId(50L),
            childWidgetId = w2.id,
            nextPageIdGenerator = { pos -> PageId(500L + pos) },
        )
        assertNotNull(spilled)
        assertEquals(2, spilled!!.pages.size)
        val remainingStack = spilled.pages[0].items.single() as WorkspaceItem.WidgetStack
        assertEquals(listOf(w1.id, w3.id), remainingStack.widgets.map { it.id })
        assertEquals(1, remainingStack.activeIndex) // w3 remained active
        val placedOnPage2 = spilled.pages[1].items.single() as WorkspaceItem.Widget
        assertEquals(w2.id, placedOnPage2.id)
        assertEquals(PageId(501L), placedOnPage2.pageId)

        // Fill all MAX_PAGES (15) completely so unstack must return null
        val fullPages = (0 until GridOccupancyEngine.MAX_PAGES).map { idx ->
            val pId = PageId(idx + 1L)
            if (idx == 0) {
                WorkspacePage(pId, idx, listOf(stack.copy(pageId = pId)))
            } else {
                WorkspacePage(
                    pId,
                    idx,
                    listOf(sampleWidget(1000L + idx, 100 + idx, "Filler$idx", pageId = pId, spanX = 3, spanY = 3, cellY = 0)),
                )
            }
        }
        val maxedSnapshot = WorkspaceSnapshot(fullPages, emptyList(), spec2x2)
        assertNull(
            GridOccupancyEngine.unstackWidget(
                snapshot = maxedSnapshot,
                stackId = ItemId(50L),
                childWidgetId = w2.id,
            ),
        )
    }

    @Test
    fun `LauncherSettings v2 fields serialize cleanly and ShellOverlay AppLibrary is distinct`() {
        val key = ComponentKey("com.chat.app", "Main", 0L)
        val target = ComponentKey("com.camera.app", "Camera", 0L)
        val action = PerAppSwipeAction(
            type = AppSwipeActionType.LAUNCH_APP,
            targetPackage = target.packageName,
            targetActivity = target.activityClass,
            targetUserSerial = target.userSerial,
        )
        val settings = LauncherSettings(
            wallpaperParallaxEnabled = false,
            contextualRecommendationsEnabled = false,
            perAppSwipeUpActions = mapOf(key.asCompactKey() to action),
        )
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<LauncherSettings>(json.encodeToString(settings))
        assertEquals(settings, decoded)
        assertEquals(target, decoded.perAppSwipeUpActions[key.asCompactKey()]?.targetComponentKey())

        val defaults = LauncherSettings()
        assertTrue(defaults.wallpaperParallaxEnabled)
        assertTrue(defaults.contextualRecommendationsEnabled)
        assertTrue(defaults.perAppSwipeUpActions.isEmpty())

        assertEquals(ShellOverlay.AppLibrary, ShellOverlay.AppLibrary)
        assertTrue(ShellOverlay.AppLibrary != ShellOverlay.None)

        val imageOverride = IconOverrideSpec(component = key, customImagePath = "/files/custom_icons/a.png")
        assertTrue(imageOverride.isCustomImage)
        assertFalse(imageOverride.isIconPackDrawable)

        val packOverride = IconOverrideSpec(component = key, iconPackPackage = "com.pack", drawableName = "ic_chat")
        assertFalse(packOverride.isCustomImage)
        assertTrue(packOverride.isIconPackDrawable)
    }

    @Test
    fun `SpotlightSearchEngine drops shortcuts whose package-user is absent from visible apps (Private Space lock or uninstall)`() {
        val personalMail = AppEntry(
            key = ComponentKey("com.google.android.gm", "Main", 0L),
            label = "Gmail",
            sortKey = "gmail",
        )
        val personalShortcut = ShortcutSearchResult(
            shortcut = AppShortcutItem(
                id = "compose_personal",
                packageName = "com.google.android.gm",
                userSerial = 0L,
                shortLabel = "Compose Personal",
                longLabel = "Compose Personal Email",
                isDynamic = true,
            ),
            appLabel = "Gmail",
        )
        val privateSamePackageShortcut = ShortcutSearchResult(
            shortcut = AppShortcutItem(
                id = "compose_private",
                packageName = "com.google.android.gm",
                userSerial = 20L,
                shortLabel = "Compose Private",
                longLabel = "Compose Private Email",
                isDynamic = true,
            ),
            appLabel = "Gmail",
        )
        val removedPrivateAppShortcut = ShortcutSearchResult(
            shortcut = AppShortcutItem(
                id = "compose_vault",
                packageName = "com.private.vault",
                userSerial = 20L,
                shortLabel = "Compose Vault",
                longLabel = "Compose Vault Note",
                isDynamic = true,
            ),
            appLabel = "Vault",
        )

        val result = SpotlightSearchEngine.search(
            query = "compose",
            apps = listOf(personalMail),
            shortcuts = listOf(personalShortcut, privateSamePackageShortcut, removedPrivateAppShortcut),
        )

        assertEquals(listOf(personalShortcut), result.matchingShortcuts)
    }

    @Test
    fun `SpotlightSearchEngine preserves valid CONTENT_FILTER_URI contacts matched by phone, email, nickname, or reversed name`() {
        val byPhone = ContactSearchResult(
            id = 1L,
            displayName = "Alice Tan",
            lookupUri = "content://contacts/lookup/1",
        )
        val byDirectName = ContactSearchResult(
            id = 2L,
            displayName = "0812 Hotline",
            lookupUri = "content://contacts/lookup/2",
        )
        val blankInvalid = ContactSearchResult(
            id = 3L,
            displayName = "   ",
            lookupUri = "content://contacts/lookup/3",
        )
        val duplicatePhone = ContactSearchResult(
            id = 1L,
            displayName = "Alice Tan",
            lookupUri = "content://contacts/lookup/1",
        )

        val result = SpotlightSearchEngine.search(
            query = "0812",
            apps = emptyList(),
            contacts = listOf(byPhone, byDirectName, blankInvalid, duplicatePhone),
        )

        // Direct display-name match ranks first; phone/nickname/reversed-name match is preserved (not dropped); blank/dup filtered.
        assertEquals(listOf(byDirectName, byPhone), result.matchingContacts)
    }

    private fun sampleWidget(
        id: Long,
        widgetId: Int,
        label: String,
        pageId: PageId = pageOne,
        cellX: Int = 0,
        cellY: Int = 1,
        spanX: Int = 2,
        spanY: Int = 2,
    ): WorkspaceItem.Widget = WorkspaceItem.Widget(
        id = ItemId(id),
        pageId = pageId,
        cellX = cellX,
        cellY = cellY,
        spanX = spanX,
        spanY = spanY,
        appWidgetId = AppWidgetId(widgetId),
        provider = ComponentKey("pkg.$widgetId", "Widget$widgetId", 0L),
        label = label,
    )
}
