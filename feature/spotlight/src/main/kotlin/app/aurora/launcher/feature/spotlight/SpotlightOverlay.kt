package app.aurora.launcher.feature.spotlight

import android.Manifest
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.data.repository.AppCatalogRepository
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.SearchHistoryRepository
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.AppIconTile
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSearchPill
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.GlassSurface
import app.aurora.launcher.core.designsystem.IconOverridePickerDialog
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.RenameAppDialog
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.resolveIconShape
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppShortcutItem
import app.aurora.launcher.core.model.CalculationResult
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContactSearchResult
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconShapeOption
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.QuickSettingAction
import app.aurora.launcher.core.model.ShortcutSearchResult
import app.aurora.launcher.core.model.SpotlightResults
import app.aurora.launcher.core.model.SpotlightSearchEngine
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.platform.BiometricAuthGateway
import app.aurora.launcher.core.platform.ContactsAndSettingsSearchGateway
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.IconPackGateway
import app.aurora.launcher.core.platform.LauncherAppsGateway
import app.aurora.launcher.core.platform.rememberAppIcon
import app.aurora.launcher.core.platform.rememberShortcutIcon
import kotlin.math.abs
import kotlin.math.roundToInt
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private class SpotlightRef<T>(var value: T)

private const val SHORTCUTS_REFRESH_TTL_NS = 60_000_000_000L

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

internal data class SpotlightLayoutMetrics(
    val isCompactLandscape: Boolean,
    val maxSheetWidthDp: Int,
    val suggestedColumns: Int,
    val maxSuggestedIconDp: Int,
)

internal fun computeSpotlightLayoutMetrics(
    screenWidthDp: Int,
    screenHeightDp: Int,
): SpotlightLayoutMetrics {
    val isCompactLandscape = ViewportClassifier.isLandscapeCompactHeight(screenWidthDp, screenHeightDp)
    val isWideTablet = !isCompactLandscape && screenWidthDp >= 840
    return SpotlightLayoutMetrics(
        isCompactLandscape = isCompactLandscape,
        maxSheetWidthDp = when {
            isCompactLandscape -> 640
            isWideTablet -> 580
            else -> 560
        },
        suggestedColumns = if (isCompactLandscape) 6 else 4,
        maxSuggestedIconDp = if (isCompactLandscape) 44 else 64,
    )
}

internal fun shouldAnchorSpotlightBottom(
    showBottomSearchPill: Boolean,
    isCompactLandscape: Boolean,
): Boolean = showBottomSearchPill && !isCompactLandscape

internal fun resolveEffectiveSpotlightAnchorBottom(
    settingsLoaded: Boolean,
    showBottomSearchPill: Boolean,
    anchorBottomHint: Boolean,
    isCompactLandscape: Boolean,
): Boolean {
    val useBottom = if (settingsLoaded) showBottomSearchPill else anchorBottomHint
    return shouldAnchorSpotlightBottom(
        showBottomSearchPill = useBottom,
        isCompactLandscape = isCompactLandscape,
    )
}

internal fun mergeSpotlightInitialQuery(
    currentQuery: String,
    previousInitialQuery: String,
    newInitialQuery: String,
): String {
    if (newInitialQuery.isEmpty() || newInitialQuery == previousInitialQuery) {
        return currentQuery
    }
    if (currentQuery.isEmpty()) {
        return newInitialQuery
    }
    if (newInitialQuery.startsWith(currentQuery) && newInitialQuery.length > currentQuery.length) {
        return newInitialQuery
    }
    if (newInitialQuery.length == 1 && previousInitialQuery.isNotEmpty()) {
        return currentQuery + newInitialQuery
    }
    if (currentQuery.startsWith(newInitialQuery)) {
        return currentQuery
    }
    return newInitialQuery
}

internal sealed interface SpotlightEnterAction {
    data class LaunchApp(val app: AppEntry) : SpotlightEnterAction
    data class LaunchShortcut(val shortcut: AppShortcutItem) : SpotlightEnterAction
    data class CopyCalculation(val calculation: CalculationResult) : SpotlightEnterAction
    data class OpenSetting(val action: QuickSettingAction) : SpotlightEnterAction
    data class OpenContact(val contact: ContactSearchResult) : SpotlightEnterAction
    data class SearchWeb(val query: String) : SpotlightEnterAction
    data object None : SpotlightEnterAction
}

internal fun resolveSpotlightEnterAction(
    query: String,
    results: SpotlightResults,
): SpotlightEnterAction {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return SpotlightEnterAction.None
    results.matchingApps.firstOrNull()?.let { return SpotlightEnterAction.LaunchApp(it) }
    results.matchingShortcuts.firstOrNull()?.let { return SpotlightEnterAction.LaunchShortcut(it.shortcut) }
    val calc = results.calculationResult ?: SpotlightSearchEngine.evaluateCalculationOrConversion(trimmed)
    if (calc != null) return SpotlightEnterAction.CopyCalculation(calc)
    results.matchingSettings.firstOrNull()?.let { return SpotlightEnterAction.OpenSetting(it) }
    results.matchingContacts.firstOrNull()?.let { return SpotlightEnterAction.OpenContact(it) }
    return SpotlightEnterAction.SearchWeb(trimmed)
}

private fun launchWebSearch(context: Context, query: String): Boolean {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return false
    val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
        putExtra(SearchManager.QUERY, trimmed)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launchedPrimary = runCatching {
        context.startActivity(webSearchIntent)
        true
    }.getOrDefault(false)
    if (launchedPrimary) return true

    val browserUri = Uri.parse("https://www.google.com/search?q=${Uri.encode(trimmed)}")
    val browserIntent = Intent(Intent.ACTION_VIEW, browserUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(browserIntent)
        true
    }.getOrDefault(false)
}

internal fun shouldDismissSpotlightSwipeDown(
    dragOffsetPx: Float,
    thresholdPx: Float,
): Boolean = dragOffsetPx >= thresholdPx

internal fun selectBalancedRecommendationGrid(
    apps: List<AppEntry>,
    columns: Int,
): List<AppEntry> {
    if (apps.isEmpty() || columns <= 0) return emptyList()
    val twoRows = columns * 2
    return when {
        apps.size >= twoRows -> apps.take(twoRows)
        apps.size >= columns -> apps.take(columns)
        else -> apps
    }
}

internal fun formatCalculationCardSubtitle(calculation: CalculationResult): String {
    val idx = calculation.formattedDisplay.lastIndexOf(" = ")
    if (idx > 0) {
        return "${calculation.formattedDisplay.substring(0, idx)} ="
    }
    return calculation.query.trim().ifEmpty { calculation.formattedDisplay }
}

internal fun defaultQuickSettingTitle(id: String): String = when (id) {
    "wifi" -> "Wi-Fi & Internet"
    "bluetooth" -> "Bluetooth Devices"
    "display" -> "Display & Brightness"
    "sound" -> "Sound & Vibration"
    "battery" -> "Battery Usage"
    "storage" -> "Device Storage"
    "apps" -> "Installed Apps"
    "security" -> "Security & Lock Screen"
    else -> id.replaceFirstChar { it.uppercase() }
}

data class SpotlightUiState(
    val rawQuery: String = "",
    val results: SpotlightResults = SpotlightResults("", emptyList(), emptyList(), emptyList(), emptyList()),
    val recentQueries: List<String> = emptyList(),
    val settings: LauncherSettings = LauncherSettings(),
    val isContactsSupported: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    val contextualRecommended: List<AppEntry> = emptyList(),
    val settingsLoaded: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SpotlightViewModel @Inject constructor(
    private val appCatalogRepository: AppCatalogRepository,
    private val settingsRepository: LauncherSettingsRepository,
    private val searchHistoryRepository: SearchHistoryRepository,
    private val contactsAndSettingsGateway: ContactsAndSettingsSearchGateway,
    val iconLoader: IconCacheAndLoader,
    private val dispatchers: AuroraDispatchers,
    private val workspaceRepository: WorkspaceRepository,
    private val launcherAppsGateway: LauncherAppsGateway,
    val biometricAuthGateway: BiometricAuthGateway,
    val iconPackGateway: IconPackGateway,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val contactsPermFlow = MutableStateFlow(false)
    private val contactsSupportedFlow = MutableStateFlow(false)
    private val cachedShortcutsFlow = MutableStateFlow<List<ShortcutSearchResult>>(emptyList())
    @Volatile
    private var hasRefreshedShortcuts = false
    @Volatile
    private var lastShortcutsRefreshNs = 0L
    @Volatile
    private var latestCatalogApps: List<AppEntry> = emptyList()
    @Volatile
    private var latestIsPrivateSpaceLocked = false
    @Volatile
    private var latestContactSearch: Pair<String, List<ContactSearchResult>> = "" to emptyList()

    private data class ContactsPermissionSlice(
        val isSupported: Boolean,
        val hasPermission: Boolean,
    )

    private val contactsStateFlow = combine(
        contactsSupportedFlow,
        contactsPermFlow,
    ) { supported, granted ->
        ContactsPermissionSlice(isSupported = supported, hasPermission = supported && granted)
    }.distinctUntilChanged()

    private val effectivePrivateLockedFlow: Flow<Boolean> = combine(
        appCatalogRepository.isPrivateSpaceLocked,
        appCatalogRepository.profileEnvironment,
    ) { locked, env ->
        locked || env.isPrivateSpaceLocked
    }.distinctUntilChanged()

    private val effectiveCatalogFlow: Flow<List<AppEntry>> = combine(
        appCatalogRepository.allApps,
        effectivePrivateLockedFlow,
    ) { apps, isPrivateLocked ->
        if (isPrivateLocked) {
            apps.filter { it.profileBadge != ProfileBadge.PRIVATE }
        } else {
            apps
        }
    }.distinctUntilChanged()

    init {
        refreshPermissions()
        // Immediately invalidate/prune cached shortcuts when Private Space locks/unlocks or apps are removed.
        viewModelScope.launch {
            var previousPrivateLocked: Boolean? = null
            var previousVisiblePkgUsers: Set<Pair<String, Long>>? = null
            combine(
                appCatalogRepository.allApps,
                effectivePrivateLockedFlow,
            ) { apps, isPrivateLocked ->
                apps to isPrivateLocked
            }.collect { (apps, isPrivateLocked) ->
                val effectiveApps = if (isPrivateLocked) {
                    apps.filter { it.profileBadge != ProfileBadge.PRIVATE }
                } else {
                    apps
                }
                latestIsPrivateSpaceLocked = isPrivateLocked
                latestCatalogApps = effectiveApps
                val visiblePkgUsers = effectiveApps
                    .asSequence()
                    .filter { !it.isHidden }
                    .map { it.key.packageName to it.key.userSerial }
                    .toSet()

                val lockStateChanged = previousPrivateLocked != null && previousPrivateLocked != isPrivateLocked
                val prevVisiblePkgUsers = previousVisiblePkgUsers
                val removedAnyPackage = prevVisiblePkgUsers != null &&
                    (prevVisiblePkgUsers - visiblePkgUsers).isNotEmpty()
                if (lockStateChanged || removedAnyPackage) {
                    hasRefreshedShortcuts = false
                    lastShortcutsRefreshNs = 0L
                }
                val currentCached = cachedShortcutsFlow.value
                if (currentCached.isNotEmpty()) {
                    val pruned = currentCached.filter {
                        (it.shortcut.packageName to it.shortcut.userSerial) in visiblePkgUsers
                    }
                    if (pruned.size != currentCached.size) {
                        cachedShortcutsFlow.value = pruned
                        hasRefreshedShortcuts = false
                        lastShortcutsRefreshNs = 0L
                    }
                }
                previousPrivateLocked = isPrivateLocked
                previousVisiblePkgUsers = visiblePkgUsers
            }
        }
    }

    private val debouncedQuery = queryFlow
        .debounce { q -> if (q.isBlank()) 0L else 90L }
        .distinctUntilChanged()

    // Decoupled from raw keystrokes so typing does not re-sort the full catalog on every character.
    private val resolvedContextualFlow = combine(
        appCatalogRepository.allApps,
        appCatalogRepository.contextualRecommendedApps,
    ) { apps, contextualRecommended ->
        buildList {
            val seen = HashSet<ComponentKey>(8)
            for (app in contextualRecommended) {
                if (size >= 8) break
                if (!app.isHidden && app.profileBadge != ProfileBadge.PRIVATE && seen.add(app.key)) {
                    add(app)
                }
            }
            if (size < 8) {
                val fallback = apps
                    .asSequence()
                    .filter { !it.isHidden && it.profileBadge != ProfileBadge.PRIVATE && it.key !in seen }
                    .sortedWith(
                        compareByDescending<AppEntry> { it.launchCount }
                            .thenByDescending { it.lastLaunchEpochMs ?: 0L }
                            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.sortKey.ifBlank { it.label } }
                            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
                    )
                    .take(8 - size)
                for (app in fallback) {
                    if (seen.add(app.key)) {
                        add(app)
                    }
                }
            }
        }
    }.distinctUntilChanged().flowOn(dispatchers.default)

    // Local apps, shortcuts, quick settings, and math run immediately on debounced query without waiting for Contacts I/O.
    private val localSearchResultsFlow: Flow<SpotlightResults> = combine(
        debouncedQuery,
        effectiveCatalogFlow,
        settingsRepository.settings,
        cachedShortcutsFlow,
    ) { effectiveQuery, apps, settings, cachedShortcuts ->
        latestCatalogApps = apps
        val quickSettings = if (settings.includeSettingsInSearch && effectiveQuery.isNotBlank()) {
            contactsAndSettingsGateway.matchSystemSettings(effectiveQuery).map {
                QuickSettingAction(
                    id = it.id,
                    title = defaultQuickSettingTitle(it.id),
                    subtitle = it.settingsAction,
                    keywords = it.keywords,
                )
            }
        } else {
            emptyList()
        }

        SpotlightSearchEngine.search(
            query = effectiveQuery,
            apps = apps,
            quickSettings = quickSettings,
            contacts = emptyList(),
            shortcuts = cachedShortcuts,
            customLabels = settings.customAppLabels,
        )
    }.distinctUntilChanged().flowOn(dispatchers.default)

    // Contacts ContentProvider queries run in their own cancellable async flow so slow IPC never stalls local results.
    private val contactSearchResultsFlow: Flow<Pair<String, List<ContactSearchResult>>> = combine(
        debouncedQuery,
        settingsRepository.settings.map { it.includeContactsInSearch }.distinctUntilChanged(),
        contactsStateFlow,
    ) { effectiveQuery, includeContacts, contactsPerm ->
        Triple(effectiveQuery.trim(), includeContacts, contactsPerm)
    }
        .distinctUntilChanged()
        .flatMapLatest { (trimmedQuery, includeContacts, contactsPerm) ->
            flow {
                emit(trimmedQuery to emptyList())
                if (trimmedQuery.isEmpty() || !includeContacts || !contactsPerm.isSupported || !contactsPerm.hasPermission) {
                    latestContactSearch = trimmedQuery to emptyList()
                    return@flow
                }
                val rawContacts = runCatching {
                    contactsAndSettingsGateway.searchContacts(trimmedQuery)
                }.getOrDefault(emptyList())
                val normalizedQuery = SpotlightSearchEngine.normalizeText(trimmedQuery)
                val matched = rawContacts
                    .asSequence()
                    .filter { it.displayName.isNotBlank() && it.lookupUri.isNotBlank() }
                    .distinctBy { it.contactId }
                    .map {
                        ContactSearchResult(
                            id = it.contactId,
                            displayName = it.displayName,
                            lookupUri = it.lookupUri,
                        )
                    }
                    .sortedByDescending { contact ->
                        SpotlightSearchEngine.scoreMatch(normalizedQuery, contact.displayName, 0)
                    }
                    .toList()
                latestContactSearch = trimmedQuery to matched
                emit(trimmedQuery to matched)
            }
        }
        .flowOn(dispatchers.io)

    private val searchResultsFlow: Flow<SpotlightResults> = combine(
        localSearchResultsFlow,
        contactSearchResultsFlow,
    ) { localResults, (contactsQuery, contacts) ->
        val matchedContacts = if (localResults.query.isNotEmpty() && contactsQuery == localResults.query) {
            contacts
        } else {
            emptyList()
        }
        localResults.copy(matchingContacts = matchedContacts)
    }.distinctUntilChanged().flowOn(dispatchers.default)

    val uiState: StateFlow<SpotlightUiState> = combine(
        queryFlow,
        searchResultsFlow,
        resolvedContextualFlow,
        settingsRepository.settings,
        searchHistoryRepository.recentQueries,
        contactsStateFlow,
        appCatalogRepository.iconOverrides,
    ) { args: Array<Any?> ->
        val rawQuery = args[0] as String
        val searchResults = args[1] as SpotlightResults
        @Suppress("UNCHECKED_CAST")
        val resolvedContextual = args[2] as List<AppEntry>
        val settings = args[3] as LauncherSettings
        @Suppress("UNCHECKED_CAST")
        val history = args[4] as List<String>
        val contactsPerm = args[5] as ContactsPermissionSlice
        @Suppress("UNCHECKED_CAST")
        val iconOverrides = args[6] as Map<ComponentKey, IconOverrideSpec>

        SpotlightUiState(
            rawQuery = rawQuery,
            results = searchResults,
            recentQueries = if (settings.saveSearchHistory) history else emptyList(),
            settings = settings,
            isContactsSupported = contactsPerm.isSupported,
            hasContactsPermission = contactsPerm.hasPermission,
            iconOverrides = iconOverrides,
            contextualRecommended = resolvedContextual,
            settingsLoaded = true,
        )
    }.flowOn(dispatchers.default)
     .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = settingsRepository.currentSettingsOrNull()?.let {
            SpotlightUiState(settings = it, settingsLoaded = true)
        } ?: SpotlightUiState(),
    )

    fun updateQuery(newQuery: String) {
        queryFlow.value = newQuery
    }

    /**
     * Resolves results synchronously for IME Search / Enter presses that arrive before the 90ms debounce settles.
     */
    fun resolveImmediateResults(rawQuery: String): SpotlightResults {
        val trimmed = rawQuery.trim()
        val currentState = uiState.value
        if (currentState.results.query == trimmed) {
            return currentState.results
        }
        val settings = currentState.settings
        val apps = latestCatalogApps.ifEmpty {
            val cached = appCatalogRepository.cachedAppsOrNull().orEmpty()
            if (latestIsPrivateSpaceLocked) {
                cached.filter { it.profileBadge != ProfileBadge.PRIVATE }
            } else {
                cached
            }
        }
        val quickSettings = if (settings.includeSettingsInSearch && trimmed.isNotBlank()) {
            contactsAndSettingsGateway.matchSystemSettings(trimmed).map {
                QuickSettingAction(
                    id = it.id,
                    title = defaultQuickSettingTitle(it.id),
                    subtitle = it.settingsAction,
                    keywords = it.keywords,
                )
            }
        } else {
            emptyList()
        }
        val cachedContacts = latestContactSearch.let { (contactsQuery, list) ->
            if (trimmed.isNotEmpty() && contactsQuery == trimmed) list else emptyList()
        }
        return SpotlightSearchEngine.search(
            query = trimmed,
            apps = apps,
            quickSettings = quickSettings,
            contacts = cachedContacts,
            shortcuts = cachedShortcutsFlow.value,
            customLabels = settings.customAppLabels,
        )
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            val (supported, granted) = withContext(dispatchers.io) {
                val declared = contactsAndSettingsGateway.isContactsPermissionDeclaredInPackage()
                val perm = if (declared) contactsAndSettingsGateway.hasContactsPermission() else false
                declared to perm
            }
            contactsSupportedFlow.value = supported
            contactsPermFlow.value = granted
        }
    }

    fun refreshShortcuts(force: Boolean = false) {
        val nowNs = System.nanoTime()
        if (!force && hasRefreshedShortcuts && (nowNs - lastShortcutsRefreshNs) < SHORTCUTS_REFRESH_TTL_NS) {
            return
        }
        hasRefreshedShortcuts = true
        lastShortcutsRefreshNs = nowNs
        viewModelScope.launch(dispatchers.io) {
            val isPrivateLocked = effectivePrivateLockedFlow.first()
            val rawApps = appCatalogRepository.allApps.first()
            val apps = if (isPrivateLocked) {
                rawApps.filter { it.profileBadge != ProfileBadge.PRIVATE }
            } else {
                rawApps
            }
            val settings = settingsRepository.settings.first()
            val labelByPkgUser = apps.associate {
                (it.key.packageName to it.key.userSerial) to settings.effectiveAppLabel(it)
            }
            val rawShortcuts = runCatching {
                launcherAppsGateway.queryAllAppShortcuts(apps)
            }.getOrDefault(emptyList())
            val postLock = effectivePrivateLockedFlow.first()
            val postApps = appCatalogRepository.allApps.first()
            val allowedPkgUsers = postApps
                .asSequence()
                .filter { !it.isHidden && (!postLock || it.profileBadge != ProfileBadge.PRIVATE) }
                .map { it.key.packageName to it.key.userSerial }
                .toSet()
            cachedShortcutsFlow.value = rawShortcuts
                .distinctBy { Triple(it.packageName, it.userSerial, it.id) }
                .filter { (it.packageName to it.userSerial) in allowedPkgUsers }
                .map { shortcut ->
                    val appLabel = labelByPkgUser[shortcut.packageName to shortcut.userSerial]
                        ?: apps.firstOrNull { it.key.packageName == shortcut.packageName }
                            ?.let { settings.effectiveAppLabel(it) }
                        ?: shortcut.packageName
                    ShortcutSearchResult(shortcut = shortcut, appLabel = appLabel)
                }
        }
    }

    fun launchShortcut(shortcut: AppShortcutItem) {
        launcherAppsGateway.launchShortcut(
            packageName = shortcut.packageName,
            shortcutId = shortcut.id,
            userSerial = shortcut.userSerial,
        )
    }

    fun shareApp(app: AppEntry, formattedMessage: String): Boolean {
        return launcherAppsGateway.shareApp(
            app.key,
            uiState.value.settings.effectiveAppLabel(app),
            formattedMessage,
        )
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

    fun commitQueryToHistoryIfEnabled(overrideQuery: String? = null) {
        val current = (overrideQuery ?: queryFlow.value).trim()
        if (current.isEmpty() || !uiState.value.settings.saveSearchHistory) return
        viewModelScope.launch {
            searchHistoryRepository.recordQuery(current)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            searchHistoryRepository.clearHistory()
        }
    }

    fun openContact(lookupUri: String) {
        contactsAndSettingsGateway.openContact(lookupUri)
    }

    fun openSettingAction(action: String) {
        contactsAndSettingsGateway.openSystemSetting(action)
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

    fun openAppInfo(key: ComponentKey) {
        launcherAppsGateway.openAppInfo(key)
    }

    fun uninstallApp(key: ComponentKey) {
        launcherAppsGateway.requestUninstall(key)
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

    fun setAppHidden(key: ComponentKey, hidden: Boolean) {
        viewModelScope.launch {
            appCatalogRepository.setAppHidden(key, hidden)
        }
    }
}

@Composable
fun SpotlightOverlay(
    visible: Boolean,
    initialQuery: String = "",
    glassTier: GlassTier,
    badgeCounts: Map<String, Int>,
    onDismiss: () -> Unit,
    onLaunchApp: (ComponentKey) -> Unit,
    onShowMessage: (String) -> Unit = {},
    viewModel: SpotlightViewModel? = null,
    onLaunchShortcut: ((LaunchTarget) -> Unit)? = null,
    onOpenIconSettings: (() -> Unit)? = null,
    onLaunchAppWithBounds: ((ComponentKey, AndroidRect) -> Unit)? = null,
    anchorBottomHint: Boolean = false,
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        SpotlightOverlayContent(
            isVisible = visible,
            initialQuery = initialQuery,
            glassTier = glassTier,
            badgeCounts = badgeCounts,
            onDismiss = onDismiss,
            onLaunchApp = onLaunchApp,
            onShowMessage = onShowMessage,
            viewModel = viewModel ?: hiltViewModel(),
            onLaunchShortcut = onLaunchShortcut,
            onOpenIconSettings = onOpenIconSettings,
            onLaunchAppWithBounds = onLaunchAppWithBounds,
            anchorBottomHint = anchorBottomHint,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AnimatedVisibilityScope.SpotlightOverlayContent(
    isVisible: Boolean,
    initialQuery: String,
    glassTier: GlassTier,
    badgeCounts: Map<String, Int>,
    onDismiss: () -> Unit,
    onLaunchApp: (ComponentKey) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: SpotlightViewModel,
    onLaunchShortcut: ((LaunchTarget) -> Unit)?,
    onOpenIconSettings: (() -> Unit)?,
    onLaunchAppWithBounds: ((ComponentKey, AndroidRect) -> Unit)?,
    anchorBottomHint: Boolean,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val rootFocusRequester = remember { FocusRequester() }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isTablet = ViewportClassifier.isTabletViewport(
        smallestScreenWidthDp = configuration.smallestScreenWidthDp,
        screenWidthDp = configuration.screenWidthDp,
        screenHeightDp = configuration.screenHeightDp,
    )
    val spotlightLayout = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        computeSpotlightLayoutMetrics(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
    }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val addedNotice = stringResource(R.string.home_grid_added_notice)
    val fullNotice = stringResource(R.string.home_grid_full_notice)
    val lockedNotice = stringResource(R.string.home_grid_locked_notice)
    val calculationCopiedNotice = stringResource(R.string.spotlight_calculation_copied)
    val calcClipLabel = stringResource(R.string.spotlight_clipboard_calc_label)
    val iconUpdatedNotice = stringResource(R.string.icon_override_updated_notice)
    val iconResetNotice = stringResource(R.string.icon_override_reset_notice)
    val renameUpdatedNotice = stringResource(R.string.rename_app_updated_notice)
    val renameResetNotice = stringResource(R.string.rename_app_reset_notice)
    val unlockSettingsTitle = stringResource(R.string.biometric_unlock_settings_title)
    val unlockSettingsSubtitle = stringResource(R.string.biometric_unlock_settings_subtitle)
    val biometricUnavailableLockNotice = stringResource(R.string.biometric_unavailable_lock_notice)
    val anchorBottom = resolveEffectiveSpotlightAnchorBottom(
        settingsLoaded = state.settingsLoaded,
        showBottomSearchPill = state.settings.showBottomSearchPill,
        anchorBottomHint = anchorBottomHint,
        isCompactLandscape = spotlightLayout.isCompactLandscape,
    )
    val dragOffsetY = remember { Animatable(0f) }
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 72.dp.toPx() }
    // Synchronous TextFieldValue prevents IME composition glitches during async filtering.
    var localQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialQuery, TextRange(initialQuery.length)))
    }
    var lastAppliedInitialQuery by remember { mutableStateOf(initialQuery) }
    var actionTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var renameTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var iconOverrideTargetApp by remember { mutableStateOf<AppEntry?>(null) }
    var pendingPhotoPickTarget by remember { mutableStateOf<ComponentKey?>(null) }
    var uninstallConfirmTarget by remember { mutableStateOf<AppEntry?>(null) }
    var revealedRowKey by remember { mutableStateOf<ComponentKey?>(null) }

    val updateSearchQuery: (String) -> Unit = { query ->
        localQuery = TextFieldValue(
            text = query,
            selection = TextRange(query.length),
        )
        viewModel.updateQuery(query)
    }

    val dismissWithFocusClear: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        actionTargetApp = null
        renameTargetApp = null
        iconOverrideTargetApp = null
        uninstallConfirmTarget = null
        onDismiss()
    }
    val handleBackPress: () -> Unit = {
        when {
            uninstallConfirmTarget != null -> uninstallConfirmTarget = null
            renameTargetApp != null -> renameTargetApp = null
            iconOverrideTargetApp != null -> iconOverrideTargetApp = null
            actionTargetApp != null -> actionTargetApp = null
            else -> dismissWithFocusClear()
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
                    onShowMessage(iconUpdatedNotice)
                }
            }
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(Unit) {
        dragOffsetY.snapTo(0f)
        viewModel.refreshPermissions()
        if (localQuery.text.isNotEmpty()) {
            viewModel.updateQuery(localQuery.text)
        }
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            dragOffsetY.snapTo(0f)
            if (initialQuery.isNotEmpty() && localQuery.text.isEmpty()) {
                lastAppliedInitialQuery = initialQuery
                updateSearchQuery(initialQuery)
            }
        }
    }

    LaunchedEffect(initialQuery) {
        if (!isVisible) return@LaunchedEffect
        val merged = mergeSpotlightInitialQuery(
            currentQuery = localQuery.text,
            previousInitialQuery = lastAppliedInitialQuery,
            newInitialQuery = initialQuery,
        )
        lastAppliedInitialQuery = initialQuery
        if (merged != localQuery.text) {
            updateSearchQuery(merged)
        } else if (localQuery.text.isNotEmpty()) {
            viewModel.updateQuery(localQuery.text)
        }
    }

    // Defer LauncherApps shortcut enumeration until after the open animation + IME settle.
    LaunchedEffect(Unit) {
        delay(220L)
        viewModel.refreshShortcuts()
    }

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            viewModel.updateQuery("")
        }
    }

    LaunchedEffect(localQuery.text) {
        revealedRowKey = null
    }

    val hasSubDialog = uninstallConfirmTarget != null ||
        renameTargetApp != null ||
        iconOverrideTargetApp != null ||
        actionTargetApp != null

    BackHandler(enabled = isVisible, onBack = handleBackPress)
    BackHandler(enabled = isVisible && uninstallConfirmTarget != null) { uninstallConfirmTarget = null }
    BackHandler(enabled = isVisible && renameTargetApp != null) { renameTargetApp = null }
    BackHandler(enabled = isVisible && iconOverrideTargetApp != null) { iconOverrideTargetApp = null }
    BackHandler(enabled = isVisible && actionTargetApp != null) { actionTargetApp = null }

    LaunchedEffect(Unit) {
        val focusedInput = runCatching {
            focusRequester.requestFocus()
            true
        }.getOrDefault(false)
        if (focusedInput) {
            keyboardController?.show()
        } else {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    val resultsListState = rememberLazyListState()
    LaunchedEffect(state.results.query) {
        if (resultsListState.firstVisibleItemIndex > 0 || resultsListState.firstVisibleItemScrollOffset > 0) {
            resultsListState.scrollToItem(0)
        }
    }
    val searchFieldFocusedRef = remember { SpotlightRef(true) }
    val searchFieldActuallyFocusedRef = remember { SpotlightRef(false) }
    val dismissImeOnUserScroll = remember(keyboardController, focusManager, searchFieldFocusedRef) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f && searchFieldFocusedRef.value) {
                    searchFieldFocusedRef.value = false
                    keyboardController?.hide()
                    focusManager.clearFocus()
                }
                return Offset.Zero
            }
        }
    }
    val inputShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val actionAddLabel = stringResource(R.string.quick_action_add_to_home)
    val actionInfoLabel = stringResource(R.string.quick_action_app_info)
    val actionUninstallLabel = stringResource(R.string.quick_action_uninstall)
    val isCompactLandscape = spotlightLayout.isCompactLandscape
    val headerSwipeModifier = Modifier.pointerInput(dismissThresholdPx, reduceMotion) {
        var dragAccumulator = 0f
        detectVerticalDragGestures(
            onDragStart = {
                dragAccumulator = dragOffsetY.value
            },
            onVerticalDrag = { _, dragAmount ->
                dragAccumulator = (dragAccumulator + dragAmount).coerceAtLeast(0f)
                scope.launch { dragOffsetY.snapTo(dragAccumulator) }
            },
            onDragEnd = {
                if (shouldDismissSpotlightSwipeDown(dragAccumulator, dismissThresholdPx)) {
                    dismissWithFocusClear()
                } else {
                    dragAccumulator = 0f
                    scope.launch {
                                if (reduceMotion) {
                                    dragOffsetY.snapTo(0f)
                                } else {
                                    dragOffsetY.animateTo(0f, AuroraMotion.sheetSpring())
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        dragAccumulator = 0f
                        scope.launch {
                            if (reduceMotion) {
                                dragOffsetY.snapTo(0f)
                            } else {
                                dragOffsetY.animateTo(0f, AuroraMotion.sheetSpring())
                            }
                        }
                    },
                )
            }
    val scrimAlphaState = transition.animateFloat(
        transitionSpec = {
            when {
                reduceMotion -> tween(80)
                targetState == EnterExitState.Visible -> AuroraMotion.sheetSpring()
                else -> AuroraMotion.exitTween(140)
            }
        },
        label = "spotlightScrimAlpha",
    ) { enterExitState ->
        if (enterExitState == EnterExitState.Visible) 0.56f else 0f
    }
    val slideFromBottom = anchorBottom
    Box(
        contentAlignment = if (anchorBottom) Alignment.BottomCenter else Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val a = scrimAlphaState.value.coerceIn(0f, 1f)
                if (a > 0.001f) {
                    drawRect(Color.Black.copy(alpha = a))
                }
            }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .then(if (isVisible) Modifier.imePadding() else Modifier)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreInterceptKeyBeforeSoftKeyboard { ev ->
                if (isVisible && ev.key == Key.Back) {
                    if (ev.type == KeyEventType.KeyUp) {
                        handleBackPress()
                    }
                    true
                } else {
                    false
                }
            }
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyUp) {
                        handleBackPress()
                    }
                    true
                } else if (
                    isVisible &&
                    ev.type == KeyEventType.KeyDown &&
                    !searchFieldActuallyFocusedRef.value &&
                    !hasSubDialog &&
                    !ev.isCtrlPressed &&
                    !ev.isAltPressed &&
                    !ev.isMetaPressed
                ) {
                    val codePoint = ev.utf16CodePoint
                    val ch = if (codePoint > 0) codePoint.toChar() else null
                    if (ch != null && ch.isLetterOrDigit()) {
                        updateSearchQuery(localQuery.text + ch)
                        runCatching { focusRequester.requestFocus() }
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            }
            .clickable(
                enabled = isVisible,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissWithFocusClear,
            )
            .padding(
                horizontal = AuroraSpacing.md,
                vertical = if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.md,
            ),
    ) {
            GlassSurface(
                tier = glassTier,
                cornerRadius = AuroraRadii.folder,
                bakeDebounceMs = 180L,
                modifier = Modifier
                    .animateEnterExit(
                        enter = if (reduceMotion) {
                            fadeIn(tween(80))
                        } else {
                            slideInVertically(animationSpec = AuroraMotion.sheetSpring()) {
                                if (slideFromBottom) it / 4 else -it / 4
                            } + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = AuroraMotion.sheetSpring(),
                            )
                        },
                        exit = if (reduceMotion) {
                            fadeOut(tween(80))
                        } else {
                            slideOutVertically(animationSpec = AuroraMotion.exitTween(140)) {
                                if (slideFromBottom) it / 3 else -it / 3
                            } + fadeOut(animationSpec = AuroraMotion.exitTween(120))
                        },
                    )
                    .widthIn(max = spotlightLayout.maxSheetWidthDp.dp)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dragOffsetY.value }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            palette.surface.copy(
                                alpha = when {
                                    glassTier == GlassTier.TIER_C_SOLID -> 0.98f
                                    palette.isDark -> 0.95f
                                    else -> 0.98f
                                },
                            ),
                        )
                        .padding(if (isCompactLandscape) AuroraSpacing.sm else AuroraSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(
                        if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.md,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(headerSwipeModifier),
                        verticalArrangement = Arrangement.spacedBy(
                            if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.sm,
                        ),
                    ) {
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AuroraSearchPill(
                                value = localQuery,
                                onValueChange = { next ->
                                    val textChanged = next.text != localQuery.text
                                    localQuery = next
                                    if (textChanged) {
                                        viewModel.updateQuery(next.text)
                                    }
                                },
                                placeholder = stringResource(R.string.spotlight_placeholder),
                                compact = isCompactLandscape,
                                focusRequester = focusRequester,
                                onSearch = {
                                    val queryText = localQuery.text
                                    val immediateResults = viewModel.resolveImmediateResults(queryText)
                                    when (val action = resolveSpotlightEnterAction(queryText, immediateResults)) {
                                        is SpotlightEnterAction.LaunchApp -> {
                                            viewModel.commitQueryToHistoryIfEnabled(queryText)
                                            dismissWithFocusClear()
                                            onLaunchApp(action.app.key)
                                        }
                                        is SpotlightEnterAction.LaunchShortcut -> {
                                            viewModel.commitQueryToHistoryIfEnabled(queryText)
                                            dismissWithFocusClear()
                                            if (onLaunchShortcut != null) {
                                                onLaunchShortcut(LaunchTarget.Dynamic(action.shortcut))
                                            } else {
                                                viewModel.launchShortcut(action.shortcut)
                                            }
                                        }
                                        is SpotlightEnterAction.CopyCalculation -> {
                                            viewModel.commitQueryToHistoryIfEnabled(queryText)
                                            runCatching {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val clip = ClipData.newPlainText(calcClipLabel, action.calculation.result)
                                                clipboard?.setPrimaryClip(clip)
                                            }
                                            onShowMessage(calculationCopiedNotice)
                                            dismissWithFocusClear()
                                        }
                                        is SpotlightEnterAction.OpenSetting -> {
                                            viewModel.commitQueryToHistoryIfEnabled(queryText)
                                            viewModel.openSettingAction(action.action.subtitle)
                                            dismissWithFocusClear()
                                        }
                                        is SpotlightEnterAction.OpenContact -> {
                                            viewModel.commitQueryToHistoryIfEnabled(queryText)
                                            viewModel.openContact(action.contact.lookupUri)
                                            dismissWithFocusClear()
                                        }
                                        is SpotlightEnterAction.SearchWeb -> {
                                            viewModel.commitQueryToHistoryIfEnabled(action.query)
                                            launchWebSearch(context, action.query)
                                            dismissWithFocusClear()
                                        }
                                        SpotlightEnterAction.None -> Unit
                                    }
                                },
                                onClear = { updateSearchQuery("") },
                                clearContentDescription = stringResource(R.string.action_clear),
                                modifier = Modifier
                                    .weight(1f)
                                    .onPreInterceptKeyBeforeSoftKeyboard { ev ->
                                        if (isVisible && ev.key == Key.Back) {
                                            if (ev.type == KeyEventType.KeyUp) {
                                                handleBackPress()
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    .onFocusChanged {
                                        searchFieldFocusedRef.value = it.hasFocus
                                        searchFieldActuallyFocusedRef.value = it.hasFocus
                                    },
                            )

                            TextButton(
                                onClick = dismissWithFocusClear,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .auroraFocusRing(inputShape),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_cancel),
                                    style = AuroraTypography.labelLarge,
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    val iconDp: Dp = state.settings.iconSizeDp
                        .coerceIn(44, spotlightLayout.maxSuggestedIconDp)
                        .dp
                    val iconShape: IconShapeOption = state.settings.iconShape
                    val effectiveIconStyle: IconVisualStyle = state.settings.effectiveIconVisualStyle()
                    val isMonochromeIcons = effectiveIconStyle == IconVisualStyle.MONOCHROME
                    val isLiquidGlassIcons = effectiveIconStyle == IconVisualStyle.LIQUID_GLASS
                    val shortcutMonochromeFilter = remember(isMonochromeIcons) {
                        if (isMonochromeIcons) {
                            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                        } else {
                            null
                        }
                    }
                    val shortcutGlassBgBrush = remember(palette.isDark, palette.glassFill, palette.glassHairline, palette.accent) {
                        Brush.verticalGradient(
                            colors = listOf(
                                palette.glassHairline.copy(alpha = if (palette.isDark) 0.22f else 0.70f),
                                palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.12f),
                                palette.glassFill.copy(alpha = if (palette.isDark) 0.54f else 0.50f),
                            ),
                        )
                    }
                    val shortcutGlassBorderBrush = remember(palette.isDark, palette.glassHairline, palette.accent, palette.outline) {
                        Brush.verticalGradient(
                            colors = listOf(
                                palette.glassHairline.copy(alpha = if (palette.isDark) 0.74f else 0.88f),
                                palette.accent.copy(alpha = 0.30f),
                                palette.outline.copy(alpha = if (palette.isDark) 0.30f else 0.42f),
                            ),
                        )
                    }
                    val pack = state.settings.selectedIconPackPackage

                    LazyColumn(
                        state = resultsListState,
                        contentPadding = PaddingValues(bottom = AuroraSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(
                            if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.sm,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .nestedScroll(dismissImeOnUserScroll),
                    ) {
                        if (localQuery.text.isBlank()) {
                            val useContextualRecs = state.settings.contextualRecommendationsEnabled &&
                                state.contextualRecommended.isNotEmpty()
                            val headerApps = if (useContextualRecs) {
                                state.contextualRecommended
                            } else {
                                state.results.suggestedApps
                            }
                            val headerTitleRes = if (useContextualRecs) {
                                R.string.spotlight_section_recommended
                            } else {
                                R.string.spotlight_section_suggested
                            }

                            if (headerApps.isEmpty() && state.recentQueries.isEmpty()) {
                                item(key = "initial_empty_hint") {
                                    Text(
                                        text = stringResource(R.string.spotlight_empty_hint),
                                        style = AuroraTypography.bodyMedium,
                                        color = palette.onSurfaceSecondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = AuroraSpacing.md, horizontal = AuroraSpacing.xs),
                                    )
                                }
                            }

                            if (headerApps.isNotEmpty()) {
                                item(key = "header_suggested") {
                                    Text(
                                        text = stringResource(headerTitleRes),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                                item(key = "grid_suggested") {
                                    val cols = spotlightLayout.suggestedColumns
                                    val chunked = remember(headerApps, cols) {
                                        selectBalancedRecommendationGrid(headerApps, cols).chunked(cols)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                                        chunked.forEach { rowApps ->
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                rowApps.forEach { app ->
                                                    val displayLabel = state.settings.effectiveAppLabel(app)
                                                    val bmp = rememberAppIcon(
                                                        iconLoader = viewModel.iconLoader,
                                                        key = app.key,
                                                        iconPackPackage = pack,
                                                        overrideSpec = state.iconOverrides[app.key],
                                                    )
                                                    val tileCoordsRef = remember(app.key) { SpotlightRef<LayoutCoordinates?>(null) }
                                                    AppIconTile(
                                                        label = displayLabel,
                                                        iconBitmap = bmp,
                                                        iconSize = iconDp,
                                                        showLabel = true,
                                                        iconShape = iconShape,
                                                        monochromeEnabled = state.settings.monochromeIcons,
                                                        iconVisualStyle = effectiveIconStyle,
                                                        isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused,
                                                        isLocked = app.isLocked,
                                                        badgeCount = badgeCounts[app.key.packageName] ?: 0,
                                                        profileBadge = app.profileBadge,
                                                        useWallpaperScrimForLabel = false,
                                                        onClick = {
                                                            dismissWithFocusClear()
                                                            val tileBounds = tileCoordsRef.value
                                                                ?.takeIf { it.isAttached }
                                                                ?.boundsInWindow()
                                                            if (onLaunchAppWithBounds != null && tileBounds != null && tileBounds.width > 0f && tileBounds.height > 0f) {
                                                                onLaunchAppWithBounds(
                                                                    app.key,
                                                                    AndroidRect(
                                                                        tileBounds.left.toInt(),
                                                                        tileBounds.top.toInt(),
                                                                        tileBounds.right.toInt(),
                                                                        tileBounds.bottom.toInt(),
                                                                    ),
                                                                )
                                                            } else {
                                                                onLaunchApp(app.key)
                                                            }
                                                        },
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            actionTargetApp = app
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .onGloballyPositioned { coords ->
                                                                tileCoordsRef.value = coords
                                                            },
                                                    )
                                                }
                                                repeat(cols - rowApps.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (state.recentQueries.isNotEmpty()) {
                                item(key = "header_history") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.spotlight_section_history),
                                            style = AuroraTypography.titleMedium,
                                            color = palette.onSurfaceSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = viewModel::clearHistory,
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                                .auroraFocusRing(inputShape),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.spotlight_clear_history),
                                                color = palette.accent,
                                            )
                                        }
                                    }
                                }
                                items(state.recentQueries, key = { "hist_$it" }) { q ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                            .clip(inputShape)
                                            .auroraFocusRing(inputShape)
                                            .clickable { updateSearchQuery(q) }
                                            .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.History,
                                            contentDescription = null,
                                            tint = palette.onSurfaceSecondary,
                                        )
                                        Text(
                                            text = q,
                                            style = AuroraTypography.bodyLarge,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        } else {
                            if (state.isContactsSupported && state.settings.includeContactsInSearch && !state.hasContactsPermission) {
                                item(key = "contacts_perm_cta") {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                            }
                                        },
                                        shape = inputShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                            .auroraFocusRing(inputShape),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.spotlight_contacts_permission_cta),
                                            color = palette.accent,
                                        )
                                    }
                                }
                            }

                            val hasAnyMatch = state.results.matchingApps.isNotEmpty() ||
                                state.results.matchingShortcuts.isNotEmpty() ||
                                state.results.matchingSettings.isNotEmpty() ||
                                state.results.matchingContacts.isNotEmpty() ||
                                state.results.calculationResult != null
                            val trimmedQuery = localQuery.text.trim()
                            val isResultsSettled = state.results.query == trimmedQuery

                            if (isResultsSettled && !hasAnyMatch && trimmedQuery.isNotEmpty()) {
                                item(key = "empty_search") {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = AuroraSpacing.md, horizontal = AuroraSpacing.xs),
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                            modifier = Modifier.padding(horizontal = AuroraSpacing.xs),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.spotlight_empty_title, trimmedQuery),
                                                style = AuroraTypography.titleMedium,
                                                color = palette.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.spotlight_empty_body),
                                                style = AuroraTypography.bodyMedium,
                                                color = palette.onSurfaceSecondary,
                                            )
                                        }
                                        val webSearchLabel = stringResource(R.string.spotlight_search_web, trimmedQuery)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                                .clip(inputShape)
                                                .background(palette.surfaceVariant)
                                                .border(1.dp, palette.outline.copy(alpha = 0.25f), inputShape)
                                                .auroraFocusRing(inputShape)
                                                .clickable(role = Role.Button) {
                                                    viewModel.commitQueryToHistoryIfEnabled(trimmedQuery)
                                                    launchWebSearch(context, trimmedQuery)
                                                    dismissWithFocusClear()
                                                }
                                                .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.accent.copy(alpha = 0.14f)),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Search,
                                                    contentDescription = null,
                                                    tint = palette.accent,
                                                )
                                            }
                                            Text(
                                                text = webSearchLabel,
                                                style = AuroraTypography.bodyLarge,
                                                color = palette.onSurface,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }

                            val calculation = state.results.calculationResult
                            if (calculation != null) {
                                item(key = "header_calc") {
                                    Text(
                                        text = stringResource(R.string.spotlight_section_calculation),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                                item(key = "calculation_card") {
                                    CalculationResultCard(
                                        calculation = calculation,
                                        onClick = {
                                            viewModel.commitQueryToHistoryIfEnabled()
                                            runCatching {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val clip = ClipData.newPlainText(calcClipLabel, calculation.result)
                                                clipboard?.setPrimaryClip(clip)
                                            }
                                            onShowMessage(calculationCopiedNotice)
                                        },
                                    )
                                }
                            }

                            if (state.results.matchingApps.isNotEmpty()) {
                                item(key = "header_apps") {
                                    Text(
                                        text = stringResource(R.string.spotlight_section_apps),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                                items(state.results.matchingApps.take(12), key = { it.key.asCompactKey() }) { app ->
                                    val displayLabel = state.settings.effectiveAppLabel(app)
                                    val bmp = rememberAppIcon(
                                        iconLoader = viewModel.iconLoader,
                                        key = app.key,
                                        iconPackPackage = pack,
                                        overrideSpec = state.iconOverrides[app.key],
                                    )
                                    val rowCoordsRef = remember(app.key) { SpotlightRef<LayoutCoordinates?>(null) }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { coords ->
                                                rowCoordsRef.value = coords
                                            },
                                    ) {
                                        SwipeableAppSearchResultRow(
                                            app = app,
                                            displayLabel = displayLabel,
                                            iconBitmap = bmp,
                                            iconShape = iconShape,
                                            monochromeEnabled = state.settings.monochromeIcons,
                                            iconVisualStyle = effectiveIconStyle,
                                            badgeCount = badgeCounts[app.key.packageName] ?: 0,
                                            resetKey = localQuery.text,
                                            isRevealed = revealedRowKey == app.key,
                                            rowShape = inputShape,
                                            actionAddLabel = actionAddLabel,
                                            actionInfoLabel = actionInfoLabel,
                                            actionUninstallLabel = actionUninstallLabel,
                                            onRevealChange = { revealed ->
                                                revealedRowKey = if (revealed) {
                                                    app.key
                                                } else if (revealedRowKey == app.key) {
                                                    null
                                                } else {
                                                    revealedRowKey
                                                }
                                            },
                                            onLaunch = {
                                                viewModel.commitQueryToHistoryIfEnabled()
                                                dismissWithFocusClear()
                                                val rowBounds = rowCoordsRef.value
                                                    ?.takeIf { it.isAttached }
                                                    ?.boundsInWindow()
                                                if (onLaunchAppWithBounds != null && rowBounds != null && rowBounds.width > 0f && rowBounds.height > 0f) {
                                                    onLaunchAppWithBounds(
                                                        app.key,
                                                        AndroidRect(
                                                            rowBounds.left.toInt(),
                                                            rowBounds.top.toInt(),
                                                            rowBounds.right.toInt(),
                                                            rowBounds.bottom.toInt(),
                                                        ),
                                                    )
                                                } else {
                                                    onLaunchApp(app.key)
                                                }
                                            },
                                            onLongClick = {
                                                actionTargetApp = app
                                            },
                                            onQuickAction = { action ->
                                                when (action) {
                                                    SpotlightQuickAction.ADD_TO_HOME -> {
                                                        if (state.settings.desktopLocked) {
                                                            onShowMessage(lockedNotice)
                                                        } else {
                                                            viewModel.addAppToWorkspace(app, isTablet) { added ->
                                                                onShowMessage(if (added) addedNotice else fullNotice)
                                                            }
                                                        }
                                                    }
                                                    SpotlightQuickAction.APP_INFO -> {
                                                        dismissWithFocusClear()
                                                        viewModel.openAppInfo(app.key)
                                                    }
                                                    SpotlightQuickAction.UNINSTALL -> {
                                                        uninstallConfirmTarget = app
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            if (state.results.matchingShortcuts.isNotEmpty()) {
                                item(key = "header_shortcuts") {
                                    Text(
                                        text = stringResource(R.string.spotlight_section_shortcuts),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                                items(
                                    items = state.results.matchingShortcuts.take(8),
                                    key = { "sc_${it.shortcut.packageName}_${it.shortcut.userSerial}_${it.shortcut.id}" },
                                ) { match ->
                                    val sc = match.shortcut
                                    val shortcutBmp = rememberShortcutIcon(
                                        iconLoader = viewModel.iconLoader,
                                        packageName = sc.packageName,
                                        shortcutId = sc.id,
                                        userSerial = sc.userSerial,
                                        iconPackPackage = pack,
                                    )
                                    val resolvedIconShape = remember(iconShape) { resolveIconShape(iconShape) }
                                    val displayLabel = sc.shortLabel.ifBlank { sc.longLabel }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .clip(inputShape)
                                            .background(palette.surface)
                                            .auroraFocusRing(inputShape)
                                            .clickable(role = Role.Button) {
                                                viewModel.commitQueryToHistoryIfEnabled()
                                                dismissWithFocusClear()
                                                if (onLaunchShortcut != null) {
                                                    onLaunchShortcut(LaunchTarget.Dynamic(sc))
                                                } else {
                                                    viewModel.launchShortcut(sc)
                                                }
                                            }
                                            .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(resolvedIconShape)
                                                .then(
                                                    if (isLiquidGlassIcons) {
                                                        Modifier
                                                            .background(shortcutGlassBgBrush)
                                                            .border(1.dp, shortcutGlassBorderBrush, resolvedIconShape)
                                                            .padding(2.dp)
                                                    } else {
                                                        Modifier
                                                            .background(palette.surfaceVariant)
                                                            .border(
                                                                width = 0.75.dp,
                                                                color = if (palette.isDark) {
                                                                    palette.glassHairline.copy(alpha = 0.22f)
                                                                } else {
                                                                    palette.outline.copy(alpha = 0.25f)
                                                                },
                                                                shape = resolvedIconShape,
                                                            )
                                                    },
                                                ),
                                        ) {
                                            if (shortcutBmp != null) {
                                                Image(
                                                    bitmap = shortcutBmp,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = shortcutMonochromeFilter,
                                                    filterQuality = FilterQuality.High,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(resolvedIconShape),
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.AppShortcut,
                                                    contentDescription = null,
                                                    tint = palette.accent,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = displayLabel,
                                                style = AuroraTypography.bodyLarge,
                                                color = palette.onSurface,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = match.appLabel,
                                                style = AuroraTypography.labelMedium,
                                                color = palette.onSurfaceSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.results.matchingSettings.isNotEmpty()) {
                                item(key = "header_settings") {
                                    Text(
                                        text = stringResource(R.string.spotlight_section_settings),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                                items(state.results.matchingSettings, key = { "set_${it.id}" }) { setting ->
                                    val localizedLabel = localizedSettingTitle(setting.id, setting.title)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                            .clip(inputShape)
                                            .auroraFocusRing(inputShape)
                                            .clickable {
                                                viewModel.commitQueryToHistoryIfEnabled()
                                                viewModel.openSettingAction(setting.subtitle)
                                                dismissWithFocusClear()
                                            }
                                            .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(palette.surfaceVariant),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Settings,
                                                contentDescription = null,
                                                tint = palette.accent,
                                            )
                                        }
                                        Text(
                                            text = localizedLabel,
                                            style = AuroraTypography.bodyLarge,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            if (state.results.matchingContacts.isNotEmpty()) {
                                item(key = "header_contacts") {
                                    Text(
                                        text = stringResource(R.string.spotlight_section_contacts),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                                items(state.results.matchingContacts, key = { "cnt_${it.id}" }) { contact ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                            .clip(inputShape)
                                            .border(1.dp, palette.outline.copy(alpha = 0.2f), inputShape)
                                            .auroraFocusRing(inputShape)
                                            .clickable {
                                                viewModel.commitQueryToHistoryIfEnabled()
                                                viewModel.openContact(contact.lookupUri)
                                                dismissWithFocusClear()
                                            }
                                            .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(palette.surfaceVariant),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PersonOutline,
                                                contentDescription = null,
                                                tint = palette.accent,
                                            )
                                        }
                                        Text(
                                            text = contact.displayName,
                                            style = AuroraTypography.bodyLarge,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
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
            title = { Text(currentActionDisplayLabel) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    if (!isPrivateActionApp) {
                        ActionSheetRow(stringResource(R.string.quick_action_add_to_home)) {
                            if (state.settings.desktopLocked) {
                                onShowMessage(lockedNotice)
                            } else {
                                viewModel.addAppToWorkspace(currentActionApp, isTablet) { added ->
                                    onShowMessage(if (added) addedNotice else fullNotice)
                                }
                            }
                            actionTargetApp = null
                        }
                    }
                    ActionSheetRow(stringResource(R.string.quick_action_rename_app)) {
                        val target = currentActionApp
                        actionTargetApp = null
                        renameTargetApp = target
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
                                onShowMessage(biometricUnavailableLockNotice)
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
                        dismissWithFocusClear()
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
                onShowMessage(renameUpdatedNotice)
            },
            onReset = {
                renameTargetApp = null
                viewModel.setCustomAppLabel(currentRenameApp.key, null)
                onShowMessage(renameResetNotice)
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
                onShowMessage(iconUpdatedNotice)
            },
            onResetDefault = {
                iconOverrideTargetApp = null
                viewModel.clearIconOverride(currentIconOverrideApp.key)
                onShowMessage(iconResetNotice)
            },
            onOpenIconSettings = onOpenIconSettings?.let { openSettings ->
                {
                    dismissWithFocusClear()
                    openSettings()
                }
            },
        )
    }

    // Filter obscured touches on destructive confirmation.
    val hostView = LocalView.current
    val confirmingApp = uninstallConfirmTarget
    DisposableEffect(confirmingApp != null) {
        val prev = hostView.filterTouchesWhenObscured
        if (confirmingApp != null) hostView.filterTouchesWhenObscured = true
        onDispose { hostView.filterTouchesWhenObscured = prev }
    }
    if (confirmingApp != null) {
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
                        state.settings.effectiveAppLabel(confirmingApp),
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
                        val key = confirmingApp.key
                        uninstallConfirmTarget = null
                        viewModel.uninstallApp(key)
                        dismissWithFocusClear()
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
}

private enum class SpotlightQuickAction {
    ADD_TO_HOME,
    APP_INFO,
    UNINSTALL,
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableAppSearchResultRow(
    app: AppEntry,
    displayLabel: String,
    iconBitmap: ImageBitmap?,
    iconShape: IconShapeOption,
    monochromeEnabled: Boolean,
    iconVisualStyle: IconVisualStyle?,
    badgeCount: Int,
    resetKey: String,
    isRevealed: Boolean,
    onRevealChange: (Boolean) -> Unit,
    onLaunch: () -> Unit,
    onLongClick: () -> Unit,
    onQuickAction: (SpotlightQuickAction) -> Unit,
    modifier: Modifier = Modifier,
    rowShape: RoundedCornerShape = remember { RoundedCornerShape(AuroraRadii.input) },
    actionAddLabel: String = stringResource(R.string.quick_action_add_to_home),
    actionInfoLabel: String = stringResource(R.string.quick_action_app_info),
    actionUninstallLabel: String = stringResource(R.string.quick_action_uninstall),
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val offsetX = remember(app.key) { Animatable(0f) }

    val canAddToHome = app.profileBadge != ProfileBadge.PRIVATE
    val buttonCount = 1 + (if (canAddToHome) 1 else 0) + (if (!app.isSystemApp) 1 else 0)
    val actionButtonsWidthDp = (buttonCount * 56).dp
    val maxSwipePx = with(density) { -actionButtonsWidthDp.toPx() }
    val actionsRevealed by remember(offsetX) { derivedStateOf { offsetX.value < -4f } }

    fun animateRowOffset(target: Float) {
        coroutineScope.launch {
            if (reduceMotion) {
                offsetX.snapTo(target)
            } else {
                offsetX.animateTo(target, AuroraMotion.snappySpring())
            }
        }
    }

    LaunchedEffect(resetKey) {
        if (offsetX.value != 0f) {
            offsetX.snapTo(0f)
        }
    }

    LaunchedEffect(isRevealed) {
        if (!isRevealed && offsetX.value != 0f) {
            animateRowOffset(0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape),
    ) {
        if (actionsRevealed) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = AuroraSpacing.xs),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canAddToHome) {
                    IconButton(
                        onClick = {
                            onRevealChange(false)
                            animateRowOffset(0f)
                            onQuickAction(SpotlightQuickAction.ADD_TO_HOME)
                        },
                        modifier = Modifier
                            .size(AuroraSpacing.minTouchTarget)
                            .background(palette.accent.copy(alpha = 0.15f), CircleShape)
                            .auroraFocusRing(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = actionAddLabel,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(AuroraSpacing.xs))
                }
                IconButton(
                    onClick = {
                        onRevealChange(false)
                        animateRowOffset(0f)
                        onQuickAction(SpotlightQuickAction.APP_INFO)
                    },
                    modifier = Modifier
                        .size(AuroraSpacing.minTouchTarget)
                        .background(palette.surfaceVariant, CircleShape)
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = actionInfoLabel,
                        tint = palette.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (!app.isSystemApp) {
                    Spacer(modifier = Modifier.width(AuroraSpacing.xs))
                    IconButton(
                        onClick = {
                            onRevealChange(false)
                            animateRowOffset(0f)
                            onQuickAction(SpotlightQuickAction.UNINSTALL)
                        },
                        modifier = Modifier
                            .size(AuroraSpacing.minTouchTarget)
                            .background(palette.error.copy(alpha = 0.15f), CircleShape)
                            .auroraFocusRing(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = actionUninstallLabel,
                            tint = palette.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        val rowAccessibilityActions = remember(canAddToHome, app.isSystemApp, actionAddLabel, actionInfoLabel, actionUninstallLabel) {
            buildList {
                if (canAddToHome) {
                    add(CustomAccessibilityAction(actionAddLabel) {
                        onQuickAction(SpotlightQuickAction.ADD_TO_HOME)
                        true
                    })
                }
                add(CustomAccessibilityAction(actionInfoLabel) {
                    onQuickAction(SpotlightQuickAction.APP_INFO)
                    true
                })
                if (!app.isSystemApp) {
                    add(CustomAccessibilityAction(actionUninstallLabel) {
                        onQuickAction(SpotlightQuickAction.UNINSTALL)
                        true
                    })
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .background(palette.surface)
                .defaultMinSize(minHeight = 56.dp)
                .auroraFocusRing(rowShape)
                .semantics {
                    customActions = rowAccessibilityActions
                }
                .pointerInput(app.key, maxSwipePx) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startOffset = offsetX.value
                        var currentTarget = startOffset
                        var draggingHorizontally = false
                        var cancelledForVertical = false
                        var gestureCancelled = false
                        var pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                gestureCancelled = true
                                break
                            }
                            if (!change.pressed) {
                                if (change.isConsumed) {
                                    gestureCancelled = true
                                }
                                break
                            }
                            if (change.isConsumed) {
                                gestureCancelled = true
                                break
                            }
                            pointerId = change.id
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!draggingHorizontally) {
                                if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) {
                                    cancelledForVertical = true
                                    break
                                }
                                if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                                    draggingHorizontally = true
                                    onRevealChange(true)
                                }
                            }
                            if (draggingHorizontally) {
                                change.consume()
                                currentTarget = (startOffset + dx).coerceIn(maxSwipePx, 0f)
                                val snapTarget = currentTarget
                                coroutineScope.launch {
                                    offsetX.snapTo(snapTarget)
                                }
                            }
                        }
                        if (gestureCancelled || cancelledForVertical) {
                            if (draggingHorizontally) {
                                onRevealChange(false)
                                animateRowOffset(0f)
                            }
                        } else if (draggingHorizontally) {
                            val shouldOpen = currentTarget < maxSwipePx / 2f
                            onRevealChange(shouldOpen)
                            animateRowOffset(if (shouldOpen) maxSwipePx else 0f)
                        }
                    }
                }
                .combinedClickable(
                    onClick = {
                        if (offsetX.value < -10f) {
                            onRevealChange(false)
                            animateRowOffset(0f)
                        } else {
                            onLaunch()
                        }
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    },
                )
                .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
        ) {
            AppIconTile(
                label = displayLabel,
                iconBitmap = iconBitmap,
                iconSize = 44.dp,
                showLabel = false,
                iconShape = iconShape,
                monochromeEnabled = monochromeEnabled,
                iconVisualStyle = iconVisualStyle,
                isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused,
                isLocked = app.isLocked,
                badgeCount = badgeCount,
                profileBadge = app.profileBadge,
                useWallpaperScrimForLabel = false,
                enabled = false,
                onClick = {},
            )
            Text(
                text = displayLabel,
                style = AuroraTypography.bodyLarge,
                color = palette.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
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
    val rowShape = remember { RoundedCornerShape(AuroraRadii.input) }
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
private fun localizedSettingTitle(id: String, fallback: String): String = when (id) {
    "wifi" -> stringResource(R.string.spotlight_setting_wifi)
    "bluetooth" -> stringResource(R.string.spotlight_setting_bluetooth)
    "display" -> stringResource(R.string.spotlight_setting_display)
    "sound" -> stringResource(R.string.spotlight_setting_sound)
    "battery" -> stringResource(R.string.spotlight_setting_battery)
    "storage" -> stringResource(R.string.spotlight_setting_storage)
    "apps" -> stringResource(R.string.spotlight_setting_apps)
    "security" -> stringResource(R.string.spotlight_setting_security)
    else -> fallback
}

private val PERCENT_OF_DISPLAY_REGEX = Regex("""^([0-9]+(?:\.[0-9]+)?)% of ([0-9]+(?:\.[0-9]+)?) = (.+)$""")

@Composable
private fun CalculationResultCard(
    calculation: CalculationResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val shape = remember { RoundedCornerShape(AuroraRadii.card) }
    val copyActionLabel = stringResource(R.string.spotlight_calc_copy_action)
    val percentMatch = remember(calculation.formattedDisplay) {
        PERCENT_OF_DISPLAY_REGEX.find(calculation.formattedDisplay)
    }
    val localizedDisplay = if (percentMatch != null) {
        stringResource(
            R.string.spotlight_calc_percent_of,
            percentMatch.groupValues[1],
            percentMatch.groupValues[2],
            percentMatch.groupValues[3],
        )
    } else {
        calculation.formattedDisplay
    }
    val localizedSubtitle = remember(localizedDisplay, calculation) {
        val idx = localizedDisplay.lastIndexOf(" = ")
        if (idx > 0) {
            "${localizedDisplay.substring(0, idx)} ="
        } else {
            formatCalculationCardSubtitle(calculation)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(shape)
            .background(palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.85f else 0.94f))
            .border(
                width = 1.dp,
                color = if (palette.isDark) palette.glassHairline.copy(alpha = 0.40f) else palette.outline.copy(alpha = 0.35f),
                shape = shape,
            )
            .auroraFocusRing(shape)
            .clickable(
                onClick = onClick,
                role = Role.Button,
                onClickLabel = copyActionLabel,
            )
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
            .semantics {
                contentDescription = localizedDisplay
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.15f)),
        ) {
            Icon(
                imageVector = Icons.Outlined.Calculate,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = localizedSubtitle,
                style = AuroraTypography.bodyMedium,
                color = palette.onSurfaceSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = calculation.result,
                style = AuroraTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
