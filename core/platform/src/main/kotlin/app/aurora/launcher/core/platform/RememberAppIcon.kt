package app.aurora.launcher.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec

@Composable
fun rememberAppIcon(
    iconLoader: IconCacheAndLoader,
    key: ComponentKey,
    iconPackPackage: String? = null,
    overrideSpec: IconOverrideSpec? = null,
): ImageBitmap? {
    val cacheEpoch by iconLoader.cacheEpoch.collectAsState()
    val bitmap by produceState(
        initialValue = iconLoader.peekCachedIcon(key, iconPackPackage, overrideSpec),
        key1 = key,
        key2 = iconPackPackage,
        key3 = overrideSpec to cacheEpoch,
    ) {
        val cached = iconLoader.peekCachedIcon(key, iconPackPackage, overrideSpec)
        value = cached ?: iconLoader.loadAppIcon(
            key = key,
            iconPackPackage = iconPackPackage,
            overrideSpec = overrideSpec,
        )
    }
    return bitmap
}

@Composable
fun rememberShortcutIcon(
    iconLoader: IconCacheAndLoader,
    packageName: String,
    shortcutId: String,
    userSerial: Long,
    iconPackPackage: String? = null,
): ImageBitmap? {
    val cacheEpoch by iconLoader.cacheEpoch.collectAsState()
    val shortcutKey = "$packageName/$shortcutId@$userSerial"
    val bitmap by produceState(
        initialValue = iconLoader.peekCachedShortcutIcon(packageName, shortcutId, userSerial, iconPackPackage),
        key1 = shortcutKey,
        key2 = iconPackPackage,
        key3 = cacheEpoch,
    ) {
        val cached = iconLoader.peekCachedShortcutIcon(packageName, shortcutId, userSerial, iconPackPackage)
        value = cached ?: iconLoader.loadShortcutIcon(packageName, shortcutId, userSerial, iconPackPackage)
    }
    return bitmap
}
