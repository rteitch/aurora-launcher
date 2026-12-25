package app.aurora.launcher.feature.controlpanel

import android.content.ComponentCallbacks2
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.platform.ControlPanelGateway
import app.aurora.launcher.core.platform.ControlPanelSnapshot
import app.aurora.launcher.core.platform.IconCacheAndLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControlPanelViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testDispatchers = AuroraDispatchers(
        main = testDispatcher,
        io = testDispatcher,
        default = testDispatcher,
    )

    private class TestControlPanelGateway(
        initialSnapshot: ControlPanelSnapshot = ControlPanelSnapshot(
            isTorchAvailable = true,
            isTorchOn = false,
            mediaVolume = 5,
            maxMediaVolume = 15,
            brightness = 120,
            canWriteSettings = true,
        ),
    ) : ControlPanelGateway() {
        private val _mockState = MutableStateFlow(initialSnapshot)
        override val state: StateFlow<ControlPanelSnapshot> = _mockState.asStateFlow()

        var lastMediaKeyCode: Int? = null
        var torchShouldFail: Boolean = false
        var lastBrightnessFraction: Float? = null

        override fun toggleTorch(): SystemResult<Boolean> {
            if (torchShouldFail) {
                return SystemResult.Failure("Camera in use")
            }
            val next = !_mockState.value.isTorchOn
            _mockState.update { it.copy(isTorchOn = next) }
            return SystemResult.Success(next)
        }

        override fun setAdaptiveBrightnessEnabled(enabled: Boolean): SystemResult<Boolean> {
            _mockState.update { it.copy(isAdaptiveBrightness = enabled) }
            return SystemResult.Success(enabled)
        }

        override fun setScreenBrightnessFraction(fraction: Float): SystemResult<Unit> {
            lastBrightnessFraction = fraction
            val normalized = (10 + (fraction.coerceIn(0f, 1f) * 245f)).toInt().coerceIn(10, 255)
            _mockState.update { it.copy(brightness = normalized, isAdaptiveBrightness = false) }
            return SystemResult.Success(Unit)
        }

        override fun setMediaVolume(volume: Int): SystemResult<Unit> {
            val clamped = volume.coerceIn(0, _mockState.value.maxMediaVolume)
            _mockState.update { it.copy(mediaVolume = clamped) }
            return SystemResult.Success(Unit)
        }

        override fun setScreenBrightness(value: Int): SystemResult<Unit> {
            val clamped = value.coerceIn(10, 255)
            _mockState.update { it.copy(brightness = clamped) }
            return SystemResult.Success(Unit)
        }

        override fun dispatchMediaKey(keyCode: Int): SystemResult<Unit> {
            lastMediaKeyCode = keyCode
            return SystemResult.Success(Unit)
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `state reflects initial snapshot and updates on volume and torch actions`() = runTest(testDispatcher) {
        val gateway = TestControlPanelGateway()
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect()
        }
        advanceUntilIdle()

        assertEquals(5, viewModel.state.value.mediaVolume)
        assertFalse(viewModel.state.value.isTorchOn)

        viewModel.setVolume(10)
        advanceUntilIdle()
        assertEquals(10, viewModel.state.value.mediaVolume)

        viewModel.toggleTorch()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isTorchOn)
    }

    @Test
    fun `media controls dispatch correct key codes`() = runTest(testDispatcher) {
        val gateway = TestControlPanelGateway()
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        viewModel.mediaPlayPause()
        assertEquals(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, gateway.lastMediaKeyCode)

        viewModel.mediaNext()
        assertEquals(android.view.KeyEvent.KEYCODE_MEDIA_NEXT, gateway.lastMediaKeyCode)

        viewModel.mediaPrev()
        assertEquals(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, gateway.lastMediaKeyCode)
    }

    @Test
    fun `brightness adjustment clamps and updates state`() = runTest(testDispatcher) {
        val gateway = TestControlPanelGateway()
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        viewModel.setBrightness(200)
        advanceUntilIdle()
        assertEquals(200, viewModel.state.value.brightness)
    }

    @Test
    fun `setAdaptiveBrightness reports failure callback when gateway rejects change`() = runTest(testDispatcher) {
        val gateway = object : ControlPanelGateway() {
            private val _mock = MutableStateFlow(ControlPanelSnapshot(canWriteSettings = true, isAdaptiveBrightness = false))
            override val state: StateFlow<ControlPanelSnapshot> = _mock.asStateFlow()
            override fun setAdaptiveBrightnessEnabled(enabled: Boolean): SystemResult<Boolean> =
                SystemResult.Failure("Write settings denied")
        }
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        var failureReason: String? = null
        viewModel.setAdaptiveBrightness(true, onFailure = { failureReason = it })
        advanceUntilIdle()

        assertEquals("Write settings denied", failureReason)
        assertFalse(viewModel.state.value.isAdaptiveBrightness)
    }

    @Test
    fun `computeControlPanelLayoutMetrics centers at 520dp and adapts tiles for compact landscape and tablet`() {
        val portraitPhone = computeControlPanelLayoutMetrics(screenWidthDp = 411, screenHeightDp = 915)
        assertFalse(portraitPhone.isCompactLandscape)
        assertEquals(520, portraitPhone.maxWidthDp)
        assertEquals(2, portraitPhone.tileColumns)
        assertEquals(64, portraitPhone.tileMinHeightDp)

        val compactLandscape = computeControlPanelLayoutMetrics(screenWidthDp = 800, screenHeightDp = 360)
        assertTrue(compactLandscape.isCompactLandscape)
        assertEquals(520, compactLandscape.maxWidthDp)
        assertEquals(3, compactLandscape.tileColumns)
        assertEquals(52, compactLandscape.tileMinHeightDp)

        val tabletLandscape = computeControlPanelLayoutMetrics(screenWidthDp = 1280, screenHeightDp = 800)
        assertFalse(tabletLandscape.isCompactLandscape)
        assertEquals(520, tabletLandscape.maxWidthDp)
        assertEquals(3, tabletLandscape.tileColumns)
        assertEquals(64, tabletLandscape.tileMinHeightDp)
    }

    @Test
    fun `volume and brightness percentage helpers clamp out-of-range inputs safely`() {
        assertEquals(0, computeVolumePercent(volume = -3, maxVolume = 15))
        assertEquals(100, computeVolumePercent(volume = 20, maxVolume = 15))
        assertEquals(50, computeVolumePercent(volume = 5, maxVolume = 10))
        assertEquals(0, computeVolumePercent(volume = 0, maxVolume = 0))

        assertEquals(0, computeBrightnessPercent(brightness = 0))
        assertEquals(0, computeBrightnessPercent(brightness = 10))
        assertEquals(100, computeBrightnessPercent(brightness = 255))
        assertEquals(100, computeBrightnessPercent(brightness = 400))
    }

    @Test
    fun `setVolume and setBrightness clamp extremes and refresh updates state on reopen`() = runTest(testDispatcher) {
        var refreshedCount = 0
        val gateway = object : ControlPanelGateway() {
            private val _mock = MutableStateFlow(
                ControlPanelSnapshot(
                    isTorchAvailable = true,
                    isTorchOn = false,
                    mediaVolume = 5,
                    maxMediaVolume = 15,
                    brightness = 120,
                    canWriteSettings = false,
                ),
            )
            override val state: StateFlow<ControlPanelSnapshot> = _mock.asStateFlow()
            override fun refreshSnapshot() {
                refreshedCount++
                _mock.update { it.copy(canWriteSettings = true, mediaVolume = 8) }
            }
            override fun setMediaVolume(volume: Int): SystemResult<Unit> {
                _mock.update { it.copy(mediaVolume = volume) }
                return SystemResult.Success(Unit)
            }
            override fun setScreenBrightness(value: Int): SystemResult<Unit> {
                _mock.update { it.copy(brightness = value) }
                return SystemResult.Success(Unit)
            }
        }
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        viewModel.setVolume(99)
        advanceUntilIdle()
        assertEquals(15, viewModel.state.value.mediaVolume)
        viewModel.setVolume(-5)
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.mediaVolume)

        viewModel.setBrightness(500)
        advanceUntilIdle()
        assertEquals(255, viewModel.state.value.brightness)
        viewModel.setBrightness(0)
        advanceUntilIdle()
        assertEquals(10, viewModel.state.value.brightness)

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(1, refreshedCount)
        assertTrue(viewModel.state.value.canWriteSettings)
        assertEquals(8, viewModel.state.value.mediaVolume)
    }

    @Test
    fun `computeBatteryPercent and shouldDismissControlPanelSwipeUp handle edge cases safely`() {
        assertNull(computeBatteryPercent(level = -1, scale = 100))
        assertNull(computeBatteryPercent(level = 50, scale = 0))
        assertNull(computeBatteryPercent(level = 50, scale = -10))
        assertEquals(0, computeBatteryPercent(level = 0, scale = 100))
        assertEquals(74, computeBatteryPercent(level = 74, scale = 100))
        assertEquals(100, computeBatteryPercent(level = 120, scale = 100))

        assertFalse(shouldDismissControlPanelSwipeUp(dragOffsetPx = 0f, thresholdPx = 64f))
        assertFalse(shouldDismissControlPanelSwipeUp(dragOffsetPx = -63.5f, thresholdPx = 64f))
        assertTrue(shouldDismissControlPanelSwipeUp(dragOffsetPx = -64f, thresholdPx = 64f))
        assertTrue(shouldDismissControlPanelSwipeUp(dragOffsetPx = -110f, thresholdPx = 64f))
    }

    @Test
    fun `brightness fraction and adaptive brightness update gateway cleanly on high-scale OEM snapshot`() = runTest(testDispatcher) {
        val gateway = TestControlPanelGateway(
            initialSnapshot = ControlPanelSnapshot(
                isTorchAvailable = true,
                brightness = 132,
                maxBrightness = 4095,
                canWriteSettings = true,
                isAdaptiveBrightness = false,
            ),
        )
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        viewModel.setAdaptiveBrightness(true)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isAdaptiveBrightness)

        var committed = false
        viewModel.commitBrightnessFraction(0.75f) { committed = true }
        advanceUntilIdle()
        assertTrue(committed)
        assertEquals(0.75f, gateway.lastBrightnessFraction)
        assertFalse(viewModel.state.value.isAdaptiveBrightness)
        assertEquals(75, computeBrightnessFractionPercent(0.75f))
        assertEquals(0, computeBrightnessFractionPercent(Float.NaN))
        assertEquals(100, computeBrightnessFractionPercent(1.5f))
    }

    @Test
    fun `toggleTorch reports failure callback when hardware torch fails`() = runTest(testDispatcher) {
        val gateway = TestControlPanelGateway().apply { torchShouldFail = true }
        val viewModel = ControlPanelViewModel(gateway, dispatchers = testDispatchers)

        var failureNotified = false
        viewModel.toggleTorch(onFailure = { failureNotified = true })
        advanceUntilIdle()

        assertTrue(failureNotified)
        assertFalse(viewModel.state.value.isTorchOn)
    }

    @Test
    fun `commitVolume notifies after write and ram boost trims gently instead of evicting all`() = runTest(testDispatcher) {
        val trimLevels = mutableListOf<Int>()
        val recordingIconLoader = object : IconCacheAndLoader() {
            override fun trimMemory(level: Int) {
                trimLevels += level
            }
        }
        val gateway = TestControlPanelGateway()
        val viewModel = ControlPanelViewModel(
            gateway = gateway,
            iconLoader = recordingIconLoader,
            dispatchers = testDispatchers,
        )

        var volumeCommitted = false
        viewModel.commitVolume(11) { volumeCommitted = true }
        advanceUntilIdle()
        assertTrue(volumeCommitted)
        assertEquals(11, viewModel.state.value.mediaVolume)

        var boostDone = false
        viewModel.trimIconCacheAsync { boostDone = true }
        advanceUntilIdle()
        assertTrue(boostDone)
        assertEquals(listOf(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW), trimLevels)
    }
}

