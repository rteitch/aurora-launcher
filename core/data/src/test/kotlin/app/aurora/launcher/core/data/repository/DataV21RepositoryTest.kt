package app.aurora.launcher.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.backup.AuroraBackupPayload
import app.aurora.launcher.core.data.backup.BackupPageDto
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.SwipeDownAction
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DataV21RepositoryTest {

    @Test
    fun `AppCatalogRepositoryImpl computeNewlyAddedKeys returns empty on cold seed and detects new non-private apps`() {
        val existing = AppEntry(ComponentKey("pkg.existing", "Main", 0L), "Existing", "existing")
        val newPersonal = AppEntry(ComponentKey("pkg.new", "Main", 0L), "New App", "new app")
        val newWork = AppEntry(
            key = ComponentKey("pkg.work", "Main", 10L),
            label = "Work Mail",
            sortKey = "work mail",
            profileBadge = ProfileBadge.WORK,
        )
        val newPrivate = AppEntry(
            key = ComponentKey("pkg.private", "Main", 11L),
            label = "Private Vault",
            sortKey = "private vault",
            profileBadge = ProfileBadge.PRIVATE,
        )

        // Initial cold seed (empty prior catalog) must never trigger auto-add delta
        val coldSeedDelta = AppCatalogRepositoryImpl.computeNewlyAddedKeys(
            priorKeys = emptySet(),
            installed = listOf(existing, newPersonal, newPrivate),
        )
        assertTrue(coldSeedDelta.isEmpty())

        // Subsequent sync returns only newly added non-private keys (deduplicated)
        val delta = AppCatalogRepositoryImpl.computeNewlyAddedKeys(
            priorKeys = setOf(existing.key),
            installed = listOf(existing, newPersonal, newPersonal, newWork, newPrivate),
        )
        assertEquals(listOf(newPersonal.key, newWork.key), delta)
    }

    @Test
    fun `FakeAppCatalogRepository syncInstalledApps returns empty on cold seed and non-private delta afterward`() = runBlocking {
        val appA = AppEntry(ComponentKey("pkg.a", "Main", 0L), "Alpha", "alpha")
        val appB = AppEntry(ComponentKey("pkg.b", "Main", 0L), "Beta", "beta")
        val privateApp = AppEntry(
            key = ComponentKey("pkg.priv", "Main", 20L),
            label = "Private",
            sortKey = "private",
            profileBadge = ProfileBadge.PRIVATE,
        )

        val repo = FakeAppCatalogRepository()
        assertTrue(repo.syncInstalledApps(listOf(appA)).isEmpty())

        val secondSync = repo.syncInstalledApps(listOf(appA, appB, privateApp))
        assertEquals(listOf(appB.key), secondSync)

        val thirdSync = repo.syncInstalledApps(listOf(appA, appB, privateApp))
        assertTrue(thirdSync.isEmpty())
    }

    @Test
    fun `WorkspaceRepositoryImpl computeReorderedSnapshot and FakeWorkspaceRepository reorderPage update positions`() = runBlocking {
        val p1 = PageId(1L)
        val p2 = PageId(2L)
        val p3 = PageId(3L)
        val spec = GridSpec(4, 6, 4)
        val itemOnP3 = WorkspaceItem.App(
            id = ItemId(301L),
            placement = LeafPlacement.Desktop(p3, 0, 0),
            component = ComponentKey("pkg.three", "Main", 0L),
        )
        val initial = WorkspaceSnapshot(
            pages = listOf(
                WorkspacePage(p1, 0, emptyList()),
                WorkspacePage(p2, 1, emptyList()),
                WorkspacePage(p3, 2, listOf(itemOnP3)),
            ),
            dockItems = emptyList(),
            gridSpec = spec,
        )

        val reordered = WorkspaceRepositoryImpl.computeReorderedSnapshot(initial, p3, targetIndex = 0)
        assertNotNull(reordered)
        assertEquals(listOf(p3, p1, p2), reordered!!.pages.map { it.id })
        assertEquals(listOf(0, 1, 2), reordered.pages.map { it.position })
        assertEquals(listOf(itemOnP3), reordered.pages[0].items)

        assertNull(WorkspaceRepositoryImpl.computeReorderedSnapshot(initial, p2, targetIndex = 1))
        assertNull(WorkspaceRepositoryImpl.computeReorderedSnapshot(initial, PageId(99L), targetIndex = 0))

        val fakeRepo = FakeWorkspaceRepository(initial)
        assertTrue(fakeRepo.reorderPage(p3, 0))
        assertEquals(listOf(p3, p1, p2), fakeRepo.current.value.pages.map { it.id })
        assertEquals(listOf(0, 1, 2), fakeRepo.current.value.pages.map { it.position })

        assertFalse(fakeRepo.reorderPage(p3, 0))
        assertFalse(fakeRepo.reorderPage(PageId(99L), 1))
    }

    @Test
    fun `LauncherSettingsRepositoryImpl and BackupPayloadCodec preserve all v2_1 settings fields`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_ds_v21_").toFile()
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
            val key = ComponentKey("com.example.chat", "Main", 0L)

            repo.updateSettings {
                it.copy(
                    swipeDownAction = SwipeDownAction.NOTIFICATION_SHADE,
                    showDock = false,
                    showDockLabels = true,
                    hideStatusBarOnHome = true,
                    autoAddNewAppsToHome = false,
                    defaultHomePageId = 42L,
                    customAppLabels = mapOf(key.asCompactKey() to "Messages"),
                )
            }

            val persisted = repo.settings.first()
            assertEquals(SwipeDownAction.NOTIFICATION_SHADE, persisted.swipeDownAction)
            assertFalse(persisted.showDock)
            assertTrue(persisted.showDockLabels)
            assertTrue(persisted.hideStatusBarOnHome)
            assertFalse(persisted.autoAddNewAppsToHome)
            assertEquals(42L, persisted.defaultHomePageId)
            assertEquals(mapOf(key.asCompactKey() to "Messages"), persisted.customAppLabels)

            val payload = AuroraBackupPayload(
                exportedAtEpochMs = 1_780_000_000_000L,
                gridColumns = 4,
                gridRows = 6,
                dockSlots = 4,
                pages = listOf(BackupPageDto(42L, 0, emptyList())),
                dockItems = emptyList(),
                settings = persisted,
            )
            val encoded = BackupPayloadCodec.encode(payload)
            val decodedResult = BackupPayloadCodec.decodeAndValidate(encoded)
            assertTrue(decodedResult is SystemResult.Success)
            val decodedSettings = (decodedResult as SystemResult.Success).data.settings
            assertEquals(persisted, decodedSettings)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LauncherSettings persistence and backup codec round-trip all v2_2 and v2_3 fields and new wallpapers`() = runBlocking {
        val tempDir = Files.createTempDirectory("aurora_ds_v23_").toFile()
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

            val cases = listOf(
                Triple(WallpaperStyle.SOLAR_FLARE, HomeLayoutStyle.THUMB_REACH, FolderCoverStyle.LARGE_2X2),
                Triple(WallpaperStyle.MIDNIGHT_AURORA, HomeLayoutStyle.FOCUS_LIST, FolderCoverStyle.COVER_FIRST_APP),
                Triple(WallpaperStyle.PASTEL_SILK, HomeLayoutStyle.CLASSIC_GRID, FolderCoverStyle.GRID_3X3),
            )

            for ((style, layoutStyle, folderStyle) in cases) {
                repo.updateSettings {
                    it.copy(
                        onboardingCompleted = true,
                        wallpaperStyle = style,
                        depthEffectEnabled = false,
                        depthTiltParallaxEnabled = false,
                        homeLayoutStyle = layoutStyle,
                        iconVisualStyle = IconVisualStyle.LIQUID_GLASS,
                        monochromeIcons = false,
                        folderCoverStyle = folderStyle,
                        showBottomSearchPill = true,
                        wallpaperAdaptiveAccent = false,
                        wallpaperDimAlpha = 0.2f,
                        defaultHomePageId = 10L,
                    )
                }

                val persisted = repo.settings.first()
                assertEquals(style, persisted.wallpaperStyle)
                assertFalse(persisted.depthEffectEnabled)
                assertFalse(persisted.depthTiltParallaxEnabled)
                assertEquals(layoutStyle, persisted.homeLayoutStyle)
                assertEquals(IconVisualStyle.LIQUID_GLASS, persisted.iconVisualStyle)
                assertEquals(IconVisualStyle.LIQUID_GLASS, persisted.effectiveIconVisualStyle())
                assertEquals(folderStyle, persisted.folderCoverStyle)
                assertTrue(persisted.showBottomSearchPill)
                assertFalse(persisted.wallpaperAdaptiveAccent)

                val exportedSettings = BackupRepositoryImpl.sanitizeExportedSettings(persisted)
                val payload = AuroraBackupPayload(
                    exportedAtEpochMs = 1_790_000_000_000L,
                    gridColumns = 4,
                    gridRows = 6,
                    dockSlots = 4,
                    pages = listOf(BackupPageDto(10L, 0, emptyList())),
                    dockItems = emptyList(),
                    settings = exportedSettings,
                )
                val rawEncoded = BackupPayloadCodec.encode(payload)
                val encrypted = BackupCryptoEngine.encrypt(rawEncoded, "aurora-v23-pass".toCharArray())
                val decrypted = BackupCryptoEngine.decrypt(encrypted, "aurora-v23-pass".toCharArray())
                assertTrue(decrypted is SystemResult.Success)

                val decodedResult = BackupPayloadCodec.decodeAndValidate((decrypted as SystemResult.Success).data)
                assertTrue(decodedResult is SystemResult.Success)
                val decodedSettings = (decodedResult as SystemResult.Success).data.settings
                assertNotNull(decodedSettings)
                assertEquals(exportedSettings, decodedSettings)

                val sanitizedImport = BackupRepositoryImpl.sanitizeImportedSettings(
                    importedSettings = decodedSettings!!,
                    prev = LauncherSettings(biometricAppLockEnabled = true),
                    restoredPageIds = setOf(10L),
                    existingCustomPath = null,
                )
                assertTrue(sanitizedImport.biometricAppLockEnabled)
                assertEquals(style, sanitizedImport.wallpaperStyle)
                assertEquals(layoutStyle, sanitizedImport.homeLayoutStyle)
                assertEquals(IconVisualStyle.LIQUID_GLASS, sanitizedImport.iconVisualStyle)
                assertEquals(folderStyle, sanitizedImport.folderCoverStyle)
                assertTrue(sanitizedImport.showBottomSearchPill)
                assertFalse(sanitizedImport.wallpaperAdaptiveAccent)
                assertFalse(sanitizedImport.depthEffectEnabled)
                assertFalse(sanitizedImport.depthTiltParallaxEnabled)
                assertEquals(10L, sanitizedImport.defaultHomePageId)
            }

            // Audit guard: dangling defaultHomePageId, all-hidden pages, and out-of-range dim are sanitized on import
            val malformedImport = BackupRepositoryImpl.sanitizeImportedSettings(
                importedSettings = LauncherSettings(
                    defaultHomePageId = 999L,
                    hiddenPageIds = setOf(10L, 999L),
                    wallpaperDimAlpha = 1.5f,
                    dockSlots = 99,
                    iconSizeDp = 8,
                    iconVisualStyle = IconVisualStyle.MONOCHROME,
                    monochromeIcons = false,
                ),
                prev = LauncherSettings(),
                restoredPageIds = setOf(10L),
                existingCustomPath = null,
            )
            assertNull(malformedImport.defaultHomePageId)
            assertTrue(malformedImport.hiddenPageIds.isEmpty())
            assertEquals(0.55f, malformedImport.wallpaperDimAlpha, 0.0001f)
            assertEquals(6, malformedImport.dockSlots)
            assertEquals(40, malformedImport.iconSizeDp)
            assertTrue(malformedImport.monochromeIcons)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `older JSON backups missing v2_2 and v2_3 fields decode cleanly with backward-compatible defaults`() {
        val legacyBackupJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1750000000000,
              "gridColumns": 4,
              "gridRows": 6,
              "dockSlots": 4,
              "pages": [
                {
                  "id": 1,
                  "position": 0,
                  "items": []
                }
              ],
              "dockItems": [],
              "settings": {
                "onboardingCompleted": true,
                "themeMode": "DARK",
                "wallpaperStyle": "BOREALIS_TWILIGHT",
                "monochromeIcons": true
              }
            }
        """.trimIndent()

        val decodedResult = BackupPayloadCodec.decodeAndValidate(legacyBackupJson)
        assertTrue(decodedResult is SystemResult.Success)
        val settings = (decodedResult as SystemResult.Success).data.settings
        assertNotNull(settings)
        settings!!

        assertEquals(WallpaperStyle.BOREALIS_TWILIGHT, settings.wallpaperStyle)
        assertTrue(settings.depthEffectEnabled)
        assertTrue(settings.depthTiltParallaxEnabled)
        assertEquals(HomeLayoutStyle.CLASSIC_GRID, settings.homeLayoutStyle)
        assertNull(settings.iconVisualStyle)
        assertTrue(settings.monochromeIcons)
        assertEquals(IconVisualStyle.MONOCHROME, settings.effectiveIconVisualStyle())
        assertEquals(FolderCoverStyle.GRID_3X3, settings.folderCoverStyle)
        assertFalse(settings.showBottomSearchPill)
        assertTrue(settings.wallpaperAdaptiveAccent)

        val resilientDecoded = LauncherSettingsRepositoryImpl.decodeSettingsResilient(
            raw = """{"themeMode":"LIGHT","wallpaperStyle":"IVORY_MIST","monochromeIcons":false}""",
            json = BackupPayloadCodec.json,
        )
        assertEquals(WallpaperStyle.IVORY_MIST, resilientDecoded.wallpaperStyle)
        assertEquals(HomeLayoutStyle.CLASSIC_GRID, resilientDecoded.homeLayoutStyle)
        assertEquals(IconVisualStyle.ORIGINAL, resilientDecoded.effectiveIconVisualStyle())
        assertEquals(FolderCoverStyle.GRID_3X3, resilientDecoded.folderCoverStyle)
        assertFalse(resilientDecoded.showBottomSearchPill)
        assertTrue(resilientDecoded.wallpaperAdaptiveAccent)
        assertTrue(resilientDecoded.depthEffectEnabled)
        assertTrue(resilientDecoded.depthTiltParallaxEnabled)
    }
}
