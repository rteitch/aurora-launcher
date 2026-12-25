package app.aurora.launcher.core.platform

import android.content.ComponentCallbacks2
import android.view.MotionEvent
import androidx.compose.ui.graphics.ImageBitmap
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.WidgetProviderCandidate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class PlatformRemediationTest {

    // -------------------------------------------------------------------------
    // AppWidgetHostManager safety, lifecycle & sizing
    // -------------------------------------------------------------------------

    @Test
    fun `AppWidgetHostManager profile and description helpers survive OEM NPE and Resource errors`() {
        val serialFromThrowingProfile = AppWidgetHostManager.resolveProviderUserSerialSafely(
            profileProvider = { throw NullPointerException("Malformed OEM AppWidgetProviderInfo.providerInfo") },
            serialProvider = { 99L },
        )
        assertEquals(0L, serialFromThrowingProfile)

        val serialFromNullProfile = AppWidgetHostManager.resolveProviderUserSerialSafely(
            profileProvider = { null },
            serialProvider = { 99L },
        )
        assertEquals(0L, serialFromNullProfile)

        val descriptionFromThrowingResource = AppWidgetHostManager.resolveProviderDescriptionSafely {
            throw IllegalStateException("Work profile resource missing")
        }
        assertEquals("", descriptionFromThrowingResource)

        val validDescription = AppWidgetHostManager.resolveProviderDescriptionSafely {
            "Live calendar agenda"
        }
        assertEquals("Live calendar agenda", validDescription)
    }

    @Test
    fun `AppWidgetHostManager matchProviderInfoSafely skips crashing entries and prioritizes profile match`() {
        data class FakeProvider(
            val pkg: String?,
            val cls: String?,
            val serial: Long,
            val throwOnSerial: Boolean = false,
            val throwOnPkg: Boolean = false,
        )

        val target = ComponentKey("com.example.weather", "ForecastProvider", 10L)
        val brokenPkg = FakeProvider("com.example.weather", "ForecastProvider", 10L, throwOnPkg = true)
        val personalCopy = FakeProvider("com.example.weather", "ForecastProvider", 0L)
        val brokenSerial = FakeProvider("com.example.weather", "ForecastProvider", 10L, throwOnSerial = true)
        val workCopy = FakeProvider("com.example.weather", "ForecastProvider", 10L)

        val exact = AppWidgetHostManager.matchProviderInfoSafely(
            providers = listOf(brokenPkg, personalCopy, brokenSerial, workCopy),
            target = target,
            packageNameOf = { if (it.throwOnPkg) throw NullPointerException("bad provider") else it.pkg },
            classNameOf = { it.cls },
            userSerialOf = { if (it.throwOnSerial) throw NullPointerException("bad profile") else it.serial },
        )
        assertEquals(workCopy, exact)

        val fallback = AppWidgetHostManager.matchProviderInfoSafely(
            providers = listOf(brokenPkg, personalCopy, brokenSerial),
            target = target,
            packageNameOf = { if (it.throwOnPkg) throw NullPointerException("bad provider") else it.pkg },
            classNameOf = { it.cls },
            userSerialOf = { if (it.throwOnSerial) throw NullPointerException("bad profile") else it.serial },
        )
        assertEquals(personalCopy, fallback)
    }

    @Test
    fun `AppWidgetHostManager null-context preview, allocate leak fix, low-RAM sizing, and measured dp work safely`() {
        val manager = AppWidgetHostManager(context = null)
        val systemCandidate = WidgetProviderCandidate(
            provider = ComponentKey("com.example.notes", "NotesWidget", 0L),
            appLabel = "Notes",
            widgetLabel = "Quick Note",
            description = "",
            defaultSpanX = 2,
            defaultSpanY = 2,
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 4,
            hasConfigurationActivity = false,
        )

        assertNull(manager.loadWidgetPreview(systemCandidate))
        assertNull(manager.loadWidgetAppIcon(systemCandidate))
        manager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)

        // allocateWidgetId must not prematurely flip hasActiveWidgets when bind/config may be cancelled.
        assertEquals(-1, manager.allocateWidgetId())
        assertFalse(manager.hasActiveWidgetsForTest())

        manager.setHasActiveWidgets(true)
        assertTrue(manager.hasActiveWidgetsForTest())
        manager.releaseUncommittedWidgetId(appWidgetId = 12, hasRemainingSystemWidgets = true)
        assertTrue(manager.hasActiveWidgetsForTest())
        manager.releaseUncommittedWidgetId(appWidgetId = 13, hasRemainingSystemWidgets = false)
        assertFalse(manager.hasActiveWidgetsForTest())

        assertEquals(
            AppWidgetHostManager.PREVIEW_CACHE_BYTES_LOW_RAM,
            AppWidgetHostManager.resolvePreviewCacheMaxBytes(isLowRamDevice = true),
        )
        assertEquals(
            AppWidgetHostManager.PREVIEW_CACHE_BYTES_NORMAL,
            AppWidgetHostManager.resolvePreviewCacheMaxBytes(isLowRamDevice = false),
        )

        val measured = AppWidgetHostManager.resolveWidgetSizeDp(spanX = 4, spanY = 2, widthDp = 328, heightDp = 164)
        assertEquals(328, measured.targetWidthDp)
        assertEquals(164, measured.targetHeightDp)
        assertEquals(328, measured.minWidthDp)
        assertEquals(164, measured.maxHeightDp)

        val spanFallback = AppWidgetHostManager.resolveWidgetSizeDp(spanX = 2, spanY = 2, widthDp = null, heightDp = null)
        assertEquals(124, spanFallback.minWidthDp)
        assertEquals(140, spanFallback.maxWidthDp)
        assertEquals(140, spanFallback.targetWidthDp)
    }

    // -------------------------------------------------------------------------
    // ControlPanelGateway dynamic >255 brightness scaling & adaptive API
    // -------------------------------------------------------------------------

    @Test
    fun `ControlPanelGateway maps 4095-scale OEM brightness accurately without clamping to 255`() {
        assertEquals(
            4095,
            ControlPanelGateway.resolveMaxScreenBrightness(configuredMax = 4095, currentRawBrightness = 512),
        )
        assertEquals(
            3000,
            ControlPanelGateway.resolveMaxScreenBrightness(configuredMax = null, currentRawBrightness = 3000),
        )
        assertEquals(
            3000,
            ControlPanelGateway.resolveMaxScreenBrightness(
                configuredMax = null,
                currentRawBrightness = 1200,
                previouslyObservedMax = 3000,
            ),
        )
        assertEquals(
            255,
            ControlPanelGateway.resolveMaxScreenBrightness(configuredMax = 0, currentRawBrightness = 140),
        )

        // 4095-scale OEM phone: 100% slider (255) maps to 4095 (NOT 255 / 6% near-black).
        val min4095 = ControlPanelGateway.resolveMinScreenBrightness(configuredMin = 1, maxRawBrightness = 4095)
        assertEquals(1, min4095)
        assertEquals(4095, ControlPanelGateway.normalizedToRawBrightness(255, maxRawBrightness = 4095, minRawBrightness = min4095))
        assertEquals(1, ControlPanelGateway.normalizedToRawBrightness(10, maxRawBrightness = 4095, minRawBrightness = min4095))

        val midRaw = ControlPanelGateway.normalizedToRawBrightness(133, maxRawBrightness = 4095, minRawBrightness = min4095)
        assertTrue("Expected ~50% of 4095, got $midRaw", midRaw in 2000..2120)

        val roundTripNormalized = ControlPanelGateway.rawBrightnessToNormalized(
            rawBrightness = 2048,
            maxRawBrightness = 4095,
            minRawBrightness = min4095,
        )
        assertTrue("Expected ~132 normalized for 2048/4095, got $roundTripNormalized", roundTripNormalized in 130..135)

        val fractionHalf = ControlPanelGateway.rawBrightnessToFraction(2048, maxRawBrightness = 4095, minRawBrightness = 1)
        assertEquals(0.5f, fractionHalf, 0.01f)
        assertEquals(4095, ControlPanelGateway.fractionToRawBrightness(1f, maxRawBrightness = 4095, minRawBrightness = 1))
        assertEquals(1, ControlPanelGateway.fractionToRawBrightness(0f, maxRawBrightness = 4095, minRawBrightness = 1))

        // Standard 255-scale device stays exact identity on 10..255.
        assertEquals(180, ControlPanelGateway.normalizedToRawBrightness(180, maxRawBrightness = 255))
        assertEquals(180, ControlPanelGateway.rawBrightnessToNormalized(180, maxRawBrightness = 255))

        val gateway = ControlPanelGateway(context = null)
        assertFalse(gateway.isAdaptiveBrightnessEnabled())
        assertTrue(gateway.setAdaptiveBrightnessEnabled(true) is SystemResult.Failure)
        assertTrue(gateway.toggleTorch() is SystemResult.Failure)
        assertTrue(gateway.setScreenBrightness(200) is SystemResult.Failure)
        assertTrue(gateway.setScreenBrightnessFraction(0.5f) is SystemResult.Failure)
        assertTrue(gateway.dispatchMediaKey(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) is SystemResult.Success)
    }

    // -------------------------------------------------------------------------
    // DefaultAppResolver intentresolver & Calendar timestamp URI
    // -------------------------------------------------------------------------

    @Test
    fun `DefaultAppResolver recognizes Google and OEM intentresolver packages and builds timestamped Calendar URI`() {
        assertTrue(DefaultAppResolver.isSystemResolverPackage("android"))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("com.android.intentresolver"))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("com.google.android.intentresolver"))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("com.samsung.android.intentresolver"))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("com.android.internal.app"))
        assertTrue(DefaultAppResolver.isSystemResolverPackage(null))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("   "))
        assertFalse(DefaultAppResolver.isSystemResolverPackage("com.google.android.calendar"))
        assertFalse(DefaultAppResolver.isSystemResolverPackage("com.android.chrome"))

        val nowMs = 1_760_000_123_456L
        assertEquals(
            "content://com.android.calendar/time/1760000123456",
            DefaultAppResolver.buildCalendarTimeUriString(nowMs),
        )
        assertEquals(
            "content://com.android.calendar/time/0",
            DefaultAppResolver.buildCalendarTimeUriString(-5L),
        )
    }

    // -------------------------------------------------------------------------
    // IconCacheAndLoader size normalization, disk eviction, LRU & no-default caching
    // -------------------------------------------------------------------------

    @Test
    fun `IconCacheAndLoader normalizes low-RAM eviction sizes, skips caching fallback default icon, and computes adaptive bleed`() {
        assertEquals(96, IconCacheAndLoader.normalizeIconSizePx(48, isLowRamDevice = false))
        assertEquals(96, IconCacheAndLoader.normalizeIconSizePx(96, isLowRamDevice = true))
        assertEquals(160, IconCacheAndLoader.normalizeIconSizePx(192, isLowRamDevice = true))
        assertEquals(192, IconCacheAndLoader.normalizeIconSizePx(192, isLowRamDevice = false))
        assertEquals(224, IconCacheAndLoader.normalizeIconSizePx(320, isLowRamDevice = false))

        val key = ComponentKey("com.example.chat", "MainActivity", 0L)
        val overrideSpec = IconOverrideSpec(key, customImagePath = "/files/custom_icons/chat.png")
        val lowRamEvictKeys = IconCacheAndLoader.buildEvictionKeysForComponent(
            key = key,
            iconPackPackage = "com.pack.alpha",
            overrideSpec = overrideSpec,
            isLowRamDevice = true,
        )
        assertTrue(lowRamEvictKeys.any { it.endsWith("|s160") })
        assertTrue(lowRamEvictKeys.any { it.endsWith("|s96") })
        assertTrue(lowRamEvictKeys.any { it.contains("file:/files/custom_icons/chat.png") && it.endsWith("|s160") })

        assertFalse(IconCacheAndLoader.shouldCacheResolvedIcon(isFallbackDefault = true))
        assertTrue(IconCacheAndLoader.shouldCacheResolvedIcon(isFallbackDefault = false))

        // AdaptiveIconDrawable standard 18/72 (-25%) bleed bounds.
        assertArrayEquals(intArrayOf(-48, -48, 240, 240), IconCacheAndLoader.computeAdaptiveLayerBounds(192))
        assertArrayEquals(intArrayOf(-24, -24, 120, 120), IconCacheAndLoader.computeAdaptiveLayerBounds(96))
    }

    @Test
    fun `IconCacheAndLoader evictPackage deletes prior-session disk PNGs and touchDiskFileIfStale updates only after 24h`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "aurora_icon_cache_test_${System.nanoTime()}").apply {
            mkdirs()
        }
        try {
            val chatKey = IconCacheAndLoader.buildCacheKey(
                key = ComponentKey("com.example.chat", "MainActivity", 0L),
                iconPackPackage = null,
                sizePx = 160,
            )
            val shortcutKey = IconCacheAndLoader.buildShortcutCacheKey(
                packageName = "com.example.chat",
                shortcutId = "dm_1",
                userSerial = 0L,
                iconPackPackage = null,
            )
            assertEquals("com.example.chat", IconCacheAndLoader.extractPackageNameFromCacheKey(chatKey))
            assertEquals("com.example.chat", IconCacheAndLoader.extractPackageNameFromCacheKey(shortcutKey))

            val chatFile = File(tempDir, "${IconCacheAndLoader.buildDiskFileStem(chatKey, "abcd1234")}.png").apply {
                writeBytes(byteArrayOf(1, 2, 3))
            }
            val otherFile = File(tempDir, "com.example.maps__ef567890.png").apply {
                writeBytes(byteArrayOf(4, 5, 6))
            }

            // Fresh loader (empty knownCacheKeys simulating cold restart) still deletes prior-session disk PNGs.
            val loader = IconCacheAndLoader(context = null).apply {
                diskCacheDirOverrideForTest = tempDir
            }
            val epochBefore = loader.cacheEpoch.value
            loader.evictPackage("com.example.chat")
            assertEquals(epochBefore + 1, loader.cacheEpoch.value)
            assertFalse(chatFile.exists())
            assertTrue(otherFile.exists())

            // Amortized 24h LRU touch: skip recent file, touch stale file (>24h old).
            val nowMs = System.currentTimeMillis()
            otherFile.setLastModified(nowMs - 60_000L)
            assertFalse(IconCacheAndLoader.touchDiskFileIfStale(otherFile, nowMs = nowMs))

            val staleTime = nowMs - (IconCacheAndLoader.DISK_LRU_TOUCH_INTERVAL_MS + 60_000L)
            otherFile.setLastModified(staleTime)
            assertTrue(IconCacheAndLoader.touchDiskFileIfStale(otherFile, nowMs = nowMs))
            assertTrue(otherFile.lastModified() >= nowMs - 2_000L)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // -------------------------------------------------------------------------
    // LauncherAppsGateway legacy profile badge & WallpaperGateway observer safety
    // -------------------------------------------------------------------------

    @Test
    fun `LauncherAppsGateway legacy profile badge separates Clone and Dual profiles from Work profiles`() {
        assertEquals(0, LauncherAppsGateway.parseUserIdFromHandleString("UserHandle{0}"))
        assertEquals(10, LauncherAppsGateway.parseUserIdFromHandleString("UserHandle{10}"))
        assertEquals(999, LauncherAppsGateway.parseUserIdFromHandleString("UserHandle{999}"))
        assertNull(LauncherAppsGateway.parseUserIdFromHandleString("invalid"))

        assertEquals(
            ProfileBadge.CLONE,
            LauncherAppsGateway.resolveSecondaryProfileBadgeLegacy(userId = 999, badgedLabel = "Aurora"),
        )
        assertEquals(
            ProfileBadge.CLONE,
            LauncherAppsGateway.resolveSecondaryProfileBadgeLegacy(userId = 95, badgedLabel = "Aurora"),
        )
        assertEquals(
            ProfileBadge.CLONE,
            LauncherAppsGateway.resolveSecondaryProfileBadgeLegacy(userId = 12, badgedLabel = "Dual Aurora"),
        )
        assertEquals(
            ProfileBadge.WORK,
            LauncherAppsGateway.resolveSecondaryProfileBadgeLegacy(userId = 10, badgedLabel = "Work Aurora"),
        )
    }

    @Test
    fun `WallpaperGateway observeSystemWallpaperColors and SystemWallpaperPreviewInfo isLight work safely`() {
        val gateway = WallpaperGateway(context = null)
        val handle = gateway.observeSystemWallpaperColors { _, _ -> }
        assertNotNull(handle)
        handle.close()
        handle.close()

        val preview = WallpaperGateway.buildSystemWallpaperPreviewInfo(
            isLiveWallpaper = false,
            liveWallpaperLabel = null,
            primaryColorArgb = 0xFFF5F5F5.toInt(),
            secondaryColorArgb = 0xFFE0E0E0.toInt(),
            tertiaryColorArgb = null,
            isLight = true,
        )
        assertEquals(true, preview.isLight)
    }

    // -------------------------------------------------------------------------
    // Stage 1 RED regression tests (#307 / #308)
    // -------------------------------------------------------------------------

    @Test
    fun `SafeAppWidgetHostView touch tracker cancels pending long press when ACTION_DOWN is unhandled`() {
        val scheduled = mutableListOf<Runnable>()
        var longPressCount = 0
        val tracker = WidgetLongPressTouchTracker(
            touchSlopSq = 64f,
            longPressTimeoutMs = 400L,
            scheduleRunnable = { runnable, _ -> scheduled.add(runnable) },
            cancelRunnable = { runnable -> scheduled.remove(runnable) },
            canTriggerLongPress = { true },
            onLongPressTriggered = { longPressCount++ },
        ).apply {
            setHasListener(true)
        }

        // Case 1: Non-clickable widget area - no child handles ACTION_DOWN, so no UP/CANCEL ever arrives.
        tracker.onInterceptTouchEvent(MotionEvent.ACTION_DOWN, 24f, 24f)
        tracker.onDispatchTouchEventResult(MotionEvent.ACTION_DOWN, handled = false)
        scheduled.toList().forEach { it.run() }

        assertFalse("Pending long-press must be cancelled when ACTION_DOWN is unhandled", tracker.hasPendingLongPress)
        assertEquals("Ghost Edit Mode must not trigger after unhandled ACTION_DOWN", 0, longPressCount)

        // Case 2: Child handles ACTION_DOWN and user holds motionless past timeout -> triggers once.
        scheduled.clear()
        tracker.onInterceptTouchEvent(MotionEvent.ACTION_DOWN, 24f, 24f)
        tracker.onDispatchTouchEventResult(MotionEvent.ACTION_DOWN, handled = true)
        scheduled.toList().forEach { it.run() }

        assertEquals(1, longPressCount)
    }

    @Test
    fun `AuroraNotificationListenerService disconnect clears badge store and sets revoked notice even on immediate shutdownNow`() {
        val store = NotificationBadgeStore()
        store.onConnected(
            listOf(
                RawBadgeEntry(packageName = "com.chat", isOngoing = false, isGroupSummary = false, number = 2),
            ),
        )
        assertTrue(store.listenerConnected.value)
        assertEquals(mapOf("com.chat" to 2), store.countsByPackage.value)

        val queued = ArrayDeque<Runnable>()
        val pausedExecutor = object : AbstractExecutorService() {
            private var shutdown = false
            override fun shutdown() {
                shutdown = true
            }
            override fun shutdownNow(): MutableList<Runnable> {
                shutdown = true
                val drained = queued.toMutableList()
                queued.clear()
                return drained
            }
            override fun isShutdown(): Boolean = shutdown
            override fun isTerminated(): Boolean = shutdown && queued.isEmpty()
            override fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = isTerminated
            override fun execute(command: Runnable) {
                if (!shutdown) {
                    queued.addLast(command)
                }
            }
        }

        val helper = NotificationListenerLifecycleHelper(
            badgeStore = store,
            isNotificationAccessGranted = { false },
            badgeExecutor = pausedExecutor,
            requestRebindAction = {},
        )

        helper.onListenerDisconnected()
        helper.onDestroy()

        assertFalse("listenerConnected must be cleared immediately on disconnect", store.listenerConnected.value)
        assertTrue("countsByPackage must be cleared immediately on disconnect", store.countsByPackage.value.isEmpty())
        assertTrue("listenerRevokedNoticePending must be raised when access was revoked", store.listenerRevokedNoticePending.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `ControlPanelGateway in-flight refreshSnapshot does not clobber concurrent brightness or adaptive mutations`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = AuroraDispatchers(main = testDispatcher, io = testDispatcher, default = testDispatcher)
        var systemBrightness = 128
        var systemAdaptive = false
        var simulateMainThread = false
        var gatewayRef: ControlPanelGateway? = null
        var injectedMutationDuringRefresh = false

        val gateway = object : ControlPanelGateway(context = null, dispatchers = dispatchers) {
            override val hasPlatformContext: Boolean = true
            override fun isMainThreadCheck(): Boolean = simulateMainThread
            override fun canWriteSystemSettings(): Boolean = true
            override fun writeScreenBrightnessRaw(normalizedValue: Int): SystemResult<Pair<Int, Int>> {
                systemBrightness = normalizedValue
                return SystemResult.Success(normalizedValue to DEFAULT_MAX_BRIGHTNESS)
            }
            override fun writeAdaptiveBrightnessMode(enabled: Boolean): SystemResult<Boolean> {
                systemAdaptive = enabled
                return SystemResult.Success(enabled)
            }
            override fun readInitialSnapshotFromSystem(): ControlPanelSnapshot {
                val captured = ControlPanelSnapshot(
                    isTorchAvailable = true,
                    isTorchOn = false,
                    mediaVolume = 7,
                    maxMediaVolume = 15,
                    brightness = systemBrightness,
                    canWriteSettings = true,
                    maxBrightness = DEFAULT_MAX_BRIGHTNESS,
                    isAdaptiveBrightness = systemAdaptive,
                )
                if (!injectedMutationDuringRefresh) {
                    injectedMutationDuringRefresh = true
                    gatewayRef?.setScreenBrightness(220)
                    gatewayRef?.setAdaptiveBrightnessEnabled(true)
                }
                return captured
            }
        }
        gatewayRef = gateway

        gateway.refreshSnapshot()
        advanceUntilIdle()

        assertEquals(220, gateway.state.value.brightness)
        assertTrue(gateway.state.value.isAdaptiveBrightness)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `ControlPanelGateway rapid Main-thread toggleTorch calls serialize cleanly without duplicate toggle`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = AuroraDispatchers(main = testDispatcher, io = testDispatcher, default = testDispatcher)
        val torchCalls = mutableListOf<Boolean>()

        val gateway = object : ControlPanelGateway(context = null, dispatchers = dispatchers) {
            override val hasPlatformContext: Boolean = true
            override fun isMainThreadCheck(): Boolean = true
            override fun hasTorchHardwareAvailable(): Boolean = true
            override fun ensureTorchHardwareReady(): Boolean = true
            override fun applyTorchHardware(next: Boolean): SystemResult<Boolean> {
                torchCalls.add(next)
                return SystemResult.Success(next)
            }
        }

        val firstResult = gateway.toggleTorch()
        val secondResult = gateway.toggleTorch()
        advanceUntilIdle()

        assertEquals(SystemResult.Success(true), firstResult)
        assertEquals(SystemResult.Success(false), secondResult)
        assertEquals(listOf(true, false), torchCalls)
        assertFalse(gateway.state.value.isTorchOn)
    }

    @Test
    fun `IconCacheAndLoader evictPackage evicts per-app icon-pack override cache entries`() {
        val backingMap = ConcurrentHashMap<String, ImageBitmap>()
        val loader = object : IconCacheAndLoader(context = null) {
            override val hasCacheBacking: Boolean = true
            override fun readFromMemoryCache(cKey: String): ImageBitmap? = backingMap[cKey]
            override fun writeToMemoryCache(cKey: String, bitmap: ImageBitmap) {
                backingMap[cKey] = bitmap
            }
            override fun removeFromMemoryCache(cKey: String) {
                backingMap.remove(cKey)
            }
            override fun snapshotMemoryCacheKeys(): Set<String> = backingMap.keys.toSet()
            override fun evictAllMemoryCache() {
                backingMap.clear()
            }
            override fun trimMemoryCacheHalf() {
                backingMap.clear()
            }
        }

        val appKey = ComponentKey("com.example.app", "MainActivity", 0L)
        val overrideSpec = IconOverrideSpec(
            component = appKey,
            iconPackPackage = "com.override.pack",
            drawableName = "ic_x",
        )
        val cacheKey = IconCacheAndLoader.buildCacheKey(
            key = appKey,
            iconPackPackage = null,
            overrideSpec = overrideSpec,
        )
        backingMap[cacheKey] = fakeImageBitmap()
        assertNotNull(loader.peekCachedIcon(appKey, iconPackPackage = null, overrideSpec = overrideSpec))

        loader.evictPackage("com.override.pack")

        assertNull(
            "evictPackage must evict keys formatted with |pack:com.override.pack/",
            loader.peekCachedIcon(appKey, iconPackPackage = null, overrideSpec = overrideSpec),
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `IconCacheAndLoader fences stale inFlightLoads against invalidateAll and evictPackage`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = AuroraDispatchers(main = testDispatcher, io = testDispatcher, default = testDispatcher)
        val backingMap = ConcurrentHashMap<String, ImageBitmap>()
        var nextGate = CompletableDeferred<IconCacheAndLoader.LoadedIconBitmap?>()
        var startedCount = 0

        val loader = object : IconCacheAndLoader(context = null, dispatchers = dispatchers) {
            override val hasCacheBacking: Boolean = true
            override fun readFromMemoryCache(cKey: String): ImageBitmap? = backingMap[cKey]
            override fun writeToMemoryCache(cKey: String, bitmap: ImageBitmap) {
                backingMap[cKey] = bitmap
            }
            override fun removeFromMemoryCache(cKey: String) {
                backingMap.remove(cKey)
            }
            override fun snapshotMemoryCacheKeys(): Set<String> = backingMap.keys.toSet()
            override fun evictAllMemoryCache() {
                backingMap.clear()
            }
            override fun trimMemoryCacheHalf() {
                backingMap.clear()
            }
            override suspend fun resolveAndRasterizeAppIconForLoad(
                key: ComponentKey,
                iconPackPackage: String?,
                targetSizePx: Int,
                overrideSpec: IconOverrideSpec?,
            ): LoadedIconBitmap? {
                startedCount++
                return nextGate.await()
            }
        }

        val appKey = ComponentKey("com.example.chat", "MainActivity", 0L)

        // 1. Stale in-flight load started before invalidateAll() must not repopulate memory cache.
        val loadJob1 = async { loader.loadAppIcon(appKey) }
        runCurrent()
        assertEquals(1, startedCount)
        loader.invalidateAll()
        nextGate.complete(IconCacheAndLoader.LoadedIconBitmap(fakeImageBitmap(), rawBitmap = null, shouldCache = true))
        loadJob1.await()
        assertNull("Stale load before invalidateAll() must not populate memory cache", loader.peekCachedIcon(appKey))

        // 2. Stale in-flight load started before evictPackage() must not repopulate memory cache.
        nextGate = CompletableDeferred()
        val loadJob2 = async { loader.loadAppIcon(appKey) }
        runCurrent()
        assertEquals(2, startedCount)
        loader.evictPackage(appKey.packageName)
        nextGate.complete(IconCacheAndLoader.LoadedIconBitmap(fakeImageBitmap(), rawBitmap = null, shouldCache = true))
        loadJob2.await()
        assertNull("Stale load before evictPackage() must not populate memory cache", loader.peekCachedIcon(appKey))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `WallpaperGateway dispatches color change preview reads onto background observer scope`() = runTest {
        val ioDispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = AuroraDispatchers(main = ioDispatcher, io = ioDispatcher, default = ioDispatcher)
        val gateway = WallpaperGateway(context = null, dispatchers = dispatchers)
        val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
        val published = mutableListOf<Pair<SystemWallpaperPreviewInfo, Boolean?>>()
        var readExecuted = false

        val expected = WallpaperGateway.buildSystemWallpaperPreviewInfo(
            isLiveWallpaper = true,
            liveWallpaperLabel = "Live Waves",
            primaryColorArgb = 0xFF112233.toInt(),
            secondaryColorArgb = null,
            tertiaryColorArgb = null,
            isLight = true,
        )

        gateway.handleWallpaperColorsChangedAsync(
            scope = scope,
            readPreview = {
                readExecuted = true
                expected
            },
            onChanged = { preview, isLight ->
                published.add(preview to isLight)
            },
        )

        assertFalse("Preview read must not execute synchronously before IO dispatch", readExecuted)
        advanceUntilIdle()
        assertTrue(readExecuted)
        assertEquals(listOf(expected to true), published)
        scope.cancel()
    }

    @Test
    fun `AppWidgetHostManager onTrimMemory does not allocate previewCache when no previews were loaded`() {
        val manager = AppWidgetHostManager(context = null)
        assertFalse(manager.isPreviewCacheInitializedForTest())
        manager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertFalse(manager.isPreviewCacheInitializedForTest())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `ControlPanelGateway rejects revoked WRITE_SETTINGS synchronously and recovers after transient torch unavailability`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = AuroraDispatchers(main = testDispatcher, io = testDispatcher, default = testDispatcher)
        var canWrite = true
        var cameraAvailable = false
        var setTorchResult: SystemResult<Boolean> = SystemResult.Failure("Camera in use")
        val gateway = object : ControlPanelGateway(context = null, dispatchers = dispatchers) {
            override val hasPlatformContext: Boolean = true
            override fun isMainThreadCheck(): Boolean = true
            override fun hasTorchHardwareAvailable(): Boolean = true
            override fun ensureTorchHardwareReady(): Boolean = cameraAvailable
            override fun applyTorchHardware(next: Boolean): SystemResult<Boolean> = setTorchResult
            override fun canWriteSystemSettings(): Boolean = canWrite
            override fun readInitialSnapshotFromSystem(): ControlPanelSnapshot =
                ControlPanelSnapshot(isTorchAvailable = cameraAvailable, canWriteSettings = canWrite)
        }

        // Initial snapshot grants WRITE_SETTINGS; then user revokes it externally.
        gateway.refreshSnapshot()
        advanceUntilIdle()
        assertTrue(gateway.state.value.canWriteSettings)

        canWrite = false
        val brightnessRes = gateway.setScreenBrightness(200)
        val adaptiveRes = gateway.setAdaptiveBrightnessEnabled(true)
        assertTrue(brightnessRes is SystemResult.Failure)
        assertTrue(adaptiveRes is SystemResult.Failure)
        assertFalse(gateway.state.value.canWriteSettings)
        assertFalse(gateway.state.value.isAdaptiveBrightness)

        // Torch unavailable -> fails; then camera becomes available -> recovers and rolls back on failure.
        gateway.toggleTorch()
        advanceUntilIdle()
        assertFalse(gateway.state.value.isTorchOn)

        cameraAvailable = true
        setTorchResult = SystemResult.Failure("Camera busy")
        gateway.toggleTorch()
        advanceUntilIdle()
        assertFalse("Async torch failure must roll back optimistic state", gateway.state.value.isTorchOn)

        setTorchResult = SystemResult.Success(true)
        gateway.toggleTorch()
        advanceUntilIdle()
        assertTrue(gateway.state.value.isTorchOn)
    }

    @Test
    fun `IconCacheAndLoader enforces byte cap and canonical custom_icons containment, and WallpaperGateway caps low-RAM decode at 2048px`() {
        val output = java.io.ByteArrayOutputStream()
        val smallInput = java.io.ByteArrayInputStream(ByteArray(1024))
        assertEquals(1024L, IconCacheAndLoader.copyStreamWithByteCap(smallInput, output, maxBytes = 2048L))

        val oversizedInput = java.io.ByteArrayInputStream(ByteArray(4096))
        var threw = false
        try {
            IconCacheAndLoader.copyStreamWithByteCap(oversizedInput, java.io.ByteArrayOutputStream(), maxBytes = 2048L)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("copyStreamWithByteCap must reject streams exceeding cap", threw)

        val tempRoot = File(System.getProperty("java.io.tmpdir"), "aurora_icon_sec_${System.nanoTime()}").apply { mkdirs() }
        val ownedDir = File(tempRoot, "custom_icons").apply { mkdirs() }
        val ownedFile = File(ownedDir, "ok.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val outsideFile = File(tempRoot, "evil.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            val loader = IconCacheAndLoader(context = null).apply {
                customIconsDirOverrideForTest = ownedDir
            }
            assertNotNull(loader.resolveValidatedCustomIconFile(ownedFile.absolutePath))
            assertNull(loader.resolveValidatedCustomIconFile(outsideFile.absolutePath))
            assertNull(loader.resolveValidatedCustomIconFile(File(ownedDir, "../evil.png").absolutePath))
        } finally {
            tempRoot.deleteRecursively()
        }

        assertEquals(2048, WallpaperGateway.resolveMaxDecodeDimension(isLowRamDevice = true, totalMemBytes = 4_000_000_000L))
        assertEquals(2048, WallpaperGateway.resolveMaxDecodeDimension(isLowRamDevice = false, totalMemBytes = 3L * 1024L * 1024L * 1024L))
        assertEquals(2560, WallpaperGateway.resolveMaxDecodeDimension(isLowRamDevice = false, totalMemBytes = 6L * 1024L * 1024L * 1024L))
    }

    private fun fakeImageBitmap(): ImageBitmap = Proxy.newProxyInstance(
        ImageBitmap::class.java.classLoader,
        arrayOf(ImageBitmap::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getWidth" -> 48
            "getHeight" -> 48
            "getHasAlpha" -> true
            "toString" -> "FakeImageBitmap"
            else -> null
        }
    } as ImageBitmap
}
