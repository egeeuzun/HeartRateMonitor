package me.ecogaming.heartratemonitor.stress

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.util.Locale

/**
 * Records every sensor which exposes the timing of single heart beats. The regular heart rate
 * sensor is not enough, because it only reports a smoothed bpm value.
 */
class StressRecorder(
    private val sensorManager: SensorManager,
    private val onHeartRate: (Int) -> Unit
) : SensorEventListener {

    sealed class Outcome {
        class Success(val result: StressResult) : Outcome()
        object PoorSignal : Outcome()
        /** The sensors exist, but the phone does not deliver their data to this app. */
        object NoData : Outcome()
    }

    private class Recording {
        val timesMs = ArrayList<Double>()
        val values = ArrayList<Double>()
    }

    private val heartRateSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)
    private val beatSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_BEAT)
    private val rawSensors: List<Sensor> = sensorManager.getSensorList(Sensor.TYPE_ALL)
        .filter { isRawSensor(it.stringType, it.name) }
        .sortedBy { rawSensorPriority(it.stringType, it.name) }

    private val recordings = LinkedHashMap<Sensor, Recording>()

    val isSupported get() = beatSensor != null || rawSensors.isNotEmpty()

    fun start() {
        recordings.clear()
        beatSensor?.let { recordings[it] = Recording() }
        rawSensors.forEach { recordings[it] = Recording() }
        recordings.keys.forEach {
            sensorManager.registerListener(this, it, SAMPLING_PERIOD_US)
        }
        // Only for live feedback
        heartRateSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun evaluate(): Outcome {
        for ((sensor, recording) in recordings) {
            val times = recording.timesMs
            // The signal needs some time to settle
            val skip = times.indexOfFirst { it >= times[0] + SETTLE_MS }
            if (skip < 0) continue
            val usedTimes = times.drop(skip).toDoubleArray()
            val result = if (sensor == beatSensor) {
                StressCalculator.fromBeats(listOf(usedTimes))
            } else {
                StressCalculator.fromPpg(usedTimes, recording.values.drop(skip).toDoubleArray())
            }
            if (result != null) return Outcome.Success(result)
        }
        return if (recordings.values.all { it.timesMs.isEmpty() }) Outcome.NoData else Outcome.PoorSignal
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.isEmpty()) return
        if (event.sensor == heartRateSensor) {
            onHeartRate(event.values[0].toInt())
            return
        }
        val recording = recordings[event.sensor] ?: return
        // For the beat sensor, the value is the confidence that this was a beat
        if (event.sensor == beatSensor && event.values[0] < 0.5f) return
        val timeMs = event.timestamp / 1e6
        if (recording.timesMs.isNotEmpty() && timeMs <= recording.timesMs.last()) return
        recording.timesMs.add(timeMs)
        recording.values.add(event.values[0].toDouble())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        return
    }

    companion object {
        private const val SAMPLING_PERIOD_US = 10_000
        private const val SETTLE_MS = 5000

        private fun tokens(stringType: String?, name: String?) =
            "${stringType.orEmpty()} ${name.orEmpty()}".lowercase(Locale.ROOT)
                .split(Regex("[^a-z0-9]+")).toSet()

        /**
         * Raw optical sensors have no standard type, so they can only be found by their name,
         * e.g. "com.samsung.sensor.hrm_led_ir".
         */
        internal fun isRawSensor(stringType: String?, name: String?): Boolean {
            val tokens = tokens(stringType, name)
            return "ppg" in tokens || ("hrm" in tokens && ("led" in tokens || "raw" in tokens))
        }

        internal fun rawSensorPriority(stringType: String?, name: String?): Int {
            val tokens = tokens(stringType, name)
            return when {
                "ir" in tokens -> 0
                "green" in tokens -> 1
                "red" in tokens -> 2
                else -> 3
            }
        }
    }
}
