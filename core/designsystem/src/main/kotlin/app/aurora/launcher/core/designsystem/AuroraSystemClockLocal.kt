package app.aurora.launcher.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf

@Immutable
data class AuroraSystemClockBatteryState(
    val epochMinute: Long,
    val epochDay: Long,
    val batteryPercent: Int?,
    val isCharging: Boolean = false,
    val refreshNonce: Int = 0,
)

val LocalAuroraSystemClockBattery = compositionLocalOf<State<AuroraSystemClockBatteryState>?> { null }
