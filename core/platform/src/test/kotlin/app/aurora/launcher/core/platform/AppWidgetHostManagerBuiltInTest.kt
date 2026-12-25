package app.aurora.launcher.core.platform

import app.aurora.launcher.core.model.AuroraBuiltInWidget
import app.aurora.launcher.core.model.BuiltInWidgetKind
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.GridSpec
import app.aurora.launcher.core.model.WidgetProviderCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWidgetHostManagerBuiltInTest {

    private val gridSpec = GridSpec(4, 6, 4)
    private val builtInCandidate = AuroraBuiltInWidget.candidateFor(BuiltInWidgetKind.IOS_CLOCK)
    private val systemCandidate = WidgetProviderCandidate(
        provider = ComponentKey("com.example.weather", "WeatherWidget", 0L),
        appLabel = "Weather",
        widgetLabel = "Forecast",
        description = "Daily forecast",
        defaultSpanX = 2,
        defaultSpanY = 2,
        minSpanX = 2,
        minSpanY = 2,
        maxSpanX = 4,
        maxSpanY = 4,
        hasConfigurationActivity = false,
    )

    @Test
    fun `negative and zero widget IDs never trigger AppWidgetHost or AppWidgetManager calls`() {
        val manager = AppWidgetHostManager(context = null)

        manager.deleteWidgetId(-1000)
        manager.deleteWidgetId(-1)
        manager.deleteWidgetId(0)
        assertNull(manager.getProviderInfo(-1000))
        assertNull(manager.getProviderInfo(-1))
        assertNull(manager.getProviderInfo(0))
        assertNull(manager.createConfigurationIntent(-1000))
        assertFalse(manager.bindWidgetIfAllowed(-1000, builtInCandidate))
        assertFalse(manager.bindWidgetIfAllowed(-1000, systemCandidate))
        assertFalse(manager.bindWidgetIfAllowed(42, builtInCandidate))
        assertNull(manager.createHostViewInternal(activityContext = null, appWidgetId = -1000, errorText = "Error"))
        assertNull(manager.createHostViewInternal(activityContext = null, appWidgetId = 0, errorText = "Error"))
        manager.updateWidgetSize(view = null, appWidgetId = -1000, spanX = 2, spanY = 2, gridSpec = gridSpec)
        assertNull(manager.loadWidgetPreview(builtInCandidate))
        assertNull(manager.loadWidgetAppIcon(builtInCandidate))

        assertEquals(0, manager.systemCallAttemptsForTest())
        assertFalse(manager.hasActiveWidgetsForTest())
    }

    @Test
    fun `positive system widget IDs bypass negative-ID short-circuit safely`() {
        val manager = AppWidgetHostManager(context = null)

        manager.deleteWidgetId(42)
        assertNull(manager.getProviderInfo(42))
        assertEquals(2, manager.systemCallAttemptsForTest())

        assertNull(manager.createHostViewInternal(activityContext = null, appWidgetId = 42, errorText = "Error"))
        assertTrue(manager.hasActiveWidgetsForTest())
    }

    @Test
    fun `createHostViewInternal does not mutate manager-wide defaultErrorLabel`() {
        val manager = AppWidgetHostManager(context = null)
        manager.setDefaultErrorLabel("Global label")
        val field = AppWidgetHostManager::class.java.getDeclaredField("defaultErrorLabel").apply {
            isAccessible = true
        }
        assertEquals("Global label", field.get(manager))
        manager.createHostViewInternal(activityContext = null, appWidgetId = 42, errorText = "Per-widget label")
        assertEquals("Global label", field.get(manager))
    }

    @Test
    fun `buildPreviewCacheKey varies with theme mode and density`() {
        val key = systemCandidate.provider.asCompactKey()
        val lightMdpi = AppWidgetHostManager.buildPreviewCacheKey(key, isNightMode = false, densityDpi = 160)
        val darkMdpi = AppWidgetHostManager.buildPreviewCacheKey(key, isNightMode = true, densityDpi = 160)
        val darkXxhdpi = AppWidgetHostManager.buildPreviewCacheKey(key, isNightMode = true, densityDpi = 480)
        assertTrue(lightMdpi != darkMdpi)
        assertTrue(darkMdpi != darkXxhdpi)
    }

    @Test
    fun `hashCacheKey returns bounded key even for very long inputs`() {
        val loader = IconCacheAndLoader(context = null)
        val longKey = "com.example." + "a".repeat(400) + "/VeryLongActivityName@0"
        val hash = loader.hashCacheKey(longKey)
        assertTrue(hash.isNotEmpty())
        assertTrue("Hash must fit safely within filesystem filename limits", hash.length <= 64)
    }
}
