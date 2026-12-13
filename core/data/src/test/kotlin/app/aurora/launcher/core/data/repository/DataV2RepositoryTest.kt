package app.aurora.launcher.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.sqlite.db.SupportSQLiteDatabase
import app.aurora.launcher.core.data.db.AppUsageSlotEntity
import app.aurora.launcher.core.data.db.AuroraDatabase
import app.aurora.launcher.core.data.db.IconOverrideEntity
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.DayTimeBucket
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.testing.FakeAppCatalogRepository
import app.aurora.launcher.core.testing.FakeWorkspaceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files

class DataV2RepositoryTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    @Test
    fun `LauncherSettingsRepositoryImpl isolates sensitive keys into local-only DataStore and clears both on reset`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_ds_split_").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val cloudStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "aurora_launcher_settings.preferences_pb") },
            )
            val localStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "aurora_local_only.preferences_pb") },
            )
            val repo = LauncherSettingsRepositoryImpl(cloudStore, localStore)

            repo.updateSettings {
                it.copy(
                    themeMode = ThemeMode.DARK,
                    wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                    biometricAppLockEnabled = true,
                    customWallpaperPath = "/data/user/0/app.aurora.launcher/files/wallpaper_custom_1.jpg",
                    customWallpaperIsLight = true,
                )
            }

            // Merged settings flow returns all fields intact
            val merged = repo.settings.first()
            assertEquals(ThemeMode.DARK, merged.themeMode)
            assertTrue(merged.biometricAppLockEnabled)
            assertEquals("/data/user/0/app.aurora.launcher/files/wallpaper_custom_1.jpg", merged.customWallpaperPath)
            assertTrue(merged.customWallpaperIsLight)

            // Cloud-backed DataStore MUST NOT contain sensitive/device-local fields
            val rawCloudJson = cloudStore.data.first()[LauncherSettingsRepositoryImpl.SETTINGS_JSON_KEY]
            assertNotNull(rawCloudJson)
            val cloudDecoded = json.decodeFromString<LauncherSettings>(rawCloudJson!!)
            assertEquals(ThemeMode.DARK, cloudDecoded.themeMode)
            assertFalse(cloudDecoded.biometricAppLockEnabled)
            assertNull(cloudDecoded.customWallpaperPath)
            assertFalse(cloudDecoded.customWallpaperIsLight)

            // Local-only DataStore holds the sensitive/device-local fields
            val localPrefs = localStore.data.first()
            assertEquals(true, localPrefs[LauncherSettingsRepositoryImpl.LOCAL_BIOMETRIC_LOCK_KEY])
            assertEquals(
                "/data/user/0/app.aurora.launcher/files/wallpaper_custom_1.jpg",
                localPrefs[LauncherSettingsRepositoryImpl.LOCAL_CUSTOM_WALLPAPER_PATH_KEY],
            )
            assertEquals(true, localPrefs[LauncherSettingsRepositoryImpl.LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY])

            // Wipe / reset clears BOTH stores
            repo.resetToDefaults()
            val afterReset = repo.settings.first()
            assertFalse(afterReset.biometricAppLockEnabled)
            assertNull(afterReset.customWallpaperPath)
            assertFalse(afterReset.customWallpaperIsLight)
            assertNull(cloudStore.data.first()[LauncherSettingsRepositoryImpl.SETTINGS_JSON_KEY])
            assertNull(localStore.data.first()[LauncherSettingsRepositoryImpl.LOCAL_CUSTOM_WALLPAPER_PATH_KEY])
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LauncherSettingsRepositoryImpl seamlessly migrates legacy sensitive keys on first read and scrubs cloud store`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_ds_migrate_").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val cloudStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "aurora_launcher_settings.preferences_pb") },
            )
            val localStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "aurora_local_only.preferences_pb") },
            )

            // Simulate pre-v2.0 user who had sensitive keys persisted inside the single legacy DataStore
            val legacySettings = LauncherSettings(
                onboardingCompleted = true,
                themeMode = ThemeMode.LIGHT,
                biometricAppLockEnabled = true,
                customWallpaperPath = "/legacy/wallpaper_custom_42.jpg",
                customWallpaperIsLight = true,
            )
            cloudStore.edit { prefs ->
                prefs[LauncherSettingsRepositoryImpl.SETTINGS_JSON_KEY] = json.encodeToString(legacySettings)
            }

            val repo = LauncherSettingsRepositoryImpl(cloudStore, localStore)
            val readSettings = repo.settings.first()

            // Zero data loss for existing user
            assertTrue(readSettings.onboardingCompleted)
            assertEquals(ThemeMode.LIGHT, readSettings.themeMode)
            assertTrue(readSettings.biometricAppLockEnabled)
            assertEquals("/legacy/wallpaper_custom_42.jpg", readSettings.customWallpaperPath)
            assertTrue(readSettings.customWallpaperIsLight)

            // Migrated into local_only and scrubbed from cloud DataStore
            val localPrefs = localStore.data.first()
            assertEquals(true, localPrefs[LauncherSettingsRepositoryImpl.LOCAL_MIGRATED_KEY])
            assertEquals(true, localPrefs[LauncherSettingsRepositoryImpl.LOCAL_BIOMETRIC_LOCK_KEY])
            assertEquals("/legacy/wallpaper_custom_42.jpg", localPrefs[LauncherSettingsRepositoryImpl.LOCAL_CUSTOM_WALLPAPER_PATH_KEY])
            assertEquals(true, localPrefs[LauncherSettingsRepositoryImpl.LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY])

            val scrubbedCloud = json.decodeFromString<LauncherSettings>(
                cloudStore.data.first()[LauncherSettingsRepositoryImpl.SETTINGS_JSON_KEY]!!,
            )
            assertTrue(scrubbedCloud.onboardingCompleted)
            assertFalse(scrubbedCloud.biometricAppLockEnabled)
            assertNull(scrubbedCloud.customWallpaperPath)
            assertFalse(scrubbedCloud.customWallpaperIsLight)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `IconOverrideEntity and AppUsageSlotEntity map cleanly to domain models`() {
        val key = ComponentKey("com.example.mail", "MainActivity", 10L)
        val spec = IconOverrideSpec(
            component = key,
            iconPackPackage = "com.nordic.pack",
            drawableName = "ic_mail_minimal",
            customImagePath = null,
        )
        val entity = spec.toEntity()
        assertEquals("com.example.mail", entity.packageName)
        assertEquals("MainActivity", entity.activityClass)
        assertEquals(10L, entity.userSerial)
        assertEquals(spec, entity.toDomain())

        val customEntity = IconOverrideEntity(
            packageName = key.packageName,
            activityClass = key.activityClass,
            userSerial = 0L,
            packId = "",
            drawableName = "   ",
            customImagePath = "/files/custom_icons/mail.png",
        )
        val customDomain = customEntity.toDomain()
        assertNull(customDomain.iconPackPackage)
        assertNull(customDomain.drawableName)
        assertEquals("/files/custom_icons/mail.png", customDomain.customImagePath)

        val validSlot = AppUsageSlotEntity(
            packageName = key.packageName,
            activityClass = key.activityClass,
            userSerial = 0L,
            timeBucket = "EVENING",
            launchCount = 4,
            lastLaunchAt = 123_456L,
        ).toDomainSignal()
        assertNotNull(validSlot)
        assertEquals(DayTimeBucket.EVENING, validSlot!!.timeBucket)
        assertEquals(4, validSlot.launchCount)

        val unknownSlot = AppUsageSlotEntity(
            packageName = key.packageName,
            activityClass = key.activityClass,
            userSerial = 0L,
            timeBucket = "UNKNOWN_BUCKET",
            launchCount = 1,
            lastLaunchAt = 123_456L,
        ).toDomainSignal()
        assertNull(unknownSlot)
    }

    @Test
    fun `FakeAppCatalogRepository supports icon overrides and contextual recommendations`() = runBlocking {
        val appA = AppEntry(ComponentKey("pkg.a", "Main", 0L), "Alpha", "alpha")
        val appB = AppEntry(ComponentKey("pkg.b", "Main", 0L), "Beta", "beta")
        val repo = FakeAppCatalogRepository(listOf(appA, appB))

        val overrideSpec = IconOverrideSpec(
            component = appA.key,
            customImagePath = "/tmp/alpha.png",
        )
        repo.setIconOverride(overrideSpec)
        assertEquals(mapOf(appA.key to overrideSpec), repo.iconOverrides.first())

        repo.clearIconOverride(appA.key)
        assertTrue(repo.iconOverrides.first().isEmpty())

        val now = System.currentTimeMillis()
        repo.recordAppLaunch(appB.key, now)
        repo.recordAppLaunch(appB.key, now + 1_000L)
        val recs = repo.contextualRecommendedApps.first()
        assertEquals(listOf(appB.key, appA.key), recs.map { it.key })
    }

    @Test
    fun `FakeWorkspaceRepository supports reorderWidgetStack and unstackWidget`() = runBlocking {
        val pageOne = PageId(1L)
        val spec = GridSpec(4, 6, 4)
        val w1 = WorkspaceItem.Widget(
            id = ItemId(11L),
            pageId = pageOne,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            appWidgetId = AppWidgetId(101),
            provider = ComponentKey("pkg.clock", "Clock", 0L),
            label = "Clock",
        )
        val w2 = w1.copy(id = ItemId(12L), appWidgetId = AppWidgetId(102), label = "Weather")
        val stack = WorkspaceItem.WidgetStack(
            id = ItemId(10L),
            pageId = pageOne,
            cellX = 0,
            cellY = 1,
            spanX = 2,
            spanY = 2,
            activeIndex = 0,
            widgets = listOf(w1, w2),
        )
        val repo = FakeWorkspaceRepository(
            WorkspaceSnapshot(
                pages = listOf(WorkspacePage(pageOne, 0, listOf(stack))),
                dockItems = emptyList(),
                gridSpec = spec,
            ),
        )

        assertTrue(repo.reorderWidgetStack(ItemId(10L), fromIndex = 0, toIndex = 1))
        val reordered = repo.current.value.pages[0].items.single() as WorkspaceItem.WidgetStack
        assertEquals(listOf(w2.id, w1.id), reordered.widgets.map { it.id })

        assertTrue(repo.unstackWidget(ItemId(10L), childWidgetId = w1.id, gridSpec = spec, reservePage0TopRow = true))
        val desktopWidgets = repo.current.value.pages[0].items.filterIsInstance<WorkspaceItem.Widget>()
        assertEquals(2, desktopWidgets.size)
        assertTrue(repo.current.value.pages[0].items.none { it is WorkspaceItem.WidgetStack })
    }

    @Test
    fun `MIGRATION_1_2 drops partial index before validation, creates app_usage_slot, and migrates icon_override`() {
        val executedSql = mutableListOf<String>()
        val recordingDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        AuroraDatabase.MIGRATION_1_2.migrate(recordingDb)

        assertTrue(executedSql.any { it.contains("DROP INDEX IF EXISTS `uq_item_cell`") })
        assertTrue(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS `app_usage_slot`") })
        assertTrue(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS `icon_override_v2`") })
        assertTrue(executedSql.any { it.contains("INSERT INTO `icon_override_v2`") })
        assertTrue(executedSql.any { it.contains("DROP TABLE `icon_override`") })
        assertTrue(executedSql.any { it.contains("ALTER TABLE `icon_override_v2` RENAME TO `icon_override`") })
    }
}
