package app.aurora.launcher.core.data.repository

import android.content.Context
import androidx.room.withTransaction
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.backup.AuroraBackupPayload
import app.aurora.launcher.core.data.backup.BackupPageDto
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
import app.aurora.launcher.core.data.db.AuroraDao
import app.aurora.launcher.core.data.db.AuroraDatabase
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AuroraDatabase,
    private val dao: AuroraDao,
    private val workspaceRepository: WorkspaceRepositoryImpl,
    private val settingsRepository: LauncherSettingsRepository,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
) : BackupRepository {

    override suspend fun exportBackupJson(
        currentSettings: LauncherSettings,
        passphrase: String?,
        isTabletViewport: Boolean,
    ): String {
        val gridSpec = currentSettings.effectiveGridSpec(isTabletViewport = isTabletViewport)
        val snapshot = workspaceRepository.loadCurrentSnapshot(gridSpec)
        val payload = AuroraBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            gridColumns = gridSpec.columns,
            gridRows = gridSpec.rows,
            dockSlots = gridSpec.dockSlots,
            pages = snapshot.pages.map { BackupPageDto(it.id.value, it.position, it.items) },
            dockItems = snapshot.dockItems,
            // Exclude biometric lock state and device-local custom wallpaper path (prd.md 9.5)
            settings = sanitizeExportedSettings(currentSettings),
        )
        val encoded = BackupPayloadCodec.encode(payload)
        return if (!passphrase.isNullOrBlank()) {
            BackupCryptoEngine.encrypt(encoded, passphrase.toCharArray())
        } else {
            encoded
        }
    }

    override suspend fun importBackupJson(rawJson: String, passphrase: String?): SystemResult<Int> {
        val jsonToDecode = if (BackupCryptoEngine.isEncrypted(rawJson)) {
            if (passphrase.isNullOrBlank()) {
                return SystemResult.Failure("Encrypted backup requires a passphrase")
            }
            when (val decRes = BackupCryptoEngine.decrypt(rawJson, passphrase.toCharArray())) {
                is SystemResult.Success -> decRes.data
                is SystemResult.Failure -> return decRes
            }
        } else {
            rawJson
        }

        val validated = when (val res = BackupPayloadCodec.decodeAndValidate(jsonToDecode)) {
            is SystemResult.Success -> res.data
            is SystemResult.Failure -> return res
        }

        val targetSpec = GridSpec(validated.gridColumns, validated.gridRows, validated.dockSlots)
        val installedKeys = dao.getApps().map {
            ComponentKey(it.packageName, it.activityClass, it.userSerial)
        }.toSet()
        val now = System.currentTimeMillis()

        val restoredSnapshot = GridOccupancyEngine.normalizeSnapshot(
            snapshot = WorkspaceSnapshot(
                pages = validated.pages.map {
                    WorkspacePage(
                        id = PageId(it.id),
                        position = it.position,
                        items = sanitizeImportedItems(it.items, installedKeys, now),
                    )
                },
                dockItems = sanitizeImportedItems(validated.dockItems, installedKeys, now),
                gridSpec = targetSpec,
            ),
            pruneEmptyPages = false,
        )

        database.withTransaction {
            val current = workspaceRepository.loadCurrentSnapshot(targetSpec)
            workspaceRepository.saveSnapshotInternal(current, reason = "Before backup import")
            workspaceRepository.persistSnapshotInternal(restoredSnapshot)
        }

        val restoredPageIds = restoredSnapshot.pages.map { it.id.value }.toSet()
        validated.settings?.let { importedSettings ->
            withContext(dispatchers.io) {
                settingsRepository.updateSettings { prev ->
                    val existingCustomPath = prev.customWallpaperPath?.takeIf { File(it).exists() }
                    sanitizeImportedSettings(
                        importedSettings = importedSettings,
                        prev = prev,
                        restoredPageIds = restoredPageIds,
                        existingCustomPath = existingCustomPath,
                    )
                }
            }
        }

        val itemCount = restoredSnapshot.pages.sumOf { it.items.size } + restoredSnapshot.dockItems.size
        return SystemResult.Success(itemCount)
    }

    override suspend fun wipeAllLocalData(): List<AppWidgetId> {
        val allocatedWidgets = dao.getWidgetInstances()
            .filterNot { it.appWidgetId < 0 || it.providerPackage == AuroraBuiltInWidget.PROVIDER_PACKAGE }
            .map { AppWidgetId(it.appWidgetId) }
        database.withTransaction {
            dao.deleteAllWidgets()
            dao.deleteAllShortcuts()
            dao.deleteAllWorkspaceItems()
            dao.deleteAllPages()
            dao.deleteAllAppEntries()
            dao.deleteAllIconOverrides()
            dao.deleteAllDailyUsage()
            dao.deleteAllUsageSlots()
            dao.clearSearchHistory()
            dao.deleteAllSnapshots()
        }
        withContext(dispatchers.io) {
            workspaceRepository.clearCloudLayoutMirror()
            runCatching {
                context.filesDir.listFiles()
                    ?.filter { it.name.startsWith("wallpaper_custom_") }
                    ?.forEach { it.delete() }
                File(context.filesDir, "custom_icons").deleteRecursively()
            }
        }
        settingsRepository.resetToDefaults()
        return allocatedWidgets
    }

    companion object {
        private const val MAX_WALLPAPER_DIM_ALPHA = 0.55f

        internal fun sanitizeImportedItems(
            items: List<WorkspaceItem>,
            installedKeys: Set<ComponentKey>,
            nowEpochMs: Long,
        ): List<WorkspaceItem> = items.map { item ->
            when (item) {
                is WorkspaceItem.App -> {
                    if (item.component in installedKeys) {
                        item.copy(orphanSinceEpochMs = null)
                    } else {
                        item.copy(orphanSinceEpochMs = nowEpochMs)
                    }
                }
                is WorkspaceItem.Folder -> {
                    item.copy(
                        children = item.children.map { child ->
                            if (child.component in installedKeys) {
                                child.copy(orphanSinceEpochMs = null)
                            } else {
                                child.copy(orphanSinceEpochMs = nowEpochMs)
                            }
                        },
                    )
                }
                is WorkspaceItem.Widget -> {
                    val status = if (AuroraBuiltInWidget.isBuiltIn(item.provider)) {
                        WidgetStatus.ACTIVE
                    } else {
                        WidgetStatus.PROVIDER_MISSING
                    }
                    item.copy(status = status)
                }
                is WorkspaceItem.WidgetStack -> {
                    item.copy(
                        widgets = item.widgets.map { w ->
                            val status = if (AuroraBuiltInWidget.isBuiltIn(w.provider)) {
                                WidgetStatus.ACTIVE
                            } else {
                                WidgetStatus.PROVIDER_MISSING
                            }
                            w.copy(status = status)
                        },
                    )
                }
                is WorkspaceItem.PinnedShortcut -> item
            }
        }

        internal fun sanitizeExportedSettings(currentSettings: LauncherSettings): LauncherSettings {
            val sanitizedStyle = if (currentSettings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE) {
                WallpaperStyle.BOREALIS_TWILIGHT
            } else {
                currentSettings.wallpaperStyle
            }
            return currentSettings.copy(
                biometricAppLockEnabled = false,
                wallpaperStyle = sanitizedStyle,
                customWallpaperPath = null,
                customWallpaperIsLight = false,
            )
        }

        internal fun sanitizeImportedSettings(
            importedSettings: LauncherSettings,
            prev: LauncherSettings,
            restoredPageIds: Set<Long>,
            existingCustomPath: String?,
        ): LauncherSettings {
            val resolvedWallpaperStyle = if (
                importedSettings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE &&
                existingCustomPath == null
            ) {
                WallpaperStyle.BOREALIS_TWILIGHT
            } else {
                importedSettings.wallpaperStyle
            }
            val safeDimAlpha = if (importedSettings.wallpaperDimAlpha.isFinite()) {
                importedSettings.wallpaperDimAlpha.coerceIn(0f, MAX_WALLPAPER_DIM_ALPHA)
            } else {
                0f
            }
            val safeDefaultPageId = importedSettings.defaultHomePageId?.takeIf { it in restoredPageIds }
            val filteredHiddenPages = importedSettings.hiddenPageIds.intersect(restoredPageIds)
            val safeHiddenPages = if (restoredPageIds.isNotEmpty() && filteredHiddenPages.size >= restoredPageIds.size) {
                emptySet()
            } else {
                filteredHiddenPages
            }
            val effectiveIconStyle = importedSettings.effectiveIconVisualStyle()
            return importedSettings.copy(
                onboardingCompleted = true,
                biometricAppLockEnabled = prev.biometricAppLockEnabled,
                customWallpaperPath = existingCustomPath,
                customWallpaperIsLight = if (existingCustomPath != null) prev.customWallpaperIsLight else false,
                wallpaperStyle = resolvedWallpaperStyle,
                wallpaperDimAlpha = safeDimAlpha,
                iconSizeDp = importedSettings.iconSizeDp.coerceIn(40, 84),
                dockSlots = importedSettings.dockSlots.coerceIn(4, 6),
                monochromeIcons = effectiveIconStyle == IconVisualStyle.MONOCHROME,
                defaultHomePageId = safeDefaultPageId,
                hiddenPageIds = safeHiddenPages,
            )
        }
    }
}
