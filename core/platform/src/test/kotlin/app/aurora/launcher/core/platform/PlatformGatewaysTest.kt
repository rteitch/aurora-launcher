package app.aurora.launcher.core.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformGatewaysTest {

    @Test
    fun `IconPackXmlParser resolves relative and absolute component names`() {
        val relative = IconPackXmlParser.parseComponentAttr("ComponentInfo{com.example.chat/.MainActivity}")
        assertEquals("com.example.chat" to "com.example.chat.MainActivity", relative)

        val absolute = IconPackXmlParser.parseComponentAttr("ComponentInfo{com.example.maps/com.google.MapsActivity}")
        assertEquals("com.example.maps" to "com.google.MapsActivity", absolute)

        assertNull(IconPackXmlParser.parseComponentAttr("InvalidComponentString"))
    }

    @Test
    fun `WidgetSpanCalculator maps dp bounds into clamped grid cells`() {
        assertEquals(1, WidgetSpanCalculator.dpToCells(40, maxCells = 4))
        assertEquals(2, WidgetSpanCalculator.dpToCells(110, maxCells = 4))
        assertEquals(4, WidgetSpanCalculator.dpToCells(250, maxCells = 4))
        assertEquals(4, WidgetSpanCalculator.dpToCells(500, maxCells = 4))
    }

    @Test
    fun `NotificationBadgeStore excludes ongoing and group summary notifications and clears on revoke`() {
        val store = NotificationBadgeStore()
        store.onConnected(
            listOf(
                RawBadgeEntry(packageName = "com.chat", isOngoing = false, isGroupSummary = false, number = 3),
                RawBadgeEntry(packageName = "com.chat", isOngoing = false, isGroupSummary = true, number = 3),
                RawBadgeEntry(packageName = "com.music", isOngoing = true, isGroupSummary = false, number = 1),
                RawBadgeEntry(packageName = "com.mail", isOngoing = false, isGroupSummary = false, number = 0),
            ),
        )

        assertTrue(store.listenerConnected.value)
        assertEquals(mapOf("com.chat" to 3, "com.mail" to 1), store.countsByPackage.value)

        store.onDisconnected(permissionStillGranted = false)
        assertFalse(store.listenerConnected.value)
        assertTrue(store.countsByPackage.value.isEmpty())
        assertTrue(store.listenerRevokedNoticePending.value)

        store.consumeRevokedNotice()
        assertFalse(store.listenerRevokedNoticePending.value)
    }

    @Test
    fun `BiometricAuthGateway omits BIOMETRIC_WEAK when paired with DEVICE_CREDENTIAL below API 30`() {
        val strongAndDevice = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val weakAndDevice = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or
            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL

        assertEquals(strongAndDevice, BiometricAuthGateway.resolveAllowedAuthenticators(28))
        assertEquals(strongAndDevice, BiometricAuthGateway.resolveAllowedAuthenticators(29))
        assertEquals(weakAndDevice, BiometricAuthGateway.resolveAllowedAuthenticators(30))
    }

    @Test
    fun `NotificationBadgeGateway resolves UNSUPPORTED_IN_BUILD when manifest omits listener service`() {
        val capability = NotificationBadgeGateway.resolveCapability(
            packageName = "app.aurora.launcher",
            declaredServiceNames = emptyList(),
            enabledListenersColonSeparated = "app.aurora.launcher/app.aurora.launcher.core.platform.AuroraNotificationListenerService",
        )
        assertEquals(BadgeServiceCapability.UNSUPPORTED_IN_BUILD, capability)
    }

    @Test
    fun `NotificationBadgeGateway resolves PERMISSION_REQUIRED and GRANTED for full and short component names`() {
        val declared = listOf("app.aurora.launcher.core.platform.AuroraNotificationListenerService")

        assertEquals(
            BadgeServiceCapability.PERMISSION_REQUIRED,
            NotificationBadgeGateway.resolveCapability(
                packageName = "app.aurora.launcher",
                declaredServiceNames = declared,
                enabledListenersColonSeparated = "com.other.app/.OtherListener",
            ),
        )

        assertEquals(
            BadgeServiceCapability.GRANTED,
            NotificationBadgeGateway.resolveCapability(
                packageName = "app.aurora.launcher",
                declaredServiceNames = declared,
                enabledListenersColonSeparated = "com.other.app/.OtherListener:app.aurora.launcher/.core.platform.AuroraNotificationListenerService",
            ),
        )

        assertEquals(
            BadgeServiceCapability.GRANTED,
            NotificationBadgeGateway.resolveCapability(
                packageName = "app.aurora.launcher",
                declaredServiceNames = declared,
                enabledListenersColonSeparated = "app.aurora.launcher/app.aurora.launcher.core.platform.AuroraNotificationListenerService",
            ),
        )
    }

    @Test
    fun `ContactsAndSettingsSearchGateway detects whether READ_CONTACTS is declared in package manifest`() {
        assertFalse(ContactsAndSettingsSearchGateway.isContactsSupported(setOf("android.permission.VIBRATE")))
        assertTrue(ContactsAndSettingsSearchGateway.isContactsSupported(setOf("android.permission.READ_CONTACTS")))
    }

    @Test
    fun `NotificationBadgeGateway requestRebindService returns false when context is null`() {
        val gateway = NotificationBadgeGateway(context = null)
        assertFalse(gateway.requestRebindService())
    }

    @Test
    fun `LauncherAppsGateway requestUnpauseQuietMode returns false safely when context is null`() {
        val gateway = LauncherAppsGateway(context = null)
        assertFalse(gateway.requestUnpauseQuietMode(0L))
    }

    @Test
    fun `LauncherAppsGateway launchShortcut returns failure safely when context is null`() {
        val gateway = LauncherAppsGateway(context = null)
        val result = gateway.launchShortcut("com.test", "id1", 0L)
        assertTrue(result is app.aurora.launcher.core.common.SystemResult.Failure)
    }

    @Test
    fun `IconCacheAndLoader invalidateAll and evict operate safely without throwing`() {
        val loader = IconCacheAndLoader()
        val key = app.aurora.launcher.core.model.ComponentKey("com.test", "MainActivity", 0L)
        val initialEpoch = loader.cacheEpoch.value
        loader.invalidateAll()
        assertEquals(initialEpoch + 1, loader.cacheEpoch.value)
        loader.evict(key)
        assertEquals(initialEpoch + 2, loader.cacheEpoch.value)
        loader.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(initialEpoch + 2, loader.cacheEpoch.value)
        assertNull(loader.peekCachedIcon(key))
    }

    @Test
    fun `WallpaperGateway resolveExifTransform maps all EXIF orientations accurately`() {
        assertTrue(WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_NORMAL).isIdentity)
        assertTrue(WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_UNDEFINED).isIdentity)

        assertEquals(
            ExifTransform(rotationDegrees = 90f, flipHorizontal = false),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_ROTATE_90),
        )
        assertEquals(
            ExifTransform(rotationDegrees = 180f, flipHorizontal = false),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_ROTATE_180),
        )
        assertEquals(
            ExifTransform(rotationDegrees = 270f, flipHorizontal = false),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_ROTATE_270),
        )
        assertEquals(
            ExifTransform(rotationDegrees = 0f, flipHorizontal = true),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL),
        )
        assertEquals(
            ExifTransform(rotationDegrees = 180f, flipHorizontal = true),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL),
        )
        assertEquals(
            ExifTransform(rotationDegrees = 90f, flipHorizontal = true),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_TRANSPOSE),
        )
        assertEquals(
            ExifTransform(rotationDegrees = 270f, flipHorizontal = true),
            WallpaperGateway.resolveExifTransform(android.media.ExifInterface.ORIENTATION_TRANSVERSE),
        )
    }

    @Test
    fun `WallpaperGateway relative luminance distinguishes light ivory and dark obsidian backdrops`() {
        val ivoryLuminance = WallpaperGateway.computeRelativeLuminance(0xFFF6F5F0.toInt())
        val obsidianLuminance = WallpaperGateway.computeRelativeLuminance(0xFF0C1017.toInt())
        val whiteLuminance = WallpaperGateway.computeRelativeLuminance(0xFFFFFFFF.toInt())
        val blackLuminance = WallpaperGateway.computeRelativeLuminance(0xFF000000.toInt())

        assertEquals(1.0, whiteLuminance, 0.001)
        assertEquals(0.0, blackLuminance, 0.001)
        assertTrue(ivoryLuminance > 0.85)
        assertTrue(obsidianLuminance < 0.02)

        assertTrue(WallpaperGateway.isLightFromBandLuminance(ivoryLuminance, ivoryLuminance))
        assertFalse(WallpaperGateway.isLightFromBandLuminance(obsidianLuminance, obsidianLuminance))
        // Bright status-bar top band outweighs dark bottom band
        assertTrue(WallpaperGateway.isLightFromBandLuminance(topBandLuminance = 0.70, bottomBandLuminance = 0.05))
        // Dark status-bar top band keeps icons light even if bottom is slightly brighter
        assertFalse(WallpaperGateway.isLightFromBandLuminance(topBandLuminance = 0.05, bottomBandLuminance = 0.45))
    }

    @Test
    fun `WallpaperGateway null-context guards and file existence checks behave safely`() {
        val gateway = WallpaperGateway(context = null)
        gateway.deleteCustomWallpapers()
        assertNull(gateway.readSystemWallpaperIsLight())
        assertFalse(gateway.isCustomWallpaperPresent(null))
        assertFalse(gateway.isCustomWallpaperPresent(""))
        assertFalse(gateway.isCustomWallpaperPresent("   "))

        val tempFile = java.io.File.createTempFile("aurora_wallpaper_test_", ".jpg")
        try {
            // Empty 0-byte file is not considered a valid custom wallpaper
            assertFalse(gateway.isCustomWallpaperPresent(tempFile.absolutePath))

            tempFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
            assertTrue(gateway.isCustomWallpaperPresent(tempFile.absolutePath))
        } finally {
            tempFile.delete()
        }
        assertFalse(gateway.isCustomWallpaperPresent(tempFile.absolutePath))
    }
}
