package app.aurora.launcher.core.designsystem

import android.graphics.RuntimeShader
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.launcher.core.model.GlassTier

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

/**
 * Tiered glass surface obeying DESIGN.md and antislop R-10 (reserved for Dock and active modal overlays).
 */
@Composable
fun GlassSurface(
    tier: GlassTier,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AuroraRadii.dock,
    shape: Shape = RoundedCornerShape(cornerRadius),
    blurRadiusDp: Int = 0,
    backdropContent: (@Composable BoxScope.() -> Unit)? = null,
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

    val glassOverlayModifier = if (tier == GlassTier.TIER_A_AGSL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(AURORA_GLASS_AGSL) }
        val shaderBrush = remember(shader) { ShaderBrush(shader) }
        Modifier.drawBehind {
            shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            shader.setFloatUniform("cornerRadiusPx", cornerRadius.toPx().coerceAtLeast(1f))
            shader.setFloatUniform(
                "baseTint",
                baseFill.red,
                baseFill.green,
                baseFill.blue,
                baseFill.alpha,
            )
            shader.setFloatUniform(
                "edgeTint",
                palette.glassHairline.red,
                palette.glassHairline.green,
                palette.glassHairline.blue,
                (baseFill.alpha + 0.18f).coerceAtMost(0.92f),
            )
            shader.setFloatUniform(
                "accentTint",
                palette.accent.red,
                palette.accent.green,
                palette.accent.blue,
                palette.accent.alpha,
            )
            drawRect(brush = shaderBrush)
        }
    } else {
        Modifier.background(baseFill)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.glassHairline,
                        palette.glassHairline.copy(alpha = palette.glassHairline.alpha * 0.28f),
                    ),
                ),
                shape = shape,
            )
            .drawWithContent {
                drawContent()
                val inset = (cornerRadius.toPx() * 0.5f).coerceAtMost(size.width / 2f)
                drawLine(
                    color = palette.glassHairline,
                    start = Offset(inset, 0.5.dp.toPx()),
                    end = Offset((size.width - inset).coerceAtLeast(inset), 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        if (showBackdropBlur && backdropContent != null) {
            // Clip outer to blur so RoundedCornerShape corners never smear transparent outside pixels inward.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .blur(
                        radius = blurRadiusDp.dp,
                        edgeTreatment = BlurredEdgeTreatment.Rectangle,
                    ),
                content = backdropContent,
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(glassOverlayModifier),
        )
        content()
    }
}

/**
 * Dual-contrast (>= 3:1) keyboard and D-pad focus outline visible on both neutral and accent-filled controls.
 */
fun Modifier.auroraFocusRing(
    shape: Shape = RoundedCornerShape(12.dp),
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    val palette = AuroraTheme.palette
    val outerColor: Color = palette.onBackground
    val innerColor: Color = palette.surface
    this
        .onFocusChanged { state -> isFocused = state.isFocused }
        .then(
            if (isFocused) {
                Modifier.drawWithContent {
                    drawContent()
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
            } else {
                Modifier
            },
        )
}

/**
 * Unified Edit Mode remove badge with an accessible 44 dp touch target wrapping a 24 dp high-contrast indicator.
 */
@Composable
fun AuroraRemoveBadge(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                .size(24.dp)
                .clip(CircleShape)
                .background(Color(0xFFC62828))
                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        ) {
            Icon(
                imageVector = Icons.Outlined.Remove,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
