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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

open class IconCacheAndLoader(
    private val context: Context? = null,
    private val iconPackGateway: IconPackGateway? = null,
    private val dispatchers: AuroraDispatchers? = null,
) {
    private val launcherApps = context?.getSystemService(LauncherApps::class.java)
    private val userManager = context?.getSystemService(UserManager::class.java)

    val isLowRamDevice: Boolean = run {
        val am = context?.getSystemService(ActivityManager::class.java)
        am?.isLowRamDevice == true
    }

    // Byte-weighted LruCache: 8 MB on Android Go / low-RAM devices, 24 MB on standard devices (E25).
    private val maxCacheBytes: Int = if (isLowRamDevice) 8 * 1024 * 1024 else 24 * 1024 * 1024

    private val memoryCache = object : LruCache<String, ImageBitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return value.width * value.height * 4
        }
    }

    private val diskCacheDir: File? = safeSystemCall {
        val base = context?.cacheDir ?: return@safeSystemCall null
        File(base, "icons").apply {
            if (!exists()) mkdirs()
        }
    }.getOrNull()

    private val _cacheEpoch = MutableStateFlow(0)
    open val cacheEpoch: StateFlow<Int> = _cacheEpoch.asStateFlow()

    internal enum class MemoryTrimAction {
        NONE,
        TRIM_HALF,
        EVICT_ALL,
    }

    companion object {
        internal const val CUSTOM_ICONS_DIR = "custom_icons"
        private const val CUSTOM_ICON_TARGET_PX = 256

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
        ): String {
            val overrideToken = when {
                overrideSpec == null -> ""
                !overrideSpec.customImagePath.isNullOrBlank() -> "file:${overrideSpec.customImagePath}"
                !overrideSpec.iconPackPackage.isNullOrBlank() && !overrideSpec.drawableName.isNullOrBlank() ->
                    "pack:${overrideSpec.iconPackPackage}/${overrideSpec.drawableName}"
                else -> ""
            }
            return if (overrideToken.isEmpty()) {
                "v2|${iconPackPackage.orEmpty()}|${key.asCompactKey()}"
            } else {
                "v2|${iconPackPackage.orEmpty()}|$overrideToken|${key.asCompactKey()}"
            }
        }

        internal fun buildShortcutCacheKey(
            packageName: String,
            shortcutId: String,
            userSerial: Long,
            iconPackPackage: String?,
        ): String {
            return "v2|sc|${iconPackPackage.orEmpty()}|$packageName/$shortcutId@$userSerial"
        }
    }

    open fun peekCachedIcon(
        key: ComponentKey,
        iconPackPackage: String? = null,
        overrideSpec: IconOverrideSpec? = null,
    ): ImageBitmap? {
        return memoryCache.get(cacheKey(key, iconPackPackage, overrideSpec))
    }

    open fun peekCachedShortcutIcon(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        iconPackPackage: String? = null,
    ): ImageBitmap? {
        return memoryCache.get(shortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage))
    }

    open suspend fun loadAppIcon(
        key: ComponentKey,
        iconPackPackage: String? = null,
        sizePx: Int = 192,
        overrideSpec: IconOverrideSpec? = null,
    ): ImageBitmap? {
        val targetSizePx = if (isLowRamDevice) sizePx.coerceIn(144, 168) else sizePx.coerceIn(160, 256)
        val cKey = cacheKey(key, iconPackPackage, overrideSpec)
        memoryCache.get(cKey)?.let { return it }

        val ioDispatcher = dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO
        return withContext(ioDispatcher) {
            memoryCache.get(cKey)?.let { return@withContext it }

            loadFromDisk(cKey)?.let { diskBitmap ->
                memoryCache.put(cKey, diskBitmap)
                return@withContext diskBitmap
            }

            val overrideImagePath = overrideSpec?.customImagePath?.takeIf { it.isNotBlank() }
            if (overrideImagePath != null) {
                val customRaw = loadCustomImageFile(overrideImagePath, targetSizePx)
                if (customRaw != null) {
                    val bitmap = customRaw.asImageBitmap()
                    memoryCache.put(cKey, bitmap)
                    saveToDisk(cKey, customRaw)
                    return@withContext bitmap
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

            val customDrawable = overrideDrawable ?: if (!iconPackPackage.isNullOrBlank()) {
                iconPackGateway?.loadCustomDrawable(iconPackPackage, key)
            } else {
                null
            }

            val drawable = customDrawable ?: resolveSystemDrawable(key, targetSizePx) ?: return@withContext null
            val rawBitmap = rasterizeDrawable(
                drawable = drawable,
                sizePx = targetSizePx,
                fromIconPack = customDrawable != null,
            )
            val bitmap = rawBitmap.asImageBitmap()
            memoryCache.put(cKey, bitmap)
            saveToDisk(cKey, rawBitmap)
            bitmap
        }
    }

    open suspend fun loadPackDrawablePreview(
        packPackage: String,
        drawableName: String,
        sizePx: Int = 128,
    ): ImageBitmap? {
        if (packPackage.isBlank() || drawableName.isBlank()) return null
        val targetSizePx = if (isLowRamDevice) sizePx.coerceIn(128, 144) else sizePx.coerceIn(128, 160)
        val cKey = "preview|$packPackage/$drawableName"
        memoryCache.get(cKey)?.let { return it }

        val ioDispatcher = dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO
        return withContext(ioDispatcher) {
            memoryCache.get(cKey)?.let { return@withContext it }
            val drawable = iconPackGateway?.loadSpecificDrawable(packPackage, drawableName)
                ?: return@withContext null
            val rawBitmap = rasterizeDrawable(
                drawable = drawable,
                sizePx = targetSizePx,
                fromIconPack = true,
            )
            val bitmap = rawBitmap.asImageBitmap()
            memoryCache.put(cKey, bitmap)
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

    open suspend fun loadShortcutIcon(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        iconPackPackage: String? = null,
        sizePx: Int = 192,
    ): ImageBitmap? {
        val targetSizePx = if (isLowRamDevice) sizePx.coerceIn(128, 168) else sizePx.coerceIn(128, 256)
        val cKey = shortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage)
        memoryCache.get(cKey)?.let { return it }

        val ioDispatcher = dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO
        return withContext(ioDispatcher) {
            memoryCache.get(cKey)?.let { return@withContext it }

            loadFromDisk(cKey)?.let { diskBitmap ->
                memoryCache.put(cKey, diskBitmap)
                return@withContext diskBitmap
            }

            val shortcutDrawable = resolveShortcutDrawable(packageName, shortcutId, userSerial, targetSizePx)
            val (drawable, fromPack) = if (shortcutDrawable != null) {
                shortcutDrawable to false
            } else {
                resolveHostAppDrawable(packageName, userSerial, iconPackPackage, targetSizePx)
            }
            if (drawable == null) return@withContext null

            val rawBitmap = rasterizeDrawable(
                drawable = drawable,
                sizePx = targetSizePx,
                fromIconPack = fromPack,
            )
            val bitmap = rawBitmap.asImageBitmap()
            memoryCache.put(cKey, bitmap)
            saveToDisk(cKey, rawBitmap)
            bitmap
        }
    }

    open fun evict(
        key: ComponentKey,
        iconPackPackage: String? = null,
        overrideSpec: IconOverrideSpec? = null,
    ) {
        val baseKey = cacheKey(key, iconPackPackage, null)
        safeSystemCall { memoryCache.remove(baseKey) }
        deleteDiskFiles(baseKey)
        if (overrideSpec != null) {
            val overrideKey = cacheKey(key, iconPackPackage, overrideSpec)
            safeSystemCall { memoryCache.remove(overrideKey) }
            deleteDiskFiles(overrideKey)
        }
        _cacheEpoch.update { it + 1 }
    }

    open fun invalidateAll() {
        safeSystemCall { memoryCache.evictAll() }
        safeSystemCall {
            diskCacheDir?.listFiles()?.forEach { it.delete() }
        }
        iconPackGateway?.clearCache()
        _cacheEpoch.update { it + 1 }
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
            val custom = iconPackGateway?.loadCustomDrawable(iconPackPackage, key)
            if (custom != null) return custom to true
        }
        val requestDpi = requestDensityDpi(targetSizePx)
        val badged = safeSystemCall { firstActivity?.getBadgedIcon(requestDpi) }.getOrNull()
        if (badged != null) return badged to false

        val fallback = safeSystemCall {
            val pm = context?.packageManager ?: return@safeSystemCall null
            loadHighDensityApplicationDrawable(pm, packageName, requestDpi)
                ?: pm.getApplicationIcon(packageName)
        }.getOrNull()
        return fallback to false
    }

    private fun resolveSystemDrawable(
        key: ComponentKey,
        targetSizePx: Int,
    ): Drawable? {
        return safeSystemCall {
            val requestDpi = requestDensityDpi(targetSizePx)
            val handle = userManager?.getUserForSerialNumber(key.userSerial)
                ?: android.os.Process.myUserHandle()
            val activities = launcherApps?.getActivityList(key.packageName, handle).orEmpty()
            val match = activities.firstOrNull {
                it.componentName.className == key.activityClass
            } ?: activities.firstOrNull()
            if (match != null) {
                match.getBadgedIcon(requestDpi)
            } else {
                val pm = context?.packageManager ?: return@safeSystemCall null
                val component = ComponentName(key.packageName, key.activityClass)
                loadHighDensityActivityDrawable(pm, component, requestDpi)
                    ?: pm.getActivityIcon(component)
            }
        }.getOrNull()
    }

    private fun rasterizeDrawable(
        drawable: Drawable,
        sizePx: Int,
        fromIconPack: Boolean = false,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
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
                safeSystemCall { adaptiveDrawable.background?.isFilterBitmap = true }
                safeSystemCall { adaptiveDrawable.foreground?.isFilterBitmap = true }
                // Slight overscan avoids transparent seams around OEM adaptive icon masks when clipped to SquircleShape.
                val overscan = (sizePx * 0.08f).roundToInt()
                adaptiveDrawable.setBounds(-overscan, -overscan, sizePx + overscan, sizePx + overscan)
                adaptiveDrawable.draw(canvas)
            }
            fromIconPack -> {
                // Third-party icon pack drawables are already pre-masked artwork; draw full-bleed without legacy backing.
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(canvas)
            }
            else -> {
                // Non-adaptive legacy icons sit on a neutral Warm Ivory surface with inset padding (E8).
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F6F5F0")
                }
                canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)
                val inset = (sizePx * 0.15f).roundToInt()
                drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
                drawable.draw(canvas)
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
    ): String = buildCacheKey(key, iconPackPackage, overrideSpec)

    private fun shortcutCacheKey(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        iconPackPackage: String?,
    ): String = buildShortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage)

    private fun deleteDiskFiles(cKey: String) {
        safeSystemCall { getDiskFile(cKey, "webp")?.delete() }
        safeSystemCall { getDiskFile(cKey, "png")?.delete() }
    }

    private fun hashCacheKey(rawKey: String): String {
        return safeSystemCall {
            val md = MessageDigest.getInstance("MD5")
            val bytes = md.digest(rawKey.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        }.getOrNull() ?: rawKey.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
    }

    private fun getDiskFile(cKey: String, extension: String = "webp"): File? {
        val dir = diskCacheDir ?: return null
        val hash = hashCacheKey(cKey)
        return File(dir, "$hash.$extension")
    }

    private fun loadFromDisk(cKey: String): ImageBitmap? {
        val webpFile = getDiskFile(cKey, "webp")
        val targetFile = if (webpFile != null && webpFile.exists() && webpFile.length() > 0L) {
            webpFile
        } else {
            val pngFile = getDiskFile(cKey, "png")
            if (pngFile != null && pngFile.exists() && pngFile.length() > 0L) pngFile else null
        } ?: return null

        return safeSystemCall {
            targetFile.setLastModified(System.currentTimeMillis())
            BitmapFactory.decodeFile(targetFile.absolutePath)?.asImageBitmap()
        }.getOrNull()
    }

    private fun saveToDisk(cKey: String, bitmap: Bitmap) {
        val useLosslessWebp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val primaryExt = if (useLosslessWebp) "webp" else "png"
        val staleExt = if (useLosslessWebp) "png" else "webp"
        val file = getDiskFile(cKey, primaryExt) ?: return
        safeSystemCall {
            val parent = file.parentFile ?: return@safeSystemCall
            if (!parent.exists()) {
                parent.mkdirs()
            }
            val temp = File(parent, "${file.name}.${System.nanoTime()}.tmp")
            try {
                temp.outputStream().use { out ->
                    val format = if (useLosslessWebp) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        Bitmap.CompressFormat.PNG
                    }
                    bitmap.compress(format, 100, out)
                    out.flush()
                }
                if (temp.exists()) {
                    if (file.exists()) file.delete()
                    temp.renameTo(file)
                    val staleFile = getDiskFile(cKey, staleExt)
                    if (staleFile != null && staleFile.exists()) {
                        staleFile.delete()
                    }
                }
                pruneDiskCacheIfNeeded(parent)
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
