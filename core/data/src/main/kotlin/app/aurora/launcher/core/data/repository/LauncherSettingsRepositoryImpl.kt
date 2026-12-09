package app.aurora.launcher.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.aurora.launcher.core.model.LauncherSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.IOException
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
) : LauncherSettingsRepository {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        cloudDataStore = context.auroraPreferencesDataStore,
        localDataStore = context.auroraLocalOnlyDataStore,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val settingsMutex = Mutex()
    @Volatile
    private var localMigrationVerified = false

    override val settings: Flow<LauncherSettings> = flow {
        migrateLegacySensitivePrefsIfNeeded()
        emitAll(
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
                mergePreferences(cloudPrefs, localPrefs, json)
            }.distinctUntilChanged(),
        )
    }

    override suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        migrateLegacySensitivePrefsIfNeeded()
        settingsMutex.withLock {
            val cloudPrefs = cloudDataStore.data
                .catch { exception ->
                    if (exception is IOException) emit(emptyPreferences()) else throw exception
                }
                .first()
            val localPrefs = localDataStore.data
                .catch { exception ->
                    if (exception is IOException) emit(emptyPreferences()) else throw exception
                }
                .first()
            val current = mergePreferences(cloudPrefs, localPrefs, json)
            val updated = transform(current)
            val cloudSafe = stripLocalOnlyFields(updated)

            cloudDataStore.edit { prefs ->
                prefs[SETTINGS_JSON_KEY] = json.encodeToString(cloudSafe)
            }
            localDataStore.edit { prefs ->
                prefs[LOCAL_MIGRATED_KEY] = true
                prefs[LOCAL_BIOMETRIC_LOCK_KEY] = updated.biometricAppLockEnabled
                val customPath = updated.customWallpaperPath?.takeIf { it.isNotBlank() }
                if (customPath != null) {
                    prefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY] = customPath
                } else {
                    prefs.remove(LOCAL_CUSTOM_WALLPAPER_PATH_KEY)
                }
                prefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] = updated.customWallpaperIsLight
            }
        }
    }

    override suspend fun resetToDefaults() {
        settingsMutex.withLock {
            cloudDataStore.edit { prefs ->
                prefs.clear()
            }
            localDataStore.edit { prefs ->
                prefs.clear()
                prefs[LOCAL_MIGRATED_KEY] = true
            }
            localMigrationVerified = true
        }
    }

    private suspend fun migrateLegacySensitivePrefsIfNeeded() {
        if (localMigrationVerified) return
        settingsMutex.withLock {
            if (localMigrationVerified) return
            val localPrefs = localDataStore.data
                .catch { exception ->
                    if (exception is IOException) emit(emptyPreferences()) else throw exception
                }
                .first()
            if (localPrefs[LOCAL_MIGRATED_KEY] == true) {
                localMigrationVerified = true
                return
            }

            val cloudPrefs = cloudDataStore.data
                .catch { exception ->
                    if (exception is IOException) emit(emptyPreferences()) else throw exception
                }
                .first()
            val rawCloud = cloudPrefs[SETTINGS_JSON_KEY]
            val legacy = if (rawCloud.isNullOrBlank()) {
                LauncherSettings()
            } else {
                decodeSettingsResilient(rawCloud, json)
            }

            localDataStore.edit { prefs ->
                prefs[LOCAL_BIOMETRIC_LOCK_KEY] = prefs[LOCAL_BIOMETRIC_LOCK_KEY] ?: legacy.biometricAppLockEnabled
                val resolvedPath = prefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY]?.takeIf { it.isNotBlank() }
                    ?: legacy.customWallpaperPath?.takeIf { it.isNotBlank() }
                if (resolvedPath != null) {
                    prefs[LOCAL_CUSTOM_WALLPAPER_PATH_KEY] = resolvedPath
                } else {
                    prefs.remove(LOCAL_CUSTOM_WALLPAPER_PATH_KEY)
                }
                prefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] =
                    prefs[LOCAL_CUSTOM_WALLPAPER_IS_LIGHT_KEY] ?: legacy.customWallpaperIsLight
                prefs[LOCAL_MIGRATED_KEY] = true
            }

            if (!rawCloud.isNullOrBlank() &&
                (legacy.biometricAppLockEnabled || !legacy.customWallpaperPath.isNullOrBlank() || legacy.customWallpaperIsLight)
            ) {
                cloudDataStore.edit { prefs ->
                    val latestRaw = prefs[SETTINGS_JSON_KEY]
                    if (!latestRaw.isNullOrBlank()) {
                        val latest = decodeSettingsResilient(latestRaw, json)
                        prefs[SETTINGS_JSON_KEY] = json.encodeToString(stripLocalOnlyFields(latest))
                    }
                }
            }
            localMigrationVerified = true
        }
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
            return if (migrated) {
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
