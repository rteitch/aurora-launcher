package app.aurora.launcher.core.model

import java.time.Instant
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.ln

enum class DayTimeBucket {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT;

    companion object {
        fun bucketForHour(hourOfDay: Int): DayTimeBucket {
            val normalized = ((hourOfDay % 24) + 24) % 24
            return when (normalized) {
                in 5..11 -> MORNING
                in 12..16 -> AFTERNOON
                in 17..21 -> EVENING
                else -> NIGHT
            }
        }
    }
}

data class UsageSlotSignal(
    val key: ComponentKey,
    val timeBucket: DayTimeBucket,
    val launchCount: Int,
    val lastLaunchEpochMs: Long,
)

object ContextualRecommendationEngine {
    private const val MILLIS_PER_HOUR = 3_600_000.0
    private const val OVERALL_RECENCY_DECAY_HOURS = 72.0
    private const val SLOT_RECENCY_DECAY_HOURS = 168.0

    fun bucketForHour(hourOfDay: Int): DayTimeBucket = DayTimeBucket.bucketForHour(hourOfDay)

    fun bucketForEpochMs(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DayTimeBucket {
        val hour = Instant.ofEpochMilli(epochMs).atZone(zoneId).hour
        return bucketForHour(hour)
    }

    fun rankRecommendations(
        apps: List<AppEntry>,
        slotSignals: List<UsageSlotSignal>,
        currentBucket: DayTimeBucket,
        nowEpochMs: Long,
        limit: Int = 8,
    ): List<AppEntry> {
        if (limit <= 0 || apps.isEmpty()) return emptyList()

        val signalsByKey = slotSignals.groupBy { it.key }

        return apps
            .asSequence()
            .filter { !it.isHidden }
            .mapNotNull { app ->
                val signals = signalsByKey[app.key].orEmpty()
                val score = scoreApp(
                    app = app,
                    signals = signals,
                    currentBucket = currentBucket,
                    nowEpochMs = nowEpochMs,
                )
                if (score > 0.0) app to score else null
            }
            .sortedWith(
                compareByDescending<Pair<AppEntry, Double>> { it.second }
                    .thenByDescending { it.first.launchCount }
                    .thenBy { it.first.sortKey },
            )
            .take(limit)
            .map { it.first }
            .toList()
    }

    internal fun scoreApp(
        app: AppEntry,
        signals: List<UsageSlotSignal>,
        currentBucket: DayTimeBucket,
        nowEpochMs: Long,
    ): Double {
        var currentBucketLaunches = 0
        var currentBucketLastLaunchMs = 0L
        var totalSlotLaunches = 0
        var latestSlotLaunchMs = 0L

        for (signal in signals) {
            val count = signal.launchCount.coerceAtLeast(0)
            totalSlotLaunches += count
            if (signal.lastLaunchEpochMs > latestSlotLaunchMs) {
                latestSlotLaunchMs = signal.lastLaunchEpochMs
            }
            if (signal.timeBucket == currentBucket) {
                currentBucketLaunches += count
                if (signal.lastLaunchEpochMs > currentBucketLastLaunchMs) {
                    currentBucketLastLaunchMs = signal.lastLaunchEpochMs
                }
            }
        }

        val overallLaunches = maxOf(app.launchCount.coerceAtLeast(0), totalSlotLaunches)
        val overallLastLaunchMs = maxOf(app.lastLaunchEpochMs ?: 0L, latestSlotLaunchMs)

        if (overallLaunches <= 0 && overallLastLaunchMs <= 0L) {
            return 0.0
        }

        val bucketVolume = ln(1.0 + currentBucketLaunches.toDouble()) * 35.0
        val bucketShare = if (totalSlotLaunches > 0 && currentBucketLaunches > 0) {
            (currentBucketLaunches.toDouble() / totalSlotLaunches.toDouble()) * 30.0
        } else {
            0.0
        }
        val affinityScore = bucketVolume + bucketShare

        val overallRecency = if (overallLastLaunchMs > 0L) {
            val ageHours = (nowEpochMs - overallLastLaunchMs).coerceAtLeast(0L).toDouble() / MILLIS_PER_HOUR
            exp(-ageHours / OVERALL_RECENCY_DECAY_HOURS) * 18.0
        } else {
            0.0
        }

        val slotRecency = if (currentBucketLastLaunchMs > 0L && currentBucketLaunches > 0) {
            val slotAgeHours = (nowEpochMs - currentBucketLastLaunchMs).coerceAtLeast(0L).toDouble() / MILLIS_PER_HOUR
            exp(-slotAgeHours / SLOT_RECENCY_DECAY_HOURS) * 20.0
        } else {
            0.0
        }

        val frequencyScore = ln(1.0 + overallLaunches.toDouble()) * 12.0

        return affinityScore + overallRecency + slotRecency + frequencyScore
    }
}
