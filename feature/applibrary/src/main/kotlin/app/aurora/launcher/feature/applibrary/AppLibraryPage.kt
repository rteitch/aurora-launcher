package app.aurora.launcher.feature.applibrary

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import android.graphics.Rect as AndroidRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.ProfileEnvironmentState
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.designsystem.AppIconTile
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSearchPill
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.IconOverridePickerDialog
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.RenameAppDialog
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.resolveIconShape
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.SpotlightSearchEngine
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.LauncherAppsGateway
import app.aurora.launcher.core.platform.rememberAppIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

private class AppLibraryRef<T>(var value: T)

private class ClusterCardSharedStyle(
    val cardShape: RoundedCornerShape,
    val miniIconShape: RoundedCornerShape,
    val iconShape: androidx.compose.ui.graphics.Shape,
    val isLiquidGlass: Boolean,
    val monochromeFilter: ColorFilter?,
    val suspendedFilter: ColorFilter,
    val slotSurfaceModifier: Modifier,
    val glassSheenBrush: Brush,
)

enum class AppLibrarySortOrder {
    ALPHABETICAL,
    NEWEST,
    MOST_USED,
}

internal sealed interface ClusterKey {
    data object RecentlyAdded : ClusterKey
    data object Recommended : ClusterKey
    data object FrequentlyUsed : ClusterKey
    data class Group(val group: LibraryGroup) : ClusterKey
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

data class AppLibraryUiState(
    val isLoading: Boolean = true,
    val visibleApps: List<AppEntry> = emptyList(),
    val sortedApps: List<AppEntry> = emptyList(),
    val sortOrder: AppLibrarySortOrder = AppLibrarySortOrder.ALPHABETICAL,
    val privateSpaceApps: List<AppEntry> = emptyList(),
    val recentlyAdded: List<AppEntry> = emptyList(),
    val frequentlyUsed: List<AppEntry> = emptyList(),
    val contextualRecommended: List<AppEntry> = emptyList(),
    val iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    val grouped: Map<LibraryGroup, List<AppEntry>> = emptyMap(),
    val alphabeticalSections: List<Pair<String, List<AppEntry>>> = emptyList(),
    val filterQuery: String = "",
    val hasPrivateSpace: Boolean = false,
    val isPrivateSpaceLocked: Boolean = false,
    val hasWorkProfile: Boolean = false,
    val isWorkProfilePaused: Boolean = false,
    val workProfileUserSerial: Long? = null,
    val settings: LauncherSettings = LauncherSettings(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class AppLibraryViewModel @Inject constructor(
    private val appCatalogRepository: AppCatalogRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val settingsRepository: LauncherSettingsRepository,
    private val launcherAppsGateway: LauncherAppsGateway,
    val iconLoader: IconCacheAndLoader,
    val biometricAuthGateway: BiometricAuthGateway,
    val iconPackGateway: IconPackGateway,
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
) : ViewModel() {

    private data class AppLibrarySettingsSlice(
        val settings: LauncherSettings,
        val customAppLabels: Map<String, String>,
        val selectedIconPackPackage: String?,
        val iconShape: app.aurora.launcher.core.model.IconShapeOption,
        val monochromeIcons: Boolean,
        val iconVisualStyle: IconVisualStyle?,
        val contextualRecommendationsEnabled: Boolean,
        val desktopLocked: Boolean,
        val hiddenPageIds: Set<Long>,
        val showSmartHeaderOnPage1: Boolean,
        val gridPreset: app.aurora.launcher.core.model.GridPreset,
        val dockSlots: Int,
        val adaptiveTabletGrid: Boolean,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AppLibrarySettingsSlice) return false
            return customAppLabels == other.customAppLabels &&
                selectedIconPackPackage == other.selectedIconPackPackage &&
                iconShape == other.iconShape &&
                monochromeIcons == other.monochromeIcons &&
                iconVisualStyle == other.iconVisualStyle &&
                contextualRecommendationsEnabled == other.contextualRecommendationsEnabled &&
                desktopLocked == other.desktopLocked &&
                hiddenPageIds == other.hiddenPageIds &&
                showSmartHeaderOnPage1 == other.showSmartHeaderOnPage1 &&
                gridPreset == other.gridPreset &&
                dockSlots == other.dockSlots &&
                adaptiveTabletGrid == other.adaptiveTabletGrid
        }

        override fun hashCode(): Int {
            var result = customAppLabels.hashCode()
            result = 31 * result + (selectedIconPackPackage?.hashCode() ?: 0)
            result = 31 * result + iconShape.hashCode()
            result = 31 * result + monochromeIcons.hashCode()
            result = 31 * result + (iconVisualStyle?.hashCode() ?: 0)
            result = 31 * result + contextualRecommendationsEnabled.hashCode()
            result = 31 * result + desktopLocked.hashCode()
            result = 31 * result + hiddenPageIds.hashCode()
            result = 31 * result + showSmartHeaderOnPage1.hashCode()
            result = 31 * result + gridPreset.hashCode()
            result = 31 * result + dockSlots
            result = 31 * result + adaptiveTabletGrid.hashCode()
            return result
        }
    }

    private val filterFlow = MutableStateFlow("")
    private val debouncedFilterFlow = filterFlow
        .debounce { query -> if (query.isBlank()) 0L else 60L }
        .distinctUntilChanged()
    private val isTabletFlow = MutableStateFlow(false)
    private val sortOrderFlow = MutableStateFlow(AppLibrarySortOrder.ALPHABETICAL)

    fun setTabletViewport(isTablet: Boolean) {
        isTabletFlow.value = isTablet
    }

    fun setSortOrder(order: AppLibrarySortOrder) {
        sortOrderFlow.value = order
    }

    val workspacePages: StateFlow<List<WorkspacePage>> = combine(
        settingsRepository.settings,
        isTabletFlow,
    ) { settings, isTablet ->
        settings.effectiveGridSpec(isTablet)
    }.distinctUntilChanged()
     .flatMapLatest { spec ->
         workspaceRepository.observeWorkspace(flowOf(spec))
     }
     .map { it.pages }
     .stateIn(
         scope = viewModelScope,
         started = SharingStarted.WhileSubscribed(60_000L),
         initialValue = emptyList(),
     )

    private val relevantSettingsFlow = settingsRepository.settings
        .map { s ->
            AppLibrarySettingsSlice(
                settings = s,
                customAppLabels = s.customAppLabels,
                selectedIconPackPackage = s.selectedIconPackPackage,
                iconShape = s.iconShape,
                monochromeIcons = s.monochromeIcons,
                iconVisualStyle = s.iconVisualStyle,
                contextualRecommendationsEnabled = s.contextualRecommendationsEnabled,
                desktopLocked = s.desktopLocked,
                hiddenPageIds = s.hiddenPageIds,
                showSmartHeaderOnPage1 = s.showSmartHeaderOnPage1,
                gridPreset = s.gridPreset,
                dockSlots = s.dockSlots,
                adaptiveTabletGrid = s.adaptiveTabletGrid,
            )
        }
        .distinctUntilChanged()

    val uiState: StateFlow<AppLibraryUiState> = combine(
        appCatalogRepository.allApps,
        appCatalogRepository.recentlyAddedApps,
        appCatalogRepository.frequentlyUsedApps,
        relevantSettingsFlow,
        debouncedFilterFlow,
        appCatalogRepository.isPrivateSpaceLocked,
        appCatalogRepository.profileEnvironment,
        appCatalogRepository.contextualRecommendedApps,
        appCatalogRepository.iconOverrides,
        sortOrderFlow,
    ) { args: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        val allApps = args[0] as List<AppEntry>
        @Suppress("UNCHECKED_CAST")
        val recent = args[1] as List<AppEntry>
        @Suppress("UNCHECKED_CAST")
        val frequent = args[2] as List<AppEntry>
        val settingsSlice = args[3] as AppLibrarySettingsSlice
        val settings = settingsSlice.settings
        val filter = args[4] as String
        val isPrivateLockedFlag = args[5] as Boolean
        val profileEnv = args[6] as ProfileEnvironmentState
        @Suppress("UNCHECKED_CAST")
        val recommended = args[7] as List<AppEntry>
        @Suppress("UNCHECKED_CAST")
        val iconOverrides = args[8] as Map<ComponentKey, IconOverrideSpec>
        val sortOrder = args[9] as AppLibrarySortOrder

        val visibleAll = allApps.filter { !it.isHidden }
        val nonPrivateVisible = visibleAll.filter { it.profileBadge != ProfileBadge.PRIVATE }
        val privateAll = visibleAll.filter { it.profileBadge == ProfileBadge.PRIVATE }

        val norm = if (filter.isBlank()) "" else SpotlightSearchEngine.normalizeText(filter)
        fun matchesQuery(app: AppEntry): Boolean {
            if (norm.isEmpty()) return true
            val effectiveLabel = settings.effectiveAppLabel(app)
            if (SpotlightSearchEngine.scoreMatch(norm, effectiveLabel, app.launchCount) > 0) {
                return true
            }
            return effectiveLabel != app.label &&
                SpotlightSearchEngine.scoreMatch(norm, app.label, app.launchCount) > 0
        }

        val filtered = nonPrivateVisible.filter(::matchesQuery)
        val filteredPrivate = privateAll.filter(::matchesQuery)

        // Precompute NFKD sort keys once per app for this emission to avoid redundant Normalizer passes.
        val sortKeyCache = HashMap<ComponentKey, String>(filtered.size + filteredPrivate.size)
        fun sortKeyFor(app: AppEntry): String = sortKeyCache.getOrPut(app.key) {
            AppLibraryClassifier.buildSortKey(settings.effectiveAppLabel(app))
        }
        fun sortByActiveOrder(entries: List<AppEntry>): List<AppEntry> = when (sortOrder) {
            AppLibrarySortOrder.ALPHABETICAL -> entries.sortedBy(::sortKeyFor)
            AppLibrarySortOrder.NEWEST -> entries.sortedWith(
                compareByDescending<AppEntry> { it.installTimeEpochMs }
                    .thenBy(::sortKeyFor),
            )
            AppLibrarySortOrder.MOST_USED -> entries.sortedWith(
                compareByDescending<AppEntry> { it.launchCount }
                    .thenBy(::sortKeyFor),
            )
        }

        val grouped = LibraryGroup.entries.associateWith { grp ->
            filtered.filter { it.effectiveGroup == grp }
                .sortedBy(::sortKeyFor)
        }.filterValues { it.isNotEmpty() }

        val alphabeticallySorted = filtered.sortedBy(::sortKeyFor)
        val alphaSections = alphabeticallySorted
            .groupBy { AppLibraryClassifier.sectionInitial(settings.effectiveAppLabel(it)) }
            .entries
            .sortedBy { if (it.key == "#") "ZZZ" else it.key }
            .map { it.key to it.value }

        val sortedApps = if (sortOrder == AppLibrarySortOrder.ALPHABETICAL) {
            alphabeticallySorted
        } else {
            sortByActiveOrder(filtered)
        }
        val sortedPrivate = sortByActiveOrder(filteredPrivate)

        val workApp = allApps.firstOrNull { it.profileBadge == ProfileBadge.WORK }
        val anyWorkAppPaused = allApps.any { it.profileBadge == ProfileBadge.WORK && it.isQuietModePaused }
        val hasWork = profileEnv.hasWorkProfile || workApp != null
        val workSerial = profileEnv.workProfileUserSerial ?: workApp?.key?.userSerial
        val isWorkPaused = if (profileEnv.hasWorkProfile) {
            profileEnv.isWorkProfilePaused || anyWorkAppPaused
        } else {
            anyWorkAppPaused
        }

        val effectivePrivateLocked = isPrivateLockedFlag || profileEnv.isPrivateSpaceLocked
        val hasPrivate = profileEnv.hasPrivateSpace || effectivePrivateLocked || privateAll.isNotEmpty()

        AppLibraryUiState(
            isLoading = false,
            visibleApps = filtered,
            sortedApps = sortedApps,
            sortOrder = sortOrder,
            privateSpaceApps = if (effectivePrivateLocked) emptyList() else sortedPrivate,
            recentlyAdded = recent.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }.take(8),
            frequentlyUsed = frequent.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }.take(8),
            contextualRecommended = recommended.filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE }.take(8),
            iconOverrides = iconOverrides,
            grouped = grouped,
            alphabeticalSections = alphaSections,
            filterQuery = filter,
            hasPrivateSpace = hasPrivate,
            isPrivateSpaceLocked = effectivePrivateLocked,
            hasWorkProfile = hasWork,
            isWorkProfilePaused = isWorkPaused,
            workProfileUserSerial = workSerial,
            settings = settings,
        )
    }.flowOn(dispatchers.default)
     .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = AppLibraryUiState(isLoading = true),
    )

    fun unlockPrivateSpace(): Boolean {
        return launcherAppsGateway.requestUnlockPrivateSpace()
    }

    fun lockPrivateSpace(): Boolean {
        return launcherAppsGateway.lockPrivateSpace()
    }

    fun setWorkProfileQuietMode(enabled: Boolean): Boolean {
        val serial = uiState.value.workProfileUserSerial ?: return false
        return launcherAppsGateway.setQuietModeEnabled(serial, enabled)
    }

    fun setWorkQuietMode(enabled: Boolean): Boolean = setWorkProfileQuietMode(enabled)

    fun updateFilter(query: String) {
        filterFlow.value = query
    }

    fun addAppToWorkspace(app: AppEntry, isTablet: Boolean, onResult: (Boolean) -> Unit) {
        if (app.profileBadge == ProfileBadge.PRIVATE || uiState.value.settings.desktopLocked) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val settings = uiState.value.settings
            val spec = settings.effectiveGridSpec(isTablet)
            val added = workspaceRepository.addAppToHome(
                component = app.key,
                gridSpec = spec,
                reservePage0TopRow = settings.showSmartHeaderOnPage1,
                isPrivateSpace = app.profileBadge == ProfileBadge.PRIVATE,
            )
            onResult(added)
        }
    }

    fun addAppToSpecificPage(
        app: AppEntry,
        pageId: PageId,
        isTablet: Boolean,
        onResult: (Boolean) -> Unit,
    ) {
        if (app.profileBadge == ProfileBadge.PRIVATE || uiState.value.settings.desktopLocked) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val settings = uiState.value.settings
            val spec = settings.effectiveGridSpec(isTablet)
            val added = workspaceRepository.addAppToSpecificPage(
                component = app.key,
                pageId = pageId,
                gridSpec = spec,
                reservePage0TopRow = settings.showSmartHeaderOnPage1,
            )
            onResult(added)
        }
    }

    fun addAppToNewPage(
        app: AppEntry,
        isTablet: Boolean,
        onResult: (Boolean) -> Unit,
    ) {
        if (app.profileBadge == ProfileBadge.PRIVATE || uiState.value.settings.desktopLocked) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val settings = uiState.value.settings
            val spec = settings.effectiveGridSpec(isTablet)
            val newPageId = workspaceRepository.addPageIfBelowLimit(spec)
            if (newPageId == null) {
                onResult(false)
                return@launch
            }
            val added = workspaceRepository.addAppToSpecificPage(
                component = app.key,
                pageId = newPageId,
                gridSpec = spec,
                reservePage0TopRow = settings.showSmartHeaderOnPage1,
            )
            onResult(added)
        }
    }

    fun setAppHidden(key: ComponentKey, hidden: Boolean) {
        viewModelScope.launch {
            appCatalogRepository.setAppHidden(key, hidden)
        }
    }

    fun setAppLocked(key: ComponentKey, locked: Boolean): Boolean {
        if (locked && !biometricAuthGateway.isAuthenticationAvailable()) {
            return false
        }
        viewModelScope.launch {
            appCatalogRepository.setAppLocked(key, locked)
            if (locked) {
                settingsRepository.updateSettings { current ->
                    if (current.biometricAppLockEnabled) current else current.copy(biometricAppLockEnabled = true)
                }
            }
        }
        return true
    }

    fun setCategoryOverride(key: ComponentKey, group: LibraryGroup?) {
        viewModelScope.launch {
            appCatalogRepository.setCategoryOverride(key, group)
        }
    }

    fun setCustomAppLabel(key: ComponentKey, customLabel: String?) {
        viewModelScope.launch {
            val compactKey = key.asCompactKey()
            val trimmed = customLabel?.trim().orEmpty()
            settingsRepository.updateSettings { current ->
                val updated = if (trimmed.isEmpty()) {
                    current.customAppLabels - compactKey
                } else {
                    current.customAppLabels + (compactKey to trimmed)
                }
                current.copy(customAppLabels = updated)
            }
        }
    }

    fun openAppInfo(key: ComponentKey) {
        launcherAppsGateway.openAppInfo(key)
    }

    fun uninstallApp(key: ComponentKey) {
        launcherAppsGateway.requestUninstall(key)
    }

    fun shareApp(app: AppEntry, formattedMessage: String): Boolean {
        return launcherAppsGateway.shareApp(
            app.key,
            uiState.value.settings.effectiveAppLabel(app),
            formattedMessage,
        )
    }

    fun setIconOverride(spec: IconOverrideSpec) {
        viewModelScope.launch {
            val oldOverride = uiState.value.iconOverrides[spec.component]
            appCatalogRepository.setIconOverride(spec)
            val oldPath = oldOverride?.customImagePath
            if (!oldPath.isNullOrBlank() && oldPath != spec.customImagePath) {
                iconLoader.deleteCustomIconOverrideFile(oldPath)
            }
            iconLoader.evict(spec.component, uiState.value.settings.selectedIconPackPackage, oldOverride)
        }
    }

    fun clearIconOverride(key: ComponentKey) {
        viewModelScope.launch {
            val oldOverride = uiState.value.iconOverrides[key]
            appCatalogRepository.clearIconOverride(key)
            iconLoader.deleteCustomIconOverrideFile(oldOverride?.customImagePath)
            iconLoader.evict(key, uiState.value.settings.selectedIconPackPackage, oldOverride)
        }
    }
}

@Composable
fun AppLibraryPage(
    isTabletViewport: Boolean,
    badgeCounts: Map<String, Int>,
    onLaunchApp: (ComponentKey) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppLibraryViewModel = hiltViewModel(),
    onDismissModal: (() -> Unit)? = null,
    onOpenIconSettings: (() -> Unit)? = null,
    onLaunchAppWithBounds: ((ComponentKey, AndroidRect) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val metrics = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        isTabletViewport,
    ) {
        computeAppLibraryLayoutMetrics(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
            isTabletViewport = isTabletViewport,
        )
    }

    LaunchedEffect(isTabletViewport) {
        viewModel.setTabletViewport(isTabletViewport)
    }

    // Synchronous TextFieldValue prevents IME composition glitches during async filtering.
    var localFilterQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var showAlphabetical by rememberSaveable { mutableStateOf(false) }
    var expandedClusterKey by remember { mutableStateOf<ClusterKey?>(null) }
    var actionTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var renameTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var iconOverrideTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var pendingPhotoPickTarget by remember { mutableStateOf<ComponentKey?>(null) }
    var uninstallConfirmTarget by remember { mutableStateOf<AppEntry?>(null) }
    var pageSelectTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var categoryPickerTarget by remember { mutableStateOf<AppEntry?>(null) }

    val pageFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val iconUpdatedMsg = stringResource(R.string.icon_override_updated_notice)
    val iconResetMsg = stringResource(R.string.icon_override_reset_notice)
    val renameUpdatedMsg = stringResource(R.string.rename_app_updated_notice)
    val renameResetMsg = stringResource(R.string.rename_app_reset_notice)

    val clearFilter: () -> Unit = {
        localFilterQuery = TextFieldValue("")
        viewModel.updateFilter("")
    }
    val onFilterFieldValueChange: (TextFieldValue) -> Unit = { next ->
        val textChanged = next.text != localFilterQuery.text
        localFilterQuery = next
        if (textChanged) {
            viewModel.updateFilter(next.text)
        }
    }
    val dismissImeOnSearch: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
    }
    val dismissModalCleanly: (() -> Unit)? = onDismissModal?.let { dismiss ->
        {
            clearFilter()
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            dismiss()
        }
    }
    val modalDragOffsetY = remember { Animatable(0f) }
    val pullDownThresholdPx = with(density) { 72.dp.toPx() }
    val latestDismissModal by rememberUpdatedState(dismissModalCleanly)
    val modalHeaderDragModifier = if (dismissModalCleanly != null) {
        Modifier.pointerInput(pullDownThresholdPx, reduceMotion) {
            var dragAccumulator = 0f
            detectVerticalDragGestures(
                onDragStart = {
                    dragAccumulator = modalDragOffsetY.value
                },
                onVerticalDrag = { _, dragAmount ->
                    dragAccumulator = (dragAccumulator + dragAmount).coerceAtLeast(0f)
                    scope.launch { modalDragOffsetY.snapTo(dragAccumulator) }
                },
                onDragEnd = {
                    if (shouldDismissModalPullDown(dragAccumulator, pullDownThresholdPx)) {
                        latestDismissModal?.invoke()
                    } else {
                        dragAccumulator = 0f
                        scope.launch {
                            if (reduceMotion) {
                                modalDragOffsetY.snapTo(0f)
                            } else {
                                modalDragOffsetY.animateTo(0f, AuroraMotion.sheetSpring())
                            }
                        }
                    }
                },
                onDragCancel = {
                    dragAccumulator = 0f
                    scope.launch {
                        if (reduceMotion) {
                            modalDragOffsetY.snapTo(0f)
                        } else {
                            modalDragOffsetY.animateTo(0f, AuroraMotion.sheetSpring())
                        }
                    }
                },
            )
        }
    } else {
        Modifier
    }

    LaunchedEffect(Unit) {
        viewModel.updateFilter(localFilterQuery.text)
    }

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
        }
    }

    val consumeHorizontalSearchScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset(x = available.x, y = 0f)

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = Velocity(x = available.x, y = 0f)
        }
    }

    val searchFocusedRef = remember { AppLibraryRef(false) }
    val dismissImeOnUserScroll = remember(keyboardController, focusManager, searchFocusedRef) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f && searchFocusedRef.value) {
                    searchFocusedRef.value = false
                    keyboardController?.hide()
                    focusManager.clearFocus()
                }
                return Offset.Zero
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val targetKey = pendingPhotoPickTarget
        pendingPhotoPickTarget = null
        if (uri != null && targetKey != null) {
            scope.launch {
                val importedPath = viewModel.iconLoader.importCustomIconFromUri(uri, targetKey)
                if (importedPath != null) {
                    viewModel.setIconOverride(
                        IconOverrideSpec(
                            component = targetKey,
                            customImagePath = importedPath,
                        ),
                    )
                    onShowMessage(iconUpdatedMsg)
                }
            }
        }
    }

    val safeLaunchApp: (ComponentKey, AndroidRect?) -> Unit = { key, bounds ->
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        if (onLaunchAppWithBounds != null && bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            onLaunchAppWithBounds(key, bounds)
        } else {
            onLaunchApp(key)
        }
    }

    // Outer modal BackHandler registered first so inner dialogs/search/clusters intercept Back with priority.
    if (dismissModalCleanly != null) {
        BackHandler(onBack = dismissModalCleanly)
    }

    when {
        uninstallConfirmTarget != null -> BackHandler { uninstallConfirmTarget = null }
        renameTargetApp != null -> BackHandler { renameTargetApp = null }
        iconOverrideTargetApp != null -> BackHandler { iconOverrideTargetApp = null }
        pageSelectTargetApp != null -> BackHandler { pageSelectTargetApp = null }
        actionTargetApp != null -> BackHandler { actionTargetApp = null }
        categoryPickerTarget != null -> BackHandler { categoryPickerTarget = null }
        expandedClusterKey != null -> BackHandler { expandedClusterKey = null }
        localFilterQuery.text.isNotEmpty() -> BackHandler {
            clearFilter()
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
        showAlphabetical -> BackHandler {
            showAlphabetical = false
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    val addedMsg = stringResource(R.string.home_grid_added_notice)
    val fullMsg = stringResource(R.string.home_grid_full_notice)
    val lockedMsg = stringResource(R.string.home_grid_locked_notice)
    val privateSpaceActionFailedMsg = stringResource(R.string.private_space_action_failed)
    val unlockSettingsTitle = stringResource(R.string.biometric_unlock_settings_title)
    val unlockSettingsSubtitle = stringResource(R.string.biometric_unlock_settings_subtitle)
    val biometricUnavailableLockMsg = stringResource(R.string.biometric_unavailable_lock_notice)
    var selectedProfileTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(state.hasWorkProfile) {
        if (!state.hasWorkProfile && selectedProfileTab != 0) {
            selectedProfileTab = 0
        }
    }

    LaunchedEffect(state.isPrivateSpaceLocked) {
        if (state.isPrivateSpaceLocked) {
            if (actionTargetApp?.profileBadge == ProfileBadge.PRIVATE) actionTargetApp = null
            if (renameTargetApp?.profileBadge == ProfileBadge.PRIVATE) renameTargetApp = null
            if (iconOverrideTargetApp?.profileBadge == ProfileBadge.PRIVATE) iconOverrideTargetApp = null
            if (pageSelectTargetApp?.profileBadge == ProfileBadge.PRIVATE) pageSelectTargetApp = null
            if (categoryPickerTarget?.profileBadge == ProfileBadge.PRIVATE) categoryPickerTarget = null
            if (uninstallConfirmTarget?.profileBadge == ProfileBadge.PRIVATE) uninstallConfirmTarget = null
        }
    }

    val profileFilter: (AppEntry) -> Boolean = { app ->
        if (state.hasWorkProfile) {
            if (selectedProfileTab == 1) {
                app.profileBadge == ProfileBadge.WORK
            } else {
                app.profileBadge != ProfileBadge.WORK && app.profileBadge != ProfileBadge.PRIVATE
            }
        } else {
            app.profileBadge != ProfileBadge.PRIVATE
        }
    }

    val expandedTitle = expandedClusterKey?.let { key ->
        when (key) {
            ClusterKey.RecentlyAdded -> stringResource(R.string.library_group_recently_added)
            ClusterKey.Recommended -> stringResource(R.string.library_group_recommended)
            ClusterKey.FrequentlyUsed -> stringResource(R.string.library_group_frequently_used)
            is ClusterKey.Group -> localizedGroupTitle(key.group)
        }
    }
    val expandedApps = remember(expandedClusterKey, state, selectedProfileTab) {
        when (val key = expandedClusterKey) {
            null -> emptyList()
            ClusterKey.RecentlyAdded -> state.recentlyAdded.filter(profileFilter)
            ClusterKey.Recommended -> state.contextualRecommended.filter(profileFilter)
            ClusterKey.FrequentlyUsed -> state.frequentlyUsed.filter(profileFilter)
            is ClusterKey.Group -> state.grouped[key.group].orEmpty().filter(profileFilter)
        }
    }
    LaunchedEffect(expandedClusterKey, expandedApps) {
        if (expandedClusterKey != null && expandedApps.isEmpty()) {
            expandedClusterKey = null
        }
    }
    var lastExpandedCluster by remember { mutableStateOf<Pair<String, List<AppEntry>>?>(null) }
    val isClusterExpanded = expandedClusterKey != null && expandedTitle != null && expandedApps.isNotEmpty()
    if (isClusterExpanded && expandedTitle != null) {
        lastExpandedCluster = expandedTitle to expandedApps
    }

    // Solid surfaces keep glass reserved for dock and modal overlays.
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = if (dismissModalCleanly != null) modalDragOffsetY.value else 0f
            }
            .background(palette.background)
            .focusRequester(pageFocusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    val hasEscapeTarget = uninstallConfirmTarget != null ||
                        renameTargetApp != null ||
                        iconOverrideTargetApp != null ||
                        pageSelectTargetApp != null ||
                        actionTargetApp != null ||
                        categoryPickerTarget != null ||
                        expandedClusterKey != null ||
                        localFilterQuery.text.isNotEmpty() ||
                        showAlphabetical ||
                        dismissModalCleanly != null
                    if (!hasEscapeTarget) return@onPreviewKeyEvent false
                    if (ev.type == KeyEventType.KeyUp) {
                        when {
                            uninstallConfirmTarget != null -> uninstallConfirmTarget = null
                            renameTargetApp != null -> renameTargetApp = null
                            iconOverrideTargetApp != null -> iconOverrideTargetApp = null
                            pageSelectTargetApp != null -> pageSelectTargetApp = null
                            actionTargetApp != null -> actionTargetApp = null
                            categoryPickerTarget != null -> categoryPickerTarget = null
                            expandedClusterKey != null -> expandedClusterKey = null
                            localFilterQuery.text.isNotEmpty() -> {
                                clearFilter()
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                            }
                            showAlphabetical -> {
                                showAlphabetical = false
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                            }
                            dismissModalCleanly != null -> dismissModalCleanly()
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
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .imePadding()
                .widthIn(max = metrics.maxContentWidthDp.dp)
                .fillMaxSize()
                .padding(
                    horizontal = AuroraSpacing.md,
                    vertical = if (metrics.isLandscapeCompactHeight) AuroraSpacing.xs else AuroraSpacing.sm,
                ),
            verticalArrangement = Arrangement.spacedBy(
                if (metrics.isLandscapeCompactHeight) AuroraSpacing.sm else AuroraSpacing.md,
            ),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(
                    if (metrics.isLandscapeCompactHeight) AuroraSpacing.xs else AuroraSpacing.sm,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(modalHeaderDragModifier),
            ) {
                if (dismissModalCleanly != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(palette.outline.copy(alpha = if (palette.isDark) 0.55f else 0.45f)),
                        )
                    }
                }

                if (metrics.useCompactSingleRowHeader) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val availableWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
                        val headerPlan = remember(availableWidthDp, dismissModalCleanly != null, density.fontScale) {
                            resolveCompactHeaderPlan(
                                availableWidthDp = availableWidthDp,
                                hasCloseButton = dismissModalCleanly != null,
                                fontScale = density.fontScale,
                            )
                        }
                        if (!headerPlan.useTwoRowFallback) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (headerPlan.showTitle) {
                                    Text(
                                        text = stringResource(R.string.library_title),
                                        style = AuroraTypography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.onBackground,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = headerPlan.maxTitleWidthDp.dp),
                                    )
                                }

                                AuroraSearchPill(
                                    value = localFilterQuery,
                                    onValueChange = onFilterFieldValueChange,
                                    placeholder = stringResource(R.string.library_search_placeholder),
                                    compact = true,
                                    focusRequester = searchFocusRequester,
                                    onSearch = dismissImeOnSearch,
                                    onClear = {
                                        clearFilter()
                                        keyboardController?.hide()
                                        focusManager.clearFocus(force = true)
                                    },
                                    clearContentDescription = stringResource(R.string.action_clear),
                                    modifier = Modifier
                                        .weight(1f)
                                        .widthIn(min = 180.dp)
                                        .onFocusChanged { searchFocusedRef.value = it.hasFocus }
                                        .nestedScroll(consumeHorizontalSearchScroll),
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(AuroraRadii.input))
                                        .background(palette.surfaceVariant)
                                        .padding(2.dp),
                                ) {
                                    LibraryModeTab(
                                        label = stringResource(R.string.library_view_categories),
                                        selected = !showAlphabetical,
                                        compact = true,
                                        onClick = {
                                            showAlphabetical = false
                                            dismissImeOnSearch()
                                        },
                                    )
                                    LibraryModeTab(
                                        label = stringResource(R.string.library_view_alphabetical),
                                        selected = showAlphabetical,
                                        compact = true,
                                        onClick = {
                                            showAlphabetical = true
                                            dismissImeOnSearch()
                                        },
                                    )
                                }

                                if (dismissModalCleanly != null) {
                                    IconButton(
                                        onClick = dismissModalCleanly,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                            .auroraFocusRing(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.applibrary_close_cd),
                                            tint = palette.onBackground,
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.library_title),
                                        style = AuroraTypography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState())
                                            .clip(RoundedCornerShape(AuroraRadii.input))
                                            .background(palette.surfaceVariant)
                                            .padding(2.dp),
                                    ) {
                                        LibraryModeTab(
                                            label = stringResource(R.string.library_view_categories),
                                            selected = !showAlphabetical,
                                            compact = true,
                                            onClick = {
                                                showAlphabetical = false
                                                dismissImeOnSearch()
                                            },
                                        )
                                        LibraryModeTab(
                                            label = stringResource(R.string.library_view_alphabetical),
                                            selected = showAlphabetical,
                                            compact = true,
                                            onClick = {
                                                showAlphabetical = true
                                                dismissImeOnSearch()
                                            },
                                        )
                                    }
                                    if (dismissModalCleanly != null) {
                                        IconButton(
                                            onClick = dismissModalCleanly,
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                                .auroraFocusRing(CircleShape),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = stringResource(R.string.applibrary_close_cd),
                                                tint = palette.onBackground,
                                            )
                                        }
                                    }
                                }
                                AuroraSearchPill(
                                    value = localFilterQuery,
                                    onValueChange = onFilterFieldValueChange,
                                    placeholder = stringResource(R.string.library_search_placeholder),
                                    compact = true,
                                    focusRequester = searchFocusRequester,
                                    onSearch = dismissImeOnSearch,
                                    onClear = {
                                        clearFilter()
                                        keyboardController?.hide()
                                        focusManager.clearFocus(force = true)
                                    },
                                    clearContentDescription = stringResource(R.string.action_clear),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { searchFocusedRef.value = it.hasFocus }
                                        .nestedScroll(consumeHorizontalSearchScroll),
                                )
                            }
                        }
                    }
                } else {
                    val wrapHeaderTabs = density.fontScale >= 1.5f && configuration.screenWidthDp < 400
                    val modeTabsRow: @Composable () -> Unit = {
                        val tabsShape = remember { RoundedCornerShape(AuroraRadii.input) }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .clip(tabsShape)
                                .background(palette.surfaceVariant)
                                .padding(2.dp),
                        ) {
                            LibraryModeTab(
                                label = stringResource(R.string.library_view_categories),
                                selected = !showAlphabetical,
                                onClick = {
                                    showAlphabetical = false
                                    dismissImeOnSearch()
                                },
                            )
                            LibraryModeTab(
                                label = stringResource(R.string.library_view_alphabetical),
                                selected = showAlphabetical,
                                onClick = {
                                    showAlphabetical = true
                                    dismissImeOnSearch()
                                },
                            )
                        }
                    }
                    val closeButton: @Composable () -> Unit = {
                        if (dismissModalCleanly != null) {
                            IconButton(
                                onClick = dismissModalCleanly,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.applibrary_close_cd),
                                    tint = palette.onBackground,
                                )
                            }
                        }
                    }
                    if (wrapHeaderTabs) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.library_title),
                                    style = AuroraTypography.headlineMedium,
                                    color = palette.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                closeButton()
                            }
                            modeTabsRow()
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.library_title),
                                style = AuroraTypography.headlineMedium,
                                color = palette.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            modeTabsRow()
                            closeButton()
                        }
                    }

                    AuroraSearchPill(
                        value = localFilterQuery,
                        onValueChange = onFilterFieldValueChange,
                        placeholder = stringResource(R.string.library_search_placeholder),
                        compact = false,
                        focusRequester = searchFocusRequester,
                        onSearch = dismissImeOnSearch,
                        onClear = {
                            clearFilter()
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                        },
                        clearContentDescription = stringResource(R.string.action_clear),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { searchFocusedRef.value = it.hasFocus }
                            .nestedScroll(consumeHorizontalSearchScroll),
                    )
                }
            }

        if (state.hasWorkProfile) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    modifier = Modifier
                        .clip(RoundedCornerShape(AuroraRadii.input))
                        .background(palette.surfaceVariant)
                        .padding(2.dp),
                ) {
                    LibraryModeTab(
                        label = stringResource(R.string.library_tab_personal),
                        selected = selectedProfileTab == 0,
                        compact = metrics.useCompactSingleRowHeader,
                        onClick = {
                            selectedProfileTab = 0
                            dismissImeOnSearch()
                        },
                    )
                    LibraryModeTab(
                        label = stringResource(R.string.library_tab_work),
                        selected = selectedProfileTab == 1,
                        compact = metrics.useCompactSingleRowHeader,
                        onClick = {
                            selectedProfileTab = 1
                            dismissImeOnSearch()
                        },
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (selectedProfileTab == 1 || state.isWorkProfilePaused) {
                    TextButton(
                        onClick = {
                            val targetQuiet = !state.isWorkProfilePaused
                            viewModel.setWorkProfileQuietMode(targetQuiet)
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                    ) {
                        Text(
                            text = if (state.isWorkProfilePaused) {
                                stringResource(R.string.library_work_turn_on)
                            } else {
                                stringResource(R.string.library_work_pause)
                            },
                            style = AuroraTypography.labelMedium,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val displayedApps = remember(state.visibleApps, state.hasWorkProfile, selectedProfileTab) {
            state.visibleApps.filter(profileFilter)
        }
        val showWorkPausedBanner = shouldShowWorkProfilePausedBanner(
            selectedProfileTab = selectedProfileTab,
            isWorkProfilePaused = state.isWorkProfilePaused,
        )
        val showUnlockedPrivateSpace = selectedProfileTab == 0 &&
            !state.isPrivateSpaceLocked &&
            state.hasPrivateSpace &&
            (state.privateSpaceApps.isNotEmpty() || localFilterQuery.text.isBlank())
        val showLockedPrivateSpace = selectedProfileTab == 0 && state.isPrivateSpaceLocked

        if (showWorkPausedBanner && !state.isLoading) {
            WorkProfilePausedBanner(
                onTurnOnWorkApps = { viewModel.setWorkProfileQuietMode(false) },
            )
        }

        if (state.isLoading) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                ) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(R.string.applibrary_loading),
                        style = AuroraTypography.bodyMedium,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }
        } else if (displayedApps.isEmpty() && !showUnlockedPrivateSpace) {
            if (!showWorkPausedBanner || localFilterQuery.text.isNotBlank()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AuroraRadii.card))
                            .background(palette.surface)
                            .border(1.dp, palette.outline.copy(alpha = 0.25f), RoundedCornerShape(AuroraRadii.card))
                            .padding(AuroraSpacing.lg),
                    ) {
                        val activeSearchText = localFilterQuery.text.trim()
                        Text(
                            text = if (activeSearchText.isNotEmpty()) {
                                stringResource(R.string.library_empty_search_title, activeSearchText)
                            } else {
                                stringResource(R.string.library_empty_title)
                            },
                            style = AuroraTypography.titleMedium,
                            color = palette.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.library_empty_body),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurfaceSecondary,
                        )
                        if (activeSearchText.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    clearFilter()
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_clear_search),
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    if (showLockedPrivateSpace) {
                        LockedPrivateSpaceCard(
                            onClick = {
                                if (!viewModel.unlockPrivateSpace()) {
                                    onShowMessage(privateSpaceActionFailedMsg)
                                }
                            },
                        )
                    }
                }
            }
        } else {
            val showAlphabeticalMode = showAlphabetical || localFilterQuery.text.isNotBlank()
            AnimatedContent(
                targetState = showAlphabeticalMode,
                transitionSpec = {
                    if (reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (targetState) {
                        slideInHorizontally(animationSpec = AuroraMotion.snappySpring()) { it } togetherWith
                            slideOutHorizontally(animationSpec = AuroraMotion.snappySpring()) { -it }
                    } else {
                        slideInHorizontally(animationSpec = AuroraMotion.snappySpring()) { -it } togetherWith
                            slideOutHorizontally(animationSpec = AuroraMotion.snappySpring()) { it }
                    }
                },
                label = "appLibraryViewModeSwitch",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) { alphabeticalActive ->
                if (!alphabeticalActive) {
            val clusterEntries = remember(
                state.recentlyAdded,
                state.contextualRecommended,
                state.frequentlyUsed,
                state.grouped,
                state.settings.contextualRecommendationsEnabled,
                state.hasWorkProfile,
                selectedProfileTab,
            ) {
                buildList<Pair<ClusterKey, List<AppEntry>>> {
                    val recentFiltered = state.recentlyAdded.filter(profileFilter)
                    if (recentFiltered.isNotEmpty()) {
                        add(ClusterKey.RecentlyAdded to recentFiltered)
                    }
                    val recommendedFiltered = state.contextualRecommended.filter(profileFilter)
                    if (state.settings.contextualRecommendationsEnabled && recommendedFiltered.isNotEmpty()) {
                        add(ClusterKey.Recommended to recommendedFiltered)
                    } else {
                        val frequentFiltered = state.frequentlyUsed.filter(profileFilter)
                        if (frequentFiltered.isNotEmpty()) {
                            add(ClusterKey.FrequentlyUsed to frequentFiltered)
                        }
                    }
                    for ((group, apps) in state.grouped) {
                        val groupFiltered = apps.filter(profileFilter)
                        if (groupFiltered.isNotEmpty()) {
                            add(ClusterKey.Group(group) to groupFiltered)
                        }
                    }
                }
            }

            // Share card/icon shapes, filters, and Liquid Glass brushes once across all cluster cards.
            val clusterEffectiveVisualStyle = state.settings.effectiveIconVisualStyle()
            val clusterSharedStyle = remember(
                state.settings.iconShape,
                clusterEffectiveVisualStyle,
                palette.isDark,
                palette.glassFill,
                palette.glassHairline,
                palette.accent,
                palette.outline,
                palette.surfaceVariant,
            ) {
                val cardShape = RoundedCornerShape(AuroraRadii.card)
                val miniIconShape = RoundedCornerShape(4.dp)
                val iconShape = resolveIconShape(state.settings.iconShape)
                val isMonochrome = clusterEffectiveVisualStyle == IconVisualStyle.MONOCHROME
                val isLiquidGlass = clusterEffectiveVisualStyle == IconVisualStyle.LIQUID_GLASS
                val monochromeFilter = if (isMonochrome) {
                    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                } else {
                    null
                }
                val suspendedFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.12f) })
                val glassSlotBrush = Brush.verticalGradient(
                    colors = listOf(
                        palette.glassHairline.copy(alpha = if (palette.isDark) 0.22f else 0.70f),
                        palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.12f),
                        palette.glassFill.copy(alpha = if (palette.isDark) 0.54f else 0.50f),
                    ),
                )
                val glassSlotBorderBrush = Brush.verticalGradient(
                    colors = listOf(
                        palette.glassHairline.copy(alpha = if (palette.isDark) 0.74f else 0.88f),
                        palette.accent.copy(alpha = 0.30f),
                        palette.outline.copy(alpha = if (palette.isDark) 0.30f else 0.42f),
                    ),
                )
                val glassSheenBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.24f),
                        Color.Transparent,
                        Color.Transparent,
                    ),
                )
                val slotSurfaceModifier = if (isLiquidGlass) {
                    Modifier
                        .background(glassSlotBrush)
                        .border(1.dp, glassSlotBorderBrush, iconShape)
                } else {
                    Modifier
                        .background(palette.surfaceVariant)
                        .border(
                            width = 0.75.dp,
                            color = if (palette.isDark) palette.glassHairline.copy(alpha = 0.26f) else palette.outline.copy(alpha = 0.36f),
                            shape = iconShape,
                        )
                }
                ClusterCardSharedStyle(
                    cardShape = cardShape,
                    miniIconShape = miniIconShape,
                    iconShape = iconShape,
                    isLiquidGlass = isLiquidGlass,
                    monochromeFilter = monochromeFilter,
                    suspendedFilter = suspendedFilter,
                    slotSurfaceModifier = slotSurfaceModifier,
                    glassSheenBrush = glassSheenBrush,
                )
            }

            val clusterSpacing = if (metrics.isLandscapeCompactHeight) AuroraSpacing.sm else AuroraSpacing.md
            val gridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(metrics.clusterColumns),
                contentPadding = PaddingValues(bottom = AuroraSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(clusterSpacing),
                horizontalArrangement = Arrangement.spacedBy(clusterSpacing),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(dismissImeOnUserScroll),
            ) {
                items(clusterEntries, key = { it.first.toString() }) { (clusterKey, apps) ->
                    val title = when (clusterKey) {
                        ClusterKey.RecentlyAdded -> stringResource(R.string.library_group_recently_added)
                        ClusterKey.Recommended -> stringResource(R.string.library_group_recommended)
                        ClusterKey.FrequentlyUsed -> stringResource(R.string.library_group_frequently_used)
                        is ClusterKey.Group -> localizedGroupTitle(clusterKey.group)
                    }
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        CategoryClusterCard(
                            title = title,
                            apps = apps,
                            settings = state.settings,
                            badgeCounts = badgeCounts,
                            iconLoader = viewModel.iconLoader,
                            iconOverrides = state.iconOverrides,
                            sharedStyle = clusterSharedStyle,
                            cardPaddingDp = metrics.clusterCardPaddingDp,
                            innerSpacingDp = metrics.clusterInnerSpacingDp,
                            compactTitle = metrics.isLandscapeCompactHeight,
                            onLaunchApp = safeLaunchApp,
                            onAppLongPress = { actionTargetApp = it },
                            onExpandCluster = { expandedClusterKey = clusterKey },
                            modifier = Modifier.widthIn(max = metrics.maxClusterCardWidthDp.dp),
                        )
                    }
                }

                if (showLockedPrivateSpace) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "private_space_locked_card") {
                        LockedPrivateSpaceCard(
                            onClick = {
                                if (!viewModel.unlockPrivateSpace()) {
                                    onShowMessage(privateSpaceActionFailedMsg)
                                }
                            },
                        )
                    }
                } else if (showUnlockedPrivateSpace) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "private_space_unlocked_section") {
                        UnlockedPrivateSpaceSection(
                            apps = state.privateSpaceApps,
                            settings = state.settings,
                            badgeCounts = badgeCounts,
                            iconLoader = viewModel.iconLoader,
                            iconOverrides = state.iconOverrides,
                            columns = metrics.privateSpaceColumns,
                            onLockPrivateSpace = {
                                if (!viewModel.lockPrivateSpace()) {
                                    onShowMessage(privateSpaceActionFailedMsg)
                                }
                            },
                            onLaunchApp = safeLaunchApp,
                            onAppLongPress = { actionTargetApp = it },
                        )
                    }
                }
            }
        } else {
            val effectiveAlphaSections = remember(state.alphabeticalSections, state.hasWorkProfile, selectedProfileTab) {
                state.alphabeticalSections.map { (sec, apps) -> sec to apps.filter(profileFilter) }.filter { it.second.isNotEmpty() }
            }
            val effectiveSortedApps = remember(state.sortedApps, state.hasWorkProfile, selectedProfileTab) {
                state.sortedApps.filter(profileFilter)
            }
            val showSortChips = showAlphabetical && localFilterQuery.text.isBlank()
            val useAlphaSections = localFilterQuery.text.isNotBlank() || state.sortOrder == AppLibrarySortOrder.ALPHABETICAL
            val showScrubber = showSortChips &&
                state.sortOrder == AppLibrarySortOrder.ALPHABETICAL &&
                effectiveAlphaSections.size > 1
            val sectionIndexMap = remember(effectiveAlphaSections) {
                buildAlphabeticalSectionIndexMap(effectiveAlphaSections)
            }
            val listState = rememberLazyListState()
            var activeScrubLetter by remember { mutableStateOf<String?>(null) }
            var scrubScrollJob by remember { mutableStateOf<Job?>(null) }

            LaunchedEffect(state.sortOrder, selectedProfileTab, state.filterQuery, localFilterQuery.text) {
                activeScrubLetter = null
                scrubScrollJob?.cancel()
                if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                    listState.scrollToItem(0)
                }
            }

            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(
                        if (metrics.isLandscapeCompactHeight) AuroraSpacing.xs else AuroraSpacing.sm,
                    ),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(),
                ) {
                    if (showSortChips) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            SortOrderChip(
                                label = stringResource(R.string.library_sort_az),
                                selected = state.sortOrder == AppLibrarySortOrder.ALPHABETICAL,
                                onClick = { viewModel.setSortOrder(AppLibrarySortOrder.ALPHABETICAL) },
                            )
                            SortOrderChip(
                                label = stringResource(R.string.library_sort_newest),
                                selected = state.sortOrder == AppLibrarySortOrder.NEWEST,
                                onClick = { viewModel.setSortOrder(AppLibrarySortOrder.NEWEST) },
                            )
                            SortOrderChip(
                                label = stringResource(R.string.library_sort_most_used),
                                selected = state.sortOrder == AppLibrarySortOrder.MOST_USED,
                                onClick = { viewModel.setSortOrder(AppLibrarySortOrder.MOST_USED) },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                end = if (showScrubber) 44.dp else 0.dp,
                                bottom = AuroraSpacing.xl,
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(dismissImeOnUserScroll),
                        ) {
                            if (useAlphaSections) {
                                effectiveAlphaSections.forEachIndexed { sectionIdx, (section, apps) ->
                                    item(key = "sec_$section") {
                                        Text(
                                            text = section,
                                            style = AuroraTypography.titleMedium,
                                            color = palette.accent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(
                                                start = AuroraSpacing.sm,
                                                top = if (sectionIdx == 0) AuroraSpacing.xs else AuroraSpacing.md,
                                                bottom = AuroraSpacing.xs,
                                            ),
                                        )
                                    }
                                    itemsIndexed(apps, key = { _, app -> app.key.asCompactKey() }) { appIdx, app ->
                                        AlphabeticalAppRow(
                                            app = app,
                                            settings = state.settings,
                                            badgeCount = badgeCounts[app.key.packageName] ?: 0,
                                            iconLoader = viewModel.iconLoader,
                                            overrideSpec = state.iconOverrides[app.key],
                                            showDivider = shouldShowAlphabeticalRowDivider(appIdx, apps.size),
                                            onClick = { bounds -> safeLaunchApp(app.key, bounds) },
                                            onLongClick = { actionTargetApp = app },
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(effectiveSortedApps, key = { _, app -> app.key.asCompactKey() }) { appIdx, app ->
                                    AlphabeticalAppRow(
                                        app = app,
                                        settings = state.settings,
                                        badgeCount = badgeCounts[app.key.packageName] ?: 0,
                                        iconLoader = viewModel.iconLoader,
                                        overrideSpec = state.iconOverrides[app.key],
                                        showDivider = shouldShowAlphabeticalRowDivider(appIdx, effectiveSortedApps.size),
                                        onClick = { bounds -> safeLaunchApp(app.key, bounds) },
                                        onLongClick = { actionTargetApp = app },
                                    )
                                }
                            }

                            if (showLockedPrivateSpace) {
                                item(key = "private_space_card_alpha") {
                                    LockedPrivateSpaceCard(
                                        onClick = {
                                            if (!viewModel.unlockPrivateSpace()) {
                                                onShowMessage(privateSpaceActionFailedMsg)
                                            }
                                        },
                                        modifier = Modifier.padding(top = AuroraSpacing.md),
                                    )
                                }
                            } else if (showUnlockedPrivateSpace) {
                                item(key = "private_space_header_alpha") {
                                    PrivateSpaceHeaderRow(
                                        onLockPrivateSpace = {
                                            if (!viewModel.lockPrivateSpace()) {
                                                onShowMessage(privateSpaceActionFailedMsg)
                                            }
                                        },
                                        modifier = Modifier.padding(top = AuroraSpacing.md),
                                    )
                                }
                                itemsIndexed(state.privateSpaceApps, key = { _, app -> "priv_${app.key.asCompactKey()}" }) { appIdx, app ->
                                    AlphabeticalAppRow(
                                        app = app,
                                        settings = state.settings,
                                        badgeCount = badgeCounts[app.key.packageName] ?: 0,
                                        iconLoader = viewModel.iconLoader,
                                        overrideSpec = state.iconOverrides[app.key],
                                        showDivider = shouldShowAlphabeticalRowDivider(appIdx, state.privateSpaceApps.size),
                                        onClick = { bounds -> safeLaunchApp(app.key, bounds) },
                                        onLongClick = { actionTargetApp = app },
                                    )
                                }
                            }
                        }

                        if (showScrubber) {
                            AlphabetFastScrubberRail(
                                sectionIndexMap = sectionIndexMap,
                                activeLetter = activeScrubLetter,
                                onSelectLetter = { letter ->
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    activeScrubLetter = letter
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val targetIndex = resolveScrubberScrollIndex(letter, sectionIndexMap)
                                    if (targetIndex != null) {
                                        scrubScrollJob?.cancel()
                                        scrubScrollJob = scope.launch {
                                            listState.scrollToItem(targetIndex)
                                        }
                                    }
                                },
                                onScrubEnd = { activeScrubLetter = null },
                                modifier = Modifier.align(Alignment.CenterEnd),
                            )
                        }

                        val floatingLetter = activeScrubLetter
                        if (floatingLetter != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(AuroraRadii.card))
                                    .background(palette.accent)
                                    .border(
                                        width = 1.dp,
                                        color = palette.glassHairline.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(AuroraRadii.card),
                                    ),
                            ) {
                                Text(
                                    text = floatingLetter,
                                    style = AuroraTypography.headlineMedium,
                                    color = palette.onAccent,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
                }
            }
        }
        }

        AnimatedVisibility(
            visible = isClusterExpanded,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
        ) {
            DisposableEffect(Unit) {
                onDispose { lastExpandedCluster = null }
            }
            val activeCluster = if (isClusterExpanded && expandedTitle != null) {
                expandedTitle to expandedApps
            } else {
                lastExpandedCluster
            } ?: return@AnimatedVisibility
            val (clusterTitle, clusterApps) = activeCluster
            val scrimAlphaState = transition.animateFloat(
                transitionSpec = {
                    if (reduceMotion) tween(80) else AuroraMotion.snappySpring()
                },
                label = "expandedClusterScrimAlpha",
            ) { enterExitState ->
                if (enterExitState == EnterExitState.Visible) 0.48f else 0f
            }
            val modalShape = remember { RoundedCornerShape(AuroraRadii.folder) }
            val maxExpandedHeight = (configuration.screenHeightDp * 0.54f).coerceIn(140f, 440f).dp
            val expandedIconSize = if (metrics.isLandscapeCompactHeight) 44.dp else 54.dp

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val a = scrimAlphaState.value.coerceIn(0f, 1f)
                        if (a > 0.001f) {
                            drawRect(Color.Black.copy(alpha = a))
                        }
                    }
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { expandedClusterKey = null },
                    )
                    .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.lg),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier
                        .animateEnterExit(
                            enter = if (reduceMotion) {
                                fadeIn(tween(80))
                            } else {
                                scaleIn(
                                    initialScale = 0.88f,
                                    animationSpec = AuroraMotion.snappySpring(),
                                ) + fadeIn(AuroraMotion.snappySpring())
                            },
                            exit = if (reduceMotion) {
                                fadeOut(tween(80))
                            } else {
                                scaleOut(
                                    targetScale = 0.90f,
                                    animationSpec = AuroraMotion.snappySpring(),
                                ) + fadeOut(AuroraMotion.snappySpring())
                            },
                        )
                        .widthIn(max = if (metrics.expandedClusterColumns >= 6) 660.dp else 420.dp)
                        .fillMaxWidth()
                        .clip(modalShape)
                        .background(palette.surface)
                        .border(1.dp, palette.outline.copy(alpha = 0.32f), modalShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(AuroraSpacing.md),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = clusterTitle,
                            style = AuroraTypography.titleLarge,
                            color = palette.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { expandedClusterKey = null },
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
                                tint = palette.onSurface,
                            )
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(metrics.expandedClusterColumns),
                        verticalArrangement = Arrangement.spacedBy(
                            if (metrics.isLandscapeCompactHeight) AuroraSpacing.sm else AuroraSpacing.md,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxExpandedHeight),
                    ) {
                        items(clusterApps, key = { it.key.asCompactKey() }) { app ->
                            val displayLabel = state.settings.effectiveAppLabel(app)
                            val bmp = rememberAppIcon(
                                iconLoader = viewModel.iconLoader,
                                key = app.key,
                                iconPackPackage = state.settings.selectedIconPackPackage,
                                overrideSpec = state.iconOverrides[app.key],
                            )
                            val tileCoordsRef = remember(app.key) { AppLibraryRef<LayoutCoordinates?>(null) }
                            AppIconTile(
                                label = displayLabel,
                                iconBitmap = bmp,
                                iconSize = expandedIconSize,
                                showLabel = true,
                                iconShape = state.settings.iconShape,
                                monochromeEnabled = state.settings.monochromeIcons,
                                iconVisualStyle = state.settings.effectiveIconVisualStyle(),
                                isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused,
                                isLocked = app.isLocked,
                                badgeCount = badgeCounts[app.key.packageName] ?: 0,
                                profileBadge = app.profileBadge,
                                useWallpaperScrimForLabel = false,
                                onClick = {
                                    expandedClusterKey = null
                                    val tileBounds = tileCoordsRef.value
                                        ?.takeIf { it.isAttached }
                                        ?.boundsInWindow()
                                    safeLaunchApp(
                                        app.key,
                                        if (tileBounds != null && tileBounds.width > 0f && tileBounds.height > 0f) {
                                            AndroidRect(
                                                tileBounds.left.toInt(),
                                                tileBounds.top.toInt(),
                                                tileBounds.right.toInt(),
                                                tileBounds.bottom.toInt(),
                                            )
                                        } else {
                                            null
                                        },
                                    )
                                },
                                onLongClick = { actionTargetApp = app },
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    tileCoordsRef.value = coords
                                },
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TextButton(onClick = { expandedClusterKey = null }) {
                            Text(
                                text = stringResource(R.string.action_close),
                                color = palette.accent,
                            )
                        }
                    }
                }
            }
        }
    }

    val currentActionApp = actionTargetApp
    if (currentActionApp != null) {
        val currentActionDisplayLabel = state.settings.effectiveAppLabel(currentActionApp)
        val isPrivateActionApp = currentActionApp.profileBadge == ProfileBadge.PRIVATE
        AlertDialog(
            onDismissRequest = { actionTargetApp = null },
            title = {
                Text(
                    text = currentActionDisplayLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    if (!isPrivateActionApp) {
                        ActionSheetRow(stringResource(R.string.quick_action_add_to_home)) {
                            val target = currentActionApp
                            actionTargetApp = null
                            if (state.settings.desktopLocked) {
                                onShowMessage(lockedMsg)
                            } else {
                                pageSelectTargetApp = target
                            }
                        }
                    }
                    ActionSheetRow(stringResource(R.string.quick_action_rename_app)) {
                        val target = currentActionApp
                        actionTargetApp = null
                        renameTargetApp = target
                    }
                    if (!isPrivateActionApp) {
                        ActionSheetRow(stringResource(R.string.quick_action_category_override)) {
                            actionTargetApp = null
                            categoryPickerTarget = currentActionApp
                        }
                    }
                    ActionSheetRow(stringResource(R.string.quick_action_change_icon)) {
                        val target = currentActionApp
                        actionTargetApp = null
                        iconOverrideTargetApp = target
                    }
                    val shareMessage = stringResource(
                        R.string.share_app_message,
                        currentActionDisplayLabel,
                        currentActionApp.key.packageName,
                    )
                    ActionSheetRow(stringResource(R.string.quick_action_share_app)) {
                        val target = currentActionApp
                        actionTargetApp = null
                        viewModel.shareApp(target, shareMessage)
                    }
                    ActionSheetRow(
                        if (currentActionApp.isLocked) {
                            stringResource(R.string.quick_action_unlock_app)
                        } else {
                            stringResource(R.string.quick_action_lock_app)
                        },
                    ) {
                        val target = currentActionApp
                        actionTargetApp = null
                        if (target.isLocked) {
                            val activity = context.findFragmentActivity()
                            if (activity != null && viewModel.biometricAuthGateway.isAuthenticationAvailable()) {
                                scope.launch {
                                    val authenticated = viewModel.biometricAuthGateway.authenticate(
                                        activity = activity,
                                        title = unlockSettingsTitle,
                                        subtitle = unlockSettingsSubtitle,
                                    )
                                    if (authenticated) {
                                        viewModel.setAppLocked(target.key, false)
                                    }
                                }
                            } else {
                                viewModel.setAppLocked(target.key, false)
                            }
                        } else {
                            if (!viewModel.setAppLocked(target.key, true)) {
                                onShowMessage(biometricUnavailableLockMsg)
                            }
                        }
                    }
                    if (!isPrivateActionApp) {
                        ActionSheetRow(stringResource(R.string.quick_action_hide_app)) {
                            viewModel.setAppHidden(currentActionApp.key, true)
                            actionTargetApp = null
                        }
                    }
                    ActionSheetRow(stringResource(R.string.quick_action_app_info)) {
                        viewModel.openAppInfo(currentActionApp.key)
                        actionTargetApp = null
                    }
                    if (!currentActionApp.isSystemApp) {
                        ActionSheetRow(
                            label = stringResource(R.string.quick_action_uninstall),
                            textColor = palette.error,
                        ) {
                            val target = currentActionApp
                            actionTargetApp = null
                            uninstallConfirmTarget = target
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTargetApp = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val currentRenameApp = renameTargetApp
    if (currentRenameApp != null) {
        RenameAppDialog(
            originalLabel = currentRenameApp.label,
            currentCustomLabel = state.settings.customAppLabels[currentRenameApp.key.asCompactKey()],
            onDismiss = { renameTargetApp = null },
            onSave = { newLabel ->
                renameTargetApp = null
                viewModel.setCustomAppLabel(currentRenameApp.key, newLabel)
                onShowMessage(renameUpdatedMsg)
            },
            onReset = {
                renameTargetApp = null
                viewModel.setCustomAppLabel(currentRenameApp.key, null)
                onShowMessage(renameResetMsg)
            },
        )
    }

    val currentIconOverrideApp = iconOverrideTargetApp
    if (currentIconOverrideApp != null) {
        IconOverridePickerDialog(
            appLabel = state.settings.effectiveAppLabel(currentIconOverrideApp),
            activeIconPackPackage = state.settings.selectedIconPackPackage,
            hasOverride = state.iconOverrides.containsKey(currentIconOverrideApp.key),
            onDismiss = { iconOverrideTargetApp = null },
            onPickPhoto = {
                pendingPhotoPickTarget = currentIconOverrideApp.key
                iconOverrideTargetApp = null
                runCatching {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
            },
            onLoadPackDrawables = { pack ->
                viewModel.iconPackGateway.listDrawablesInPack(pack)
            },
            onLoadPackDrawablePreview = { pack, drawableName ->
                viewModel.iconLoader.loadPackDrawablePreview(pack, drawableName)
            },
            onSelectPackDrawable = { pack, drawableName ->
                iconOverrideTargetApp = null
                viewModel.setIconOverride(
                    IconOverrideSpec(
                        component = currentIconOverrideApp.key,
                        iconPackPackage = pack,
                        drawableName = drawableName,
                    ),
                )
                onShowMessage(iconUpdatedMsg)
            },
            onResetDefault = {
                iconOverrideTargetApp = null
                viewModel.clearIconOverride(currentIconOverrideApp.key)
                onShowMessage(iconResetMsg)
            },
            onOpenIconSettings = onOpenIconSettings?.let { openSettings ->
                {
                    iconOverrideTargetApp = null
                    if (dismissModalCleanly != null) {
                        dismissModalCleanly()
                    } else {
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }
                    openSettings()
                }
            },
        )
    }

    // Filter obscured touches on destructive confirmation.
    val hostView = LocalView.current
    val confirmingUninstall = uninstallConfirmTarget
    DisposableEffect(confirmingUninstall != null) {
        val prev = hostView.filterTouchesWhenObscured
        if (confirmingUninstall != null) hostView.filterTouchesWhenObscured = true
        onDispose { hostView.filterTouchesWhenObscured = prev }
    }
    if (confirmingUninstall != null) {
        AlertDialog(
            onDismissRequest = { uninstallConfirmTarget = null },
            title = {
                val dialogView = LocalView.current
                DisposableEffect(dialogView) {
                    val prev = dialogView.filterTouchesWhenObscured
                    dialogView.filterTouchesWhenObscured = true
                    onDispose { dialogView.filterTouchesWhenObscured = prev }
                }
                Text(
                    text = stringResource(
                        R.string.quick_action_uninstall_confirm_title,
                        state.settings.effectiveAppLabel(confirmingUninstall),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Text(stringResource(R.string.quick_action_uninstall_confirm_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val key = confirmingUninstall.key
                        uninstallConfirmTarget = null
                        viewModel.uninstallApp(key)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.quick_action_uninstall),
                        color = palette.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { uninstallConfirmTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val selectingApp = pageSelectTargetApp
    if (selectingApp != null && selectingApp.profileBadge != ProfileBadge.PRIVATE) {
        SelectHomePageDialog(
            selectingApp = selectingApp,
            viewModel = viewModel,
            hiddenPageIds = state.settings.hiddenPageIds,
            desktopLocked = state.settings.desktopLocked,
            isTabletViewport = isTabletViewport,
            addedMsg = addedMsg,
            fullMsg = fullMsg,
            lockedMsg = lockedMsg,
            onShowMessage = onShowMessage,
            onDismiss = { pageSelectTargetApp = null },
        )
    }

    val currentCatApp = categoryPickerTarget
    if (currentCatApp != null && currentCatApp.profileBadge != ProfileBadge.PRIVATE) {
        AlertDialog(
            onDismissRequest = { categoryPickerTarget = null },
            title = {
                Text(
                    text = stringResource(
                        R.string.library_category_picker_title,
                        state.settings.effectiveAppLabel(currentCatApp),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                LazyColumn {
                    item(key = "auto") {
                        ActionSheetRow(stringResource(R.string.library_category_auto)) {
                            viewModel.setCategoryOverride(currentCatApp.key, null)
                            categoryPickerTarget = null
                        }
                    }
                    items(LibraryGroup.entries, key = { it.name }) { grp ->
                        ActionSheetRow(localizedGroupTitle(grp)) {
                            viewModel.setCategoryOverride(currentCatApp.key, grp)
                            categoryPickerTarget = null
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { categoryPickerTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SelectHomePageDialog(
    selectingApp: AppEntry,
    viewModel: AppLibraryViewModel,
    hiddenPageIds: Set<Long>,
    desktopLocked: Boolean,
    isTabletViewport: Boolean,
    addedMsg: String,
    fullMsg: String,
    lockedMsg: String,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val workspacePages by viewModel.workspacePages.collectAsStateWithLifecycle()
    val visiblePages = remember(workspacePages, hiddenPageIds) {
        workspacePages.filter { it.id.value !in hiddenPageIds }.ifEmpty { workspacePages }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.library_select_page_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                visiblePages.forEachIndexed { idx, page ->
                    ActionSheetRow(
                        label = stringResource(R.string.library_select_page_item, idx + 1),
                    ) {
                        onDismiss()
                        if (desktopLocked) {
                            onShowMessage(lockedMsg)
                        } else {
                            viewModel.addAppToSpecificPage(selectingApp, page.id, isTabletViewport) { ok ->
                                onShowMessage(if (ok) addedMsg else fullMsg)
                            }
                        }
                    }
                }
                ActionSheetRow(
                    label = stringResource(R.string.library_select_page_new),
                ) {
                    onDismiss()
                    if (desktopLocked) {
                        onShowMessage(lockedMsg)
                    } else {
                        viewModel.addAppToNewPage(selectingApp, isTabletViewport) { ok ->
                            onShowMessage(if (ok) addedMsg else fullMsg)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun LockedPrivateSpaceCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(cardShape)
            .background(palette.surfaceVariant)
            .border(1.dp, palette.outline.copy(alpha = 0.25f), cardShape)
            .auroraFocusRing(cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(AuroraSpacing.md),
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = palette.accent,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.private_space_locked_title),
                style = AuroraTypography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.private_space_locked_desc),
                style = AuroraTypography.bodyMedium,
                color = palette.onSurfaceSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PrivateSpaceHeaderRow(
    onLockPrivateSpace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.private_space_section_title),
            style = AuroraTypography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onLockPrivateSpace,
            modifier = Modifier
                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
        ) {
            Text(
                text = stringResource(R.string.private_space_lock_cta),
                style = AuroraTypography.labelMedium,
                color = palette.accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UnlockedPrivateSpaceSection(
    apps: List<AppEntry>,
    settings: LauncherSettings,
    badgeCounts: Map<String, Int>,
    iconLoader: IconCacheAndLoader,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    columns: Int,
    onLockPrivateSpace: () -> Unit,
    onLaunchApp: (ComponentKey, AndroidRect?) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    Column(
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.outline.copy(alpha = 0.25f), cardShape)
            .padding(AuroraSpacing.md),
    ) {
        PrivateSpaceHeaderRow(onLockPrivateSpace = onLockPrivateSpace)

        val rows = remember(apps, columns) { apps.chunked(columns.coerceAtLeast(1)) }
        rows.forEach { rowApps ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowApps.forEach { app ->
                    val displayLabel = settings.effectiveAppLabel(app)
                    val bmp = rememberAppIcon(
                        iconLoader = iconLoader,
                        key = app.key,
                        iconPackPackage = settings.selectedIconPackPackage,
                        overrideSpec = iconOverrides[app.key],
                    )
                    val tileCoordsRef = remember(app.key) { AppLibraryRef<LayoutCoordinates?>(null) }
                    AppIconTile(
                        label = displayLabel,
                        iconBitmap = bmp,
                        iconSize = 52.dp,
                        showLabel = true,
                        iconShape = settings.iconShape,
                        monochromeEnabled = settings.monochromeIcons,
                        iconVisualStyle = settings.effectiveIconVisualStyle(),
                        isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused,
                        isLocked = app.isLocked,
                        badgeCount = badgeCounts[app.key.packageName] ?: 0,
                        profileBadge = app.profileBadge,
                        useWallpaperScrimForLabel = false,
                        onClick = {
                            val tileBounds = tileCoordsRef.value
                                ?.takeIf { it.isAttached }
                                ?.boundsInWindow()
                            onLaunchApp(
                                app.key,
                                if (tileBounds != null && tileBounds.width > 0f && tileBounds.height > 0f) {
                                    AndroidRect(
                                        tileBounds.left.toInt(),
                                        tileBounds.top.toInt(),
                                        tileBounds.right.toInt(),
                                        tileBounds.bottom.toInt(),
                                    )
                                } else {
                                    null
                                },
                            )
                        },
                        onLongClick = { onAppLongPress(app) },
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned { coords ->
                                tileCoordsRef.value = coords
                            },
                    )
                }
                repeat((columns - rowApps.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LibraryModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val shape = remember { RoundedCornerShape(AuroraRadii.input) }
    val minSize = if (compact) 44.dp else AuroraSpacing.minTouchTarget
    val containerColor by animateColorAsState(
        targetValue = if (selected) palette.surface else palette.surfaceVariant,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "libraryTabContainerColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.onSurfaceSecondary,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "libraryTabLabelColor",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(
                minWidth = minSize,
                minHeight = minSize,
            )
            .clip(shape)
            .background(containerColor)
            .auroraFocusRing(shape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
    ) {
        Text(
            text = label,
            style = AuroraTypography.labelMedium,
            color = labelColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SortOrderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val chipShape = remember { RoundedCornerShape(AuroraRadii.input) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clip(chipShape)
            .background(if (selected) palette.accent else palette.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.outline.copy(alpha = 0.35f),
                shape = chipShape,
            )
            .auroraFocusRing(chipShape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs),
    ) {
        Text(
            text = label,
            style = AuroraTypography.labelMedium,
            color = if (selected) palette.onAccent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AlphabetFastScrubberRail(
    sectionIndexMap: Map<String, Int>,
    activeLetter: String?,
    onSelectLetter: (String) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val scrubberCd = stringResource(R.string.library_scrubber_cd)
    val railShape = remember { RoundedCornerShape(AuroraRadii.input) }
    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = modifier
            .fillMaxHeight()
            .width(44.dp)
            .padding(vertical = AuroraSpacing.xs),
    ) {
        val maxHeightDp = maxHeight.value.toInt().coerceAtLeast(120)
        val fontScale = LocalDensity.current.fontScale
        val displayedLetters = remember(maxHeightDp, sectionIndexMap.keys, fontScale) {
            selectDisplayedScrubberLetters(
                maxHeightDp = maxHeightDp,
                populatedLetters = sectionIndexMap.keys,
                fontScale = fontScale,
            )
        }
        val latestOnSelect by rememberUpdatedState(onSelectLetter)
        val latestOnEnd by rememberUpdatedState(onScrubEnd)
        val populatedOrderedLetters = remember(sectionIndexMap.keys) {
            ALPHABET_SCRUBBER_LETTERS.filter { it in sectionIndexMap }
        }
        var focusedLetterIdx by remember(populatedOrderedLetters) { mutableIntStateOf(0) }
        val scrubberAccessibilityActions = remember(populatedOrderedLetters) {
            populatedOrderedLetters.map { letter ->
                CustomAccessibilityAction(label = letter) {
                    latestOnSelect(letter)
                    latestOnEnd()
                    true
                }
            }
        }

        DisposableEffect(Unit) {
            onDispose { latestOnEnd() }
        }

        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .fillMaxSize()
                .auroraFocusRing(railShape)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (populatedOrderedLetters.isEmpty()) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.DirectionDown -> {
                            if (ev.type == KeyEventType.KeyDown && focusedLetterIdx < populatedOrderedLetters.lastIndex) {
                                focusedLetterIdx += 1
                                latestOnSelect(populatedOrderedLetters[focusedLetterIdx])
                                latestOnEnd()
                                true
                            } else {
                                false
                            }
                        }
                        Key.DirectionUp -> {
                            if (ev.type == KeyEventType.KeyDown && focusedLetterIdx > 0) {
                                focusedLetterIdx -= 1
                                latestOnSelect(populatedOrderedLetters[focusedLetterIdx])
                                latestOnEnd()
                                true
                            } else {
                                false
                            }
                        }
                        Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                            if (ev.type == KeyEventType.KeyUp) {
                                val target = populatedOrderedLetters[focusedLetterIdx.coerceIn(0, populatedOrderedLetters.lastIndex)]
                                latestOnSelect(target)
                                latestOnEnd()
                            }
                            true
                        }
                        else -> false
                    }
                }
                .semantics {
                    contentDescription = scrubberCd
                    if (scrubberAccessibilityActions.isNotEmpty()) {
                        customActions = scrubberAccessibilityActions
                    }
                }
                .pointerInput(displayedLetters, sectionIndexMap) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val insetPx = 4.dp.toPx()
                        val effectiveHeight = (size.height - insetPx * 2f).coerceAtLeast(1f)
                        var lastLetter: String? = null
                        fun dispatchY(y: Float) {
                            if (displayedLetters.isEmpty()) return
                            val fraction = ((y - insetPx) / effectiveHeight).coerceIn(0f, 0.9999f)
                            val idx = (fraction * displayedLetters.size).toInt()
                                .coerceIn(0, displayedLetters.lastIndex)
                            val letter = displayedLetters[idx]
                            if (letter != lastLetter) {
                                lastLetter = letter
                                latestOnSelect(letter)
                            }
                        }
                        try {
                            dispatchY(down.position.y)
                            var pointerId = down.id
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                pointerId = change.id
                                change.consume()
                                dispatchY(change.position.y)
                            }
                        } finally {
                            latestOnEnd()
                        }
                    }
                },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(24.dp)
                    .clip(railShape)
                    .background(palette.surfaceVariant.copy(alpha = 0.85f))
                    .border(0.75.dp, palette.outline.copy(alpha = 0.25f), railShape)
                    .padding(vertical = 4.dp),
            ) {
                displayedLetters.forEach { letter ->
                    val isActive = letter == activeLetter
                    val isPopulated = sectionIndexMap.containsKey(letter)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        Text(
                            text = letter,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = (if (displayedLetters.size > 20) 9.5f else (10.5f / fontScale.coerceAtLeast(1f)).coerceAtLeast(8.5f)).sp,
                                lineHeight = (if (displayedLetters.size > 20) 10.5f else (12f / fontScale.coerceAtLeast(1f)).coerceAtLeast(9.5f)).sp,
                            ),
                            color = when {
                                isActive -> palette.accent
                                isPopulated -> palette.onSurface
                                else -> palette.onSurfaceSecondary
                            },
                            fontWeight = if (isActive || isPopulated) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

internal fun shouldCenterCompactCategoryCluster(appCount: Int): Boolean = appCount in 1..2

internal fun shouldDismissModalPullDown(
    dragOffsetPx: Float,
    thresholdPx: Float,
): Boolean = dragOffsetPx >= thresholdPx

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryClusterAppTile(
    app: AppEntry,
    settings: LauncherSettings,
    badgeCounts: Map<String, Int>,
    iconLoader: IconCacheAndLoader,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    iconShape: androidx.compose.ui.graphics.Shape,
    maxIconSlotDp: androidx.compose.ui.unit.Dp,
    isLiquidGlass: Boolean,
    monochromeFilter: ColorFilter?,
    suspendedFilter: ColorFilter,
    slotSurfaceModifier: Modifier,
    glassSheenBrush: Brush,
    onLaunchApp: (ComponentKey, AndroidRect?) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val displayLabel = settings.effectiveAppLabel(app)
    val bmp = rememberAppIcon(
        iconLoader = iconLoader,
        key = app.key,
        iconPackPackage = settings.selectedIconPackPackage,
        overrideSpec = iconOverrides[app.key],
    )
    val isPaused = app.isSuspended || app.isQuietModePaused
    val badgeCount = badgeCounts[app.key.packageName] ?: 0
    val iconFilter = when {
        isPaused -> suspendedFilter
        else -> monochromeFilter
    }
    val workCd = if (app.profileBadge == ProfileBadge.WORK) stringResource(R.string.a11y_badge_work) else null
    val cloneCd = if (app.profileBadge == ProfileBadge.CLONE) stringResource(R.string.a11y_badge_clone) else null
    val lockedCd = if (app.isLocked) stringResource(R.string.a11y_badge_locked) else null
    val suspendedCd = if (isPaused) stringResource(R.string.a11y_badge_suspended) else null
    val unreadCd = if (badgeCount > 0) stringResource(R.string.a11y_badge_unread, badgeCount) else null
    val tileCd = remember(
        displayLabel,
        workCd,
        cloneCd,
        lockedCd,
        suspendedCd,
        unreadCd,
    ) {
        if (workCd == null && cloneCd == null && lockedCd == null && suspendedCd == null && unreadCd == null) {
            displayLabel
        } else {
            buildString {
                append(displayLabel)
                if (workCd != null) append(", ").append(workCd)
                if (cloneCd != null) append(", ").append(cloneCd)
                if (lockedCd != null) append(", ").append(lockedCd)
                if (suspendedCd != null) append(", ").append(suspendedCd)
                if (unreadCd != null) append(", ").append(unreadCd)
            }
        }
    }
    val tileCoordsRef = remember(app.key) { AppLibraryRef<LayoutCoordinates?>(null) }
    Box(
        modifier = modifier
            .sizeIn(maxWidth = maxIconSlotDp, maxHeight = maxIconSlotDp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .onGloballyPositioned { coords ->
                tileCoordsRef.value = coords
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(iconShape)
                .then(slotSurfaceModifier)
                .auroraFocusRing(iconShape)
                .semantics { contentDescription = tileCd }
                .alpha(if (isPaused) 0.58f else 1f)
                .combinedClickable(
                    onClick = {
                        val tileBounds = tileCoordsRef.value
                            ?.takeIf { it.isAttached }
                            ?.boundsInWindow()
                        onLaunchApp(
                            app.key,
                            if (tileBounds != null && tileBounds.width > 0f && tileBounds.height > 0f) {
                                AndroidRect(
                                    tileBounds.left.toInt(),
                                    tileBounds.top.toInt(),
                                    tileBounds.right.toInt(),
                                    tileBounds.bottom.toInt(),
                                )
                            } else {
                                null
                            },
                        )
                    },
                    onLongClick = { onAppLongPress(app) },
                )
                .padding(if (isLiquidGlass) 3.dp else 0.dp),
        ) {
            if (bmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(iconShape),
                ) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = iconFilter,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isLiquidGlass) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(glassSheenBrush),
                        )
                    }
                }
            } else {
                Text(
                    text = displayLabel.take(1).uppercase(),
                    style = AuroraTypography.titleMedium,
                    color = palette.accent,
                )
            }
        }

        if (badgeCount > 0) {
            val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(palette.badgeRed)
                    .border(1.dp, Color.White, CircleShape)
                    .padding(horizontal = 3.dp),
            ) {
                Text(
                    text = badgeText,
                    style = AuroraTypography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        val hasProfileBadge = app.profileBadge == ProfileBadge.WORK || app.profileBadge == ProfileBadge.CLONE
        if (app.isLocked) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.outline, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
        if (hasProfileBadge) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(if (app.isLocked) Alignment.BottomStart else Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.outline, CircleShape),
            ) {
                if (app.profileBadge == ProfileBadge.WORK) {
                    Icon(
                        imageVector = Icons.Outlined.WorkOutline,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(10.dp),
                    )
                } else {
                    Text(
                        text = "2",
                        style = AuroraTypography.labelSmall,
                        color = palette.accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryClusterCard(
    title: String,
    apps: List<AppEntry>,
    settings: LauncherSettings,
    badgeCounts: Map<String, Int>,
    iconLoader: IconCacheAndLoader,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    sharedStyle: ClusterCardSharedStyle,
    cardPaddingDp: Int,
    innerSpacingDp: Int,
    compactTitle: Boolean,
    onLaunchApp: (ComponentKey, AndroidRect?) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onExpandCluster: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val cardShape = sharedStyle.cardShape
    val miniIconShape = sharedStyle.miniIconShape
    val iconShape = sharedStyle.iconShape
    val showMiniQuadrant = apps.size > 4
    val centerCompactCluster = shouldCenterCompactCategoryCluster(apps.size)
    val overflowCd = if (showMiniQuadrant) stringResource(R.string.a11y_folder_overflow_cd, title) else ""
    val categoryCountCd = stringResource(R.string.library_category_count_cd, title, apps.size)
    val innerSpacing = innerSpacingDp.dp
    val maxIconSlotDp = if (compactTitle) 56.dp else 64.dp
    val previewMaxSide = maxIconSlotDp * 2 + innerSpacing
    val isLiquidGlass = sharedStyle.isLiquidGlass
    val monochromeFilter = sharedStyle.monochromeFilter
    val suspendedFilter = sharedStyle.suspendedFilter
    val glassSheenBrush = sharedStyle.glassSheenBrush
    val slotSurfaceModifier = sharedStyle.slotSurfaceModifier

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(innerSpacing),
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.outline.copy(alpha = 0.25f), cardShape)
            .auroraFocusRing(cardShape)
            .clickable(onClick = onExpandCluster)
            .padding(
                horizontal = if (compactTitle) 4.dp else cardPaddingDp.dp,
                vertical = cardPaddingDp.dp,
            ),
    ) {
        if (centerCompactCluster) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .sizeIn(maxWidth = previewMaxSide)
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                if (apps.size == 1) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth(0.54f),
                    ) {
                        CategoryClusterAppTile(
                            app = apps[0],
                            settings = settings,
                            badgeCounts = badgeCounts,
                            iconLoader = iconLoader,
                            iconOverrides = iconOverrides,
                            iconShape = iconShape,
                            maxIconSlotDp = maxIconSlotDp,
                            isLiquidGlass = isLiquidGlass,
                            monochromeFilter = monochromeFilter,
                            suspendedFilter = suspendedFilter,
                            slotSurfaceModifier = slotSurfaceModifier,
                            glassSheenBrush = glassSheenBrush,
                            onLaunchApp = onLaunchApp,
                            onAppLongPress = onAppLongPress,
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(innerSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        apps.take(2).forEach { app ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.weight(1f),
                            ) {
                                CategoryClusterAppTile(
                                    app = app,
                                    settings = settings,
                                    badgeCounts = badgeCounts,
                                    iconLoader = iconLoader,
                                    iconOverrides = iconOverrides,
                                    iconShape = iconShape,
                                    maxIconSlotDp = maxIconSlotDp,
                                    isLiquidGlass = isLiquidGlass,
                                    monochromeFilter = monochromeFilter,
                                    suspendedFilter = suspendedFilter,
                                    slotSurfaceModifier = slotSurfaceModifier,
                                    glassSheenBrush = glassSheenBrush,
                                    onLaunchApp = onLaunchApp,
                                    onAppLongPress = onAppLongPress,
                                )
                            }
                        }
                    }
                }
            }
        } else if (apps.size == 3) {
            Column(
                verticalArrangement = Arrangement.spacedBy(innerSpacing, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .sizeIn(maxWidth = previewMaxSide)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(horizontal = if (compactTitle) (cardPaddingDp - 4).coerceAtLeast(0).dp else 0.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(innerSpacing),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    apps.take(2).forEach { app ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.weight(1f),
                        ) {
                            CategoryClusterAppTile(
                                app = app,
                                settings = settings,
                                badgeCounts = badgeCounts,
                                iconLoader = iconLoader,
                                iconOverrides = iconOverrides,
                                iconShape = iconShape,
                                maxIconSlotDp = maxIconSlotDp,
                                isLiquidGlass = isLiquidGlass,
                                monochromeFilter = monochromeFilter,
                                suspendedFilter = suspendedFilter,
                                slotSurfaceModifier = slotSurfaceModifier,
                                glassSheenBrush = glassSheenBrush,
                                onLaunchApp = onLaunchApp,
                                onAppLongPress = onAppLongPress,
                            )
                        }
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(0.5f),
                ) {
                    CategoryClusterAppTile(
                        app = apps[2],
                        settings = settings,
                        badgeCounts = badgeCounts,
                        iconLoader = iconLoader,
                        iconOverrides = iconOverrides,
                        iconShape = iconShape,
                        maxIconSlotDp = maxIconSlotDp,
                        isLiquidGlass = isLiquidGlass,
                        monochromeFilter = monochromeFilter,
                        suspendedFilter = suspendedFilter,
                        slotSurfaceModifier = slotSurfaceModifier,
                        glassSheenBrush = glassSheenBrush,
                        onLaunchApp = onLaunchApp,
                        onAppLongPress = onAppLongPress,
                    )
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(innerSpacing),
                modifier = Modifier
                    .sizeIn(maxWidth = previewMaxSide)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(horizontal = if (compactTitle) (cardPaddingDp - 4).coerceAtLeast(0).dp else 0.dp),
            ) {
                for (row in 0 until 2) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(innerSpacing),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        for (col in 0 until 2) {
                            val slotIndex = row * 2 + col
                            if (slotIndex == 3 && showMiniQuadrant) {
                                val overflowApps = apps.drop(3).take(4)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .sizeIn(maxWidth = maxIconSlotDp, maxHeight = maxIconSlotDp)
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(iconShape)
                                            .then(slotSurfaceModifier)
                                            .auroraFocusRing(iconShape)
                                            .semantics { contentDescription = overflowCd }
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = overflowCd,
                                                onClick = onExpandCluster,
                                            )
                                            .padding(if (compactTitle) 4.dp else 6.dp),
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            for (mr in 0 until 2) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth(),
                                                ) {
                                                    for (mc in 0 until 2) {
                                                        val oa = overflowApps.getOrNull(mr * 2 + mc)
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .aspectRatio(1f)
                                                                .clip(miniIconShape),
                                                        ) {
                                                            if (oa != null) {
                                                                val bmp = rememberAppIcon(
                                                                    iconLoader = iconLoader,
                                                                    key = oa.key,
                                                                    iconPackPackage = settings.selectedIconPackPackage,
                                                                    overrideSpec = iconOverrides[oa.key],
                                                                    sizePx = IconCacheAndLoader.MINI_ICON_SIZE_PX,
                                                                )
                                                                val isPaused = oa.isSuspended || oa.isQuietModePaused
                                                                val filter = when {
                                                                    isPaused -> suspendedFilter
                                                                    else -> monochromeFilter
                                                                }
                                                                if (bmp != null) {
                                                                    Image(
                                                                        bitmap = bmp,
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        colorFilter = filter,
                                                                        filterQuality = FilterQuality.High,
                                                                        alpha = if (isPaused) 0.58f else 1f,
                                                                        modifier = Modifier.fillMaxSize(),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                val app = apps.getOrNull(slotIndex)
                                if (app != null) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        CategoryClusterAppTile(
                                            app = app,
                                            settings = settings,
                                            badgeCounts = badgeCounts,
                                            iconLoader = iconLoader,
                                            iconOverrides = iconOverrides,
                                            iconShape = iconShape,
                                            maxIconSlotDp = maxIconSlotDp,
                                            isLiquidGlass = isLiquidGlass,
                                            monochromeFilter = monochromeFilter,
                                            suspendedFilter = suspendedFilter,
                                            slotSurfaceModifier = slotSurfaceModifier,
                                            glassSheenBrush = glassSheenBrush,
                                            onLaunchApp = onLaunchApp,
                                            onAppLongPress = onAppLongPress,
                                        )
                                    }
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Spacer(
                                            modifier = Modifier
                                                .sizeIn(maxWidth = maxIconSlotDp, maxHeight = maxIconSlotDp)
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactTitle) 4.dp else 6.dp, Alignment.CenterHorizontally),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = if (compactTitle) 22.dp else 38.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = categoryCountCd
                },
        ) {
            Text(
                text = title,
                style = if (compactTitle) AuroraTypography.labelMedium else AuroraTypography.bodyMedium,
                color = palette.onSurface,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = if (compactTitle) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 22.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant)
                    .border(
                        width = 0.75.dp,
                        color = palette.outline.copy(alpha = 0.28f),
                        shape = CircleShape,
                    )
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = apps.size.toString(),
                    style = AuroraTypography.labelSmall,
                    color = palette.onSurfaceSecondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun shouldShowAlphabeticalRowDivider(
    itemIndex: Int,
    sectionSize: Int,
): Boolean = itemIndex >= 0 && itemIndex < sectionSize - 1

internal fun <T> buildAlphabeticalSectionIndexMap(
    sections: List<Pair<String, List<T>>>,
): Map<String, Int> = buildMap {
    var idx = 0
    for ((section, items) in sections) {
        put(section, idx)
        idx += 1 + items.size
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlphabeticalAppRow(
    app: AppEntry,
    settings: LauncherSettings,
    badgeCount: Int,
    iconLoader: IconCacheAndLoader,
    overrideSpec: IconOverrideSpec?,
    showDivider: Boolean,
    onClick: (AndroidRect?) -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val displayLabel = settings.effectiveAppLabel(app)
    val bmp = rememberAppIcon(
        iconLoader = iconLoader,
        key = app.key,
        iconPackPackage = settings.selectedIconPackPackage,
        overrideSpec = overrideSpec,
    )
    val rowShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val interactionSource = remember { MutableInteractionSource() }
    val rowCoordsRef = remember(app.key) { AppLibraryRef<LayoutCoordinates?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .onGloballyPositioned { coords ->
                    rowCoordsRef.value = coords
                }
                .clip(rowShape)
                .auroraFocusRing(rowShape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = {
                        val rowBounds = rowCoordsRef.value
                            ?.takeIf { it.isAttached }
                            ?.boundsInWindow()
                        onClick(
                            if (rowBounds != null && rowBounds.width > 0f && rowBounds.height > 0f) {
                                AndroidRect(
                                    rowBounds.left.toInt(),
                                    rowBounds.top.toInt(),
                                    rowBounds.right.toInt(),
                                    rowBounds.bottom.toInt(),
                                )
                            } else {
                                null
                            },
                        )
                    },
                    onLongClick = onLongClick,
                )
                .padding(horizontal = AuroraSpacing.sm, vertical = 6.dp),
        ) {
            AppIconTile(
                label = displayLabel,
                iconBitmap = bmp,
                iconSize = 44.dp,
                showLabel = false,
                iconShape = settings.iconShape,
                monochromeEnabled = settings.monochromeIcons,
                iconVisualStyle = settings.effectiveIconVisualStyle(),
                isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused,
                isLocked = app.isLocked,
                badgeCount = badgeCount,
                profileBadge = app.profileBadge,
                useWallpaperScrimForLabel = false,
                enabled = false,
                onClick = {},
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = displayLabel,
                    style = AuroraTypography.bodyLarge,
                    color = palette.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = localizedGroupTitle(app.effectiveGroup),
                    style = AuroraTypography.labelMedium,
                    color = palette.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = palette.outline.copy(alpha = 0.14f),
                modifier = Modifier.padding(start = 72.dp, end = AuroraSpacing.sm),
            )
        }
    }
}

internal fun shouldShowWorkProfilePausedBanner(
    selectedProfileTab: Int,
    isWorkProfilePaused: Boolean,
): Boolean = selectedProfileTab == 1 && isWorkProfilePaused

@Composable
private fun WorkProfilePausedBanner(
    onTurnOnWorkApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surface)
            .border(1.dp, palette.outline.copy(alpha = 0.30f), cardShape)
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
    ) {
        Icon(
            imageVector = Icons.Outlined.WorkOutline,
            contentDescription = null,
            tint = palette.accent,
        )
        Text(
            text = stringResource(R.string.library_work_paused_title),
            style = AuroraTypography.titleSmall,
            color = palette.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = onTurnOnWorkApps,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
            ),
            shape = RoundedCornerShape(AuroraRadii.input),
            modifier = Modifier
                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
        ) {
            Text(
                text = stringResource(R.string.library_work_turn_on),
                style = AuroraTypography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActionSheetRow(
    label: String,
    textColor: Color = AuroraTheme.palette.onSurface,
    onClick: () -> Unit,
) {
    val rowShape = RoundedCornerShape(AuroraRadii.input)
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(rowShape)
            .auroraFocusRing(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = AuroraSpacing.sm),
    ) {
        Text(
            text = label,
            style = AuroraTypography.bodyLarge,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun localizedGroupTitle(group: LibraryGroup): String = when (group) {
    LibraryGroup.SOCIAL -> stringResource(R.string.library_group_social)
    LibraryGroup.PRODUCTIVITY_FINANCE -> stringResource(R.string.library_group_productivity)
    LibraryGroup.ENTERTAINMENT -> stringResource(R.string.library_group_entertainment)
    LibraryGroup.PHOTO_VIDEO -> stringResource(R.string.library_group_photo_video)
    LibraryGroup.UTILITIES -> stringResource(R.string.library_group_utilities)
    LibraryGroup.GAMES -> stringResource(R.string.library_group_games)
    LibraryGroup.SHOPPING -> stringResource(R.string.library_group_shopping)
    LibraryGroup.TRAVEL -> stringResource(R.string.library_group_travel)
    LibraryGroup.OTHER -> stringResource(R.string.library_group_other)
}
