package app.aurora.launcher.feature.home

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.format.DateFormat as AndroidDateFormat
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.SwipeUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.core.designsystem.AppIconTile
import app.aurora.launcher.core.designsystem.AuroraDarkPalette
import app.aurora.launcher.core.designsystem.AuroraLightPalette
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraRemoveBadge
import app.aurora.launcher.core.designsystem.AuroraSearchPill
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.GlassSurface
import app.aurora.launcher.core.designsystem.IconOverridePickerDialog
import app.aurora.launcher.core.designsystem.AuroraSystemClockBatteryState
import app.aurora.launcher.core.designsystem.LocalAuroraPalette
import app.aurora.launcher.core.designsystem.LocalAuroraSystemClockBattery
import app.aurora.launcher.core.designsystem.LocalEditJiggleAngle
import app.aurora.launcher.core.designsystem.ProceduralWallpaperCanvas
import app.aurora.launcher.core.designsystem.ProceduralWallpaperDockBackdrop
import app.aurora.launcher.core.designsystem.ProceduralWallpaperForegroundDepthLayer
import app.aurora.launcher.core.designsystem.RenameAppDialog
import app.aurora.launcher.core.designsystem.resolveWallpaperAdaptivePalette
import app.aurora.launcher.core.data.usecase.LaunchTarget
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.SquircleShape
import app.aurora.launcher.core.designsystem.WallpaperLabelBackdropMode
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.AppLibraryClassifier
import app.aurora.launcher.core.model.AppSwipeActionType
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.ContainerPlacement
import app.aurora.launcher.core.model.DoubleTapAction
import app.aurora.launcher.core.model.DragSessionState
import app.aurora.launcher.core.model.DropTarget
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.GridOccupancyEngine
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.HomeLayoutStyle
import app.aurora.launcher.core.model.HomeUiMode
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.IconShapeOption
import app.aurora.launcher.core.model.IconVisualStyle
import app.aurora.launcher.core.model.ItemId
import app.aurora.launcher.core.model.LauncherSettings
import app.aurora.launcher.core.model.LauncherStylePreset
import app.aurora.launcher.core.model.LeafPlacement
import app.aurora.launcher.core.model.LibraryGroup
import app.aurora.launcher.core.model.PageId
import app.aurora.launcher.core.model.PageSortOrder
import app.aurora.launcher.core.model.PerAppSwipeAction
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.SwipeDownAction
import app.aurora.launcher.core.model.SwipeUpAction
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.model.WallpaperStyle
import app.aurora.launcher.core.model.WorkspaceItem
import app.aurora.launcher.core.model.WorkspacePage
import app.aurora.launcher.core.platform.DefaultAppResolver
import app.aurora.launcher.core.platform.DepthTiltState
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.SystemWallpaperPreviewInfo
import app.aurora.launcher.core.platform.rememberAppIcon
import app.aurora.launcher.core.platform.rememberShortcutIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private class PlainRef<T>(var value: T)

private data class DragPreviewDesktopCell(
    val pageId: PageId,
    val cellX: Int,
    val cellY: Int,
    val spanX: Int,
    val spanY: Int,
)

@Stable
private class HomeDragOverlayState {
    var pointerWindowPos by mutableStateOf(Offset.Zero)
    var grabOffset by mutableStateOf(Offset.Zero)
    var draggedSizePx by mutableStateOf(Size.Zero)
    var previewDesktopCell by mutableStateOf<DragPreviewDesktopCell?>(null)
    var previewDockRank by mutableStateOf<Int?>(null)

    // Hover-merge state lives here (not in HomeScreen root locals) so hover changes never recompose the root.
    var hoveredItemId by mutableStateOf<ItemId?>(null)
    var hoverStartTimeMs by mutableStateOf(0L)
    var isHoverHaloActive by mutableStateOf(false)

    fun startDrag(
        pointerWindowPos: Offset,
        grabOffset: Offset,
        itemSizePx: Size,
    ) {
        this.pointerWindowPos = pointerWindowPos
        this.grabOffset = grabOffset
        this.draggedSizePx = itemSizePx
        this.previewDesktopCell = null
        this.previewDockRank = null
        clearHover()
    }

    fun clearHover() {
        hoveredItemId = null
        hoverStartTimeMs = 0L
        isHoverHaloActive = false
    }

    fun clear() {
        pointerWindowPos = Offset.Zero
        grabOffset = Offset.Zero
        draggedSizePx = Size.Zero
        previewDesktopCell = null
        previewDockRank = null
        clearHover()
    }
}

@Stable
private class HomeQuickSheetState {
    var showQuickCustomizeSheet by mutableStateOf(false)
    var showQuickWallpaperSheet by mutableStateOf(false)
}

@Stable
private class AppLibraryPrewarmState {
    var hasMounted by mutableStateOf(false)
}

@Composable
private fun AppLibraryPageMountSlot(
    prewarmState: AppLibraryPrewarmState,
    appLibrarySlot: @Composable () -> Unit,
) {
    if (prewarmState.hasMounted) {
        appLibrarySlot()
    } else {
        Box(modifier = Modifier.fillMaxSize())
    }
}

private fun LayoutCoordinates?.safeBoundsInWindow(): Rect? =
    this?.takeIf { it.isAttached }?.boundsInWindow()

private fun LayoutCoordinates?.safePositionInWindow(): Offset =
    this?.takeIf { it.isAttached }?.positionInWindow() ?: Offset.Zero

@Composable
private fun rememberLiveClockAndBattery(context: Context): State<AuroraSystemClockBatteryState> {
    val lifecycleOwner = LocalLifecycleOwner.current
    val clockState = remember {
        mutableStateOf(
            AuroraSystemClockBatteryState(
                epochMinute = System.currentTimeMillis() / 60_000L,
                epochDay = LocalDate.now().toEpochDay(),
                batteryPercent = null,
                isCharging = false,
                refreshNonce = 0,
            ),
        )
    }

    DisposableEffect(context, lifecycleOwner) {
        val mainHandler = Handler(Looper.getMainLooper())
        var registered = false
        var lifecycleActive = false

        fun parseBattery(intent: Intent?): Pair<Int?, Boolean> {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
            } else {
                clockState.value.batteryPercent
            }
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = if (status >= 0) {
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            } else {
                clockState.value.isCharging
            }
            return pct to charging
        }

        fun updateFromBatteryIntent(intent: Intent?) {
            val (pct, charging) = parseBattery(intent)
            val cur = clockState.value
            if (cur.batteryPercent != pct || cur.isCharging != charging) {
                clockState.value = cur.copy(batteryPercent = pct, isCharging = charging)
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_CHANGED -> updateFromBatteryIntent(intent)
                    Intent.ACTION_TIME_TICK -> {
                        val nowMinute = System.currentTimeMillis() / 60_000L
                        val nowDay = LocalDate.now().toEpochDay()
                        val cur = clockState.value
                        if (cur.epochMinute != nowMinute || cur.epochDay != nowDay) {
                            clockState.value = cur.copy(
                                epochMinute = nowMinute,
                                epochDay = nowDay,
                            )
                        }
                    }
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_DATE_CHANGED,
                    -> {
                        val nowMinute = System.currentTimeMillis() / 60_000L
                        val nowDay = LocalDate.now().toEpochDay()
                        val cur = clockState.value
                        clockState.value = cur.copy(
                            epochMinute = nowMinute,
                            epochDay = nowDay,
                            refreshNonce = cur.refreshNonce + 1,
                        )
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }

        fun registerIfNeeded() {
            if (registered || !lifecycleActive) return
            val stickyBattery = runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }.getOrNull()
            registered = true
            val nowMinute = System.currentTimeMillis() / 60_000L
            val nowDay = LocalDate.now().toEpochDay()
            val (pct, charging) = parseBattery(stickyBattery)
            val cur = clockState.value
            if (
                cur.epochMinute != nowMinute ||
                cur.epochDay != nowDay ||
                cur.batteryPercent != pct ||
                cur.isCharging != charging
            ) {
                clockState.value = cur.copy(
                    epochMinute = nowMinute,
                    epochDay = nowDay,
                    batteryPercent = pct,
                    isCharging = charging,
                    refreshNonce = cur.refreshNonce + 1,
                )
            }
        }

        val deferredRegisterRunnable = Runnable { registerIfNeeded() }

        fun scheduleRegister() {
            lifecycleActive = true
            mainHandler.removeCallbacks(deferredRegisterRunnable)
            mainHandler.post(deferredRegisterRunnable)
        }

        fun unregisterIfNeeded() {
            lifecycleActive = false
            mainHandler.removeCallbacks(deferredRegisterRunnable)
            if (!registered) return
            runCatching { context.unregisterReceiver(receiver) }
            registered = false
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> scheduleRegister()
                Lifecycle.Event.ON_STOP -> unregisterIfNeeded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            scheduleRegister()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregisterIfNeeded()
        }
    }

    return clockState
}

@Composable
private fun HomeDefaultPageBackHandler(
    pagerState: PagerState,
    defaultHomePageIndex: Int,
    onNavigateToDefault: () -> Unit,
) {
    val isNotOnDefaultHomePage by remember(pagerState, defaultHomePageIndex) {
        derivedStateOf { pagerState.currentPage != defaultHomePageIndex }
    }
    if (isNotOnDefaultHomePage) {
        BackHandler(onBack = onNavigateToDefault)
    }
}

private suspend fun PagerState.scrollToPageRespectingMotion(
    page: Int,
    reduceMotion: Boolean,
) {
    if (reduceMotion) {
        scrollToPage(page)
    } else {
        animateScrollToPage(page, animationSpec = AuroraMotion.pagerFlingSnapSpec())
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    isTabletViewport: Boolean,
    isDefaultHome: Boolean,
    glassTier: GlassTier,
    badgeCounts: Map<String, Int>,
    homeButtonSignal: Int,
    depthTiltX: Float = 0f,
    depthTiltY: Float = 0f,
    onRequestSetDefaultHome: () -> Unit,
    onLaunchApp: (ComponentKey, android.graphics.Rect?) -> Unit,
    onLaunchShortcut: (LaunchTarget) -> Unit = {},
    onOpenFolder: (ItemId) -> Unit,
    onOpenSpotlight: (String) -> Unit = {},
    onOpenControlPanel: () -> Unit,
    onExpandNotificationShade: () -> Unit = {},
    onOpenWidgetPicker: (app.aurora.launcher.core.model.PageId?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIconSettings: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    onDoubleTapAction: ((DoubleTapAction) -> Unit)? = null,
    onAppLibraryPageChanged: (Boolean) -> Unit = {},
    onWallpaperParallaxChanged: (Float) -> Unit = {},
    onOpenAppLibraryModal: () -> Unit = {},
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    onAuthenticateBiometric: suspend (title: String, subtitle: String) -> Boolean = { _, _ -> true },
    folderTileSlot: @Composable (
        folder: WorkspaceItem.Folder,
        iconSize: Dp,
        showLabel: Boolean,
        isEditMode: Boolean,
        useWallpaperScrim: Boolean,
        a11yActions: List<CustomAccessibilityAction>,
        onClick: () -> Unit,
        onLongClick: () -> Unit,
        onRemoveClick: (() -> Unit)?,
    ) -> Unit,
    widgetSlot: @Composable (
        widget: WorkspaceItem.Widget,
        isEditMode: Boolean,
        isDragging: Boolean,
        onEnterEdit: () -> Unit,
        modifier: Modifier,
    ) -> Unit,
    widgetStackSlot: @Composable (
        stack: WorkspaceItem.WidgetStack,
        isEditMode: Boolean,
        isDragging: Boolean,
        onEnterEdit: () -> Unit,
        modifier: Modifier,
    ) -> Unit,
    appLibrarySlot: @Composable () -> Unit,
    depthTiltState: State<DepthTiltState>? = null,
    wallpaperParallaxState: MutableFloatState? = null,
    isCustomWallpaperAvailable: Boolean? = null,
    systemWallpaperIsLight: Boolean? = null,
    systemWallpaperPreview: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
    onOpenSystemWallpaperPicker: (() -> Unit)? = null,
    onOpenLiveWallpaperPicker: (() -> Unit)? = null,
    suppressDockBackdropBlur: Boolean = false,
    requestedScrollPageIndex: Int? = null,
    onRequestedScrollHandled: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    LaunchedEffect(isTabletViewport) {
        viewModel.updateViewportTabletFlag(isTabletViewport)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val edgeThresholdPx = with(density) { 48.dp.toPx() }
    val scope = rememberCoroutineScope()
    val canUndo = state.canUndo
    val canRedo = state.canRedo
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val homeFocusRequester = remember { FocusRequester() }
    fun launchSpotlight(query: String = "") {
        onOpenSpotlight(query)
    }
    val lockedNotice = stringResource(R.string.home_grid_locked_notice)
    val tryEnterEditMode: () -> Unit = {
        if (state.settings.desktopLocked) {
            onShowMessage(lockedNotice)
        } else {
            viewModel.enterEditMode()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { homeFocusRequester.requestFocus() }
    }

    val isEditMode = state.mode is HomeUiMode.EditMode
    val activeDrag = (state.mode as? HomeUiMode.EditMode)?.dragSession
    val isDragging = activeDrag != null

    var showPageManagement by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    val showEditChrome = HomeLayoutMetricsCalculator.shouldShowEditChrome(
        isEditMode = isEditMode,
        showPageManagement = showPageManagement,
    )
    val quickSheetState = remember { HomeQuickSheetState() }
    var pendingScrollPageId by remember { mutableStateOf<PageId?>(null) }

    val allWorkspacePages = state.workspace.pages
    val hiddenPageIds = state.settings.hiddenPageIds
    val workspacePages = remember(allWorkspacePages, hiddenPageIds) {
        val visible = allWorkspacePages.filter { it.id.value !in hiddenPageIds }
        if (visible.isEmpty() && allWorkspacePages.isNotEmpty()) {
            listOf(allWorkspacePages.first())
        } else {
            visible
        }
    }
    val showAppLibrary = state.settings.showAppLibraryPage
    val smartHeaderPageId = if (state.settings.showSmartHeaderOnPage1) {
        workspacePages.firstOrNull()?.id
    } else {
        null
    }
    val defaultHomePageIndex = remember(workspacePages, state.settings.defaultHomePageId) {
        workspacePages.indexOfFirst { it.id.value == state.settings.defaultHomePageId }
            .takeIf { it >= 0 } ?: 0
    }
    val totalPagerPages = workspacePages.size + if (showAppLibrary) 1 else 0
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPagerPages.coerceAtLeast(1) })
    var savedPageIndex by rememberSaveable { mutableIntStateOf(-1) }
    var hasInitializedPage by remember { mutableStateOf(false) }

    var settledOnAppLibrary by remember { mutableStateOf(false) }
    LaunchedEffect(isEditMode, workspacePages.size) {
        if (isEditMode && workspacePages.isNotEmpty() && pagerState.currentPage >= workspacePages.size) {
            settledOnAppLibrary = false
            onAppLibraryPageChanged(false)
            pagerState.scrollToPage(workspacePages.lastIndex.coerceAtLeast(0))
        }
    }
    val appLibraryPrewarmState = remember { AppLibraryPrewarmState() }
    LaunchedEffect(showAppLibrary, pagerState, workspacePages.size) {
        if (!showAppLibrary) {
            appLibraryPrewarmState.hasMounted = false
            return@LaunchedEffect
        }
        if (appLibraryPrewarmState.hasMounted) return@LaunchedEffect
        val appLibIdx = workspacePages.size
        val swipeTrigger = launch {
            snapshotFlow {
                pagerState.currentPage == appLibIdx ||
                    pagerState.targetPage == appLibIdx ||
                    abs((pagerState.currentPage + pagerState.currentPageOffsetFraction) - appLibIdx) < 0.85f
            }.first { it }
            appLibraryPrewarmState.hasMounted = true
        }
        delay(900L)
        appLibraryPrewarmState.hasMounted = true
        swipeTrigger.cancel()
    }
    var pagerBeyondViewportCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        pagerBeyondViewportCount = 1
    }

    LaunchedEffect(state.isLoading, workspacePages.size, defaultHomePageIndex) {
        if (!state.isLoading && !hasInitializedPage && workspacePages.isNotEmpty()) {
            val target = when {
                savedPageIndex in 0 until totalPagerPages -> savedPageIndex
                state.settings.defaultHomePageId != null ->
                    defaultHomePageIndex.coerceIn(0, (totalPagerPages - 1).coerceAtLeast(0))
                else -> 0
            }
            hasInitializedPage = true
            savedPageIndex = target
            if (pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(workspacePages, pendingScrollPageId) {
        val targetId = pendingScrollPageId ?: return@LaunchedEffect
        val idx = workspacePages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            pendingScrollPageId = null
            pagerState.scrollToPageRespectingMotion(idx, reduceMotion)
        }
    }

    LaunchedEffect(requestedScrollPageIndex, workspacePages.size) {
        val targetIdx = requestedScrollPageIndex ?: return@LaunchedEffect
        if (targetIdx in workspacePages.indices) {
            onRequestedScrollHandled()
            pagerState.scrollToPageRespectingMotion(targetIdx, reduceMotion)
        } else if (workspacePages.isNotEmpty()) {
            delay(500L)
            val clampedIdx = targetIdx.coerceIn(0, workspacePages.lastIndex)
            onRequestedScrollHandled()
            pagerState.scrollToPageRespectingMotion(clampedIdx, reduceMotion)
        }
    }

    if (isEditMode) {
        BackHandler {
            if (showSortSheet) {
                showSortSheet = false
            } else if (showPageManagement) {
                showPageManagement = false
            } else {
                viewModel.exitEditMode()
            }
        }
    } else {
        HomeDefaultPageBackHandler(
            pagerState = pagerState,
            defaultHomePageIndex = defaultHomePageIndex,
            onNavigateToDefault = {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                scope.launch {
                    pagerState.scrollToPageRespectingMotion(defaultHomePageIndex, reduceMotion)
                }
            },
        )
    }

    LaunchedEffect(pagerState, state.isLoading, hasInitializedPage, showAppLibrary, workspacePages.size, totalPagerPages) {
        var wasOnAppLibrary = showAppLibrary && pagerState.currentPage == workspacePages.size
        snapshotFlow { pagerState.currentPage }.collect { curPage ->
            if (!state.isLoading && hasInitializedPage && workspacePages.isNotEmpty() && curPage in 0 until totalPagerPages) {
                savedPageIndex = curPage
            }
            val nowOnAppLibrary = showAppLibrary && curPage == workspacePages.size
            if (wasOnAppLibrary && !nowOnAppLibrary) {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
            wasOnAppLibrary = nowOnAppLibrary
        }
    }

    LaunchedEffect(homeButtonSignal) {
        if (homeButtonSignal > 0) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            viewModel.dismissQuickActions()
            quickSheetState.showQuickCustomizeSheet = false
            quickSheetState.showQuickWallpaperSheet = false
            showPageManagement = false
            showSortSheet = false
            savedPageIndex = defaultHomePageIndex
            if (isEditMode) {
                viewModel.exitEditMode()
            } else if (pagerState.currentPage != defaultHomePageIndex) {
                pagerState.scrollToPageRespectingMotion(defaultHomePageIndex, reduceMotion)
            }
        }
    }

    var moveDialogTarget by remember { mutableStateOf<WorkspaceItem?>(null) }
    var uninstallConfirmTarget by remember { mutableStateOf<Pair<ComponentKey, String>?>(null) }
    var iconOverrideTarget by remember { mutableStateOf<Pair<ComponentKey, String>?>(null) }
    var swipeGestureTarget by remember { mutableStateOf<Pair<ComponentKey, String>?>(null) }
    var renameAppTarget by remember { mutableStateOf<Pair<ComponentKey, String>?>(null) }

    val effectiveIconOverrides = state.iconOverrides.ifEmpty { iconOverrides }
    val iconUpdatedNotice = stringResource(R.string.icon_override_updated_notice)
    val iconResetNotice = stringResource(R.string.icon_override_reset_notice)
    val gestureSavedNotice = stringResource(R.string.app_gesture_updated_notice)
    val renameUpdatedNotice = stringResource(R.string.rename_app_updated_notice)
    val renameResetNotice = stringResource(R.string.rename_app_reset_notice)
    val mainPageUpdatedNotice = stringResource(R.string.pages_main_updated_notice)

    val iconPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val target = iconOverrideTarget
        if (uri != null && target != null) {
            val (compKey, _) = target
            scope.launch {
                val importedPath = viewModel.iconLoader.importCustomIconFromUri(uri, compKey)
                if (!importedPath.isNullOrBlank()) {
                    viewModel.setIconOverride(
                        IconOverrideSpec(
                            component = compKey,
                            customImagePath = importedPath,
                        ),
                    )
                    onShowMessage(iconUpdatedNotice)
                    iconOverrideTarget = null
                }
            }
        }
    }

    // Pointer drag & layout tracking: isolated state + plain refs keep 120fps drag free of root recompositions.
    val dragOverlayState = remember { HomeDragOverlayState() }
    var qaAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val gridCoordsByPageRef = remember { HashMap<Int, LayoutCoordinates>() }
    val dockCoordsRef = remember { PlainRef<LayoutCoordinates?>(null) }
    val editTopBarCoordsByPageRef = remember { HashMap<Int, LayoutCoordinates>() }
    val editBottomBarCoordsRef = remember { PlainRef<LayoutCoordinates?>(null) }
    val pageIndicatorCoordsRef = remember { PlainRef<LayoutCoordinates?>(null) }
    val smartHeaderCoordsRef = remember { PlainRef<LayoutCoordinates?>(null) }
    val homeRootCoordsRef = remember { PlainRef<LayoutCoordinates?>(null) }
    val dockOriginInRootState = remember { mutableStateOf(Offset.Zero) }
    val desktopItemCoordsRef = remember { HashMap<ItemId, Triple<PageId, WorkspaceItem, LayoutCoordinates>>() }
    val dockItemCoordsRef = remember { HashMap<ItemId, Pair<WorkspaceItem, LayoutCoordinates>>() }
    val edgeScrollJobRef = remember { PlainRef<Job?>(null) }
    val edgeAddPageInFlightRef = remember { PlainRef(false) }
    val edgeAddPageBaseCountRef = remember { PlainRef(0) }
    val latestReduceMotion = rememberUpdatedState(reduceMotion)
    val rootWindowWidthPxRef = remember { PlainRef(0f) }
    val rootWindowHeightPxRef = remember { PlainRef(0f) }
    val lastDroppedItemIdRef = remember { PlainRef<ItemId?>(null) }
    val lastDroppedTimeMsRef = remember { PlainRef(0L) }
    val currentParallaxState = remember { mutableFloatStateOf(0f) }
    val latestParallaxEnabled = rememberUpdatedState(state.settings.wallpaperParallaxEnabled)
    val latestDepthTiltX = rememberUpdatedState(depthTiltX)
    val latestDepthTiltY = rememberUpdatedState(depthTiltY)

    val effectiveParallaxProvider: () -> Float = remember(wallpaperParallaxState, currentParallaxState) {
        {
            if (latestParallaxEnabled.value) {
                (wallpaperParallaxState ?: currentParallaxState).floatValue
            } else {
                0f
            }
        }
    }
    val effectiveTiltXProvider: () -> Float = remember(depthTiltState) {
        { depthTiltState?.value?.tiltX ?: latestDepthTiltX.value }
    }
    val effectiveTiltYProvider: () -> Float = remember(depthTiltState) {
        { depthTiltState?.value?.tiltY ?: latestDepthTiltY.value }
    }

    LaunchedEffect(state.settings.wallpaperParallaxEnabled, workspacePages.size, wallpaperParallaxState) {
        if (!state.settings.wallpaperParallaxEnabled || workspacePages.size <= 1) {
            currentParallaxState.floatValue = 0f
            if (wallpaperParallaxState != null) {
                wallpaperParallaxState.floatValue = 0f
            } else {
                onWallpaperParallaxChanged(0f)
            }
            return@LaunchedEffect
        }
        snapshotFlow {
            val maxHomeIndex = (workspacePages.size - 1).coerceAtLeast(1).toFloat()
            val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, maxHomeIndex)
            ((pos / maxHomeIndex) * 2f - 1f).coerceIn(-1f, 1f)
        }.collect { fraction ->
            currentParallaxState.floatValue = fraction
            if (wallpaperParallaxState != null) {
                wallpaperParallaxState.floatValue = fraction
            } else {
                onWallpaperParallaxChanged(fraction)
            }
        }
    }

    LaunchedEffect(isEditMode) {
        if (!isEditMode) {
            showSortSheet = false
            editTopBarCoordsByPageRef.clear()
            editBottomBarCoordsRef.value = null
            pageIndicatorCoordsRef.value = null
            smartHeaderCoordsRef.value = null
            edgeScrollJobRef.value?.cancel()
            edgeScrollJobRef.value = null
            edgeAddPageInFlightRef.value = false
            dragOverlayState.clear()
        }
    }

    LaunchedEffect(workspacePages.size) {
        if (edgeAddPageInFlightRef.value && workspacePages.size != edgeAddPageBaseCountRef.value) {
            edgeAddPageInFlightRef.value = false
        }
    }

    LaunchedEffect(isDragging) {
        if (!isDragging) {
            edgeAddPageInFlightRef.value = false
            dragOverlayState.clear()
        }
    }

    LaunchedEffect(showEditChrome) {
        if (!showEditChrome) {
            editTopBarCoordsByPageRef.clear()
            editBottomBarCoordsRef.value = null
        }
    }

    LaunchedEffect(dragOverlayState) {
        snapshotFlow { dragOverlayState.hoveredItemId to dragOverlayState.hoverStartTimeMs }
            .collectLatest { (hoveredId, startMs) ->
                if (hoveredId != null && startMs > 0L) {
                    delay(280L)
                    dragOverlayState.isHoverHaloActive = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else {
                    dragOverlayState.isHoverHaloActive = false
                }
            }
    }

    val defaultFolderTitle = stringResource(R.string.folder_default_name)
    val homeContext = LocalContext.current
    val resources = LocalResources.current
    val orphanNotice = stringResource(R.string.home_orphan_placeholder_notice)
    val addedNotice = stringResource(R.string.home_grid_added_notice)
    val fullNotice = stringResource(R.string.home_grid_full_notice)
    val smartGlanceRemovedNotice = stringResource(R.string.smart_glance_removed_notice)
    val pageDeleteFullNotice = stringResource(R.string.home_page_delete_full_notice)
    val pageMaxLimitNotice = stringResource(R.string.home_page_max_limit_notice)
    val sortAppliedNotice = stringResource(R.string.edit_sort_applied_notice)
    val sortUnchangedNotice = stringResource(R.string.edit_sort_unchanged_notice)
    val biometricSettingsTitle = stringResource(R.string.biometric_unlock_settings_title)
    val biometricSettingsSubtitle = stringResource(R.string.biometric_unlock_settings_subtitle)

    val a11yEdit = stringResource(R.string.a11y_enter_edit_mode)
    val a11yLeft = stringResource(R.string.a11y_move_left)
    val a11yRight = stringResource(R.string.a11y_move_right)
    val a11yUp = stringResource(R.string.a11y_move_up)
    val a11yDown = stringResource(R.string.a11y_move_down)
    val a11yNextPage = stringResource(R.string.a11y_move_next_page)
    val a11yMoveDialog = stringResource(R.string.a11y_move_dialog)
    val a11yRemove = stringResource(R.string.a11y_remove_from_home)

    if (state.isLoading) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier
                    .clip(RoundedCornerShape(AuroraRadii.card))
                    .background(palette.iconLabelScrim)
                    .padding(horizontal = AuroraSpacing.md, vertical = 10.dp),
            ) {
                CircularProgressIndicator(color = palette.iconLabelText, modifier = Modifier.size(24.dp))
                Text(
                    text = stringResource(R.string.home_loading),
                    style = AuroraTypography.bodyMedium,
                    color = palette.iconLabelText,
                )
            }
        }
        return
    }

    val sharedClockBatteryState = rememberLiveClockAndBattery(homeContext)

    LaunchedEffect(pagerState, showAppLibrary, workspacePages.size) {
        if (!showAppLibrary) {
            settledOnAppLibrary = false
            onAppLibraryPageChanged(false)
            return@LaunchedEffect
        }
        snapshotFlow { pagerState.isScrollInProgress to pagerState.currentPage }
            .collect { (scrolling, page) ->
                if (!scrolling) {
                    val atLibrary = page == workspacePages.size
                    if (settledOnAppLibrary != atLibrary) {
                        settledOnAppLibrary = atLibrary
                    }
                    onAppLibraryPageChanged(atLibrary)
                }
            }
    }

    DisposableEffect(Unit) {
        onDispose { onAppLibraryPageChanged(false) }
    }

    LaunchedEffect(
        isEditMode,
        state.quickActionsTarget,
        settledOnAppLibrary,
        showPageManagement,
        showSortSheet,
    ) {
        if (
            !isEditMode &&
            state.quickActionsTarget == null &&
            !settledOnAppLibrary &&
            !showPageManagement &&
            !showSortSheet &&
            !quickSheetState.showQuickCustomizeSheet &&
            !quickSheetState.showQuickWallpaperSheet
        ) {
            runCatching { homeFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(quickSheetState) {
        var wasAnyQuickSheetOpen = false
        snapshotFlow {
            quickSheetState.showQuickCustomizeSheet || quickSheetState.showQuickWallpaperSheet
        }.collect { isAnyOpen ->
            if (wasAnyQuickSheetOpen && !isAnyOpen) {
                runCatching { homeFocusRequester.requestFocus() }
            }
            wasAnyQuickSheetOpen = isAnyOpen
        }
    }

    LaunchedEffect(state.settings.desktopLocked) {
        if (state.settings.desktopLocked) {
            edgeScrollJobRef.value?.cancel()
            edgeScrollJobRef.value = null
            edgeAddPageInFlightRef.value = false
            quickSheetState.showQuickCustomizeSheet = false
            showSortSheet = false
            if (isEditMode) {
                showPageManagement = false
                viewModel.exitEditMode()
            }
        }
    }

    val latestOnExpandNotificationShade = rememberUpdatedState(onExpandNotificationShade)
    val latestShowAppLibrary = rememberUpdatedState(showAppLibrary)
    val latestWorkspacePageCount = rememberUpdatedState(workspacePages.size)
    val effectiveSwipeDown = state.settings.effectiveSwipeDownAction()
    val showDock = state.settings.showDock

    LaunchedEffect(showDock) {
        if (!showDock) {
            dockCoordsRef.value = null
            dockItemCoordsRef.clear()
        }
    }

    val safeAreaInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                homeRootCoordsRef.value = coords
            }
            .focusRequester(homeFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp)) {
                    val canHandleEscape = quickSheetState.showQuickWallpaperSheet ||
                        quickSheetState.showQuickCustomizeSheet ||
                        showSortSheet ||
                        showPageManagement ||
                        state.quickActionsTarget != null ||
                        state.mode is HomeUiMode.QuickActions ||
                        isEditMode ||
                        pagerState.currentPage != defaultHomePageIndex
                    if (canHandleEscape) {
                        if (event.type == KeyEventType.KeyUp) {
                            when {
                                quickSheetState.showQuickWallpaperSheet -> quickSheetState.showQuickWallpaperSheet = false
                                quickSheetState.showQuickCustomizeSheet -> quickSheetState.showQuickCustomizeSheet = false
                                showSortSheet -> showSortSheet = false
                                showPageManagement -> showPageManagement = false
                                state.quickActionsTarget != null || state.mode is HomeUiMode.QuickActions ->
                                    viewModel.dismissQuickActions()
                                isEditMode -> viewModel.exitEditMode()
                                pagerState.currentPage != defaultHomePageIndex -> {
                                    scope.launch {
                                        pagerState.scrollToPageRespectingMotion(defaultHomePageIndex, reduceMotion)
                                    }
                                }
                            }
                        }
                        return@onPreviewKeyEvent true
                    }
                }
                if (event.type == KeyEventType.KeyDown) {
                    val currentlyOnAppLibrary = showAppLibrary && pagerState.currentPage == workspacePages.size
                    if (
                        !currentlyOnAppLibrary &&
                        !isEditMode &&
                        !showPageManagement &&
                        !showSortSheet &&
                        !quickSheetState.showQuickCustomizeSheet &&
                        !quickSheetState.showQuickWallpaperSheet &&
                        state.quickActionsTarget == null &&
                        state.mode !is HomeUiMode.QuickActions
                    ) {
                        val codePoint = event.utf16CodePoint
                        val char = if (codePoint > 0) codePoint.toChar() else null
                        if (char != null && char.isLetterOrDigit()) {
                            launchSpotlight(char.toString())
                            return@onPreviewKeyEvent true
                        }
                    }
                }
                false
            }
            .pointerInput(
                isEditMode,
                effectiveSwipeDown,
                state.settings.topRightControlPanelEnabled,
                state.settings.swipeUpAction,
                showAppLibrary,
                workspacePages.size,
            ) {
                if (isEditMode) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (latestShowAppLibrary.value && pagerState.currentPage == latestWorkspacePageCount.value) {
                        return@awaitEachGesture
                    }
                    val startX = down.position.x
                    val startY = down.position.y
                    if (startY < 40.dp.toPx()) return@awaitEachGesture

                    var totalDx = 0f
                    var totalDy = 0f
                    var directionDetermined = false
                    var isVertical = false
                    val touchSlop = viewConfiguration.touchSlop

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.isConsumed) break

                        val dx = change.position.x - change.previousPosition.x
                        val dy = change.position.y - change.previousPosition.y
                        totalDx += dx
                        totalDy += dy

                        if (!directionDetermined) {
                            val absX = kotlin.math.abs(totalDx)
                            val absY = kotlin.math.abs(totalDy)
                            if (absX > touchSlop || absY > touchSlop) {
                                directionDetermined = true
                                if (absY > absX * 1.35f) {
                                    isVertical = true
                                } else {
                                    // Dominant horizontal motion: yield completely to HorizontalPager without consumption
                                    break
                                }
                            }
                        }

                        if (isVertical) {
                            change.consume()
                            if (totalDy > 32.dp.toPx()) {
                                val isTopRightZone = startX > size.width * 0.68f && startY < size.height * 0.36f
                                if (isTopRightZone && state.settings.topRightControlPanelEnabled) {
                                    onOpenControlPanel()
                                } else {
                                    when (effectiveSwipeDown) {
                                        SwipeDownAction.SPOTLIGHT -> launchSpotlight()
                                        SwipeDownAction.NOTIFICATION_SHADE -> latestOnExpandNotificationShade.value()
                                        SwipeDownAction.CONTROL_PANEL -> onOpenControlPanel()
                                        SwipeDownAction.NONE -> Unit
                                    }
                                }
                                break
                            } else if (totalDy < -32.dp.toPx()) {
                                when (state.settings.swipeUpAction) {
                                    SwipeUpAction.APP_LIBRARY -> {
                                        if (showAppLibrary) {
                                            scope.launch {
                                                pagerState.scrollToPageRespectingMotion(
                                                    workspacePages.size,
                                                    latestReduceMotion.value,
                                                )
                                            }
                                        } else {
                                            onOpenAppLibraryModal()
                                        }
                                    }
                                    SwipeUpAction.SPOTLIGHT -> launchSpotlight()
                                    SwipeUpAction.NONE -> Unit
                                }
                                break
                            }
                        }
                    }
                }
            },
    ) {
        val rootWidthPx = constraints.maxWidth
        val rootHeightPx = constraints.maxHeight
        val windowWidthPx = with(density) { maxWidth.toPx() }
        rootWindowWidthPxRef.value = windowWidthPx
        rootWindowHeightPxRef.value = with(density) { maxHeight.toPx() }
        val safeInsetsPadding = safeAreaInsets.asPaddingValues()
        val safeWidthDp = (
            maxWidth -
                safeInsetsPadding.calculateStartPadding(layoutDirection) -
                safeInsetsPadding.calculateEndPadding(layoutDirection)
            ).coerceAtLeast(1.dp)
        val safeHeightDp = (
            maxHeight -
                safeInsetsPadding.calculateTopPadding() -
                safeInsetsPadding.calculateBottomPadding()
            ).coerceAtLeast(1.dp)
        val isLandscapeCompactHeight = ViewportClassifier.isLandscapeCompactHeight(
            screenWidthDp = safeWidthDp.value.roundToInt(),
            screenHeightDp = safeHeightDp.value.roundToInt(),
        )
        val isCurrentPageFocusList by remember(
            pagerState,
            state.settings.homeLayoutStyle,
            isEditMode,
            isLandscapeCompactHeight,
        ) {
            derivedStateOf {
                !isEditMode &&
                    state.settings.homeLayoutStyle == HomeLayoutStyle.FOCUS_LIST &&
                    pagerState.currentPage == 0 &&
                    !isLandscapeCompactHeight
            }
        }
        val dockMetrics = remember(
            safeWidthDp,
            safeHeightDp,
            state.settings.iconSizeDp,
            state.workspace.gridSpec.dockSlots,
            isTabletViewport,
            isLandscapeCompactHeight,
        ) {
            HomeLayoutMetricsCalculator.computeDockMetrics(
                safeWidthDp = safeWidthDp.value,
                safeHeightDp = safeHeightDp.value,
                preferredIconSizeDp = state.settings.iconSizeDp,
                dockSlotCount = state.workspace.gridSpec.dockSlots,
                isTabletViewport = isTabletViewport,
                isLandscapeCompactHeight = isLandscapeCompactHeight,
            )
        }
        val dockIconDp = dockMetrics.iconSizeDp.dp
        val showDockLabels = state.settings.showDockLabels && dockMetrics.placement != DockPlacement.END
        val effectiveIconVisualStyle = state.settings.effectiveIconVisualStyle()
        val showBottomSearchPill = HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
            layoutStyle = state.settings.homeLayoutStyle,
            showBottomSearchPillSetting = state.settings.showBottomSearchPill,
            isEditMode = isEditMode,
            isLandscapeCompactHeight = isLandscapeCompactHeight,
        )
        val normalModeShowsBottomSearchPill = HomeLayoutMetricsCalculator.shouldShowBottomSearchPill(
            layoutStyle = state.settings.homeLayoutStyle,
            showBottomSearchPillSetting = state.settings.showBottomSearchPill,
            isEditMode = false,
            isLandscapeCompactHeight = isLandscapeCompactHeight,
        )
        val showDockOnCurrentPage = showDock && !isCurrentPageFocusList
        val showHomePageIndicator = HomeLayoutMetricsCalculator.shouldShowHomePageIndicator(
            pageCount = totalPagerPages,
            homeLayoutStyle = state.settings.homeLayoutStyle,
        ) || (isEditMode && state.settings.homeLayoutStyle != HomeLayoutStyle.FOCUS_LIST)
        val customWallpaperPath = state.settings.customWallpaperPath
        var fallbackCustomWallpaperValid by remember(customWallpaperPath) { mutableStateOf(false) }
        LaunchedEffect(isCustomWallpaperAvailable, customWallpaperPath) {
            if (isCustomWallpaperAvailable == null) {
                fallbackCustomWallpaperValid = if (customWallpaperPath.isNullOrBlank()) {
                    false
                } else {
                    withContext(Dispatchers.IO) {
                        runCatching { File(customWallpaperPath).let { it.isFile && it.length() > 0L } }
                            .getOrDefault(false)
                    }
                }
            }
        }
        val customWallpaperValid = isCustomWallpaperAvailable ?: fallbackCustomWallpaperValid
        val resolvedSystemWallpaperIsLight = systemWallpaperIsLight
            ?: if (state.settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER) !palette.isDark else false
        val isLightHomeChrome = remember(
            state.settings.wallpaperStyle,
            state.settings.wallpaperDimAlpha,
            state.settings.customWallpaperIsLight,
            customWallpaperValid,
            resolvedSystemWallpaperIsLight,
        ) {
            HomeLayoutMetricsCalculator.resolveHomeChromeIsLight(
                settings = state.settings,
                customWallpaperAvailable = customWallpaperValid,
                systemWallpaperIsLight = resolvedSystemWallpaperIsLight,
            )
        }
        val homeChromePalette = remember(
            isLightHomeChrome,
            state.settings.wallpaperStyle,
            state.settings.wallpaperAdaptiveAccent,
        ) {
            resolveWallpaperAdaptivePalette(
                base = if (isLightHomeChrome) AuroraLightPalette else AuroraDarkPalette,
                style = state.settings.wallpaperStyle,
                enabled = state.settings.wallpaperAdaptiveAccent,
            )
        }
        val isLightWallpaperBackdrop = isLightHomeChrome
        val wallpaperLabelBackdropMode = remember(state.settings.wallpaperStyle, state.settings.wallpaperDimAlpha) {
            HomeLayoutMetricsCalculator.resolveWallpaperLabelBackdropMode(
                style = state.settings.wallpaperStyle,
                dimAlpha = state.settings.wallpaperDimAlpha,
            )
        }
        val openAppLibraryAction: () -> Unit = {
            if (showAppLibrary) {
                scope.launch {
                    pagerState.scrollToPageRespectingMotion(workspacePages.size, reduceMotion)
                }
            } else {
                onOpenAppLibraryModal()
            }
        }

        val latestWorkspace = rememberUpdatedState(state.workspace)
        val latestWorkspacePages = rememberUpdatedState(workspacePages)
        val latestSmartHeaderPageId = rememberUpdatedState(smartHeaderPageId)
        val latestSettings = rememberUpdatedState(state.settings)
        val latestCatalogByKey = rememberUpdatedState(state.catalogByKey)
        val latestDockPlacement = rememberUpdatedState(dockMetrics.placement)
        val latestWindowWidthPx = rememberUpdatedState(windowWidthPx)
        val latestOnShowMessage = rememberUpdatedState(onShowMessage)
        val hasOpenHomeOverlay = settledOnAppLibrary ||
            showPageManagement ||
            showSortSheet ||
            state.quickActionsTarget != null ||
            state.mode is HomeUiMode.QuickActions ||
            moveDialogTarget != null ||
            uninstallConfirmTarget != null ||
            iconOverrideTarget != null ||
            swipeGestureTarget != null ||
            renameAppTarget != null
        val latestIsEditMode = rememberUpdatedState(isEditMode)
        val latestHasOpenHomeOverlay = rememberUpdatedState(hasOpenHomeOverlay)
        val editModeDragEnabled = isEditMode &&
            !showPageManagement &&
            !showSortSheet
        val latestEditModeDragEnabled = rememberUpdatedState(editModeDragEnabled)

        val pinchToEditPagesModifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val currentlyOnAppLibrary =
                    latestShowAppLibrary.value && pagerState.currentPage == latestWorkspacePageCount.value
                val anyOverlayOpen = latestHasOpenHomeOverlay.value ||
                    quickSheetState.showQuickCustomizeSheet ||
                    quickSheetState.showQuickWallpaperSheet
                if (latestIsEditMode.value || anyOverlayOpen || currentlyOnAppLibrary) {
                    return@awaitEachGesture
                }
                var cumulativeZoom = 1f
                var triggered = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedCount = event.changes.count { it.pressed }
                    if (pressedCount == 0) break
                    if (triggered) {
                        event.changes.forEach { it.consume() }
                        continue
                    }
                    if (pressedCount >= 2) {
                        val zoomChange = event.calculateZoom()
                        if (zoomChange.isFinite() && zoomChange > 0f) {
                            cumulativeZoom *= zoomChange
                        }
                        if (
                            HomeLayoutMetricsCalculator.shouldTriggerPinchToEditPages(
                                cumulativeZoom = cumulativeZoom,
                                isEditMode = latestIsEditMode.value,
                                hasOpenOverlay = latestHasOpenHomeOverlay.value ||
                                    quickSheetState.showQuickCustomizeSheet ||
                                    quickSheetState.showQuickWallpaperSheet,
                            )
                        ) {
                            triggered = true
                            event.changes.forEach { it.consume() }
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showPageManagement = true
                        } else if (cumulativeZoom <= 0.94f) {
                            event.changes.forEach { it.consume() }
                        }
                    } else {
                        cumulativeZoom = 1f
                    }
                }
            }
        }

        val editModeRootDragModifier = if (editModeDragEnabled) {
            Modifier.pointerInput(editModeDragEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (
                        !latestEditModeDragEnabled.value ||
                        latestHasOpenHomeOverlay.value ||
                        quickSheetState.showQuickWallpaperSheet ||
                        quickSheetState.showQuickCustomizeSheet
                    ) {
                        return@awaitEachGesture
                    }
                    val rootOrigin = homeRootCoordsRef.value.safePositionInWindow()
                    val downWindowPos = rootOrigin + down.position

                    val currentPageIdx = pagerState.currentPage
                    val currentPage = latestWorkspacePages.value.getOrNull(currentPageIdx)
                    val topBarBounds = editTopBarCoordsByPageRef[currentPageIdx].safeBoundsInWindow()
                    val bottomBarBounds = editBottomBarCoordsRef.value.safeBoundsInWindow()
                    val pageIndicatorBounds = pageIndicatorCoordsRef.value.safeBoundsInWindow()
                    val badgeOverhangPx = 10.dp.toPx()
                    val smartHeaderBounds = if (currentPage != null && currentPage.id == latestSmartHeaderPageId.value) {
                        smartHeaderCoordsRef.value.safeBoundsInWindow()?.let { rect ->
                            Rect(
                                left = rect.left - badgeOverhangPx,
                                top = rect.top - badgeOverhangPx,
                                right = rect.right + badgeOverhangPx,
                                bottom = rect.bottom + badgeOverhangPx,
                            )
                        }
                    } else {
                        null
                    }
                    if (
                        topBarBounds?.contains(downWindowPos) == true ||
                        bottomBarBounds?.contains(downWindowPos) == true ||
                        pageIndicatorBounds?.contains(downWindowPos) == true ||
                        smartHeaderBounds?.contains(downWindowPos) == true
                    ) {
                        return@awaitEachGesture
                    }

                    var hitItem: WorkspaceItem? = null
                    var hitBounds: Rect? = null
                    var hitOriginPageIdx = currentPageIdx

                    if (latestSettings.value.showDock) {
                        for ((_, pair) in dockItemCoordsRef) {
                            val itemRect = pair.second.safeBoundsInWindow() ?: continue
                            if (itemRect.contains(downWindowPos)) {
                                hitItem = pair.first
                                hitBounds = itemRect
                                hitOriginPageIdx = -1
                                break
                            }
                        }
                    }
                    if (hitItem == null && currentPage != null) {
                        for ((_, triple) in desktopItemCoordsRef) {
                            if (triple.first != currentPage.id) continue
                            val itemRect = triple.third.safeBoundsInWindow() ?: continue
                            if (itemRect.contains(downWindowPos)) {
                                hitItem = triple.second
                                hitBounds = itemRect
                                hitOriginPageIdx = currentPageIdx
                                break
                            }
                        }
                    }

                    val touchSlop = viewConfiguration.touchSlop
                    val dragStartSlop = (touchSlop * 0.7f).coerceIn(5.dp.toPx(), 10.dp.toPx())
                    var totalDx = 0f
                    var totalDy = 0f
                    var dragStarted = false
                    var emptySwipeStarted = false
                    var movedPastTapSlop = false
                    var releasedCleanly = false
                    var tapConsumedByChild = false
                    var releaseWindowPos: Offset? = null
                    val dragged = hitItem
                    val draggedBounds = hitBounds

                    fun updateHoverAndDropPreview(pointerPos: Offset, activeDragged: WorkspaceItem) {
                        val ws = latestWorkspace.value
                        val wsPages = latestWorkspacePages.value
                        val dRect = if (latestSettings.value.showDock) dockCoordsRef.value.safeBoundsInWindow() else null
                        val gRect = gridCoordsByPageRef[pagerState.currentPage].safeBoundsInWindow()
                        var candidateOcc: ItemId? = null
                        if (dRect != null && dRect.contains(pointerPos)) {
                            if (activeDragged is WorkspaceItem.App) {
                                val catalog = latestCatalogByKey.value
                                for ((targetId, pair) in dockItemCoordsRef) {
                                    val targetItem = pair.first
                                    if (targetItem is WorkspaceItem.App && catalog[targetItem.component]?.isHidden == true) continue
                                    val targetRect = pair.second.safeBoundsInWindow() ?: continue
                                    if (!canMergeHoverTarget(activeDragged, targetItem)) continue
                                    val coreMarginX = targetRect.width * 0.16f
                                    val coreMarginY = targetRect.height * 0.16f
                                    if (
                                        pointerPos.x in (targetRect.left + coreMarginX)..(targetRect.right - coreMarginX) &&
                                        pointerPos.y in (targetRect.top + coreMarginY)..(targetRect.bottom - coreMarginY)
                                    ) {
                                        candidateOcc = targetId
                                        break
                                    }
                                }
                            }
                        } else if (gRect != null && gRect.contains(pointerPos)) {
                            val gridCols = ws.gridSpec.columns
                            val gridRows = ws.gridSpec.rows
                            val relX = (pointerPos.x - gRect.left).coerceIn(0f, gRect.width - 1f)
                            val relY = (pointerPos.y - gRect.top).coerceIn(0f, gRect.height - 1f)
                            val cellPxW = (gRect.width / gridCols).coerceAtLeast(1f)
                            val cellPxH = (gRect.height / gridRows).coerceAtLeast(1f)
                            val tx = (relX / cellPxW).toInt().coerceIn(0, gridCols - 1)
                            val ty = (relY / cellPxH).toInt().coerceIn(0, gridRows - 1)
                            val curPage = wsPages.getOrNull(pagerState.currentPage)
                            val catalog = latestCatalogByKey.value
                            val occItem = curPage?.items?.firstOrNull { other ->
                                if (other is WorkspaceItem.App && catalog[other.component]?.isHidden == true) {
                                    return@firstOrNull false
                                }
                                if (!canMergeHoverTarget(activeDragged, other)) return@firstOrNull false
                                val b = GridOccupancyEngine.itemDesktopBounds(other) ?: return@firstOrNull false
                                val (osx, osy) = GridOccupancyEngine.itemSpan(other)
                                tx in b.first until (b.first + osx) && ty in b.second until (b.second + osy)
                            }
                            if (occItem != null) {
                                val b = GridOccupancyEngine.itemDesktopBounds(occItem)
                                if (b != null) {
                                    val (osx, osy) = GridOccupancyEngine.itemSpan(occItem)
                                    val totalW = (osx * cellPxW).coerceAtLeast(1f)
                                    val totalH = (osy * cellPxH).coerceAtLeast(1f)
                                    val centerX = (b.first + osx / 2f) * cellPxW
                                    val centerY = (b.second + osy / 2f) * cellPxH
                                    val centerDistX = abs(relX - centerX) / totalW
                                    val centerDistY = abs(relY - centerY) / totalH
                                    val threshold = if (osx > 1 || osy > 1) 0.34f else 0.32f
                                    if (centerDistX < threshold && centerDistY < threshold) {
                                        candidateOcc = occItem.id
                                    }
                                }
                            }
                        }

                        if (candidateOcc != dragOverlayState.hoveredItemId) {
                            dragOverlayState.hoveredItemId = candidateOcc
                            dragOverlayState.hoverStartTimeMs = if (candidateOcc != null) System.currentTimeMillis() else 0L
                            dragOverlayState.isHoverHaloActive = false
                        }

                        var nextPreviewDesktop: DragPreviewDesktopCell? = null
                        var nextPreviewDock: Int? = null
                        if (candidateOcc == null) {
                            val canPlaceInDock = activeDragged !is WorkspaceItem.Widget &&
                                activeDragged !is WorkspaceItem.WidgetStack
                            if (dRect != null && dRect.contains(pointerPos) && canPlaceInDock) {
                                val slotsCount = ws.gridSpec.dockSlots
                                nextPreviewDock = if (latestDockPlacement.value == DockPlacement.END) {
                                    val slotH = (dRect.height / slotsCount).coerceAtLeast(1f)
                                    ((pointerPos.y - dRect.top) / slotH).toInt().coerceIn(0, slotsCount - 1)
                                } else {
                                    val slotW = (dRect.width / slotsCount).coerceAtLeast(1f)
                                    ((pointerPos.x - dRect.left) / slotW).toInt().coerceIn(0, slotsCount - 1)
                                }
                            } else if (gRect != null && gRect.contains(pointerPos)) {
                                val curPage = wsPages.getOrNull(pagerState.currentPage)
                                if (curPage != null) {
                                    val cols = ws.gridSpec.columns
                                    val rows = ws.gridSpec.rows
                                    val (sx, sy) = GridOccupancyEngine.itemSpan(activeDragged)
                                    val cellPxW = (gRect.width / cols).coerceAtLeast(1f)
                                    val cellPxH = (gRect.height / rows).coerceAtLeast(1f)
                                    val grabOffset = dragOverlayState.grabOffset
                                    val anchorX = if (sx > 1) {
                                        (pointerPos.x - grabOffset.x + cellPxW / 2f) - gRect.left
                                    } else {
                                        pointerPos.x - gRect.left
                                    }
                                    val anchorY = if (sy > 1) {
                                        (pointerPos.y - grabOffset.y + cellPxH / 2f) - gRect.top
                                    } else {
                                        pointerPos.y - gRect.top
                                    }
                                    val clampedX = anchorX.coerceIn(0f, gRect.width - 1f)
                                    val clampedY = anchorY.coerceIn(0f, gRect.height - 1f)
                                    val isSmartHeaderProtected = curPage.id == latestSmartHeaderPageId.value &&
                                        latestSettings.value.showSmartHeaderOnPage1 &&
                                        rows > 1
                                    val minTy = if (isSmartHeaderProtected) 1 else 0
                                    val maxTx = (cols - sx).coerceAtLeast(0)
                                    val maxTy = (rows - sy).coerceAtLeast(minTy)
                                    val tx = (clampedX / cellPxW).toInt().coerceIn(0, maxTx)
                                    val ty = (clampedY / cellPxH).toInt().coerceIn(minTy, maxTy)
                                    nextPreviewDesktop = DragPreviewDesktopCell(
                                        pageId = curPage.id,
                                        cellX = tx,
                                        cellY = ty,
                                        spanX = sx,
                                        spanY = sy,
                                    )
                                }
                            }
                        }

                        if (dragOverlayState.previewDesktopCell != nextPreviewDesktop) {
                            dragOverlayState.previewDesktopCell = nextPreviewDesktop
                        }
                        if (dragOverlayState.previewDockRank != nextPreviewDock) {
                            dragOverlayState.previewDockRank = nextPreviewDock
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                if (dragStarted || emptySwipeStarted) {
                                    change.consume()
                                    releaseWindowPos = homeRootCoordsRef.value.safePositionInWindow() + change.position
                                } else if (dragged == null && !movedPastTapSlop) {
                                    val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                                    val finalChange = finalEvent.changes.firstOrNull { it.id == down.id }
                                    tapConsumedByChild = finalChange?.isConsumed == true
                                    releasedCleanly = true
                                }
                                break
                            }

                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            totalDx += dx
                            totalDy += dy

                            if (!dragStarted && !emptySwipeStarted) {
                                if (dragged != null && draggedBounds != null) {
                                    if (hypot(totalDx, totalDy) > dragStartSlop) {
                                        if (latestSettings.value.desktopLocked) {
                                            latestOnShowMessage.value(lockedNotice)
                                            break
                                        }
                                        // Consuming in PointerEventPass.Initial cancels any child clickable cleanly.
                                        change.consume()
                                        dragStarted = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val currentWindowPos = homeRootCoordsRef.value.safePositionInWindow() + change.position
                                        dragOverlayState.startDrag(
                                            pointerWindowPos = currentWindowPos,
                                            grabOffset = downWindowPos - draggedBounds.topLeft,
                                            itemSizePx = draggedBounds.size,
                                        )
                                        viewModel.beginDrag(dragged, hitOriginPageIdx)
                                        updateHoverAndDropPreview(currentWindowPos, dragged)
                                    }
                                } else if (hypot(totalDx, totalDy) > touchSlop) {
                                    if (abs(totalDx) > abs(totalDy) * 1.15f) {
                                        change.consume()
                                        emptySwipeStarted = true
                                    } else {
                                        movedPastTapSlop = true
                                        break
                                    }
                                }
                            } else if (emptySwipeStarted) {
                                change.consume()
                            } else if (dragStarted && dragged != null) {
                                change.consume()
                                val currentWindowPos = homeRootCoordsRef.value.safePositionInWindow() + change.position
                                dragOverlayState.pointerWindowPos = currentWindowPos

                                val wsPages = latestWorkspacePages.value
                                val curWindowW = latestWindowWidthPx.value
                                val dRect = if (latestSettings.value.showDock) dockCoordsRef.value.safeBoundsInWindow() else null
                                val pointerOverDock = dRect != null && dRect.contains(currentWindowPos)
                                val isRightEdgeDwell = if (pointerOverDock) {
                                    false
                                } else if (latestDockPlacement.value == DockPlacement.END && dRect != null) {
                                    currentWindowPos.x in (dRect.left - edgeThresholdPx)..dRect.left
                                } else {
                                    currentWindowPos.x >= curWindowW - edgeThresholdPx
                                }
                                // Screen-edge dwell turns pages or appends a new page when dragging past the last page.
                                if (!pointerOverDock && currentWindowPos.x <= edgeThresholdPx && pagerState.currentPage > 0) {
                                    edgeAddPageInFlightRef.value = false
                                    if (edgeScrollJobRef.value?.isActive != true) {
                                        edgeScrollJobRef.value = scope.launch {
                                            delay(400L)
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            pagerState.scrollToPageRespectingMotion(
                                                (pagerState.currentPage - 1).coerceAtLeast(0),
                                                latestReduceMotion.value,
                                            )
                                        }
                                    }
                                } else if (isRightEdgeDwell) {
                                    if (pagerState.currentPage < wsPages.lastIndex) {
                                        edgeAddPageInFlightRef.value = false
                                        if (edgeScrollJobRef.value?.isActive != true) {
                                            edgeScrollJobRef.value = scope.launch {
                                                delay(400L)
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val maxTarget = latestWorkspacePages.value.lastIndex.coerceAtLeast(0)
                                                pagerState.scrollToPageRespectingMotion(
                                                    (pagerState.currentPage + 1).coerceAtMost(maxTarget),
                                                    latestReduceMotion.value,
                                                )
                                            }
                                        }
                                    } else if (pagerState.currentPage == wsPages.lastIndex) {
                                        if (!edgeAddPageInFlightRef.value && edgeScrollJobRef.value?.isActive != true) {
                                            edgeScrollJobRef.value = scope.launch {
                                                delay(550L)
                                                if (edgeAddPageInFlightRef.value || latestSettings.value.desktopLocked) {
                                                    edgeAddPageInFlightRef.value = false
                                                    return@launch
                                                }
                                                edgeAddPageInFlightRef.value = true
                                                edgeAddPageBaseCountRef.value = latestWorkspacePages.value.size
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                try {
                                                    viewModel.addNewPage(
                                                        onCreatedPageId = { createdId ->
                                                            pendingScrollPageId = createdId
                                                        },
                                                        onLimitReached = {
                                                            edgeAddPageInFlightRef.value = false
                                                            latestOnShowMessage.value(pageMaxLimitNotice)
                                                        },
                                                    )
                                                } catch (t: Throwable) {
                                                    edgeAddPageInFlightRef.value = false
                                                    throw t
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    edgeScrollJobRef.value?.cancel()
                                    edgeAddPageInFlightRef.value = false
                                }

                                updateHoverAndDropPreview(currentWindowPos, dragged)
                            }
                        }

                        if (emptySwipeStarted) {
                            val threshold = 36.dp.toPx()
                            val maxWorkspacePageIdx = latestWorkspacePages.value.lastIndex.coerceAtLeast(0)
                            if (totalDx < -threshold && pagerState.currentPage < maxWorkspacePageIdx) {
                                scope.launch {
                                    pagerState.scrollToPageRespectingMotion(
                                        (pagerState.currentPage + 1).coerceAtMost(maxWorkspacePageIdx),
                                        latestReduceMotion.value,
                                    )
                                }
                            } else if (totalDx > threshold && pagerState.currentPage > 0) {
                                scope.launch {
                                    pagerState.scrollToPageRespectingMotion(
                                        pagerState.currentPage - 1,
                                        latestReduceMotion.value,
                                    )
                                }
                            }
                        } else if (dragStarted && dragged != null) {
                            edgeScrollJobRef.value?.cancel()
                            edgeAddPageInFlightRef.value = false
                            val dRect = if (latestSettings.value.showDock) dockCoordsRef.value.safeBoundsInWindow() else null
                            val gRect = gridCoordsByPageRef[pagerState.currentPage].safeBoundsInWindow()
                            val hoverId = dragOverlayState.hoveredItemId
                            val grabOffset = dragOverlayState.grabOffset
                            val finalWindowPos = releaseWindowPos ?: dragOverlayState.pointerWindowPos
                            dragOverlayState.clear()

                            val ws = latestWorkspace.value
                            val cols = ws.gridSpec.columns
                            val rows = ws.gridSpec.rows
                            val (sx, sy) = GridOccupancyEngine.itemSpan(dragged)

                            val target: DropTarget? = when {
                                hoverId != null -> DropTarget.HoverItem(hoverId)
                                dRect != null && dRect.contains(finalWindowPos) -> {
                                    val slotsCount = ws.gridSpec.dockSlots
                                    val visualSlot = if (latestDockPlacement.value == DockPlacement.END) {
                                        val slotH = (dRect.height / slotsCount).coerceAtLeast(1f)
                                        ((finalWindowPos.y - dRect.top) / slotH).toInt()
                                            .coerceIn(0, slotsCount - 1)
                                    } else {
                                        val slotW = (dRect.width / slotsCount).coerceAtLeast(1f)
                                        ((finalWindowPos.x - dRect.left) / slotW).toInt()
                                            .coerceIn(0, slotsCount - 1)
                                    }
                                    val visibleDock = filterVisibleDockItems(ws.dockItems, latestCatalogByKey.value)
                                    val rank = resolveActualDockRankForVisualSlot(
                                        visibleDockItems = visibleDock,
                                        allDockItems = ws.dockItems,
                                        visualSlotIndex = visualSlot,
                                    )
                                    DropTarget.DockSlot(rank)
                                }
                                gRect != null -> {
                                    val curPage = latestWorkspacePages.value.getOrNull(pagerState.currentPage)
                                    if (curPage != null) {
                                        val cellPxW = (gRect.width / cols).coerceAtLeast(1f)
                                        val cellPxH = (gRect.height / rows).coerceAtLeast(1f)
                                        val anchorX = if (sx > 1) {
                                            (finalWindowPos.x - grabOffset.x + cellPxW / 2f) - gRect.left
                                        } else {
                                            finalWindowPos.x - gRect.left
                                        }
                                        val anchorY = if (sy > 1) {
                                            (finalWindowPos.y - grabOffset.y + cellPxH / 2f) - gRect.top
                                        } else {
                                            finalWindowPos.y - gRect.top
                                        }
                                        val clampedX = anchorX.coerceIn(0f, gRect.width - 1f)
                                        val clampedY = anchorY.coerceIn(0f, gRect.height - 1f)
                                        val isSmartHeaderProtected = curPage.id == latestSmartHeaderPageId.value &&
                                            latestSettings.value.showSmartHeaderOnPage1 &&
                                            rows > 1
                                        val minTy = if (isSmartHeaderProtected) 1 else 0
                                        val maxTx = (cols - sx).coerceAtLeast(0)
                                        val maxTy = (rows - sy).coerceAtLeast(minTy)
                                        val tx = (clampedX / cellPxW).toInt().coerceIn(0, maxTx)
                                        val ty = (clampedY / cellPxH).toInt().coerceIn(minTy, maxTy)
                                        DropTarget.DesktopCell(curPage.id, tx, ty)
                                    } else {
                                        null
                                    }
                                }
                                else -> null
                            }

                            if (target != null) {
                                val effectiveFolderTitle = if (target is DropTarget.HoverItem) {
                                    resolveSmartFolderTitle(
                                        draggedId = dragged.id,
                                        hoverTargetId = target.targetItemId,
                                        workspace = ws,
                                        catalogByKey = latestCatalogByKey.value,
                                        fallbackTitle = defaultFolderTitle,
                                        resources = resources,
                                    )
                                } else {
                                    defaultFolderTitle
                                }
                                lastDroppedItemIdRef.value = dragged.id
                                lastDroppedTimeMsRef.value = System.currentTimeMillis()
                                viewModel.completeDrop(
                                    draggedItemId = dragged.id,
                                    target = target,
                                    defaultFolderTitle = effectiveFolderTitle,
                                    onRejected = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnShowMessage.value(fullNotice)
                                    },
                                    smartHeaderPageId = latestSmartHeaderPageId.value,
                                )
                            } else {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.cancelDrag()
                            }
                        } else if (dragged == null && !movedPastTapSlop && releasedCleanly && !tapConsumedByChild) {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            viewModel.exitEditMode()
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        if (dragStarted) {
                            edgeScrollJobRef.value?.cancel()
                            dragOverlayState.clear()
                            viewModel.cancelDrag()
                        }
                        throw e
                    }
                }
            }
        } else {
            Modifier
        }

        val jiggleActive = showEditChrome &&
            !reduceMotion &&
            !showSortSheet &&
            !quickSheetState.showQuickWallpaperSheet &&
            !quickSheetState.showQuickCustomizeSheet
        val pausedZeroJiggleState = remember { mutableFloatStateOf(0f) }
        val sharedJiggleAngle: State<Float>? = if (isEditMode && jiggleActive) {
            val sharedJiggleTransition = rememberInfiniteTransition(label = "sharedEditJiggle")
            val activeAnim = sharedJiggleTransition.animateFloat(
                initialValue = -1.5f,
                targetValue = 1.5f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 135, easing = EaseInOutSine),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "sharedEditJiggleDegrees",
            )
            resolveEditJiggleAngleState(
                isEditMode = isEditMode,
                jiggleActive = jiggleActive,
                activeAnimState = activeAnim,
                pausedZeroState = pausedZeroJiggleState,
            )
        } else {
            resolveEditJiggleAngleState(
                isEditMode = isEditMode,
                jiggleActive = jiggleActive,
                activeAnimState = pausedZeroJiggleState,
                pausedZeroState = pausedZeroJiggleState,
            )
        }

        CompositionLocalProvider(
            LocalEditJiggleAngle provides sharedJiggleAngle,
            LocalAuroraSystemClockBattery provides sharedClockBatteryState,
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(pinchToEditPagesModifier)
                .then(editModeRootDragModifier),
        ) {
        val pagerFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapAnimationSpec = AuroraMotion.pagerFlingSnapSpec(),
        )
        HorizontalPager(
            state = pagerState,
            flingBehavior = pagerFlingBehavior,
            beyondViewportPageCount = pagerBeyondViewportCount,
            userScrollEnabled = !isEditMode && !isDragging,
            modifier = Modifier.fillMaxSize(),
        ) { pageIndex ->
            if (showAppLibrary && pageIndex == workspacePages.size) {
                AppLibraryPageMountSlot(
                    prewarmState = appLibraryPrewarmState,
                    appLibrarySlot = appLibrarySlot,
                )
            } else {
                val page = workspacePages.getOrNull(pageIndex)
                val effectivePageStyle = HomeLayoutMetricsCalculator.resolveEffectivePageLayoutStyle(
                    requestedStyle = state.settings.homeLayoutStyle,
                    pageIndex = pageIndex,
                    isEditMode = isEditMode,
                    isLandscapeCompactHeight = isLandscapeCompactHeight,
                )
                val showDockForPage = showDock && effectivePageStyle != HomeLayoutStyle.FOCUS_LIST
                val hasPageIndicator = showHomePageIndicator
                val workspaceEndReserve = if (dockMetrics.placement == DockPlacement.END) {
                    if (showDockForPage) dockMetrics.workspaceReserveEndDp.dp else AuroraSpacing.md
                } else {
                    AuroraSpacing.workspaceHorizontalMargin
                }
                val workspaceBottomReserve = HomeLayoutMetricsCalculator.computeWorkspaceBottomReserveDp(
                    dockMetrics = dockMetrics,
                    showDock = showDockForPage,
                    showDockLabels = showDockLabels,
                    showBottomSearchPill = showBottomSearchPill,
                    hasPageIndicator = hasPageIndicator,
                    isLandscapeCompactHeight = isLandscapeCompactHeight,
                    showEditBottomBar = showEditChrome,
                ).dp
                val pageColumnTapModifier = if (!isEditMode) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            runCatching { homeFocusRequester.requestFocus() }
                        },
                        onDoubleClick = if (state.settings.doubleTapAction != DoubleTapAction.NONE) {
                            {
                                when (state.settings.doubleTapAction) {
                                    DoubleTapAction.NONE -> Unit
                                    DoubleTapAction.LOCK_SCREEN -> onDoubleTapAction?.invoke(DoubleTapAction.LOCK_SCREEN)
                                    DoubleTapAction.SPOTLIGHT -> onOpenSpotlight("")
                                    DoubleTapAction.CONTROL_PANEL -> onOpenControlPanel()
                                    DoubleTapAction.SETTINGS -> onOpenSettings()
                                    DoubleTapAction.APP_LIBRARY -> {
                                        if (showAppLibrary) {
                                            scope.launch {
                                                pagerState.scrollToPageRespectingMotion(
                                                    workspacePages.size,
                                                    reduceMotion,
                                                )
                                            }
                                        } else {
                                            onOpenAppLibraryModal()
                                        }
                                    }
                                }
                            }
                        } else null,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (state.settings.desktopLocked) {
                                onShowMessage(lockedNotice)
                            } else {
                                quickSheetState.showQuickCustomizeSheet = true
                            }
                        },
                    )
                } else {
                    Modifier
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(safeAreaInsets)
                        .then(pageColumnTapModifier)
                        .padding(
                            start = if (isLandscapeCompactHeight) AuroraSpacing.md else AuroraSpacing.workspaceHorizontalMargin,
                            end = workspaceEndReserve,
                            top = if (isLandscapeCompactHeight) AuroraSpacing.xs else AuroraSpacing.sm,
                            bottom = workspaceBottomReserve,
                        ),
                ) {
                    if (!isDefaultHome && pageIndex == 0 && !isEditMode) {
                        PreviewModeBanner(
                            onSetDefault = onRequestSetDefaultHome,
                            compact = isLandscapeCompactHeight,
                            modifier = Modifier
                                .widthIn(max = HomeLayoutMetricsCalculator.TABLET_SMART_GLANCE_MAX_WIDTH_DP.dp)
                                .padding(bottom = if (isLandscapeCompactHeight) AuroraSpacing.xs else AuroraSpacing.sm),
                        )
                    }

                    if (showEditChrome) {
                        CompositionLocalProvider(LocalAuroraPalette provides homeChromePalette) {
                            EditModeTopBar(
                                canUndo = canUndo,
                                canRedo = canRedo,
                                onUndo = {
                                    lastDroppedItemIdRef.value = null
                                    viewModel.undo()
                                },
                                onRedo = {
                                    lastDroppedItemIdRef.value = null
                                    viewModel.redo()
                                },
                                onOpenSettings = {
                                    viewModel.exitEditMode()
                                    onOpenSettings()
                                },
                                onFinishEdit = viewModel::exitEditMode,
                                modifier = Modifier
                                    .widthIn(max = HomeLayoutMetricsCalculator.TABLET_GRID_MAX_WIDTH_DP.dp)
                                    .padding(bottom = if (isLandscapeCompactHeight) AuroraSpacing.xs else AuroraSpacing.sm)
                                    .onGloballyPositioned { coords ->
                                        editTopBarCoordsByPageRef[pageIndex] = coords
                                    },
                            )
                        }
                    }

                    if (page != null) {
                        if (effectivePageStyle == HomeLayoutStyle.FOCUS_LIST) {
                            val focusItems = remember(state.workspace.dockItems, page.items, state.catalogByKey) {
                                HomeLayoutMetricsCalculator.collectFocusListItems(
                                    dockItems = state.workspace.dockItems,
                                    page1Items = page.items,
                                    catalogByKey = state.catalogByKey,
                                )
                            }
                            val allVisibleApps = remember(state.catalogByKey) {
                                state.catalogByKey.values.filter { !it.isHidden }
                            }
                            FocusListPageContent(
                                items = focusItems,
                                allVisibleApps = allVisibleApps,
                                catalogByKey = state.catalogByKey,
                                settings = state.settings,
                                badgeCounts = badgeCounts,
                                iconVisualStyle = effectiveIconVisualStyle,
                                iconLoader = viewModel.iconLoader,
                                iconOverrides = effectiveIconOverrides,
                                wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                isLightHomeChrome = isLightHomeChrome,
                                chromeAccent = homeChromePalette.accent,
                                chromeOnAccent = homeChromePalette.onAccent,
                                parallaxFractionProvider = effectiveParallaxProvider,
                                depthTiltXProvider = effectiveTiltXProvider,
                                depthTiltYProvider = effectiveTiltYProvider,
                                compactHeader = safeHeightDp < 640.dp,
                                homeButtonSignal = homeButtonSignal,
                                clockAndBatteryState = sharedClockBatteryState,
                                onLaunchApp = { item, bounds ->
                                    val entry = state.catalogByKey[item.component]
                                    if (item.orphanSinceEpochMs != null && entry == null) {
                                        onShowMessage(orphanNotice)
                                    } else {
                                        val srcRect = android.graphics.Rect(
                                            bounds.left.toInt(),
                                            bounds.top.toInt(),
                                            bounds.right.toInt(),
                                            bounds.bottom.toInt(),
                                        )
                                        onLaunchApp(item.component, srcRect)
                                    }
                                },
                                onLaunchAppEntry = { entry, bounds ->
                                    val srcRect = android.graphics.Rect(
                                        bounds.left.toInt(),
                                        bounds.top.toInt(),
                                        bounds.right.toInt(),
                                        bounds.bottom.toInt(),
                                    )
                                    onLaunchApp(entry.key, srcRect)
                                },
                                onLaunchShortcut = { item, bounds ->
                                    val srcRect = android.graphics.Rect(
                                        bounds.left.toInt(),
                                        bounds.top.toInt(),
                                        bounds.right.toInt(),
                                        bounds.bottom.toInt(),
                                    )
                                    onLaunchShortcut(LaunchTarget.Pinned(item, srcRect))
                                },
                                onOpenFolder = onOpenFolder,
                                onOpenQuickActions = { item, bounds ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    qaAnchorBounds = bounds
                                    viewModel.openQuickActions(item)
                                },
                                onOpenAppInfo = { key ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.openAppInfo(key)
                                },
                                onOpenAllApps = openAppLibraryAction,
                                onEnterEditMode = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    tryEnterEditMode()
                                },
                                folderTileSlot = folderTileSlot,
                                modifier = Modifier
                                    .widthIn(max = HomeLayoutMetricsCalculator.FOCUS_LIST_MAX_WIDTH_DP.dp)
                                    .fillMaxSize(),
                            )
                        } else if (
                            effectivePageStyle == HomeLayoutStyle.CLASSIC_GRID &&
                            page.items.isEmpty() &&
                            (!showDock || state.workspace.dockItems.isEmpty()) &&
                            !isEditMode
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                    modifier = Modifier
                                        .widthIn(max = 360.dp)
                                        .clip(RoundedCornerShape(AuroraRadii.card))
                                        .background(palette.surface.copy(alpha = 0.92f))
                                        .padding(AuroraSpacing.lg),
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_empty_title),
                                        style = AuroraTypography.titleMedium,
                                        color = palette.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.home_empty_body),
                                        style = AuroraTypography.bodyMedium,
                                        color = palette.onSurfaceSecondary,
                                    )
                                }
                            }
                        } else {
                            val cols = state.workspace.gridSpec.columns
                            val desktopGridMaxWidthDp: Dp? = when {
                                isLandscapeCompactHeight && !isTabletViewport -> {
                                    val availableLandscapeGridWidthDp = (
                                        safeWidthDp.value -
                                            AuroraSpacing.md.value -
                                            workspaceEndReserve.value
                                        ).roundToInt().coerceAtLeast(1)
                                    HomeLayoutMetricsCalculator.resolveLandscapeDesktopMaxWidthDp(
                                        screenWidthDp = availableLandscapeGridWidthDp,
                                        columns = cols,
                                    ).dp
                                }
                                configuration.screenWidthDp >= HomeLayoutMetricsCalculator.WIDE_TABLET_MIN_WIDTH_DP ->
                                    HomeLayoutMetricsCalculator.TABLET_GRID_MAX_WIDTH_DP.dp
                                else -> null
                            }
                            BoxWithConstraints(
                                modifier = Modifier
                                    .then(
                                        if (desktopGridMaxWidthDp != null) {
                                            Modifier.widthIn(max = desktopGridMaxWidthDp)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .fillMaxSize()
                                    .then(if (isEditMode) Modifier else Modifier.clipToBounds())
                                    .onGloballyPositioned { coords ->
                                        gridCoordsByPageRef[pageIndex] = coords
                                    },
                            ) {
                                val rows = state.workspace.gridSpec.rows
                                val visiblePageItems = remember(page.items, state.catalogByKey) {
                                    page.items.filter { item ->
                                        item !is WorkspaceItem.App || state.catalogByKey[item.component]?.isHidden != true
                                    }
                                }

                                val renderDesktopGridItem: @Composable (
                                    item: WorkspaceItem,
                                    slot: DesktopItemRenderSlot,
                                ) -> Unit = { item, slot ->
                                    val iconDp = slot.iconDp
                                    val showGridLabels = slot.showLabels
                                    key(item.id.value) {
                                        val isBeingDragged = activeDrag?.draggedItemId == item.id
                                        val isWidgetItem = item is WorkspaceItem.Widget || item is WorkspaceItem.WidgetStack

                                        val a11yActions = remember(item.id, isEditMode, state.settings.desktopLocked) {
                                            listOf(
                                                CustomAccessibilityAction(a11yLeft) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.moveItemByAccessibility(
                                                            itemId = item.id,
                                                            dx = -1,
                                                            dy = 0,
                                                            defaultFolderTitle = defaultFolderTitle,
                                                            smartHeaderPageId = latestSmartHeaderPageId.value,
                                                        )
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yRight) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.moveItemByAccessibility(
                                                            itemId = item.id,
                                                            dx = 1,
                                                            dy = 0,
                                                            defaultFolderTitle = defaultFolderTitle,
                                                            smartHeaderPageId = latestSmartHeaderPageId.value,
                                                        )
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yUp) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.moveItemByAccessibility(
                                                            itemId = item.id,
                                                            dx = 0,
                                                            dy = -1,
                                                            defaultFolderTitle = defaultFolderTitle,
                                                            smartHeaderPageId = latestSmartHeaderPageId.value,
                                                        )
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yDown) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.moveItemByAccessibility(
                                                            itemId = item.id,
                                                            dx = 0,
                                                            dy = 1,
                                                            defaultFolderTitle = defaultFolderTitle,
                                                            smartHeaderPageId = latestSmartHeaderPageId.value,
                                                        )
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yNextPage) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.moveItemToNextPageByAccessibility(
                                                            itemId = item.id,
                                                            defaultFolderTitle = defaultFolderTitle,
                                                            onLimitReached = { onShowMessage(pageMaxLimitNotice) },
                                                            smartHeaderPageId = latestSmartHeaderPageId.value,
                                                        )
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yMoveDialog) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        moveDialogTarget = item
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yRemove) {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.removeItemFromHome(item.id)
                                                    }
                                                    true
                                                },
                                                CustomAccessibilityAction(a11yEdit) {
                                                    tryEnterEditMode()
                                                    true
                                                },
                                            )
                                        }

                                        val itemCoordsRef = remember(item.id) { PlainRef<LayoutCoordinates?>(null) }
                                        DisposableEffect(item.id, page.id) {
                                            onDispose {
                                                if (desktopItemCoordsRef[item.id]?.first == page.id) {
                                                    desktopItemCoordsRef.remove(item.id)
                                                }
                                            }
                                        }

                                        val targetOffsetX = slot.offsetX.value
                                        val targetOffsetY = slot.offsetY.value
                                        val lastSlotLayoutRef = remember {
                                            PlainRef(Triple(effectivePageStyle, slot.width.value, slot.height.value))
                                        }
                                        val isGridResized = lastSlotLayoutRef.value.first != effectivePageStyle ||
                                            abs(lastSlotLayoutRef.value.second - slot.width.value) > 0.5f ||
                                            abs(lastSlotLayoutRef.value.third - slot.height.value) > 0.5f
                                        SideEffect {
                                            lastSlotLayoutRef.value = Triple(effectivePageStyle, slot.width.value, slot.height.value)
                                        }
                                        val isJustDropped = item.id == lastDroppedItemIdRef.value &&
                                            (System.currentTimeMillis() - lastDroppedTimeMsRef.value) < 600L
                                        val snapPositionImmediately = reduceMotion || isGridResized || isJustDropped
                                        val shouldAnimatePosition = isEditMode && !snapPositionImmediately
                                        val animatedOffsetX = if (shouldAnimatePosition) {
                                            animateFloatAsState(
                                                targetValue = targetOffsetX,
                                                animationSpec = AuroraMotion.snappySpring(),
                                                label = "gridItemX",
                                            )
                                        } else {
                                            null
                                        }
                                        val animatedOffsetY = if (shouldAnimatePosition) {
                                            animateFloatAsState(
                                                targetValue = targetOffsetY,
                                                animationSpec = AuroraMotion.snappySpring(),
                                                label = "gridItemY",
                                            )
                                        } else {
                                            null
                                        }

                                        val itemDragLayerModifier = if (isEditMode || isBeingDragged) {
                                            Modifier.graphicsLayer {
                                                if (animatedOffsetX == null || animatedOffsetY == null) {
                                                    translationX = 0f
                                                    translationY = 0f
                                                } else {
                                                    translationX = (animatedOffsetX.value - targetOffsetX).dp.toPx()
                                                    translationY = (animatedOffsetY.value - targetOffsetY).dp.toPx()
                                                }
                                                alpha = if (isBeingDragged) 0.28f else 1f
                                                val hoverScale = if (!isBeingDragged && dragOverlayState.hoveredItemId == item.id) {
                                                    if (isWidgetItem) 1.04f else 1.12f
                                                } else {
                                                    1f
                                                }
                                                scaleX = hoverScale
                                                scaleY = hoverScale
                                            }
                                        } else {
                                            Modifier
                                        }

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .offset(x = slot.offsetX, y = slot.offsetY)
                                                .size(width = slot.width, height = slot.height)
                                                .onGloballyPositioned { coords ->
                                                    itemCoordsRef.value = coords
                                                    desktopItemCoordsRef[item.id] = Triple(page.id, item, coords)
                                                }
                                                .then(itemDragLayerModifier),
                                        ) {
                                            if (isEditMode && !isWidgetItem) {
                                                ItemHoverHaloOverlay(
                                                    itemId = item.id,
                                                    isBeingDragged = isBeingDragged,
                                                    dragOverlayState = dragOverlayState,
                                                    haloSizeDp = slot.hoverHaloSizeDp,
                                                    isWidget = false,
                                                )
                                            }
                                            when (item) {
                                                is WorkspaceItem.App -> {
                                                    val entry = state.catalogByKey[item.component]
                                                    val fallbackLabel = entry?.label ?: item.component.packageName.substringAfterLast('.')
                                                    val label = state.settings.effectiveAppLabel(item.component, fallbackLabel)
                                                    val bmp = rememberAppIcon(
                                                        iconLoader = viewModel.iconLoader,
                                                        key = item.component,
                                                        iconPackPackage = state.settings.selectedIconPackPackage,
                                                        overrideSpec = effectiveIconOverrides[item.component],
                                                    )
                                                    val compactComponentKey = item.component.asCompactKey()
                                                    val perAppSwipeAction = state.settings.perAppSwipeUpActions[compactComponentKey]
                                                    val hasSwipeUpGesture = state.settings.perAppSwipeUpActions.containsKey(compactComponentKey) &&
                                                        perAppSwipeAction?.type != AppSwipeActionType.NONE
                                                    val perAppSwipeModifier = Modifier.perAppSwipeUpGesture(
                                                        enabled = !isEditMode && !isDragging,
                                                        action = perAppSwipeAction,
                                                        onTrigger = { action ->
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            when (action.type) {
                                                                AppSwipeActionType.NONE -> Unit
                                                                AppSwipeActionType.OPEN_APP_INFO -> viewModel.openAppInfo(item.component)
                                                                AppSwipeActionType.OPEN_SPOTLIGHT -> onOpenSpotlight("")
                                                                AppSwipeActionType.LAUNCH_APP -> {
                                                                    action.targetComponentKey()?.let { targetKey ->
                                                                        onLaunchApp(targetKey, null)
                                                                    }
                                                                }
                                                            }
                                                        },
                                                    )
                                                    AppIconTile(
                                                        label = label,
                                                        iconBitmap = bmp,
                                                        iconSize = iconDp,
                                                        showLabel = showGridLabels,
                                                        iconShape = state.settings.iconShape,
                                                        monochromeEnabled = state.settings.monochromeIcons,
                                                        iconVisualStyle = effectiveIconVisualStyle,
                                                        isSuspendedOrPaused = entry == null || entry.isSuspended || entry.isQuietModePaused,
                                                        isLocked = entry?.isLocked == true,
                                                        isEditMode = isEditMode,
                                                        badgeCount = if (state.settings.notificationBadgesEnabled) {
                                                            badgeCounts[item.component.packageName] ?: 0
                                                        } else {
                                                            0
                                                        },
                                                        profileBadge = entry?.profileBadge ?: app.aurora.launcher.core.model.ProfileBadge.PERSONAL,
                                                        useWallpaperScrimForLabel = true,
                                                        wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                                        hasSwipeUpGesture = hasSwipeUpGesture,
                                                        accessibilityActions = a11yActions,
                                                        modifier = perAppSwipeModifier,
                                                        onClick = {
                                                            if (isEditMode) return@AppIconTile
                                                            if (item.orphanSinceEpochMs != null && entry == null) {
                                                                onShowMessage(orphanNotice)
                                                            } else {
                                                                val b = itemCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                                                val srcRect = android.graphics.Rect(
                                                                    b.left.toInt(),
                                                                    b.top.toInt(),
                                                                    b.right.toInt(),
                                                                    b.bottom.toInt(),
                                                                )
                                                                onLaunchApp(item.component, srcRect)
                                                            }
                                                        },
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            if (!isEditMode) {
                                                                qaAnchorBounds = itemCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                                                viewModel.openQuickActions(item)
                                                            }
                                                        },
                                                        onRemoveClick = {
                                                            if (state.settings.desktopLocked) {
                                                                onShowMessage(lockedNotice)
                                                            } else {
                                                                viewModel.removeItemFromHome(item.id)
                                                            }
                                                        },
                                                    )
                                                }

                                                is WorkspaceItem.PinnedShortcut -> {
                                                    val shortcutBmp = rememberShortcutIcon(
                                                        iconLoader = viewModel.iconLoader,
                                                        packageName = item.packageName,
                                                        shortcutId = item.shortcutId,
                                                        userSerial = item.userSerial,
                                                        iconPackPackage = state.settings.selectedIconPackPackage,
                                                    )
                                                    AppIconTile(
                                                        label = item.label,
                                                        iconBitmap = shortcutBmp,
                                                        iconSize = iconDp,
                                                        showLabel = showGridLabels,
                                                        iconShape = state.settings.iconShape,
                                                        monochromeEnabled = state.settings.monochromeIcons,
                                                        iconVisualStyle = effectiveIconVisualStyle,
                                                        isEditMode = isEditMode,
                                                        useWallpaperScrimForLabel = true,
                                                        wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                                        accessibilityActions = a11yActions,
                                                        onClick = {
                                                            if (!isEditMode) {
                                                                val b = itemCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                                                val srcRect = android.graphics.Rect(
                                                                    b.left.toInt(),
                                                                    b.top.toInt(),
                                                                    b.right.toInt(),
                                                                    b.bottom.toInt(),
                                                                )
                                                                onLaunchShortcut(LaunchTarget.Pinned(item, srcRect))
                                                            }
                                                        },
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            if (!isEditMode) {
                                                                qaAnchorBounds = itemCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                                                viewModel.openQuickActions(item)
                                                            }
                                                        },
                                                        onRemoveClick = {
                                                            if (state.settings.desktopLocked) {
                                                                onShowMessage(lockedNotice)
                                                            } else {
                                                                viewModel.removeItemFromHome(item.id)
                                                            }
                                                        },
                                                    )
                                                }

                                                is WorkspaceItem.Folder -> {
                                                    val visibleFolder = remember(item, state.catalogByKey) {
                                                        item.copy(
                                                            children = item.children.filter {
                                                                state.catalogByKey[it.component]?.isHidden != true
                                                            },
                                                        )
                                                    }
                                                    folderTileSlot(
                                                        visibleFolder,
                                                        iconDp,
                                                        showGridLabels,
                                                        isEditMode,
                                                        true,
                                                        a11yActions,
                                                        { if (!isEditMode) onOpenFolder(item.id) },
                                                        {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            tryEnterEditMode()
                                                        },
                                                        {
                                                            if (state.settings.desktopLocked) {
                                                                onShowMessage(lockedNotice)
                                                            } else {
                                                                viewModel.removeItemFromHome(item.id)
                                                            }
                                                        },
                                                    )
                                                }

                                                is WorkspaceItem.Widget -> {
                                                    widgetSlot(
                                                        item,
                                                        isEditMode,
                                                        isDragging,
                                                        {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            tryEnterEditMode()
                                                        },
                                                        Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp),
                                                    )
                                                }

                                                is WorkspaceItem.WidgetStack -> {
                                                    widgetStackSlot(
                                                        item,
                                                        isEditMode,
                                                        isDragging,
                                                        {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            tryEnterEditMode()
                                                        },
                                                        Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp),
                                                    )
                                                }
                                            }
                                            if (isEditMode && isWidgetItem) {
                                                ItemHoverHaloOverlay(
                                                    itemId = item.id,
                                                    isBeingDragged = isBeingDragged,
                                                    dragOverlayState = dragOverlayState,
                                                    haloSizeDp = slot.hoverHaloSizeDp,
                                                    isWidget = true,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (effectivePageStyle == HomeLayoutStyle.THUMB_REACH) {
                                    val thumbRowLayout = remember(visiblePageItems) {
                                        val rowRanges = visiblePageItems.mapNotNull { item ->
                                            val b = desktopCoords(item) ?: return@mapNotNull null
                                            b.y until (b.y + b.spanY)
                                        }
                                        HomeLayoutMetricsCalculator.compactOccupiedRowMapping(rowRanges)
                                    }
                                    val compactRowMap = thumbRowLayout.first
                                    val compactRowCount = thumbRowLayout.second
                                    val thumbMetrics = remember(
                                        maxWidth,
                                        maxHeight,
                                        cols,
                                        rows,
                                        compactRowCount,
                                        state.settings.iconSizeDp,
                                        state.settings.showIconLabels,
                                        density.fontScale,
                                        isTabletViewport,
                                    ) {
                                        HomeLayoutMetricsCalculator.computeThumbReachMetrics(
                                            workspaceWidthDp = maxWidth.value,
                                            workspaceHeightDp = maxHeight.value,
                                            columns = cols,
                                            rows = rows,
                                            minOccupiedRow = 0,
                                            maxOccupiedRowExclusive = compactRowCount,
                                            preferredIconSizeDp = state.settings.iconSizeDp,
                                            showLabelsRequested = state.settings.showIconLabels,
                                            fontScale = density.fontScale,
                                            isTabletViewport = isTabletViewport,
                                        )
                                    }
                                    val thumbHeaderHeightDp = thumbMetrics.headerHeightDp.dp
                                    val thumbCellW = thumbMetrics.cellMetrics.cellWidthDp.dp
                                    val thumbCellH = thumbMetrics.cellMetrics.cellHeightDp.dp
                                    val thumbIconDp = thumbMetrics.cellMetrics.iconSizeDp.dp
                                    val thumbShowLabels = thumbMetrics.cellMetrics.showLabels
                                    val thumbHoverHaloDp = thumbMetrics.cellMetrics.hoverHaloSizeDp.dp

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .offset(x = 0.dp, y = 0.dp)
                                            .size(width = maxWidth, height = thumbHeaderHeightDp)
                                            .zIndex(5f),
                                    ) {
                                        EditorialDepthClockHeader(
                                            wallpaperStyle = state.settings.wallpaperStyle,
                                            wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                            isLightHomeChrome = isLightHomeChrome,
                                            depthEffectEnabled = state.settings.depthEffectEnabled,
                                            potatoMode = state.settings.potatoModeEnabled,
                                            parallaxFractionProvider = effectiveParallaxProvider,
                                            depthTiltXProvider = effectiveTiltXProvider,
                                            depthTiltYProvider = effectiveTiltYProvider,
                                            clockAndBatteryState = sharedClockBatteryState,
                                            compact = thumbMetrics.headerHeightDp < 132f,
                                            modifier = Modifier
                                                .widthIn(max = HomeLayoutMetricsCalculator.TABLET_SMART_GLANCE_MAX_WIDTH_DP.dp)
                                                .fillMaxWidth(),
                                        )
                                    }

                                    if (visiblePageItems.isEmpty() && (!showDock || state.workspace.dockItems.isEmpty())) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .offset(x = 0.dp, y = thumbHeaderHeightDp)
                                                .size(width = maxWidth, height = thumbMetrics.lowerZoneHeightDp.dp),
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                                modifier = Modifier
                                                    .widthIn(max = 360.dp)
                                                    .clip(RoundedCornerShape(AuroraRadii.card))
                                                    .background(palette.surface.copy(alpha = 0.90f))
                                                    .padding(AuroraSpacing.lg),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.home_empty_title),
                                                    style = AuroraTypography.titleMedium,
                                                    color = palette.onSurface,
                                                )
                                                Text(
                                                    text = stringResource(R.string.home_empty_body),
                                                    style = AuroraTypography.bodyMedium,
                                                    color = palette.onSurfaceSecondary,
                                                )
                                            }
                                        }
                                    } else {
                                        val lowerTopOrigin = thumbHeaderHeightDp + thumbMetrics.topBreathingOffsetDp.dp
                                        visiblePageItems.forEach { item ->
                                            val bounds = desktopCoords(item) ?: return@forEach
                                            val (cx, cy, sx, sy) = bounds
                                            val relativeRow = compactRowMap[cy] ?: 0
                                            renderDesktopGridItem(
                                                item,
                                                DesktopItemRenderSlot(
                                                    offsetX = thumbCellW * cx,
                                                    offsetY = lowerTopOrigin + thumbCellH * relativeRow,
                                                    width = thumbCellW * sx,
                                                    height = thumbCellH * sy,
                                                    iconDp = thumbIconDp,
                                                    showLabels = thumbShowLabels,
                                                    hoverHaloSizeDp = thumbHoverHaloDp,
                                                ),
                                            )
                                        }
                                    }
                                } else {
                                    val cellMetrics = remember(
                                        maxWidth,
                                        maxHeight,
                                        cols,
                                        rows,
                                        state.settings.iconSizeDp,
                                        state.settings.showIconLabels,
                                        density.fontScale,
                                        isTabletViewport,
                                    ) {
                                        HomeLayoutMetricsCalculator.computeGridCellMetrics(
                                            gridWidthDp = maxWidth.value,
                                            gridHeightDp = maxHeight.value,
                                            columns = cols,
                                            rows = rows,
                                            preferredIconSizeDp = state.settings.iconSizeDp,
                                            showLabelsRequested = state.settings.showIconLabels,
                                            fontScale = density.fontScale,
                                            isTabletViewport = isTabletViewport,
                                        )
                                    }
                                    val cellW = cellMetrics.cellWidthDp.dp
                                    val cellH = cellMetrics.cellHeightDp.dp
                                    val iconDp = cellMetrics.iconSizeDp.dp
                                    val showGridLabels = cellMetrics.showLabels

                                    val showSmartHeader = page.id == smartHeaderPageId &&
                                        state.settings.showSmartHeaderOnPage1 &&
                                        visiblePageItems.none { item ->
                                            val b = desktopCoords(item) ?: return@none false
                                            b.y == 0
                                        }

                                    if (showSmartHeader) {
                                        DisposableEffect(page.id) {
                                            onDispose {
                                                smartHeaderCoordsRef.value = null
                                            }
                                        }
                                        val isCompactHeader = cellMetrics.smartGlanceMode == SmartGlanceLayoutMode.COMPACT_ROW
                                        val smartGlanceWidthDp = minOf(
                                            maxWidth.value,
                                            HomeLayoutMetricsCalculator.TABLET_SMART_GLANCE_MAX_WIDTH_DP,
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .offset(x = 0.dp, y = 0.dp)
                                                .size(width = maxWidth, height = cellH)
                                                .padding(
                                                    horizontal = 4.dp,
                                                    vertical = if (isCompactHeader) 2.dp else 4.dp,
                                                )
                                                .onGloballyPositioned { coords ->
                                                    smartHeaderCoordsRef.value = coords
                                                }
                                                .zIndex(10f),
                                        ) {
                                            SmartGlanceHeader(
                                                layoutMode = cellMetrics.smartGlanceMode,
                                                availableWidthDp = smartGlanceWidthDp,
                                                wallpaperStyle = state.settings.wallpaperStyle,
                                                wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                                isLightHomeChrome = isLightHomeChrome,
                                                chromeAccent = homeChromePalette.accent,
                                                depthEffectEnabled = state.settings.depthEffectEnabled,
                                                potatoMode = state.settings.potatoModeEnabled,
                                                parallaxFractionProvider = effectiveParallaxProvider,
                                                depthTiltXProvider = effectiveTiltXProvider,
                                                depthTiltYProvider = effectiveTiltYProvider,
                                                clockAndBatteryState = sharedClockBatteryState,
                                                showInlineSearchBar = !normalModeShowsBottomSearchPill,
                                                onOpenSearch = { launchSpotlight() },
                                                isEditMode = isEditMode,
                                                onDelete = {
                                                    if (state.settings.desktopLocked) {
                                                        onShowMessage(lockedNotice)
                                                    } else {
                                                        viewModel.removeSmartHeader()
                                                        onShowMessage(smartGlanceRemovedNotice)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .widthIn(max = HomeLayoutMetricsCalculator.TABLET_SMART_GLANCE_MAX_WIDTH_DP.dp)
                                                    .fillMaxSize(),
                                            )
                                        }
                                    }

                                    if (isEditMode) {
                                        val guideAlpha = if (isDragging) {
                                            if (isLightWallpaperBackdrop) 0.52f else 0.56f
                                        } else {
                                            if (isLightWallpaperBackdrop) 0.42f else 0.44f
                                        }
                                        val cellGuideColor = if (isLightWallpaperBackdrop) {
                                            Color(0xFF11161F).copy(alpha = guideAlpha)
                                        } else {
                                            Color.White.copy(alpha = guideAlpha)
                                        }
                                        val guideWidth = if (isDragging) 1.dp else 0.75.dp
                                        for (ry in 0 until rows) {
                                            if (ry == 0 && showSmartHeader) continue
                                            for (cx in 0 until cols) {
                                                Box(
                                                    modifier = Modifier
                                                        .offset(x = cellW * cx, y = cellH * ry)
                                                        .size(width = cellW, height = cellH)
                                                        .padding(4.dp)
                                                        .border(
                                                            width = guideWidth,
                                                            color = cellGuideColor,
                                                            shape = RoundedCornerShape(14.dp),
                                                        ),
                                                )
                                            }
                                        }
                                        DesktopDropPreviewOverlay(
                                            pageId = page.id,
                                            cellW = cellW,
                                            cellH = cellH,
                                            dragOverlayState = dragOverlayState,
                                        )
                                    }

                                    visiblePageItems.forEach { item ->
                                        val bounds = desktopCoords(item) ?: return@forEach
                                        val (cx, cy, sx, sy) = bounds
                                        renderDesktopGridItem(
                                            item,
                                            DesktopItemRenderSlot(
                                                offsetX = cellW * cx,
                                                offsetY = cellH * cy,
                                                width = cellW * sx,
                                                height = cellH * sy,
                                                iconDp = iconDp,
                                                showLabels = showGridLabels,
                                                hoverHaloSizeDp = cellMetrics.hoverHaloSizeDp.dp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Kept mounted across Home/App Library swipes so graphicsLayer drives transitions without recreating the Dock.
        if (showDock || showBottomSearchPill || showHomePageIndicator || showEditChrome) {
            val appLibPageIdx = workspacePages.size
            val appLibSwipeProgress: () -> Float = remember(pagerState, showAppLibrary, appLibPageIdx) {
                {
                    if (!showAppLibrary || appLibPageIdx <= 0) {
                        0f
                    } else {
                        ((pagerState.currentPage + pagerState.currentPageOffsetFraction) - (appLibPageIdx - 1))
                            .coerceIn(0f, 1f)
                    }
                }
            }
            val dockSwipeVisibilityModifier = Modifier
                .graphicsLayer {
                    val progress = appLibSwipeProgress()
                    alpha = (1f - progress * 1.35f).coerceIn(0f, 1f)
                    val slidePx = if (rootWidthPx > 0) rootWidthPx.toFloat() else size.width * 4f
                    translationX = -progress * slidePx
                }
                .drawWithContent {
                    if (appLibSwipeProgress() < 0.99f) {
                        drawContent()
                    }
                }

            val dockSwipeUpModifier = Modifier.pointerInput(
                isEditMode,
                isDragging,
                state.settings.swipeUpAction,
                showAppLibrary,
                workspacePages.size,
            ) {
                if (isEditMode || isDragging) return@pointerInput
                var dySum = 0f
                detectVerticalDragGestures(
                    onDragStart = { dySum = 0f },
                    onVerticalDrag = { _, dy ->
                        if (showAppLibrary && pagerState.currentPage == workspacePages.size) return@detectVerticalDragGestures
                        dySum += dy
                        if (dySum < -32.dp.toPx()) {
                            dySum = 0f
                            when (state.settings.swipeUpAction) {
                                SwipeUpAction.APP_LIBRARY -> {
                                    if (showAppLibrary) {
                                        scope.launch {
                                            pagerState.scrollToPageRespectingMotion(
                                                workspacePages.size,
                                                latestReduceMotion.value,
                                            )
                                        }
                                    } else {
                                        onOpenAppLibraryModal()
                                    }
                                }
                                SwipeUpAction.SPOTLIGHT -> launchSpotlight()
                                SwipeUpAction.NONE -> Unit
                            }
                        }
                    },
                )
            }

            val dockTiltParallaxActive = state.settings.depthEffectEnabled &&
                state.settings.depthTiltParallaxEnabled &&
                !reduceMotion &&
                !state.settings.potatoModeEnabled &&
                !isEditMode &&
                !isDragging
            val dockTiltTxMaxPx = with(density) { 2.5.dp.toPx() }
            val dockTiltTyMaxPx = with(density) { 2.dp.toPx() }
            val latestDockTiltParallaxActive = rememberUpdatedState(dockTiltParallaxActive)
            val dockParallaxOffsetProvider: () -> Offset = remember(
                effectiveTiltXProvider,
                effectiveTiltYProvider,
                dockTiltTxMaxPx,
                dockTiltTyMaxPx,
            ) {
                {
                    if (latestDockTiltParallaxActive.value) {
                        Offset(
                            x = effectiveTiltXProvider() * dockTiltTxMaxPx,
                            y = effectiveTiltYProvider() * dockTiltTyMaxPx,
                        )
                    } else {
                        Offset.Zero
                    }
                }
            }
            val dockOriginProvider: () -> Offset = remember(dockOriginInRootState) {
                { dockOriginInRootState.value }
            }

            val dockBlurRadiusDp = if (
                !suppressDockBackdropBlur &&
                !state.settings.potatoModeEnabled &&
                state.settings.wallpaperStyle != WallpaperStyle.SYSTEM_WALLPAPER &&
                glassTier != GlassTier.TIER_C_SOLID &&
                rootWidthPx > 0 &&
                rootHeightPx > 0
            ) {
                state.settings.resolveDockBlurDp()
            } else {
                0
            }
            val dockBackdropContent: (@Composable BoxScope.() -> Unit)? = if (dockBlurRadiusDp > 0) {
                {
                    ProceduralWallpaperDockBackdrop(
                        style = state.settings.wallpaperStyle,
                        customWallpaperPath = state.settings.customWallpaperPath,
                        rootWidthPx = rootWidthPx,
                        rootHeightPx = rootHeightPx,
                        blurRadiusDp = dockBlurRadiusDp,
                        dockOriginInRootProvider = dockOriginProvider,
                        dockParallaxOffsetProvider = dockParallaxOffsetProvider,
                        parallaxFractionProvider = effectiveParallaxProvider,
                        tiltXProvider = effectiveTiltXProvider,
                        tiltYProvider = effectiveTiltYProvider,
                        potatoMode = state.settings.potatoModeEnabled,
                        dimAlpha = state.settings.wallpaperDimAlpha,
                        depthEffectEnabled = state.settings.depthEffectEnabled,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                null
            }

            val catalogLoaded = state.catalogByKey.isNotEmpty()
            val visibleDockItems = remember(state.workspace.dockItems, state.catalogByKey, catalogLoaded) {
                filterVisibleDockItems(state.workspace.dockItems, state.catalogByKey)
            }
            val slots = if (isEditMode) {
                state.workspace.gridSpec.dockSlots
            } else {
                visibleDockItems.size.coerceIn(1, state.workspace.gridSpec.dockSlots)
            }

            val renderDockSlot: @Composable (Int, Modifier) -> Unit = { slotIdx, slotModifier ->
                val dockItem = visibleDockItems.getOrNull(slotIdx)
                key(dockItem?.id?.value ?: -(slotIdx + 1L)) {
                    val isDockBeingDragged = activeDrag?.draggedItemId == dockItem?.id
                    val dockSlotCoordsRef = remember(dockItem?.id) { PlainRef<LayoutCoordinates?>(null) }
                    if (dockItem != null) {
                        DisposableEffect(dockItem.id) {
                            onDispose { dockItemCoordsRef.remove(dockItem.id) }
                        }
                    }
                    val dockA11yActions = remember(
                        dockItem?.id,
                        dockItem is WorkspaceItem.Folder,
                        state.settings.desktopLocked,
                        a11yMoveDialog,
                        a11yRemove,
                        lockedNotice,
                    ) {
                        if (dockItem == null) {
                            emptyList()
                        } else if (dockItem is WorkspaceItem.Folder) {
                            listOf(
                                CustomAccessibilityAction(a11yMoveDialog) {
                                    if (state.settings.desktopLocked) {
                                        onShowMessage(lockedNotice)
                                    } else {
                                        moveDialogTarget = dockItem
                                    }
                                    true
                                },
                            )
                        } else {
                            listOf(
                                CustomAccessibilityAction(a11yMoveDialog) {
                                    if (state.settings.desktopLocked) {
                                        onShowMessage(lockedNotice)
                                    } else {
                                        moveDialogTarget = dockItem
                                    }
                                    true
                                },
                                CustomAccessibilityAction(a11yRemove) {
                                    if (state.settings.desktopLocked) {
                                        onShowMessage(lockedNotice)
                                    } else {
                                        viewModel.removeItemFromHome(dockItem.id)
                                    }
                                    true
                                },
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = slotModifier
                            .onGloballyPositioned { coords ->
                                dockSlotCoordsRef.value = coords
                                if (dockItem != null) {
                                    dockItemCoordsRef[dockItem.id] = dockItem to coords
                                }
                            }
                            .then(
                                if (isEditMode || isDockBeingDragged) {
                                    Modifier.graphicsLayer {
                                        alpha = if (isDockBeingDragged) 0.28f else 1f
                                        val isHover = dockItem != null &&
                                            !isDockBeingDragged &&
                                            dragOverlayState.hoveredItemId == dockItem.id
                                        val hoverScale = if (isHover) 1.12f else 1f
                                        scaleX = hoverScale
                                        scaleY = hoverScale
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (isEditMode) {
                            DockSlotHoverOrPreviewOverlay(
                                dockItemId = dockItem?.id,
                                isBeingDragged = isDockBeingDragged,
                                slotIdx = slotIdx,
                                iconSize = dockIconDp,
                                dragOverlayState = dragOverlayState,
                            )
                        }
                        when (dockItem) {
                            is WorkspaceItem.App -> {
                                val entry = state.catalogByKey[dockItem.component]
                                if (catalogLoaded && entry == null) {
                                    Spacer(modifier = Modifier.size(dockIconDp))
                                } else {
                                    val fallbackLabel = entry?.label ?: dockItem.component.packageName
                                    val label = state.settings.effectiveAppLabel(dockItem.component, fallbackLabel)
                                    val bmp = rememberAppIcon(
                                        iconLoader = viewModel.iconLoader,
                                        key = dockItem.component,
                                        iconPackPackage = state.settings.selectedIconPackPackage,
                                        overrideSpec = effectiveIconOverrides[dockItem.component],
                                    )
                                    val dockCompactKey = dockItem.component.asCompactKey()
                                    val dockSwipeAction = state.settings.perAppSwipeUpActions[dockCompactKey]
                                    val hasDockSwipeUpGesture = state.settings.perAppSwipeUpActions.containsKey(dockCompactKey) &&
                                        dockSwipeAction?.type != AppSwipeActionType.NONE
                                    val dockAppSwipeModifier = Modifier.perAppSwipeUpGesture(
                                        enabled = !isEditMode && !isDragging,
                                        action = dockSwipeAction,
                                        onTrigger = { action ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            when (action.type) {
                                                AppSwipeActionType.NONE -> Unit
                                                AppSwipeActionType.OPEN_APP_INFO -> viewModel.openAppInfo(dockItem.component)
                                                AppSwipeActionType.OPEN_SPOTLIGHT -> onOpenSpotlight("")
                                                AppSwipeActionType.LAUNCH_APP -> {
                                                    action.targetComponentKey()?.let { targetKey ->
                                                        onLaunchApp(targetKey, null)
                                                    }
                                                }
                                            }
                                        },
                                    )
                                    AppIconTile(
                                        label = label,
                                        iconBitmap = bmp,
                                        iconSize = dockIconDp,
                                        showLabel = showDockLabels,
                                        iconShape = state.settings.iconShape,
                                        monochromeEnabled = state.settings.monochromeIcons,
                                        iconVisualStyle = effectiveIconVisualStyle,
                                        isSuspendedOrPaused = entry == null || entry.isSuspended || entry.isQuietModePaused,
                                        isLocked = entry?.isLocked == true,
                                        isEditMode = isEditMode,
                                        badgeCount = if (state.settings.notificationBadgesEnabled) {
                                            badgeCounts[dockItem.component.packageName] ?: 0
                                        } else {
                                            0
                                        },
                                        profileBadge = entry?.profileBadge ?: app.aurora.launcher.core.model.ProfileBadge.PERSONAL,
                                        useWallpaperScrimForLabel = showDockLabels,
                                        wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                        hasSwipeUpGesture = hasDockSwipeUpGesture,
                                        modifier = dockAppSwipeModifier,
                                        accessibilityActions = dockA11yActions,
                                        onClick = {
                                            if (!isEditMode) {
                                                val b = dockSlotCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                                val srcRect = android.graphics.Rect(
                                                    b.left.toInt(),
                                                    b.top.toInt(),
                                                    b.right.toInt(),
                                                    b.bottom.toInt(),
                                                )
                                                onLaunchApp(dockItem.component, srcRect)
                                            }
                                        },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (!isEditMode) {
                                                qaAnchorBounds = dockSlotCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                                viewModel.openQuickActions(dockItem)
                                            }
                                        },
                                        onRemoveClick = {
                                            if (state.settings.desktopLocked) {
                                                onShowMessage(lockedNotice)
                                            } else {
                                                viewModel.removeItemFromHome(dockItem.id)
                                            }
                                        },
                                    )
                                }
                            }

                            is WorkspaceItem.PinnedShortcut -> {
                                val shortcutBmp = rememberShortcutIcon(
                                    iconLoader = viewModel.iconLoader,
                                    packageName = dockItem.packageName,
                                    shortcutId = dockItem.shortcutId,
                                    userSerial = dockItem.userSerial,
                                    iconPackPackage = state.settings.selectedIconPackPackage,
                                )
                                AppIconTile(
                                    label = dockItem.label,
                                    iconBitmap = shortcutBmp,
                                    iconSize = dockIconDp,
                                    showLabel = showDockLabels,
                                    iconShape = state.settings.iconShape,
                                    monochromeEnabled = state.settings.monochromeIcons,
                                    iconVisualStyle = effectiveIconVisualStyle,
                                    isEditMode = isEditMode,
                                    useWallpaperScrimForLabel = showDockLabels,
                                    wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
                                    accessibilityActions = dockA11yActions,
                                    onClick = {
                                        if (!isEditMode) {
                                            val b = dockSlotCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                            val srcRect = android.graphics.Rect(
                                                b.left.toInt(),
                                                b.top.toInt(),
                                                b.right.toInt(),
                                                b.bottom.toInt(),
                                            )
                                            onLaunchShortcut(LaunchTarget.Pinned(dockItem, srcRect))
                                        }
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (!isEditMode) {
                                            qaAnchorBounds = dockSlotCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                            viewModel.openQuickActions(dockItem)
                                        }
                                    },
                                    onRemoveClick = {
                                        if (state.settings.desktopLocked) {
                                            onShowMessage(lockedNotice)
                                        } else {
                                            viewModel.removeItemFromHome(dockItem.id)
                                        }
                                    },
                                )
                            }

                            is WorkspaceItem.Folder -> {
                                val visibleDockFolder = remember(dockItem, state.catalogByKey) {
                                    dockItem.copy(
                                        children = dockItem.children.filter {
                                            state.catalogByKey[it.component]?.isHidden != true
                                        },
                                    )
                                }
                                folderTileSlot(
                                    visibleDockFolder,
                                    dockIconDp,
                                    showDockLabels,
                                    isEditMode,
                                    showDockLabels,
                                    dockA11yActions,
                                    { if (!isEditMode) onOpenFolder(dockItem.id) },
                                    {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        tryEnterEditMode()
                                    },
                                    {
                                        if (state.settings.desktopLocked) {
                                            onShowMessage(lockedNotice)
                                        } else {
                                            viewModel.removeItemFromHome(dockItem.id)
                                        }
                                    },
                                )
                            }

                            else -> {
                                Spacer(modifier = Modifier.size(dockIconDp))
                            }
                        }
                    }
                }
            }

            if (dockMetrics.placement == DockPlacement.END) {
                if (showEditChrome) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .then(dockSwipeVisibilityModifier)
                            .windowInsetsPadding(safeAreaInsets)
                            .padding(
                                start = AuroraSpacing.md,
                                end = if (showDock) dockMetrics.workspaceReserveEndDp.dp else AuroraSpacing.md,
                                bottom = AuroraSpacing.xs,
                            ),
                    ) {
                        CompositionLocalProvider(LocalAuroraPalette provides homeChromePalette) {
                            EditModeBottomBar(
                                onAddWidget = { onOpenWidgetPicker(workspacePages.getOrNull(pagerState.currentPage)?.id) },
                                onOpenWallpaperGallery = { quickSheetState.showQuickWallpaperSheet = true },
                                onOpenPageManager = { showPageManagement = true },
                                onOpenSortSheet = { showSortSheet = true },
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    editBottomBarCoordsRef.value = coords
                                },
                            )
                        }
                    }
                } else if (showHomePageIndicator && !showPageManagement) {
                    DisposableEffect(Unit) {
                        onDispose { pageIndicatorCoordsRef.value = null }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .then(dockSwipeVisibilityModifier)
                            .windowInsetsPadding(safeAreaInsets)
                            .padding(
                                start = AuroraSpacing.md,
                                end = if (showDock) dockMetrics.workspaceReserveEndDp.dp else AuroraSpacing.md,
                                bottom = 4.dp,
                            ),
                    ) {
                        PageIndicatorRow(
                            workspacePageCount = workspacePages.size,
                            hasAppLibrary = showAppLibrary,
                            currentPageProvider = { pagerState.currentPage },
                            isEditMode = isEditMode,
                            onSelectPage = { idx ->
                                scope.launch {
                                    pagerState.scrollToPageRespectingMotion(idx, reduceMotion)
                                }
                            },
                            onOpenPageManager = { showPageManagement = true },
                            isLightHomeChrome = isLightHomeChrome,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                pageIndicatorCoordsRef.value = coords
                            },
                        )
                    }
                }

                if (showDock) {
                    // Sole GlassSurface on Home, harmonized with wallpaper polarity.
                    CompositionLocalProvider(LocalAuroraPalette provides homeChromePalette) {
                        GlassSurface(
                            tier = glassTier,
                            cornerRadius = AuroraRadii.dock,
                            blurRadiusDp = 0,
                            backdropContent = dockBackdropContent,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .graphicsLayer {
                                    val progress = appLibSwipeProgress()
                                    val shift = dockParallaxOffsetProvider()
                                    alpha = (1f - progress * 1.35f).coerceIn(0f, 1f)
                                    val slidePx = if (rootWidthPx > 0) rootWidthPx.toFloat() else size.width * 4f
                                    translationX = shift.x - progress * slidePx
                                    translationY = shift.y
                                }
                                .drawWithContent {
                                    if (appLibSwipeProgress() < 0.99f) {
                                        drawContent()
                                    }
                                }
                                .windowInsetsPadding(safeAreaInsets)
                                .padding(
                                    end = AuroraSpacing.sm,
                                    top = 12.dp,
                                    bottom = 12.dp,
                                )
                                .fillMaxHeight()
                                .onGloballyPositioned { coords ->
                                    dockCoordsRef.value = coords
                                    val rootCoords = homeRootCoordsRef.value
                                    dockOriginInRootState.value = if (rootCoords != null && rootCoords.isAttached && coords.isAttached) {
                                        rootCoords.localPositionOf(coords, Offset.Zero)
                                    } else {
                                        coords.positionInWindow() - rootCoords.safePositionInWindow()
                                    }
                                }
                                .then(dockSwipeUpModifier),
                        ) {
                            CompositionLocalProvider(LocalAuroraPalette provides palette) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceEvenly,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(
                                            horizontal = dockMetrics.containerPaddingHorizontalDp.dp,
                                            vertical = dockMetrics.containerPaddingVerticalDp.dp,
                                        ),
                                ) {
                                    for (slotIdx in 0 until slots) {
                                        renderDockSlot(slotIdx, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(dockSwipeVisibilityModifier)
                        .windowInsetsPadding(safeAreaInsets)
                        .padding(
                            start = AuroraSpacing.md,
                            end = AuroraSpacing.md,
                            top = 4.dp,
                            bottom = 6.dp,
                        )
                        .then(dockSwipeUpModifier),
                ) {
                    if (showHomePageIndicator && !showPageManagement) {
                        DisposableEffect(Unit) {
                            onDispose { pageIndicatorCoordsRef.value = null }
                        }
                        PageIndicatorRow(
                            workspacePageCount = workspacePages.size,
                            hasAppLibrary = showAppLibrary,
                            currentPageProvider = { pagerState.currentPage },
                            isEditMode = isEditMode,
                            onSelectPage = { idx ->
                                scope.launch {
                                    pagerState.scrollToPageRespectingMotion(idx, reduceMotion)
                                }
                            },
                            onOpenPageManager = { showPageManagement = true },
                            isLightHomeChrome = isLightHomeChrome,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                pageIndicatorCoordsRef.value = coords
                            },
                        )
                    }

                    if (showBottomSearchPill) {
                        HomeBottomSearchPill(
                            isLightHomeChrome = isLightHomeChrome,
                            accentColor = homeChromePalette.accent,
                            onOpenSpotlight = { launchSpotlight() },
                            onVoiceSearch = {
                                launchVoiceSearchOrFallback(
                                    context = homeContext,
                                    onFallback = { launchSpotlight() },
                                )
                            },
                        )
                    }

                    if (showEditChrome) {
                        CompositionLocalProvider(LocalAuroraPalette provides homeChromePalette) {
                            EditModeBottomBar(
                                onAddWidget = { onOpenWidgetPicker(workspacePages.getOrNull(pagerState.currentPage)?.id) },
                                onOpenWallpaperGallery = { quickSheetState.showQuickWallpaperSheet = true },
                                onOpenPageManager = { showPageManagement = true },
                                onOpenSortSheet = { showSortSheet = true },
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    editBottomBarCoordsRef.value = coords
                                },
                            )
                        }
                    }

                    if (showDockOnCurrentPage) {
                        // Sole GlassSurface on Home, harmonized with wallpaper polarity.
                        CompositionLocalProvider(LocalAuroraPalette provides homeChromePalette) {
                            GlassSurface(
                                tier = glassTier,
                                cornerRadius = AuroraRadii.dock,
                                blurRadiusDp = 0,
                                backdropContent = dockBackdropContent,
                                modifier = Modifier
                                    .then(
                                        if (isTabletViewport) {
                                            Modifier
                                                .widthIn(max = HomeLayoutMetricsCalculator.TABLET_DOCK_MAX_WIDTH_DP.dp)
                                                .fillMaxWidth()
                                        } else {
                                            Modifier.fillMaxWidth()
                                        },
                                    )
                                    .onGloballyPositioned { coords ->
                                        dockCoordsRef.value = coords
                                        val rootCoords = homeRootCoordsRef.value
                                        dockOriginInRootState.value = if (rootCoords != null && rootCoords.isAttached && coords.isAttached) {
                                            rootCoords.localPositionOf(coords, Offset.Zero)
                                        } else {
                                            coords.positionInWindow() - rootCoords.safePositionInWindow()
                                        }
                                    }
                                    .graphicsLayer {
                                        val shift = dockParallaxOffsetProvider()
                                        translationX = shift.x
                                        translationY = shift.y
                                    },
                            ) {
                                CompositionLocalProvider(LocalAuroraPalette provides palette) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = dockMetrics.containerPaddingHorizontalDp.dp,
                                                vertical = dockMetrics.containerPaddingVerticalDp.dp,
                                            ),
                                    ) {
                                        for (slotIdx in 0 until slots) {
                                            renderDockSlot(slotIdx, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Zero-layout-pass floating ghost preview + static edge gesture exclusion while dragging
        if (activeDrag != null) {
            val draggedItem = remember(activeDrag.draggedItemId, state.workspace, state.catalogByKey) {
                val raw = state.workspace.pages.flatMap { it.items }.firstOrNull { it.id == activeDrag.draggedItemId }
                    ?: state.workspace.dockItems.firstOrNull { it.id == activeDrag.draggedItemId }
                if (raw is WorkspaceItem.Folder) {
                    raw.copy(
                        children = raw.children.filter { state.catalogByKey[it.component]?.isHidden != true },
                    )
                } else {
                    raw
                }
            }
            val draggedAppEntry = activeDrag.sourceComponent?.let { state.catalogByKey[it] }
            FloatingDragGhostOverlay(
                activeDrag = activeDrag,
                dragOverlayState = dragOverlayState,
                homeRootOriginProvider = { homeRootCoordsRef.value.safePositionInWindow() },
                draggedItem = draggedItem,
                draggedAppEntry = draggedAppEntry,
                settings = state.settings,
                effectiveIconVisualStyle = effectiveIconVisualStyle,
                effectiveIconOverrides = effectiveIconOverrides,
                iconLoader = viewModel.iconLoader,
                dockIconDp = dockIconDp,
                folderTileSlot = folderTileSlot,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(50f),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(40.dp)
                    .fillMaxHeight()
                    .systemGestureExclusion(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(40.dp)
                    .fillMaxHeight()
                    .systemGestureExclusion(),
            )
        }
        }
        }
    }

    // Spatially anchored floating quick actions menu.
    val qaTarget = state.quickActionsTarget
    if (qaTarget != null) {
        val originalLabel = qaTarget.appEntry?.label
            ?: (qaTarget.item as? WorkspaceItem.Folder)?.title?.ifBlank { defaultFolderTitle }
            ?: (qaTarget.item as? WorkspaceItem.PinnedShortcut)?.label
            ?: (qaTarget.item as? WorkspaceItem.App)?.component?.packageName?.substringAfterLast('.')
            ?: stringResource(R.string.aurora_app_name)
        val label = when (val qaItem = qaTarget.item) {
            is WorkspaceItem.App -> state.settings.effectiveAppLabel(qaItem.component, originalLabel)
            else -> originalLabel
        }
        val effectiveWindowHeightPx = if (rootWindowHeightPxRef.value > 0f) {
            rootWindowHeightPxRef.value
        } else {
            with(density) { configuration.screenHeightDp.dp.toPx() }
        }
        val anchor = qaAnchorBounds
        val qaFocusRequester = remember { FocusRequester() }
        val qaAppIconBitmap = when (val qaItem = qaTarget.item) {
            is WorkspaceItem.App -> rememberAppIcon(
                iconLoader = viewModel.iconLoader,
                key = qaItem.component,
                iconPackPackage = state.settings.selectedIconPackPackage,
                overrideSpec = effectiveIconOverrides[qaItem.component],
            )
            is WorkspaceItem.PinnedShortcut -> rememberShortcutIcon(
                iconLoader = viewModel.iconLoader,
                packageName = qaItem.packageName,
                shortcutId = qaItem.shortcutId,
                userSerial = qaItem.userSerial,
                iconPackPackage = state.settings.selectedIconPackPackage,
            )
            else -> null
        }

        Popup(
            onDismissRequest = viewModel::dismissQuickActions,
            properties = PopupProperties(focusable = true),
        ) {
            LaunchedEffect(qaTarget.item.id) {
                runCatching { qaFocusRequester.requestFocus() }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f))
                    .focusRequester(qaFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { ev ->
                        if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                            if (ev.type == KeyEventType.KeyUp) {
                                viewModel.dismissQuickActions()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = viewModel::dismissQuickActions,
                    ),
            ) {
                val cardWidthDp = minOf(296.dp, (configuration.screenWidthDp - 24).coerceAtLeast(256).dp)
                val cardWidthPx = with(density) { cardWidthDp.toPx() }
                val marginPx = with(density) { 16.dp.toPx() }
                val safeInsetsPaddingQa = safeAreaInsets.asPaddingValues()
                val safeStartPx = with(density) { safeInsetsPaddingQa.calculateStartPadding(layoutDirection).toPx() }
                val safeEndPx = with(density) { safeInsetsPaddingQa.calculateEndPadding(layoutDirection).toPx() }
                val safeTopPx = with(density) { safeInsetsPaddingQa.calculateTopPadding().toPx() }
                val safeBottomPx = with(density) { safeInsetsPaddingQa.calculateBottomPadding().toPx() }
                val effectiveWindowWidthPx = if (rootWindowWidthPxRef.value > 0f) {
                    rootWindowWidthPxRef.value
                } else {
                    screenWidthPx
                }
                val minClampedX = safeStartPx + marginPx
                val maxClampedX = (effectiveWindowWidthPx - safeEndPx - cardWidthPx - marginPx)
                    .coerceAtLeast(minClampedX)
                val clampedX = if (anchor != null) {
                    (anchor.center.x - cardWidthPx / 2f).coerceIn(minClampedX, maxClampedX)
                } else {
                    (safeStartPx + ((effectiveWindowWidthPx - safeStartPx - safeEndPx - cardWidthPx) / 2f))
                        .coerceIn(minClampedX, maxClampedX)
                }

                val isLowerHalf = anchor != null && anchor.center.y > effectiveWindowHeightPx * 0.52f
                val maxSafeHeightPx = (effectiveWindowHeightPx - safeTopPx - safeBottomPx - marginPx * 2f)
                    .coerceAtLeast(1f)
                val maxPopupHeightDp = with(density) {
                    val rawAvailablePx = when {
                        anchor == null -> maxSafeHeightPx
                        isLowerHalf -> anchor.top - safeTopPx - marginPx
                        else -> effectiveWindowHeightPx - safeBottomPx - anchor.bottom - marginPx
                    }
                    val upperBoundPx = minOf(496.dp.toPx(), maxSafeHeightPx)
                    val lowerBoundPx = minOf(180.dp.toPx(), upperBoundPx)
                    rawAvailablePx.coerceIn(lowerBoundPx, upperBoundPx).toDp()
                }
                val popupShape = RoundedCornerShape(AuroraRadii.card)
                val dividerColor = palette.outline.copy(alpha = 0.20f)
                val fallbackInitial = remember(label) {
                    label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
                }
                val quickActionsScrollState = rememberScrollState()

                Box(
                    modifier = Modifier
                        .then(
                            if (anchor == null) {
                                Modifier.align(Alignment.Center)
                            } else if (isLowerHalf) {
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .offset {
                                        val bottomDist = (effectiveWindowHeightPx - anchor.top + with(density) { 8.dp.toPx() })
                                            .coerceAtLeast(safeBottomPx + marginPx)
                                            .roundToInt()
                                        IntOffset(clampedX.roundToInt(), -bottomDist)
                                    }
                            } else {
                                Modifier
                                    .align(Alignment.TopStart)
                                    .offset {
                                        val topDist = (anchor.bottom + with(density) { 8.dp.toPx() })
                                            .coerceAtLeast(safeTopPx + marginPx)
                                            .roundToInt()
                                        IntOffset(clampedX.roundToInt(), topDist)
                                    }
                            }
                        )
                        .width(cardWidthDp)
                        .heightIn(max = maxPopupHeightDp)
                        .shadow(elevation = 10.dp, shape = popupShape, clip = false)
                        .clip(popupShape)
                        .background(palette.surface)
                        .border(1.dp, palette.outline.copy(alpha = 0.35f), popupShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .padding(horizontal = AuroraSpacing.sm, vertical = 6.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .quickActionsBottomFade(quickActionsScrollState)
                            .verticalScroll(quickActionsScrollState),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AuroraSpacing.xs, vertical = 2.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(SquircleShape.Default)
                                    .background(palette.surfaceVariant)
                                    .border(0.75.dp, palette.outline.copy(alpha = 0.25f), SquircleShape.Default),
                            ) {
                                when {
                                    qaAppIconBitmap != null -> {
                                        Image(
                                            bitmap = qaAppIconBitmap,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            filterQuality = FilterQuality.High,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    qaTarget.item is WorkspaceItem.Folder -> {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = palette.onSurfaceSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    qaTarget.item is WorkspaceItem.PinnedShortcut -> {
                                        Icon(
                                            imageVector = Icons.Outlined.BookmarkBorder,
                                            contentDescription = null,
                                            tint = palette.onSurfaceSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = fallbackInitial,
                                            style = AuroraTypography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.onSurface,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = label,
                                style = AuroraTypography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (qaTarget.item is WorkspaceItem.App) {
                            val comp = qaTarget.item.component
                            val shareMsg = stringResource(R.string.share_app_message, label, comp.packageName)
                            val infoLabel = stringResource(R.string.quick_action_app_info)
                            val shareLabel = stringResource(R.string.quick_action_share_app)
                            val editLabel = stringResource(R.string.quick_action_edit_home)
                            val uninstallLabel = stringResource(R.string.quick_action_uninstall)
                            val useTwoColumnQuickTiles = density.fontScale >= 1.4f
                            val tileEntries = buildList {
                                add(
                                    CompactTileEntry(infoLabel, Icons.Outlined.Info) {
                                        viewModel.dismissQuickActions()
                                        viewModel.openAppInfo(comp)
                                    },
                                )
                                add(
                                    CompactTileEntry(shareLabel, Icons.Outlined.Share) {
                                        viewModel.dismissQuickActions()
                                        viewModel.shareApp(comp, label, shareMsg)
                                    },
                                )
                                add(
                                    CompactTileEntry(editLabel, Icons.Outlined.Edit) {
                                        viewModel.dismissQuickActions()
                                        tryEnterEditMode()
                                    },
                                )
                                if (qaTarget.appEntry?.isSystemApp == false) {
                                    add(
                                        CompactTileEntry(uninstallLabel, Icons.Outlined.DeleteOutline, isDestructive = true) {
                                            viewModel.dismissQuickActions()
                                            uninstallConfirmTarget = comp to label
                                        },
                                    )
                                }
                            }
                            if (useTwoColumnQuickTiles) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 1.dp),
                                ) {
                                    tileEntries.chunked(2).forEach { rowTiles ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min),
                                        ) {
                                            rowTiles.forEach { entry ->
                                                QuickActionCompactTile(
                                                    label = entry.label,
                                                    icon = entry.icon,
                                                    isDestructive = entry.isDestructive,
                                                    onClick = entry.onClick,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight(),
                                                )
                                            }
                                            if (rowTiles.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 1.dp)
                                        .height(IntrinsicSize.Min),
                                ) {
                                    tileEntries.forEach { entry ->
                                        QuickActionCompactTile(
                                            label = entry.label,
                                            icon = entry.icon,
                                            isDestructive = entry.isDestructive,
                                            onClick = entry.onClick,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )
                                    }
                                }
                            }
                        }

                        if (qaTarget.shortcuts.isNotEmpty()) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = dividerColor,
                                modifier = Modifier.padding(vertical = 1.dp),
                            )
                            QuickMenuSectionHeader(stringResource(R.string.quick_actions_section_shortcuts))
                            qaTarget.shortcuts.forEach { sc ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(RoundedCornerShape(AuroraRadii.input))
                                        .background(palette.surfaceVariant)
                                        .auroraFocusRing(RoundedCornerShape(AuroraRadii.input))
                                        .clickable {
                                            viewModel.dismissQuickActions()
                                            val srcRect = qaAnchorBounds?.let { b ->
                                                android.graphics.Rect(
                                                    b.left.toInt(),
                                                    b.top.toInt(),
                                                    b.right.toInt(),
                                                    b.bottom.toInt(),
                                                )
                                            }
                                            onLaunchShortcut(LaunchTarget.Dynamic(sc, srcRect))
                                        }
                                        .padding(horizontal = AuroraSpacing.sm),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.BookmarkBorder,
                                            contentDescription = null,
                                            tint = palette.onSurfaceSecondary,
                                        )
                                        Text(
                                            text = sc.shortLabel,
                                            style = AuroraTypography.bodyMedium,
                                            color = palette.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (state.settings.desktopLocked) {
                                                onShowMessage(lockedNotice)
                                            } else {
                                                viewModel.pinAppShortcut(sc) { ok ->
                                                    onShowMessage(if (ok) addedNotice else fullNotice)
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                            .auroraFocusRing(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PushPin,
                                            contentDescription = stringResource(R.string.quick_action_pin_shortcut),
                                            tint = palette.onSurfaceSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        if (qaTarget.item is WorkspaceItem.App) {
                            val comp = qaTarget.item.component
                            val activeGesture = state.settings.perAppSwipeUpActions[comp.asCompactKey()]
                            val activeGestureSummary = resolvePerAppSwipeSummary(
                                action = activeGesture,
                                catalogByKey = state.catalogByKey,
                                settings = state.settings,
                            )
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = dividerColor,
                                modifier = Modifier.padding(vertical = 1.dp),
                            )
                            QuickMenuSectionHeader(stringResource(R.string.quick_actions_section_customize))
                            QuickMenuActionRow(
                                label = stringResource(R.string.quick_action_rename_app),
                                leadingIcon = Icons.Outlined.DriveFileRenameOutline,
                            ) {
                                viewModel.dismissQuickActions()
                                renameAppTarget = comp to originalLabel
                            }
                            QuickMenuActionRow(
                                label = stringResource(R.string.quick_action_change_icon),
                                leadingIcon = Icons.Outlined.Palette,
                            ) {
                                viewModel.dismissQuickActions()
                                iconOverrideTarget = comp to label
                            }
                            QuickMenuActionRow(
                                label = stringResource(R.string.quick_action_swipe_gesture),
                                subtitle = activeGestureSummary?.let {
                                    stringResource(R.string.app_gesture_active_badge, it)
                                },
                                leadingIcon = Icons.Outlined.SwipeUp,
                            ) {
                                viewModel.dismissQuickActions()
                                swipeGestureTarget = comp to label
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = dividerColor,
                            modifier = Modifier.padding(vertical = 1.dp),
                        )
                        QuickMenuSectionHeader(stringResource(R.string.quick_actions_section_manage))

                        if (qaTarget.item !is WorkspaceItem.App) {
                            QuickMenuActionRow(
                                label = stringResource(R.string.quick_action_edit_home),
                                leadingIcon = Icons.Outlined.Edit,
                            ) {
                                viewModel.dismissQuickActions()
                                tryEnterEditMode()
                            }
                        }
                        QuickMenuActionRow(
                            label = stringResource(R.string.a11y_move_dialog),
                            leadingIcon = Icons.Outlined.OpenWith,
                        ) {
                            val itemRef = qaTarget.item
                            viewModel.dismissQuickActions()
                            if (state.settings.desktopLocked) {
                                onShowMessage(lockedNotice)
                            } else {
                                moveDialogTarget = itemRef
                            }
                        }
                        QuickMenuActionRow(
                            label = stringResource(R.string.quick_action_remove_home),
                            leadingIcon = Icons.Outlined.RemoveCircleOutline,
                        ) {
                            viewModel.dismissQuickActions()
                            if (state.settings.desktopLocked) {
                                onShowMessage(lockedNotice)
                            } else {
                                viewModel.removeItemFromHome(qaTarget.item.id)
                            }
                        }

                        if (qaTarget.item is WorkspaceItem.App) {
                            val comp = qaTarget.item.component
                            val locked = qaTarget.appEntry?.isLocked == true
                            val biometricUnavailableNotice = stringResource(R.string.biometric_unavailable_lock_notice)
                            QuickMenuActionRow(
                                label = if (locked) {
                                    stringResource(R.string.quick_action_unlock_app)
                                } else {
                                    stringResource(R.string.quick_action_lock_app)
                                },
                                leadingIcon = if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                            ) {
                                viewModel.dismissQuickActions()
                                if (locked) {
                                    scope.launch {
                                        val verified = onAuthenticateBiometric(
                                            biometricSettingsTitle,
                                            biometricSettingsSubtitle,
                                        )
                                        if (verified) {
                                            viewModel.toggleLockApp(comp, true)
                                        }
                                    }
                                } else {
                                    if (!viewModel.toggleLockApp(comp, false)) {
                                        onShowMessage(biometricUnavailableNotice)
                                    }
                                }
                            }
                            QuickMenuActionRow(
                                label = stringResource(R.string.quick_action_hide_app),
                                leadingIcon = Icons.Outlined.VisibilityOff,
                            ) {
                                viewModel.dismissQuickActions()
                                viewModel.hideApp(comp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Guard uninstall dialog against tapjacking overlays.
    val uninstallPair = uninstallConfirmTarget
    if (uninstallPair != null) {
        val dialogButtonShape = remember { RoundedCornerShape(AuroraRadii.input) }
        val dialogCardShape = remember { RoundedCornerShape(AuroraRadii.card) }
        AlertDialog(
            onDismissRequest = { uninstallConfirmTarget = null },
            shape = dialogCardShape,
            title = { Text(stringResource(R.string.quick_action_uninstall_confirm_title, uninstallPair.second)) },
            text = {
                val dialogView = LocalView.current
                DisposableEffect(dialogView) {
                    val prev = dialogView.filterTouchesWhenObscured
                    dialogView.filterTouchesWhenObscured = true
                    onDispose { dialogView.filterTouchesWhenObscured = prev }
                }
                Text(stringResource(R.string.quick_action_uninstall_confirm_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val comp = uninstallPair.first
                        uninstallConfirmTarget = null
                        viewModel.requestUninstall(comp)
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(dialogButtonShape),
                ) {
                    Text(stringResource(R.string.quick_action_uninstall), color = palette.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { uninstallConfirmTarget = null },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(dialogButtonShape),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val movingItem = moveDialogTarget
    if (movingItem != null) {
        val titleName = when (movingItem) {
            is WorkspaceItem.App -> state.settings.effectiveAppLabel(
                movingItem.component,
                state.catalogByKey[movingItem.component]?.label ?: movingItem.component.packageName,
            )
            is WorkspaceItem.Folder -> movingItem.title.ifBlank { defaultFolderTitle }
            is WorkspaceItem.PinnedShortcut -> movingItem.label
            is WorkspaceItem.Widget -> movingItem.label
            is WorkspaceItem.WidgetStack -> defaultFolderTitle
        }
        val initialMovePageIdx = pagerState.currentPage.coerceIn(0, (workspacePages.size - 1).coerceAtLeast(0))
        var selectedMovePageIdx by remember(movingItem.id, initialMovePageIdx) { mutableIntStateOf(initialMovePageIdx) }
        val selectedMovePage = workspacePages.getOrNull(selectedMovePageIdx) ?: workspacePages.firstOrNull()

        val moveDialogCardShape = remember { RoundedCornerShape(AuroraRadii.card) }
        val moveDialogInputShape = remember { RoundedCornerShape(AuroraRadii.input) }
        AlertDialog(
            onDismissRequest = { moveDialogTarget = null },
            shape = moveDialogCardShape,
            title = { Text(stringResource(R.string.a11y_move_dialog_title, titleName)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    if (workspacePages.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            workspacePages.forEachIndexed { idx, _ ->
                                val isSel = idx == selectedMovePageIdx
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 64.dp, minHeight = 44.dp)
                                        .clip(moveDialogInputShape)
                                        .background(if (isSel) palette.accent else palette.surfaceVariant)
                                        .auroraFocusRing(moveDialogInputShape)
                                        .selectable(
                                            selected = isSel,
                                            role = Role.Tab,
                                            onClick = { selectedMovePageIdx = idx },
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.a11y_page_label, idx + 1),
                                        style = AuroraTypography.labelMedium,
                                        color = if (isSel) palette.onAccent else palette.onSurface,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }

                    if (selectedMovePage != null) {
                        val moveMinRow = if (
                            selectedMovePage.id == smartHeaderPageId &&
                            state.settings.showSmartHeaderOnPage1 &&
                            state.workspace.gridSpec.rows > 1
                        ) {
                            1
                        } else {
                            0
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                        ) {
                            for (r in moveMinRow until state.workspace.gridSpec.rows) {
                                for (c in 0 until state.workspace.gridSpec.columns) {
                                    val cellCd = stringResource(R.string.a11y_move_cell_cd, c + 1, r + 1)
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.moveItemToExplicitDestination(
                                                itemId = movingItem.id,
                                                target = DropTarget.DesktopCell(selectedMovePage.id, c, r),
                                                defaultFolderTitle = defaultFolderTitle,
                                                smartHeaderPageId = smartHeaderPageId,
                                            )
                                            moveDialogTarget = null
                                        },
                                        shape = moveDialogInputShape,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 56.dp, minHeight = 44.dp)
                                            .auroraFocusRing(moveDialogInputShape)
                                            .semantics { contentDescription = cellCd },
                                    ) {
                                        Text("${c + 1},${r + 1}", style = AuroraTypography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    val isMovingItemInDock = state.workspace.dockItems.any { it.id == movingItem.id }
                    val isDockAtCapacity = state.workspace.dockItems.size >= state.workspace.gridSpec.dockSlots
                    if (
                        showDock &&
                        !isMovingItemInDock &&
                        movingItem !is WorkspaceItem.Widget &&
                        movingItem !is WorkspaceItem.WidgetStack
                    ) {
                        Button(
                            onClick = {
                                val targetRank = if (isDockAtCapacity) {
                                    (state.workspace.dockItems.size - 1).coerceAtLeast(0)
                                } else {
                                    state.workspace.dockItems.size
                                }
                                viewModel.moveItemToExplicitDestination(
                                    itemId = movingItem.id,
                                    target = DropTarget.DockSlot(targetRank),
                                    defaultFolderTitle = defaultFolderTitle,
                                    smartHeaderPageId = smartHeaderPageId,
                                )
                                moveDialogTarget = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            shape = moveDialogInputShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                .auroraFocusRing(moveDialogInputShape),
                        ) {
                            Text(
                                if (isDockAtCapacity) {
                                    stringResource(R.string.a11y_move_or_swap_dock)
                                } else {
                                    stringResource(R.string.a11y_move_to_dock)
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { moveDialogTarget = null },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(moveDialogInputShape),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val iconTarget = iconOverrideTarget
    if (iconTarget != null) {
        val (targetKey, targetLabel) = iconTarget
        IconOverridePickerDialog(
            appLabel = targetLabel,
            activeIconPackPackage = state.settings.selectedIconPackPackage,
            hasOverride = effectiveIconOverrides.containsKey(targetKey),
            onDismiss = { iconOverrideTarget = null },
            onPickPhoto = {
                iconPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onLoadPackDrawables = { packPackage ->
                viewModel.iconPackGateway.listDrawablesInPack(packPackage)
            },
            onLoadPackDrawablePreview = { packPackage, drawableName ->
                viewModel.iconLoader.loadPackDrawablePreview(packPackage, drawableName)
            },
            onSelectPackDrawable = { packPackage, drawableName ->
                viewModel.setIconOverride(
                    IconOverrideSpec(
                        component = targetKey,
                        iconPackPackage = packPackage,
                        drawableName = drawableName,
                    ),
                )
                onShowMessage(iconUpdatedNotice)
                iconOverrideTarget = null
            },
            onResetDefault = {
                viewModel.clearIconOverride(targetKey)
                onShowMessage(iconResetNotice)
                iconOverrideTarget = null
            },
            onOpenIconSettings = onOpenIconSettings ?: onOpenSettings,
        )
    }

    val gestureTarget = swipeGestureTarget
    if (gestureTarget != null) {
        val (targetKey, targetLabel) = gestureTarget
        val existingAction = state.settings.perAppSwipeUpActions[targetKey.asCompactKey()]
        val selectableApps = remember(state.catalogByKey, state.settings.customAppLabels) {
            state.catalogByKey.values
                .filter { !it.isHidden }
                .sortedBy { state.settings.effectiveAppLabel(it).lowercase() }
        }
        PerAppSwipeGestureDialog(
            appLabel = targetLabel,
            currentAction = existingAction,
            availableApps = selectableApps,
            settings = state.settings,
            onDismiss = { swipeGestureTarget = null },
            onSelectAction = { chosen ->
                viewModel.setPerAppSwipeAction(targetKey, chosen)
                onShowMessage(gestureSavedNotice)
                swipeGestureTarget = null
            },
        )
    }

    val renameTarget = renameAppTarget
    if (renameTarget != null) {
        val (targetKey, originalAppLabel) = renameTarget
        val currentCustom = state.settings.customAppLabels[targetKey.asCompactKey()]
        RenameAppDialog(
            originalLabel = originalAppLabel,
            currentCustomLabel = currentCustom,
            onDismiss = { renameAppTarget = null },
            onSave = { newLabel ->
                val trimmed = newLabel.trim()
                if (trimmed.isEmpty() || trimmed == originalAppLabel) {
                    viewModel.setCustomAppLabel(targetKey, null)
                    onShowMessage(renameResetNotice)
                } else {
                    viewModel.setCustomAppLabel(targetKey, trimmed)
                    onShowMessage(renameUpdatedNotice)
                }
                renameAppTarget = null
            },
            onReset = {
                viewModel.setCustomAppLabel(targetKey, null)
                onShowMessage(renameResetNotice)
                renameAppTarget = null
            },
        )
    }

    val effectiveMainPageId = workspacePages.getOrNull(defaultHomePageIndex)?.id
        ?: state.workspace.pages.firstOrNull()?.id
    AnimatedVisibility(
        visible = showPageManagement,
        enter = if (reduceMotion) {
            EnterTransition.None
        } else {
            scaleIn(initialScale = 0.90f, animationSpec = AuroraMotion.sheetSpring())
        },
        exit = if (reduceMotion) {
            ExitTransition.None
        } else {
            scaleOut(targetScale = 0.92f, animationSpec = AuroraMotion.exitTween(140))
        },
    ) {
        PageManagementOverlay(
            isVisible = showPageManagement,
            pages = state.workspace.pages,
            hiddenPageIds = state.settings.hiddenPageIds,
            currentPageId = workspacePages.getOrNull(pagerState.currentPage)?.id,
            defaultHomePageId = effectiveMainPageId,
            gridSpec = state.workspace.gridSpec,
            onJumpToPage = { pageId ->
                showPageManagement = false
                val targetIndex = workspacePages.indexOfFirst { it.id == pageId }
                if (targetIndex >= 0) {
                    scope.launch {
                        pagerState.scrollToPageRespectingMotion(targetIndex, reduceMotion)
                    }
                } else {
                    pendingScrollPageId = pageId
                }
            },
            onToggleVisibility = viewModel::togglePageVisibility,
            onReorderPage = viewModel::reorderPage,
            onSetDefaultHomePage = { pageId ->
                viewModel.setDefaultHomePage(pageId)
                onShowMessage(mainPageUpdatedNotice)
            },
            onAddPage = {
                viewModel.addNewPage(
                    onCreatedPageId = { createdId -> pendingScrollPageId = createdId },
                    onLimitReached = { onShowMessage(pageMaxLimitNotice) },
                )
            },
            onDeletePage = { pageId ->
                viewModel.deletePage(pageId) { ok ->
                    if (!ok) {
                        onShowMessage(pageDeleteFullNotice)
                    }
                }
            },
            onDismiss = { showPageManagement = false },
        )
    }

    HomeQuickSheetsHost(
        sheetState = quickSheetState,
        settingsProvider = { state.settings },
        systemWallpaperPreview = systemWallpaperPreview,
        onAddWidgets = {
            onOpenWidgetPicker(workspacePages.getOrNull(pagerState.currentPage)?.id)
        },
        onEnterEditMode = tryEnterEditMode,
        onOpenSettings = onOpenSettings,
        onApplyStylePreset = { preset, appliedNotice ->
            viewModel.applyStylePreset(preset)
            onShowMessage(appliedNotice)
        },
        onSelectWallpaperStyle = viewModel::setWallpaperStyle,
        onOpenSystemWallpaperPicker = onOpenSystemWallpaperPicker,
        onOpenLiveWallpaperPicker = onOpenLiveWallpaperPicker,
        onSelectHomeLayoutStyle = viewModel::setHomeLayoutStyle,
        onSelectIconVisualStyle = viewModel::setIconVisualStyle,
    )

    AnimatedVisibility(
        visible = showSortSheet,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        val activeSortPageIdx = pagerState.currentPage.coerceIn(0, (workspacePages.size - 1).coerceAtLeast(0))
        val activeSortPage = workspacePages.getOrNull(activeSortPageIdx)
        EditModeSortSheet(
            isVisible = showSortSheet,
            currentPageNumber = activeSortPageIdx + 1,
            onSelectSortOrder = { order ->
                showSortSheet = false
                if (state.settings.desktopLocked) {
                    onShowMessage(lockedNotice)
                } else if (activeSortPage != null) {
                    lastDroppedItemIdRef.value = null
                    viewModel.sortCurrentPage(
                        pageId = activeSortPage.id,
                        order = order,
                        onResult = { changed ->
                            onShowMessage(if (changed) sortAppliedNotice else sortUnchangedNotice)
                        },
                        smartHeaderPageId = smartHeaderPageId,
                    )
                }
            },
            onTidyAllPages = {
                showSortSheet = false
                if (state.settings.desktopLocked) {
                    onShowMessage(lockedNotice)
                } else {
                    lastDroppedItemIdRef.value = null
                    viewModel.packWorkspace(
                        smartHeaderPageId = smartHeaderPageId,
                        onResult = { changed ->
                            onShowMessage(if (changed) sortAppliedNotice else sortUnchangedNotice)
                        },
                    )
                }
            },
            onDismiss = { showSortSheet = false },
        )
    }
}

@Composable
private fun ItemHoverHaloOverlay(
    itemId: ItemId,
    isBeingDragged: Boolean,
    dragOverlayState: HomeDragOverlayState,
    haloSizeDp: Dp,
    isWidget: Boolean,
) {
    if (!isBeingDragged && dragOverlayState.hoveredItemId == itemId) {
        val palette = AuroraTheme.palette
        val haloActive = dragOverlayState.isHoverHaloActive
        val haloShape = if (isWidget) RoundedCornerShape(AuroraRadii.card) else SquircleShape.Default
        val haloModifier = if (isWidget) {
            Modifier
                .zIndex(2f)
                .fillMaxSize()
                .padding(4.dp)
        } else {
            Modifier.size(haloSizeDp)
        }
        Box(
            modifier = haloModifier
                .border(
                    width = 2.dp,
                    color = palette.accent.copy(alpha = if (haloActive) 0.94f else 0.72f),
                    shape = haloShape,
                )
                .background(
                    color = palette.accent.copy(alpha = if (haloActive) 0.20f else 0.12f),
                    shape = haloShape,
                ),
        )
    }
}

@Composable
private fun DockSlotHoverOrPreviewOverlay(
    dockItemId: ItemId?,
    isBeingDragged: Boolean,
    slotIdx: Int,
    iconSize: Dp,
    dragOverlayState: HomeDragOverlayState,
) {
    val isDockHoverTarget = dockItemId != null && !isBeingDragged && dragOverlayState.hoveredItemId == dockItemId
    if (isDockHoverTarget) {
        val palette = AuroraTheme.palette
        val haloActive = dragOverlayState.isHoverHaloActive
        Box(
            modifier = Modifier
                .size(iconSize + 10.dp)
                .border(
                    width = 2.dp,
                    color = palette.accent.copy(alpha = if (haloActive) 0.94f else 0.72f),
                    shape = SquircleShape.Default,
                )
                .background(
                    color = palette.accent.copy(alpha = if (haloActive) 0.22f else 0.12f),
                    shape = SquircleShape.Default,
                ),
        )
    } else {
        DockSlotDropPreview(
            slotIdx = slotIdx,
            iconSize = iconSize,
            dragOverlayState = dragOverlayState,
        )
    }
}

@Composable
private fun DesktopDropPreviewOverlay(
    pageId: PageId,
    cellW: Dp,
    cellH: Dp,
    dragOverlayState: HomeDragOverlayState,
) {
    val preview = dragOverlayState.previewDesktopCell
    if (preview != null && preview.pageId == pageId) {
        val palette = AuroraTheme.palette
        val previewShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .offset(x = cellW * preview.cellX, y = cellH * preview.cellY)
                .size(width = cellW * preview.spanX, height = cellH * preview.spanY)
                .padding(3.dp)
                .clip(previewShape)
                .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.16f))
                .border(
                    width = 2.dp,
                    color = palette.accent.copy(alpha = 0.85f),
                    shape = previewShape,
                ),
        )
    }
}

@Composable
private fun DockSlotDropPreview(
    slotIdx: Int,
    iconSize: Dp,
    dragOverlayState: HomeDragOverlayState,
) {
    if (dragOverlayState.previewDockRank == slotIdx) {
        val palette = AuroraTheme.palette
        val previewShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .size(iconSize + 10.dp)
                .clip(previewShape)
                .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.16f))
                .border(
                    width = 2.dp,
                    color = palette.accent.copy(alpha = 0.85f),
                    shape = previewShape,
                ),
        )
    }
}

@Composable
private fun FloatingDragGhostOverlay(
    activeDrag: DragSessionState,
    dragOverlayState: HomeDragOverlayState,
    homeRootOriginProvider: () -> Offset,
    draggedItem: WorkspaceItem?,
    draggedAppEntry: AppEntry?,
    settings: LauncherSettings,
    effectiveIconVisualStyle: IconVisualStyle,
    effectiveIconOverrides: Map<ComponentKey, IconOverrideSpec>,
    iconLoader: IconCacheAndLoader,
    dockIconDp: Dp,
    folderTileSlot: @Composable (
        folder: WorkspaceItem.Folder,
        iconSize: Dp,
        showLabel: Boolean,
        isEditMode: Boolean,
        useWallpaperScrim: Boolean,
        a11yActions: List<CustomAccessibilityAction>,
        onClick: () -> Unit,
        onLongClick: () -> Unit,
        onRemoveClick: (() -> Unit)?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val ghostBmp = activeDrag.sourceComponent?.let {
        rememberAppIcon(
            iconLoader = iconLoader,
            key = it,
            iconPackPackage = settings.selectedIconPackPackage,
            overrideSpec = effectiveIconOverrides[it],
        )
    }
    var ghostLifted by remember(activeDrag.draggedItemId) { mutableStateOf(false) }
    LaunchedEffect(activeDrag.draggedItemId) {
        ghostLifted = true
    }
    val liftProgress = animateFloatAsState(
        targetValue = if (reduceMotion || ghostLifted) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "dragGhostLiftProgress",
    )
    val isWidgetGhost = draggedItem is WorkspaceItem.Widget || draggedItem is WorkspaceItem.WidgetStack
    val ghostShadowShape = remember(isWidgetGhost, settings.iconShape) {
        if (isWidgetGhost) {
            RoundedCornerShape(AuroraRadii.card)
        } else {
            when (settings.iconShape) {
                IconShapeOption.CIRCLE -> CircleShape
                IconShapeOption.ROUNDED_SQUARE -> RoundedCornerShape(percent = 20)
                IconShapeOption.SQUIRCLE -> RoundedCornerShape(percent = 24)
            }
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                val rootOrigin = homeRootOriginProvider()
                val pointerInRoot = dragOverlayState.pointerWindowPos - rootOrigin
                val itemSize = dragOverlayState.draggedSizePx
                val rawOffsetFromCenter = if (itemSize.width > 0f && itemSize.height > 0f) {
                    Offset(
                        x = dragOverlayState.grabOffset.x - itemSize.width * 0.5f,
                        y = dragOverlayState.grabOffset.y - itemSize.height * 0.5f,
                    )
                } else {
                    Offset.Zero
                }
                val maxShiftX = (size.width * 0.75f).coerceAtLeast(1f)
                val maxShiftY = (size.height * 0.75f).coerceAtLeast(1f)
                val clampedOffset = Offset(
                    x = rawOffsetFromCenter.x.coerceIn(-maxShiftX, maxShiftX),
                    y = rawOffsetFromCenter.y.coerceIn(-maxShiftY, maxShiftY),
                )
                val lift = liftProgress.value
                val clampedLift = lift.coerceIn(0f, 1f)
                // Anchor to the exact touched pixel at lift, blending 30% toward center as lift completes.
                val blendedOffset = clampedOffset * (1f - 0.30f * clampedLift)
                translationX = pointerInRoot.x - size.width * 0.5f - blendedOffset.x
                translationY = pointerInRoot.y - size.height * 0.5f - blendedOffset.y
                val liftScale = if (reduceMotion) 1.08f else 1.0f + 0.12f * lift
                scaleX = liftScale
                scaleY = liftScale
                alpha = 0.94f
                shape = ghostShadowShape
                shadowElevation = if (reduceMotion) 8.dp.toPx() else 12.dp.toPx() * clampedLift
                clip = false
            },
    ) {
        when (draggedItem) {
            is WorkspaceItem.Folder -> {
                folderTileSlot(
                    draggedItem,
                    dockIconDp,
                    false,
                    false,
                    false,
                    emptyList(),
                    {},
                    {},
                    null,
                )
            }
            is WorkspaceItem.PinnedShortcut -> {
                val scBmp = rememberShortcutIcon(
                    iconLoader = iconLoader,
                    packageName = draggedItem.packageName,
                    shortcutId = draggedItem.shortcutId,
                    userSerial = draggedItem.userSerial,
                    iconPackPackage = settings.selectedIconPackPackage,
                )
                AppIconTile(
                    label = draggedItem.label,
                    iconBitmap = scBmp,
                    iconSize = dockIconDp,
                    showLabel = false,
                    iconShape = settings.iconShape,
                    monochromeEnabled = settings.monochromeIcons,
                    iconVisualStyle = effectiveIconVisualStyle,
                    enabled = false,
                    onClick = {},
                )
            }
            is WorkspaceItem.Widget, is WorkspaceItem.WidgetStack -> {
                val ghostLabel = when (draggedItem) {
                    is WorkspaceItem.Widget -> draggedItem.label
                    is WorkspaceItem.WidgetStack -> draggedItem.widgets.getOrNull(draggedItem.activeIndex)?.label
                        ?: draggedItem.widgets.firstOrNull()?.label
                        ?: stringResource(R.string.edit_bar_widgets)
                    else -> ""
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    modifier = Modifier
                        .clip(RoundedCornerShape(AuroraRadii.card))
                        .background(palette.surface.copy(alpha = 0.94f))
                        .border(1.5.dp, palette.accent, RoundedCornerShape(AuroraRadii.card))
                        .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Widgets,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = ghostLabel,
                        style = AuroraTypography.labelMedium,
                        color = palette.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            else -> {
                val ghostAppLabel = activeDrag.sourceComponent?.let { comp ->
                    settings.effectiveAppLabel(comp, draggedAppEntry?.label ?: comp.packageName)
                }.orEmpty()
                AppIconTile(
                    label = ghostAppLabel,
                    iconBitmap = ghostBmp,
                    iconSize = dockIconDp,
                    showLabel = false,
                    iconShape = settings.iconShape,
                    monochromeEnabled = settings.monochromeIcons,
                    iconVisualStyle = effectiveIconVisualStyle,
                    enabled = false,
                    onClick = {},
                )
            }
        }
    }
}

@Composable
private fun AnimatedVisibilityScope.EditModeSortSheet(
    isVisible: Boolean,
    currentPageNumber: Int,
    onSelectSortOrder: (PageSortOrder) -> Unit,
    onTidyAllPages: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = isVisible, onBack = onDismiss)
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val focusRequester = remember { FocusRequester() }
    val sheetShape = remember { RoundedCornerShape(AuroraRadii.folder) }
    val scrimAlphaState = transition.animateFloat(
        transitionSpec = {
            when {
                reduceMotion -> snap()
                targetState == EnterExitState.Visible -> AuroraMotion.sheetSpring()
                else -> AuroraMotion.exitTween(140)
            }
        },
        label = "editSortScrimAlpha",
    ) { state ->
        if (state == EnterExitState.Visible) 0.54f else 0f
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val a = scrimAlphaState.value.coerceIn(0f, 1f)
                if (a > 0.001f) {
                    drawRect(Color.Black.copy(alpha = a))
                }
            }
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (isVisible && (ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyUp) onDismiss()
                    true
                } else {
                    false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    enabled = isVisible,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
            modifier = Modifier
                .animateEnterExit(
                    enter = if (reduceMotion) {
                        EnterTransition.None
                    } else {
                        slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { it }
                    },
                    exit = if (reduceMotion) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(animationSpec = AuroraMotion.exitTween(140)) { it }
                    },
                )
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(sheetShape)
                .background(palette.surface.copy(alpha = 1f))
                .border(
                    width = 1.dp,
                    color = palette.outline.copy(alpha = if (palette.isDark) 0.48f else 0.38f),
                    shape = sheetShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 2.dp, bottom = 2.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(palette.outline.copy(alpha = 0.55f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.edit_sort_sheet_title, currentPageNumber),
                        style = AuroraTypography.titleMedium,
                        color = palette.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.edit_sort_sheet_subtitle),
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    enabled = isVisible,
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(AuroraSpacing.minTouchTarget)
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = palette.onSurfaceSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            EditModeSortOptionRow(
                icon = Icons.Outlined.SortByAlpha,
                title = stringResource(R.string.edit_sort_az_title),
                description = stringResource(R.string.edit_sort_az_desc),
                enabled = isVisible,
                onClick = { onSelectSortOrder(PageSortOrder.NAME_ASC) },
            )
            EditModeSortOptionRow(
                icon = Icons.Outlined.SortByAlpha,
                title = stringResource(R.string.edit_sort_za_title),
                description = stringResource(R.string.edit_sort_za_desc),
                enabled = isVisible,
                onClick = { onSelectSortOrder(PageSortOrder.NAME_DESC) },
            )
            EditModeSortOptionRow(
                icon = Icons.Outlined.Apps,
                title = stringResource(R.string.edit_sort_category_title),
                description = stringResource(R.string.edit_sort_category_desc),
                enabled = isVisible,
                onClick = { onSelectSortOrder(PageSortOrder.CATEGORY) },
            )
            EditModeSortOptionRow(
                icon = Icons.Outlined.GridView,
                title = stringResource(R.string.edit_sort_compact_title),
                description = stringResource(R.string.edit_sort_compact_desc),
                enabled = isVisible,
                onClick = { onSelectSortOrder(PageSortOrder.COMPACT_GAPS) },
            )

            HorizontalDivider(
                thickness = 0.75.dp,
                color = palette.outline.copy(alpha = 0.24f),
                modifier = Modifier.padding(vertical = 2.dp),
            )

            EditModeSortOptionRow(
                icon = Icons.Outlined.Layers,
                title = stringResource(R.string.edit_sort_tidy_all_title),
                description = stringResource(R.string.edit_sort_tidy_all_desc),
                emphasizeAccent = false,
                enabled = isVisible,
                onClick = onTidyAllPages,
            )

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun EditModeSortOptionRow(
    icon: ImageVector,
    title: String,
    description: String,
    emphasizeAccent: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val rowShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val iconBackdrop = if (emphasizeAccent) {
        palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.12f)
    } else {
        palette.surface.copy(alpha = if (palette.isDark) 0.85f else 0.92f)
    }
    val iconTint = if (emphasizeAccent) palette.accent else palette.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(rowShape)
            .background(palette.surfaceVariant)
            .border(0.75.dp, palette.outline.copy(alpha = 0.25f), rowShape)
            .auroraFocusRing(rowShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AuroraSpacing.sm, vertical = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(SquircleShape.Default)
                .background(iconBackdrop),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                style = AuroraTypography.bodyLarge,
                color = palette.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = description,
                style = AuroraTypography.bodySmall,
                color = palette.onSurfaceSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.onSurfaceSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PreviewModeBanner(
    onSetDefault: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AuroraRadii.card))
            .background(palette.surface.copy(alpha = 0.94f))
            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(AuroraRadii.card))
            .padding(
                horizontal = AuroraSpacing.md,
                vertical = if (compact) AuroraSpacing.xs else AuroraSpacing.sm,
            ),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.preview_banner_title),
                style = AuroraTypography.bodyMedium,
                color = palette.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!compact) {
                Text(
                    text = stringResource(R.string.preview_banner_body),
                    style = AuroraTypography.labelMedium,
                    color = palette.onSurfaceSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.width(AuroraSpacing.sm))
        Button(
            onClick = onSetDefault,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
            ),
            shape = RoundedCornerShape(AuroraRadii.input),
            contentPadding = if (compact) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else ButtonDefaults.ContentPadding,
            modifier = Modifier
                .defaultMinSize(minHeight = if (compact) 44.dp else AuroraSpacing.minTouchTarget)
                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
        ) {
            Text(
                text = stringResource(R.string.preview_banner_action),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun EditModeTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenSettings: () -> Unit,
    onFinishEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val disabledIconTint = palette.onSurfaceSecondary.copy(alpha = if (palette.isDark) 0.38f else 0.42f)
    val barShape = remember { RoundedCornerShape(AuroraRadii.card) }
    val buttonShape = remember { RoundedCornerShape(AuroraRadii.input) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(barShape)
            .background(palette.surface.copy(alpha = 0.96f))
            .border(
                width = 1.dp,
                color = palette.outline.copy(alpha = if (palette.isDark) 0.38f else 0.28f),
                shape = barShape,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier
                    .size(44.dp)
                    .auroraFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = stringResource(R.string.action_undo),
                    tint = if (canUndo) palette.onSurface else disabledIconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier
                    .size(44.dp)
                    .auroraFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Redo,
                    contentDescription = stringResource(R.string.action_redo),
                    tint = if (canRedo) palette.onSurface else disabledIconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(44.dp)
                    .auroraFocusRing(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.edit_bar_settings),
                    tint = palette.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onFinishEdit,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
            ),
            shape = buttonShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .auroraFocusRing(buttonShape),
        ) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_done),
                style = AuroraTypography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun EditModeBottomBar(
    onAddWidget: () -> Unit,
    onOpenWallpaperGallery: () -> Unit,
    onOpenPageManager: () -> Unit,
    onOpenSortSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val useTwoByTwo = LocalDensity.current.fontScale >= 1.4f
    val barShape = remember { RoundedCornerShape(AuroraRadii.card) }
    val containerModifier = modifier
        .widthIn(max = HomeLayoutMetricsCalculator.BOTTOM_SEARCH_PILL_MAX_WIDTH_DP.dp)
        .fillMaxWidth()
        .clip(barShape)
        .background(palette.surface.copy(alpha = 0.96f))
        .border(
            width = 1.dp,
            color = palette.outline.copy(alpha = if (palette.isDark) 0.38f else 0.28f),
            shape = barShape,
        )
        .padding(horizontal = 6.dp, vertical = 4.dp)
    val actions = listOf(
        Triple(Icons.Outlined.Widgets, R.string.edit_bar_widgets, onAddWidget),
        Triple(Icons.Outlined.Wallpaper, R.string.edit_bar_wallpaper, onOpenWallpaperGallery),
        Triple(Icons.Outlined.Layers, R.string.edit_bar_pages, onOpenPageManager),
        Triple(Icons.Outlined.SortByAlpha, R.string.edit_bar_sort, onOpenSortSheet),
    )
    if (useTwoByTwo) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = containerModifier,
        ) {
            actions.chunked(2).forEach { rowActions ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    rowActions.forEach { (icon, labelRes, onClick) ->
                        EditModeBottomTile(
                            icon = icon,
                            label = stringResource(labelRes),
                            onClick = onClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = containerModifier,
        ) {
            actions.forEach { (icon, labelRes, onClick) ->
                EditModeBottomTile(
                    icon = icon,
                    label = stringResource(labelRes),
                    onClick = onClick,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun EditModeBottomTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val tileShape = remember { RoundedCornerShape(AuroraRadii.input) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        modifier = modifier
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(tileShape)
            .background(palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.65f else 0.75f))
            .auroraFocusRing(tileShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = AuroraTypography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PageIndicatorRow(
    workspacePageCount: Int,
    hasAppLibrary: Boolean,
    currentPageProvider: () -> Int,
    isEditMode: Boolean,
    onSelectPage: (Int) -> Unit,
    onOpenPageManager: () -> Unit,
    isLightHomeChrome: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val total = workspacePageCount + if (hasAppLibrary) 1 else 0
    if (total <= 1 && !isEditMode) return
    val currentPage = currentPageProvider()

    val capsuleFill = if (isLightHomeChrome) Color(0xCCEAE8E0) else Color(0x99141C2B)
    val capsuleBorder = if (isLightHomeChrome) Color(0x3311161F) else Color(0x29FFFFFF)
    val activeDotColor = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val inactiveDotColor = if (isLightHomeChrome) Color(0xFF5B677A) else Color(0xFFF8FAFC).copy(alpha = 0.56f)

    val editPagesCd = stringResource(R.string.edit_bar_pages)
    val rowModifier = if (isEditMode) {
        Modifier
            .defaultMinSize(minHeight = HomeLayoutMetricsCalculator.PAGE_INDICATOR_TOUCH_HEIGHT_DP.dp)
            .clip(CircleShape)
            .auroraFocusRing(CircleShape)
            .semantics { contentDescription = editPagesCd }
            .clickable(role = Role.Button, onClick = onOpenPageManager)
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.then(rowModifier),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .drawWithCache {
                    val pillHeightPx = HomeLayoutMetricsCalculator.PAGE_INDICATOR_VISUAL_HEIGHT_DP.dp.toPx()
                        .coerceAtMost(size.height)
                    val topPx = (size.height - pillHeightPx) * 0.5f
                    val radius = CornerRadius(pillHeightPx * 0.5f, pillHeightPx * 0.5f)
                    val borderStroke = Stroke(width = 0.75.dp.toPx())
                    val pillSize = Size(size.width, pillHeightPx)
                    val pillTopLeft = Offset(0f, topPx)
                    onDrawBehind {
                        drawRoundRect(
                            color = capsuleFill,
                            topLeft = pillTopLeft,
                            size = pillSize,
                            cornerRadius = radius,
                        )
                        drawRoundRect(
                            color = capsuleBorder,
                            topLeft = pillTopLeft,
                            size = pillSize,
                            cornerRadius = radius,
                            style = borderStroke,
                        )
                    }
                }
                .padding(horizontal = 8.dp),
        ) {
            for (idx in 0 until total) {
                val isLibraryDot = hasAppLibrary && idx == workspacePageCount
                val selected = idx == currentPage
                val cd = if (isLibraryDot) {
                    stringResource(R.string.home_app_library_indicator_cd)
                } else {
                    stringResource(R.string.home_page_indicator_cd, idx + 1, workspacePageCount)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = if (total <= 3) 44.dp else 28.dp,
                            minHeight = HomeLayoutMetricsCalculator.PAGE_INDICATOR_TOUCH_HEIGHT_DP.dp,
                        )
                        .clip(CircleShape)
                        .then(
                            if (isEditMode) {
                                Modifier
                            } else {
                                Modifier
                                    .auroraFocusRing(CircleShape)
                                    .semantics { contentDescription = cd }
                                    .clickable(role = Role.Tab) { onSelectPage(idx) }
                            },
                        )
                        .padding(horizontal = 3.dp),
                ) {
                    PageIndicatorDot(
                        selected = selected,
                        activeColor = activeDotColor,
                        inactiveColor = inactiveDotColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun PageIndicatorDot(
    selected: Boolean,
    activeColor: Color,
    inactiveColor: Color,
) {
    val reduceMotion = AuroraTheme.reduceMotion
    val dotWidth by animateDpAsState(
        targetValue = if (selected) 14.dp else 6.dp,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "pageIndicatorDotWidth",
    )
    val dotColor = if (selected) activeColor else inactiveColor
    Spacer(
        modifier = Modifier
            .size(width = dotWidth, height = 6.dp)
            .drawBehind {
                val radius = size.height * 0.5f
                drawRoundRect(
                    color = dotColor,
                    cornerRadius = CornerRadius(radius, radius),
                )
            },
    )
}

private fun Modifier.quickActionsBottomFade(scrollState: ScrollState): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        if (scrollState.canScrollForward) {
            val fadeBottomPx = 20.dp.toPx().coerceAtMost(size.height * 0.25f)
            if (fadeBottomPx > 0f) {
                val startY = (size.height - fadeBottomPx).coerceAtLeast(0f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startY = startY,
                        endY = size.height,
                    ),
                    topLeft = Offset(0f, startY),
                    size = Size(size.width, fadeBottomPx),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
    }

@Composable
private fun QuickMenuSectionHeader(title: String) {
    val palette = AuroraTheme.palette
    Text(
        text = title,
        style = AuroraTypography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp,
        ),
        color = palette.onSurfaceSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = AuroraSpacing.sm, end = AuroraSpacing.sm, top = 2.dp, bottom = 0.dp),
    )
}

@Composable
private fun QuickActionCompactTile(
    label: String,
    icon: ImageVector,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val tileShape = RoundedCornerShape(AuroraRadii.input)
    val bgColor = if (isDestructive) palette.error.copy(alpha = 0.12f) else palette.surfaceVariant
    val borderColor = if (isDestructive) palette.error.copy(alpha = 0.30f) else palette.outline.copy(alpha = 0.22f)
    val iconColor = if (isDestructive) palette.error else palette.onSurface
    val textColor = if (isDestructive) palette.error else palette.onSurface

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        modifier = modifier
            .defaultMinSize(minWidth = AuroraSpacing.minTouchTarget, minHeight = 54.dp)
            .clip(tileShape)
            .background(bgColor)
            .border(0.75.dp, borderColor, tileShape)
            .auroraFocusRing(tileShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = AuroraTypography.labelSmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 12.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = textColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickMenuActionRow(
    label: String,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(AuroraRadii.input))
            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AuroraSpacing.sm, vertical = 4.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (isDestructive) palette.error else palette.onSurfaceSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = label,
                style = AuroraTypography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (isDestructive) palette.error else palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AuroraTypography.labelSmall,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun canMergeHoverTarget(
    dragged: WorkspaceItem,
    target: WorkspaceItem,
): Boolean {
    if (dragged.id == target.id) return false
    return when {
        dragged is WorkspaceItem.App && (target is WorkspaceItem.App || target is WorkspaceItem.Folder) -> true
        dragged is WorkspaceItem.Widget && target is WorkspaceItem.Widget ->
            dragged.spanX == target.spanX && dragged.spanY == target.spanY
        dragged is WorkspaceItem.Widget && target is WorkspaceItem.WidgetStack ->
            dragged.spanX == target.spanX && dragged.spanY == target.spanY
        else -> false
    }
}

private fun Modifier.perAppSwipeUpGesture(
    enabled: Boolean,
    action: PerAppSwipeAction?,
    onTrigger: (PerAppSwipeAction) -> Unit,
): Modifier {
    if (!enabled || action == null || action.type == AppSwipeActionType.NONE) {
        return this
    }
    return this.pointerInput(enabled, action) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var totalDx = 0f
            var totalDy = 0f
            var lockedUp = false
            var fired = false
            val touchSlop = viewConfiguration.touchSlop
            val triggerPx = 28.dp.toPx()

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!lockedUp && change.isConsumed) break
                if (fired) {
                    // Drain remaining drag events until release so parent swipe-up handlers do not also trigger.
                    change.consume()
                    continue
                }

                totalDx += change.position.x - change.previousPosition.x
                totalDy += change.position.y - change.previousPosition.y
                val absX = abs(totalDx)
                val absY = abs(totalDy)

                if (!lockedUp) {
                    if (absX > touchSlop || absY > touchSlop) {
                        if (totalDy < 0f && absY > absX * 1.4f) {
                            lockedUp = true
                            change.consume()
                        } else {
                            break
                        }
                    }
                } else {
                    change.consume()
                    if (-totalDy >= triggerPx && absY > absX * 1.4f) {
                        fired = true
                        onTrigger(action)
                    }
                }
            }
        }
    }
}

@Composable
private fun resolvePerAppSwipeSummary(
    action: PerAppSwipeAction?,
    catalogByKey: Map<ComponentKey, AppEntry>,
    settings: LauncherSettings,
): String? {
    if (action == null || action.type == AppSwipeActionType.NONE) return null
    return when (action.type) {
        AppSwipeActionType.NONE -> null
        AppSwipeActionType.OPEN_APP_INFO -> stringResource(R.string.app_gesture_open_app_info)
        AppSwipeActionType.OPEN_SPOTLIGHT -> stringResource(R.string.app_gesture_open_spotlight)
        AppSwipeActionType.LAUNCH_APP -> {
            val targetKey = action.targetComponentKey()
            targetKey?.let {
                val fallback = catalogByKey[it]?.label ?: it.packageName
                settings.effectiveAppLabel(it, fallback)
            } ?: stringResource(R.string.app_gesture_launch_app)
        }
    }
}

@Composable
private fun PerAppSwipeGestureDialog(
    appLabel: String,
    currentAction: PerAppSwipeAction?,
    availableApps: List<AppEntry>,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onSelectAction: (PerAppSwipeAction?) -> Unit,
) {
    val palette = AuroraTheme.palette
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputShape = RoundedCornerShape(AuroraRadii.input)
    var selectedType by remember(appLabel, currentAction) {
        mutableStateOf(currentAction?.type ?: AppSwipeActionType.NONE)
    }
    var appSearchQuery by remember(appLabel) { mutableStateOf(TextFieldValue("")) }
    val currentTargetKey = currentAction?.targetComponentKey()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(AuroraRadii.card),
        containerColor = palette.surface,
        titleContentColor = palette.onSurface,
        textContentColor = palette.onSurface,
        title = {
            Text(
                text = stringResource(R.string.app_gesture_dialog_title, appLabel),
                style = AuroraTypography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val options = listOf(
                    AppSwipeActionType.NONE to R.string.app_gesture_none,
                    AppSwipeActionType.OPEN_APP_INFO to R.string.app_gesture_open_app_info,
                    AppSwipeActionType.OPEN_SPOTLIGHT to R.string.app_gesture_open_spotlight,
                    AppSwipeActionType.LAUNCH_APP to R.string.app_gesture_launch_app,
                )
                options.forEach { (type, labelRes) ->
                    val isSelected = selectedType == type
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .clip(inputShape)
                            .background(if (isSelected) palette.surfaceVariant else Color.Transparent)
                            .border(
                                width = if (isSelected) 1.dp else 0.dp,
                                color = if (isSelected) palette.accent else Color.Transparent,
                                shape = inputShape,
                            )
                            .auroraFocusRing(inputShape)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = {
                                    selectedType = type
                                    when (type) {
                                        AppSwipeActionType.NONE -> onSelectAction(null)
                                        AppSwipeActionType.OPEN_APP_INFO ->
                                            onSelectAction(PerAppSwipeAction(type = AppSwipeActionType.OPEN_APP_INFO))
                                        AppSwipeActionType.OPEN_SPOTLIGHT ->
                                            onSelectAction(PerAppSwipeAction(type = AppSwipeActionType.OPEN_SPOTLIGHT))
                                        AppSwipeActionType.LAUNCH_APP -> Unit
                                    }
                                },
                            )
                            .padding(horizontal = AuroraSpacing.sm, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) palette.accent else palette.onSurfaceSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }

                if (selectedType == AppSwipeActionType.LAUNCH_APP) {
                    Text(
                        text = stringResource(R.string.app_gesture_pick_target_app),
                        style = AuroraTypography.labelLarge,
                        color = palette.onSurface,
                        modifier = Modifier.padding(top = AuroraSpacing.xs),
                    )
                    AuroraSearchPill(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = stringResource(R.string.library_search_placeholder),
                        compact = true,
                        onSearch = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        },
                        onClear = { appSearchQuery = TextFieldValue("") },
                        clearContentDescription = stringResource(R.string.action_clear),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val trimmed = appSearchQuery.text.trim()
                    val filteredApps = remember(availableApps, trimmed, settings.customAppLabels) {
                        if (trimmed.isEmpty()) {
                            availableApps
                        } else {
                            availableApps.filter {
                                settings.effectiveAppLabel(it).contains(trimmed, ignoreCase = true) ||
                                    it.label.contains(trimmed, ignoreCase = true) ||
                                    it.key.packageName.contains(trimmed, ignoreCase = true)
                            }
                        }
                    }
                    if (filteredApps.isEmpty()) {
                        Text(
                            text = stringResource(R.string.library_empty_title),
                            style = AuroraTypography.bodySmall,
                            color = palette.onSurfaceSecondary,
                            modifier = Modifier.padding(vertical = AuroraSpacing.sm),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp),
                        ) {
                            items(
                                items = filteredApps,
                                key = { it.key.asCompactKey() },
                            ) { app ->
                                val isChosenTarget = currentTargetKey == app.key
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(inputShape)
                                        .background(if (isChosenTarget) palette.surfaceVariant else Color.Transparent)
                                        .auroraFocusRing(inputShape)
                                        .clickable(role = Role.Button) {
                                            onSelectAction(
                                                PerAppSwipeAction(
                                                    type = AppSwipeActionType.LAUNCH_APP,
                                                    targetPackage = app.key.packageName,
                                                    targetActivity = app.key.activityClass,
                                                    targetUserSerial = app.key.userSerial,
                                                ),
                                            )
                                        }
                                        .padding(horizontal = AuroraSpacing.sm, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = settings.effectiveAppLabel(app),
                                        style = AuroraTypography.bodyMedium,
                                        color = palette.onSurface,
                                        fontWeight = if (isChosenTarget) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isChosenTarget) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .auroraFocusRing(inputShape),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = palette.onSurface,
                )
            }
        },
    )
}

private data class CompactTileEntry(
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

private data class DesktopItemRenderSlot(
    val offsetX: Dp,
    val offsetY: Dp,
    val width: Dp,
    val height: Dp,
    val iconDp: Dp,
    val showLabels: Boolean,
    val hoverHaloSizeDp: Dp,
)

private data class Quad(val x: Int, val y: Int, val spanX: Int, val spanY: Int)

private fun desktopCoords(item: WorkspaceItem): Quad? = when (item) {
    is WorkspaceItem.App -> {
        val p = item.placement as? LeafPlacement.Desktop
        p?.let { Quad(it.cellX, it.cellY, 1, 1) }
    }
    is WorkspaceItem.PinnedShortcut -> {
        val p = item.placement as? LeafPlacement.Desktop
        p?.let { Quad(it.cellX, it.cellY, 1, 1) }
    }
    is WorkspaceItem.Folder -> {
        val p = item.placement as? ContainerPlacement.Desktop
        p?.let { Quad(it.cellX, it.cellY, 1, 1) }
    }
    is WorkspaceItem.Widget -> Quad(item.cellX, item.cellY, item.spanX, item.spanY)
    is WorkspaceItem.WidgetStack -> Quad(item.cellX, item.cellY, item.spanX, item.spanY)
}

private fun tryStartHomeUtilityIntent(context: Context, intent: Intent): Boolean {
    val flagged = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        context.startActivity(flagged)
        true
    }.getOrDefault(false)
}

private fun buildClockFallbackIntents(context: Context): List<Intent> {
    val pm = context.packageManager
    val candidates = mutableListOf<Intent>()
    val alarmPkg = runCatching {
        pm.resolveActivity(Intent(AlarmClock.ACTION_SET_ALARM), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
    }.getOrNull()
    if (!alarmPkg.isNullOrBlank()) {
        runCatching { pm.getLaunchIntentForPackage(alarmPkg) }.getOrNull()?.let { candidates.add(it) }
    }

    val knownClockPackages = listOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.transsion.deskclock",
        "com.sec.android.app.clockpackage",
        "com.miui.clock",
        "com.coloros.alarmclock",
        "com.oplus.alarmclock",
        "com.oneplus.deskclock",
        "com.vivo.alarmclock",
        "com.huawei.deskclock",
        "com.hihonor.deskclock",
    )
    for (pkg in knownClockPackages) {
        runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()?.let { candidates.add(it) }
    }

    if (candidates.isEmpty()) {
        val launcherActivities = runCatching {
            pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                0,
            )
        }.getOrDefault(emptyList())
        val clockCandidate = launcherActivities.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName?.lowercase(Locale.US).orEmpty()
            pkg.contains("deskclock") || pkg.contains("clockpackage") || pkg.contains("alarmclock") || pkg.endsWith(".clock")
        }
        if (clockCandidate?.activityInfo != null) {
            candidates.add(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(clockCandidate.activityInfo.packageName, clockCandidate.activityInfo.name),
            )
        }
    }
    return candidates
}

private suspend fun openClockApp(context: Context) {
    val primaryIntent = withContext(Dispatchers.IO) {
        DefaultAppResolver(context).createClockLaunchIntent()
    }
    if (tryStartHomeUtilityIntent(context, primaryIntent)) return
    if (tryStartHomeUtilityIntent(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))) return
    if (tryStartHomeUtilityIntent(context, Intent(AlarmClock.ACTION_SHOW_TIMERS))) return

    val fallbackCandidates = withContext(Dispatchers.IO) {
        buildClockFallbackIntents(context)
    }
    for (candidate in fallbackCandidates) {
        if (tryStartHomeUtilityIntent(context, candidate)) return
    }

    tryStartHomeUtilityIntent(context, Intent(Settings.ACTION_DATE_SETTINGS))
}

private fun buildCalendarFallbackIntents(context: Context): List<Intent> {
    val pm = context.packageManager
    val candidates = mutableListOf<Intent>()
    val resolvedPkg = runCatching {
        pm.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName
    }.getOrNull()
    if (!resolvedPkg.isNullOrBlank()) {
        runCatching { pm.getLaunchIntentForPackage(resolvedPkg) }.getOrNull()?.let { candidates.add(it) }
    }

    val knownCalendarPackages = listOf(
        "com.google.android.calendar",
        "com.android.calendar",
        "com.transsion.calendar",
        "com.samsung.android.calendar",
        "com.xiaomi.calendar",
        "com.miui.calendar",
        "com.coloros.calendar",
        "com.oplus.calendar",
        "com.oneplus.calendar",
        "com.bbk.calendar",
        "com.huawei.calendar",
        "com.hihonor.calendar",
    )
    for (pkg in knownCalendarPackages) {
        runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()?.let { candidates.add(it) }
    }

    if (candidates.isEmpty()) {
        val launcherActivities = runCatching {
            pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                0,
            )
        }.getOrDefault(emptyList())
        val calendarCandidate = launcherActivities.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName?.lowercase(Locale.US).orEmpty()
            pkg.contains("calendar")
        }
        if (calendarCandidate?.activityInfo != null) {
            candidates.add(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(calendarCandidate.activityInfo.packageName, calendarCandidate.activityInfo.name),
            )
        }
    }
    return candidates
}

private suspend fun openCalendarApp(context: Context) {
    val primaryIntent = withContext(Dispatchers.IO) {
        DefaultAppResolver(context).createCalendarLaunchIntent()
    }
    if (tryStartHomeUtilityIntent(context, primaryIntent)) return
    val selectorIntent = Intent.makeMainSelectorActivity(
        Intent.ACTION_MAIN,
        Intent.CATEGORY_APP_CALENDAR,
    )
    if (tryStartHomeUtilityIntent(context, selectorIntent)) return

    val timeUriIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}"),
    )
    if (tryStartHomeUtilityIntent(context, timeUriIntent)) return

    if (tryStartHomeUtilityIntent(context, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI))) return

    val fallbackCandidates = withContext(Dispatchers.IO) {
        buildCalendarFallbackIntents(context)
    }
    for (candidate in fallbackCandidates) {
        if (tryStartHomeUtilityIntent(context, candidate)) return
    }
}

@Composable
private fun SmartGlanceBatteryBadge(
    percent: Int,
    isLightHomeChrome: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val fill = if (isLightHomeChrome) Color(0xCCEAE8E0) else Color(0xB8141A24)
    val border = if (isLightHomeChrome) Color(0x2E11161F) else Color(0x33FFFFFF)
    val contentColor = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val clampedFraction = percent.coerceIn(0, 100) / 100f
    val badgeShape = RoundedCornerShape(8.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
        modifier = modifier
            .clip(badgeShape)
            .background(fill)
            .border(0.75.dp, border, badgeShape)
            .semantics(mergeDescendants = true) {}
            .padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 2.dp else 5.dp,
            ),
    ) {
        Canvas(
            modifier = Modifier.size(
                width = if (compact) 13.dp else 16.dp,
                height = if (compact) 7.5.dp else 9.dp,
            ),
        ) {
            val strokePx = (if (compact) 1.05.dp else 1.2.dp).toPx()
            val capW = (if (compact) 1.3.dp else 1.6.dp).toPx()
            val capGap = (if (compact) 0.8.dp else 1.dp).toPx()
            val bodyW = (size.width - capW - capGap).coerceAtLeast(4f)
            val bodyH = size.height
            val radius = (if (compact) 1.6.dp else 2.dp).toPx()
            drawRoundRect(
                color = contentColor.copy(alpha = 0.85f),
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(bodyW - strokePx, bodyH - strokePx),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = strokePx),
            )
            val innerInset = strokePx + 1.dp.toPx()
            val maxFillW = (bodyW - innerInset * 2f).coerceAtLeast(0f)
            val fillW = (maxFillW * clampedFraction).coerceAtLeast(if (percent > 0) 1.5f else 0f)
            val innerH = (bodyH - innerInset * 2f).coerceAtLeast(1f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = contentColor,
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(fillW, innerH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                )
            }
            val capH = bodyH * 0.44f
            drawRoundRect(
                color = contentColor.copy(alpha = 0.80f),
                topLeft = Offset(bodyW + capGap, (bodyH - capH) / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(0.8.dp.toPx(), 0.8.dp.toPx()),
            )
        }
        Text(
            text = "$percent%",
            style = (if (compact) AuroraTypography.labelSmall else AuroraTypography.labelMedium).copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun SmartGlanceHeader(
    layoutMode: SmartGlanceLayoutMode = SmartGlanceLayoutMode.STACKED,
    availableWidthDp: Float = 440f,
    wallpaperStyle: WallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
    wallpaperLabelBackdropMode: WallpaperLabelBackdropMode = WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW,
    isLightHomeChrome: Boolean = false,
    chromeAccent: Color = if (isLightHomeChrome) AuroraLightPalette.accent else AuroraDarkPalette.accent,
    depthEffectEnabled: Boolean = false,
    potatoMode: Boolean = false,
    parallaxFraction: Float = 0f,
    depthTiltX: Float = 0f,
    depthTiltY: Float = 0f,
    showInlineSearchBar: Boolean = true,
    onOpenSearch: () -> Unit,
    isEditMode: Boolean = false,
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier,
    parallaxFractionProvider: (() -> Float)? = null,
    depthTiltXProvider: (() -> Float)? = null,
    depthTiltYProvider: (() -> Float)? = null,
    clockAndBatteryState: State<AuroraSystemClockBatteryState>? = null,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val headerScope = rememberCoroutineScope()
    val isCompact = layoutMode == SmartGlanceLayoutMode.COMPACT_ROW
    val isLandscapeViewport = configuration.screenWidthDp > configuration.screenHeightDp
    val dateSkeleton = remember(availableWidthDp, isCompact, showInlineSearchBar) {
        if (!showInlineSearchBar && !isCompact) {
            "EEEEdMMMM"
        } else {
            HomeLayoutMetricsCalculator.resolveSmartGlanceDateSkeleton(
                availableWidthDp = availableWidthDp,
                isCompactRow = isCompact,
            )
        }
    }
    val resolvedClockAndBattery = (
        clockAndBatteryState ?: LocalAuroraSystemClockBattery.current ?: rememberLiveClockAndBattery(context)
        ).value
    val locale = remember(configuration) { Locale.getDefault() }
    val is24Hour = remember(configuration, resolvedClockAndBattery.epochMinute, resolvedClockAndBattery.refreshNonce) {
        AndroidDateFormat.is24HourFormat(context)
    }
    val timeFormatter = remember(locale, is24Hour) {
        DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale)
    }
    val dateFormatter = remember(locale, dateSkeleton) {
        val pattern = AndroidDateFormat.getBestDateTimePattern(locale, dateSkeleton)
        DateTimeFormatter.ofPattern(pattern, locale)
    }
    val (timeText, dateText) = remember(
        resolvedClockAndBattery.epochMinute,
        resolvedClockAndBattery.refreshNonce,
        timeFormatter,
        dateFormatter,
    ) {
        val now = ZonedDateTime.now()
        timeFormatter.format(now) to dateFormatter.format(now)
    }
    val batteryPercent = resolvedClockAndBattery.batteryPercent
    val searchHintA11y = stringResource(R.string.smart_glance_search_hint)
    val useShortSearchPlaceholder = isCompact || isLandscapeViewport || availableWidthDp < 440f
    val searchDisplayHint = if (useShortSearchPlaceholder) {
        stringResource(R.string.home_search_short_placeholder)
    } else {
        searchHintA11y
    }

    val openAlarms: () -> Unit = {
        if (!isEditMode) {
            headerScope.launch { openClockApp(context) }
        }
    }
    val openCalendar: () -> Unit = {
        if (!isEditMode) {
            headerScope.launch { openCalendarApp(context) }
        }
    }

    if (!showInlineSearchBar) {
        val isLightTextMode = when (wallpaperLabelBackdropMode) {
            WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW -> true
            WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW -> false
            WallpaperLabelBackdropMode.SCRIM_PILL -> isLightHomeChrome
        }
        val primaryColor = if (isLightTextMode) Color(0xFF11161F) else Color(0xFFF8FAFC)
        val secondaryColor = if (isLightTextMode) Color(0xFF222D3C) else Color(0xFFE6EDF7)
        val primaryShadow = when (wallpaperLabelBackdropMode) {
            WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW ->
                Shadow(color = Color(0xE6FFFFFF), offset = Offset(0f, 1f), blurRadius = 8f)
            WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW ->
                Shadow(color = Color(0xCC060A12), offset = Offset(0f, 1.5f), blurRadius = 10f)
            WallpaperLabelBackdropMode.SCRIM_PILL -> null
        }
        val secondaryShadow = when (wallpaperLabelBackdropMode) {
            WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW ->
                Shadow(color = Color(0xE6FFFFFF), offset = Offset(0f, 1f), blurRadius = 6f)
            WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW ->
                Shadow(color = Color(0xCC060A12), offset = Offset(0f, 1f), blurRadius = 7f)
            WallpaperLabelBackdropMode.SCRIM_PILL -> null
        }
        val scrimShape = remember { RoundedCornerShape(AuroraRadii.input) }
        val scrimFill = if (isLightTextMode) Color(0xCCF6F5F0) else Color(0xB8141A24)
        val scrimBorder = if (isLightTextMode) Color(0x2B11161F) else Color(0x2EFFFFFF)
        val textClusterModifier = Modifier
            .clip(scrimShape)
            .background(scrimFill)
            .border(0.75.dp, scrimBorder, scrimShape)
            .padding(horizontal = 10.dp, vertical = 2.dp)

        Box(modifier = modifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .then(textClusterModifier),
                ) {
                    if (isCompact) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .auroraFocusRing(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClick = openAlarms)
                                    .padding(horizontal = 4.dp),
                            ) {
                                Text(
                                    text = timeText.ifEmpty { "00:00" },
                                    style = AuroraTypography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        shadow = primaryShadow,
                                    ),
                                    color = primaryColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            if (dateText.isNotEmpty()) {
                                Text(
                                    text = "•",
                                    style = AuroraTypography.labelMedium.copy(shadow = secondaryShadow),
                                    color = secondaryColor,
                                    maxLines = 1,
                                )
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .auroraFocusRing(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClick = openCalendar)
                                        .padding(horizontal = 4.dp),
                                ) {
                                    Text(
                                        text = dateText,
                                        style = AuroraTypography.labelMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            shadow = secondaryShadow,
                                        ),
                                        color = secondaryColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.Center) {
                            Box(
                                contentAlignment = Alignment.BottomStart,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .auroraFocusRing(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClick = openAlarms)
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = timeText.ifEmpty { "00:00" },
                                    style = AuroraTypography.headlineMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        shadow = primaryShadow,
                                    ),
                                    color = primaryColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            if (dateText.isNotEmpty()) {
                                Box(
                                    contentAlignment = Alignment.TopStart,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .auroraFocusRing(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClick = openCalendar)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = dateText,
                                        style = AuroraTypography.titleSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            shadow = secondaryShadow,
                                        ),
                                        color = secondaryColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                val currentBattery = batteryPercent
                if (currentBattery != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    SmartGlanceBatteryBadge(
                        percent = currentBattery,
                        isLightHomeChrome = isLightHomeChrome,
                    )
                }
            }

            if (isEditMode) {
                AuroraRemoveBadge(
                    contentDescription = stringResource(R.string.smart_glance_delete_cd),
                    onClick = onDelete,
                    modifier = Modifier
                        .align(if (isCompact) Alignment.CenterStart else Alignment.TopStart)
                        .offset(x = if (isCompact) (-8).dp else (-10).dp, y = if (isCompact) 0.dp else (-10).dp),
                )
            }
        }
        return
    }

    val showDepthLayering = depthEffectEnabled &&
        !potatoMode &&
        wallpaperStyle != WallpaperStyle.SYSTEM_WALLPAPER
    val cardShape = RoundedCornerShape(AuroraRadii.card)
    val cardPrimaryText = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val cardSecondaryText = if (isLightHomeChrome) Color(0xFF434E5E) else Color(0xFFD1DAE6)
    val searchPillBg = if (isLightHomeChrome) Color(0xCCE5E3DA) else Color(0xB8141A24)
    val searchPillBorder = if (isLightHomeChrome) Color(0x8F11161F) else Color(0xB3FFFFFF)
    val searchPillText = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF2F4F8)

    val cardBackgroundModifier = if (showDepthLayering) {
        Modifier.background(
            Brush.verticalGradient(
                colors = if (isLightHomeChrome) {
                    listOf(
                        Color(0xE0F6F5F0),
                        Color(0xD1ECEAE3),
                    )
                } else {
                    listOf(
                        Color(0xC7121824),
                        Color(0xB80E1420),
                    )
                },
            ),
        )
    } else {
        Modifier.background(if (isLightHomeChrome) Color(0xD9F6F5F0) else Color(0xBF121824))
    }
    val cardBorderModifier = if (showDepthLayering) {
        Modifier.border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (isLightHomeChrome) {
                    listOf(
                        Color(0xB8FFFFFF),
                        chromeAccent.copy(alpha = 0.20f),
                        Color(0x2911161F),
                    )
                } else {
                    listOf(
                        Color(0x47FFFFFF),
                        chromeAccent.copy(alpha = 0.24f),
                        Color(0x1EFFFFFF),
                    )
                },
            ),
            shape = cardShape,
        )
    } else {
        Modifier.border(
            width = 0.75.dp,
            color = if (isLightHomeChrome) Color(0x2B11161F) else Color(0x30FFFFFF),
            shape = cardShape,
        )
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
                .then(cardBackgroundModifier)
                .then(cardBorderModifier),
        ) {
            if (showDepthLayering) {
                ProceduralWallpaperForegroundDepthLayer(
                    style = wallpaperStyle,
                    potatoMode = potatoMode,
                    parallaxFraction = parallaxFraction,
                    tiltX = depthTiltX,
                    tiltY = depthTiltY,
                    parallaxFractionProvider = parallaxFractionProvider,
                    tiltXProvider = depthTiltXProvider,
                    tiltYProvider = depthTiltYProvider,
                    isLightChrome = isLightHomeChrome,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxSize(),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (isEditMode && isCompact) 34.dp else if (isCompact) 10.dp else 14.dp,
                        end = if (isCompact) 10.dp else 14.dp,
                        top = 2.dp,
                        bottom = 2.dp,
                    ),
            ) {
                val inlineBattery = batteryPercent
                if (isCompact) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .auroraFocusRing(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = openAlarms)
                                .padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = timeText.ifEmpty { "00:00" },
                                style = AuroraTypography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = cardPrimaryText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (dateText.isNotEmpty()) {
                            Text(
                                text = "•",
                                style = AuroraTypography.labelMedium,
                                color = cardSecondaryText,
                                maxLines = 1,
                            )
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .auroraFocusRing(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClick = openCalendar)
                                    .padding(horizontal = 4.dp),
                            ) {
                                Text(
                                    text = dateText,
                                    style = AuroraTypography.labelMedium,
                                    color = cardSecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (inlineBattery != null) {
                            Spacer(modifier = Modifier.width(2.dp))
                            SmartGlanceBatteryBadge(
                                percent = inlineBattery,
                                isLightHomeChrome = isLightHomeChrome,
                                compact = true,
                            )
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        Box(
                            contentAlignment = Alignment.BottomStart,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .auroraFocusRing(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = openAlarms)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = timeText.ifEmpty { "00:00" },
                                style = AuroraTypography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = cardPrimaryText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (dateText.isNotEmpty() || inlineBattery != null) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (dateText.isNotEmpty()) {
                                    Box(
                                        contentAlignment = Alignment.TopStart,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .auroraFocusRing(RoundedCornerShape(8.dp))
                                            .clickable(role = Role.Button, onClick = openCalendar)
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = dateText,
                                            style = if (availableWidthDp >= 600f) AuroraTypography.labelMedium else AuroraTypography.labelSmall,
                                            color = cardSecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (inlineBattery != null) {
                                    SmartGlanceBatteryBadge(
                                        percent = inlineBattery,
                                        isLightHomeChrome = isLightHomeChrome,
                                        compact = true,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val launchVoiceSearch: () -> Unit = {
                    launchVoiceSearchOrFallback(
                        context = context,
                        onFallback = onOpenSearch,
                    )
                }

                val searchShape = RoundedCornerShape(AuroraRadii.input)
                val maxSearchCapsuleWidth = when {
                    isCompact -> 168.dp
                    availableWidthDp < 440f -> 156.dp
                    else -> 210.dp
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 6.dp),
                    modifier = Modifier
                        .widthIn(max = maxSearchCapsuleWidth)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(searchShape)
                        .background(searchPillBg)
                        .border(1.dp, searchPillBorder, searchShape)
                        .auroraFocusRing(searchShape)
                        .semantics { contentDescription = searchHintA11y }
                        .clickable(role = Role.Button) {
                            if (isEditMode) return@clickable
                            onOpenSearch()
                        }
                        .padding(
                            start = if (isCompact) 10.dp else 12.dp,
                            end = 2.dp,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = searchPillText,
                        modifier = Modifier.size(if (isCompact) 16.dp else 18.dp),
                    )
                    Text(
                        text = searchDisplayHint,
                        style = AuroraTypography.labelMedium,
                        color = searchPillText,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = !useShortSearchPlaceholder,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(
                        onClick = {
                            if (!isEditMode) launchVoiceSearch()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .auroraFocusRing(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = stringResource(R.string.spotlight_voice_cd),
                            tint = searchPillText,
                            modifier = Modifier.size(if (isCompact) 16.dp else 18.dp),
                        )
                    }
                }
            }
        }

        if (isEditMode) {
            AuroraRemoveBadge(
                contentDescription = stringResource(R.string.smart_glance_delete_cd),
                onClick = onDelete,
                modifier = Modifier
                    .align(if (isCompact) Alignment.CenterStart else Alignment.TopStart)
                    .offset(x = if (isCompact) (-8).dp else (-10).dp, y = if (isCompact) 0.dp else (-10).dp),
            )
        }
    }
}

@Composable
private fun PageManagementOverlay(
    isVisible: Boolean = true,
    pages: List<WorkspacePage>,
    hiddenPageIds: Set<Long>,
    currentPageId: PageId?,
    defaultHomePageId: PageId?,
    gridSpec: GridSpec,
    onJumpToPage: (PageId) -> Unit,
    onToggleVisibility: (PageId) -> Unit,
    onReorderPage: (PageId, Int) -> Unit,
    onSetDefaultHomePage: (PageId) -> Unit,
    onAddPage: () -> Unit,
    onDeletePage: (PageId) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = isVisible, onBack = onDismiss)
    val palette = AuroraTheme.palette
    val focusRequester = remember { FocusRequester() }
    var pagePendingDelete by remember { mutableStateOf<WorkspacePage?>(null) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyUp) {
                        if (pagePendingDelete != null) {
                            pagePendingDelete = null
                        } else {
                            onDismiss()
                        }
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxSize()
                .padding(horizontal = AuroraSpacing.lg, vertical = AuroraSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pages_manager_title),
                        style = AuroraTypography.titleLarge,
                        color = palette.onBackground,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.pages_manager_hint),
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = isVisible,
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    shape = RoundedCornerShape(AuroraRadii.input),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = AuroraTypography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            val previewCardHeight = if (LocalDensity.current.fontScale >= 1.4f) 224.dp else 194.dp
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                itemsIndexed(pages, key = { _, page -> page.id.value }) { idx, page ->
                    val isHidden = page.id.value in hiddenPageIds
                    val isCurrent = page.id == currentPageId
                    val isMainPage = page.id == defaultHomePageId
                    val itemCount = page.items.size
                    val occupiedCells = remember(page.items, gridSpec) {
                        val set = HashSet<Pair<Int, Int>>()
                        for (item in page.items) {
                            val pos = GridOccupancyEngine.itemDesktopBounds(item) ?: continue
                            val (spanX, spanY) = GridOccupancyEngine.itemSpan(item)
                            for (dx in 0 until spanX) {
                                for (dy in 0 until spanY) {
                                    set.add((pos.first + dx) to (pos.second + dy))
                                }
                            }
                        }
                        set
                    }
                    val cardShape = RoundedCornerShape(AuroraRadii.card)
                    val tapToOpenCd = stringResource(R.string.pages_manager_tap_to_open_cd, idx + 1)
                    val itemCountLabel = if (itemCount > 0) {
                        stringResource(R.string.pages_manager_item_count, itemCount)
                    } else {
                        stringResource(R.string.pages_manager_empty)
                    }
                    val cardFillColor = if (isHidden) {
                        palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.55f else 0.70f)
                    } else {
                        palette.surface
                    }
                    val cardBorderColor = if (isCurrent) {
                        palette.accent
                    } else {
                        palette.outline.copy(alpha = if (palette.isDark) 0.45f else 0.32f)
                    }
                    val emptyCellColor = palette.surfaceVariant.copy(
                        alpha = if (palette.isDark) 0.50f else 0.78f,
                    )
                    val cardTapModifier = if (!isHidden) {
                        Modifier
                            .semantics { contentDescription = tapToOpenCd }
                            .clickable(role = Role.Button) {
                                onJumpToPage(page.id)
                            }
                    } else {
                        Modifier.clickable(role = Role.Checkbox) {
                            onToggleVisibility(page.id)
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewCardHeight),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(cardShape)
                                    .background(cardFillColor)
                                    .border(
                                        width = if (isCurrent) 2.dp else 1.dp,
                                        color = cardBorderColor,
                                        shape = cardShape,
                                    )
                                    .auroraFocusRing(cardShape)
                                    .then(cardTapModifier)
                                    .padding(10.dp),
                            ) {
                                val previewRows = gridSpec.rows.coerceIn(1, 7)
                                val previewCols = gridSpec.columns.coerceIn(1, 7)
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                ) {
                                    for (r in 0 until previewRows) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth(),
                                        ) {
                                            for (c in 0 until previewCols) {
                                                val hasItem = (c to r) in occupiedCells
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(
                                                            if (hasItem) {
                                                                palette.accent.copy(alpha = if (isHidden) 0.34f else 0.82f)
                                                            } else {
                                                                emptyCellColor
                                                            },
                                                        ),
                                                )
                                            }
                                        }
                                    }
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            palette.surfaceVariant.copy(
                                                alpha = if (isHidden) 0.60f else 0.90f,
                                            ),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = itemCountLabel,
                                        style = AuroraTypography.labelSmall,
                                        color = palette.onSurfaceSecondary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (pages.size > 1) {
                                val deleteCd = stringResource(R.string.pages_manager_delete)
                                val deleteIconTint = if (palette.isDark) Color(0xFF2B0704) else Color.White
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(44.dp)
                                        .zIndex(20f)
                                        .clip(CircleShape)
                                        .auroraFocusRing(CircleShape)
                                        .clickable(role = Role.Button, onClickLabel = deleteCd) {
                                            if (itemCount > 0) {
                                                pagePendingDelete = page
                                            } else {
                                                onDeletePage(page.id)
                                            }
                                        },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(palette.error)
                                            .border(1.dp, palette.surface, CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = deleteCd,
                                            tint = deleteIconTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        val canToggleVisibility = !isMainPage
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(AuroraRadii.input))
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input))
                                .toggleable(
                                    value = !isHidden,
                                    enabled = canToggleVisibility,
                                    role = Role.Checkbox,
                                    onValueChange = { onToggleVisibility(page.id) },
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = if (!isHidden) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = when {
                                    isMainPage -> palette.onSurfaceSecondary
                                    !isHidden -> palette.accent
                                    else -> palette.onSurfaceSecondary
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.pages_manager_page_number, idx + 1),
                                style = AuroraTypography.labelMedium,
                                color = palette.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (pages.size > 1) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val canMoveLeft = idx > 0
                                val canMoveRight = idx < pages.lastIndex
                                IconButton(
                                    onClick = { onReorderPage(page.id, idx - 1) },
                                    enabled = canMoveLeft,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (canMoveLeft) palette.surfaceVariant else palette.surfaceVariant.copy(alpha = 0.42f),
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.pages_move_left_cd),
                                        tint = if (canMoveLeft) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.42f),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onReorderPage(page.id, idx + 1) },
                                    enabled = canMoveRight,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (canMoveRight) palette.surfaceVariant else palette.surfaceVariant.copy(alpha = 0.42f),
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.pages_move_right_cd),
                                        tint = if (canMoveRight) palette.onSurface else palette.onSurfaceSecondary.copy(alpha = 0.42f),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }

                        val mainActionShape = RoundedCornerShape(AuroraRadii.input)
                        if (isMainPage) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(mainActionShape)
                                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.12f))
                                    .border(1.dp, palette.accent, mainActionShape)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Home,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.pages_main_badge),
                                    style = AuroraTypography.labelMedium,
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(mainActionShape)
                                    .background(palette.surfaceVariant)
                                    .border(
                                        width = 1.dp,
                                        color = palette.outline.copy(alpha = if (palette.isDark) 0.45f else 0.32f),
                                        shape = mainActionShape,
                                    )
                                    .auroraFocusRing(mainActionShape)
                                    .clickable(role = Role.Button) {
                                        onSetDefaultHomePage(page.id)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.pages_set_main_action),
                                    style = AuroraTypography.labelMedium,
                                    color = palette.onSurface,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                item(key = "add_page_card") {
                    val addShape = RoundedCornerShape(AuroraRadii.card)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewCardHeight)
                                .clip(addShape)
                                .background(palette.surfaceVariant.copy(alpha = if (palette.isDark) 0.80f else 0.90f))
                                .border(
                                    width = 1.dp,
                                    color = palette.accent.copy(alpha = 0.70f),
                                    shape = addShape,
                                )
                                .auroraFocusRing(addShape)
                                .clickable(role = Role.Button, onClick = onAddPage),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = stringResource(R.string.page_manager_add_page),
                                    style = AuroraTypography.labelMedium,
                                    color = palette.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(44.dp))
                    }
                }
            }
        }
    }

    val deleteTarget = pagePendingDelete
    if (deleteTarget != null) {
        val dialogButtonShape = remember { RoundedCornerShape(AuroraRadii.input) }
        val dialogCardShape = remember { RoundedCornerShape(AuroraRadii.card) }
        AlertDialog(
            onDismissRequest = { pagePendingDelete = null },
            shape = dialogCardShape,
            containerColor = palette.surface,
            titleContentColor = palette.onSurface,
            textContentColor = palette.onSurfaceSecondary,
            title = { Text(stringResource(R.string.page_manager_delete_confirm_title)) },
            text = { Text(stringResource(R.string.page_manager_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = deleteTarget
                        pagePendingDelete = null
                        onDeletePage(target.id)
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(dialogButtonShape),
                ) {
                    Text(stringResource(R.string.pages_manager_delete), color = palette.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pagePendingDelete = null },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(dialogButtonShape),
                ) {
                    Text(stringResource(R.string.action_cancel), color = palette.onSurface)
                }
            },
        )
    }
}

internal fun wallpaperStyleLabelRes(style: WallpaperStyle): Int = when (style) {
    WallpaperStyle.BOREALIS_TWILIGHT -> R.string.settings_wallpaper_borealis
    WallpaperStyle.SOLAR_FLARE -> R.string.wallpaper_style_solar_flare
    WallpaperStyle.MIDNIGHT_AURORA -> R.string.wallpaper_style_midnight_aurora
    WallpaperStyle.PASTEL_SILK -> R.string.wallpaper_style_pastel_silk
    WallpaperStyle.IVORY_MIST -> R.string.settings_wallpaper_ivory
    WallpaperStyle.SLATE_HORIZON -> R.string.settings_wallpaper_slate
    WallpaperStyle.AURA_FLOW -> R.string.settings_wallpaper_aura_flow
    WallpaperStyle.IRIDESCENT_STRATA -> R.string.settings_wallpaper_iridescent_strata
    WallpaperStyle.NORDIC_PINE -> R.string.settings_wallpaper_nordic_pine
    WallpaperStyle.OBSIDIAN_EMBER -> R.string.settings_wallpaper_obsidian_ember
    WallpaperStyle.GLACIER_MORNING -> R.string.settings_wallpaper_glacier_morning
    WallpaperStyle.NORDIC_DUNE -> R.string.settings_wallpaper_nordic_dune
    WallpaperStyle.SYSTEM_WALLPAPER -> R.string.settings_wallpaper_system
    WallpaperStyle.CUSTOM_IMAGE -> R.string.settings_wallpaper_pick_photo
}

private fun launchVoiceSearchOrFallback(
    context: Context,
    onFallback: () -> Unit,
) {
    val webVoiceIntent = Intent(RecognizerIntent.ACTION_WEB_SEARCH).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(webVoiceIntent); true }.getOrDefault(false)) {
        return
    }
    val voiceCommandIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(voiceCommandIntent); true }.getOrDefault(false)) {
        return
    }
    onFallback()
}

@Composable
private fun EditorialDepthClockHeader(
    wallpaperStyle: WallpaperStyle,
    wallpaperLabelBackdropMode: WallpaperLabelBackdropMode,
    isLightHomeChrome: Boolean = wallpaperLabelBackdropMode == WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW,
    depthEffectEnabled: Boolean,
    potatoMode: Boolean,
    parallaxFraction: Float = 0f,
    depthTiltX: Float = 0f,
    depthTiltY: Float = 0f,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    parallaxFractionProvider: (() -> Float)? = null,
    depthTiltXProvider: (() -> Float)? = null,
    depthTiltYProvider: (() -> Float)? = null,
    clockAndBatteryState: State<AuroraSystemClockBatteryState>? = null,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val headerScope = rememberCoroutineScope()
    val palette = AuroraTheme.palette
    val clampedFontScale = density.fontScale.coerceIn(1f, 2f)
    val baseClockSp = if (compact) 44f else 56f
    val adaptiveClockSp = (baseClockSp / (1f + (clampedFontScale - 1f) * 0.65f)).sp
    val adaptiveLineHeightSp = (adaptiveClockSp.value * 1.06f).sp

    val resolvedClockAndBattery = (
        clockAndBatteryState ?: LocalAuroraSystemClockBattery.current ?: rememberLiveClockAndBattery(context)
        ).value
    val locale = remember(configuration) { Locale.getDefault() }
    val is24Hour = remember(configuration, resolvedClockAndBattery.epochMinute, resolvedClockAndBattery.refreshNonce) {
        AndroidDateFormat.is24HourFormat(context)
    }
    val timeFormatter = remember(locale, is24Hour) {
        DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm", locale)
    }
    val dateFormatter = remember(locale) {
        val pattern = AndroidDateFormat.getBestDateTimePattern(locale, "EEEEMMMd")
        DateTimeFormatter.ofPattern(pattern, locale)
    }
    val (timeText, dateText) = remember(
        resolvedClockAndBattery.epochMinute,
        resolvedClockAndBattery.refreshNonce,
        timeFormatter,
        dateFormatter,
    ) {
        val now = ZonedDateTime.now()
        timeFormatter.format(now) to dateFormatter.format(now)
    }
    val batteryPercent = resolvedClockAndBattery.batteryPercent

    val openClockAppAction: () -> Unit = {
        headerScope.launch { openClockApp(context) }
    }
    val openCalendar: () -> Unit = {
        headerScope.launch { openCalendarApp(context) }
    }

    val isScrimMode = wallpaperLabelBackdropMode == WallpaperLabelBackdropMode.SCRIM_PILL
    val isLightShadow = wallpaperLabelBackdropMode == WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW
    val clockColor = if (isLightShadow) Color(0xFF0E1520) else Color(0xFFF8FAFC)
    val clockShadow = if (isLightShadow) {
        Shadow(color = Color(0xD9FFFFFF), offset = Offset(0f, 1.5f), blurRadius = 10f)
    } else {
        Shadow(color = Color(0xCC060A12), offset = Offset(0f, 2f), blurRadius = 14f)
    }
    val floatingDateColor = if (isLightShadow) Color(0xFF11161F) else Color(0xFFF1F5F9)
    val floatingDateShadow = if (isLightShadow) {
        Shadow(color = Color(0xE6FFFFFF), offset = Offset(0f, 1f), blurRadius = 6f)
    } else {
        Shadow(color = Color(0xCC060A12), offset = Offset(0f, 1.5f), blurRadius = 6f)
    }
    val showDepthRidge = depthEffectEnabled &&
        !potatoMode &&
        wallpaperStyle != WallpaperStyle.SYSTEM_WALLPAPER
    val headerShape = RoundedCornerShape(AuroraRadii.card)
    val dateTapShape = CircleShape
    val clockTapShape = RoundedCornerShape(16.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (compact) 96.dp else 128.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(headerShape)
                .then(
                    if (isScrimMode) {
                        Modifier.background(Color(0xB8141A24))
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = AuroraSpacing.md, vertical = if (compact) 2.dp else 4.dp),
        ) {
            val currentBattery = batteryPercent
            if (dateText.isNotEmpty() || currentBattery != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (dateText.isNotEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .defaultMinSize(minWidth = AuroraSpacing.minTouchTarget, minHeight = AuroraSpacing.minTouchTarget)
                                .clip(dateTapShape)
                                .auroraFocusRing(dateTapShape)
                                .clickable(role = Role.Button, onClick = openCalendar)
                                .padding(horizontal = if (isScrimMode) 0.dp else 6.dp),
                        ) {
                            if (isScrimMode) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.iconLabelScrim)
                                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = dateText,
                                        style = AuroraTypography.labelMedium,
                                        color = palette.iconLabelText,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Text(
                                    text = dateText,
                                    style = AuroraTypography.titleSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.2.sp,
                                        shadow = floatingDateShadow,
                                    ),
                                    color = floatingDateColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (currentBattery != null) {
                        SmartGlanceBatteryBadge(
                            percent = currentBattery,
                            isLightHomeChrome = isLightHomeChrome,
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 88.dp, minHeight = AuroraSpacing.minTouchTarget)
                    .clip(clockTapShape)
                    .auroraFocusRing(clockTapShape)
                    .clickable(role = Role.Button, onClick = openClockAppAction)
                    .padding(horizontal = 12.dp)
                    .padding(bottom = if (compact) 4.dp else 8.dp),
            ) {
                Text(
                    text = timeText.ifEmpty { "00:00" },
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = adaptiveClockSp,
                        lineHeight = adaptiveLineHeightSp,
                        letterSpacing = (-1.4).sp,
                        fontFeatureSettings = "tnum",
                        shadow = clockShadow,
                    ),
                    color = clockColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        if (showDepthRidge) {
            // Span full header width without inner padding or corner clipping so horizontal feathering melts seamlessly.
            ProceduralWallpaperForegroundDepthLayer(
                style = wallpaperStyle,
                potatoMode = potatoMode,
                parallaxFraction = parallaxFraction,
                tiltX = depthTiltX,
                tiltY = depthTiltY,
                prominentDepthCrest = true,
                parallaxFractionProvider = parallaxFractionProvider,
                tiltXProvider = depthTiltXProvider,
                tiltYProvider = depthTiltYProvider,
                isLightChrome = isLightHomeChrome,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private fun Modifier.focusListVerticalEdgeFade(listState: LazyListState): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (listState.canScrollBackward || listState.canScrollForward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val fadeTopPx = 14.dp.toPx().coerceAtMost(size.height * 0.12f)
        val fadeBottomPx = 28.dp.toPx().coerceAtMost(size.height * 0.20f)
        val topBrush = if (fadeTopPx > 0f) {
            Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startY = 0f,
                endY = fadeTopPx,
            )
        } else {
            null
        }
        val bottomStartY = (size.height - fadeBottomPx).coerceAtLeast(0f)
        val bottomBrush = if (fadeBottomPx > 0f) {
            Brush.verticalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startY = bottomStartY,
                endY = size.height,
            )
        } else {
            null
        }
        onDrawWithContent {
            drawContent()
            if (listState.canScrollBackward && topBrush != null) {
                drawRect(
                    brush = topBrush,
                    size = Size(size.width, fadeTopPx),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (listState.canScrollForward && bottomBrush != null) {
                drawRect(
                    brush = bottomBrush,
                    topLeft = Offset(0f, bottomStartY),
                    size = Size(size.width, fadeBottomPx),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocusListPageContent(
    items: List<WorkspaceItem>,
    allVisibleApps: List<AppEntry>,
    catalogByKey: Map<ComponentKey, AppEntry>,
    settings: LauncherSettings,
    badgeCounts: Map<String, Int>,
    iconVisualStyle: IconVisualStyle,
    iconLoader: IconCacheAndLoader,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    wallpaperLabelBackdropMode: WallpaperLabelBackdropMode,
    isLightHomeChrome: Boolean = false,
    chromeAccent: Color = if (isLightHomeChrome) AuroraLightPalette.accent else AuroraDarkPalette.accent,
    chromeOnAccent: Color = if (isLightHomeChrome) AuroraLightPalette.onAccent else AuroraDarkPalette.onAccent,
    parallaxFractionProvider: () -> Float,
    depthTiltXProvider: () -> Float,
    depthTiltYProvider: () -> Float,
    compactHeader: Boolean,
    clockAndBatteryState: State<AuroraSystemClockBatteryState>? = null,
    homeButtonSignal: Int = 0,
    onLaunchApp: (WorkspaceItem.App, Rect) -> Unit,
    onLaunchAppEntry: (AppEntry, Rect) -> Unit,
    onLaunchShortcut: (WorkspaceItem.PinnedShortcut, Rect) -> Unit,
    onOpenFolder: (ItemId) -> Unit,
    onOpenQuickActions: (WorkspaceItem, Rect) -> Unit,
    onOpenAppInfo: (ComponentKey) -> Unit = {},
    onOpenAllApps: () -> Unit,
    onEnterEditMode: () -> Unit,
    folderTileSlot: @Composable (
        folder: WorkspaceItem.Folder,
        iconSize: Dp,
        showLabel: Boolean,
        isEditMode: Boolean,
        useWallpaperScrim: Boolean,
        a11yActions: List<CustomAccessibilityAction>,
        onClick: () -> Unit,
        onLongClick: () -> Unit,
        onRemoveClick: (() -> Unit)?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = AuroraTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val favoritesListState = rememberLazyListState()
    val allAppsListState = rememberLazyListState()
    var isBrowsingAllApps by rememberSaveable { mutableStateOf(false) }
    var activeScrubLetter by remember { mutableStateOf<String?>(null) }
    var pendingScrollRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val alphabetIndex = remember(allVisibleApps, settings.customAppLabels) {
        HomeLayoutMetricsCalculator.buildFocusListAlphabetIndex(
            apps = allVisibleApps,
            labelOf = { entry -> settings.effectiveAppLabel(entry) },
        )
    }
    val showAlphabetRail = alphabetIndex.sections.isNotEmpty()
    val favoritesByComponent = remember(items) {
        items.filterIsInstance<WorkspaceItem.App>().associateBy { it.component }
    }

    BackHandler(enabled = isBrowsingAllApps) {
        isBrowsingAllApps = false
        activeScrubLetter = null
    }

    LaunchedEffect(homeButtonSignal) {
        if (homeButtonSignal > 0) {
            isBrowsingAllApps = false
            activeScrubLetter = null
        }
    }

    LaunchedEffect(showAlphabetRail) {
        if (!showAlphabetRail && isBrowsingAllApps) {
            isBrowsingAllApps = false
            activeScrubLetter = null
        }
    }

    LaunchedEffect(isBrowsingAllApps, pendingScrollRequest) {
        val request = pendingScrollRequest
        if (isBrowsingAllApps && request != null) {
            allAppsListState.scrollToItem(request.first)
        }
    }

    val rowShape = RoundedCornerShape(AuroraRadii.card)
    val footerFill = if (isLightHomeChrome) Color(0xE6F6F5F0) else Color(0xD4141C2B)
    val footerText = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF2F4F8)
    val footerSecondaryText = if (isLightHomeChrome) Color(0xFF434E5E) else Color(0xFFD1DAE6)
    val footerBorder = if (isLightHomeChrome) Color(0x3311161F) else Color(0x38FFFFFF)
    val rowPressWash = when (wallpaperLabelBackdropMode) {
        WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW -> Color(0xFF11161F).copy(alpha = 0.08f)
        WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW,
        WallpaperLabelBackdropMode.SCRIM_PILL,
        -> Color.White.copy(alpha = 0.12f)
    }
    val workSuffix = stringResource(R.string.a11y_badge_work)
    val cloneSuffix = stringResource(R.string.a11y_badge_clone)
    val privateSuffix = stringResource(R.string.private_space_section_title)
    val lockedSuffix = stringResource(R.string.a11y_badge_locked)
    val suspendedSuffix = stringResource(R.string.a11y_badge_suspended)
    val defaultFolderName = stringResource(R.string.folder_default_name)
    val backToFavoritesLabel = stringResource(R.string.focus_list_back_to_favorites)
    val indexAllAppsLabel = stringResource(R.string.focus_list_index_all_apps)
    val listEndPadding = if (showAlphabetRail) 48.dp else 0.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = modifier,
    ) {
        EditorialDepthClockHeader(
            wallpaperStyle = settings.wallpaperStyle,
            wallpaperLabelBackdropMode = wallpaperLabelBackdropMode,
            isLightHomeChrome = isLightHomeChrome,
            depthEffectEnabled = settings.depthEffectEnabled,
            potatoMode = settings.potatoModeEnabled,
            parallaxFractionProvider = parallaxFractionProvider,
            depthTiltXProvider = depthTiltXProvider,
            depthTiltYProvider = depthTiltYProvider,
            clockAndBatteryState = clockAndBatteryState,
            compact = compactHeader,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AuroraSpacing.xs),
        )

        if (isBrowsingAllApps) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = listEndPadding),
            ) {
                val backChipShape = remember { RoundedCornerShape(AuroraRadii.input) }
                val badgeChipShape = remember { RoundedCornerShape(8.dp) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                        .clip(backChipShape)
                        .background(footerFill)
                        .border(0.75.dp, footerBorder, backChipShape)
                        .auroraFocusRing(backChipShape)
                        .semantics { contentDescription = backToFavoritesLabel }
                        .clickable(role = Role.Button) {
                            isBrowsingAllApps = false
                            activeScrubLetter = null
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                        tint = footerText,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = backToFavoritesLabel,
                        style = AuroraTypography.labelLarge,
                        color = footerText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(badgeChipShape)
                        .background(footerFill.copy(alpha = 0.85f))
                        .border(0.75.dp, footerBorder, badgeChipShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = indexAllAppsLabel,
                        style = AuroraTypography.labelMedium,
                        color = footerSecondaryText,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (isBrowsingAllApps) {
                LazyColumn(
                    state = allAppsListState,
                    contentPadding = PaddingValues(top = 4.dp, end = listEndPadding, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusListVerticalEdgeFade(allAppsListState),
                ) {
                    for (section in alphabetIndex.sections) {
                        item(key = "focus_az_section_${section.letter}") {
                            FocusListSectionLetterHeader(
                                letter = section.letter,
                                backdropMode = wallpaperLabelBackdropMode,
                                accentColor = chromeAccent,
                                isLightHomeChrome = isLightHomeChrome,
                            )
                        }
                        items(
                            items = section.apps,
                            key = { "focus_az_app_${it.key.asCompactKey()}" },
                        ) { app ->
                            val rowCoordsRef = remember(app.key) { PlainRef<LayoutCoordinates?>(null) }
                            val rowInteraction = remember { MutableInteractionSource() }
                            val isRowPressed by rowInteraction.collectIsPressedAsState()
                            val pressScale = if (isRowPressed && !reduceMotion) 0.985f else 1f
                            val label = settings.effectiveAppLabel(app)
                            val bmp = rememberAppIcon(
                                iconLoader = iconLoader,
                                key = app.key,
                                iconPackPackage = settings.selectedIconPackPackage,
                                overrideSpec = iconOverrides[app.key],
                            )
                            val isSuspendedOrPaused = app.isSuspended || app.isQuietModePaused
                            val isLocked = app.isLocked
                            val profileBadge = app.profileBadge
                            val unreadCount = if (settings.notificationBadgesEnabled) {
                                badgeCounts[app.key.packageName] ?: 0
                            } else {
                                0
                            }
                            val unreadSuffix = if (unreadCount > 0) {
                                stringResource(R.string.a11y_badge_unread, unreadCount)
                            } else {
                                null
                            }
                            val rowDescription = remember(
                                label,
                                profileBadge,
                                isLocked,
                                isSuspendedOrPaused,
                                unreadSuffix,
                                workSuffix,
                                cloneSuffix,
                                privateSuffix,
                                lockedSuffix,
                                suspendedSuffix,
                            ) {
                                buildString {
                                    append(label)
                                    when (profileBadge) {
                                        ProfileBadge.WORK -> append(", ").append(workSuffix)
                                        ProfileBadge.CLONE -> append(", ").append(cloneSuffix)
                                        ProfileBadge.PRIVATE -> append(", ").append(privateSuffix)
                                        ProfileBadge.PERSONAL -> Unit
                                    }
                                    if (isLocked) append(", ").append(lockedSuffix)
                                    if (isSuspendedOrPaused) append(", ").append(suspendedSuffix)
                                    if (unreadSuffix != null) append(", ").append(unreadSuffix)
                                }
                            }
                            val pinnedMatch = favoritesByComponent[app.key]

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .onGloballyPositioned { coords ->
                                        rowCoordsRef.value = coords
                                    }
                                    .graphicsLayer {
                                        scaleX = pressScale
                                        scaleY = pressScale
                                    }
                                    .clip(rowShape)
                                    .background(if (isRowPressed) rowPressWash else Color.Transparent)
                                    .auroraFocusRing(rowShape)
                                    .semantics { contentDescription = rowDescription }
                                    .combinedClickable(
                                        interactionSource = rowInteraction,
                                        indication = LocalIndication.current,
                                        onClick = {
                                            isBrowsingAllApps = false
                                            activeScrubLetter = null
                                            onLaunchAppEntry(app, rowCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero)
                                        },
                                        onLongClick = {
                                            val b = rowCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero
                                            if (pinnedMatch != null) {
                                                onOpenQuickActions(pinnedMatch, b)
                                            } else {
                                                onOpenAppInfo(app.key)
                                            }
                                        },
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                AppIconTile(
                                    label = label,
                                    iconBitmap = bmp,
                                    iconSize = 44.dp,
                                    showLabel = false,
                                    iconShape = settings.iconShape,
                                    monochromeEnabled = settings.monochromeIcons,
                                    iconVisualStyle = iconVisualStyle,
                                    isSuspendedOrPaused = isSuspendedOrPaused,
                                    isLocked = isLocked,
                                    profileBadge = profileBadge,
                                    useWallpaperScrimForLabel = false,
                                    enabled = false,
                                    onClick = {},
                                )
                                FocusListFloatingLabel(
                                    title = label,
                                    subtitle = null,
                                    backdropMode = wallpaperLabelBackdropMode,
                                    modifier = Modifier.weight(1f),
                                )
                                if (unreadCount > 0) {
                                    FocusListUnreadBadge(count = unreadCount)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = favoritesListState,
                    contentPadding = PaddingValues(top = 6.dp, end = listEndPadding, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusListVerticalEdgeFade(favoritesListState),
                ) {
                    if (items.isEmpty()) {
                        item(key = "focus_empty_hint") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(footerFill)
                                    .border(1.dp, footerBorder, rowShape)
                                    .padding(AuroraSpacing.md),
                            ) {
                                Text(
                                    text = stringResource(R.string.home_focus_list_empty_hint),
                                    style = AuroraTypography.bodyMedium,
                                    color = footerSecondaryText,
                                )
                            }
                        }
                    } else {
                        items(
                            items = items,
                            key = { it.id.value },
                        ) { item ->
                            val rowCoordsRef = remember(item.id) { PlainRef<LayoutCoordinates?>(null) }
                            val rowInteraction = remember { MutableInteractionSource() }
                            val isRowPressed by rowInteraction.collectIsPressedAsState()
                            val pressScale = if (isRowPressed && !reduceMotion) 0.985f else 1f
                            when (item) {
                                is WorkspaceItem.App -> {
                                    val entry = catalogByKey[item.component]
                                    val fallbackLabel = entry?.label ?: item.component.packageName.substringAfterLast('.')
                                    val label = settings.effectiveAppLabel(item.component, fallbackLabel)
                                    val bmp = rememberAppIcon(
                                        iconLoader = iconLoader,
                                        key = item.component,
                                        iconPackPackage = settings.selectedIconPackPackage,
                                        overrideSpec = iconOverrides[item.component],
                                    )
                                    val isSuspendedOrPaused = entry == null || entry.isSuspended || entry.isQuietModePaused
                                    val isLocked = entry?.isLocked == true
                                    val profileBadge = entry?.profileBadge ?: ProfileBadge.PERSONAL
                                    val unreadCount = if (settings.notificationBadgesEnabled) {
                                        badgeCounts[item.component.packageName] ?: 0
                                    } else {
                                        0
                                    }
                                    val unreadSuffix = if (unreadCount > 0) {
                                        stringResource(R.string.a11y_badge_unread, unreadCount)
                                    } else {
                                        null
                                    }
                                    val rowDescription = remember(
                                        label,
                                        profileBadge,
                                        isLocked,
                                        isSuspendedOrPaused,
                                        unreadSuffix,
                                        workSuffix,
                                        cloneSuffix,
                                        privateSuffix,
                                        lockedSuffix,
                                        suspendedSuffix,
                                    ) {
                                        buildString {
                                            append(label)
                                            when (profileBadge) {
                                                ProfileBadge.WORK -> append(", ").append(workSuffix)
                                                ProfileBadge.CLONE -> append(", ").append(cloneSuffix)
                                                ProfileBadge.PRIVATE -> append(", ").append(privateSuffix)
                                                ProfileBadge.PERSONAL -> Unit
                                            }
                                            if (isLocked) append(", ").append(lockedSuffix)
                                            if (isSuspendedOrPaused) append(", ").append(suspendedSuffix)
                                            if (unreadSuffix != null) append(", ").append(unreadSuffix)
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 56.dp)
                                            .onGloballyPositioned { coords ->
                                                rowCoordsRef.value = coords
                                            }
                                            .graphicsLayer {
                                                scaleX = pressScale
                                                scaleY = pressScale
                                            }
                                            .clip(rowShape)
                                            .background(if (isRowPressed) rowPressWash else Color.Transparent)
                                            .auroraFocusRing(rowShape)
                                            .semantics { contentDescription = rowDescription }
                                            .combinedClickable(
                                                interactionSource = rowInteraction,
                                                indication = LocalIndication.current,
                                                onClick = { onLaunchApp(item, rowCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero) },
                                                onLongClick = { onOpenQuickActions(item, rowCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero) },
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        AppIconTile(
                                            label = label,
                                            iconBitmap = bmp,
                                            iconSize = 44.dp,
                                            showLabel = false,
                                            iconShape = settings.iconShape,
                                            monochromeEnabled = settings.monochromeIcons,
                                            iconVisualStyle = iconVisualStyle,
                                            isSuspendedOrPaused = isSuspendedOrPaused,
                                            isLocked = isLocked,
                                            profileBadge = profileBadge,
                                            useWallpaperScrimForLabel = false,
                                            enabled = false,
                                            onClick = {},
                                        )
                                        FocusListFloatingLabel(
                                            title = label,
                                            subtitle = null,
                                            backdropMode = wallpaperLabelBackdropMode,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (unreadCount > 0) {
                                            FocusListUnreadBadge(count = unreadCount)
                                        }
                                    }
                                }

                                is WorkspaceItem.PinnedShortcut -> {
                                    val shortcutBmp = rememberShortcutIcon(
                                        iconLoader = iconLoader,
                                        packageName = item.packageName,
                                        shortcutId = item.shortcutId,
                                        userSerial = item.userSerial,
                                        iconPackPackage = settings.selectedIconPackPackage,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 56.dp)
                                            .onGloballyPositioned { coords ->
                                                rowCoordsRef.value = coords
                                            }
                                            .graphicsLayer {
                                                scaleX = pressScale
                                                scaleY = pressScale
                                            }
                                            .clip(rowShape)
                                            .background(if (isRowPressed) rowPressWash else Color.Transparent)
                                            .auroraFocusRing(rowShape)
                                            .semantics { contentDescription = item.label }
                                            .combinedClickable(
                                                interactionSource = rowInteraction,
                                                indication = LocalIndication.current,
                                                onClick = { onLaunchShortcut(item, rowCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero) },
                                                onLongClick = { onOpenQuickActions(item, rowCoordsRef.value.safeBoundsInWindow() ?: Rect.Zero) },
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        AppIconTile(
                                            label = item.label,
                                            iconBitmap = shortcutBmp,
                                            iconSize = 44.dp,
                                            showLabel = false,
                                            iconShape = settings.iconShape,
                                            monochromeEnabled = settings.monochromeIcons,
                                            iconVisualStyle = iconVisualStyle,
                                            useWallpaperScrimForLabel = false,
                                            enabled = false,
                                            onClick = {},
                                        )
                                        FocusListFloatingLabel(
                                            title = item.label,
                                            subtitle = null,
                                            backdropMode = wallpaperLabelBackdropMode,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                is WorkspaceItem.Folder -> {
                                    val title = item.title.ifBlank { defaultFolderName }
                                    val visibleChildren = item.children.filter {
                                        catalogByKey[it.component]?.isHidden != true
                                    }
                                    val folderUnread = if (settings.notificationBadgesEnabled) {
                                        visibleChildren
                                            .map { it.component.packageName }
                                            .distinct()
                                            .sumOf { badgeCounts[it] ?: 0 }
                                    } else {
                                        0
                                    }
                                    val folderCd = stringResource(R.string.a11y_folder_summary, title, visibleChildren.size)
                                    val folderCountLabel = stringResource(R.string.folder_item_count, visibleChildren.size)

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 56.dp)
                                            .graphicsLayer {
                                                scaleX = pressScale
                                                scaleY = pressScale
                                            }
                                            .clip(rowShape)
                                            .background(if (isRowPressed) rowPressWash else Color.Transparent)
                                            .auroraFocusRing(rowShape)
                                            .semantics { contentDescription = folderCd }
                                            .combinedClickable(
                                                interactionSource = rowInteraction,
                                                indication = LocalIndication.current,
                                                onClick = { onOpenFolder(item.id) },
                                                onLongClick = onEnterEditMode,
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        val visibleFolder = remember(item, visibleChildren) {
                                            item.copy(children = visibleChildren)
                                        }
                                        folderTileSlot(
                                            visibleFolder,
                                            44.dp,
                                            false,
                                            false,
                                            false,
                                            emptyList(),
                                            { onOpenFolder(item.id) },
                                            onEnterEditMode,
                                            null,
                                        )
                                        FocusListFloatingLabel(
                                            title = title,
                                            subtitle = folderCountLabel,
                                            backdropMode = wallpaperLabelBackdropMode,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (folderUnread > 0) {
                                            FocusListUnreadBadge(count = folderUnread)
                                        }
                                    }
                                }

                                else -> Unit
                            }
                        }
                    }

                    item(key = "focus_list_footer_actions") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AuroraSpacing.sm, bottom = AuroraSpacing.xs),
                        ) {
                            val allAppsLabel = stringResource(R.string.home_focus_list_all_apps)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                                    .clip(rowShape)
                                    .background(footerFill)
                                    .border(1.dp, chromeAccent.copy(alpha = 0.45f), rowShape)
                                    .auroraFocusRing(rowShape)
                                    .semantics { contentDescription = allAppsLabel }
                                    .clickable(role = Role.Button, onClick = onOpenAllApps)
                                    .padding(horizontal = AuroraSpacing.md, vertical = 10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Apps,
                                    contentDescription = null,
                                    tint = chromeAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = allAppsLabel,
                                    style = AuroraTypography.labelLarge,
                                    color = footerText,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            val editCd = stringResource(R.string.a11y_enter_edit_mode)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(AuroraSpacing.minTouchTarget)
                                    .clip(rowShape)
                                    .background(footerFill)
                                    .border(1.dp, footerBorder, rowShape)
                                    .auroraFocusRing(rowShape)
                                    .semantics { contentDescription = editCd }
                                    .clickable(role = Role.Button, onClick = onEnterEditMode),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = footerText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (showAlphabetRail) {
                FocusListAlphabetRail(
                    populatedLetters = alphabetIndex.sectionIndexByLetter.keys,
                    activeLetter = activeScrubLetter,
                    isLightHomeChrome = isLightHomeChrome,
                    accentColor = chromeAccent,
                    onSelectLetter = { letter ->
                        activeScrubLetter = letter
                        isBrowsingAllApps = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val targetIndex = HomeLayoutMetricsCalculator.resolveFocusListSectionIndex(
                            letter = letter,
                            sections = alphabetIndex.sections,
                        )
                        if (targetIndex != null) {
                            val nextSeq = (pendingScrollRequest?.second ?: 0) + 1
                            pendingScrollRequest = targetIndex to nextSeq
                        }
                    },
                    onScrubEnd = { activeScrubLetter = null },
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }

            val floatingLetter = activeScrubLetter
            if (floatingLetter != null) {
                val bubbleShape = RoundedCornerShape(AuroraRadii.card)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 50.dp)
                        .size(64.dp)
                        .shadow(elevation = 8.dp, shape = bubbleShape, clip = false)
                        .clip(bubbleShape)
                        .background(chromeAccent)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), bubbleShape),
                ) {
                    Text(
                        text = floatingLetter,
                        style = AuroraTypography.headlineMedium,
                        color = chromeOnAccent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusListSectionLetterHeader(
    letter: String,
    backdropMode: WallpaperLabelBackdropMode,
    accentColor: Color,
    isLightHomeChrome: Boolean = false,
) {
    val useLightChip = when (backdropMode) {
        WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW -> true
        WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW -> false
        WallpaperLabelBackdropMode.SCRIM_PILL -> isLightHomeChrome
    }
    val chipShape = RoundedCornerShape(8.dp)
    val chipBackground = if (useLightChip) Color(0xEBF6F5F0) else Color(0xD9141A24)
    val chipBorder = if (useLightChip) Color(0x2E11161F) else Color.White.copy(alpha = 0.22f)
    Box(
        modifier = Modifier
            .padding(start = 10.dp, top = 10.dp, bottom = 2.dp)
            .clip(chipShape)
            .background(chipBackground)
            .border(0.75.dp, chipBorder, chipShape)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Text(
            text = letter,
            style = AuroraTypography.labelLarge,
            color = accentColor,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun FocusListAlphabetRail(
    populatedLetters: Set<String>,
    activeLetter: String?,
    isLightHomeChrome: Boolean,
    accentColor: Color,
    onSelectLetter: (String) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrubberCd = stringResource(R.string.library_scrubber_cd)
    val railShape = RoundedCornerShape(14.dp)
    val railFill = if (isLightHomeChrome) Color(0xEBF6F5F0) else Color(0xDB141C2B)
    val railBorder = if (isLightHomeChrome) Color(0x3811161F) else Color(0x3DFFFFFF)
    val populatedColor = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF8FAFC)
    val unpopulatedColor = if (isLightHomeChrome) {
        AuroraLightPalette.onSurfaceSecondary
    } else {
        AuroraDarkPalette.onSurfaceSecondary
    }
    val orderedPopulated = remember(populatedLetters) {
        HomeLayoutMetricsCalculator.FOCUS_LIST_ALPHABET_LETTERS.filter { it in populatedLetters }
    }

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = modifier
            .fillMaxHeight()
            .width(44.dp)
            .systemGestureExclusion()
            .padding(vertical = 4.dp),
    ) {
        val maxHeightDp = maxHeight.value.toInt().coerceAtLeast(120)
        val displayedLetters = remember(maxHeightDp, populatedLetters) {
            HomeLayoutMetricsCalculator.selectFocusListRailLetters(
                maxHeightDp = maxHeightDp,
                populatedLetters = populatedLetters,
            )
        }
        val latestOnSelect by rememberUpdatedState(onSelectLetter)
        val latestOnEnd by rememberUpdatedState(onScrubEnd)

        DisposableEffect(Unit) {
            onDispose { latestOnEnd() }
        }

        val railA11yActions = remember(orderedPopulated) {
            orderedPopulated.map { letter ->
                CustomAccessibilityAction(label = letter) {
                    latestOnSelect(letter)
                    latestOnEnd()
                    true
                }
            }
        }

        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .fillMaxSize()
                .auroraFocusRing(railShape)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown || orderedPopulated.isEmpty()) {
                        return@onPreviewKeyEvent false
                    }
                    when (ev.key) {
                        Key.DirectionDown -> {
                            val idx = orderedPopulated.indexOf(activeLetter)
                            val next = orderedPopulated[(idx + 1).coerceIn(0, orderedPopulated.lastIndex)]
                            latestOnSelect(next)
                            true
                        }
                        Key.DirectionUp -> {
                            val idx = orderedPopulated.indexOf(activeLetter)
                            val nextIdx = if (idx <= 0) 0 else idx - 1
                            latestOnSelect(orderedPopulated[nextIdx])
                            true
                        }
                        else -> {
                            val code = ev.utf16CodePoint
                            if (code > 0) {
                                val ch = code.toChar().uppercaseChar().toString()
                                val match = if (ch in populatedLetters) ch else if (ch == "#") "#" else null
                                if (match != null) {
                                    latestOnSelect(match)
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                    }
                }
                .semantics {
                    contentDescription = scrubberCd
                    if (railA11yActions.isNotEmpty()) {
                        customActions = railA11yActions
                    }
                }
                .pointerInput(displayedLetters, populatedLetters) {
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
                    .width(28.dp)
                    .clip(railShape)
                    .background(railFill)
                    .border(0.75.dp, railBorder, railShape)
                    .padding(vertical = 4.dp),
            ) {
                displayedLetters.forEach { letter ->
                    val isActive = letter == activeLetter
                    val isPopulated = letter in populatedLetters
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        Text(
                            text = letter,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = if (displayedLetters.size > 20) 9.5.sp else 10.5.sp,
                                lineHeight = if (displayedLetters.size > 20) 10.5.sp else 12.sp,
                            ),
                            color = when {
                                isActive -> accentColor
                                isPopulated -> populatedColor
                                else -> unpopulatedColor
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

@Composable
private fun FocusListFloatingLabel(
    title: String,
    subtitle: String?,
    backdropMode: WallpaperLabelBackdropMode,
    modifier: Modifier = Modifier,
) {
    when (backdropMode) {
        WallpaperLabelBackdropMode.DARK_WALLPAPER_SHADOW -> {
            val titleShadow = Shadow(color = Color(0xD8060A12), offset = Offset(0f, 1.5f), blurRadius = 8f)
            val subShadow = Shadow(color = Color(0xCC060A12), offset = Offset(0f, 1f), blurRadius = 6f)
            Column(modifier = modifier) {
                Text(
                    text = title,
                    style = AuroraTypography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        shadow = titleShadow,
                    ),
                    color = Color(0xFFF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = AuroraTypography.labelMedium.copy(shadow = subShadow),
                        color = Color(0xFFE2E8F0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        WallpaperLabelBackdropMode.LIGHT_WALLPAPER_SHADOW -> {
            val titleHalo = Shadow(color = Color(0xE6FFFFFF), offset = Offset(0f, 1f), blurRadius = 7f)
            val subHalo = Shadow(color = Color(0xD9FFFFFF), offset = Offset(0f, 1f), blurRadius = 5f)
            Column(modifier = modifier) {
                Text(
                    text = title,
                    style = AuroraTypography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        shadow = titleHalo,
                    ),
                    color = Color(0xFF11161F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = AuroraTypography.labelMedium.copy(shadow = subHalo),
                        color = Color(0xFF2C3645),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        WallpaperLabelBackdropMode.SCRIM_PILL -> {
            val pillShape = RoundedCornerShape(12.dp)
            Box(modifier = modifier) {
                Column(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(Color(0xC2141A24))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), pillShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = title,
                        style = AuroraTypography.titleMedium,
                        color = Color(0xFFF8FAFC),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = AuroraTypography.labelMedium,
                            color = Color(0xFFD8E1EE),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusListUnreadBadge(count: Int) {
    val badgeText = if (count > 99) "99+" else count.toString()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(CircleShape)
            .background(AuroraTheme.palette.badgeRed)
            .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = badgeText,
            style = AuroraTypography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Frosted bottom search bar using translucent surface + 1dp hairline without extra blur pass. */
@Composable
private fun HomeBottomSearchPill(
    isLightHomeChrome: Boolean,
    accentColor: Color,
    onOpenSpotlight: () -> Unit,
    onVoiceSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(AuroraRadii.input)
    val placeholder = stringResource(R.string.home_bottom_search_placeholder)
    val voiceCd = stringResource(R.string.spotlight_voice_cd)
    val capsuleFill = if (isLightHomeChrome) Color(0xE6F6F5F0) else Color(0xD4141C2B)
    val textColor = if (isLightHomeChrome) Color(0xFF11161F) else Color(0xFFF2F4F8)
    val hairlineBrush = remember(isLightHomeChrome) {
        Brush.verticalGradient(
            colors = if (isLightHomeChrome) {
                listOf(
                    Color(0xC7FFFFFF),
                    Color(0x3311161F),
                )
            } else {
                listOf(
                    Color(0x4DFFFFFF),
                    Color(0x26FFFFFF),
                )
            },
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .widthIn(max = HomeLayoutMetricsCalculator.BOTTOM_SEARCH_PILL_MAX_WIDTH_DP.dp)
            .fillMaxWidth()
            .defaultMinSize(minHeight = HomeLayoutMetricsCalculator.BOTTOM_SEARCH_PILL_HEIGHT_DP.dp)
            .clip(pillShape)
            .background(capsuleFill)
            .border(width = 1.dp, brush = hairlineBrush, shape = pillShape)
            .auroraFocusRing(pillShape)
            .semantics { contentDescription = placeholder }
            .clickable(role = Role.Button, onClick = onOpenSpotlight)
            .padding(start = 16.dp, end = 4.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = placeholder,
            style = AuroraTypography.bodyMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onVoiceSearch,
            modifier = Modifier
                .size(44.dp)
                .auroraFocusRing(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = voiceCd,
                tint = textColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun resolveSmartFolderTitle(
    draggedId: ItemId,
    hoverTargetId: ItemId,
    workspace: app.aurora.launcher.core.model.WorkspaceSnapshot,
    catalogByKey: Map<ComponentKey, AppEntry>,
    fallbackTitle: String,
    resources: Resources,
): String {
    val allItems = workspace.pages.flatMap { it.items } + workspace.dockItems
    val draggedApp = allItems.firstOrNull { it.id == draggedId } as? WorkspaceItem.App ?: return fallbackTitle
    val hoverApp = allItems.firstOrNull { it.id == hoverTargetId } as? WorkspaceItem.App ?: return fallbackTitle
    val group = AppLibraryClassifier.suggestFolderGroup(
        firstPackage = draggedApp.component.packageName,
        secondPackage = hoverApp.component.packageName,
        firstCategory = catalogByKey[draggedApp.component]?.systemCategory,
        secondCategory = catalogByKey[hoverApp.component]?.systemCategory,
    ) ?: return fallbackTitle
    return when (group) {
        LibraryGroup.SOCIAL -> resources.getString(R.string.library_group_social)
        LibraryGroup.PRODUCTIVITY_FINANCE -> resources.getString(R.string.library_group_productivity)
        LibraryGroup.ENTERTAINMENT -> resources.getString(R.string.library_group_entertainment)
        LibraryGroup.PHOTO_VIDEO -> resources.getString(R.string.library_group_photo_video)
        LibraryGroup.UTILITIES -> resources.getString(R.string.library_group_utilities)
        LibraryGroup.GAMES -> resources.getString(R.string.library_group_games)
        LibraryGroup.SHOPPING -> resources.getString(R.string.library_group_shopping)
        LibraryGroup.TRAVEL -> resources.getString(R.string.library_group_travel)
        else -> fallbackTitle
    }
}

@Composable
private fun HomeQuickSheetsHost(
    sheetState: HomeQuickSheetState,
    settingsProvider: () -> LauncherSettings,
    systemWallpaperPreview: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
    onAddWidgets: () -> Unit,
    onEnterEditMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onApplyStylePreset: (LauncherStylePreset, String) -> Unit,
    onSelectWallpaperStyle: (WallpaperStyle) -> Unit,
    onOpenSystemWallpaperPicker: (() -> Unit)? = null,
    onOpenLiveWallpaperPicker: (() -> Unit)? = null,
    onSelectHomeLayoutStyle: (HomeLayoutStyle) -> Unit,
    onSelectIconVisualStyle: (IconVisualStyle) -> Unit,
) {
    AnimatedVisibility(
        visible = sheetState.showQuickCustomizeSheet,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        HomeQuickCustomizeSheet(
            isVisible = sheetState.showQuickCustomizeSheet,
            onOpenWallpapers = {
                sheetState.showQuickCustomizeSheet = false
                sheetState.showQuickWallpaperSheet = true
            },
            onAddWidgets = {
                sheetState.showQuickCustomizeSheet = false
                onAddWidgets()
            },
            onEnterEditMode = {
                sheetState.showQuickCustomizeSheet = false
                onEnterEditMode()
            },
            onOpenSettings = {
                sheetState.showQuickCustomizeSheet = false
                onOpenSettings()
            },
            onDismiss = { sheetState.showQuickCustomizeSheet = false },
        )
    }

    AnimatedVisibility(
        visible = sheetState.showQuickWallpaperSheet,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        HomeQuickWallpaperSheet(
            isVisible = sheetState.showQuickWallpaperSheet,
            settings = settingsProvider(),
            systemWallpaperPreview = systemWallpaperPreview,
            onApplyStylePreset = onApplyStylePreset,
            onSelectWallpaperStyle = onSelectWallpaperStyle,
            onOpenSystemWallpaperPicker = onOpenSystemWallpaperPicker,
            onOpenLiveWallpaperPicker = onOpenLiveWallpaperPicker,
            onSelectHomeLayoutStyle = onSelectHomeLayoutStyle,
            onSelectIconVisualStyle = onSelectIconVisualStyle,
            onDismiss = { sheetState.showQuickWallpaperSheet = false },
        )
    }
}

@Composable
private fun AnimatedVisibilityScope.HomeQuickCustomizeSheet(
    isVisible: Boolean,
    onOpenWallpapers: () -> Unit,
    onAddWidgets: () -> Unit,
    onEnterEditMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = isVisible, onBack = onDismiss)
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val focusRequester = remember { FocusRequester() }
    val sheetShape = remember { RoundedCornerShape(AuroraRadii.folder) }
    val scrimAlphaState = transition.animateFloat(
        transitionSpec = {
            when {
                reduceMotion -> snap()
                targetState == EnterExitState.Visible -> AuroraMotion.sheetSpring()
                else -> AuroraMotion.exitTween(140)
            }
        },
        label = "quickCustomizeScrimAlpha",
    ) { state ->
        if (state == EnterExitState.Visible) 0.54f else 0f
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val a = scrimAlphaState.value.coerceIn(0f, 1f)
                if (a > 0.001f) {
                    drawRect(Color.Black.copy(alpha = a))
                }
            }
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (isVisible && (ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyUp) onDismiss()
                    true
                } else {
                    false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    enabled = isVisible,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
            modifier = Modifier
                .animateEnterExit(
                    enter = if (reduceMotion) {
                        EnterTransition.None
                    } else {
                        slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { it }
                    },
                    exit = if (reduceMotion) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(animationSpec = AuroraMotion.exitTween(140)) { it }
                    },
                )
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(sheetShape)
                .background(palette.surface.copy(alpha = 1f))
                .border(
                    width = 1.dp,
                    color = palette.outline.copy(alpha = if (palette.isDark) 0.48f else 0.38f),
                    shape = sheetShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 2.dp, bottom = 2.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(palette.outline.copy(alpha = 0.55f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.home_wallpaper_sheet_title),
                    style = AuroraTypography.titleMedium,
                    color = palette.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    enabled = isVisible,
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .auroraFocusRing(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = palette.onSurfaceSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            HomeQuickCustomizeActionRow(
                icon = Icons.Outlined.Wallpaper,
                label = stringResource(R.string.home_quick_wallpapers),
                enabled = isVisible,
                onClick = onOpenWallpapers,
            )
            HomeQuickCustomizeActionRow(
                icon = Icons.Outlined.Widgets,
                label = stringResource(R.string.home_quick_widgets),
                enabled = isVisible,
                onClick = onAddWidgets,
            )
            HomeQuickCustomizeActionRow(
                icon = Icons.Outlined.Edit,
                label = stringResource(R.string.home_quick_edit_layout),
                enabled = isVisible,
                onClick = onEnterEditMode,
            )
            HomeQuickCustomizeActionRow(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.home_quick_settings),
                enabled = isVisible,
                onClick = onOpenSettings,
            )

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun HomeQuickCustomizeActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val rowShape = remember { RoundedCornerShape(AuroraRadii.input) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(rowShape)
            .background(palette.surfaceVariant)
            .border(0.75.dp, palette.outline.copy(alpha = 0.25f), rowShape)
            .auroraFocusRing(rowShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AuroraSpacing.sm, vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(SquircleShape.Default)
                .background(palette.surface),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            style = AuroraTypography.bodyLarge,
            color = palette.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.onSurfaceSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedVisibilityScope.HomeQuickWallpaperSheet(
    isVisible: Boolean,
    settings: LauncherSettings,
    systemWallpaperPreview: SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(),
    onApplyStylePreset: (LauncherStylePreset, String) -> Unit,
    onSelectWallpaperStyle: (WallpaperStyle) -> Unit,
    onOpenSystemWallpaperPicker: (() -> Unit)? = null,
    onOpenLiveWallpaperPicker: (() -> Unit)? = null,
    onSelectHomeLayoutStyle: (HomeLayoutStyle) -> Unit,
    onSelectIconVisualStyle: (IconVisualStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = isVisible, onBack = onDismiss)
    val context = LocalContext.current
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val focusRequester = remember { FocusRequester() }
    val galleryState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val sheetShape = remember { RoundedCornerShape(AuroraRadii.folder) }
    val buttonShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val chooserTitle = stringResource(R.string.wallpaper_chooser_title)
    val galleryItems = remember { WallpaperStyle.curatedPresets + WallpaperStyle.SYSTEM_WALLPAPER }
    val activeIconStyle = settings.effectiveIconVisualStyle()
    val activeStylePreset = settings.matchingStylePreset()
    val scrimAlphaState = transition.animateFloat(
        transitionSpec = {
            when {
                reduceMotion -> snap()
                targetState == EnterExitState.Visible -> AuroraMotion.sheetSpring()
                else -> AuroraMotion.exitTween(140)
            }
        },
        label = "quickWallpaperScrimAlpha",
    ) { state ->
        if (state == EnterExitState.Visible) 0.40f else 0f
    }

    LaunchedEffect(isVisible) {
        if (!isVisible) return@LaunchedEffect
        runCatching { focusRequester.requestFocus() }
        val activeIdx = galleryItems.indexOf(settings.wallpaperStyle)
        if (activeIdx >= 0) {
            galleryState.scrollToItem(activeIdx)
        }
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val a = scrimAlphaState.value.coerceIn(0f, 1f)
                if (a > 0.001f) {
                    drawRect(Color.Black.copy(alpha = a))
                }
            }
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (isVisible && (ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                    if (ev.type == KeyEventType.KeyUp) onDismiss()
                    true
                } else {
                    false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    enabled = isVisible,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
            modifier = Modifier
                .animateEnterExit(
                    enter = if (reduceMotion) {
                        EnterTransition.None
                    } else {
                        slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { it }
                    },
                    exit = if (reduceMotion) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(animationSpec = AuroraMotion.exitTween(140)) { it }
                    },
                )
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(sheetShape)
                .background(palette.surface.copy(alpha = 1f))
                .border(
                    width = 1.dp,
                    color = palette.outline.copy(alpha = if (palette.isDark) 0.48f else 0.38f),
                    shape = sheetShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 2.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(palette.outline.copy(alpha = 0.55f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.wallpaper_sheet_title),
                    style = AuroraTypography.titleMedium,
                    color = palette.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(AuroraSpacing.sm))
                Button(
                    enabled = isVisible,
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    shape = buttonShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .auroraFocusRing(buttonShape),
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = AuroraTypography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.style_presets_title),
                    style = AuroraTypography.labelLarge,
                    color = palette.onSurface,
                )
                Text(
                    text = stringResource(R.string.style_presets_subtitle),
                    style = AuroraTypography.bodySmall,
                    color = palette.onSurfaceSecondary,
                )
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = LauncherStylePreset.entries,
                    key = { it.name },
                ) { preset ->
                    val presetLabel = stringResource(homeStylePresetLabelRes(preset))
                    val appliedNotice = stringResource(R.string.style_preset_applied_notice, presetLabel)
                    QuickStylePresetChip(
                        label = presetLabel,
                        swatchColors = homeStylePresetSwatchColors(preset),
                        isLightSwatch = preset == LauncherStylePreset.DAYLIGHT_SILK,
                        selected = activeStylePreset == preset,
                        enabled = isVisible,
                        onClick = {
                            onApplyStylePreset(preset, appliedNotice)
                            val wpIdx = galleryItems.indexOf(homeStylePresetWallpaper(preset))
                            if (wpIdx >= 0) {
                                scope.launch { galleryState.animateScrollToItem(wpIdx) }
                            }
                        },
                    )
                }
            }

            LazyRow(
                state = galleryState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = WallpaperStyle.curatedPresets,
                    key = { it.name },
                ) { style ->
                    QuickWallpaperPreviewCard(
                        label = stringResource(wallpaperStyleLabelRes(style)),
                        toneTag = stringResource(
                            if (style.isLightBackdrop) {
                                R.string.settings_wallpaper_light_tag
                            } else {
                                R.string.settings_wallpaper_dark_tag
                            },
                        ),
                        selected = settings.wallpaperStyle == style,
                        enabled = isVisible,
                        onClick = { onSelectWallpaperStyle(style) },
                    ) {
                        ProceduralWallpaperCanvas(
                            style = style,
                            customWallpaperPath = null,
                            potatoMode = settings.potatoModeEnabled,
                            dimAlpha = settings.wallpaperDimAlpha,
                            maxDecodeDimension = 360,
                            thumbnailMode = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                item(key = WallpaperStyle.SYSTEM_WALLPAPER.name) {
                    val hasExtractedColors = systemWallpaperPreview.primaryColorArgb != null
                    val previewColors = remember(systemWallpaperPreview, palette) {
                        val primary = systemWallpaperPreview.primaryColorArgb
                        if (primary != null) {
                            val c1 = Color(primary)
                            val c2 = systemWallpaperPreview.secondaryColorArgb?.let { Color(it) }
                                ?: lerp(c1, palette.surface, 0.32f)
                            val c3 = systemWallpaperPreview.tertiaryColorArgb?.let { Color(it) }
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
                    val liveBadgeLabel = if (systemWallpaperPreview.isLiveWallpaper) {
                        systemWallpaperPreview.liveWallpaperLabel?.trim()?.takeIf { it.isNotEmpty() }
                            ?: stringResource(R.string.wallpaper_live_badge)
                    } else {
                        null
                    }
                    QuickWallpaperPreviewCard(
                        label = stringResource(R.string.settings_wallpaper_system),
                        toneTag = liveBadgeLabel,
                        selected = settings.wallpaperStyle == WallpaperStyle.SYSTEM_WALLPAPER,
                        enabled = isVisible,
                        onClick = { onSelectWallpaperStyle(WallpaperStyle.SYSTEM_WALLPAPER) },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(colors = previewColors)),
                        ) {
                            if (hasExtractedColors) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(palette.iconLabelScrim.copy(alpha = 0.72f)),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Wallpaper,
                                        contentDescription = null,
                                        tint = palette.iconLabelText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Wallpaper,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    enabled = isVisible,
                    onClick = {
                        onSelectWallpaperStyle(WallpaperStyle.SYSTEM_WALLPAPER)
                        if (onOpenSystemWallpaperPicker != null) {
                            onOpenSystemWallpaperPicker()
                        } else {
                            tryStartHomeUtilityIntent(
                                context,
                                Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), chooserTitle),
                            )
                        }
                    },
                    shape = buttonShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                        .auroraFocusRing(buttonShape),
                ) {
                    Text(
                        text = stringResource(R.string.home_wallpaper_system_picker_cta),
                        style = AuroraTypography.labelMedium,
                        color = palette.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    enabled = isVisible,
                    onClick = {
                        onSelectWallpaperStyle(WallpaperStyle.SYSTEM_WALLPAPER)
                        if (onOpenLiveWallpaperPicker != null) {
                            onOpenLiveWallpaperPicker()
                        } else {
                            val openedLive = tryStartHomeUtilityIntent(
                                context,
                                Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER),
                            )
                            if (!openedLive) {
                                tryStartHomeUtilityIntent(
                                    context,
                                    Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), chooserTitle),
                                )
                            }
                        }
                    },
                    shape = buttonShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                        .auroraFocusRing(buttonShape),
                ) {
                    Text(
                        text = stringResource(R.string.home_wallpaper_live_picker_cta),
                        style = AuroraTypography.labelMedium,
                        color = palette.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_home_layout_title),
                style = AuroraTypography.labelLarge,
                color = palette.onSurfaceSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
            ) {
                listOf(
                    HomeLayoutStyle.CLASSIC_GRID to R.string.settings_home_layout_classic,
                    HomeLayoutStyle.THUMB_REACH to R.string.settings_home_layout_thumb_reach,
                    HomeLayoutStyle.FOCUS_LIST to R.string.settings_home_layout_focus_list,
                ).forEach { (layoutOption, resId) ->
                    QuickStyleChip(
                        label = stringResource(resId),
                        selected = settings.homeLayoutStyle == layoutOption,
                        enabled = isVisible,
                        onClick = { onSelectHomeLayoutStyle(layoutOption) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_icon_style_title),
                style = AuroraTypography.labelLarge,
                color = palette.onSurfaceSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
            ) {
                listOf(
                    IconVisualStyle.ORIGINAL to R.string.settings_icon_style_original,
                    IconVisualStyle.MONOCHROME to R.string.settings_icon_style_monochrome,
                    IconVisualStyle.LIQUID_GLASS to R.string.settings_icon_style_liquid_glass,
                ).forEach { (visualOption, resId) ->
                    QuickStyleChip(
                        label = stringResource(resId),
                        selected = activeIconStyle == visualOption,
                        enabled = isVisible,
                        onClick = { onSelectIconVisualStyle(visualOption) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun QuickWallpaperPreviewCard(
    label: String,
    toneTag: String?,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    previewContent: @Composable () -> Unit,
) {
    val palette = AuroraTheme.palette
    val cardShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val tagShape = remember { RoundedCornerShape(5.dp) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(96.dp)
            .clip(cardShape)
            .auroraFocusRing(cardShape)
            .selectable(
                selected = selected,
                enabled = enabled,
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
                        .padding(4.dp)
                        .clip(tagShape)
                        .background(palette.iconLabelScrim)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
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
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .border(1.dp, palette.onAccent, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }

        Text(
            text = label,
            style = AuroraTypography.labelSmall,
            color = if (selected) palette.accent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun QuickStyleChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val chipShape = remember { RoundedCornerShape(AuroraRadii.input) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
            .clip(chipShape)
            .background(if (selected) palette.accent else palette.surfaceVariant)
            .border(
                width = if (selected) 0.dp else 0.75.dp,
                color = if (selected) Color.Transparent else palette.outline.copy(alpha = 0.25f),
                shape = chipShape,
            )
            .auroraFocusRing(chipShape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = AuroraTypography.labelLarge,
            color = if (selected) palette.onAccent else palette.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun homeStylePresetLabelRes(preset: LauncherStylePreset): Int = when (preset) {
    LauncherStylePreset.AURORA_FLAGSHIP -> R.string.style_preset_aurora_flagship
    LauncherStylePreset.SOLAR_THUMB -> R.string.style_preset_solar_thumb
    LauncherStylePreset.CALM_FOCUS -> R.string.style_preset_calm_focus
    LauncherStylePreset.DAYLIGHT_SILK -> R.string.style_preset_daylight_silk
    LauncherStylePreset.OBSIDIAN_MINIMAL -> R.string.style_preset_obsidian_minimal
}

private fun homeStylePresetWallpaper(preset: LauncherStylePreset): WallpaperStyle = when (preset) {
    LauncherStylePreset.AURORA_FLAGSHIP -> WallpaperStyle.BOREALIS_TWILIGHT
    LauncherStylePreset.SOLAR_THUMB -> WallpaperStyle.SOLAR_FLARE
    LauncherStylePreset.CALM_FOCUS -> WallpaperStyle.AURA_FLOW
    LauncherStylePreset.DAYLIGHT_SILK -> WallpaperStyle.PASTEL_SILK
    LauncherStylePreset.OBSIDIAN_MINIMAL -> WallpaperStyle.MIDNIGHT_AURORA
}

private fun homeStylePresetSwatchColors(preset: LauncherStylePreset): Pair<Color, Color> = when (preset) {
    LauncherStylePreset.AURORA_FLAGSHIP -> Color(0xFF0C2E4C) to Color(0xFF1AD6E8)
    LauncherStylePreset.SOLAR_THUMB -> Color(0xFF4D163C) to Color(0xFFFFB347)
    LauncherStylePreset.CALM_FOCUS -> Color(0xFF3B1A6E) to Color(0xFFD09BFF)
    LauncherStylePreset.DAYLIGHT_SILK -> Color(0xFFBAE6FD) to Color(0xFFFBCFE8)
    LauncherStylePreset.OBSIDIAN_MINIMAL -> Color(0xFF060E20) to Color(0xFF2DD4BF)
}

@Composable
private fun QuickStylePresetChip(
    label: String,
    swatchColors: Pair<Color, Color>,
    isLightSwatch: Boolean,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val chipShape = remember { RoundedCornerShape(AuroraRadii.input) }
    val swatchBrush = remember(swatchColors) {
        Brush.linearGradient(
            0f to swatchColors.first,
            0.46f to swatchColors.first,
            0.54f to swatchColors.second,
            1f to swatchColors.second,
        )
    }
    val containerColor = if (selected) {
        palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
    } else {
        palette.surfaceVariant
    }
    val borderColor = if (selected) {
        palette.accent
    } else {
        palette.outline.copy(alpha = 0.28f)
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
                width = if (selected) 1.5.dp else 0.75.dp,
                color = borderColor,
                shape = chipShape,
            )
            .auroraFocusRing(chipShape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(swatchBrush)
                .border(1.dp, swatchBorderColor, CircleShape),
        )
        Text(
            text = label,
            style = AuroraTypography.labelLarge,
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
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

internal fun resolveEditJiggleAngleState(
    isEditMode: Boolean,
    jiggleActive: Boolean,
    activeAnimState: State<Float>,
    pausedZeroState: State<Float>,
): State<Float>? = when {
    !isEditMode -> null
    jiggleActive -> activeAnimState
    else -> pausedZeroState
}

internal fun resolveActualDockRankForVisualSlot(
    visibleDockItems: List<WorkspaceItem>,
    allDockItems: List<WorkspaceItem>,
    visualSlotIndex: Int,
): Int {
    val safeVisualIndex = visualSlotIndex.coerceAtLeast(0)
    val sortedAll = allDockItems.sortedBy { GridOccupancyEngine.dockRank(it) }
    val targetVisible = visibleDockItems.getOrNull(safeVisualIndex)
    if (targetVisible != null) {
        val actualIndex = sortedAll.indexOfFirst { it.id == targetVisible.id }
        if (actualIndex >= 0) {
            return actualIndex
        }
    }
    val visibleIds = visibleDockItems.map { it.id }.toSet()
    val hiddenIndices = sortedAll.indices.filter { sortedAll[it].id !in visibleIds }
    val emptySlotOffset = (safeVisualIndex - visibleDockItems.size).coerceAtLeast(0)
    if (emptySlotOffset < hiddenIndices.size) {
        return hiddenIndices[emptySlotOffset]
    }
    return sortedAll.size + (emptySlotOffset - hiddenIndices.size)
}

private fun filterVisibleDockItems(
    dockItems: List<WorkspaceItem>,
    catalogByKey: Map<ComponentKey, AppEntry>,
): List<WorkspaceItem> {
    val catalogLoaded = catalogByKey.isNotEmpty()
    return dockItems.filter { item ->
        when (item) {
            is WorkspaceItem.App -> {
                val entry = catalogByKey[item.component]
                if (catalogLoaded) {
                    entry != null && !entry.isHidden
                } else {
                    entry?.isHidden != true
                }
            }
            else -> true
        }
    }
}
