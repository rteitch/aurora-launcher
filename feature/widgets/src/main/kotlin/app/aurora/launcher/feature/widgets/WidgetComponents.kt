package app.aurora.launcher.feature.widgets

import android.app.Activity
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.model.AppWidgetId
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.WidgetProviderCandidate
import app.aurora.launcher.core.model.WidgetStatus
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.platform.AppWidgetHostManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

internal fun classifyWidgetCategory(candidate: WidgetProviderCandidate): WidgetCategoryFilter {
    val pkg = candidate.provider.packageName.lowercase()
    val blob = "${candidate.appLabel} ${candidate.widgetLabel} ${candidate.description}".lowercase()
    val isClockOrDate = pkg.contains("clock") ||
        pkg.contains("deskclock") ||
        pkg.contains("calendar") ||
        pkg.contains("weather") ||
        blob.contains("clock") ||
        blob.contains("alarm") ||
        blob.contains("calendar") ||
        blob.contains("weather") ||
        blob.contains("date") ||
        blob.contains("jam") ||
        blob.contains("kalender") ||
        blob.contains("cuaca")
    if (isClockOrDate) return WidgetCategoryFilter.CLOCK

    val isSystem = pkg.startsWith("com.android.") ||
        pkg.startsWith("android.") ||
        pkg.startsWith("com.google.android.gms") ||
        pkg.startsWith("com.google.android.apps.wellbeing") ||
        pkg.startsWith("com.google.android.googlequicksearchbox") ||
        pkg.startsWith("app.aurora.launcher") ||
        blob.contains("battery") ||
        blob.contains("baterai") ||
        blob.contains("settings") ||
        blob.contains("pengaturan") ||
        blob.contains("wellbeing") ||
        blob.contains("storage") ||
        blob.contains("system")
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
): Map<String, List<WidgetProviderCandidate>> {
    val q = query.trim().lowercase()
    val uniqueCandidates = candidates.distinctBy { it.provider.asCompactKey() }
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
                it.widgetLabel.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.provider.packageName.lowercase().contains(q)
        }
    }
    return matched.groupBy { candidate ->
        candidate.appLabel.trim().ifEmpty { candidate.provider.packageName }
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

data class WidgetPickerUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val candidates: List<WidgetProviderCandidate> = emptyList(),
    val showSmartGlanceCandidate: Boolean = false,
    val desktopLocked: Boolean = false,
)

@HiltViewModel
class WidgetPickerViewModel @Inject constructor(
    val hostManager: AppWidgetHostManager,
    private val workspaceRepository: WorkspaceRepository,
    private val settingsRepository: LauncherSettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WidgetPickerUiState())
    val uiState: StateFlow<WidgetPickerUiState> = _uiState.asStateFlow()
    private var lastGridSpec: GridSpec = GridSpec(4, 6, 4)
    private var loadProvidersJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { s ->
                _uiState.update {
                    it.copy(
                        showSmartGlanceCandidate = !s.showSmartHeaderOnPage1,
                        desktopLocked = s.desktopLocked,
                    )
                }
            }
        }
    }

    fun restoreSmartHeader(
        gridSpec: GridSpec = lastGridSpec,
        onComplete: () -> Unit,
    ) {
        if (_uiState.value.desktopLocked) {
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
            _uiState.update { it.copy(isLoading = true) }
            val providers = runCatching {
                hostManager.listInstalledProviders(gridSpec)
            }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isLoading = false,
                    candidates = providers,
                )
            }
        }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun commitPlacedWidget(
        candidate: WidgetProviderCandidate,
        appWidgetId: Int,
        preferredPageId: PageId?,
        gridSpec: GridSpec,
        onComplete: (Boolean) -> Unit,
    ) {
        if (_uiState.value.desktopLocked) {
            hostManager.deleteWidgetId(appWidgetId)
            onComplete(false)
            return
        }
        viewModelScope.launch {
            val itemId = workspaceRepository.placeWidget(
                candidate = candidate,
                appWidgetId = AppWidgetId(appWidgetId),
                preferredPageId = preferredPageId,
                gridSpec = gridSpec,
                needsConfig = false,
                reservePage0TopRow = !uiState.value.showSmartGlanceCandidate,
            )
            if (itemId == null) {
                hostManager.deleteWidgetId(appWidgetId)
                onComplete(false)
            } else {
                onComplete(true)
            }
        }
    }
}

@Composable
fun WidgetPickerOverlay(
    visible: Boolean,
    glassTier: GlassTier,
    gridSpec: GridSpec,
    preferredPageId: PageId?,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: WidgetPickerViewModel = hiltViewModel(),
) {
    LaunchedEffect(visible) {
        if (!visible) {
            viewModel.updateQuery("")
        }
    }

    if (!visible) return

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reduceMotion = AuroraTheme.reduceMotion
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
        viewModel.updateQuery("")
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
                            dragOffsetY.animateTo(0f, AuroraMotion.defaultSpring())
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
                        dragOffsetY.animateTo(0f, AuroraMotion.defaultSpring())
                    }
                }
            },
        )
    }

    BackHandler(onBack = dismissWithClear)

    LaunchedEffect(Unit) {
        dragOffsetY.snapTo(0f)
        viewModel.updateQuery(localQuery.text)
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

    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
    val addedNotice = stringResource(R.string.home_grid_added_notice)
    val fullNotice = stringResource(R.string.home_grid_full_notice)
    val lockedNotice = stringResource(R.string.home_grid_locked_notice)
    val errorNotice = stringResource(R.string.widgets_error_card)
    val auroraAppName = stringResource(R.string.aurora_app_name)
    val smartGlanceTitle = stringResource(R.string.smart_glance_widget_title)
    val smartGlanceDesc = stringResource(R.string.smart_glance_widget_desc)
    var selectedCategory by rememberSaveable { mutableStateOf(WidgetCategoryFilter.ALL) }

    LaunchedEffect(gridSpec) {
        viewModel.loadProviders(gridSpec)
    }

    var pendingCandidate by remember { mutableStateOf<WidgetProviderCandidate?>(null) }
    var pendingWidgetId by remember { mutableIntStateOf(-1) }

    val configLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val cand = pendingCandidate
        val wId = pendingWidgetId
        pendingCandidate = null
        pendingWidgetId = -1
        if (result.resultCode == Activity.RESULT_OK && cand != null && wId > 0) {
            viewModel.commitPlacedWidget(cand, wId, preferredPageId, gridSpec) { ok ->
                onShowMessage(if (ok) addedNotice else fullNotice)
                dismissWithClear()
            }
        } else if (wId > 0) {
            viewModel.hostManager.deleteWidgetId(wId)
        }
    }

    val bindLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val cand = pendingCandidate
        val wId = pendingWidgetId
        if (result.resultCode == Activity.RESULT_OK && cand != null && wId > 0) {
            val configIntent = viewModel.hostManager.createConfigurationIntent(wId)
            if (configIntent != null) {
                runCatching { configLauncher.launch(configIntent) }.onFailure {
                    viewModel.hostManager.deleteWidgetId(wId)
                    pendingCandidate = null
                    pendingWidgetId = -1
                    onShowMessage(errorNotice)
                }
            } else {
                pendingCandidate = null
                pendingWidgetId = -1
                viewModel.commitPlacedWidget(cand, wId, preferredPageId, gridSpec) { ok ->
                    onShowMessage(if (ok) addedNotice else fullNotice)
                    dismissWithClear()
                }
            }
        } else {
            if (wId > 0) viewModel.hostManager.deleteWidgetId(wId)
            pendingCandidate = null
            pendingWidgetId = -1
        }
    }

    val filteredGroups = remember(state.candidates, localQuery.text, selectedCategory) {
        groupAndFilterWidgetCandidates(
            candidates = state.candidates,
            query = localQuery.text,
            category = selectedCategory,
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

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.54f))
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .imePadding()
            .focusRequester(focusRequester)
            .focusable()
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
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissWithClear,
            ),
    ) {
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val searchPillShape = CircleShape
        val searchPillBorderBrush = remember(palette.isDark, palette.glassHairline, palette.outline) {
            Brush.verticalGradient(
                colors = if (palette.isDark) {
                    listOf(
                        palette.glassHairline.copy(alpha = 0.42f),
                        palette.outline.copy(alpha = 0.30f),
                    )
                } else {
                    listOf(
                        palette.glassHairline.copy(alpha = 0.85f),
                        palette.outline.copy(alpha = 0.35f),
                    )
                },
            )
        }
        Column(
            modifier = Modifier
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                    .clip(searchPillShape)
                    .background(
                        palette.surfaceVariant.copy(
                            alpha = if (palette.isDark) 0.88f else 0.92f,
                        ),
                    )
                    .border(width = 1.dp, brush = searchPillBorderBrush, shape = searchPillShape)
                    .auroraFocusRing(searchPillShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        runCatching { searchFocusRequester.requestFocus() }
                        keyboardController?.show()
                    }
                    .padding(
                        start = AuroraSpacing.md,
                        end = if (localQuery.text.isNotEmpty()) AuroraSpacing.xs else AuroraSpacing.md,
                    ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp),
                ) {
                    if (localQuery.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.widgets_search_placeholder),
                            style = AuroraTypography.bodyLarge,
                            color = palette.onSurfaceSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = localQuery,
                        onValueChange = { next ->
                            val textChanged = next.text != localQuery.text
                            localQuery = next
                            if (textChanged) {
                                viewModel.updateQuery(next.text)
                            }
                        },
                        singleLine = true,
                        textStyle = AuroraTypography.bodyLarge.copy(color = palette.onSurface),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester),
                    )
                }
                if (localQuery.text.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            localQuery = TextFieldValue("")
                            viewModel.updateQuery("")
                        },
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = 44.dp,
                                minHeight = 44.dp,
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
            }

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
                                color = if (isSelected) palette.accent else palette.outline.copy(alpha = 0.35f),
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

            when {
                state.isLoading -> {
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
                                text = stringResource(R.string.widgets_loading),
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurfaceSecondary,
                            )
                        }
                    }
                }

                filteredGroups.isEmpty() && !showSmartGlanceItem -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = AuroraSpacing.lg),
                    ) {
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

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(pickerColumns),
                        contentPadding = PaddingValues(bottom = AuroraSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(dismissImeOnUserScroll),
                    ) {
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
                                            viewModel.restoreSmartHeader(gridSpec) {
                                                onShowMessage(addedNotice)
                                                dismissWithClear()
                                            }
                                        }
                                    },
                                )
                            }
                        }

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
                            items(list, key = { it.provider.asCompactKey() }) { candidate ->
                                WidgetCandidateCard(
                                    candidate = candidate,
                                    hostManager = viewModel.hostManager,
                                    onAddWidget = {
                                        if (state.desktopLocked) {
                                            onShowMessage(lockedNotice)
                                            return@WidgetCandidateCard
                                        }
                                        val allocated = viewModel.hostManager.allocateWidgetId()
                                        if (allocated > 0) {
                                            val boundNow = viewModel.hostManager.bindWidgetIfAllowed(allocated, candidate)
                                            if (boundNow) {
                                                val cfg = viewModel.hostManager.createConfigurationIntent(allocated)
                                                if (cfg != null) {
                                                    pendingCandidate = candidate
                                                    pendingWidgetId = allocated
                                                    runCatching { configLauncher.launch(cfg) }.onFailure {
                                                        viewModel.hostManager.deleteWidgetId(allocated)
                                                        pendingCandidate = null
                                                        pendingWidgetId = -1
                                                        onShowMessage(errorNotice)
                                                    }
                                                } else {
                                                    viewModel.commitPlacedWidget(
                                                        candidate,
                                                        allocated,
                                                        preferredPageId,
                                                        gridSpec,
                                                    ) { ok ->
                                                        onShowMessage(if (ok) addedNotice else fullNotice)
                                                        dismissWithClear()
                                                    }
                                                }
                                            } else {
                                                pendingCandidate = candidate
                                                pendingWidgetId = allocated
                                                val bindIntent = viewModel.hostManager.createBindWidgetIntent(allocated, candidate)
                                                runCatching { bindLauncher.launch(bindIntent) }.onFailure {
                                                    viewModel.hostManager.deleteWidgetId(allocated)
                                                    pendingCandidate = null
                                                    pendingWidgetId = -1
                                                    onShowMessage(errorNotice)
                                                }
                                            }
                                        } else {
                                            onShowMessage(errorNotice)
                                        }
                                    },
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
                text = stringResource(R.string.widgets_add_button),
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
    var previewBitmap by remember(candidate.provider) { mutableStateOf<Bitmap?>(null) }
    var appIconBitmap by remember(candidate.provider) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(candidate.provider) {
        withContext(Dispatchers.IO) {
            previewBitmap = hostManager.loadWidgetPreview(candidate)
            appIconBitmap = hostManager.loadWidgetAppIcon(candidate)
        }
    }

    val previewImage = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
    val appIconImage = remember(appIconBitmap) { appIconBitmap?.asImageBitmap() }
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
) {
    val palette = AuroraTheme.palette
    val context = LocalContext.current
    val errorText = stringResource(R.string.widgets_error_card)
    val missingText = stringResource(R.string.widgets_missing_provider)
    val rebindNeededText = stringResource(R.string.widgets_rebind_needed)
    val needsConfigCta = stringResource(R.string.widgets_needs_config_cta)
    val cardShape = RoundedCornerShape(22.dp)
    var showResizeDialog by remember { mutableStateOf(false) }
    var locallyConfigured by remember(widget.id, widget.appWidgetId.value, widget.status) {
        mutableStateOf(false)
    }
    var hostViewUnavailable by remember(widget.id, widget.appWidgetId.value, widget.status, locallyConfigured) {
        mutableStateOf(
            (widget.status == WidgetStatus.ACTIVE || locallyConfigured) &&
                hostManager.getProviderInfo(widget.appWidgetId.value) == null,
        )
    }

    val reconfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            locallyConfigured = true
            hostViewUnavailable = hostManager.getProviderInfo(widget.appWidgetId.value) == null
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
    val resizeBounds = remember(widget.minSpanX, widget.maxSpanX, widget.minSpanY, widget.maxSpanY, gridSpec) {
        computeWidgetResizeBounds(widget, gridSpec)
    }

    val reduceMotion = AuroraTheme.reduceMotion
    val rotationAnim = if (isEditMode && !reduceMotion) {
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
    } else {
        null
    }

    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotationAnim?.value ?: 0f }
            .clip(cardShape)
            .semantics {
                customActions = buildList {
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
                    add(CustomAccessibilityAction(removeLabel) { onRemove(widget.id); true })
                }
            }
            .then(
                if (isEditMode) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = onLongPressEnterEdit,
                    )
                }
            ),
    ) {
        when {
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

            else -> {
                key(widget.appWidgetId.value) {
                    AndroidView(
                        factory = { ctx ->
                            val created = hostManager.createHostView(ctx, widget.appWidgetId.value, errorText)
                            if (created == null) {
                                hostViewUnavailable = true
                                android.widget.FrameLayout(ctx)
                            } else {
                                created
                            }
                        },
                        update = { view ->
                            (view as? app.aurora.launcher.core.platform.SafeAppWidgetHostView)
                                ?.setDragFrozen(isDragging || isEditMode)
                            (view as? android.appwidget.AppWidgetHostView)?.let { hostView ->
                                hostManager.updateWidgetSize(
                                    view = hostView,
                                    appWidgetId = widget.appWidgetId.value,
                                    spanX = widget.spanX,
                                    spanY = widget.spanY,
                                    gridSpec = gridSpec,
                                )
                            }
                        },
                        onRelease = { view ->
                            (view as? app.aurora.launcher.core.platform.SafeAppWidgetHostView)
                                ?.setDragFrozen(false)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        if (isEditMode) {
            AuroraRemoveBadge(
                contentDescription = removeLabel,
                onClick = { onRemove(widget.id) },
                modifier = Modifier.align(Alignment.TopStart),
            )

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

    if (showResizeDialog) {
        WidgetResizeDialog(
            widget = widget,
            gridSpec = gridSpec,
            onResize = { w, h -> onResize(widget.id, w, h) },
            onDismiss = { showResizeDialog = false },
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
) {
    val palette = AuroraTheme.palette
    val configuration = LocalConfiguration.current
    val isCompactLandscape = configuration.screenWidthDp > configuration.screenHeightDp &&
        configuration.screenHeightDp < 500
    val maxDialogHeight = (configuration.screenHeightDp * 0.88f).coerceAtLeast(240f).dp
    val bounds = remember(widget.minSpanX, widget.maxSpanX, widget.minSpanY, widget.maxSpanY, gridSpec) {
        computeWidgetResizeBounds(widget, gridSpec)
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
) {
    val palette = AuroraTheme.palette
    val count = stack.widgets.size.coerceAtLeast(1)
    val initialPage = stack.activeIndex.coerceIn(0, count - 1)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { count })
    val scope = rememberCoroutineScope()
    val nextActionLabel = stringResource(R.string.widgets_stack_next)
    val manageStackCd = stringResource(R.string.widget_stack_manage_cd)
    var showManageDialog by remember(stack.id) { mutableStateOf(false) }

    LaunchedEffect(stack.widgets.size) {
        if (stack.widgets.size <= 1 && showManageDialog) {
            showManageDialog = false
        }
    }

    LaunchedEffect(stack.activeIndex, count) {
        val target = stack.activeIndex.coerceIn(0, count - 1)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(pagerState.settledPage, count) {
        val clamped = pagerState.settledPage.coerceIn(0, count - 1)
        if (clamped != stack.activeIndex) {
            onActiveIndexChange(stack.id, clamped)
        }
    }

    Box(
        modifier = modifier.semantics {
            if (count > 1) {
                customActions = listOf(
                    CustomAccessibilityAction(nextActionLabel) {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + 1) % count)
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
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val childWidget = stack.widgets.getOrNull(pageIdx)
            if (childWidget != null) {
                WidgetHostSlot(
                    widget = childWidget,
                    hostManager = hostManager,
                    isEditMode = isEditMode,
                    isDragging = isDragging,
                    gridSpec = gridSpec,
                    onResize = { _, w, h -> onResize(stack.id, w, h) },
                    onRemove = { childId -> onRemove(childId) },
                    onLongPressEnterEdit = onLongPressEnterEdit,
                    modifier = Modifier.fillMaxSize(),
                    onShowMessage = onShowMessage,
                    onWidgetConfigured = onWidgetConfigured,
                )
            }
        }

        if (count > 1) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .clip(CircleShape)
                    .background(palette.surface.copy(alpha = 0.88f))
                    .border(0.75.dp, palette.outline.copy(alpha = 0.35f), CircleShape)
                    .padding(vertical = 6.dp, horizontal = 3.dp),
            ) {
                for (i in 0 until count) {
                    Box(
                        modifier = Modifier
                            .size(if (i == pagerState.currentPage) 6.dp else 4.dp)
                            .clip(CircleShape)
                            .background(
                                if (i == pagerState.currentPage) palette.accent else palette.onSurfaceSecondary,
                            ),
                    )
                }
            }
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
                scope.launch {
                    pagerState.animateScrollToPage(idx)
                }
                onActiveIndexChange(stack.id, idx)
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

internal fun resolveWidgetStackDisplayLabel(
    widget: WorkspaceItem.Widget,
    index: Int,
    resolvedProviderLabel: String? = null,
): String {
    return widget.label.trim().takeIf { it.isNotEmpty() }
        ?: resolvedProviderLabel?.trim()?.takeIf { it.isNotEmpty() }
        ?: "Widget #${index + 1}"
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
                    val providerLabel = remember(child.appWidgetId.value) {
                        hostManager.getProviderInfo(child.appWidgetId.value)?.let { info ->
                            runCatching { info.loadLabel(context.packageManager)?.toString() }.getOrNull()
                        }
                    }
                    val displayLabel = resolveWidgetStackDisplayLabel(child, idx, providerLabel)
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
