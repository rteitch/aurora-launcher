package app.aurora.launcher.core.platform

import android.appwidget.AppWidgetProviderInfo
import android.util.DisplayMetrics
import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.ProfileBadge
import app.aurora.launcher.core.model.WidgetProviderCandidate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xmlpull.v1.XmlPullParser
import java.lang.reflect.Proxy

class OemPlatformCoreTest {

    @Test
    fun `DefaultAppResolver resolves Tecno HiOS dock keys in priority order and skips hidden or private apps`() {
        val resolver = DefaultAppResolver(context = null)
        val tecnoCaller = AppEntry(ComponentKey("com.sh.smart.caller", "Main", 0L), "Phone", "phone", isSystemApp = true)
        val tecnoSms = AppEntry(ComponentKey("com.transsion.messaging", "Main", 0L), "Messages", "messages", isSystemApp = true)
        val tecnoBrowser = AppEntry(ComponentKey("com.transsion.phoenix", "Main", 0L), "Phoenix", "phoenix", isSystemApp = true)
        val tecnoCamera = AppEntry(ComponentKey("com.transsion.camera", "Main", 0L), "Camera", "camera", isSystemApp = true)
        val tecnoGallery = AppEntry(ComponentKey("com.gallery20", "Main", 0L), "AI Gallery", "ai gallery", isSystemApp = true)
        val gmail = AppEntry(ComponentKey("com.google.android.gm", "Main", 0L), "Gmail", "gmail")
        val phoneMaster = AppEntry(ComponentKey("com.transsion.phonemaster", "Main", 0L), "Phone Master", "phone master")
        val hiddenCamera = AppEntry(
            ComponentKey("com.google.android.GoogleCamera", "Main", 0L),
            "Hidden Camera",
            "hidden camera",
            isHidden = true,
        )
        val privateDialer = AppEntry(
            ComponentKey("com.google.android.dialer", "Main", 11L),
            "Private Phone",
            "private phone",
            profileBadge = ProfileBadge.PRIVATE,
        )

        val allApps = listOf(
            phoneMaster,
            hiddenCamera,
            privateDialer,
            gmail,
            tecnoGallery,
            tecnoCamera,
            tecnoBrowser,
            tecnoSms,
            tecnoCaller,
        )

        val dock4 = resolver.resolvePreferredDockKeys(allApps, maxSlots = 4)
        assertEquals(
            listOf(tecnoCaller.key, tecnoSms.key, tecnoBrowser.key, tecnoCamera.key),
            dock4,
        )

        val dock6 = resolver.resolvePreferredDockKeys(allApps, maxSlots = 6)
        assertEquals(
            listOf(tecnoCaller.key, tecnoSms.key, tecnoBrowser.key, tecnoCamera.key, tecnoGallery.key, gmail.key),
            dock6,
        )

        // Phone Master must never be misidentified as Dialer when no dialer is installed
        assertNull(resolver.resolveDefaultAppForRole(DefaultAppRole.DIALER, listOf(phoneMaster)))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("android"))
        assertTrue(DefaultAppResolver.isSystemResolverPackage("com.android.intentresolver"))
        assertFalse(DefaultAppResolver.isSystemResolverPackage("com.sh.smart.caller"))
    }

    @Test
    fun `DefaultAppResolver resolves Samsung Xiaomi and OEM canonical icon pack aliases accurately`() {
        val resolver = DefaultAppResolver(context = null)
        val samsungApps = listOf(
            AppEntry(ComponentKey("com.samsung.android.dialer", "Dialer", 0L), "Phone", "phone"),
            AppEntry(ComponentKey("com.samsung.android.messaging", "Sms", 0L), "Messages", "messages"),
            AppEntry(ComponentKey("com.sec.android.app.sbrowser", "Browser", 0L), "Internet", "internet"),
            AppEntry(ComponentKey("com.sec.android.app.camera", "Camera", 0L), "Camera", "camera"),
            AppEntry(ComponentKey("com.sec.android.app.clockpackage", "Clock", 0L), "Clock", "clock"),
            AppEntry(ComponentKey("com.samsung.android.calendar", "Cal", 0L), "Calendar", "calendar"),
        )
        assertEquals(
            "com.samsung.android.dialer",
            resolver.resolveDefaultAppForRole(DefaultAppRole.DIALER, samsungApps)?.packageName,
        )
        assertEquals(
            "com.sec.android.app.clockpackage",
            resolver.resolveDefaultAppForRole(DefaultAppRole.CLOCK, samsungApps)?.packageName,
        )
        assertEquals(
            "com.samsung.android.calendar",
            resolver.resolveDefaultAppForRole(DefaultAppRole.CALENDAR, samsungApps)?.packageName,
        )

        val dialerAliases = resolver.resolveCanonicalIconPackAliases(ComponentKey("com.sh.smart.caller", "Main", 0L))
        assertTrue("com.google.android.dialer" in dialerAliases)
        assertTrue("com.android.dialer" in dialerAliases)
        assertFalse("com.sh.smart.caller" in dialerAliases)

        val cameraAliases = resolver.resolveCanonicalIconPackAliases(ComponentKey("com.transsion.camera", "Main", 0L))
        assertTrue("com.android.camera2" in cameraAliases)

        val browserAliases = resolver.resolveCanonicalIconPackAliases(ComponentKey("com.transsion.phoenix", "Main", 0L))
        assertTrue("com.android.chrome" in browserAliases)

        val galleryAliases = resolver.resolveCanonicalIconPackAliases(ComponentKey("com.gallery20", "Main", 0L))
        assertTrue("com.google.android.apps.photos" in galleryAliases)

        assertTrue(resolver.resolveCanonicalIconPackAliases(ComponentKey("com.random.indie.app", "Main", 0L)).isEmpty())
    }

    @Test
    fun `IconPackXmlParser resolves exact activity, package-prefix fallback, and canonical OEM aliases`() = runBlocking {
        val entries = listOf(
            "ComponentInfo{com.google.android.dialer/.DialtactsActivity}" to "ic_dialer_primary",
            "ComponentInfo{com.google.android.dialer/.SecondaryActivity}" to "ic_dialer_secondary",
            "ComponentInfo{com.android.camera2/com.android.camera.CameraLauncher}" to "ic_camera_pack",
            "ComponentInfo{com.android.chrome/com.google.android.apps.chrome.Main}" to "ic_chrome_pack",
        )
        val parsed = IconPackXmlParser.parseAppFilterWithIndex(buildFakeAppFilterParser(entries))

        // 1. Exact match wins when activity matches
        assertEquals(
            "ic_dialer_secondary",
            IconPackXmlParser.resolveDrawableName(
                parsed = parsed,
                key = ComponentKey("com.google.android.dialer", "com.google.android.dialer.SecondaryActivity", 0L),
            ),
        )

        // 2. Package-prefix fallback matches when an app renames its activity class
        assertEquals(
            "ic_dialer_primary",
            IconPackXmlParser.resolveDrawableName(
                parsed = parsed,
                key = ComponentKey("com.google.android.dialer", "com.google.android.dialer.NewRenamedActivity2026", 0L),
            ),
        )

        // 3. Canonical OEM aliases resolve Tecno HiOS apps against standard pack entries
        val resolver = DefaultAppResolver(context = null)
        val tecnoCallerKey = ComponentKey("com.sh.smart.caller", "com.sh.smart.caller.Launcher", 0L)
        val tecnoCameraKey = ComponentKey("com.transsion.camera", "com.transsion.camera.CameraActivity", 0L)
        val tecnoBrowserKey = ComponentKey("com.transsion.phoenix", "com.transsion.phoenix.BrowserActivity", 0L)

        assertEquals(
            "ic_dialer_primary",
            IconPackXmlParser.resolveDrawableName(
                parsed = parsed,
                key = tecnoCallerKey,
                aliasPackages = resolver.resolveCanonicalIconPackAliases(tecnoCallerKey),
            ),
        )
        assertEquals(
            "ic_camera_pack",
            IconPackXmlParser.resolveDrawableName(
                parsed = parsed,
                key = tecnoCameraKey,
                aliasPackages = resolver.resolveCanonicalIconPackAliases(tecnoCameraKey),
            ),
        )
        assertEquals(
            "ic_chrome_pack",
            IconPackXmlParser.resolveDrawableName(
                parsed = parsed,
                key = tecnoBrowserKey,
                aliasPackages = resolver.resolveCanonicalIconPackAliases(tecnoBrowserKey),
            ),
        )

        // Null-context gateway guard with aliasPackages returns null cleanly
        val gateway = IconPackGateway(context = null)
        assertNull(
            gateway.loadCustomDrawable(
                packPackage = "com.example.pack",
                key = tecnoCallerKey,
                aliasPackages = resolver.resolveCanonicalIconPackAliases(tecnoCallerKey),
            ),
        )
    }

    @Test
    fun `IconCacheAndLoader multi-tier fallback recovers from exceptions and guards empty drawable bounds`() {
        val tiersVisited = mutableListOf<Int>()
        val result = IconCacheAndLoader.resolveFirstValid(
            {
                tiersVisited.add(1)
                throw IllegalStateException("OEM 640dpi resource missing")
            },
            {
                tiersVisited.add(2)
                null
            },
            {
                tiersVisited.add(3)
                "tier_3_icon"
            },
            {
                tiersVisited.add(4)
                "should_not_run"
            },
        )
        assertEquals("tier_3_icon", result)
        assertEquals(listOf(1, 2, 3), tiersVisited)

        assertTrue(IconCacheAndLoader.isEmptyDrawableDimensions(0, 48))
        assertTrue(IconCacheAndLoader.isEmptyDrawableDimensions(48, 0))
        assertFalse(IconCacheAndLoader.isEmptyDrawableDimensions(-1, -1))
        assertFalse(IconCacheAndLoader.isEmptyDrawableDimensions(96, 96))
    }

    @Test
    fun `WallpaperGateway readSystemWallpaperPreviewInfo handles null context and normalizes extracted colors`() {
        val gateway = WallpaperGateway(context = null)
        val emptyPreview = gateway.readSystemWallpaperPreviewInfo()
        assertEquals(SystemWallpaperPreviewInfo(), emptyPreview)
        assertFalse(emptyPreview.isLiveWallpaper)
        assertNull(emptyPreview.liveWallpaperLabel)
        assertNull(emptyPreview.primaryColorArgb)
        assertNull(emptyPreview.secondaryColorArgb)
        assertNull(emptyPreview.tertiaryColorArgb)

        val livePreview = WallpaperGateway.buildSystemWallpaperPreviewInfo(
            isLiveWallpaper = true,
            liveWallpaperLabel = "  Aurora Live Waves  ",
            primaryColorArgb = 0xFF1A2B3C.toInt(),
            secondaryColorArgb = 0xFF4D5E6F.toInt(),
            tertiaryColorArgb = 0xFF7A8B9C.toInt(),
        )
        assertTrue(livePreview.isLiveWallpaper)
        assertEquals("Aurora Live Waves", livePreview.liveWallpaperLabel)
        assertEquals(0xFF1A2B3C.toInt(), livePreview.primaryColorArgb)
        assertEquals(0xFF4D5E6F.toInt(), livePreview.secondaryColorArgb)
        assertEquals(0xFF7A8B9C.toInt(), livePreview.tertiaryColorArgb)

        val blankLabelPreview = WallpaperGateway.buildSystemWallpaperPreviewInfo(
            isLiveWallpaper = false,
            liveWallpaperLabel = "   ",
            primaryColorArgb = 0xFF112233.toInt(),
            secondaryColorArgb = null,
            tertiaryColorArgb = null,
        )
        assertNull(blankLabelPreview.liveWallpaperLabel)
    }

    @Test
    fun `AppWidgetHostManager deduplicates multi-profile widget providers and enforces XHIGH preview fallback`() = runBlocking {
        val personalWeather = WidgetProviderCandidate(
            provider = ComponentKey("com.oem.weather", "WeatherWidget", 0L),
            appLabel = "Weather",
            widgetLabel = "Forecast 4x2",
            description = "",
            defaultSpanX = 4,
            defaultSpanY = 2,
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 4,
            hasConfigurationActivity = false,
        )
        val duplicatePersonalWeather = personalWeather.copy(widgetLabel = "Duplicate Copy")
        val workWeather = personalWeather.copy(
            provider = ComponentKey("com.oem.weather", "WeatherWidget", 10L),
            widgetLabel = "Work Forecast 4x2",
        )
        val clockWidget = personalWeather.copy(
            provider = ComponentKey("com.transsion.deskclock", "ClockWidget", 0L),
            appLabel = "Clock",
            widgetLabel = "Analog",
        )

        val deduped = AppWidgetHostManager.deduplicateAndSortCandidates(
            listOf(personalWeather, duplicatePersonalWeather, workWeather, clockWidget),
        )
        assertEquals(3, deduped.size)
        assertEquals(
            listOf(clockWidget.provider, personalWeather.provider, workWeather.provider),
            deduped.map { it.provider },
        )
        assertEquals("Forecast 4x2", deduped[1].widgetLabel)

        assertEquals(DisplayMetrics.DENSITY_XHIGH, AppWidgetHostManager.WIDGET_PREVIEW_FALLBACK_DENSITY)
        assertEquals(
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
            AppWidgetHostManager.HOST_CATEGORY_HOME_SCREEN,
        )

        val manager = AppWidgetHostManager(context = null)
        assertTrue(manager.listInstalledProviders(GridSpec(4, 6, 4)).isEmpty())
        assertFalse(manager.bindWidgetIfAllowed(42, personalWeather))
        assertEquals(1, manager.systemCallAttemptsForTest())
    }

    private fun buildFakeAppFilterParser(entries: List<Pair<String, String>>): XmlPullParser {
        val events = mutableListOf<Triple<Int, String?, Pair<String, String>?>>()
        events.add(Triple(XmlPullParser.START_DOCUMENT, null, null))
        events.add(Triple(XmlPullParser.START_TAG, "resources", null))
        for (entry in entries) {
            events.add(Triple(XmlPullParser.START_TAG, "item", entry))
        }
        events.add(Triple(XmlPullParser.END_DOCUMENT, null, null))

        var cursor = 0
        return Proxy.newProxyInstance(
            XmlPullParser::class.java.classLoader,
            arrayOf(XmlPullParser::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getEventType" -> events[cursor].first
                "next" -> {
                    if (cursor < events.lastIndex) cursor++
                    events[cursor].first
                }
                "getName" -> events[cursor].second
                "getAttributeValue" -> {
                    val attr = args?.getOrNull(1) as? String
                    val pair = events[cursor].third
                    when (attr) {
                        "component" -> pair?.first
                        "drawable" -> pair?.second
                        else -> null
                    }
                }
                else -> null
            }
        } as XmlPullParser
    }
}
