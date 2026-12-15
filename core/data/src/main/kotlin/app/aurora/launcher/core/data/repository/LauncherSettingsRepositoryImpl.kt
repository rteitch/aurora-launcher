package app.aurora.launcher.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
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
        val localBiometric: Boolean?,
        val localWallpaperPath: String?,
        val localWallpaperIsLight: Boolean?,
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
            localBiometric = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY],
            localWallpaperPath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() },
            localWallpaperIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY],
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
                    if (localPrefs[LOCAL_MIGRATED_KEY] == true) {
                        localMigrationVerified = true
                        resolved = applyLocalOverrides(cloudSettings, localPrefs, migrated = true)
                        finalFingerprint = fingerprintOf(cloudPrefs, localPrefs)
                    } else {
                        val effectiveBiometric = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: cloudSettings.biometricAppLockEnabled
                        val effectivePath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() }
                            ?: cloudSettings.customWallpaperPath?.takeIf { it.isNotBlank() }
                        val effectiveIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] ?: cloudSettings.customWallpaperIsLight
                        val needsCloudScrub = !rawCloud.isNullOrBlank() &&
                            (cloudSettings.biometricAppLockEnabled || !cloudSettings.customWallpaperPath.isNullOrBlank() || cloudSettings.customWallpaperIsLight)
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
                                prefs[LOCAL_MIGRATED_KEY] = true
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
                        )
                        finalFingerprint = DecodedPrefsFingerprint(
                            cloudJson = scrubbedCloudJson,
                            localMigrated = true,
                            localBiometric = effectiveBiometric,
                            localWallpaperPath = effectivePath,
                            localWallpaperIsLight = effectiveIsLight,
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
                val fp = fingerprintOf(cloudPrefs, localPrefs)
                val existing = cachedSettings.value
                if (existing != null && fp == lastDecodedFingerprint) {
                    existing
                } else {
                    mergePreferences(cloudPrefs, localPrefs, json).also {
                        lastDecodedFingerprint = fp
                    }
                }
            }
                .distinctUntilChanged()
                .flowOn(dispatchers.io)
                .collect { merged ->
                    cachedSettings.value = merged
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
            val cloudChanged = updatedCloudSafe != currentCloudSafe || cloudPrefs[SETTINGS_JSON_KEY].isNullOrBlank()
            val localChanged = localPrefs[LOCAL_MIGRATED_KEY] != true ||
                updated.biometricAppLockEnabled != current.biometricAppLockEnabled ||
                updatedCustomPath != currentCustomPath ||
                updated.customWallpaperIsLight != current.customWallpaperIsLight

            val encodedCloud = if (cloudChanged) json.encodeToString(updatedCloudSafe) else cloudPrefs[SETTINGS_JSON_KEY]
            withContext(dispatchers.io) {
                if (cloudChanged && encodedCloud != null) {
                    cloudDataStore.edit { prefs ->
                        prefs[SETTINGS_JSON_KEY] = encodedCloud
                    }
                }
                if (localChanged) {
                    localDataStore.edit { prefs ->
                        prefs[LOCAL_MIGRATED_KEY] = true
                        prefs[LOCAL_BIOMETRIC_LOCK_KEY] = updated.biometricAppLockEnabled
                        if (updatedCustomPath != null) {
                            prefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY] = updatedCustomPath
                        } else {
                            prefs.remove(LOCAL_CUSTOM_WALLPAPER_PATH_KEY)
                        }
                        prefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] = updated.customWallpaperIsLight
                    }
                }
            }
            lastDecodedFingerprint = DecodedPrefsFingerprint(
                cloudJson = encodedCloud,
                localMigrated = true,
                localBiometric = updated.biometricAppLockEnabled,
                localWallpaperPath = updatedCustomPath,
                localWallpaperIsLight = updated.customWallpaperIsLight,
            )
            cachedSettings.value = updated.copy(customWallpaperPath = updatedCustomPath)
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
                }
            }
            localMigrationVerified = true
            lastDecodedFingerprint = DecodedPrefsFingerprint(
                cloudJson = null,
                localMigrated = true,
                localBiometric = null,
                localWallpaperPath = null,
                localWallpaperIsLight = null,
            )
            cachedSettings.value = LauncherSettings()
        }
        startSharedObserverIfNeeded()
    }

    companion object {
        internal val SETTINGS_JSON_KEY = stringPreferencesKey("launcher_settings_v1")
        internal val LOCAL_MIGRATED_KEY = booleanPreferencesKey("local_prefs_migrated_v1")
        internal val LOCAL_BIOMETRIC_LOCK_KEY = booleanPreferencesKey("biometric_app_lock_enabled")
        internal val LOCAL_CUSTOM_WALLPAPER_PATH_KEY = stringPreferencesKey("custom_wallpaper_path")
        internal val LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY = booleanPreferencesKey("custom_wallpaper_is_light")

        internal fun stripLocalOnlyFields(settings: LauncherSettings): LauncherSettings = settings.copy(
            biometricAppLockEnabled = false,
            customWallpaperPath = null,
            customWallpaperIsLight = false,
        )

        private fun applyLocalOverrides(
            cloudSettings: LauncherSettings,
            localPrefs: Preferences,
            migrated: Boolean,
        ): LauncherSettings = if (migrated) {
            cloudSettings.copy(
                biometricAppLockEnabled = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: false,
                customWallpaperPath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() },
                customWallpaperIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] ?: false,
            )
        } else {
            cloudSettings.copy(
                biometricAppLockEnabled = localPrefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: cloudSettings.biometricAppLockEnabled,
                customWallpaperPath = localPrefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() }
                    ?: cloudSettings.customWallpaperPath,
                customWallpaperIsLight = localPrefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY]
                    ?: cloudSettings.customWallpaperIsLight,
            )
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
            return applyLocalOverrides(cloudSettings, localPrefs, migrated)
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
