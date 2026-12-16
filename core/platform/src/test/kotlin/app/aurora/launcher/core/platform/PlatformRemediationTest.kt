package app.aurora.launcher.core.platform

import android.content.ComponentCallbacks2
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.WidgetProviderCandidate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
}
