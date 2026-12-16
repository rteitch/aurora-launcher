package app.aurora.launcher.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class BuiltInWidgetKind(
    val className: String,
    val defaultLabel: String,
    val subtitle: String,
    val defaultSpanX: Int,
    val defaultSpanY: Int,
    val minSpanX: Int,
    val minSpanY: Int,
    val maxSpanX: Int,
    val maxSpanY: Int,
    val sizePresets: List<Pair<Int, Int>>,
) {
    IOS_CLOCK(
        className = "IosClockWidget",
        defaultLabel = "Clock",
        subtitle = "Analog watch face with live time & date",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
    IOS_CALENDAR(
        className = "IosCalendarWidget",
        defaultLabel = "Calendar",
        subtitle = "Today's date & live monthly grid",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 4,
        sizePresets = listOf(2 to 2, 4 to 2, 4 to 4),
    ),
    IOS_BATTERIES(
        className = "IosBatteriesWidget",
        defaultLabel = "Batteries & Device",
        subtitle = "Live circular rings for battery, RAM & storage",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
    IOS_APP_SUGGESTIONS(
        className = "IosAppSuggestionsWidget",
        defaultLabel = "App Suggestions",
        subtitle = "Smart iOS-style grid of your top apps",
        defaultSpanX = 4,
        defaultSpanY = 2,
        minSpanX = 4,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 4,
        sizePresets = listOf(4 to 2, 4 to 4),
    ),
    IOS_NOTES(
        className = "IosNotesWidget",
        defaultLabel = "Quick Notes",
        subtitle = "Interactive sticky checklist on Home",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 4,
        sizePresets = listOf(2 to 2, 4 to 2, 4 to 4),
    ),
    IOS_WORLD_CLOCK(
        className = "IosWorldClockWidget",
        defaultLabel = "World Clock",
        subtitle = "Live multi-city analog dials with day & night faces",
        defaultSpanX = 4,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
    IOS_PHOTOS(
        className = "IosPhotosWidget",
        defaultLabel = "Photos",
        subtitle = "Featured photo frame from your gallery",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 4,
        sizePresets = listOf(2 to 2, 4 to 2, 4 to 4),
    ),
    IOS_MEDIA_CONTROLS(
        className = "IosMediaControlsWidget",
        defaultLabel = "Music & Media",
        subtitle = "Now Playing controls for your active player",
        defaultSpanX = 4,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
    IOS_FOCUS_TIMER(
        className = "IosFocusTimerWidget",
        defaultLabel = "Focus Timer",
        subtitle = "Interactive circular Pomodoro & countdown ring",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
    IOS_COUNTDOWN(
        className = "IosCountdownWidget",
        defaultLabel = "Countdown",
        subtitle = "Days remaining until your key event",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
    IOS_SHORTCUTS(
        className = "IosShortcutsWidget",
        defaultLabel = "Quick Controls",
        subtitle = "One-tap iOS tiles for flashlight, Wi-Fi & tools",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 2,
        sizePresets = listOf(2 to 2, 4 to 2),
    ),
}

@Serializable
data class QuickNoteItem(
    val id: String,
    val text: String,
    val completed: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class CountdownWidgetConfig(
    val title: String = "Target Day",
    val targetEpochDay: Long = 0L,
    val accentIndex: Int = 0,
)

@Serializable
data class PhotoWidgetConfig(
    val imagePath: String? = null,
    val caption: String = "",
    val updatedAtEpochMs: Long = 0L,
)

object AuroraBuiltInWidget {
    const val PROVIDER_PACKAGE: String = "app.aurora.launcher.builtin.widget"
    const val APP_LABEL: String = "Aurora"

    fun isBuiltIn(provider: ComponentKey): Boolean =
        provider.packageName == PROVIDER_PACKAGE

    fun isBuiltInId(appWidgetId: AppWidgetId): Boolean =
        appWidgetId.value < 0

    fun providerFor(kind: BuiltInWidgetKind): ComponentKey =
        ComponentKey(packageName = PROVIDER_PACKAGE, activityClass = kind.className, userSerial = 0L)

    fun fromProvider(provider: ComponentKey): BuiltInWidgetKind? {
        if (!isBuiltIn(provider)) return null
        return BuiltInWidgetKind.entries.firstOrNull { it.className == provider.activityClass }
    }

    fun candidateFor(
        kind: BuiltInWidgetKind,
        spanX: Int = kind.defaultSpanX,
        spanY: Int = kind.defaultSpanY,
    ): WidgetProviderCandidate = WidgetProviderCandidate(
        provider = providerFor(kind),
        appLabel = APP_LABEL,
        widgetLabel = kind.defaultLabel,
        description = kind.subtitle,
        defaultSpanX = spanX.coerceIn(kind.minSpanX, kind.maxSpanX),
        defaultSpanY = spanY.coerceIn(kind.minSpanY, kind.maxSpanY),
        minSpanX = kind.minSpanX,
        minSpanY = kind.minSpanY,
        maxSpanX = kind.maxSpanX,
        maxSpanY = kind.maxSpanY,
        hasConfigurationActivity = false,
    )

    fun allCandidates(): List<WidgetProviderCandidate> =
        BuiltInWidgetKind.entries.map { candidateFor(it) }

    fun allocateBuiltInWidgetId(existingIds: Set<Int>): AppWidgetId {
        var candidate = -1000
        while (candidate in existingIds) {
            candidate -= 1
        }
        return AppWidgetId(candidate)
    }
}
