package app.aurora.launcher.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraBuiltInWidgetTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `allCandidates exposes all eleven built-in iOS widgets with distinct classNames and valid sizePresets`() {
        val candidates = AuroraBuiltInWidget.allCandidates()
        assertEquals(BuiltInWidgetKind.entries.size, candidates.size)
        assertEquals(11, candidates.size)
        assertEquals(
            listOf(
                BuiltInWidgetKind.IOS_CLOCK,
                BuiltInWidgetKind.IOS_CALENDAR,
                BuiltInWidgetKind.IOS_BATTERIES,
                BuiltInWidgetKind.IOS_APP_SUGGESTIONS,
                BuiltInWidgetKind.IOS_NOTES,
                BuiltInWidgetKind.IOS_WORLD_CLOCK,
                BuiltInWidgetKind.IOS_PHOTOS,
                BuiltInWidgetKind.IOS_MEDIA_CONTROLS,
                BuiltInWidgetKind.IOS_FOCUS_TIMER,
                BuiltInWidgetKind.IOS_COUNTDOWN,
                BuiltInWidgetKind.IOS_SHORTCUTS,
            ),
            BuiltInWidgetKind.entries,
        )
        assertEquals(11, BuiltInWidgetKind.entries.map { it.className }.toSet().size)

        BuiltInWidgetKind.entries.zip(candidates).forEach { (kind, candidate) ->
            assertEquals(AuroraBuiltInWidget.providerFor(kind), candidate.provider)
            assertEquals(AuroraBuiltInWidget.APP_LABEL, candidate.appLabel)
            assertEquals(kind.defaultLabel, candidate.widgetLabel)
            assertEquals(kind.subtitle, candidate.description)
            assertEquals(kind.defaultSpanX, candidate.defaultSpanX)
            assertEquals(kind.defaultSpanY, candidate.defaultSpanY)
            assertEquals(kind.minSpanX, candidate.minSpanX)
            assertEquals(kind.minSpanY, candidate.minSpanY)
            assertEquals(kind.maxSpanX, candidate.maxSpanX)
            assertEquals(kind.maxSpanY, candidate.maxSpanY)
            assertFalse(candidate.hasConfigurationActivity)
            assertTrue(kind.sizePresets.isNotEmpty())
            assertTrue(kind.sizePresets.all { (x, y) -> x in kind.minSpanX..kind.maxSpanX && y in kind.minSpanY..kind.maxSpanY })
            assertTrue((kind.defaultSpanX to kind.defaultSpanY) in kind.sizePresets)
        }
    }

    @Test
    fun `providerFor and fromProvider round-trip built-in kinds and reject foreign providers`() {
        for (kind in BuiltInWidgetKind.entries) {
            val provider = AuroraBuiltInWidget.providerFor(kind)
            assertTrue(AuroraBuiltInWidget.isBuiltIn(provider))
            assertEquals(AuroraBuiltInWidget.PROVIDER_PACKAGE, provider.packageName)
            assertEquals(kind.className, provider.activityClass)
            assertEquals(0L, provider.userSerial)
            assertEquals(kind, AuroraBuiltInWidget.fromProvider(provider))
        }

        val foreign = ComponentKey("com.android.deskclock", "IosClockWidget", 0L)
        assertFalse(AuroraBuiltInWidget.isBuiltIn(foreign))
        assertNull(AuroraBuiltInWidget.fromProvider(foreign))

        val unknownBuiltIn = ComponentKey(AuroraBuiltInWidget.PROVIDER_PACKAGE, "UnknownWidget", 0L)
        assertTrue(AuroraBuiltInWidget.isBuiltIn(unknownBuiltIn))
        assertNull(AuroraBuiltInWidget.fromProvider(unknownBuiltIn))
    }

    @Test
    fun `candidateFor clamps requested spans within min and max bounds`() {
        val clampedSmall = AuroraBuiltInWidget.candidateFor(BuiltInWidgetKind.IOS_APP_SUGGESTIONS, spanX = 1, spanY = 1)
        assertEquals(4, clampedSmall.defaultSpanX)
        assertEquals(2, clampedSmall.defaultSpanY)

        val clampedLarge = AuroraBuiltInWidget.candidateFor(BuiltInWidgetKind.IOS_CLOCK, spanX = 6, spanY = 5)
        assertEquals(4, clampedLarge.defaultSpanX)
        assertEquals(2, clampedLarge.defaultSpanY)

        val validCustom = AuroraBuiltInWidget.candidateFor(BuiltInWidgetKind.IOS_CALENDAR, spanX = 4, spanY = 4)
        assertEquals(4, validCustom.defaultSpanX)
        assertEquals(4, validCustom.defaultSpanY)
    }

    @Test
    fun `allocateBuiltInWidgetId allocates collision-free negative IDs and isBuiltInId checks sign`() {
        val first = AuroraBuiltInWidget.allocateBuiltInWidgetId(emptySet())
        assertEquals(AppWidgetId(-1000), first)
        assertTrue(AuroraBuiltInWidget.isBuiltInId(first))

        val next = AuroraBuiltInWidget.allocateBuiltInWidgetId(setOf(-1000, -1001, 42))
        assertEquals(AppWidgetId(-1002), next)
        assertTrue(AuroraBuiltInWidget.isBuiltInId(next))

        assertFalse(AuroraBuiltInWidget.isBuiltInId(AppWidgetId(0)))
        assertFalse(AuroraBuiltInWidget.isBuiltInId(AppWidgetId(101)))
    }

    @Test
    fun `LauncherSettings quickNotes defaults empty and round-trips through JSON`() {
        val defaults = LauncherSettings()
        assertTrue(defaults.quickNotes.isEmpty())

        val notes = listOf(
            QuickNoteItem(id = "n1", text = "Buy coffee", completed = false, updatedAtEpochMs = 1_700_000_000_000L),
            QuickNoteItem(id = "n2", text = "Ship v2.9.0", completed = true, updatedAtEpochMs = 1_700_000_005_000L),
        )
        val withNotes = defaults.copy(quickNotes = notes)
        val encoded = json.encodeToString(withNotes)
        val decoded = json.decodeFromString<LauncherSettings>(encoded)
        assertEquals(notes, decoded.quickNotes)

        val legacyJson = """{"onboardingCompleted":true,"themeMode":"DARK"}"""
        val decodedLegacy = json.decodeFromString<LauncherSettings>(legacyJson)
        assertTrue(decodedLegacy.quickNotes.isEmpty())
    }

    @Test
    fun `CountdownWidgetConfig, PhotoWidgetConfig, and worldClockZones serialize cleanly with backward-compatible defaults`() {
        val defaultCountdown = CountdownWidgetConfig()
        assertEquals("Target Day", defaultCountdown.title)
        assertEquals(0L, defaultCountdown.targetEpochDay)
        assertEquals(0, defaultCountdown.accentIndex)

        val defaultPhoto = PhotoWidgetConfig()
        assertNull(defaultPhoto.imagePath)
        assertEquals("", defaultPhoto.caption)

        val defaults = LauncherSettings()
        assertTrue(defaults.worldClockZones.isEmpty())
        assertEquals(defaultCountdown, defaults.countdownWidget)
        assertEquals(defaultPhoto, defaults.photoWidget)

        val zones = listOf("Asia/Jakarta", "Asia/Tokyo", "Europe/London", "America/New_York")
        val countdown = CountdownWidgetConfig(
            title = "Launch Day",
            targetEpochDay = 20_815L,
            accentIndex = 2,
        )
        val photo = PhotoWidgetConfig(
            imagePath = "/data/user/0/app.aurora.launcher/files/photo_widget.jpg",
            caption = "Kyoto Dawn",
        )
        val configured = defaults.copy(
            worldClockZones = zones,
            countdownWidget = countdown,
            photoWidget = photo,
        )
        val decoded = json.decodeFromString<LauncherSettings>(json.encodeToString(configured))
        assertEquals(zones, decoded.worldClockZones)
        assertEquals(countdown, decoded.countdownWidget)
        assertEquals(photo, decoded.photoWidget)

        // Legacy JSON missing new fields decodes to exact defaults
        val legacyJson = """{"onboardingCompleted":true,"themeMode":"DARK"}"""
        val decodedLegacy = json.decodeFromString<LauncherSettings>(legacyJson)
        assertTrue(decodedLegacy.worldClockZones.isEmpty())
        assertEquals(CountdownWidgetConfig(), decodedLegacy.countdownWidget)
        assertEquals(PhotoWidgetConfig(), decodedLegacy.photoWidget)

        // Direct config JSON with empty objects uses field defaults
        assertEquals(CountdownWidgetConfig(), json.decodeFromString<CountdownWidgetConfig>("{}"))
        assertEquals(PhotoWidgetConfig(), json.decodeFromString<PhotoWidgetConfig>("{}"))
    }

    @Test
    fun `classifyBackupError maps backup failure messages to semantic codes`() {
        assertEquals(BackupErrorCode.WRONG_PASSWORD, classifyBackupError("Encrypted backup requires a passphrase"))
        assertEquals(BackupErrorCode.WRONG_PASSWORD, classifyBackupError("Decryption failed. Incorrect passphrase or corrupted file."))
        assertEquals(BackupErrorCode.WRONG_PASSWORD, classifyBackupError("AEAD tag mismatch"))
        assertEquals(BackupErrorCode.TOO_LARGE, classifyBackupError("Backup exceeds 5 MB security limit"))
        assertEquals(BackupErrorCode.TOO_LARGE, classifyBackupError("Encrypted backup envelope exceeds 7 MB security limit"))
        assertEquals(BackupErrorCode.TOO_LARGE, classifyBackupError("File is too large"))
        assertEquals(BackupErrorCode.LIMIT_EXCEEDED, classifyBackupError("Backup exceeds maximum of 15 pages"))
        assertEquals(BackupErrorCode.LIMIT_EXCEEDED, classifyBackupError("Backup item count (1200) exceeds limit (1000)"))
        assertEquals(BackupErrorCode.GENERIC, classifyBackupError("exportBackup invalid system state"))
        assertEquals(BackupErrorCode.INVALID_FORMAT, classifyBackupError("Invalid ciphertext payload size"))
        assertEquals(BackupErrorCode.INVALID_FORMAT, classifyBackupError("Invalid or corrupted backup JSON format"))
        assertEquals(BackupErrorCode.INVALID_FORMAT, classifyBackupError("Unsupported backup schema version: 9"))
        assertEquals(BackupErrorCode.INVALID_FORMAT, classifyBackupError("Unsupported encrypted backup envelope version: 99"))
        assertEquals(BackupErrorCode.INVALID_FORMAT, classifyBackupError("Payload is not an encrypted backup envelope"))
        assertEquals(BackupErrorCode.INVALID_FORMAT, classifyBackupError("Backup file is empty"))
        assertEquals(BackupErrorCode.GENERIC, classifyBackupError("Unexpected IO failure"))
    }

    @Test
    fun `built-in widget subtitles avoid brand-heavy phrasing`() {
        assertEquals(
            "Grid of your frequently used apps",
            BuiltInWidgetKind.IOS_APP_SUGGESTIONS.subtitle,
        )
        BuiltInWidgetKind.entries.forEach { kind ->
            assertFalse("${kind.name} subtitle contains iOS", kind.subtitle.contains("iOS", ignoreCase = true))
        }
    }
}
