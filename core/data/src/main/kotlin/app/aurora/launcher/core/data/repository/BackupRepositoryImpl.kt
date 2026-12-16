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
import app.aurora.launcher.core.model.GridPreset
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepositoryImpl internal constructor(
    private val filesDirProvider: () -> File,
    private val dao: AuroraDao,
    private val workspaceRepository: WorkspaceRepositoryImpl,
    private val settingsRepository: LauncherSettingsRepository,
    private val dispatchers: AuroraDispatchers,
    private val transactionExecutor: suspend (suspend () -> Unit) -> Unit,
) : BackupRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        database: AuroraDatabase,
        dao: AuroraDao,
        workspaceRepository: WorkspaceRepositoryImpl,
        settingsRepository: LauncherSettingsRepository,
        dispatchers: AuroraDispatchers = AuroraDispatchers(),
    ) : this(
        filesDirProvider = { context.filesDir },
        dao = dao,
        workspaceRepository = workspaceRepository,
        settingsRepository = settingsRepository,
        dispatchers = dispatchers,
        transactionExecutor = { block -> database.withTransaction { block() } },
    )

    override suspend fun exportBackupJson(
        currentSettings: LauncherSettings,
        passphrase: String?,
        isTabletViewport: Boolean,
    ): String = withContext(dispatchers.default) {
        val gridSpec = currentSettings.effectiveGridSpec(isTabletViewport = isTabletViewport)
        val snapshot = withContext(dispatchers.io) {
            workspaceRepository.loadCurrentSnapshot(gridSpec)
        }
        val payload = AuroraBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            gridColumns = gridSpec.columns,
            gridRows = gridSpec.rows,
            dockSlots = gridSpec.dockSlots,
            pages = snapshot.pages.map { BackupPageDto(it.id.value, it.position, it.items) },
            dockItems = snapshot.dockItems,
            // Exclude biometric lock state and device-local file paths (prd.md 9.5)
            settings = sanitizeExportedSettings(currentSettings),
        )
        val encoded = BackupPayloadCodec.encode(payload)
        if (!passphrase.isNullOrBlank()) {
            BackupCryptoEngine.encrypt(encoded, passphrase.toCharArray())
        } else {
            encoded
        }
    }

    override suspend fun importBackupJson(rawJson: String, passphrase: String?): SystemResult<Int> =
        withContext(dispatchers.default) {
            val jsonToDecode = if (BackupCryptoEngine.isEncrypted(rawJson)) {
                if (passphrase.isNullOrBlank()) {
                    return@withContext SystemResult.Failure("Encrypted backup requires a passphrase")
                }
                when (val decRes = BackupCryptoEngine.decrypt(rawJson, passphrase.toCharArray())) {
                    is SystemResult.Success -> decRes.data
                    is SystemResult.Failure -> return@withContext decRes
                }
            } else {
                rawJson
            }

            val validated = when (val res = BackupPayloadCodec.decodeAndValidate(jsonToDecode)) {
                is SystemResult.Success -> res.data
                is SystemResult.Failure -> return@withContext res
            }

            val targetSpec = GridSpec(validated.gridColumns, validated.gridRows, validated.dockSlots)
            val (installedKeys, currentGridSpec) = withContext(dispatchers.io) {
                val keys = dao.getApps().map {
                    ComponentKey(it.packageName, it.activityClass, it.userSerial)
                }.toSet()
                val currentSettings = settingsRepository.currentSettingsOrNull()
                    ?: settingsRepository.settings.first()
                val existingDesktopItems = dao.getWorkspaceItems().filter { it.container == "DESKTOP" }
                val inferredTablet = currentSettings.adaptiveTabletGrid &&
                    currentSettings.gridPreset == GridPreset.GRID_4X6 &&
                    existingDesktopItems.any { it.cellX + it.spanX > GridPreset.GRID_4X6.columns }
                keys to currentSettings.effectiveGridSpec(isTabletViewport = inferredTablet)
            }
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

            withContext(dispatchers.io) {
                transactionExecutor {
                    val current = workspaceRepository.loadCurrentSnapshot(currentGridSpec)
                    workspaceRepository.saveSnapshotInternal(current, reason = "Before backup import")
                    workspaceRepository.persistSnapshotInternal(restoredSnapshot)
                }
            }

            val restoredPageIds = restoredSnapshot.pages.map { it.id.value }.toSet()
            validated.settings?.let { importedSettings ->
                withContext(dispatchers.io) {
                    settingsRepository.updateSettings { prev ->
                        val existingCustomPath = prev.customWallpaperPath?.takeIf { File(it).exists() }
                        val existingPhotoWidgetPath = prev.photoWidget.imagePath?.takeIf { File(it).exists() }
                        sanitizeImportedSettings(
                            importedSettings = importedSettings,
                            prev = prev,
                            restoredPageIds = restoredPageIds,
                            existingCustomPath = existingCustomPath,
                            existingPhotoWidgetPath = existingPhotoWidgetPath,
                        )
                    }
                }
            }

            val itemCount = restoredSnapshot.pages.sumOf { it.items.size } + restoredSnapshot.dockItems.size
            SystemResult.Success(itemCount)
        }

    override suspend fun wipeAllLocalData(): List<AppWidgetId> {
        val allocatedWidgets = withContext(dispatchers.io) {
            val allocated = dao.getWidgetInstances()
                .filterNot { it.appWidgetId < 0 || it.providerPackage == AuroraBuiltInWidget.PROVIDER_PACKAGE }
                .map { AppWidgetId(it.appWidgetId) }
            transactionExecutor {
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
            workspaceRepository.clearCloudLayoutMirror()
            runCatching {
                val filesDir = filesDirProvider()
                filesDir.listFiles()
                    ?.filter { it.name.startsWith("wallpaper_custom_") }
                    ?.forEach { it.delete() }
                File(filesDir, "custom_icons").deleteRecursively()
                File(filesDir, "widget_photos").deleteRecursively()
            }
            allocated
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
                photoWidget = currentSettings.photoWidget.copy(
                    imagePath = null,
                    updatedAtEpochMs = 0L,
                ),
            )
        }

        internal fun sanitizeImportedSettings(
            importedSettings: LauncherSettings,
            prev: LauncherSettings,
            restoredPageIds: Set<Long>,
            existingCustomPath: String?,
            existingPhotoWidgetPath: String? = null,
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
            val resolvedPhotoWidget = importedSettings.photoWidget.copy(
                imagePath = existingPhotoWidgetPath,
                updatedAtEpochMs = if (existingPhotoWidgetPath != null) prev.photoWidget.updatedAtEpochMs else 0L,
            )
            return importedSettings.copy(
                onboardingCompleted = true,
                biometricAppLockEnabled = prev.biometricAppLockEnabled,
                customWallpaperPath = existingCustomPath,
                customWallpaperIsLight = if (existingCustomPath != null) prev.customWallpaperIsLight else false,
                wallpaperStyle = resolvedWallpaperStyle,
                wallpaperDimAlpha = safeDimAlpha,
                iconSizeDp = importedSettings.iconSizeDp.coerceIn(52, 68),
                dockSlots = importedSettings.dockSlots.coerceIn(4, 5),
                monochromeIcons = effectiveIconStyle == IconVisualStyle.MONOCHROME,
                defaultHomePageId = safeDefaultPageId,
                hiddenPageIds = safeHiddenPages,
                photoWidget = resolvedPhotoWidget,
            )
        }
    }
}
