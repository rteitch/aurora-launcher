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
        assertEquals("MAN", worldClockCityCode("Asia/Manila", "Asia/Manila"))
        assertEquals("CHI", worldClockCityCode("America/Chicago", "America/Chicago"))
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
}
