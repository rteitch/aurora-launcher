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
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.NotificationBadgeStore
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
    private val cacheDirProvider: (() -> File)? = null,
    private val deleteFocusTimersPrefs: (() -> Unit)? = null,
    private val badgeStore: NotificationBadgeStore? = null,
    private val appCatalogRepository: AppCatalogRepository? = null,
) : BackupRepository {

    @Volatile
    private var additionalWipeCallback: (() -> Unit)? = null

    @Inject
    constructor(
        @ApplicationContext context: Context,
        database: AuroraDatabase,
        dao: AuroraDao,
        workspaceRepository: WorkspaceRepositoryImpl,
        settingsRepository: LauncherSettingsRepository,
        dispatchers: AuroraDispatchers = AuroraDispatchers(),
        badgeStore: NotificationBadgeStore,
        appCatalogRepository: AppCatalogRepository,
    ) : this(
        filesDirProvider = { context.filesDir },
        dao = dao,
        workspaceRepository = workspaceRepository,
        settingsRepository = settingsRepository,
        dispatchers = dispatchers,
        transactionExecutor = { block -> database.withTransaction { block() } },
        cacheDirProvider = { context.cacheDir },
        deleteFocusTimersPrefs = {
            try {
                context.deleteSharedPreferences(FOCUS_TIMERS_PREFS_NAME)
            } catch (_: Throwable) {
            }
        },
        badgeStore = badgeStore,
        appCatalogRepository = appCatalogRepository,
    )

    override fun setAdditionalWipeCallback(callback: (() -> Unit)?) {
        additionalWipeCallback = callback
    }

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
            val passphraseChars = passphrase.toCharArray()
            try {
                BackupCryptoEngine.encrypt(encoded, passphraseChars)
            } finally {
                passphraseChars.fill('\u0000')
            }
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
                val passphraseChars = passphrase.toCharArray()
                val decRes = try {
                    BackupCryptoEngine.decrypt(rawJson, passphraseChars)
                } finally {
                    passphraseChars.fill('\u0000')
                }
                when (decRes) {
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
            val (installedKeys, currentGridSpec, existingSystemWidgetIds) = withContext(dispatchers.io) {
                val keys = dao.getApps().map {
                    ComponentKey(it.packageName, it.activityClass, it.userSerial)
                }.toSet()
                val currentSettings = settingsRepository.currentSettingsOrNull()
                    ?: settingsRepository.settings.first()
                val existingDesktopItems = dao.getWorkspaceItems().filter { it.container == "DESKTOP" }
                val inferredTablet = currentSettings.adaptiveTabletGrid &&
                    currentSettings.gridPreset == GridPreset.GRID_4X6 &&
                    existingDesktopItems.any { it.cellX + it.spanX > GridPreset.GRID_4X6.columns }
                val liveSystemWidgetIds = dao.getWidgetInstances()
                    .filterNot { it.appWidgetId < 0 || it.providerPackage == AuroraBuiltInWidget.PROVIDER_PACKAGE }
                    .map { it.appWidgetId }
                    .toSet()
                Triple(keys, currentSettings.effectiveGridSpec(isTabletViewport = inferredTablet), liveSystemWidgetIds)
            }
            val now = System.currentTimeMillis()
            val sanitizeState = ImportSanitizeState(
                ownedSystemWidgetIds = existingSystemWidgetIds,
                nextSyntheticItemId = now,
            )

            val restoredSnapshot = GridOccupancyEngine.normalizeSnapshot(
                snapshot = WorkspaceSnapshot(
                    pages = validated.pages.map {
                        WorkspacePage(
                            id = PageId(it.id),
                            position = it.position,
                            items = sanitizeImportedItems(
                                items = it.items,
                                installedKeys = installedKeys,
                                nowEpochMs = now,
                                gridSpec = targetSpec,
                                state = sanitizeState,
                            ),
                        )
                    },
                    dockItems = sanitizeImportedItems(
                        items = validated.dockItems,
                        installedKeys = installedKeys,
                        nowEpochMs = now,
                        gridSpec = targetSpec,
                        state = sanitizeState,
                    ),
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
                    val filesDir = filesDirProvider()
                    settingsRepository.updateSettings { prev ->
                        val existingCustomPath = resolveOwnedCustomWallpaperPath(prev.customWallpaperPath, filesDir)
                        val existingPhotoWidgetPath = resolveOwnedWidgetPhotoPath(prev.photoWidget.imagePath, filesDir)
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
            appCatalogRepository?.clearTransientMetadata()
            badgeStore?.clearAll()
            deleteFocusTimersPrefs?.invoke()
            runCatching {
                val filesDir = filesDirProvider()
                filesDir.listFiles()
                    ?.filter { it.name.startsWith(CUSTOM_WALLPAPER_PREFIX) }
                    ?.forEach { it.delete() }
                File(filesDir, CUSTOM_ICONS_DIR).deleteRecursively()
                File(filesDir, WIDGET_PHOTOS_DIR).deleteRecursively()
            }
            runCatching {
                cacheDirProvider?.invoke()?.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".tmp") }
                    ?.forEach { it.delete() }
            }
            runCatching { additionalWipeCallback?.invoke() }
            allocated
        }
        settingsRepository.resetToDefaults()
        return allocatedWidgets
    }

    internal class ImportSanitizeState(
        val ownedSystemWidgetIds: Set<Int>? = null,
        var nextSyntheticItemId: Long = 1_000_000L,
        val usedItemIds: MutableSet<Long> = HashSet(),
        val usedWidgetIds: MutableSet<Int> = HashSet(),
        var nextSyntheticMissingWidgetId: Int = SYNTHETIC_MISSING_WIDGET_ID_BASE,
    ) {
        fun allocateUniqueItemId(requested: ItemId): ItemId {
            var candidate = requested.value
            if (candidate <= 0L || !usedItemIds.add(candidate)) {
                do {
                    candidate = ++nextSyntheticItemId
                } while (!usedItemIds.add(candidate))
            }
            return ItemId(candidate)
        }

        fun allocateBuiltInWidgetId(requested: AppWidgetId): AppWidgetId {
            return if (AuroraBuiltInWidget.isBuiltInId(requested) && usedWidgetIds.add(requested.value)) {
                requested
            } else {
                val allocated = AuroraBuiltInWidget.allocateBuiltInWidgetId(usedWidgetIds)
                usedWidgetIds.add(allocated.value)
                allocated
            }
        }

        fun allocateMissingSystemWidgetId(requested: AppWidgetId): AppWidgetId {
            val isAllowedOwned = ownedSystemWidgetIds == null || requested.value in ownedSystemWidgetIds
            if (requested.value > 0 && isAllowedOwned && usedWidgetIds.add(requested.value)) {
                return requested
            }
            var candidate = nextSyntheticMissingWidgetId
            while (candidate in usedWidgetIds || (ownedSystemWidgetIds != null && candidate in ownedSystemWidgetIds)) {
                candidate++
            }
            nextSyntheticMissingWidgetId = candidate + 1
            usedWidgetIds.add(candidate)
            return AppWidgetId(candidate)
        }
    }

    companion object {
        internal const val FOCUS_TIMERS_PREFS_NAME = "aurora_focus_timers"
        private const val CUSTOM_WALLPAPER_PREFIX = "wallpaper_custom_"
        private const val CUSTOM_ICONS_DIR = "custom_icons"
        private const val WIDGET_PHOTOS_DIR = "widget_photos"
        private const val MAX_WALLPAPER_DIM_ALPHA = 0.55f
        private const val MAX_FOLDER_TITLE_LEN = 32
        private const val MAX_LABEL_LEN = 64
        private const val MAX_SHORTCUT_ID_LEN = 128
        private const val MAX_QUICK_NOTES = 50
        private const val MAX_QUICK_NOTE_LEN = 160
        private const val MAX_CUSTOM_APP_LABELS = 500
        private const val MAX_CUSTOM_APP_LABEL_LEN = 40
        private const val MAX_WORLD_CLOCK_ZONES = 4
        private const val MAX_KEY_LEN = 256
        private const val MAX_PER_APP_SWIPE_ACTIONS = 500
        private const val SYNTHETIC_MISSING_WIDGET_ID_BASE = 1_000_000

        private fun sanitizeText(raw: String, maxLen: Int): String =
            raw.filterNot { it.isISOControl() }.trim().take(maxLen)

        internal fun resolveOwnedCustomWallpaperPath(path: String?, filesDir: File): String? {
            if (path.isNullOrBlank()) return null
            return runCatching {
                val ownedDir = filesDir.canonicalFile
                val candidate = File(path).canonicalFile
                if (candidate.parentFile == ownedDir &&
                    candidate.name.startsWith(CUSTOM_WALLPAPER_PREFIX) &&
                    candidate.isFile
                ) {
                    candidate.absolutePath
                } else {
                    null
                }
            }.getOrNull()
        }

        internal fun resolveOwnedWidgetPhotoPath(path: String?, filesDir: File): String? {
            if (path.isNullOrBlank()) return null
            return runCatching {
                val ownedDir = File(filesDir, WIDGET_PHOTOS_DIR).canonicalFile
                val candidate = File(path).canonicalFile
                if (candidate.parentFile == ownedDir && candidate.isFile) {
                    candidate.absolutePath
                } else {
                    null
                }
            }.getOrNull()
        }

        internal fun sanitizeImportedItems(
            items: List<WorkspaceItem>,
            installedKeys: Set<ComponentKey>,
            nowEpochMs: Long,
        ): List<WorkspaceItem> = sanitizeImportedItems(
            items = items,
            installedKeys = installedKeys,
            nowEpochMs = nowEpochMs,
            gridSpec = GridSpec(8, 8, 7),
            state = ImportSanitizeState(nextSyntheticItemId = nowEpochMs),
        )

        internal fun sanitizeImportedItems(
            items: List<WorkspaceItem>,
            installedKeys: Set<ComponentKey>,
            nowEpochMs: Long,
            gridSpec: GridSpec,
            state: ImportSanitizeState,
        ): List<WorkspaceItem> = items.mapNotNull { item ->
            when (item) {
                is WorkspaceItem.App -> {
                    if (item.component.packageName.isBlank() || item.component.activityClass.isBlank()) {
                        return@mapNotNull null
                    }
                    item.copy(
                        id = state.allocateUniqueItemId(item.id),
                        orphanSinceEpochMs = if (item.component in installedKeys) null else nowEpochMs,
                    )
                }
                is WorkspaceItem.Folder -> {
                    val safeFolderId = state.allocateUniqueItemId(item.id)
                    val safeTitle = sanitizeText(item.title, MAX_FOLDER_TITLE_LEN).ifEmpty { "Folder" }
                    item.copy(
                        id = safeFolderId,
                        title = safeTitle,
                        children = item.children.mapNotNull { child ->
                            if (child.component.packageName.isBlank() || child.component.activityClass.isBlank()) {
                                return@mapNotNull null
                            }
                            child.copy(
                                id = state.allocateUniqueItemId(child.id),
                                orphanSinceEpochMs = if (child.component in installedKeys) null else nowEpochMs,
                            )
                        },
                    )
                }
                is WorkspaceItem.Widget -> sanitizeWidget(item, gridSpec, state)
                is WorkspaceItem.WidgetStack -> {
                    val safeStackId = state.allocateUniqueItemId(item.id)
                    val safeSpanX = item.spanX.coerceIn(1, gridSpec.columns)
                    val safeSpanY = item.spanY.coerceIn(1, gridSpec.rows)
                    val safeCellX = item.cellX.coerceIn(0, (gridSpec.columns - safeSpanX).coerceAtLeast(0))
                    val safeCellY = item.cellY.coerceIn(0, (gridSpec.rows - safeSpanY).coerceAtLeast(0))
                    val safeWidgets = item.widgets.mapNotNull { w ->
                        sanitizeWidget(w, gridSpec, state)
                    }
                    if (safeWidgets.isEmpty()) return@mapNotNull null
                    item.copy(
                        id = safeStackId,
                        cellX = safeCellX,
                        cellY = safeCellY,
                        spanX = safeSpanX,
                        spanY = safeSpanY,
                        activeIndex = item.activeIndex.coerceIn(0, safeWidgets.lastIndex),
                        widgets = safeWidgets,
                    )
                }
                is WorkspaceItem.PinnedShortcut -> {
                    val safeShortcutId = sanitizeText(item.shortcutId, MAX_SHORTCUT_ID_LEN)
                    val safePkg = item.packageName.trim().take(MAX_KEY_LEN)
                    if (safeShortcutId.isEmpty() || safePkg.isEmpty()) return@mapNotNull null
                    item.copy(
                        id = state.allocateUniqueItemId(item.id),
                        shortcutId = safeShortcutId,
                        packageName = safePkg,
                        label = sanitizeText(item.label, MAX_LABEL_LEN),
                    )
                }
            }
        }

        private fun sanitizeWidget(
            widget: WorkspaceItem.Widget,
            gridSpec: GridSpec,
            state: ImportSanitizeState,
        ): WorkspaceItem.Widget? {
            if (widget.provider.packageName.isBlank() || widget.provider.activityClass.isBlank()) {
                return null
            }
            val isBuiltIn = AuroraBuiltInWidget.isBuiltIn(widget.provider)
            val status = if (isBuiltIn) WidgetStatus.ACTIVE else WidgetStatus.PROVIDER_MISSING
            val safeWidgetId = if (isBuiltIn) {
                state.allocateBuiltInWidgetId(widget.appWidgetId)
            } else {
                state.allocateMissingSystemWidgetId(widget.appWidgetId)
            }
            val safeSpanX = widget.spanX.coerceIn(1, gridSpec.columns)
            val safeSpanY = widget.spanY.coerceIn(1, gridSpec.rows)
            val safeCellX = widget.cellX.coerceIn(0, (gridSpec.columns - safeSpanX).coerceAtLeast(0))
            val safeCellY = widget.cellY.coerceIn(0, (gridSpec.rows - safeSpanY).coerceAtLeast(0))
            val safeMinSpanX = widget.minSpanX.coerceIn(1, safeSpanX)
            val safeMinSpanY = widget.minSpanY.coerceIn(1, safeSpanY)
            val safeMaxSpanX = widget.maxSpanX.coerceIn(safeSpanX, gridSpec.columns)
            val safeMaxSpanY = widget.maxSpanY.coerceIn(safeSpanY, gridSpec.rows)
            return widget.copy(
                id = state.allocateUniqueItemId(widget.id),
                cellX = safeCellX,
                cellY = safeCellY,
                spanX = safeSpanX,
                spanY = safeSpanY,
                minSpanX = safeMinSpanX,
                minSpanY = safeMinSpanY,
                maxSpanX = safeMaxSpanX,
                maxSpanY = safeMaxSpanY,
                appWidgetId = safeWidgetId,
                label = sanitizeText(widget.label, MAX_LABEL_LEN),
                status = status,
            )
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
            val safeQuickNotes = importedSettings.quickNotes
                .mapNotNull { note ->
                    val text = sanitizeText(note.text, MAX_QUICK_NOTE_LEN)
                    val id = sanitizeText(note.id, MAX_LABEL_LEN)
                    if (text.isEmpty() || id.isEmpty()) null else note.copy(id = id, text = text)
                }
                .take(MAX_QUICK_NOTES)
            val safeCustomLabels = LinkedHashMap<String, String>()
            for ((k, v) in importedSettings.customAppLabels) {
                if (safeCustomLabels.size >= MAX_CUSTOM_APP_LABELS) break
                val safeKey = k.trim()
                val safeVal = sanitizeText(v, MAX_CUSTOM_APP_LABEL_LEN)
                if (safeKey.isNotEmpty() && safeKey.length <= MAX_KEY_LEN && safeVal.isNotEmpty()) {
                    safeCustomLabels[safeKey] = safeVal
                }
            }
            val safeWorldClockZones = importedSettings.worldClockZones
                .map { sanitizeText(it, MAX_LABEL_LEN) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(MAX_WORLD_CLOCK_ZONES)
            val safePerAppSwipe = LinkedHashMap<String, app.aurora.launcher.core.model.PerAppSwipeAction>()
            for ((k, v) in importedSettings.perAppSwipeUpActions) {
                if (safePerAppSwipe.size >= MAX_PER_APP_SWIPE_ACTIONS) break
                val safeKey = k.trim()
                if (safeKey.isNotEmpty() && safeKey.length <= MAX_KEY_LEN) {
                    safePerAppSwipe[safeKey] = v.copy(
                        targetPackage = v.targetPackage?.trim()?.take(MAX_KEY_LEN)?.takeIf { it.isNotEmpty() },
                        targetActivity = v.targetActivity?.trim()?.take(MAX_KEY_LEN)?.takeIf { it.isNotEmpty() },
                    )
                }
            }
            val safeCountdown = importedSettings.countdownWidget.copy(
                title = sanitizeText(importedSettings.countdownWidget.title, 48),
                accentIndex = ((importedSettings.countdownWidget.accentIndex % 4) + 4) % 4,
            )
            val resolvedPhotoWidget = importedSettings.photoWidget.copy(
                imagePath = existingPhotoWidgetPath,
                caption = sanitizeText(importedSettings.photoWidget.caption, 60),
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
                selectedIconPackPackage = importedSettings.selectedIconPackPackage?.trim()?.take(MAX_KEY_LEN)?.takeIf { it.isNotEmpty() },
                monochromeIcons = effectiveIconStyle == IconVisualStyle.MONOCHROME,
                defaultHomePageId = safeDefaultPageId,
                hiddenPageIds = safeHiddenPages,
                quickNotes = safeQuickNotes,
                customAppLabels = safeCustomLabels,
                worldClockZones = safeWorldClockZones,
                perAppSwipeUpActions = safePerAppSwipe,
                countdownWidget = safeCountdown,
                photoWidget = resolvedPhotoWidget,
            )
        }
    }
}
