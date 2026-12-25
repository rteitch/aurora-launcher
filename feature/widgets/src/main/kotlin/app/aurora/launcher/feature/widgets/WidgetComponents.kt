package app.aurora.launcher.feature.widgets

import android.app.Activity
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.data.repository.LauncherSettingsRepository
import app.aurora.launcher.core.data.repository.WorkspaceRepository
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraRemoveBadge
import app.aurora.launcher.core.designsystem.AuroraSearchPill
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.LocalEditJiggleAngle
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.CountdownWidgetConfig
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PhotoWidgetConfig
import app.aurora.launcher.core.model.QuickNoteItem
import app.aurora.launcher.core.model.WidgetPlacementResult
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspaceSnapshot
import app.aurora.launcher.core.platform.AppWidgetHostManager
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.feature.widgets.R as WidgetsR
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.abs

enum class WidgetCategoryFilter {
    ALL,
    CLOCK,
    SYSTEM,
    OTHER,
}

private val WIDGET_CATEGORY_TOKEN_DELIMITERS = Regex("[^\\p{L}\\p{N}]+")

internal val OEM_SYSTEM_PACKAGE_PREFIXES: List<String> = listOf(
    "com.transsion.",
    "com.tecno.",
    "com.infinix.",
    "com.itel.",
    "com.samsung.",
    "com.sec.android.",
    "com.miui.",
    "com.xiaomi.",
    "com.coloros.",
    "com.oplus.",
    "com.oneplus.",
    "com.vivo.",
    "com.bbk.",
    "com.huawei.",
    "com.hihonor.",
)

internal fun classifyWidgetCategory(candidate: WidgetProviderCandidate): WidgetCategoryFilter {
    val pkg = candidate.provider.packageName.lowercase()
    val blob = "${candidate.appLabel} ${candidate.widgetLabel} ${candidate.description}".lowercase()
    // "date", "jam" and "system" are matched as whole words so "updates", "Jamboard" or "ecosystem" do not misclassify.
    val tokens = blob.split(WIDGET_CATEGORY_TOKEN_DELIMITERS).filter { it.isNotEmpty() }.toSet()
    val isClockOrDate = pkg.contains("clock") ||
        pkg.contains("deskclock") ||
        pkg.contains("calendar") ||
        pkg.contains("weather") ||
        blob.contains("clock") ||
        blob.contains("alarm") ||
        blob.contains("calendar") ||
        blob.contains("weather") ||
        "date" in tokens ||
        "jam" in tokens ||
        blob.contains("kalender") ||
        blob.contains("cuaca")
    if (isClockOrDate) return WidgetCategoryFilter.CLOCK

    val isSystem = pkg.startsWith("com.android.") ||
        pkg.startsWith("android.") ||
        pkg.startsWith("com.google.android.gms") ||
        pkg.startsWith("com.google.android.apps.wellbeing") ||
        pkg.startsWith("com.google.android.googlequicksearchbox") ||
        pkg.startsWith("app.aurora.launcher") ||
        OEM_SYSTEM_PACKAGE_PREFIXES.any { pkg.startsWith(it) } ||
        blob.contains("battery") ||
        blob.contains("baterai") ||
        blob.contains("settings") ||
        blob.contains("pengaturan") ||
        blob.contains("wellbeing") ||
        blob.contains("storage") ||
        "system" in tokens
    if (isSystem) return WidgetCategoryFilter.SYSTEM

    return WidgetCategoryFilter.OTHER
}

internal data class WidgetResizeBounds(
    val minW: Int,
    val maxW: Int,
    val minH: Int,
    val maxH: Int,
) {
    fun clampWidth(width: Int): Int = width.coerceIn(minW, maxW)
    fun clampHeight(height: Int): Int = height.coerceIn(minH, maxH)
    fun allowsPreset(width: Int, height: Int): Boolean = width in minW..maxW && height in minH..maxH
}

internal fun resolveWidgetPickerColumns(
    screenWidthDp: Int,
    screenHeightDp: Int,
): Int {
    return if (screenWidthDp >= 840 || (screenWidthDp > screenHeightDp && screenWidthDp >= 600)) 3 else 2
}

internal fun resolveWidgetPickerMaxWidthDp(
    screenWidthDp: Int,
    screenHeightDp: Int,
): Int {
    return when {
        screenWidthDp >= 840 -> 820
        resolveWidgetPickerColumns(screenWidthDp, screenHeightDp) >= 3 -> 760
        else -> 640
    }
}

internal fun shouldDismissWidgetPickerSwipeDown(
    dragOffsetPx: Float,
    thresholdPx: Float,
): Boolean = dragOffsetPx >= thresholdPx

internal fun groupAndFilterWidgetCandidates(
    candidates: List<WidgetProviderCandidate>,
    query: String,
    category: WidgetCategoryFilter,
    customAppLabels: Map<String, String> = emptyMap(),
): Map<String, List<WidgetProviderCandidate>> {
    val q = query.trim().lowercase()
    val labelsByPackageAndUser: Map<String, String> = if (customAppLabels.isEmpty()) {
        emptyMap()
    } else {
        buildMap {
            customAppLabels.forEach { (compactKey, label) ->
                val slash = compactKey.indexOf('/')
                val at = compactKey.lastIndexOf('@')
                if (slash > 0 && at > slash && label.isNotBlank()) {
                    putIfAbsent(compactKey.substring(0, slash) + compactKey.substring(at), label.trim())
                }
            }
        }
    }
    fun displayAppLabel(candidate: WidgetProviderCandidate): String {
        if (customAppLabels.isEmpty()) return candidate.appLabel
        val provider = candidate.provider
        return customAppLabels[provider.asCompactKey()]?.trim()?.takeIf { it.isNotEmpty() }
            ?: labelsByPackageAndUser["${provider.packageName}@${provider.userSerial}"]
            ?: customAppLabels[provider.packageName]?.trim()?.takeIf { it.isNotEmpty() }
            ?: candidate.appLabel
    }
    val uniqueCandidates = candidates
        .filterNot { AuroraBuiltInWidget.isBuiltIn(it.provider) }
        .distinctBy { it.provider.asCompactKey() }
    val byCategory = if (category == WidgetCategoryFilter.ALL) {
        uniqueCandidates
    } else {
        uniqueCandidates.filter { classifyWidgetCategory(it) == category }
    }
    val matched = if (q.isEmpty()) {
        byCategory
    } else {
        byCategory.filter {
            it.appLabel.lowercase().contains(q) ||
                displayAppLabel(it).lowercase().contains(q) ||
                it.widgetLabel.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.provider.packageName.lowercase().contains(q)
        }
    }
    return matched.groupBy { candidate ->
        displayAppLabel(candidate).trim().ifEmpty { candidate.provider.packageName }
    }
}

internal fun computeWidgetResizeBounds(
    widget: WorkspaceItem.Widget,
    gridSpec: GridSpec,
): WidgetResizeBounds {
    val maxW = minOf(widget.maxSpanX, gridSpec.columns).coerceAtLeast(1)
    val minW = widget.minSpanX.coerceIn(1, maxW)
    val maxH = minOf(widget.maxSpanY, gridSpec.rows).coerceAtLeast(1)
    val minH = widget.minSpanY.coerceIn(1, maxH)
    return WidgetResizeBounds(minW = minW, maxW = maxW, minH = minH, maxH = maxH)
}

internal fun computeEffectiveWidgetResizeBounds(
    widget: WorkspaceItem.Widget,
    gridSpec: GridSpec,
    boundsOverride: Pair<IntRange, IntRange>? = null,
): WidgetResizeBounds {
    if (boundsOverride != null) {
        val (widthRange, heightRange) = boundsOverride
        val maxW = widthRange.last.coerceIn(1, gridSpec.columns)
        val minW = widthRange.first.coerceIn(1, maxW)
        val maxH = heightRange.last.coerceIn(1, gridSpec.rows)
        val minH = heightRange.first.coerceIn(1, maxH)
        return WidgetResizeBounds(minW = minW, maxW = maxW, minH = minH, maxH = maxH)
    }
    return computeWidgetResizeBounds(widget, gridSpec)
}

internal fun classifyBuiltInWidgetCategory(kind: BuiltInWidgetKind): WidgetCategoryFilter = when (kind) {
    BuiltInWidgetKind.IOS_CLOCK,
    BuiltInWidgetKind.IOS_WORLD_CLOCK,
    BuiltInWidgetKind.IOS_CALENDAR,
    BuiltInWidgetKind.IOS_FOCUS_TIMER,
    BuiltInWidgetKind.IOS_COUNTDOWN,
    -> WidgetCategoryFilter.CLOCK

    BuiltInWidgetKind.IOS_BATTERIES,
    BuiltInWidgetKind.IOS_APP_SUGGESTIONS,
    BuiltInWidgetKind.IOS_SHORTCUTS,
    -> WidgetCategoryFilter.SYSTEM

    BuiltInWidgetKind.IOS_PHOTOS,
    BuiltInWidgetKind.IOS_MEDIA_CONTROLS,
    BuiltInWidgetKind.IOS_NOTES,
    -> WidgetCategoryFilter.OTHER
}

internal fun builtInWidgetSearchKeywords(kind: BuiltInWidgetKind): String = when (kind) {
    BuiltInWidgetKind.IOS_CLOCK -> "ios aurora clock watch time analog digital timezone jam"
    BuiltInWidgetKind.IOS_CALENDAR -> "ios aurora calendar date month week schedule kalender"
    BuiltInWidgetKind.IOS_BATTERIES -> "ios aurora batteries battery device ram storage ring baterai"
    BuiltInWidgetKind.IOS_APP_SUGGESTIONS -> "ios aurora app suggestions frequent grid top apps"
    BuiltInWidgetKind.IOS_NOTES -> "ios aurora quick notes sticky checklist todo catatan"
    BuiltInWidgetKind.IOS_WORLD_CLOCK -> "ios aurora world clock timezone cities global analog jam dunia kota zona waktu"
    BuiltInWidgetKind.IOS_PHOTOS -> "ios aurora photos photo picture frame gallery featured foto gambar galeri bingkai"
    BuiltInWidgetKind.IOS_MEDIA_CONTROLS -> "ios aurora music media now playing audio player controls musik pemutar lagu"
    BuiltInWidgetKind.IOS_FOCUS_TIMER -> "ios aurora focus timer pomodoro ring fokus waktu"
    BuiltInWidgetKind.IOS_COUNTDOWN -> "ios aurora countdown days event target date reminder hitung mundur acara tanggal"
    BuiltInWidgetKind.IOS_SHORTCUTS -> "ios aurora shortcuts quick controls flashlight torch wifi bluetooth camera volume display alarm settings pintasan kontrol cepat senter kamera"
}

private val BUILT_IN_SEARCH_TOKEN_DELIMITERS = Regex("[^\\p{L}\\p{N}]+")

internal fun filterBuiltInWidgetKinds(
    query: String,
    category: WidgetCategoryFilter,
): List<BuiltInWidgetKind> {
    val q = query.trim().lowercase()
    return BuiltInWidgetKind.entries.filter { kind ->
        val matchesCategory = category == WidgetCategoryFilter.ALL ||
            classifyBuiltInWidgetCategory(kind) == category
        if (!matchesCategory) return@filter false
        if (q.isEmpty()) return@filter true
        val searchable = "${kind.defaultLabel} ${kind.subtitle} ${kind.className} ${builtInWidgetSearchKeywords(kind)}".lowercase()
        val queryTokens = q.split(BUILT_IN_SEARCH_TOKEN_DELIMITERS).filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return@filter searchable.contains(q)
        val wordTokens = searchable.split(BUILT_IN_SEARCH_TOKEN_DELIMITERS).filter { it.isNotEmpty() }
        if (queryTokens.size == 1 && q.length <= 3 && !q.contains(' ')) {
            wordTokens.any { it.startsWith(queryTokens[0]) }
        } else {
            searchable.contains(q) || queryTokens.all { qt -> wordTokens.any { it.startsWith(qt) } }
        }
    }
}

internal fun resolveBuiltInSizePresets(
    kind: BuiltInWidgetKind,
    gridSpec: GridSpec,
): List<Pair<Int, Int>> {
    val maxW = minOf(kind.maxSpanX, gridSpec.columns).coerceAtLeast(1)
    val minW = kind.minSpanX.coerceIn(1, maxW)
    val maxH = minOf(kind.maxSpanY, gridSpec.rows).coerceAtLeast(1)
    val minH = kind.minSpanY.coerceIn(1, maxH)
    val valid = kind.sizePresets.filter { (w, h) -> w in minW..maxW && h in minH..maxH }.distinct()
    if (valid.isNotEmpty()) return valid
    return listOf(kind.defaultSpanX.coerceIn(minW, maxW) to kind.defaultSpanY.coerceIn(minH, maxH))
}

internal fun resolveDefaultBuiltInPresetIndex(
    kind: BuiltInWidgetKind,
    presets: List<Pair<Int, Int>>,
): Int {
    val idx = presets.indexOf(kind.defaultSpanX to kind.defaultSpanY)
    return if (idx >= 0) idx else 0
}

internal fun clampBuiltInSpan(
    kind: BuiltInWidgetKind,
    spanX: Int,
    spanY: Int,
    gridSpec: GridSpec,
): Pair<Int, Int> {
    val maxW = minOf(kind.maxSpanX, gridSpec.columns).coerceAtLeast(1)
    val minW = kind.minSpanX.coerceIn(1, maxW)
    val maxH = minOf(kind.maxSpanY, gridSpec.rows).coerceAtLeast(1)
    val minH = kind.minSpanY.coerceIn(1, maxH)
    return spanX.coerceIn(minW, maxW) to spanY.coerceIn(minH, maxH)
}

internal fun collectExistingWidgetIds(snapshot: WorkspaceSnapshot?): Set<Int> {
    if (snapshot == null) return emptySet()
    val ids = mutableSetOf<Int>()
    snapshot.pages.forEach { page ->
        page.items.forEach { item ->
            when (item) {
                is WorkspaceItem.Widget -> ids.add(item.appWidgetId.value)
                is WorkspaceItem.WidgetStack -> item.widgets.forEach { child -> ids.add(child.appWidgetId.value) }
                else -> Unit
            }
        }
    }
    return ids
}

data class WidgetPickerUiState(
    val isLoading: Boolean = true,
    val loadError: Boolean = false,
    val query: String = "",
    val candidates: List<WidgetProviderCandidate> = emptyList(),
    val showSmartGlanceCandidate: Boolean = false,
    val desktopLocked: Boolean = false,
    val builtInWidgets: List<BuiltInWidgetKind> = BuiltInWidgetKind.entries,
)

internal data class PendingWidgetPlacement(
    val candidate: WidgetProviderCandidate,
    val appWidgetId: Int,
)

@HiltViewModel
class WidgetPickerViewModel @Inject constructor(
    val hostManager: AppWidgetHostManager,
    private val workspaceRepository: WorkspaceRepository,
    private val settingsRepository: LauncherSettingsRepository,
) : ViewModel() {

    private data class PickerLocalState(
        val isLoading: Boolean = true,
        val loadError: Boolean = false,
        val query: String = "",
        val candidates: List<WidgetProviderCandidate> = emptyList(),
    )

    private val localState = MutableStateFlow(PickerLocalState())
    private val sessionAllocatedBuiltInIds = mutableSetOf<Int>()

    internal var pendingCandidate: WidgetProviderCandidate? = null
        private set
    internal var pendingWidgetId: Int = -1
        private set
    private var pendingHasSystemAppWidgets: Boolean = false

    internal fun setPendingWidgetPlacement(
        candidate: WidgetProviderCandidate,
        appWidgetId: Int,
        hasSystemAppWidgets: Boolean = false,
    ) {
        val previousId = pendingWidgetId
        if (previousId > 0 && previousId != appWidgetId) {
            hostManager.releaseUncommittedWidgetId(previousId, pendingHasSystemAppWidgets)
        }
        pendingCandidate = candidate
        pendingWidgetId = appWidgetId
        pendingHasSystemAppWidgets = hasSystemAppWidgets
    }

    internal fun peekPendingWidgetPlacement(): PendingWidgetPlacement? {
        val cand = pendingCandidate ?: return null
        val wId = pendingWidgetId
        if (wId <= 0) return null
        return PendingWidgetPlacement(cand, wId)
    }

    internal fun consumePendingWidgetPlacement(): PendingWidgetPlacement? {
        val pending = peekPendingWidgetPlacement()
        pendingCandidate = null
        pendingWidgetId = -1
        pendingHasSystemAppWidgets = false
        return pending
    }

    internal fun cancelPendingWidgetPlacement(
        hasSystemAppWidgets: Boolean = pendingHasSystemAppWidgets,
    ) {
        val wId = pendingWidgetId
        pendingCandidate = null
        pendingWidgetId = -1
        pendingHasSystemAppWidgets = false
        if (wId > 0) {
            hostManager.releaseUncommittedWidgetId(wId, hasSystemAppWidgets)
        }
    }

    override fun onCleared() {
        cancelPendingWidgetPlacement()
        super.onCleared()
    }

    val uiState: StateFlow<WidgetPickerUiState> = combine(
        localState,
        settingsRepository.settings,
    ) { local, s ->
        WidgetPickerUiState(
            isLoading = local.isLoading,
            loadError = local.loadError,
            query = local.query,
            candidates = local.candidates,
            showSmartGlanceCandidate = !s.showSmartHeaderOnPage1,
            desktopLocked = s.desktopLocked,
            builtInWidgets = filterBuiltInWidgetKinds(local.query, WidgetCategoryFilter.ALL),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WidgetPickerUiState(),
    )

    private var lastGridSpec: GridSpec = GridSpec(4, 6, 4)
    private var loadProvidersJob: Job? = null

    fun restoreSmartHeader(
        gridSpec: GridSpec = lastGridSpec,
        onComplete: () -> Unit,
    ) {
        if (uiState.value.desktopLocked) {
            onComplete()
            return
        }
        viewModelScope.launch {
            workspaceRepository.clearPage0TopRowForSmartHeader(gridSpec)
            settingsRepository.updateSettings { it.copy(showSmartHeaderOnPage1 = true) }
            onComplete()
        }
    }

    fun loadProviders(gridSpec: GridSpec) {
        lastGridSpec = gridSpec
        loadProvidersJob?.cancel()
        loadProvidersJob = viewModelScope.launch {
            localState.update { it.copy(isLoading = true, loadError = false) }
            runCatching {
                hostManager.listInstalledProviders(gridSpec)
            }.onSuccess { providers ->
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadError = false,
                        candidates = providers,
                    )
                }
            }.onFailure {
                localState.update {
                    it.copy(
                        isLoading = false,
                        loadError = true,
                    )
                }
            }
        }
    }

    fun updateQuery(query: String) {
        localState.update { it.copy(query = query) }
    }

    fun placeBuiltInWidget(
        kind: BuiltInWidgetKind,
        spanX: Int = kind.defaultSpanX,
        spanY: Int = kind.defaultSpanY,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        onComplete: (Boolean) -> Unit,
    ) {
        placeBuiltInWidgetWithResult(
            kind = kind,
            spanX = spanX,
            spanY = spanY,
            preferredPageId = preferredPageId,
            gridSpec = gridSpec,
        ) { result -> onComplete(result != null) }
    }

    fun placeBuiltInWidgetWithResult(
        kind: BuiltInWidgetKind,
        spanX: Int = kind.defaultSpanX,
        spanY: Int = kind.defaultSpanY,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        onComplete: (WidgetPlacementResult?) -> Unit,
    ) {
        if (uiState.value.desktopLocked) {
            onComplete(null)
            return
        }
        val (clampedX, clampedY) = clampBuiltInSpan(kind, spanX, spanY, gridSpec)
        val candidate = AuroraBuiltInWidget.candidateFor(kind, clampedX, clampedY)
        viewModelScope.launch {
            val snapshot = workspaceRepository.cachedSnapshotOrNull(gridSpec)
                ?: runCatching {
                    workspaceRepository.observeWorkspace(flowOf(gridSpec)).first()
                }.getOrNull()
            val existingIds = collectExistingWidgetIds(snapshot) + sessionAllocatedBuiltInIds
            val builtInWidgetId = AuroraBuiltInWidget.allocateBuiltInWidgetId(existingIds)
            sessionAllocatedBuiltInIds.add(builtInWidgetId.value)
            val result = workspaceRepository.placeWidgetWithResult(
                candidate = candidate,
                appWidgetId = builtInWidgetId,
                preferredPageId = preferredPageId,
                gridSpec = gridSpec,
                needsConfig = false,
                reservePage0TopRow = !uiState.value.showSmartGlanceCandidate,
            )
            if (result == null) {
                sessionAllocatedBuiltInIds.remove(builtInWidgetId.value)
                onComplete(null)
            } else {
                onComplete(result)
            }
        }
    }

    fun commitPlacedWidget(
        candidate: WidgetProviderCandidate,
        appWidgetId: Int,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        hasSystemAppWidgets: Boolean = false,
        onComplete: (Boolean) -> Unit,
    ) {
        commitPlacedWidgetWithResult(
            candidate = candidate,
            appWidgetId = appWidgetId,
            preferredPageId = preferredPageId,
            gridSpec = gridSpec,
            hasSystemAppWidgets = hasSystemAppWidgets,
        ) { result -> onComplete(result != null) }
    }

    fun commitPlacedWidgetWithResult(
        candidate: WidgetProviderCandidate,
        appWidgetId: Int,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        hasSystemAppWidgets: Boolean = false,
        onComplete: (WidgetPlacementResult?) -> Unit,
    ) {
        if (uiState.value.desktopLocked) {
            hostManager.releaseUncommittedWidgetId(appWidgetId, hasSystemAppWidgets)
            onComplete(null)
            return
        }
        viewModelScope.launch {
            val result = workspaceRepository.placeWidgetWithResult(
                candidate = candidate,
                appWidgetId = AppWidgetId(appWidgetId),
                preferredPageId = preferredPageId,
                gridSpec = gridSpec,
                needsConfig = false,
                reservePage0TopRow = !uiState.value.showSmartGlanceCandidate,
            )
            if (result == null) {
                hostManager.releaseUncommittedWidgetId(appWidgetId, hasSystemAppWidgets)
                onComplete(null)
            } else {
                onComplete(result)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WidgetPickerOverlay(
    visible: Boolean,
    glassTier: GlassTier,
    gridSpec: GridSpec,
    preferredPageId: PageId?,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: WidgetPickerViewModel? = null,
    suggestedApps: List<AppEntry> = emptyList(),
    iconLoader: IconCacheAndLoader? = null,
    iconPackPackage: String? = null,
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    quickNotes: List<QuickNoteItem> = emptyList(),
    worldClockZones: List<String> = emptyList(),
    countdownWidget: CountdownWidgetConfig = CountdownWidgetConfig(),
    photoWidget: PhotoWidgetConfig = PhotoWidgetConfig(),
    customAppLabels: Map<String, String> = emptyMap(),
    hasSystemAppWidgets: Boolean = false,
    onWidgetPlacedOnPage: (Int) -> Unit = {},
) {
    val reduceMotion = AuroraTheme.reduceMotion

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        val resolvedViewModel = viewModel ?: hiltViewModel()

        DisposableEffect(resolvedViewModel) {
            onDispose {
                resolvedViewModel.updateQuery("")
                resolvedViewModel.hostManager.clearPreviewCache()
            }
        }

        val keyboardController = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val focusRequester = remember { FocusRequester() }
        val searchFocusRequester = remember { FocusRequester() }
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val dragOffsetY = remember { Animatable(0f) }
        val dismissThresholdPx = with(density) { 72.dp.toPx() }
        val swipeDismissCd = stringResource(R.string.widgets_swipe_dismiss_cd)
        // Synchronous UI-owned search state prevents async ViewModel StateFlow emissions from overwriting IME composition or jumping the cursor backwards.
        var localQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(""))
        }

        val dismissWithClear: () -> Unit = {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            localQuery = TextFieldValue("")
            resolvedViewModel.updateQuery("")
            resolvedViewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets)
            onDismiss()
        }
        val latestDismissWithClear by rememberUpdatedState(dismissWithClear)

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
                    if (shouldDismissWidgetPickerSwipeDown(dragAccumulator, dismissThresholdPx)) {
                        latestDismissWithClear()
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

        BackHandler(enabled = visible, onBack = dismissWithClear)

        LaunchedEffect(Unit) {
            dragOffsetY.snapTo(0f)
            resolvedViewModel.updateQuery(localQuery.text)
            runCatching { focusRequester.requestFocus() }
        }

        val dismissImeOnUserScroll = remember(keyboardController, focusManager) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                    return Offset.Zero
                }
            }
        }

        val state by resolvedViewModel.uiState.collectAsStateWithLifecycle()
        val palette = AuroraTheme.palette
        val configuration = LocalConfiguration.current
        val pickerColumns = resolveWidgetPickerColumns(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
        val pickerMaxWidthDp = resolveWidgetPickerMaxWidthDp(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
        val isCompactLandscape = configuration.screenWidthDp > configuration.screenHeightDp &&
            configuration.screenHeightDp < 500
        val context = LocalContext.current
        val fullNotice = stringResource(R.string.home_grid_full_notice)
        val lockedNotice = stringResource(R.string.home_grid_locked_notice)
        val errorNotice = stringResource(R.string.widgets_error_card)
        val auroraAppName = stringResource(R.string.aurora_app_name)
        val smartGlanceTitle = stringResource(R.string.smart_glance_widget_title)
        val smartGlanceDesc = stringResource(R.string.smart_glance_widget_desc)
        var selectedCategory by rememberSaveable { mutableStateOf(WidgetCategoryFilter.ALL) }

        LaunchedEffect(gridSpec) {
            resolvedViewModel.loadProviders(gridSpec)
        }

        val configLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val pending = resolvedViewModel.consumePendingWidgetPlacement()
                if (pending != null && pending.appWidgetId > 0) {
                    resolvedViewModel.commitPlacedWidgetWithResult(
                        candidate = pending.candidate,
                        appWidgetId = pending.appWidgetId,
                        preferredPageId = preferredPageId,
                        gridSpec = gridSpec,
                        hasSystemAppWidgets = hasSystemAppWidgets,
                    ) { placement ->
                        if (placement != null) {
                            onShowMessage(context.getString(R.string.widgets_added_to_page, placement.pageIndex + 1))
                            onWidgetPlacedOnPage(placement.pageIndex)
                            dismissWithClear()
                        } else {
                            onShowMessage(fullNotice)
                        }
                    }
                }
            } else {
                resolvedViewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets)
            }
        }

        val bindLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            val pending = resolvedViewModel.peekPendingWidgetPlacement()
            if (result.resultCode == Activity.RESULT_OK && pending != null && pending.appWidgetId > 0) {
                val configIntent = resolvedViewModel.hostManager.createConfigurationIntent(pending.appWidgetId)
                if (configIntent != null) {
                    runCatching { configLauncher.launch(configIntent) }.onFailure {
                        resolvedViewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets)
                        onShowMessage(errorNotice)
                    }
                } else {
                    val consumed = resolvedViewModel.consumePendingWidgetPlacement()
                    if (consumed != null) {
                        resolvedViewModel.commitPlacedWidgetWithResult(
                            candidate = consumed.candidate,
                            appWidgetId = consumed.appWidgetId,
                            preferredPageId = preferredPageId,
                            gridSpec = gridSpec,
                            hasSystemAppWidgets = hasSystemAppWidgets,
                        ) { placement ->
                            if (placement != null) {
                                onShowMessage(context.getString(R.string.widgets_added_to_page, placement.pageIndex + 1))
                                onWidgetPlacedOnPage(placement.pageIndex)
                                dismissWithClear()
                            } else {
                                onShowMessage(fullNotice)
                            }
                        }
                    }
                }
            } else {
                resolvedViewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets)
            }
        }

        val filteredBuiltInKinds = remember(localQuery.text, selectedCategory) {
            filterBuiltInWidgetKinds(
                query = localQuery.text,
                category = selectedCategory,
            )
        }

        val filteredGroups = remember(state.candidates, localQuery.text, selectedCategory, customAppLabels) {
            groupAndFilterWidgetCandidates(
                candidates = state.candidates,
                query = localQuery.text,
                category = selectedCategory,
                customAppLabels = customAppLabels,
            )
        }

        val showSmartGlanceItem = remember(
            state.showSmartGlanceCandidate,
            localQuery.text,
            selectedCategory,
            auroraAppName,
            smartGlanceTitle,
            smartGlanceDesc,
        ) {
            if (!state.showSmartGlanceCandidate) return@remember false
            val matchesCategory = selectedCategory == WidgetCategoryFilter.ALL ||
                selectedCategory == WidgetCategoryFilter.CLOCK ||
                selectedCategory == WidgetCategoryFilter.SYSTEM
            if (!matchesCategory) return@remember false
            val q = localQuery.text.trim().lowercase()
            if (q.isEmpty()) return@remember true
            val searchable = "$auroraAppName $smartGlanceTitle $smartGlanceDesc aurora smart glance jam clock date google search".lowercase()
            searchable.contains(q)
        }

        val scrimAlphaState = transition.animateFloat(
            transitionSpec = {
                when {
                    reduceMotion -> tween(80)
                    targetState == EnterExitState.Visible -> AuroraMotion.sheetSpring()
                    else -> AuroraMotion.exitTween(140)
                }
            },
            label = "widgetPickerScrimAlpha",
        ) { enterExitState ->
            if (enterExitState == EnterExitState.Visible) 0.54f else 0f
        }

        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val scrimAlpha = scrimAlphaState.value.coerceIn(0f, 1f)
                    if (scrimAlpha > 0.001f) {
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                }
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .then(if (visible) Modifier.imePadding() else Modifier)
                .focusRequester(focusRequester)
                .focusable()
                .onPreInterceptKeyBeforeSoftKeyboard { ev ->
                    if (visible && ev.key == Key.Back) {
                        if (ev.type == KeyEventType.KeyUp) {
                            dismissWithClear()
                        }
                        true
                    } else {
                        false
                    }
                }
                .onPreviewKeyEvent { ev ->
                    if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                        if (ev.type == KeyEventType.KeyUp) {
                            dismissWithClear()
                        }
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    enabled = visible,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissWithClear,
                ),
        ) {
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                modifier = Modifier
                    .animateEnterExit(
                        enter = if (reduceMotion) {
                            fadeIn(tween(80))
                        } else {
                            slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { it }
                        },
                        exit = if (reduceMotion) {
                            fadeOut(tween(80))
                        } else {
                            slideOutVertically(animationSpec = AuroraMotion.exitTween(140)) { it }
                        },
                    )
                    .widthIn(max = pickerMaxWidthDp.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(if (isCompactLandscape) 0.96f else 0.92f)
                    .graphicsLayer { translationY = dragOffsetY.value }
                    .clip(sheetShape)
                    .background(
                        palette.surface.copy(
                            alpha = when {
                                glassTier == GlassTier.TIER_C_SOLID -> 0.98f
                                palette.isDark -> 0.94f
                                else -> 0.98f
                            },
                        ),
                    )
                    .border(
                        width = 1.dp,
                        color = if (palette.isDark) palette.glassHairline.copy(alpha = 0.25f) else palette.outline.copy(alpha = 0.28f),
                        shape = sheetShape,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(
                        horizontal = AuroraSpacing.lg,
                        vertical = if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.md,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.sm),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(headerSwipeModifier),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) AuroraSpacing.xs else AuroraSpacing.sm),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = swipeDismissCd }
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.widgets_picker_title),
                            style = AuroraTypography.titleLarge,
                            color = palette.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = dismissWithClear,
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
                }

                AuroraSearchPill(
                    value = localQuery,
                    onValueChange = { next ->
                        val textChanged = next.text != localQuery.text
                        localQuery = next
                        if (textChanged) {
                            resolvedViewModel.updateQuery(next.text)
                        }
                    },
                    placeholder = stringResource(R.string.widgets_search_placeholder),
                    compact = isCompactLandscape,
                    focusRequester = searchFocusRequester,
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    onClear = {
                        localQuery = TextFieldValue("")
                        resolvedViewModel.updateQuery("")
                    },
                    clearContentDescription = stringResource(R.string.action_clear),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    WidgetCategoryFilter.entries.forEach { category ->
                        val chipLabel = when (category) {
                            WidgetCategoryFilter.ALL -> stringResource(R.string.widgets_category_all)
                            WidgetCategoryFilter.CLOCK -> stringResource(R.string.widgets_category_clock)
                            WidgetCategoryFilter.SYSTEM -> stringResource(R.string.widgets_category_system)
                            WidgetCategoryFilter.OTHER -> stringResource(R.string.widgets_category_other)
                        }
                        val isSelected = selectedCategory == category
                        val chipShape = RoundedCornerShape(AuroraRadii.input)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = AuroraSpacing.minTouchTarget,
                                    minHeight = AuroraSpacing.minTouchTarget,
                                )
                                .clip(chipShape)
                                .background(if (isSelected) palette.accent else palette.surfaceVariant)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) {
                                        palette.accent
                                    } else if (palette.isDark) {
                                        Color(0xFF7A879C)
                                    } else {
                                        palette.outline
                                    },
                                    shape = chipShape,
                                )
                                .auroraFocusRing(chipShape)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    onClick = { selectedCategory = category },
                                )
                                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs),
                        ) {
                            Text(
                                text = chipLabel,
                                style = AuroraTypography.labelMedium,
                                color = if (isSelected) palette.onAccent else palette.onSurface,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                val trimmedQuery = localQuery.text.trim()
                val hasSearchQuery = trimmedQuery.isNotEmpty()
                val hasNothingToShow = filteredBuiltInKinds.isEmpty() &&
                    filteredGroups.isEmpty() &&
                    !showSmartGlanceItem &&
                    !state.isLoading &&
                    !state.loadError
                val isTabletWidth = configuration.screenWidthDp >= 600
                val gridColumns = if (pickerColumns >= 3) 6 else 2
                val builtInSpanCount = when {
                    pickerColumns >= 3 -> 3
                    isTabletWidth -> 1
                    else -> gridColumns
                }
                val candidateSpanCount = if (pickerColumns >= 3) 2 else 1

                when {
                    state.loadError && !state.isLoading && filteredBuiltInKinds.isEmpty() && filteredGroups.isEmpty() && !showSmartGlanceItem -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AuroraSpacing.lg),
                        ) {
                            Text(
                                text = stringResource(R.string.widgets_load_error_title),
                                style = AuroraTypography.titleMedium,
                                color = palette.onSurface,
                            )
                            TextButton(
                                onClick = { resolvedViewModel.loadProviders(gridSpec) },
                                shape = RoundedCornerShape(AuroraRadii.input),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            ) {
                                Text(
                                    text = stringResource(R.string.widgets_load_error_retry),
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    hasNothingToShow -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AuroraSpacing.lg),
                        ) {
                            if (hasSearchQuery) {
                                Text(
                                    text = stringResource(R.string.widgets_search_empty_title, trimmedQuery),
                                    style = AuroraTypography.titleMedium,
                                    color = palette.onSurface,
                                )
                                TextButton(
                                    onClick = {
                                        localQuery = TextFieldValue("")
                                        resolvedViewModel.updateQuery("")
                                    },
                                    shape = RoundedCornerShape(AuroraRadii.input),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                        .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_clear_search),
                                        color = palette.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.widgets_empty_title),
                                    style = AuroraTypography.titleMedium,
                                    color = palette.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.widgets_empty_body),
                                    style = AuroraTypography.bodyMedium,
                                    color = palette.onSurfaceSecondary,
                                )
                            }
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns),
                            contentPadding = PaddingValues(bottom = AuroraSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(dismissImeOnUserScroll),
                        ) {
                            if (filteredBuiltInKinds.isNotEmpty()) {
                                item(key = "hdr_ios_builtin", span = { GridItemSpan(maxLineSpan) }) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    ) {
                                        Text(
                                            text = stringResource(WidgetsR.string.ios_widgets_gallery_title),
                                            style = AuroraTypography.titleSmall,
                                            color = palette.accent,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(WidgetsR.string.ios_widgets_gallery_subtitle),
                                            style = AuroraTypography.bodySmall,
                                            color = palette.onSurfaceSecondary,
                                        )
                                    }
                                }

                                items(
                                    items = filteredBuiltInKinds,
                                    key = { "builtin_${it.name}" },
                                    span = { GridItemSpan(builtInSpanCount) },
                                ) { kind ->
                                    val itemAnimModifier = if (reduceMotion) {
                                        Modifier
                                    } else {
                                        Modifier.animateItem(
                                            fadeInSpec = AuroraMotion.sheetSpring<Float>(),
                                            placementSpec = AuroraMotion.sheetSpring<IntOffset>(),
                                            fadeOutSpec = AuroraMotion.sheetSpring<Float>(),
                                        )
                                    }
                                    IosBuiltInWidgetGalleryCard(
                                        kind = kind,
                                        gridSpec = gridSpec,
                                        suggestedApps = suggestedApps,
                                        iconLoader = iconLoader,
                                        iconPackPackage = iconPackPackage,
                                        iconOverrides = iconOverrides,
                                        customAppLabels = customAppLabels,
                                        quickNotes = quickNotes,
                                        worldClockZones = worldClockZones,
                                        countdownWidget = countdownWidget,
                                        photoWidget = photoWidget,
                                        onAddBuiltIn = { spanX, spanY ->
                                            if (state.desktopLocked) {
                                                onShowMessage(lockedNotice)
                                            } else {
                                                resolvedViewModel.placeBuiltInWidgetWithResult(
                                                    kind = kind,
                                                    spanX = spanX,
                                                    spanY = spanY,
                                                    preferredPageId = preferredPageId,
                                                    gridSpec = gridSpec,
                                                ) { placement ->
                                                    if (placement != null) {
                                                        onShowMessage(context.getString(R.string.widgets_added_to_page, placement.pageIndex + 1))
                                                        onWidgetPlacedOnPage(placement.pageIndex)
                                                        dismissWithClear()
                                                    } else {
                                                        onShowMessage(fullNotice)
                                                    }
                                                }
                                            }
                                        },
                                        modifier = itemAnimModifier,
                                    )
                                }
                            }

                            if (showSmartGlanceItem) {
                                item(key = "hdr_aurora_system", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        text = auroraAppName,
                                        style = AuroraTypography.titleSmall,
                                        color = palette.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    )
                                }
                                item(key = "candidate_smart_glance", span = { GridItemSpan(maxLineSpan) }) {
                                    SmartGlanceCandidateCard(
                                        onRestore = {
                                            if (state.desktopLocked) {
                                                onShowMessage(lockedNotice)
                                            } else {
                                                resolvedViewModel.restoreSmartHeader(gridSpec) {
                                                    onShowMessage(context.getString(R.string.widgets_added_to_page, 1))
                                                    onWidgetPlacedOnPage(0)
                                                    dismissWithClear()
                                                }
                                            }
                                        },
                                    )
                                }
                            }

                            if (state.isLoading || state.loadError || filteredGroups.isNotEmpty()) {
                                item(key = "hdr_system_app_widgets", span = { GridItemSpan(maxLineSpan) }) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.widgets_system_section_title),
                                            style = AuroraTypography.titleSmall,
                                            color = palette.accent,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(R.string.widgets_system_section_note),
                                            style = AuroraTypography.bodySmall,
                                            color = palette.onSurfaceSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            if (state.isLoading) {
                                item(key = "loading_system_widgets", span = { GridItemSpan(maxLineSpan) }) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = AuroraSpacing.md),
                                    ) {
                                        CircularProgressIndicator(
                                            color = palette.accent,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.widgets_loading),
                                            style = AuroraTypography.bodyMedium,
                                            color = palette.onSurfaceSecondary,
                                        )
                                    }
                                }
                            } else if (state.loadError) {
                                item(key = "error_system_widgets", span = { GridItemSpan(maxLineSpan) }) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(AuroraRadii.card))
                                            .background(palette.surfaceVariant)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.widgets_load_error_title),
                                            style = AuroraTypography.bodyMedium,
                                            color = palette.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = { resolvedViewModel.loadProviders(gridSpec) },
                                            shape = RoundedCornerShape(AuroraRadii.input),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.widgets_load_error_retry),
                                                color = palette.accent,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            } else {
                                filteredGroups.forEach { (appName, list) ->
                                    item(key = "hdr_$appName", span = { GridItemSpan(maxLineSpan) }) {
                                        Text(
                                            text = appName,
                                            style = AuroraTypography.titleSmall,
                                            color = palette.accent,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                        )
                                    }
                                    items(
                                        items = list,
                                        key = { it.provider.asCompactKey() },
                                        span = { GridItemSpan(candidateSpanCount) },
                                    ) { candidate ->
                                        val itemAnimModifier = if (reduceMotion) {
                                            Modifier
                                        } else {
                                            Modifier.animateItem(
                                                fadeInSpec = AuroraMotion.sheetSpring<Float>(),
                                                placementSpec = AuroraMotion.sheetSpring<IntOffset>(),
                                                fadeOutSpec = AuroraMotion.sheetSpring<Float>(),
                                            )
                                        }
                                        WidgetCandidateCard(
                                            candidate = candidate,
                                            hostManager = resolvedViewModel.hostManager,
                                            onAddWidget = {
                                                if (state.desktopLocked) {
                                                    onShowMessage(lockedNotice)
                                                    return@WidgetCandidateCard
                                                }
                                                val allocated = resolvedViewModel.hostManager.allocateWidgetId()
                                                if (allocated > 0) {
                                                    val boundNow = resolvedViewModel.hostManager.bindWidgetIfAllowed(allocated, candidate)
                                                    if (boundNow) {
                                                        val cfg = resolvedViewModel.hostManager.createConfigurationIntent(allocated)
                                                        if (cfg != null) {
                                                            resolvedViewModel.setPendingWidgetPlacement(
                                                                candidate = candidate,
                                                                appWidgetId = allocated,
                                                                hasSystemAppWidgets = hasSystemAppWidgets,
                                                            )
                                                            runCatching { configLauncher.launch(cfg) }.onFailure {
                                                                resolvedViewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets)
                                                                onShowMessage(errorNotice)
                                                            }
                                                        } else {
                                                            resolvedViewModel.commitPlacedWidgetWithResult(
                                                                candidate = candidate,
                                                                appWidgetId = allocated,
                                                                preferredPageId = preferredPageId,
                                                                gridSpec = gridSpec,
                                                                hasSystemAppWidgets = hasSystemAppWidgets,
                                                            ) { placement ->
                                                                if (placement != null) {
                                                                    onShowMessage(context.getString(R.string.widgets_added_to_page, placement.pageIndex + 1))
                                                                    onWidgetPlacedOnPage(placement.pageIndex)
                                                                    dismissWithClear()
                                                                } else {
                                                                    onShowMessage(fullNotice)
                                                                }
                                                            }
                                                        }
                                                    } else {
                                                        resolvedViewModel.setPendingWidgetPlacement(
                                                            candidate = candidate,
                                                            appWidgetId = allocated,
                                                            hasSystemAppWidgets = hasSystemAppWidgets,
                                                        )
                                                        val bindIntent = resolvedViewModel.hostManager.createBindWidgetIntent(allocated, candidate)
                                                        runCatching { bindLauncher.launch(bindIntent) }.onFailure {
                                                            resolvedViewModel.cancelPendingWidgetPlacement(hasSystemAppWidgets)
                                                            onShowMessage(errorNotice)
                                                        }
                                                    }
                                                } else {
                                                    onShowMessage(errorNotice)
                                                }
                                            },
                                            modifier = itemAnimModifier,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IosBuiltInWidgetGalleryCard(
    kind: BuiltInWidgetKind,
    gridSpec: GridSpec,
    suggestedApps: List<AppEntry>,
    iconLoader: IconCacheAndLoader?,
    iconPackPackage: String?,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    quickNotes: List<QuickNoteItem>,
    onAddBuiltIn: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    worldClockZones: List<String> = emptyList(),
    countdownWidget: CountdownWidgetConfig = CountdownWidgetConfig(),
    photoWidget: PhotoWidgetConfig = PhotoWidgetConfig(),
    customAppLabels: Map<String, String> = emptyMap(),
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val presets = remember(kind, gridSpec) { resolveBuiltInSizePresets(kind, gridSpec) }
    val defaultPresetIdx = remember(kind, presets) {
        resolveDefaultBuiltInPresetIndex(kind, presets)
    }
    var selectedPresetIdx by rememberSaveable(kind.name, gridSpec.columns, gridSpec.rows) {
        mutableIntStateOf(defaultPresetIdx)
    }
    val safePresetIdx = selectedPresetIdx.coerceIn(0, (presets.size - 1).coerceAtLeast(0))
    val selectedSpan = presets[safePresetIdx]

    val title = resolveBuiltInWidgetLabel(kind)
    val subtitle = when (kind) {
        BuiltInWidgetKind.IOS_CLOCK -> stringResource(WidgetsR.string.ios_widget_clock_subtitle)
        BuiltInWidgetKind.IOS_CALENDAR -> stringResource(WidgetsR.string.ios_widget_calendar_subtitle)
        BuiltInWidgetKind.IOS_BATTERIES -> stringResource(WidgetsR.string.ios_widget_batteries_subtitle)
        BuiltInWidgetKind.IOS_APP_SUGGESTIONS -> stringResource(R.string.ios_widget_builtin_desc_suggestions)
        BuiltInWidgetKind.IOS_NOTES -> stringResource(WidgetsR.string.ios_widget_notes_subtitle)
        BuiltInWidgetKind.IOS_WORLD_CLOCK -> stringResource(R.string.ios_widget_world_clock_desc)
        BuiltInWidgetKind.IOS_PHOTOS -> stringResource(R.string.ios_widget_photos_desc)
        BuiltInWidgetKind.IOS_MEDIA_CONTROLS -> stringResource(R.string.ios_widget_media_desc)
        BuiltInWidgetKind.IOS_FOCUS_TIMER -> stringResource(R.string.ios_widget_timer_desc)
        BuiltInWidgetKind.IOS_COUNTDOWN -> stringResource(R.string.ios_widget_countdown_desc)
        BuiltInWidgetKind.IOS_SHORTCUTS -> stringResource(R.string.ios_widget_shortcuts_desc)
    }
    val addLabel = stringResource(R.string.widgets_add_compact)
    val addCd = stringResource(
        WidgetsR.string.ios_widget_add_cd,
        title,
        selectedSpan.first,
        selectedSpan.second,
    )
    val cardShape = RoundedCornerShape(AuroraRadii.card)

    val targetPreviewWidth = when {
        selectedSpan.first >= 3 && selectedSpan.second >= 3 -> 132.dp
        selectedSpan.first >= 3 -> 156.dp
        else -> 104.dp
    }
    val targetPreviewHeight = when {
        selectedSpan.first >= 3 && selectedSpan.second >= 3 -> 132.dp
        selectedSpan.first >= 3 -> 86.dp
        else -> 104.dp
    }
    val previewWidth by animateDpAsState(
        targetValue = targetPreviewWidth,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "builtinPreviewW",
    )
    val previewHeight by animateDpAsState(
        targetValue = targetPreviewHeight,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "builtinPreviewH",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (palette.isDark) palette.glassHairline.copy(alpha = 0.28f) else palette.outline.copy(alpha = 0.30f),
                shape = cardShape,
            )
            .padding(12.dp),
    ) {
        val stackVertically = maxWidth < 328.dp

        val previewBlock: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = if (stackVertically) Modifier.fillMaxWidth() else Modifier,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.heightIn(min = 104.dp),
                ) {
                    Box(
                        modifier = Modifier.size(width = previewWidth, height = previewHeight),
                    ) {
                        IosBuiltInWidgetSurface(
                            kind = kind,
                            spanX = selectedSpan.first,
                            spanY = selectedSpan.second,
                            isEditMode = false,
                            isPreview = true,
                            onLongClick = {},
                            suggestedApps = suggestedApps,
                            iconLoader = iconLoader,
                            iconPackPackage = iconPackPackage,
                            iconOverrides = iconOverrides,
                            customAppLabels = customAppLabels,
                            quickNotes = quickNotes,
                            worldClockZones = worldClockZones,
                            countdownWidget = countdownWidget,
                            photoWidget = photoWidget,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (kind == BuiltInWidgetKind.IOS_BATTERIES) {
                    Text(
                        text = stringResource(R.string.ios_widget_preview_sample),
                        style = AuroraTypography.labelSmall,
                        color = palette.onSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val infoAndControlsBlock: @Composable (Modifier) -> Unit = { blockModifier ->
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = blockModifier,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = AuroraTypography.titleSmall,
                        color = palette.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    presets.forEachIndexed { idx, (w, h) ->
                        val isSelected = idx == safePresetIdx
                        val chipShape = RoundedCornerShape(10.dp)
                        val sizeCd = stringResource(WidgetsR.string.ios_widget_size_cd, w, h)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                .clip(chipShape)
                                .auroraFocusRing(chipShape)
                                .semantics { contentDescription = sizeCd }
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { selectedPresetIdx = idx },
                                ),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(if (isSelected) palette.accent else palette.surface)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) palette.accent else palette.outline.copy(alpha = 0.30f),
                                        shape = chipShape,
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "${w}×${h}",
                                    style = AuroraTypography.labelSmall,
                                    color = if (isSelected) palette.onAccent else palette.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { onAddBuiltIn(selectedSpan.first, selectedSpan.second) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
                        shape = RoundedCornerShape(AuroraRadii.input),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input))
                            .semantics { contentDescription = addCd },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = addLabel,
                            style = AuroraTypography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        if (stackVertically) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                previewBlock()
                infoAndControlsBlock(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                previewBlock()
                infoAndControlsBlock(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SmartGlanceCandidateCard(
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AuroraRadii.card))
            .background(palette.surfaceVariant)
            .border(0.75.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(AuroraRadii.card))
            .padding(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.smart_glance_widget_title),
                style = AuroraTypography.titleSmall,
                color = palette.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.smart_glance_widget_desc),
                style = AuroraTypography.bodySmall,
                color = palette.onSurfaceSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onRestore,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
            ),
            shape = RoundedCornerShape(AuroraRadii.input),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.widgets_add_compact),
                style = AuroraTypography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WidgetCandidateCard(
    candidate: WidgetProviderCandidate,
    hostManager: AppWidgetHostManager,
    onAddWidget: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    var loadedBitmaps by remember(candidate.provider) {
        mutableStateOf<Pair<Bitmap?, Bitmap?>>(null to null)
    }

    LaunchedEffect(candidate.provider) {
        val loaded = withContext(Dispatchers.IO) {
            val preview = runCatching { hostManager.loadWidgetPreview(candidate) }.getOrNull()
            val icon = runCatching { hostManager.loadWidgetAppIcon(candidate) }.getOrNull()
            preview to icon
        }
        loadedBitmaps = loaded
    }

    val previewImage = remember(loadedBitmaps.first) { loadedBitmaps.first?.asImageBitmap() }
    val appIconImage = remember(loadedBitmaps.second) { loadedBitmaps.second?.asImageBitmap() }
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    val addCompactLabel = stringResource(R.string.widgets_add_compact)
    val spanSummary = stringResource(
        R.string.widgets_span_badge,
        candidate.defaultSpanX,
        candidate.defaultSpanY,
    )
    val addChipFill = remember(palette.surface, palette.accent, palette.isDark) {
        lerp(palette.surface, palette.accent, if (palette.isDark) 0.16f else 0.10f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(palette.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (palette.isDark) palette.glassHairline.copy(alpha = 0.28f) else palette.outline.copy(alpha = 0.32f),
                shape = cardShape,
            )
            .auroraFocusRing(cardShape)
            .clickable(
                role = Role.Button,
                onClickLabel = addCompactLabel,
                onClick = onAddWidget,
            )
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
        ) {
            if (appIconImage != null) {
                Image(
                    bitmap = appIconImage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp)),
                )
            }
            Text(
                text = candidate.widgetLabel,
                style = AuroraTypography.labelMedium,
                color = palette.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(0.5.dp, palette.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .padding(6.dp),
        ) {
            if (previewImage != null) {
                Image(
                    bitmap = previewImage,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (appIconImage != null) {
                        Image(
                            bitmap = appIconImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = "${candidate.defaultSpanX} × ${candidate.defaultSpanY}",
                        style = AuroraTypography.labelSmall,
                        color = palette.onSurfaceSecondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp),
        ) {
            Box(
                modifier = Modifier
                    .semantics { contentDescription = spanSummary }
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surface)
                    .border(
                        width = 0.75.dp,
                        color = palette.outline.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${candidate.defaultSpanX}×${candidate.defaultSpanY}",
                    style = AuroraTypography.labelSmall,
                    color = palette.onSurfaceSecondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    .clip(CircleShape)
                    .auroraFocusRing(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = addCompactLabel,
                        onClick = onAddWidget,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(addChipFill)
                        .border(
                            width = 1.dp,
                            color = palette.accent.copy(alpha = if (palette.isDark) 0.42f else 0.30f),
                            shape = CircleShape,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = addCompactLabel,
                        style = AuroraTypography.labelMedium,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class AppliedWidgetSizeKey(
    val spanX: Int,
    val spanY: Int,
    val gridSpec: GridSpec,
    val widthDp: Int?,
    val heightDp: Int?,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetHostSlot(
    widget: WorkspaceItem.Widget,
    hostManager: AppWidgetHostManager,
    isEditMode: Boolean,
    isDragging: Boolean,
    gridSpec: GridSpec,
    onResize: (ItemId, Int, Int) -> Unit,
    onRemove: (ItemId) -> Unit,
    onLongPressEnterEdit: () -> Unit,
    modifier: Modifier = Modifier,
    onShowMessage: ((String) -> Unit)? = null,
    onWidgetConfigured: ((AppWidgetId) -> Unit)? = null,
    suggestedApps: List<AppEntry> = emptyList(),
    iconLoader: IconCacheAndLoader? = null,
    iconPackPackage: String? = null,
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    quickNotes: List<QuickNoteItem> = emptyList(),
    onLaunchApp: (ComponentKey, android.graphics.Rect?) -> Unit = { _, _ -> },
    onToggleQuickNote: (String) -> Unit = {},
    onAddQuickNote: (String) -> Unit = {},
    onDeleteQuickNote: (String) -> Unit = {},
    worldClockZones: List<String> = emptyList(),
    countdownWidget: CountdownWidgetConfig = CountdownWidgetConfig(),
    photoWidget: PhotoWidgetConfig = PhotoWidgetConfig(),
    onUpdateWorldClockZones: (List<String>) -> Unit = {},
    onUpdateCountdownWidget: (CountdownWidgetConfig) -> Unit = {},
    onUpdatePhotoWidget: (PhotoWidgetConfig) -> Unit = {},
    customAppLabels: Map<String, String> = emptyMap(),
    resizeBoundsOverride: Pair<IntRange, IntRange>? = null,
) {
    val palette = AuroraTheme.palette
    val context = LocalContext.current
    val builtInKind = remember(widget.provider) { AuroraBuiltInWidget.fromProvider(widget.provider) }
    val errorText = stringResource(R.string.widgets_error_card)
    val hostErrorLabel = stringResource(R.string.widget_unavailable_label)
    val missingText = stringResource(R.string.widgets_missing_provider)
    val rebindNeededText = stringResource(R.string.widgets_rebind_needed)
    val needsConfigCta = stringResource(R.string.widgets_needs_config_cta)
    val cardShape = RoundedCornerShape(22.dp)
    var showResizeDialog by remember { mutableStateOf(false) }
    var locallyConfigured by remember(widget.id, widget.appWidgetId.value, widget.status) {
        mutableStateOf(false)
    }
    var providerInfoCheckEpoch by remember(widget.appWidgetId.value) { mutableIntStateOf(0) }
    val cachedProviderInfo = remember(builtInKind, widget.appWidgetId.value, providerInfoCheckEpoch) {
        if (builtInKind != null) null else hostManager.getProviderInfo(widget.appWidgetId.value)
    }
    var hostViewUnavailable by remember(
        builtInKind,
        widget.id,
        widget.appWidgetId.value,
        widget.status,
        locallyConfigured,
        cachedProviderInfo,
    ) {
        mutableStateOf(
            builtInKind == null &&
                (widget.status == WidgetStatus.ACTIVE || locallyConfigured) &&
                cachedProviderInfo == null,
        )
    }

    val reconfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            locallyConfigured = true
            providerInfoCheckEpoch += 1
            onWidgetConfigured?.invoke(widget.appWidgetId)
        }
    }

    val reportFeedback: (String) -> Unit = { msg ->
        if (onShowMessage != null) {
            onShowMessage(msg)
        } else {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val shrinkW = stringResource(R.string.widgets_resize_smaller_w)
    val expandW = stringResource(R.string.widgets_resize_larger_w)
    val shrinkH = stringResource(R.string.widgets_resize_smaller_h)
    val expandH = stringResource(R.string.widgets_resize_larger_h)
    val removeLabel = stringResource(R.string.action_remove)
    val resizeBounds = remember(
        widget.minSpanX,
        widget.maxSpanX,
        widget.minSpanY,
        widget.maxSpanY,
        gridSpec,
        resizeBoundsOverride,
    ) {
        computeEffectiveWidgetResizeBounds(widget, gridSpec, resizeBoundsOverride)
    }
    val isBrokenCard = builtInKind == null &&
        !(widget.status == WidgetStatus.NEEDS_CONFIG && !locallyConfigured) &&
        (widget.status == WidgetStatus.PROVIDER_MISSING || widget.status == WidgetStatus.ERROR || hostViewUnavailable)

    val reduceMotion = AuroraTheme.reduceMotion
    val sharedJiggle = if (isEditMode && !reduceMotion) LocalEditJiggleAngle.current else null
    val rotationAnim = when {
        !isEditMode || reduceMotion -> null
        sharedJiggle != null -> sharedJiggle
        else -> {
            val transition = rememberInfiniteTransition(label = "widgetJiggle")
            transition.animateFloat(
                initialValue = -0.7f,
                targetValue = 0.7f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 150),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "widgetDeg",
            )
        }
    }
    val jiggleScale = if (sharedJiggle != null) 0.44f else 1f

    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = (rotationAnim?.value ?: 0f) * jiggleScale }
            .clip(cardShape)
            .semantics {
                customActions = buildList {
                    if (!isBrokenCard) {
                        if (widget.spanX > resizeBounds.minW) {
                            add(CustomAccessibilityAction(shrinkW) { onResize(widget.id, widget.spanX - 1, widget.spanY); true })
                        }
                        if (widget.spanX < resizeBounds.maxW) {
                            add(CustomAccessibilityAction(expandW) { onResize(widget.id, widget.spanX + 1, widget.spanY); true })
                        }
                        if (widget.spanY > resizeBounds.minH) {
                            add(CustomAccessibilityAction(shrinkH) { onResize(widget.id, widget.spanX, widget.spanY - 1); true })
                        }
                        if (widget.spanY < resizeBounds.maxH) {
                            add(CustomAccessibilityAction(expandH) { onResize(widget.id, widget.spanX, widget.spanY + 1); true })
                        }
                    }
                    add(CustomAccessibilityAction(removeLabel) { onRemove(widget.id); true })
                }
            }
            .then(
                if (isEditMode || builtInKind != null) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = onLongPressEnterEdit,
                    )
                },
            ),
    ) {
        when {
            builtInKind != null -> {
                IosBuiltInWidgetSurface(
                    kind = builtInKind,
                    spanX = widget.spanX,
                    spanY = widget.spanY,
                    isEditMode = isEditMode,
                    onLongClick = onLongPressEnterEdit,
                    suggestedApps = suggestedApps,
                    iconLoader = iconLoader,
                    iconPackPackage = iconPackPackage,
                    iconOverrides = iconOverrides,
                    customAppLabels = customAppLabels,
                    quickNotes = quickNotes,
                    onLaunchApp = onLaunchApp,
                    onToggleQuickNote = onToggleQuickNote,
                    onAddQuickNote = onAddQuickNote,
                    onDeleteQuickNote = onDeleteQuickNote,
                    worldClockZones = worldClockZones,
                    countdownWidget = countdownWidget,
                    photoWidget = photoWidget,
                    onUpdateWorldClockZones = onUpdateWorldClockZones,
                    onUpdateCountdownWidget = onUpdateCountdownWidget,
                    onUpdatePhotoWidget = onUpdatePhotoWidget,
                    onShowMessage = reportFeedback,
                    appWidgetId = widget.appWidgetId.value,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            widget.status == WidgetStatus.NEEDS_CONFIG && !locallyConfigured -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.surfaceVariant)
                        .border(1.dp, palette.accent.copy(alpha = 0.35f), cardShape)
                        .auroraFocusRing(cardShape)
                        .clickable(
                            enabled = !isEditMode,
                            role = Role.Button,
                            onClickLabel = needsConfigCta,
                        ) {
                            val configIntent = hostManager.createConfigurationIntent(widget.appWidgetId.value)
                            if (configIntent != null) {
                                runCatching { reconfigLauncher.launch(configIntent) }.onFailure {
                                    reportFeedback(errorText)
                                }
                            } else {
                                reportFeedback(rebindNeededText)
                            }
                        }
                        .padding(AuroraSpacing.sm),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = needsConfigCta,
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            widget.status == WidgetStatus.PROVIDER_MISSING || widget.status == WidgetStatus.ERROR || hostViewUnavailable -> {
                val isProviderInstalled = remember(widget.provider.packageName, widget.status) {
                    if (widget.status != WidgetStatus.PROVIDER_MISSING) {
                        false
                    } else {
                        runCatching {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(widget.provider.packageName, 0)
                            true
                        }.getOrDefault(false)
                    }
                }
                val cardMessage = when {
                    widget.status == WidgetStatus.ERROR -> errorText
                    hostViewUnavailable || isProviderInstalled -> rebindNeededText
                    else -> missingText
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.surfaceVariant)
                        .border(1.dp, palette.outline.copy(alpha = 0.3f), cardShape)
                        .padding(AuroraSpacing.sm),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    ) {
                        Text(
                            text = cardMessage,
                            style = AuroraTypography.bodySmall,
                            color = palette.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!isEditMode) {
                            IconButton(
                                onClick = { onRemove(widget.id) },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = removeLabel,
                                    tint = palette.error,
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                key(widget.appWidgetId.value) {
                    val lastAppliedSizeRef = remember(widget.appWidgetId.value) {
                        arrayOfNulls<AppliedWidgetSizeKey>(1)
                    }
                    val latestLongPress by rememberUpdatedState(onLongPressEnterEdit)
                    val longPressCallback = remember { { latestLongPress() } }
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val measuredWidthDp = if (constraints.hasBoundedWidth) {
                            maxWidth.value.toInt().takeIf { it > 0 }
                        } else {
                            null
                        }
                        val measuredHeightDp = if (constraints.hasBoundedHeight) {
                            maxHeight.value.toInt().takeIf { it > 0 }
                        } else {
                            null
                        }
                        AndroidView(
                            factory = { ctx ->
                                lastAppliedSizeRef[0] = null
                                val created = hostManager.createHostView(ctx, widget.appWidgetId.value, hostErrorLabel)
                                if (created == null) {
                                    hostViewUnavailable = true
                                    android.widget.FrameLayout(ctx)
                                } else {
                                    created.setErrorTheme(palette.isDark)
                                    created.setOnLongPressListener(
                                        if (isDragging || isEditMode) null else longPressCallback,
                                    )
                                    created
                                }
                            },
                            update = { view ->
                                (view as? app.aurora.launcher.core.platform.SafeAppWidgetHostView)?.apply {
                                    setErrorTheme(palette.isDark)
                                    val frozen = isDragging || isEditMode
                                    setDragFrozen(frozen)
                                    setOnLongPressListener(if (frozen) null else longPressCallback)
                                }
                                val desiredSize = AppliedWidgetSizeKey(
                                    spanX = widget.spanX,
                                    spanY = widget.spanY,
                                    gridSpec = gridSpec,
                                    widthDp = measuredWidthDp,
                                    heightDp = measuredHeightDp,
                                )
                                if (lastAppliedSizeRef[0] != desiredSize) {
                                    (view as? android.appwidget.AppWidgetHostView)?.let { hostView ->
                                        lastAppliedSizeRef[0] = desiredSize
                                        hostManager.updateWidgetSize(
                                            view = hostView,
                                            appWidgetId = widget.appWidgetId.value,
                                            spanX = widget.spanX,
                                            spanY = widget.spanY,
                                            gridSpec = gridSpec,
                                            widthDp = measuredWidthDp,
                                            heightDp = measuredHeightDp,
                                        )
                                    }
                                }
                            },
                            onRelease = { view ->
                                lastAppliedSizeRef[0] = null
                                (view as? app.aurora.launcher.core.platform.SafeAppWidgetHostView)?.apply {
                                    setDragFrozen(false)
                                    setOnLongPressListener(null)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        if (isEditMode) {
            AuroraRemoveBadge(
                contentDescription = removeLabel,
                onClick = { onRemove(widget.id) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-10).dp, y = (-10).dp),
            )

            if (!isBrokenCard) {
                val resizeLabel = stringResource(R.string.widgets_resize_dialog_title)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(AuroraSpacing.minTouchTarget)
                        .clip(CircleShape)
                        .auroraFocusRing(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = resizeLabel,
                            onClick = { showResizeDialog = true },
                        ),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(palette.surface.copy(alpha = 0.96f))
                            .border(1.dp, palette.outline, CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AspectRatio,
                            contentDescription = resizeLabel,
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }

    if (showResizeDialog) {
        WidgetResizeDialog(
            widget = widget,
            gridSpec = gridSpec,
            onResize = { w, h -> onResize(widget.id, w, h) },
            onDismiss = { showResizeDialog = false },
            boundsOverride = resizeBoundsOverride,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetResizeDialog(
    widget: WorkspaceItem.Widget,
    gridSpec: GridSpec,
    onResize: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
    boundsOverride: Pair<IntRange, IntRange>? = null,
) {
    val palette = AuroraTheme.palette
    val configuration = LocalConfiguration.current
    val isCompactLandscape = configuration.screenWidthDp > configuration.screenHeightDp &&
        configuration.screenHeightDp < 500
    val maxDialogHeight = (configuration.screenHeightDp * 0.88f).coerceAtLeast(240f).dp
    val bounds = remember(
        widget.minSpanX,
        widget.maxSpanX,
        widget.minSpanY,
        widget.maxSpanY,
        gridSpec,
        boundsOverride,
    ) {
        computeEffectiveWidgetResizeBounds(widget, gridSpec, boundsOverride)
    }
    var currentW by remember(widget.spanX, bounds) { mutableIntStateOf(bounds.clampWidth(widget.spanX)) }
    var currentH by remember(widget.spanY, bounds) { mutableIntStateOf(bounds.clampHeight(widget.spanY)) }
    val dialogShape = RoundedCornerShape(AuroraRadii.card)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
                .widthIn(max = if (isCompactLandscape) 480.dp else 380.dp)
                .heightIn(max = maxDialogHeight)
                .fillMaxWidth()
                .clip(dialogShape)
                .background(palette.surface.copy(alpha = 0.98f))
                .border(
                    width = 1.dp,
                    color = if (palette.isDark) palette.glassHairline.copy(alpha = 0.35f) else palette.outline.copy(alpha = 0.35f),
                    shape = dialogShape,
                )
                .padding(if (isCompactLandscape) AuroraSpacing.md else AuroraSpacing.lg),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) AuroraSpacing.sm else AuroraSpacing.md),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.widgets_resize_dialog_title),
                        style = AuroraTypography.titleMedium,
                        color = palette.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismiss,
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

                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) AuroraSpacing.sm else AuroraSpacing.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = "${stringResource(R.string.widgets_resize_current)}: $currentW × $currentH",
                        style = AuroraTypography.bodyMedium,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold,
                    )

                    val allPresets = listOf(
                        Pair(stringResource(R.string.widgets_resize_preset_2x2), Pair(2, 2)),
                        Pair(stringResource(R.string.widgets_resize_preset_4x1), Pair(4, 1)),
                        Pair(stringResource(R.string.widgets_resize_preset_4x2), Pair(4, 2)),
                        Pair(stringResource(R.string.widgets_resize_preset_4x3), Pair(4, 3)),
                        Pair(stringResource(R.string.widgets_resize_preset_4x4), Pair(4, 4)),
                    )
                    val validPresets = remember(allPresets, bounds) {
                        allPresets.filter { (_, dim) -> bounds.allowsPreset(dim.first, dim.second) }
                    }

                    if (validPresets.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.widgets_resize_presets),
                            style = AuroraTypography.labelMedium,
                            color = palette.onSurfaceSecondary,
                            fontWeight = FontWeight.Medium,
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            validPresets.forEach { (label, dim) ->
                                val clampedW = bounds.clampWidth(dim.first)
                                val clampedH = bounds.clampHeight(dim.second)
                                val isSelected = currentW == clampedW && currentH == clampedH
                                val presetShape = RoundedCornerShape(AuroraRadii.input)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = AuroraSpacing.minTouchTarget,
                                            minHeight = AuroraSpacing.minTouchTarget,
                                        )
                                        .clip(presetShape)
                                        .background(if (isSelected) palette.accent else palette.surfaceVariant)
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) palette.accent else palette.outline.copy(alpha = 0.28f),
                                            shape = presetShape,
                                        )
                                        .auroraFocusRing(presetShape)
                                        .clickable(role = Role.Button) {
                                            currentW = clampedW
                                            currentH = clampedH
                                            onResize(clampedW, clampedH)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = AuroraTypography.labelMedium,
                                        color = if (isSelected) palette.onAccent else palette.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.widgets_resize_width),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentW > bounds.minW) {
                                        currentW = bounds.clampWidth(currentW - 1)
                                        onResize(currentW, currentH)
                                    }
                                },
                                enabled = currentW > bounds.minW,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Remove,
                                    contentDescription = stringResource(R.string.widgets_resize_smaller_w),
                                    tint = if (currentW > bounds.minW) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.38f),
                                )
                            }
                            Text(
                                text = "$currentW",
                                style = AuroraTypography.titleMedium,
                                color = palette.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = {
                                    if (currentW < bounds.maxW) {
                                        currentW = bounds.clampWidth(currentW + 1)
                                        onResize(currentW, currentH)
                                    }
                                },
                                enabled = currentW < bounds.maxW,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = stringResource(R.string.widgets_resize_larger_w),
                                    tint = if (currentW < bounds.maxW) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.38f),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.widgets_resize_height),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentH > bounds.minH) {
                                        currentH = bounds.clampHeight(currentH - 1)
                                        onResize(currentW, currentH)
                                    }
                                },
                                enabled = currentH > bounds.minH,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Remove,
                                    contentDescription = stringResource(R.string.widgets_resize_smaller_h),
                                    tint = if (currentH > bounds.minH) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.38f),
                                )
                            }
                            Text(
                                text = "$currentH",
                                style = AuroraTypography.titleMedium,
                                color = palette.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = {
                                    if (currentH < bounds.maxH) {
                                        currentH = bounds.clampHeight(currentH + 1)
                                        onResize(currentW, currentH)
                                    }
                                },
                                enabled = currentH < bounds.maxH,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = stringResource(R.string.widgets_resize_larger_h),
                                    tint = if (currentH < bounds.maxH) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.38f),
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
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
                    Text(
                        text = stringResource(R.string.action_done),
                        style = AuroraTypography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun WidgetStackSlot(
    stack: WorkspaceItem.WidgetStack,
    hostManager: AppWidgetHostManager,
    isEditMode: Boolean,
    isDragging: Boolean,
    gridSpec: GridSpec,
    onActiveIndexChange: (ItemId, Int) -> Unit,
    onResize: (ItemId, Int, Int) -> Unit,
    onRemove: (ItemId) -> Unit,
    onLongPressEnterEdit: () -> Unit,
    modifier: Modifier = Modifier,
    onShowMessage: ((String) -> Unit)? = null,
    onWidgetConfigured: ((AppWidgetId) -> Unit)? = null,
    onReorderStack: ((ItemId, Int, Int) -> Unit)? = null,
    onUnstackWidget: ((ItemId, ItemId) -> Unit)? = null,
    suggestedApps: List<AppEntry> = emptyList(),
    iconLoader: IconCacheAndLoader? = null,
    iconPackPackage: String? = null,
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    quickNotes: List<QuickNoteItem> = emptyList(),
    onLaunchApp: (ComponentKey, android.graphics.Rect?) -> Unit = { _, _ -> },
    onToggleQuickNote: (String) -> Unit = {},
    onAddQuickNote: (String) -> Unit = {},
    onDeleteQuickNote: (String) -> Unit = {},
    worldClockZones: List<String> = emptyList(),
    countdownWidget: CountdownWidgetConfig = CountdownWidgetConfig(),
    photoWidget: PhotoWidgetConfig = PhotoWidgetConfig(),
    onUpdateWorldClockZones: (List<String>) -> Unit = {},
    onUpdateCountdownWidget: (CountdownWidgetConfig) -> Unit = {},
    onUpdatePhotoWidget: (PhotoWidgetConfig) -> Unit = {},
    customAppLabels: Map<String, String> = emptyMap(),
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val count = stack.widgets.size.coerceAtLeast(1)
    val widgetIds = remember(stack.widgets) { stack.widgets.map { it.id } }
    val stackResizeBounds = remember(stack.widgets, gridSpec) {
        GridOccupancyEngine.intersectWidgetStackResizeBounds(stack.widgets, gridSpec)
    }
    val initialPage = stack.activeIndex.coerceIn(0, count - 1)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { count })
    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = AuroraMotion.pagerFlingSnapSpec(),
    )
    val scope = rememberCoroutineScope()
    val nextActionLabel = stringResource(R.string.widgets_stack_next)
    val manageStackCd = stringResource(R.string.widget_stack_manage_cd)
    var showManageDialog by remember(stack.id) { mutableStateOf(false) }
    var isSyncingExternalIndex by remember(stack.id) { mutableStateOf(false) }
    var syncedWidgetIds by remember(stack.id) { mutableStateOf(widgetIds) }
    val latestActiveIndex by rememberUpdatedState(stack.activeIndex)
    val latestCount by rememberUpdatedState(count)
    val latestWidgetIds by rememberUpdatedState(widgetIds)
    val latestOnActiveIndexChange by rememberUpdatedState(onActiveIndexChange)

    LaunchedEffect(stack.widgets.size) {
        if (stack.widgets.size <= 1 && showManageDialog) {
            showManageDialog = false
        }
    }

    LaunchedEffect(stack.activeIndex, widgetIds) {
        val target = stack.activeIndex.coerceIn(0, (widgetIds.size - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            isSyncingExternalIndex = true
            try {
                pagerState.scrollToPage(target)
            } finally {
                syncedWidgetIds = widgetIds
                isSyncingExternalIndex = false
            }
        } else {
            syncedWidgetIds = widgetIds
        }
    }

    LaunchedEffect(stack.id, pagerState) {
        snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (settledPage, isScrolling) ->
                if (isScrolling || isSyncingExternalIndex) return@collect
                if (syncedWidgetIds != latestWidgetIds) return@collect
                val clamped = settledPage.coerceIn(0, (latestCount - 1).coerceAtLeast(0))
                if (clamped != latestActiveIndex) {
                    latestOnActiveIndexChange(stack.id, clamped)
                }
            }
    }

    Box(
        modifier = modifier.semantics {
            if (count > 1) {
                customActions = listOf(
                    CustomAccessibilityAction(nextActionLabel) {
                        scope.launch {
                            val nextPage = (pagerState.currentPage + 1) % count
                            if (reduceMotion) {
                                pagerState.scrollToPage(nextPage)
                            } else {
                                pagerState.animateScrollToPage(
                                    page = nextPage,
                                    animationSpec = AuroraMotion.pagerFlingSnapSpec(),
                                )
                            }
                        }
                        true
                    },
                    CustomAccessibilityAction(manageStackCd) {
                        showManageDialog = true
                        true
                    },
                )
            }
        },
    ) {
        VerticalPager(
            state = pagerState,
            key = { pageIdx -> stack.widgets.getOrNull(pageIdx)?.id?.value ?: pageIdx },
            userScrollEnabled = !isEditMode && !isDragging,
            flingBehavior = pagerFlingBehavior,
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val childWidget = stack.widgets.getOrNull(pageIdx)
            if (childWidget != null) {
                val pageMotionModifier = if (reduceMotion) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                            val absOffset = abs(pageOffset)
                            val depthScale = 1f - (0.06f * absOffset)
                            scaleX = depthScale
                            scaleY = depthScale
                            alpha = 1f - (0.28f * absOffset)
                        }
                }
                WidgetHostSlot(
                    widget = childWidget,
                    hostManager = hostManager,
                    isEditMode = isEditMode,
                    isDragging = isDragging,
                    gridSpec = gridSpec,
                    onResize = { _, w, h -> onResize(stack.id, w, h) },
                    onRemove = { childId -> onRemove(childId) },
                    onLongPressEnterEdit = onLongPressEnterEdit,
                    modifier = pageMotionModifier,
                    onShowMessage = onShowMessage,
                    onWidgetConfigured = onWidgetConfigured,
                    suggestedApps = suggestedApps,
                    iconLoader = iconLoader,
                    iconPackPackage = iconPackPackage,
                    iconOverrides = iconOverrides,
                    customAppLabels = customAppLabels,
                    quickNotes = quickNotes,
                    onLaunchApp = onLaunchApp,
                    onToggleQuickNote = onToggleQuickNote,
                    onAddQuickNote = onAddQuickNote,
                    onDeleteQuickNote = onDeleteQuickNote,
                    worldClockZones = worldClockZones,
                    countdownWidget = countdownWidget,
                    photoWidget = photoWidget,
                    onUpdateWorldClockZones = onUpdateWorldClockZones,
                    onUpdateCountdownWidget = onUpdateCountdownWidget,
                    onUpdatePhotoWidget = onUpdatePhotoWidget,
                    resizeBoundsOverride = stackResizeBounds,
                )
            }
        }

        if (count > 1 && !isEditMode) {
            WidgetStackVerticalDots(
                count = count,
                activeIndex = pagerState.currentPage,
                isScrolling = pagerState.isScrollInProgress,
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp),
            )
        }

        if (isEditMode && count > 1) {
            // BottomStart avoids overlap with TopStart remove badge, TopEnd resize badge, and CenterEnd page dots.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(AuroraSpacing.minTouchTarget)
                    .clip(CircleShape)
                    .auroraFocusRing(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = manageStackCd,
                        onClick = { showManageDialog = true },
                    ),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.surface.copy(alpha = 0.96f))
                        .border(1.dp, palette.outline, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = manageStackCd,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }

    if (showManageDialog && stack.widgets.size > 1) {
        WidgetStackManageDialog(
            stack = stack,
            activeIndex = pagerState.currentPage.coerceIn(0, stack.widgets.lastIndex),
            hostManager = hostManager,
            onSelectActive = { idx ->
                val target = idx.coerceIn(0, stack.widgets.lastIndex)
                onActiveIndexChange(stack.id, target)
                scope.launch {
                    isSyncingExternalIndex = true
                    try {
                        if (reduceMotion) {
                            pagerState.scrollToPage(target)
                        } else {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = AuroraMotion.pagerFlingSnapSpec(),
                            )
                        }
                    } finally {
                        isSyncingExternalIndex = false
                    }
                }
            },
            onMoveUp = { idx ->
                if (idx > 0) {
                    onReorderStack?.invoke(stack.id, idx, idx - 1)
                }
            },
            onMoveDown = { idx ->
                if (idx < stack.widgets.lastIndex) {
                    onReorderStack?.invoke(stack.id, idx, idx + 1)
                }
            },
            onUnstack = { childId ->
                onUnstackWidget?.invoke(stack.id, childId)
            },
            onRemoveChild = { childId ->
                onRemove(childId)
            },
            canReorder = onReorderStack != null,
            canUnstack = onUnstackWidget != null,
            onDismiss = { showManageDialog = false },
        )
    }
}

@Composable
private fun WidgetStackVerticalDots(
    count: Int,
    activeIndex: Int,
    isScrolling: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (isScrolling) 1.0f else 0.85f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 220),
        label = "stackDotsAlpha",
    )
    val pillFill = if (palette.isDark) {
        Color(0x7A0E141E)
    } else {
        Color(0x99FBF9F4)
    }
    val pillRim = if (palette.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color(0xFF11161F).copy(alpha = 0.12f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .graphicsLayer { alpha = indicatorAlpha }
            .clip(CircleShape)
            .background(pillFill)
            .border(0.5.dp, pillRim, CircleShape)
            .padding(vertical = 4.dp, horizontal = 2.5.dp),
    ) {
        for (i in 0 until count) {
            val isActive = i == activeIndex
            val dotHeight by animateDpAsState(
                targetValue = if (isActive) 10.dp else 3.5.dp,
                animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
                label = "stackDotHeight_$i",
            )
            Box(
                modifier = Modifier
                    .size(width = 3.5.dp, height = dotHeight)
                    .clip(CircleShape)
                    .background(
                        if (isActive) {
                            palette.accent
                        } else if (palette.isDark) {
                            Color(0xFF8D98A9)
                        } else {
                            Color(0xFF6E7B8B)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun resolveBuiltInWidgetLabel(kind: BuiltInWidgetKind): String = when (kind) {
    BuiltInWidgetKind.IOS_CLOCK -> stringResource(R.string.ios_widget_builtin_label_clock)
    BuiltInWidgetKind.IOS_WORLD_CLOCK -> stringResource(R.string.ios_widget_builtin_label_world_clock)
    BuiltInWidgetKind.IOS_CALENDAR -> stringResource(R.string.ios_widget_builtin_label_calendar)
    BuiltInWidgetKind.IOS_BATTERIES -> stringResource(R.string.ios_widget_builtin_label_batteries)
    BuiltInWidgetKind.IOS_APP_SUGGESTIONS -> stringResource(R.string.ios_widget_builtin_label_suggestions)
    BuiltInWidgetKind.IOS_NOTES -> stringResource(R.string.ios_widget_builtin_label_notes)
    BuiltInWidgetKind.IOS_PHOTOS -> stringResource(R.string.ios_widget_builtin_label_photos)
    BuiltInWidgetKind.IOS_MEDIA_CONTROLS -> stringResource(R.string.ios_widget_builtin_label_media)
    BuiltInWidgetKind.IOS_FOCUS_TIMER -> stringResource(R.string.ios_widget_builtin_label_focus_timer)
    BuiltInWidgetKind.IOS_COUNTDOWN -> stringResource(R.string.ios_widget_builtin_label_countdown)
    BuiltInWidgetKind.IOS_SHORTCUTS -> stringResource(R.string.ios_widget_builtin_label_shortcuts)
}

internal fun resolveWidgetStackDisplayLabel(
    widget: WorkspaceItem.Widget,
    index: Int,
    resolvedProviderLabel: String? = null,
    fallbackLabel: String = "Widget #${index + 1}",
): String {
    return widget.label.trim().takeIf { it.isNotEmpty() }
        ?: resolvedProviderLabel?.trim()?.takeIf { it.isNotEmpty() }
        ?: fallbackLabel
}

@Composable
private fun WidgetStackManageDialog(
    stack: WorkspaceItem.WidgetStack,
    activeIndex: Int,
    hostManager: AppWidgetHostManager,
    onSelectActive: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onUnstack: (ItemId) -> Unit,
    onRemoveChild: (ItemId) -> Unit,
    canReorder: Boolean,
    canUnstack: Boolean,
    onDismiss: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isCompactLandscape = configuration.screenWidthDp > configuration.screenHeightDp &&
        configuration.screenHeightDp < 500
    val maxListHeight = (configuration.screenHeightDp * 0.54f).coerceIn(140f, 440f).dp
    val moveUpCd = stringResource(R.string.widget_stack_move_up)
    val moveDownCd = stringResource(R.string.widget_stack_move_down)
    val unstackLabel = stringResource(R.string.widget_stack_unstack)
    val removeLabel = stringResource(R.string.action_remove)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
            .widthIn(max = if (isCompactLandscape) 520.dp else 420.dp)
            .fillMaxWidth(),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.widget_stack_manage_title),
                    style = AuroraTypography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.onSurface,
                )
                Text(
                    text = stringResource(R.string.widget_stack_count_label, stack.widgets.size),
                    style = AuroraTypography.bodySmall,
                    color = palette.onSurfaceSecondary,
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                stack.widgets.forEachIndexed { idx, child ->
                    val builtInChildKind = remember(child.provider) {
                        AuroraBuiltInWidget.fromProvider(child.provider)
                    }
                    val builtInLabel = builtInChildKind?.let { resolveBuiltInWidgetLabel(it) }
                    val providerLabel = remember(child.provider, child.appWidgetId.value, builtInLabel) {
                        builtInLabel
                            ?: hostManager.getProviderInfo(child.appWidgetId.value)?.let { info ->
                                runCatching { info.loadLabel(context.packageManager)?.toString() }.getOrNull()
                            }
                    }
                    val displayLabel = resolveWidgetStackDisplayLabel(
                        widget = child,
                        index = idx,
                        resolvedProviderLabel = providerLabel,
                        fallbackLabel = stringResource(R.string.ios_widget_stack_fallback_title, idx + 1),
                    )
                    val isActive = idx == activeIndex
                    val itemShape = RoundedCornerShape(AuroraRadii.input)

                    Column(
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(itemShape)
                            .background(if (isActive) palette.accent.copy(alpha = 0.12f) else palette.surfaceVariant)
                            .border(
                                width = 1.dp,
                                color = if (isActive) palette.accent else palette.outline.copy(alpha = 0.25f),
                                shape = itemShape,
                            )
                            .auroraFocusRing(itemShape)
                            .clickable(role = Role.Button) { onSelectActive(idx) }
                            .padding(horizontal = AuroraSpacing.sm, vertical = AuroraSpacing.xs),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 36.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isActive) palette.accent else palette.surface),
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = AuroraTypography.labelSmall,
                                    color = if (isActive) palette.onAccent else palette.onSurface,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = displayLabel,
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurface,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (canReorder) {
                                    IconButton(
                                        onClick = { onMoveUp(idx) },
                                        enabled = idx > 0,
                                        modifier = Modifier
                                            .defaultMinSize(
                                                minWidth = AuroraSpacing.minTouchTarget,
                                                minHeight = AuroraSpacing.minTouchTarget,
                                            )
                                            .auroraFocusRing(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowUpward,
                                            contentDescription = moveUpCd,
                                            tint = if (idx > 0) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.35f),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveDown(idx) },
                                        enabled = idx < stack.widgets.lastIndex,
                                        modifier = Modifier
                                            .defaultMinSize(
                                                minWidth = AuroraSpacing.minTouchTarget,
                                                minHeight = AuroraSpacing.minTouchTarget,
                                            )
                                            .auroraFocusRing(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowDownward,
                                            contentDescription = moveDownCd,
                                            tint = if (idx < stack.widgets.lastIndex) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.35f),
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (canUnstack) {
                                    TextButton(
                                        onClick = { onUnstack(child.id) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.OpenInNew,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = unstackLabel,
                                            style = AuroraTypography.labelMedium,
                                            color = palette.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveChild(child.id) },
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = AuroraSpacing.minTouchTarget,
                                            minHeight = AuroraSpacing.minTouchTarget,
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = removeLabel,
                                        tint = palette.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}
