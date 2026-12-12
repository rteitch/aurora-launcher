package app.aurora.launcher.core.platform

import app.aurora.launcher.core.model.AppEntry
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.lang.reflect.Proxy

class PlatformV2GatewaysTest {

    @Test
    fun `IconPackXmlParser parseDrawableCatalog extracts distinct non-blank drawables in order`() {
        val events = listOf(
            Triple(XmlPullParser.START_DOCUMENT, null, null),
            Triple(XmlPullParser.START_TAG, "resources", null),
            Triple(XmlPullParser.START_TAG, "item", "ic_calendar"),
            Triple(XmlPullParser.START_TAG, "item", "ic_camera"),
            Triple(XmlPullParser.START_TAG, "item", "ic_calendar"),
            Triple(XmlPullParser.START_TAG, "item", "   "),
            Triple(XmlPullParser.START_TAG, "category", "ignored"),
            Triple(XmlPullParser.START_TAG, "item", "ic_clock"),
            Triple(XmlPullParser.END_DOCUMENT, null, null),
        )
        var cursor = 0
        val fakeParser = Proxy.newProxyInstance(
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
                    if (args != null && args.size == 2 && args[1] == "drawable") {
                        events[cursor].third
                    } else {
                        null
                    }
                }
                else -> null
            }
        } as XmlPullParser

        val result = IconPackXmlParser.parseDrawableCatalog(fakeParser)
        assertEquals(listOf("ic_calendar", "ic_camera", "ic_clock"), result)
    }

    @Test
    fun `IconPackGateway null-context guards handle listDrawablesInPack and loadSpecificDrawable safely`() = runBlocking {
        val gateway = IconPackGateway(context = null)
        assertTrue(gateway.listDrawablesInPack("com.example.pack", limit = 50).isEmpty())
        assertTrue(gateway.listDrawablesInPack("", limit = 50).isEmpty())
        assertNull(gateway.loadSpecificDrawable("com.example.pack", "ic_home"))
        assertNull(gateway.loadSpecificDrawable("", "ic_home"))
        assertNull(gateway.loadSpecificDrawable("com.example.pack", ""))
    }

    @Test
    fun `IconCacheAndLoader cache key distinguishes overrides, computes downsampling, and deletes custom files`() {
        val key = ComponentKey("com.chat.app", "MainActivity", 0L)
        val baseKey = IconCacheAndLoader.buildCacheKey(key, "com.pack.global", null)
        val packOverrideKey = IconCacheAndLoader.buildCacheKey(
            key,
            "com.pack.global",
            IconOverrideSpec(key, iconPackPackage = "com.pack.alt", drawableName = "ic_chat_alt"),
        )
        val fileOverrideKey = IconCacheAndLoader.buildCacheKey(
            key,
            "com.pack.global",
            IconOverrideSpec(key, customImagePath = "/files/custom_icons/chat.png"),
        )
        assertTrue(baseKey.startsWith("v2|com.pack.global|"))
        assertNotEquals(baseKey, packOverrideKey)
        assertNotEquals(baseKey, fileOverrideKey)
        assertNotEquals(packOverrideKey, fileOverrideKey)

        assertEquals(1, IconCacheAndLoader.computeInSampleSize(256, 256, 256))
        assertEquals(2, IconCacheAndLoader.computeInSampleSize(600, 600, 256))
        assertEquals(4, IconCacheAndLoader.computeInSampleSize(1200, 1600, 256))
        assertEquals(1, IconCacheAndLoader.computeInSampleSize(0, 100, 256))

        val loader = IconCacheAndLoader(context = null)
        val initialEpoch = loader.cacheEpoch.value
        loader.evict(key, "com.pack.global", IconOverrideSpec(key, customImagePath = "/tmp/missing.png"))
        assertEquals(initialEpoch + 1, loader.cacheEpoch.value)

        val tempFile = File.createTempFile("aurora_custom_icon_test_", ".png")
        try {
            tempFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertTrue(tempFile.exists())
            val beforeDeleteEpoch = loader.cacheEpoch.value
            loader.deleteCustomIconOverrideFile(tempFile.absolutePath)
            assertFalse(tempFile.exists())
            assertEquals(beforeDeleteEpoch + 1, loader.cacheEpoch.value)
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }

        // Null/blank/missing paths do not throw or bump epoch
        val stableEpoch = loader.cacheEpoch.value
        loader.deleteCustomIconOverrideFile(null)
        loader.deleteCustomIconOverrideFile("   ")
        loader.deleteCustomIconOverrideFile(tempFile.absolutePath)
        assertEquals(stableEpoch, loader.cacheEpoch.value)
    }

    @Test
    fun `LauncherAppsGateway shareApp formatting avoids em dashes and handles null context safely`() {
        val text = LauncherAppsGateway.buildShareAppText(
            packageName = "com.example.notes",
            label = "Aurora Notes",
        )
        assertTrue(text.contains("Aurora Notes"))
        assertTrue(text.contains("https://play.google.com/store/apps/details?id=com.example.notes"))
        assertFalse(text.contains("\u2014"))

        val custom = LauncherAppsGateway.buildShareAppText(
            packageName = "com.example.notes",
            label = "Aurora Notes",
            formattedMessage = "Check out Aurora Notes: https://play.google.com/store/apps/details?id=com.example.notes",
        )
        assertEquals(
            "Check out Aurora Notes: https://play.google.com/store/apps/details?id=com.example.notes",
            custom,
        )

        val gateway = LauncherAppsGateway(context = null)
        assertFalse(gateway.shareApp(ComponentKey("com.example.notes", "Main", 0L), "Aurora Notes"))
        assertFalse(gateway.shareApp(ComponentKey("", "Main", 0L), "Empty"))
    }

    @Test
    fun `LauncherAppsGateway selectShortcutQueryCandidates prioritizes active usage, filters hidden, deduplicates, and caps`() = runBlocking {
        val topApp = AppEntry(ComponentKey("pkg.top", "Main", 0L), "Top", "top", launchCount = 20, lastLaunchEpochMs = 500L)
        val topDuplicateActivity = AppEntry(ComponentKey("pkg.top", "Second", 0L), "Top 2", "top 2", launchCount = 15)
        val recentApp = AppEntry(ComponentKey("pkg.recent", "Main", 0L), "Recent", "recent", launchCount = 5, lastLaunchEpochMs = 900L)
        val hiddenApp = AppEntry(ComponentKey("pkg.hidden", "Main", 0L), "Hidden", "hidden", isHidden = true, launchCount = 99)
        val suspendedApp = AppEntry(ComponentKey("pkg.susp", "Main", 0L), "Suspended", "suspended", isSuspended = true, launchCount = 50)
        val pausedApp = AppEntry(ComponentKey("pkg.paused", "Main", 10L), "Paused", "paused", isQuietModePaused = true, launchCount = 40)
        val extraApp = AppEntry(ComponentKey("pkg.extra", "Main", 0L), "Extra", "extra", launchCount = 1)

        val candidates = LauncherAppsGateway.selectShortcutQueryCandidates(
            apps = listOf(extraApp, pausedApp, suspendedApp, hiddenApp, recentApp, topDuplicateActivity, topApp),
            maxApps = 2,
        )

        assertEquals(listOf(topApp, recentApp), candidates)

        val gateway = LauncherAppsGateway(context = null)
        assertTrue(gateway.queryAllAppShortcuts(listOf(topApp, recentApp), maxApps = 24).isEmpty())
        assertTrue(gateway.queryAllAppShortcuts(listOf(topApp), maxApps = 0).isEmpty())
    }
}
