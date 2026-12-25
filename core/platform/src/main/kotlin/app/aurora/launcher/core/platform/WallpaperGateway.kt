package app.aurora.launcher.core.platform

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import app.aurora.launcher.core.common.AuroraDispatchers
import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.common.safeSystemCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

data class HardwareEnvironmentSignals(
    val sdkInt: Int,
    val isLowRamDevice: Boolean,
    val isPowerSaveMode: Boolean,
    val isLiveWallpaperActive: Boolean,
    val systemReduceMotionEnabled: Boolean,
)

data class CustomWallpaperImportResult(
    val path: String,
    val isLightBackdrop: Boolean,
)

data class SystemWallpaperPreviewInfo(
    val isLiveWallpaper: Boolean = false,
    val liveWallpaperLabel: String? = null,
    val primaryColorArgb: Int? = null,
    val secondaryColorArgb: Int? = null,
    val tertiaryColorArgb: Int? = null,
    val isLight: Boolean? = null,
)

data class ExifTransform(
    val rotationDegrees: Float,
    val flipHorizontal: Boolean = false,
) {
    val isIdentity: Boolean
        get() = rotationDegrees == 0f && !flipHorizontal
}

open class WallpaperGateway(
    private val context: Context? = null,
    private val dispatchers: AuroraDispatchers? = null,
) {
    companion object {
        private const val MAX_SOURCE_BYTES = 20L * 1024L * 1024L
        private const val MAX_DECODE_DIMENSION = 2560
        private const val MAX_DECODE_DIMENSION_LOW_RAM = 2048
        private const val LOW_RAM_TOTAL_MEM_THRESHOLD_BYTES = 3L * 1024L * 1024L * 1024L
        private const val CUSTOM_WALLPAPER_PREFIX = "wallpaper_custom_"
        internal const val LIGHT_LUMINANCE_THRESHOLD = 0.22

        internal fun resolveMaxDecodeDimension(
            isLowRamDevice: Boolean,
            totalMemBytes: Long?,
        ): Int = if (
            isLowRamDevice ||
            (totalMemBytes != null && totalMemBytes in 1L..LOW_RAM_TOTAL_MEM_THRESHOLD_BYTES)
        ) {
            MAX_DECODE_DIMENSION_LOW_RAM
        } else {
            MAX_DECODE_DIMENSION
        }

        private const val EXIF_ORIENTATION_NORMAL = 1
        private const val EXIF_ORIENTATION_FLIP_HORIZONTAL = 2
        private const val EXIF_ORIENTATION_ROTATE_180 = 3
        private const val EXIF_ORIENTATION_FLIP_VERTICAL = 4
        private const val EXIF_ORIENTATION_TRANSPOSE = 5
        private const val EXIF_ORIENTATION_ROTATE_90 = 6
        private const val EXIF_ORIENTATION_TRANSVERSE = 7
        private const val EXIF_ORIENTATION_ROTATE_270 = 8

        /**
         * Maps an EXIF orientation tag to the sequential transform (rotate first, then optional horizontal flip).
         */
        fun resolveExifTransform(orientation: Int): ExifTransform = when (orientation) {
            EXIF_ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(0f, flipHorizontal = true)
            EXIF_ORIENTATION_ROTATE_180 -> ExifTransform(180f, flipHorizontal = false)
            EXIF_ORIENTATION_FLIP_VERTICAL -> ExifTransform(180f, flipHorizontal = true)
            EXIF_ORIENTATION_TRANSPOSE -> ExifTransform(90f, flipHorizontal = true)
            EXIF_ORIENTATION_ROTATE_90 -> ExifTransform(90f, flipHorizontal = false)
            EXIF_ORIENTATION_TRANSVERSE -> ExifTransform(270f, flipHorizontal = true)
            EXIF_ORIENTATION_ROTATE_270 -> ExifTransform(270f, flipHorizontal = false)
            else -> ExifTransform(0f, flipHorizontal = false)
        }

        /**
         * Computes WCAG 2.1 relative luminance (0.0 black .. 1.0 white) from an ARGB int without Android framework calls.
         */
        fun computeRelativeLuminance(argb: Int): Double {
            fun linearize(channel8: Int): Double {
                val s = channel8 / 255.0
                return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
            }
            val r = linearize((argb ushr 16) and 0xFF)
            val g = linearize((argb ushr 8) and 0xFF)
            val b = linearize(argb and 0xFF)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        /**
         * Evaluates whether combined top (status bar) and bottom (navigation bar) band luminance warrants dark system icons.
         */
        fun isLightFromBandLuminance(topBandLuminance: Double, bottomBandLuminance: Double): Boolean {
            val weighted = topBandLuminance * 0.70 + bottomBandLuminance * 0.30
            return weighted >= LIGHT_LUMINANCE_THRESHOLD
        }

        internal fun buildSystemWallpaperPreviewInfo(
            isLiveWallpaper: Boolean,
            liveWallpaperLabel: String?,
            primaryColorArgb: Int?,
            secondaryColorArgb: Int?,
            tertiaryColorArgb: Int?,
            isLight: Boolean? = null,
        ): SystemWallpaperPreviewInfo = SystemWallpaperPreviewInfo(
            isLiveWallpaper = isLiveWallpaper,
            liveWallpaperLabel = liveWallpaperLabel?.trim()?.takeIf { it.isNotEmpty() },
            primaryColorArgb = primaryColorArgb,
            secondaryColorArgb = secondaryColorArgb,
            tertiaryColorArgb = tertiaryColorArgb,
            isLight = isLight,
        )
    }

    open fun readEnvironmentSignals(): HardwareEnvironmentSignals {
        val ctx = context ?: return HardwareEnvironmentSignals(
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = false,
            isPowerSaveMode = false,
            isLiveWallpaperActive = false,
            systemReduceMotionEnabled = false,
        )
        val am = ctx.getSystemService(ActivityManager::class.java)
        val pm = ctx.getSystemService(PowerManager::class.java)
        val wm = safeSystemCall { WallpaperManager.getInstance(ctx) }.getOrNull()

        val isLowRam = am?.isLowRamDevice == true
        val isPowerSave = pm?.isPowerSaveMode == true
        val isLiveWallpaper = safeSystemCall { wm?.wallpaperInfo != null }.getOrNull() ?: false
        val animatorScale = safeSystemCall {
            Settings.Global.getFloat(
                ctx.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrNull() ?: 1f

        return HardwareEnvironmentSignals(
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = isLowRam,
            isPowerSaveMode = isPowerSave,
            isLiveWallpaperActive = isLiveWallpaper,
            systemReduceMotionEnabled = animatorScale <= 0.01f,
        )
    }

    open suspend fun importCustomWallpaperFromUri(uri: Uri): SystemResult<CustomWallpaperImportResult> =
        withContext(dispatchers?.io ?: Dispatchers.IO) {
            val ctx = context ?: return@withContext SystemResult.Failure("No context")
            safeSystemCall {
                val tempFile = File.createTempFile("wallpaper_staging_", ".tmp", ctx.cacheDir)
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var copied = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                copied += read
                                require(copied <= MAX_SOURCE_BYTES) {
                                    "Selected image exceeds 20 MB limit"
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    } ?: throw IllegalArgumentException("Unable to read selected image")

                    val am = ctx.getSystemService(ActivityManager::class.java)
                    val totalMemBytes = safeSystemCall {
                        val memInfo = ActivityManager.MemoryInfo()
                        am?.getMemoryInfo(memInfo)
                        memInfo.totalMem.takeIf { it > 0L }
                    }.getOrNull()
                    val maxDecodeDim = resolveMaxDecodeDimension(
                        isLowRamDevice = am?.isLowRamDevice == true,
                        totalMemBytes = totalMemBytes,
                    )
                    val oriented = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        decodeOrientedWallpaperApi28(tempFile, maxDecodeDim)
                    } else {
                        decodeOrientedWallpaperLegacy(tempFile, maxDecodeDim)
                    }
                    val isLightBackdrop: Boolean
                    val targetName = "${CUSTOM_WALLPAPER_PREFIX}${System.currentTimeMillis()}.jpg"
                    val destination = File(ctx.filesDir, targetName)
                    try {
                        isLightBackdrop = sampleBitmapIsLight(oriented)
                        FileOutputStream(destination).use { out ->
                            val compressed = oriented.compress(Bitmap.CompressFormat.JPEG, 90, out)
                            require(compressed) { "Failed to save wallpaper image" }
                        }
                    } catch (t: Throwable) {
                        destination.delete()
                        throw t
                    } finally {
                        if (!oriented.isRecycled) {
                            oriented.recycle()
                        }
                    }

                    // Remove older custom wallpaper files only after the new file has been written cleanly.
                    ctx.filesDir.listFiles()
                        ?.filter { it.name.startsWith(CUSTOM_WALLPAPER_PREFIX) && it.name != targetName }
                        ?.forEach { it.delete() }

                    CustomWallpaperImportResult(
                        path = destination.absolutePath,
                        isLightBackdrop = isLightBackdrop,
                    )
                } finally {
                    tempFile.delete()
                }
            }
        }

    open suspend fun copyCustomWallpaperFromUri(uri: Uri): SystemResult<String> =
        when (val result = importCustomWallpaperFromUri(uri)) {
            is SystemResult.Success -> SystemResult.Success(result.data.path)
            is SystemResult.Failure -> result
        }

    open fun filesDirOrNull(): File? = context?.filesDir

    open fun deleteCustomWallpapers() {
        val ctx = context ?: return
        safeSystemCall {
            ctx.filesDir.listFiles()
                ?.filter { it.name.startsWith(CUSTOM_WALLPAPER_PREFIX) }
                ?.forEach { it.delete() }
        }
    }

    open fun isCustomWallpaperPresent(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return safeSystemCall {
            val file = File(path)
            file.isFile && file.length() > 0L
        }.getOrNull() ?: false
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeOrientedWallpaperApi28(file: File, maxDecodeDim: Int): Bitmap {
        val source = ImageDecoder.createSource(file)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val rawW = info.size.width
            val rawH = info.size.height
            require(rawW > 0 && rawH > 0) { "Unsupported image format" }
            val maxSide = max(rawW, rawH)
            if (maxSide > maxDecodeDim) {
                val scale = maxDecodeDim.toFloat() / maxSide.toFloat()
                decoder.setTargetSize(
                    (rawW * scale).roundToInt().coerceAtLeast(1),
                    (rawH * scale).roundToInt().coerceAtLeast(1),
                )
            }
            // Software allocator is required for luminance pixel sampling and JPEG compression.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
        }
    }

    private fun decodeOrientedWallpaperLegacy(file: File, maxDecodeDim: Int): Bitmap {
        val exifOrientation = readLegacyExifOrientation(file.absolutePath)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            "Unsupported image format"
        }

        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDecodeDim) {
            sampleSize *= 2
        }

        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            },
        ) ?: throw IllegalArgumentException("Failed to decode wallpaper image")
        return applyExifOrientation(decoded, exifOrientation)
    }

    @SuppressLint("ExifInterface")
    private fun readLegacyExifOrientation(path: String): Int = runCatching {
        android.media.ExifInterface(path).getAttributeInt(
            android.media.ExifInterface.TAG_ORIENTATION,
            EXIF_ORIENTATION_NORMAL,
        )
    }.getOrDefault(EXIF_ORIENTATION_NORMAL)

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun resolveIsLightFromColors(colors: WallpaperColors?): Boolean? {
        if (colors == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        } else {
            computeRelativeLuminance(colors.primaryColor.toArgb()) >= LIGHT_LUMINANCE_THRESHOLD
        }
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun buildPreviewFromColorsApi27(
        ctx: Context,
        wm: WallpaperManager,
        colors: WallpaperColors?,
    ): SystemWallpaperPreviewInfo {
        val wallpaperInfo = safeSystemCall { wm.wallpaperInfo }.getOrNull()
        val isLive = wallpaperInfo != null
        val liveLabel = if (wallpaperInfo != null) {
            safeSystemCall {
                wallpaperInfo.loadLabel(ctx.packageManager)?.toString()
            }.getOrNull()
        } else {
            null
        }
        val primaryArgb = safeSystemCall { colors?.primaryColor?.toArgb() }.getOrNull()
        val secondaryArgb = safeSystemCall { colors?.secondaryColor?.toArgb() }.getOrNull()
        val tertiaryArgb = safeSystemCall { colors?.tertiaryColor?.toArgb() }.getOrNull()
        val isLight = safeSystemCall { resolveIsLightFromColors(colors) }.getOrNull()
        return buildSystemWallpaperPreviewInfo(
            isLiveWallpaper = isLive,
            liveWallpaperLabel = liveLabel,
            primaryColorArgb = primaryArgb,
            secondaryColorArgb = secondaryArgb,
            tertiaryColorArgb = tertiaryArgb,
            isLight = isLight,
        )
    }

    open fun readSystemWallpaperIsLight(): Boolean? {
        val ctx = context ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        return safeSystemCall {
            val wm = WallpaperManager.getInstance(ctx)
            val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            resolveIsLightFromColors(colors)
        }.getOrNull()
    }

    open fun readSystemWallpaperPreviewInfo(): SystemWallpaperPreviewInfo {
        val ctx = context ?: return SystemWallpaperPreviewInfo()
        val wm = safeSystemCall { WallpaperManager.getInstance(ctx) }.getOrNull()
            ?: return SystemWallpaperPreviewInfo()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val colors = safeSystemCall { wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
            return buildPreviewFromColorsApi27(ctx, wm, colors)
        }
        val wallpaperInfo = safeSystemCall { wm.wallpaperInfo }.getOrNull()
        val isLive = wallpaperInfo != null
        val liveLabel = if (wallpaperInfo != null) {
            safeSystemCall {
                wallpaperInfo.loadLabel(ctx.packageManager)?.toString()
            }.getOrNull()
        } else {
            null
        }
        return buildSystemWallpaperPreviewInfo(
            isLiveWallpaper = isLive,
            liveWallpaperLabel = liveLabel,
            primaryColorArgb = null,
            secondaryColorArgb = null,
            tertiaryColorArgb = null,
            isLight = null,
        )
    }

    open fun observeSystemWallpaperColors(
        onChanged: (SystemWallpaperPreviewInfo, Boolean?) -> Unit,
    ): AutoCloseable {
        val ctx = context ?: return AutoCloseable { }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return AutoCloseable { }
        }
        return observeSystemWallpaperColorsApi27(ctx, onChanged)
    }

    internal fun handleWallpaperColorsChangedAsync(
        scope: CoroutineScope,
        readPreview: () -> SystemWallpaperPreviewInfo,
        onChanged: (SystemWallpaperPreviewInfo, Boolean?) -> Unit,
    ): Job = scope.launch {
        val preview = readPreview()
        onChanged(preview, preview.isLight)
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun observeSystemWallpaperColorsApi27(
        ctx: Context,
        onChanged: (SystemWallpaperPreviewInfo, Boolean?) -> Unit,
    ): AutoCloseable {
        val observerScope = CoroutineScope(SupervisorJob() + (dispatchers?.io ?: Dispatchers.IO))
        val closed = AtomicBoolean(false)
        val registeredRef = AtomicReference<Pair<WallpaperManager, WallpaperManager.OnColorsChangedListener>?>(null)
        observerScope.launch {
            if (closed.get()) return@launch
            val wm = safeSystemCall { WallpaperManager.getInstance(ctx) }.getOrNull() ?: return@launch
            val handler = safeSystemCall { Handler(Looper.getMainLooper()) }.getOrNull() ?: return@launch
            val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
                if (closed.get() || (which and WallpaperManager.FLAG_SYSTEM) == 0) return@OnColorsChangedListener
                handleWallpaperColorsChangedAsync(
                    scope = observerScope,
                    readPreview = { buildPreviewFromColorsApi27(ctx, wm, colors) },
                    onChanged = onChanged,
                )
            }
            if (closed.get()) return@launch
            val registered = safeSystemCall {
                wm.addOnColorsChangedListener(listener, handler)
                true
            }.getOrNull() ?: false
            if (!registered) return@launch
            registeredRef.set(wm to listener)
            if (closed.get()) {
                registeredRef.getAndSet(null)?.let { (mgr, lst) ->
                    safeSystemCall { mgr.removeOnColorsChangedListener(lst) }
                }
            }
        }
        return AutoCloseable {
            if (closed.compareAndSet(false, true)) {
                registeredRef.getAndSet(null)?.let { (mgr, lst) ->
                    safeSystemCall { mgr.removeOnColorsChangedListener(lst) }
                }
                observerScope.cancel()
            }
        }
    }

    open fun createSystemWallpaperPickerIntent(): Intent = Intent(Intent.ACTION_SET_WALLPAPER)

    open fun createSystemWallpaperChooserIntent(chooserTitle: String): Intent {
        val target = Intent(Intent.ACTION_SET_WALLPAPER)
        return Intent.createChooser(target, chooserTitle.takeIf { it.isNotBlank() })
    }

    open fun createLiveWallpaperChooserIntent(): Intent {
        val liveIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
        val ctx = context ?: return liveIntent
        val canResolveLive = safeSystemCall {
            val pm = ctx.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    liveIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                ) != null
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(liveIntent, PackageManager.MATCH_DEFAULT_ONLY) != null
            }
        }.getOrNull() ?: false
        return if (canResolveLive) {
            liveIntent
        } else {
            Intent(Intent.ACTION_SET_WALLPAPER)
        }
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val transform = resolveExifTransform(orientation)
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

    private fun sampleBitmapIsLight(bitmap: Bitmap): Boolean {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return false
        val bandHeight = max(1, (height * 0.16f).toInt())
        val stepX = max(1, width / 16)
        val stepY = max(1, bandHeight / 8)

        fun avgBandLuminance(startY: Int, endYExclusive: Int): Double {
            var sum = 0.0
            var count = 0
            var y = startY
            while (y < endYExclusive) {
                var x = 0
                while (x < width) {
                    sum += computeRelativeLuminance(bitmap.getPixel(x, y))
                    count++
                    x += stepX
                }
                y += stepY
            }
            return if (count > 0) sum / count else 0.0
        }

        val topLum = avgBandLuminance(0, bandHeight)
        val bottomLum = avgBandLuminance((height - bandHeight).coerceAtLeast(0), height)
        return isLightFromBandLuminance(topLum, bottomLum)
    }
}
