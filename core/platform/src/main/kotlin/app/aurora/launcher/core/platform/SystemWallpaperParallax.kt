package app.aurora.launcher.core.platform

import android.app.WallpaperManager
import android.content.Context
import android.os.IBinder

/**
 * Pure parallax math and safe WallpaperManager bridge so System / Live Wallpapers
 * pan smoothly alongside multi-page Home swipes.
 */
object SystemWallpaperParallax {

    fun computeStepX(pageCount: Int): Float {
        if (pageCount <= 1) return 1f
        return 1f / (pageCount - 1).toFloat()
    }

    fun resolveOffsetX(
        parallaxFraction: Float,
        pageCount: Int,
        parallaxEnabled: Boolean,
    ): Float {
        if (!parallaxEnabled || pageCount <= 1 || !parallaxFraction.isFinite()) {
            return 0.5f
        }
        return parallaxFraction.coerceIn(0f, 1f)
    }

    fun updateOffsetSteps(
        context: Context,
        pageCount: Int,
    ) {
        val stepX = computeStepX(pageCount)
        runCatching {
            val wm = WallpaperManager.getInstance(context.applicationContext ?: context)
            wm.setWallpaperOffsetSteps(stepX, 1f)
        }
    }

    fun dispatchOffsetOnly(
        context: Context,
        windowToken: IBinder?,
        pageCount: Int,
        parallaxFraction: Float,
        parallaxEnabled: Boolean,
    ) {
        if (windowToken == null) return
        val offsetX = resolveOffsetX(
            parallaxFraction = parallaxFraction,
            pageCount = pageCount,
            parallaxEnabled = parallaxEnabled,
        )
        runCatching {
            val wm = WallpaperManager.getInstance(context.applicationContext ?: context)
            wm.setWallpaperOffsets(windowToken, offsetX, 0.5f)
        }
    }

    fun dispatchOffset(
        context: Context,
        windowToken: IBinder?,
        pageCount: Int,
        parallaxFraction: Float,
        parallaxEnabled: Boolean,
    ) {
        if (windowToken == null) return
        val stepX = computeStepX(pageCount)
        val offsetX = resolveOffsetX(
            parallaxFraction = parallaxFraction,
            pageCount = pageCount,
            parallaxEnabled = parallaxEnabled,
        )
        runCatching {
            val wm = WallpaperManager.getInstance(context.applicationContext ?: context)
            wm.setWallpaperOffsetSteps(stepX, 1f)
            wm.setWallpaperOffsets(windowToken, offsetX, 0.5f)
        }
    }
}
