package app.aurora.launcher.core.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign

private val MAX_TILT_RADIANS = Math.toRadians(22.0).toFloat()
private const val BASELINE_DRIFT_RATE = 0.008f
private const val SNAP_TO_ZERO_EPSILON = 0.001f
internal const val ENTER_DEADZONE = 0.12f // ~2.64 deg: suppresses 0.1-0.25 m/s^2 tremor & diagonal jitter
internal const val EXIT_DEADZONE = 0.055f // ~1.21 deg: hysteresis exit for smooth intentional tilt
internal const val LISTENER_SNAP_TO_ZERO_EPSILON = 0.012f
internal const val BASELINE_SETTLE_SAMPLES = 3
private const val STATE_EMIT_EPSILON = 0.025f
private const val SENSOR_SAMPLING_PERIOD_US = 33_333
private const val SENSOR_MAX_REPORT_LATENCY_US = 33_333
private const val MIN_SAMPLE_INTERVAL_NS = 33_000_000L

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

internal data class DepthTiltHysteresisStep(
    val state: DepthTiltState,
    val isTilting: Boolean,
)

internal fun extractGimbalFreeTiltAngles(
    gx: Float,
    gy: Float,
    gz: Float,
    fallbackPitchRad: Float = 0f,
): Pair<Float, Float> {
    val gxd = gx.toDouble()
    val gyd = gy.toDouble()
    val gzd = gz.toDouble()
    val yzMag = hypot(gyd, gzd)
    val totalMag = hypot(gxd, yzMag)
    val rollRad = atan2(gxd, yzMag.coerceAtLeast(1e-4)).toFloat()
    val pitchRad = if (totalMag > 1e-4 && yzMag > totalMag * 0.15) {
        atan2(gyd, gzd).toFloat()
    } else {
        fallbackPitchRad
    }
    return rollRad to pitchRad
}

internal fun stepDepthTiltWithHysteresis(
    current: DepthTiltState,
    wasTilting: Boolean,
    rawX: Float,
    rawY: Float,
): DepthTiltHysteresisStep {
    if (!rawX.isFinite() || !rawY.isFinite()) {
        return DepthTiltHysteresisStep(current, wasTilting)
    }
    val clampedX = rawX.coerceIn(-1f, 1f)
    val clampedY = rawY.coerceIn(-1f, 1f)
    val rawMag = hypot(clampedX.toDouble(), clampedY.toDouble()).toFloat()
    if (!wasTilting && rawMag < ENTER_DEADZONE) {
        return DepthTiltHysteresisStep(DepthTiltState.Zero, isTilting = false)
    }
    val next = stepDepthTilt(
        current = current,
        rawX = clampedX,
        rawY = clampedY,
        deadzone = EXIT_DEADZONE,
    )
    if (rawMag <= EXIT_DEADZONE && maxOf(abs(next.tiltX), abs(next.tiltY)) < LISTENER_SNAP_TO_ZERO_EPSILON) {
        return DepthTiltHysteresisStep(DepthTiltState.Zero, isTilting = false)
    }
    return DepthTiltHysteresisStep(next, isTilting = true)
}

private fun wrapAngleDelta(deltaRad: Float): Float {
    var delta = deltaRad
    val twoPi = (2.0 * PI).toFloat()
    val pi = PI.toFloat()
    while (delta > pi) delta -= twoPi
    while (delta < -pi) delta += twoPi
    return delta
}

internal class DepthTiltSampleProcessor {
    private var settleSamplesSeen = 0
    private var baselineAvgCount = 0
    private var baselineRoll = 0f
    private var baselinePitch = 0f
    private var isTilting = false
    private var latest = DepthTiltState.Zero
    private var lastEmitted = DepthTiltState.Zero

    val currentBaselinePitch: Float
        get() = if (settleSamplesSeen > 0) baselinePitch else 0f

    fun reset() {
        settleSamplesSeen = 0
        baselineAvgCount = 0
        baselineRoll = 0f
        baselinePitch = 0f
        isTilting = false
        latest = DepthTiltState.Zero
        lastEmitted = DepthTiltState.Zero
    }

    fun onTiltSample(rollRad: Float, pitchRad: Float): DepthTiltState? {
        if (!rollRad.isFinite() || !pitchRad.isFinite()) return null

        if (settleSamplesSeen < BASELINE_SETTLE_SAMPLES) {
            if (settleSamplesSeen == 0) {
                baselineRoll = rollRad
                baselinePitch = pitchRad
                baselineAvgCount = 1
            } else {
                val dRoll = wrapAngleDelta(rollRad - baselineRoll)
                val dPitch = wrapAngleDelta(pitchRad - baselinePitch)
                val jumpMag = hypot(
                    (dRoll / MAX_TILT_RADIANS).toDouble(),
                    (dPitch / MAX_TILT_RADIANS).toDouble(),
                ).toFloat()
                if (jumpMag >= ENTER_DEADZONE) {
                    baselineRoll = rollRad
                    baselinePitch = pitchRad
                    baselineAvgCount = 1
                } else {
                    baselineAvgCount += 1
                    baselineRoll = wrapAngleDelta(baselineRoll + dRoll / baselineAvgCount)
                    baselinePitch = wrapAngleDelta(baselinePitch + dPitch / baselineAvgCount)
                }
            }
            settleSamplesSeen += 1
            return null
        }

        val deltaRoll = wrapAngleDelta(rollRad - baselineRoll)
        val deltaPitch = wrapAngleDelta(pitchRad - baselinePitch)
        // Gently drift neutral posture baseline so resting at any viewing angle stays centered.
        baselineRoll = wrapAngleDelta(baselineRoll + deltaRoll * BASELINE_DRIFT_RATE)
        baselinePitch = wrapAngleDelta(baselinePitch + deltaPitch * BASELINE_DRIFT_RATE)

        val rawX = (deltaRoll / MAX_TILT_RADIANS).coerceIn(-1f, 1f)
        val rawY = (deltaPitch / MAX_TILT_RADIANS).coerceIn(-1f, 1f)
        val stepped = stepDepthTiltWithHysteresis(
            current = latest,
            wasTilting = isTilting,
            rawX = rawX,
            rawY = rawY,
        )
        latest = stepped.state
        isTilting = stepped.isTilting

        // Once settled back to neutral Zero, emit nothing until tilt leaves the enter deadzone.
        if (latest == DepthTiltState.Zero && lastEmitted == DepthTiltState.Zero) {
            return null
        }

        val shouldEmit = abs(latest.tiltX - lastEmitted.tiltX) >= STATE_EMIT_EPSILON ||
            abs(latest.tiltY - lastEmitted.tiltY) >= STATE_EMIT_EPSILON ||
            (latest == DepthTiltState.Zero && lastEmitted != DepthTiltState.Zero)
        if (!shouldEmit) return null

        lastEmitted = latest
        return latest
    }
}

@Suppress("DEPRECATION")
private fun resolveDisplayRotation(context: Context): Int = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display?.rotation
    } else {
        null
    } ?: (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
}.getOrNull() ?: Surface.ROTATION_0

private class DepthTiltSessionController(
    private val context: Context,
    private val cachedRotation: AtomicInteger,
    private val tiltState: MutableState<DepthTiltState>,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionCounter = AtomicInteger(0)

    // Main-thread state
    private var isEnabled = false
    private var isResumed = false
    private var isDisposed = false
    private var shouldBeRegistered = false
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    // Sensor-thread state (accessed exclusively on sensorHandler)
    private var sensorLookupDone = false
    private var sensorManager: SensorManager? = null
    private var sensor: Sensor? = null
    private var registered = false
    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private var activeSensorSession = -1
    private val sampleProcessor = DepthTiltSampleProcessor()
    private var lastSampleTimestampNs = 0L

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!registered || event.values.size < 3) return
            val timestampNs = event.timestamp
            if (lastSampleTimestampNs != 0L) {
                val deltaNs = timestampNs - lastSampleTimestampNs
                if (deltaNs in 0L until MIN_SAMPLE_INTERVAL_NS) return
            }
            lastSampleTimestampNs = timestampNs

            val currentSession = sessionCounter.get()
            if (currentSession != activeSensorSession) {
                activeSensorSession = currentSession
                sampleProcessor.reset()
            }

            val activeRotation = cachedRotation.get()
            val sx: Float
            val sy: Float
            val sz: Float

            if (
                event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR ||
                event.sensor.type == Sensor.TYPE_ROTATION_VECTOR
            ) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val activeMatrix = when (activeRotation) {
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
                // Row 2 of R maps world-Up into display-remapped device coordinates (unit gravity vector),
                // avoiding SensorManager.getOrientation() Euler gimbal-lock amplification near upright pitch.
                sx = activeMatrix[6]
                sy = activeMatrix[7]
                sz = activeMatrix[8]
            } else {
                val gx = event.values[0]
                val gy = event.values[1]
                sz = event.values[2]
                when (activeRotation) {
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
            }

            val (rollRad, pitchRad) = extractGimbalFreeTiltAngles(
                gx = sx,
                gy = sy,
                gz = sz,
                fallbackPitchRad = sampleProcessor.currentBaselinePitch,
            )
            val emitted = sampleProcessor.onTiltSample(rollRad, pitchRad) ?: return
            mainHandler.post {
                if (!isDisposed && sessionCounter.get() == currentSession) {
                    tiltState.value = emitted
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun setEnabled(enabled: Boolean) {
        if (isEnabled == enabled) return
        isEnabled = enabled
        if (!enabled && tiltState.value != DepthTiltState.Zero) {
            tiltState.value = DepthTiltState.Zero
        }
        syncRegistration()
    }

    fun setResumed(resumed: Boolean) {
        if (isResumed == resumed) return
        isResumed = resumed
        syncRegistration()
    }

    private fun syncRegistration() {
        val wantRegistered = !isDisposed && isEnabled && isResumed
        if (wantRegistered == shouldBeRegistered) return
        shouldBeRegistered = wantRegistered
        val targetSession = sessionCounter.incrementAndGet()
        if (wantRegistered) {
            val handler = ensureSensorHandler()
            handler.post {
                registerOnSensorThread(targetSession, handler)
            }
        } else {
            if (tiltState.value != DepthTiltState.Zero) {
                tiltState.value = DepthTiltState.Zero
            }
            sensorHandler?.post {
                unregisterOnSensorThread()
            }
        }
    }

    private fun ensureSensorHandler(): Handler {
        sensorHandler?.let { return it }
        val thread = HandlerThread("aurora-depth-tilt", Process.THREAD_PRIORITY_BACKGROUND).apply {
            start()
        }
        val handler = Handler(thread.looper)
        sensorThread = thread
        sensorHandler = handler
        return handler
    }

    private fun registerOnSensorThread(expectedSession: Int, handler: Handler) {
        if (sessionCounter.get() != expectedSession) return
        if (!sensorLookupDone) {
            sensorLookupDone = true
            sensorManager = runCatching {
                context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            }.getOrNull()
            sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        }
        val mgr = sensorManager ?: return
        val activeSensor = sensor ?: return
        if (registered) return
        activeSensorSession = expectedSession
        sampleProcessor.reset()
        lastSampleTimestampNs = 0L
        registered = runCatching {
            mgr.registerListener(
                listener,
                activeSensor,
                SENSOR_SAMPLING_PERIOD_US,
                SENSOR_MAX_REPORT_LATENCY_US,
                handler,
            )
        }.getOrDefault(false)
    }

    private fun unregisterOnSensorThread() {
        if (registered) {
            runCatching { sensorManager?.unregisterListener(listener) }
            registered = false
        }
        sampleProcessor.reset()
        lastSampleTimestampNs = 0L
    }

    fun dispose() {
        if (isDisposed) return
        isDisposed = true
        shouldBeRegistered = false
        sessionCounter.incrementAndGet()
        if (tiltState.value != DepthTiltState.Zero) {
            tiltState.value = DepthTiltState.Zero
        }
        val thread = sensorThread
        val handler = sensorHandler
        sensorThread = null
        sensorHandler = null
        if (handler != null && thread != null) {
            handler.post {
                unregisterOnSensorThread()
                runCatching { thread.quitSafely() }
            }
        }
    }
}

@Composable
fun rememberDepthTiltStateHolder(enabled: Boolean): State<DepthTiltState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val orientation = LocalConfiguration.current.orientation
    val cachedRotation = remember { AtomicInteger(Surface.ROTATION_0) }
    val displayRotation = remember(context, orientation) {
        resolveDisplayRotation(context)
    }
    cachedRotation.set(displayRotation)

    val tiltState = remember { mutableStateOf(DepthTiltState.Zero) }
    val controller = remember(context, lifecycleOwner) {
        DepthTiltSessionController(
            context = context,
            cachedRotation = cachedRotation,
            tiltState = tiltState,
        )
    }

    SideEffect {
        controller.setEnabled(enabled)
    }

    DisposableEffect(controller, lifecycleOwner, context, cachedRotation) {
        val displayManager = runCatching {
            context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        }.getOrNull()
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                cachedRotation.set(resolveDisplayRotation(context))
            }
        }
        runCatching {
            displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    cachedRotation.set(resolveDisplayRotation(context))
                    controller.setResumed(true)
                }
                Lifecycle.Event.ON_PAUSE -> controller.setResumed(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        cachedRotation.set(resolveDisplayRotation(context))
        controller.setResumed(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))

        onDispose {
            runCatching { displayManager?.unregisterDisplayListener(displayListener) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            controller.dispose()
        }
    }

    return tiltState
}

@Composable
fun rememberDepthTiltState(enabled: Boolean): DepthTiltState {
    val holder = rememberDepthTiltStateHolder(enabled)
    return if (enabled) holder.value else DepthTiltState.Zero
}
