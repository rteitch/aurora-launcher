package app.aurora.launcher.feature.controlpanel

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.GlassSurface
import app.aurora.launcher.core.designsystem.R
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.designsystem.auroraSliderColors
import app.aurora.launcher.core.model.GlassTier
import app.aurora.launcher.core.model.ViewportClassifier
import app.aurora.launcher.core.platform.ControlPanelGateway
import app.aurora.launcher.core.platform.ControlPanelSnapshot
import app.aurora.launcher.core.platform.IconCacheAndLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.math.roundToInt

internal data class ControlPanelLayoutMetrics(
    val isCompactLandscape: Boolean,
    val maxWidthDp: Int,
    val tileColumns: Int,
    val outerPaddingDp: Int,
    val contentPaddingDp: Int,
    val sectionSpacingDp: Int,
    val tileMinHeightDp: Int,
)

internal fun computeControlPanelLayoutMetrics(
    screenWidthDp: Int,
    screenHeightDp: Int,
): ControlPanelLayoutMetrics {
    val isCompactLandscape = ViewportClassifier.isLandscapeCompactHeight(screenWidthDp, screenHeightDp)
    val useThreeColumns = isCompactLandscape || screenWidthDp >= 720
    return ControlPanelLayoutMetrics(
        isCompactLandscape = isCompactLandscape,
        maxWidthDp = 520,
        tileColumns = if (useThreeColumns) 3 else 2,
        outerPaddingDp = if (isCompactLandscape) 8 else 16,
        contentPaddingDp = if (isCompactLandscape) 16 else 24,
        sectionSpacingDp = if (isCompactLandscape) 10 else 16,
        tileMinHeightDp = if (isCompactLandscape) 52 else 64,
    )
}

internal fun computeVolumePercent(volume: Int, maxVolume: Int): Int {
    val safeMax = maxVolume.coerceAtLeast(1)
    return ((volume.coerceIn(0, safeMax).toFloat() / safeMax) * 100f).roundToInt().coerceIn(0, 100)
}

internal fun computeBrightnessPercent(brightness: Int): Int {
    return (((brightness.coerceIn(10, 255) - 10).toFloat() / 245f) * 100f).roundToInt().coerceIn(0, 100)
}

internal fun computeBrightnessFractionPercent(fraction: Float): Int {
    val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
    return (safeFraction * 100f).roundToInt().coerceIn(0, 100)
}

internal fun computeBatteryPercent(level: Int, scale: Int): Int? {
    if (level < 0 || scale <= 0) return null
    return ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
}

internal fun shouldDismissControlPanelSwipeUp(
    dragOffsetPx: Float,
    thresholdPx: Float,
): Boolean = dragOffsetPx <= -thresholdPx

private fun readControlPanelBatteryPercent(context: Context): Int? = runCatching {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return@runCatching null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    computeBatteryPercent(level, scale)
}.getOrNull()

private data class ControlTileSpec(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val isToggle: Boolean = false,
    val onClick: () -> Unit,
)

@HiltViewModel
class ControlPanelViewModel @Inject constructor(
    private val gateway: ControlPanelGateway,
    val iconLoader: IconCacheAndLoader = IconCacheAndLoader(),
    private val dispatchers: AuroraDispatchers = AuroraDispatchers(),
) : ViewModel() {
    private data class VolumeRequest(
        val volume: Int,
        val onCommitted: (() -> Unit)? = null,
    )

    private sealed interface BrightnessRequest {
        val onCommitted: (() -> Unit)?

        data class Normalized(
            val value: Int,
            override val onCommitted: (() -> Unit)? = null,
        ) : BrightnessRequest

        data class Fraction(
            val fraction: Float,
            override val onCommitted: (() -> Unit)? = null,
        ) : BrightnessRequest
    }

    val state: StateFlow<ControlPanelSnapshot> = gateway.state
    private val isTrimmingCache = AtomicBoolean(false)
    private var refreshJob: Job? = null
    private val pendingVolumeChannel = Channel<VolumeRequest>(Channel.CONFLATED)
    private val pendingBrightnessChannel = Channel<BrightnessRequest>(Channel.CONFLATED)

    init {
        viewModelScope.launch {
            for (req in pendingVolumeChannel) {
                withContext(dispatchers.io) {
                    gateway.setMediaVolume(req.volume)
                }
                req.onCommitted?.invoke()
            }
        }
        viewModelScope.launch {
            for (req in pendingBrightnessChannel) {
                withContext(dispatchers.io) {
                    when (req) {
                        is BrightnessRequest.Normalized -> gateway.setScreenBrightness(req.value)
                        is BrightnessRequest.Fraction -> gateway.setScreenBrightnessFraction(req.fraction)
                    }
                }
                req.onCommitted?.invoke()
            }
        }
    }

    fun trimIconCacheAsync(onComplete: () -> Unit) {
        if (!isTrimmingCache.compareAndSet(false, true)) return
        viewModelScope.launch(dispatchers.default) {
            try {
                // Trim least-recently-used half of memory cache without nuking active Home icons.
                iconLoader.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
                withContext(dispatchers.main) {
                    onComplete()
                }
            } finally {
                isTrimmingCache.set(false)
            }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(dispatchers.io) {
            gateway.refreshSnapshot()
        }
    }

    fun toggleTorch(onFailure: (() -> Unit)? = null) {
        viewModelScope.launch {
            val result = withContext(dispatchers.io) {
                gateway.toggleTorch()
            }
            if (result is SystemResult.Failure) {
                onFailure?.invoke()
            }
        }
    }

    fun setAdaptiveBrightness(
        enabled: Boolean,
        onFailure: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val result = withContext(dispatchers.io) {
                gateway.setAdaptiveBrightnessEnabled(enabled)
            }
            if (result is SystemResult.Failure) {
                onFailure?.invoke(result.reason)
            }
        }
    }

    fun setVolume(volume: Int) {
        val maxVol = state.value.maxMediaVolume.coerceAtLeast(1)
        pendingVolumeChannel.trySend(VolumeRequest(volume = volume.coerceIn(0, maxVol)))
    }

    fun commitVolume(volume: Int, onCommitted: () -> Unit) {
        val maxVol = state.value.maxMediaVolume.coerceAtLeast(1)
        pendingVolumeChannel.trySend(
            VolumeRequest(
                volume = volume.coerceIn(0, maxVol),
                onCommitted = onCommitted,
            ),
        )
    }

    fun setBrightness(value: Int) {
        pendingBrightnessChannel.trySend(
            BrightnessRequest.Normalized(value = value.coerceIn(10, 255)),
        )
    }

    fun setBrightnessFraction(fraction: Float) {
        val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0.5f
        pendingBrightnessChannel.trySend(
            BrightnessRequest.Fraction(fraction = safeFraction),
        )
    }

    fun commitBrightnessFraction(fraction: Float, onCommitted: () -> Unit) {
        val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0.5f
        pendingBrightnessChannel.trySend(
            BrightnessRequest.Fraction(
                fraction = safeFraction,
                onCommitted = onCommitted,
            ),
        )
    }

    fun requestBrightnessPermission() = gateway.openWriteSettingsPermission()
    fun openInternet() = gateway.openInternetPanel()
    fun openBluetooth() = gateway.openBluetoothSettings()
    fun openDisplay() = gateway.openDisplaySettings()
    fun openSoundDnd() = gateway.openSoundAndDndSettings()
    fun mediaPrev() = gateway.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    fun mediaPlayPause() = gateway.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun mediaNext() = gateway.dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
}

@Composable
fun ControlPanelOverlay(
    visible: Boolean,
    glassTier: GlassTier,
    onDismiss: () -> Unit,
    onOpenLauncherSettings: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    viewModel: ControlPanelViewModel? = null,
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        ControlPanelOverlayContent(
            isVisible = visible,
            glassTier = glassTier,
            onDismiss = onDismiss,
            onOpenLauncherSettings = onOpenLauncherSettings,
            onShowMessage = onShowMessage,
            viewModel = viewModel ?: hiltViewModel(),
        )
    }
}

@Composable
private fun AnimatedVisibilityScope.ControlPanelOverlayContent(
    isVisible: Boolean,
    glassTier: GlassTier,
    onDismiss: () -> Unit,
    onOpenLauncherSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: ControlPanelViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val configuration = LocalConfiguration.current
    val layoutMetrics = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        computeControlPanelLayoutMetrics(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
    }
    val ramBoostCleanMsg = stringResource(R.string.control_ram_boost_clean)
    val adaptiveFailedMsg = stringResource(R.string.control_adaptive_brightness_failed)
    val mediaToggleHint = stringResource(R.string.control_media_toggle_hint)
    val torchUnavailableMsg = stringResource(R.string.control_panel_torch_unavailable)
    val swipeUpCd = stringResource(R.string.control_swipe_up_dismiss_cd)
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val focusRequester = remember { FocusRequester() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val dragOffsetY = remember { Animatable(0f) }
    val dismissUpThresholdPx = with(density) { 64.dp.toPx() }
    var dragVolume by remember { mutableStateOf<Float?>(null) }
    var volumeDragSeq by remember { mutableIntStateOf(0) }
    var dragBrightnessFraction by remember { mutableStateOf<Float?>(null) }
    var brightnessDragSeq by remember { mutableIntStateOf(0) }
    var statusTimeText by remember { mutableStateOf("") }
    var batteryPercent by remember { mutableStateOf<Int?>(null) }

    val refreshLiveStatus: suspend () -> Unit = {
        val (formattedTime, pct) = withContext(Dispatchers.IO) {
            val timeText = runCatching {
                DateFormat.getTimeFormat(context).format(Date())
            }.getOrDefault("")
            val battery = readControlPanelBatteryPercent(context)
            timeText to battery
        }
        statusTimeText = formattedTime
        batteryPercent = pct
    }

    LaunchedEffect(Unit) {
        dragOffsetY.snapTo(0f)
        viewModel.refresh()
        runCatching { focusRequester.requestFocus() }
        while (true) {
            refreshLiveStatus()
            delay(15_000L)
        }
    }

    DisposableEffect(lifecycleOwner) {
        var skipInitialResume = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipInitialResume) {
                    skipInitialResume = false
                } else {
                    viewModel.refresh()
                    scope.launch { refreshLiveStatus() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = isVisible, onBack = onDismiss)

    val opensSettingsHint = stringResource(R.string.control_tile_opens_settings_hint)

        val tiles = listOf(
            ControlTileSpec(
                icon = Icons.Outlined.Wifi,
                label = stringResource(R.string.control_internet),
                subtitle = opensSettingsHint,
                onClick = {
                    viewModel.openInternet()
                    onDismiss()
                },
            ),
            ControlTileSpec(
                icon = Icons.Outlined.Bluetooth,
                label = stringResource(R.string.control_bluetooth),
                subtitle = opensSettingsHint,
                onClick = {
                    viewModel.openBluetooth()
                    onDismiss()
                },
            ),
            ControlTileSpec(
                icon = if (state.isTorchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                label = if (state.isTorchAvailable) {
                    stringResource(R.string.control_torch)
                } else {
                    stringResource(R.string.control_torch_unavailable)
                },
                active = state.isTorchOn,
                enabled = state.isTorchAvailable,
                isToggle = state.isTorchAvailable,
                onClick = {
                    viewModel.toggleTorch(
                        onFailure = { onShowMessage(torchUnavailableMsg) },
                    )
                },
            ),
            ControlTileSpec(
                icon = Icons.Outlined.CleaningServices,
                label = stringResource(R.string.control_ram_boost),
                onClick = {
                    viewModel.trimIconCacheAsync {
                        onShowMessage(ramBoostCleanMsg)
                    }
                },
            ),
            ControlTileSpec(
                icon = Icons.Outlined.DoNotDisturbOn,
                label = stringResource(R.string.control_dnd),
                subtitle = opensSettingsHint,
                onClick = {
                    viewModel.openSoundDnd()
                    onDismiss()
                },
            ),
            ControlTileSpec(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.control_launcher_settings),
                onClick = {
                    onDismiss()
                    onOpenLauncherSettings()
                },
            ),
        )

        val swipeUpNestedScroll = remember(dismissUpThresholdPx, reduceMotion) {
            object : NestedScrollConnection {
                private var nestedDragY = 0f

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && nestedDragY < 0f && available.y > 0f) {
                        val next = (nestedDragY + available.y).coerceAtMost(0f)
                        val consumedY = next - nestedDragY
                        nestedDragY = next
                        scope.launch { dragOffsetY.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source == NestedScrollSource.UserInput && available.y < 0f) {
                        val next = (nestedDragY + available.y).coerceAtMost(0f)
                        nestedDragY = next
                        scope.launch { dragOffsetY.snapTo(next) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (nestedDragY < 0f) {
                        val finalDrag = nestedDragY
                        nestedDragY = 0f
                        if (shouldDismissControlPanelSwipeUp(finalDrag, dismissUpThresholdPx)) {
                            latestOnDismiss()
                        } else if (reduceMotion) {
                            dragOffsetY.snapTo(0f)
                        } else {
                            dragOffsetY.animateTo(0f, AuroraMotion.sheetSpring())
                        }
                        return Velocity(0f, available.y)
                    }
                    return Velocity.Zero
                }
            }
        }

        val scrimAlphaState = transition.animateFloat(
            transitionSpec = {
                when {
                    reduceMotion -> tween(80)
                    targetState == EnterExitState.Visible -> AuroraMotion.sheetSpring()
                    else -> AuroraMotion.exitTween(140)
                }
            },
            label = "controlPanelScrimAlpha",
        ) { enterExitState ->
            if (enterExitState == EnterExitState.Visible) 0.58f else 0f
        }

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = scrimAlphaState.value.coerceIn(0f, 1f)
                    if (a > 0.001f) {
                        drawRect(Color.Black.copy(alpha = a))
                    }
                }
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if ((ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) && ev.key == Key.Escape) {
                        if (ev.type == KeyEventType.KeyUp) {
                            onDismiss()
                        }
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    enabled = isVisible,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(layoutMetrics.outerPaddingDp.dp),
        ) {
            GlassSurface(
                tier = glassTier,
                cornerRadius = AuroraRadii.folder,
                modifier = Modifier
                    .animateEnterExit(
                        enter = if (reduceMotion) {
                            fadeIn(tween(80))
                        } else {
                            slideInVertically(animationSpec = AuroraMotion.sheetSpring()) { -it } +
                                scaleIn(
                                    initialScale = 0.97f,
                                    animationSpec = AuroraMotion.sheetSpring(),
                                )
                        },
                        exit = if (reduceMotion) {
                            fadeOut(tween(80))
                        } else {
                            slideOutVertically(animationSpec = AuroraMotion.exitTween(140)) { -it } +
                                fadeOut(animationSpec = AuroraMotion.exitTween(120))
                        },
                    )
                    .widthIn(max = layoutMetrics.maxWidthDp.dp)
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
                        .nestedScroll(swipeUpNestedScroll),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = layoutMetrics.contentPaddingDp.dp,
                                end = layoutMetrics.contentPaddingDp.dp,
                                top = layoutMetrics.contentPaddingDp.dp,
                                bottom = AuroraSpacing.sm,
                            ),
                        verticalArrangement = Arrangement.spacedBy(layoutMetrics.sectionSpacingDp.dp),
                    ) {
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
                                    text = stringResource(R.string.control_panel_title),
                                    style = AuroraTypography.titleLarge,
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (statusTimeText.isNotEmpty() || batteryPercent != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                    ) {
                                        if (statusTimeText.isNotEmpty()) {
                                            Text(
                                                text = statusTimeText,
                                                style = AuroraTypography.labelMedium,
                                                color = palette.onSurfaceSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val pct = batteryPercent
                                        if (pct != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(palette.surfaceVariant)
                                                    .border(
                                                        width = 0.75.dp,
                                                        color = palette.outline.copy(alpha = 0.85f),
                                                        shape = CircleShape,
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(width = 14.dp, height = 8.dp)
                                                        .border(
                                                            width = 1.dp,
                                                            color = palette.onSurfaceSecondary,
                                                            shape = RoundedCornerShape(2.dp),
                                                        )
                                                        .padding(1.5.dp),
                                                ) {
                                                    val fillFraction = if (pct <= 0) 0f else (pct.coerceIn(0, 100) / 100f)
                                                    if (fillFraction > 0f) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxHeight()
                                                                .fillMaxWidth(fillFraction)
                                                                .clip(RoundedCornerShape(1.dp))
                                                                .background(if (pct <= 15) palette.error else palette.accent),
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "$pct%",
                                                    style = AuroraTypography.labelSmall,
                                                    color = palette.onSurface,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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

                    val tileRows = tiles.chunked(layoutMetrics.tileColumns)
                    tileRows.forEach { rowTiles ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            rowTiles.forEach { tile ->
                                ControlTileButton(
                                    icon = tile.icon,
                                    label = tile.label,
                                    subtitle = tile.subtitle,
                                    active = tile.active,
                                    enabled = tile.enabled,
                                    isToggle = tile.isToggle,
                                    minHeight = layoutMetrics.tileMinHeightDp.dp,
                                    compactPadding = layoutMetrics.tileColumns >= 3,
                                    onClick = tile.onClick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat((layoutMetrics.tileColumns - rowTiles.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AuroraRadii.card))
                            .background(palette.surfaceVariant)
                            .border(0.75.dp, palette.outline, RoundedCornerShape(AuroraRadii.card))
                            .padding(vertical = AuroraSpacing.xs),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            IconButton(
                                onClick = { viewModel.mediaPrev() },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipPrevious,
                                    contentDescription = stringResource(R.string.control_media_prev),
                                    tint = palette.onSurface,
                                )
                            }
                            IconButton(
                                onClick = { viewModel.mediaPlayPause() },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = mediaToggleHint,
                                    tint = palette.accent,
                                )
                            }
                            IconButton(
                                onClick = { viewModel.mediaNext() },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AuroraSpacing.minTouchTarget,
                                        minHeight = AuroraSpacing.minTouchTarget,
                                    )
                                    .auroraFocusRing(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = stringResource(R.string.control_media_next),
                                    tint = palette.onSurface,
                                )
                            }
                        }
                        Text(
                            text = mediaToggleHint,
                            style = AuroraTypography.labelSmall,
                            color = palette.onSurfaceSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }

                    val sliderColors = auroraSliderColors(palette)

                    Column {
                        val maxVolInt = state.maxMediaVolume.coerceAtLeast(1)
                        val maxVol = maxVolInt.toFloat()
                        val displayedVolume = (dragVolume ?: state.mediaVolume.toFloat()).coerceIn(0f, maxVol)
                        val volumePercent = computeVolumePercent(displayedVolume.roundToInt(), maxVolInt)
                        val volumeLabel = stringResource(R.string.control_volume_label)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = null,
                                tint = palette.onSurfaceSecondary,
                            )
                            Text(
                                text = volumeLabel,
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$volumePercent%",
                                style = AuroraTypography.labelMedium,
                                color = palette.onSurfaceSecondary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Slider(
                            value = displayedVolume,
                            onValueChange = { next ->
                                dragVolume = next
                                volumeDragSeq++
                                val rounded = next.roundToInt().coerceIn(0, maxVolInt)
                                if (rounded != state.mediaVolume) {
                                    viewModel.setVolume(rounded)
                                }
                            },
                            onValueChangeFinished = {
                                val target = dragVolume?.roundToInt()?.coerceIn(0, maxVolInt)
                                if (target != null) {
                                    val seq = volumeDragSeq
                                    viewModel.commitVolume(target) {
                                        if (volumeDragSeq == seq) {
                                            dragVolume = null
                                        }
                                    }
                                }
                            },
                            valueRange = 0f..maxVol,
                            colors = sliderColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = volumeLabel
                                    stateDescription = "$volumePercent%"
                                }
                                .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                        )
                    }

                    val brightnessLabel = stringResource(R.string.control_brightness_label)
                    val adaptiveLabel = stringResource(R.string.control_panel_adaptive_brightness)
                    val adaptiveOnDesc = stringResource(R.string.control_panel_adaptive_brightness_on)
                    val adaptiveOffDesc = stringResource(R.string.control_panel_adaptive_brightness_off)
                    if (state.canWriteSettings) {
                        Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs)) {
                            val displayedBrightnessFraction =
                                (dragBrightnessFraction ?: state.brightnessFraction).coerceIn(0f, 1f)
                            val brightnessPercent = computeBrightnessFractionPercent(displayedBrightnessFraction)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BrightnessMedium,
                                    contentDescription = null,
                                    tint = palette.onSurfaceSecondary,
                                )
                                Text(
                                    text = brightnessLabel,
                                    style = AuroraTypography.bodyMedium,
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val adaptiveActive = state.isAdaptiveBrightness
                                val adaptiveChipShape = remember { RoundedCornerShape(AuroraRadii.input) }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(adaptiveChipShape)
                                        .background(
                                            if (adaptiveActive) {
                                                palette.accent
                                            } else {
                                                palette.surfaceVariant
                                            },
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (adaptiveActive) {
                                                palette.accent
                                            } else {
                                                palette.outline
                                            },
                                            shape = adaptiveChipShape,
                                        )
                                        .auroraFocusRing(adaptiveChipShape)
                                        .semantics {
                                            stateDescription = if (adaptiveActive) adaptiveOnDesc else adaptiveOffDesc
                                        }
                                        .toggleable(
                                            value = adaptiveActive,
                                            role = Role.Switch,
                                            onValueChange = { enabled ->
                                                brightnessDragSeq++
                                                dragBrightnessFraction = null
                                                viewModel.setAdaptiveBrightness(
                                                    enabled = enabled,
                                                    onFailure = { onShowMessage(adaptiveFailedMsg) },
                                                )
                                            },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.BrightnessAuto,
                                        contentDescription = null,
                                        tint = if (adaptiveActive) palette.onAccent else palette.onSurfaceSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = adaptiveLabel,
                                        style = AuroraTypography.labelSmall,
                                        color = if (adaptiveActive) palette.onAccent else palette.onSurface,
                                        fontWeight = if (adaptiveActive) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "$brightnessPercent%",
                                    style = AuroraTypography.labelMedium,
                                    color = palette.onSurfaceSecondary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Slider(
                                value = displayedBrightnessFraction,
                                onValueChange = { next ->
                                    val clamped = next.coerceIn(0f, 1f)
                                    dragBrightnessFraction = clamped
                                    brightnessDragSeq++
                                    viewModel.setBrightnessFraction(clamped)
                                },
                                onValueChangeFinished = {
                                    val target = dragBrightnessFraction
                                    if (target != null) {
                                        val seq = brightnessDragSeq
                                        viewModel.commitBrightnessFraction(target) {
                                            if (brightnessDragSeq == seq) {
                                                dragBrightnessFraction = null
                                            }
                                        }
                                    }
                                },
                                valueRange = 0f..1f,
                                colors = sliderColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentDescription = brightnessLabel
                                        stateDescription = "$brightnessPercent%"
                                    }
                                    .auroraFocusRing(RoundedCornerShape(AuroraRadii.input)),
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AuroraRadii.card))
                                .background(palette.surfaceVariant)
                                .border(
                                    width = 0.75.dp,
                                    color = palette.outline,
                                    shape = RoundedCornerShape(AuroraRadii.card),
                                )
                                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BrightnessMedium,
                                contentDescription = null,
                                tint = palette.onSurfaceSecondary,
                            )
                            Text(
                                text = brightnessLabel,
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val grantChipShape = remember { RoundedCornerShape(AuroraRadii.input) }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .clip(grantChipShape)
                                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f))
                                    .border(
                                        width = 1.dp,
                                        color = palette.accent.copy(alpha = 0.85f),
                                        shape = grantChipShape,
                                    )
                                    .auroraFocusRing(grantChipShape)
                                    .clickable(role = Role.Button) {
                                        viewModel.requestBrightnessPermission()
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.control_brightness_grant_short),
                                    style = AuroraTypography.labelMedium,
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                            .auroraFocusRing(RoundedCornerShape(AuroraRadii.input))
                            .semantics { contentDescription = swipeUpCd }
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .pointerInput(dismissUpThresholdPx, reduceMotion) {
                                var dragAccumulator = 0f
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        dragAccumulator = dragOffsetY.value
                                    },
                                    onVerticalDrag = { _, dragAmount ->
                                        dragAccumulator = (dragAccumulator + dragAmount).coerceAtMost(0f)
                                        scope.launch { dragOffsetY.snapTo(dragAccumulator) }
                                    },
                                    onDragEnd = {
                                        if (shouldDismissControlPanelSwipeUp(dragAccumulator, dismissUpThresholdPx)) {
                                            latestOnDismiss()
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
                            .padding(vertical = AuroraSpacing.xs),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(palette.outline.copy(alpha = if (palette.isDark) 0.55f else 0.45f)),
                        )
                    }
                }
            }
        }
}

@Composable
private fun ControlTileButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    isToggle: Boolean = false,
    minHeight: Dp = 64.dp,
    compactPadding: Boolean = false,
) {
    val palette = AuroraTheme.palette
    val shape = remember { RoundedCornerShape(AuroraRadii.card) }
    val bgColor = when {
        !enabled -> palette.surfaceVariant.copy(alpha = 0.55f)
        active -> palette.accent
        else -> palette.surfaceVariant
    }
    val fgColor = when {
        !enabled -> palette.onSurfaceSecondary
        active -> palette.onAccent
        else -> palette.onSurface
    }
    val subtitleColor = when {
        !enabled -> palette.onSurfaceSecondary
        active -> palette.onAccent.copy(alpha = 0.85f)
        else -> palette.onSurfaceSecondary
    }
    val borderColor = when {
        !enabled -> palette.outline.copy(alpha = 0.55f)
        active -> palette.accent
        else -> palette.outline
    }
    val interactionModifier = if (isToggle) {
        Modifier.toggleable(
            value = active,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { onClick() },
        )
    } else {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
        modifier = modifier
            .defaultMinSize(minHeight = minHeight.coerceAtLeast(AuroraSpacing.minTouchTarget))
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .auroraFocusRing(shape)
            .then(interactionModifier)
            .padding(
                horizontal = if (compactPadding) AuroraSpacing.sm else AuroraSpacing.md,
                vertical = AuroraSpacing.sm,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fgColor)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AuroraTypography.labelSmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = label,
            style = AuroraTypography.labelMedium,
            color = fgColor,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
