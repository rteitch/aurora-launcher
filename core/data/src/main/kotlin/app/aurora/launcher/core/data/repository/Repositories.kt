package app.aurora.launcher.core.data.repository

import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.DropResolution
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.WidgetPlacementResult
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WorkspaceSnapshot
import kotlinx.coroutines.flow.Flow

data class SnapshotSummary(
    val id: Long,
    val reason: String,
    val createdAtEpochMs: Long,
)

data class ProfileEnvironmentState(
    val hasWorkProfile: Boolean = false,
    val workProfileUserSerial: Long? = null,
    val isWorkProfilePaused: Boolean = false,
    val hasPrivateSpace: Boolean = false,
    val privateSpaceUserSerial: Long? = null,
    val isPrivateSpaceLocked: Boolean = false,
)

interface LauncherSettingsRepository {
    val settings: Flow<LauncherSettings>
    fun currentSettingsOrNull(): LauncherSettings? = null
    suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings)
    suspend fun resetToDefaults()
}

interface AppCatalogRepository {
    val allApps: Flow<List<AppEntry>>
    fun cachedAppsOrNull(): List<AppEntry>? = null
    val recentlyAddedApps: Flow<List<AppEntry>>
    val frequentlyUsedApps: Flow<List<AppEntry>>
    val contextualRecommendedApps: Flow<List<AppEntry>> get() = frequentlyUsedApps
    val iconOverrides: Flow<Map<ComponentKey, IconOverrideSpec>> get() = kotlinx.coroutines.flow.flowOf(emptyMap())
    val isPrivateSpaceLocked: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    val profileEnvironment: Flow<ProfileEnvironmentState> get() = kotlinx.coroutines.flow.flowOf(ProfileEnvironmentState())
    suspend fun syncInstalledApps(
        installed: List<AppEntry>,
        isPrivateSpaceLocked: Boolean = false,
        profileEnvironment: ProfileEnvironmentState = ProfileEnvironmentState(isPrivateSpaceLocked = isPrivateSpaceLocked),
    ): List<ComponentKey>
    suspend fun purgePrivateSpaceApps(): Boolean
    suspend fun recordAppLaunch(key: ComponentKey, epochMs: Long = System.currentTimeMillis())
    suspend fun setAppHidden(key: ComponentKey, hidden: Boolean)
    suspend fun setAppLocked(key: ComponentKey, locked: Boolean)
    suspend fun setCategoryOverride(key: ComponentKey, group: LibraryGroup?)
    suspend fun setIconOverride(spec: IconOverrideSpec) {}
    suspend fun clearIconOverride(key: ComponentKey) {}
    suspend fun pruneIconOverridesForRemovedPackages(removed: Set<RemovedPackage>): List<String> = emptyList()
    fun clearTransientMetadata() {}
}

interface WorkspaceRepository {
    fun observeWorkspace(gridSpecFlow: Flow<GridSpec>): Flow<WorkspaceSnapshot>
    fun cachedSnapshotOrNull(gridSpec: GridSpec): WorkspaceSnapshot? = null
    val snapshots: Flow<List<SnapshotSummary>>
    suspend fun seedInitialWorkspaceIfEmpty(
        installedApps: List<AppEntry>,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = true,
        preferredDockKeys: List<ComponentKey> = emptyList(),
        preferredDockKeysProvider: (suspend () -> List<ComponentKey>)? = null,
    ): Boolean
    suspend fun applyDrop(snapshot: WorkspaceSnapshot, resolution: DropResolution)
    suspend fun applyDropAndPack(
        snapshot: WorkspaceSnapshot,
        resolution: DropResolution,
        autoReflow: Boolean,
        reservePage0TopRow: Boolean = false,
        smartHeaderPageId: PageId? = null,
    )
    suspend fun addAppToHome(
        component: ComponentKey,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = true,
        allowDuplicate: Boolean = false,
        isPrivateSpace: Boolean = false,
    ): Boolean
    suspend fun removeItemFromHome(
        itemId: ItemId,
        gridSpec: GridSpec? = null,
    ): List<AppWidgetId>
    suspend fun extractChildFromFolder(
        childItemId: ItemId,
        reservePage0TopRow: Boolean = true,
        gridSpec: GridSpec? = null,
    ): Boolean
    suspend fun renameFolder(folderId: ItemId, newTitle: String)
    suspend fun sortFolderAlphabetically(
        folderId: ItemId,
        customAppLabels: Map<String, String> = emptyMap(),
        gridSpec: GridSpec? = null,
    )
    suspend fun addAppsToFolder(
        folderId: ItemId,
        components: List<ComponentKey>,
        gridSpec: GridSpec? = null,
    ): Int = 0
    suspend fun placeWidget(
        candidate: WidgetProviderCandidate,
        appWidgetId: AppWidgetId,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        needsConfig: Boolean,
        reservePage0TopRow: Boolean = false,
    ): ItemId?
    suspend fun placeWidgetWithResult(
        candidate: WidgetProviderCandidate,
        appWidgetId: AppWidgetId,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        needsConfig: Boolean,
        reservePage0TopRow: Boolean = false,
    ): WidgetPlacementResult? {
        placeWidget(
            candidate = candidate,
            appWidgetId = appWidgetId,
            preferredPageId = preferredPageId,
            gridSpec = gridSpec,
            needsConfig = needsConfig,
            reservePage0TopRow = reservePage0TopRow,
        )
        return null
    }
    suspend fun markWidgetConfigured(appWidgetId: AppWidgetId)
    suspend fun resizeWidget(itemId: ItemId, newSpanX: Int, newSpanY: Int, gridSpec: GridSpec): Boolean
    suspend fun setWidgetStackActiveIndex(stackId: ItemId, activeIndex: Int)
    suspend fun reorderWidgetStack(
        stackId: ItemId,
        fromIndex: Int,
        toIndex: Int,
        gridSpec: GridSpec? = null,
    ): Boolean = false
    suspend fun unstackWidget(
        stackId: ItemId,
        childWidgetId: ItemId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = false,
    ): Boolean = false
    suspend fun pinShortcut(
        shortcutId: String,
        packageName: String,
        userSerial: Long,
        label: String,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = false,
    ): Boolean
    suspend fun packWorkspace(
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = false,
        smartHeaderPageId: PageId? = null,
    ): Boolean
    suspend fun sortPage(
        pageId: PageId,
        order: PageSortOrder,
        labelByItemId: Map<ItemId, String>,
        categoryByItemId: Map<ItemId, String> = emptyMap(),
        reservePage0TopRow: Boolean = false,
        gridSpec: GridSpec? = null,
        smartHeaderPageId: PageId? = null,
    ): Boolean
    suspend fun clearPage0TopRowForSmartHeader(
        gridSpec: GridSpec,
        smartHeaderPageId: PageId? = null,
    ) {}
    suspend fun addPage(gridSpec: GridSpec): PageId
    suspend fun addPageIfBelowLimit(gridSpec: GridSpec): PageId? = addPage(gridSpec)
    suspend fun deletePage(
        pageId: PageId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = false,
    ): Boolean
    suspend fun reorderPage(
        pageId: PageId,
        targetIndex: Int,
        gridSpec: GridSpec? = null,
    ): Boolean = false
    suspend fun addAppToSpecificPage(
        component: ComponentKey,
        pageId: PageId,
        gridSpec: GridSpec,
        reservePage0TopRow: Boolean = false,
    ): Boolean
    suspend fun restoreSnapshot(snapshot: WorkspaceSnapshot): Boolean
    suspend fun reflowToGrid(
        currentSpec: GridSpec,
        targetSpec: GridSpec,
        reservePage0TopRow: Boolean = false,
    )
    suspend fun restoreLatestSnapshot(): Boolean
    suspend fun restoreLatestSnapshotWithSpec(): GridSpec? = null
    suspend fun restoreSnapshotById(snapshotId: Long): Boolean
    suspend fun restoreSnapshotByIdWithSpec(snapshotId: Long): GridSpec? = null
    fun acquireDragLease(
        draggedKey: ComponentKey?,
        onDraggedSourceRemoved: () -> Unit,
        onDeferredOrphanedWidgetIds: ((List<AppWidgetId>) -> Unit)? = null,
    ): AutoCloseable
    suspend fun reconcileInstalledPackages(
        presentKeys: Set<ComponentKey>,
        uninstalledPackages: Set<String> = emptySet(),
        nowEpochMs: Long = System.currentTimeMillis(),
        removedPackages: Set<RemovedPackage> = emptySet(),
        gridSpec: GridSpec? = null,
    ): List<AppWidgetId>
}

interface SearchHistoryRepository {
    val recentQueries: Flow<List<String>>
    suspend fun recordQuery(query: String)
    suspend fun clearHistory()
}

interface BackupRepository {
    suspend fun exportBackupJson(currentSettings: LauncherSettings): String =
        exportBackupJson(currentSettings, null, false)
    suspend fun exportBackupJson(currentSettings: LauncherSettings, passphrase: String?): String =
        exportBackupJson(currentSettings, passphrase, false)
    suspend fun exportBackupJson(
        currentSettings: LauncherSettings,
        passphrase: String?,
        isTabletViewport: Boolean,
    ): String
    suspend fun importBackupJson(rawJson: String): SystemResult<Int> = importBackupJson(rawJson, null)
    suspend fun importBackupJson(rawJson: String, passphrase: String?): SystemResult<Int>
    suspend fun wipeAllLocalData(): List<AppWidgetId>
    fun setAdditionalWipeCallback(callback: (() -> Unit)?) {}
}
