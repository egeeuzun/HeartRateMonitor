package me.ecogaming.heartratemonitor.stress

import kotlin.math.max
import kotlin.math.min

/**
 * Finds heart beats in a raw optical (PPG) signal, based on the two moving averages method by
 * Elgendi et al. (2013).
 */
object PpgBeatDetector {

    private const val RATE_HZ = 100
    internal const val STEP_MS = 1000.0 / RATE_HZ
    private const val MIN_INPUT_RATE_HZ = 20.0
    private const val MAX_GAP_MS = 200.0
    private const val MIN_SEGMENT_MS = 3000.0
    private const val MIN_BEAT_DISTANCE_MS = 300.0

    /**
     * An uninterrupted part of the recording.
     *
     * @param signal filtered signal with one value every [STEP_MS]
     * @param peaks positions of the beats in the signal, between two values if necessary
     */
    class Segment(val startMs: Double, val signal: DoubleArray, val peaks: DoubleArray)

    /**
     * Returns the beats, split into uninterrupted segments.
     *
     * @param timesMs strictly increasing sample times
     * @param inverted look for valleys instead of peaks, as polarity differs between sensors
     */
    fun detect(timesMs: DoubleArray, values: DoubleArray, inverted: Boolean): List<Segment> {
        require(timesMs.size == values.size)
        val segments = ArrayList<Segment>()
        var start = 0
        for (i in 1..timesMs.size) {
            if (i == timesMs.size || timesMs[i] - timesMs[i - 1] > MAX_GAP_MS) {
                val duration = timesMs[i - 1] - timesMs[start]
                if (duration >= MIN_SEGMENT_MS &&
                    (i - 1 - start) / duration * 1000 >= MIN_INPUT_RATE_HZ
                ) {
                    segments.add(detectSegment(timesMs, values, start, i, inverted))
                }
                start = i
            }
        }
        return segments
    }

    private fun detectSegment(
        timesMs: DoubleArray, values: DoubleArray, start: Int, end: Int, inverted: Boolean
    ): Segment {
        val raw = resample(timesMs, values, start, end)
        if (inverted) {
            for (i in raw.indices) raw[i] = -raw[i]
        }

        // Remove the slowly moving baseline and high frequency noise
        val baseline = movingAverage(raw, 1000)
        val detrended = DoubleArray(raw.size) { raw[it] - baseline[it] }
        val signal = movingAverage(movingAverage(detrended, 90), 90)

        val squared = DoubleArray(signal.size) { max(signal[it], 0.0).let { v -> v * v } }
        val peakAverage = movingAverage(squared, 110)
        val beatAverage = movingAverage(squared, 670)
        val offset = 0.02 * squared.average()

        val beats = ArrayList<Double>()
        var lastPeak = -1
        var i = 0
        while (i < signal.size) {
            if (peakAverage[i] <= beatAverage[i] + offset) {
                i++
                continue
            }
            val blockStart = i
            while (i < signal.size && peakAverage[i] > beatAverage[i] + offset) i++
            // Blocks cut off by the segment border or shorter than a pulse wave are not beats
            if (blockStart == 0 || i == signal.size || (i - blockStart) * STEP_MS < 110) continue

            var peak = blockStart
            for (j in blockStart until i) if (signal[j] > signal[peak]) peak = j
            val position = peak + peakOffset(signal, peak)
            if (lastPeak >= 0 && (peak - lastPeak) * STEP_MS < MIN_BEAT_DISTANCE_MS) {
                // Two peaks within one beat, keep the larger one
                if (signal[peak] > signal[lastPeak]) {
                    beats[beats.size - 1] = position
                    lastPeak = peak
                }
            } else {
                beats.add(position)
                lastPeak = peak
            }
        }
        return Segment(timesMs[start], signal, beats.toDoubleArray())
    }

    /** Fits a parabola through the peak to get a better resolution than the sample rate. */
    internal fun peakOffset(signal: DoubleArray, i: Int): Double {
        if (i == 0 || i == signal.size - 1) return 0.0
        val curvature = signal[i - 1] - 2 * signal[i] + signal[i + 1]
        if (curvature >= 0) return 0.0
        return (0.5 * (signal[i - 1] - signal[i + 1]) / curvature).coerceIn(-0.5, 0.5)
    }

    private fun resample(times: DoubleArray, values: DoubleArray, start: Int, end: Int): DoubleArray {
        val size = ((times[end - 1] - times[start]) / STEP_MS).toInt() + 1
        var j = start
        return DoubleArray(size) {
            val t = times[start] + it * STEP_MS
            while (j < end - 2 && times[j + 1] < t) j++
            val fraction = (t - times[j]) / (times[j + 1] - times[j])
            values[j] + fraction * (values[j + 1] - values[j])
        }
    }

    private fun movingAverage(input: DoubleArray, windowMs: Int): DoubleArray {
        val half = (windowMs / STEP_MS / 2).toInt()
        val sums = DoubleArray(input.size + 1)
        for (i in input.indices) sums[i + 1] = sums[i] + input[i]
        return DoubleArray(input.size) {
            val from = max(0, it - half)
            val to = min(input.size, it + half + 1)
            (sums[to] - sums[from]) / (to - from)
        }
    }
}
