package app.aurora.launcher.feature.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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
        assertEquals("LOC", worldClockCityCode("Asia/Jakarta", "Asia/Jakarta"))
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
}
