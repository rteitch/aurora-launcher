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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSearchPill
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.LiveHomePreviewCard
import app.aurora.launcher.core.designsystem.ProceduralWallpaperCanvas
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.auroraSliderColors
import app.aurora.launcher.core.designsystem.evictWallpaperBitmapCache
import app.aurora.launcher.core.designsystem.resolveIconShape
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.BackupErrorCode
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.classifyBackupError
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
import app.aurora.launcher.core.model.LauncherStylePreset
import app.aurora.launcher.core.model.SwipeDownAction
import app.aurora.launcher.core.model.SwipeUpAction
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.BadgeServiceCapability
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ContactsAndSettingsSearchGateway
import app.aurora.launcher.core.platform.HardwareEnvironmentSignals
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackCandidate
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.NotificationBadgeGateway
import app.aurora.launcher.core.platform.RoleGateway
import app.aurora.launcher.core.platform.SystemWallpaperPreviewInfo
import app.aurora.launcher.core.platform.WallpaperGateway
import app.aurora.launcher.core.platform.rememberAppIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.math.abs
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

enum class SettingsSection(
    val itemKey: String,
    val jumpLabelRes: Int,
    val searchKeywords: List<String>,
) {
    APPEARANCE(
        itemKey = "grp_appearance",
        jumpLabelRes = R.string.settings_jump_appearance,
        searchKeywords = listOf(
            "appearance", "wallpaper", "theme", "preset", "presets", "style", "quick style",
            "flagship", "calm", "daylight", "obsidian", "color", "dark", "light", "system", "glass",
            "blur", "tier", "accent", "adaptive", "parallax", "depth", "tilt", "dim", "dimming",
            "photo", "custom", "status bar", "borealis", "solar", "midnight", "ivory", "pastel",
            "glacier", "dune", "pine", "ember", "slate", "preview", "live", "live wallpaper", "phone wallpaper",
            "tampilan", "tema", "gaya", "preset gaya", "warna", "gelap", "terang", "sistem", "kaca", "aksen", "adaptif",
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
            "double tap", "pinch", "edit pages", "lock screen", "notification", "control panel", "quick controls",
            "app library", "recommended", "recommendations", "contextual", "history",
            "contacts", "system settings", "guide", "reference", "cheat sheet",
            "gestur", "pencarian", "geser", "geser turun", "geser atas", "ketuk dua kali", "cubit", "halaman",
            "kunci layar", "notifikasi", "kontrol cepat", "rekomendasi", "kontekstual",
            "riwayat", "kontak", "pengaturan sistem", "panduan",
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
    val isDefaultHome: Boolean = false,
    val systemWallpaperPreview: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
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
        val iconPacks: List<IconPackCandidate> = emptyList(),
        val badgeCapability: BadgeServiceCapability = BadgeServiceCapability.UNSUPPORTED_IN_BUILD,
        val isContactsSupported: Boolean = false,
        val isBiometricAvailable: Boolean = false,
        val isDefaultHome: Boolean = false,
        val envSignals: HardwareEnvironmentSignals = HardwareEnvironmentSignals(
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = false,
            isPowerSaveMode = false,
            isLiveWallpaperActive = false,
            systemReduceMotionEnabled = false,
        ),
        val systemWallpaperPreview: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
    )

    private val externalCapabilitiesFlow = MutableStateFlow(ExternalPlatformCapabilities())
    private val customWallpaperAvailableFlow = MutableStateFlow(false)
    private val bannerFlow = MutableStateFlow<Pair<String?, Boolean>>(null to false)
    private val _pendingExportPassphrase = MutableStateFlow("")
    val pendingExportPassphrase: StateFlow<String> = _pendingExportPassphrase.asStateFlow()
    private var externalRefreshJob: Job? = null
    private var hasRefreshedExternalState = false
    private var lastExternalRefreshNs = 0L

    private data class CoreSettingsInputs(
        val settings: LauncherSettings,
        val apps: List<AppEntry>,
        val snapshots: List<SnapshotSummary>,
    )

    private val coreInputsFlow = combine(
        settingsRepository.settings,
        appCatalogRepository.allApps,
        workspaceRepository.snapshots,
    ) { settings, apps, snapshots ->
        CoreSettingsInputs(settings, apps, snapshots)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        coreInputsFlow,
        externalCapabilitiesFlow,
        customWallpaperAvailableFlow,
        bannerFlow,
    ) { core, capabilities, hasCustomFile, (banner, canUndo) ->
        val settings = core.settings
        val signals = capabilities.envSignals
        val resolvedTier = settings.resolveGlassTier(
            sdkInt = signals.sdkInt,
            isLowRamDevice = signals.isLowRamDevice,
            isPowerSaveMode = signals.isPowerSaveMode,
            isLiveWallpaperActive = signals.isLiveWallpaperActive,
        )
        val customMissing = settings.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !hasCustomFile
        SettingsUiState(
            settings = settings,
            hiddenApps = core.apps.filter { it.isHidden }.sortedBy { settings.effectiveAppLabel(it).lowercase() },
            lockedApps = core.apps.filter { it.isLocked }.sortedBy { settings.effectiveAppLabel(it).lowercase() },
            snapshots = core.snapshots,
            iconPacks = capabilities.iconPacks,
            activeGlassTier = resolvedTier,
            badgeCapability = capabilities.badgeCapability,
            isContactsSearchSupported = capabilities.isContactsSupported,
            isBiometricAvailable = capabilities.isBiometricAvailable,
            hasValidCustomWallpaper = hasCustomFile,
            isCustomWallpaperMissing = customMissing,
            isDefaultHome = capabilities.isDefaultHome,
            systemWallpaperPreview = capabilities.systemWallpaperPreview,
            statusBanner = banner,
            canUndoLastGridChange = canUndo,
        )
    }.flowOn(dispatchers.default)
     .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = SettingsUiState(),
    )

    init {
        refreshExternalState()
        viewModelScope.launch {
            settingsRepository.settings
                .map { it.customWallpaperPath }
                .distinctUntilChanged()
                .collect { path ->
                    customWallpaperAvailableFlow.value = withContext(dispatchers.io) {
                        wallpaperGateway.isCustomWallpaperPresent(path)
                    }
                }
        }
    }

    fun refreshExternalState(force: Boolean = false) {
        val nowNs = System.nanoTime()
        if (!force && hasRefreshedExternalState && (nowNs - lastExternalRefreshNs) < EXTERNAL_REFRESH_DEDUP_NS) {
            return
        }
        hasRefreshedExternalState = true
        lastExternalRefreshNs = nowNs
        externalRefreshJob?.cancel()
        externalRefreshJob = viewModelScope.launch {
            val currentPath = (
                settingsRepository.currentSettingsOrNull() ?: settingsRepository.settings.first()
                ).customWallpaperPath
            val (capabilities, hasCustomFile) = withContext(dispatchers.io) {
                val packs = iconPackGateway.discoverIconPacks()
                val badge = badgeGateway.readCapability()
                val contacts = contactsAndSettingsGateway.isContactsPermissionDeclaredInPackage()
                val biometric = biometricGateway.isAuthenticationAvailable()
                val isDefaultHome = roleGateway.isDefaultHomeLauncher()
                val signals = wallpaperGateway.readEnvironmentSignals()
                val sysWallpaperPreview = wallpaperGateway.readSystemWallpaperPreviewInfo()
                val customPresent = wallpaperGateway.isCustomWallpaperPresent(currentPath)
                ExternalPlatformCapabilities(
                    iconPacks = packs,
                    badgeCapability = badge,
                    isContactsSupported = contacts,
                    isBiometricAvailable = biometric,
                    isDefaultHome = isDefaultHome,
                    envSignals = signals,
                    systemWallpaperPreview = sysWallpaperPreview,
                ) to customPresent
            }
            externalCapabilitiesFlow.value = capabilities
            customWallpaperAvailableFlow.value = hasCustomFile
        }
    }

    fun observeSystemWallpaperColors(): AutoCloseable {
        return wallpaperGateway.observeSystemWallpaperColors { preview, isLight ->
            val resolvedPreview = if (preview.isLight == null && isLight != null) {
                preview.copy(isLight = isLight)
            } else {
                preview
            }
            externalCapabilitiesFlow.update { current ->
                current.copy(
                    systemWallpaperPreview = resolvedPreview,
                    envSignals = current.envSignals.copy(
                        isLiveWallpaperActive = resolvedPreview.isLiveWallpaper,
                    ),
                )
            }
        }
    }

    fun setPendingExportPassphrase(passphrase: String) {
        _pendingExportPassphrase.value = passphrase
    }

    fun clearPendingExportPassphrase() {
        _pendingExportPassphrase.value = ""
    }

    fun showBanner(message: String) {
        bannerFlow.value = message to false
    }

    fun dismissBanner() {
        bannerFlow.value = null to false
    }

    private fun resolveLockedNotice(lockedNotice: String?): String =
        lockedNotice
            ?: context?.getString(R.string.home_grid_locked_notice)
            ?: context?.getString(R.string.settings_default_home_locked_notice).orEmpty()

    private suspend fun readCurrentSettings(): LauncherSettings =
        settingsRepository.currentSettingsOrNull() ?: settingsRepository.settings.first()

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun setShowSmartHeaderOnPage1(enabled: Boolean, isTablet: Boolean = false) {
        viewModelScope.launch {
            val current = readCurrentSettings()
            if (current.desktopLocked) {
                bannerFlow.value = resolveLockedNotice(null) to false
                return@launch
            }
            if (enabled) {
                val spec = current.effectiveGridSpec(isTablet)
                val snap = workspaceRepository.cachedSnapshotOrNull(spec)
                    ?: workspaceRepository.observeWorkspace(flowOf(spec)).first()
                val firstVisiblePageId = snap.pages
                    .sortedBy { it.position }
                    .firstOrNull { it.id.value !in current.hiddenPageIds }
                    ?.id
                    ?: snap.pages.minByOrNull { it.position }?.id
                workspaceRepository.clearPage0TopRowForSmartHeader(
                    gridSpec = spec,
                    smartHeaderPageId = firstVisiblePageId,
                )
            }
            settingsRepository.updateSettings { it.copy(showSmartHeaderOnPage1 = enabled) }
        }
    }

    fun applyStylePreset(preset: LauncherStylePreset) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.applyStylePreset(preset) }
        }
    }

    fun selectIconPack(packPackage: String?) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(selectedIconPackPackage = packPackage) }
            iconLoader.invalidateAll()
        }
    }

    fun changeGridPreset(
        newPreset: GridPreset,
        isTablet: Boolean,
        noticeMessage: String,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            val current = readCurrentSettings()
            if (current.desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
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

    fun changeDockSlots(
        newSlots: Int,
        isTablet: Boolean,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            val current = readCurrentSettings()
            if (current.desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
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

    fun changeAdaptiveTabletGrid(
        enabled: Boolean,
        isTablet: Boolean,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            val current = readCurrentSettings()
            if (current.desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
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

    fun undoLatestSnapshot(
        restoredNotice: String? = null,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            if (readCurrentSettings().desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
            val restoredSpec = workspaceRepository.restoreLatestSnapshotWithSpec()
            syncSettingsWithRestoredSpec(restoredSpec)
            bannerFlow.value = restoredNotice to false
        }
    }

    fun restoreSnapshot(
        snapshotId: Long,
        restoredNotice: String? = null,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            if (readCurrentSettings().desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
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
                    customWallpaperAvailableFlow.value = true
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
            withContext(dispatchers.io) {
                wallpaperGateway.deleteCustomWallpapers()
            }
            evictWallpaperBitmapCache()
            customWallpaperAvailableFlow.value = false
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
            val isMissing = current.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE &&
                withContext(dispatchers.io) {
                    !wallpaperGateway.isCustomWallpaperPresent(current.customWallpaperPath)
                }
            if (isMissing) {
                evictWallpaperBitmapCache()
                customWallpaperAvailableFlow.value = false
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

    fun createSystemWallpaperChooserIntent(chooserTitle: String): Intent =
        wallpaperGateway.createSystemWallpaperChooserIntent(chooserTitle)

    fun createLiveWallpaperChooserIntent(): Intent =
        wallpaperGateway.createLiveWallpaperChooserIntent()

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

    fun buildRequestDefaultHomeIntent(): Intent? = roleGateway.createRequestDefaultHomeIntent()

    fun openDefaultLauncherSettings() {
        roleGateway.openHomeLauncherChooser()
    }

    internal fun consumePendingExportPassphrase(explicitPassphrase: String? = null): String? {
        val effective = (explicitPassphrase ?: _pendingExportPassphrase.value).takeIf { it.isNotBlank() }
        _pendingExportPassphrase.value = ""
        return effective
    }

    fun exportBackupToUri(
        uri: Uri,
        successMsg: String,
        passphrase: String? = null,
        isTabletViewport: Boolean = false,
        onErrorFormat: (String) -> String = { it },
    ) {
        val effectivePassphrase = consumePendingExportPassphrase(passphrase)
        viewModelScope.launch {
            val currentSettings = readCurrentSettings()
            val json = runCatching {
                backupRepository.exportBackupJson(
                    currentSettings = currentSettings,
                    passphrase = effectivePassphrase,
                    isTabletViewport = isTabletViewport,
                )
            }.getOrElse { err ->
                bannerFlow.value = onErrorFormat(err.message.orEmpty()) to false
                return@launch
            }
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
                is SystemResult.Failure -> onErrorFormat(writeRes.reason) to false
            }
        }
    }

    fun importBackupFromUri(
        uri: Uri,
        passphrase: String? = null,
        onSuccessFormat: (Int) -> String,
        onErrorFormat: (String) -> String,
        onNeedsPassphrase: ((String) -> Unit)? = null,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            if (readCurrentSettings().desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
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
                    importBackupRawJson(
                        rawJson = rawJson,
                        passphrase = passphrase,
                        onSuccessFormat = onSuccessFormat,
                        onErrorFormat = onErrorFormat,
                        lockedNotice = lockedNotice,
                    )
                }
            }
        }
    }

    fun importBackupRawJson(
        rawJson: String,
        passphrase: String?,
        onSuccessFormat: (Int) -> String,
        onErrorFormat: (String) -> String,
        lockedNotice: String? = null,
    ) {
        viewModelScope.launch {
            if (readCurrentSettings().desktopLocked) {
                bannerFlow.value = resolveLockedNotice(lockedNotice) to false
                return@launch
            }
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
    initialSection: SettingsSection? = null,
    onInitialSectionConsumed: () -> Unit = {},
    viewModel: SettingsViewModel? = null,
) {
    val reduceMotion = AuroraTheme.reduceMotion
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { it }
        },
        exit = if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutVertically(animationSpec = AuroraMotion.exitTween(150)) { it }
        },
    ) {
        val resolvedViewModel = viewModel ?: hiltViewModel()
        val navController = rememberNavController()
        val state by resolvedViewModel.uiState.collectAsStateWithLifecycle()
        val lifecycleOwner = LocalLifecycleOwner.current

        DisposableEffect(resolvedViewModel) {
            val wallpaperSubscription = resolvedViewModel.observeSystemWallpaperColors()
            onDispose {
                wallpaperSubscription.close()
                resolvedViewModel.dismissBanner()
            }
        }

        DisposableEffect(lifecycleOwner) {
            var isFirstResume = true
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    resolvedViewModel.refreshExternalState(force = !isFirstResume)
                    isFirstResume = false
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        NavHost(
            navController = navController,
            startDestination = SettingsHomeRoute,
            enterTransition = {
                if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(animationSpec = AuroraMotion.sheetSpring()) { it }
                }
            },
            exitTransition = {
                if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(animationSpec = AuroraMotion.sheetSpring()) { -it / 4 }
                }
            },
            popEnterTransition = {
                if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(animationSpec = AuroraMotion.sheetSpring()) { -it / 4 }
                }
            },
            popExitTransition = {
                if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(animationSpec = AuroraMotion.sheetSpring()) { it }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable<SettingsHomeRoute> {
                BackHandler(enabled = visible, onBack = onClose)
                SettingsMainContent(
                    state = state,
                    isTabletViewport = isTabletViewport,
                    versionName = versionName,
                    viewModel = resolvedViewModel,
                    initialSection = initialSection,
                    onInitialSectionConsumed = onInitialSectionConsumed,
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
                    iconLoader = resolvedViewModel.iconLoader,
                    onUnhide = resolvedViewModel::unhideApp,
                    onBack = { navController.popBackStack() },
                )
            }
            composable<LockedAppsRoute> {
                LockedAppsSubScreen(
                    lockedApps = state.lockedApps,
                    settings = state.settings,
                    iconLoader = resolvedViewModel.iconLoader,
                    onUnlock = resolvedViewModel::unlockApp,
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
}

@Stable
private class SettingsSliderPreviewState {
    var dragWallpaperDimAlpha by mutableStateOf<Float?>(null)
    var isDraggingWallpaperDim by mutableStateOf(false)
    var dimCommitSeq by mutableIntStateOf(0)

    var dragIconSizeDp by mutableStateOf<Float?>(null)
    var isDraggingIconSize by mutableStateOf(false)
    var iconSizeCommitSeq by mutableIntStateOf(0)
}

@Composable
private fun SettingsLivePreviewSlot(
    settings: LauncherSettings,
    sliderPreview: SettingsSliderPreviewState,
    hasValidCustomWallpaper: Boolean,
    systemWallpaperColors: List<Int>,
    systemWallpaperIsLight: Boolean?,
) {
    val effectiveDim = (sliderPreview.dragWallpaperDimAlpha ?: settings.wallpaperDimAlpha).coerceIn(0f, 0.55f)
    val effectiveIconSize = (sliderPreview.dragIconSizeDp?.roundToInt() ?: settings.iconSizeDp).coerceIn(52, 68)
    val previewSettings = remember(settings, effectiveDim, effectiveIconSize) {
        if (effectiveDim == settings.wallpaperDimAlpha && effectiveIconSize == settings.iconSizeDp) {
            settings
        } else {
            settings.copy(
                wallpaperDimAlpha = effectiveDim,
                iconSizeDp = effectiveIconSize,
            )
        }
    }
    LiveHomePreviewCard(
        settings = previewSettings,
        hasValidCustomWallpaper = hasValidCustomWallpaper,
        systemWallpaperColors = systemWallpaperColors,
        systemWallpaperIsLight = systemWallpaperIsLight,
    )
}

@Composable
private fun SettingsSliderCommitSync(
    wallpaperDimAlpha: Float,
    iconSizeDp: Int,
    sliderPreview: SettingsSliderPreviewState,
) {
    LaunchedEffect(
        wallpaperDimAlpha,
        sliderPreview.isDraggingWallpaperDim,
        sliderPreview.dimCommitSeq,
    ) {
        val pending = sliderPreview.dragWallpaperDimAlpha ?: return@LaunchedEffect
        if (sliderPreview.isDraggingWallpaperDim) return@LaunchedEffect
        if (abs(wallpaperDimAlpha - pending) < 0.005f) {
            sliderPreview.dragWallpaperDimAlpha = null
        } else {
            delay(280L)
            if (!sliderPreview.isDraggingWallpaperDim) {
                sliderPreview.dragWallpaperDimAlpha = null
            }
        }
    }

    LaunchedEffect(
        iconSizeDp,
        sliderPreview.isDraggingIconSize,
        sliderPreview.iconSizeCommitSeq,
    ) {
        val pending = sliderPreview.dragIconSizeDp ?: return@LaunchedEffect
        if (sliderPreview.isDraggingIconSize) return@LaunchedEffect
        if (iconSizeDp == pending.roundToInt()) {
            sliderPreview.dragIconSizeDp = null
        } else {
            delay(280L)
            if (!sliderPreview.isDraggingIconSize) {
                sliderPreview.dragIconSizeDp = null
            }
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
    initialSection: SettingsSection? = null,
    onInitialSectionConsumed: () -> Unit = {},
    onClose: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenLockedApps: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findFragmentActivity() }
    val resources = LocalResources.current
    val hostView = LocalView.current
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val pillRowState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val isSearching = searchQuery.text.isNotBlank()
    val visibleSections = remember(searchQuery.text) {
        filterSettingsSections(searchQuery.text)
    }
    val (itemIndexToSection, sectionFirstItemIndex) = remember(visibleSections) {
        buildSettingsSectionIndexMapping(visibleSections)
    }
    val inputShape = remember { RoundedCornerShape(AuroraRadii.input) }

    LaunchedEffect(initialSection) {
        if (initialSection != null) {
            if (searchQuery.text.isNotEmpty()) {
                searchQuery = TextFieldValue("")
            }
            listState.scrollToItem(fullSettingsSectionFirstItemIndex(initialSection))
            if (reduceMotion) {
                pillRowState.scrollToItem(initialSection.ordinal)
            } else {
                pillRowState.animateScrollToItem(initialSection.ordinal)
            }
            onInitialSectionConsumed()
        }
    }

    LaunchedEffect(searchQuery.text) {
        if (searchQuery.text.isNotEmpty() && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.scrollToItem(0)
        }
    }

    var showWipeConfirm by remember { mutableStateOf(false) }
    var pendingRestoreSnapshot by remember { mutableStateOf<SnapshotSummary?>(null) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    val exportPassphrase by viewModel.pendingExportPassphrase.collectAsStateWithLifecycle()
    var exportConfirmPassphrase by remember { mutableStateOf("") }
    var showExportPassphrase by remember { mutableStateOf(false) }
    var showDecryptDialog by remember { mutableStateOf(false) }
    var decryptPassphrase by remember { mutableStateOf("") }
    var showDecryptPassphrase by remember { mutableStateOf(false) }
    var pendingImportRawJson by remember { mutableStateOf<String?>(null) }

    // Transient drag states avoid recomposing unrelated cards and prevent thumb snap-back before DataStore emits.
    val sliderPreview = remember { SettingsSliderPreviewState() }
    SettingsSliderCommitSync(
        wallpaperDimAlpha = state.settings.wallpaperDimAlpha,
        iconSizeDp = state.settings.iconSizeDp,
        sliderPreview = sliderPreview,
    )

    val systemWallpaperColors = remember(state.systemWallpaperPreview) {
        listOfNotNull(
            state.systemWallpaperPreview.primaryColorArgb,
            state.systemWallpaperPreview.secondaryColorArgb,
            state.systemWallpaperPreview.tertiaryColorArgb,
        )
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    // Filter obscured touches on destructive confirmation.
    DisposableEffect(showWipeConfirm) {
        val previous = hostView.filterTouchesWhenObscured
        if (showWipeConfirm) hostView.filterTouchesWhenObscured = true
        onDispose { hostView.filterTouchesWhenObscured = previous }
    }

    val exportedLabel = stringResource(R.string.settings_backup_exported)
    val diagCopiedLabel = stringResource(R.string.settings_diagnostics_copied)
    val diagnosticsClipLabel = stringResource(R.string.settings_clipboard_diagnostics_label)
    val biometricUnavailableMsg = stringResource(R.string.biometric_unavailable_notice)
    val biometricSettingsTitle = stringResource(R.string.biometric_unlock_settings_title)
    val biometricSettingsSubtitle = stringResource(R.string.biometric_unlock_settings_subtitle)
    val wallpaperImportErrorMsg = stringResource(R.string.settings_wallpaper_import_error)
    val wallpaperMissingMsg = stringResource(R.string.settings_wallpaper_missing_fallback)
    val snapshotRestoredMsg = stringResource(R.string.settings_snapshot_restored_notice)
    val homeGridLockedMsg = stringResource(R.string.home_grid_locked_notice)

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
            viewModel.exportBackupToUri(
                uri = uri,
                successMsg = exportedLabel,
                isTabletViewport = isTabletViewport,
                onErrorFormat = { err ->
                    resources.getString(
                        R.string.settings_backup_failed,
                        localizedBackupErrorMessage(err, resources),
                    )
                },
            )
        } else {
            viewModel.clearPendingExportPassphrase()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(
                uri = uri,
                passphrase = null,
                onSuccessFormat = { count -> resources.getString(R.string.settings_backup_imported, count) },
                onErrorFormat = { err ->
                    resources.getString(
                        R.string.settings_backup_failed,
                        localizedBackupErrorMessage(err, resources),
                    )
                },
                onNeedsPassphrase = { rawJson ->
                    pendingImportRawJson = rawJson
                    decryptPassphrase = ""
                    showDecryptPassphrase = false
                    showDecryptDialog = true
                },
                lockedNotice = homeGridLockedMsg,
            )
        }
    }

    val systemWallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshExternalState(force = true)
    }

    val defaultHomeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshExternalState(force = true)
    }

    val wallpaperChooserTitle = stringResource(R.string.wallpaper_chooser_title)

    val activeTierDisplayName = when (state.activeGlassTier) {
        GlassTier.TIER_A_AGSL -> stringResource(R.string.settings_render_tier_blur)
        GlassTier.TIER_B_BLUR -> stringResource(R.string.settings_render_tier_frosted)
        GlassTier.TIER_C_SOLID -> stringResource(R.string.settings_render_tier_solid)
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
                    if (ev.type == KeyEventType.KeyUp) {
                        when {
                            showExportPasswordDialog -> {
                                showExportPasswordDialog = false
                                exportConfirmPassphrase = ""
                                showExportPassphrase = false
                                viewModel.clearPendingExportPassphrase()
                            }
                            showDecryptDialog -> {
                                showDecryptDialog = false
                                pendingImportRawJson = null
                                decryptPassphrase = ""
                                showDecryptPassphrase = false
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
                .align(Alignment.TopCenter)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    viewModel.undoLatestSnapshot(
                                        restoredNotice = snapshotRestoredMsg,
                                        lockedNotice = homeGridLockedMsg,
                                    )
                                },
                                modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(stringResource(R.string.action_undo), color = palette.accent)
                            }
                            IconButton(
                                onClick = viewModel::dismissBanner,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.settings_grid_undo_dismiss_cd),
                                    tint = palette.onSurfaceSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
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

            AuroraSearchPill(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = stringResource(R.string.settings_search_placeholder),
                onSearch = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                },
                onClear = { searchQuery = TextFieldValue("") },
                clearContentDescription = stringResource(R.string.action_clear),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AuroraSpacing.md)
                    .padding(bottom = AuroraSpacing.sm),
            )

            if (!isSearching) {
                SettingsJumpPillBar(
                    listState = listState,
                    pillRowState = pillRowState,
                    itemIndexToSection = itemIndexToSection,
                    onJumpToSection = { section ->
                        scope.launch {
                            val targetIdx = sectionFirstItemIndex[section] ?: 0
                            if (reduceMotion) {
                                listState.scrollToItem(targetIdx)
                            } else {
                                listState.animateScrollToItem(targetIdx)
                            }
                        }
                    },
                )
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = AuroraSpacing.md,
                    end = AuroraSpacing.md,
                    bottom = AuroraSpacing.xl,
                ),
                verticalArrangement = Arrangement.Top,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (visibleSections.isEmpty()) {
                    item(key = "settings_search_empty") {
                        val emptyCardShape = remember { RoundedCornerShape(AuroraRadii.card) }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = AuroraSpacing.md)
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
                                    .auroraFocusRing(inputShape),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_clear),
                                    color = palette.accent,
                                )
                            }
                        }
                    }
                }

                // Split into 3 chunks for incremental LazyColumn measurement.
                if (SettingsSection.APPEARANCE in visibleSections) {
                item(key = "grp_appearance") {
                    SettingsGroupCardChunk(
                        chunk = SettingsCardChunk.TOP,
                        title = stringResource(R.string.settings_group_appearance),
                    ) {
                        if (!isSearching) {
                            SettingsLivePreviewSlot(
                                settings = state.settings,
                                sliderPreview = sliderPreview,
                                hasValidCustomWallpaper = state.hasValidCustomWallpaper,
                                systemWallpaperColors = systemWallpaperColors,
                                systemWallpaperIsLight = state.systemWallpaperPreview.isLight,
                            )
                        }
                        val activeStylePreset = state.settings.matchingStylePreset()
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.style_presets_title),
                                style = AuroraTypography.titleSmall,
                                color = palette.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.style_presets_subtitle),
                                style = AuroraTypography.bodySmall,
                                color = palette.onSurfaceSecondary,
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
                        ) {
                            items(
                                items = LauncherStylePreset.entries,
                                key = { it.name },
                            ) { preset ->
                                SettingsStylePresetChip(
                                    preset = preset,
                                    selected = activeStylePreset == preset,
                                    onClick = { viewModel.applyStylePreset(preset) },
                                )
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Text(
                            text = stringResource(R.string.settings_theme_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to R.string.settings_theme_system,
                                ThemeMode.LIGHT to R.string.settings_theme_light,
                                ThemeMode.DARK to R.string.settings_theme_dark,
                            ).forEach { (mode, resId) ->
                                SettingsPill(
                                    label = stringResource(resId),
                                    selected = state.settings.themeMode == mode,
                                    onClick = {
                                        viewModel.updateSettings { cur ->
                                            val canAutoPair = cur.customWallpaperPath == null && (
                                                (mode == ThemeMode.LIGHT && cur.wallpaperStyle == WallpaperStyle.BOREALIS_TWILIGHT) ||
                                                    (mode != ThemeMode.LIGHT && cur.wallpaperStyle == WallpaperStyle.IVORY_MIST)
                                                )
                                            if (canAutoPair) {
                                                val pairedWallpaper = if (mode == ThemeMode.LIGHT) {
                                                    WallpaperStyle.IVORY_MIST
                                                } else {
                                                    WallpaperStyle.BOREALIS_TWILIGHT
                                                }
                                                cur.copy(themeMode = mode, wallpaperStyle = pairedWallpaper)
                                            } else {
                                                cur.copy(themeMode = mode)
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Text(
                            text = stringResource(R.string.settings_glass_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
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
                                    horizontalPadding = 12.dp,
                                    onClick = { viewModel.updateSettings { it.copy(glassIntensity = gi) } },
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_active_tier, activeTierDisplayName),
                            style = AuroraTypography.labelMedium,
                            color = palette.onSurfaceSecondary,
                        )
                    }
                }
                item(key = "grp_appearance_wallpaper") {
                    SettingsGroupCardChunk(chunk = SettingsCardChunk.MIDDLE) {
                        val effectiveWallpaperDimAlpha =
                            (sliderPreview.dragWallpaperDimAlpha ?: state.settings.wallpaperDimAlpha).coerceIn(0f, 0.55f)
                        Text(
                            text = stringResource(R.string.settings_wallpaper_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            contentPadding = PaddingValues(vertical = AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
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
                                        dimAlpha = effectiveWallpaperDimAlpha,
                                        maxDecodeDimension = 480,
                                        thumbnailMode = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            item(key = WallpaperStyle.SYSTEM_WALLPAPER.name) {
                                val sysPreview = state.systemWallpaperPreview
                                val hasExtractedColors = sysPreview.primaryColorArgb != null
                                val sysPreviewColors = remember(sysPreview, palette) {
                                    val primary = sysPreview.primaryColorArgb
                                    if (primary != null) {
                                        val c1 = Color(primary)
                                        val c2 = sysPreview.secondaryColorArgb?.let { Color(it) }
                                            ?: lerp(c1, palette.surface, 0.32f)
                                        val c3 = sysPreview.tertiaryColorArgb?.let { Color(it) }
                                            ?: lerp(c2, Color.Black, 0.28f)
                                        listOf(c1, c2, c3)
                                    } else {
                                        listOf(
                                            palette.surfaceVariant,
                                            palette.accent.copy(alpha = 0.28f),
                                            palette.surface,
                                        )
                                    }
                                }
                                val sysToneTag = if (sysPreview.isLiveWallpaper) {
                                    sysPreview.liveWallpaperLabel?.trim()?.takeIf { it.isNotEmpty() }
                                        ?: stringResource(R.string.wallpaper_live_badge)
                                } else {
                                    val isLight = sysPreview.isLight
                                        ?: sysPreview.primaryColorArgb?.let { Color(it).luminance() >= 0.22f }
                                        ?: !palette.isDark
                                    stringResource(
                                        if (isLight) {
                                            R.string.settings_wallpaper_light_tag
                                        } else {
                                            R.string.settings_wallpaper_dark_tag
                                        },
                                    )
                                }
                                WallpaperPreviewCard(
                                    label = stringResource(R.string.settings_wallpaper_system),
                                    toneTag = sysToneTag,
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
                                            .background(Brush.linearGradient(colors = sysPreviewColors)),
                                    ) {
                                        if (effectiveWallpaperDimAlpha > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Color.Black.copy(
                                                            alpha = effectiveWallpaperDimAlpha.coerceIn(0f, 0.55f),
                                                        ),
                                                    ),
                                            )
                                        }
                                        if (hasExtractedColors) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.iconLabelScrim.copy(alpha = 0.72f)),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Wallpaper,
                                                    contentDescription = null,
                                                    tint = palette.iconLabelText,
                                                    modifier = Modifier.size(24.dp),
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Wallpaper,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        }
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
                                            dimAlpha = effectiveWallpaperDimAlpha,
                                            maxDecodeDimension = 480,
                                            onCustomWallpaperMissing = {
                                                viewModel.handleMissingCustomWallpaper(wallpaperMissingMsg)
                                            },
                                            thumbnailMode = true,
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

                        OutlinedButton(
                            onClick = {
                                viewModel.updateSettings {
                                    it.copy(wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER)
                                }
                                val chooserIntent = viewModel.createSystemWallpaperChooserIntent(wallpaperChooserTitle)
                                val launched = runCatching {
                                    systemWallpaperPickerLauncher.launch(chooserIntent)
                                    true
                                }.getOrDefault(false)
                                if (!launched) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                                    }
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

                        OutlinedButton(
                            onClick = {
                                viewModel.updateSettings {
                                    it.copy(wallpaperStyle = WallpaperStyle.SYSTEM_WALLPAPER)
                                }
                                val liveIntent = viewModel.createLiveWallpaperChooserIntent()
                                val launchedLive = runCatching {
                                    systemWallpaperPickerLauncher.launch(liveIntent)
                                    true
                                }.getOrDefault(false)
                                if (!launchedLive) {
                                    val fallbackChooser = viewModel.createSystemWallpaperChooserIntent(wallpaperChooserTitle)
                                    val launchedFallback = runCatching {
                                        systemWallpaperPickerLauncher.launch(fallbackChooser)
                                        true
                                    }.getOrDefault(false)
                                    if (!launchedFallback) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_wallpaper_live_picker_cta),
                                color = palette.accent,
                            )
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
                                shape = inputShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                    .auroraFocusRing(inputShape),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_wallpaper_clear_custom),
                                    color = palette.error,
                                )
                            }
                        }
                    }
                }
                item(key = "grp_appearance_effects") {
                    SettingsGroupCardChunk(chunk = SettingsCardChunk.BOTTOM) {
                        val effectiveWallpaperDimAlpha =
                            (sliderPreview.dragWallpaperDimAlpha ?: state.settings.wallpaperDimAlpha).coerceIn(0f, 0.55f)
                        val dimPercent = (effectiveWallpaperDimAlpha * 100f).roundToInt()
                        Text(
                            text = stringResource(R.string.settings_wallpaper_dim_label, dimPercent),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        Slider(
                            value = effectiveWallpaperDimAlpha,
                            onValueChange = { v ->
                                sliderPreview.isDraggingWallpaperDim = true
                                sliderPreview.dragWallpaperDimAlpha = v.coerceIn(0f, 0.55f)
                            },
                            onValueChangeFinished = {
                                val finalDim =
                                    (sliderPreview.dragWallpaperDimAlpha ?: state.settings.wallpaperDimAlpha)
                                        .coerceIn(0f, 0.55f)
                                sliderPreview.isDraggingWallpaperDim = false
                                sliderPreview.dragWallpaperDimAlpha = finalDim
                                sliderPreview.dimCommitSeq++
                                viewModel.updateSettings {
                                    it.copy(wallpaperDimAlpha = finalDim)
                                }
                            },
                            valueRange = 0f..0.55f,
                            colors = auroraSliderColors(palette),
                            modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        )

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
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

                // Split into 2 chunks for incremental LazyColumn measurement.
                if (SettingsSection.GRID in visibleSections) {
                item(key = "grp_grid") {
                    SettingsGroupCardChunk(
                        chunk = SettingsCardChunk.TOP,
                        title = stringResource(R.string.settings_group_grid),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_home_layout_title),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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

                        val bottomSearchForced = state.settings.homeLayoutStyle != HomeLayoutStyle.CLASSIC_GRID
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SettingsSwitchRow(
                                label = stringResource(R.string.settings_bottom_search_pill_title),
                                subtitle = stringResource(R.string.settings_bottom_search_pill_subtitle),
                                checked = if (bottomSearchForced) true else state.settings.showBottomSearchPill,
                                enabled = !bottomSearchForced,
                                onCheckedChange = { v -> viewModel.updateSettings { it.copy(showBottomSearchPill = v) } },
                            )
                            if (bottomSearchForced) {
                                Text(
                                    text = stringResource(R.string.settings_bottom_search_forced_note),
                                    style = AuroraTypography.bodySmall,
                                    color = palette.onSurfaceSecondary,
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Text(
                            text = stringResource(R.string.settings_grid_preset_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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
                                    onClick = {
                                        viewModel.changeGridPreset(
                                            newPreset = preset,
                                            isTablet = isTabletViewport,
                                            noticeMessage = notice,
                                            lockedNotice = homeGridLockedMsg,
                                        )
                                    },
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
                            onCheckedChange = { v ->
                                viewModel.changeAdaptiveTabletGrid(
                                    enabled = v,
                                    isTablet = isTabletViewport,
                                    lockedNotice = homeGridLockedMsg,
                                )
                            },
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
                            onCheckedChange = { v -> viewModel.setShowSmartHeaderOnPage1(v, isTablet = isTabletViewport) },
                        )
                    }
                }
                item(key = "grp_grid_dock") {
                    SettingsGroupCardChunk(chunk = SettingsCardChunk.BOTTOM) {
                        val effectiveIconSizeDp =
                            (sliderPreview.dragIconSizeDp?.roundToInt() ?: state.settings.iconSizeDp).coerceIn(52, 68)
                        Text(
                            text = stringResource(R.string.settings_icon_size_label, effectiveIconSizeDp),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        Slider(
                            value = sliderPreview.dragIconSizeDp ?: state.settings.iconSizeDp.toFloat(),
                            onValueChange = { v ->
                                sliderPreview.isDraggingIconSize = true
                                sliderPreview.dragIconSizeDp = v.coerceIn(52f, 68f)
                            },
                            onValueChangeFinished = {
                                val finalSize =
                                    (sliderPreview.dragIconSizeDp ?: state.settings.iconSizeDp.toFloat())
                                        .roundToInt()
                                        .coerceIn(52, 68)
                                sliderPreview.isDraggingIconSize = false
                                sliderPreview.dragIconSizeDp = finalSize.toFloat()
                                sliderPreview.iconSizeCommitSeq++
                                viewModel.updateSettings { it.copy(iconSizeDp = finalSize) }
                            },
                            valueRange = 52f..68f,
                            colors = auroraSliderColors(palette),
                            modifier = Modifier.auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        )

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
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
                            modifier = Modifier.selectableGroup(),
                        ) {
                            listOf(4, 5).forEach { slots ->
                                SettingsPill(
                                    label = "$slots",
                                    selected = state.settings.dockSlots == slots,
                                    onClick = {
                                        viewModel.changeDockSlots(
                                            newSlots = slots,
                                            isTablet = isTabletViewport,
                                            lockedNotice = homeGridLockedMsg,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                }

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
                            modifier = Modifier.selectableGroup(),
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

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        val activeIconStyle = state.settings.effectiveIconVisualStyle()
                        Text(
                            text = stringResource(R.string.settings_icon_style_title),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Text(
                            text = stringResource(R.string.settings_folder_style_title),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Text(
                            text = stringResource(R.string.settings_icon_pack_label),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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

                // Split into 2 chunks for incremental LazyColumn measurement.
                if (SettingsSection.GESTURES in visibleSections) {
                item(key = "grp_gestures") {
                    SettingsGroupCardChunk(
                        chunk = SettingsCardChunk.TOP,
                        title = stringResource(R.string.settings_group_gestures),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_swipe_down_title),
                            style = AuroraTypography.titleSmall,
                            color = palette.onSurface,
                        )
                        val activeSwipeDown = state.settings.effectiveSwipeDownAction()
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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
                    }
                }
                item(key = "grp_gestures_more") {
                    SettingsGroupCardChunk(chunk = SettingsCardChunk.BOTTOM) {
                        Text(
                            text = stringResource(R.string.settings_swipe_up_label),
                            style = AuroraTypography.titleSmall,
                            color = palette.onSurface,
                            modifier = Modifier.padding(top = AuroraSpacing.sm),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Text(
                            text = stringResource(R.string.settings_double_tap_title),
                            style = AuroraTypography.titleSmall,
                            color = palette.onSurface,
                            modifier = Modifier.padding(top = AuroraSpacing.sm),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.selectableGroup(),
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
                        val guideShape = remember { RoundedCornerShape(AuroraRadii.input) }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AuroraSpacing.sm)
                                .clip(guideShape)
                                .background(palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.58f else 0.72f))
                                .border(1.dp, palette.outline.copy(alpha = 0.24f), guideShape)
                                .padding(AuroraSpacing.sm),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_gesture_guide_title),
                                style = AuroraTypography.labelLarge,
                                color = palette.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val guideItems = listOf(
                                Icons.Outlined.Layers to R.string.settings_gesture_guide_pinch,
                                Icons.Outlined.Wallpaper to R.string.settings_gesture_guide_long_press_space,
                                Icons.Outlined.TouchApp to R.string.settings_gesture_guide_app_swipe,
                                Icons.Outlined.SwipeVertical to R.string.settings_gesture_guide_edges,
                            )
                            guideItems.forEach { (guideIcon, textRes) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        imageVector = guideIcon,
                                        contentDescription = null,
                                        tint = palette.onSurfaceSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(textRes),
                                        style = AuroraTypography.bodySmall,
                                        color = palette.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
                }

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

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                            Text(
                                text = stringResource(R.string.settings_biometric_fail_open_note),
                                style = AuroraTypography.bodySmall,
                                color = palette.onSurfaceSecondary,
                            )
                        }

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

                if (SettingsSection.BACKUP in visibleSections) {
                item(key = "grp_backup") {
                    SettingsGroupCard(title = stringResource(R.string.settings_group_backup)) {
                        Button(
                            onClick = {
                                viewModel.clearPendingExportPassphrase()
                                exportConfirmPassphrase = ""
                                showExportPassphrase = false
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
                            onClick = {
                                if (state.settings.desktopLocked) {
                                    viewModel.showBanner(homeGridLockedMsg)
                                } else {
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            },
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

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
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
                            val snapshotFallbackLabel = stringResource(R.string.backup_snapshot_fallback_label)
                            val snapshotRowShape = remember { RoundedCornerShape(AuroraRadii.input) }
                            state.snapshots.forEach { snap ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(snapshotRowShape)
                                        .background(palette.surfaceVariant)
                                        .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs),
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(1.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = AuroraSpacing.sm),
                                    ) {
                                        Text(
                                            text = dateFmt.format(Date(snap.createdAtEpochMs)),
                                            style = AuroraTypography.bodyMedium,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = snap.reason.ifBlank { snapshotFallbackLabel },
                                            style = AuroraTypography.labelSmall,
                                            color = palette.onSurfaceSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (state.settings.desktopLocked) {
                                                viewModel.showBanner(homeGridLockedMsg)
                                            } else {
                                                pendingRestoreSnapshot = snap
                                            }
                                        },
                                        modifier = Modifier.auroraFocusRing(snapshotRowShape),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_restore_snapshot),
                                            color = palette.accent,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = palette.outline.copy(alpha = 0.25f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AuroraRadii.input))
                                .background(palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.65f else 0.78f))
                                .border(
                                    width = 0.75.dp,
                                    color = if (state.isDefaultHome) {
                                        palette.accent.copy(alpha = 0.45f)
                                    } else {
                                        palette.outline.copy(alpha = 0.28f)
                                    },
                                    shape = RoundedCornerShape(AuroraRadii.input),
                                )
                                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
                        ) {
                            if (state.isDefaultHome) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = stringResource(
                                    if (state.isDefaultHome) {
                                        R.string.settings_default_home_active
                                    } else {
                                        R.string.settings_default_home_inactive
                                    },
                                ),
                                style = AuroraTypography.bodyMedium,
                                color = if (state.isDefaultHome) palette.accent else palette.onSurface,
                                fontWeight = if (state.isDefaultHome) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (!state.isDefaultHome) {
                                    val roleIntent = viewModel.buildRequestDefaultHomeIntent()
                                    val launched = roleIntent != null && runCatching {
                                        defaultHomeLauncher.launch(roleIntent)
                                        true
                                    }.getOrDefault(false)
                                    if (!launched) {
                                        viewModel.openDefaultLauncherSettings()
                                    }
                                } else {
                                    viewModel.openDefaultLauncherSettings()
                                }
                            },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.isDefaultHome) {
                                        R.string.settings_switch_launcher
                                    } else {
                                        R.string.settings_set_default_home_cta
                                    },
                                ),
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
                            subtitle = stringResource(R.string.settings_force_light_mode_subtitle),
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
                                cm?.setPrimaryClip(ClipData.newPlainText(diagnosticsClipLabel, report))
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
                            lockedNotice = homeGridLockedMsg,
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
            title = {
                val dialogView = LocalView.current
                DisposableEffect(dialogView) {
                    val prev = dialogView.filterTouchesWhenObscured
                    dialogView.filterTouchesWhenObscured = true
                    onDispose { dialogView.filterTouchesWhenObscured = prev }
                }
                Text(stringResource(R.string.settings_wipe_confirm_title))
            },
            text = { Text(stringResource(R.string.settings_wipe_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeConfirm = false
                        viewModel.wipeAllLocalData(onDone = onClose)
                    },
                ) {
                    Text(stringResource(R.string.action_delete_all), color = palette.error)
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
        val exportMismatch = exportPassphrase.isNotEmpty() && exportConfirmPassphrase != exportPassphrase
        val launchExport = {
            if (!exportMismatch) {
                showExportPasswordDialog = false
                exportConfirmPassphrase = ""
                showExportPassphrase = false
                exportLauncher.launch("aurora-launcher-backup.json")
            }
        }
        AlertDialog(
            onDismissRequest = {
                showExportPasswordDialog = false
                exportConfirmPassphrase = ""
                showExportPassphrase = false
                viewModel.clearPendingExportPassphrase()
            },
            title = { Text(stringResource(R.string.settings_backup_passphrase_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                ) {
                    Text(
                        stringResource(R.string.settings_backup_passphrase_hint),
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurfaceSecondary,
                    )
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = viewModel::setPendingExportPassphrase,
                        singleLine = true,
                        label = { Text(stringResource(R.string.settings_backup_passphrase_label)) },
                        shape = RoundedCornerShape(AuroraRadii.input),
                        visualTransformation = if (showExportPassphrase) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showExportPassphrase = !showExportPassphrase },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = if (showExportPassphrase) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = stringResource(
                                        if (showExportPassphrase) {
                                            R.string.settings_hide_passphrase_cd
                                        } else {
                                            R.string.settings_show_passphrase_cd
                                        },
                                    ),
                                    tint = palette.onSurfaceSecondary,
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (exportPassphrase.isNotEmpty()) ImeAction.Next else ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { launchExport() },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    )
                    if (exportPassphrase.isNotEmpty()) {
                        OutlinedTextField(
                            value = exportConfirmPassphrase,
                            onValueChange = { exportConfirmPassphrase = it },
                            singleLine = true,
                            isError = exportMismatch,
                            label = { Text(stringResource(R.string.settings_backup_passphrase_confirm_label)) },
                            shape = RoundedCornerShape(AuroraRadii.input),
                            visualTransformation = if (showExportPassphrase) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { launchExport() },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !exportMismatch,
                    onClick = launchExport,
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
                        exportConfirmPassphrase = ""
                        showExportPassphrase = false
                        viewModel.clearPendingExportPassphrase()
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.accent)
                }
            },
        )
    }

    if (showDecryptDialog) {
        val submitDecrypt = {
            val raw = pendingImportRawJson
            val pass = decryptPassphrase
            showDecryptDialog = false
            pendingImportRawJson = null
            decryptPassphrase = ""
            showDecryptPassphrase = false
            if (raw != null) {
                viewModel.importBackupRawJson(
                    rawJson = raw,
                    passphrase = pass,
                    onSuccessFormat = { count -> resources.getString(R.string.settings_backup_imported, count) },
                    onErrorFormat = { err ->
                        resources.getString(
                            R.string.settings_backup_failed,
                            localizedBackupErrorMessage(err, resources),
                        )
                    },
                    lockedNotice = homeGridLockedMsg,
                )
            }
        }
        AlertDialog(
            onDismissRequest = {
                showDecryptDialog = false
                pendingImportRawJson = null
                decryptPassphrase = ""
                showDecryptPassphrase = false
            },
            title = { Text(stringResource(R.string.settings_backup_decrypt_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                ) {
                    Text(
                        stringResource(R.string.settings_backup_decrypt_prompt),
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurfaceSecondary,
                    )
                    OutlinedTextField(
                        value = decryptPassphrase,
                        onValueChange = { decryptPassphrase = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.settings_backup_passphrase_label)) },
                        shape = RoundedCornerShape(AuroraRadii.input),
                        visualTransformation = if (showDecryptPassphrase) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showDecryptPassphrase = !showDecryptPassphrase },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = if (showDecryptPassphrase) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = stringResource(
                                        if (showDecryptPassphrase) {
                                            R.string.settings_hide_passphrase_cd
                                        } else {
                                            R.string.settings_show_passphrase_cd
                                        },
                                    ),
                                    tint = palette.onSurfaceSecondary,
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitDecrypt() },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = submitDecrypt,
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
                        showDecryptPassphrase = false
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.accent)
                }
            },
        )
    }
}

private fun localizedBackupErrorMessage(
    rawReason: String,
    resources: android.content.res.Resources,
): String {
    val resId = when (classifyBackupError(rawReason)) {
        BackupErrorCode.INVALID_FORMAT -> R.string.backup_error_invalid_format
        BackupErrorCode.TOO_LARGE -> R.string.backup_error_too_large
        BackupErrorCode.LIMIT_EXCEEDED -> R.string.settings_backup_error_limit
        BackupErrorCode.WRONG_PASSWORD -> R.string.backup_error_wrong_password
        BackupErrorCode.GENERIC -> R.string.backup_error_generic
    }
    return resources.getString(resId)
}

internal fun shouldShowPreviewDock(settings: LauncherSettings): Boolean =
    app.aurora.launcher.core.designsystem.shouldShowPreviewDock(settings)

internal fun shouldShowPreviewBottomSearchPill(settings: LauncherSettings): Boolean =
    app.aurora.launcher.core.designsystem.shouldShowPreviewBottomSearchPill(settings)

internal fun homeLayoutLabelRes(style: HomeLayoutStyle): Int =
    app.aurora.launcher.core.designsystem.homeLayoutLabelRes(style)

internal fun iconVisualStyleLabelRes(style: IconVisualStyle): Int =
    app.aurora.launcher.core.designsystem.iconVisualStyleLabelRes(style)

internal fun folderCoverStyleLabelRes(style: FolderCoverStyle): Int =
    app.aurora.launcher.core.designsystem.folderCoverStyleLabelRes(style)

@Composable
private fun WallpaperPreviewCard(
    label: String,
    toneTag: String?,
    selected: Boolean,
    onClick: () -> Unit,
    previewContent: @Composable () -> Unit,
) {
    val palette = AuroraTheme.palette
    val cardShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val tagShape = remember { RoundedCornerShape(6.dp) }
    val cardWidth = if (LocalDensity.current.fontScale > 1.3f) 140.dp else 102.dp
    Column(
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
        modifier = Modifier
            .widthIn(min = 102.dp, max = 140.dp)
            .width(cardWidth)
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
                        .clip(tagShape)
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

internal fun wallpaperLabelRes(style: WallpaperStyle): Int =
    app.aurora.launcher.core.designsystem.wallpaperStyleLabelRes(style)

internal fun stylePresetLabelRes(preset: LauncherStylePreset): Int = when (preset) {
    LauncherStylePreset.AURORA_FLAGSHIP -> R.string.style_preset_aurora_flagship
    LauncherStylePreset.SOLAR_THUMB -> R.string.style_preset_solar_thumb
    LauncherStylePreset.CALM_FOCUS -> R.string.style_preset_calm_focus
    LauncherStylePreset.DAYLIGHT_SILK -> R.string.style_preset_daylight_silk
    LauncherStylePreset.OBSIDIAN_MINIMAL -> R.string.style_preset_obsidian_minimal
}

private fun stylePresetSwatchColors(preset: LauncherStylePreset): Pair<Color, Color> = when (preset) {
    LauncherStylePreset.AURORA_FLAGSHIP -> Color(0xFF0C2E4C) to Color(0xFF1AD6E8)
    LauncherStylePreset.SOLAR_THUMB -> Color(0xFF4D163C) to Color(0xFFFFB347)
    LauncherStylePreset.CALM_FOCUS -> Color(0xFF3B1A6E) to Color(0xFFD09BFF)
    LauncherStylePreset.DAYLIGHT_SILK -> Color(0xFFBAE6FD) to Color(0xFFFBCFE8)
    LauncherStylePreset.OBSIDIAN_MINIMAL -> Color(0xFF060E20) to Color(0xFF2DD4BF)
}

@Composable
private fun SettingsStylePresetChip(
    preset: LauncherStylePreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val chipShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val (swatchStart, swatchEnd) = stylePresetSwatchColors(preset)
    val swatchBrush = remember(swatchStart, swatchEnd) {
        Brush.linearGradient(
            0f to swatchStart,
            0.46f to swatchStart,
            0.54f to swatchEnd,
            1f to swatchEnd,
        )
    }
    val isLightSwatch = preset == LauncherStylePreset.DAYLIGHT_SILK
    val containerColor = if (selected) {
        palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
    } else {
        palette.surfaceVariant
    }
    val borderColor = if (selected) {
        palette.accent
    } else {
        palette.outline
    }
    val swatchBorderColor = if (isLightSwatch) {
        palette.outline.copy(alpha = 0.48f)
    } else {
        Color.White.copy(alpha = 0.45f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(chipShape)
            .background(containerColor)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = chipShape,
            )
            .auroraFocusRing(chipShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(swatchBrush)
                .border(1.dp, swatchBorderColor, CircleShape),
        )
        Text(
            text = stringResource(stylePresetLabelRes(preset)),
            style = AuroraTypography.bodyMedium,
            color = palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(15.dp),
            )
        }
    }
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
                    if (ev.type == KeyEventType.KeyUp) onBack()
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
                val emptyShape = remember { RoundedCornerShape(AuroraRadii.card) }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(emptyShape)
                        .background(palette.surface)
                        .border(1.dp, palette.outline.copy(alpha = 0.25f), emptyShape)
                        .padding(AuroraSpacing.lg),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = palette.onSurfaceSecondary,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_hidden_apps_empty),
                        style = AuroraTypography.bodyLarge,
                        color = palette.onSurfaceSecondary,
                    )
                }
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
                        val cardShape = remember { RoundedCornerShape(AuroraRadii.card) }
                        val buttonShape = remember { RoundedCornerShape(AuroraRadii.input) }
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
                                    .auroraFocusRing(buttonShape),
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
                    if (ev.type == KeyEventType.KeyUp) onBack()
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
                val emptyShape = remember { RoundedCornerShape(AuroraRadii.card) }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(emptyShape)
                        .background(palette.surface)
                        .border(1.dp, palette.outline.copy(alpha = 0.25f), emptyShape)
                        .padding(AuroraSpacing.lg),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.onSurfaceSecondary,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_locked_apps_empty),
                        style = AuroraTypography.bodyLarge,
                        color = palette.onSurfaceSecondary,
                    )
                }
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
                        val cardShape = remember { RoundedCornerShape(AuroraRadii.card) }
                        val buttonShape = remember { RoundedCornerShape(AuroraRadii.input) }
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
                                    .auroraFocusRing(buttonShape),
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
                    if (ev.type == KeyEventType.KeyUp) onBack()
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

private const val EXTERNAL_REFRESH_DEDUP_NS = 500_000_000L

private fun settingsSectionChunkCount(section: SettingsSection): Int = when (section) {
    SettingsSection.APPEARANCE -> 3
    SettingsSection.GRID -> 2
    SettingsSection.GESTURES -> 2
    else -> 1
}

private fun buildSettingsSectionIndexMapping(
    visibleSections: List<SettingsSection>,
): Pair<List<SettingsSection>, Map<SettingsSection, Int>> {
    val indexToSection = ArrayList<SettingsSection>(14)
    val firstIndex = HashMap<SettingsSection, Int>(8)
    for (section in SettingsSection.entries) {
        if (section !in visibleSections) continue
        firstIndex[section] = indexToSection.size
        repeat(settingsSectionChunkCount(section)) {
            indexToSection.add(section)
        }
    }
    return indexToSection to firstIndex
}

private fun fullSettingsSectionFirstItemIndex(target: SettingsSection): Int {
    var index = 0
    for (section in SettingsSection.entries) {
        if (section == target) return index
        index += settingsSectionChunkCount(section)
    }
    return 0
}

@Composable
private fun SettingsJumpPillBar(
    listState: LazyListState,
    pillRowState: LazyListState,
    itemIndexToSection: List<SettingsSection>,
    onJumpToSection: (SettingsSection) -> Unit,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val density = LocalDensity.current
    val pillShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val minLeadingVisiblePx = with(density) { 72.dp.roundToPx() }
    var jumpedSection by remember { mutableStateOf<SettingsSection?>(null) }

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                jumpedSection = null
            }
        }
    }

    val activeJumpSection by remember(listState, itemIndexToSection, minLeadingVisiblePx) {
        derivedStateOf {
            val override = jumpedSection
            if (override != null && !listState.canScrollForward && listState.canScrollBackward) {
                return@derivedStateOf override
            }
            val layoutInfo = listState.layoutInfo
            val viewportStart = layoutInfo.viewportStartOffset
            val meaningfulItem = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                (item.offset + item.size - viewportStart) >= minLeadingVisiblePx
            } ?: layoutInfo.visibleItemsInfo.firstOrNull()
            val targetIdx = meaningfulItem?.index ?: listState.firstVisibleItemIndex
            itemIndexToSection.getOrElse(targetIdx) {
                SettingsSection.APPEARANCE
            }
        }
    }

    LaunchedEffect(activeJumpSection) {
        if (reduceMotion) {
            pillRowState.scrollToItem(activeJumpSection.ordinal)
        } else {
            pillRowState.animateScrollToItem(activeJumpSection.ordinal)
        }
    }

    LazyRow(
        state = pillRowState,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
        contentPadding = PaddingValues(horizontal = AuroraSpacing.md),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = AuroraSpacing.sm)
            .selectableGroup(),
    ) {
        items(
            items = SettingsSection.entries,
            key = { "jump_${it.name}" },
        ) { section ->
            val isCurrent = activeJumpSection == section
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(pillShape)
                    .background(
                        if (isCurrent) palette.accent.copy(alpha = 0.14f) else palette.surface,
                    )
                    .border(
                        width = if (isCurrent) 1.5.dp else 1.dp,
                        color = if (isCurrent) palette.accent else palette.outline,
                        shape = pillShape,
                    )
                    .auroraFocusRing(pillShape)
                    .selectable(
                        selected = isCurrent,
                        role = Role.Tab,
                        onClick = {
                            jumpedSection = section
                            onJumpToSection(section)
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = AuroraSpacing.xs),
            ) {
                Text(
                    text = stringResource(section.jumpLabelRes),
                    style = AuroraTypography.bodyMedium,
                    color = if (isCurrent) palette.accent else palette.onSurface,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private enum class SettingsCardChunk {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM,
}

@Composable
private fun SettingsGroupCardChunk(
    chunk: SettingsCardChunk,
    title: String? = null,
    content: @Composable () -> Unit,
) {
    val palette = AuroraTheme.palette
    val borderColor = palette.outline.copy(alpha = 0.25f)
    val singleShape = remember { RoundedCornerShape(AuroraRadii.card) }
    val topShape = remember { RoundedCornerShape(topStart = AuroraRadii.card, topEnd = AuroraRadii.card) }
    val bottomShape = remember { RoundedCornerShape(bottomStart = AuroraRadii.card, bottomEnd = AuroraRadii.card) }
    val halfGap = AuroraSpacing.sm / 2
    val containerModifier = when (chunk) {
        SettingsCardChunk.SINGLE -> Modifier
            .fillMaxWidth()
            .padding(bottom = AuroraSpacing.md)
            .clip(singleShape)
            .background(palette.surface)
            .border(1.dp, borderColor, singleShape)
            .padding(AuroraSpacing.md)

        SettingsCardChunk.TOP -> Modifier
            .fillMaxWidth()
            .clip(topShape)
            .background(palette.surface)
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val r = AuroraRadii.card.toPx()
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokePx, size.height + r),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx),
                )
            }
            .padding(
                start = AuroraSpacing.md,
                end = AuroraSpacing.md,
                top = AuroraSpacing.md,
                bottom = halfGap,
            )

        SettingsCardChunk.MIDDLE -> Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                drawLine(
                    color = borderColor,
                    start = Offset(half, 0f),
                    end = Offset(half, size.height),
                    strokeWidth = strokePx,
                )
                drawLine(
                    color = borderColor,
                    start = Offset(size.width - half, 0f),
                    end = Offset(size.width - half, size.height),
                    strokeWidth = strokePx,
                )
            }
            .padding(
                horizontal = AuroraSpacing.md,
                vertical = halfGap,
            )

        SettingsCardChunk.BOTTOM -> Modifier
            .fillMaxWidth()
            .padding(bottom = AuroraSpacing.md)
            .clip(bottomShape)
            .background(palette.surface)
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val r = AuroraRadii.card.toPx()
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(half, -r),
                    size = Size(size.width - strokePx, size.height + r - half),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx),
                )
            }
            .padding(
                start = AuroraSpacing.md,
                end = AuroraSpacing.md,
                top = halfGap,
                bottom = AuroraSpacing.md,
            )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = containerModifier,
    ) {
        if (title != null) {
            Text(
                text = title,
                style = AuroraTypography.titleMedium,
                color = palette.onBackground,
                fontWeight = FontWeight.SemiBold,
            )
        }
        content()
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    SettingsGroupCardChunk(
        chunk = SettingsCardChunk.SINGLE,
        title = title,
        content = content,
    )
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
    val rowShape = remember { RoundedCornerShape(AuroraRadii.input) }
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
                color = if (enabled) palette.onSurface else palette.onSurfaceSecondary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AuroraTypography.bodyMedium,
                    color = if (enabled) palette.onSurfaceSecondary else palette.onSurfaceSecondary.copy(alpha = 0.85f),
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
    horizontalPadding: Dp = AuroraSpacing.md,
) {
    val palette = AuroraTheme.palette
    val shape = remember { RoundedCornerShape(AuroraRadii.input) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(shape)
            .background(if (selected) palette.accent else palette.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.outline,
                shape = shape,
            )
            .auroraFocusRing(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPadding, vertical = AuroraSpacing.xs),
    ) {
        Text(
            text = label,
            style = AuroraTypography.bodyMedium,
            color = if (selected) palette.onAccent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
