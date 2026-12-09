package app.aurora.launcher.core.model

object ViewportClassifier {
    fun isTabletViewport(
        smallestScreenWidthDp: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Boolean {
        return smallestScreenWidthDp >= 600 || (screenWidthDp >= 600 && screenHeightDp >= 500)
    }

    fun isLandscapeCompactHeight(
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Boolean {
        return screenWidthDp > screenHeightDp && screenHeightDp < 500
    }
}
