package app.aurora.launcher.core.designsystem

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.aurora.launcher.core.model.IconShapeOption
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.withSign

/**
 * Continuous superellipse shape (|x/a|^n + |y/b|^n = 1) with exponent 4.5 matching 22.4% icon curvature.
 * Uses a smooth 4-cubic Bézier superellipse cached by viewport [Size] for fast GPU clipping and bordering.
 */
class SquircleShape(
    private val exponent: Float = 4.5f,
    private val sampleCount: Int = 72,
) : Shape {
    private val cacheLock = Any()
    private val outlineCache = object : LinkedHashMap<Long, Outline.Generic>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Outline.Generic>?): Boolean =
            size > MAX_CACHED_OUTLINES
    }

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
            return Outline.Generic(Path())
        }
        val key = (size.width.toRawBits().toLong() shl 32) or (size.height.toRawBits().toLong() and 0xFFFFFFFFL)
        synchronized(cacheLock) {
            outlineCache[key]?.let { return it }
        }
        val outline = Outline.Generic(buildSuperellipsePath(size.width, size.height, exponent, sampleCount))
        synchronized(cacheLock) {
            outlineCache[key] = outline
        }
        return outline
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SquircleShape) return false
        return exponent == other.exponent && sampleCount == other.sampleCount
    }

    override fun hashCode(): Int = 31 * exponent.hashCode() + sampleCount

    companion object {
        private const val MAX_CACHED_OUTLINES = 12
        val Default = SquircleShape()

        internal fun cubicHandleRatio(exponent: Float): Float {
            val safeExp = exponent.coerceIn(1.5f, 12f)
            val cornerMid = 2.0.pow(-1.0 / safeExp.toDouble()).toFloat()
            return ((cornerMid - 0.5f) / 0.375f).coerceIn(0.4f, 0.99f)
        }

        fun computeSuperellipsePoints(
            width: Float,
            height: Float,
            exponent: Float = 4.5f,
            samples: Int = 72,
        ): List<Pair<Float, Float>> {
            if (width <= 0f || height <= 0f || samples < 4) return emptyList()
            val a = width / 2f
            val b = height / 2f
            val power = 2f / exponent
            return List(samples) { i ->
                val theta = (2.0 * Math.PI * i) / samples
                val cosT = cos(theta).toFloat()
                val sinT = sin(theta).toFloat()
                val x = a + a * abs(cosT).pow(power).withSign(cosT)
                val y = b + b * abs(sinT).pow(power).withSign(sinT)
                x to y
            }
        }

        fun buildSuperellipsePath(
            width: Float,
            height: Float,
            exponent: Float = 4.5f,
            @Suppress("UNUSED_PARAMETER") samples: Int = 72,
        ): Path {
            val path = Path()
            if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) {
                return path
            }
            val a = width * 0.5f
            val b = height * 0.5f
            val k = cubicHandleRatio(exponent)
            val kx = a * k
            val ky = b * k

            path.moveTo(a, 0f)
            path.cubicTo(a + kx, 0f, width, b - ky, width, b)
            path.cubicTo(width, b + ky, a + kx, height, a, height)
            path.cubicTo(a - kx, height, 0f, b + ky, 0f, b)
            path.cubicTo(0f, b - ky, a - kx, 0f, a, 0f)
            path.close()
            return path
        }
    }
}

private val RoundedSquareIconShape: Shape = RoundedCornerShape(percent = 20)

fun resolveIconShape(option: IconShapeOption): Shape = when (option) {
    IconShapeOption.SQUIRCLE -> SquircleShape.Default
    IconShapeOption.CIRCLE -> CircleShape
    IconShapeOption.ROUNDED_SQUARE -> RoundedSquareIconShape
}
