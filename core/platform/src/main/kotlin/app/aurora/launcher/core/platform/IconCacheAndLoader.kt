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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PaintFlagsDrawFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.UserHandle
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
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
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
    private val userHandleCache = ConcurrentHashMap<Long, UserHandle>()
    private val diskWriteCounter = AtomicInteger(0)

    @Volatile
    private var lastActiveIconPackPackage: String? = null

    internal var diskCacheDirOverrideForTest: File? = null
    internal var customIconsDirOverrideForTest: File? = null

    private val diskCacheDir: File? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        safeSystemCall {
            val base = context?.cacheDir ?: return@safeSystemCall null
            File(base, "icons").apply {
                if (!exists()) mkdirs()
            }
        }.getOrNull()
    }

    private fun resolveDiskCacheDir(): File? = diskCacheDirOverrideForTest ?: diskCacheDir

    private val _cacheEpoch = MutableStateFlow(0)
    open val cacheEpoch: StateFlow<Int> = _cacheEpoch.asStateFlow()

    internal enum class MemoryTrimAction {
        NONE,
        TRIM_HALF,
        EVICT_ALL,
    }

    internal data class ResolvedIconDrawable(
        val drawable: Drawable,
        val fromIconPack: Boolean = false,
        val isFallbackDefault: Boolean = false,
    )

    companion object {
        const val DEFAULT_ICON_SIZE_PX = 192
        const val MINI_ICON_SIZE_PX = 96
        internal const val CUSTOM_ICONS_DIR = "custom_icons"
        internal const val MAX_CUSTOM_ICON_BYTES = 20L * 1024L * 1024L
        private const val CUSTOM_ICON_TARGET_PX = 256

        internal fun copyStreamWithByteCap(
            input: InputStream,
            output: OutputStream,
            maxBytes: Long = MAX_CUSTOM_ICON_BYTES,
        ): Long {
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                require(total <= maxBytes) {
                    "Selected icon image exceeds ${maxBytes / (1024L * 1024L)} MB limit"
                }
                output.write(buffer, 0, read)
            }
            return total
        }

        internal fun isCanonicalChildOfDir(candidate: File, ownedDir: File): Boolean = runCatching {
            val canonicalDir = ownedDir.canonicalFile
            val canonicalCandidate = candidate.canonicalFile
            canonicalCandidate.parentFile == canonicalDir
        }.getOrDefault(false)
        private const val DISK_PRUNE_INTERVAL = 50
        internal const val DISK_LRU_TOUCH_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private val HEX_CHARS = "0123456789abcdef".toCharArray()
        private val INVALID_DISK_PREFIX_CHARS = Regex("[^a-zA-Z0-9._-]")

        internal fun normalizeIconSizePx(sizePx: Int, isLowRamDevice: Boolean): Int = when {
            sizePx <= MINI_ICON_SIZE_PX -> MINI_ICON_SIZE_PX
            isLowRamDevice -> sizePx.coerceIn(MINI_ICON_SIZE_PX, 160)
            else -> sizePx.coerceIn(MINI_ICON_SIZE_PX, 224)
        }

        internal fun shouldCacheResolvedIcon(isFallbackDefault: Boolean): Boolean = !isFallbackDefault

        internal fun computeAdaptiveLayerBounds(sizePx: Int): IntArray {
            val safeSizePx = sizePx.coerceAtLeast(1)
            val bleed = (safeSizePx * 0.25f).roundToInt()
            return intArrayOf(-bleed, -bleed, safeSizePx + bleed, safeSizePx + bleed)
        }

        internal fun extractPackageNameFromCacheKey(cKey: String): String? {
            val parts = cKey.split('|')
            if (parts.size >= 4 && parts[1] == "sc") {
                return parts[3].substringBefore('/').takeIf { it.isNotBlank() }
            }
            for (i in parts.lastIndex downTo 2) {
                val segment = parts[i]
                val slashIdx = segment.indexOf('/')
                val atIdx = segment.lastIndexOf('@')
                if (slashIdx > 0 && atIdx > slashIdx) {
                    return segment.substring(0, slashIdx).takeIf { it.isNotBlank() }
                }
            }
            return null
        }

        internal fun sanitizePackageForDiskPrefix(packageName: String): String =
            packageName.replace(INVALID_DISK_PREFIX_CHARS, "_")

        internal fun buildDiskFileStem(cKey: String, hash: String): String {
            val pkg = extractPackageNameFromCacheKey(cKey)
            return if (pkg != null) "${sanitizePackageForDiskPrefix(pkg)}__$hash" else hash
        }

        internal fun buildEvictionKeysForComponent(
            key: ComponentKey,
            iconPackPackage: String?,
            overrideSpec: IconOverrideSpec?,
            isLowRamDevice: Boolean,
        ): Set<String> {
            val normalizedDefault = normalizeIconSizePx(DEFAULT_ICON_SIZE_PX, isLowRamDevice)
            val normalizedMini = normalizeIconSizePx(MINI_ICON_SIZE_PX, isLowRamDevice)
            return LinkedHashSet<String>().apply {
                add(buildCacheKey(key, iconPackPackage, null, normalizedDefault))
                add(buildCacheKey(key, iconPackPackage, null, normalizedMini))
                if (normalizedDefault != DEFAULT_ICON_SIZE_PX) {
                    add(buildCacheKey(key, iconPackPackage, null, DEFAULT_ICON_SIZE_PX))
                }
                if (overrideSpec != null) {
                    add(buildCacheKey(key, iconPackPackage, overrideSpec, normalizedDefault))
                    add(buildCacheKey(key, iconPackPackage, overrideSpec, normalizedMini))
                    if (normalizedDefault != DEFAULT_ICON_SIZE_PX) {
                        add(buildCacheKey(key, iconPackPackage, overrideSpec, DEFAULT_ICON_SIZE_PX))
                    }
                }
            }
        }

        internal fun touchDiskFileIfStale(
            file: File,
            nowMs: Long = System.currentTimeMillis(),
            thresholdMs: Long = DISK_LRU_TOUCH_INTERVAL_MS,
        ): Boolean {
            if (!file.exists()) return false
            val ageMs = nowMs - file.lastModified()
            return if (ageMs > thresholdMs) {
                safeSystemCall { file.setLastModified(nowMs) }.getOrNull() ?: false
            } else {
                false
            }
        }

        internal fun deleteDiskFilesForPackage(dir: File?, packageName: String): Int {
            if (dir == null || packageName.isBlank()) return 0
            val prefix = "${sanitizePackageForDiskPrefix(packageName)}__"
            var deletedCount = 0
            safeSystemCall {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.startsWith(prefix)) {
                        if (file.delete()) {
                            deletedCount++
                        }
                    }
                }
            }
            return deletedCount
        }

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

    private fun normalizeIconSizePx(sizePx: Int): Int = normalizeIconSizePx(sizePx, isLowRamDevice)

    private fun resolveUserHandleCached(userSerial: Long): UserHandle {
        userHandleCache[userSerial]?.let { return it }
        val resolved = safeSystemCall {
            userManager?.getUserForSerialNumber(userSerial)
        }.getOrNull() ?: android.os.Process.myUserHandle()
        userHandleCache.putIfAbsent(userSerial, resolved)
        return resolved
    }

    private suspend fun loadIconPackDrawableDirectFirst(
        packPackage: String,
        key: ComponentKey,
    ): Drawable? {
        val gateway = iconPackGateway ?: return null
        lastActiveIconPackPackage = packPackage
        val direct = gateway.loadCustomDrawable(
            packPackage = packPackage,
            key = key,
            aliasPackages = emptyList(),
        )?.takeUnless(::isDegenerateDrawable)
        if (direct != null) return direct
        val aliasPackages = defaultAppResolver?.resolveCanonicalIconPackAliases(key)
            ?: DefaultAppResolver.canonicalIconPackAliasesFor(key.packageName)
        if (aliasPackages.isEmpty()) return null
        return gateway.loadCustomDrawable(
            packPackage = packPackage,
            key = key,
            aliasPackages = aliasPackages,
        )?.takeUnless(::isDegenerateDrawable)
    }

    internal data class LoadedIconBitmap(
        val imageBitmap: ImageBitmap,
        val rawBitmap: Bitmap? = null,
        val shouldCache: Boolean = true,
    )

    internal open val hasCacheBacking: Boolean
        get() = context != null

    internal open fun readFromMemoryCache(cKey: String): ImageBitmap? {
        if (context == null) return null
        return safeSystemCall { memoryCache.get(cKey) }.getOrNull()
    }

    internal open fun writeToMemoryCache(cKey: String, bitmap: ImageBitmap) {
        if (context == null) return
        safeSystemCall { memoryCache.put(cKey, bitmap) }
    }

    internal open fun removeFromMemoryCache(cKey: String) {
        if (context == null) return
        safeSystemCall { memoryCache.remove(cKey) }
    }

    internal open fun snapshotMemoryCacheKeys(): Set<String> {
        if (context == null) return emptySet()
        return safeSystemCall { memoryCache.snapshot().keys.toSet() }.getOrNull().orEmpty()
    }

    internal open fun evictAllMemoryCache() {
        if (context == null) return
        safeSystemCall { memoryCache.evictAll() }
    }

    internal open fun trimMemoryCacheHalf() {
        if (context == null) return
        safeSystemCall { memoryCache.trimToSize(maxCacheBytes / 2) }
    }

    private fun getMemoryCache(cKey: String): ImageBitmap? {
        if (!hasCacheBacking) return null
        return readFromMemoryCache(cKey)
    }

    private fun putMemoryCache(cKey: String, bitmap: ImageBitmap) {
        if (!hasCacheBacking) return
        writeToMemoryCache(cKey, bitmap)
        knownCacheKeys.add(cKey)
    }

    private suspend fun deduplicatedLoad(
        cKey: String,
        block: suspend (startEpoch: Int) -> ImageBitmap?,
    ): ImageBitmap? {
        getMemoryCache(cKey)?.let { return it }
        val startEpoch = _cacheEpoch.value
        var created: Deferred<ImageBitmap?>? = null
        val newDeferred = loaderScope.async(start = CoroutineStart.LAZY) {
            try {
                block(startEpoch)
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
        if (!hasCacheBacking) return null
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
        if (!hasCacheBacking) return null
        val targetSizePx = normalizeIconSizePx(sizePx)
        return getMemoryCache(shortcutCacheKey(packageName, shortcutId, userSerial, iconPackPackage, targetSizePx))
    }

    internal open suspend fun resolveAndRasterizeAppIconForLoad(
        key: ComponentKey,
        iconPackPackage: String?,
        targetSizePx: Int,
        overrideSpec: IconOverrideSpec?,
    ): LoadedIconBitmap? {
        val overrideImagePath = overrideSpec?.customImagePath?.takeIf { it.isNotBlank() }
        if (overrideImagePath != null) {
            val customRaw = loadCustomImageFile(overrideImagePath, targetSizePx)
            if (customRaw != null) {
                safeSystemCall { customRaw.prepareToDraw() }
                return LoadedIconBitmap(
                    imageBitmap = customRaw.asImageBitmap(),
                    rawBitmap = customRaw,
                    shouldCache = true,
                )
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
            loadIconPackDrawableDirectFirst(iconPackPackage, key)
        } else {
            null
        })?.takeUnless(::isDegenerateDrawable)

        val resolved = if (customDrawable != null) {
            ResolvedIconDrawable(
                drawable = customDrawable,
                fromIconPack = true,
                isFallbackDefault = false,
            )
        } else {
            resolveSystemDrawable(key, targetSizePx) ?: return null
        }
        val rawBitmap = rasterizeDrawable(
            drawable = resolved.drawable,
            sizePx = targetSizePx,
            fromIconPack = resolved.fromIconPack,
        )
        safeSystemCall { rawBitmap.prepareToDraw() }
        return LoadedIconBitmap(
            imageBitmap = rawBitmap.asImageBitmap(),
            rawBitmap = rawBitmap,
            shouldCache = shouldCacheResolvedIcon(resolved.isFallbackDefault),
        )
    }

    open suspend fun loadAppIcon(
        key: ComponentKey,
        iconPackPackage: String? = null,
        sizePx: Int = DEFAULT_ICON_SIZE_PX,
        overrideSpec: IconOverrideSpec? = null,
    ): ImageBitmap? {
        if (!hasCacheBacking) return null
        val targetSizePx = normalizeIconSizePx(sizePx)
        val cKey = cacheKey(key, iconPackPackage, overrideSpec, targetSizePx)
        getMemoryCache(cKey)?.let { return it }

        return deduplicatedLoad(cKey) { startEpoch ->
            getMemoryCache(cKey)?.let { return@deduplicatedLoad it }

            loadFromDisk(cKey)?.let { diskBitmap ->
                if (_cacheEpoch.value == startEpoch) {
                    putMemoryCache(cKey, diskBitmap)
                }
                return@deduplicatedLoad diskBitmap
            }

            val loaded = resolveAndRasterizeAppIconForLoad(
                key = key,
                iconPackPackage = iconPackPackage,
                targetSizePx = targetSizePx,
                overrideSpec = overrideSpec,
            ) ?: return@deduplicatedLoad null

            if (loaded.shouldCache && _cacheEpoch.value == startEpoch) {
                putMemoryCache(cKey, loaded.imageBitmap)
                if (loaded.rawBitmap != null) {
                    enqueueSaveToDisk(cKey, loaded.rawBitmap)
                }
            }
            loaded.imageBitmap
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

        return deduplicatedLoad(cKey) { startEpoch ->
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
            if (_cacheEpoch.value == startEpoch) {
                putMemoryCache(cKey, bitmap)
            }
            bitmap
        }
    }

    open suspend fun importCustomIconFromUri(
        uri: Uri,
        key: ComponentKey,
    ): String? = withContext(dispatchers?.io ?: kotlinx.coroutines.Dispatchers.IO) {
        val ctx = context ?: return@withContext null
        val importedPath = safeSystemCall {
            val stagingFile = File.createTempFile("custom_icon_", ".tmp", ctx.cacheDir)
            try {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(stagingFile).use { output ->
                        copyStreamWithByteCap(input, output, MAX_CUSTOM_ICON_BYTES)
                    }
                } ?: return@safeSystemCall null

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(stagingFile.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@safeSystemCall null

                val exifOrientation = runCatching {
                    android.media.ExifInterface(stagingFile.absolutePath).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, CUSTOM_ICON_TARGET_PX)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = BitmapFactory.decodeFile(stagingFile.absolutePath, opts)
                    ?: return@safeSystemCall null
                val oriented = applyExifOrientation(decoded, exifOrientation)
                val square = centerCropScaleSquare(oriented, CUSTOM_ICON_TARGET_PX)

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
            } finally {
                if (stagingFile.exists()) stagingFile.delete()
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

        return deduplicatedLoad(cKey) { startEpoch ->
            getMemoryCache(cKey)?.let { return@deduplicatedLoad it }

            loadFromDisk(cKey)?.let { diskBitmap ->
                if (_cacheEpoch.value == startEpoch) {
                    putMemoryCache(cKey, diskBitmap)
                }
                return@deduplicatedLoad diskBitmap
            }

            val shortcutDrawable = resolveShortcutDrawable(packageName, shortcutId, userSerial, targetSizePx)
            val resolved = if (shortcutDrawable != null) {
                ResolvedIconDrawable(
                    drawable = shortcutDrawable,
                    fromIconPack = false,
                    isFallbackDefault = false,
                )
            } else {
                resolveHostAppDrawable(packageName, userSerial, iconPackPackage, targetSizePx)
                    ?: return@deduplicatedLoad null
            }

            val rawBitmap = rasterizeDrawable(
                drawable = resolved.drawable,
                sizePx = targetSizePx,
                fromIconPack = resolved.fromIconPack,
            )
            safeSystemCall { rawBitmap.prepareToDraw() }
            val bitmap = rawBitmap.asImageBitmap()
            if (shouldCacheResolvedIcon(resolved.isFallbackDefault) && _cacheEpoch.value == startEpoch) {
                putMemoryCache(cKey, bitmap)
                enqueueSaveToDisk(cKey, rawBitmap)
            }
            bitmap
        }
    }

    private fun matchesPackageCacheKey(key: String, packageName: String): Boolean {
        val packageToken = "|$packageName/"
        val packToken = "|$packageName|"
        val overridePackToken = "|pack:$packageName/"
        val previewPackToken = "preview|$packageName/"
        return key.contains(packageToken) ||
            key.contains(packToken) ||
            key.contains(overridePackToken) ||
            key.startsWith(previewPackToken)
    }

    open fun evict(
        key: ComponentKey,
        iconPackPackage: String? = null,
        overrideSpec: IconOverrideSpec? = null,
    ) {
        _cacheEpoch.update { it + 1 }
        val compactToken = "|${key.asCompactKey()}"
        val keysToEvict = LinkedHashSet<String>().apply {
            addAll(
                buildEvictionKeysForComponent(
                    key = key,
                    iconPackPackage = iconPackPackage,
                    overrideSpec = overrideSpec,
                    isLowRamDevice = isLowRamDevice,
                ),
            )
            snapshotMemoryCacheKeys().forEach { if (it.contains(compactToken)) add(it) }
            knownCacheKeys.forEach { if (it.contains(compactToken)) add(it) }
            inFlightLoads.keys.forEach { if (it.contains(compactToken)) add(it) }
        }
        keysToEvict.forEach { k ->
            inFlightLoads.remove(k)
            removeFromMemoryCache(k)
            knownCacheKeys.remove(k)
        }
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
        val wasCachedPack = iconPackGateway?.evictPack(packageName) == true
        val wasActivePack = lastActiveIconPackPackage == packageName
        if (wasActivePack || wasCachedPack) {
            if (wasActivePack) {
                lastActiveIconPackPackage = null
            }
            invalidateAll()
            return
        }
        _cacheEpoch.update { it + 1 }
        val keysToEvict = LinkedHashSet<String>().apply {
            snapshotMemoryCacheKeys().forEach { key ->
                if (matchesPackageCacheKey(key, packageName)) {
                    add(key)
                }
            }
            knownCacheKeys.forEach { key ->
                if (matchesPackageCacheKey(key, packageName)) {
                    add(key)
                }
            }
            inFlightLoads.keys.forEach { key ->
                if (matchesPackageCacheKey(key, packageName)) {
                    add(key)
                }
            }
        }
        keysToEvict.forEach { k ->
            inFlightLoads.remove(k)
            removeFromMemoryCache(k)
            knownCacheKeys.remove(k)
        }
        if (context == null) {
            keysToEvict.forEach { deleteDiskFiles(it) }
            deleteDiskFilesForPackage(resolveDiskCacheDir(), packageName)
        } else {
            loaderScope.launch(diskPersistDispatcher) {
                keysToEvict.forEach { deleteDiskFiles(it) }
                deleteDiskFilesForPackage(resolveDiskCacheDir(), packageName)
            }
        }
    }

    open fun invalidateAll() {
        _cacheEpoch.update { it + 1 }
        inFlightLoads.clear()
        evictAllMemoryCache()
        knownCacheKeys.clear()
        userHandleCache.clear()
        iconPackGateway?.clearCache()
        if (context == null) {
            safeSystemCall { resolveDiskCacheDir()?.listFiles()?.forEach { it.delete() } }
        } else {
            loaderScope.launch(diskPersistDispatcher) {
                safeSystemCall { resolveDiskCacheDir()?.listFiles()?.forEach { it.delete() } }
            }
        }
    }

    open fun trimMemory(level: Int) {
        safeSystemCall {
            when (resolveTrimAction(level, isLowRamDevice)) {
                MemoryTrimAction.EVICT_ALL -> {
                    evictAllMemoryCache()
                    iconPackGateway?.clearCache()
                }
                MemoryTrimAction.TRIM_HALF -> {
                    trimMemoryCacheHalf()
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
            val handle = resolveUserHandleCached(userSerial)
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
    ): ResolvedIconDrawable? {
        if (packageName.isBlank()) return null
        val handle = resolveUserHandleCached(userSerial)
        val firstActivity = safeSystemCall {
            launcherApps?.getActivityList(packageName, handle)?.firstOrNull()
        }.getOrNull()

        if (firstActivity != null && !iconPackPackage.isNullOrBlank()) {
            val key = ComponentKey(
                packageName = firstActivity.componentName.packageName,
                activityClass = firstActivity.componentName.className,
                userSerial = userSerial,
            )
            val custom = loadIconPackDrawableDirectFirst(iconPackPackage, key)
            if (custom != null) {
                return ResolvedIconDrawable(
                    drawable = custom,
                    fromIconPack = true,
                    isFallbackDefault = false,
                )
            }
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
        )
        if (resolved != null) {
            return ResolvedIconDrawable(
                drawable = resolved,
                fromIconPack = false,
                isFallbackDefault = false,
            )
        }
        val defaultFallback = safeSystemCall { pm?.defaultActivityIcon }.getOrNull() ?: return null
        return ResolvedIconDrawable(
            drawable = defaultFallback,
            fromIconPack = false,
            isFallbackDefault = true,
        )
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
        if (drawable is AdaptiveIconDrawable) {
            if (drawable.background == null && drawable.foreground == null) {
                return true
            }
        }
        return false
    }

    private fun resolveSystemDrawable(
        key: ComponentKey,
        targetSizePx: Int,
    ): ResolvedIconDrawable? {
        val ctx = context ?: return null
        val requestDpi = requestDensityDpi(targetSizePx)
        val handle = resolveUserHandleCached(key.userSerial)
        val activities = safeSystemCall {
            launcherApps?.getActivityList(key.packageName, handle)
        }.getOrNull().orEmpty()
        val match = activities.firstOrNull {
            it.componentName.className == key.activityClass
        } ?: activities.firstOrNull()
        val pm = safeSystemCall { ctx.packageManager }.getOrNull()
        val component = ComponentName(key.packageName, key.activityClass)
        val resolvedComponent = match?.componentName ?: component

        val resolved = resolveFirstValid(
            { match?.getBadgedIcon(requestDpi)?.takeUnless(::isDegenerateDrawable) },
            { match?.getBadgedIcon(0)?.takeUnless(::isDegenerateDrawable) },
            { match?.getIcon(requestDpi)?.takeUnless(::isDegenerateDrawable) },
            { match?.getIcon(0)?.takeUnless(::isDegenerateDrawable) },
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
            { pm?.let { loadHighDensityApplicationDrawable(it, key.packageName, requestDpi) }?.takeUnless(::isDegenerateDrawable) },
            { pm?.getApplicationIcon(key.packageName)?.takeUnless(::isDegenerateDrawable) },
        )
        if (resolved != null) {
            return ResolvedIconDrawable(
                drawable = resolved,
                fromIconPack = false,
                isFallbackDefault = false,
            )
        }
        val defaultFallback = safeSystemCall { pm?.defaultActivityIcon }.getOrNull() ?: return null
        return ResolvedIconDrawable(
            drawable = defaultFallback,
            fromIconPack = false,
            isFallbackDefault = true,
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
        val isolated = safeSystemCall { drawable.mutate() }.getOrNull() ?: drawable
        safeSystemCall { isolated.isFilterBitmap = true }
        when {
            isolated is AdaptiveIconDrawable -> {
                // Draw AdaptiveIconDrawable layers directly with standard 18/72 (-25%) bleed so OEM circular
                // masks never clip Squircle/RoundedSquare corners and artwork renders at native 1:1 scale.
                val bounds = computeAdaptiveLayerBounds(safeSizePx)
                val bg = isolated.background
                val fg = isolated.foreground
                if (bg != null) {
                    safeSystemCall { bg.isFilterBitmap = true }
                    bg.setBounds(bounds[0], bounds[1], bounds[2], bounds[3])
                    safeSystemCall { bg.draw(canvas) }
                }
                if (fg != null) {
                    safeSystemCall { fg.isFilterBitmap = true }
                    fg.setBounds(bounds[0], bounds[1], bounds[2], bounds[3])
                    safeSystemCall { fg.draw(canvas) }
                }
            }
            fromIconPack -> {
                // Third-party icon pack drawables are already pre-masked artwork; draw full-bleed with transparency preserved.
                isolated.setBounds(0, 0, safeSizePx, safeSizePx)
                safeSystemCall { isolated.draw(canvas) }
            }
            else -> {
                // Preserve alpha on legacy, badged Work, and Shortcut drawables so Compose paints theme-aware surfaces.
                val iw = isolated.intrinsicWidth
                val ih = isolated.intrinsicHeight
                if (iw > 0 && ih > 0 && iw != ih) {
                    val scale = safeSizePx.toFloat() / maxOf(iw, ih).toFloat()
                    val dw = (iw * scale).roundToInt().coerceAtLeast(1)
                    val dh = (ih * scale).roundToInt().coerceAtLeast(1)
                    val dx = (safeSizePx - dw) / 2
                    val dy = (safeSizePx - dh) / 2
                    isolated.setBounds(dx, dy, dx + dw, dy + dh)
                } else {
                    isolated.setBounds(0, 0, safeSizePx, safeSizePx)
                }
                safeSystemCall { isolated.draw(canvas) }
            }
        }
        return bitmap
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val transform = WallpaperGateway.resolveExifTransform(orientation)
        if (transform.isIdentity) return source
        val matrix = Matrix().apply {
            if (transform.rotationDegrees != 0f) {
                postRotate(transform.rotationDegrees)
            }
            if (transform.flipHorizontal) {
                postScale(-1f, 1f)
            }
        }
        return try {
            val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (rotated !== source) {
                source.recycle()
            }
            rotated
        } catch (_: Throwable) {
            source
        }
    }

    internal fun resolveValidatedCustomIconFile(path: String): File? {
        val allowedDir = customIconsDirOverrideForTest
            ?: context?.let { File(it.filesDir, CUSTOM_ICONS_DIR) }
            ?: return null
        val file = File(path)
        if (!isCanonicalChildOfDir(file, allowedDir)) return null
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return file
    }

    internal fun loadCustomImageFile(path: String, sizePx: Int): Bitmap? {
        val file = resolveValidatedCustomIconFile(path) ?: return null
        return safeSystemCall {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@safeSystemCall null
            val exifOrientation = runCatching {
                android.media.ExifInterface(file.absolutePath).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, sizePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@safeSystemCall null
            val oriented = applyExifOrientation(decoded, exifOrientation)
            centerCropScaleSquare(oriented, sizePx)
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
        val dir = resolveDiskCacheDir() ?: return
        val hash = hashCacheKey(cKey)
        val stem = buildDiskFileStem(cKey, hash)
        safeSystemCall { File(dir, "$stem.png").delete() }
        safeSystemCall { File(dir, "$stem.webp").delete() }
        if (stem != hash) {
            safeSystemCall { File(dir, "$hash.png").delete() }
            safeSystemCall { File(dir, "$hash.webp").delete() }
        }
    }

    internal fun hashCacheKey(rawKey: String): String {
        val rawBytes = rawKey.toByteArray(Charsets.UTF_8)
        for (algo in listOf("MD5", "SHA-256")) {
            val hashed = safeSystemCall {
                val md = MessageDigest.getInstance(algo)
                val bytes = md.digest(rawBytes)
                val len = minOf(bytes.size, 16)
                val hex = CharArray(len * 2)
                for (i in 0 until len) {
                    val v = bytes[i].toInt() and 0xFF
                    hex[i * 2] = HEX_CHARS[v ushr 4]
                    hex[i * 2 + 1] = HEX_CHARS[v and 0x0F]
                }
                String(hex)
            }.getOrNull()
            if (hashed != null) return hashed
        }
        return rawKey.replace(Regex("[^a-zA-Z0-9_.-]"), "_").take(64)
    }

    private fun getDiskFile(dir: File, stem: String, extension: String = "webp"): File {
        return File(dir, "$stem.$extension")
    }

    private fun loadFromDisk(cKey: String): ImageBitmap? {
        val dir = resolveDiskCacheDir() ?: return null
        val hash = hashCacheKey(cKey)
        val stem = buildDiskFileStem(cKey, hash)
        val candidates = if (stem != hash) {
            listOf(
                getDiskFile(dir, stem, "png"),
                getDiskFile(dir, hash, "png"),
                getDiskFile(dir, stem, "webp"),
                getDiskFile(dir, hash, "webp"),
            )
        } else {
            listOf(
                getDiskFile(dir, hash, "png"),
                getDiskFile(dir, hash, "webp"),
            )
        }
        val targetFile = candidates.firstOrNull { it.exists() && it.length() > 0L } ?: return null

        return safeSystemCall {
            val raw = BitmapFactory.decodeFile(targetFile.absolutePath) ?: return@safeSystemCall null
            // Amortized LRU touch (only once per 24h) prevents frequently used Dock/Page-1 icons from FIFO eviction.
            touchDiskFileIfStale(targetFile)
            raw.prepareToDraw()
            raw.asImageBitmap()
        }.getOrNull()
    }

    private fun saveToDisk(cKey: String, bitmap: Bitmap) {
        val dir = resolveDiskCacheDir() ?: return
        val hash = hashCacheKey(cKey)
        val stem = buildDiskFileStem(cKey, hash)
        val file = getDiskFile(dir, stem, "png")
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
                    val staleStemWebp = getDiskFile(dir, stem, "webp")
                    if (staleStemWebp.exists()) {
                        staleStemWebp.delete()
                    }
                    if (stem != hash) {
                        val legacyPng = getDiskFile(dir, hash, "png")
                        if (legacyPng.exists()) legacyPng.delete()
                        val legacyWebp = getDiskFile(dir, hash, "webp")
                        if (legacyWebp.exists()) legacyWebp.delete()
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
