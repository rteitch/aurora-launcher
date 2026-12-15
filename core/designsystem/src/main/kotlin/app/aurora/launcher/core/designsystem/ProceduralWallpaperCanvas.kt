package app.aurora.launcher.core.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.PaintFlagsDrawFilter
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.launcher.core.model.WallpaperStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val MAX_DIM_ALPHA = 0.55f
private const val PREVIEW_CACHE_THRESHOLD_PX = 600
internal const val PARALLAX_BACK_MAX_DP = 18f
internal const val PARALLAX_MID_MAX_DP = 38f
internal const val PARALLAX_FOREGROUND_MAX_DP = 56f
internal const val TILT_BACK_MAX_DP = 3f
internal const val TILT_MID_MAX_DP = 6f
internal const val TILT_FOREGROUND_MAX_DP = 10f
internal const val CUSTOM_IMAGE_PARALLAX_SCALE = 1.08f
private const val CUSTOM_IMAGE_MAX_TX_RATIO = (CUSTOM_IMAGE_PARALLAX_SCALE - 1f) * 0.475f

/**
 * Multi-plane horizontal parallax pixel shifts for Aurora procedural wallpaper layers
 * and overscan-protected custom photos.
 */
data class ParallaxOffsets(
    val backPx: Float,
    val midPx: Float,
    val foregroundPx: Float,
    val customImageTranslationPx: Float,
    val customImageScale: Float,
    val overscanPx: Float,
) {
    companion object {
        val Zero = ParallaxOffsets(
            backPx = 0f,
            midPx = 0f,
            foregroundPx = 0f,
            customImageTranslationPx = 0f,
            customImageScale = 1f,
            overscanPx = 0f,
        )
    }
}

/**
 * Computes clamped multi-plane parallax pixel shifts for [fraction] in `-1f..1f`
 * across a viewport of [widthPx] pixels.
 */
fun computeParallaxOffsets(
    fraction: Float,
    widthPx: Float,
    density: Float = 1f,
): ParallaxOffsets {
    if (!fraction.isFinite() || !widthPx.isFinite() || widthPx <= 0f || !density.isFinite() || density <= 0f) {
        return ParallaxOffsets.Zero
    }
    val clamped = fraction.coerceIn(-1f, 1f)
    if (clamped == 0f) {
        return ParallaxOffsets.Zero
    }
    // Cap dp shifts against viewport width so compact preview cards stay proportional.
    val backMax = minOf(PARALLAX_BACK_MAX_DP * density, widthPx * 0.06f)
    val midMax = minOf(PARALLAX_MID_MAX_DP * density, widthPx * 0.12f)
    val fgMax = minOf(PARALLAX_FOREGROUND_MAX_DP * density, widthPx * 0.17f)

    val direction = -clamped
    val backPx = direction * backMax
    val midPx = direction * midMax
    val foregroundPx = direction * fgMax
    val overscanPx = fgMax + 4f * density
    val customImageTranslationPx = direction * (widthPx * CUSTOM_IMAGE_MAX_TX_RATIO)

    return ParallaxOffsets(
        backPx = backPx,
        midPx = midPx,
        foregroundPx = foregroundPx,
        customImageTranslationPx = customImageTranslationPx,
        customImageScale = CUSTOM_IMAGE_PARALLAX_SCALE,
        overscanPx = overscanPx,
    )
}

/**
 * Combined 2D multi-plane depth offsets uniting horizontal page-swipe parallax
 * with subtle device-tilt depth shifts across back, mid, and foreground planes,
 * plus 2D overscan-clamped translation for custom photo wallpapers.
 */
data class DepthPlaneOffsets(
    val backX: Float,
    val backY: Float,
    val midX: Float,
    val midY: Float,
    val foregroundX: Float,
    val foregroundY: Float,
    val customImageTranslationX: Float,
    val customImageTranslationY: Float,
    val customImageScale: Float,
    val overscanX: Float,
    val overscanY: Float,
) {
    companion object {
        val Zero = DepthPlaneOffsets(
            backX = 0f,
            backY = 0f,
            midX = 0f,
            midY = 0f,
            foregroundX = 0f,
            foregroundY = 0f,
            customImageTranslationX = 0f,
            customImageTranslationY = 0f,
            customImageScale = 1f,
            overscanX = 0f,
            overscanY = 0f,
        )
    }
}

/**
 * Computes clamped 2D multi-plane depth shifts combining horizontal [parallaxFraction]
 * and device [tiltX]/[tiltY] in `-1f..1f`. Returns [DepthPlaneOffsets.Zero] when
 * [depthEffectEnabled] is false or inputs produce zero motion.
 */
fun computeDepthPlaneOffsets(
    parallaxFraction: Float,
    tiltX: Float,
    tiltY: Float,
    widthPx: Float,
    heightPx: Float,
    density: Float = 1f,
    depthEffectEnabled: Boolean = true,
): DepthPlaneOffsets {
    if (!depthEffectEnabled ||
        !widthPx.isFinite() || widthPx <= 0f ||
        !heightPx.isFinite() || heightPx <= 0f ||
        !density.isFinite() || density <= 0f
    ) {
        return DepthPlaneOffsets.Zero
    }
    val safeParallax = if (parallaxFraction.isFinite()) parallaxFraction.coerceIn(-1f, 1f) else 0f
    val safeTiltX = if (tiltX.isFinite()) tiltX.coerceIn(-1f, 1f) else 0f
    val safeTiltY = if (tiltY.isFinite()) tiltY.coerceIn(-1f, 1f) else 0f
    if (safeParallax == 0f && safeTiltX == 0f && safeTiltY == 0f) {
        return DepthPlaneOffsets.Zero
    }

    val swipe = computeParallaxOffsets(
        fraction = safeParallax,
        widthPx = widthPx,
        density = density,
    )

    val minDim = minOf(widthPx, heightPx)
    val tiltBackMax = minOf(TILT_BACK_MAX_DP * density, minDim * 0.02f)
    val tiltMidMax = minOf(TILT_MID_MAX_DP * density, minDim * 0.04f)
    val tiltFgMax = minOf(TILT_FOREGROUND_MAX_DP * density, minDim * 0.065f)

    val tiltBackX = -safeTiltX * tiltBackMax
    val tiltBackY = -safeTiltY * tiltBackMax
    val tiltMidX = -safeTiltX * tiltMidMax
    val tiltMidY = -safeTiltY * tiltMidMax
    val tiltFgX = -safeTiltX * tiltFgMax
    val tiltFgY = -safeTiltY * tiltFgMax

    val backX = swipe.backPx + tiltBackX
    val midX = swipe.midPx + tiltMidX
    val foregroundX = swipe.foregroundPx + tiltFgX

    val overscanX = if (safeParallax != 0f || safeTiltX != 0f) {
        maxOf(swipe.overscanPx, abs(swipe.foregroundPx) + abs(tiltFgX) + 4f * density)
    } else {
        0f
    }
    val overscanY = if (safeTiltY != 0f) {
        abs(tiltFgY) + 4f * density
    } else {
        0f
    }

    val maxCustomTx = widthPx * CUSTOM_IMAGE_MAX_TX_RATIO
    val maxCustomTy = heightPx * CUSTOM_IMAGE_MAX_TX_RATIO
    val customTiltX = -safeTiltX * minOf(tiltFgMax, maxCustomTx * 0.45f)
    val customTiltY = -safeTiltY * minOf(tiltFgMax, maxCustomTy * 0.45f)
    val customTx = (swipe.customImageTranslationPx + customTiltX).coerceIn(-maxCustomTx, maxCustomTx)
    val customTy = customTiltY.coerceIn(-maxCustomTy, maxCustomTy)

    return DepthPlaneOffsets(
        backX = backX,
        backY = tiltBackY,
        midX = midX,
        midY = tiltMidY,
        foregroundX = foregroundX,
        foregroundY = tiltFgY,
        customImageTranslationX = customTx,
        customImageTranslationY = customTy,
        customImageScale = CUSTOM_IMAGE_PARALLAX_SCALE,
        overscanX = overscanX,
        overscanY = overscanY,
    )
}

private data class CachedWallpaperEntry(
    val cacheKey: String,
    val bitmap: ImageBitmap,
)

private sealed interface CustomWallpaperLoadState {
    data object Loading : CustomWallpaperLoadState
    data class Ready(val bitmap: ImageBitmap) : CustomWallpaperLoadState
    data object Missing : CustomWallpaperLoadState
}

private object WallpaperBitmapCache {
    private val lock = Any()
    private var mainEntry: CachedWallpaperEntry? = null
    private var previewEntry: CachedWallpaperEntry? = null

    fun get(path: String, maxDimension: Int): ImageBitmap? = synchronized(lock) {
        val key = "$path@$maxDimension"
        if (maxDimension <= PREVIEW_CACHE_THRESHOLD_PX) {
            previewEntry?.takeIf { it.cacheKey == key }?.bitmap
        } else {
            mainEntry?.takeIf { it.cacheKey == key }?.bitmap
        }
    }

    fun put(path: String, maxDimension: Int, bitmap: ImageBitmap) = synchronized(lock) {
        val key = "$path@$maxDimension"
        val entry = CachedWallpaperEntry(key, bitmap)
        if (maxDimension <= PREVIEW_CACHE_THRESHOLD_PX) {
            previewEntry = entry
        } else {
            mainEntry = entry
        }
    }

    fun clear() = synchronized(lock) {
        mainEntry = null
        previewEntry = null
    }
}

private enum class WallpaperRenderLayer {
    ALL,
    BACK_PLANE,
    FOREGROUND_PLANE,
}

private data class CachedWallpaperPlanes(
    val cacheKey: String,
    val backBitmap: ImageBitmap,
    val backPadXViewportPx: Int,
    val backPadYViewportPx: Int,
    val fgBitmap: ImageBitmap?,
    val fgPadXViewportPx: Int,
    val fgPadYViewportPx: Int,
)

private data class CachedDockBlurEntry(
    val bitmap: ImageBitmap,
    val padXViewportPx: Float,
    val padYViewportPx: Float,
    val dstWidthPx: Int,
    val dstHeightPx: Int,
    val isCustomImage: Boolean,
)

private data class CachedForegroundCrestEntry(
    val bitmap: ImageBitmap,
    val padXViewportPx: Int,
    val padYViewportPx: Int,
)

private class ByteBoundedLruCache<V>(
    private val maxBytes: Int,
    private val sizeOfValue: (V) -> Int,
) {
    private val lock = Any()
    private val map = LinkedHashMap<String, V>(16, 0.75f, true)
    private var currentBytes = 0

    fun get(key: String): V? = synchronized(lock) { map[key] }

    fun findByPrefix(prefix: String): V? = synchronized(lock) {
        map.entries.firstOrNull { it.key.startsWith(prefix) }?.value
    }

    fun put(key: String, value: V) {
        val entryBytes = sizeOfValue(value).coerceAtLeast(1)
        synchronized(lock) {
            val previous = map.put(key, value)
            if (previous != null) {
                currentBytes -= sizeOfValue(previous).coerceAtLeast(1)
            }
            currentBytes += entryBytes
            val iterator = map.entries.iterator()
            while (currentBytes > maxBytes && iterator.hasNext()) {
                val eldest = iterator.next()
                if (eldest.key == key && map.size == 1) break
                currentBytes -= sizeOfValue(eldest.value).coerceAtLeast(1)
                iterator.remove()
            }
        }
    }

    fun evictAll() = synchronized(lock) {
        map.clear()
        currentBytes = 0
    }
}

private fun estimateImageBitmapBytes(bitmap: ImageBitmap): Int {
    val bytesPerPixel = if (bitmap.config == ImageBitmapConfig.Rgb565) 2 else 4
    return (bitmap.width * bitmap.height * bytesPerPixel).coerceAtLeast(1)
}

@OptIn(ExperimentalCoroutinesApi::class)
private val WallpaperThumbnailDispatcher = Dispatchers.Default.limitedParallelism(1)

private const val THUMBNAIL_CANONICAL_WIDTH_PX = 144
private const val THUMBNAIL_CANONICAL_HEIGHT_PX = 256

private object ProceduralWallpaperBitmapCaches {
    private val fullLock = Any()
    private var activeFullPlanes: CachedWallpaperPlanes? = null

    private val thumbnailCache = ByteBoundedLruCache<ImageBitmap>(1536 * 1024) { value ->
        estimateImageBitmapBytes(value)
    }

    private val dockBlurCache = ByteBoundedLruCache<CachedDockBlurEntry>(1024 * 1024) { value ->
        estimateImageBitmapBytes(value.bitmap)
    }

    private val crestCache = ByteBoundedLruCache<CachedForegroundCrestEntry>(1024 * 1024) { value ->
        estimateImageBitmapBytes(value.bitmap)
    }

    fun getFullPlanes(key: String): CachedWallpaperPlanes? = synchronized(fullLock) {
        activeFullPlanes?.takeIf { it.cacheKey == key }
    }

    fun putFullPlanes(planes: CachedWallpaperPlanes) = synchronized(fullLock) {
        activeFullPlanes = planes
    }

    fun getThumbnail(key: String): ImageBitmap? = thumbnailCache.get(key)

    fun putThumbnail(key: String, bitmap: ImageBitmap) {
        thumbnailCache.put(key, bitmap)
    }

    fun getDockBlur(key: String): CachedDockBlurEntry? = dockBlurCache.get(key)

    fun findDockBlurByPrefix(prefix: String): CachedDockBlurEntry? = dockBlurCache.findByPrefix(prefix)

    fun putDockBlur(key: String, entry: CachedDockBlurEntry) {
        dockBlurCache.put(key, entry)
    }

    fun clearDockBlur() {
        dockBlurCache.evictAll()
    }

    fun getCrest(key: String): CachedForegroundCrestEntry? = crestCache.get(key)

    fun putCrest(key: String, entry: CachedForegroundCrestEntry) {
        crestCache.put(key, entry)
    }

    fun clearAll() {
        synchronized(fullLock) {
            activeFullPlanes = null
        }
        thumbnailCache.evictAll()
        dockBlurCache.evictAll()
        crestCache.evictAll()
    }
}

/**
 * Releases cached in-memory custom wallpaper bitmaps (e.g. on memory trim or custom photo removal).
 */
fun evictWallpaperBitmapCache() {
    WallpaperBitmapCache.clear()
    ProceduralWallpaperBitmapCaches.clearDockBlur()
}

/**
 * Releases all cached procedural wallpaper planes, thumbnails, pre-blurred dock backdrops,
 * foreground depth crests, baked glass surfaces, and custom wallpaper bitmaps (e.g. on `onTrimMemory`).
 */
fun clearProceduralWallpaperCaches() {
    WallpaperBitmapCache.clear()
    ProceduralWallpaperBitmapCaches.clearAll()
    clearGlassSurfaceCache()
}

private inline fun resolveMotionScalar(motionAllowed: Boolean, raw: Float): Float =
    if (motionAllowed && raw.isFinite()) raw.coerceIn(-1f, 1f) else 0f

private fun resolveBackWallpaperRenderScale(vpWidthPx: Int, vpHeightPx: Int): Float {
    val maxSide = maxOf(vpWidthPx, vpHeightPx).coerceAtLeast(1)
    val baseScale = if (maxSide > 960) 0.52f else 0.85f
    val capScale = 1280f / maxSide.toFloat()
    return minOf(baseScale, capScale).coerceIn(0.35f, 1f)
}

private fun resolveForegroundWallpaperRenderScale(vpWidthPx: Int, vpHeightPx: Int): Float {
    val maxSide = maxOf(vpWidthPx, vpHeightPx).coerceAtLeast(1)
    val baseScale = if (maxSide > 960) 0.50f else 0.85f
    val capScale = 1240f / maxSide.toFloat()
    return minOf(baseScale, capScale).coerceIn(0.35f, 1f)
}

private fun resolveSinglePlaneWallpaperRenderScale(vpWidthPx: Int, vpHeightPx: Int): Float {
    val maxSide = maxOf(vpWidthPx, vpHeightPx).coerceAtLeast(1)
    val baseScale = if (maxSide > 960) 0.55f else 0.85f
    val capScale = 1320f / maxSide.toFloat()
    return minOf(baseScale, capScale).coerceIn(0.35f, 1f)
}

private fun renderProceduralPlaneBitmap(
    style: WallpaperStyle,
    vpWidthPx: Int,
    vpHeightPx: Int,
    padXViewportPx: Int,
    padYViewportPx: Int,
    renderScale: Float,
    density: Float,
    layoutDirection: LayoutDirection,
    layer: WallpaperRenderLayer,
): ImageBitmap {
    val bmpW = ((vpWidthPx + padXViewportPx * 2) * renderScale).roundToInt().coerceAtLeast(1)
    val bmpH = ((vpHeightPx + padYViewportPx * 2) * renderScale).roundToInt().coerceAtLeast(1)
    val isOpaqueLayer = layer != WallpaperRenderLayer.FOREGROUND_PLANE
    val config = if (isOpaqueLayer) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
    val androidBitmap = Bitmap.createBitmap(bmpW, bmpH, config)
    val androidCanvas = android.graphics.Canvas(androidBitmap).apply {
        if (isOpaqueLayer) {
            drawFilter = PaintFlagsDrawFilter(0, Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG)
        }
    }
    val imageBitmap = androidBitmap.asImageBitmap()
    val scaledW = vpWidthPx * renderScale
    val scaledH = vpHeightPx * renderScale
    val scaledPadX = padXViewportPx * renderScale
    val scaledPadY = padYViewportPx * renderScale
    val scaledDensity = (density * renderScale).coerceAtLeast(0.5f)
    val path1 = Path()
    val path2 = Path()
    val path3 = Path()
    val path4 = Path()
    val crestPath = Path()

    CanvasDrawScope().draw(
        density = Density(scaledDensity),
        layoutDirection = layoutDirection,
        canvas = ComposeCanvas(androidCanvas),
        size = Size(bmpW.toFloat(), bmpH.toFloat()),
    ) {
        translate(left = scaledPadX, top = scaledPadY) {
            drawCuratedWallpaperPreset(
                scope = this,
                style = style,
                w = scaledW,
                h = scaledH,
                overscan = scaledPadX,
                overscanY = scaledPadY,
                layer = layer,
                path1 = path1,
                path2 = path2,
                path3 = path3,
                path4 = path4,
                crestPath = crestPath,
            )
        }
    }
    imageBitmap.prepareToDraw()
    return imageBitmap
}

private fun boxBlurArgbOpaqueToRgb565(
    sourceArgb: Bitmap,
    radius: Int,
    passes: Int = 3,
): Bitmap {
    val w = sourceArgb.width
    val h = sourceArgb.height
    val rgb565 = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
    if (w <= 1 || h <= 1 || radius <= 0) {
        android.graphics.Canvas(rgb565).drawBitmap(sourceArgb, 0f, 0f, Paint(Paint.DITHER_FLAG))
        sourceArgb.recycle()
        return rgb565
    }
    val r = radius.coerceIn(1, 20)
    val total = w * h
    val src = IntArray(total)
    val tmp = IntArray(total)
    sourceArgb.getPixels(src, 0, w, 0, 0, w, h)
    sourceArgb.recycle()
    val div = r * 2 + 1
    val maxX = w - 1
    val maxY = h - 1

    repeat(passes.coerceIn(1, 3)) {
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val px = src[rowOffset + i.coerceIn(0, maxX)]
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                tmp[rowOffset + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outPx = src[rowOffset + (x - r).coerceIn(0, maxX)]
                val inPx = src[rowOffset + (x + r + 1).coerceIn(0, maxX)]
                rSum += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                gSum += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }

        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val px = tmp[i.coerceIn(0, maxY) * w + x]
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                src[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outPx = tmp[(y - r).coerceIn(0, maxY) * w + x]
                val inPx = tmp[(y + r + 1).coerceIn(0, maxY) * w + x]
                rSum += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                gSum += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }
    rgb565.setPixels(src, 0, w, 0, 0, w, h)
    return rgb565
}

@Composable
private fun PotatoWallpaperBackdrop(
    style: WallpaperStyle,
    clampedDim: Float,
    modifier: Modifier = Modifier,
) {
    val potatoSpec = remember(style) { potatoWallpaperSpecFor(style) }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        drawRect(
            brush = Brush.linearGradient(
                colors = potatoSpec.baseColors,
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )
        val bloomCenter = Offset(w * potatoSpec.bloomX, h * potatoSpec.bloomY)
        val bloomRadius = (maxOf(w, h) * 0.72f).coerceAtLeast(1f)
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to potatoSpec.bloomColor,
                    0.52f to potatoSpec.bloomColor.copy(alpha = potatoSpec.bloomColor.alpha * 0.38f),
                    1f to Color.Transparent,
                ),
                center = bloomCenter,
                radius = bloomRadius,
            ),
        )
        if (clampedDim > 0f) {
            drawRect(color = Color.Black.copy(alpha = clampedDim))
        }
    }
}

private data class StarPoint(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val alpha: Float,
)

private val AURORA_STARLIGHT_POINTS = listOf(
    StarPoint(0.11f, 0.08f, 1.3f, 0.72f),
    StarPoint(0.24f, 0.14f, 0.9f, 0.55f),
    StarPoint(0.39f, 0.06f, 1.5f, 0.80f),
    StarPoint(0.56f, 0.11f, 1.0f, 0.58f),
    StarPoint(0.71f, 0.07f, 1.4f, 0.76f),
    StarPoint(0.86f, 0.13f, 1.1f, 0.65f),
    StarPoint(0.18f, 0.23f, 1.0f, 0.48f),
    StarPoint(0.63f, 0.21f, 1.2f, 0.60f),
    StarPoint(0.91f, 0.26f, 0.9f, 0.52f),
    StarPoint(0.08f, 0.34f, 1.1f, 0.45f),
    StarPoint(0.47f, 0.29f, 0.9f, 0.42f),
    StarPoint(0.79f, 0.35f, 1.3f, 0.50f),
)

private val COSMOS_STARLIGHT_POINTS = AURORA_STARLIGHT_POINTS + listOf(
    StarPoint(0.31f, 0.19f, 1.6f, 0.85f),
    StarPoint(0.68f, 0.16f, 0.85f, 0.68f),
    StarPoint(0.14f, 0.46f, 1.0f, 0.44f),
    StarPoint(0.52f, 0.42f, 1.1f, 0.40f),
    StarPoint(0.84f, 0.48f, 1.2f, 0.46f),
    StarPoint(0.28f, 0.58f, 0.9f, 0.38f),
)

private val EMBER_SPARK_POINTS = listOf(
    StarPoint(0.16f, 0.62f, 1.4f, 0.70f),
    StarPoint(0.32f, 0.54f, 1.0f, 0.58f),
    StarPoint(0.49f, 0.48f, 1.5f, 0.65f),
    StarPoint(0.67f, 0.57f, 1.2f, 0.62f),
    StarPoint(0.82f, 0.46f, 1.1f, 0.55f),
    StarPoint(0.25f, 0.72f, 1.3f, 0.60f),
    StarPoint(0.60f, 0.68f, 1.6f, 0.72f),
    StarPoint(0.76f, 0.74f, 1.0f, 0.50f),
)

private val PRISM_MIST_POINTS = listOf(
    StarPoint(0.15f, 0.12f, 1.2f, 0.58f),
    StarPoint(0.44f, 0.18f, 1.5f, 0.62f),
    StarPoint(0.78f, 0.14f, 1.3f, 0.60f),
    StarPoint(0.29f, 0.36f, 1.1f, 0.48f),
    StarPoint(0.66f, 0.32f, 1.4f, 0.52f),
    StarPoint(0.87f, 0.41f, 1.0f, 0.46f),
)

/**
 * Draws Aurora's original zero-copyright luminous multi-stop mesh wallpapers, a downsampled user
 * image for Strategy A blur, or a transparent pass-through (with optional dimming scrim) for
 * Strategy B system/live wallpapers.
 */
@Composable
fun ProceduralWallpaperCanvas(
    style: WallpaperStyle,
    customWallpaperPath: String?,
    potatoMode: Boolean = false,
    dimAlpha: Float = 0f,
    modifier: Modifier = Modifier,
    maxDecodeDimension: Int? = null,
    onCustomWallpaperMissing: (() -> Unit)? = null,
    parallaxFraction: Float = 0f,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    depthEffectEnabled: Boolean = true,
    parallaxFractionProvider: (() -> Float)? = null,
    tiltXProvider: (() -> Float)? = null,
    tiltYProvider: (() -> Float)? = null,
    thumbnailMode: Boolean = false,
) {
    val clampedDim = dimAlpha.coerceIn(0f, MAX_DIM_ALPHA)
    val reduceMotion = AuroraTheme.reduceMotion
    val motionAllowed = !potatoMode && !reduceMotion && depthEffectEnabled && !thumbnailMode

    if (style == WallpaperStyle.SYSTEM_WALLPAPER) {
        if (clampedDim > 0f) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = clampedDim)),
            )
        }
        return
    }

    if (style == WallpaperStyle.CUSTOM_IMAGE) {
        if (!customWallpaperPath.isNullOrBlank()) {
            val targetDimension = maxDecodeDimension ?: when {
                thumbnailMode -> 256
                potatoMode -> 720
                else -> 1280
            }
            val cached = remember(customWallpaperPath, targetDimension) {
                WallpaperBitmapCache.get(customWallpaperPath, targetDimension)
            }
            val loadState = produceState<CustomWallpaperLoadState>(
                initialValue = if (cached != null) CustomWallpaperLoadState.Ready(cached) else CustomWallpaperLoadState.Loading,
                key1 = customWallpaperPath,
                key2 = targetDimension,
            ) {
                if (cached != null) {
                    value = CustomWallpaperLoadState.Ready(cached)
                    return@produceState
                }
                if (value !is CustomWallpaperLoadState.Ready) {
                    value = CustomWallpaperLoadState.Loading
                }
                val decoded = withContext(Dispatchers.IO) {
                    decodeDownsampledWallpaper(customWallpaperPath, maxDimension = targetDimension)
                }
                if (decoded != null) {
                    WallpaperBitmapCache.put(customWallpaperPath, targetDimension, decoded)
                    value = CustomWallpaperLoadState.Ready(decoded)
                } else {
                    value = CustomWallpaperLoadState.Missing
                }
            }.value

            val effectiveState = if (cached != null) {
                CustomWallpaperLoadState.Ready(cached)
            } else {
                loadState
            }

            when (effectiveState) {
                is CustomWallpaperLoadState.Ready -> {
                    Box(
                        modifier = modifier
                            .fillMaxSize()
                            .clipToBounds(),
                    ) {
                        Image(
                            bitmap = effectiveState.bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            filterQuality = if (thumbnailMode) FilterQuality.Low else FilterQuality.Medium,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val w = size.width
                                    val h = size.height
                                    if (!motionAllowed || w <= 0f || h <= 0f) {
                                        scaleX = 1f
                                        scaleY = 1f
                                        translationX = 0f
                                        translationY = 0f
                                    } else {
                                        val pf = resolveMotionScalar(true, parallaxFractionProvider?.invoke() ?: parallaxFraction)
                                        val tx = resolveMotionScalar(true, tiltXProvider?.invoke() ?: tiltX)
                                        val ty = resolveMotionScalar(true, tiltYProvider?.invoke() ?: tiltY)
                                        if (pf == 0f && tx == 0f && ty == 0f) {
                                            scaleX = 1f
                                            scaleY = 1f
                                            translationX = 0f
                                            translationY = 0f
                                        } else {
                                            val depth = computeDepthPlaneOffsets(
                                                parallaxFraction = pf,
                                                tiltX = tx,
                                                tiltY = ty,
                                                widthPx = w,
                                                heightPx = h,
                                                density = density,
                                                depthEffectEnabled = true,
                                            )
                                            // Keep scale above both horizontal and vertical translation requirements so edges never expose.
                                            val minRequiredScaleX = 1f + (abs(depth.customImageTranslationX) * 2f / w) + 0.004f
                                            val minRequiredScaleY = 1f + (abs(depth.customImageTranslationY) * 2f / h) + 0.004f
                                            val scale = maxOf(minRequiredScaleX, minRequiredScaleY)
                                                .coerceAtMost(CUSTOM_IMAGE_PARALLAX_SCALE)
                                            scaleX = scale
                                            scaleY = scale
                                            translationX = depth.customImageTranslationX
                                            translationY = depth.customImageTranslationY
                                        }
                                    }
                                },
                        )
                        if (clampedDim > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = clampedDim)),
                            )
                        }
                    }
                    return
                }
                CustomWallpaperLoadState.Loading -> {
                    Box(
                        modifier = modifier
                            .fillMaxSize()
                            .background(Color(0xFF0C1017)),
                    )
                    return
                }
                CustomWallpaperLoadState.Missing -> {
                    LaunchedEffect(customWallpaperPath) {
                        onCustomWallpaperMissing?.invoke()
                    }
                }
            }
        } else {
            LaunchedEffect(Unit) {
                onCustomWallpaperMissing?.invoke()
            }
        }
    }

    if (potatoMode) {
        PotatoWallpaperBackdrop(
            style = style,
            clampedDim = clampedDim,
            modifier = modifier,
        )
        return
    }

    val layoutDirection = LocalLayoutDirection.current

    if (thumbnailMode) {
        val thumbKey = "thumb|$style"
        val cachedThumb = remember(thumbKey) {
            ProceduralWallpaperBitmapCaches.getThumbnail(thumbKey)
        }
        val renderedThumb = produceState<ImageBitmap?>(
            initialValue = cachedThumb,
            key1 = thumbKey,
        ) {
            if (cachedThumb != null) {
                value = cachedThumb
                return@produceState
            }
            val bmp = withContext(WallpaperThumbnailDispatcher) {
                ProceduralWallpaperBitmapCaches.getThumbnail(thumbKey) ?: renderProceduralPlaneBitmap(
                    style = style,
                    vpWidthPx = THUMBNAIL_CANONICAL_WIDTH_PX,
                    vpHeightPx = THUMBNAIL_CANONICAL_HEIGHT_PX,
                    padXViewportPx = 0,
                    padYViewportPx = 0,
                    renderScale = 1f,
                    density = 0.5f,
                    layoutDirection = layoutDirection,
                    layer = WallpaperRenderLayer.ALL,
                ).also { ProceduralWallpaperBitmapCaches.putThumbnail(thumbKey, it) }
            }
            value = bmp
        }.value

        val activeThumb = cachedThumb ?: renderedThumb
        val potatoSpec = remember(style) { potatoWallpaperSpecFor(style) }
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .clipToBounds()
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@drawBehind
                    if (activeThumb != null) {
                        drawImage(
                            image = activeThumb,
                            dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.Low,
                        )
                    } else {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = potatoSpec.baseColors,
                                start = Offset.Zero,
                                end = Offset(w, h),
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to potatoSpec.bloomColor,
                                    0.52f to potatoSpec.bloomColor.copy(alpha = potatoSpec.bloomColor.alpha * 0.38f),
                                    1f to Color.Transparent,
                                ),
                                center = Offset(w * potatoSpec.bloomX, h * potatoSpec.bloomY),
                                radius = (maxOf(w, h) * 0.72f).coerceAtLeast(1f),
                            ),
                        )
                    }
                    if (clampedDim > 0f) {
                        drawRect(color = Color.Black.copy(alpha = clampedDim))
                    }
                },
        )
        return
    }

    val densityObj = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val vpWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        val vpHeightPx = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
        if (vpWidthPx <= 0 || vpHeightPx <= 0) return@BoxWithConstraints

        val densityValue = densityObj.density
        val densityBucket = (densityValue * 10f).roundToInt()

        val fullKey = "full|$style|${vpWidthPx}x${vpHeightPx}|d$densityBucket|m$motionAllowed"
        val cachedPlanes = remember(fullKey) {
            ProceduralWallpaperBitmapCaches.getFullPlanes(fullKey)
        }
        val renderedPlanes = produceState<CachedWallpaperPlanes?>(
            initialValue = cachedPlanes,
            key1 = fullKey,
        ) {
            if (cachedPlanes != null) {
                value = cachedPlanes
                return@produceState
            }
            val planes = withContext(Dispatchers.Default) {
                if (!motionAllowed) {
                    val singleScale = resolveSinglePlaneWallpaperRenderScale(vpWidthPx, vpHeightPx)
                    val single = renderProceduralPlaneBitmap(
                        style = style,
                        vpWidthPx = vpWidthPx,
                        vpHeightPx = vpHeightPx,
                        padXViewportPx = 0,
                        padYViewportPx = 0,
                        renderScale = singleScale,
                        density = densityValue,
                        layoutDirection = layoutDirection,
                        layer = WallpaperRenderLayer.ALL,
                    )
                    CachedWallpaperPlanes(
                        cacheKey = fullKey,
                        backBitmap = single,
                        backPadXViewportPx = 0,
                        backPadYViewportPx = 0,
                        fgBitmap = null,
                        fgPadXViewportPx = 0,
                        fgPadYViewportPx = 0,
                    )
                } else {
                    val backScale = resolveBackWallpaperRenderScale(vpWidthPx, vpHeightPx)
                    val fgScale = resolveForegroundWallpaperRenderScale(vpWidthPx, vpHeightPx)
                    val maxOffsets = computeDepthPlaneOffsets(
                        parallaxFraction = 1f,
                        tiltX = 1f,
                        tiltY = 1f,
                        widthPx = vpWidthPx.toFloat(),
                        heightPx = vpHeightPx.toFloat(),
                        density = densityValue,
                        depthEffectEnabled = true,
                    )
                    val backPadX = ceil(abs(maxOffsets.backX) + 4f * densityValue).toInt()
                    val backPadY = ceil(abs(maxOffsets.backY) + 4f * densityValue).toInt()
                    val fgPadX = ceil(abs(maxOffsets.midX) + 4f * densityValue).toInt()
                    val fgPadY = ceil(abs(maxOffsets.midY) + 4f * densityValue).toInt()
                    val backBmp = renderProceduralPlaneBitmap(
                        style = style,
                        vpWidthPx = vpWidthPx,
                        vpHeightPx = vpHeightPx,
                        padXViewportPx = backPadX,
                        padYViewportPx = backPadY,
                        renderScale = backScale,
                        density = densityValue,
                        layoutDirection = layoutDirection,
                        layer = WallpaperRenderLayer.BACK_PLANE,
                    )
                    val fgBmp = renderProceduralPlaneBitmap(
                        style = style,
                        vpWidthPx = vpWidthPx,
                        vpHeightPx = vpHeightPx,
                        padXViewportPx = fgPadX,
                        padYViewportPx = fgPadY,
                        renderScale = fgScale,
                        density = densityValue,
                        layoutDirection = layoutDirection,
                        layer = WallpaperRenderLayer.FOREGROUND_PLANE,
                    )
                    CachedWallpaperPlanes(
                        cacheKey = fullKey,
                        backBitmap = backBmp,
                        backPadXViewportPx = backPadX,
                        backPadYViewportPx = backPadY,
                        fgBitmap = fgBmp,
                        fgPadXViewportPx = fgPadX,
                        fgPadYViewportPx = fgPadY,
                    )
                }
            }
            ProceduralWallpaperBitmapCaches.putFullPlanes(planes)
            value = planes
        }.value

        val activePlanes = cachedPlanes ?: renderedPlanes
        if (activePlanes == null) {
            PotatoWallpaperBackdrop(style = style, clampedDim = clampedDim)
            return@BoxWithConstraints
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            val backFullW = with(densityObj) { (vpWidthPx + activePlanes.backPadXViewportPx * 2).toDp() }
            val backFullH = with(densityObj) { (vpHeightPx + activePlanes.backPadYViewportPx * 2).toDp() }
            Spacer(
                modifier = Modifier
                    .requiredSize(width = backFullW, height = backFullH)
                    .graphicsLayer {
                        if (!motionAllowed) {
                            translationX = 0f
                            translationY = 0f
                        } else {
                            val pf = resolveMotionScalar(true, parallaxFractionProvider?.invoke() ?: parallaxFraction)
                            val tx = resolveMotionScalar(true, tiltXProvider?.invoke() ?: tiltX)
                            val ty = resolveMotionScalar(true, tiltYProvider?.invoke() ?: tiltY)
                            if (pf == 0f && tx == 0f && ty == 0f) {
                                translationX = 0f
                                translationY = 0f
                            } else {
                                val depth = computeDepthPlaneOffsets(
                                    parallaxFraction = pf,
                                    tiltX = tx,
                                    tiltY = ty,
                                    widthPx = vpWidthPx.toFloat(),
                                    heightPx = vpHeightPx.toFloat(),
                                    density = densityValue,
                                    depthEffectEnabled = true,
                                )
                                val maxTx = activePlanes.backPadXViewportPx.toFloat()
                                val maxTy = activePlanes.backPadYViewportPx.toFloat()
                                translationX = depth.backX.coerceIn(-maxTx, maxTx)
                                translationY = depth.backY.coerceIn(-maxTy, maxTy)
                            }
                        }
                    }
                    .drawBehind {
                        drawImage(
                            image = activePlanes.backBitmap,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Low,
                        )
                    },
            )

            val fgBmp = activePlanes.fgBitmap
            if (fgBmp != null) {
                val fgFullW = with(densityObj) { (vpWidthPx + activePlanes.fgPadXViewportPx * 2).toDp() }
                val fgFullH = with(densityObj) { (vpHeightPx + activePlanes.fgPadYViewportPx * 2).toDp() }
                Spacer(
                    modifier = Modifier
                        .requiredSize(width = fgFullW, height = fgFullH)
                        .graphicsLayer {
                            val pf = resolveMotionScalar(true, parallaxFractionProvider?.invoke() ?: parallaxFraction)
                            val tx = resolveMotionScalar(true, tiltXProvider?.invoke() ?: tiltX)
                            val ty = resolveMotionScalar(true, tiltYProvider?.invoke() ?: tiltY)
                            if (pf == 0f && tx == 0f && ty == 0f) {
                                translationX = 0f
                                translationY = 0f
                            } else {
                                val depth = computeDepthPlaneOffsets(
                                    parallaxFraction = pf,
                                    tiltX = tx,
                                    tiltY = ty,
                                    widthPx = vpWidthPx.toFloat(),
                                    heightPx = vpHeightPx.toFloat(),
                                    density = densityValue,
                                    depthEffectEnabled = true,
                                )
                                val maxTx = activePlanes.fgPadXViewportPx.toFloat()
                                val maxTy = activePlanes.fgPadYViewportPx.toFloat()
                                translationX = depth.midX.coerceIn(-maxTx, maxTx)
                                translationY = depth.midY.coerceIn(-maxTy, maxTy)
                            }
                        }
                        .drawBehind {
                            drawImage(
                                image = fgBmp,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                filterQuality = FilterQuality.Low,
                            )
                        },
                )
            }

            if (clampedDim > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = clampedDim)),
                )
            }
        }
    }
}

private suspend fun buildBlurredWallpaperBackdrop(
    style: WallpaperStyle,
    customWallpaperPath: String?,
    rootWidthPx: Int,
    rootHeightPx: Int,
    blurRadiusDp: Int,
    motionAllowed: Boolean,
    densityValue: Float,
    layoutDirection: LayoutDirection,
): CachedDockBlurEntry = withContext(Dispatchers.Default) {
    val downscale = minOf(0.18f, 216f / rootWidthPx.toFloat(), 432f / rootHeightPx.toFloat())
        .coerceIn(0.10f, 0.18f)
    val blurRadiusPx = blurRadiusDp * densityValue
    val smallBlurRadius = ((blurRadiusPx * downscale) * 0.58f).roundToInt().coerceIn(2, 14)

    if (style == WallpaperStyle.CUSTOM_IMAGE && !customWallpaperPath.isNullOrBlank()) {
        val decoded = withContext(Dispatchers.IO) {
            decodeDownsampledAndroidBitmap(customWallpaperPath, maxDimension = 480)
        }
        if (decoded != null) {
            val bmpW = (rootWidthPx * downscale).roundToInt().coerceAtLeast(16)
            val bmpH = (rootHeightPx * downscale).roundToInt().coerceAtLeast(16)
            val tempArgb = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val androidCanvas = android.graphics.Canvas(tempArgb)
            val srcW = decoded.width.toFloat().coerceAtLeast(1f)
            val srcH = decoded.height.toFloat().coerceAtLeast(1f)
            val cropScale = maxOf(bmpW / srcW, bmpH / srcH)
            val drawW = srcW * cropScale
            val drawH = srcH * cropScale
            val left = (bmpW - drawW) * 0.5f
            val top = (bmpH - drawH) * 0.5f
            androidCanvas.drawBitmap(
                decoded,
                null,
                RectF(left, top, left + drawW, top + drawH),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            decoded.recycle()
            val rgb565 = boxBlurArgbOpaqueToRgb565(tempArgb, radius = smallBlurRadius, passes = 3)
            val img = rgb565.asImageBitmap()
            img.prepareToDraw()
            return@withContext CachedDockBlurEntry(
                bitmap = img,
                padXViewportPx = 0f,
                padYViewportPx = 0f,
                dstWidthPx = rootWidthPx,
                dstHeightPx = rootHeightPx,
                isCustomImage = true,
            )
        }
    }

    val maxOffsets = if (motionAllowed) {
        computeDepthPlaneOffsets(
            parallaxFraction = 1f,
            tiltX = 1f,
            tiltY = 1f,
            widthPx = rootWidthPx.toFloat(),
            heightPx = rootHeightPx.toFloat(),
            density = densityValue,
            depthEffectEnabled = true,
        )
    } else {
        DepthPlaneOffsets.Zero
    }
    val padX = if (motionAllowed) ceil(abs(maxOffsets.midX) + 4f * densityValue).toInt() else 0
    val padY = if (motionAllowed) ceil(abs(maxOffsets.midY) + 4f * densityValue).toInt() else 0

    val bmpW = ((rootWidthPx + padX * 2) * downscale).roundToInt().coerceAtLeast(16)
    val bmpH = ((rootHeightPx + padY * 2) * downscale).roundToInt().coerceAtLeast(16)
    val tempArgb = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    val tempImg = tempArgb.asImageBitmap()
    val scaledW = rootWidthPx * downscale
    val scaledH = rootHeightPx * downscale
    val scaledPadX = padX * downscale
    val scaledPadY = padY * downscale
    val scaledDensity = (densityValue * downscale).coerceAtLeast(0.5f)
    val path1 = Path()
    val path2 = Path()
    val path3 = Path()
    val path4 = Path()
    val crestPath = Path()

    CanvasDrawScope().draw(
        density = Density(scaledDensity),
        layoutDirection = layoutDirection,
        canvas = ComposeCanvas(tempImg),
        size = Size(bmpW.toFloat(), bmpH.toFloat()),
    ) {
        translate(left = scaledPadX, top = scaledPadY) {
            drawCuratedWallpaperPreset(
                scope = this,
                style = style,
                w = scaledW,
                h = scaledH,
                overscan = scaledPadX,
                overscanY = scaledPadY,
                layer = WallpaperRenderLayer.ALL,
                path1 = path1,
                path2 = path2,
                path3 = path3,
                path4 = path4,
                crestPath = crestPath,
            )
        }
    }
    val rgb565 = boxBlurArgbOpaqueToRgb565(tempArgb, radius = smallBlurRadius, passes = 3)
    val img = rgb565.asImageBitmap()
    img.prepareToDraw()
    CachedDockBlurEntry(
        bitmap = img,
        padXViewportPx = padX.toFloat(),
        padYViewportPx = padY.toFloat(),
        dstWidthPx = rootWidthPx + padX * 2,
        dstHeightPx = rootHeightPx + padY * 2,
        isCustomImage = false,
    )
}

/**
 * Cached 1/5-resolution `RGB_565` pre-blurred wallpaper backdrop for the floating Home Dock,
 * translated purely on GPU via `graphicsLayer` so active swipe/tilt never re-records draw commands.
 */
@Composable
fun ProceduralWallpaperDockBackdrop(
    style: WallpaperStyle,
    customWallpaperPath: String?,
    rootWidthPx: Int,
    rootHeightPx: Int,
    blurRadiusDp: Int,
    dockOriginInRootProvider: () -> Offset,
    dockParallaxOffsetProvider: () -> Offset = { Offset.Zero },
    parallaxFractionProvider: () -> Float = { 0f },
    tiltXProvider: () -> Float = { 0f },
    tiltYProvider: () -> Float = { 0f },
    potatoMode: Boolean = false,
    dimAlpha: Float = 0f,
    depthEffectEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (
        potatoMode ||
        style == WallpaperStyle.SYSTEM_WALLPAPER ||
        rootWidthPx <= 0 ||
        rootHeightPx <= 0 ||
        blurRadiusDp <= 0
    ) {
        return
    }

    val clampedDim = dimAlpha.coerceIn(0f, MAX_DIM_ALPHA)
    val reduceMotion = AuroraTheme.reduceMotion
    val motionAllowed = !reduceMotion && depthEffectEnabled
    val densityObj = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val densityValue = densityObj.density
    val densityBucket = (densityValue * 10f).roundToInt()
    val cacheKey = "dock|$style|${customWallpaperPath.orEmpty()}|${rootWidthPx}x${rootHeightPx}|b$blurRadiusDp|d$densityBucket|m$motionAllowed"

    val cached = remember(cacheKey) {
        ProceduralWallpaperBitmapCaches.getDockBlur(cacheKey)
    }
    val rendered = produceState<CachedDockBlurEntry?>(
        initialValue = cached,
        key1 = cacheKey,
    ) {
        if (cached != null) {
            value = cached
            return@produceState
        }
        val built = buildBlurredWallpaperBackdrop(
            style = style,
            customWallpaperPath = customWallpaperPath,
            rootWidthPx = rootWidthPx,
            rootHeightPx = rootHeightPx,
            blurRadiusDp = blurRadiusDp,
            motionAllowed = motionAllowed,
            densityValue = densityValue,
            layoutDirection = layoutDirection,
        )
        ProceduralWallpaperBitmapCaches.putDockBlur(cacheKey, built)
        value = built
    }.value

    val active = cached ?: rendered
    val fallbackColor = remember(style) { potatoWallpaperSpecFor(style).baseColors.last() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        if (active == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(fallbackColor),
            )
        } else {
            val dstW = with(densityObj) { active.dstWidthPx.toDp() }
            val dstH = with(densityObj) { active.dstHeightPx.toDp() }
            Spacer(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(width = dstW, height = dstH)
                    .graphicsLayer {
                        val origin = dockOriginInRootProvider()
                        val dockShift = dockParallaxOffsetProvider()
                        val rootW = rootWidthPx.toFloat()
                        val rootH = rootHeightPx.toFloat()
                        val depth = if (motionAllowed) {
                            val pf = resolveMotionScalar(true, parallaxFractionProvider())
                            val tx = resolveMotionScalar(true, tiltXProvider())
                            val ty = resolveMotionScalar(true, tiltYProvider())
                            if (pf == 0f && tx == 0f && ty == 0f) {
                                DepthPlaneOffsets.Zero
                            } else {
                                computeDepthPlaneOffsets(
                                    parallaxFraction = pf,
                                    tiltX = tx,
                                    tiltY = ty,
                                    widthPx = rootW,
                                    heightPx = rootH,
                                    density = densityValue,
                                    depthEffectEnabled = true,
                                )
                            }
                        } else {
                            DepthPlaneOffsets.Zero
                        }
                        if (active.isCustomImage) {
                            val minScaleX = if (depth.customImageTranslationX != 0f) {
                                1f + (abs(depth.customImageTranslationX) * 2f / rootW) + 0.004f
                            } else {
                                1f
                            }
                            val minScaleY = if (depth.customImageTranslationY != 0f) {
                                1f + (abs(depth.customImageTranslationY) * 2f / rootH) + 0.004f
                            } else {
                                1f
                            }
                            val scale = maxOf(minScaleX, minScaleY).coerceAtMost(CUSTOM_IMAGE_PARALLAX_SCALE)
                            transformOrigin = TransformOrigin.Center
                            scaleX = scale
                            scaleY = scale
                            translationX = -(origin.x + dockShift.x) + depth.customImageTranslationX
                            translationY = -(origin.y + dockShift.y) + depth.customImageTranslationY
                        } else {
                            val shiftX = depth.midX.coerceIn(-active.padXViewportPx, active.padXViewportPx)
                            val shiftY = depth.midY.coerceIn(-active.padYViewportPx, active.padYViewportPx)
                            scaleX = 1f
                            scaleY = 1f
                            translationX = -(origin.x + dockShift.x) + shiftX - active.padXViewportPx
                            translationY = -(origin.y + dockShift.y) + shiftY - active.padYViewportPx
                        }
                    }
                    .drawBehind {
                        drawImage(
                            image = active.bitmap,
                            dstSize = IntSize(active.dstWidthPx.coerceAtLeast(1), active.dstHeightPx.coerceAtLeast(1)),
                            filterQuality = FilterQuality.Low,
                        )
                    },
            )
        }
        if (clampedDim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = clampedDim)),
            )
        }
    }
}

/**
 * Full-screen pre-blurred wallpaper backdrop for modal overlays (Spotlight, Folder, ControlPanel,
 * WidgetPicker) reusing the cached `dockBlurCache` `RGB_565` bitmap (0 extra bitmap RAM,
 * 0 live `RenderEffect` blur FBO, 0 recompositions during fade animation).
 */
@Composable
fun ProceduralWallpaperModalBackdrop(
    style: WallpaperStyle,
    dimAlpha: Float,
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier,
    customWallpaperPath: String? = null,
    potatoMode: Boolean = false,
    parallaxFractionProvider: (() -> Float)? = null,
    tiltXProvider: (() -> Float)? = null,
    tiltYProvider: (() -> Float)? = null,
) {
    if (potatoMode || style == WallpaperStyle.SYSTEM_WALLPAPER) {
        return
    }
    val clampedDim = dimAlpha.coerceIn(0f, MAX_DIM_ALPHA)
    val densityObj = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val densityValue = densityObj.density
    val densityBucket = (densityValue * 10f).roundToInt()
    val reduceMotion = AuroraTheme.reduceMotion
    val motionAllowed = !reduceMotion
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val rootW = viewportSize.width
    val rootH = viewportSize.height

    val prefix = if (rootW > 0 && rootH > 0) {
        "dock|$style|${customWallpaperPath.orEmpty()}|${rootW}x${rootH}|"
    } else {
        null
    }
    val fallbackKey = if (prefix != null) {
        "${prefix}b20|d$densityBucket|m$motionAllowed"
    } else {
        null
    }

    val cached = remember(prefix, fallbackKey) {
        if (prefix != null) {
            ProceduralWallpaperBitmapCaches.findDockBlurByPrefix(prefix)
                ?: fallbackKey?.let { ProceduralWallpaperBitmapCaches.getDockBlur(it) }
        } else {
            null
        }
    }
    val rendered = produceState<CachedDockBlurEntry?>(
        initialValue = cached,
        key1 = prefix,
        key2 = fallbackKey,
    ) {
        val key = fallbackKey ?: return@produceState
        val existingImmediate = prefix?.let { ProceduralWallpaperBitmapCaches.findDockBlurByPrefix(it) }
            ?: ProceduralWallpaperBitmapCaches.getDockBlur(key)
        if (existingImmediate != null) {
            value = existingImmediate
            return@produceState
        }
        // Defer fallback blur rasterization until a modal actually opens so Cold Start never races Dock blur.
        snapshotFlow { alphaProvider() > 0.001f }.first { it }
        val existingWhenOpened = prefix?.let { ProceduralWallpaperBitmapCaches.findDockBlurByPrefix(it) }
            ?: ProceduralWallpaperBitmapCaches.getDockBlur(key)
        if (existingWhenOpened != null) {
            value = existingWhenOpened
            return@produceState
        }
        val built = buildBlurredWallpaperBackdrop(
            style = style,
            customWallpaperPath = customWallpaperPath,
            rootWidthPx = rootW,
            rootHeightPx = rootH,
            blurRadiusDp = 20,
            motionAllowed = motionAllowed,
            densityValue = densityValue,
            layoutDirection = layoutDirection,
        )
        ProceduralWallpaperBitmapCaches.putDockBlur(key, built)
        value = built
    }.value

    val active = cached ?: rendered
    val fallbackColor = remember(style) { potatoWallpaperSpecFor(style).baseColors.last() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { measured ->
                if (measured.width > 0 && measured.height > 0 && measured != viewportSize) {
                    viewportSize = measured
                }
            }
            .drawWithContent {
                if (alphaProvider() > 0.001f) {
                    drawContent()
                }
            }
            .graphicsLayer {
                alpha = alphaProvider().coerceIn(0f, 1f)
            }
            .clipToBounds(),
    ) {
        if (rootW > 0 && rootH > 0) {
            val resolvedEntry = active ?: prefix?.let { ProceduralWallpaperBitmapCaches.findDockBlurByPrefix(it) }
            if (resolvedEntry != null) {
                val dstW = with(densityObj) { resolvedEntry.dstWidthPx.toDp() }
                val dstH = with(densityObj) { resolvedEntry.dstHeightPx.toDp() }
                Spacer(
                    modifier = Modifier
                        .requiredSize(width = dstW, height = dstH)
                        .graphicsLayer {
                            val pf = resolveMotionScalar(motionAllowed, parallaxFractionProvider?.invoke() ?: 0f)
                            val tx = resolveMotionScalar(motionAllowed, tiltXProvider?.invoke() ?: 0f)
                            val ty = resolveMotionScalar(motionAllowed, tiltYProvider?.invoke() ?: 0f)
                            if (pf == 0f && tx == 0f && ty == 0f) {
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                            } else {
                                val depth = computeDepthPlaneOffsets(
                                    parallaxFraction = pf,
                                    tiltX = tx,
                                    tiltY = ty,
                                    widthPx = rootW.toFloat(),
                                    heightPx = rootH.toFloat(),
                                    density = densityValue,
                                    depthEffectEnabled = true,
                                )
                                if (resolvedEntry.isCustomImage) {
                                    val minScaleX = 1f + (abs(depth.customImageTranslationX) * 2f / rootW) + 0.004f
                                    val minScaleY = 1f + (abs(depth.customImageTranslationY) * 2f / rootH) + 0.004f
                                    val scale = maxOf(minScaleX, minScaleY).coerceAtMost(CUSTOM_IMAGE_PARALLAX_SCALE)
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = depth.customImageTranslationX
                                    translationY = depth.customImageTranslationY
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = depth.midX.coerceIn(-resolvedEntry.padXViewportPx, resolvedEntry.padXViewportPx)
                                    translationY = depth.midY.coerceIn(-resolvedEntry.padYViewportPx, resolvedEntry.padYViewportPx)
                                }
                            }
                        }
                        .drawBehind {
                            drawImage(
                                image = resolvedEntry.bitmap,
                                dstSize = IntSize(resolvedEntry.dstWidthPx.coerceAtLeast(1), resolvedEntry.dstHeightPx.coerceAtLeast(1)),
                                filterQuality = FilterQuality.Low,
                            )
                        },
                )
            } else {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val liveCached = prefix?.let { ProceduralWallpaperBitmapCaches.findDockBlurByPrefix(it) }
                            if (liveCached != null) {
                                drawImage(
                                    image = liveCached.bitmap,
                                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                                    filterQuality = FilterQuality.Low,
                                )
                            } else {
                                drawRect(color = fallbackColor)
                            }
                        },
                )
            }
        }
        if (clampedDim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = clampedDim)),
            )
        }
    }
}

private fun drawCuratedWallpaperPreset(
    scope: DrawScope,
    style: WallpaperStyle,
    w: Float,
    h: Float,
    overscan: Float,
    overscanY: Float,
    layer: WallpaperRenderLayer,
    path1: Path,
    path2: Path,
    path3: Path,
    path4: Path,
    crestPath: Path,
) {
    val maxDim = maxOf(w, h)
    val backDx = 0f
    val backDy = 0f
    val midDx = 0f
    val midDy = 0f
    val midFrontDx = 0f
    val midFrontDy = 0f
    val fgDx = 0f
    val fgDy = 0f
    val drawBack = layer != WallpaperRenderLayer.FOREGROUND_PLANE
    val drawFg = layer != WallpaperRenderLayer.BACK_PLANE
    val fullTopLeft = Offset(-overscan, -overscanY)
    val fullRectSize = Size(w + overscan * 2f, h + overscanY * 2f)

    fun drawRect(brush: Brush) {
        if (drawBack) {
            scope.drawRect(
                brush = brush,
                topLeft = fullTopLeft,
                size = fullRectSize,
            )
        }
    }

    fun drawMeshBloom(
        center: Offset,
        radius: Float,
        coreColor: Color,
        midColor: Color,
    ) {
        if (drawBack) {
            scope.drawMeshBloom(
                center = center,
                radius = radius,
                coreColor = coreColor,
                midColor = midColor,
                topLeft = fullTopLeft,
                rectSize = fullRectSize,
            )
        }
    }

    fun drawSilkRibbon(
        ribbonPath: Path,
        crestPath: Path,
        w: Float,
        h: Float,
        topY0: Float,
        topX1: Float,
        topY1: Float,
        topX2: Float,
        topY2: Float,
        topY3: Float,
        botY0: Float,
        botX1: Float,
        botY1: Float,
        botX2: Float,
        botY2: Float,
        botY3: Float,
        dx: Float,
        dy: Float,
        overscan: Float,
        overscanY: Float,
        fillColors: List<Color>,
        crestHighlightColor: Color,
        crestGlowColor: Color,
    ) {
        val shouldDraw = if (ribbonPath === path1) drawBack else drawFg
        if (shouldDraw) {
            scope.drawSilkRibbon(
                ribbonPath = ribbonPath,
                crestPath = crestPath,
                w = w,
                h = h,
                topY0 = topY0,
                topX1 = topX1,
                topY1 = topY1,
                topX2 = topX2,
                topY2 = topY2,
                topY3 = topY3,
                botY0 = botY0,
                botX1 = botX1,
                botY1 = botY1,
                botX2 = botX2,
                botY2 = botY2,
                botY3 = botY3,
                dx = dx,
                dy = dy,
                overscan = overscan,
                overscanY = overscanY,
                fillColors = fillColors,
                crestHighlightColor = crestHighlightColor,
                crestGlowColor = crestGlowColor,
            )
        }
    }

    fun drawLuminousRidge(
        ridgePath: Path,
        crestPath: Path,
        w: Float,
        h: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        y3: Float,
        dx: Float,
        dy: Float,
        overscan: Float,
        overscanY: Float,
        fillColors: List<Color>,
        startYRatio: Float,
        crestHighlightColor: Color,
        crestGlowColor: Color,
        crestBrushColors: List<Color>? = null,
    ) {
        val shouldDraw = if (ridgePath === path1) drawBack else drawFg
        if (shouldDraw) {
            scope.drawLuminousRidge(
                ridgePath = ridgePath,
                crestPath = crestPath,
                w = w,
                h = h,
                y0 = y0,
                x1 = x1,
                y1 = y1,
                x2 = x2,
                y2 = y2,
                y3 = y3,
                dx = dx,
                dy = dy,
                overscan = overscan,
                overscanY = overscanY,
                fillColors = fillColors,
                startYRatio = startYRatio,
                crestHighlightColor = crestHighlightColor,
                crestGlowColor = crestGlowColor,
                crestBrushColors = crestBrushColors,
            )
        }
    }

    fun drawStarlightField(
        w: Float,
        h: Float,
        dx: Float,
        dy: Float,
        tint: Color,
        points: List<StarPoint>,
    ) {
        if (drawBack) {
            scope.drawStarlightField(w, h, dx, dy, tint, points)
        }
    }

        when (style) {
            WallpaperStyle.BOREALIS_TWILIGHT,
            WallpaperStyle.CUSTOM_IMAGE,
            WallpaperStyle.SYSTEM_WALLPAPER,
            -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF040A1A),
                            Color(0xFF0A1D3D),
                            Color(0xFF0C2E4C),
                            Color(0xFF071128),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.80f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xA61AD6E8),
                    midColor = Color(0x4D0EA5E9),
                )
                drawMeshBloom(
                    center = Offset(w * 0.16f + backDx, h * 0.44f + backDy),
                    radius = maxDim * 0.64f,
                    coreColor = Color(0x962AF5A8),
                    midColor = Color(0x4010B981),
                )
                drawMeshBloom(
                    center = Offset(w * 0.72f + midDx * 0.5f, h * 0.82f + midDy * 0.5f),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xA03B66FF),
                    midColor = Color(0x441D4ED8),
                )
                drawMeshBloom(
                    center = Offset(w * 0.34f + backDx, h * 0.16f + backDy),
                    radius = maxDim * 0.46f,
                    coreColor = Color(0x5267E8F9),
                    midColor = Color(0x201AD6E8),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.26f,
                    topX1 = w * 0.26f,
                    topY1 = h * 0.12f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.34f,
                    topY3 = h * 0.18f,
                    botY0 = h * 0.50f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.60f,
                    botX2 = w * 0.28f,
                    botY2 = h * 0.38f,
                    botY3 = h * 0.54f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x522AF5A8),
                        Color(0x701AD6E8),
                        Color(0x563B66FF),
                    ),
                    crestHighlightColor = Color(0x98A5F3FC),
                    crestGlowColor = Color(0x4A2AF5A8),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.46f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.58f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.36f,
                    topY3 = h * 0.48f,
                    botY0 = h * 0.74f,
                    botX1 = w * 0.64f,
                    botY1 = h * 0.64f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.80f,
                    botY3 = h * 0.72f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x483B66FF),
                        Color(0x6C1AD6E8),
                        Color(0x582AF5A8),
                    ),
                    crestHighlightColor = Color(0x886EE7B7),
                    crestGlowColor = Color(0x441AD6E8),
                )
                drawSilkRibbon(
                    ribbonPath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.68f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.60f,
                    topX2 = w * 0.74f,
                    topY2 = h * 0.76f,
                    topY3 = h * 0.65f,
                    botY0 = h * 0.90f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.96f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.84f,
                    botY3 = h * 0.92f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x481AD6E8),
                        Color(0x643B66FF),
                        Color(0x441E3A8A),
                    ),
                    crestHighlightColor = Color(0x80BAE6FD),
                    crestGlowColor = Color(0x3E3B66FF),
                )
                drawStarlightField(w, h, backDx * 0.7f, backDy * 0.7f, Color(0xFFE0F7FF), AURORA_STARLIGHT_POINTS)
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.83f,
                    x1 = w * 0.36f,
                    y1 = h * 0.76f,
                    x2 = w * 0.72f,
                    y2 = h * 0.86f,
                    y3 = h * 0.79f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x8007142B), Color(0xB8040A18)),
                    startYRatio = 0.76f,
                    crestHighlightColor = Color(0x705CC8FF),
                    crestGlowColor = Color(0x341AD6E8),
                )
            }

            WallpaperStyle.SOLAR_FLARE -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF150624),
                            Color(0xFF2D1048),
                            Color(0xFF4D163C),
                            Color(0xFF1C0922),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.82f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xBAFFB347),
                    midColor = Color(0x5CF97316),
                )
                drawMeshBloom(
                    center = Offset(w * 0.44f + midDx * 0.4f, h * 0.50f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xADFF5E7E),
                    midColor = Color(0x4CE11D48),
                )
                drawMeshBloom(
                    center = Offset(w * 0.16f + backDx, h * 0.78f + backDy),
                    radius = maxDim * 0.72f,
                    coreColor = Color(0xB58A3FFC),
                    midColor = Color(0x526D28D9),
                )
                drawMeshBloom(
                    center = Offset(w * 0.84f + midDx * 0.5f, h * 0.84f + midDy * 0.5f),
                    radius = maxDim * 0.54f,
                    coreColor = Color(0x70FB923C),
                    midColor = Color(0x32FF5E7E),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.34f,
                    topX1 = w * 0.28f,
                    topY1 = h * 0.22f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.14f,
                    topY3 = h * 0.24f,
                    botY0 = h * 0.56f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.40f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.48f,
                    botY3 = h * 0.60f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x648A3FFC),
                        Color(0x78FF5E7E),
                        Color(0x88FFB347),
                    ),
                    crestHighlightColor = Color(0xA8FDE68A),
                    crestGlowColor = Color(0x54FFB347),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.56f,
                    topX1 = w * 0.32f,
                    topY1 = h * 0.42f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.60f,
                    topY3 = h * 0.44f,
                    botY0 = h * 0.78f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.86f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.68f,
                    botY3 = h * 0.80f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x70FF5E7E),
                        Color(0x74FFB347),
                        Color(0x668A3FFC),
                    ),
                    crestHighlightColor = Color(0x98FDA4AF),
                    crestGlowColor = Color(0x4CFF5E7E),
                )
                drawSilkRibbon(
                    ribbonPath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.72f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.80f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.64f,
                    topY3 = h * 0.74f,
                    botY0 = h * 0.94f,
                    botX1 = w * 0.70f,
                    botY1 = h * 0.88f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.98f,
                    botY3 = h * 0.95f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x688A3FFC),
                        Color(0x5CE11D48),
                        Color(0x68F59E0B),
                    ),
                    crestHighlightColor = Color(0x88FCD34D),
                    crestGlowColor = Color(0x448A3FFC),
                )
                drawStarlightField(w, h, backDx * 0.6f, backDy * 0.6f, Color(0xFFFFEDD5), PRISM_MIST_POINTS)
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.85f,
                    x1 = w * 0.38f,
                    y1 = h * 0.79f,
                    x2 = w * 0.70f,
                    y2 = h * 0.88f,
                    y3 = h * 0.82f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x7A210B30), Color(0xB814061D)),
                    startYRatio = 0.79f,
                    crestHighlightColor = Color(0x80FFB347),
                    crestGlowColor = Color(0x3EFF5E7E),
                )
            }

            WallpaperStyle.AURA_FLOW -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF080924),
                            Color(0xFF191347),
                            Color(0xFF28124D),
                            Color(0xFF0A102B),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.20f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB8A855F7),
                    midColor = Color(0x527E22CE),
                )
                drawMeshBloom(
                    center = Offset(w * 0.82f + midDx * 0.4f, h * 0.46f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xB0EC4899),
                    midColor = Color(0x4CBE185D),
                )
                drawMeshBloom(
                    center = Offset(w * 0.24f + backDx, h * 0.80f + backDy),
                    radius = maxDim * 0.70f,
                    coreColor = Color(0xB238BDF8),
                    midColor = Color(0x4E0284C7),
                )
                drawMeshBloom(
                    center = Offset(w * 0.68f + backDx, h * 0.14f + backDy),
                    radius = maxDim * 0.46f,
                    coreColor = Color(0x64C084FC),
                    midColor = Color(0x28A855F7),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.20f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.10f,
                    topX2 = w * 0.74f,
                    topY2 = h * 0.32f,
                    topY3 = h * 0.22f,
                    botY0 = h * 0.46f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.56f,
                    botX2 = w * 0.26f,
                    botY2 = h * 0.36f,
                    botY3 = h * 0.48f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x70A855F7),
                        Color(0x76EC4899),
                        Color(0x6238BDF8),
                    ),
                    crestHighlightColor = Color(0xA0F5D0FE),
                    crestGlowColor = Color(0x52EC4899),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.44f,
                    topX1 = w * 0.36f,
                    topY1 = h * 0.34f,
                    topX2 = w * 0.66f,
                    topY2 = h * 0.54f,
                    topY3 = h * 0.40f,
                    botY0 = h * 0.68f,
                    botX1 = w * 0.64f,
                    botY1 = h * 0.76f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.58f,
                    botY3 = h * 0.66f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x6238BDF8),
                        Color(0x74A855F7),
                        Color(0x6EEC4899),
                    ),
                    crestHighlightColor = Color(0x96BAE6FD),
                    crestGlowColor = Color(0x4EA855F7),
                )
                drawSilkRibbon(
                    ribbonPath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.64f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.54f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.72f,
                    topY3 = h * 0.58f,
                    botY0 = h * 0.88f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.94f,
                    botX2 = w * 0.34f,
                    botY2 = h * 0.80f,
                    botY3 = h * 0.90f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x68EC4899),
                        Color(0x7238BDF8),
                        Color(0x5CA855F7),
                    ),
                    crestHighlightColor = Color(0x8CFBCFE8),
                    crestGlowColor = Color(0x4638BDF8),
                )
                drawStarlightField(w, h, backDx * 0.6f, backDy * 0.6f, Color(0xFFF5D0FE), PRISM_MIST_POINTS)
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.84f,
                    x1 = w * 0.30f,
                    y1 = h * 0.78f,
                    x2 = w * 0.68f,
                    y2 = h * 0.87f,
                    y3 = h * 0.80f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x76121238), Color(0xB808091E)),
                    startYRatio = 0.78f,
                    crestHighlightColor = Color(0x78C084FC),
                    crestGlowColor = Color(0x3C38BDF8),
                )
            }

            WallpaperStyle.IRIDESCENT_STRATA -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF060B1E),
                            Color(0xFF101C3E),
                            Color(0xFF1C163F),
                            Color(0xFF080D1F),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.18f + backDx, h * 0.24f + backDy),
                    radius = maxDim * 0.62f,
                    coreColor = Color(0xA822D3EE),
                    midColor = Color(0x4A0891B2),
                )
                drawMeshBloom(
                    center = Offset(w * 0.84f + backDx, h * 0.28f + backDy),
                    radius = maxDim * 0.62f,
                    coreColor = Color(0xA6C084FC),
                    midColor = Color(0x489333EA),
                )
                drawMeshBloom(
                    center = Offset(w * 0.26f + midDx * 0.5f, h * 0.62f + midDy * 0.5f),
                    radius = maxDim * 0.60f,
                    coreColor = Color(0x98F472B6),
                    midColor = Color(0x44DB2777),
                )
                drawMeshBloom(
                    center = Offset(w * 0.78f + midDx * 0.5f, h * 0.78f + midDy * 0.5f),
                    radius = maxDim * 0.64f,
                    coreColor = Color(0xA434D399),
                    midColor = Color(0x46059669),
                )

                // Holographic opalescent strata 1
                drawLuminousRidge(
                    ridgePath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.38f,
                    x1 = w * 0.28f,
                    y1 = h * 0.28f,
                    x2 = w * 0.72f,
                    y2 = h * 0.44f,
                    y3 = h * 0.34f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x6422D3EE), Color(0x52C084FC), Color(0x16080D1F)),
                    startYRatio = 0.28f,
                    crestHighlightColor = Color(0xACA5F3FC),
                    crestGlowColor = Color(0x54C084FC),
                    crestBrushColors = listOf(
                        Color(0x00A5F3FC),
                        Color(0xB8A5F3FC),
                        Color(0xB8E9D5FF),
                        Color(0xB8FBCFE8),
                        Color(0x00A7F3D0),
                    ),
                )
                // Holographic opalescent strata 2
                drawLuminousRidge(
                    ridgePath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.54f,
                    x1 = w * 0.34f,
                    y1 = h * 0.64f,
                    x2 = w * 0.68f,
                    y2 = h * 0.46f,
                    y3 = h * 0.56f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x62F472B6), Color(0x5638BDF8), Color(0x1E080D1F)),
                    startYRatio = 0.46f,
                    crestHighlightColor = Color(0xACFBCFE8),
                    crestGlowColor = Color(0x5022D3EE),
                    crestBrushColors = listOf(
                        Color(0x00FBCFE8),
                        Color(0xB8FBCFE8),
                        Color(0xB8A5F3FC),
                        Color(0xB8A7F3D0),
                        Color(0x00E9D5FF),
                    ),
                )
                // Holographic opalescent strata 3
                drawLuminousRidge(
                    ridgePath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.70f,
                    x1 = w * 0.38f,
                    y1 = h * 0.61f,
                    x2 = w * 0.70f,
                    y2 = h * 0.76f,
                    y3 = h * 0.66f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x6234D399), Color(0x58818CF8), Color(0x28080D1F)),
                    startYRatio = 0.61f,
                    crestHighlightColor = Color(0xACA7F3D0),
                    crestGlowColor = Color(0x4CF472B6),
                    crestBrushColors = listOf(
                        Color(0x00A7F3D0),
                        Color(0xB4A7F3D0),
                        Color(0xB4E9D5FF),
                        Color(0xB4A5F3FC),
                        Color(0x00FBCFE8),
                    ),
                )
                drawStarlightField(w, h, backDx * 0.5f, backDy * 0.5f, Color(0xFFE0F2FE), PRISM_MIST_POINTS)
                // Obsidian-sapphire grounding crest
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.84f,
                    x1 = w * 0.36f,
                    y1 = h * 0.78f,
                    x2 = w * 0.66f,
                    y2 = h * 0.87f,
                    y3 = h * 0.81f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x840B1328), Color(0xBC060A18)),
                    startYRatio = 0.78f,
                    crestHighlightColor = Color(0x8867E8F9),
                    crestGlowColor = Color(0x40C084FC),
                )
            }

            WallpaperStyle.MIDNIGHT_AURORA -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF030510),
                            Color(0xFF07122B),
                            Color(0xFF0F1334),
                            Color(0xFF030714),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.22f + backDx, h * 0.28f + backDy),
                    radius = maxDim * 0.64f,
                    coreColor = Color(0xA67C3AED),
                    midColor = Color(0x4A4C1D95),
                )
                drawMeshBloom(
                    center = Offset(w * 0.78f + midDx * 0.4f, h * 0.40f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xAC14B8A6),
                    midColor = Color(0x4C0F766E),
                )
                drawMeshBloom(
                    center = Offset(w * 0.30f + midDx * 0.5f, h * 0.74f + midDy * 0.5f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0x9E10B981),
                    midColor = Color(0x44047857),
                )
                drawMeshBloom(
                    center = Offset(w * 0.80f + backDx, h * 0.82f + backDy),
                    radius = maxDim * 0.56f,
                    coreColor = Color(0x784F46E5),
                    midColor = Color(0x34312E81),
                )

                // Crisp northern starfield behind the twin arcs
                drawStarlightField(w, h, backDx * 0.65f, backDy * 0.65f, Color(0xFFF0F9FF), COSMOS_STARLIGHT_POINTS)

                // Twin northern arc 1 (violet -> teal)
                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.34f,
                    topX1 = w * 0.26f,
                    topY1 = h * 0.14f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.18f,
                    topY3 = h * 0.38f,
                    botY0 = h * 0.54f,
                    botX1 = w * 0.70f,
                    botY1 = h * 0.38f,
                    botX2 = w * 0.28f,
                    botY2 = h * 0.34f,
                    botY3 = h * 0.52f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x6E7C3AED),
                        Color(0x7814B8A6),
                        Color(0x642DD4BF),
                    ),
                    crestHighlightColor = Color(0xACC4B5FD),
                    crestGlowColor = Color(0x5214B8A6),
                )
                // Twin northern arc 2 (teal -> emerald -> cyan)
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.56f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.38f,
                    topX2 = w * 0.74f,
                    topY2 = h * 0.42f,
                    topY3 = h * 0.60f,
                    botY0 = h * 0.78f,
                    botX1 = w * 0.72f,
                    botY1 = h * 0.62f,
                    botX2 = w * 0.28f,
                    botY2 = h * 0.60f,
                    botY3 = h * 0.76f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x7010B981),
                        Color(0x7C2DD4BF),
                        Color(0x627C3AED),
                    ),
                    crestHighlightColor = Color(0xAC5EEAD4),
                    crestGlowColor = Color(0x5010B981),
                )
                // Lower atmospheric twilight veil
                drawSilkRibbon(
                    ribbonPath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.74f,
                    topX1 = w * 0.36f,
                    topY1 = h * 0.66f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.78f,
                    topY3 = h * 0.70f,
                    botY0 = h * 0.94f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.98f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.88f,
                    botY3 = h * 0.94f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x5214B8A6),
                        Color(0x604F46E5),
                        Color(0x487C3AED),
                    ),
                    crestHighlightColor = Color(0x8899F6E4),
                    crestGlowColor = Color(0x3E7C3AED),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.85f,
                    x1 = w * 0.34f,
                    y1 = h * 0.79f,
                    x2 = w * 0.70f,
                    y2 = h * 0.88f,
                    y3 = h * 0.82f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x88050C20), Color(0xC4030510)),
                    startYRatio = 0.79f,
                    crestHighlightColor = Color(0x7C2DD4BF),
                    crestGlowColor = Color(0x3E7C3AED),
                )
            }

            WallpaperStyle.OBSIDIAN_EMBER -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF12080B),
                            Color(0xFF280F15),
                            Color(0xFF331326),
                            Color(0xFF10070A),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.68f + midDx * 0.4f, h * 0.62f + midDy * 0.4f),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB8FF9A3C),
                    midColor = Color(0x58EA580C),
                )
                drawMeshBloom(
                    center = Offset(w * 0.24f + backDx, h * 0.44f + backDy),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xACE63956),
                    midColor = Color(0x4C9F1239),
                )
                drawMeshBloom(
                    center = Offset(w * 0.78f + backDx, h * 0.20f + backDy),
                    radius = maxDim * 0.62f,
                    coreColor = Color(0x9C8B3D7B),
                    midColor = Color(0x46581C5E),
                )
                drawMeshBloom(
                    center = Offset(w * 0.22f + midDx * 0.5f, h * 0.84f + midDy * 0.5f),
                    radius = maxDim * 0.58f,
                    coreColor = Color(0x8AF59E0B),
                    midColor = Color(0x3EE63956),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.30f,
                    topX1 = w * 0.32f,
                    topY1 = h * 0.20f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.38f,
                    topY3 = h * 0.26f,
                    botY0 = h * 0.54f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.62f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.44f,
                    botY3 = h * 0.52f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x648B3D7B),
                        Color(0x74E63956),
                        Color(0x68FF9A3C),
                    ),
                    crestHighlightColor = Color(0x98FDA4AF),
                    crestGlowColor = Color(0x4CE63956),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.50f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.42f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.58f,
                    topY3 = h * 0.46f,
                    botY0 = h * 0.74f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.80f,
                    botX2 = w * 0.34f,
                    botY2 = h * 0.66f,
                    botY3 = h * 0.72f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x74E63956),
                        Color(0x84FF9A3C),
                        Color(0x608B3D7B),
                    ),
                    crestHighlightColor = Color(0xA4FDBA74),
                    crestGlowColor = Color(0x52FF9A3C),
                )
                drawSilkRibbon(
                    ribbonPath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.70f,
                    topX1 = w * 0.38f,
                    topY1 = h * 0.62f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.75f,
                    topY3 = h * 0.68f,
                    botY0 = h * 0.92f,
                    botX1 = w * 0.70f,
                    botY1 = h * 0.96f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.84f,
                    botY3 = h * 0.92f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x6CFF9A3C),
                        Color(0x6CE63956),
                        Color(0x543B1224),
                    ),
                    crestHighlightColor = Color(0x90FCD34D),
                    crestGlowColor = Color(0x46E63956),
                )
                drawStarlightField(w, h, midDx * 0.55f, midDy * 0.55f, Color(0xFFFED7AA), EMBER_SPARK_POINTS)
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.84f,
                    x1 = w * 0.40f,
                    y1 = h * 0.78f,
                    x2 = w * 0.70f,
                    y2 = h * 0.87f,
                    y3 = h * 0.81f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x881A0C12), Color(0xC20E070A)),
                    startYRatio = 0.78f,
                    crestHighlightColor = Color(0x80FF9A3C),
                    crestGlowColor = Color(0x40E63956),
                )
            }

            WallpaperStyle.NORDIC_PINE -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF041310),
                            Color(0xFF092A23),
                            Color(0xFF0E3D35),
                            Color(0xFF051613),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.22f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xAE10B981),
                    midColor = Color(0x4E047857),
                )
                drawMeshBloom(
                    center = Offset(w * 0.80f + midDx * 0.4f, h * 0.44f + midDy * 0.4f),
                    radius = maxDim * 0.64f,
                    coreColor = Color(0x9E6EE7B7),
                    midColor = Color(0x4814B8A6),
                )
                drawMeshBloom(
                    center = Offset(w * 0.26f + midDx * 0.5f, h * 0.78f + midDy * 0.5f),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0x9822D3EE),
                    midColor = Color(0x440E7490),
                )
                drawMeshBloom(
                    center = Offset(w * 0.76f + backDx, h * 0.16f + backDy),
                    radius = maxDim * 0.48f,
                    coreColor = Color(0x5E34D399),
                    midColor = Color(0x28059669),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.30f,
                    topX1 = w * 0.32f,
                    topY1 = h * 0.18f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.36f,
                    topY3 = h * 0.24f,
                    botY0 = h * 0.54f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.62f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.44f,
                    botY3 = h * 0.54f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x6410B981),
                        Color(0x6E6EE7B7),
                        Color(0x5822D3EE),
                    ),
                    crestHighlightColor = Color(0x9EA7F3D0),
                    crestGlowColor = Color(0x4C10B981),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.50f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.42f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.58f,
                    topY3 = h * 0.46f,
                    botY0 = h * 0.74f,
                    botX1 = w * 0.64f,
                    botY1 = h * 0.80f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.66f,
                    botY3 = h * 0.74f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x5E22D3EE),
                        Color(0x6E10B981),
                        Color(0x606EE7B7),
                    ),
                    crestHighlightColor = Color(0x9499F6E4),
                    crestGlowColor = Color(0x4822D3EE),
                )
                drawLuminousRidge(
                    ridgePath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.69f,
                    x1 = w * 0.32f,
                    y1 = h * 0.62f,
                    x2 = w * 0.70f,
                    y2 = h * 0.73f,
                    y3 = h * 0.66f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x740C3129), Color(0xA4061B16)),
                    startYRatio = 0.62f,
                    crestHighlightColor = Color(0x886EE7B7),
                    crestGlowColor = Color(0x4210B981),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.83f,
                    x1 = w * 0.38f,
                    y1 = h * 0.77f,
                    x2 = w * 0.72f,
                    y2 = h * 0.86f,
                    y3 = h * 0.79f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x8A071E19), Color(0xC204100E)),
                    startYRatio = 0.77f,
                    crestHighlightColor = Color(0x7C34D399),
                    crestGlowColor = Color(0x3A22D3EE),
                )
            }

            WallpaperStyle.SLATE_HORIZON -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF071024),
                            Color(0xFF122550),
                            Color(0xFF1D3B73),
                            Color(0xFF091227),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.22f + backDx, h * 0.24f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB43B82F6),
                    midColor = Color(0x521D4ED8),
                )
                drawMeshBloom(
                    center = Offset(w * 0.80f + midDx * 0.4f, h * 0.38f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xAC818CF8),
                    midColor = Color(0x4C4F46E5),
                )
                drawMeshBloom(
                    center = Offset(w * 0.50f + backDx, h * 0.58f + backDy),
                    radius = maxDim * 0.62f,
                    coreColor = Color(0x8893C5FD),
                    midColor = Color(0x4060A5FA),
                )
                drawMeshBloom(
                    center = Offset(w * 0.24f + midDx * 0.5f, h * 0.84f + midDy * 0.5f),
                    radius = maxDim * 0.58f,
                    coreColor = Color(0x782563EB),
                    midColor = Color(0x361E40AF),
                )

                // Luminous silver-sky alpine horizon ribbon
                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.34f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.26f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.40f,
                    topY3 = h * 0.30f,
                    botY0 = h * 0.56f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.62f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.48f,
                    botY3 = h * 0.54f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x643B82F6),
                        Color(0x7893C5FD),
                        Color(0x6C818CF8),
                    ),
                    crestHighlightColor = Color(0xA8DBEAFE),
                    crestGlowColor = Color(0x4E60A5FA),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.52f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.46f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.58f,
                    topY3 = h * 0.50f,
                    botY0 = h * 0.74f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.78f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.66f,
                    botY3 = h * 0.72f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x68818CF8),
                        Color(0x7260A5FA),
                        Color(0x583B82F6),
                    ),
                    crestHighlightColor = Color(0x9AC7D2FE),
                    crestGlowColor = Color(0x48818CF8),
                )
                drawLuminousRidge(
                    ridgePath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.68f,
                    x1 = w * 0.30f,
                    y1 = h * 0.62f,
                    x2 = w * 0.68f,
                    y2 = h * 0.72f,
                    y3 = h * 0.64f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x7814274E), Color(0xAC0B1630)),
                    startYRatio = 0.62f,
                    crestHighlightColor = Color(0x8A93C5FD),
                    crestGlowColor = Color(0x423B82F6),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.82f,
                    x1 = w * 0.36f,
                    y1 = h * 0.77f,
                    x2 = w * 0.68f,
                    y2 = h * 0.86f,
                    y3 = h * 0.82f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x900C1833), Color(0xC6070F22)),
                    startYRatio = 0.77f,
                    crestHighlightColor = Color(0x7CBFE0FF),
                    crestGlowColor = Color(0x3A818CF8),
                )
            }

            WallpaperStyle.IVORY_MIST -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFFFBF2),
                            Color(0xFFFDF3E7),
                            Color(0xFFFBECEF),
                            Color(0xFFEEF3FD),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.22f + backDx, h * 0.20f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB8FDE68A),
                    midColor = Color(0x60FEF3C7),
                )
                drawMeshBloom(
                    center = Offset(w * 0.82f + midDx * 0.4f, h * 0.44f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xB8FECDD3),
                    midColor = Color(0x5CFFE4E6),
                )
                drawMeshBloom(
                    center = Offset(w * 0.24f + backDx, h * 0.80f + backDy),
                    radius = maxDim * 0.70f,
                    coreColor = Color(0xB8DBEAFE),
                    midColor = Color(0x64C7D2FE),
                )
                drawMeshBloom(
                    center = Offset(w * 0.72f + backDx, h * 0.16f + backDy),
                    radius = maxDim * 0.50f,
                    coreColor = Color(0x90FFFFFF),
                    midColor = Color(0x38FEF9C3),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.26f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.16f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.34f,
                    topY3 = h * 0.22f,
                    botY0 = h * 0.50f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.58f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.42f,
                    botY3 = h * 0.50f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x88FDE68A),
                        Color(0x82FECDD3),
                        Color(0x7ADBEAFE),
                    ),
                    crestHighlightColor = Color(0xD8FFFFFF),
                    crestGlowColor = Color(0x66FEF08A),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.50f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.42f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.58f,
                    topY3 = h * 0.48f,
                    botY0 = h * 0.74f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.80f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.66f,
                    botY3 = h * 0.74f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x78FECDD3),
                        Color(0x80FDE68A),
                        Color(0x82C7D2FE),
                    ),
                    crestHighlightColor = Color(0xD8FFFFFF),
                    crestGlowColor = Color(0x60FDA4AF),
                )
                drawLuminousRidge(
                    ridgePath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.70f,
                    x1 = w * 0.34f,
                    y1 = h * 0.64f,
                    x2 = w * 0.68f,
                    y2 = h * 0.74f,
                    y3 = h * 0.67f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x8ADBEAFE), Color(0x62FDE68A)),
                    startYRatio = 0.64f,
                    crestHighlightColor = Color(0xE0FFFFFF),
                    crestGlowColor = Color(0x52BFDBFE),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.83f,
                    x1 = w * 0.38f,
                    y1 = h * 0.78f,
                    x2 = w * 0.72f,
                    y2 = h * 0.87f,
                    y3 = h * 0.81f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x88FBCFE8), Color(0x68E0E7FF)),
                    startYRatio = 0.78f,
                    crestHighlightColor = Color(0xD8FFFFFF),
                    crestGlowColor = Color(0x4CFECDD3),
                )
            }

            WallpaperStyle.GLACIER_MORNING -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFF0F9FF),
                            Color(0xFFE0F2FE),
                            Color(0xFFCFFAFE),
                            Color(0xFFE0E7FF),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.80f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0x9C38BDF8),
                    midColor = Color(0x547DD3FC),
                )
                drawMeshBloom(
                    center = Offset(w * 0.18f + midDx * 0.4f, h * 0.46f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xA667E8F9),
                    midColor = Color(0x54A5F3FC),
                )
                drawMeshBloom(
                    center = Offset(w * 0.76f + backDx, h * 0.80f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0x9CA5B4FC),
                    midColor = Color(0x52C7D2FE),
                )
                drawMeshBloom(
                    center = Offset(w * 0.24f + backDx, h * 0.14f + backDy),
                    radius = maxDim * 0.50f,
                    coreColor = Color(0x98FFFFFF),
                    midColor = Color(0x3CE0F2FE),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.28f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.18f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.36f,
                    topY3 = h * 0.24f,
                    botY0 = h * 0.52f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.60f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.44f,
                    botY3 = h * 0.52f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x7867E8F9),
                        Color(0x7C38BDF8),
                        Color(0x72A5B4FC),
                    ),
                    crestHighlightColor = Color(0xE0FFFFFF),
                    crestGlowColor = Color(0x6467E8F9),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.48f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.40f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.56f,
                    topY3 = h * 0.46f,
                    botY0 = h * 0.72f,
                    botX1 = w * 0.64f,
                    botY1 = h * 0.78f,
                    botX2 = w * 0.34f,
                    botY2 = h * 0.64f,
                    botY3 = h * 0.72f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x7438BDF8),
                        Color(0x7CA5F3FC),
                        Color(0x76818CF8),
                    ),
                    crestHighlightColor = Color(0xE0FFFFFF),
                    crestGlowColor = Color(0x5C38BDF8),
                )
                drawLuminousRidge(
                    ridgePath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.68f,
                    x1 = w * 0.36f,
                    y1 = h * 0.61f,
                    x2 = w * 0.66f,
                    y2 = h * 0.73f,
                    y3 = h * 0.65f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x827DD3FC), Color(0x62C7D2FE)),
                    startYRatio = 0.61f,
                    crestHighlightColor = Color(0xE4FFFFFF),
                    crestGlowColor = Color(0x5A67E8F9),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.83f,
                    x1 = w * 0.32f,
                    y1 = h * 0.77f,
                    x2 = w * 0.70f,
                    y2 = h * 0.87f,
                    y3 = h * 0.80f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x8493C5FD), Color(0x64CFFAFE)),
                    startYRatio = 0.77f,
                    crestHighlightColor = Color(0xE0FFFFFF),
                    crestGlowColor = Color(0x5238BDF8),
                )
            }

            WallpaperStyle.NORDIC_DUNE -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFFF8EE),
                            Color(0xFFFFEDD5),
                            Color(0xFFFFE4E6),
                            Color(0xFFFEF3C7),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.80f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB4FDBA74),
                    midColor = Color(0x5AFED7AA),
                )
                drawMeshBloom(
                    center = Offset(w * 0.18f + midDx * 0.4f, h * 0.48f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xA8FDA4AF),
                    midColor = Color(0x54FECDD3),
                )
                drawMeshBloom(
                    center = Offset(w * 0.74f + backDx, h * 0.80f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB4FCD34D),
                    midColor = Color(0x5AFDE68A),
                )
                drawMeshBloom(
                    center = Offset(w * 0.24f + backDx, h * 0.16f + backDy),
                    radius = maxDim * 0.50f,
                    coreColor = Color(0x92FFFBEB),
                    midColor = Color(0x3CFED7AA),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.28f,
                    topX1 = w * 0.32f,
                    topY1 = h * 0.18f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.36f,
                    topY3 = h * 0.24f,
                    botY0 = h * 0.52f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.60f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.44f,
                    botY3 = h * 0.52f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x7CFDA4AF),
                        Color(0x88FDBA74),
                        Color(0x80FCD34D),
                    ),
                    crestHighlightColor = Color(0xE0FFFBEB),
                    crestGlowColor = Color(0x64FDBA74),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.48f,
                    topX1 = w * 0.36f,
                    topY1 = h * 0.40f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.56f,
                    topY3 = h * 0.46f,
                    botY0 = h * 0.72f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.78f,
                    botX2 = w * 0.34f,
                    botY2 = h * 0.64f,
                    botY3 = h * 0.72f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x82FDBA74),
                        Color(0x7CFDA4AF),
                        Color(0x7CFDE68A),
                    ),
                    crestHighlightColor = Color(0xE0FFFFFF),
                    crestGlowColor = Color(0x5CFDA4AF),
                )
                drawLuminousRidge(
                    ridgePath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.67f,
                    x1 = w * 0.34f,
                    y1 = h * 0.60f,
                    x2 = w * 0.68f,
                    y2 = h * 0.72f,
                    y3 = h * 0.64f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x88FDBA74), Color(0x66FECDD3)),
                    startYRatio = 0.60f,
                    crestHighlightColor = Color(0xE0FFFBEB),
                    crestGlowColor = Color(0x5AFCD34D),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.82f,
                    x1 = w * 0.36f,
                    y1 = h * 0.76f,
                    x2 = w * 0.70f,
                    y2 = h * 0.86f,
                    y3 = h * 0.79f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x8AFDA4AF), Color(0x6EFDE68A)),
                    startYRatio = 0.76f,
                    crestHighlightColor = Color(0xE0FFFFFF),
                    crestGlowColor = Color(0x52FDBA74),
                )
            }

            WallpaperStyle.PASTEL_SILK -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFF8FAFF),
                            Color(0xFFEFF6FF),
                            Color(0xFFFDF2F8),
                            Color(0xFFECFDF5),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
                drawMeshBloom(
                    center = Offset(w * 0.20f + backDx, h * 0.22f + backDy),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xAC7DD3FC),
                    midColor = Color(0x58BAE6FD),
                )
                drawMeshBloom(
                    center = Offset(w * 0.82f + midDx * 0.4f, h * 0.42f + midDy * 0.4f),
                    radius = maxDim * 0.66f,
                    coreColor = Color(0xACF9A8D4),
                    midColor = Color(0x56FBCFE8),
                )
                drawMeshBloom(
                    center = Offset(w * 0.22f + midDx * 0.5f, h * 0.78f + midDy * 0.5f),
                    radius = maxDim * 0.68f,
                    coreColor = Color(0xB4A7F3D0),
                    midColor = Color(0x5CD1FAE5),
                )
                drawMeshBloom(
                    center = Offset(w * 0.78f + backDx, h * 0.82f + backDy),
                    radius = maxDim * 0.62f,
                    coreColor = Color(0xA4DDD6FE),
                    midColor = Color(0x54EDE9FE),
                )

                drawSilkRibbon(
                    ribbonPath = path1,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.24f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.14f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.32f,
                    topY3 = h * 0.20f,
                    botY0 = h * 0.48f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.56f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.40f,
                    botY3 = h * 0.48f,
                    dx = backDx,
                    dy = backDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x847DD3FC),
                        Color(0x82F9A8D4),
                        Color(0x84A7F3D0),
                    ),
                    crestHighlightColor = Color(0xE8FFFFFF),
                    crestGlowColor = Color(0x627DD3FC),
                )
                drawSilkRibbon(
                    ribbonPath = path2,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.46f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.58f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.38f,
                    topY3 = h * 0.50f,
                    botY0 = h * 0.72f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.64f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.78f,
                    botY3 = h * 0.72f,
                    dx = midDx,
                    dy = midDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x82F9A8D4),
                        Color(0x82DDD6FE),
                        Color(0x847DD3FC),
                    ),
                    crestHighlightColor = Color(0xE8FFFFFF),
                    crestGlowColor = Color(0x60F9A8D4),
                )
                drawSilkRibbon(
                    ribbonPath = path3,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    topY0 = h * 0.66f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.58f,
                    topX2 = w * 0.72f,
                    topY2 = h * 0.74f,
                    topY3 = h * 0.64f,
                    botY0 = h * 0.90f,
                    botX1 = w * 0.70f,
                    botY1 = h * 0.96f,
                    botX2 = w * 0.30f,
                    botY2 = h * 0.84f,
                    botY3 = h * 0.90f,
                    dx = midFrontDx,
                    dy = midFrontDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(
                        Color(0x86A7F3D0),
                        Color(0x807DD3FC),
                        Color(0x7EF9A8D4),
                    ),
                    crestHighlightColor = Color(0xE8FFFFFF),
                    crestGlowColor = Color(0x60A7F3D0),
                )
                drawLuminousRidge(
                    ridgePath = path4,
                    crestPath = crestPath,
                    w = w,
                    h = h,
                    y0 = h * 0.84f,
                    x1 = w * 0.36f,
                    y1 = h * 0.78f,
                    x2 = w * 0.70f,
                    y2 = h * 0.87f,
                    y3 = h * 0.81f,
                    dx = fgDx,
                    dy = fgDy,
                    overscan = overscan,
                    overscanY = overscanY,
                    fillColors = listOf(Color(0x84BAE6FD), Color(0x6AFBCFE8)),
                    startYRatio = 0.78f,
                    crestHighlightColor = Color(0xE8FFFFFF),
                    crestGlowColor = Color(0x56A7F3D0),
                )
            }
        }
}

private fun DrawScope.drawMeshBloom(
    center: Offset,
    radius: Float,
    coreColor: Color,
    midColor: Color,
    topLeft: Offset = Offset.Zero,
    rectSize: Size = size,
) {
    val safeRadius = radius.coerceAtLeast(1f)
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to coreColor,
                0.46f to midColor,
                1f to Color.Transparent,
            ),
            center = center,
            radius = safeRadius,
        ),
        topLeft = topLeft,
        size = rectSize,
    )
}

private fun DrawScope.drawSilkRibbon(
    ribbonPath: Path,
    crestPath: Path,
    w: Float,
    h: Float,
    topY0: Float,
    topX1: Float,
    topY1: Float,
    topX2: Float,
    topY2: Float,
    topY3: Float,
    botY0: Float,
    botX1: Float,
    botY1: Float,
    botX2: Float,
    botY2: Float,
    botY3: Float,
    dx: Float,
    dy: Float,
    overscan: Float,
    overscanY: Float,
    fillColors: List<Color>,
    crestHighlightColor: Color,
    crestGlowColor: Color,
) {
    ribbonPath.buildParallaxCubicRibbon(
        w = w,
        h = h,
        topY0 = topY0,
        topX1 = topX1,
        topY1 = topY1,
        topX2 = topX2,
        topY2 = topY2,
        topY3 = topY3,
        botY0 = botY0,
        botX1 = botX1,
        botY1 = botY1,
        botX2 = botX2,
        botY2 = botY2,
        botY3 = botY3,
        dx = dx,
        overscan = overscan,
        dy = dy,
        overscanY = overscanY,
    )
    val startY = minOf(topY0, topY1, topY2, topY3) + dy
    val endY = maxOf(botY0, botY1, botY2, botY3) + dy
    drawPath(
        path = ribbonPath,
        brush = Brush.linearGradient(
            colors = fillColors,
            start = Offset(-overscan + dx, startY),
            end = Offset(w + overscan + dx, endY),
        ),
    )

    crestPath.buildParallaxCubicCrestLine(
        w = w,
        h = h,
        y0 = topY0,
        x1 = topX1,
        y1 = topY1,
        x2 = topX2,
        y2 = topY2,
        y3 = topY3,
        dx = dx,
        overscan = overscan,
        dy = dy,
        overscanY = overscanY,
    )
    drawPath(
        path = crestPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, crestGlowColor, crestGlowColor, Color.Transparent),
            startX = -overscan + dx,
            endX = w + overscan + dx,
        ),
        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = crestPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, crestHighlightColor, crestHighlightColor, Color.Transparent),
            startX = -overscan + dx,
            endX = w + overscan + dx,
        ),
        style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawLuminousRidge(
    ridgePath: Path,
    crestPath: Path,
    w: Float,
    h: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    y3: Float,
    dx: Float,
    dy: Float,
    overscan: Float,
    overscanY: Float,
    fillColors: List<Color>,
    startYRatio: Float,
    crestHighlightColor: Color,
    crestGlowColor: Color,
    crestBrushColors: List<Color>? = null,
) {
    ridgePath.buildParallaxCubicRidge(
        w = w,
        h = h,
        y0 = y0,
        x1 = x1,
        y1 = y1,
        x2 = x2,
        y2 = y2,
        y3 = y3,
        dx = dx,
        overscan = overscan,
        dy = dy,
        overscanY = overscanY,
    )
    drawPath(
        path = ridgePath,
        brush = Brush.verticalGradient(
            colors = fillColors,
            startY = h * startYRatio + dy,
            endY = h + overscanY,
        ),
    )

    crestPath.buildParallaxCubicCrestLine(
        w = w,
        h = h,
        y0 = y0,
        x1 = x1,
        y1 = y1,
        x2 = x2,
        y2 = y2,
        y3 = y3,
        dx = dx,
        overscan = overscan,
        dy = dy,
        overscanY = overscanY,
    )
    val startX = -overscan + dx
    val endX = w + overscan + dx
    drawPath(
        path = crestPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, crestGlowColor, crestGlowColor, Color.Transparent),
            startX = startX,
            endX = endX,
        ),
        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
    )
    val highlightColors = crestBrushColors
        ?: listOf(Color.Transparent, crestHighlightColor, crestHighlightColor, Color.Transparent)
    drawPath(
        path = crestPath,
        brush = Brush.horizontalGradient(
            colors = highlightColors,
            startX = startX,
            endX = endX,
        ),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawStarlightField(
    w: Float,
    h: Float,
    dx: Float,
    dy: Float,
    tint: Color,
    points: List<StarPoint>,
) {
    // Scale down subtly on compact thumbnail cards so stars remain refined pinpoints.
    val scale = (minOf(w, h) / (360.dp.toPx().coerceAtLeast(1f))).coerceIn(0.45f, 1.15f)
    for (pt in points) {
        val cx = w * pt.x + dx
        val cy = h * pt.y + dy
        val r = (pt.radiusDp.dp.toPx() * scale).coerceAtLeast(0.75f)
        drawCircle(
            color = tint.copy(alpha = pt.alpha * 0.28f),
            radius = r * 2.4f,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = tint.copy(alpha = pt.alpha),
            radius = r,
            center = Offset(cx, cy),
        )
    }
}

internal data class ForegroundDepthCrestSpec(
    val topColor: Color,
    val bottomColor: Color,
    val rimColor: Color,
    val glowColor: Color,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val y3: Float,
)

internal fun foregroundDepthCrestSpecFor(
    style: WallpaperStyle,
    isDarkPalette: Boolean,
    prominent: Boolean = false,
): ForegroundDepthCrestSpec {
    val base = when (style) {
    WallpaperStyle.BOREALIS_TWILIGHT -> ForegroundDepthCrestSpec(
        topColor = Color(0x52091E3A),
        bottomColor = Color(0x18040A1A),
        rimColor = Color(0x8A1AD6E8),
        glowColor = Color(0x402AF5A8),
        y0 = 0.84f,
        x1 = 0.34f,
        y1 = 0.77f,
        x2 = 0.70f,
        y2 = 0.87f,
        y3 = 0.80f,
    )
    WallpaperStyle.SOLAR_FLARE -> ForegroundDepthCrestSpec(
        topColor = Color(0x542E1044),
        bottomColor = Color(0x18150624),
        rimColor = Color(0x94FFB347),
        glowColor = Color(0x46FF5E7E),
        y0 = 0.84f,
        x1 = 0.36f,
        y1 = 0.78f,
        x2 = 0.72f,
        y2 = 0.87f,
        y3 = 0.81f,
    )
    WallpaperStyle.MIDNIGHT_AURORA -> ForegroundDepthCrestSpec(
        topColor = Color(0x56091736),
        bottomColor = Color(0x1A030510),
        rimColor = Color(0x8E2DD4BF),
        glowColor = Color(0x447C3AED),
        y0 = 0.84f,
        x1 = 0.32f,
        y1 = 0.77f,
        x2 = 0.68f,
        y2 = 0.87f,
        y3 = 0.80f,
    )
    WallpaperStyle.IVORY_MIST -> ForegroundDepthCrestSpec(
        topColor = Color(0x5AFECDD3),
        bottomColor = Color(0x1AFFFBF2),
        rimColor = Color(0xB8FFFFFF),
        glowColor = Color(0x52FDE68A),
        y0 = 0.83f,
        x1 = 0.38f,
        y1 = 0.78f,
        x2 = 0.72f,
        y2 = 0.88f,
        y3 = 0.81f,
    )
    WallpaperStyle.SLATE_HORIZON -> ForegroundDepthCrestSpec(
        topColor = Color(0x5411244D),
        bottomColor = Color(0x1A071024),
        rimColor = Color(0x8A93C5FD),
        glowColor = Color(0x443B82F6),
        y0 = 0.82f,
        x1 = 0.36f,
        y1 = 0.77f,
        x2 = 0.68f,
        y2 = 0.86f,
        y3 = 0.83f,
    )
    WallpaperStyle.GLACIER_MORNING -> ForegroundDepthCrestSpec(
        topColor = Color(0x5A7DD3FC),
        bottomColor = Color(0x1AE0F2FE),
        rimColor = Color(0xC0FFFFFF),
        glowColor = Color(0x5438BDF8),
        y0 = 0.84f,
        x1 = 0.32f,
        y1 = 0.78f,
        x2 = 0.70f,
        y2 = 0.88f,
        y3 = 0.81f,
    )
    WallpaperStyle.NORDIC_PINE -> ForegroundDepthCrestSpec(
        topColor = Color(0x56092A23),
        bottomColor = Color(0x1A041310),
        rimColor = Color(0x886EE7B7),
        glowColor = Color(0x4210B981),
        y0 = 0.83f,
        x1 = 0.38f,
        y1 = 0.77f,
        x2 = 0.72f,
        y2 = 0.87f,
        y3 = 0.80f,
    )
    WallpaperStyle.NORDIC_DUNE -> ForegroundDepthCrestSpec(
        topColor = Color(0x5AFDBA74),
        bottomColor = Color(0x1AFFF8EE),
        rimColor = Color(0xBCFFFBEB),
        glowColor = Color(0x50FDA4AF),
        y0 = 0.82f,
        x1 = 0.35f,
        y1 = 0.77f,
        x2 = 0.69f,
        y2 = 0.87f,
        y3 = 0.80f,
    )
    WallpaperStyle.PASTEL_SILK -> ForegroundDepthCrestSpec(
        topColor = Color(0x5AA7F3D0),
        bottomColor = Color(0x1AF8FAFF),
        rimColor = Color(0xC0FFFFFF),
        glowColor = Color(0x54F9A8D4),
        y0 = 0.83f,
        x1 = 0.34f,
        y1 = 0.77f,
        x2 = 0.70f,
        y2 = 0.87f,
        y3 = 0.80f,
    )
    WallpaperStyle.OBSIDIAN_EMBER -> ForegroundDepthCrestSpec(
        topColor = Color(0x582B1018),
        bottomColor = Color(0x1C10070A),
        rimColor = Color(0x90FF9A3C),
        glowColor = Color(0x48E63956),
        y0 = 0.84f,
        x1 = 0.40f,
        y1 = 0.78f,
        x2 = 0.68f,
        y2 = 0.87f,
        y3 = 0.82f,
    )
    WallpaperStyle.AURA_FLOW -> ForegroundDepthCrestSpec(
        topColor = Color(0x521B1348),
        bottomColor = Color(0x18080924),
        rimColor = Color(0x8EC084FC),
        glowColor = Color(0x48EC4899),
        y0 = 0.83f,
        x1 = 0.30f,
        y1 = 0.77f,
        x2 = 0.68f,
        y2 = 0.86f,
        y3 = 0.79f,
    )
    WallpaperStyle.IRIDESCENT_STRATA -> ForegroundDepthCrestSpec(
        topColor = Color(0x54111D40),
        bottomColor = Color(0x1A060B1E),
        rimColor = Color(0x9067E8F9),
        glowColor = Color(0x46F472B6),
        y0 = 0.84f,
        x1 = 0.36f,
        y1 = 0.78f,
        x2 = 0.66f,
        y2 = 0.87f,
        y3 = 0.81f,
    )
    WallpaperStyle.CUSTOM_IMAGE,
    WallpaperStyle.SYSTEM_WALLPAPER,
    -> if (isDarkPalette) {
        ForegroundDepthCrestSpec(
            topColor = Color(0x280A111C),
            bottomColor = Color(0x0E080D14),
            rimColor = Color(0x30FFFFFF),
            glowColor = Color(0x185CC8FF),
            y0 = 0.85f,
            x1 = 0.34f,
            y1 = 0.79f,
            x2 = 0.68f,
            y2 = 0.87f,
            y3 = 0.82f,
        )
    } else {
        ForegroundDepthCrestSpec(
            topColor = Color(0x2CF6F5F0),
            bottomColor = Color(0x10E2E7EC),
            rimColor = Color(0x42FFFFFF),
            glowColor = Color(0x1E0B5C8A),
            y0 = 0.85f,
            x1 = 0.34f,
            y1 = 0.79f,
            x2 = 0.68f,
            y2 = 0.87f,
            y3 = 0.82f,
        )
    }
    }
    if (!prominent) return base
    val isUserOrSystem = style == WallpaperStyle.CUSTOM_IMAGE || style == WallpaperStyle.SYSTEM_WALLPAPER
    return if (isUserOrSystem) {
        base.copy(
            topColor = base.topColor.copy(alpha = (base.topColor.alpha * 1.40f).coerceAtMost(0.38f)),
            bottomColor = base.bottomColor.copy(alpha = (base.bottomColor.alpha * 1.50f).coerceAtMost(0.20f)),
            rimColor = base.rimColor.copy(alpha = (base.rimColor.alpha * 1.35f).coerceAtMost(0.55f)),
            glowColor = base.glowColor.copy(alpha = (base.glowColor.alpha * 1.45f).coerceAtMost(0.32f)),
            y0 = (base.y0 - 0.07f).coerceIn(0.68f, 0.88f),
            y1 = (base.y1 - 0.08f).coerceIn(0.68f, 0.76f),
            y2 = (base.y2 - 0.07f).coerceIn(0.72f, 0.88f),
            y3 = (base.y3 - 0.07f).coerceIn(0.68f, 0.86f),
        )
    } else {
        base.copy(
            topColor = base.topColor.copy(alpha = (base.topColor.alpha * 1.48f).coerceAtMost(0.66f)),
            bottomColor = base.bottomColor.copy(alpha = (base.bottomColor.alpha * 1.85f).coerceAtMost(0.30f)),
            rimColor = base.rimColor.copy(alpha = (base.rimColor.alpha * 1.24f).coerceAtMost(0.96f)),
            glowColor = base.glowColor.copy(alpha = (base.glowColor.alpha * 1.45f).coerceAtMost(0.58f)),
            y0 = (base.y0 - 0.08f).coerceIn(0.68f, 0.88f),
            y1 = (base.y1 - 0.09f).coerceIn(0.68f, 0.74f),
            y2 = (base.y2 - 0.08f).coerceIn(0.72f, 0.88f),
            y3 = (base.y3 - 0.08f).coerceIn(0.68f, 0.86f),
        )
    }
}

internal data class DepthCrestFeatherSpec(
    val horizontalFadeStartFraction: Float = 0.14f,
    val horizontalFadeEndFraction: Float = 0.86f,
    val bottomFadeStartFraction: Float = 0.80f,
    val bottomFadeMidFraction: Float = 0.92f,
    val bottomFadeMidAlpha: Float = 0.38f,
)

internal val PROMINENT_DEPTH_CREST_FEATHER = DepthCrestFeatherSpec()

internal fun computeDepthCrestFeatherAlpha(
    xFraction: Float,
    yFraction: Float,
    prominent: Boolean,
    spec: DepthCrestFeatherSpec = PROMINENT_DEPTH_CREST_FEATHER,
): Float {
    if (!prominent) return 1f
    if (!xFraction.isFinite() || !yFraction.isFinite()) return 0f
    val x = xFraction.coerceIn(0f, 1f)
    val y = yFraction.coerceIn(0f, 1f)
    val horizAlpha = when {
        x <= 0f || x >= 1f -> 0f
        x < spec.horizontalFadeStartFraction -> x / spec.horizontalFadeStartFraction
        x > spec.horizontalFadeEndFraction -> (1f - x) / (1f - spec.horizontalFadeEndFraction)
        else -> 1f
    }
    val vertAlpha = when {
        y <= spec.bottomFadeStartFraction -> 1f
        y >= 1f -> 0f
        y < spec.bottomFadeMidFraction -> {
            val t = (y - spec.bottomFadeStartFraction) / (spec.bottomFadeMidFraction - spec.bottomFadeStartFraction)
            1f + (spec.bottomFadeMidAlpha - 1f) * t
        }
        else -> {
            val t = (y - spec.bottomFadeMidFraction) / (1f - spec.bottomFadeMidFraction)
            spec.bottomFadeMidAlpha * (1f - t)
        }
    }
    return (horizAlpha * vertAlpha).coerceIn(0f, 1f)
}

/**
 * Translucent luminous atmospheric foreground ridge anchored within the bottom 28% (or bottom ~32%
 * when [prominentDepthCrest] is enabled) of its bounds so it layers cleanly across the lower
 * atmospheric rim of the Page 1 Depth Clock and Smart Glance header while preserving crisp text
 * legibility. No-op for [WallpaperStyle.SYSTEM_WALLPAPER] or when [potatoMode] is enabled.
 */
@Composable
fun ProceduralWallpaperForegroundDepthLayer(
    style: WallpaperStyle,
    potatoMode: Boolean = false,
    parallaxFraction: Float = 0f,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    modifier: Modifier = Modifier,
    prominentDepthCrest: Boolean = false,
    parallaxFractionProvider: (() -> Float)? = null,
    tiltXProvider: (() -> Float)? = null,
    tiltYProvider: (() -> Float)? = null,
) {
    if (potatoMode || style == WallpaperStyle.SYSTEM_WALLPAPER) {
        return
    }

    val reduceMotion = AuroraTheme.reduceMotion
    val isDarkPalette = AuroraTheme.palette.isDark
    val densityObj = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val spec = remember(style, isDarkPalette, prominentDepthCrest) {
        foregroundDepthCrestSpecFor(
            style = style,
            isDarkPalette = isDarkPalette,
            prominent = prominentDepthCrest,
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val vpW = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        val vpH = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
        if (vpW <= 0 || vpH <= 0) return@BoxWithConstraints

        val densityValue = densityObj.density
        val densityBucket = (densityValue * 10f).roundToInt()
        val motionAllowed = !reduceMotion
        val crestKey = "crest|$style|${vpW}x${vpH}|d$densityBucket|dark$isDarkPalette|prom$prominentDepthCrest|m$motionAllowed"

        val cached = remember(crestKey) {
            ProceduralWallpaperBitmapCaches.getCrest(crestKey)
        }
        val rendered = produceState<CachedForegroundCrestEntry?>(
            initialValue = cached,
            key1 = crestKey,
        ) {
            if (cached != null) {
                value = cached
                return@produceState
            }
            val built = withContext(Dispatchers.Default) {
                val maxDyRatio = if (prominentDepthCrest) 0.042f else 0.035f
                val padX = if (!prominentDepthCrest && motionAllowed) {
                    val maxOffsets = computeDepthPlaneOffsets(
                        parallaxFraction = 1f,
                        tiltX = 1f,
                        tiltY = 1f,
                        widthPx = vpW.toFloat(),
                        heightPx = vpH.toFloat(),
                        density = densityValue,
                        depthEffectEnabled = true,
                    )
                    ceil(abs(maxOffsets.foregroundX) + 4f * densityValue).toInt()
                } else {
                    0
                }
                val padY = if (!prominentDepthCrest && motionAllowed) {
                    ceil(vpH * maxDyRatio + 4f * densityValue).toInt()
                } else {
                    0
                }
                val maxSide = maxOf(vpW + padX * 2, vpH + padY * 2).coerceAtLeast(1)
                val renderScale = minOf(0.50f, 540f / maxSide.toFloat()).coerceIn(0.30f, 0.55f)
                val bmpW = ((vpW + padX * 2) * renderScale).roundToInt().coerceAtLeast(1)
                val bmpH = ((vpH + padY * 2) * renderScale).roundToInt().coerceAtLeast(1)
                val outBitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val img = outBitmap.asImageBitmap()
                val scaledW = vpW * renderScale
                val scaledH = vpH * renderScale
                val scaledPadX = padX * renderScale
                val scaledPadY = padY * renderScale
                val scaledDensity = (densityValue * renderScale).coerceAtLeast(0.5f)
                val ridgePath = Path()
                val crestRimPath = Path()

                CanvasDrawScope().draw(
                    density = Density(scaledDensity),
                    layoutDirection = layoutDirection,
                    canvas = ComposeCanvas(img),
                    size = Size(bmpW.toFloat(), bmpH.toFloat()),
                ) {
                    translate(left = scaledPadX, top = scaledPadY) {
                        val y0 = scaledH * spec.y0
                        val x1 = scaledW * spec.x1
                        val y1 = scaledH * spec.y1
                        val x2 = scaledW * spec.x2
                        val y2 = scaledH * spec.y2
                        val y3 = scaledH * spec.y3

                        ridgePath.buildParallaxCubicRidge(
                            w = scaledW,
                            h = scaledH,
                            y0 = y0,
                            x1 = x1,
                            y1 = y1,
                            x2 = x2,
                            y2 = y2,
                            y3 = y3,
                            dx = 0f,
                            overscan = scaledPadX,
                            dy = 0f,
                            overscanY = scaledPadY,
                        )
                        val gradientStartY = scaledH * if (prominentDepthCrest) 0.66f else 0.72f
                        val ridgeFillColors = if (prominentDepthCrest) {
                            listOf(
                                spec.topColor,
                                spec.topColor.copy(alpha = (spec.topColor.alpha * 0.64f).coerceAtLeast(spec.bottomColor.alpha)),
                                spec.bottomColor,
                            )
                        } else {
                            listOf(spec.topColor, spec.bottomColor)
                        }
                        drawPath(
                            path = ridgePath,
                            brush = Brush.verticalGradient(
                                colors = ridgeFillColors,
                                startY = gradientStartY,
                                endY = scaledH + scaledPadY,
                            ),
                        )

                        crestRimPath.buildParallaxCubicCrestLine(
                            w = scaledW,
                            h = scaledH,
                            y0 = y0,
                            x1 = x1,
                            y1 = y1,
                            x2 = x2,
                            y2 = y2,
                            y3 = y3,
                            dx = 0f,
                            overscan = scaledPadX,
                            dy = 0f,
                            overscanY = scaledPadY,
                        )
                        val startX = -scaledPadX
                        val endX = scaledW + scaledPadX
                        if (prominentDepthCrest) {
                            drawPath(
                                path = crestRimPath,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        spec.glowColor.copy(alpha = spec.glowColor.alpha * 0.55f),
                                        spec.glowColor.copy(alpha = spec.glowColor.alpha * 0.55f),
                                        Color.Transparent,
                                    ),
                                    startX = startX,
                                    endX = endX,
                                ),
                                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        drawPath(
                            path = crestRimPath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, spec.glowColor, spec.glowColor, Color.Transparent),
                                startX = startX,
                                endX = endX,
                            ),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawPath(
                            path = crestRimPath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, spec.rimColor, spec.rimColor, Color.Transparent),
                                startX = startX,
                                endX = endX,
                            ),
                            style = Stroke(
                                width = (if (prominentDepthCrest) 1.5f else 1.4f).dp.toPx(),
                                cap = StrokeCap.Round,
                            ),
                        )
                        if (prominentDepthCrest) {
                            val feather = PROMINENT_DEPTH_CREST_FEATHER
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    feather.horizontalFadeStartFraction to Color.Black,
                                    feather.horizontalFadeEndFraction to Color.Black,
                                    1f to Color.Transparent,
                                    startX = 0f,
                                    endX = scaledW,
                                ),
                                topLeft = Offset.Zero,
                                size = Size(scaledW, scaledH),
                                blendMode = BlendMode.DstIn,
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Black,
                                    feather.bottomFadeStartFraction to Color.Black,
                                    feather.bottomFadeMidFraction to Color.Black.copy(alpha = feather.bottomFadeMidAlpha),
                                    1f to Color.Transparent,
                                    startY = 0f,
                                    endY = scaledH,
                                ),
                                topLeft = Offset.Zero,
                                size = Size(scaledW, scaledH),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                }
                img.prepareToDraw()
                CachedForegroundCrestEntry(
                    bitmap = img,
                    padXViewportPx = padX,
                    padYViewportPx = padY,
                )
            }
            ProceduralWallpaperBitmapCaches.putCrest(crestKey, built)
            value = built
        }.value

        val active = cached ?: rendered ?: return@BoxWithConstraints
        val fullW = with(densityObj) { (vpW + active.padXViewportPx * 2).toDp() }
        val fullH = with(densityObj) { (vpH + active.padYViewportPx * 2).toDp() }
        val maxDyRatio = if (prominentDepthCrest) 0.042f else 0.035f

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Spacer(
                modifier = Modifier
                    .requiredSize(width = fullW, height = fullH)
                    .graphicsLayer {
                        if (!motionAllowed) {
                            translationX = 0f
                            translationY = 0f
                        } else {
                            val pf = resolveMotionScalar(true, parallaxFractionProvider?.invoke() ?: parallaxFraction)
                            val tx = resolveMotionScalar(true, tiltXProvider?.invoke() ?: tiltX)
                            val ty = resolveMotionScalar(true, tiltYProvider?.invoke() ?: tiltY)
                            if (pf == 0f && tx == 0f && ty == 0f) {
                                translationX = 0f
                                translationY = 0f
                            } else {
                                val depth = computeDepthPlaneOffsets(
                                    parallaxFraction = pf,
                                    tiltX = tx,
                                    tiltY = ty,
                                    widthPx = vpW.toFloat(),
                                    heightPx = vpH.toFloat(),
                                    density = densityValue,
                                    depthEffectEnabled = true,
                                )
                                val maxTx = if (prominentDepthCrest) {
                                    vpW * 0.08f
                                } else {
                                    active.padXViewportPx.toFloat()
                                }
                                translationX = depth.foregroundX.coerceIn(-maxTx, maxTx)
                                translationY = depth.foregroundY.coerceIn(-vpH * maxDyRatio, vpH * maxDyRatio)
                            }
                        }
                    }
                    .drawBehind {
                        drawImage(
                            image = active.bitmap,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Low,
                        )
                    },
            )
        }
    }
}

private fun Path.buildParallaxCubicRidge(
    w: Float,
    h: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    y3: Float,
    dx: Float,
    overscan: Float,
    dy: Float = 0f,
    overscanY: Float = 0f,
) {
    rewind()
    val bottomY = h + overscanY
    if (overscan <= 0f && dx == 0f && dy == 0f && overscanY <= 0f) {
        moveTo(0f, y0)
        cubicTo(x1, y1, x2, y2, w, y3)
        lineTo(w, h)
        lineTo(0f, h)
        close()
        return
    }
    // Extend past [0, w] with C1 tangent continuity so 2D shifts never show seams or gaps.
    val sy0 = y0 + dy
    val sy1 = y1 + dy
    val sy2 = y2 + dy
    val sy3 = y3 + dy
    val leftX = -overscan + dx
    val rightX = w + overscan + dx
    val leftSlope = (sy1 - sy0) / x1.coerceAtLeast(1f)
    val leftEdgeY = (sy0 - leftSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomY)
    val rightSlope = (sy3 - sy2) / (w - x2).coerceAtLeast(1f)
    val rightEdgeY = (sy3 + rightSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomY)

    moveTo(leftX, leftEdgeY)
    quadraticTo(-overscan * 0.5f + dx, leftEdgeY, dx, sy0)
    cubicTo(x1 + dx, sy1, x2 + dx, sy2, w + dx, sy3)
    quadraticTo(w + overscan * 0.5f + dx, rightEdgeY, rightX, rightEdgeY)
    lineTo(rightX, bottomY)
    lineTo(leftX, bottomY)
    close()
}

private fun Path.buildParallaxCubicCrestLine(
    w: Float,
    h: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    y3: Float,
    dx: Float,
    overscan: Float,
    dy: Float = 0f,
    overscanY: Float = 0f,
) {
    rewind()
    val bottomY = h + overscanY
    if (overscan <= 0f && dx == 0f && dy == 0f && overscanY <= 0f) {
        moveTo(0f, y0)
        cubicTo(x1, y1, x2, y2, w, y3)
        return
    }
    val sy0 = y0 + dy
    val sy1 = y1 + dy
    val sy2 = y2 + dy
    val sy3 = y3 + dy
    val leftX = -overscan + dx
    val rightX = w + overscan + dx
    val leftSlope = (sy1 - sy0) / x1.coerceAtLeast(1f)
    val leftEdgeY = (sy0 - leftSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomY)
    val rightSlope = (sy3 - sy2) / (w - x2).coerceAtLeast(1f)
    val rightEdgeY = (sy3 + rightSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomY)

    moveTo(leftX, leftEdgeY)
    quadraticTo(-overscan * 0.5f + dx, leftEdgeY, dx, sy0)
    cubicTo(x1 + dx, sy1, x2 + dx, sy2, w + dx, sy3)
    quadraticTo(w + overscan * 0.5f + dx, rightEdgeY, rightX, rightEdgeY)
}

private fun Path.buildParallaxCubicRibbon(
    w: Float,
    h: Float,
    topY0: Float,
    topX1: Float,
    topY1: Float,
    topX2: Float,
    topY2: Float,
    topY3: Float,
    botY0: Float,
    botX1: Float,
    botY1: Float,
    botX2: Float,
    botY2: Float,
    botY3: Float,
    dx: Float,
    overscan: Float,
    dy: Float = 0f,
    overscanY: Float = 0f,
) {
    rewind()
    if (overscan <= 0f && dx == 0f && dy == 0f && overscanY <= 0f) {
        moveTo(0f, topY0)
        cubicTo(topX1, topY1, topX2, topY2, w, topY3)
        lineTo(w, botY0)
        cubicTo(botX1, botY1, botX2, botY2, 0f, botY3)
        close()
        return
    }
    val bottomBound = h + overscanY
    val sTopY0 = topY0 + dy
    val sTopY1 = topY1 + dy
    val sTopY2 = topY2 + dy
    val sTopY3 = topY3 + dy
    val sBotY0 = botY0 + dy
    val sBotY1 = botY1 + dy
    val sBotY2 = botY2 + dy
    val sBotY3 = botY3 + dy

    val leftX = -overscan + dx
    val rightX = w + overscan + dx
    val topLeftSlope = (sTopY1 - sTopY0) / topX1.coerceAtLeast(1f)
    val topLeftEdgeY = (sTopY0 - topLeftSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomBound)
    val topRightSlope = (sTopY3 - sTopY2) / (w - topX2).coerceAtLeast(1f)
    val topRightEdgeY = (sTopY3 + topRightSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomBound)

    val botRightSlope = (sBotY0 - sBotY1) / (w - botX1).coerceAtLeast(1f)
    val botRightEdgeY = (sBotY0 + botRightSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomBound)
    val botLeftSlope = (sBotY3 - sBotY2) / botX2.coerceAtLeast(1f)
    val botLeftEdgeY = (sBotY3 + botLeftSlope * (overscan * 0.5f)).coerceIn(-overscanY, bottomBound)

    moveTo(leftX, topLeftEdgeY)
    quadraticTo(-overscan * 0.5f + dx, topLeftEdgeY, dx, sTopY0)
    cubicTo(topX1 + dx, sTopY1, topX2 + dx, sTopY2, w + dx, sTopY3)
    quadraticTo(w + overscan * 0.5f + dx, topRightEdgeY, rightX, topRightEdgeY)
    lineTo(rightX, botRightEdgeY)
    quadraticTo(w + overscan * 0.5f + dx, botRightEdgeY, w + dx, sBotY0)
    cubicTo(botX1 + dx, sBotY1, botX2 + dx, sBotY2, dx, sBotY3)
    quadraticTo(-overscan * 0.5f + dx, botLeftEdgeY, leftX, botLeftEdgeY)
    close()
}

internal data class PotatoWallpaperSpec(
    val baseColors: List<Color>,
    val bloomColor: Color,
    val bloomX: Float,
    val bloomY: Float,
)

internal fun potatoWallpaperSpecFor(style: WallpaperStyle): PotatoWallpaperSpec = when (style) {
    WallpaperStyle.SOLAR_FLARE -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF150624), Color(0xFF4D163C), Color(0xFF8A3FFC), Color(0xFF1C0922)),
        bloomColor = Color(0x9EFFB347),
        bloomX = 0.78f,
        bloomY = 0.24f,
    )
    WallpaperStyle.MIDNIGHT_AURORA -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF030510), Color(0xFF0C2244), Color(0xFF132D46), Color(0xFF030714)),
        bloomColor = Color(0x8E2DD4BF),
        bloomX = 0.72f,
        bloomY = 0.36f,
    )
    WallpaperStyle.IVORY_MIST -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFFFFFBF2), Color(0xFFFDE68A), Color(0xFFFECDD3), Color(0xFFDBEAFE)),
        bloomColor = Color(0x80FFFFFF),
        bloomX = 0.74f,
        bloomY = 0.28f,
    )
    WallpaperStyle.GLACIER_MORNING -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFFF0F9FF), Color(0xFFBAE6FD), Color(0xFFCFFAFE), Color(0xFFE0E7FF)),
        bloomColor = Color(0x8838BDF8),
        bloomX = 0.78f,
        bloomY = 0.24f,
    )
    WallpaperStyle.NORDIC_DUNE -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFFFFF8EE), Color(0xFFFED7AA), Color(0xFFFECDD3), Color(0xFFFEF3C7)),
        bloomColor = Color(0x90FDBA74),
        bloomX = 0.78f,
        bloomY = 0.24f,
    )
    WallpaperStyle.PASTEL_SILK -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFFF8FAFF), Color(0xFFBAE6FD), Color(0xFFFBCFE8), Color(0xFFD1FAE5)),
        bloomColor = Color(0x8CF9A8D4),
        bloomX = 0.78f,
        bloomY = 0.38f,
    )
    WallpaperStyle.SLATE_HORIZON -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF071024), Color(0xFF1D3B73), Color(0xFF3B82F6), Color(0xFF091227)),
        bloomColor = Color(0x8A818CF8),
        bloomX = 0.76f,
        bloomY = 0.36f,
    )
    WallpaperStyle.NORDIC_PINE -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF041310), Color(0xFF0D3D35), Color(0xFF10B981), Color(0xFF051613)),
        bloomColor = Color(0x846EE7B7),
        bloomX = 0.76f,
        bloomY = 0.40f,
    )
    WallpaperStyle.OBSIDIAN_EMBER -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF12080B), Color(0xFF421520), Color(0xFF8B3D7B), Color(0xFF10070A)),
        bloomColor = Color(0x98FF9A3C),
        bloomX = 0.66f,
        bloomY = 0.60f,
    )
    WallpaperStyle.AURA_FLOW -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF080924), Color(0xFF3B1A6E), Color(0xFF6B1E5C), Color(0xFF0A102B)),
        bloomColor = Color(0x9238BDF8),
        bloomX = 0.26f,
        bloomY = 0.76f,
    )
    WallpaperStyle.IRIDESCENT_STRATA -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF060B1E), Color(0xFF153459), Color(0xFF3A1D5C), Color(0xFF080D1F)),
        bloomColor = Color(0x8C22D3EE),
        bloomX = 0.24f,
        bloomY = 0.26f,
    )
    WallpaperStyle.BOREALIS_TWILIGHT,
    WallpaperStyle.CUSTOM_IMAGE,
    WallpaperStyle.SYSTEM_WALLPAPER,
    -> PotatoWallpaperSpec(
        baseColors = listOf(Color(0xFF040A1A), Color(0xFF0C2E4C), Color(0xFF143C66), Color(0xFF071128)),
        bloomColor = Color(0x961AD6E8),
        bloomX = 0.78f,
        bloomY = 0.24f,
    )
}

private fun decodeDownsampledAndroidBitmap(path: String, maxDimension: Int): Bitmap? {
    return runCatching {
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        var sample = 1
        while (boundsOpts.outWidth / sample > maxDimension || boundsOpts.outHeight / sample > maxDimension) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }.getOrNull()
}

private fun decodeDownsampledWallpaper(path: String, maxDimension: Int): ImageBitmap? {
    return decodeDownsampledAndroidBitmap(path, maxDimension)?.asImageBitmap()
}
