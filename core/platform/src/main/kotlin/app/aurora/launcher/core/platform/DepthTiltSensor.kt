package app.aurora.launcher.core.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign

private val MAX_TILT_RADIANS = Math.toRadians(22.0).toFloat()
private const val BASELINE_DRIFT_RATE = 0.008f
private const val SNAP_TO_ZERO_EPSILON = 0.001f
private const val STATE_EMIT_EPSILON = 0.002f

data class DepthTiltState(
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
) {
    companion object {
        val Zero = DepthTiltState(0f, 0f)
    }
}

internal fun stepDepthTilt(
    current: DepthTiltState,
    rawX: Float,
    rawY: Float,
    smoothing: Float = 0.14f,
    deadzone: Float = 0.025f,
): DepthTiltState {
    val safeCurX = if (current.tiltX.isFinite()) current.tiltX.coerceIn(-1f, 1f) else 0f
    val safeCurY = if (current.tiltY.isFinite()) current.tiltY.coerceIn(-1f, 1f) else 0f
    if (!rawX.isFinite() || !rawY.isFinite()) {
        return DepthTiltState(safeCurX, safeCurY)
    }
    val alpha = if (smoothing.isFinite()) smoothing.coerceIn(0f, 1f) else 0.14f
    val dz = if (deadzone.isFinite()) deadzone.coerceIn(0f, 0.5f) else 0.025f

    val targetX = applyDeadzone(rawX.coerceIn(-1f, 1f), dz)
    val targetY = applyDeadzone(rawY.coerceIn(-1f, 1f), dz)

    val smoothedX = safeCurX + (targetX - safeCurX) * alpha
    val smoothedY = safeCurY + (targetY - safeCurY) * alpha

    val nextX = if (targetX == 0f && abs(smoothedX) < SNAP_TO_ZERO_EPSILON) {
        0f
    } else {
        smoothedX.coerceIn(-1f, 1f)
    }
    val nextY = if (targetY == 0f && abs(smoothedY) < SNAP_TO_ZERO_EPSILON) {
        0f
    } else {
        smoothedY.coerceIn(-1f, 1f)
    }
    return DepthTiltState(tiltX = nextX, tiltY = nextY)
}

private fun applyDeadzone(value: Float, deadzone: Float): Float {
    val magnitude = abs(value)
    if (magnitude <= deadzone) return 0f
    if (deadzone <= 0f || deadzone >= 1f) return value
    return sign(value) * ((magnitude - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
}

private fun wrapAngleDelta(deltaRad: Float): Float {
    var delta = deltaRad
    val twoPi = (2.0 * PI).toFloat()
    val pi = PI.toFloat()
    while (delta > pi) delta -= twoPi
    while (delta < -pi) delta += twoPi
    return delta
}

@Suppress("DEPRECATION")
private fun resolveDisplayRotation(context: Context): Int = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display?.rotation
    } else {
        null
    } ?: (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
}.getOrNull() ?: Surface.ROTATION_0

@Composable
fun rememberDepthTiltState(enabled: Boolean): DepthTiltState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var tiltState by remember { mutableStateOf(DepthTiltState.Zero) }

    DisposableEffect(enabled, context, lifecycleOwner) {
        if (!enabled) {
            tiltState = DepthTiltState.Zero
            return@DisposableEffect onDispose { }
        }

        val sensorManager = runCatching {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        if (sensorManager == null || sensor == null) {
            tiltState = DepthTiltState.Zero
            return@DisposableEffect onDispose { }
        }

        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var hasBaseline = false
        var baselineRoll = 0f
        var baselinePitch = 0f
        var latest = DepthTiltState.Zero
        var registered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                val displayRotation = resolveDisplayRotation(context)
                val rollRad: Float
                val pitchRad: Float

                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    val activeMatrix = when (displayRotation) {
                        Surface.ROTATION_90 -> {
                            SensorManager.remapCoordinateSystem(
                                rotationMatrix,
                                SensorManager.AXIS_Y,
                                SensorManager.AXIS_MINUS_X,
                                remappedMatrix,
                            )
                            remappedMatrix
                        }
                        Surface.ROTATION_180 -> {
                            SensorManager.remapCoordinateSystem(
                                rotationMatrix,
                                SensorManager.AXIS_MINUS_X,
                                SensorManager.AXIS_MINUS_Y,
                                remappedMatrix,
                            )
                            remappedMatrix
                        }
                        Surface.ROTATION_270 -> {
                            SensorManager.remapCoordinateSystem(
                                rotationMatrix,
                                SensorManager.AXIS_MINUS_Y,
                                SensorManager.AXIS_X,
                                remappedMatrix,
                            )
                            remappedMatrix
                        }
                        else -> rotationMatrix
                    }
                    SensorManager.getOrientation(activeMatrix, orientation)
                    pitchRad = orientation[1]
                    rollRad = orientation[2]
                } else {
                    val gx = event.values[0]
                    val gy = event.values[1]
                    val gz = event.values[2]
                    val sx: Float
                    val sy: Float
                    when (displayRotation) {
                        Surface.ROTATION_90 -> {
                            sx = -gy
                            sy = gx
                        }
                        Surface.ROTATION_180 -> {
                            sx = -gx
                            sy = -gy
                        }
                        Surface.ROTATION_270 -> {
                            sx = gy
                            sy = -gx
                        }
                        else -> {
                            sx = gx
                            sy = gy
                        }
                    }
                    rollRad = atan2(sx.toDouble(), hypot(sy.toDouble(), gz.toDouble()).coerceAtLeast(1e-4)).toFloat()
                    pitchRad = atan2(sy.toDouble(), hypot(sx.toDouble(), gz.toDouble()).coerceAtLeast(1e-4)).toFloat()
                }

                if (!rollRad.isFinite() || !pitchRad.isFinite()) return

                if (!hasBaseline) {
                    baselineRoll = rollRad
                    baselinePitch = pitchRad
                    hasBaseline = true
                    return
                }

                val deltaRoll = wrapAngleDelta(rollRad - baselineRoll)
                val deltaPitch = wrapAngleDelta(pitchRad - baselinePitch)
                // Gently drift neutral posture baseline so resting at any viewing angle stays centered.
                baselineRoll += deltaRoll * BASELINE_DRIFT_RATE
                baselinePitch += deltaPitch * BASELINE_DRIFT_RATE

                val rawX = (deltaRoll / MAX_TILT_RADIANS).coerceIn(-1f, 1f)
                val rawY = (deltaPitch / MAX_TILT_RADIANS).coerceIn(-1f, 1f)
                latest = stepDepthTilt(current = latest, rawX = rawX, rawY = rawY)

                val shouldEmit = abs(latest.tiltX - tiltState.tiltX) >= STATE_EMIT_EPSILON ||
                    abs(latest.tiltY - tiltState.tiltY) >= STATE_EMIT_EPSILON ||
                    (latest == DepthTiltState.Zero && tiltState != DepthTiltState.Zero)
                if (shouldEmit) {
                    tiltState = latest
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun registerListener() {
            if (registered) return
            hasBaseline = false
            latest = DepthTiltState.Zero
            registered = runCatching {
                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }.getOrDefault(false)
        }

        fun unregisterListener() {
            if (registered) {
                runCatching { sensorManager.unregisterListener(listener) }
                registered = false
            }
            hasBaseline = false
            latest = DepthTiltState.Zero
            tiltState = DepthTiltState.Zero
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> registerListener()
                Lifecycle.Event.ON_PAUSE -> unregisterListener()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            registerListener()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            unregisterListener()
        }
    }

    return if (enabled) tiltState else DepthTiltState.Zero
}
