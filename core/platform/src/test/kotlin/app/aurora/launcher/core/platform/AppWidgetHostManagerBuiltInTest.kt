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
}
