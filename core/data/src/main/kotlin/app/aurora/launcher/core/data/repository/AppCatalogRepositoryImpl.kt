package app.aurora.launcher.core.data.repository

import androidx.room.withTransaction
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.db.AppEntryEntity
import app.aurora.launcher.core.data.db.AppUsageDailyEntity
import app.aurora.launcher.core.data.db.AppUsageSlotEntity
import app.aurora.launcher.core.data.db.AuroraDao
import app.aurora.launcher.core.data.db.AuroraDatabase
import app.aurora.launcher.core.data.db.IconOverrideEntity
import app.aurora.launcher.core.data.db.SearchHistoryEntity
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContextualRecommendationEngine
import app.aurora.launcher.core.model.DayTimeBucket
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.RemovedPackage
import app.aurora.launcher.core.model.UsageSlotSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppCatalogRepositoryImpl internal constructor(
    private val dao: AuroraDao,
    private val dispatchers: AuroraDispatchers,
    private val transactionExecutor: suspend (suspend () -> Unit) -> Unit,
) : AppCatalogRepository {

    @Inject
    constructor(
        database: AuroraDatabase,
        dao: AuroraDao,
        dispatchers: AuroraDispatchers,
    ) : this(
        dao = dao,
        dispatchers = dispatchers,
        transactionExecutor = { block -> database.withTransaction { block() } },
    )

    private val repoScope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val syncMutex = Mutex()
    private val lastPruneEpochMs = AtomicLong(0L)
    private data class RetainedAppMetadata(
        val userGroupOverride: String?,
        val isHidden: Boolean,
        val isLocked: Boolean,
        val launchCount: Int,
        val lastLaunchAt: Long?,
        val savedAtEpochMs: Long,
        val isPrivate: Boolean,
    )
    private val transientMetadataLock = Any()
    private val transientRemovedMetadata = LinkedHashMap<ComponentKey, RetainedAppMetadata>()
    @Volatile
    private var cachedApps: List<AppEntry>? = null

    override fun cachedAppsOrNull(): List<AppEntry>? = cachedApps

    override val allApps: Flow<List<AppEntry>> = dao.observeApps()
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()
        .onEach { cachedApps = it }
        .flowOn(dispatchers.default)
        .shareIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 60_000L),
            replay = 1,
        )

    override val recentlyAddedApps: Flow<List<AppEntry>> = allApps
        .map { list ->
            list.filter { !it.isHidden }
                .sortedByDescending { it.installTimeEpochMs }
                .take(8)
        }
        .distinctUntilChanged()
        .flowOn(dispatchers.default)

    override val frequentlyUsedApps: Flow<List<AppEntry>> = allApps
        .map { list ->
            list.filter { !it.isHidden && it.launchCount > 0 }
                .sortedWith(
                    compareByDescending<AppEntry> { it.launchCount }
                        .thenByDescending { it.lastLaunchEpochMs ?: 0L },
                )
                .take(8)
        }
        .distinctUntilChanged()
        .flowOn(dispatchers.default)

    override val contextualRecommendedApps: Flow<List<AppEntry>> = combine(
        allApps,
        dao.observeUsageSlots(),
    ) { apps, slotEntities ->
        val now = System.currentTimeMillis()
        val currentBucket = ContextualRecommendationEngine.bucketForEpochMs(now)
        val signals = slotEntities.mapNotNull { it.toDomainSignal() }
        ContextualRecommendationEngine.rankRecommendations(
            apps = apps,
            slotSignals = signals,
            currentBucket = currentBucket,
            nowEpochMs = now,
            limit = 8,
        )
    }
        .distinctUntilChanged()
        .flowOn(dispatchers.default)

    override val iconOverrides: Flow<Map<ComponentKey, IconOverrideSpec>> = dao.observeIconOverrides()
        .map { rows ->
            rows.associate { entity ->
                val spec = entity.toDomain()
                spec.component to spec
            }
        }
        .distinctUntilChanged()
        .flowOn(dispatchers.default)
        .shareIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 60_000L),
            replay = 1,
        )

    private val _isPrivateSpaceLocked = MutableStateFlow(false)
    override val isPrivateSpaceLocked: Flow<Boolean> = _isPrivateSpaceLocked.asStateFlow()

    private val _profileEnvironment = MutableStateFlow(ProfileEnvironmentState())
    override val profileEnvironment: Flow<ProfileEnvironmentState> = _profileEnvironment.asStateFlow()

    override suspend fun syncInstalledApps(
        installed: List<AppEntry>,
        isPrivateSpaceLocked: Boolean,
        profileEnvironment: ProfileEnvironmentState,
    ): List<ComponentKey> = syncMutex.withLock {
        val effectivePrivateLocked = isPrivateSpaceLocked || profileEnvironment.isPrivateSpaceLocked
        _isPrivateSpaceLocked.value = effectivePrivateLocked
        _profileEnvironment.value = profileEnvironment.copy(isPrivateSpaceLocked = effectivePrivateLocked)
        val existingByKey = dao.getApps().associateBy {
            ComponentKey(it.packageName, it.activityClass, it.userSerial)
        }
        val nowMs = System.currentTimeMillis()
        synchronized(transientMetadataLock) {
            transientRemovedMetadata.entries.removeAll { (_, meta) ->
                nowMs - meta.savedAtEpochMs > RETAINED_METADATA_TTL_MS
            }
        }
        val newlyAdded = computeNewlyAddedKeys(existingByKey.keys, installed)
        val changedOrNew = ArrayList<AppEntryEntity>()
        val incomingKeys = HashSet<ComponentKey>(installed.size * 2)
        for (incoming in installed) {
            incomingKeys.add(incoming.key)
            val prev = existingByKey[incoming.key]
            val retained = if (prev == null) {
                synchronized(transientMetadataLock) { transientRemovedMetadata.remove(incoming.key) }
            } else {
                null
            }
            val candidate = AppEntryEntity(
                packageName = incoming.key.packageName,
                activityClass = incoming.key.activityClass,
                userSerial = incoming.key.userSerial,
                label = incoming.label,
                labelSortKey = incoming.sortKey,
                category = incoming.systemCategory,
                libraryGroup = incoming.libraryGroup.name,
                userGroupOverride = prev?.userGroupOverride ?: retained?.userGroupOverride ?: incoming.userGroupOverride?.name,
                isHidden = prev?.isHidden ?: retained?.isHidden ?: incoming.isHidden,
                isLocked = prev?.isLocked ?: retained?.isLocked ?: incoming.isLocked,
                isSystem = incoming.isSystemApp,
                isSuspended = incoming.isSuspended,
                isQuietPaused = incoming.isQuietModePaused,
                profileBadge = incoming.profileBadge.name,
                installTime = incoming.installTimeEpochMs,
                updateTime = incoming.updateTimeEpochMs,
                launchCount = prev?.launchCount ?: retained?.launchCount ?: incoming.launchCount,
                lastLaunchAt = prev?.lastLaunchAt ?: retained?.lastLaunchAt ?: incoming.lastLaunchEpochMs,
            )
            if (prev == null || prev != candidate) {
                changedOrNew.add(candidate)
            }
        }
        val removedKeys = existingByKey.keys.filter { it !in incomingKeys }
        if (changedOrNew.isEmpty() && removedKeys.isEmpty()) {
            return@withLock newlyAdded
        }
        synchronized(transientMetadataLock) {
            for (oldKey in removedKeys) {
                val prev = existingByKey[oldKey] ?: continue
                val hasCustomMetadata = prev.isHidden ||
                    prev.isLocked ||
                    prev.userGroupOverride != null ||
                    prev.launchCount > 0 ||
                    prev.lastLaunchAt != null
                if (hasCustomMetadata) {
                    transientRemovedMetadata.remove(oldKey)
                    transientRemovedMetadata[oldKey] = RetainedAppMetadata(
                        userGroupOverride = prev.userGroupOverride,
                        isHidden = prev.isHidden,
                        isLocked = prev.isLocked,
                        launchCount = prev.launchCount,
                        lastLaunchAt = prev.lastLaunchAt,
                        savedAtEpochMs = nowMs,
                        isPrivate = prev.profileBadge == ProfileBadge.PRIVATE.name,
                    )
                    while (transientRemovedMetadata.size > MAX_RETAINED_METADATA_ENTRIES) {
                        val eldest = transientRemovedMetadata.keys.firstOrNull() ?: break
                        transientRemovedMetadata.remove(eldest)
                    }
                }
            }
        }
        transactionExecutor {
            for (oldKey in removedKeys) {
                dao.deleteAppEntry(oldKey.packageName, oldKey.activityClass, oldKey.userSerial)
                dao.deleteUsageSlotsForApp(oldKey.packageName, oldKey.activityClass, oldKey.userSerial)
            }
            if (changedOrNew.isNotEmpty()) {
                dao.upsertApps(changedOrNew)
            }
        }
        newlyAdded
    }

    override suspend fun purgePrivateSpaceApps(): Boolean = syncMutex.withLock {
        synchronized(transientMetadataLock) {
            transientRemovedMetadata.entries.removeAll { (_, meta) -> meta.isPrivate }
        }
        val privateApps = dao.getApps().filter { it.profileBadge == ProfileBadge.PRIVATE.name }
        if (privateApps.isEmpty()) return@withLock false
        transactionExecutor {
            dao.deletePrivateSpaceApps()
            for (app in privateApps) {
                dao.deleteUsageSlotsForApp(app.packageName, app.activityClass, app.userSerial)
            }
        }
        true
    }

    override suspend fun recordAppLaunch(key: ComponentKey, epochMs: Long) {
        val epochDay = epochMs / MILLIS_PER_DAY
        val timeBucket = ContextualRecommendationEngine.bucketForEpochMs(epochMs)
        val shouldPrune = shouldPruneUsageTables(epochMs)
        transactionExecutor {
            dao.incrementLaunchCount(key.packageName, key.activityClass, key.userSerial, epochMs)
            val prevDaily = dao.getDailyUsage(key.packageName, epochDay)
            dao.upsertDailyUsage(
                AppUsageDailyEntity(
                    packageName = key.packageName,
                    day = epochDay,
                    launches = (prevDaily?.launches ?: 0) + 1,
                ),
            )
            if (shouldPrune) {
                dao.pruneDailyUsageBefore(epochDay - RETENTION_DAYS)
            }

            val prevSlot = dao.getUsageSlot(key.packageName, key.activityClass, key.userSerial, timeBucket.name)
            dao.upsertUsageSlot(
                AppUsageSlotEntity(
                    packageName = key.packageName,
                    activityClass = key.activityClass,
                    userSerial = key.userSerial,
                    timeBucket = timeBucket.name,
                    launchCount = (prevSlot?.launchCount ?: 0) + 1,
                    lastLaunchAt = epochMs,
                ),
            )
            if (shouldPrune) {
                dao.pruneUsageSlotsBefore(epochMs - RETENTION_DAYS * MILLIS_PER_DAY)
            }
        }
    }

    private fun shouldPruneUsageTables(nowEpochMs: Long): Boolean {
        val prev = lastPruneEpochMs.get()
        if (prev != 0L && nowEpochMs - prev in 0L until MILLIS_PER_DAY) {
            return false
        }
        return lastPruneEpochMs.compareAndSet(prev, nowEpochMs)
    }

    override suspend fun setAppHidden(key: ComponentKey, hidden: Boolean) {
        dao.updateAppHidden(key.packageName, key.activityClass, key.userSerial, hidden)
    }

    override suspend fun setAppLocked(key: ComponentKey, locked: Boolean) {
        dao.updateAppLocked(key.packageName, key.activityClass, key.userSerial, locked)
    }

    override suspend fun setCategoryOverride(key: ComponentKey, group: LibraryGroup?) {
        dao.updateAppCategoryOverride(key.packageName, key.activityClass, key.userSerial, group?.name)
    }

    override suspend fun setIconOverride(spec: IconOverrideSpec) {
        dao.upsertIconOverride(spec.toEntity())
    }

    override suspend fun clearIconOverride(key: ComponentKey) {
        dao.deleteIconOverride(key.packageName, key.activityClass, key.userSerial)
    }

    override suspend fun pruneIconOverridesForRemovedPackages(removed: Set<RemovedPackage>): List<String> =
        syncMutex.withLock {
            if (removed.isEmpty()) return@withLock emptyList()
            synchronized(transientMetadataLock) {
                transientRemovedMetadata.keys.removeAll { key ->
                    RemovedPackage(key.packageName, key.userSerial) in removed
                }
            }
            val orphaned = dao.getIconOverrides().filter { entity ->
                RemovedPackage(entity.packageName, entity.userSerial) in removed
            }
            if (orphaned.isEmpty()) return@withLock emptyList()
            transactionExecutor {
                for (entity in orphaned) {
                    dao.deleteIconOverride(entity.packageName, entity.activityClass, entity.userSerial)
                }
            }
            orphaned.mapNotNull { it.customImagePath?.takeIf(String::isNotBlank) }
        }

    override fun clearTransientMetadata() {
        synchronized(transientMetadataLock) {
            transientRemovedMetadata.clear()
        }
        cachedApps = null
    }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val RETENTION_DAYS = 30L
        private const val RETAINED_METADATA_TTL_MS = 7L * MILLIS_PER_DAY
        private const val MAX_RETAINED_METADATA_ENTRIES = 256

        internal fun computeNewlyAddedKeys(
            priorKeys: Set<ComponentKey>,
            installed: List<AppEntry>,
        ): List<ComponentKey> {
            if (priorKeys.isEmpty()) return emptyList()
            return installed
                .asSequence()
                .filter { it.profileBadge != ProfileBadge.PRIVATE && it.key !in priorKeys }
                .map { it.key }
                .distinct()
                .toList()
        }
    }
}

@Singleton
class SearchHistoryRepositoryImpl @Inject constructor(
    private val database: AuroraDatabase,
    private val dao: AuroraDao,
) : SearchHistoryRepository {

    override val recentQueries: Flow<List<String>> = dao.observeSearchHistory().map { rows ->
        rows.map { it.query }
    }

    override suspend fun recordQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        database.withTransaction {
            dao.deleteSearchQuery(trimmed)
            dao.insertSearchHistory(SearchHistoryEntity(query = trimmed, ts = System.currentTimeMillis()))
            dao.trimSearchHistoryTo50()
        }
    }

    override suspend fun clearHistory() {
        dao.clearSearchHistory()
    }
}

internal fun AppEntryEntity.toDomain(): AppEntry = AppEntry(
    key = ComponentKey(packageName, activityClass, userSerial),
    label = label,
    sortKey = labelSortKey,
    systemCategory = category,
    libraryGroup = runCatching { LibraryGroup.valueOf(libraryGroup) }.getOrDefault(LibraryGroup.OTHER),
    userGroupOverride = userGroupOverride?.let { runCatching { LibraryGroup.valueOf(it) }.getOrNull() },
    isHidden = isHidden,
    isLocked = isLocked,
    isSystemApp = isSystem,
    isSuspended = isSuspended,
    isQuietModePaused = isQuietPaused,
    profileBadge = runCatching { ProfileBadge.valueOf(profileBadge) }.getOrDefault(ProfileBadge.PERSONAL),
    installTimeEpochMs = installTime,
    updateTimeEpochMs = updateTime,
    launchCount = launchCount,
    lastLaunchEpochMs = lastLaunchAt,
)

internal fun IconOverrideEntity.toDomain(): IconOverrideSpec = IconOverrideSpec(
    component = ComponentKey(packageName, activityClass, userSerial),
    iconPackPackage = packId?.takeIf { it.isNotBlank() },
    drawableName = drawableName?.takeIf { it.isNotBlank() },
    customImagePath = customImagePath?.takeIf { it.isNotBlank() },
)

internal fun IconOverrideSpec.toEntity(): IconOverrideEntity = IconOverrideEntity(
    packageName = component.packageName,
    activityClass = component.activityClass,
    userSerial = component.userSerial,
    packId = iconPackPackage?.takeIf { it.isNotBlank() },
    drawableName = drawableName?.takeIf { it.isNotBlank() },
    customImagePath = customImagePath?.takeIf { it.isNotBlank() },
)

internal fun AppUsageSlotEntity.toDomainSignal(): UsageSlotSignal? {
    val bucket = runCatching { DayTimeBucket.valueOf(timeBucket) }.getOrNull() ?: return null
    return UsageSlotSignal(
        key = ComponentKey(packageName, activityClass, userSerial),
        timeBucket = bucket,
        launchCount = launchCount,
        lastLaunchEpochMs = lastLaunchAt,
    )
}
