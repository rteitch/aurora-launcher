package app.aurora.launcher.feature.widgets

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import android.text.format.DateFormat as AndroidDateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.aurora.launcher.core.designsystem.AuroraMotion
import app.aurora.launcher.core.designsystem.AuroraRadii
import app.aurora.launcher.core.designsystem.AuroraSpacing
import app.aurora.launcher.core.designsystem.AuroraTheme
import app.aurora.launcher.core.designsystem.AuroraTypography
import app.aurora.launcher.core.designsystem.R as DesignR
import app.aurora.launcher.core.designsystem.SquircleShape
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.QuickNoteItem
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.rememberAppIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Non-snapshot holder so LayoutCoordinates updates never trigger recomposition.
private class WidgetPlainRef<T>(var value: T)

private val IosClockOrange = Color(0xFFFF9F0A)
private val IosClockOrangeLightText = Color(0xFFB85D00)
private val IosCalendarCoralDark = Color(0xFFFF453A)
private val IosCalendarCoralLight = Color(0xFFD92D20)
private val IosBatteryGreenDark = Color(0xFF30D158)
private val IosBatteryGreenLight = Color(0xFF1A8E3D)
private val IosBatteryAmberDark = Color(0xFFFF9F0A)
private val IosBatteryAmberLight = Color(0xFFB86600)
private val IosBatteryRedDark = Color(0xFFFF453A)
private val IosBatteryRedLight = Color(0xFFD92D20)
private val IosRamCyanDark = Color(0xFF64D2FF)
private val IosRamCyanLight = Color(0xFF0A6FB8)
private val IosStorageTealDark = Color(0xFF32D7C0)
private val IosStorageTealLight = Color(0xFF0C7C6E)
private val IosNotesHeaderInk = Color(0xFF1C1503)

private val DarkWidgetCardFill = Color(0xEB141A24)
private val LightWidgetCardFill = Color(0xF5FBF9F4)
private val HomeWidgetCardShape = RoundedCornerShape(22.dp)
private val PreviewWidgetCardShape = RoundedCornerShape(18.dp)

internal fun computeClockHandAngles(hour24: Int, minute: Int): Pair<Float, Float> {
    val safeMinute = minute.coerceIn(0, 59)
    val safeHour12 = ((hour24 % 12) + 12) % 12
    val hourAngle = (safeHour12 + safeMinute / 60f) * 30f
    val minuteAngle = safeMinute * 6f
    return hourAngle to minuteAngle
}

internal fun buildMonthCalendarCells(yearMonth: YearMonth): List<Int?> {
    val firstDayOffset = yearMonth.atDay(1).dayOfWeek.value % 7 // Sunday = 0 .. Saturday = 6
    val daysInMonth = yearMonth.lengthOfMonth()
    val totalRaw = firstDayOffset + daysInMonth
    val totalSlots = ((totalRaw + 6) / 7) * 7
    return List(totalSlots) { index ->
        val day = index - firstDayOffset + 1
        if (day in 1..daysInMonth) day else null
    }
}

internal fun batteryRingColor(percent: Int, isDark: Boolean): Color = when {
    percent >= 50 -> if (isDark) IosBatteryGreenDark else IosBatteryGreenLight
    percent >= 20 -> if (isDark) IosBatteryAmberDark else IosBatteryAmberLight
    else -> if (isDark) IosBatteryRedDark else IosBatteryRedLight
}

internal fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return when {
        gb >= 10.0 -> "${gb.roundToInt()} GB"
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        else -> {
            val mb = (bytes / (1024.0 * 1024.0)).roundToInt().coerceAtLeast(1)
            "$mb MB"
        }
    }
}

@Composable
internal fun IosBuiltInWidgetSurface(
    kind: BuiltInWidgetKind,
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
    suggestedApps: List<AppEntry> = emptyList(),
    iconLoader: IconCacheAndLoader? = null,
    iconPackPackage: String? = null,
    iconOverrides: Map<ComponentKey, IconOverrideSpec> = emptyMap(),
    quickNotes: List<QuickNoteItem> = emptyList(),
    onLaunchApp: (ComponentKey, android.graphics.Rect?) -> Unit = { _, _ -> },
    onToggleQuickNote: (String) -> Unit = {},
    onAddQuickNote: (String) -> Unit = {},
    onDeleteQuickNote: (String) -> Unit = {},
) {
    when (kind) {
        BuiltInWidgetKind.IOS_CLOCK -> IosClockWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_CALENDAR -> IosCalendarWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_BATTERIES -> IosBatteriesWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_APP_SUGGESTIONS -> IosAppSuggestionsWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            suggestedApps = suggestedApps,
            iconLoader = iconLoader,
            iconPackPackage = iconPackPackage,
            iconOverrides = iconOverrides,
            onLaunchApp = onLaunchApp,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_NOTES -> IosNotesWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            quickNotes = quickNotes,
            onToggleQuickNote = onToggleQuickNote,
            onAddQuickNote = onAddQuickNote,
            onDeleteQuickNote = onDeleteQuickNote,
            onLongClick = onLongClick,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosWidgetCardShell(
    isEditMode: Boolean,
    isPreview: Boolean,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val cardShape = if (isPreview) PreviewWidgetCardShape else HomeWidgetCardShape
    val cardFill = if (palette.isDark) DarkWidgetCardFill else LightWidgetCardFill
    val rimBrush = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.88f),
                    Color(0xFF11161F).copy(alpha = 0.12f),
                ),
            )
        }
    }
    val topSheenColor = if (palette.isDark) Color(0x14FFFFFF) else Color(0x2EFFFFFF)

    val interactive = !isEditMode && !isPreview && (onClick != null || onLongClick != null)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (interactive && isPressed && !reduceMotion) 0.97f else 1f,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "iosWidgetPressScale",
    )

    val clickModifier = if (interactive) {
        Modifier
            .auroraFocusRing(cardShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = if (onClick != null) Role.Button else null,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(cardShape)
            .background(cardFill)
            .drawBehind {
                val sheenHeight = size.height * 0.30f
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(topSheenColor, Color.Transparent),
                        startY = 0f,
                        endY = sheenHeight,
                    ),
                    size = Size(size.width, sheenHeight),
                )
            }
            .border(
                width = 0.75.dp,
                brush = rimBrush,
                shape = cardShape,
            )
            .semantics {
                if (!isPreview && contentDescriptionText.isNotEmpty()) {
                    contentDescription = contentDescriptionText
                }
            }
            .then(clickModifier),
        content = content,
    )
}

// ============================================================================
// 1. iOS CLOCK WIDGET (2x2 & 4x2)
// ============================================================================

@Immutable
private data class IosClockSnapshot(
    val hour24: Int,
    val minute: Int,
    val formattedTime: String,
    val weekdayAndDate: String,
    val timeZoneAbbrev: String,
)

private fun captureClockSnapshot(context: Context): IosClockSnapshot {
    val now = ZonedDateTime.now()
    val locale = Locale.getDefault()
    val is24Hour = runCatching { AndroidDateFormat.is24HourFormat(context) }.getOrDefault(true)
    val timePattern = if (is24Hour) "HH:mm" else "h:mm"
    val formattedTime = now.format(DateTimeFormatter.ofPattern(timePattern, locale))
    val weekdayAndDate = now.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
    val tzAbbrev = now.format(DateTimeFormatter.ofPattern("zzz", locale))
        .takeIf { it.isNotBlank() && it.length <= 8 }
        ?: now.offset.id.let { if (it == "Z") "UTC" else "GMT$it" }
    return IosClockSnapshot(
        hour24 = now.hour,
        minute = now.minute,
        formattedTime = formattedTime,
        weekdayAndDate = weekdayAndDate,
        timeZoneAbbrev = tzAbbrev,
    )
}

@Composable
private fun rememberIosClockSnapshot(
    context: Context,
    isPreview: Boolean,
): IosClockSnapshot {
    var snapshot by remember { mutableStateOf(captureClockSnapshot(context)) }
    if (isPreview) return snapshot

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(context, lifecycleOwner) {
        val mainHandler = Handler(Looper.getMainLooper())
        var registered = false
        var lifecycleActive = false

        fun refreshNow() {
            val next = captureClockSnapshot(context)
            if (next != snapshot) snapshot = next
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> refreshNow()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }

        val registerRunnable = Runnable {
            if (registered || !lifecycleActive) return@Runnable
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                registered = true
            }
            refreshNow()
        }

        fun scheduleRegister() {
            lifecycleActive = true
            mainHandler.removeCallbacks(registerRunnable)
            mainHandler.post(registerRunnable)
        }

        fun unregisterIfNeeded() {
            lifecycleActive = false
            mainHandler.removeCallbacks(registerRunnable)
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
    return snapshot
}

private fun launchSystemClock(context: Context) {
    val alarmsIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(alarmsIntent) }.isSuccess) return
    val timersIntent = Intent(AlarmClock.ACTION_SHOW_TIMERS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(timersIntent) }.isSuccess) return
    val settingsIntent = Intent(Settings.ACTION_DATE_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(settingsIntent) }
}

@Composable
fun IosClockWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val palette = AuroraTheme.palette
    val clock = rememberIosClockSnapshot(context = context, isPreview = isPreview)
    val isWide = spanX >= 3
    val cdText = stringResource(R.string.ios_widget_clock_cd, clock.formattedTime, clock.weekdayAndDate)

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = cdText,
        onClick = { launchSystemClock(context) },
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isPreview) 7.dp else 12.dp),
        ) {
            val availW = maxWidth
            val availH = maxHeight
            if (!isWide) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val dialSize = minOf(availW, availH)
                    IosAnalogClockFace(
                        hour24 = clock.hour24,
                        minute = clock.minute,
                        isDark = palette.isDark,
                        showNumerals = dialSize >= 84.dp,
                        compactNumerals = dialSize < 112.dp,
                        modifier = Modifier.size(dialSize),
                    )
                }
            } else {
                val dialSize = minOf(availH, availW * 0.44f)
                val timeFontSp = when {
                    availH < 86.dp -> 20.sp
                    availH < 120.dp -> 26.sp
                    else -> 32.sp
                }
                val dateFontSp = if (availH < 86.dp) 10.sp else 12.5.sp
                val tzFontSp = if (availH < 86.dp) 9.sp else 11.sp
                val tzColor = if (palette.isDark) IosClockOrange else IosClockOrangeLightText

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isPreview) 8.dp else 14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IosAnalogClockFace(
                        hour24 = clock.hour24,
                        minute = clock.minute,
                        isDark = palette.isDark,
                        showNumerals = dialSize >= 84.dp,
                        compactNumerals = dialSize < 112.dp,
                        modifier = Modifier.size(dialSize),
                    )

                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = clock.timeZoneAbbrev,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = tzFontSp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            ),
                            color = tzColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(if (isPreview) 1.dp else 2.dp))
                        Text(
                            text = clock.formattedTime,
                            style = AuroraTypography.headlineMedium.copy(
                                fontSize = timeFontSp,
                                lineHeight = (timeFontSp.value * 1.08f).sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = (-0.6).sp,
                            ),
                            color = palette.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                        Spacer(Modifier.height(if (isPreview) 1.dp else 3.dp))
                        Text(
                            text = clock.weekdayAndDate,
                            style = AuroraTypography.bodySmall.copy(
                                fontSize = dateFontSp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = palette.onSurfaceSecondary,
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
private fun IosAnalogClockFace(
    hour24: Int,
    minute: Int,
    isDark: Boolean,
    showNumerals: Boolean,
    compactNumerals: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val dialFill = if (isDark) Color(0xFF0A0D13) else Color(0xFFFFFFFF)
    val dialRing = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0x2411161F)
    val majorTickColor = if (isDark) Color(0xFFF4F6FA) else Color(0xFF141A24)
    val minorTickColor = if (isDark) Color(0xFF5D697D) else Color(0xFFA7B0BE)
    val handColor = if (isDark) Color(0xFFF6F8FC) else Color(0xFF141A24)

    val numeralStyle = remember(isDark, compactNumerals) {
        TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = if (compactNumerals) 9.sp else 11.sp,
            color = majorTickColor,
            fontFeatureSettings = "tnum",
        )
    }
    val cachedNumerals = remember(textMeasurer, numeralStyle, showNumerals) {
        if (!showNumerals) {
            emptyList()
        } else {
            listOf(
                0.0 to textMeasurer.measure("12", numeralStyle),
                90.0 to textMeasurer.measure("3", numeralStyle),
                180.0 to textMeasurer.measure("6", numeralStyle),
                270.0 to textMeasurer.measure("9", numeralStyle),
            )
        }
    }

    val (hourAngleDeg, minuteAngleDeg) = computeClockHandAngles(hour24, minute)

    Canvas(modifier = modifier.aspectRatio(1f)) {
        val radius = min(size.width, size.height) * 0.5f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val center = Offset(cx, cy)

        drawCircle(color = dialFill, radius = radius, center = center)
        drawCircle(
            color = dialRing,
            radius = radius - 0.5.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )

        val outerTickRadius = radius * 0.91f
        val hourTickInner = radius * 0.81f
        val minuteTickInner = radius * 0.86f
        val hourTickWidth = (radius * 0.048f).coerceIn(1.2f, 3.2f)
        val minuteTickWidth = (radius * 0.022f).coerceIn(0.8f, 1.8f)

        for (i in 0 until 60) {
            val rad = (i * 6.0 - 90.0) * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val isHourMark = i % 5 == 0
            val innerR = if (isHourMark) hourTickInner else minuteTickInner
            drawLine(
                color = if (isHourMark) majorTickColor else minorTickColor,
                start = Offset(cx + cosA * innerR, cy + sinA * innerR),
                end = Offset(cx + cosA * outerTickRadius, cy + sinA * outerTickRadius),
                strokeWidth = if (isHourMark) hourTickWidth else minuteTickWidth,
                cap = StrokeCap.Round,
            )
        }

        if (showNumerals && radius >= 40.dp.toPx()) {
            val numeralRadius = radius * 0.64f
            cachedNumerals.forEach { (angleDeg, layout) ->
                val rad = (angleDeg - 90.0) * (PI / 180.0)
                val x = cx + cos(rad).toFloat() * numeralRadius - layout.size.width * 0.5f
                val y = cy + sin(rad).toFloat() * numeralRadius - layout.size.height * 0.5f
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(x, y),
                )
            }
        }

        // Hour hand
        val hourRad = (hourAngleDeg - 90.0) * (PI / 180.0)
        val hourCos = cos(hourRad).toFloat()
        val hourSin = sin(hourRad).toFloat()
        val hourTail = radius * 0.11f
        val hourLen = radius * 0.48f
        drawLine(
            color = handColor,
            start = Offset(cx - hourCos * hourTail, cy - hourSin * hourTail),
            end = Offset(cx + hourCos * hourLen, cy + hourSin * hourLen),
            strokeWidth = (radius * 0.088f).coerceIn(2.2f, 6.2f),
            cap = StrokeCap.Round,
        )

        // Minute hand
        val minRad = (minuteAngleDeg - 90.0) * (PI / 180.0)
        val minCos = cos(minRad).toFloat()
        val minSin = sin(minRad).toFloat()
        val minTail = radius * 0.14f
        val minLen = radius * 0.72f
        drawLine(
            color = handColor,
            start = Offset(cx - minCos * minTail, cy - minSin * minTail),
            end = Offset(cx + minCos * minLen, cy + minSin * minLen),
            strokeWidth = (radius * 0.058f).coerceIn(1.6f, 4.4f),
            cap = StrokeCap.Round,
        )

        // Iconic iOS orange center accent cap
        val outerCapRadius = (radius * 0.085f).coerceIn(2.4f, 6f)
        drawCircle(color = IosClockOrange, radius = outerCapRadius, center = center)
        drawCircle(color = dialFill, radius = outerCapRadius * 0.36f, center = center)
    }
}

// ============================================================================
// 2. iOS CALENDAR WIDGET (2x2, 4x2, 4x4)
// ============================================================================

@Composable
private fun rememberIosCalendarDate(
    context: Context,
    isPreview: Boolean,
): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    if (isPreview) return today

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(context, lifecycleOwner) {
        val mainHandler = Handler(Looper.getMainLooper())
        var registered = false
        var lifecycleActive = false

        fun refreshDate() {
            val next = LocalDate.now()
            if (next != today) today = next
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_DATE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> refreshDate()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }

        val registerRunnable = Runnable {
            if (registered || !lifecycleActive) return@Runnable
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                registered = true
            }
            refreshDate()
        }

        fun scheduleRegister() {
            lifecycleActive = true
            mainHandler.removeCallbacks(registerRunnable)
            mainHandler.post(registerRunnable)
        }

        fun unregisterIfNeeded() {
            lifecycleActive = false
            mainHandler.removeCallbacks(registerRunnable)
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
    return today
}

private fun launchSystemCalendar(context: Context) {
    val primary = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(primary) }.isSuccess) return
    val fallback = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(fallback) }
}

private val WeekdayHeadersSundayFirst = listOf("S", "M", "T", "W", "T", "F", "S")

@Composable
fun IosCalendarWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val palette = AuroraTheme.palette
    val today = rememberIosCalendarDate(context = context, isPreview = isPreview)
    val locale = Locale.getDefault()
    val coralAccent = if (palette.isDark) IosCalendarCoralDark else IosCalendarCoralLight

    val weekdayFullUpper = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEEE", locale)).uppercase(locale)
    }
    val weekdayShortUpper = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEE", locale)).uppercase(locale)
    }
    val monthYearLabel = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("MMM yyyy", locale))
    }
    val monthFullUpper = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)).uppercase(locale)
    }
    val weekNumber = remember(today) { today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }
    val yearMonth = remember(today) { YearMonth.from(today) }
    val monthCells = remember(yearMonth) { buildMonthCalendarCells(yearMonth) }
    val fullDateSpoken = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", locale))
    }
    val weekCaption = stringResource(R.string.ios_widget_calendar_week, weekNumber)
    val cdText = stringResource(R.string.ios_widget_calendar_cd, fullDateSpoken)

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = cdText,
        onClick = { launchSystemCalendar(context) },
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isPreview) 8.dp else 14.dp),
        ) {
            val availH = maxHeight
            val isWide = spanX >= 3
            val isTall = spanY >= 3
            when {
                !isWide -> {
                    // 2x2 Iconic iOS Calendar square card
                    val dayFontSp = when {
                        availH < 92.dp -> 28.sp
                        availH < 126.dp -> 38.sp
                        else -> 44.sp
                    }
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column {
                            Text(
                                text = weekdayFullUpper,
                                style = AuroraTypography.labelSmall.copy(
                                    fontSize = if (isPreview) 8.5.sp else 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                ),
                                color = coralAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = today.dayOfMonth.toString(),
                                style = AuroraTypography.headlineMedium.copy(
                                    fontSize = dayFontSp,
                                    lineHeight = (dayFontSp.value * 1.04f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = (-1.0).sp,
                                ),
                                color = palette.onSurface,
                                maxLines = 1,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = monthYearLabel,
                                style = AuroraTypography.labelSmall.copy(
                                    fontSize = if (isPreview) 8.5.sp else 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = palette.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (availH >= 92.dp) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .background(palette.outline.copy(alpha = 0.22f)),
                                )
                                Text(
                                    text = weekCaption,
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = palette.onSurfaceSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                !isTall -> {
                    // 4x2 Split iOS Calendar: left date hero + right live 7-column month grid
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isPreview) 6.dp else 10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .weight(0.35f)
                                .fillMaxHeight(),
                        ) {
                            Column {
                                Text(
                                    text = if (isPreview) weekdayShortUpper else weekdayFullUpper,
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = if (isPreview) 8.sp else 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.4.sp,
                                    ),
                                    color = coralAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = today.dayOfMonth.toString(),
                                    style = AuroraTypography.headlineMedium.copy(
                                        fontSize = if (isPreview) 26.sp else 36.sp,
                                        lineHeight = if (isPreview) 28.sp else 38.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                        letterSpacing = (-0.8).sp,
                                    ),
                                    color = palette.onSurface,
                                    maxLines = 1,
                                )
                            }
                            Column {
                                Text(
                                    text = monthYearLabel,
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = if (isPreview) 8.sp else 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = palette.onSurfaceSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!isPreview) {
                                    Text(
                                        text = weekCaption,
                                        style = AuroraTypography.labelSmall.copy(fontSize = 10.sp),
                                        color = palette.onSurfaceSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxHeight(0.86f)
                                .width(0.5.dp)
                                .background(palette.outline.copy(alpha = 0.22f)),
                        )

                        IosCalendarMonthGrid(
                            cells = monthCells,
                            todayDayOfMonth = today.dayOfMonth,
                            coralAccent = coralAccent,
                            compact = isPreview || availH < 130.dp,
                            modifier = Modifier
                                .weight(0.65f)
                                .fillMaxHeight(),
                        )
                    }
                }

                else -> {
                    // 4x4 Large iOS Calendar: editorial header + spacious 7-column month grid
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isPreview) 4.dp else 10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = monthFullUpper,
                                    style = AuroraTypography.labelMedium.copy(
                                        fontSize = if (isPreview) 8.5.sp else 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                    ),
                                    color = coralAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!isPreview) {
                                    Text(
                                        text = "$weekdayFullUpper ${today.dayOfMonth}",
                                        style = AuroraTypography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = palette.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!isPreview) {
                                Text(
                                    text = weekCaption,
                                    style = AuroraTypography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.onSurfaceSecondary,
                                    maxLines = 1,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(palette.outline.copy(alpha = 0.22f)),
                        )

                        IosCalendarMonthGrid(
                            cells = monthCells,
                            todayDayOfMonth = today.dayOfMonth,
                            coralAccent = coralAccent,
                            compact = isPreview,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosCalendarMonthGrid(
    cells: List<Int?>,
    todayDayOfMonth: Int,
    coralAccent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    val weeks = remember(cells) { cells.chunked(7) }

    BoxWithConstraints(modifier = modifier) {
        val rowCount = (weeks.size + 1).coerceAtLeast(2)
        val cellW = maxWidth / 7f
        val cellH = maxHeight / rowCount.toFloat()
        val badgeSize = minOf(cellW, cellH).coerceIn(11.dp, 26.dp)
        val headerSp = when {
            compact || cellH < 16.dp -> 7.5.sp
            cellH < 22.dp -> 9.sp
            else -> 10.5.sp
        }
        val daySp = when {
            compact || cellH < 16.dp -> 7.5.sp
            cellH < 22.dp -> 9.5.sp
            else -> 11.5.sp
        }

        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                WeekdayHeadersSundayFirst.forEachIndexed { idx, letter ->
                    val isWeekend = idx == 0 || idx == 6
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = letter,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = headerSp,
                                lineHeight = (headerSp.value * 1.05f).sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (isWeekend) coralAccent.copy(alpha = 0.85f) else palette.onSurfaceSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            weeks.forEach { week ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    for (col in 0 until 7) {
                        val day = week.getOrNull(col)
                        val isToday = day == todayDayOfMonth
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (day != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(badgeSize)
                                        .then(
                                            if (isToday) {
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(coralAccent)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = AuroraTypography.labelSmall.copy(
                                            fontSize = daySp,
                                            lineHeight = (daySp.value * 1.05f).sp,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = when {
                                            isToday -> Color.White
                                            col == 0 || col == 6 -> palette.onSurfaceSecondary
                                            else -> palette.onSurface
                                        },
                                        maxLines = 1,
                                        softWrap = false,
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

// ============================================================================
// 3. iOS BATTERIES & DEVICE WIDGET (2x2 & 4x2)
// ============================================================================

@Immutable
private data class IosDeviceTelemetry(
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val isFull: Boolean = false,
    val ramFreeFraction: Float = 0f,
    val ramFreeLabel: String = "--",
    val storageFreeFraction: Float = 0f,
    val storageFreeLabel: String = "--",
    val memoryReady: Boolean = false,
)

private fun parseBatteryFromIntent(intent: Intent?, current: IosDeviceTelemetry): IosDeviceTelemetry {
    if (intent == null) return current
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    val pct = if (level >= 0 && scale > 0) {
        ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
    } else {
        current.batteryPercent
    }
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || plugged != 0
    val full = status == BatteryManager.BATTERY_STATUS_FULL
    return current.copy(
        batteryPercent = pct,
        isCharging = charging,
        isFull = full,
    )
}

private fun readMemoryAndStorageOffMain(context: Context): Triple<Float, String, Pair<Float, String>> {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    var ramFraction = 0f
    var ramLabel = "--"
    if (am != null) {
        runCatching {
            am.getMemoryInfo(memInfo)
            if (memInfo.totalMem > 0L) {
                ramFraction = (memInfo.availMem.toDouble() / memInfo.totalMem.toDouble()).toFloat().coerceIn(0f, 1f)
                ramLabel = formatBytesCompact(memInfo.availMem)
            }
        }
    }

    var storageFraction = 0f
    var storageLabel = "--"
    runCatching {
        val statFs = StatFs(Environment.getDataDirectory().path)
        val total = statFs.totalBytes
        val avail = statFs.availableBytes
        if (total > 0L) {
            storageFraction = (avail.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
            storageLabel = formatBytesCompact(avail)
        }
    }

    return Triple(ramFraction, ramLabel, storageFraction to storageLabel)
}

@Composable
private fun rememberIosDeviceTelemetry(
    context: Context,
    isPreview: Boolean,
    needsSystemStats: Boolean,
): IosDeviceTelemetry {
    var telemetry by remember {
        val sticky = runCatching {
            ContextCompat.registerReceiver(
                context,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.getOrNull()
        mutableStateOf(parseBatteryFromIntent(sticky, IosDeviceTelemetry()))
    }

    var onStartRefreshEpoch by remember { mutableIntStateOf(0) }

    if (!isPreview) {
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(context, lifecycleOwner) {
            val mainHandler = Handler(Looper.getMainLooper())
            var registered = false
            var lifecycleActive = false

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                        val updated = parseBatteryFromIntent(intent, telemetry)
                        if (updated != telemetry) telemetry = updated
                    }
                }
            }
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

            val registerRunnable = Runnable {
                if (registered || !lifecycleActive) return@Runnable
                val sticky = runCatching {
                    ContextCompat.registerReceiver(
                        context,
                        receiver,
                        filter,
                        ContextCompat.RECEIVER_NOT_EXPORTED,
                    )
                }.getOrNull()
                registered = true
                val updated = parseBatteryFromIntent(sticky, telemetry)
                if (updated != telemetry) telemetry = updated
                onStartRefreshEpoch += 1
            }

            fun scheduleRegister() {
                lifecycleActive = true
                mainHandler.removeCallbacks(registerRunnable)
                mainHandler.post(registerRunnable)
            }

            fun unregisterIfNeeded() {
                lifecycleActive = false
                mainHandler.removeCallbacks(registerRunnable)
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
    }

    LaunchedEffect(needsSystemStats, onStartRefreshEpoch) {
        if (!needsSystemStats) return@LaunchedEffect
        val (ramFrac, ramLabel, storagePair) = withContext(Dispatchers.IO) {
            readMemoryAndStorageOffMain(context)
        }
        telemetry = telemetry.copy(
            ramFreeFraction = ramFrac,
            ramFreeLabel = ramLabel,
            storageFreeFraction = storagePair.first,
            storageFreeLabel = storagePair.second,
            memoryReady = true,
        )
    }

    return telemetry
}

private fun launchBatterySettings(context: Context) {
    val primary = Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(primary) }.isSuccess) return
    val fallback = Intent(Settings.ACTION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(fallback) }
}

@Composable
fun IosBatteriesWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val palette = AuroraTheme.palette
    val isWide = spanX >= 3
    val telemetry = rememberIosDeviceTelemetry(
        context = context,
        isPreview = isPreview,
        needsSystemStats = isWide,
    )
    val resolvedBatteryPct = telemetry.batteryPercent
    val batteryColor = batteryRingColor(resolvedBatteryPct ?: 50, palette.isDark)
    val batteryProgress = (resolvedBatteryPct ?: 0) / 100f
    val batteryReadout = resolvedBatteryPct?.let { "$it%" } ?: "--"
    val ramColor = if (palette.isDark) IosRamCyanDark else IosRamCyanLight
    val storageColor = if (palette.isDark) IosStorageTealDark else IosStorageTealLight

    val batteryStatusText = when {
        telemetry.isFull -> stringResource(R.string.ios_widget_battery_full)
        telemetry.isCharging -> stringResource(R.string.ios_widget_battery_charging)
        else -> stringResource(R.string.ios_widget_battery_on_battery)
    }
    val cdText = stringResource(
        R.string.ios_widget_batteries_cd,
        resolvedBatteryPct ?: 0,
        batteryStatusText,
    )

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = cdText,
        onClick = { launchBatterySettings(context) },
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isPreview) 8.dp else 14.dp),
        ) {
            val availW = maxWidth
            val availH = maxHeight
            if (!isWide) {
                val ringSize = (minOf(availW, availH) * 0.46f).coerceIn(36.dp, 64.dp)
                val pctSp = when {
                    availH < 92.dp -> 20.sp
                    availH < 126.dp -> 26.sp
                    else -> 30.sp
                }
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IosTelemetryRing(
                        progress = batteryProgress,
                        ringColor = batteryColor,
                        centerIcon = Icons.Outlined.Smartphone,
                        showChargingBolt = telemetry.isCharging,
                        ringSize = ringSize,
                        strokeWidth = if (isPreview) 4.dp else 6.dp,
                        isPreview = isPreview,
                    )
                    Column {
                        Text(
                            text = batteryReadout,
                            style = AuroraTypography.headlineMedium.copy(
                                fontSize = pctSp,
                                lineHeight = (pctSp.value * 1.06f).sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = (-0.5).sp,
                            ),
                            color = palette.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = batteryStatusText,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = if (isPreview) 8.5.sp else 11.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (telemetry.isCharging) batteryColor else palette.onSurfaceSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                val ringSize = minOf(availH * 0.52f, (availW / 3f) * 0.72f).coerceIn(34.dp, 62.dp)
                val valueSp = if (isPreview || availH < 100.dp) 10.sp else 13.sp
                val labelSp = if (isPreview || availH < 100.dp) 8.sp else 10.5.sp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    IosTelemetryRingColumn(
                        progress = batteryProgress,
                        ringColor = batteryColor,
                        centerIcon = Icons.Outlined.Smartphone,
                        showChargingBolt = telemetry.isCharging,
                        valueText = batteryReadout,
                        labelText = stringResource(R.string.ios_widget_battery_label),
                        ringSize = ringSize,
                        strokeWidth = if (isPreview) 4.dp else 5.5.dp,
                        valueSp = valueSp,
                        labelSp = labelSp,
                        isPreview = isPreview,
                        modifier = Modifier.weight(1f),
                    )
                    IosTelemetryRingColumn(
                        progress = telemetry.ramFreeFraction,
                        ringColor = ramColor,
                        centerIcon = Icons.Outlined.Memory,
                        showChargingBolt = false,
                        valueText = telemetry.ramFreeLabel,
                        labelText = stringResource(R.string.ios_widget_ram_label),
                        ringSize = ringSize,
                        strokeWidth = if (isPreview) 4.dp else 5.5.dp,
                        valueSp = valueSp,
                        labelSp = labelSp,
                        isPreview = isPreview,
                        modifier = Modifier.weight(1f),
                    )
                    IosTelemetryRingColumn(
                        progress = telemetry.storageFreeFraction,
                        ringColor = storageColor,
                        centerIcon = Icons.Outlined.Storage,
                        showChargingBolt = false,
                        valueText = telemetry.storageFreeLabel,
                        labelText = stringResource(R.string.ios_widget_storage_label),
                        ringSize = ringSize,
                        strokeWidth = if (isPreview) 4.dp else 5.5.dp,
                        valueSp = valueSp,
                        labelSp = labelSp,
                        isPreview = isPreview,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun IosTelemetryRingColumn(
    progress: Float,
    ringColor: Color,
    centerIcon: ImageVector,
    showChargingBolt: Boolean,
    valueText: String,
    labelText: String,
    ringSize: Dp,
    strokeWidth: Dp,
    valueSp: TextUnit,
    labelSp: TextUnit,
    isPreview: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier,
    ) {
        IosTelemetryRing(
            progress = progress,
            ringColor = ringColor,
            centerIcon = centerIcon,
            showChargingBolt = showChargingBolt,
            ringSize = ringSize,
            strokeWidth = strokeWidth,
            isPreview = isPreview,
        )
        Spacer(Modifier.height(if (isPreview) 3.dp else 6.dp))
        Text(
            text = valueText,
            style = AuroraTypography.labelMedium.copy(
                fontSize = valueSp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = palette.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = labelText,
            style = AuroraTypography.labelSmall.copy(
                fontSize = labelSp,
                fontWeight = FontWeight.Medium,
            ),
            color = palette.onSurfaceSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IosTelemetryRing(
    progress: Float,
    ringColor: Color,
    centerIcon: ImageVector,
    showChargingBolt: Boolean,
    ringSize: Dp,
    strokeWidth: Dp,
    isPreview: Boolean,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgressState = animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (reduceMotion || isPreview) snap() else AuroraMotion.snappySpring(),
        label = "iosTelemetryArc",
    )
    val trackColor = ringColor.copy(alpha = if (palette.isDark) 0.22f else 0.16f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(ringSize),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx * 0.5f
            val arcSize = Size(
                width = (size.width - strokePx).coerceAtLeast(1f),
                height = (size.height - strokePx).coerceAtLeast(1f),
            )
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            val sweep = animatedProgressState.value * 360f
            if (sweep > 0.5f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        val iconSize = (ringSize * 0.38f).coerceIn(14.dp, 24.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = centerIcon,
                contentDescription = null,
                tint = palette.onSurface,
                modifier = Modifier.size(iconSize),
            )
            if (showChargingBolt) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier.size((iconSize * 0.72f).coerceAtLeast(10.dp)),
                )
            }
        }
    }
}

// ============================================================================
// 4. iOS APP SUGGESTIONS WIDGET (4x2 & 4x4)
// ============================================================================

@Composable
fun IosAppSuggestionsWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    suggestedApps: List<AppEntry>,
    iconLoader: IconCacheAndLoader?,
    iconPackPackage: String?,
    iconOverrides: Map<ComponentKey, IconOverrideSpec>,
    onLaunchApp: (ComponentKey, android.graphics.Rect?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val palette = AuroraTheme.palette
    val cdText = stringResource(R.string.ios_widget_suggestions_cd)
    val rows = if (spanY >= 3) 3 else 2
    val cols = 4
    val maxSlots = rows * cols
    val visibleApps = remember(suggestedApps, maxSlots) { suggestedApps.take(maxSlots) }

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = cdText,
        onClick = null,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isPreview) 7.dp else 12.dp, vertical = if (isPreview) 6.dp else 11.dp),
        ) {
            if (visibleApps.isEmpty() && !isPreview) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.ios_widget_suggestions_empty_title),
                        style = AuroraTypography.titleSmall,
                        color = palette.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.ios_widget_suggestions_empty_body),
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (visibleApps.isEmpty() && isPreview) {
                // Clean miniature glyph preview of a 4-column app grid inside the widget picker.
                val previewIcons = remember {
                    listOf(
                        Icons.Outlined.Schedule to Color(0xFFFF9F0A),
                        Icons.Outlined.CalendarToday to Color(0xFFFF453A),
                        Icons.Outlined.ChatBubbleOutline to Color(0xFF30D158),
                        Icons.Outlined.Settings to Color(0xFF64D2FF),
                        Icons.Outlined.Apps to Color(0xFF5CC8FF),
                        Icons.Outlined.Smartphone to Color(0xFF32D7C0),
                        Icons.Outlined.Memory to Color(0xFF7BB4FF),
                        Icons.Outlined.Storage to Color(0xFFFFB35C),
                    )
                }
                val previewRows = if (rows >= 3) 3 else 2
                val cellIconSize = (minOf(maxWidth / 4f, maxHeight / previewRows.toFloat()) * 0.72f)
                    .coerceIn(18.dp, 32.dp)
                Column(
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    for (r in 0 until previewRows) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (c in 0 until cols) {
                                val (glyph, tint) = previewIcons[(r * cols + c) % previewIcons.size]
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(cellIconSize)
                                        .clip(SquircleShape.Default)
                                        .background(tint.copy(alpha = if (palette.isDark) 0.22f else 0.16f)),
                                ) {
                                    Icon(
                                        imageVector = glyph,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(cellIconSize * 0.56f),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val cellWidth = maxWidth / cols
                val cellHeight = maxHeight / rows
                val showLabels = !isPreview && cellHeight >= 60.dp
                val iconSize = (minOf(cellWidth, if (showLabels) cellHeight - 18.dp else cellHeight) * 0.78f)
                    .coerceIn(22.dp, 54.dp)

                Column(
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    for (r in 0 until rows) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            for (c in 0 until cols) {
                                val app = visibleApps.getOrNull(r * cols + c)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                ) {
                                    if (app != null) {
                                        IosSuggestedAppTile(
                                            app = app,
                                            iconSize = iconSize,
                                            showLabel = showLabels,
                                            isEditMode = isEditMode,
                                            isPreview = isPreview,
                                            iconLoader = iconLoader,
                                            iconPackPackage = iconPackPackage,
                                            overrideSpec = iconOverrides[app.key],
                                            onLaunchApp = onLaunchApp,
                                            onLongClick = onLongClick,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosSuggestedAppTile(
    app: AppEntry,
    iconSize: Dp,
    showLabel: Boolean,
    isEditMode: Boolean,
    isPreview: Boolean,
    iconLoader: IconCacheAndLoader?,
    iconPackPackage: String?,
    overrideSpec: IconOverrideSpec?,
    onLaunchApp: (ComponentKey, android.graphics.Rect?) -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val coordsRef = remember(app.key) { WidgetPlainRef<LayoutCoordinates?>(null) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (!isEditMode && !isPreview && isPressed && !reduceMotion) 0.92f else 1f,
        animationSpec = if (reduceMotion) snap() else AuroraMotion.snappySpring(),
        label = "iosSuggestedIconPress",
    )

    val iconBitmap = if (iconLoader != null) {
        rememberAppIcon(
            iconLoader = iconLoader,
            key = app.key,
            iconPackPackage = iconPackPackage,
            overrideSpec = overrideSpec,
            sizePx = IconCacheAndLoader.DEFAULT_ICON_SIZE_PX,
        )
    } else {
        null
    }

    val initial = remember(app.label) {
        app.label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> coordsRef.value = coords }
            .then(
                if (!isEditMode && !isPreview) {
                    Modifier
                        .auroraFocusRing(SquircleShape.Default)
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = app.label,
                            onClick = {
                                val rect = coordsRef.value
                                    ?.takeIf { it.isAttached }
                                    ?.boundsInWindow()
                                    ?.let { b ->
                                        android.graphics.Rect(
                                            b.left.toInt(),
                                            b.top.toInt(),
                                            b.right.toInt(),
                                            b.bottom.toInt(),
                                        )
                                    }
                                onLaunchApp(app.key, rect)
                            },
                            onLongClick = onLongClick,
                        )
                } else {
                    Modifier
                },
            )
            .semantics {
                if (!isPreview) contentDescription = app.label
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val s = pressScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(SquircleShape.Default)
                .background(palette.surfaceVariant)
                .border(0.5.dp, palette.glassHairline.copy(alpha = 0.24f), SquircleShape.Default),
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
                    text = initial,
                    style = AuroraTypography.titleSmall,
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = app.label,
                style = AuroraTypography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                ),
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

// ============================================================================
// 5. iOS QUICK NOTES WIDGET (2x2, 4x2, 4x4)
// ============================================================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosNotesWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    quickNotes: List<QuickNoteItem>,
    onToggleQuickNote: (String) -> Unit,
    onAddQuickNote: (String) -> Unit,
    onDeleteQuickNote: (String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val palette = AuroraTheme.palette
    var showNotesDialog by remember { mutableStateOf(false) }
    val headerBrush = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.horizontalGradient(listOf(Color(0xFFD99B00), Color(0xFFF2B705)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFFF5B800), Color(0xFFFFD60A)))
        }
    }
    val ruleColor = if (palette.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFF11161F).copy(alpha = 0.10f)
    val checkGold = if (palette.isDark) Color(0xFFF2B705) else Color(0xFFB57C00)
    val titleText = stringResource(R.string.ios_widget_notes_title)
    val addNoteCd = stringResource(R.string.ios_widget_notes_add_cd)

    val maxVisibleRows = when {
        isPreview -> if (spanY >= 3) 4 else 2
        spanY >= 3 -> 7
        else -> 3
    }

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = titleText,
        onClick = null,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Iconic iOS Notes warm amber header strip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBrush)
                    .then(
                        if (!isEditMode && !isPreview) {
                            Modifier.combinedClickable(
                                role = Role.Button,
                                onClickLabel = addNoteCd,
                                onClick = { showNotesDialog = true },
                                onLongClick = onLongClick,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(
                        horizontal = if (isPreview) 10.dp else 16.dp,
                        vertical = if (isPreview) 5.dp else 8.dp,
                    ),
            ) {
                Text(
                    text = titleText,
                    style = AuroraTypography.labelLarge.copy(
                        fontSize = if (isPreview) 9.5.sp else 12.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = IosNotesHeaderInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(if (isPreview) 16.dp else 24.dp)
                        .clip(CircleShape)
                        .background(IosNotesHeaderInk.copy(alpha = 0.14f)),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = if (isPreview) null else addNoteCd,
                        tint = IosNotesHeaderInk,
                        modifier = Modifier.size(if (isPreview) 11.dp else 15.dp),
                    )
                }
            }

            // Clean ruled notes body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(
                        horizontal = if (isPreview) 10.dp else 16.dp,
                        vertical = if (isPreview) 5.dp else 7.dp,
                    ),
            ) {
                if (quickNotes.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (!isEditMode && !isPreview) {
                                    Modifier.combinedClickable(
                                        role = Role.Button,
                                        onClickLabel = addNoteCd,
                                        onClick = { showNotesDialog = true },
                                        onLongClick = onLongClick,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Text(
                            text = stringResource(R.string.ios_widget_notes_empty_hint),
                            style = AuroraTypography.bodySmall.copy(
                                fontSize = if (isPreview) 8.5.sp else 11.5.sp,
                            ),
                            color = palette.onSurfaceSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    val displayedNotes = quickNotes.take(maxVisibleRows)
                    val overflowCount = (quickNotes.size - displayedNotes.size).coerceAtLeast(0)

                    displayedNotes.forEachIndexed { index, note ->
                        IosNoteRowItem(
                            note = note,
                            checkGold = checkGold,
                            compact = isPreview,
                            interactive = !isEditMode && !isPreview,
                            onToggle = { onToggleQuickNote(note.id) },
                            onLongClick = onLongClick,
                        )
                        if (index < displayedNotes.lastIndex || overflowCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(ruleColor),
                            )
                        }
                    }

                    if (overflowCount > 0) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.ios_widget_notes_more_count, overflowCount),
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = if (isPreview) 8.sp else 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = checkGold,
                            maxLines = 1,
                            modifier = Modifier.then(
                                if (!isEditMode && !isPreview) {
                                    Modifier.clickable(role = Role.Button) { showNotesDialog = true }
                                } else {
                                    Modifier
                                },
                            ),
                        )
                    }
                }
            }
        }
    }

    if (showNotesDialog && !isPreview) {
        IosQuickNotesDialog(
            quickNotes = quickNotes,
            onAddQuickNote = onAddQuickNote,
            onToggleQuickNote = onToggleQuickNote,
            onDeleteQuickNote = onDeleteQuickNote,
            onDismiss = { showNotesDialog = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosNoteRowItem(
    note: QuickNoteItem,
    checkGold: Color,
    compact: Boolean,
    interactive: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val toggleCd = stringResource(R.string.ios_widget_notes_toggle_cd, note.text)

    val circleFill by animateColorAsState(
        targetValue = if (note.completed) checkGold else Color.Transparent,
        animationSpec = if (reduceMotion || compact) snap() else AuroraMotion.snappySpring(),
        label = "noteCheckFill",
    )
    val checkScaleState = animateFloatAsState(
        targetValue = if (note.completed) 1f else 0.78f,
        animationSpec = if (reduceMotion || compact) snap() else AuroraMotion.snappySpring(),
        label = "noteCheckScale",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (interactive) {
                    Modifier.combinedClickable(
                        role = Role.Checkbox,
                        onClickLabel = toggleCd,
                        onClick = onToggle,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = if (compact) 3.dp else 5.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (compact) 11.dp else 17.dp)
                .graphicsLayer {
                    val s = checkScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(circleFill)
                .border(
                    width = if (compact) 1.dp else 1.5.dp,
                    color = if (note.completed) checkGold else palette.outline.copy(alpha = 0.7f),
                    shape = CircleShape,
                ),
        ) {
            if (note.completed) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = IosNotesHeaderInk,
                    modifier = Modifier.size(if (compact) 8.dp else 12.dp),
                )
            }
        }
        Text(
            text = note.text,
            style = AuroraTypography.bodySmall.copy(
                fontSize = if (compact) 8.5.sp else 12.sp,
                lineHeight = if (compact) 10.sp else 15.sp,
                textDecoration = if (note.completed) TextDecoration.LineThrough else TextDecoration.None,
            ),
            color = if (note.completed) palette.onSurfaceSecondary.copy(alpha = 0.75f) else palette.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun IosQuickNotesDialog(
    quickNotes: List<QuickNoteItem>,
    onAddQuickNote: (String) -> Unit,
    onToggleQuickNote: (String) -> Unit,
    onDeleteQuickNote: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val configuration = LocalConfiguration.current
    val isCompactLandscape = configuration.screenWidthDp > configuration.screenHeightDp &&
        configuration.screenHeightDp < 500
    val maxListHeight = (configuration.screenHeightDp * 0.42f).coerceIn(120f, 320f).dp
    var draftText by remember { mutableStateOf("") }
    val checkGold = if (palette.isDark) Color(0xFFF2B705) else Color(0xFFB57C00)
    val deleteCd = stringResource(R.string.ios_widget_notes_delete_cd)
    val completedCount = remember(quickNotes) { quickNotes.count { it.completed } }

    fun submitDraft() {
        val trimmed = draftText.trim()
        if (trimmed.isNotEmpty()) {
            onAddQuickNote(trimmed)
            draftText = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surface,
        modifier = Modifier
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
            .widthIn(max = if (isCompactLandscape) 500.dp else 400.dp)
            .fillMaxWidth(),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.ios_widget_notes_dialog_title),
                    style = AuroraTypography.titleMedium,
                    color = palette.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                if (quickNotes.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.ios_widget_notes_count_summary,
                            completedCount,
                            quickNotes.size,
                        ),
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it.take(120) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.ios_widget_notes_input_placeholder),
                                style = AuroraTypography.bodyMedium,
                                color = palette.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                        shape = RoundedCornerShape(AuroraRadii.input),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.outline.copy(alpha = 0.45f),
                            focusedTextColor = palette.onSurface,
                            unfocusedTextColor = palette.onSurface,
                            cursorColor = palette.accent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { submitDraft() },
                        enabled = draftText.trim().isNotEmpty(),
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
                            text = stringResource(R.string.ios_widget_notes_add_action),
                            style = AuroraTypography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                if (quickNotes.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ios_widget_notes_dialog_empty),
                        style = AuroraTypography.bodySmall,
                        color = palette.onSurfaceSecondary,
                        modifier = Modifier.padding(vertical = AuroraSpacing.xs),
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxListHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        quickNotes.forEach { note ->
                            val rowShape = RoundedCornerShape(AuroraRadii.input)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(palette.surfaceVariant)
                                    .clickable(role = Role.Checkbox) { onToggleQuickNote(note.id) }
                                    .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (note.completed) checkGold else Color.Transparent)
                                        .border(
                                            width = 1.5.dp,
                                            color = if (note.completed) checkGold else palette.outline,
                                            shape = CircleShape,
                                        ),
                                ) {
                                    if (note.completed) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = IosNotesHeaderInk,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = note.text,
                                    style = AuroraTypography.bodyMedium.copy(
                                        textDecoration = if (note.completed) {
                                            TextDecoration.LineThrough
                                        } else {
                                            TextDecoration.None
                                        },
                                    ),
                                    color = if (note.completed) {
                                        palette.onSurfaceSecondary
                                    } else {
                                        palette.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { onDeleteQuickNote(note.id) },
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = AuroraSpacing.minTouchTarget,
                                            minHeight = AuroraSpacing.minTouchTarget,
                                        )
                                        .auroraFocusRing(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = deleteCd,
                                        tint = palette.error,
                                        modifier = Modifier.size(18.dp),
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
                Text(
                    text = stringResource(DesignR.string.action_done),
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}
