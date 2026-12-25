package app.aurora.launcher.feature.widgets

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class IosBuiltInWidgetHelpersTest {

    @Test
    fun `resolveWorldClockZoneIds uses default 4 cities and dedupes local overlap`() {
        val jakartaDefaults = resolveWorldClockZoneIds(
            configuredZones = emptyList(),
            localZoneId = "Asia/Jakarta",
        )
        assertEquals(
            listOf("Asia/Jakarta", "Asia/Tokyo", "Europe/London", "America/New_York"),
            jakartaDefaults,
        )

        val tokyoDefaults = resolveWorldClockZoneIds(
            configuredZones = emptyList(),
            localZoneId = "Asia/Tokyo",
        )
        assertEquals(4, tokyoDefaults.size)
        assertEquals(4, tokyoDefaults.distinct().size)
        assertEquals("Asia/Tokyo", tokyoDefaults[0])
        assertTrue("Asia/Singapore" in tokyoDefaults)

        val sanitized = resolveWorldClockZoneIds(
            configuredZones = listOf("Europe/Paris", "Invalid/Zone", "Europe/Paris"),
            localZoneId = "Asia/Jakarta",
        )
        assertEquals(4, sanitized.size)
        assertEquals("Europe/Paris", sanitized[0])
        assertEquals(4, sanitized.distinct().size)
    }

    @Test
    fun `worldClockCityCode daytime check and hour offset format accurately`() {
        // Local zone shows real city abbreviation (not hardcoded "LOC").
        assertEquals("JKT", worldClockCityCode("Asia/Jakarta", "Asia/Jakarta"))
        assertEquals("TYO", worldClockCityCode("Asia/Tokyo", "Asia/Tokyo"))
        assertEquals("BKK", worldClockCityCode("Asia/Bangkok", "Asia/Jakarta"))
        assertEquals("MNL", worldClockCityCode("Asia/Manila", "Asia/Manila"))
        assertEquals("KUL", worldClockCityCode("Asia/Kuala_Lumpur", "Asia/Jakarta"))
        assertEquals("SGN", worldClockCityCode("Asia/Ho_Chi_Minh", "Asia/Jakarta"))
        assertEquals("DEL", worldClockCityCode("Asia/Kolkata", "Asia/Jakarta"))
        assertEquals("DEL", worldClockCityCode("Asia/Calcutta", "Asia/Jakarta"))
        assertEquals("YYZ", worldClockCityCode("America/Toronto", "Asia/Jakarta"))
        assertEquals("CHI", worldClockCityCode("America/Chicago", "America/Chicago"))
        assertEquals("UPG", worldClockCityCode("Asia/Makassar", "Asia/Jakarta"))
        assertEquals("DJJ", worldClockCityCode("Asia/Jayapura", "Asia/Jakarta"))
        assertNotEquals("LOC", worldClockCityCode("Asia/Jakarta", "Asia/Jakarta"))
        assertEquals("TYO", worldClockCityCode("Asia/Tokyo", "Asia/Jakarta"))
        assertEquals("LDN", worldClockCityCode("Europe/London", "Asia/Jakarta"))
        assertEquals("NYC", worldClockCityCode("America/New_York", "Asia/Jakarta"))
        assertEquals("SIN", worldClockCityCode("Asia/Singapore", "Asia/Jakarta"))
        assertEquals("SYD", worldClockCityCode("Australia/Sydney", "Asia/Jakarta"))

        assertFalse(isWorldClockDaytime(5))
        assertTrue(isWorldClockDaytime(6))
        assertTrue(isWorldClockDaytime(17))
        assertFalse(isWorldClockDaytime(18))

        assertEquals("+0h", formatWorldClockHourOffset(7 * 3600, 7 * 3600))
        assertEquals("+2h", formatWorldClockHourOffset(9 * 3600, 7 * 3600))
        assertEquals("-7h", formatWorldClockHourOffset(0, 7 * 3600))
        assertEquals("+5.5h", formatWorldClockHourOffset(5 * 3600 + 1800, 0))
        assertEquals("+5h45m", formatWorldClockHourOffset(5 * 3600 + 2700, 0))

        val idLocale = Locale("id", "ID")
        assertEquals("+0j", formatWorldClockHourOffset(7 * 3600, 7 * 3600, "%+dj", idLocale))
        assertEquals("+2j", formatWorldClockHourOffset(9 * 3600, 7 * 3600, "%+dj", idLocale))
        assertEquals("-7j", formatWorldClockHourOffset(0, 7 * 3600, "%+dj", idLocale))
        assertEquals("+5.5j", formatWorldClockHourOffset(5 * 3600 + 1800, 0, "%+dj", idLocale))
        assertEquals("+5j45m", formatWorldClockHourOffset(5 * 3600 + 2700, 0, "%+dj", idLocale))
    }

    @Test
    fun `focus timer formatting progress and preset cycling work accurately`() {
        assertEquals("00:00", formatFocusTimerSeconds(-10))
        assertEquals("00:00", formatFocusTimerSeconds(0))
        assertEquals("00:59", formatFocusTimerSeconds(59))
        assertEquals("01:00", formatFocusTimerSeconds(60))
        assertEquals("25:00", formatFocusTimerSeconds(1500))
        assertEquals("45:00", formatFocusTimerSeconds(2700))

        assertEquals(0f, computeFocusTimerProgress(100, 0), 0.0001f)
        assertEquals(0.5f, computeFocusTimerProgress(750, 1500), 0.0001f)
        assertEquals(1f, computeFocusTimerProgress(2000, 1500), 0.0001f)
        assertEquals(0f, computeFocusTimerProgress(-5, 1500), 0.0001f)

        assertEquals(15, nextFocusTimerPresetMinutes(5))
        assertEquals(25, nextFocusTimerPresetMinutes(15))
        assertEquals(45, nextFocusTimerPresetMinutes(25))
        assertEquals(5, nextFocusTimerPresetMinutes(45))
        assertEquals(5, nextFocusTimerPresetMinutes(99))
    }

    @Test
    fun `countdown day delta and accent normalization handle default future today and past dates`() {
        val today = LocalDate.of(2026, 12, 15).toEpochDay()

        assertEquals(today + 14L, resolveCountdownTargetEpochDay(0L, today))
        assertEquals(14L, computeCountdownDayDelta(0L, today))

        assertEquals(0L, computeCountdownDayDelta(today, today))
        assertEquals(30L, computeCountdownDayDelta(today + 30L, today))
        assertEquals(-5L, computeCountdownDayDelta(today - 5L, today))

        assertEquals(0, normalizeCountdownAccentIndex(0))
        assertEquals(3, normalizeCountdownAccentIndex(3))
        assertEquals(0, normalizeCountdownAccentIndex(4))
        assertEquals(3, normalizeCountdownAccentIndex(-1))
    }

    @Test
    fun `computePhotoInSampleSize caps dimensions at 1080px using powers of two`() {
        assertEquals(1, computePhotoInSampleSize(0, 0, 1080))
        assertEquals(1, computePhotoInSampleSize(800, 600, 1080))
        assertEquals(1, computePhotoInSampleSize(1080, 1080, 1080))
        assertEquals(2, computePhotoInSampleSize(1920, 1080, 1080))
        assertEquals(4, computePhotoInSampleSize(4032, 3024, 1080))
    }

    @Test
    fun `focus timer monotonic elapsedRealtime deadline computes exact remaining seconds`() {
        val startElapsedMs = 50_000L
        val endElapsedMs = computeFocusTimerEndElapsedRealtimeMs(startElapsedMs, 1500)
        assertEquals(1_550_000L, endElapsedMs)
        assertEquals(startElapsedMs, computeFocusTimerEndElapsedRealtimeMs(startElapsedMs, -10))

        // 10 minutes elapsed during screen-off / Doze / swipe -> exactly 15 minutes left.
        assertEquals(900, computeFocusTimerRemainingSeconds(endElapsedMs, startElapsedMs + 600_000L))
        // Ceil rounding preserves fractional second transitions cleanly.
        assertEquals(10, computeFocusTimerRemainingSeconds(20_000L, 10_000L))
        assertEquals(10, computeFocusTimerRemainingSeconds(20_000L, 10_999L))
        assertEquals(9, computeFocusTimerRemainingSeconds(20_000L, 11_000L))
        assertEquals(1, computeFocusTimerRemainingSeconds(20_000L, 19_999L))
        // Past deadline clamps cleanly to zero.
        assertEquals(0, computeFocusTimerRemainingSeconds(20_000L, 20_000L))
        assertEquals(0, computeFocusTimerRemainingSeconds(20_000L, 99_999L))
    }

    @Test
    fun `calendar weekday headers derive localized narrow labels Sunday first`() {
        assertEquals(
            listOf("S", "M", "T", "W", "T", "F", "S"),
            narrowWeekdayHeadersSundayFirst(Locale.US),
        )

        val indonesian = Locale("id", "ID")
        val idHeaders = narrowWeekdayHeadersSundayFirst(indonesian)
        assertEquals(7, idHeaders.size)
        assertTrue(idHeaders.all { it.isNotBlank() })
        assertEquals(DayOfWeek.SUNDAY.getDisplayName(TextStyle.NARROW, indonesian), idHeaders[0])
        assertEquals(DayOfWeek.WEDNESDAY.getDisplayName(TextStyle.NARROW, indonesian), idHeaders[3])
        assertEquals(DayOfWeek.FRIDAY.getDisplayName(TextStyle.NARROW, indonesian), idHeaders[5])
    }

    @Test
    fun `countdown safeLocalDateFromEpochDay guards corrupt extreme epoch days`() {
        val today = LocalDate.of(2026, 12, 15).toEpochDay()
        val maxDate = safeLocalDateFromEpochDay(Long.MAX_VALUE)
        val minDate = safeLocalDateFromEpochDay(Long.MIN_VALUE)
        assertEquals(9999, maxDate.year)
        assertEquals(1, minDate.year)
        assertTrue(resolveCountdownTargetEpochDay(Long.MAX_VALUE, today) <= maxDate.toEpochDay())
        assertTrue(resolveCountdownTargetEpochDay(Long.MIN_VALUE, today) >= minDate.toEpochDay())
    }

    @Test
    fun `notes max visible rows adapts to height and font scale and photo decode buckets stay bounded`() {
        assertEquals(0, computeNotesMaxVisibleRows(availableHeightDp = 120f, totalNotes = 0))
        val normalRows = computeNotesMaxVisibleRows(availableHeightDp = 110f, totalNotes = 10, fontScale = 1.0f)
        val largeFontRows = computeNotesMaxVisibleRows(availableHeightDp = 110f, totalNotes = 10, fontScale = 1.6f)
        val tallRows = computeNotesMaxVisibleRows(availableHeightDp = 280f, totalNotes = 10, fontScale = 1.0f)
        assertTrue(normalRows in 1..4)
        assertTrue(largeFontRows <= normalRows)
        assertTrue(tallRows > normalRows)

        assertEquals(420, bucketWidgetPhotoDecodePx(360))
        assertEquals(640, bucketWidgetPhotoDecodePx(520))
        assertEquals(840, bucketWidgetPhotoDecodePx(760))
        assertEquals(1080, bucketWidgetPhotoDecodePx(1200))
    }

    @Test
    fun `removeWidgetPhotoFromConfig deletes owned photo and evicts cache even when onSave cancels dialog scope`() = runTest {
        val tempFilesDir = Files.createTempDirectory("aurora_photo_widget_test_").toFile()
        val ownedDir = File(tempFilesDir, "widget_photos").apply { mkdirs() }
        val ownedPhoto = File(ownedDir, "photo_1.jpg").apply { writeText("img") }
        val externalPhoto = File(tempFilesDir, "external.jpg").apply { writeText("keep") }
        try {
            val testDispatcher = StandardTestDispatcher(testScheduler)
            val dialogScope = CoroutineScope(SupervisorJob() + testDispatcher)
            var cacheEvicted = false
            var savedCalled = false

            removeWidgetPhotoFromConfig(
                dialogScope = dialogScope,
                ioDispatcher = testDispatcher,
                deleteOwnedPhoto = { deleteWidgetPhotoFileIfOwnedInDir(tempFilesDir, ownedPhoto.absolutePath) },
                evictPhotoCache = { cacheEvicted = true },
                onSaveClearedConfig = {
                    savedCalled = true
                    dialogScope.cancel()
                },
            )
            advanceUntilIdle()

            assertTrue(savedCalled)
            assertFalse("Owned widget photo must be deleted even if onSave cancels dialogScope", ownedPhoto.exists())
            assertTrue("WidgetPhotoBitmapCache eviction must complete even if onSave cancels dialogScope", cacheEvicted)
            assertTrue(externalPhoto.exists())
        } finally {
            tempFilesDir.deleteRecursively()
        }
    }

    @Test
    fun `wall-clock persisted focus timer survives process death and signals completion`() {
        val startMs = 1_760_000_000_000L
        val deadlineMs = computeFocusTimerEndWallClockMs(startMs, remainingSeconds = 120)
        assertEquals(startMs + 120_000L, deadlineMs)
        assertEquals(60, computeFocusTimerRemainingSecondsWallClock(deadlineMs, startMs + 60_000L))
        assertEquals(0, computeFocusTimerRemainingSecondsWallClock(deadlineMs, startMs + 130_000L))

        val running = FocusTimerPersistedState(
            totalMinutes = 2,
            remainingSeconds = 120,
            isRunning = true,
            endWallClockMs = deadlineMs,
        )
        val (stillRunning, finishedEarly) = reconcilePersistedFocusTimer(running, startMs + 30_000L)
        assertFalse(finishedEarly)
        assertTrue(stillRunning.isRunning)
        assertEquals(90, stillRunning.remainingSeconds)

        val (finishedState, didFinish) = reconcilePersistedFocusTimer(running, startMs + 125_000L)
        assertTrue(didFinish)
        assertFalse(finishedState.isRunning)
        assertEquals(0, finishedState.remainingSeconds)
        assertEquals(0L, finishedState.endWallClockMs)

        val paused = FocusTimerPersistedState(totalMinutes = 5, remainingSeconds = 180, isRunning = false, endWallClockMs = 0L)
        val (reconciledPaused, pausedFinished) = reconcilePersistedFocusTimer(paused, startMs + 999_000L)
        assertFalse(pausedFinished)
        assertEquals(paused, reconciledPaused)
    }

    @Test
    fun `reconcilePersistedFocusTimer clamps and rebases deadline when device clock rolls backwards`() {
        val baseNowMs = 1_760_000_000_000L
        val running = FocusTimerPersistedState(
            totalMinutes = 5,
            remainingSeconds = 300,
            isRunning = true,
            endWallClockMs = baseNowMs + 300_000L,
        )
        val rolledBackNowMs = baseNowMs - 7_200_000L // clock jumped 2 hours backward
        val (reconciled, didFinish) = reconcilePersistedFocusTimer(running, rolledBackNowMs)
        assertFalse(didFinish)
        assertTrue(reconciled.isRunning)
        assertEquals(300, reconciled.remainingSeconds)
        assertEquals(rolledBackNowMs + 300_000L, reconciled.endWallClockMs)
    }

    @Test
    fun `FocusTimerPersistence gates on built-in ids and supports remove reuse and clearAll`() {
        val store = InMemoryFocusTimerStore()
        assertEquals("aurora_focus_timers", FocusTimerPersistence.PREFS_NAME)

        val stateA = FocusTimerPersistedState(
            totalMinutes = 15,
            remainingSeconds = 600,
            isRunning = true,
            endWallClockMs = 1_760_000_600_000L,
        )
        val stateB = FocusTimerPersistedState(
            totalMinutes = 45,
            remainingSeconds = 2000,
            isRunning = false,
            endWallClockMs = 0L,
        )

        // Non-built-in IDs (0 and positive system widget IDs) must be ignored.
        FocusTimerPersistence.saveToStore(store, 0, stateA)
        FocusTimerPersistence.saveToStore(store, 42, stateA)
        assertNull(FocusTimerPersistence.loadFromStore(store, 0))
        assertNull(FocusTimerPersistence.loadFromStore(store, 42))
        assertTrue(store.isEmpty())

        // Deleting a built-in timer removes only its own keys so reused ID (-1000) starts clean.
        FocusTimerPersistence.saveToStore(store, -1000, stateA)
        FocusTimerPersistence.saveToStore(store, -1001, stateB)
        assertEquals(stateA, FocusTimerPersistence.loadFromStore(store, -1000))
        assertEquals(stateB, FocusTimerPersistence.loadFromStore(store, -1001))

        FocusTimerPersistence.removeFromStore(store, -1000)
        assertNull(FocusTimerPersistence.loadFromStore(store, -1000))
        assertEquals(stateB, FocusTimerPersistence.loadFromStore(store, -1001))

        // Clearing all wipes every remaining timer entry.
        FocusTimerPersistence.clearAllInStore(store)
        assertNull(FocusTimerPersistence.loadFromStore(store, -1001))
        assertTrue(store.isEmpty())
    }

    @Test
    fun `countdown display title and locale date formatting respect Indonesian locale`() {
        assertEquals("Hari Target", resolveCountdownDisplayTitle("", "Hari Target"))
        assertEquals("Hari Target", resolveCountdownDisplayTitle("   ", "Hari Target"))
        assertEquals("Hari Target", resolveCountdownDisplayTitle("Target Day", "Hari Target"))
        assertEquals("Liburan Bali", resolveCountdownDisplayTitle("Liburan Bali", "Hari Target"))

        val targetDate = LocalDate.of(2027, 1, 8)
        assertEquals("Jan 8, 2027", formatCountdownTargetDate(targetDate, "MMM d, yyyy", Locale.US))
        assertEquals("8 Jan 2027", formatCountdownTargetDate(targetDate, "d MMM yyyy", Locale("id", "ID")))
    }

    @Test
    fun `photo cache cap and owned canonical file containment enforce bounds safely`() {
        val mb = 1024L * 1024L
        assertEquals(2 * 1024 * 1024, computeWidgetPhotoCacheMaxBytes(maxHeapBytes = 128L * mb, isLowRamDevice = false))
        assertEquals(2 * 1024 * 1024, computeWidgetPhotoCacheMaxBytes(maxHeapBytes = 192L * mb, isLowRamDevice = false))
        assertEquals(2 * 1024 * 1024, computeWidgetPhotoCacheMaxBytes(maxHeapBytes = 512L * mb, isLowRamDevice = true))
        assertEquals(5 * 1024 * 1024, computeWidgetPhotoCacheMaxBytes(maxHeapBytes = 512L * mb, isLowRamDevice = false))

        val tempFilesDir = Files.createTempDirectory("aurora_photo_contain_test_").toFile()
        val ownedDir = File(tempFilesDir, "widget_photos").apply { mkdirs() }
        val ownedPhoto = File(ownedDir, "photo_1.jpg").apply { writeText("ok") }
        val externalPhoto = File(tempFilesDir, "external.jpg").apply { writeText("no") }
        try {
            assertNotNull(resolveOwnedWidgetPhotoFile(tempFilesDir, ownedPhoto.absolutePath))
            assertNull(resolveOwnedWidgetPhotoFile(tempFilesDir, externalPhoto.absolutePath))
            assertNull(resolveOwnedWidgetPhotoFile(tempFilesDir, "${ownedDir.absolutePath}/../external.jpg"))
        } finally {
            tempFilesDir.deleteRecursively()
        }
    }
}

private class InMemoryFocusTimerStore : FocusTimerPrefsStore {
    private val map = mutableMapOf<String, Any>()

    fun isEmpty(): Boolean = map.isEmpty()

    override fun contains(key: String): Boolean = key in map
    override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
    override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue

    override fun putState(prefix: String, state: FocusTimerPersistedState) {
        map["${prefix}totalMinutes"] = state.totalMinutes
        map["${prefix}remainingSeconds"] = state.remainingSeconds
        map["${prefix}isRunning"] = state.isRunning
        map["${prefix}endWallClockMs"] = state.endWallClockMs
    }

    override fun removePrefix(prefix: String) {
        map.keys.removeAll { it.startsWith(prefix) }
    }

    override fun clear() {
        map.clear()
    }
}
