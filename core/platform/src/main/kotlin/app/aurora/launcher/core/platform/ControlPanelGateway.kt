package app.aurora.launcher.core.platform

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.common.getOrDefault
import app.aurora.launcher.core.common.safeSystemCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

data class ControlPanelSnapshot(
    val isTorchAvailable: Boolean = false,
    val isTorchOn: Boolean = false,
    val mediaVolume: Int = 0,
    val maxMediaVolume: Int = 15,
    val brightness: Int = 128,
    val canWriteSettings: Boolean = false,
    val maxBrightness: Int = ControlPanelGateway.DEFAULT_MAX_BRIGHTNESS,
    val isAdaptiveBrightness: Boolean = false,
) {
    val brightnessFraction: Float
        get() = ControlPanelGateway.normalizedBrightnessToFraction(brightness)
}

open class ControlPanelGateway(
    private val context: Context? = null,
    private val dispatchers: AuroraDispatchers? = null,
) {
    companion object {
        const val DEFAULT_MIN_BRIGHTNESS: Int = 10
        const val DEFAULT_MAX_BRIGHTNESS: Int = 255
        private const val DEFAULT_INITIAL_BRIGHTNESS: Int = 140

        internal fun resolveMaxScreenBrightness(
            configuredMax: Int?,
            currentRawBrightness: Int,
            previouslyObservedMax: Int = DEFAULT_MAX_BRIGHTNESS,
        ): Int {
            val base = configuredMax?.takeIf { it >= DEFAULT_MAX_BRIGHTNESS } ?: DEFAULT_MAX_BRIGHTNESS
            return maxOf(base, currentRawBrightness, previouslyObservedMax).coerceAtLeast(DEFAULT_MAX_BRIGHTNESS)
        }

        internal fun resolveMinScreenBrightness(
            configuredMin: Int?,
            maxRawBrightness: Int,
        ): Int {
            val safeMax = maxRawBrightness.coerceAtLeast(DEFAULT_MAX_BRIGHTNESS)
            if (safeMax <= DEFAULT_MAX_BRIGHTNESS) {
                return configuredMin?.takeIf { it in DEFAULT_MIN_BRIGHTNESS until safeMax } ?: DEFAULT_MIN_BRIGHTNESS
            }
            return configuredMin?.takeIf { it in 1 until safeMax }
                ?: (safeMax * 0.01f).roundToInt().coerceIn(1, DEFAULT_MIN_BRIGHTNESS)
        }

        internal fun rawBrightnessToFraction(
            rawBrightness: Int,
            maxRawBrightness: Int,
            minRawBrightness: Int = DEFAULT_MIN_BRIGHTNESS,
        ): Float {
            val safeMax = maxRawBrightness.coerceAtLeast(DEFAULT_MAX_BRIGHTNESS)
            val safeMin = minRawBrightness.coerceIn(1, safeMax - 1)
            val clamped = rawBrightness.coerceIn(safeMin, safeMax)
            return ((clamped - safeMin).toFloat() / (safeMax - safeMin).toFloat()).coerceIn(0f, 1f)
        }

        internal fun fractionToRawBrightness(
            fraction: Float,
            maxRawBrightness: Int,
            minRawBrightness: Int = DEFAULT_MIN_BRIGHTNESS,
        ): Int {
            val safeMax = maxRawBrightness.coerceAtLeast(DEFAULT_MAX_BRIGHTNESS)
            val safeMin = minRawBrightness.coerceIn(1, safeMax - 1)
            val clamped = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0.5f
            return (safeMin + (clamped * (safeMax - safeMin)).roundToInt()).coerceIn(safeMin, safeMax)
        }

        internal fun normalizedBrightnessToFraction(normalizedBrightness: Int): Float {
            val clamped = normalizedBrightness.coerceIn(DEFAULT_MIN_BRIGHTNESS, DEFAULT_MAX_BRIGHTNESS)
            return ((clamped - DEFAULT_MIN_BRIGHTNESS).toFloat() /
                (DEFAULT_MAX_BRIGHTNESS - DEFAULT_MIN_BRIGHTNESS).toFloat()).coerceIn(0f, 1f)
        }

        internal fun fractionToNormalizedBrightness(fraction: Float): Int {
            val clamped = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0.5f
            return (DEFAULT_MIN_BRIGHTNESS +
                (clamped * (DEFAULT_MAX_BRIGHTNESS - DEFAULT_MIN_BRIGHTNESS)).roundToInt())
                .coerceIn(DEFAULT_MIN_BRIGHTNESS, DEFAULT_MAX_BRIGHTNESS)
        }

        internal fun rawBrightnessToNormalized(
            rawBrightness: Int,
            maxRawBrightness: Int,
            minRawBrightness: Int = DEFAULT_MIN_BRIGHTNESS,
        ): Int {
            if (maxRawBrightness <= DEFAULT_MAX_BRIGHTNESS && minRawBrightness == DEFAULT_MIN_BRIGHTNESS) {
                return rawBrightness.coerceIn(DEFAULT_MIN_BRIGHTNESS, DEFAULT_MAX_BRIGHTNESS)
            }
            return fractionToNormalizedBrightness(
                rawBrightnessToFraction(rawBrightness, maxRawBrightness, minRawBrightness),
            )
        }

        internal fun normalizedToRawBrightness(
            normalizedBrightness: Int,
            maxRawBrightness: Int,
            minRawBrightness: Int = DEFAULT_MIN_BRIGHTNESS,
        ): Int {
            if (maxRawBrightness <= DEFAULT_MAX_BRIGHTNESS && minRawBrightness == DEFAULT_MIN_BRIGHTNESS) {
                return normalizedBrightness.coerceIn(DEFAULT_MIN_BRIGHTNESS, DEFAULT_MAX_BRIGHTNESS)
            }
            return fractionToRawBrightness(
                normalizedBrightnessToFraction(normalizedBrightness),
                maxRawBrightness,
                minRawBrightness,
            )
        }
    }

    private val cameraManager: CameraManager? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        context?.getSystemService(CameraManager::class.java)
    }
    private val audioManager: AudioManager? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        context?.getSystemService(AudioManager::class.java)
    }

    private val gatewayScope: CoroutineScope by lazy(LazyThreadSafetyMode.PUBLICATION) {
        CoroutineScope(SupervisorJob() + (dispatchers?.io ?: Dispatchers.IO))
    }

    private val configuredMaxBrightness: Int? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        readSystemIntegerResource("config_screenBrightnessSettingMaximum")
    }

    private val configuredMinBrightness: Int? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        readSystemIntegerResource("config_screenBrightnessSettingMinimum")
    }

    @Volatile
    private var observedMaxBrightness: Int = DEFAULT_MAX_BRIGHTNESS

    private val hardwareInitLock = Any()
    private val hardwareInitialized = AtomicBoolean(false)
    private val torchCallbackRegistered = AtomicBoolean(false)
    private val torchMutationMutex = Mutex()
    private val torchExecutionLock = Any()
    private val torchDispatchLock = Any()
    private val settingsMutationMutex = Mutex()
    private val settingsExecutionLock = Any()
    private val torchRevision = AtomicLong(0L)
    private val volumeRevision = AtomicLong(0L)
    private val brightnessRevision = AtomicLong(0L)
    private val adaptiveRevision = AtomicLong(0L)

    @Volatile
    private var refreshJob: Job? = null

    @Volatile
    private var resolvedTorchCameraId: String? = null

    private val _state = MutableStateFlow(ControlPanelSnapshot())
    open val state: StateFlow<ControlPanelSnapshot> = _state.asStateFlow()

    @SuppressLint("DiscouragedApi")
    private fun readSystemIntegerResource(name: String): Int? {
        if (context == null) return null
        return safeSystemCall {
            val sysRes = Resources.getSystem() ?: return@safeSystemCall null
            val id = sysRes.getIdentifier(name, "integer", "android")
            if (id != 0) sysRes.getInteger(id) else null
        }.getOrNull()
    }

    private fun isMainThread(): Boolean {
        val mainLooper = safeSystemCall { Looper.getMainLooper() }.getOrNull() ?: return false
        return safeSystemCall { Looper.myLooper() === mainLooper }.getOrNull() ?: false
    }

    private fun resolveActiveBrightnessRange(currentRawBrightness: Int = DEFAULT_INITIAL_BRIGHTNESS): Pair<Int, Int> {
        val maxRaw = resolveMaxScreenBrightness(
            configuredMax = configuredMaxBrightness,
            currentRawBrightness = currentRawBrightness,
            previouslyObservedMax = observedMaxBrightness,
        )
        if (maxRaw > observedMaxBrightness) {
            observedMaxBrightness = maxRaw
        }
        val minRaw = resolveMinScreenBrightness(configuredMinBrightness, maxRaw)
        return minRaw to maxRaw
    }

    private fun ensureHardwareInitializedBlocking() {
        if (context == null || hardwareInitialized.get()) return
        synchronized(hardwareInitLock) {
            if (hardwareInitialized.get()) return
            val camMgr = cameraManager
            val camId = safeSystemCall {
                camMgr?.cameraIdList?.firstOrNull { id ->
                    val chars = camMgr.getCameraCharacteristics(id)
                    val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    val facing = chars.get(CameraCharacteristics.LENS_FACING)
                    hasFlash && (facing == CameraCharacteristics.LENS_FACING_BACK || facing == null)
                } ?: camMgr?.cameraIdList?.firstOrNull { id ->
                    camMgr.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }.getOrNull()
            resolvedTorchCameraId = camId
            if (camId != null) {
                hardwareInitialized.set(true)
            }

            if (camMgr != null && camId != null && torchCallbackRegistered.compareAndSet(false, true)) {
                safeSystemCall {
                    camMgr.registerTorchCallback(
                        object : CameraManager.TorchCallback() {
                            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                                if (cameraId == camId) {
                                    torchRevision.incrementAndGet()
                                    _state.update { it.copy(isTorchOn = enabled, isTorchAvailable = true) }
                                }
                            }

                            override fun onTorchModeUnavailable(cameraId: String) {
                                if (cameraId == camId) {
                                    torchRevision.incrementAndGet()
                                    _state.update { it.copy(isTorchOn = false) }
                                }
                            }
                        },
                        Handler(Looper.getMainLooper()),
                    )
                }
            }
        }
    }

    internal open val hasPlatformContext: Boolean
        get() = context != null

    internal open fun isMainThreadCheck(): Boolean = isMainThread()

    internal open fun hasTorchHardwareAvailable(): Boolean = cameraManager != null

    internal open fun ensureTorchHardwareReady(): Boolean {
        ensureHardwareInitializedBlocking()
        return cameraManager != null && resolvedTorchCameraId != null
    }

    internal open fun applyTorchHardware(next: Boolean): SystemResult<Boolean> {
        val camMgr = cameraManager ?: return SystemResult.Failure("Flashlight unavailable")
        val camId = resolvedTorchCameraId ?: return SystemResult.Failure("Flashlight unavailable")
        return safeSystemCall {
            camMgr.setTorchMode(camId, next)
            next
        }
    }

    internal open fun canWriteSystemSettings(): Boolean =
        context?.let { ctx -> safeSystemCall { Settings.System.canWrite(ctx) }.getOrNull() ?: false } ?: false

    internal open fun writeAdaptiveBrightnessMode(enabled: Boolean): SystemResult<Boolean> {
        val ctx = context ?: return SystemResult.Failure("Context unavailable")
        return safeSystemCall {
            val mode = if (enabled) {
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            } else {
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            }
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
            enabled
        }
    }

    internal open fun writeScreenBrightnessRaw(normalizedValue: Int): SystemResult<Pair<Int, Int>> {
        val ctx = context ?: return SystemResult.Failure("Context unavailable")
        return safeSystemCall {
            val currentRaw = safeSystemCall {
                Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, DEFAULT_INITIAL_BRIGHTNESS)
            }.getOrNull() ?: DEFAULT_INITIAL_BRIGHTNESS
            val (minRaw, maxRaw) = resolveActiveBrightnessRange(currentRaw)
            val clampedNormalized = normalizedValue.coerceIn(DEFAULT_MIN_BRIGHTNESS, DEFAULT_MAX_BRIGHTNESS)
            val targetRaw = normalizedToRawBrightness(clampedNormalized, maxRaw, minRaw)
            Settings.System.putInt(
                ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(
                ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                targetRaw,
            )
            clampedNormalized to maxRaw
        }
    }

    internal open fun readInitialSnapshotFromSystem(): ControlPanelSnapshot = readInitialSnapshot()

    private fun mergeSnapshotWithMutationRevisions(
        current: ControlPanelSnapshot,
        fresh: ControlPanelSnapshot,
        startTorchRev: Long,
        startVolRev: Long,
        startBrightnessRev: Long,
        startAdaptiveRev: Long,
    ): ControlPanelSnapshot {
        val torchUnchanged = torchRevision.get() == startTorchRev
        val volUnchanged = volumeRevision.get() == startVolRev
        val brightnessUnchanged = brightnessRevision.get() == startBrightnessRev
        val adaptiveUnchanged = adaptiveRevision.get() == startAdaptiveRev
        return current.copy(
            isTorchAvailable = fresh.isTorchAvailable || current.isTorchAvailable,
            // Live torch state is owned by TorchCallback; readInitialSnapshot has no sync getter.
            isTorchOn = current.isTorchOn,
            mediaVolume = if (volUnchanged) fresh.mediaVolume else current.mediaVolume,
            maxMediaVolume = if (volUnchanged) fresh.maxMediaVolume else current.maxMediaVolume,
            brightness = if (brightnessUnchanged) fresh.brightness else current.brightness,
            maxBrightness = if (brightnessUnchanged) fresh.maxBrightness else current.maxBrightness,
            canWriteSettings = fresh.canWriteSettings,
            isAdaptiveBrightness = if (adaptiveUnchanged) fresh.isAdaptiveBrightness else current.isAdaptiveBrightness,
        )
    }

    open fun refreshSnapshot() {
        if (!hasPlatformContext) {
            val startTorchRev = torchRevision.get()
            val startVolRev = volumeRevision.get()
            val startBrightnessRev = brightnessRevision.get()
            val startAdaptiveRev = adaptiveRevision.get()
            val fresh = readInitialSnapshotFromSystem()
            _state.update { current ->
                mergeSnapshotWithMutationRevisions(
                    current = current,
                    fresh = fresh,
                    startTorchRev = startTorchRev,
                    startVolRev = startVolRev,
                    startBrightnessRev = startBrightnessRev,
                    startAdaptiveRev = startAdaptiveRev,
                )
            }
            return
        }
        refreshJob?.cancel()
        refreshJob = gatewayScope.launch {
            val startTorchRev = torchRevision.get()
            val startVolRev = volumeRevision.get()
            val startBrightnessRev = brightnessRevision.get()
            val startAdaptiveRev = adaptiveRevision.get()
            ensureTorchHardwareReady()
            val fresh = readInitialSnapshotFromSystem()
            _state.update { current ->
                mergeSnapshotWithMutationRevisions(
                    current = current,
                    fresh = fresh,
                    startTorchRev = startTorchRev,
                    startVolRev = startVolRev,
                    startBrightnessRev = startBrightnessRev,
                    startAdaptiveRev = startAdaptiveRev,
                )
            }
        }
    }

    open fun refreshState() = refreshSnapshot()

    private fun applyTorchTargetBlocking(
        explicitTarget: Boolean?,
        fallbackOnFailure: Boolean = false,
    ): SystemResult<Boolean> {
        synchronized(torchExecutionLock) {
            if (!ensureTorchHardwareReady()) {
                torchRevision.incrementAndGet()
                _state.update { it.copy(isTorchOn = false, isTorchAvailable = false) }
                return SystemResult.Failure("Flashlight unavailable")
            }
            torchRevision.incrementAndGet()
            val next = explicitTarget ?: !_state.value.isTorchOn
            val result = applyTorchHardware(next)
            if (result is SystemResult.Success) {
                _state.update { it.copy(isTorchOn = result.data, isTorchAvailable = true) }
            } else if (result is SystemResult.Failure) {
                _state.update { it.copy(isTorchOn = fallbackOnFailure) }
            }
            return result
        }
    }

    open fun toggleTorch(): SystemResult<Boolean> {
        if (!hasPlatformContext) return SystemResult.Failure("Flashlight unavailable")
        if (!hasTorchHardwareAvailable()) return SystemResult.Failure("Flashlight unavailable")
        if (isMainThreadCheck()) {
            val prev: Boolean
            val next: Boolean
            synchronized(torchDispatchLock) {
                if (hardwareInitialized.get() && resolvedTorchCameraId == null) {
                    return SystemResult.Failure("Flashlight unavailable")
                }
                prev = _state.value.isTorchOn
                next = !prev
                torchRevision.incrementAndGet()
                _state.update { it.copy(isTorchOn = next) }
            }
            gatewayScope.launch {
                torchMutationMutex.withLock {
                    if (hasTorchHardwareAvailable()) {
                        applyTorchTargetBlocking(explicitTarget = next, fallbackOnFailure = prev)
                    }
                }
            }
            return SystemResult.Success(next)
        }
        return applyTorchTargetBlocking(explicitTarget = null, fallbackOnFailure = false)
    }

    open fun setMediaVolume(volume: Int): SystemResult<Unit> {
        return safeSystemCall {
            val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
            val clamped = volume.coerceIn(0, maxVol)
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
            volumeRevision.incrementAndGet()
            _state.update { it.copy(mediaVolume = clamped, maxMediaVolume = maxVol) }
        }
    }

    open fun dispatchMediaKey(keyCode: Int): SystemResult<Unit> {
        if (context == null) return SystemResult.Success(Unit)
        val am = audioManager ?: return SystemResult.Failure("Audio service unavailable")
        gatewayScope.launch {
            safeSystemCall {
                val eventTime = safeSystemCall { SystemClock.uptimeMillis() }.getOrNull() ?: 0L
                am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
                am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
            }
        }
        return SystemResult.Success(Unit)
    }

    open fun isAdaptiveBrightnessEnabled(): Boolean {
        val ctx = context ?: return false
        return safeSystemCall {
            Settings.System.getInt(
                ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrNull() ?: false
    }

    private fun setAdaptiveBrightnessEnabledBlocking(
        enabled: Boolean,
    ): SystemResult<Boolean> {
        synchronized(settingsExecutionLock) {
            if (!canWriteSystemSettings()) {
                _state.update { it.copy(canWriteSettings = false) }
                return SystemResult.Failure("Write settings permission required")
            }
            adaptiveRevision.incrementAndGet()
            val result = writeAdaptiveBrightnessMode(enabled)
            if (result is SystemResult.Success) {
                _state.update { it.copy(isAdaptiveBrightness = result.data, canWriteSettings = true) }
            }
            return result
        }
    }

    open fun setAdaptiveBrightnessEnabled(enabled: Boolean): SystemResult<Boolean> {
        if (!hasPlatformContext) return SystemResult.Failure("Context unavailable")
        if (isMainThreadCheck()) {
            if (!canWriteSystemSettings()) {
                _state.update { it.copy(canWriteSettings = false) }
                return SystemResult.Failure("Write settings permission required")
            }
            adaptiveRevision.incrementAndGet()
            _state.update { it.copy(isAdaptiveBrightness = enabled, canWriteSettings = true) }
            gatewayScope.launch {
                settingsMutationMutex.withLock {
                    setAdaptiveBrightnessEnabledBlocking(enabled)
                }
            }
            return SystemResult.Success(enabled)
        }
        return setAdaptiveBrightnessEnabledBlocking(enabled)
    }

    private fun setScreenBrightnessBlocking(
        normalizedValue: Int,
    ): SystemResult<Unit> {
        synchronized(settingsExecutionLock) {
            if (!canWriteSystemSettings()) {
                _state.update { it.copy(canWriteSettings = false) }
                return SystemResult.Failure("Write settings permission required")
            }
            brightnessRevision.incrementAndGet()
            adaptiveRevision.incrementAndGet()
            return when (val result = writeScreenBrightnessRaw(normalizedValue)) {
                is SystemResult.Success -> {
                    val (clampedNormalized, maxRaw) = result.data
                    _state.update {
                        it.copy(
                            brightness = clampedNormalized,
                            maxBrightness = maxRaw,
                            isAdaptiveBrightness = false,
                            canWriteSettings = true,
                        )
                    }
                    SystemResult.Success(Unit)
                }
                is SystemResult.Failure -> result
            }
        }
    }

    open fun setScreenBrightness(value: Int): SystemResult<Unit> {
        if (!hasPlatformContext) return SystemResult.Failure("Context unavailable")
        if (isMainThreadCheck()) {
            if (!canWriteSystemSettings()) {
                _state.update { it.copy(canWriteSettings = false) }
                return SystemResult.Failure("Write settings permission required")
            }
            val clampedNormalized = value.coerceIn(DEFAULT_MIN_BRIGHTNESS, DEFAULT_MAX_BRIGHTNESS)
            brightnessRevision.incrementAndGet()
            adaptiveRevision.incrementAndGet()
            _state.update {
                it.copy(
                    brightness = clampedNormalized,
                    isAdaptiveBrightness = false,
                    canWriteSettings = true,
                )
            }
            gatewayScope.launch {
                settingsMutationMutex.withLock {
                    setScreenBrightnessBlocking(clampedNormalized)
                }
            }
            return SystemResult.Success(Unit)
        }
        return setScreenBrightnessBlocking(value)
    }

    open fun setScreenBrightnessFraction(fraction: Float): SystemResult<Unit> =
        setScreenBrightness(fractionToNormalizedBrightness(fraction))

    open fun openWriteSettingsPermission(): SystemResult<Unit> {
        val ctx = context ?: return SystemResult.Failure("Context unavailable")
        return safeSystemCall {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${ctx.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        }
    }

    open fun openInternetPanel(): SystemResult<Unit> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            launchSettingsIntent(
                primaryAction = Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
                fallbackAction = Settings.ACTION_WIFI_SETTINGS,
            )
        } else {
            launchSettingsIntent(primaryAction = Settings.ACTION_WIFI_SETTINGS)
        }
    }

    open fun openBluetoothSettings(): SystemResult<Unit> =
        launchSettingsIntent(primaryAction = Settings.ACTION_BLUETOOTH_SETTINGS)

    open fun openDisplaySettings(): SystemResult<Unit> =
        launchSettingsIntent(primaryAction = Settings.ACTION_DISPLAY_SETTINGS)

    open fun openSoundAndDndSettings(): SystemResult<Unit> =
        launchSettingsIntent(
            primaryAction = Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS,
            fallbackAction = Settings.ACTION_SOUND_SETTINGS,
        )

    @SuppressLint("WrongConstant", "PrivateApi", "DiscouragedPrivateApi")
    open fun expandNotificationShade(): Boolean {
        val ctx = context ?: return false
        return safeSystemCall("expandNotificationShade") {
            val service = ctx.getSystemService("statusbar") ?: return@safeSystemCall false
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expandMethod = statusBarManager.getMethod("expandNotificationsPanel")
            expandMethod.invoke(service)
            true
        }.getOrDefault(false)
    }

    private fun launchSettingsIntent(
        primaryAction: String,
        fallbackAction: String? = null,
    ): SystemResult<Unit> {
        val ctx = context ?: return SystemResult.Failure("Context unavailable")
        return safeSystemCall {
            val pm = ctx.packageManager
            val primaryIntent = Intent(primaryAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (primaryIntent.resolveActivity(pm) != null) {
                ctx.startActivity(primaryIntent)
                return@safeSystemCall
            }
            if (!fallbackAction.isNullOrBlank() && fallbackAction != primaryAction) {
                val fallbackIntent = Intent(fallbackAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (fallbackIntent.resolveActivity(pm) != null) {
                    ctx.startActivity(fallbackIntent)
                    return@safeSystemCall
                }
            }
            ctx.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun readInitialSnapshot(): ControlPanelSnapshot {
        val maxVol = safeSystemCall {
            audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
        }.getOrNull()?.coerceAtLeast(1) ?: 15
        val curVol = safeSystemCall {
            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
        }.getOrNull()?.coerceIn(0, maxVol) ?: (maxVol / 2)
        val rawBrightness = safeSystemCall {
            val cr = context?.contentResolver ?: return@safeSystemCall DEFAULT_INITIAL_BRIGHTNESS
            Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, DEFAULT_INITIAL_BRIGHTNESS)
        }.getOrNull() ?: DEFAULT_INITIAL_BRIGHTNESS
        val (minRaw, maxRaw) = resolveActiveBrightnessRange(rawBrightness)
        val normalizedBrightness = rawBrightnessToNormalized(rawBrightness, maxRaw, minRaw)
        val canWrite = safeSystemCall { context?.let { Settings.System.canWrite(it) } ?: false }.getOrNull() ?: false
        val adaptiveBrightness = isAdaptiveBrightnessEnabled()

        return ControlPanelSnapshot(
            isTorchAvailable = resolvedTorchCameraId != null,
            isTorchOn = false,
            mediaVolume = curVol,
            maxMediaVolume = maxVol,
            brightness = normalizedBrightness,
            canWriteSettings = canWrite,
            maxBrightness = maxRaw,
            isAdaptiveBrightness = adaptiveBrightness,
        )
    }
}
