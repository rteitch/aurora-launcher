package app.aurora.launcher.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.BackupCryptoEngine
import app.aurora.launcher.core.data.repository.BackupRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.SnapshotSummary
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.designsystem.AuroraIsometricLogo
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.ProceduralWallpaperCanvas
import app.aurora.launcher.core.designsystem.ProceduralWallpaperForegroundDepthLayer
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.evictWallpaperBitmapCache
import app.aurora.launcher.core.designsystem.resolveIconShape
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.DoubleTapAction
import app.aurora.launcher.core.model.FolderCoverStyle
import app.aurora.launcher.core.model.GlassIntensity
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridPreset
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.IconShapeOption
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.SwipeDownAction
import app.aurora.launcher.core.model.SwipeUpAction
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BadgeServiceCapability
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ContactsAndSettingsSearchGateway
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackCandidate
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.NotificationBadgeGateway
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.platform.WallpaperGateway
import app.aurora.launcher.core.platform.rememberAppIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.math.roundToInt

@Serializable
data object SettingsHomeRoute

@Serializable
data object HiddenAppsRoute

@Serializable
data object LockedAppsRoute

@Serializable
data object PrivacyPolicyRoute

@Serializable
data object OpenSourceLicensesRoute

internal enum class SettingsSection(
    val itemKey: String,
    val jumpLabelRes: Int,
    val searchKeywords: List<String>,
) {
    APPEARANCE(
        itemKey = "grp_appearance",
        jumpLabelRes = R.string.settings_jump_appearance,
        searchKeywords = listOf(
            "appearance", "wallpaper", "theme", "color", "dark", "light", "system", "glass",
            "blur", "tier", "accent", "adaptive", "parallax", "depth", "tilt", "dim", "dimming",
            "photo", "custom", "status bar", "borealis", "solar", "midnight", "ivory", "pastel",
            "glacier", "dune", "pine", "ember", "slate", "preview",
            "tampilan", "tema", "warna", "gelap", "terang", "sistem", "kaca", "aksen", "adaptif",
            "paralaks", "kedalaman", "miring", "redup", "foto", "bilah status", "pratinjau",
        ),
    ),
    GRID(
        itemKey = "grp_grid",
        jumpLabelRes = R.string.settings_jump_grid,
        searchKeywords = listOf(
            "grid", "dock", "layout", "home", "classic", "thumb", "reach", "focus", "list",
            "search pill", "bottom search", "lock desktop", "tablet", "reflow", "auto-fill",
            "smart header", "glance", "clock", "icon size", "labels", "slots", "new apps",
            "kisi", "tata letak", "beranda", "klasik", "jempol", "daftar fokus",
            "bilah pencarian", "kunci layar utama", "rapatkan", "header cerdas", "jam",
            "ukuran ikon", "label", "kapasitas", "aplikasi baru",
        ),
    ),
    ICONS(
        itemKey = "grp_icons",
        jumpLabelRes = R.string.settings_jump_icons,
        searchKeywords = listOf(
            "icon", "icons", "pack", "shape", "mask", "squircle", "circle", "rounded",
            "visual style", "original", "monochrome", "liquid glass", "folder", "bento",
            "cover", "3x3", "2x2",
            "ikon", "paket ikon", "bentuk", "bulat", "persegi", "gaya visual", "asli",
            "monokrom", "sampul", "pratinjau folder",
        ),
    ),
    GESTURES(
        itemKey = "grp_gestures",
        jumpLabelRes = R.string.settings_jump_gestures,
        searchKeywords = listOf(
            "gesture", "gestures", "search", "spotlight", "swipe", "swipe down", "swipe up",
            "double tap", "lock screen", "notification", "control panel", "quick controls",
            "app library", "recommended", "recommendations", "contextual", "history",
            "contacts", "system settings",
            "gestur", "pencarian", "geser", "geser turun", "geser atas", "ketuk dua kali",
            "kunci layar", "notifikasi", "kontrol cepat", "rekomendasi", "kontekstual",
            "riwayat", "kontak", "pengaturan sistem",
        ),
    ),
    PRIVACY(
        itemKey = "grp_privacy",
        jumpLabelRes = R.string.settings_jump_privacy,
        searchKeywords = listOf(
            "privacy", "security", "badge", "badges", "notification", "biometric", "pin",
            "fingerprint", "lock", "locked apps", "hidden", "hidden apps", "delete", "wipe",
            "reset", "data",
            "privasi", "keamanan", "lencana", "notifikasi", "biometrik", "sidik jari",
            "kunci", "aplikasi terkunci", "tersembunyi", "aplikasi tersembunyi", "hapus data",
        ),
    ),
    BACKUP(
        itemKey = "grp_backup",
        jumpLabelRes = R.string.settings_jump_backup,
        searchKeywords = listOf(
            "backup", "restore", "export", "import", "json", "password", "encrypt",
            "snapshot", "snapshots", "default", "home app", "switch launcher",
            "cadangan", "pulihkan", "pemulihan", "ekspor", "impor", "kata sandi", "enkripsi",
            "launcher utama", "ganti launcher", "aplikasi default",
        ),
    ),
    ADVANCED(
        itemKey = "grp_advanced",
        jumpLabelRes = R.string.settings_jump_advanced,
        searchKeywords = listOf(
            "advanced", "performance", "accessibility", "potato", "lightweight", "shader",
            "blur", "reduce motion", "motion", "jiggle", "animation", "battery", "oem",
            "lanjutan", "performa", "aksesibilitas", "hemat", "ringan", "gerakan",
            "animasi", "goyangan", "baterai",
        ),
    ),
    ABOUT(
        itemKey = "grp_about",
        jumpLabelRes = R.string.settings_jump_about,
        searchKeywords = listOf(
            "about", "legal", "version", "privacy policy", "license", "licenses",
            "open source", "diagnostics", "copy", "aurora",
            "tentang", "lisensi", "versi", "kebijakan privasi", "sumber terbuka",
            "diagnostik", "salin",
        ),
    ),
}

internal fun filterSettingsSections(query: String): List<SettingsSection> {
    val tokens = query
        .trim()
        .lowercase()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return SettingsSection.entries
    return SettingsSection.entries.filter { section ->
        tokens.all { token ->
            section.name.lowercase().contains(token) ||
                section.searchKeywords.any { kw -> kw.contains(token) }
        }
    }
}

data class SettingsUiState(
    val settings: LauncherSettings = LauncherSettings(),
    val hiddenApps: List<AppEntry> = emptyList(),
    val lockedApps: List<AppEntry> = emptyList(),
    val snapshots: List<SnapshotSummary> = emptyList(),
    val iconPacks: List<IconPackCandidate> = emptyList(),
    val activeGlassTier: GlassTier = GlassTier.TIER_C_SOLID,
    val badgeCapability: BadgeServiceCapability = BadgeServiceCapability.UNSUPPORTED_IN_BUILD,
    val isContactsSearchSupported: Boolean = false,
    val isBiometricAvailable: Boolean = false,
    val hasValidCustomWallpaper: Boolean = false,
    val isCustomWallpaperMissing: Boolean = false,
    val statusBanner: String? = null,
    val canUndoLastGridChange: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context? = null,
    private val settingsRepository: LauncherSettingsRepository,
    private val appCatalogRepository: AppCatalogRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val backupRepository: BackupRepository,
    private val wallpaperGateway: WallpaperGateway,
    private val roleGateway: RoleGateway,
    private val iconPackGateway: IconPackGateway,
    val iconLoader: IconCacheAndLoader,
    private val badgeGateway: NotificationBadgeGateway,
    private val contactsAndSettingsGateway: ContactsAndSettingsSearchGateway,
    private val biometricGateway: BiometricAuthGateway,
    private val widgetHostManager: AppWidgetHostManager,
    private val dispatchers: AuroraDispatchers,
) : ViewModel() {

    private data class ExternalPlatformCapabilities(
        val iconPacks: List<IconPackCandidate>,
        val badgeCapability: BadgeServiceCapability,
        val isContactsSupported: Boolean,
    )

    private val externalCapabilitiesFlow = MutableStateFlow(
        ExternalPlatformCapabilities(
            iconPacks = emptyList(),
            badgeCapability = badgeGateway.readCapability(),
            isContactsSupported = contactsAndSettingsGateway.isContactsPermissionDeclaredInPackage(),
        ),
    )
    private val bannerFlow = MutableStateFlow<Pair<String?, Boolean>>(null to false)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        appCatalogRepository.allApps,
        workspaceRepository.snapshots,
        externalCapabilitiesFlow,
        bannerFlow,
    ) { settings, apps, snapshots, capabilities, (banner, canUndo) ->
        val signals = wallpaperGateway.readEnvironmentSignals()
        val resolvedTier = settings.resolveGlassTier(
            sdkInt = signals.sdkInt,
            isLowRamDevice = signals.isLowRamDevice,
            isPowerSaveMode = signals.isPowerSaveMode,
            isLiveWallpaperActive = signals.isLiveWallpaperActive,
        )
        val hasCustomFile = wallpaperGateway.isCustomWallpaperPresent(settings.customWallpaperPath)
        val customMissing = settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !hasCustomFile
        SettingsUiState(
            settings = settings,
            hiddenApps = apps.filter { it.isHidden }.sortedBy { settings.effectiveAppLabel(it).lowercase() },
            lockedApps = apps.filter { it.isLocked }.sortedBy { settings.effectiveAppLabel(it).lowercase() },
            snapshots = snapshots,
            iconPacks = capabilities.iconPacks,
            activeGlassTier = resolvedTier,
            badgeCapability = capabilities.badgeCapability,
            isContactsSearchSupported = capabilities.isContactsSupported,
            isBiometricAvailable = biometricGateway.isAuthenticationAvailable(),
            hasValidCustomWallpaper = hasCustomFile,
            isCustomWallpaperMissing = customMissing,
            statusBanner = banner,
            canUndoLastGridChange = canUndo,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun refreshExternalState() {
        viewModelScope.launch {
            val packs = iconPackGateway.discoverIconPacks()
            externalCapabilitiesFlow.value = ExternalPlatformCapabilities(
                iconPacks = packs,
                badgeCapability = badgeGateway.readCapability(),
                isContactsSupported = contactsAndSettingsGateway.isContactsPermissionDeclaredInPackage(),
            )
        }
    }

    fun dismissBanner() {
        bannerFlow.value = null to false
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun selectIconPack(packPackage: String?) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(selectedIconPackPackage = packPackage) }
            iconLoader.invalidateAll()
        }
    }

    fun changeGridPreset(newPreset: GridPreset, isTablet: Boolean, noticeMessage: String) {
        viewModelScope.launch {
            val current = uiState.value.settings
            if (current.gridPreset == newPreset) return@launch
            val oldSpec = current.effectiveGridSpec(isTablet)
            val updated = current.copy(gridPreset = newPreset)
            val newSpec = updated.effectiveGridSpec(isTablet)
            workspaceRepository.reflowToGrid(
                currentSpec = oldSpec,
                targetSpec = newSpec,
                reservePage0TopRow = current.showSmartHeaderOnPage1,
            )
            settingsRepository.updateSettings { it.copy(gridPreset = newPreset) }
            bannerFlow.value = noticeMessage to true
        }
    }

    fun changeDockSlots(newSlots: Int, isTablet: Boolean) {
        viewModelScope.launch {
            val current = uiState.value.settings
            val clamped = newSlots.coerceIn(4, 5)
            if (current.dockSlots == clamped) return@launch
            val oldSpec = current.effectiveGridSpec(isTablet)
            val updated = current.copy(dockSlots = clamped)
            val newSpec = updated.effectiveGridSpec(isTablet)
            if (oldSpec != newSpec) {
                workspaceRepository.reflowToGrid(
                    currentSpec = oldSpec,
                    targetSpec = newSpec,
                    reservePage0TopRow = current.showSmartHeaderOnPage1,
                )
            }
            settingsRepository.updateSettings { it.copy(dockSlots = clamped) }
        }
    }

    fun changeAdaptiveTabletGrid(enabled: Boolean, isTablet: Boolean) {
        viewModelScope.launch {
            val current = uiState.value.settings
            if (current.adaptiveTabletGrid == enabled) return@launch
            val oldSpec = current.effectiveGridSpec(isTablet)
            val updated = current.copy(adaptiveTabletGrid = enabled)
            val newSpec = updated.effectiveGridSpec(isTablet)
            if (oldSpec != newSpec) {
                workspaceRepository.reflowToGrid(
                    currentSpec = oldSpec,
                    targetSpec = newSpec,
                    reservePage0TopRow = current.showSmartHeaderOnPage1,
                )
            }
            settingsRepository.updateSettings { it.copy(adaptiveTabletGrid = enabled) }
        }
    }

    fun undoLatestSnapshot(restoredNotice: String? = null) {
        viewModelScope.launch {
            val restoredSpec = workspaceRepository.restoreLatestSnapshotWithSpec()
            syncSettingsWithRestoredSpec(restoredSpec)
            bannerFlow.value = restoredNotice to false
        }
    }

    fun restoreSnapshot(snapshotId: Long, restoredNotice: String? = null) {
        viewModelScope.launch {
            val restoredSpec = workspaceRepository.restoreSnapshotByIdWithSpec(snapshotId)
            syncSettingsWithRestoredSpec(restoredSpec)
            if (restoredNotice != null) {
                bannerFlow.value = restoredNotice to false
            }
        }
    }

    private suspend fun syncSettingsWithRestoredSpec(spec: GridSpec?) {
        if (spec == null) return
        settingsRepository.updateSettings { cur ->
            val matchedPreset = GridPreset.entries.firstOrNull {
                it.columns == spec.columns && it.rows == spec.rows && it != GridPreset.TABLET_6X5
            } ?: cur.gridPreset
            cur.copy(
                gridPreset = matchedPreset,
                dockSlots = spec.dockSlots.coerceIn(4, 5),
            )
        }
    }

    fun pickCustomWallpaper(uri: Uri, errorMessage: String? = null) {
        viewModelScope.launch {
            when (val res = wallpaperGateway.importCustomWallpaperFromUri(uri)) {
                is SystemResult.Success -> {
                    evictWallpaperBitmapCache()
                    settingsRepository.updateSettings {
                        it.copy(
                            wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                            customWallpaperPath = res.data.path,
                            customWallpaperIsLight = res.data.isLightBackdrop,
                        )
                    }
                }
                is SystemResult.Failure -> {
                    bannerFlow.value = (errorMessage ?: res.reason) to false
                }
            }
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            wallpaperGateway.deleteCustomWallpapers()
            evictWallpaperBitmapCache()
            settingsRepository.updateSettings { cur ->
                cur.copy(
                    wallpaperStyle = if (cur.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE) {
                        WallpaperStyle.BOREALIS_TWILIGHT
                    } else {
                        cur.wallpaperStyle
                    },
                    customWallpaperPath = null,
                    customWallpaperIsLight = false,
                )
            }
        }
    }

    fun handleMissingCustomWallpaper(fallbackNotice: String) {
        viewModelScope.launch {
            val current = uiState.value.settings
            if (current.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE &&
                !wallpaperGateway.isCustomWallpaperPresent(current.customWallpaperPath)
            ) {
                evictWallpaperBitmapCache()
                settingsRepository.updateSettings { cur ->
                    cur.copy(
                        wallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
                        customWallpaperPath = null,
                        customWallpaperIsLight = false,
                    )
                }
                bannerFlow.value = fallbackNotice to false
            }
        }
    }

    fun createSystemWallpaperPickerIntent(): Intent = wallpaperGateway.createSystemWallpaperPickerIntent()

    fun authenticateForProtectedAction(
        activity: FragmentActivity?,
        title: String,
        subtitle: String,
        onGranted: () -> Unit,
    ) {
        if (!biometricGateway.isAuthenticationAvailable()) {
            onGranted()
            return
        }
        val hostActivity = activity ?: return
        viewModelScope.launch {
            val authenticated = biometricGateway.authenticate(
                activity = hostActivity,
                title = title,
                subtitle = subtitle,
            )
            if (authenticated) {
                onGranted()
            }
        }
    }

    fun unhideApp(key: ComponentKey) {
        viewModelScope.launch {
            appCatalogRepository.setAppHidden(key, false)
        }
    }

    fun unlockApp(key: ComponentKey) {
        viewModelScope.launch {
            appCatalogRepository.setAppLocked(key, false)
        }
    }

    fun openNotificationAccessSettings() {
        badgeGateway.openNotificationListenerSettings()
    }

    fun openDefaultLauncherSettings() {
        roleGateway.openHomeLauncherChooser()
    }

    fun exportBackupToUri(
        uri: Uri,
        successMsg: String,
        passphrase: String? = null,
        isTabletViewport: Boolean = false,
    ) {
        viewModelScope.launch {
            val json = backupRepository.exportBackupJson(
                currentSettings = uiState.value.settings,
                passphrase = passphrase,
                isTabletViewport = isTabletViewport,
            )
            val writeRes = withContext(dispatchers.io) {
                val ctx = context ?: return@withContext SystemResult.Failure("No context available")
                safeSystemCall("exportBackup") {
                    ctx.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Cannot open destination URI")
                }
            }
            bannerFlow.value = when (writeRes) {
                is SystemResult.Success -> successMsg to false
                is SystemResult.Failure -> writeRes.reason to false
            }
        }
    }

    fun importBackupFromUri(
        uri: Uri,
        passphrase: String? = null,
        onSuccessFormat: (Int) -> String,
        onErrorFormat: (String) -> String,
        onNeedsPassphrase: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val rawRes = withContext(dispatchers.io) {
                val ctx = context ?: return@withContext SystemResult.Failure("No context available")
                safeSystemCall("importBackup") {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        val maxBytes = 5 * 1024 * 1024 + 1024
                        val buffer = ByteArray(16 * 1024)
                        val out = java.io.ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val r = input.read(buffer)
                            if (r <= 0) break
                            total += r
                            require(total <= maxBytes) { "Backup file exceeds 5 MB limit" }
                            out.write(buffer, 0, r)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: throw IllegalStateException("Cannot read selected backup file")
                }
            }
            when (rawRes) {
                is SystemResult.Failure -> {
                    bannerFlow.value = onErrorFormat(rawRes.reason) to false
                }
                is SystemResult.Success -> {
                    val rawJson = rawRes.data
                    if (BackupCryptoEngine.isEncrypted(rawJson) && passphrase.isNullOrBlank() && onNeedsPassphrase != null) {
                        onNeedsPassphrase(rawJson)
                        return@launch
                    }
                    importBackupRawJson(rawJson, passphrase, onSuccessFormat, onErrorFormat)
                }
            }
        }
    }

    fun importBackupRawJson(
        rawJson: String,
        passphrase: String?,
        onSuccessFormat: (Int) -> String,
        onErrorFormat: (String) -> String,
    ) {
        viewModelScope.launch {
            when (val imported = backupRepository.importBackupJson(rawJson, passphrase)) {
                is SystemResult.Success -> {
                    bannerFlow.value = onSuccessFormat(imported.data) to false
                }
                is SystemResult.Failure -> {
                    bannerFlow.value = onErrorFormat(imported.reason) to false
                }
            }
        }
    }

    fun wipeAllLocalData(onDone: () -> Unit) {
        viewModelScope.launch {
            val deletedWidgetIds = backupRepository.wipeAllLocalData()
            deletedWidgetIds.forEach { widgetHostManager.deleteWidgetId(it.value) }
            wallpaperGateway.deleteCustomWallpapers()
            evictWallpaperBitmapCache()
            iconLoader.invalidateAll()
            onDone()
        }
    }
}

@Composable
fun SettingsOverlay(
    visible: Boolean,
    isTabletViewport: Boolean,
    versionName: String,
    onClose: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    if (!visible) return

    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshExternalState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NavHost(
        navController = navController,
        startDestination = SettingsHomeRoute,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable<SettingsHomeRoute> {
            BackHandler(onBack = onClose)
            SettingsMainContent(
                state = state,
                isTabletViewport = isTabletViewport,
                versionName = versionName,
                viewModel = viewModel,
                onClose = onClose,
                onOpenHiddenApps = { navController.navigate(HiddenAppsRoute) },
                onOpenLockedApps = { navController.navigate(LockedAppsRoute) },
                onOpenPrivacyPolicy = { navController.navigate(PrivacyPolicyRoute) },
                onOpenLicenses = { navController.navigate(OpenSourceLicensesRoute) },
            )
        }
        composable<HiddenAppsRoute> {
            HiddenAppsSubScreen(
                hiddenApps = state.hiddenApps,
                settings = state.settings,
                iconLoader = viewModel.iconLoader,
                onUnhide = viewModel::unhideApp,
                onBack = { navController.popBackStack() },
            )
        }
        composable<LockedAppsRoute> {
            LockedAppsSubScreen(
                lockedApps = state.lockedApps,
                settings = state.settings,
                iconLoader = viewModel.iconLoader,
                onUnlock = viewModel::unlockApp,
                onBack = { navController.popBackStack() },
            )
        }
        composable<PrivacyPolicyRoute> {
            StaticInfoSubScreen(
                title = stringResource(R.string.settings_privacy_policy_cta),
                body = stringResource(R.string.settings_privacy_policy_body),
                onBack = { navController.popBackStack() },
            )
        }
        composable<OpenSourceLicensesRoute> {
            StaticInfoSubScreen(
                title = stringResource(R.string.settings_licenses_cta),
                body = stringResource(R.string.settings_licenses_body),
                onBack = { navController.popBackStack() },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsMainContent(
    state: SettingsUiState,
    isTabletViewport: Boolean,
    versionName: String,
    viewModel: SettingsViewModel,
    onClose: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenLockedApps: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findFragmentActivity() }
    val resources = LocalResources.current
    val hostView = LocalView.current
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val isSearching = searchQuery.text.isNotBlank()
    val visibleSections = remember(searchQuery.text) {
        filterSettingsSections(searchQuery.text)
    }
    val activeJumpSection by remember {
        derivedStateOf {
            SettingsSection.entries.getOrElse(listState.firstVisibleItemIndex) {
                SettingsSection.APPEARANCE
            }
        }
    }

    LaunchedEffect(searchQuery.text) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    var showWipeConfirm by remember { mutableStateOf(false) }
    var pendingRestoreSnapshot by remember { mutableStateOf<SnapshotSummary?>(null) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var showDecryptDialog by remember { mutableStateOf(false) }
    var decryptPassphrase by remember { mutableStateOf("") }
    var pendingImportRawJson by remember { mutableStateOf<String?>(null) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    // Protect destructive wipe confirmation against tapjacking overlays (section 11.3).
    DisposableEffect(showWipeConfirm) {
        val previous = hostView.filterTouchesWhenObscured
        if (showWipeConfirm) hostView.filterTouchesWhenObscured = true
        onDispose { hostView.filterTouchesWhenObscured = previous }
    }

    val exportedLabel = stringResource(R.string.settings_backup_exported)
    val diagCopiedLabel = stringResource(R.string.settings_diagnostics_copied)
    val biometricUnavailableMsg = stringResource(R.string.biometric_unavailable_notice)
    val biometricSettingsTitle = stringResource(R.string.biometric_unlock_settings_title)
    val biometricSettingsSubtitle = stringResource(R.string.biometric_unlock_settings_subtitle)
    val wallpaperImportErrorMsg = stringResource(R.string.settings_wallpaper_import_error)
    val wallpaperMissingMsg = stringResource(R.string.settings_wallpaper_missing_fallback)
    val snapshotRestoredMsg = stringResource(R.string.settings_snapshot_restored_notice)

    LaunchedEffect(state.isCustomWallpaperMissing) {
        if (state.isCustomWallpaperMissing) {
            viewModel.handleMissingCustomWallpaper(wallpaperMissingMsg)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.pickCustomWallpaper(uri, errorMessage = wallpaperImportErrorMsg)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val pass = exportPassphrase.takeIf { it.isNotBlank() }
            viewModel.exportBackupToUri(
                uri = uri,
                successMsg = exportedLabel,
                passphrase = pass,
                isTabletViewport = isTabletViewport,
            )
        }
        exportPassphrase = ""
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(
                uri = uri,
                passphrase = null,
                onSuccessFormat = { count -> resources.getString(R.string.settings_backup_imported, count) },
                onErrorFormat = { err -> resources.getString(R.string.settings_backup_failed, err) },
                onNeedsPassphrase = { rawJson ->
                    pendingImportRawJson = rawJson
                    decryptPassphrase = ""
                    showDecryptDialog = true
                },
            )
        }
    }

    val activeTierDisplayName = when (state.activeGlassTier) {
        GlassTier.TIER_A_AGSL -> stringResource(R.string.settings_glass_tier_a)
        GlassTier.TIER_B_BLUR -> stringResource(R.string.settings_glass_tier_b)
        GlassTier.TIER_C_SOLID -> stringResource(R.string.settings_glass_tier_c)
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(safeInsets)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyDown) {
                        when {
                            showExportPasswordDialog -> {
                                showExportPasswordDialog = false
                                exportPassphrase = ""
                            }
                            showDecryptDialog -> {
                                showDecryptDialog = false
                                pendingImportRawJson = null
                                decryptPassphrase = ""
                            }
                            pendingRestoreSnapshot != null -> pendingRestoreSnapshot = null
                            showWipeConfirm -> showWipeConfirm = false
                            searchQuery.text.isNotEmpty() -> searchQuery = TextFieldValue("")
                            else -> onClose()
                        }
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = AuroraTypography.headlineMedium,
                    color = palette.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = AuroraSpacing.sm),
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = AuroraSpacing.minTouchTarget,
                            minHeight = AuroraSpacing.minTouchTarget,
                        )
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = palette.onBackground,
                    )
                }
            }

            if (state.statusBanner != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs)
                        .clip(RoundedCornerShape(AuroraRadii.input))
                        .background(palette.surfaceVariant)
                        .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(AuroraRadii.input))
                        .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
                ) {
                    Text(
                        text = state.statusBanner,
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.canUndoLastGridChange) {
                        TextButton(
                            onClick = { viewModel.undoLatestSnapshot(restoredNotice = snapshotRestoredMsg) },
                            modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(stringResource(R.string.action_undo), color = palette.accent)
                        }
                    } else {
                        TextButton(
                            onClick = viewModel::dismissBanner,
                            modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(stringResource(R.string.action_close), color = palette.accent)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.settings_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = palette.accent,
                    )
                },
                trailingIcon = {
                    if (searchQuery.text.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = TextFieldValue("") },
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = AuroraSpacing.minTouchTarget,
                                    minHeight = AuroraSpacing.minTouchTarget,
                                )
                                .auroraFocusRing(CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = palette.onSurface,
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                ),
                shape = RoundedCornerShape(AuroraRadii.input),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AuroraSpacing.md)
                    .padding(bottom = AuroraSpacing.sm)
                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
            )

            if (!isSearching) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    contentPadding = PaddingValues(horizontal = AuroraSpacing.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AuroraSpacing.sm),
                ) {
                    items(
                        items = SettingsSection.entries,
                        key = { "jump_${it.name}" },
                    ) { section ->
                        val isCurrent = activeJumpSection == section
                        val pillShape = RoundedCornerShape(AuroraRadii.input)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(pillShape)
                                .background(if (isCurrent) palette.accent else palette.surfaceVariant)
                                .then(
                                    if (isCurrent) {
                                        Modifier
                                    } else {
                                        Modifier.border(
                                            width = 1.dp,
                                            color = palette.outline.copy(alpha = 0.28f),
                                            shape = pillShape,
                                        )
                                    },
                                )
                                .auroraFocusRing(pillShape)
                                .selectable(
                                    selected = isCurrent,
                                    role = Role.Tab,
                                    onClick = {
                                        scope.launch {
                                            listState.animateScrollToItem(section.ordinal)
                                        }
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = AuroraSpacing.xs),
                        ) {
                            Text(
                                text = stringResource(section.jumpLabelRes),
                                style = AuroraTypography.bodyMedium,
                                color = if (isCurrent) palette.onAccent else palette.onSurface,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = AuroraSpacing.md,
                    end = AuroraSpacing.md,
                    bottom = AuroraSpacing.xl,
                ),
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (visibleSections.isEmpty()) {
                    item(key = "settings_search_empty") {
                        val emptyCardShape = RoundedCornerShape(AuroraRadii.card)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(emptyCardShape)
                                .background(palette.surface)
                                .border(1.dp, palette.outline.copy(alpha = 0.25f), emptyCardShape)
                                .padding(AuroraSpacing.md),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_search_no_results),
                                style = AuroraTypography.bodyLarge,
                                color = palette.onSurfaceSecondary,
                            )
                            TextButton(
                                onClick = { searchQuery = TextFieldValue("") },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_clear),
                                    color = palette.accent,
                                )
                            }
                        }
                    }
                }

                // 1. Appearance & Wallpaper
                if (SettingsSection.APPEARANCE in visibleSections) {
                item(key = "grp_appearance") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_appearance)) {
                        if (!isSearching) {
                            SettingsLiveHomePreviewCard(
                                settings = state.settings,
                                hasValidCustomWallpaper = state.hasValidCustomWallpaper,
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_theme_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to R.string.settings_theme_system,
                                ThemeMode.LIGHT to R.string.settings_theme_light,
                                ThemeMode.DARK to R.string.settings_theme_dark,
                            ).forEach { (mode, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.themeMode == mode,
                                    onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_glass_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                GlassIntensity.AUTO to R.string.settings_glass_auto,
                                GlassIntensity.OFF to R.string.settings_glass_off,
                                GlassIntensity.LOW to R.string.settings_glass_low,
                                GlassIntensity.MEDIUM to R.string.settings_glass_medium,
                                GlassIntensity.HIGH to R.string.settings_glass_high,
                            ).forEach { (gi, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.glassIntensity == gi,
                                    onClick = { viewModel.updateSettings { it.copy(glassIntensity = gi) } },
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_active_tier, activeTierDisplayName),
                            style = AuroraTypography.labelMedium,
                            color = palette.accent,
                        )

                        Text(
                            text = stringResource(R.string.settings_wallpaper_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            contentPadding = PaddingValues(vertical = AuroraSpacing.xs),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(
                                items = WallpaperStyle.curatedPresets,
                                key = { it.name },
                            ) { style ->
                                WallpaperPreviewCard(
                                    label = stringResource(wallpaperLabelRes(style)),
                                    toneTag = stringResource(
                                        if (style.isLightBackdrop) {
                                            R.string.settings_wallpaper_light_tag
                                        } else {
                                            R.string.settings_wallpaper_dark_tag
                                        },
                                    ),
                                    selected = state.settings.wallpaperStyle == style,
                                    onClick = { viewModel.updateSettings { it.copy(wallpaperStyle = style) } },
                                ) {
                                    ProceduralWallpaperCanvas(
                                        style = style,
                                        customWallpaperPath = null,
                                        potatoMode = state.settings.potatoModeEnabled,
                                        dimAlpha = state.settings.wallpaperDimAlpha,
                                        maxDecodeDimension = 480,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            item(key = WallpaperStyle.SYSTEM_WALLPAPER.name) {
                                WallpaperPreviewCard(
                                    label = stringResource(R.string.settings_wallpaper_system),
                                    toneTag = stringResource(
                                        if (palette.isDark) {
                                            R.string.settings_wallpaper_dark_tag
                                        } else {
                                            R.string.settings_wallpaper_light_tag
                                        },
                                    ),
                                    selected = state.settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER,
                                    onClick = {
                                        viewModel.updateSettings {
                                            it.copy(wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER)
                                        }
                                    },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(
                                                        palette.surfaceVariant,
                                                        palette.accent.copy(alpha = 0.28f),
                                                        palette.surface,
                                                    ),
                                                ),
                                            ),
                                    ) {
                                        if (state.settings.wallpaperDimAlpha > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Color.Black.copy(
                                                            alpha = state.settings.wallpaperDimAlpha.coerceIn(0f, 0.55f),
                                                        ),
                                                    ),
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Outlined.Wallpaper,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                            }

                            item(key = WallpaperStyle.CUSTOM_IMAGE.name) {
                                WallpaperPreviewCard(
                                    label = stringResource(R.string.settings_wallpaper_pick_photo),
                                    toneTag = if (state.hasValidCustomWallpaper) {
                                        stringResource(
                                            if (state.settings.customWallpaperIsLight) {
                                                R.string.settings_wallpaper_light_tag
                                            } else {
                                                R.string.settings_wallpaper_dark_tag
                                            },
                                        )
                                    } else {
                                        null
                                    },
                                    selected = state.settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE &&
                                        state.hasValidCustomWallpaper,
                                    onClick = {
                                        if (state.hasValidCustomWallpaper) {
                                            viewModel.updateSettings {
                                                it.copy(wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE)
                                            }
                                        } else {
                                            photoPicker.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                                ),
                                            )
                                        }
                                    },
                                ) {
                                    if (state.hasValidCustomWallpaper) {
                                        ProceduralWallpaperCanvas(
                                            style = WallpaperStyle.CUSTOM_IMAGE,
                                            customWallpaperPath = state.settings.customWallpaperPath,
                                            potatoMode = state.settings.potatoModeEnabled,
                                            dimAlpha = state.settings.wallpaperDimAlpha,
                                            maxDecodeDimension = 480,
                                            onCustomWallpaperMissing = {
                                                viewModel.handleMissingCustomWallpaper(wallpaperMissingMsg)
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(palette.surfaceVariant),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.isCustomWallpaperMissing) {
                            Text(
                                text = wallpaperMissingMsg,
                                style = AuroraTypography.bodyMedium,
                                color = palette.error,
                            )
                        }

                        if (state.settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(viewModel.createSystemWallpaperPickerIntent())
                                    }
                                },
                                shape = RoundedCornerShape(AuroraRadii.input),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_wallpaper_system_picker_cta),
                                    color = palette.accent,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_wallpaper_pick_photo),
                                color = palette.accent,
                            )
                        }

                        if (state.hasValidCustomWallpaper || !state.settings.customWallpaperPath.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = viewModel::clearCustomWallpaper,
                                shape = RoundedCornerShape(AuroraRadii.input),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_wallpaper_clear_custom),
                                    color = palette.error,
                                )
                            }
                        }

                        val dimPercent = (state.settings.wallpaperDimAlpha.coerceIn(0f, 0.55f) * 100f).roundToInt()
                        Text(
                            text = stringResource(R.string.settings_wallpaper_dim_label, dimPercent),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                        Slider(
                            value = state.settings.wallpaperDimAlpha.coerceIn(0f, 0.55f),
                            onValueChange = { v ->
                                viewModel.updateSettings {
                                    it.copy(wallpaperDimAlpha = v.coerceIn(0f, 0.55f))
                                }
                            },
                            valueRange = 0f..0.55f,
                            modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_adaptive_accent_title),
                            subtitle = stringResource(R.string.settings_adaptive_accent_subtitle),
                            checked = state.settings.wallpaperAdaptiveAccent,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(wallpaperAdaptiveAccent = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_wallpaper_parallax_title),
                            subtitle = stringResource(R.string.settings_wallpaper_parallax_subtitle),
                            checked = state.settings.wallpaperParallaxEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(wallpaperParallaxEnabled = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_depth_effect_title),
                            subtitle = stringResource(R.string.settings_depth_effect_subtitle),
                            checked = state.settings.depthEffectEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(depthEffectEnabled = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_depth_tilt_title),
                            subtitle = stringResource(R.string.settings_depth_tilt_subtitle),
                            checked = state.settings.depthTiltParallaxEnabled,
                            enabled = state.settings.depthEffectEnabled && !state.settings.potatoModeEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(depthTiltParallaxEnabled = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_hide_status_bar_title),
                            subtitle = stringResource(R.string.settings_hide_status_bar_subtitle),
                            checked = state.settings.hideStatusBarOnHome,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(hideStatusBarOnHome = v) } },
                        )
                    }
                }
                }

                // 2. Grid & Dock
                if (SettingsSection.GRID in visibleSections) {
                item(key = "grp_grid") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_grid)) {
                        Text(
                            text = stringResource(R.string.settings_home_layout_title),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                HomeLayoutStyle.CLASSIC_GRID to R.string.settings_home_layout_classic,
                                HomeLayoutStyle.THUMB_REACH to R.string.settings_home_layout_thumb_reach,
                                HomeLayoutStyle.FOCUS_LIST to R.string.settings_home_layout_focus_list,
                            ).forEach { (layoutStyle, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.homeLayoutStyle == layoutStyle,
                                    onClick = { viewModel.updateSettings { it.copy(homeLayoutStyle = layoutStyle) } },
                                )
                            }
                        }
                        val layoutDescRes = when (state.settings.homeLayoutStyle) {
                            HomeLayoutStyle.CLASSIC_GRID -> R.string.settings_home_layout_classic_desc
                            HomeLayoutStyle.THUMB_REACH -> R.string.settings_home_layout_thumb_reach_desc
                            HomeLayoutStyle.FOCUS_LIST -> R.string.settings_home_layout_focus_list_desc
                        }
                        Text(
                            text = stringResource(layoutDescRes),
                            style = AuroraTypography.bodySmall,
                            color = palette.onSurfaceSecondary,
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_bottom_search_pill_title),
                            subtitle = stringResource(R.string.settings_bottom_search_pill_subtitle),
                            checked = state.settings.showBottomSearchPill,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showBottomSearchPill = v) } },
                        )

                        Text(
                            text = stringResource(R.string.settings_grid_preset_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                GridPreset.GRID_4X5 to "4 x 5",
                                GridPreset.GRID_4X6 to "4 x 6",
                                GridPreset.GRID_5X5 to "5 x 5",
                                GridPreset.GRID_5X6 to "5 x 6",
                            ).forEach { (preset, label) ->
                                val notice = stringResource(R.string.settings_grid_reflow_done, label)
                                SettingsPill(
                                    label = label,
                                    selected = state.settings.gridPreset == preset,
                                    onClick = { viewModel.changeGridPreset(preset, isTabletViewport, notice) },
                                )
                            }
                        }

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_lock_desktop_title),
                            subtitle = stringResource(R.string.settings_lock_desktop_subtitle),
                            checked = state.settings.desktopLocked,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(desktopLocked = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_grid_adaptive_tablet),
                            checked = state.settings.adaptiveTabletGrid,
                            onCheckedChange = { v -> viewModel.changeAdaptiveTabletGrid(v, isTabletViewport) },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_autoreflow_title),
                            subtitle = stringResource(R.string.settings_autoreflow_subtitle),
                            checked = state.settings.autoReflowGrid,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoReflowGrid = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_smart_header_title),
                            subtitle = stringResource(R.string.settings_smart_header_subtitle),
                            checked = state.settings.showSmartHeaderOnPage1,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showSmartHeaderOnPage1 = v) } },
                        )

                        Text(
                            text = stringResource(R.string.settings_icon_size_label, state.settings.iconSizeDp),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                        Slider(
                            value = state.settings.iconSizeDp.toFloat(),
                            onValueChange = { v -> viewModel.updateSettings { it.copy(iconSizeDp = v.roundToInt()) } },
                            valueRange = 52f..68f,
                            modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_show_labels),
                            checked = state.settings.showIconLabels,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showIconLabels = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_auto_add_new_apps_title),
                            subtitle = stringResource(R.string.settings_auto_add_new_apps_subtitle),
                            checked = state.settings.autoAddNewAppsToHome,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoAddNewAppsToHome = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_show_dock_title),
                            subtitle = stringResource(R.string.settings_show_dock_subtitle),
                            checked = state.settings.showDock,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showDock = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_show_dock_labels_title),
                            subtitle = stringResource(R.string.settings_show_dock_labels_subtitle),
                            checked = state.settings.showDockLabels,
                            enabled = state.settings.showDock,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showDockLabels = v) } },
                        )

                        Text(
                            text = stringResource(R.string.settings_dock_slots_label, state.settings.dockSlots),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(4, 5).forEach { slots ->
                                SettingsPill(
                                    label = "$slots",
                                    selected = state.settings.dockSlots == slots,
                                    onClick = { viewModel.changeDockSlots(slots, isTabletViewport) },
                                )
                            }
                        }
                    }
                }
                }

                // 3. Icons & Icon Packs
                if (SettingsSection.ICONS in visibleSections) {
                item(key = "grp_icons") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_icons)) {
                        Text(
                            text = stringResource(R.string.settings_icon_shape_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                IconShapeOption.SQUIRCLE to R.string.settings_shape_squircle,
                                IconShapeOption.CIRCLE to R.string.settings_shape_circle,
                                IconShapeOption.ROUNDED_SQUARE to R.string.settings_shape_rounded,
                            ).forEach { (shapeOpt, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.iconShape == shapeOpt,
                                    onClick = { viewModel.updateSettings { it.copy(iconShape = shapeOpt) } },
                                )
                            }
                        }

                        val activeIconStyle = state.settings.effectiveIconVisualStyle()
                        Text(
                            text = stringResource(R.string.settings_icon_style_title),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                IconVisualStyle.ORIGINAL to R.string.settings_icon_style_original,
                                IconVisualStyle.MONOCHROME to R.string.settings_icon_style_monochrome,
                                IconVisualStyle.LIQUID_GLASS to R.string.settings_icon_style_liquid_glass,
                            ).forEach { (visualStyle, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = activeIconStyle == visualStyle,
                                    onClick = {
                                        viewModel.updateSettings {
                                            it.copy(
                                                iconVisualStyle = visualStyle,
                                                monochromeIcons = (visualStyle == IconVisualStyle.MONOCHROME),
                                            )
                                        }
                                    },
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_folder_style_title),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                FolderCoverStyle.GRID_3X3 to R.string.settings_folder_style_grid_3x3,
                                FolderCoverStyle.LARGE_2X2 to R.string.settings_folder_style_large_2x2,
                                FolderCoverStyle.COVER_FIRST_APP to R.string.settings_folder_style_cover,
                            ).forEach { (coverStyle, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.folderCoverStyle == coverStyle,
                                    onClick = { viewModel.updateSettings { it.copy(folderCoverStyle = coverStyle) } },
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_icon_pack_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            SettingsPill(
                                label = stringResource(R.string.settings_icon_pack_none),
                                selected = state.settings.selectedIconPackPackage == null,
                                onClick = { viewModel.selectIconPack(null) },
                            )
                            state.iconPacks.forEach { pack ->
                                SettingsPill(
                                    label = pack.label,
                                    selected = state.settings.selectedIconPackPackage == pack.packageName,
                                    onClick = { viewModel.selectIconPack(pack.packageName) },
                                )
                            }
                        }
                    }
                }
                }

                // 4. Gestures & Search
                if (SettingsSection.GESTURES in visibleSections) {
                item(key = "grp_gestures") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_gestures)) {
                        Text(
                            text = stringResource(R.string.settings_swipe_down_title),
                            style = AuroraTypography.titleSmall,
                            color = palette.onSurface,
                        )
                        val activeSwipeDown = state.settings.effectiveSwipeDownAction()
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                SwipeDownAction.SPOTLIGHT to R.string.settings_swipe_down_spotlight,
                                SwipeDownAction.NOTIFICATION_SHADE to R.string.settings_swipe_down_notifications,
                                SwipeDownAction.CONTROL_PANEL to R.string.settings_swipe_down_control_panel,
                                SwipeDownAction.NONE to R.string.settings_swipe_down_none,
                            ).forEach { (action, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = activeSwipeDown == action,
                                    onClick = {
                                        viewModel.updateSettings {
                                            it.copy(
                                                swipeDownAction = action,
                                                swipeDownSpotlightEnabled = (action == SwipeDownAction.SPOTLIGHT),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_top_right_control),
                            checked = state.settings.topRightControlPanelEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(topRightControlPanelEnabled = v) } },
                        )
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_show_app_library),
                            checked = state.settings.showAppLibraryPage,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showAppLibraryPage = v) } },
                        )
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_contextual_recs_title),
                            subtitle = stringResource(R.string.settings_contextual_recs_subtitle),
                            checked = state.settings.contextualRecommendationsEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(contextualRecommendationsEnabled = v) } },
                        )
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_search_history),
                            checked = state.settings.saveSearchHistory,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(saveSearchHistory = v) } },
                        )
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_search_settings),
                            checked = state.settings.includeSettingsInSearch,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(includeSettingsInSearch = v) } },
                        )
                        if (state.isContactsSearchSupported) {
                            SettingsSwitchRow(
                                label = stringResource(R.string.settings_search_contacts),
                                checked = state.settings.includeContactsInSearch,
                                onCheckedChange = { v -> viewModel.updateSettings { it.copy(includeContactsInSearch = v) } },
                            )
                        }

                        Text(
                            text = stringResource(R.string.settings_swipe_up_label),
                            style = AuroraTypography.titleSmall,
                            color = palette.onSurface,
                            modifier = Modifier.padding(top = AuroraSpacing.sm),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                SwipeUpAction.APP_LIBRARY to R.string.settings_swipe_up_app_library,
                                SwipeUpAction.SPOTLIGHT to R.string.settings_swipe_up_spotlight,
                                SwipeUpAction.NONE to R.string.settings_swipe_up_none,
                            ).forEach { (action, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.swipeUpAction == action,
                                    onClick = { viewModel.updateSettings { it.copy(swipeUpAction = action) } },
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_double_tap_title),
                            style = AuroraTypography.titleSmall,
                            color = palette.onSurface,
                            modifier = Modifier.padding(top = AuroraSpacing.sm),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            listOf(
                                DoubleTapAction.NONE to R.string.settings_double_tap_none,
                                DoubleTapAction.LOCK_SCREEN to R.string.settings_double_tap_lock,
                                DoubleTapAction.SPOTLIGHT to R.string.settings_double_tap_spotlight,
                                DoubleTapAction.CONTROL_PANEL to R.string.settings_double_tap_control,
                                DoubleTapAction.SETTINGS to R.string.settings_double_tap_settings,
                                DoubleTapAction.APP_LIBRARY to R.string.settings_double_tap_app_library,
                            ).forEach { (action, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.doubleTapAction == action,
                                    onClick = { viewModel.updateSettings { it.copy(doubleTapAction = action) } },
                                )
                            }
                        }
                    }
                }
                }

                // 5. Privacy & App Security
                if (SettingsSection.PRIVACY in visibleSections) {
                item(key = "grp_privacy") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_privacy)) {
                        if (state.badgeCapability != BadgeServiceCapability.UNSUPPORTED_IN_BUILD) {
                            SettingsSwitchRow(
                                label = stringResource(R.string.settings_badges_toggle),
                                subtitle = stringResource(R.string.settings_badges_subtitle),
                                checked = state.settings.notificationBadgesEnabled,
                                onCheckedChange = { v ->
                                    viewModel.updateSettings { it.copy(notificationBadgesEnabled = v) }
                                },
                            )
                            if (state.settings.notificationBadgesEnabled && state.badgeCapability == BadgeServiceCapability.PERMISSION_REQUIRED) {
                                OutlinedButton(
                                    onClick = viewModel::openNotificationAccessSettings,
                                    shape = RoundedCornerShape(AuroraRadii.input),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                        .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_badges_grant_cta),
                                        color = palette.accent,
                                    )
                                }
                            }
                        }

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_biometric_toggle),
                            subtitle = stringResource(R.string.settings_biometric_subtitle),
                            checked = state.settings.biometricAppLockEnabled,
                            onCheckedChange = { v ->
                                if (v) {
                                    if (!state.isBiometricAvailable) {
                                        android.widget.Toast.makeText(
                                            context,
                                            biometricUnavailableMsg,
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        viewModel.updateSettings { it.copy(biometricAppLockEnabled = true) }
                                    }
                                } else {
                                    viewModel.authenticateForProtectedAction(
                                        activity = hostActivity,
                                        title = biometricSettingsTitle,
                                        subtitle = biometricSettingsSubtitle,
                                    ) {
                                        viewModel.updateSettings { it.copy(biometricAppLockEnabled = false) }
                                    }
                                }
                            },
                        )

                        OutlinedButton(
                            onClick = {
                                viewModel.authenticateForProtectedAction(
                                    activity = hostActivity,
                                    title = biometricSettingsTitle,
                                    subtitle = biometricSettingsSubtitle,
                                    onGranted = onOpenHiddenApps,
                                )
                            },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_hidden_apps_cta, state.hiddenApps.size),
                                color = palette.onSurface,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.authenticateForProtectedAction(
                                    activity = hostActivity,
                                    title = biometricSettingsTitle,
                                    subtitle = biometricSettingsSubtitle,
                                    onGranted = onOpenLockedApps,
                                )
                            },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_locked_apps_cta, state.lockedApps.size),
                                color = palette.onSurface,
                            )
                        }

                        OutlinedButton(
                            onClick = { showWipeConfirm = true },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_wipe_data_cta),
                                color = palette.error,
                            )
                        }
                    }
                }
                }

                // 6. Backup, Restore & Default Home (UC-18, UC-20)
                if (SettingsSection.BACKUP in visibleSections) {
                item(key = "grp_backup") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_backup)) {
                        Button(
                            onClick = {
                                exportPassphrase = ""
                                showExportPasswordDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(stringResource(R.string.settings_export_backup))
                        }

                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_import_backup),
                                color = palette.onSurface,
                            )
                        }

                        Text(
                            text = stringResource(R.string.settings_snapshots_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        if (state.snapshots.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_snapshots_empty),
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurfaceSecondary,
                            )
                        } else {
                            val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
                            state.snapshots.forEach { snap ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(AuroraRadii.input))
                                        .background(palette.surfaceVariant)
                                        .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs),
                                ) {
                                    Text(
                                        text = dateFmt.format(Date(snap.createdAtEpochMs)),
                                        style = AuroraTypography.bodyMedium,
                                        color = palette.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = AuroraSpacing.sm),
                                    )
                                    TextButton(
                                        onClick = { pendingRestoreSnapshot = snap },
                                        modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_restore_snapshot),
                                            color = palette.accent,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(AuroraSpacing.xs))
                        OutlinedButton(
                            onClick = viewModel::openDefaultLauncherSettings,
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_switch_launcher),
                                color = palette.accent,
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_switch_launcher_sub),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                    }
                }
                }

                // 7. Performance & Accessibility
                if (SettingsSection.ADVANCED in visibleSections) {
                item(key = "grp_advanced") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_advanced)) {
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_potato_mode_title),
                            subtitle = stringResource(R.string.settings_potato_mode_subtitle),
                            checked = state.settings.potatoModeEnabled,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(potatoModeEnabled = v) } },
                        )

                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_force_light_mode),
                            checked = state.settings.lightModeForced,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(lightModeForced = v) } },
                        )
                        SettingsSwitchRow(
                            label = stringResource(R.string.settings_reduce_motion),
                            checked = state.settings.reduceMotionOverride == true,
                            onCheckedChange = { v ->
                                viewModel.updateSettings { it.copy(reduceMotionOverride = if (v) true else null) }
                            },
                        )
                        Text(
                            text = stringResource(R.string.settings_oem_battery_tip),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                    }
                }
                }

                // 8. About & Legal
                if (SettingsSection.ABOUT in visibleSections) {
                item(key = "grp_about") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_about)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        ) {
                            AuroraIsometricLogo(size = 40.dp)
                            Text(
                                text = stringResource(R.string.settings_version_label, versionName),
                                style = AuroraTypography.titleMedium,
                                color = palette.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenPrivacyPolicy,
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(stringResource(R.string.settings_privacy_policy_cta), color = palette.onSurface)
                        }
                        OutlinedButton(
                            onClick = onOpenLicenses,
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(stringResource(R.string.settings_licenses_cta), color = palette.onSurface)
                        }
                        OutlinedButton(
                            onClick = {
                                val report = buildString {
                                    appendLine("Aurora Launcher v$versionName")
                                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                                    appendLine("Android SDK: ${Build.VERSION.SDK_INT}")
                                    appendLine("Glass Tier: ${state.activeGlassTier.name}")
                                    appendLine("Grid Preset: ${state.settings.gridPreset.name}")
                                    appendLine("Home Layout: ${state.settings.homeLayoutStyle.name}")
                                    appendLine("Icon Style: ${state.settings.effectiveIconVisualStyle().name}")
                                    appendLine("Folder Style: ${state.settings.folderCoverStyle.name}")
                                    appendLine("Depth Effect: ${state.settings.depthEffectEnabled} (tilt=${state.settings.depthTiltParallaxEnabled})")
                                }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Aurora Diagnostics", report))
                                android.widget.Toast.makeText(context, diagCopiedLabel, android.widget.Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(stringResource(R.string.settings_copy_diagnostics), color = palette.accent)
                        }
                    }
                }
                }
            }
        }
    }

    val snapshotToRestore = pendingRestoreSnapshot
    if (snapshotToRestore != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreSnapshot = null },
            title = { Text(stringResource(R.string.settings_snapshot_restore_confirm_title)) },
            text = { Text(stringResource(R.string.settings_snapshot_restore_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreSnapshot = null
                        viewModel.restoreSnapshot(
                            snapshotId = snapshotToRestore.id,
                            restoredNotice = snapshotRestoredMsg,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text(stringResource(R.string.settings_restore_snapshot))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreSnapshot = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.accent)
                }
            },
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text(stringResource(R.string.settings_wipe_confirm_title)) },
            text = { Text(stringResource(R.string.settings_wipe_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeConfirm = false
                        viewModel.wipeAllLocalData(onDone = onClose)
                    },
                ) {
                    Text(stringResource(R.string.action_confirm), color = palette.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showExportPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                showExportPasswordDialog = false
                exportPassphrase = ""
            },
            title = { Text(stringResource(R.string.settings_backup_passphrase_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    Text(
                        stringResource(R.string.settings_backup_passphrase_hint),
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurfaceSecondary,
                    )
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = { exportPassphrase = it },
                        singleLine = true,
                        shape = RoundedCornerShape(AuroraRadii.input),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportPasswordDialog = false
                        exportLauncher.launch("aurora-launcher-backup.json")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExportPasswordDialog = false
                        exportPassphrase = ""
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.accent)
                }
            },
        )
    }

    if (showDecryptDialog) {
        AlertDialog(
            onDismissRequest = {
                showDecryptDialog = false
                pendingImportRawJson = null
                decryptPassphrase = ""
            },
            title = { Text(stringResource(R.string.settings_backup_decrypt_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    Text(
                        stringResource(R.string.settings_backup_decrypt_prompt),
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurfaceSecondary,
                    )
                    OutlinedTextField(
                        value = decryptPassphrase,
                        onValueChange = { decryptPassphrase = it },
                        singleLine = true,
                        shape = RoundedCornerShape(AuroraRadii.input),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val raw = pendingImportRawJson
                        val pass = decryptPassphrase
                        showDecryptDialog = false
                        pendingImportRawJson = null
                        decryptPassphrase = ""
                        if (raw != null) {
                            viewModel.importBackupRawJson(
                                rawJson = raw,
                                passphrase = pass,
                                onSuccessFormat = { count -> resources.getString(R.string.settings_backup_imported, count) },
                                onErrorFormat = { err -> resources.getString(R.string.settings_backup_failed, err) },
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDecryptDialog = false
                        pendingImportRawJson = null
                        decryptPassphrase = ""
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.accent)
                }
            },
        )
    }
}

internal fun shouldShowPreviewDock(settings: LauncherSettings): Boolean =
    settings.showDock && settings.homeLayoutStyle != HomeLayoutStyle.FOCUS_LIST

internal fun shouldShowPreviewBottomSearchPill(settings: LauncherSettings): Boolean =
    when (settings.homeLayoutStyle) {
        HomeLayoutStyle.CLASSIC_GRID -> settings.showBottomSearchPill
        HomeLayoutStyle.THUMB_REACH,
        HomeLayoutStyle.FOCUS_LIST,
        -> true
    }

internal fun homeLayoutLabelRes(style: HomeLayoutStyle): Int = when (style) {
    HomeLayoutStyle.CLASSIC_GRID -> R.string.settings_home_layout_classic
    HomeLayoutStyle.THUMB_REACH -> R.string.settings_home_layout_thumb_reach
    HomeLayoutStyle.FOCUS_LIST -> R.string.settings_home_layout_focus_list
}

internal fun iconVisualStyleLabelRes(style: IconVisualStyle): Int = when (style) {
    IconVisualStyle.ORIGINAL -> R.string.settings_icon_style_original
    IconVisualStyle.MONOCHROME -> R.string.settings_icon_style_monochrome
    IconVisualStyle.LIQUID_GLASS -> R.string.settings_icon_style_liquid_glass
}

internal fun folderCoverStyleLabelRes(style: FolderCoverStyle): Int = when (style) {
    FolderCoverStyle.GRID_3X3 -> R.string.settings_folder_style_grid_3x3
    FolderCoverStyle.LARGE_2X2 -> R.string.settings_folder_style_large_2x2
    FolderCoverStyle.COVER_FIRST_APP -> R.string.settings_folder_style_cover
}

@Composable
private fun SettingsLiveHomePreviewCard(
    settings: LauncherSettings,
    hasValidCustomWallpaper: Boolean,
) {
    val palette = AuroraTheme.palette
    val previewTitle = stringResource(R.string.settings_preview_title)
    val containerShape = RoundedCornerShape(AuroraRadii.card)
    val phoneShape = RoundedCornerShape(20.dp)
    val iconShape = remember(settings.iconShape) { resolveIconShape(settings.iconShape) }
    val visualStyle = settings.effectiveIconVisualStyle()
    val showPreviewDock = shouldShowPreviewDock(settings)
    val showBottomSearchPill = shouldShowPreviewBottomSearchPill(settings)
    val dockSlots = settings.dockSlots.coerceIn(4, 5)
    val dockIconSize = if (dockSlots >= 5) 13.dp else 14.5.dp
    val isLightBackdrop = settings.resolveUseDarkStatusBarIcons(
        isLightTheme = !palette.isDark,
        customWallpaperAvailable = hasValidCustomWallpaper,
    )
    val wallpaperTextColor = if (isLightBackdrop) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val statusPillColor = if (isLightBackdrop) {
        Color(0xFF11161F).copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.34f)
    }
    val wallpaperTextShadow = remember(isLightBackdrop) {
        if (isLightBackdrop) {
            Shadow(color = Color(0xD9FFFFFF), offset = Offset(0f, 1f), blurRadius = 3f)
        } else {
            Shadow(color = Color(0xCC060A12), offset = Offset(0f, 1.5f), blurRadius = 4f)
        }
    }
    val sampleAppColors = remember {
        listOf(
            Color(0xFF2F80ED),
            Color(0xFF27AE60),
            Color(0xFFF2994A),
            Color(0xFF9B51E0),
            Color(0xFFEB5757),
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = previewTitle,
            style = AuroraTypography.bodyMedium,
            color = palette.onSurfaceSecondary,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(containerShape)
                .background(palette.surfaceVariant.copy(alpha = 0.45f))
                .border(1.dp, palette.outline.copy(alpha = 0.22f), containerShape)
                .padding(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(114.dp)
                    .height(204.dp)
                    .clip(phoneShape)
                    .border(
                        width = 1.5.dp,
                        color = palette.outline.copy(alpha = if (palette.isDark) 0.58f else 0.48f),
                        shape = phoneShape,
                    )
                    .clearAndSetSemantics { contentDescription = previewTitle },
            ) {
                if (settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        palette.surfaceVariant,
                                        palette.accent.copy(alpha = 0.28f),
                                        palette.surface,
                                    ),
                                ),
                            ),
                    )
                    if (settings.wallpaperDimAlpha > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = settings.wallpaperDimAlpha.coerceIn(0f, 0.55f))),
                        )
                    }
                } else {
                    ProceduralWallpaperCanvas(
                        style = settings.wallpaperStyle,
                        customWallpaperPath = settings.customWallpaperPath,
                        potatoMode = settings.potatoModeEnabled,
                        dimAlpha = settings.wallpaperDimAlpha,
                        maxDecodeDimension = 480,
                        depthEffectEnabled = settings.depthEffectEnabled,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(statusPillColor),
                    )

                    when (settings.homeLayoutStyle) {
                        HomeLayoutStyle.CLASSIC_GRID -> {
                            if (settings.showSmartHeaderOnPage1) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "09:41",
                                            style = AuroraTypography.titleSmall.copy(
                                                fontSize = 13.sp,
                                                lineHeight = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                shadow = wallpaperTextShadow,
                                            ),
                                            color = wallpaperTextColor,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(26.dp)
                                                .height(2.5.dp)
                                                .clip(CircleShape)
                                                .background(wallpaperTextColor.copy(alpha = 0.65f)),
                                        )
                                    }
                                    if (!showBottomSearchPill) {
                                        MiniPreviewSearchPill(isLightBackdrop = isLightBackdrop)
                                    }
                                }
                            }

                            MiniPreviewIconGridRow(
                                colors = sampleAppColors,
                                startIndex = 0,
                                includeFolderAtEnd = false,
                                coverStyle = settings.folderCoverStyle,
                                iconShape = iconShape,
                                visualStyle = visualStyle,
                                isLightBackdrop = isLightBackdrop,
                                showLabels = settings.showIconLabels,
                                wallpaperTextColor = wallpaperTextColor,
                                iconSize = 16.dp,
                            )
                            MiniPreviewIconGridRow(
                                colors = sampleAppColors,
                                startIndex = 2,
                                includeFolderAtEnd = true,
                                coverStyle = settings.folderCoverStyle,
                                iconShape = iconShape,
                                visualStyle = visualStyle,
                                isLightBackdrop = isLightBackdrop,
                                showLabels = settings.showIconLabels,
                                wallpaperTextColor = wallpaperTextColor,
                                iconSize = 16.dp,
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            if (showBottomSearchPill) {
                                MiniPreviewSearchPill(isLightBackdrop = isLightBackdrop)
                            }
                            if (showPreviewDock) {
                                MiniPreviewDock(
                                    slots = dockSlots,
                                    colors = sampleAppColors,
                                    iconShape = iconShape,
                                    visualStyle = visualStyle,
                                    isLightBackdrop = isLightBackdrop,
                                    iconSize = dockIconSize,
                                )
                            }
                        }

                        HomeLayoutStyle.THUMB_REACH -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(28.dp)
                                            .height(2.5.dp)
                                            .clip(CircleShape)
                                            .background(wallpaperTextColor.copy(alpha = 0.72f)),
                                    )
                                    Text(
                                        text = "09:41",
                                        style = AuroraTypography.headlineMedium.copy(
                                            fontSize = 22.sp,
                                            lineHeight = 24.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            shadow = wallpaperTextShadow,
                                        ),
                                        color = wallpaperTextColor,
                                    )
                                }
                                if (settings.depthEffectEnabled && !settings.potatoModeEnabled) {
                                    ProceduralWallpaperForegroundDepthLayer(
                                        style = settings.wallpaperStyle,
                                        potatoMode = false,
                                        prominentDepthCrest = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            MiniPreviewIconGridRow(
                                colors = sampleAppColors,
                                startIndex = 0,
                                includeFolderAtEnd = false,
                                coverStyle = settings.folderCoverStyle,
                                iconShape = iconShape,
                                visualStyle = visualStyle,
                                isLightBackdrop = isLightBackdrop,
                                showLabels = settings.showIconLabels,
                                wallpaperTextColor = wallpaperTextColor,
                                iconSize = 15.dp,
                            )
                            MiniPreviewIconGridRow(
                                colors = sampleAppColors,
                                startIndex = 2,
                                includeFolderAtEnd = true,
                                coverStyle = settings.folderCoverStyle,
                                iconShape = iconShape,
                                visualStyle = visualStyle,
                                isLightBackdrop = isLightBackdrop,
                                showLabels = settings.showIconLabels,
                                wallpaperTextColor = wallpaperTextColor,
                                iconSize = 15.dp,
                            )

                            MiniPreviewSearchPill(isLightBackdrop = isLightBackdrop)

                            if (showPreviewDock) {
                                MiniPreviewDock(
                                    slots = dockSlots,
                                    colors = sampleAppColors,
                                    iconShape = iconShape,
                                    visualStyle = visualStyle,
                                    isLightBackdrop = isLightBackdrop,
                                    iconSize = dockIconSize,
                                )
                            }
                        }

                        HomeLayoutStyle.FOCUS_LIST -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height(2.5.dp)
                                            .clip(CircleShape)
                                            .background(wallpaperTextColor.copy(alpha = 0.70f)),
                                    )
                                    Text(
                                        text = "09:41",
                                        style = AuroraTypography.titleLarge.copy(
                                            fontSize = 18.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            shadow = wallpaperTextShadow,
                                        ),
                                        color = wallpaperTextColor,
                                    )
                                }
                                if (settings.depthEffectEnabled && !settings.potatoModeEnabled) {
                                    ProceduralWallpaperForegroundDepthLayer(
                                        style = settings.wallpaperStyle,
                                        potatoMode = false,
                                        prominentDepthCrest = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                listOf(
                                    48.dp to sampleAppColors[0],
                                    58.dp to sampleAppColors[1],
                                    42.dp to sampleAppColors[2],
                                ).forEach { (barWidth, tint) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        MiniPreviewAppIcon(
                                            accentColor = tint,
                                            iconShape = iconShape,
                                            visualStyle = visualStyle,
                                            isLightBackdrop = isLightBackdrop,
                                            size = 14.dp,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(barWidth)
                                                .height(3.5.dp)
                                                .clip(CircleShape)
                                                .background(wallpaperTextColor.copy(alpha = 0.88f)),
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MiniPreviewFolderTile(
                                        coverStyle = settings.folderCoverStyle,
                                        iconShape = iconShape,
                                        visualStyle = visualStyle,
                                        isLightBackdrop = isLightBackdrop,
                                        size = 14.dp,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(50.dp)
                                            .height(3.5.dp)
                                            .clip(CircleShape)
                                            .background(wallpaperTextColor.copy(alpha = 0.88f)),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            MiniPreviewSearchPill(isLightBackdrop = isLightBackdrop)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(wallpaperTextColor.copy(alpha = 0.45f)),
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                LivePreviewSummaryItem(
                    label = stringResource(R.string.settings_wallpaper_label),
                    value = stringResource(wallpaperLabelRes(settings.wallpaperStyle)),
                )
                LivePreviewSummaryItem(
                    label = stringResource(R.string.settings_home_layout_title),
                    value = stringResource(homeLayoutLabelRes(settings.homeLayoutStyle)),
                )
                LivePreviewSummaryItem(
                    label = stringResource(R.string.settings_icon_style_title),
                    value = stringResource(iconVisualStyleLabelRes(visualStyle)),
                )
                LivePreviewSummaryItem(
                    label = stringResource(R.string.settings_folder_style_title),
                    value = stringResource(folderCoverStyleLabelRes(settings.folderCoverStyle)),
                )
            }
        }
    }
}

@Composable
private fun LivePreviewSummaryItem(
    label: String,
    value: String,
) {
    val palette = AuroraTheme.palette
    Column(
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = AuroraTypography.labelSmall,
            color = palette.onSurfaceSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = AuroraTypography.titleSmall,
            color = palette.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniPreviewIconGridRow(
    colors: List<Color>,
    startIndex: Int,
    includeFolderAtEnd: Boolean,
    coverStyle: FolderCoverStyle,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    showLabels: Boolean,
    wallpaperTextColor: Color,
    iconSize: Dp,
) {
    val appCount = if (includeFolderAtEnd) 3 else 4
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (i in 0 until appCount) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MiniPreviewAppIcon(
                    accentColor = colors[(startIndex + i) % colors.size],
                    iconShape = iconShape,
                    visualStyle = visualStyle,
                    isLightBackdrop = isLightBackdrop,
                    size = iconSize,
                )
                if (showLabels) {
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(wallpaperTextColor.copy(alpha = 0.72f)),
                    )
                }
            }
        }
        if (includeFolderAtEnd) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MiniPreviewFolderTile(
                    coverStyle = coverStyle,
                    iconShape = iconShape,
                    visualStyle = visualStyle,
                    isLightBackdrop = isLightBackdrop,
                    size = iconSize,
                )
                if (showLabels) {
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(wallpaperTextColor.copy(alpha = 0.72f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPreviewAppIcon(
    accentColor: Color,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    size: Dp,
) {
    val palette = AuroraTheme.palette
    val coreColor = when (visualStyle) {
        IconVisualStyle.ORIGINAL -> accentColor
        IconVisualStyle.MONOCHROME -> if (isLightBackdrop) Color(0xFF334155) else Color(0xFFDDE5F0)
        IconVisualStyle.LIQUID_GLASS -> lerp(accentColor, palette.accent, 0.25f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(iconShape)
            .then(
                if (visualStyle == IconVisualStyle.LIQUID_GLASS) {
                    Modifier
                        .background(
                            Brush.linearGradient(
                                0f to lerp(palette.glassFill, palette.accent, 0.24f).copy(alpha = 0.56f),
                                1f to lerp(palette.glassFill, palette.surface, 0.20f).copy(alpha = 0.42f),
                                start = Offset.Zero,
                                end = Offset.Infinite,
                            ),
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                0f to Color.White.copy(alpha = 0.88f),
                                1f to palette.accent.copy(alpha = 0.56f),
                                start = Offset.Zero,
                                end = Offset.Infinite,
                            ),
                            shape = iconShape,
                        )
                } else {
                    Modifier
                        .background(coreColor)
                        .border(0.5.dp, Color.White.copy(alpha = 0.28f), iconShape)
                },
            ),
    ) {
        if (visualStyle == IconVisualStyle.LIQUID_GLASS) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.76f)
                    .clip(iconShape)
                    .background(coreColor.copy(alpha = 0.86f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.36f),
                            0.45f to Color.White.copy(alpha = 0.08f),
                            0.65f to Color.Transparent,
                            1f to palette.accent.copy(alpha = 0.22f),
                            start = Offset.Zero,
                            end = Offset.Infinite,
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.42f)
                    .clip(CircleShape)
                    .background(
                        if (visualStyle == IconVisualStyle.MONOCHROME) {
                            if (isLightBackdrop) Color.White.copy(alpha = 0.82f) else Color(0xFF0F172A).copy(alpha = 0.72f)
                        } else {
                            Color.White.copy(alpha = 0.82f)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun MiniPreviewFolderTile(
    coverStyle: FolderCoverStyle,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    size: Dp,
) {
    val palette = AuroraTheme.palette
    val isLiquidGlass = visualStyle == IconVisualStyle.LIQUID_GLASS
    val isMonochrome = visualStyle == IconVisualStyle.MONOCHROME
    val containerBg = when {
        isLiquidGlass -> lerp(palette.glassFill, palette.accent, 0.20f).copy(alpha = 0.56f)
        isLightBackdrop -> Color.White.copy(alpha = 0.68f)
        else -> Color(0xFF161D29).copy(alpha = 0.72f)
    }
    val dotTintPrimary = when {
        isMonochrome -> if (isLightBackdrop) Color(0xFF334155) else Color(0xFFDDE5F0)
        else -> Color(0xFF38BDF8)
    }
    val dotTintSecondary = when {
        isMonochrome -> if (isLightBackdrop) Color(0xFF64748B) else Color(0xFF94A3B8)
        else -> Color(0xFFF59E0B)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(iconShape)
            .background(containerBg)
            .border(
                width = if (isLiquidGlass) 1.dp else 0.6.dp,
                color = if (isLiquidGlass) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.35f),
                shape = iconShape,
            )
            .padding(2.5.dp),
    ) {
        when (coverStyle) {
            FolderCoverStyle.GRID_3X3 -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    repeat(3) { r ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            repeat(3) { c ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(if ((r + c) % 2 == 0) dotTintPrimary else dotTintSecondary),
                                )
                            }
                        }
                    }
                }
            }
            FolderCoverStyle.LARGE_2X2 -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.5.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    repeat(2) { r ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            repeat(2) { c ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if ((r + c) % 2 == 0) dotTintPrimary else dotTintSecondary),
                                )
                            }
                        }
                    }
                }
            }
            FolderCoverStyle.COVER_FIRST_APP -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.75f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.65f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 2.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(dotTintPrimary),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }
        }
        if (isLiquidGlass) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 0.30f),
                            0.55f to Color.Transparent,
                            1f to palette.accent.copy(alpha = 0.20f),
                            start = Offset.Zero,
                            end = Offset.Infinite,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun MiniPreviewSearchPill(
    isLightBackdrop: Boolean,
) {
    val pillBg = if (isLightBackdrop) {
        Color(0xE6F6F5F0)
    } else {
        Color(0xCC141C2B)
    }
    val contentTint = if (isLightBackdrop) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val pillShape = RoundedCornerShape(6.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(11.dp)
            .clip(pillShape)
            .background(pillBg)
            .border(0.6.dp, Color.White.copy(alpha = 0.34f), pillShape)
            .padding(horizontal = 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(contentTint.copy(alpha = 0.78f)),
        )
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(contentTint.copy(alpha = 0.44f)),
        )
    }
}

@Composable
private fun MiniPreviewDock(
    slots: Int,
    colors: List<Color>,
    iconShape: Shape,
    visualStyle: IconVisualStyle,
    isLightBackdrop: Boolean,
    iconSize: Dp = 14.5.dp,
) {
    val dockShape = RoundedCornerShape(10.dp)
    val dockBg = if (isLightBackdrop) {
        Color(0xCCF6F5F0)
    } else {
        Color(0xB8141C2B)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(dockBg)
            .border(0.75.dp, Color.White.copy(alpha = 0.36f), dockShape)
            .padding(horizontal = 4.dp, vertical = 3.5.dp),
    ) {
        for (i in 0 until slots) {
            MiniPreviewAppIcon(
                accentColor = colors[i % colors.size],
                iconShape = iconShape,
                visualStyle = visualStyle,
                isLightBackdrop = isLightBackdrop,
                size = iconSize,
            )
        }
    }
}

@Composable
private fun WallpaperPreviewCard(
    label: String,
    toneTag: String?,
    selected: Boolean,
    onClick: () -> Unit,
    previewContent: @Composable () -> Unit,
) {
    val palette = AuroraTheme.palette
    val cardShape = RoundedCornerShape(AuroraRadii.input)
    Column(
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
        modifier = Modifier
            .width(102.dp)
            .clip(cardShape)
            .auroraFocusRing(cardShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(cardShape)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) palette.accent else palette.outline.copy(alpha = 0.35f),
                    shape = cardShape,
                ),
        ) {
            previewContent()

            if (toneTag != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.iconLabelScrim)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = toneTag,
                        style = AuroraTypography.labelSmall,
                        color = palette.iconLabelText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (selected) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .border(1.dp, palette.onAccent, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Text(
            text = label,
            style = AuroraTypography.labelMedium,
            color = if (selected) palette.accent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

internal fun wallpaperLabelRes(style: WallpaperStyle): Int = when (style) {
    WallpaperStyle.BOREALIS_TWILIGHT -> R.string.settings_wallpaper_borealis
    WallpaperStyle.SOLAR_FLARE -> R.string.wallpaper_style_solar_flare
    WallpaperStyle.MIDNIGHT_AURORA -> R.string.wallpaper_style_midnight_aurora
    WallpaperStyle.PASTEL_SILK -> R.string.wallpaper_style_pastel_silk
    WallpaperStyle.IVORY_MIST -> R.string.settings_wallpaper_ivory
    WallpaperStyle.SLATE_HORIZON -> R.string.settings_wallpaper_slate
    WallpaperStyle.GLACIER_MORNING -> R.string.settings_wallpaper_glacier_morning
    WallpaperStyle.NORDIC_PINE -> R.string.settings_wallpaper_nordic_pine
    WallpaperStyle.NORDIC_DUNE -> R.string.settings_wallpaper_nordic_dune
    WallpaperStyle.OBSIDIAN_EMBER -> R.string.settings_wallpaper_obsidian_ember
    WallpaperStyle.AURA_FLOW -> R.string.settings_wallpaper_aura_flow
    WallpaperStyle.IRIDESCENT_STRATA -> R.string.settings_wallpaper_iridescent_strata
    WallpaperStyle.SYSTEM_WALLPAPER -> R.string.settings_wallpaper_system
    WallpaperStyle.CUSTOM_IMAGE -> R.string.settings_wallpaper_pick_photo
}

@Composable
private fun HiddenAppsSubScreen(
    hiddenApps: List<AppEntry>,
    settings: LauncherSettings,
    iconLoader: IconCacheAndLoader,
    onUnhide: (ComponentKey) -> Unit,
    onBack: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val iconShape = remember(settings.iconShape) { resolveIconShape(settings.iconShape) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler(onBack = onBack)
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(safeInsets)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyDown) onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(AuroraSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = AuroraSpacing.minTouchTarget,
                            minHeight = AuroraSpacing.minTouchTarget,
                        )
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_hidden_apps_title),
                    style = AuroraTypography.headlineMedium,
                    color = palette.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (hiddenApps.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_hidden_apps_empty),
                    style = AuroraTypography.bodyLarge,
                    color = palette.onSurfaceSecondary,
                    modifier = Modifier.padding(AuroraSpacing.md),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    items(hiddenApps, key = { it.key.asCompactKey() }) { app ->
                        val displayLabel = settings.effectiveAppLabel(app)
                        val iconBitmap = rememberAppIcon(
                            iconLoader = iconLoader,
                            key = app.key,
                            iconPackPackage = settings.selectedIconPackPackage,
                        )
                        val fallbackInitial = remember(displayLabel) {
                            displayLabel.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
                        }
                        val cardShape = RoundedCornerShape(AuroraRadii.card)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(palette.surface)
                                .border(1.dp, palette.outline.copy(alpha = 0.25f), cardShape)
                                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(iconShape)
                                    .background(palette.surfaceVariant),
                            ) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = fallbackInitial,
                                        style = AuroraTypography.titleMedium,
                                        color = palette.accent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = displayLabel,
                                style = AuroraTypography.bodyLarge,
                                color = palette.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onUnhide(app.key) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_unhide_action),
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockedAppsSubScreen(
    lockedApps: List<AppEntry>,
    settings: LauncherSettings,
    iconLoader: IconCacheAndLoader,
    onUnlock: (ComponentKey) -> Unit,
    onBack: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val iconShape = remember(settings.iconShape) { resolveIconShape(settings.iconShape) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler(onBack = onBack)
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(safeInsets)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyDown) onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(AuroraSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = AuroraSpacing.minTouchTarget,
                            minHeight = AuroraSpacing.minTouchTarget,
                        )
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_locked_apps_title),
                    style = AuroraTypography.headlineMedium,
                    color = palette.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (lockedApps.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_locked_apps_empty),
                    style = AuroraTypography.bodyLarge,
                    color = palette.onSurfaceSecondary,
                    modifier = Modifier.padding(AuroraSpacing.md),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    items(lockedApps, key = { it.key.asCompactKey() }) { app ->
                        val displayLabel = settings.effectiveAppLabel(app)
                        val iconBitmap = rememberAppIcon(
                            iconLoader = iconLoader,
                            key = app.key,
                            iconPackPackage = settings.selectedIconPackPackage,
                        )
                        val fallbackInitial = remember(displayLabel) {
                            displayLabel.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
                        }
                        val cardShape = RoundedCornerShape(AuroraRadii.card)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(palette.surface)
                                .border(1.dp, palette.outline.copy(alpha = 0.25f), cardShape)
                                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(iconShape)
                                    .background(palette.surfaceVariant),
                            ) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = fallbackInitial,
                                        style = AuroraTypography.titleMedium,
                                        color = palette.accent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = displayLabel,
                                style = AuroraTypography.bodyLarge,
                                color = palette.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onUnlock(app.key) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_unlock_action),
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaticInfoSubScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler(onBack = onBack)
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(safeInsets)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyDown) onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(AuroraSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = AuroraSpacing.minTouchTarget,
                            minHeight = AuroraSpacing.minTouchTarget,
                        )
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.onBackground,
                    )
                }
                Text(
                    text = title,
                    style = AuroraTypography.titleLarge,
                    color = palette.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(AuroraRadii.card))
                    .background(palette.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(AuroraSpacing.lg),
            ) {
                Text(
                    text = body,
                    style = AuroraTypography.bodyLarge,
                    color = palette.onSurface,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val palette = AuroraTheme.palette
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    Column(
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.outline.copy(alpha = 0.25f), cardShape)
            .padding(AuroraSpacing.md),
    ) {
        Text(
            text = title,
            style = AuroraTypography.titleMedium,
            color = palette.accent,
            fontWeight = FontWeight.SemiBold,
        )
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val palette = AuroraTheme.palette
    val rowShape = RoundedCornerShape(AuroraRadii.input)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(rowShape)
            .auroraFocusRing(rowShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = AuroraSpacing.xs),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = AuroraSpacing.sm),
        ) {
            Text(
                text = label,
                style = AuroraTypography.bodyLarge,
                color = if (enabled) palette.onSurface else palette.onSurface.copy(alpha = 0.5f),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AuroraTypography.bodyMedium,
                    color = if (enabled) palette.onSurfaceSecondary else palette.onSurfaceSecondary.copy(alpha = 0.5f),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val shape = RoundedCornerShape(AuroraRadii.input)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(shape)
            .background(if (selected) palette.accent else palette.surfaceVariant)
            .auroraFocusRing(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs),
    ) {
        Text(
            text = label,
            style = AuroraTypography.bodyMedium,
            color = if (selected) palette.onAccent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
