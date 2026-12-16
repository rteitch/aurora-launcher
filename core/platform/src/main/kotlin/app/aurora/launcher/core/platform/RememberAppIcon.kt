package app.aurora.launcher.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec

val LocalIconCacheEpoch = compositionLocalOf<Long> { Long.MIN_VALUE }

@Composable
fun rememberAppIcon(
    iconLoader: IconCacheAndLoader,
    key: ComponentKey,
    iconPackPackage: String? = null,
    overrideSpec: IconOverrideSpec? = null,
    sizePx: Int = IconCacheAndLoader.DEFAULT_ICON_SIZE_PX,
): ImageBitmap? {
    val providedEpoch = LocalIconCacheEpoch.current
    val cacheEpoch = if (providedEpoch != Long.MIN_VALUE) {
        providedEpoch
    } else {
        iconLoader.cacheEpoch.collectAsState().value.toLong()
    }
    // Retain previously loaded bitmap across epoch/pack reloads so icons never flash fallback initials.
    val retainedIconState = remember(iconLoader, key) {
        mutableStateOf<ImageBitmap?>(null)
    }
    val cached = remember(iconLoader, key, iconPackPackage, overrideSpec, sizePx, cacheEpoch) {
        iconLoader.peekCachedIcon(
            key = key,
            iconPackPackage = iconPackPackage,
            overrideSpec = overrideSpec,
            sizePx = sizePx,
        )
    }
    LaunchedEffect(iconLoader, key, iconPackPackage, overrideSpec, sizePx, cacheEpoch) {
        if (cached != null) {
            retainedIconState.value = cached
        } else {
            retainedIconState.value = iconLoader.loadAppIcon(
                key = key,
                iconPackPackage = iconPackPackage,
                sizePx = sizePx,
                overrideSpec = overrideSpec,
            )
        }
    }
    return cached ?: retainedIconState.value
}

@Composable
fun rememberShortcutIcon(
    iconLoader: IconCacheAndLoader,
    packageName: String,
    shortcutId: String,
    userSerial: Long,
    iconPackPackage: String? = null,
    sizePx: Int = IconCacheAndLoader.DEFAULT_ICON_SIZE_PX,
): ImageBitmap? {
    val providedEpoch = LocalIconCacheEpoch.current
    val cacheEpoch = if (providedEpoch != Long.MIN_VALUE) {
        providedEpoch
    } else {
        iconLoader.cacheEpoch.collectAsState().value.toLong()
    }
    // Retain previously loaded shortcut bitmap across epoch/pack reloads so shortcuts never flash initials.
    val retainedIconState = remember(iconLoader, packageName, shortcutId, userSerial) {
        mutableStateOf<ImageBitmap?>(null)
    }
    val cached = remember(iconLoader, packageName, shortcutId, userSerial, iconPackPackage, sizePx, cacheEpoch) {
        iconLoader.peekCachedShortcutIcon(
            packageName = packageName,
            shortcutId = shortcutId,
            userSerial = userSerial,
            iconPackPackage = iconPackPackage,
            sizePx = sizePx,
        )
    }
    LaunchedEffect(iconLoader, packageName, shortcutId, userSerial, iconPackPackage, sizePx, cacheEpoch) {
        if (cached != null) {
            retainedIconState.value = cached
        } else {
            retainedIconState.value = iconLoader.loadShortcutIcon(
                packageName = packageName,
                shortcutId = shortcutId,
                userSerial = userSerial,
                iconPackPackage = iconPackPackage,
                sizePx = sizePx,
            )
        }
    }
    return cached ?: retainedIconState.value
}
