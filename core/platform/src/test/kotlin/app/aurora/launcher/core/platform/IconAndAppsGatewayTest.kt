package app.aurora.launcher.core.platform

import android.content.ComponentCallbacks2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconAndAppsGatewayTest {

    @Test
    fun `IconCacheAndLoader resolveTrimAction trims half on TRIM_MEMORY_UI_HIDDEN instead of evicting all`() {
        assertEquals(
            IconCacheAndLoader.MemoryTrimAction.TRIM_HALF,
            IconCacheAndLoader.resolveTrimAction(
                level = ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            IconCacheAndLoader.MemoryTrimAction.TRIM_HALF,
            IconCacheAndLoader.resolveTrimAction(
                level = ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            IconCacheAndLoader.MemoryTrimAction.EVICT_ALL,
            IconCacheAndLoader.resolveTrimAction(
                level = ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            IconCacheAndLoader.MemoryTrimAction.EVICT_ALL,
            IconCacheAndLoader.resolveTrimAction(
                level = ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
                isLowRamDevice = false,
            ),
        )
        assertEquals(
            IconCacheAndLoader.MemoryTrimAction.TRIM_HALF,
            IconCacheAndLoader.resolveTrimAction(
                level = ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
                isLowRamDevice = true,
            ),
        )
        assertEquals(
            IconCacheAndLoader.MemoryTrimAction.EVICT_ALL,
            IconCacheAndLoader.resolveTrimAction(
                level = ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
                isLowRamDevice = true,
            ),
        )
    }

    @Test
    fun `IconCacheAndLoader invalidateAll increments cacheEpoch for Compose icon invalidation`() {
        val loader = IconCacheAndLoader()
        val initial = loader.cacheEpoch.value
        loader.invalidateAll()
        assertEquals(initial + 1, loader.cacheEpoch.value)
    }

    @Test
    fun `ContactsAndSettingsSearchGateway matches multi-word English and Indonesian settings queries`() {
        val gateway = ContactsAndSettingsSearchGateway(context = null)
        assertEquals(listOf("wifi"), gateway.matchSystemSettings("wifi settings").map { it.id })
        assertEquals(listOf("bluetooth"), gateway.matchSystemSettings("pengaturan bluetooth").map { it.id })
        assertEquals(listOf("display"), gateway.matchSystemSettings("display brightness").map { it.id })
    }

    @Test
    fun `LauncherAppsGateway lockPrivateSpace returns false safely when context is null`() {
        val gateway = LauncherAppsGateway(context = null)
        assertFalse(gateway.lockPrivateSpace())
        assertTrue(LauncherAppsGateway.QUIET_MODE_UNPAUSING_REASON.isNotBlank())
    }
}
