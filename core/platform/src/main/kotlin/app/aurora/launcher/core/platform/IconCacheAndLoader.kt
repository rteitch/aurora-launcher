package app.aurora.launcher.core.platform

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PaintFlagsDrawFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.UserManager
import android.util.DisplayMetrics
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.safeSystemCall
import app.aurora.launcher.core.model.ComponentKey
import app.aurora.launcher.core.model.IconOverrideSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

open class IconCacheAndLoader(
    private val context: Context? = null,
    private val iconPackGateway: IconPackGateway? = null,
    private val dispatchers: AuroraDispatchers? = null,
    private val defaultAppResolver: DefaultAppResolver? = null,
) {
    private val launcherApps = context?.getSystemService(LauncherApps::class.java)
    private val userManager = context?.getSystemService(UserManager::class.java)

    val isLowRamDevice: Boolean = run {
        val am = context?.getSystemService(ActivityManager::class.java)
        am?.isLowRamDevice == true
    }

    // Byte-weighted LruCache: 10 MB on Android Go / low-RAM devices, 16 MB on standard devices (holds ~110 crisp 192px icons).
    private val maxCacheBytes: Int = if (isLowRamDevice) 10 * 1024 * 1024 else 16 * 1024 * 1024

    private val memoryCache = object : LruCache<String, ImageBitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return value.width * value.height * 4
        }
    }

    private val ioDispatcher: CoroutineDispatcher
        get() = dispatchers?.io ?: Dispatchers.IO

    @OptIn(ExperimentalCoroutinesApi::class)
    private val diskPersistDispatcher: CoroutineDispatcher by lazy(LazyThreadSafetyMode.PUBLICATION) {
        runCatching { ioDispatcher.limitedParallelism(2) }.getOrElse { ioDispatcher }
    }

    private val loaderScope: CoroutineScope by lazy(LazyThreadSafetyMode.PUBLICATION) {
        CoroutineScope(SupervisorJob() + ioDispatcher)
    }

    private val inFlightLoads = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()
    private val knownCacheKeys = ConcurrentHashMap.newKeySet<String>()
    private val diskWriteCounter = AtomicInteger(0)

    private val diskCacheDir: File? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        safeSystemCall {
            val base = context?.cacheDir ?: return@safeSystemCall null
            File(base, "icons").apply {
                if (!exists()) mkdirs()
            }
        }.getOrNull()
    }

    private val _cacheEpoch = MutableStateFlow(0)
    open val cacheEpoch: StateFlow<Int> = _cacheEpoch.asStateFlow()

    internal enum class MemoryTrimAction {
        NONE,
        TRIM_HALF,
        EVICT_ALL,
    }

    companion object {
        const val DEFAULT_ICON_SIZE_PX = 192
        const val MINI_ICON_SIZE_PX = 96
        internal const val CUSTOM_ICONS_DIR = "custom_icons"
        private const val CUSTOM_ICON_TARGET_PX = 256
        private const val DISK_PRUNE_INTERVAL = 50
        private const val NEUTRAL_ICON_BACKING_COLOR = 0xFFF6F5F0.toInt()
        private val HEX_CHARS = "0123456789abcdef".toCharArray()

        internal fun isEmptyDrawableDimensions(intrinsicWidth: Int, intrinsicHeight: Int): Boolean {
            return intrinsicWidth == 0 || intrinsicHeight == 0
        }

        internal fun <T : Any> resolveFirstValid(vararg providers: () -> T?): T? {
            for (provider in providers) {
                val candidate = safeSystemCall { provider() }.getOrNull()
                if (candidate != null) return candidate
            }
            return null
        }

        internal fun resolveTrimAction(level: Int, isLowRamDevice: Boolean): MemoryTrimAction = when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                (isLowRamDevice && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) -> MemoryTrimAction.EVICT_ALL

            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                (isLowRamDevice && level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) -> MemoryTrimAction.TRIM_HALF

            else -> MemoryTrimAction.NONE
        }

        internal fun computeInSampleSize(rawWidth: Int, rawHeight: Int, reqSize: Int): Int {
            if (rawWidth <= 0 || rawHeight <= 0 || reqSize <= 0) return 1
            var inSampleSize = 1
            val minSide = minOf(rawWidth, rawHeight)
            while ((minSide / (inSampleSize * 2)) >= reqSize) {
                inSampleSize *= 2
            }
            return inSampleSize
        }

        internal fun resolveIconRequestDensityDpi(
            deviceDensityDpi: Int,
            targetSizePx: Int,
        ): Int {
            if (targetSizePx <= 72) {
                return if (deviceDensityDpi > 0) {
                    deviceDensityDpi.coerceIn(DisplayMetrics.DENSITY_HIGH, DisplayMetrics.DENSITY_XHIGH)
                } else {
                    DisplayMetrics.DENSITY_HIGH
                }
            }
            val minCrispDpi = if (targetSizePx >= 192) {
                DisplayMetrics.DENSITY_XXXHIGH
            } else {
                DisplayMetrics.DENSITY_XXHIGH
            }
            return maxOf(deviceDensityDpi, minCrispDpi)
        }

        internal fun buildCacheKey(
            key: ComponentKey,
            iconPackPackage: String?,
            overrideSpec: IconOverrideSpec? = null,
            sizePx: Int = DEFAULT_ICON_SIZE_PX,
        ): String {
            val overrideToken = when {
                overrideSpec == null -> ""
                !overrideSpec.customImagePath.isNullOrBlank() -> "file:${overrideSpec.customImagePath}"
                !overrideSpec.iconPackPackage.isNullOrBlank() && !overrideSpec.drawableName.isNullOrBlank() ->
                    "pack:${overrideSpec.iconPackPackage}/${overrideSpec.drawableName}"
                else -> ""
            }
            val base = if (overrideToken.isEmpty()) {
                "v3|${iconPackPackage.orEmpty()}|${key.asCompactKey()}"
            } else {
                "v3|${iconPackPackage.orEmpty()}|$overrideToken|${key.asCompactKey()}"
            }
            return if (sizePx == DEFAULT_ICON_SIZE_PX) base else "$base|s$sizePx"
        }

        internal fun buildShortcutCacheKey(
            packageName: String,
            shortcutId: String,
            userSerial: Long,
            iconPackPackage: String?,
            sizePx: Int = DEFAULT_ICON_SIZE_PX,
        ): String {
            val base = "v3|sc|${iconPackPackage.orEmpty()}|$packageName/$shortcutId@$userSerial"
            return if (sizePx == DEFAULT_ICON_SIZE_PX) base else "$base|s$sizePx"
        }
    }

    private fun normalizeIconSizePx(sizePx: Int): Int = when {
        sizePx <= MINI_ICON_SIZE_PX -> MINI_ICON_SIZE_PX
        isLowRamDevice -> sizePx.coerceIn(MINI_ICON_SIZE_PX, 160)
        else -> sizePx.coerceIn(MINI_ICON_SIZE_PX, 224)
    }

    private fun getMemoryCache(cKey: String): ImageBitmap? {
        if (context == null) return null
        return safeSystemCall { memoryCache.get(cKey) }.getOrNull()
    }

    private fun putMemoryCache(cKey: String, bitmap: ImageBitmap) {
        if (context == null) return
        safeSystemCall { memoryCache.put(cKey, bitmap) }
        knownCacheKeys.add(cKey)
    }

    private suspend fun deduplicatedLoad(
        cKey: String,
        block: suspend () -> ImageBitmap?,
    ): ImageBitmap? {
        getMemoryCache(cKey)?.let { return it }
        var created: Deferred<ImageBitmap?>? = null
        val newDeferred = loaderScope.async(start = CoroutineStart.LAZY) {
            try {
                block()
            } finally {
                created?.let { inFlightLoads.remove(cKey, it) }
            }
        }
        created = newDeferred
        val existing = inFlightLoads.putIfAbsent(cKey, newDeferred)
        val active = if (existing == null) {
            newDeferred.start()
            newDeferred
        } else {
            newDeferred.cancel()
            existing
        }
        return active.await()
    }

    private fun enqueueSaveToDisk(cKey: String, bitmap: Bitmap) {
        if (context == null) return
        loaderScope.launch(diskPersistDispatcher) {
            saveToDisk(cKey, bitmap)
        }
    }

    open fun peekCachedIcon(
        key: ComponentKey,
        iconPackPackage: String? = null,
        overrideSpec: IconOverrideSpec? = null,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): ImageBitmap? {
        if (context == null) return null
        val targetSizePx = normalizeIconSizePx(sizePx)
        return getMemoryCache(cacheKey(key, iconPackPackage, overrideSpec, targetSizePx))
    }

    open fun peekCachedShortcutIcon(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        iconPackPackage: String? = null,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): ImageBitmap? {
        if (context == null) return null
        val targetSizePx = normalizeIconSizePx(sizePx)
        return getMemoryCache(shortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage, targetSizePx))
    }

    open suspend fun loadAppIcon(
        key: ComponentKey,
        iconPackPackage: String? = null,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
        overrideSpec: IconOverrideSpec? = null,
    ): ImageBitmap? {
        if (context == null) return null
        val targetSizePx = normalizeIconSizePx(sizePx)
        val cKey = cacheKey(key, iconPackPackage, overrideSpec, targetSizePx)
        getMemoryCache(cKey)?.let { return it }

        return deduplicatedLoad(cKey) {
            getMemoryCache(cKey)?.let { return@deduplicatedLoad it }

            loadFromDisk(cKey)?.let { diskBitmap ->
                putMemoryCache(cKey, diskBitmap)
                return@deduplicatedLoad diskBitmap
            }

            val overrideImagePath = overrideSpec?.customImagePath?.takeIf { it.isNotBlank() }
            if (overrideImagePath != null) {
                val customRaw = loadCustomImageFile(overrideImagePath, targetSizePx)
                if (customRaw != null) {
                    safeSystemCall { customRaw.prepareToDraw() }
                    val bitmap = customRaw.asImageBitmap()
                    putMemoryCache(cKey, bitmap)
                    enqueueSaveToDisk(cKey, customRaw)
                    return@deduplicatedLoad bitmap
                }
            }

            val overridePack = overrideSpec?.iconPackPackage?.takeIf { it.isNotBlank() }
            val overrideDrawableName = overrideSpec?.drawableName?.takeIf { it.isNotBlank() }
            val overrideDrawable = if (overridePack != null && overrideDrawableName != null) {
                iconPackGateway?.loadSpecificDrawable(
                    packPackage = overridePack,
                    drawableName = overrideDrawableName,
                )
            } else {
                null
            }

            val customDrawable = (overrideDrawable ?: if (!iconPackPackage.isNullOrBlank()) {
                val aliasPackages = defaultAppResolver?.resolveCanonicalIconPackAliases(key)
                    ?: DefaultAppResolver.canonicalIconPackAliasesFor(key.packageName)
                iconPackGateway?.loadCustomDrawable(iconPackPackage, key, aliasPackages = aliasPackages)
            } else {
                null
            })?.takeUnless(::isDegenerateDrawable)

            val drawable = customDrawable ?: resolveSystemDrawable(key, targetSizePx) ?: return@deduplicatedLoad null
            val rawBitmap = rasterizeDrawable(
                drawable = drawable,
                sizePx = targetSizePx,
                fromIconPack = customDrawable != null,
            )
            safeSystemCall { rawBitmap.prepareToDraw() }
            val bitmap = rawBitmap.asImageBitmap()
            putMemoryCache(cKey, bitmap)
            enqueueSaveToDisk(cKey, rawBitmap)
            bitmap
        }
    }

    open suspend fun loadPackDrawablePreview(
        packPackage: String,
        drawableName: String,
        sizePx: Int = 128,
    ): ImageBitmap? {
        if (context == null || packPackage.isBlank() || drawableName.isBlank()) return null
        val targetSizePx = if (isLowRamDevice) sizePx.coerceIn(96, 128) else sizePx.coerceIn(96, 144)
        val cKey = "preview|$packPackage/$drawableName"
        getMemoryCache(cKey)?.let { return it }

        return deduplicatedLoad(cKey) {
            getMemoryCache(cKey)?.let { return@deduplicatedLoad it }
            val drawable = iconPackGateway?.loadSpecificDrawable(packPackage, drawableName)
                ?: return@deduplicatedLoad null
            val rawBitmap = rasterizeDrawable(
                drawable = drawable,
                sizePx = targetSizePx,
                fromIconPack = true,
            )
            safeSystemCall { rawBitmap.prepareToDraw() }
            val bitmap = rawBitmap.asImageBitmap()
            putMemoryCache(cKey, bitmap)
            bitmap
        }
    }

    open suspend fun importCustomIconFromUri(
        uri: Uri,
        key: ComponentKey,
    ): String? = withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
        val ctx = context ?: return@withContext null
        val importedPath = safeSystemCall {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@safeSystemCall null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@safeSystemCall null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, CUSTOM_ICON_TARGET_PX)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@safeSystemCall null
            val square = centerCropScaleSquare(decoded, CUSTOM_ICON_TARGET_PX)

            val iconsDir = File(ctx.filesDir, CUSTOM_ICONS_DIR).apply {
                if (!exists()) mkdirs()
            }
            val keyHash = hashCacheKey(key.asCompactKey())
            val outFile = File(iconsDir, "icon_${keyHash}_${System.currentTimeMillis()}.png")
            val tempFile = File(iconsDir, "${outFile.name}.${System.nanoTime()}.tmp")
            try {
                tempFile.outputStream().use { out ->
                    square.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                }
                if (outFile.exists()) outFile.delete()
                if (!tempFile.renameTo(outFile)) {
                    return@safeSystemCall null
                }
                outFile.absolutePath
            } finally {
                square.recycle()
                if (tempFile.exists()) tempFile.delete()
            }
        }.getOrNull()

        if (importedPath != null) {
            _cacheEpoch.update { it + 1 }
        }
        importedPath
    }

    open fun deleteCustomIconOverrideFile(path: String?) {
        if (path.isNullOrBlank()) return
        val doDelete = {
            var deleted = false
            safeSystemCall {
                val target = File(path)
                if (!target.exists() || !target.isFile) return@safeSystemCall
                val allowedDir = context?.let { File(it.filesDir, CUSTOM_ICONS_DIR).canonicalFile }
                if (allowedDir == null || target.canonicalFile.parentFile == allowedDir) {
                    deleted = target.delete()
                }
            }
            if (deleted) {
                _cacheEpoch.update { it + 1 }
            }
        }
        if (context == null) {
            doDelete()
        } else {
            loaderScope.launch(diskPersistDispatcher) { doDelete() }
        }
    }

    open suspend fun loadShortcutIcon(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        iconPackPackage: String? = null,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): ImageBitmap? {
        if (context == null) return null
        val targetSizePx = normalizeIconSizePx(sizePx)
        val cKey = shortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage, targetSizePx)
        getMemoryCache(cKey)?.let { return it }

        return deduplicatedLoad(cKey) {
            getMemoryCache(cKey)?.let { return@deduplicatedLoad it }

            loadFromDisk(cKey)?.let { diskBitmap ->
                putMemoryCache(cKey, diskBitmap)
                return@deduplicatedLoad diskBitmap
            }

            val shortcutDrawable = resolveShortcutDrawable(packageName, shortcutId, userSerial, targetSizePx)
            val (drawable, fromPack) = if (shortcutDrawable != null) {
                shortcutDrawable to false
            } else {
                resolveHostAppDrawable(packageName, userSerial, iconPackPackage, targetSizePx)
            }
            if (drawable == null) return@deduplicatedLoad null

            val rawBitmap = rasterizeDrawable(
                drawable = drawable,
                sizePx = targetSizePx,
                fromIconPack = fromPack,
            )
            safeSystemCall { rawBitmap.prepareToDraw() }
            val bitmap = rawBitmap.asImageBitmap()
            putMemoryCache(cKey, bitmap)
            enqueueSaveToDisk(cKey, rawBitmap)
            bitmap
        }
    }

    open fun evict(
        key: ComponentKey,
        iconPackPackage: String? = null,
        overrideSpec: IconOverrideSpec? = null,
    ) {
        val compactToken = "|${key.asCompactKey()}"
        val keysToEvict = LinkedHashSet<String>().apply {
            add(cacheKey(key, iconPackPackage, null, DEFAULT_ICON_SIZE_PX))
            add(cacheKey(key, iconPackPackage, null, MINI_ICON_SIZE_PX))
            if (overrideSpec != null) {
                add(cacheKey(key, iconPackPackage, overrideSpec, DEFAULT_ICON_SIZE_PX))
                add(cacheKey(key, iconPackPackage, overrideSpec, MINI_ICON_SIZE_PX))
            }
            safeSystemCall {
                memoryCache.snapshot().keys.forEach { if (it.contains(compactToken)) add(it) }
            }
            knownCacheKeys.forEach { if (it.contains(compactToken)) add(it) }
        }
        keysToEvict.forEach { k ->
            safeSystemCall { memoryCache.remove(k) }
            knownCacheKeys.remove(k)
        }
        _cacheEpoch.update { it + 1 }
        if (context == null) {
            keysToEvict.forEach { deleteDiskFiles(it) }
        } else {
            loaderScope.launch(diskPersistDispatcher) {
                keysToEvict.forEach { deleteDiskFiles(it) }
            }
        }
    }

    open fun evictPackage(packageName: String) {
        if (packageName.isBlank()) return
        val packageToken = "|$packageName/"
        val keysToEvict = LinkedHashSet<String>().apply {
            safeSystemCall {
                memoryCache.snapshot().keys.forEach { if (it.contains(packageToken)) add(it) }
            }
            knownCacheKeys.forEach { if (it.contains(packageToken)) add(it) }
        }
        keysToEvict.forEach { k ->
            safeSystemCall { memoryCache.remove(k) }
            knownCacheKeys.remove(k)
        }
        _cacheEpoch.update { it + 1 }
        if (keysToEvict.isNotEmpty()) {
            if (context == null) {
                keysToEvict.forEach { deleteDiskFiles(it) }
            } else {
                loaderScope.launch(diskPersistDispatcher) {
                    keysToEvict.forEach { deleteDiskFiles(it) }
                }
            }
        }
    }

    open fun invalidateAll() {
        safeSystemCall { memoryCache.evictAll() }
        knownCacheKeys.clear()
        iconPackGateway?.clearCache()
        _cacheEpoch.update { it + 1 }
        if (context == null) {
            safeSystemCall { diskCacheDir?.listFiles()?.forEach { it.delete() } }
        } else {
            loaderScope.launch(diskPersistDispatcher) {
                safeSystemCall { diskCacheDir?.listFiles()?.forEach { it.delete() } }
            }
        }
    }

    open fun trimMemory(level: Int) {
        safeSystemCall {
            when (resolveTrimAction(level, isLowRamDevice)) {
                MemoryTrimAction.EVICT_ALL -> {
                    memoryCache.evictAll()
                    iconPackGateway?.clearCache()
                }
                MemoryTrimAction.TRIM_HALF -> {
                    memoryCache.trimToSize(maxCacheBytes / 2)
                }
                MemoryTrimAction.NONE -> Unit
            }
        }
    }

    private fun requestDensityDpi(targetSizePx: Int): Int {
        val deviceDpi = context?.resources?.displayMetrics?.densityDpi ?: 0
        return resolveIconRequestDensityDpi(deviceDpi, targetSizePx)
    }

    @Suppress("DEPRECATION")
    private fun loadHighDensityActivityDrawable(
        pm: PackageManager,
        component: ComponentName,
        requestDpi: Int,
    ): Drawable? = safeSystemCall {
        val activityInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0L))
        } else {
            pm.getActivityInfo(component, 0)
        }
        val iconRes = activityInfo.iconResource
        if (iconRes == 0) return@safeSystemCall null
        pm.getResourcesForApplication(component.packageName)
            .getDrawableForDensity(iconRes, requestDpi, null)
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun loadHighDensityApplicationDrawable(
        pm: PackageManager,
        packageName: String,
        requestDpi: Int,
    ): Drawable? = safeSystemCall {
        val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            pm.getApplicationInfo(packageName, 0)
        }
        val iconRes = appInfo.icon
        if (iconRes == 0) return@safeSystemCall null
        pm.getResourcesForApplication(packageName)
            .getDrawableForDensity(iconRes, requestDpi, null)
    }.getOrNull()

    private fun resolveShortcutDrawable(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        targetSizePx: Int,
    ): Drawable? {
        if (packageName.isBlank() || shortcutId.isBlank()) return null
        val ctx = context ?: return null
        return safeSystemCall {
            val la = launcherApps ?: return@safeSystemCall null
            if (!la.hasShortcutHostPermission()) return@safeSystemCall null
            val handle = userManager?.getUserForSerialNumber(userSerial)
                ?: android.os.Process.myUserHandle()
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setShortcutIds(listOf(shortcutId))
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
                )
            }
            val info = la.getShortcuts(query, handle)?.firstOrNull() ?: return@safeSystemCall null
            val requestDpi = resolveIconRequestDensityDpi(
                deviceDensityDpi = ctx.resources.displayMetrics.densityDpi,
                targetSizePx = targetSizePx,
            )
            la.getShortcutBadgedIconDrawable(info, requestDpi)
                ?: la.getShortcutIconDrawable(info, requestDpi)
        }.getOrNull()
    }

    private suspend fun resolveHostAppDrawable(
        packageName: String,
        userSerial: Long,
        iconPackPackage: String?,
        targetSizePx: Int,
    ): Pair<Drawable?, Boolean> {
        if (packageName.isBlank()) return null to false
        val handle = safeSystemCall {
            userManager?.getUserForSerialNumber(userSerial)
        }.getOrNull() ?: android.os.Process.myUserHandle()
        val firstActivity = safeSystemCall {
            launcherApps?.getActivityList(packageName, handle)?.firstOrNull()
        }.getOrNull()

        if (firstActivity != null && !iconPackPackage.isNullOrBlank()) {
            val key = ComponentKey(
                packageName = firstActivity.componentName.packageName,
                activityClass = firstActivity.componentName.className,
                userSerial = userSerial,
            )
            val aliasPackages = defaultAppResolver?.resolveCanonicalIconPackAliases(key)
                ?: DefaultAppResolver.canonicalIconPackAliasesFor(key.packageName)
            val custom = iconPackGateway?.loadCustomDrawable(iconPackPackage, key, aliasPackages = aliasPackages)
                ?.takeUnless(::isDegenerateDrawable)
            if (custom != null) return custom to true
        }
        val requestDpi = requestDensityDpi(targetSizePx)
        val pm = safeSystemCall { context?.packageManager }.getOrNull()
        val resolved = resolveFirstValid(
            { firstActivity?.getBadgedIcon(requestDpi)?.takeUnless(::isDegenerateDrawable) },
            { firstActivity?.getBadgedIcon(0)?.takeUnless(::isDegenerateDrawable) },
            { firstActivity?.getIcon(requestDpi)?.takeUnless(::isDegenerateDrawable) },
            { firstActivity?.getIcon(0)?.takeUnless(::isDegenerateDrawable) },
            { pm?.let { loadHighDensityApplicationDrawable(it, packageName, requestDpi) }?.takeUnless(::isDegenerateDrawable) },
            { pm?.getApplicationIcon(packageName)?.takeUnless(::isDegenerateDrawable) },
            { pm?.defaultActivityIcon },
        )
        return resolved to false
    }

    private fun isDegenerateDrawable(drawable: Drawable): Boolean {
        if (isEmptyDrawableDimensions(drawable.intrinsicWidth, drawable.intrinsicHeight)) {
            return true
        }
        if (drawable is BitmapDrawable) {
            val bmp = drawable.bitmap
            if (bmp == null || bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
                return true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            if (drawable.background == null && drawable.foreground == null) {
                return true
            }
        }
        return false
    }

    private fun resolveSystemDrawable(
        key: ComponentKey,
        targetSizePx: Int,
    ): Drawable? {
        val ctx = context ?: return null
        val requestDpi = requestDensityDpi(targetSizePx)
        val handle = safeSystemCall {
            userManager?.getUserForSerialNumber(key.userSerial)
        }.getOrNull() ?: android.os.Process.myUserHandle()
        val activities = safeSystemCall {
            launcherApps?.getActivityList(key.packageName, handle)
        }.getOrNull().orEmpty()
        val match = activities.firstOrNull {
            it.componentName.className == key.activityClass
        } ?: activities.firstOrNull()
        val pm = safeSystemCall { ctx.packageManager }.getOrNull()
        val component = ComponentName(key.packageName, key.activityClass)
        val resolvedComponent = match?.componentName ?: component

        return resolveFirstValid(
            // Tier 1: LauncherActivityInfo.getBadgedIcon(requestDpi)
            { match?.getBadgedIcon(requestDpi)?.takeUnless(::isDegenerateDrawable) },
            // Tier 2: LauncherActivityInfo.getBadgedIcon(0)
            { match?.getBadgedIcon(0)?.takeUnless(::isDegenerateDrawable) },
            // Tier 3: LauncherActivityInfo.getIcon(requestDpi)
            { match?.getIcon(requestDpi)?.takeUnless(::isDegenerateDrawable) },
            // Tier 4: LauncherActivityInfo.getIcon(0)
            { match?.getIcon(0)?.takeUnless(::isDegenerateDrawable) },
            // Tier 5: PackageManager activity icon (high-density -> default)
            { pm?.let { loadHighDensityActivityDrawable(it, resolvedComponent, requestDpi) }?.takeUnless(::isDegenerateDrawable) },
            {
                if (resolvedComponent != component) {
                    pm?.let { loadHighDensityActivityDrawable(it, component, requestDpi) }?.takeUnless(::isDegenerateDrawable)
                } else {
                    null
                }
            },
            { pm?.getActivityIcon(resolvedComponent)?.takeUnless(::isDegenerateDrawable) },
            {
                if (resolvedComponent != component) {
                    pm?.getActivityIcon(component)?.takeUnless(::isDegenerateDrawable)
                } else {
                    null
                }
            },
            // Tier 6: PackageManager application icon (high-density -> default -> defaultActivityIcon)
            { pm?.let { loadHighDensityApplicationDrawable(it, key.packageName, requestDpi) }?.takeUnless(::isDegenerateDrawable) },
            { pm?.getApplicationIcon(key.packageName)?.takeUnless(::isDegenerateDrawable) },
            { pm?.defaultActivityIcon },
        )
    }

    private fun rasterizeDrawable(
        drawable: Drawable,
        sizePx: Int,
        fromIconPack: Boolean = false,
    ): Bitmap {
        val safeSizePx = sizePx.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(safeSizePx, safeSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply {
            drawFilter = PaintFlagsDrawFilter(0, Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        }
        safeSystemCall { drawable.isFilterBitmap = true }
        val adaptiveDrawable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            drawable
        } else {
            null
        }
        when {
            adaptiveDrawable != null -> {
                val bg = adaptiveDrawable.background
                val hasVisibleBackground = bg != null &&
                    !isEmptyDrawableDimensions(bg.intrinsicWidth, bg.intrinsicHeight) &&
                    !(bg is ColorDrawable && Color.alpha(bg.color) == 0)
                if (!hasVisibleBackground) {
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = NEUTRAL_ICON_BACKING_COLOR
                    }
                    canvas.drawRect(0f, 0f, safeSizePx.toFloat(), safeSizePx.toFloat(), bgPaint)
                }
                safeSystemCall { adaptiveDrawable.background?.isFilterBitmap = true }
                safeSystemCall { adaptiveDrawable.foreground?.isFilterBitmap = true }
                // Slight overscan avoids transparent seams around OEM adaptive icon masks when clipped to SquircleShape.
                val overscan = (safeSizePx * 0.08f).roundToInt()
                adaptiveDrawable.setBounds(-overscan, -overscan, safeSizePx + overscan, safeSizePx + overscan)
                safeSystemCall { adaptiveDrawable.draw(canvas) }
            }
            fromIconPack -> {
                // Third-party icon pack drawables are already pre-masked artwork; draw full-bleed without legacy backing.
                drawable.setBounds(0, 0, safeSizePx, safeSizePx)
                safeSystemCall { drawable.draw(canvas) }
            }
            else -> {
                // Non-adaptive legacy icons sit on a neutral Warm Ivory surface with inset padding (E8).
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = NEUTRAL_ICON_BACKING_COLOR
                }
                canvas.drawRect(0f, 0f, safeSizePx.toFloat(), safeSizePx.toFloat(), bgPaint)
                val inset = (safeSizePx * 0.15f).roundToInt()
                drawable.setBounds(inset, inset, safeSizePx - inset, safeSizePx - inset)
                safeSystemCall { drawable.draw(canvas) }
            }
        }
        return bitmap
    }

    private fun loadCustomImageFile(path: String, sizePx: Int): Bitmap? {
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return safeSystemCall {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@safeSystemCall null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, sizePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@safeSystemCall null
            centerCropScaleSquare(decoded, sizePx)
        }.getOrNull()
    }

    private fun centerCropScaleSquare(source: Bitmap, targetSizePx: Int): Bitmap {
        val side = minOf(source.width, source.height).coerceAtLeast(1)
        val offsetX = (source.width - side) / 2
        val offsetY = (source.height - side) / 2
        val cropped = if (source.width != source.height) {
            Bitmap.createBitmap(source, offsetX, offsetY, side, side).also {
                if (it !== source) source.recycle()
            }
        } else {
            source
        }
        if (cropped.width == targetSizePx && cropped.height == targetSizePx) {
            return cropped
        }
        val scaled = Bitmap.createScaledBitmap(cropped, targetSizePx, targetSizePx, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun cacheKey(
        key: ComponentKey,
        iconPackPackage: String?,
        overrideSpec: IconOverrideSpec? = null,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): String = buildCacheKey(key, iconPackPackage, overrideSpec, sizePx)

    private fun shortcutCacheKey(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        iconPackPackage: String?,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): String = buildShortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage, sizePx)

    private fun deleteDiskFiles(cKey: String) {
        val dir = diskCacheDir ?: return
        val hash = hashCacheKey(cKey)
        safeSystemCall { File(dir, "$hash.webp").delete() }
        safeSystemCall { File(dir, "$hash.png").delete() }
    }

    private fun hashCacheKey(rawKey: String): String {
        return safeSystemCall {
            val md = MessageDigest.getInstance("MD5")
            val bytes = md.digest(rawKey.toByteArray())
            val hex = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                hex[i * 2] = HEX_CHARS[v ushr 4]
                hex[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            String(hex)
        }.getOrNull() ?: rawKey.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
    }

    private fun getDiskFile(dir: File, hash: String, extension: String = "webp"): File {
        return File(dir, "$hash.$extension")
    }

    private fun loadFromDisk(cKey: String): ImageBitmap? {
        val dir = diskCacheDir ?: return null
        val hash = hashCacheKey(cKey)
        val pngFile = getDiskFile(dir, hash, "png")
        val targetFile = if (pngFile.exists() && pngFile.length() > 0L) {
            pngFile
        } else {
            val webpFile = getDiskFile(dir, hash, "webp")
            if (webpFile.exists() && webpFile.length() > 0L) webpFile else null
        } ?: return null

        return safeSystemCall {
            val raw = BitmapFactory.decodeFile(targetFile.absolutePath) ?: return@safeSystemCall null
            raw.prepareToDraw()
            raw.asImageBitmap()
        }.getOrNull()
    }

    private fun saveToDisk(cKey: String, bitmap: Bitmap) {
        val dir = diskCacheDir ?: return
        val hash = hashCacheKey(cKey)
        val file = getDiskFile(dir, hash, "png")
        safeSystemCall {
            val parent = file.parentFile ?: return@safeSystemCall
            if (!parent.exists()) {
                parent.mkdirs()
            }
            val temp = File(parent, "${file.name}.${System.nanoTime()}.tmp")
            try {
                temp.outputStream().use { out ->
                    // Lossless PNG off-Main preserves crisp vector/text icon edges without YUV chroma subsampling artifacts.
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                }
                if (temp.exists()) {
                    if (file.exists()) file.delete()
                    temp.renameTo(file)
                    val staleWebp = getDiskFile(dir, hash, "webp")
                    if (staleWebp.exists()) {
                        staleWebp.delete()
                    }
                }
                if (diskWriteCounter.incrementAndGet() % DISK_PRUNE_INTERVAL == 0) {
                    pruneDiskCacheIfNeeded(parent)
                }
            } finally {
                if (temp.exists()) {
                    temp.delete()
                }
            }
        }
    }

    private fun pruneDiskCacheIfNeeded(dir: File) {
        safeSystemCall {
            val files = dir.listFiles { f -> f.extension == "webp" || f.extension == "png" } ?: return@safeSystemCall
            if (files.size > 400) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - 300)
                    .forEach { it.delete() }
            }
        }
    }
}
