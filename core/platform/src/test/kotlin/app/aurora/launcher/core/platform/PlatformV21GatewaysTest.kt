package app.aurora.launcher.core.platform

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformV21GatewaysTest {

    @Test
    fun `ControlPanelGateway expandNotificationShade returns false safely when context is null`() {
        val gateway = ControlPanelGateway(context = null)
        assertFalse(gateway.expandNotificationShade())
    }

    @Test
    fun `ControlPanelGateway expandNotificationShade is open for test overrides`() {
        val stubGateway = object : ControlPanelGateway(context = null) {
            override fun expandNotificationShade(): Boolean = true
        }
        assertTrue(stubGateway.expandNotificationShade())
    }
}
