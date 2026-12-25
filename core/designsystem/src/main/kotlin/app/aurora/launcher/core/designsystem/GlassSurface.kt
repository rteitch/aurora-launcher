package app.aurora.launcher.core.designsystem

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.aurora.launcher.core.model.GlassTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val AURORA_GLASS_AGSL = """
    uniform float2 resolution;
    uniform float cornerRadiusPx;
    uniform half4 baseTint;
    uniform half4 edgeTint;
    uniform half4 accentTint;

    half4 main(float2 fragCoord) {
        float2 size = max(resolution, float2(1.0, 1.0));
        float2 uv = fragCoord / size;
        float2 halfSize = size * 0.5;
        float radius = clamp(cornerRadiusPx, 1.0, min(halfSize.x, halfSize.y));

        // Analytical rounded-capsule SDF so rim refraction follows curved corners cleanly.
        float2 p = fragCoord - halfSize;
        float2 q = abs(p) - (halfSize - float2(radius, radius));
        float sdf = length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - radius;
        float distFromEdge = max(-sdf, 0.0);

        float rimWidth = max(min(size.x, size.y) * 0.12, 4.0);
        float rimNorm = clamp(1.0 - (distFromEdge / rimWidth), 0.0, 1.0);
        float bevelCurve = rimNorm * rimNorm;

        float2 edgeNormal;
        if (q.x > 0.0 && q.y > 0.0) {
            edgeNormal = normalize(q) * sign(p);
        } else if (q.x > q.y) {
            edgeNormal = float2(p.x >= 0.0 ? 1.0 : -1.0, 0.0);
        } else {
            edgeNormal = float2(0.0, p.y >= 0.0 ? 1.0 : -1.0);
        }

        float2 refractedUv = uv - edgeNormal * (bevelCurve * 0.038);
        float topSheen = (1.0 - smoothstep(0.0, 0.38, refractedUv.y)) * 0.14;
        float cornerSheen = (1.0 - smoothstep(0.0, 0.74, length(refractedUv - float2(0.18, 0.06)))) * 0.07;

        // Algebraic x^2.5 Fresnel falloff avoids zero-base exponent NaN risk on mobile GPUs.
        float fresnel = rimNorm * rimNorm * sqrt(max(rimNorm, 0.0));
        float overheadBias = clamp(dot(edgeNormal, float2(-0.16, -0.98)) * 0.5 + 0.5, 0.0, 1.0);
        float rimHighlight = fresnel * (0.12 + 0.22 * overheadBias);

        // Restrained atmospheric-Nordic luminance separation along the outer 12% bevel.
        float outerCoolMask = smoothstep(0.45, 1.0, rimNorm) * (0.04 + 0.05 * overheadBias);
        float innerWarmMask = smoothstep(0.0, 0.55, rimNorm) * (1.0 - smoothstep(0.55, 1.0, rimNorm)) * 0.06;

        half highlightMix = half(clamp(topSheen + cornerSheen + rimHighlight, 0.0, 0.42));
        half3 surfaceRgb = mix(baseTint.rgb, edgeTint.rgb, highlightMix);
        half3 coolRimRgb = mix(edgeTint.rgb, accentTint.rgb, half(0.24));
        half3 warmLipRgb = mix(edgeTint.rgb, half3(1.0, 0.99, 0.96), half(0.18));

        surfaceRgb = mix(surfaceRgb, warmLipRgb, half(innerWarmMask));
        surfaceRgb = mix(surfaceRgb, coolRimRgb, half(outerCoolMask));

        half outAlpha = clamp(baseTint.a + half(topSheen * 0.28 + rimHighlight * 0.42), half(0.0), half(0.92));
        return half4(surfaceRgb * outAlpha, outAlpha);
    }
"""

internal fun shouldRenderGlassBackdropBlur(
    hasBackdropContent: Boolean,
    blurRadiusDp: Int,
    sdkInt: Int,
    tier: GlassTier,
): Boolean = hasBackdropContent &&
    blurRadiusDp > 0 &&
    sdkInt >= Build.VERSION_CODES.S &&
    tier != GlassTier.TIER_C_SOLID

private const val GLASS_CACHE_MAX_BYTES = 1536 * 1024
private const val GLASS_BUCKET_PX = 32
private const val GLASS_MAX_BAKED_SIDE_PX = 512

@OptIn(ExperimentalCoroutinesApi::class)
private val GlassBakeDispatcher = Dispatchers.Default.limitedParallelism(1)

private object GlassSurfaceBitmapCache {
    private val lock = Any()
    private val map = LinkedHashMap<String, ImageBitmap>(8, 0.75f, true)
    private var currentBytes = 0

    private fun sizeOf(bitmap: ImageBitmap): Int =
        (bitmap.width * bitmap.height * 4).coerceAtLeast(1)

    fun get(key: String): ImageBitmap? = synchronized(lock) { map[key] }

    fun put(key: String, bitmap: ImageBitmap) {
        val entryBytes = sizeOf(bitmap)
        synchronized(lock) {
            val previous = map.put(key, bitmap)
            if (previous != null) {
                currentBytes -= sizeOf(previous)
            }
            currentBytes += entryBytes
            val iterator = map.entries.iterator()
            while (currentBytes > GLASS_CACHE_MAX_BYTES && iterator.hasNext()) {
                val eldest = iterator.next()
                if (eldest.key == key && map.size == 1) break
                currentBytes -= sizeOf(eldest.value)
                iterator.remove()
            }
        }
    }

    fun clear() = synchronized(lock) {
        map.clear()
        currentBytes = 0
    }
}

/**
 * Releases cached baked analytical glass textures (e.g. on memory trim).
 */
fun clearGlassSurfaceCache() {
    GlassSurfaceBitmapCache.clear()
}

private inline fun smoothstepFloat(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private inline fun mixFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun quantizeGlassDimension(px: Int): Int =
    (((px.coerceAtLeast(1) + GLASS_BUCKET_PX - 1) / GLASS_BUCKET_PX) * GLASS_BUCKET_PX).coerceAtLeast(GLASS_BUCKET_PX)

/** Off-GPU rasterizer matching [AURORA_GLASS_AGSL] at half resolution to avoid per-frame SkSL cost. */
private fun bakeAnalyticalGlassBitmap(
    quantWidthPx: Int,
    quantHeightPx: Int,
    cornerRadiusPx: Float,
    baseFill: Color,
    edgeTint: Color,
    accentTint: Color,
): ImageBitmap {
    val maxDim = maxOf(quantWidthPx, quantHeightPx).coerceAtLeast(1)
    val scale = minOf(0.5f, GLASS_MAX_BAKED_SIDE_PX.toFloat() / maxDim.toFloat()).coerceIn(0.2f, 0.5f)
    val bmpW = (quantWidthPx * scale).roundToInt().coerceAtLeast(16)
    val bmpH = (quantHeightPx * scale).roundToInt().coerceAtLeast(16)

    val sizeX = bmpW.toFloat()
    val sizeY = bmpH.toFloat()
    val invSizeX = 1f / sizeX
    val invSizeY = 1f / sizeY
    val halfSizeX = sizeX * 0.5f
    val halfSizeY = sizeY * 0.5f
    val maxRadius = minOf(halfSizeX, halfSizeY)
    val radius = (cornerRadiusPx * scale).coerceIn(1f, maxRadius)
    val innerHalfX = halfSizeX - radius
    val innerHalfY = halfSizeY - radius
    val rimWidth = maxOf(minOf(sizeX, sizeY) * 0.12f, 4f * scale)
    val invRimWidth = 1f / rimWidth

    val baseR = baseFill.red
    val baseG = baseFill.green
    val baseB = baseFill.blue
    val baseA = baseFill.alpha

    val edgeR = edgeTint.red
    val edgeG = edgeTint.green
    val edgeB = edgeTint.blue

    val coolRimR = mixFloat(edgeR, accentTint.red, 0.24f)
    val coolRimG = mixFloat(edgeG, accentTint.green, 0.24f)
    val coolRimB = mixFloat(edgeB, accentTint.blue, 0.24f)

    val warmLipR = mixFloat(edgeR, 1.0f, 0.18f)
    val warmLipG = mixFloat(edgeG, 0.99f, 0.18f)
    val warmLipB = mixFloat(edgeB, 0.96f, 0.18f)

    val pixels = IntArray(bmpW * bmpH)
    for (y in 0 until bmpH) {
        val fy = y + 0.5f
        val uvY = fy * invSizeY
        val py = fy - halfSizeY
        val absPy = abs(py)
        val qy = absPy - innerHalfY
        val my = if (qy > 0f) qy else 0f
        val mySq = my * my
        val signPy = if (py >= 0f) 1f else -1f
        val rowOffset = y * bmpW

        for (x in 0 until bmpW) {
            val fx = x + 0.5f
            val uvX = fx * invSizeX
            val px = fx - halfSizeX
            val absPx = abs(px)
            val qx = absPx - innerHalfX
            val mx = if (qx > 0f) qx else 0f

            val maxQ = if (qx > qy) qx else qy
            val sdf = sqrt(mx * mx + mySq) + (if (maxQ < 0f) maxQ else 0f) - radius
            val distFromEdge = if (sdf < 0f) -sdf else 0f

            val rimNorm = (1f - distFromEdge * invRimWidth).coerceIn(0f, 1f)
            val bevelCurve = rimNorm * rimNorm

            val edgeNormalX: Float
            val edgeNormalY: Float
            if (qx > 0f && qy > 0f) {
                val invLen = 1f / sqrt(qx * qx + qy * qy).coerceAtLeast(1e-5f)
                val signPx = if (px >= 0f) 1f else -1f
                edgeNormalX = qx * invLen * signPx
                edgeNormalY = qy * invLen * signPy
            } else if (qx > qy) {
                edgeNormalX = if (px >= 0f) 1f else -1f
                edgeNormalY = 0f
            } else {
                edgeNormalX = 0f
                edgeNormalY = signPy
            }

            val refractAmt = bevelCurve * 0.038f
            val refractedUvX = uvX - edgeNormalX * refractAmt
            val refractedUvY = uvY - edgeNormalY * refractAmt

            val topSheen = (1f - smoothstepFloat(0f, 0.38f, refractedUvY)) * 0.14f
            val dxCorner = refractedUvX - 0.18f
            val dyCorner = refractedUvY - 0.06f
            val cornerSheen = (1f - smoothstepFloat(0f, 0.74f, sqrt(dxCorner * dxCorner + dyCorner * dyCorner))) * 0.07f

            val fresnel = bevelCurve * sqrt(rimNorm)
            val overheadBias = ((edgeNormalX * -0.16f + edgeNormalY * -0.98f) * 0.5f + 0.5f).coerceIn(0f, 1f)
            val rimHighlight = fresnel * (0.12f + 0.22f * overheadBias)

            val outerCoolMask = smoothstepFloat(0.45f, 1f, rimNorm) * (0.04f + 0.05f * overheadBias)
            val innerWarmStep = smoothstepFloat(0.55f, 1f, rimNorm)
            val innerWarmMask = smoothstepFloat(0f, 0.55f, rimNorm) * (1f - innerWarmStep) * 0.06f

            val highlightMix = (topSheen + cornerSheen + rimHighlight).coerceIn(0f, 0.42f)
            var sR = mixFloat(baseR, edgeR, highlightMix)
            var sG = mixFloat(baseG, edgeG, highlightMix)
            var sB = mixFloat(baseB, edgeB, highlightMix)

            sR = mixFloat(sR, warmLipR, innerWarmMask)
            sG = mixFloat(sG, warmLipG, innerWarmMask)
            sB = mixFloat(sB, warmLipB, innerWarmMask)

            sR = mixFloat(sR, coolRimR, outerCoolMask)
            sG = mixFloat(sG, coolRimG, outerCoolMask)
            sB = mixFloat(sB, coolRimB, outerCoolMask)

            val outAlpha = (baseA + topSheen * 0.28f + rimHighlight * 0.42f).coerceIn(0f, 0.92f)
            val aInt = (outAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)
            val rInt = (sR * 255f + 0.5f).toInt().coerceIn(0, 255)
            val gInt = (sG * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bInt = (sB * 255f + 0.5f).toInt().coerceIn(0, 255)
            pixels[rowOffset + x] = (aInt shl 24) or (rInt shl 16) or (gInt shl 8) or bInt
        }
    }

    val androidBitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    androidBitmap.setPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
    val imageBitmap = androidBitmap.asImageBitmap()
    imageBitmap.prepareToDraw()
    return imageBitmap
}

@Composable
private fun BakedOpticalGlassLayer(
    cornerRadius: Dp,
    baseFill: Color,
    edgeTint: Color,
    accentTint: Color,
    bakeDebounceMs: Long,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { cornerRadius.toPx().coerceAtLeast(1f) }
    val cornerBucketPx = cornerRadiusPx.roundToInt()
    val fallbackSheenBrush = remember(baseFill, edgeTint) {
        val topAlpha = (baseFill.alpha + 0.08f).coerceAtMost(0.92f)
        Brush.verticalGradient(
            0f to Color(
                red = mixFloat(baseFill.red, edgeTint.red, 0.16f),
                green = mixFloat(baseFill.green, edgeTint.green, 0.16f),
                blue = mixFloat(baseFill.blue, edgeTint.blue, 0.16f),
                alpha = topAlpha,
            ),
            0.38f to baseFill,
            1f to baseFill,
        )
    }
    val quantizedSizeFlow = remember { MutableStateFlow(IntSize.Zero) }
    val keyPrefix = remember(baseFill, edgeTint, accentTint, cornerBucketPx) {
        "|r$cornerBucketPx|${baseFill.toArgb()}|${edgeTint.toArgb()}|${accentTint.toArgb()}"
    }
    val activeBitmapState = remember(keyPrefix) {
        val initialQuant = quantizedSizeFlow.value
        val seeded = if (initialQuant.width > 0 && initialQuant.height > 0) {
            GlassSurfaceBitmapCache.get("glass|${initialQuant.width}x${initialQuant.height}$keyPrefix")
        } else {
            null
        }
        mutableStateOf(seeded)
    }

    LaunchedEffect(keyPrefix, bakeDebounceMs) {
        quantizedSizeFlow.collectLatest { quantSize ->
            if (quantSize.width <= 0 || quantSize.height <= 0) return@collectLatest
            val key = "glass|${quantSize.width}x${quantSize.height}$keyPrefix"
            val cached = GlassSurfaceBitmapCache.get(key)
            if (cached != null) {
                if (activeBitmapState.value !== cached) {
                    activeBitmapState.value = cached
                }
                return@collectLatest
            }
            val settleDelayMs = if (activeBitmapState.value != null) {
                maxOf(bakeDebounceMs, 140L)
            } else {
                bakeDebounceMs
            }
            if (settleDelayMs > 0L) {
                delay(settleDelayMs)
            }
            val baked = withContext(GlassBakeDispatcher) {
                GlassSurfaceBitmapCache.get(key) ?: bakeAnalyticalGlassBitmap(
                    quantWidthPx = quantSize.width,
                    quantHeightPx = quantSize.height,
                    cornerRadiusPx = cornerRadiusPx,
                    baseFill = baseFill,
                    edgeTint = edgeTint,
                    accentTint = accentTint,
                ).also { GlassSurfaceBitmapCache.put(key, it) }
            }
            activeBitmapState.value = baked
        }
    }

    Box(
        modifier = modifier
            .onSizeChanged { measured ->
                if (measured.width > 0 && measured.height > 0) {
                    val nextQuant = IntSize(
                        width = quantizeGlassDimension(measured.width),
                        height = quantizeGlassDimension(measured.height),
                    )
                    if (nextQuant != quantizedSizeFlow.value) {
                        quantizedSizeFlow.value = nextQuant
                    }
                }
            }
            .drawBehind {
                val bmp = activeBitmapState.value
                if (bmp != null) {
                    drawImage(
                        image = bmp,
                        dstSize = IntSize(
                            size.width.roundToInt().coerceAtLeast(1),
                            size.height.roundToInt().coerceAtLeast(1),
                        ),
                        filterQuality = FilterQuality.Low,
                    )
                } else {
                    drawRect(brush = fallbackSheenBrush)
                }
            },
    )
}

/** Tiered glass surface reserved for the Dock and active modal overlays. */
@Composable
fun GlassSurface(
    tier: GlassTier,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AuroraRadii.dock,
    shape: Shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) },
    blurRadiusDp: Int = 0,
    backdropContent: (@Composable BoxScope.() -> Unit)? = null,
    bakeDebounceMs: Long = 0L,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = AuroraTheme.palette
    val baseFill = when (tier) {
        GlassTier.TIER_A_AGSL, GlassTier.TIER_B_BLUR -> palette.glassFill
        GlassTier.TIER_C_SOLID -> palette.glassSolidFallback
    }
    val showBackdropBlur = shouldRenderGlassBackdropBlur(
        hasBackdropContent = backdropContent != null,
        blurRadiusDp = blurRadiusDp,
        sdkInt = Build.VERSION.SDK_INT,
        tier = tier,
    )
    val borderBrush = remember(palette.glassHairline) {
        Brush.verticalGradient(
            colors = listOf(
                palette.glassHairline,
                palette.glassHairline.copy(alpha = palette.glassHairline.alpha * 0.28f),
            ),
        )
    }

    val useBakedOpticalGlass = tier == GlassTier.TIER_A_AGSL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    Box(
        modifier = modifier
            .clip(shape)
            .border(
                width = 1.dp,
                brush = borderBrush,
                shape = shape,
            )
            .drawWithContent {
                drawContent()
                val inset = when (val outline = shape.createOutline(size, layoutDirection, this)) {
                    is Outline.Rounded -> maxOf(
                        outline.roundRect.topLeftCornerRadius.x,
                        outline.roundRect.topRightCornerRadius.x,
                    ) * 0.5f
                    is Outline.Rectangle -> 0f
                    is Outline.Generic -> cornerRadius.toPx() * 0.5f
                }.coerceAtMost(size.width / 2f)
                drawLine(
                    color = palette.glassHairline,
                    start = Offset(inset, 0.5.dp.toPx()),
                    end = Offset((size.width - inset).coerceAtLeast(inset), 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        if (backdropContent != null && tier != GlassTier.TIER_C_SOLID) {
            // Clip outer to blur so RoundedCornerShape corners never smear transparent outside pixels inward.
            val backdropModifier = if (showBackdropBlur) {
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .blur(
                        radius = blurRadiusDp.dp,
                        edgeTreatment = BlurredEdgeTreatment.Rectangle,
                    )
            } else {
                Modifier
                    .matchParentSize()
                    .clip(shape)
            }
            Box(
                modifier = backdropModifier,
                content = backdropContent,
            )
        }
        if (useBakedOpticalGlass) {
            BakedOpticalGlassLayer(
                cornerRadius = cornerRadius,
                baseFill = baseFill,
                edgeTint = palette.glassHairline,
                accentTint = palette.accent,
                bakeDebounceMs = bakeDebounceMs,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(baseFill),
            )
        }
        content()
    }
}

private val DefaultFocusRingShape: Shape = RoundedCornerShape(12.dp)

private data class AuroraFocusRingElement(
    val shape: Shape,
) : ModifierNodeElement<AuroraFocusRingNode>() {
    override fun create(): AuroraFocusRingNode = AuroraFocusRingNode(shape)

    override fun update(node: AuroraFocusRingNode) {
        if (node.shape != shape) {
            node.shape = shape
            if (node.isFocused) {
                node.invalidateDraw()
            }
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "auroraFocusRing"
        properties["shape"] = shape
    }
}

private class AuroraFocusRingNode(
    var shape: Shape,
) : Modifier.Node(),
    FocusEventModifierNode,
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {

    var isFocused: Boolean = false
        private set

    override fun onFocusEvent(focusState: FocusState) {
        val focused = focusState.hasFocus || focusState.isFocused
        if (isFocused != focused) {
            isFocused = focused
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!isFocused) return

        val palette = currentValueOf(LocalAuroraPalette)
        val outerColor = palette.onBackground
        val innerColor = palette.surface
        val outerStrokePx = 2.dp.toPx()
        val innerStrokePx = 1.5.dp.toPx()

        val outerInset = outerStrokePx / 2f
        val outerW = size.width - outerStrokePx
        val outerH = size.height - outerStrokePx
        if (outerW > 0f && outerH > 0f) {
            val outerOutline = shape.createOutline(Size(outerW, outerH), layoutDirection, this)
            translate(left = outerInset, top = outerInset) {
                drawOutline(
                    outline = outerOutline,
                    color = outerColor,
                    style = Stroke(width = outerStrokePx),
                )
            }
        }

        val innerInset = outerStrokePx + innerStrokePx / 2f
        val innerW = size.width - innerInset * 2f
        val innerH = size.height - innerInset * 2f
        if (innerW > 0f && innerH > 0f) {
            val innerOutline = shape.createOutline(Size(innerW, innerH), layoutDirection, this)
            translate(left = innerInset, top = innerInset) {
                drawOutline(
                    outline = innerOutline,
                    color = innerColor,
                    style = Stroke(width = innerStrokePx),
                )
            }
        }
    }
}

/**
 * Dual-contrast (>= 3:1) keyboard and D-pad focus outline visible on both neutral and accent-filled controls.
 */
fun Modifier.auroraFocusRing(
    shape: Shape = DefaultFocusRingShape,
): Modifier = this then AuroraFocusRingElement(shape)

/** Edit Mode remove badge with a 44 dp hit target centered around a 22 dp indicator. */
@Composable
fun AuroraRemoveBadge(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AuroraTheme.palette
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .auroraFocusRing(CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(palette.badgeRed)
                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        ) {
            Icon(
                imageVector = Icons.Outlined.Remove,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
