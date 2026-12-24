package me.ecogaming.heartratemonitor.stress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

class StressTest {

    /** Beats with respiratory variation of the given amplitude and some randomness. */
    private fun beats(meanMs: Double, variationMs: Double, durationMs: Double = 55_000.0): DoubleArray {
        val random = Random(1)
        val beats = arrayListOf(400.0)
        while (beats.last() < durationMs) {
            val t = beats.last()
            beats.add(t + meanMs + variationMs * sin(2 * PI * t / 4000) + variationMs * 0.2 * random.nextGaussian())
        }
        return beats.toDoubleArray()
    }

    private fun rmssd(beats: DoubleArray): Double {
        val rr = beats.toList().zipWithNext { a, b -> b - a }
        return sqrt(rr.zipWithNext { a, b -> (b - a) * (b - a) }.average())
    }

    /**
     * Pulse waves with dicrotic wave, baseline drift, noise and a large offset.
     *
     * @param noise standard deviation relative to the height of the pulse wave
     * @param movements number of short finger movements, each larger than the pulse wave
     * @param breathing how much the height of the pulse wave changes with every breath
     */
    private fun ppg(
        beats: DoubleArray, rateHz: Double, sign: Int = 1,
        noise: Double = 0.015, movements: Int = 0, breathing: Double = 0.0, seed: Long = 2
    ): Pair<DoubleArray, DoubleArray> {
        val random = Random(seed)
        val movementTimes = List(movements) { (it + random.nextDouble()) * 55_000 / movements }
        val times = DoubleArray((55 * rateHz).toInt()) { 1e8 + it * 1000 / rateHz + random.nextDouble() }
        val values = DoubleArray(times.size) { i ->
            val t = times[i] - 1e8
            var v = 0.0
            for (b in beats) {
                if (t - b < -500 || t - b > 900) continue
                v += exp(-((t - b) / 90).let { it * it }) + 0.35 * exp(-((t - b - 280) / 90).let { it * it })
            }
            v *= 1 + breathing * sin(2 * PI * t / 4000)
            for (m in movementTimes) v += 3 * exp(-((t - m) / 250).let { it * it })
            100_000 + sign * 1000 * v + 800 * sin(2 * PI * t / 5000) + 1000 * noise * random.nextGaussian()
        }
        return times to values
    }

    @Test
    fun recoversVariabilityFromPpg() {
        for (rate in listOf(25.0, 50.0, 100.0)) for (sign in listOf(1, -1)) for (mean in listOf(550.0, 850.0, 1100.0)) {
            for (variation in listOf(5.0, 20.0, 50.0)) {
                val beats = beats(mean, variation)
                val (times, values) = ppg(beats, rate, sign)
                val result = StressCalculator.fromPpg(times, values)
                val case = "rate=$rate sign=$sign mean=$mean variation=$variation true=${rmssd(beats)} got=$result"
                assertNotNull(case, result)
                assertEquals(case, 60000 / mean, result!!.heartRate.toDouble(), 2.0)
                assertEquals(case, StressCalculator.score(rmssd(beats)).toDouble(), StressCalculator.score(result.rmssd).toDouble(), 12.0)
            }
        }
    }

    @Test
    fun rejectsNoiseAndFlatSignal() {
        val random = Random(3)
        val times = DoubleArray(5500) { it * 10.0 }
        assertNull(StressCalculator.fromPpg(times, DoubleArray(5500) { 1000.0 }))
        assertNull(StressCalculator.fromPpg(times, DoubleArray(5500) { 1000 + 100 * random.nextGaussian() }))
        assertNull(StressCalculator.fromPpg(DoubleArray(0), DoubleArray(0)))
    }

    @Test
    fun rejectsPulseWithTooMuchNoise() {
        for (rate in listOf(25.0, 100.0)) for (noise in listOf(0.2, 0.4)) for (sign in listOf(1, -1)) {
            for (seed in 1L..10L) {
                // Low variability, so noise would make a stressed person look relaxed
                val (times, values) = ppg(beats(850.0, 12.0), rate, sign, noise, seed = seed)
                assertNull("rate=$rate noise=$noise sign=$sign seed=$seed", StressCalculator.fromPpg(times, values))
            }
        }
    }

    @Test
    fun rarelyReportsMuchLessStressBecauseOfNoise() {
        var accepted = 0
        val wrong = ArrayList<String>()
        for (rate in listOf(25.0, 100.0)) for (variation in listOf(6.0, 12.0, 25.0, 50.0)) {
            for (noise in listOf(0.05, 0.1, 0.15, 0.2, 0.3)) for (seed in 1L..20L) {
                val beats = beats(850.0, variation)
                val (times, values) = ppg(beats, rate, noise = noise, seed = seed)
                val result = StressCalculator.fromPpg(times, values) ?: continue
                val expected = StressCalculator.score(rmssd(beats))
                val case = "rate=$rate variation=$variation noise=$noise seed=$seed expected=$expected got=$result"
                accepted++
                if (StressCalculator.score(result.rmssd) < expected - 15) wrong.add(case)
            }
        }
        assertTrue("accepted=$accepted", accepted > 200)
        assertTrue("accepted=$accepted wrong=$wrong", wrong.size <= accepted * 0.02)
    }

    @Test
    fun acceptsGoodSignalWithBreathingAndFewMovements() {
        var total = 0
        val rejected = ArrayList<String>()
        for (variation in listOf(6.0, 12.0, 25.0, 50.0)) for (movements in listOf(0, 3)) for (seed in 1L..10L) {
            val beats = beats(850.0, variation)
            val (times, values) = ppg(beats, 100.0, noise = 0.05, movements = movements, breathing = 0.2, seed = seed)
            val result = StressCalculator.fromPpg(times, values)
            val case = "variation=$variation movements=$movements seed=$seed true=${rmssd(beats)} got=$result"
            total++
            if (result == null) {
                rejected.add(case)
                continue
            }
            assertEquals(case, StressCalculator.score(rmssd(beats)).toDouble(), StressCalculator.score(result.rmssd).toDouble(), 12.0)
        }
        assertTrue("total=$total rejected=$rejected", rejected.size <= total * 0.05)
    }

    @Test
    fun rejectsConstantMovement() {
        for (seed in 1L..10L) {
            val (times, values) = ppg(beats(850.0, 12.0), 100.0, noise = 0.05, movements = 30, seed = seed)
            assertNull("seed=$seed", StressCalculator.fromPpg(times, values))
        }
    }

    @Test
    fun toleratesGapsInTheRecording() {
        val beats = beats(850.0, 20.0)
        val (times, values) = ppg(beats, 100.0)
        val keep = times.indices.filter { it !in 2000..2150 }
        val result = StressCalculator.fromPpg(
            keep.map { times[it] }.toDoubleArray(), keep.map { values[it] }.toDoubleArray()
        )
        assertEquals(StressCalculator.score(rmssd(beats)).toDouble(), StressCalculator.score(result!!.rmssd).toDouble(), 12.0)
    }

    @Test
    fun ignoresMissedBeats() {
        val beats = beats(850.0, 20.0)
        val missing = beats.filterIndexed { i, _ -> i != 20 && i != 40 }.toDoubleArray()
        assertEquals(rmssd(beats), StressCalculator.fromBeats(listOf(missing))!!.rmssd, 4.0)
    }

    @Test
    fun requiresEnoughBeats() {
        assertNull(StressCalculator.fromBeats(listOf(beats(850.0, 20.0, 15_000.0))))
        assertNull(StressCalculator.fromBeats(emptyList()))
    }

    @Test
    fun scoreDecreasesWithVariability() {
        assertEquals(100, StressCalculator.score(0.0))
        assertEquals(100, StressCalculator.score(10.0))
        assertEquals(0, StressCalculator.score(150.0))
        assertEquals(StressLevel.HIGH, StressLevel.of(StressCalculator.score(15.0)))
        assertEquals(StressLevel.MODERATE, StressLevel.of(StressCalculator.score(25.0)))
        assertEquals(StressLevel.LOW, StressLevel.of(StressCalculator.score(45.0)))
        assertEquals(StressLevel.RELAXED, StressLevel.of(StressCalculator.score(70.0)))
    }

    @Test
    fun comparesToAgeAndSex() {
        assertNull(StressNorm.of(null, "male"))
        assertNull(StressNorm.of("", ""))
        val youngFemale = StressNorm.of("25", "female")!!
        val oldMale = StressNorm.of("65", "male")!!
        // The medians of the reference groups
        assertEquals(50, youngFemale.score(37.9))
        assertEquals(50, oldMale.score(16.7))
        assertEquals(StressLevel.HIGH, StressLevel.of(youngFemale.score(16.7)))
        assertEquals(StressLevel.RELAXED, StressLevel.of(oldMale.score(37.9)))
        assertEquals(100, oldMale.score(0.0))
        val average = StressNorm.of("45", null)!!.score(25.0)
        assertTrue(average in StressNorm.of("45", "male")!!.score(25.0)..StressNorm.of("45", "female")!!.score(25.0))
    }

    @Test
    fun percentagesAddUpTo100() {
        assertEquals(listOf(34, 33, 0, 33), StressLevel.percentages(listOf(0, 24, 25, 49, 75, 100)).values.toList())
        assertEquals(listOf(0, 0, 0, 0), StressLevel.percentages(emptyList()).values.toList())
        assertEquals(100, StressLevel.percentages(listOf(10, 30, 30, 60, 60, 60, 90)).values.sum())
    }

    @Test
    fun findsRawSensorsByName() {
        assertTrue(StressRecorder.isRawSensor("com.samsung.sensor.hrm_led_ir", "HRM LED IR"))
        assertTrue(StressRecorder.isRawSensor(null, "PPG Sensor"))
        assertFalse(StressRecorder.isRawSensor("android.sensor.heart_rate", "Heart Rate Sensor"))
        assertFalse(StressRecorder.isRawSensor("android.sensor.light", "Light RGB IR"))
        assertEquals(0, StressRecorder.rawSensorPriority("com.samsung.sensor.hrm_led_ir", null))
    }
}
