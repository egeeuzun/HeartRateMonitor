package me.ecogaming.heartratemonitor.stress

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Checks how reliable the beats found in an optical signal are. Noise and finger movements shift
 * the detected beat times, which looks like a higher heart rate variability and therefore like less
 * stress. So such recordings must be rejected instead of giving a wrong result.
 *
 * Every beat is compared to the typical pulse wave of the same recording (template matching).
 */
object SignalQuality {

    private const val STEP_MS = PpgBeatDetector.STEP_MS
    private const val BEFORE = (200 / STEP_MS).toInt()
    private const val AFTER = (250 / STEP_MS).toInt()
    private const val MAX_LAG = (60 / STEP_MS).toInt()
    private const val MIN_CORRELATION = 0.95

    /**
     * @param segments times in ms of the usable beats, split where a beat was unusable
     * @param usableRatio share of beats with a normal pulse wave
     * @param noiseRmssd estimated part of the RMSSD in ms which is caused by timing errors
     */
    class Assessment(val segments: List<DoubleArray>, val usableRatio: Double, val noiseRmssd: Double)

    private class Match(val correlation: Double, val lag: Double)

    fun assess(segments: List<PpgBeatDetector.Segment>): Assessment {
        val waves = segments.flatMap { segment -> segment.peaks.toList().mapNotNull { wave(segment.signal, it, 0) } }
        if (waves.isEmpty()) return Assessment(emptyList(), 0.0, 0.0)
        // The median is not affected by single disturbed beats
        val template = normalize(DoubleArray(BEFORE + AFTER + 1) { i -> median(waves.map { it[i] }) })
            ?: return Assessment(emptyList(), 0.0, 0.0)

        val usable = ArrayList<DoubleArray>()
        var beatCount = 0
        var usableCount = 0
        var squaredErrors = 0.0
        var errorCount = 0
        for (segment in segments) {
            val times = ArrayList<Double>()
            val lags = ArrayList<Double>()
            fun finishRun() {
                if (times.size >= 2) usable.add(times.toDoubleArray())
                // The same second difference of beat times as in the RMSSD
                for (i in 2 until lags.size) {
                    val error = lags[i] - 2 * lags[i - 1] + lags[i - 2]
                    squaredErrors += error * error
                    errorCount++
                }
                times.clear()
                lags.clear()
            }
            for (peak in segment.peaks) {
                // Beats at the border can not be compared
                if (wave(segment.signal, peak, 0) == null) {
                    finishRun()
                    continue
                }
                beatCount++
                val match = match(segment.signal, peak, template)
                if (match == null || match.correlation < MIN_CORRELATION) {
                    finishRun()
                    continue
                }
                usableCount++
                times.add(segment.startMs + peak * STEP_MS)
                lags.add(match.lag * STEP_MS)
            }
            finishRun()
        }
        return Assessment(
            usable,
            if (beatCount == 0) 0.0 else usableCount.toDouble() / beatCount,
            if (errorCount == 0) 0.0 else sqrt(squaredErrors / errorCount)
        )
    }

    /**
     * Finds the shift with the best correlation. Without noise, the shift is the same for all beats,
     * because both the peak and the whole wave are at the same position.
     */
    private fun match(signal: DoubleArray, peak: Double, template: DoubleArray): Match? {
        val correlations = DoubleArray(2 * MAX_LAG + 1) { i ->
            wave(signal, peak, i - MAX_LAG)?.let { correlation(it, template) } ?: -1.0
        }
        val best = correlations.indices.maxByOrNull { correlations[it] } ?: return null
        val offset = PpgBeatDetector.peakOffset(correlations, best)
        return Match(correlations[best], best - MAX_LAG + offset)
    }

    /** The normalized signal around a peak, or null if it is not completely recorded. */
    private fun wave(signal: DoubleArray, peak: Double, lag: Int): DoubleArray? {
        // Interpolated, as the peak is usually between two samples
        val first = peak + lag - BEFORE
        val index = floor(first).toInt()
        val fraction = first - index
        val size = BEFORE + AFTER + 1
        if (index < 0 || index + size >= signal.size) return null
        return normalize(DoubleArray(size) { signal[index + it] * (1 - fraction) + signal[index + it + 1] * fraction })
    }

    /** Scales to mean 0 and length 1, so that the correlation is a simple product. */
    private fun normalize(values: DoubleArray): DoubleArray? {
        val mean = values.average()
        val length = sqrt(values.sumOf { (it - mean) * (it - mean) })
        if (length == 0.0) return null
        return DoubleArray(values.size) { (values[it] - mean) / length }
    }

    private fun correlation(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    private fun median(values: List<Double>) = values.sorted()[values.size / 2]
}
