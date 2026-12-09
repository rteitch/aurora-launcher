package app.aurora.launcher.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.backup.AuroraBackupPayload
import app.aurora.launcher.core.data.backup.BackupPageDto
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.SwipeDownAction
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
}
