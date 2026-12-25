package app.aurora.launcher.feature.applibrary

data class AppLibraryLayoutMetrics(
    val isLandscapeCompactHeight: Boolean,
    val clusterColumns: Int,
    val maxClusterCardWidthDp: Int,
    val clusterCardPaddingDp: Int,
    val clusterInnerSpacingDp: Int,
    val expandedClusterColumns: Int,
    val privateSpaceColumns: Int,
    val useCompactSingleRowHeader: Boolean,
    val maxContentWidthDp: Int = 1040,
)

/**
 * Computes responsive App Library layout metrics so category clusters remain compact
 * across portrait phones, landscape phones, foldables, and tablets without oversized cards.
 */
fun computeAppLibraryLayoutMetrics(
    screenWidthDp: Int,
    screenHeightDp: Int,
    isTabletViewport: Boolean,
): AppLibraryLayoutMetrics {
    val safeWidth = screenWidthDp.coerceAtLeast(320)
    val safeHeight = screenHeightDp.coerceAtLeast(320)
    val isLandscape = safeWidth > safeHeight
    val isLandscapeCompactHeight = isLandscape && safeHeight < 500

    val clusterColumns = when {
        safeWidth >= 860 -> 5
        safeWidth >= 700 -> 4
        safeWidth >= 560 -> 3
        else -> 2
    }
    val maxClusterCardWidthDp = if (isLandscapeCompactHeight) 168 else 184
    val clusterCardPaddingDp = if (isLandscapeCompactHeight) 10 else 14
    val clusterInnerSpacingDp = if (isLandscapeCompactHeight) 6 else 8
    val expandedClusterColumns = when {
        safeWidth >= 840 -> 7
        safeWidth >= 600 || isTabletViewport -> 6
        else -> 4
    }
    val privateSpaceColumns = if (isLandscape && safeWidth >= 560) 6 else 4

    return AppLibraryLayoutMetrics(
        isLandscapeCompactHeight = isLandscapeCompactHeight,
        clusterColumns = clusterColumns,
        maxClusterCardWidthDp = maxClusterCardWidthDp,
        clusterCardPaddingDp = clusterCardPaddingDp,
        clusterInnerSpacingDp = clusterInnerSpacingDp,
        expandedClusterColumns = expandedClusterColumns,
        privateSpaceColumns = privateSpaceColumns,
        useCompactSingleRowHeader = isLandscapeCompactHeight,
        maxContentWidthDp = 1040,
    )
}

internal val ALPHABET_SCRUBBER_LETTERS: List<String> =
    ('A'..'Z').map { it.toString() } + "#"

internal data class CompactHeaderPlan(
    val useTwoRowFallback: Boolean,
    val showTitle: Boolean,
    val maxTitleWidthDp: Int,
)

/**
 * Ensures [AuroraSearchPill] always receives at least 180dp width in compact landscape headers,
 * even with longer localized titles (e.g. "Pustaka Aplikasi"), mode tabs, close button, and larger font scale.
 */
internal fun resolveCompactHeaderPlan(
    availableWidthDp: Int,
    hasCloseButton: Boolean,
    fontScale: Float = 1f,
): CompactHeaderPlan {
    val scale = fontScale.coerceIn(1f, 2f)
    val tabsWidthDp = (144f * scale).toInt()
    val closeWidthDp = if (hasCloseButton) 50 else 0
    val minSearchPillWidthDp = 180
    val baseRowWithoutTitleDp = tabsWidthDp + closeWidthDp + minSearchPillWidthDp + 16
    if (availableWidthDp < baseRowWithoutTitleDp) {
        return CompactHeaderPlan(
            useTwoRowFallback = true,
            showTitle = true,
            maxTitleWidthDp = availableWidthDp.coerceAtLeast(120),
        )
    }
    val remainingForTitleDp = availableWidthDp - baseRowWithoutTitleDp - 8
    return if (remainingForTitleDp >= 96) {
        CompactHeaderPlan(
            useTwoRowFallback = false,
            showTitle = true,
            maxTitleWidthDp = remainingForTitleDp.coerceAtMost((156f * scale).toInt()),
        )
    } else {
        CompactHeaderPlan(
            useTwoRowFallback = false,
            showTitle = false,
            maxTitleWidthDp = 0,
        )
    }
}

private val COMPACT_SCRUBBER_LETTERS: List<String> = listOf(
    "A", "C", "E", "G", "I", "K", "M", "O", "Q", "S", "U", "W", "Y", "#",
)

internal fun selectDisplayedScrubberLetters(
    maxHeightDp: Int,
    populatedLetters: Set<String>,
    fontScale: Float = 1f,
): List<String> {
    if (maxHeightDp >= 440 && fontScale < 1.5f) return ALPHABET_SCRUBBER_LETTERS
    if (populatedLetters.isNotEmpty() && populatedLetters.size <= 16) {
        val ordered = ALPHABET_SCRUBBER_LETTERS.filter { it in populatedLetters }
        if (ordered.isNotEmpty()) return ordered
    }
    return COMPACT_SCRUBBER_LETTERS
}

internal fun resolveScrubberScrollIndex(
    letter: String,
    sectionIndexMap: Map<String, Int>,
): Int? {
    sectionIndexMap[letter]?.let { return it }
    if (sectionIndexMap.isEmpty()) return null
    val targetIndex = ALPHABET_SCRUBBER_LETTERS.indexOf(letter)
    if (targetIndex < 0) return sectionIndexMap.values.firstOrNull()
    for (offset in 1 until ALPHABET_SCRUBBER_LETTERS.size) {
        val forward = targetIndex + offset
        if (forward < ALPHABET_SCRUBBER_LETTERS.size) {
            sectionIndexMap[ALPHABET_SCRUBBER_LETTERS[forward]]?.let { return it }
        }
        val backward = targetIndex - offset
        if (backward >= 0) {
            sectionIndexMap[ALPHABET_SCRUBBER_LETTERS[backward]]?.let { return it }
        }
    }
    return null
}
