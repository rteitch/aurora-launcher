package app.aurora.launcher.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.model.LauncherSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private val Context.auroraPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aurora_launcher_settings",
)

private val Context.auroraLocalOnlyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aurora_local_only",
)

@Singleton
class LauncherSettingsRepositoryImpl internal constructor(
    private val cloudDataStore: DataStore<Preferences>,
    private val localDataStore: DataStore<Preferences>,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
) : LauncherSettingsRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        dispatchers: AuroraDispatchers,
    ) : this(
        cloudDataStore = context.auroraPreferencesDataStore,
        localDataStore = context.auroraLocalOnlyDataStore,
        dispatchers = dispatchers,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private data class DecodedPrefsFingerprint(
        val cloudJson: String?,
        val localMigrated: Boolean?,
        val localPhotoMigrated: Boolean?,
        val localBiometric: Boolean?,
        val localWallpaperPath: String?,
        val localWallpaperIsLight: Boolean?,
        val localPhotoWidgetPath: String?,
        val localPhotoWidgetUpdatedAt: Long?,
    )

    private val repoScope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val settingsMutex = Mutex()
    private val observerStarted = AtomicBoolean(false)
    private val cachedSettings = MutableStateFlow<LauncherSettings?>(null)
    @Volatile
    private var localMigrationVerified = false
    @Volatile
    private var lastDecodedFingerprint: DecodedPrefsFingerprint? = null

    private fun fingerprintOf(cloudPrefs: Preferences, localPrefs: Preferences): DecodedPrefsFingerprint =
        DecodedPrefsFingerprint(
            cloudJson = cloudPrefs[SETTINGS_JSON_KEY],
            localMigrated = localPrefs[LOCAL_MIGRATED_KEY],
            localPhotoMigrated = localPrefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY],
            localBiometric = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY],
            localWallpaperPath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() },
            localWallpaperIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY],
            localPhotoWidgetPath = localPrefs[LOCAL_PHOTO_WIDGET_PATH_KEY]?.takeIf { it.isNotBlank() },
            localPhotoWidgetUpdatedAt = localPrefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY],
        )

    private suspend fun readBothPrefsParallel(): Pair<Preferences, Preferences> = withContext(dispatchers.io) {
        coroutineScope {
            val cloudDeferred = async { readPrefsSafe(cloudDataStore) }
            val localDeferred = async { readPrefsSafe(localDataStore) }
            cloudDeferred.await() to localDeferred.await()
        }
    }

    override fun currentSettingsOrNull(): LauncherSettings? = cachedSettings.value

    override val settings: Flow<LauncherSettings> = flow {
        ensureInitializedAndObserving()
        emitAll(cachedSettings.filterNotNull().distinctUntilChanged())
    }

    private suspend fun ensureInitializedAndObserving() {
        if (cachedSettings.value == null || !localMigrationVerified) {
            settingsMutex.withLock {
                if (cachedSettings.value == null || !localMigrationVerified) {
                    val (cloudPrefs, localPrefs) = readBothPrefsParallel()
                    val rawCloud = cloudPrefs[SETTINGS_JSON_KEY]
                    val cloudSettings = if (rawCloud.isNullOrBlank()) {
                        LauncherSettings()
                    } else {
                        decodeSettingsResilient(rawCloud, json)
                    }

                    val resolved: LauncherSettings
                    val finalFingerprint: DecodedPrefsFingerprint
                    val baseMigrated = localPrefs[LOCAL_MIGRATED_KEY] == true
                    val photoMigrated = localPrefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] == true
                    if (baseMigrated && photoMigrated) {
                        localMigrationVerified = true
                        resolved = applyLocalOverrides(cloudSettings, localPrefs, migrated = true, photoMigrated = true)
                        finalFingerprint = fingerprintOf(cloudPrefs, localPrefs)
                    } else {
                        val effectiveBiometric = if (baseMigrated) {
                            localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: false
                        } else {
                            localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: cloudSettings.biometricAppLockEnabled
                        }
                        val effectivePath = if (baseMigrated) {
                            localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() }
                        } else {
                            localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() }
                                ?: cloudSettings.customWallpaperPath?.takeIf { it.isNotBlank() }
                        }
                        val effectiveIsLight = if (baseMigrated) {
                            localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] ?: false
                        } else {
                            localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] ?: cloudSettings.customWallpaperIsLight
                        }
                        val effectivePhotoPath = if (photoMigrated) {
                            localPrefs[LOCAL_PHOTO_WIDGET_PATH_KEY]?.takeIf { it.isNotBlank() }
                        } else {
                            localPrefs[LOCAL_PHOTO_WIDGET_PATH_KEY]?.takeIf { it.isNotBlank() }
                                ?: cloudSettings.photoWidget.imagePath?.takeIf { it.isNotBlank() }
                        }
                        val effectivePhotoUpdatedAt = if (photoMigrated) {
                            localPrefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY] ?: 0L
                        } else {
                            localPrefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY] ?: cloudSettings.photoWidget.updatedAtEpochMs
                        }
                        val needsCloudScrub = !rawCloud.isNullOrBlank() && (
                            cloudSettings.biometricAppLockEnabled ||
                                !cloudSettings.customWallpaperPath.isNullOrBlank() ||
                                cloudSettings.customWallpaperIsLight ||
                                !cloudSettings.photoWidget.imagePath.isNullOrBlank() ||
                                cloudSettings.photoWidget.updatedAtEpochMs != 0L
                            )
                        val scrubbedCloudJson = if (needsCloudScrub) {
                            json.encodeToString(stripLocalOnlyFields(cloudSettings))
                        } else {
                            rawCloud
                        }

                        withContext(dispatchers.io) {
                            localDataStore.edit { prefs ->
                                prefs[LOCAL_BIOMETRIC_LOCK_KEY] = effectiveBiometric
                                if (effectivePath != null) {
                                    prefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY] = effectivePath
                                } else {
                                    prefs.remove(LOCAL_CUSTOM_WALLPAPER_PATH_KEY)
                                }
                                prefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] = effectiveIsLight
                                if (effectivePhotoPath != null) {
                                    prefs[LOCAL_PHOTO_WIDGET_PATH_KEY] = effectivePhotoPath
                                } else {
                                    prefs.remove(LOCAL_PHOTO_WIDGET_PATH_KEY)
                                }
                                if (effectivePhotoUpdatedAt != 0L) {
                                    prefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY] = effectivePhotoUpdatedAt
                                } else {
                                    prefs.remove(LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY)
                                }
                                prefs[LOCAL_MIGRATED_KEY] = true
                                prefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] = true
                            }
                            if (needsCloudScrub && scrubbedCloudJson != null) {
                                cloudDataStore.edit { prefs ->
                                    val latestRaw = prefs[SETTINGS_JSON_KEY]
                                    if (latestRaw == rawCloud) {
                                        prefs[SETTINGS_JSON_KEY] = scrubbedCloudJson
                                    } else if (!latestRaw.isNullOrBlank()) {
                                        val latest = decodeSettingsResilient(latestRaw, json)
                                        prefs[SETTINGS_JSON_KEY] = json.encodeToString(stripLocalOnlyFields(latest))
                                    }
                                }
                            }
                        }

                        localMigrationVerified = true
                        resolved = cloudSettings.copy(
                            biometricAppLockEnabled = effectiveBiometric,
                            customWallpaperPath = effectivePath,
                            customWallpaperIsLight = effectiveIsLight,
                            photoWidget = cloudSettings.photoWidget.copy(
                                imagePath = effectivePhotoPath,
                                updatedAtEpochMs = effectivePhotoUpdatedAt,
                            ),
                        )
                        finalFingerprint = DecodedPrefsFingerprint(
                            cloudJson = scrubbedCloudJson,
                            localMigrated = true,
                            localPhotoMigrated = true,
                            localBiometric = effectiveBiometric,
                            localWallpaperPath = effectivePath,
                            localWallpaperIsLight = effectiveIsLight,
                            localPhotoWidgetPath = effectivePhotoPath,
                            localPhotoWidgetUpdatedAt = effectivePhotoUpdatedAt.takeIf { it != 0L },
                        )
                    }
                    lastDecodedFingerprint = finalFingerprint
                    cachedSettings.value = resolved
                }
            }
        }
        startSharedObserverIfNeeded()
    }

    private fun startSharedObserverIfNeeded() {
        if (!observerStarted.compareAndSet(false, true)) return
        repoScope.launch {
            combine(
                cloudDataStore.data.catch { exception ->
                    if (exception is IOException) {
                        emit(emptyPreferences())
                    } else {
                        throw exception
                    }
                },
                localDataStore.data.catch { exception ->
                    if (exception is IOException) {
                        emit(emptyPreferences())
                    } else {
                        throw exception
                    }
                },
            ) { cloudPrefs, localPrefs ->
                fingerprintOf(cloudPrefs, localPrefs)
            }
                .distinctUntilChanged()
                .conflate()
                .flowOn(dispatchers.io)
                .collect {
                    settingsMutex.withLock {
                        val (latestCloud, latestLocal) = readBothPrefsParallel()
                        val latestFp = fingerprintOf(latestCloud, latestLocal)
                        if (cachedSettings.value != null && latestFp == lastDecodedFingerprint) {
                            return@withLock
                        }
                        val merged = mergePreferences(latestCloud, latestLocal, json)
                        lastDecodedFingerprint = latestFp
                        cachedSettings.value = merged
                    }
                }
        }
    }

    private suspend fun readPrefsSafe(store: DataStore<Preferences>): Preferences = withContext(dispatchers.io) {
        store.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
    }

    override suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        ensureInitializedAndObserving()
        settingsMutex.withLock {
            val (cloudPrefs, localPrefs) = readBothPrefsParallel()
            val fp = fingerprintOf(cloudPrefs, localPrefs)
            val current = if (cachedSettings.value != null && fp == lastDecodedFingerprint) {
                cachedSettings.value!!
            } else {
                mergePreferences(cloudPrefs, localPrefs, json)
            }
            val updated = transform(current)
            if (updated == current) {
                lastDecodedFingerprint = fp
                cachedSettings.value = current
                return@withLock
            }

            val currentCloudSafe = stripLocalOnlyFields(current)
            val updatedCloudSafe = stripLocalOnlyFields(updated)
            val currentCustomPath = current.customWallpaperPath?.takeIf { it.isNotBlank() }
            val updatedCustomPath = updated.customWallpaperPath?.takeIf { it.isNotBlank() }
            val currentPhotoPath = current.photoWidget.imagePath?.takeIf { it.isNotBlank() }
            val updatedPhotoPath = updated.photoWidget.imagePath?.takeIf { it.isNotBlank() }
            val currentPhotoUpdatedAt = current.photoWidget.updatedAtEpochMs
            val updatedPhotoUpdatedAt = updated.photoWidget.updatedAtEpochMs
            val cloudChanged = updatedCloudSafe != currentCloudSafe || cloudPrefs[SETTINGS_JSON_KEY].isNullOrBlank()
            val localChanged = localPrefs[LOCAL_MIGRATED_KEY] != true ||
                localPrefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] != true ||
                updated.biometricAppLockEnabled != current.biometricAppLockEnabled ||
                updatedCustomPath != currentCustomPath ||
                updated.customWallpaperIsLight != current.customWallpaperIsLight ||
                updatedPhotoPath != currentPhotoPath ||
                updatedPhotoUpdatedAt != currentPhotoUpdatedAt

            val encodedCloud = if (cloudChanged) json.encodeToString(updatedCloudSafe) else cloudPrefs[SETTINGS_JSON_KEY]
            withContext(dispatchers.io) {
                // Write localDataStore BEFORE cloudDataStore so device-local paths exist before cloud styles reference them.
                if (localChanged) {
                    localDataStore.edit { prefs ->
                        prefs[LOCAL_MIGRATED_KEY] = true
                        prefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] = true
                        prefs[LOCAL_BIOMETRIC_LOCK_KEY] = updated.biometricAppLockEnabled
                        if (updatedCustomPath != null) {
                            prefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY] = updatedCustomPath
                        } else {
                            prefs.remove(LOCAL_CUSTOM_WALLPAPER_PATH_KEY)
                        }
                        prefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] = updated.customWallpaperIsLight
                        if (updatedPhotoPath != null) {
                            prefs[LOCAL_PHOTO_WIDGET_PATH_KEY] = updatedPhotoPath
                        } else {
                            prefs.remove(LOCAL_PHOTO_WIDGET_PATH_KEY)
                        }
                        if (updatedPhotoUpdatedAt != 0L) {
                            prefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY] = updatedPhotoUpdatedAt
                        } else {
                            prefs.remove(LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY)
                        }
                    }
                }
                if (cloudChanged && encodedCloud != null) {
                    cloudDataStore.edit { prefs ->
                        prefs[SETTINGS_JSON_KEY] = encodedCloud
                    }
                }
            }
            val normalizedUpdated = updated.copy(
                customWallpaperPath = updatedCustomPath,
                photoWidget = updated.photoWidget.copy(
                    imagePath = updatedPhotoPath,
                    updatedAtEpochMs = updatedPhotoUpdatedAt,
                ),
            )
            lastDecodedFingerprint = DecodedPrefsFingerprint(
                cloudJson = encodedCloud,
                localMigrated = true,
                localPhotoMigrated = true,
                localBiometric = normalizedUpdated.biometricAppLockEnabled,
                localWallpaperPath = updatedCustomPath,
                localWallpaperIsLight = normalizedUpdated.customWallpaperIsLight,
                localPhotoWidgetPath = updatedPhotoPath,
                localPhotoWidgetUpdatedAt = updatedPhotoUpdatedAt.takeIf { it != 0L },
            )
            cachedSettings.value = normalizedUpdated
        }
        startSharedObserverIfNeeded()
    }

    override suspend fun resetToDefaults() {
        settingsMutex.withLock {
            withContext(dispatchers.io) {
                cloudDataStore.edit { prefs ->
                    prefs.clear()
                }
                localDataStore.edit { prefs ->
                    prefs.clear()
                    prefs[LOCAL_MIGRATED_KEY] = true
                    prefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] = true
                }
            }
            localMigrationVerified = true
            lastDecodedFingerprint = DecodedPrefsFingerprint(
                cloudJson = null,
                localMigrated = true,
                localPhotoMigrated = true,
                localBiometric = null,
                localWallpaperPath = null,
                localWallpaperIsLight = null,
                localPhotoWidgetPath = null,
                localPhotoWidgetUpdatedAt = null,
            )
            cachedSettings.value = LauncherSettings()
        }
        startSharedObserverIfNeeded()
    }

    companion object {
        internal val SETTINGS_JSON_KEY = stringPreferencesKey("launcher_settings_v1")
        internal val LOCAL_MIGRATED_KEY = booleanPreferencesKey("local_prefs_migrated_v1")
        internal val LOCAL_PHOTO_WIDGET_MIGRATED_KEY = booleanPreferencesKey("local_photo_widget_migrated_v1")
        internal val LOCAL_BIOMETRIC_LOCK_KEY = booleanPreferencesKey("biometric_app_lock_enabled")
        internal val LOCAL_CUSTOM_WALLPAPER_PATH_KEY = stringPreferencesKey("custom_wallpaper_path")
        internal val LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY = booleanPreferencesKey("custom_wallpaper_is_light")
        internal val LOCAL_PHOTO_WIDGET_PATH_KEY = stringPreferencesKey("photo_widget_image_path")
        internal val LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY = longPreferencesKey("photo_widget_updated_at")

        internal fun stripLocalOnlyFields(settings: LauncherSettings): LauncherSettings = settings.copy(
            biometricAppLockEnabled = false,
            customWallpaperPath = null,
            customWallpaperIsLight = false,
            photoWidget = settings.photoWidget.copy(
                imagePath = null,
                updatedAtEpochMs = 0L,
            ),
        )

        private fun applyLocalOverrides(
            cloudSettings: LauncherSettings,
            localPrefs: Preferences,
            migrated: Boolean,
            photoMigrated: Boolean = localPrefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] == true,
        ): LauncherSettings {
            val effectivePhotoPath = if (photoMigrated) {
                localPrefs[LOCAL_PHOTO_WIDGET_PATH_KEY]?.takeIf { it.isNotBlank() }
            } else {
                localPrefs[LOCAL_PHOTO_WIDGET_PATH_KEY]?.takeIf { it.isNotBlank() }
                    ?: cloudSettings.photoWidget.imagePath?.takeIf { it.isNotBlank() }
            }
            val effectivePhotoUpdatedAt = if (photoMigrated) {
                localPrefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY] ?: 0L
            } else {
                localPrefs[LOCAL_PHOTO_WIDGET_UPDATED_AT_KEY] ?: cloudSettings.photoWidget.updatedAtEpochMs
            }
            val resolvedPhotoWidget = cloudSettings.photoWidget.copy(
                imagePath = effectivePhotoPath,
                updatedAtEpochMs = effectivePhotoUpdatedAt,
            )
            return if (migrated) {
                cloudSettings.copy(
                    biometricAppLockEnabled = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: false,
                    customWallpaperPath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() },
                    customWallpaperIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] ?: false,
                    photoWidget = resolvedPhotoWidget,
                )
            } else {
                cloudSettings.copy(
                    biometricAppLockEnabled = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: cloudSettings.biometricAppLockEnabled,
                    customWallpaperPath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() }
                        ?: cloudSettings.customWallpaperPath,
                    customWallpaperIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY]
                        ?: cloudSettings.customWallpaperIsLight,
                    photoWidget = resolvedPhotoWidget,
                )
            }
        }

        internal fun mergePreferences(
            cloudPrefs: Preferences,
            localPrefs: Preferences,
            json: Json,
        ): LauncherSettings {
            val raw = cloudPrefs[SETTINGS_JSON_KEY]
            val cloudSettings = if (raw.isNullOrBlank()) {
                LauncherSettings()
            } else {
                decodeSettingsResilient(raw, json)
            }
            val migrated = localPrefs[LOCAL_MIGRATED_KEY] == true
            val photoMigrated = localPrefs[LOCAL_PHOTO_WIDGET_MIGRATED_KEY] == true
            return applyLocalOverrides(cloudSettings, localPrefs, migrated, photoMigrated)
        }

        /**
         * Decodes [LauncherSettings] resiliently so a single unknown enum constant or corrupt field
         * falls back to that field's default instead of wiping all user preferences.
         */
        internal fun decodeSettingsResilient(raw: String, json: Json): LauncherSettings {
            runCatching { return json.decodeFromString<LauncherSettings>(raw) }
            val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                ?: return LauncherSettings()
            val accepted = LinkedHashMap<String, JsonElement>()
            for ((key, value) in obj) {
                val trial = LinkedHashMap(accepted).apply { put(key, value) }
                if (runCatching { json.decodeFromJsonElement<LauncherSettings>(JsonObject(trial)) }.isSuccess) {
                    accepted[key] = value
                }
            }
            return runCatching {
                json.decodeFromJsonElement<LauncherSettings>(JsonObject(accepted))
            }.getOrDefault(LauncherSettings())
        }
    }
}
