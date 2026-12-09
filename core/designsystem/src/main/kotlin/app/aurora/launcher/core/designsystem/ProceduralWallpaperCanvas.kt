package app.aurora.launcher.core.designsystem

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import app.aurora.launcher.core.model.WallpaperStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private const val MAX_DIM_ALPHA = 0.55f
private const val PREVIEW_CACHE_THRESHOLD_PX = 600
internal const val PARALLAX_BACK_MAX_DP = 18f
internal const val PARALLAX_MID_MAX_DP = 38f
internal const val PARALLAX_FOREGROUND_MAX_DP = 56f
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

/**
 * Releases cached in-memory custom wallpaper bitmaps (e.g. on memory trim or custom photo removal).
 */
fun evictWallpaperBitmapCache() {
    WallpaperBitmapCache.clear()
}

/**
 * Draws Aurora's original zero-copyright atmospheric-Nordic backdrops, a downsampled user image
 * for Strategy A blur, or a transparent pass-through (with optional dimming scrim) for Strategy B
 * system/live wallpapers.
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
) {
    val clampedDim = dimAlpha.coerceIn(0f, MAX_DIM_ALPHA)
    val reduceMotion = AuroraTheme.reduceMotion
    val parallaxAllowed = !potatoMode && !reduceMotion
    val effectiveFraction = if (parallaxAllowed && parallaxFraction.isFinite()) {
        parallaxFraction.coerceIn(-1f, 1f)
    } else {
        0f
    }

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
            val targetDimension = maxDecodeDimension ?: if (potatoMode) 800 else 1600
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
                    val targetScale = if (effectiveFraction != 0f) CUSTOM_IMAGE_PARALLAX_SCALE else 1f
                    val animatedScaleState = animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = tween(durationMillis = 180),
                        label = "customWallpaperParallaxScale",
                    )
                    Box(
                        modifier = modifier
                            .fillMaxSize()
                            .clipToBounds(),
                    ) {
                        Image(
                            bitmap = effectiveState.bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val w = size.width
                                    if (!parallaxAllowed || w <= 0f) {
                                        scaleX = 1f
                                        scaleY = 1f
                                        translationX = 0f
                                    } else if (effectiveFraction == 0f) {
                                        val settledScale = animatedScaleState.value
                                        scaleX = settledScale
                                        scaleY = settledScale
                                        translationX = 0f
                                    } else {
                                        val offsets = computeParallaxOffsets(
                                            fraction = effectiveFraction,
                                            widthPx = w,
                                            density = density,
                                        )
                                        // Keep scale above the horizontal translation requirement so edges never expose.
                                        val minRequiredScale = 1f + (abs(offsets.customImageTranslationPx) * 2f / w) + 0.004f
                                        val scale = maxOf(animatedScaleState.value, minRequiredScale)
                                            .coerceAtMost(CUSTOM_IMAGE_PARALLAX_SCALE)
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offsets.customImageTranslationPx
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
        val gradientColors = remember(style) { potatoGradientFor(style) }
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(brush = Brush.verticalGradient(colors = gradientColors))
            if (clampedDim > 0f) {
                drawRect(color = Color.Black.copy(alpha = clampedDim))
            }
        }
        return
    }

    val path1 = remember { Path() }
    val path2 = remember { Path() }
    val path3 = remember { Path() }
    val path4 = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer(),
    ) {
        val w = size.width
        val h = size.height
        val parallax = if (effectiveFraction != 0f) {
            computeParallaxOffsets(
                fraction = effectiveFraction,
                widthPx = w,
                density = density,
            )
        } else {
            ParallaxOffsets.Zero
        }
        val backDx = parallax.backPx
        val midDx = parallax.midPx
        val midFrontDx = (parallax.midPx + parallax.foregroundPx) * 0.5f
        val fgDx = parallax.foregroundPx
        val overscan = parallax.overscanPx

        when (style) {
            WallpaperStyle.BOREALIS_TWILIGHT,
            WallpaperStyle.CUSTOM_IMAGE,
            WallpaperStyle.SYSTEM_WALLPAPER,
            -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF090E16),
                            Color(0xFF0F1A28),
                            Color(0xFF142638),
                            Color(0xFF0B121B),
                        ),
                    ),
                )
                // Northern-sky atmospheric veil
                path1.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.28f,
                    topX1 = w * 0.28f,
                    topY1 = h * 0.16f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.38f,
                    topY3 = h * 0.22f,
                    botY0 = h * 0.56f,
                    botX1 = w * 0.65f,
                    botY1 = h * 0.66f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.44f,
                    botY3 = h * 0.58f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x001D6B8C),
                            Color(0x421D6B8C),
                            Color(0x2438A3B8),
                            Color(0x00142638),
                        ),
                        startY = h * 0.14f,
                        endY = h * 0.66f,
                    ),
                )
                val borealisGlowCenter = Offset(w * 0.76f + backDx, h * 0.24f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x285CC8FF), Color.Transparent),
                        center = borealisGlowCenter,
                        radius = w * 0.65f,
                    ),
                    center = borealisGlowCenter,
                    radius = w * 0.65f,
                )
                // Grounding twilight ridge
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.80f,
                    x1 = w * 0.36f,
                    y1 = h * 0.74f,
                    x2 = w * 0.72f,
                    y2 = h * 0.84f,
                    y3 = h * 0.77f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(path = path2, color = Color(0x48070B12))
            }

            WallpaperStyle.IVORY_MIST -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFE7EDF2),
                            Color(0xFFF6F5F0),
                            Color(0xFFEFECE4),
                            Color(0xFFE2E7EC),
                        ),
                    ),
                )
                // Soft Borealis Sky morning wash
                val ivoryWashCenter = Offset(w * 0.22f + backDx, h * 0.20f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x280B5C8A), Color(0x0C5CC8FF), Color.Transparent),
                        center = ivoryWashCenter,
                        radius = w * 0.82f,
                    ),
                    center = ivoryWashCenter,
                    radius = w * 0.82f,
                )
                // Warm sunlit ivory horizon glow
                val ivorySunCenter = Offset(w * 0.78f + backDx, h * 0.42f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x66FFFFFF), Color.Transparent),
                        center = ivorySunCenter,
                        radius = w * 0.70f,
                    ),
                    center = ivorySunCenter,
                    radius = w * 0.70f,
                )
                // Distant pale Nordic mist ridge
                path1.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.64f,
                    x1 = w * 0.30f,
                    y1 = h * 0.58f,
                    x2 = w * 0.68f,
                    y2 = h * 0.68f,
                    y3 = h * 0.61f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x52C9D7E2), Color(0x28DCE4EA)),
                        startY = h * 0.58f,
                        endY = h,
                    ),
                )
                // Foreground warm stone-ivory veil
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.78f,
                    x1 = w * 0.42f,
                    y1 = h * 0.73f,
                    x2 = w * 0.74f,
                    y2 = h * 0.83f,
                    y3 = h * 0.76f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path2,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x55B9C9D6), Color(0x38D6DFE6)),
                        startY = h * 0.73f,
                        endY = h,
                    ),
                )
            }

            WallpaperStyle.SLATE_HORIZON -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF111822),
                            Color(0xFF1B2635),
                            Color(0xFF28384B),
                            Color(0xFF121923),
                        ),
                    ),
                )
                // Subtle cool horizon atmospheric band
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x229BB8D0),
                            Color(0x105CC8FF),
                            Color.Transparent,
                        ),
                        startY = h * 0.40f,
                        endY = h * 0.72f,
                    ),
                )
                // Distant fjord silhouette
                path1.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.64f,
                    x1 = w * 0.28f,
                    y1 = h * 0.58f,
                    x2 = w * 0.66f,
                    y2 = h * 0.67f,
                    y3 = h * 0.60f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x6616212E), Color(0x990D131C)),
                        startY = h * 0.58f,
                        endY = h,
                    ),
                )
                // Foreground slate ridge
                path2.buildParallaxQuadraticRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.77f,
                    cx = w * 0.44f,
                    cy = h * 0.70f,
                    y2 = h * 0.80f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path2,
                    color = Color(0x8A0B1017),
                )
            }

            WallpaperStyle.GLACIER_MORNING -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFD9E7F2),
                            Color(0xFFECF4FA),
                            Color(0xFFF6FAFC),
                            Color(0xFFDCE9F2),
                        ),
                    ),
                )
                // Crisp Arctic daylight halo
                val glacierHaloCenter = Offset(w * 0.74f + backDx, h * 0.22f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x70FFFFFF), Color(0x2A5CC8FF), Color.Transparent),
                        center = glacierHaloCenter,
                        radius = w * 0.78f,
                    ),
                    center = glacierHaloCenter,
                    radius = w * 0.78f,
                )
                // Glacial mist ribbon
                path1.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.34f,
                    topX1 = w * 0.32f,
                    topY1 = h * 0.26f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.42f,
                    topY3 = h * 0.31f,
                    botY0 = h * 0.54f,
                    botX1 = w * 0.64f,
                    botY1 = h * 0.60f,
                    botX2 = w * 0.34f,
                    botY2 = h * 0.46f,
                    botY3 = h * 0.52f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x000B5C8A), Color(0x1E0B5C8A), Color(0x00FFFFFF)),
                        startY = h * 0.26f,
                        endY = h * 0.60f,
                    ),
                )
                // Pale ice shelf strata 1
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.67f,
                    x1 = w * 0.38f,
                    y1 = h * 0.60f,
                    x2 = w * 0.66f,
                    y2 = h * 0.72f,
                    y3 = h * 0.64f,
                    dx = midFrontDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path2,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x5CB9D3E6), Color(0x30D8E8F4)),
                        startY = h * 0.60f,
                        endY = h,
                    ),
                )
                // Pale ice shelf strata 2
                path3.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.80f,
                    x1 = w * 0.34f,
                    y1 = h * 0.75f,
                    x2 = w * 0.72f,
                    y2 = h * 0.85f,
                    y3 = h * 0.78f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path3,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x66A1C2DA), Color(0x45C9DEEC)),
                        startY = h * 0.75f,
                        endY = h,
                    ),
                )
            }

            WallpaperStyle.NORDIC_PINE -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF07100E),
                            Color(0xFF0C1D19),
                            Color(0xFF132C25),
                            Color(0xFF081411),
                        ),
                    ),
                )
                // Pale northern moonlight through pine canopy mist
                val pineMoonCenter = Offset(w * 0.26f + backDx, h * 0.20f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x269AE6D1), Color(0x102D8A74), Color.Transparent),
                        center = pineMoonCenter,
                        radius = w * 0.72f,
                    ),
                    center = pineMoonCenter,
                    radius = w * 0.72f,
                )
                // Forest valley mist veil
                path1.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.42f,
                    topX1 = w * 0.34f,
                    topY1 = h * 0.33f,
                    topX2 = w * 0.66f,
                    topY2 = h * 0.49f,
                    topY3 = h * 0.38f,
                    botY0 = h * 0.64f,
                    botX1 = w * 0.64f,
                    botY1 = h * 0.70f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.56f,
                    botY3 = h * 0.66f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x001F6B5C), Color(0x38287A68), Color(0x1C439E88), Color(0x00081411)),
                        startY = h * 0.33f,
                        endY = h * 0.70f,
                    ),
                )
                // Distant evergreen ridge
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.68f,
                    x1 = w * 0.32f,
                    y1 = h * 0.62f,
                    x2 = w * 0.70f,
                    y2 = h * 0.72f,
                    y3 = h * 0.65f,
                    dx = midFrontDx,
                    overscan = overscan,
                )
                drawPath(path = path2, color = Color(0x660B1A16))
                // Foreground deep boreal pine shadow
                path3.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.80f,
                    x1 = w * 0.40f,
                    y1 = h * 0.75f,
                    x2 = w * 0.74f,
                    y2 = h * 0.84f,
                    y3 = h * 0.77f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(path = path3, color = Color(0x96060F0D))
            }

            WallpaperStyle.NORDIC_DUNE -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFF3EEE5),
                            Color(0xFFF7F4EC),
                            Color(0xFFEDE5D8),
                            Color(0xFFE0D6C6),
                        ),
                    ),
                )
                // Restrained morning sandstone sun wash
                val duneSunCenter = Offset(w * 0.78f + backDx, h * 0.22f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x30C99764), Color(0x12E0B98C), Color.Transparent),
                        center = duneSunCenter,
                        radius = w * 0.76f,
                    ),
                    center = duneSunCenter,
                    radius = w * 0.76f,
                )
                // Warm linen sky highlight
                val duneSkyCenter = Offset(w * 0.24f + backDx, h * 0.36f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x55FFFFFF), Color.Transparent),
                        center = duneSkyCenter,
                        radius = w * 0.68f,
                    ),
                    center = duneSkyCenter,
                    radius = w * 0.68f,
                )
                // Distant coastal dune sweep
                path1.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.63f,
                    x1 = w * 0.34f,
                    y1 = h * 0.56f,
                    x2 = w * 0.68f,
                    y2 = h * 0.68f,
                    y3 = h * 0.60f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x66D6C8B4), Color(0x34E7DEC9)),
                        startY = h * 0.56f,
                        endY = h,
                    ),
                )
                // Foreground sandstone contour
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.77f,
                    x1 = w * 0.36f,
                    y1 = h * 0.72f,
                    x2 = w * 0.70f,
                    y2 = h * 0.83f,
                    y3 = h * 0.75f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path2,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x70C6B69F), Color(0x45DACDB9)),
                        startY = h * 0.72f,
                        endY = h,
                    ),
                )
            }

            WallpaperStyle.OBSIDIAN_EMBER -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0D0C0F),
                            Color(0xFF161318),
                            Color(0xFF23191C),
                            Color(0xFF0B0A0D),
                        ),
                    ),
                )
                // Restrained twilight copper-amber horizon glow
                val emberGlowCenter = Offset(w * 0.52f + backDx, h * 0.60f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x30D98A4E), Color(0x16A64E35), Color.Transparent),
                        center = emberGlowCenter,
                        radius = w * 0.85f,
                    ),
                    center = emberGlowCenter,
                    radius = w * 0.85f,
                )
                // Warm twilight veil ribbon
                path1.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.44f,
                    topX1 = w * 0.32f,
                    topY1 = h * 0.36f,
                    topX2 = w * 0.68f,
                    topY2 = h * 0.52f,
                    topY3 = h * 0.42f,
                    botY0 = h * 0.66f,
                    botX1 = w * 0.66f,
                    botY1 = h * 0.72f,
                    botX2 = w * 0.34f,
                    botY2 = h * 0.58f,
                    botY3 = h * 0.65f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x00B85D3B), Color(0x34B85D3B), Color(0x22D98A4E), Color(0x000D0C0F)),
                        startY = h * 0.36f,
                        endY = h * 0.72f,
                    ),
                )
                // Basalt silhouette 1
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.70f,
                    x1 = w * 0.36f,
                    y1 = h * 0.64f,
                    x2 = w * 0.72f,
                    y2 = h * 0.74f,
                    y3 = h * 0.68f,
                    dx = midFrontDx,
                    overscan = overscan,
                )
                drawPath(path = path2, color = Color(0x70120F14))
                // Basalt silhouette 2
                path3.buildParallaxQuadraticRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.81f,
                    cx = w * 0.48f,
                    cy = h * 0.76f,
                    y2 = h * 0.83f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(path = path3, color = Color(0xA609080B))
            }

            WallpaperStyle.AURA_FLOW -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF060913),
                            Color(0xFF0C1322),
                            Color(0xFF142036),
                            Color(0xFF080C16),
                        ),
                    ),
                )
                // Restrained northern horizon ribbons (Borealis Sky & Emerald veil per DESIGN.md)
                path1.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.18f,
                    topX1 = w * 0.35f,
                    topY1 = h * 0.08f,
                    topX2 = w * 0.75f,
                    topY2 = h * 0.32f,
                    topY3 = h * 0.20f,
                    botY0 = h * 0.46f,
                    botX1 = w * 0.65f,
                    botY1 = h * 0.58f,
                    botX2 = w * 0.25f,
                    botY2 = h * 0.36f,
                    botY3 = h * 0.48f,
                    dx = backDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x000B5C8A),
                            Color(0x400B5C8A),
                            Color(0x2810B981),
                            Color(0x00000000),
                        ),
                        startY = h * 0.10f,
                        endY = h * 0.55f,
                    ),
                )

                path2.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.52f,
                    topX1 = w * 0.30f,
                    topY1 = h * 0.38f,
                    topX2 = w * 0.70f,
                    topY2 = h * 0.62f,
                    topY3 = h * 0.45f,
                    botY0 = h * 0.72f,
                    botX1 = w * 0.68f,
                    botY1 = h * 0.84f,
                    botX2 = w * 0.32f,
                    botY2 = h * 0.68f,
                    botY3 = h * 0.78f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path2,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x005CC8FF),
                            Color(0x355CC8FF),
                            Color(0x200B5C8A),
                            Color(0x00000000),
                        ),
                        startY = h * 0.40f,
                        endY = h * 0.80f,
                    ),
                )

                path3.buildParallaxCubicRibbon(
                    w = w,
                    h = h,
                    topY0 = h * 0.38f,
                    topX1 = w * 0.40f,
                    topY1 = h * 0.30f,
                    topX2 = w * 0.60f,
                    topY2 = h * 0.48f,
                    topY3 = h * 0.35f,
                    botY0 = h * 0.44f,
                    botX1 = w * 0.60f,
                    botY1 = h * 0.54f,
                    botX2 = w * 0.40f,
                    botY2 = h * 0.38f,
                    botY3 = h * 0.45f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path3,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x001D6B8C),
                            Color(0x281D6B8C),
                            Color(0x18142638),
                            Color(0x00000000),
                        ),
                        startY = h * 0.30f,
                        endY = h * 0.50f,
                    ),
                )
            }

            WallpaperStyle.IRIDESCENT_STRATA -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF080C14),
                            Color(0xFF0F1726),
                            Color(0xFF090D18),
                        ),
                    ),
                )
                // Spectral Strata Layer 1 (Emerald & Cyan wave)
                path1.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.40f,
                    x1 = w * 0.30f,
                    y1 = h * 0.32f,
                    x2 = w * 0.70f,
                    y2 = h * 0.46f,
                    y3 = h * 0.38f,
                    dx = backDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path1,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x2810B981), Color(0x185CC8FF), Color(0x05080C14)),
                        startY = h * 0.35f,
                        endY = h * 0.70f,
                    ),
                )

                // Spectral Strata Layer 2 (Borealis Cyan & Deep Indigo wave)
                path2.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.55f,
                    x1 = w * 0.35f,
                    y1 = h * 0.65f,
                    x2 = w * 0.65f,
                    y2 = h * 0.48f,
                    y3 = h * 0.58f,
                    dx = midDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path2,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x255CC8FF), Color(0x180B5C8A), Color(0x05080C14)),
                        startY = h * 0.50f,
                        endY = h * 0.85f,
                    ),
                )

                // Spectral Strata Layer 3 (Nordic Twilight wave)
                path3.buildParallaxCubicRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.70f,
                    x1 = w * 0.40f,
                    y1 = h * 0.62f,
                    x2 = w * 0.68f,
                    y2 = h * 0.78f,
                    y3 = h * 0.68f,
                    dx = midFrontDx,
                    overscan = overscan,
                )
                drawPath(
                    path = path3,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x2038A3B8), Color(0x15142638), Color(0x05080C14)),
                        startY = h * 0.65f,
                        endY = h,
                    ),
                )

                // Crest grounding shadow
                path4.buildParallaxQuadraticRidge(
                    w = w,
                    h = h,
                    y0 = h * 0.82f,
                    cx = w * 0.50f,
                    cy = h * 0.76f,
                    y2 = h * 0.84f,
                    dx = fgDx,
                    overscan = overscan,
                )
                drawPath(path = path4, color = Color(0x60090D18))
            }
        }

        if (clampedDim > 0f) {
            drawRect(color = Color.Black.copy(alpha = clampedDim))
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
) {
    rewind()
    if (overscan <= 0f && dx == 0f) {
        moveTo(0f, y0)
        cubicTo(x1, y1, x2, y2, w, y3)
        lineTo(w, h)
        lineTo(0f, h)
        close()
        return
    }
    // Extend past [0, w] with C1 tangent continuity so horizontal shifts never show seams or gaps.
    val leftX = -overscan + dx
    val rightX = w + overscan + dx
    val leftSlope = (y1 - y0) / x1.coerceAtLeast(1f)
    val leftEdgeY = (y0 - leftSlope * (overscan * 0.5f)).coerceIn(0f, h)
    val rightSlope = (y3 - y2) / (w - x2).coerceAtLeast(1f)
    val rightEdgeY = (y3 + rightSlope * (overscan * 0.5f)).coerceIn(0f, h)

    moveTo(leftX, leftEdgeY)
    quadraticTo(-overscan * 0.5f + dx, leftEdgeY, dx, y0)
    cubicTo(x1 + dx, y1, x2 + dx, y2, w + dx, y3)
    quadraticTo(w + overscan * 0.5f + dx, rightEdgeY, rightX, rightEdgeY)
    lineTo(rightX, h)
    lineTo(leftX, h)
    close()
}

private fun Path.buildParallaxQuadraticRidge(
    w: Float,
    h: Float,
    y0: Float,
    cx: Float,
    cy: Float,
    y2: Float,
    dx: Float,
    overscan: Float,
) {
    rewind()
    if (overscan <= 0f && dx == 0f) {
        moveTo(0f, y0)
        quadraticTo(cx, cy, w, y2)
        lineTo(w, h)
        lineTo(0f, h)
        close()
        return
    }
    val leftX = -overscan + dx
    val rightX = w + overscan + dx
    val leftSlope = (cy - y0) / cx.coerceAtLeast(1f)
    val leftEdgeY = (y0 - leftSlope * (overscan * 0.5f)).coerceIn(0f, h)
    val rightSlope = (y2 - cy) / (w - cx).coerceAtLeast(1f)
    val rightEdgeY = (y2 + rightSlope * (overscan * 0.5f)).coerceIn(0f, h)

    moveTo(leftX, leftEdgeY)
    quadraticTo(-overscan * 0.5f + dx, leftEdgeY, dx, y0)
    quadraticTo(cx + dx, cy, w + dx, y2)
    quadraticTo(w + overscan * 0.5f + dx, rightEdgeY, rightX, rightEdgeY)
    lineTo(rightX, h)
    lineTo(leftX, h)
    close()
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
) {
    rewind()
    if (overscan <= 0f && dx == 0f) {
        moveTo(0f, topY0)
        cubicTo(topX1, topY1, topX2, topY2, w, topY3)
        lineTo(w, botY0)
        cubicTo(botX1, botY1, botX2, botY2, 0f, botY3)
        close()
        return
    }
    val leftX = -overscan + dx
    val rightX = w + overscan + dx
    val topLeftSlope = (topY1 - topY0) / topX1.coerceAtLeast(1f)
    val topLeftEdgeY = (topY0 - topLeftSlope * (overscan * 0.5f)).coerceIn(0f, h)
    val topRightSlope = (topY3 - topY2) / (w - topX2).coerceAtLeast(1f)
    val topRightEdgeY = (topY3 + topRightSlope * (overscan * 0.5f)).coerceIn(0f, h)

    val botRightSlope = (botY0 - botY1) / (w - botX1).coerceAtLeast(1f)
    val botRightEdgeY = (botY0 + botRightSlope * (overscan * 0.5f)).coerceIn(0f, h)
    val botLeftSlope = (botY3 - botY2) / botX2.coerceAtLeast(1f)
    val botLeftEdgeY = (botY3 + botLeftSlope * (overscan * 0.5f)).coerceIn(0f, h)

    moveTo(leftX, topLeftEdgeY)
    quadraticTo(-overscan * 0.5f + dx, topLeftEdgeY, dx, topY0)
    cubicTo(topX1 + dx, topY1, topX2 + dx, topY2, w + dx, topY3)
    quadraticTo(w + overscan * 0.5f + dx, topRightEdgeY, rightX, topRightEdgeY)
    lineTo(rightX, botRightEdgeY)
    quadraticTo(w + overscan * 0.5f + dx, botRightEdgeY, w + dx, botY0)
    cubicTo(botX1 + dx, botY1, botX2 + dx, botY2, dx, botY3)
    quadraticTo(-overscan * 0.5f + dx, botLeftEdgeY, leftX, botLeftEdgeY)
    close()
}

private fun potatoGradientFor(style: WallpaperStyle): List<Color> = when (style) {
    WallpaperStyle.IVORY_MIST -> listOf(
        Color(0xFFE9EEF2),
        Color(0xFFF6F5F0),
        Color(0xFFE4E9EE),
    )
    WallpaperStyle.GLACIER_MORNING -> listOf(
        Color(0xFFDCE9F3),
        Color(0xFFF2F7FA),
        Color(0xFFD9E6F0),
    )
    WallpaperStyle.NORDIC_DUNE -> listOf(
        Color(0xFFF2EDE3),
        Color(0xFFF7F4EC),
        Color(0xFFE3DACA),
    )
    WallpaperStyle.SLATE_HORIZON -> listOf(
        Color(0xFF131A24),
        Color(0xFF212E3F),
        Color(0xFF121822),
    )
    WallpaperStyle.NORDIC_PINE -> listOf(
        Color(0xFF07110F),
        Color(0xFF0F241F),
        Color(0xFF081411),
    )
    WallpaperStyle.OBSIDIAN_EMBER -> listOf(
        Color(0xFF0E0C10),
        Color(0xFF21171B),
        Color(0xFF0C0A0E),
    )
    WallpaperStyle.AURA_FLOW -> listOf(
        Color(0xFF060913),
        Color(0xFF101C30),
        Color(0xFF080C16),
    )
    WallpaperStyle.IRIDESCENT_STRATA -> listOf(
        Color(0xFF080C14),
        Color(0xFF101D2D),
        Color(0xFF090D18),
    )
    WallpaperStyle.BOREALIS_TWILIGHT,
    WallpaperStyle.CUSTOM_IMAGE,
    WallpaperStyle.SYSTEM_WALLPAPER,
    -> listOf(
        Color(0xFF090E16),
        Color(0xFF0F1A28),
        Color(0xFF0B121B),
    )
}

private fun decodeDownsampledWallpaper(path: String, maxDimension: Int): ImageBitmap? {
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
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)?.asImageBitmap()
    }.getOrNull()
}
