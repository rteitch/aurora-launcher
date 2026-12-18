package app.aurora.launcher.feature.widgets

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.ExifInterface
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat as AndroidDateFormat
import android.util.LruCache
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import app.aurora.launcher.core.designsystem.LocalAuroraSystemClockBattery
import app.aurora.launcher.core.designsystem.R as DesignR
import app.aurora.launcher.core.designsystem.SquircleShape
import app.aurora.launcher.core.designsystem.auroraFocusRing
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.CountdownWidgetConfig
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.PhotoWidgetConfig
import app.aurora.launcher.core.model.QuickNoteItem
import app.aurora.launcher.core.platform.DefaultAppResolver
import app.aurora.launcher.core.platform.DefaultAppRole
import app.aurora.launcher.core.platform.IconCacheAndLoader
import app.aurora.launcher.core.platform.rememberAppIcon
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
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

private const val MAX_WIDGET_PHOTO_SOURCE_BYTES = 20L * 1024L * 1024L
private const val MAX_WIDGET_PHOTO_DIMENSION_PX = 1080
private val FocusTimerPresetMinutes = listOf(5, 15, 25, 45)

internal fun buildWorldClockPresetZones(
    localZoneId: String,
    preferredZones: List<String>,
    fallbackZones: List<String> = listOf("Asia/Singapore", "Australia/Sydney", "Asia/Dubai", "America/Los_Angeles"),
): List<String> {
    val result = ArrayList<String>(4)
    val seen = LinkedHashSet<String>()
    fun tryAdd(id: String) {
        if (result.size >= 4) return
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return
        val valid = runCatching { ZoneId.of(trimmed) }.isSuccess
        if (valid && seen.add(trimmed)) {
            result.add(trimmed)
        }
    }
    tryAdd(localZoneId)
    preferredZones.forEach(::tryAdd)
    fallbackZones.forEach(::tryAdd)
    return result
}

internal fun resolveWorldClockZoneIds(
    configuredZones: List<String>,
    localZoneId: String = ZoneId.systemDefault().id,
): List<String> {
    if (configuredZones.isEmpty()) {
        return buildWorldClockPresetZones(
            localZoneId = localZoneId,
            preferredZones = listOf("Asia/Tokyo", "Europe/London", "America/New_York"),
            fallbackZones = listOf("Asia/Singapore", "Australia/Sydney"),
        )
    }
    val valid = configuredZones
        .map { it.trim() }
        .filter { it.isNotEmpty() && runCatching { ZoneId.of(it) }.isSuccess }
        .distinct()
        .take(4)
    if (valid.size >= 4) return valid
    val padded = ArrayList<String>(4)
    padded.addAll(valid)
    val defaults = buildWorldClockPresetZones(
        localZoneId = localZoneId,
        preferredZones = listOf("Asia/Tokyo", "Europe/London", "America/New_York"),
        fallbackZones = listOf("Asia/Singapore", "Australia/Sydney", "Asia/Dubai", "America/Los_Angeles"),
    )
    for (zone in defaults) {
        if (padded.size >= 4) break
        if (zone !in padded) padded.add(zone)
    }
    return padded
}

internal fun worldClockCityCode(zoneId: String, @Suppress("UNUSED_PARAMETER") localZoneId: String): String {
    // The local zone gets its real city abbreviation (JKT, not LOC); the UI marks it with an accent dot.
    return when (zoneId) {
        "Asia/Tokyo" -> "TYO"
        "Europe/London" -> "LDN"
        "America/New_York" -> "NYC"
        "Asia/Singapore" -> "SIN"
        "Australia/Sydney" -> "SYD"
        "Asia/Dubai" -> "DXB"
        "America/Los_Angeles" -> "LAX"
        "Europe/Paris" -> "PAR"
        "Asia/Seoul" -> "SEL"
        "Asia/Hong_Kong" -> "HKG"
        "Asia/Jakarta" -> "JKT"
        else -> {
            val tail = zoneId.substringAfterLast('/').replace("_", "")
            val letters = tail.filter { it.isLetterOrDigit() }.take(3).uppercase(Locale.US)
            letters.ifEmpty { "UTC" }
        }
    }
}

internal fun isWorldClockDaytime(hour24: Int): Boolean = hour24 in 6..17

internal fun formatWorldClockHourOffset(targetOffsetSeconds: Int, localOffsetSeconds: Int): String {
    val diffMinutes = (targetOffsetSeconds - localOffsetSeconds) / 60
    if (diffMinutes == 0) return "+0h"
    val sign = if (diffMinutes > 0) "+" else "-"
    val absMinutes = abs(diffMinutes)
    val hours = absMinutes / 60
    val remMinutes = absMinutes % 60
    return when {
        remMinutes == 0 -> "$sign${hours}h"
        remMinutes == 30 -> "$sign${hours}.5h"
        else -> "$sign${hours}h${remMinutes}m"
    }
}

internal fun computeFocusTimerRemainingSeconds(endElapsedRealtimeMs: Long, nowElapsedRealtimeMs: Long): Int =
    ceil((endElapsedRealtimeMs - nowElapsedRealtimeMs) / 1000.0).toInt().coerceAtLeast(0)

internal fun computeFocusTimerEndElapsedRealtimeMs(nowElapsedRealtimeMs: Long, remainingSeconds: Int): Long =
    nowElapsedRealtimeMs + remainingSeconds.coerceAtLeast(0) * 1000L

internal fun narrowWeekdayHeadersSundayFirst(locale: Locale): List<String> =
    listOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    ).map { it.getDisplayName(java.time.format.TextStyle.NARROW, locale) }

internal fun computeNotesMaxVisibleRows(
    availableHeightDp: Float,
    totalNotes: Int,
    fontScale: Float = 1f,
): Int {
    if (totalNotes <= 0) return 0
    val safeScale = fontScale.coerceIn(0.85f, 2.0f)
    val rowHeightDp = max(17f, 15f * safeScale) + 11f
    val allRowsFit = (availableHeightDp / rowHeightDp).toInt()
    if (allRowsFit >= totalNotes) return totalNotes
    val overflowFooterDp = 12f * safeScale + 10f
    return ((availableHeightDp - overflowFooterDp) / rowHeightDp).toInt().coerceIn(1, totalNotes)
}

internal fun formatFocusTimerSeconds(remainingSeconds: Int): String {
    val safe = remainingSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

internal fun computeFocusTimerProgress(remainingSeconds: Int, totalSeconds: Int): Float {
    if (totalSeconds <= 0) return 0f
    return (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

internal fun nextFocusTimerPresetMinutes(currentMinutes: Int): Int {
    val idx = FocusTimerPresetMinutes.indexOf(currentMinutes)
    return if (idx < 0) FocusTimerPresetMinutes.first() else FocusTimerPresetMinutes[(idx + 1) % FocusTimerPresetMinutes.size]
}

private const val MIN_SAFE_COUNTDOWN_EPOCH_DAY = -719_162L // 0001-01-01
private const val MAX_SAFE_COUNTDOWN_EPOCH_DAY = 2_932_896L // 9999-12-31

internal fun clampCountdownEpochDay(epochDay: Long): Long =
    epochDay.coerceIn(MIN_SAFE_COUNTDOWN_EPOCH_DAY, MAX_SAFE_COUNTDOWN_EPOCH_DAY)

internal fun safeLocalDateFromEpochDay(epochDay: Long): LocalDate =
    LocalDate.ofEpochDay(clampCountdownEpochDay(epochDay))

internal fun resolveCountdownTargetEpochDay(configuredEpochDay: Long, todayEpochDay: Long): Long {
    val raw = if (configuredEpochDay == 0L) todayEpochDay + 14L else configuredEpochDay
    return clampCountdownEpochDay(raw)
}

internal fun computeCountdownDayDelta(configuredEpochDay: Long, todayEpochDay: Long): Long =
    resolveCountdownTargetEpochDay(configuredEpochDay, todayEpochDay) - todayEpochDay

internal fun normalizeCountdownAccentIndex(accentIndex: Int): Int =
    ((accentIndex % 4) + 4) % 4

internal fun computePhotoInSampleSize(
    srcWidth: Int,
    srcHeight: Int,
    maxDimPx: Int = MAX_WIDGET_PHOTO_DIMENSION_PX,
): Int {
    if (srcWidth <= 0 || srcHeight <= 0 || maxDimPx <= 0) return 1
    var sample = 1
    while (max(srcWidth / sample, srcHeight / sample) > maxDimPx) {
        sample *= 2
    }
    return sample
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
    customAppLabels: Map<String, String> = emptyMap(),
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
    onShowMessage: (String) -> Unit = {},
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
            customAppLabels = customAppLabels,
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

        BuiltInWidgetKind.IOS_WORLD_CLOCK -> IosWorldClockWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            worldClockZones = worldClockZones,
            onUpdateWorldClockZones = onUpdateWorldClockZones,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_PHOTOS -> IosPhotosWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            photoWidget = photoWidget,
            onUpdatePhotoWidget = onUpdatePhotoWidget,
            onShowMessage = onShowMessage,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_MEDIA_CONTROLS -> IosMediaControlsWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_FOCUS_TIMER -> IosFocusTimerWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_COUNTDOWN -> IosCountdownWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            countdownWidget = countdownWidget,
            onUpdateCountdownWidget = onUpdateCountdownWidget,
            onLongClick = onLongClick,
            modifier = modifier,
        )

        BuiltInWidgetKind.IOS_SHORTCUTS -> IosShortcutsWidget(
            spanX = spanX,
            spanY = spanY,
            isEditMode = isEditMode,
            isPreview = isPreview,
            onShowMessage = onShowMessage,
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
    backgroundBrush: Brush? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    val cardShape = if (isPreview) PreviewWidgetCardShape else HomeWidgetCardShape
    val cardFill = if (palette.isDark) DarkWidgetCardFill else LightWidgetCardFill
    val hasCustomBrush = backgroundBrush != null
    val rimBrush = remember(palette.isDark, hasCustomBrush) {
        when {
            hasCustomBrush -> Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.10f),
                ),
            )
            palette.isDark -> Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
            else -> Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.88f),
                    Color(0xFF11161F).copy(alpha = 0.12f),
                ),
            )
        }
    }
    val topSheenColor = when {
        hasCustomBrush -> Color(0x1EFFFFFF)
        palette.isDark -> Color(0x14FFFFFF)
        else -> Color(0x2EFFFFFF)
    }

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
            .then(
                if (backgroundBrush != null) {
                    Modifier.background(backgroundBrush)
                } else {
                    Modifier.background(cardFill)
                },
            )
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
    val shared = LocalAuroraSystemClockBattery.current?.value
    if (shared != null) {
        // Single launcher-wide ticker: derive the snapshot instead of registering another receiver.
        return remember(context, shared.epochMinute, shared.refreshNonce) { captureClockSnapshot(context) }
    }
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

private fun tryStartWidgetActivity(context: Context, intent: Intent): Boolean {
    val flagged = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        context.startActivity(flagged)
        true
    }.getOrDefault(false)
}

private fun launchClockApp(context: Context) {
    if (tryStartWidgetActivity(context, DefaultAppResolver(context).createClockLaunchIntent())) return
    if (tryStartWidgetActivity(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))) return
    if (tryStartWidgetActivity(context, Intent(AlarmClock.ACTION_SHOW_TIMERS))) return

    val pm = context.packageManager
    val alarmPkg = runCatching {
        pm.resolveActivity(Intent(AlarmClock.ACTION_SET_ALARM), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
    }.getOrNull()
    if (!alarmPkg.isNullOrBlank()) {
        val launchIntent = runCatching { pm.getLaunchIntentForPackage(alarmPkg) }.getOrNull()
        if (launchIntent != null && tryStartWidgetActivity(context, launchIntent)) return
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
        val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
        if (launchIntent != null && tryStartWidgetActivity(context, launchIntent)) return
    }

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
        val directIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(clockCandidate.activityInfo.packageName, clockCandidate.activityInfo.name)
        if (tryStartWidgetActivity(context, directIntent)) return
    }

    tryStartWidgetActivity(context, Intent(Settings.ACTION_DATE_SETTINGS))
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
        onClick = { launchClockApp(context) },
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
    val shared = LocalAuroraSystemClockBattery.current?.value
    if (shared != null) {
        return remember(shared.epochDay, shared.epochMinute, shared.refreshNonce) { LocalDate.now() }
    }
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
                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> refreshDate()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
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

private fun launchCalendarApp(context: Context) {
    if (tryStartWidgetActivity(context, DefaultAppResolver(context).createCalendarLaunchIntent())) return
    val primary = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
    if (tryStartWidgetActivity(context, primary)) return

    val timeUriFallback = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
    }
    if (tryStartWidgetActivity(context, timeUriFallback)) return

    if (tryStartWidgetActivity(context, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI))) return

    val pm = context.packageManager
    val resolvedPkg = runCatching {
        pm.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName
    }.getOrNull()
    if (!resolvedPkg.isNullOrBlank()) {
        val launchIntent = runCatching { pm.getLaunchIntentForPackage(resolvedPkg) }.getOrNull()
        if (launchIntent != null && tryStartWidgetActivity(context, launchIntent)) return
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
        val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
        if (launchIntent != null && tryStartWidgetActivity(context, launchIntent)) return
    }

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
        val directIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(calendarCandidate.activityInfo.packageName, calendarCandidate.activityInfo.name)
        tryStartWidgetActivity(context, directIntent)
    }
}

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
        onClick = { launchCalendarApp(context) },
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
    val locale = Locale.getDefault()
    val weekdayHeaders = remember(locale) { narrowWeekdayHeadersSundayFirst(locale) }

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
                weekdayHeaders.forEachIndexed { idx, letter ->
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
    val shared = if (isPreview) null else LocalAuroraSystemClockBattery.current?.value
    val useShared = shared != null
    var telemetry by remember {
        when {
            // Static preview values: no Binder/StatFs IPC inside the widget picker.
            isPreview -> mutableStateOf(
                IosDeviceTelemetry(
                    batteryPercent = 85,
                    isCharging = false,
                    ramFreeFraction = 0.62f,
                    ramFreeLabel = "4.8 GB",
                    storageFreeFraction = 0.54f,
                    storageFreeLabel = "64 GB",
                    memoryReady = true,
                ),
            )
            shared != null -> mutableStateOf(
                IosDeviceTelemetry(
                    batteryPercent = shared.batteryPercent,
                    isCharging = shared.isCharging,
                ),
            )
            else -> {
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
        }
    }

    var onStartRefreshEpoch by remember { mutableIntStateOf(0) }

    if (!isPreview) {
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(context, lifecycleOwner, useShared) {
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
                if (!useShared) {
                    val sticky = runCatching {
                        ContextCompat.registerReceiver(
                            context,
                            receiver,
                            filter,
                            ContextCompat.RECEIVER_NOT_EXPORTED,
                        ).also { registered = true }
                    }.getOrNull()
                    val updated = parseBatteryFromIntent(sticky, telemetry)
                    if (updated != telemetry) telemetry = updated
                }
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

    LaunchedEffect(needsSystemStats, onStartRefreshEpoch, isPreview) {
        if (!needsSystemStats || isPreview) return@LaunchedEffect
        // ON_START bumps the epoch right after composition, so skip the redundant epoch-0 IO pass.
        if (onStartRefreshEpoch == 0) return@LaunchedEffect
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

    if (shared == null) return telemetry
    val sharedPercent = shared.batteryPercent ?: telemetry.batteryPercent
    return telemetry.copy(
        batteryPercent = sharedPercent,
        isCharging = shared.isCharging,
        isFull = shared.isCharging && sharedPercent == 100,
    )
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
    customAppLabels: Map<String, String> = emptyMap(),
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
                                        key(app.key) {
                                            IosSuggestedAppTile(
                                                app = app,
                                                label = customAppLabels[app.key.asCompactKey()]
                                                    ?.trim()
                                                    ?.takeIf { it.isNotEmpty() }
                                                    ?: app.label,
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosSuggestedAppTile(
    app: AppEntry,
    label: String,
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
            sizePx = if (isPreview) {
                IconCacheAndLoader.MINI_ICON_SIZE_PX
            } else {
                IconCacheAndLoader.DEFAULT_ICON_SIZE_PX
            },
        )
    } else {
        null
    }

    val initial = remember(label) {
        label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "A"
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
                            onClickLabel = label,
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
                if (!isPreview) contentDescription = label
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
                text = label,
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

    val fontScale = LocalConfiguration.current.fontScale
    val bodyClickModifier = if (!isEditMode && !isPreview) {
        Modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = addNoteCd,
            onClick = { showNotesDialog = true },
            onLongClick = onLongClick,
        )
    } else {
        Modifier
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
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(bodyClickModifier)
                    .padding(
                        horizontal = if (isPreview) 10.dp else 16.dp,
                        vertical = if (isPreview) 5.dp else 7.dp,
                    ),
            ) {
                val maxVisibleRows = if (isPreview) {
                    if (spanY >= 3) 4 else 2
                } else {
                    computeNotesMaxVisibleRows(
                        availableHeightDp = maxHeight.value,
                        totalNotes = quickNotes.size,
                        fontScale = fontScale,
                    )
                }
                Column(modifier = Modifier.fillMaxSize()) {
                if (quickNotes.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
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
                        key(note.id) {
                            IosNoteRowItem(
                                note = note,
                                checkGold = checkGold,
                                compact = isPreview,
                                interactive = !isEditMode && !isPreview,
                                onToggle = { onToggleQuickNote(note.id) },
                                onLongClick = onLongClick,
                            )
                        }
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
                        Text(
                            text = stringResource(R.string.ios_widget_notes_more_count, overflowCount),
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = if (isPreview) 8.sp else 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = checkGold,
                            maxLines = 1,
                            modifier = Modifier
                                .then(
                                    if (!isEditMode && !isPreview) {
                                        Modifier.combinedClickable(
                                            role = Role.Button,
                                            onClick = { showNotesDialog = true },
                                            onLongClick = onLongClick,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(
                                    top = if (isPreview) 2.dp else 4.dp,
                                    bottom = if (isPreview) 0.dp else 4.dp,
                                    end = if (isPreview) 0.dp else 8.dp,
                                ),
                        )
                    }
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
    var draftText by rememberSaveable { mutableStateOf("") }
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
                          key(note.id) {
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

// ============================================================================
// 6. iOS WORLD CLOCK WIDGET (2x2 & 4x2)
// ============================================================================

@Composable
private fun rememberIosWorldClockNow(
    context: Context,
    isPreview: Boolean,
): ZonedDateTime {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    val shared = LocalAuroraSystemClockBattery.current?.value
    if (shared != null) {
        return remember(shared.epochMinute, shared.refreshNonce) { ZonedDateTime.now() }
    }
    if (isPreview) return now

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(context, lifecycleOwner) {
        val mainHandler = Handler(Looper.getMainLooper())
        var registered = false
        var lifecycleActive = false

        fun refreshNow() {
            now = ZonedDateTime.now()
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
    return now
}

@Immutable
private data class WorldClockCitySlot(
    val zoneId: String,
    val code: String,
    val hour24: Int,
    val minute: Int,
    val isDaytime: Boolean,
    val formattedDigital: String,
    val meridiem: String,
    val offsetLabel: String,
)

@Composable
fun IosWorldClockWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    worldClockZones: List<String>,
    onUpdateWorldClockZones: (List<String>) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val palette = AuroraTheme.palette
    val now = rememberIosWorldClockNow(context = context, isPreview = isPreview)
    val locale = Locale.getDefault()
    val is24Hour = remember(context, now) {
        runCatching { AndroidDateFormat.is24HourFormat(context) }.getOrDefault(true)
    }
    val timeFormatter = remember(is24Hour, locale) {
        DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm", locale)
    }
    val meridiemFormatter = remember(locale) { DateTimeFormatter.ofPattern("a", locale) }
    val localZoneId = now.zone.id
    val localOffsetSeconds = now.offset.totalSeconds
    val zoneIds = remember(worldClockZones, localZoneId) {
        resolveWorldClockZoneIds(worldClockZones, localZoneId)
    }
    val citySlots = remember(now, zoneIds, timeFormatter, meridiemFormatter, is24Hour) {
        zoneIds.map { id ->
            val zoned = runCatching { now.withZoneSameInstant(ZoneId.of(id)) }.getOrDefault(now)
            WorldClockCitySlot(
                zoneId = id,
                code = worldClockCityCode(id, localZoneId),
                hour24 = zoned.hour,
                minute = zoned.minute,
                isDaytime = isWorldClockDaytime(zoned.hour),
                formattedDigital = zoned.format(timeFormatter),
                meridiem = if (is24Hour) "" else zoned.format(meridiemFormatter).uppercase(locale),
                offsetLabel = formatWorldClockHourOffset(zoned.offset.totalSeconds, localOffsetSeconds),
            )
        }
    }

    var showCityDialog by remember { mutableStateOf(false) }
    val isWide = spanX >= 3
    val titleText = stringResource(DesignR.string.ios_widget_world_clock_title)
    val localLabel = stringResource(DesignR.string.ios_widget_world_clock_local)

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = "$titleText, $localLabel",
        onClick = { showCityDialog = true },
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
            if (isWide) {
                val isTightWide = isPreview || availH < 94.dp || availW < 270.dp
                val dialSize = minOf(availH * 0.54f, (availW / 4f) - if (isTightWide) 6.dp else 10.dp)
                    .coerceIn(22.dp, 68.dp)
                val codeSp = if (isTightWide) 8.5.sp else 11.5.sp
                val offsetSp = if (isTightWide) 7.5.sp else 9.5.sp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    citySlots.take(4).forEach { slot ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = if (isTightWide) 1.dp else 2.dp),
                        ) {
                            IosMiniWorldClockDial(
                                hour24 = slot.hour24,
                                minute = slot.minute,
                                isDaytime = slot.isDaytime,
                                modifier = Modifier.size(dialSize),
                            )
                            Spacer(Modifier.height(if (isPreview) 3.dp else 6.dp))
                            val isLocalSlot = slot.zoneId == localZoneId
                            WorldClockCodeLabel(
                                code = slot.code,
                                isLocal = isLocalSlot,
                                fontSize = codeSp,
                                letterSpacing = 0.4.sp,
                                isDark = palette.isDark,
                                textColor = palette.onSurface,
                            )
                            Text(
                                text = slot.offsetLabel,
                                style = AuroraTypography.labelSmall.copy(
                                    fontSize = offsetSp,
                                    lineHeight = (offsetSp.value * 1.2f).sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (isLocalSlot) {
                                    if (palette.isDark) IosClockOrange else IosClockOrangeLightText
                                } else {
                                    palette.onSurfaceSecondary
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                val isTightSquare = isPreview || availH < 96.dp || availW < 130.dp
                val dialSize = minOf(availH * 0.34f, availW * 0.28f).coerceIn(22.dp, 46.dp)
                val codeSp = if (isTightSquare) 9.sp else 12.sp
                val offsetSp = if (isTightSquare) 7.5.sp else 9.5.sp
                val timeSp = if (isTightSquare) 12.sp else 15.5.sp
                val ruleColor = palette.outline.copy(alpha = 0.22f)
                val dualSlots = citySlots.take(2)
                Column(
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    dualSlots.forEachIndexed { idx, slot ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isTightSquare) 4.dp else 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            IosMiniWorldClockDial(
                                hour24 = slot.hour24,
                                minute = slot.minute,
                                isDaytime = slot.isDaytime,
                                modifier = Modifier.size(dialSize),
                            )
                            Column(
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.weight(1f),
                            ) {
                                val isLocalSlot = slot.zoneId == localZoneId
                                WorldClockCodeLabel(
                                    code = slot.code,
                                    isLocal = isLocalSlot,
                                    fontSize = codeSp,
                                    letterSpacing = 0.3.sp,
                                    isDark = palette.isDark,
                                    textColor = palette.onSurface,
                                    centered = false,
                                )
                                Text(
                                    text = slot.offsetLabel,
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = offsetSp,
                                        lineHeight = (offsetSp.value * 1.2f).sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (isLocalSlot) {
                                        if (palette.isDark) IosClockOrange else IosClockOrangeLightText
                                    } else {
                                        palette.onSurfaceSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = slot.formattedDigital,
                                    style = AuroraTypography.titleSmall.copy(
                                        fontSize = timeSp,
                                        lineHeight = (timeSp.value * 1.1f).sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (slot.meridiem.isNotEmpty()) {
                                    Text(
                                        text = slot.meridiem,
                                        style = AuroraTypography.labelSmall.copy(
                                            fontSize = (offsetSp.value).sp,
                                            lineHeight = (offsetSp.value * 1.1f).sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = palette.onSurfaceSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        if (idx == 0 && dualSlots.size > 1) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(ruleColor),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCityDialog && !isPreview) {
        IosWorldClockDialog(
            localZoneId = localZoneId,
            activeZones = zoneIds,
            onSelectZones = { zones ->
                onUpdateWorldClockZones(zones)
                showCityDialog = false
            },
            onOpenClock = {
                showCityDialog = false
                launchClockApp(context)
            },
            onDismiss = { showCityDialog = false },
        )
    }
}

@Composable
private fun WorldClockCodeLabel(
    code: String,
    isLocal: Boolean,
    fontSize: TextUnit,
    letterSpacing: TextUnit,
    isDark: Boolean,
    textColor: Color,
    centered: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
    ) {
        if (isLocal) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (isDark) IosClockOrange else IosClockOrangeLightText),
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = code,
            style = AuroraTypography.labelMedium.copy(
                fontSize = fontSize,
                lineHeight = (fontSize.value * 1.2f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = letterSpacing,
                fontFeatureSettings = "tnum",
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IosMiniWorldClockDial(
    hour24: Int,
    minute: Int,
    isDaytime: Boolean,
    modifier: Modifier = Modifier,
) {
    val dialFill = if (isDaytime) Color(0xFFFBF9F4) else Color(0xFF0E131D)
    val dialRing = if (isDaytime) Color(0x2B11161F) else Color.White.copy(alpha = 0.20f)
    val tickColor = if (isDaytime) Color(0xFF1D2430) else Color(0xFFDCE3EF)
    val handColor = if (isDaytime) Color(0xFF141A24) else Color(0xFFF6F8FC)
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
            style = Stroke(width = 0.9.dp.toPx()),
        )

        val outerR = radius * 0.88f
        val majorInnerR = radius * 0.72f
        val minorInnerR = radius * 0.79f
        val majorStroke = (radius * 0.068f).coerceIn(1.1f, 2.4f)
        val minorStroke = (radius * 0.042f).coerceIn(0.8f, 1.6f)

        for (h in 0 until 12) {
            val rad = (h * 30.0 - 90.0) * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val isQuarter = h % 3 == 0
            val innerR = if (isQuarter) majorInnerR else minorInnerR
            drawLine(
                color = if (isQuarter) tickColor else tickColor.copy(alpha = 0.55f),
                start = Offset(cx + cosA * innerR, cy + sinA * innerR),
                end = Offset(cx + cosA * outerR, cy + sinA * outerR),
                strokeWidth = if (isQuarter) majorStroke else minorStroke,
                cap = StrokeCap.Round,
            )
        }

        val hourRad = (hourAngleDeg - 90.0) * (PI / 180.0)
        val hourCos = cos(hourRad).toFloat()
        val hourSin = sin(hourRad).toFloat()
        drawLine(
            color = handColor,
            start = Offset(cx - hourCos * (radius * 0.12f), cy - hourSin * (radius * 0.12f)),
            end = Offset(cx + hourCos * (radius * 0.46f), cy + hourSin * (radius * 0.46f)),
            strokeWidth = (radius * 0.11f).coerceIn(1.8f, 4.2f),
            cap = StrokeCap.Round,
        )

        val minRad = (minuteAngleDeg - 90.0) * (PI / 180.0)
        val minCos = cos(minRad).toFloat()
        val minSin = sin(minRad).toFloat()
        drawLine(
            color = handColor,
            start = Offset(cx - minCos * (radius * 0.14f), cy - minSin * (radius * 0.14f)),
            end = Offset(cx + minCos * (radius * 0.68f), cy + minSin * (radius * 0.68f)),
            strokeWidth = (radius * 0.075f).coerceIn(1.3f, 3.0f),
            cap = StrokeCap.Round,
        )

        val pinRadius = (radius * 0.105f).coerceIn(2.0f, 4.2f)
        drawCircle(color = IosClockOrange, radius = pinRadius, center = center)
        drawCircle(color = dialFill, radius = pinRadius * 0.36f, center = center)
    }
}

@Composable
private fun IosWorldClockDialog(
    localZoneId: String,
    activeZones: List<String>,
    onSelectZones: (List<String>) -> Unit,
    onOpenClock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val globalZones = remember(localZoneId) {
        buildWorldClockPresetZones(
            localZoneId = localZoneId,
            preferredZones = listOf("Asia/Tokyo", "Europe/London", "America/New_York"),
            fallbackZones = listOf("Asia/Singapore", "Australia/Sydney"),
        )
    }
    val asiaZones = remember(localZoneId) {
        buildWorldClockPresetZones(
            localZoneId = localZoneId,
            preferredZones = listOf("Asia/Singapore", "Asia/Tokyo", "Australia/Sydney"),
            fallbackZones = listOf("Asia/Seoul", "Asia/Hong_Kong"),
        )
    }
    val europeZones = remember(localZoneId) {
        buildWorldClockPresetZones(
            localZoneId = localZoneId,
            preferredZones = listOf("Asia/Dubai", "Europe/London", "America/Los_Angeles"),
            fallbackZones = listOf("Europe/Paris", "America/New_York"),
        )
    }
    val presets = listOf(
        stringResource(DesignR.string.ios_widget_world_clock_preset_global) to globalZones,
        stringResource(DesignR.string.ios_widget_world_clock_preset_asia) to asiaZones,
        stringResource(DesignR.string.ios_widget_world_clock_preset_europe) to europeZones,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surface,
        modifier = Modifier
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
            .widthIn(max = 400.dp)
            .fillMaxWidth(),
        title = {
            Text(
                text = stringResource(DesignR.string.ios_widget_world_clock_dialog_title),
                style = AuroraTypography.titleMedium,
                color = palette.onSurface,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                presets.forEach { (label, zones) ->
                    val isSelected = activeZones == zones
                    val rowShape = RoundedCornerShape(AuroraRadii.input)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget)
                            .clip(rowShape)
                            .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else palette.surfaceVariant)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) palette.accent else palette.outline.copy(alpha = 0.25f),
                                shape = rowShape,
                            )
                            .auroraFocusRing(rowShape)
                            .clickable(role = Role.RadioButton) { onSelectZones(zones) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = label,
                            style = AuroraTypography.bodyMedium,
                            color = palette.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenClock) {
                Text(
                    text = stringResource(DesignR.string.ios_widget_world_clock_open_clock),
                    color = palette.onSurface,
                    fontWeight = FontWeight.Medium,
                )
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

// ============================================================================
// 7. iOS PHOTOS WIDGET (2x2, 4x2, 4x4)
// ============================================================================

private val AuroraPhotoStarCoords = listOf(
    Triple(0.14f, 0.13f, 1.3f),
    Triple(0.26f, 0.20f, 0.9f),
    Triple(0.41f, 0.11f, 1.5f),
    Triple(0.58f, 0.17f, 1.0f),
    Triple(0.73f, 0.12f, 1.4f),
    Triple(0.86f, 0.21f, 1.1f),
    Triple(0.19f, 0.29f, 0.8f),
    Triple(0.66f, 0.26f, 0.9f),
    Triple(0.91f, 0.10f, 1.2f),
)

private const val WIDGET_PHOTO_CACHE_MAX_BYTES = 5 * 1024 * 1024

private val WidgetPhotoBitmapCache = object : LruCache<String, ImageBitmap>(WIDGET_PHOTO_CACHE_MAX_BYTES) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        (value.width * value.height * 4).coerceAtLeast(1)
}

internal fun bucketWidgetPhotoDecodePx(rawMaxPx: Int): Int = when {
    rawMaxPx <= 0 -> 512
    rawMaxPx <= 420 -> 420
    rawMaxPx <= 640 -> 640
    rawMaxPx <= 840 -> 840
    else -> MAX_WIDGET_PHOTO_DIMENSION_PX
}

private fun deleteWidgetPhotoFileIfOwned(context: Context, path: String?) {
    deleteWidgetPhotoFileIfOwnedInDir(context.filesDir, path)
}

internal fun deleteWidgetPhotoFileIfOwnedInDir(filesDir: File, path: String?) {
    if (path.isNullOrBlank()) return
    runCatching {
        val photosDir = File(filesDir, "widget_photos").canonicalFile
        val candidate = File(path).canonicalFile
        if (candidate.parentFile == photosDir && candidate.isFile) {
            candidate.delete()
        }
    }
}

internal fun removeWidgetPhotoFromConfig(
    dialogScope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    deleteOwnedPhoto: () -> Unit,
    evictPhotoCache: () -> Unit,
    onSaveClearedConfig: () -> Unit,
) {
    dialogScope.launch {
        withContext(ioDispatcher) {
            deleteOwnedPhoto()
        }
        evictPhotoCache()
        onSaveClearedConfig()
    }
}

private fun decodeWidgetPhotoOffMain(
    path: String,
    updatedAtEpochMs: Long,
    maxDecodePx: Int,
): ImageBitmap? = runCatching {
    val safeMaxPx = maxDecodePx.coerceIn(256, MAX_WIDGET_PHOTO_DIMENSION_PX)
    val cacheKey = "$path|$updatedAtEpochMs|$safeMaxPx"
    WidgetPhotoBitmapCache.get(cacheKey)?.let { return@runCatching it }

    val file = File(path)
    if (!file.isFile || file.length() <= 0L) return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val sampleSize = computePhotoInSampleSize(bounds.outWidth, bounds.outHeight, safeMaxPx)
    val decoded = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    ) ?: return@runCatching null
    val imageBitmap = decoded.asImageBitmap()
    WidgetPhotoBitmapCache.put(cacheKey, imageBitmap)
    imageBitmap
}.getOrNull()

private fun decodeImportedPhotoBitmap(tempFile: File): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decodedViaImageDecoder = runCatching {
            val source = ImageDecoder.createSource(tempFile)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val srcW = info.size.width
                val srcH = info.size.height
                val longest = max(srcW, srcH)
                if (longest > MAX_WIDGET_PHOTO_DIMENSION_PX && srcW > 0 && srcH > 0) {
                    val ratio = MAX_WIDGET_PHOTO_DIMENSION_PX.toFloat() / longest.toFloat()
                    val targetW = (srcW * ratio).roundToInt().coerceAtLeast(1)
                    val targetH = (srcH * ratio).roundToInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                }
            }
        }.getOrNull()
        if (decodedViaImageDecoder != null) return decodedViaImageDecoder
    }

    val orientation = runCatching {
        ExifInterface(tempFile.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val sampleSize = computePhotoInSampleSize(bounds.outWidth, bounds.outHeight, MAX_WIDGET_PHOTO_DIMENSION_PX)
    val decoded = BitmapFactory.decodeFile(
        tempFile.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    ) ?: return null

    return applyWidgetPhotoExif(decoded, orientation)
}

private fun importWidgetPhotoFromUriOffMain(context: Context, uri: Uri): String? = runCatching {
    val tempFile = File(context.cacheDir, "ios_photo_widget_staging_${System.currentTimeMillis()}.tmp")
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                var totalBytes = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    totalBytes += count
                    if (totalBytes > MAX_WIDGET_PHOTO_SOURCE_BYTES) {
                        return@runCatching null
                    }
                    output.write(buffer, 0, count)
                }
            }
        } ?: return@runCatching null

        val oriented = decodeImportedPhotoBitmap(tempFile) ?: return@runCatching null
        val longest = max(oriented.width, oriented.height)
        val finalBitmap = if (longest > MAX_WIDGET_PHOTO_DIMENSION_PX) {
            val ratio = MAX_WIDGET_PHOTO_DIMENSION_PX.toFloat() / longest.toFloat()
            val targetW = (oriented.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (oriented.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also { scaled ->
                if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
            }
        } else {
            oriented
        }

        val targetDir = File(context.filesDir, "widget_photos").apply { mkdirs() }
        val fileStamp = System.currentTimeMillis()
        val targetFile = File(targetDir, "widget_photo_${fileStamp}.jpg")
        val stagingOut = File(targetDir, "widget_photo_${fileStamp}.jpg.tmp")
        try {
            FileOutputStream(stagingOut).use { out ->
                val ok = finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                if (!ok) return@runCatching null
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!stagingOut.renameTo(targetFile)) {
                stagingOut.copyTo(targetFile, overwrite = true)
                stagingOut.delete()
            }
            // Remove older photos inside our private widget_photos folder to avoid storage bloat.
            targetDir.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.absolutePath != targetFile.absolutePath) {
                    runCatching { existing.delete() }
                }
            }
            WidgetPhotoBitmapCache.evictAll()
            targetFile.absolutePath
        } finally {
            if (!finalBitmap.isRecycled) {
                finalBitmap.recycle()
            }
            if (stagingOut.exists()) {
                stagingOut.delete()
            }
        }
    } finally {
        if (tempFile.exists()) {
            tempFile.delete()
        }
    }
}.getOrNull()

private fun applyWidgetPhotoExif(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.postRotate(180f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        else -> return source
    }
    return runCatching {
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (transformed !== source && !source.isRecycled) {
            source.recycle()
        }
        transformed
    }.getOrDefault(source)
}

@Composable
fun IosPhotosWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    photoWidget: PhotoWidgetConfig,
    onUpdatePhotoWidget: (PhotoWidgetConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val today = rememberIosCalendarDate(context = context, isPreview = isPreview)
    val locale = Locale.getDefault()
    val dateSubtitle = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("MMMM d", locale))
    }
    val featuredLabel = stringResource(DesignR.string.ios_widget_photos_featured)
    val displayCaption = photoWidget.caption.trim().ifEmpty { featuredLabel }
    val cdText = stringResource(DesignR.string.ios_widget_photos_title)

    var showPhotoDialog by remember { mutableStateOf(false) }

    val legibilityScrim = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.48f to Color.Transparent,
            0.76f to Color(0x66060912),
            1.0f to Color(0xC2060912),
        )
    }

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = cdText,
        onClick = { showPhotoDialog = true },
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val maxDecodePx = remember(maxWidth, maxHeight, density) {
                val rawPx = with(density) { maxOf(maxWidth.roundToPx(), maxHeight.roundToPx()) }
                bucketWidgetPhotoDecodePx(rawPx)
            }
            val photoPath = photoWidget.imagePath?.trim().takeIf { !it.isNullOrEmpty() }
            val cacheKey = if (!isPreview && photoPath != null) {
                "$photoPath|${photoWidget.updatedAtEpochMs}|$maxDecodePx"
            } else {
                null
            }
            var decodedPhoto by remember(cacheKey) {
                mutableStateOf(cacheKey?.let { WidgetPhotoBitmapCache.get(it) })
            }

            LaunchedEffect(photoWidget.imagePath, photoWidget.updatedAtEpochMs, maxDecodePx, isPreview) {
                val path = photoWidget.imagePath?.trim()
                if (isPreview || path.isNullOrEmpty()) {
                    decodedPhoto = null
                    return@LaunchedEffect
                }
                val loaded = withContext(Dispatchers.IO) {
                    decodeWidgetPhotoOffMain(
                        path = path,
                        updatedAtEpochMs = photoWidget.updatedAtEpochMs,
                        maxDecodePx = maxDecodePx,
                    )
                }
                decodedPhoto = loaded
            }

            val img = decodedPhoto
            if (img != null && !isPreview) {
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AuroraScenicPhotoArtwork(modifier = Modifier.fillMaxSize())
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(legibilityScrim),
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isPreview) 8.dp else 14.dp,
                        vertical = if (isPreview) 7.dp else 12.dp,
                    ),
            ) {
                Text(
                    text = displayCaption,
                    style = AuroraTypography.titleSmall.copy(
                        fontSize = when {
                            isPreview -> 9.5.sp
                            spanX >= 3 && spanY >= 3 -> 17.sp
                            else -> 14.sp
                        },
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = dateSubtitle,
                    style = AuroraTypography.labelSmall.copy(
                        fontSize = if (isPreview) 8.sp else 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showPhotoDialog && !isPreview) {
        IosPhotosConfigDialog(
            initialConfig = photoWidget,
            onSave = { updated ->
                onUpdatePhotoWidget(updated)
                showPhotoDialog = false
            },
            onShowMessage = onShowMessage,
            onDismiss = { showPhotoDialog = false },
        )
    }
}

@Composable
private fun AuroraScenicPhotoArtwork(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep dusk sky gradient
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color(0xFF0A1026),
                0.34f to Color(0xFF1D2452),
                0.62f to Color(0xFF6B3C6E),
                0.82f to Color(0xFFDF7A57),
                1.0f to Color(0xFFF3B870),
            ),
            size = size,
        )

        // Warm sunset radial glow above horizon
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xA6FFD699),
                    Color(0x4DFF8A5B),
                    Color.Transparent,
                ),
                center = Offset(w * 0.68f, h * 0.58f),
                radius = max(w, h) * 0.52f,
            ),
            radius = max(w, h) * 0.52f,
            center = Offset(w * 0.68f, h * 0.58f),
        )

        // Subtle northern aurora ribbon
        val auroraPath = Path().apply {
            moveTo(-w * 0.08f, h * 0.36f)
            cubicTo(w * 0.25f, h * 0.14f, w * 0.58f, h * 0.44f, w * 1.08f, h * 0.20f)
            lineTo(w * 1.08f, h * 0.34f)
            cubicTo(w * 0.56f, h * 0.55f, w * 0.26f, h * 0.28f, -w * 0.08f, h * 0.48f)
            close()
        }
        drawPath(
            path = auroraPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0x2E32D7C0),
                    Color(0x4764D2FF),
                    Color(0x2AA78BFA),
                ),
            ),
        )

        // Crisp starlight specks in upper sky
        AuroraPhotoStarCoords.forEach { (nx, ny, radiusDp) ->
            drawCircle(
                color = Color.White.copy(alpha = 0.78f),
                radius = radiusDp.dp.toPx() * 0.7f,
                center = Offset(w * nx, h * ny),
            )
        }

        // Distant mountain ridge
        val farRidge = Path().apply {
            moveTo(0f, h * 0.68f)
            lineTo(w * 0.18f, h * 0.54f)
            lineTo(w * 0.38f, h * 0.63f)
            lineTo(w * 0.60f, h * 0.49f)
            lineTo(w * 0.82f, h * 0.60f)
            lineTo(w, h * 0.53f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = farRidge,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF3A2D5C), Color(0xFF1F1C3A)),
                startY = h * 0.48f,
                endY = h,
            ),
        )

        // Mid-ground peaks
        val midRidge = Path().apply {
            moveTo(0f, h * 0.74f)
            lineTo(w * 0.26f, h * 0.60f)
            lineTo(w * 0.48f, h * 0.71f)
            lineTo(w * 0.74f, h * 0.58f)
            lineTo(w, h * 0.70f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = midRidge,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF231D3F), Color(0xFF121226)),
                startY = h * 0.58f,
                endY = h,
            ),
        )

        // Foreground deep obsidian ridge
        val nearRidge = Path().apply {
            moveTo(0f, h * 0.82f)
            lineTo(w * 0.22f, h * 0.74f)
            lineTo(w * 0.54f, h * 0.85f)
            lineTo(w * 0.84f, h * 0.73f)
            lineTo(w, h * 0.80f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = nearRidge, color = Color(0xFF0B0E1A))
    }
}

@Composable
private fun IosPhotosConfigDialog(
    initialConfig: PhotoWidgetConfig,
    onSave: (PhotoWidgetConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = AuroraTheme.palette
    val scope = rememberCoroutineScope()
    var draftImagePath by remember(initialConfig) { mutableStateOf(initialConfig.imagePath) }
    var draftCaption by remember(initialConfig) { mutableStateOf(initialConfig.caption) }
    var isImporting by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        scope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                importWidgetPhotoFromUriOffMain(context, uri)
            }
            isImporting = false
            if (savedPath != null) {
                draftImagePath = savedPath
                onSave(
                    PhotoWidgetConfig(
                        imagePath = savedPath,
                        caption = draftCaption.trim(),
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            } else {
                onShowMessage(context.getString(DesignR.string.widgets_error_card))
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surface,
        modifier = Modifier
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
            .widthIn(max = 400.dp)
            .fillMaxWidth(),
        title = {
            Text(
                text = stringResource(DesignR.string.ios_widget_photos_dialog_title),
                style = AuroraTypography.titleMedium,
                color = palette.onSurface,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = {
                        runCatching {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        }.onFailure {
                            onShowMessage(context.getString(DesignR.string.ios_widget_photos_picker_unavailable))
                        }
                    },
                    enabled = !isImporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    shape = RoundedCornerShape(AuroraRadii.input),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(DesignR.string.ios_widget_photos_pick_action),
                        style = AuroraTypography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (!draftImagePath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            val previousPath = draftImagePath
                            draftImagePath = null
                            removeWidgetPhotoFromConfig(
                                dialogScope = scope,
                                deleteOwnedPhoto = { deleteWidgetPhotoFileIfOwned(context, previousPath) },
                                evictPhotoCache = { WidgetPhotoBitmapCache.evictAll() },
                                onSaveClearedConfig = {
                                    onSave(
                                        PhotoWidgetConfig(
                                            imagePath = null,
                                            caption = draftCaption.trim(),
                                            updatedAtEpochMs = System.currentTimeMillis(),
                                        ),
                                    )
                                },
                            )
                        },
                        enabled = !isImporting,
                        shape = RoundedCornerShape(AuroraRadii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AuroraSpacing.minTouchTarget),
                    ) {
                        Text(
                            text = stringResource(DesignR.string.ios_widget_photos_reset_action),
                            style = AuroraTypography.labelLarge,
                            color = palette.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                OutlinedTextField(
                    value = draftCaption,
                    onValueChange = { draftCaption = it.take(60) },
                    enabled = !isImporting,
                    label = {
                        Text(
                            text = stringResource(DesignR.string.ios_widget_photos_caption_hint),
                            style = AuroraTypography.bodySmall,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AuroraRadii.input),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.outline.copy(alpha = 0.45f),
                        focusedTextColor = palette.onSurface,
                        unfocusedTextColor = palette.onSurface,
                        cursorColor = palette.accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isImporting,
                onClick = onDismiss,
            ) {
                Text(
                    text = stringResource(DesignR.string.action_cancel),
                    color = palette.onSurfaceSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isImporting,
                onClick = {
                    onSave(
                        PhotoWidgetConfig(
                            imagePath = draftImagePath,
                            caption = draftCaption.trim(),
                            updatedAtEpochMs = if (draftImagePath != initialConfig.imagePath) {
                                System.currentTimeMillis()
                            } else {
                                initialConfig.updatedAtEpochMs
                            },
                        ),
                    )
                },
            ) {
                Text(
                    text = stringResource(DesignR.string.ios_widget_photos_save),
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

// ============================================================================
// 8. iOS MEDIA CONTROLS WIDGET (2x2 & 4x2)
// ============================================================================

private fun hasMediaPlaybackUsage(configs: List<AudioPlaybackConfiguration>?): Boolean =
    configs.orEmpty().any { cfg ->
        val usage = cfg.audioAttributes.usage
        usage == AudioAttributes.USAGE_MEDIA ||
            usage == AudioAttributes.USAGE_GAME ||
            usage == AudioAttributes.USAGE_UNKNOWN
    }

private fun readIsMusicActive(
    context: Context,
    configs: List<AudioPlaybackConfiguration>? = null,
): Boolean = runCatching {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@runCatching false
    if (!am.isMusicActive) return@runCatching false
    val activeConfigs = configs ?: runCatching { am.activePlaybackConfigurations }.getOrNull()
    if (activeConfigs.isNullOrEmpty()) true else hasMediaPlaybackUsage(activeConfigs)
}.getOrDefault(false)

private fun dispatchMediaKey(context: Context, keyCode: Int) {
    runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@runCatching
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}

private fun launchMusicApp(context: Context) {
    val selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
    if (tryStartWidgetActivity(context, selector)) return

    val pm = context.packageManager
    val knownMusicPackages = listOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.sec.android.app.music",
        "com.miui.player",
        "com.afmobi.boomplayer",
        "com.soundcloud.android",
        "com.maxmpz.audioplayer",
        "com.android.music",
    )
    for (pkg in knownMusicPackages) {
        val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
        if (launchIntent != null && tryStartWidgetActivity(context, launchIntent)) return
    }

    @Suppress("DEPRECATION")
    tryStartWidgetActivity(context, Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosMediaControlsWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isMusicActive by remember {
        mutableStateOf(if (isPreview) false else readIsMusicActive(context))
    }
    val probeJobRef = remember { WidgetPlainRef<Job?>(null) }

    if (!isPreview) {
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(context, lifecycleOwner) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val mainHandler = Handler(Looper.getMainLooper())
            var callbackRegistered = false

            val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    val active = readIsMusicActive(context, configs)
                    if (isMusicActive != active) {
                        isMusicActive = active
                    }
                }
            }

            fun startObserving() {
                if (!callbackRegistered && audioManager != null) {
                    runCatching {
                        audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler)
                        callbackRegistered = true
                    }
                }
                isMusicActive = readIsMusicActive(context)
            }

            fun stopObserving() {
                probeJobRef.value?.cancel()
                probeJobRef.value = null
                if (callbackRegistered && audioManager != null) {
                    runCatching { audioManager.unregisterAudioPlaybackCallback(playbackCallback) }
                    callbackRegistered = false
                }
            }

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> startObserving()
                    Lifecycle.Event.ON_STOP -> stopObserving()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                startObserving()
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                stopObserving()
            }
        }
    }

    val mediaGradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFA2D48),
                Color(0xFFD62B67),
                Color(0xFF592B97),
            ),
        )
    }

    val isWide = spanX >= 3
    val statusLabel = stringResource(
        if (isMusicActive) DesignR.string.ios_widget_media_playing else DesignR.string.ios_widget_media_ready,
    )
    val openMusicLabel = stringResource(DesignR.string.ios_widget_media_open_app)
    val prevCd = stringResource(DesignR.string.ios_widget_media_prev_cd)
    val playPauseCd = stringResource(DesignR.string.ios_widget_media_play_pause_cd)
    val nextCd = stringResource(DesignR.string.ios_widget_media_next_cd)
    val interactive = !isEditMode && !isPreview

    fun triggerTransport(keyCode: Int, optimisticToggle: Boolean = false) {
        dispatchMediaKey(context, keyCode)
        if (optimisticToggle) {
            isMusicActive = !isMusicActive
        }
        probeJobRef.value?.cancel()
        probeJobRef.value = scope.launch {
            delay(280L)
            isMusicActive = readIsMusicActive(context)
            delay(420L)
            isMusicActive = readIsMusicActive(context)
        }
    }

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = statusLabel,
        backgroundBrush = mediaGradient,
        onClick = { launchMusicApp(context) },
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isPreview) 8.dp else 14.dp),
        ) {
            val availH = maxHeight
            if (isWide) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isPreview) 6.dp else 10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(if (isPreview) 24.dp else 38.dp)
                                .clip(RoundedCornerShape(if (isPreview) 7.dp else 11.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .border(
                                    width = 0.75.dp,
                                    color = Color.White.copy(alpha = 0.34f),
                                    shape = RoundedCornerShape(if (isPreview) 7.dp else 11.dp),
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(if (isPreview) 14.dp else 22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = statusLabel,
                                style = AuroraTypography.titleSmall.copy(
                                    fontSize = if (isPreview) 9.5.sp else 14.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!isPreview) {
                                Text(
                                    text = stringResource(DesignR.string.ios_widget_media_title),
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!isPreview) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.20f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = openMusicLabel,
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IosMediaTransportButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescriptionText = prevCd,
                            prominent = false,
                            compact = isPreview,
                            interactive = interactive,
                            onClick = { triggerTransport(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                            onLongClick = onLongClick,
                        )
                        IosMediaTransportButton(
                            icon = if (isMusicActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescriptionText = playPauseCd,
                            prominent = true,
                            compact = isPreview,
                            interactive = interactive,
                            onClick = { triggerTransport(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, optimisticToggle = true) },
                            onLongClick = onLongClick,
                        )
                        IosMediaTransportButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescriptionText = nextCd,
                            prominent = false,
                            compact = isPreview,
                            interactive = interactive,
                            onClick = { triggerTransport(KeyEvent.KEYCODE_MEDIA_NEXT) },
                            onLongClick = onLongClick,
                        )
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (isPreview) 3.dp else 5.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(if (isPreview || availH < 96.dp) 22.dp else 32.dp)
                                .clip(RoundedCornerShape(if (isPreview) 6.dp else 9.dp))
                                .background(Color.White.copy(alpha = 0.22f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(if (isPreview || availH < 96.dp) 13.dp else 18.dp),
                            )
                        }
                        Text(
                            text = statusLabel,
                            style = AuroraTypography.labelLarge.copy(
                                fontSize = if (isPreview || availH < 96.dp) 9.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val slotWidth = this@BoxWithConstraints.maxWidth / 3f
                    val centerVisualSize = if (isPreview) {
                        minOf(24.dp, (slotWidth - 3.dp).coerceAtLeast(18.dp))
                    } else {
                        minOf(42.dp, (slotWidth - 4.dp).coerceAtLeast(24.dp))
                    }
                    val sideVisualSize = if (isPreview) {
                        minOf(20.dp, (slotWidth - 4.dp).coerceAtLeast(16.dp))
                    } else {
                        minOf(36.dp, (slotWidth - 6.dp).coerceAtLeast(22.dp))
                    }
                    val slotMinWidth = if (isPreview) 24.dp else minOf(44.dp, slotWidth)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IosMediaTransportButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescriptionText = prevCd,
                            prominent = false,
                            compact = isPreview,
                            interactive = interactive,
                            onClick = { triggerTransport(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                            onLongClick = onLongClick,
                            visualSizeOverride = sideVisualSize,
                            minTouchWidth = slotMinWidth,
                            modifier = Modifier.weight(1f),
                        )
                        IosMediaTransportButton(
                            icon = if (isMusicActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescriptionText = playPauseCd,
                            prominent = true,
                            compact = isPreview,
                            interactive = interactive,
                            onClick = { triggerTransport(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, optimisticToggle = true) },
                            onLongClick = onLongClick,
                            visualSizeOverride = centerVisualSize,
                            minTouchWidth = slotMinWidth,
                            modifier = Modifier.weight(1f),
                        )
                        IosMediaTransportButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescriptionText = nextCd,
                            prominent = false,
                            compact = isPreview,
                            interactive = interactive,
                            onClick = { triggerTransport(KeyEvent.KEYCODE_MEDIA_NEXT) },
                            onLongClick = onLongClick,
                            visualSizeOverride = sideVisualSize,
                            minTouchWidth = slotMinWidth,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosMediaTransportButton(
    icon: ImageVector,
    contentDescriptionText: String,
    prominent: Boolean,
    compact: Boolean,
    interactive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSizeOverride: Dp? = null,
    minTouchWidth: Dp? = null,
) {
    val touchHeight = if (compact) 26.dp else 44.dp
    val touchWidth = minTouchWidth ?: touchHeight
    val visualSize = visualSizeOverride ?: when {
        compact && prominent -> 24.dp
        compact -> 20.dp
        prominent -> 44.dp
        else -> 36.dp
    }
    val iconSize = when {
        visualSizeOverride != null -> (visualSize * 0.58f).coerceIn(13.dp, if (prominent) 25.dp else 21.dp)
        compact && prominent -> 15.dp
        compact -> 13.dp
        prominent -> 25.dp
        else -> 21.dp
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = touchWidth, minHeight = touchHeight)
            .clip(CircleShape)
            .then(
                if (interactive) {
                    Modifier
                        .auroraFocusRing(CircleShape)
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = contentDescriptionText,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                } else {
                    Modifier
                },
            )
            .semantics {
                if (!compact) contentDescription = contentDescriptionText
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(if (prominent) Color.White else Color.White.copy(alpha = 0.20f)),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (prominent) Color(0xFFD62B67) else Color.White,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

// ============================================================================
// 9. iOS FOCUS TIMER WIDGET (2x2 & 4x2)
// ============================================================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosFocusTimerWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val palette = AuroraTheme.palette
    val reduceMotion = AuroraTheme.reduceMotion
    var totalMinutes by rememberSaveable { mutableIntStateOf(25) }
    var remainingSeconds by rememberSaveable { mutableIntStateOf(25 * 60) }
    var isRunning by rememberSaveable { mutableStateOf(false) }
    var endElapsedRealtimeMs by rememberSaveable { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(isPreview, lifecycleOwner) {
        mutableStateOf(!isPreview && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    if (!isPreview) {
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        isLifecycleStarted = true
                        if (isRunning && endElapsedRealtimeMs > 0L) {
                            val recomputed = computeFocusTimerRemainingSeconds(
                                endElapsedRealtimeMs = endElapsedRealtimeMs,
                                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                            )
                            remainingSeconds = recomputed
                            if (recomputed == 0) {
                                isRunning = false
                                endElapsedRealtimeMs = 0L
                            }
                        }
                    }

                    Lifecycle.Event.ON_STOP -> {
                        isLifecycleStarted = false
                    }

                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    // Runs ONLY while active AND foregrounded (ON_START..ON_STOP); anchored to monotonic elapsedRealtime.
    LaunchedEffect(isRunning, isLifecycleStarted, endElapsedRealtimeMs, isPreview) {
        if (!isRunning || !isLifecycleStarted || isPreview) return@LaunchedEffect
        val deadlineMs = if (endElapsedRealtimeMs > 0L) {
            endElapsedRealtimeMs
        } else {
            computeFocusTimerEndElapsedRealtimeMs(SystemClock.elapsedRealtime(), remainingSeconds).also {
                endElapsedRealtimeMs = it
            }
        }
        while (isRunning && isLifecycleStarted) {
            val nowMs = SystemClock.elapsedRealtime()
            val next = computeFocusTimerRemainingSeconds(deadlineMs, nowMs)
            remainingSeconds = next
            if (next <= 0) {
                isRunning = false
                endElapsedRealtimeMs = 0L
                break
            }
            val msLeft = (deadlineMs - nowMs).coerceAtLeast(0L)
            val delayMs = ((msLeft - 1L) % 1_000L + 1L).coerceIn(50L, 1_000L)
            delay(delayMs)
        }
    }

    val totalSeconds = totalMinutes * 60
    val progress = computeFocusTimerProgress(remainingSeconds, totalSeconds)
    val animatedProgressState = animateFloatAsState(
        targetValue = progress,
        animationSpec = if (reduceMotion || isPreview) snap() else AuroraMotion.snappySpring(),
        label = "iosFocusTimerArc",
    )
    val timeText = formatFocusTimerSeconds(remainingSeconds)
    val statusText = when {
        remainingSeconds == 0 -> stringResource(DesignR.string.ios_widget_timer_done)
        isRunning -> stringResource(DesignR.string.ios_widget_timer_running)
        remainingSeconds < totalSeconds -> stringResource(DesignR.string.ios_widget_timer_paused)
        else -> stringResource(DesignR.string.ios_widget_timer_ready)
    }
    val startCd = stringResource(DesignR.string.ios_widget_timer_start_cd)
    val pauseCd = stringResource(DesignR.string.ios_widget_timer_pause_cd)
    val resetCd = stringResource(DesignR.string.ios_widget_timer_reset_cd)
    val ringAccent = IosClockOrange
    val textAccent = if (palette.isDark) IosClockOrange else IosClockOrangeLightText
    val trackColor = ringAccent.copy(alpha = if (palette.isDark) 0.22f else 0.18f)
    val interactive = !isEditMode && !isPreview
    val isWide = spanX >= 3

    fun selectPreset(minutes: Int) {
        isRunning = false
        endElapsedRealtimeMs = 0L
        totalMinutes = minutes
        remainingSeconds = minutes * 60
    }

    fun toggleStartPause() {
        if (isRunning) {
            if (endElapsedRealtimeMs > 0L) {
                remainingSeconds = computeFocusTimerRemainingSeconds(
                    endElapsedRealtimeMs = endElapsedRealtimeMs,
                    nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                )
            }
            isRunning = false
            endElapsedRealtimeMs = 0L
        } else {
            val startFrom = if (remainingSeconds <= 0) totalMinutes * 60 else remainingSeconds
            remainingSeconds = startFrom
            endElapsedRealtimeMs = computeFocusTimerEndElapsedRealtimeMs(
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                remainingSeconds = startFrom,
            )
            isRunning = true
        }
    }

    fun resetTimer() {
        isRunning = false
        endElapsedRealtimeMs = 0L
        remainingSeconds = totalMinutes * 60
    }

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = "${stringResource(DesignR.string.ios_widget_timer_title)}, $timeText, $statusText",
        onClick = null,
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
            if (isWide) {
                val ringSize = minOf(availH, availW * 0.40f).coerceIn(44.dp, 114.dp)
                val timeSp = when {
                    isPreview || ringSize < 70.dp -> 12.sp
                    ringSize < 94.dp -> 17.sp
                    else -> 20.sp
                }
                val statusSp = if (isPreview || ringSize < 70.dp) 7.5.sp else 10.sp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isPreview) 8.dp else 12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(ringSize),
                    ) {
                        IosFocusTimerRingCanvas(
                            progressProvider = { animatedProgressState.value },
                            ringColor = ringAccent,
                            trackColor = trackColor,
                            strokeWidth = if (isPreview) 4.dp else 6.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = timeText,
                                style = AuroraTypography.titleMedium.copy(
                                    fontSize = timeSp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = palette.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = statusText,
                                style = AuroraTypography.labelSmall.copy(
                                    fontSize = statusSp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = textAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(if (isPreview) 3.dp else 5.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            FocusTimerPresetMinutes.forEach { preset ->
                                val selected = totalMinutes == preset
                                val pillShape = RoundedCornerShape(if (isPreview) 6.dp else 10.dp)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = if (isPreview) 20.dp else 32.dp)
                                        .clip(pillShape)
                                        .background(
                                            if (selected) {
                                                ringAccent.copy(alpha = if (palette.isDark) 0.28f else 0.20f)
                                            } else {
                                                palette.surfaceVariant
                                            },
                                        )
                                        .border(
                                            width = 0.75.dp,
                                            color = if (selected) ringAccent else palette.outline.copy(alpha = 0.24f),
                                            shape = pillShape,
                                        )
                                        .then(
                                            if (interactive) {
                                                Modifier.combinedClickable(
                                                    role = Role.RadioButton,
                                                    onClick = { selectPreset(preset) },
                                                    onLongClick = onLongClick,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Text(
                                        text = "${preset}m",
                                        style = AuroraTypography.labelSmall.copy(
                                            fontSize = if (isPreview) 7.5.sp else 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = if (selected) textAccent else palette.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isPreview) 6.dp else 8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val playCd = if (isRunning) pauseCd else startCd
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = if (isPreview) 24.dp else 44.dp)
                                    .clip(CircleShape)
                                    .background(if (isRunning) ringAccent.copy(alpha = 0.22f) else ringAccent)
                                    .then(
                                        if (isRunning) {
                                            Modifier.border(1.dp, ringAccent, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(
                                        if (interactive) {
                                            Modifier
                                                .auroraFocusRing(CircleShape)
                                                .combinedClickable(
                                                    role = Role.Button,
                                                    onClickLabel = playCd,
                                                    onClick = { toggleStartPause() },
                                                    onLongClick = onLongClick,
                                                )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .semantics {
                                        if (!isPreview) contentDescription = playCd
                                    },
                            ) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isRunning) textAccent else Color(0xFF1A1100),
                                    modifier = Modifier.size(if (isPreview) 15.dp else 24.dp),
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (isPreview) 24.dp else 44.dp)
                                    .clip(CircleShape)
                                    .background(palette.surfaceVariant)
                                    .border(0.75.dp, palette.outline.copy(alpha = 0.26f), CircleShape)
                                    .then(
                                        if (interactive) {
                                            Modifier
                                                .auroraFocusRing(CircleShape)
                                                .combinedClickable(
                                                    role = Role.Button,
                                                    onClickLabel = resetCd,
                                                    onClick = { resetTimer() },
                                                    onLongClick = onLongClick,
                                                )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .semantics {
                                        if (!isPreview) contentDescription = resetCd
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = palette.onSurface,
                                    modifier = Modifier.size(if (isPreview) 13.dp else 20.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                val buttonHeight = if (isPreview) 22.dp else 44.dp
                val ringSize = minOf(availW * 0.72f, (availH - buttonHeight - 4.dp).coerceAtLeast(42.dp))
                    .coerceIn(42.dp, 86.dp)
                val timeSp = when {
                    isPreview || ringSize < 56.dp -> 11.sp
                    ringSize < 74.dp -> 14.5.sp
                    else -> 17.sp
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(ringSize)
                            .clip(CircleShape)
                            .then(
                                if (interactive && !isRunning) {
                                    Modifier.combinedClickable(
                                        role = Role.Button,
                                        onClick = { selectPreset(nextFocusTimerPresetMinutes(totalMinutes)) },
                                        onLongClick = onLongClick,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        IosFocusTimerRingCanvas(
                            progressProvider = { animatedProgressState.value },
                            ringColor = ringAccent,
                            trackColor = trackColor,
                            strokeWidth = if (isPreview) 3.5.dp else 5.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = timeText,
                                style = AuroraTypography.titleSmall.copy(
                                    fontSize = timeSp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = palette.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (ringSize >= 64.dp && !isPreview) {
                                Text(
                                    text = "${totalMinutes}m",
                                    style = AuroraTypography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = textAccent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isPreview) 6.dp else 8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val playCd = if (isRunning) pauseCd else startCd
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(buttonHeight)
                                .clip(CircleShape)
                                .background(if (isRunning) ringAccent.copy(alpha = 0.22f) else ringAccent)
                                .then(
                                    if (isRunning) {
                                        Modifier.border(1.dp, ringAccent, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .then(
                                    if (interactive) {
                                        Modifier
                                            .auroraFocusRing(CircleShape)
                                            .combinedClickable(
                                                role = Role.Button,
                                                onClickLabel = playCd,
                                                onClick = { toggleStartPause() },
                                                onLongClick = onLongClick,
                                            )
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    if (!isPreview) contentDescription = playCd
                                },
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (isRunning) textAccent else Color(0xFF1A1100),
                                modifier = Modifier.size(if (isPreview) 14.dp else 22.dp),
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(buttonHeight)
                                .clip(CircleShape)
                                .background(palette.surfaceVariant)
                                .border(0.75.dp, palette.outline.copy(alpha = 0.26f), CircleShape)
                                .then(
                                    if (interactive) {
                                        Modifier
                                            .auroraFocusRing(CircleShape)
                                            .combinedClickable(
                                                role = Role.Button,
                                                onClickLabel = resetCd,
                                                onClick = { resetTimer() },
                                                onLongClick = onLongClick,
                                            )
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    if (!isPreview) contentDescription = resetCd
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = palette.onSurface,
                                modifier = Modifier.size(if (isPreview) 12.dp else 18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IosFocusTimerRingCanvas(
    progressProvider: () -> Float,
    ringColor: Color,
    trackColor: Color,
    strokeWidth: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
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
        val sweep = progressProvider().coerceIn(0f, 1f) * 360f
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
}

// ============================================================================
// 10. iOS COUNTDOWN WIDGET (2x2 & 4x2)
// ============================================================================

private val CountdownAccentGradients: List<Pair<Color, Color>> = listOf(
    Color(0xFFFF5E57) to Color(0xFFC81E4B), // 0: Coral
    Color(0xFF5E5CE6) to Color(0xFF33309C), // 1: Indigo
    Color(0xFF28C76F) to Color(0xFF0C7B4E), // 2: Emerald
    Color(0xFFFF9F0A) to Color(0xFFC85D00), // 3: Amber
)

@Composable
fun IosCountdownWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    countdownWidget: CountdownWidgetConfig,
    onUpdateCountdownWidget: (CountdownWidgetConfig) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val today = rememberIosCalendarDate(context = context, isPreview = isPreview)
    val locale = Locale.getDefault()
    val todayEpochDay = today.toEpochDay()
    val targetEpochDay = resolveCountdownTargetEpochDay(countdownWidget.targetEpochDay, todayEpochDay)
    val targetDate = remember(targetEpochDay) { safeLocalDateFromEpochDay(targetEpochDay) }
    val deltaDays = computeCountdownDayDelta(countdownWidget.targetEpochDay, todayEpochDay)
    val formattedTargetDate = remember(targetDate, locale) {
        targetDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy", locale))
    }
    val accentIdx = normalizeCountdownAccentIndex(countdownWidget.accentIndex)
    val gradientColors = CountdownAccentGradients[accentIdx]
    val cardGradient = remember(accentIdx) {
        Brush.linearGradient(colors = listOf(gradientColors.first, gradientColors.second))
    }

    val eventTitle = countdownWidget.title.trim().ifEmpty { "Target Day" }
    val deltaCaption = when {
        deltaDays > 0L -> stringResource(DesignR.string.ios_widget_countdown_days_left, deltaDays)
        deltaDays == 0L -> stringResource(DesignR.string.ios_widget_countdown_today)
        else -> stringResource(DesignR.string.ios_widget_countdown_days_ago, abs(deltaDays))
    }
    val heroNumber = abs(deltaDays).toString()
    val isWide = spanX >= 3
    var showEditDialog by remember { mutableStateOf(false) }

    IosWidgetCardShell(
        isEditMode = isEditMode,
        isPreview = isPreview,
        contentDescriptionText = "$eventTitle, $deltaCaption, $formattedTargetDate",
        backgroundBrush = cardGradient,
        onClick = { showEditDialog = true },
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isPreview) 8.dp else 14.dp),
        ) {
            val availH = maxHeight
            if (!isWide) {
                val numberSp = when {
                    isPreview || availH < 92.dp -> 26.sp
                    availH < 126.dp -> 36.sp
                    else -> 42.sp
                }
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(if (isPreview) 10.dp else 13.dp),
                        )
                        Text(
                            text = eventTitle,
                            style = AuroraTypography.labelMedium.copy(
                                fontSize = if (isPreview) 8.5.sp else 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Column {
                        Text(
                            text = heroNumber,
                            style = AuroraTypography.headlineMedium.copy(
                                fontSize = numberSp,
                                lineHeight = (numberSp.value * 1.02f).sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = (-1.0).sp,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = deltaCaption,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = if (isPreview) 8.sp else 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = formattedTargetDate,
                        style = AuroraTypography.labelSmall.copy(
                            fontSize = if (isPreview) 7.5.sp else 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                val numberSp = when {
                    isPreview || availH < 92.dp -> 28.sp
                    availH < 126.dp -> 40.sp
                    else -> 46.sp
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isPreview) 8.dp else 14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(0.42f),
                    ) {
                        Text(
                            text = heroNumber,
                            style = AuroraTypography.headlineMedium.copy(
                                fontSize = numberSp,
                                lineHeight = (numberSp.value * 1.02f).sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = (-1.2).sp,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = deltaCaption,
                            style = AuroraTypography.labelSmall.copy(
                                fontSize = if (isPreview) 8.sp else 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxHeight(0.76f)
                            .width(0.75.dp)
                            .background(Color.White.copy(alpha = 0.26f)),
                    )

                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(0.58f),
                    ) {
                        Text(
                            text = eventTitle,
                            style = AuroraTypography.titleMedium.copy(
                                fontSize = if (isPreview) 10.sp else 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(if (isPreview) 3.dp else 6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.82f),
                                modifier = Modifier.size(if (isPreview) 10.dp else 13.dp),
                            )
                            Text(
                                text = formattedTargetDate,
                                style = AuroraTypography.labelSmall.copy(
                                    fontSize = if (isPreview) 8.sp else 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && !isPreview) {
        IosCountdownConfigDialog(
            initialConfig = countdownWidget,
            todayEpochDay = todayEpochDay,
            onSave = { updated ->
                onUpdateCountdownWidget(updated)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IosCountdownConfigDialog(
    initialConfig: CountdownWidgetConfig,
    todayEpochDay: Long,
    onSave: (CountdownWidgetConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AuroraTheme.palette
    val locale = Locale.getDefault()
    var draftTitle by remember(initialConfig) { mutableStateOf(initialConfig.title) }
    var draftEpochDay by remember(initialConfig) {
        mutableLongStateOf(resolveCountdownTargetEpochDay(initialConfig.targetEpochDay, todayEpochDay))
    }
    var draftAccentIndex by remember(initialConfig) {
        mutableIntStateOf(normalizeCountdownAccentIndex(initialConfig.accentIndex))
    }

    val draftDate = remember(draftEpochDay) { safeLocalDateFromEpochDay(draftEpochDay) }
    val draftFormattedDate = remember(draftDate, locale) {
        draftDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale))
    }
    val draftDelta = draftEpochDay - todayEpochDay
    val draftDeltaLabel = when {
        draftDelta > 0L -> stringResource(DesignR.string.ios_widget_countdown_days_left, draftDelta)
        draftDelta == 0L -> stringResource(DesignR.string.ios_widget_countdown_today)
        else -> stringResource(DesignR.string.ios_widget_countdown_days_ago, abs(draftDelta))
    }
    val todayChipLabel = stringResource(DesignR.string.ios_widget_countdown_today)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surface,
        modifier = Modifier
            .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm)
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        title = {
            Text(
                text = stringResource(DesignR.string.ios_widget_countdown_dialog_title),
                style = AuroraTypography.titleMedium,
                color = palette.onSurface,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it.take(40) },
                    label = {
                        Text(
                            text = stringResource(DesignR.string.ios_widget_countdown_event_hint),
                            style = AuroraTypography.bodySmall,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AuroraRadii.input),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.outline.copy(alpha = 0.45f),
                        focusedTextColor = palette.onSurface,
                        unfocusedTextColor = palette.onSurface,
                        cursorColor = palette.accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(DesignR.string.ios_widget_countdown_target_date),
                        style = AuroraTypography.labelMedium,
                        color = palette.onSurfaceSecondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$draftFormattedDate ($draftDeltaLabel)",
                        style = AuroraTypography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val adjustments = listOf(
                            "-7d" to { draftEpochDay = clampCountdownEpochDay(draftEpochDay - 7L) },
                            "-1d" to { draftEpochDay = clampCountdownEpochDay(draftEpochDay - 1L) },
                            todayChipLabel to { draftEpochDay = clampCountdownEpochDay(todayEpochDay) },
                            "+1d" to { draftEpochDay = clampCountdownEpochDay(draftEpochDay + 1L) },
                            "+7d" to { draftEpochDay = clampCountdownEpochDay(draftEpochDay + 7L) },
                            "+30d" to { draftEpochDay = clampCountdownEpochDay(draftEpochDay + 30L) },
                        )
                        adjustments.forEach { (label, action) ->
                            val chipShape = RoundedCornerShape(AuroraRadii.input)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                    .clip(chipShape)
                                    .background(palette.surfaceVariant)
                                    .border(0.75.dp, palette.outline.copy(alpha = 0.30f), chipShape)
                                    .auroraFocusRing(chipShape)
                                    .clickable(role = Role.Button, onClick = action)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = AuroraTypography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = palette.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CountdownAccentGradients.forEachIndexed { idx, (startColor, endColor) ->
                        val selected = idx == draftAccentIndex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .auroraFocusRing(CircleShape)
                                .clickable(role = Role.RadioButton) { draftAccentIndex = idx },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(startColor, endColor)))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) palette.onSurface else Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape,
                                    ),
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(DesignR.string.action_cancel),
                    color = palette.onSurfaceSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        CountdownWidgetConfig(
                            title = draftTitle.trim().ifEmpty { "Target Day" },
                            targetEpochDay = draftEpochDay,
                            accentIndex = draftAccentIndex,
                        ),
                    )
                },
            ) {
                Text(
                    text = stringResource(DesignR.string.ios_widget_countdown_save),
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

// ============================================================================
// 11. iOS SHORTCUTS / QUICK CONTROLS WIDGET (2x2 & 4x2)
// ============================================================================

private fun findTorchCameraId(cameraManager: CameraManager?): String? {
    if (cameraManager == null) return null
    return runCatching {
        val ids = cameraManager.cameraIdList
        ids.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            hasFlash && (facing == CameraCharacteristics.LENS_FACING_BACK || facing == null)
        } ?: ids.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()
}

private fun launchShortcutSettings(context: Context, primaryAction: String, fallbackAction: String? = null) {
    if (tryStartWidgetActivity(context, Intent(primaryAction))) return
    if (fallbackAction != null && tryStartWidgetActivity(context, Intent(fallbackAction))) return
    tryStartWidgetActivity(context, Intent(Settings.ACTION_SETTINGS))
}

private fun resolveShortcutCameraComponentOffMain(context: Context): ComponentKey? = runCatching {
    val pm = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(launcherIntent, 0)
    }
    val entries = infos.mapNotNull { info ->
        val act = info.activityInfo ?: return@mapNotNull null
        val pkg = act.packageName ?: return@mapNotNull null
        val cls = act.name ?: return@mapNotNull null
        val label = runCatching { info.loadLabel(pm)?.toString() }.getOrNull().orEmpty().ifBlank { pkg }
        val isSys = (act.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        AppEntry(
            key = ComponentKey(packageName = pkg, activityClass = cls),
            label = label,
            sortKey = label.lowercase(Locale.ROOT),
            isSystemApp = isSys,
        )
    }
    DefaultAppResolver(context).resolveDefaultAppForRole(DefaultAppRole.CAMERA, entries)
}.getOrNull()

private fun launchShortcutCameraResolved(
    context: Context,
    resolvedKey: ComponentKey?,
    onShowMessage: (String) -> Unit,
) {
    if (resolvedKey != null) {
        val direct = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(resolvedKey.packageName, resolvedKey.activityClass)
        if (tryStartWidgetActivity(context, direct)) return
        val pkgLaunch = runCatching { context.packageManager.getLaunchIntentForPackage(resolvedKey.packageName) }.getOrNull()
        if (pkgLaunch != null && tryStartWidgetActivity(context, pkgLaunch)) return
    }
    if (tryStartWidgetActivity(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) return
    onShowMessage(
        context.getString(
            DesignR.string.home_launch_failed_notice,
            context.getString(DesignR.string.ios_widget_shortcut_camera),
        ),
    )
}

private fun launchShortcutVolume(context: Context) {
    val shown = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@runCatching false
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        true
    }.getOrDefault(false)
    if (!shown) {
        launchShortcutSettings(context, Settings.ACTION_SOUND_SETTINGS)
    }
}

@Immutable
private data class IosShortcutTileSpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val startColor: Color,
    val endColor: Color,
    val activeGlow: Boolean = false,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosShortcutsWidget(
    spanX: Int,
    spanY: Int,
    isEditMode: Boolean,
    onShowMessage: (String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cameraManager = remember(context, isPreview) {
        if (isPreview) null else runCatching { context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }.getOrNull()
    }
    var torchCameraId by remember { mutableStateOf<String?>(null) }
    var isTorchOn by remember { mutableStateOf(false) }

    LaunchedEffect(cameraManager, isPreview) {
        if (isPreview || cameraManager == null) return@LaunchedEffect
        torchCameraId = withContext(Dispatchers.IO) {
            findTorchCameraId(cameraManager)
        }
    }

    val resolvedTorchId = torchCameraId
    if (!isPreview && cameraManager != null && resolvedTorchId != null) {
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(cameraManager, resolvedTorchId, lifecycleOwner) {
            val mainHandler = Handler(Looper.getMainLooper())
            var registered = false
            val callback = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == resolvedTorchId) {
                        isTorchOn = enabled
                    }
                }

                override fun onTorchModeUnavailable(cameraId: String) {
                    if (cameraId == resolvedTorchId) {
                        isTorchOn = false
                    }
                }
            }

            fun registerIfNeeded() {
                if (registered) return
                runCatching {
                    cameraManager.registerTorchCallback(callback, mainHandler)
                    registered = true
                }
            }

            fun unregisterIfNeeded() {
                if (!registered) return
                runCatching { cameraManager.unregisterTorchCallback(callback) }
                registered = false
            }

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> registerIfNeeded()
                    Lifecycle.Event.ON_STOP -> unregisterIfNeeded()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                registerIfNeeded()
            }

            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                unregisterIfNeeded()
            }
        }
    }

    fun toggleTorch() {
        val mgr = cameraManager
        if (mgr == null) {
            onShowMessage(context.getString(DesignR.string.ios_widget_shortcut_torch_unavailable))
            return
        }
        val next = !isTorchOn
        scope.launch {
            val camId = torchCameraId ?: withContext(Dispatchers.IO) {
                findTorchCameraId(mgr)
            }?.also { torchCameraId = it }
            if (camId == null) {
                onShowMessage(context.getString(DesignR.string.ios_widget_shortcut_torch_unavailable))
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    mgr.setTorchMode(camId, next)
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                isTorchOn = next
            } else {
                onShowMessage(context.getString(DesignR.string.ios_widget_shortcut_torch_unavailable))
            }
        }
    }

    val torchLabel = stringResource(
        if (isTorchOn) DesignR.string.ios_widget_shortcut_torch_on else DesignR.string.ios_widget_shortcut_torch,
    )
    val wifiLabel = stringResource(DesignR.string.ios_widget_shortcut_wifi)
    val bluetoothLabel = stringResource(DesignR.string.ios_widget_shortcut_bluetooth)
    val cameraLabel = stringResource(DesignR.string.ios_widget_shortcut_camera)
    val volumeLabel = stringResource(DesignR.string.ios_widget_shortcut_volume)
    val displayLabel = stringResource(DesignR.string.ios_widget_shortcut_display)
    val alarmLabel = stringResource(DesignR.string.ios_widget_shortcut_alarm)
    val settingsLabel = stringResource(DesignR.string.ios_widget_shortcut_settings)

    val allTiles = listOf(
        IosShortcutTileSpec(
            id = "torch",
            label = torchLabel,
            icon = if (isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
            startColor = if (isTorchOn) Color(0xFFFFB340) else Color(0xFF434A5E),
            endColor = if (isTorchOn) Color(0xFFFF8A00) else Color(0xFF282E3D),
            activeGlow = isTorchOn,
            onClick = { toggleTorch() },
        ),
        IosShortcutTileSpec(
            id = "wifi",
            label = wifiLabel,
            icon = Icons.Rounded.Wifi,
            startColor = Color(0xFF2997FF),
            endColor = Color(0xFF0066CC),
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    launchShortcutSettings(
                        context = context,
                        primaryAction = Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
                        fallbackAction = Settings.ACTION_WIFI_SETTINGS,
                    )
                } else {
                    launchShortcutSettings(context, Settings.ACTION_WIFI_SETTINGS)
                }
            },
        ),
        IosShortcutTileSpec(
            id = "bluetooth",
            label = bluetoothLabel,
            icon = Icons.Rounded.Bluetooth,
            startColor = Color(0xFF6E6BF2),
            endColor = Color(0xFF423EC4),
            onClick = { launchShortcutSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) },
        ),
        IosShortcutTileSpec(
            id = "camera",
            label = cameraLabel,
            icon = Icons.Rounded.PhotoCamera,
            startColor = Color(0xFF34C4E8),
            endColor = Color(0xFF0F82B8),
            onClick = {
                scope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        resolveShortcutCameraComponentOffMain(context)
                    }
                    launchShortcutCameraResolved(context, resolved, onShowMessage)
                }
            },
        ),
        IosShortcutTileSpec(
            id = "volume",
            label = volumeLabel,
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            startColor = Color(0xFFFF4D73),
            endColor = Color(0xFFD61F4D),
            onClick = { launchShortcutVolume(context) },
        ),
        IosShortcutTileSpec(
            id = "display",
            label = displayLabel,
            icon = Icons.Rounded.BrightnessMedium,
            startColor = Color(0xFFFFA629),
            endColor = Color(0xFFD96B00),
            onClick = { launchShortcutSettings(context, Settings.ACTION_DISPLAY_SETTINGS) },
        ),
        IosShortcutTileSpec(
            id = "alarm",
            label = alarmLabel,
            icon = Icons.Rounded.Alarm,
            startColor = Color(0xFFC56CF0),
            endColor = Color(0xFF8C36C9),
            onClick = { launchClockApp(context) },
        ),
        IosShortcutTileSpec(
            id = "settings",
            label = settingsLabel,
            icon = Icons.Rounded.Settings,
            startColor = Color(0xFF34D06B),
            endColor = Color(0xFF159449),
            onClick = { launchShortcutSettings(context, Settings.ACTION_SETTINGS) },
        ),
    )

    val isWide = spanX >= 3
    val cols = if (isWide) 4 else 2
    val rows = 2
    val tiles = if (isWide) allTiles else allTiles.take(4)
    val interactive = !isEditMode && !isPreview
    val cdText = stringResource(DesignR.string.ios_widget_shortcuts_title)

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
                .padding(if (isPreview) 6.dp else 10.dp),
        ) {
            val gap = if (isPreview) 4.dp else 8.dp
            val tileShape = RoundedCornerShape(if (isPreview) 10.dp else 14.dp)
            val showLabel = !isPreview && maxHeight >= 112.dp

            Column(
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.fillMaxSize(),
            ) {
                for (r in 0 until rows) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        for (c in 0 until cols) {
                            val tile = tiles.getOrNull(r * cols + c)
                            if (tile != null) {
                                val tileBrush = Brush.linearGradient(listOf(tile.startColor, tile.endColor))
                                val iconTint = if (tile.activeGlow) Color(0xFF231300) else Color.White
                                val textTint = if (tile.activeGlow) Color(0xFF231300) else Color.White
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(tileShape)
                                        .background(tileBrush)
                                        .border(
                                            width = if (tile.activeGlow) 1.25.dp else 0.75.dp,
                                            color = if (tile.activeGlow) {
                                                Color.White.copy(alpha = 0.75f)
                                            } else {
                                                Color.White.copy(alpha = 0.22f)
                                            },
                                            shape = tileShape,
                                        )
                                        .then(
                                            if (interactive) {
                                                Modifier
                                                    .auroraFocusRing(tileShape)
                                                    .combinedClickable(
                                                        role = Role.Button,
                                                        onClickLabel = tile.label,
                                                        onClick = tile.onClick,
                                                        onLongClick = onLongClick,
                                                    )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .semantics {
                                            if (!isPreview) contentDescription = tile.label
                                        }
                                        .padding(horizontal = if (isPreview) 2.dp else 5.dp, vertical = 4.dp),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(
                                                when {
                                                    isPreview -> 14.dp
                                                    isWide -> 20.dp
                                                    else -> 22.dp
                                                },
                                            ),
                                        )
                                        if (showLabel) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = tile.label,
                                                style = AuroraTypography.labelSmall.copy(
                                                    fontSize = if (isWide) 9.5.sp else 10.5.sp,
                                                    lineHeight = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = textTint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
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
}
