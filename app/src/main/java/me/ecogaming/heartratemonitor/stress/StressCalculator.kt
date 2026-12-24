package me.ecogaming.heartratemonitor.stress

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import me.ecogaming.heartratemonitor.R
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class StressLevel(val minScore: Int, @StringRes val label: Int, @ColorRes val color: Int) {
    RELAXED(0, R.string.level_relaxed, R.color.stress_relaxed),
    LOW(25, R.string.level_low, R.color.stress_low),
    MODERATE(50, R.string.level_moderate, R.color.stress_moderate),
    HIGH(75, R.string.level_high, R.color.stress_high);

    companion object {
        fun of(score: Int) = values().last { score >= it.minScore || it == RELAXED }

        /** Share of each level, rounded so that the sum is 100. */
        fun percentages(scores: List<Int>): Map<StressLevel, Int> {
            val counts = scores.groupingBy { of(it) }.eachCount()
            if (counts.isEmpty()) return values().associateWith { 0 }
            val percentages = values().associateWith { counts.getOrDefault(it, 0) * 100 / scores.size }.toMutableMap()
            // Round up where most was cut off
            values().sortedByDescending { counts.getOrDefault(it, 0) * 100 % scores.size }
                .take(100 - percentages.values.sum())
                .forEach { percentages[it] = percentages.getValue(it) + 1 }
            return percentages
        }
    }
}

/** @param rmssd heart rate variability in ms */
data class StressResult(val rmssd: Double, val heartRate: Int)

/**
 * Estimates stress from heart rate variability: the less the time between beats varies, the higher
 * the stress. Samsung's own formula is not public, so scores are not comparable to Samsung Health.
 */
object StressCalculator {

    private const val MIN_INTERVAL_MS = 300.0
    private const val MAX_INTERVAL_MS = 2000.0
    private const val MAX_DEVIATION = 0.2
    private const val MEDIAN_RADIUS = 3
    private const val MIN_INTERVALS = 25
    private const val MIN_VALID_RATIO = 0.8

    // Chosen by simulation with different noise and movements: about 0.2 % of the accepted recordings
    // had a score more than 15 points too low, and 2.5 % of the good recordings were rejected.
    private const val MIN_USABLE_RATIO = 0.85
    private const val MAX_NOISE_RATIO = 0.35

    // Heuristic range covering typical short-term RMSSD values of adults at rest
    private const val RMSSD_STRESSED = 10.0
    private const val RMSSD_RELAXED = 100.0

    /** Returns null if the signal is too short or too noisy for a meaningful result. */
    fun fromPpg(timesMs: DoubleArray, values: DoubleArray): StressResult? {
        // The wrong polarity gives a less well-defined peak, so its beat times are less exact. Only
        // the better one is checked, otherwise the wrong one could be accepted by chance.
        val (quality, result) = listOf(false, true)
            .map { SignalQuality.assess(PpgBeatDetector.detect(timesMs, values, it)) }
            .mapNotNull { quality -> fromBeats(quality.segments)?.let { quality to it } }
            .minByOrNull { (quality, _) -> quality.noiseRmssd } ?: return null

        if (quality.usableRatio < MIN_USABLE_RATIO) return null
        // Noise only increases the RMSSD, so a very low one means high stress even with noise
        val isReliable = result.rmssd <= RMSSD_STRESSED ||
            quality.noiseRmssd <= MAX_NOISE_RATIO * result.rmssd
        return if (isReliable) result else null
    }

    /** @param segments beat times in ms, split wherever the recording was interrupted */
    fun fromBeats(segments: List<DoubleArray>): StressResult? {
        var total = 0
        var validCount = 0
        var validSum = 0.0
        var squaredDifferences = 0.0
        var differences = 0

        for (beats in segments) {
            if (beats.size < 2) continue
            val intervals = DoubleArray(beats.size - 1) { beats[it + 1] - beats[it] }
            val valid = BooleanArray(intervals.size) { isValid(intervals, it) }
            total += intervals.size
            for (i in intervals.indices) {
                if (!valid[i]) continue
                validCount++
                validSum += intervals[i]
                if (i > 0 && valid[i - 1]) {
                    val difference = intervals[i] - intervals[i - 1]
                    squaredDifferences += difference * difference
                    differences++
                }
            }
        }

        if (validCount < MIN_INTERVALS || validCount < total * MIN_VALID_RATIO || differences == 0) {
            return null
        }
        val rmssd = sqrt(squaredDifferences / differences)
        return StressResult(rmssd, (60000 / (validSum / validCount)).roundToInt())
    }

    /**
     * Returns the stress score from 0 (relaxed) to 100 (stressed).
     *
     * @param norm values to compare to, or null to use a fixed range for all ages
     */
    fun score(rmssd: Double, norm: StressNorm? = null): Int {
        if (norm != null) return norm.score(rmssd)
        if (rmssd <= RMSSD_STRESSED) return 100
        val relaxation = ln(rmssd / RMSSD_STRESSED) / ln(RMSSD_RELAXED / RMSSD_STRESSED)
        return ((1 - relaxation) * 100).roundToInt().coerceIn(0, 100)
    }

    /** Rejects missed or additional beats by comparing to the neighbouring intervals. */
    private fun isValid(intervals: DoubleArray, i: Int): Boolean {
        val interval = intervals[i]
        if (interval < MIN_INTERVAL_MS || interval > MAX_INTERVAL_MS) return false
        val from = maxOf(0, i - MEDIAN_RADIUS)
        val to = minOf(intervals.size, i + MEDIAN_RADIUS + 1)
        val median = intervals.copyOfRange(from, to).sorted()[(to - from) / 2]
        return abs(interval - median) <= median * MAX_DEVIATION
    }
}
