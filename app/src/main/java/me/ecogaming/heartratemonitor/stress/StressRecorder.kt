package me.ecogaming.heartratemonitor.stress

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import java.util.Locale

/**
 * Records every sensor which exposes the timing of single heart beats. The regular heart rate
 * sensor is not enough, because it only reports a smoothed bpm value.
 *
 * The sensors send up to several hundred values per second, so everything except for the callbacks
 * happens on a separate thread.
 *
 * @param onHeartRate called on the main thread
 */
class StressRecorder(
    private val sensorManager: SensorManager,
    private val onHeartRate: (Int) -> Unit
) {

    sealed class Outcome {
        class Success(val result: StressResult) : Outcome()
        object PoorSignal : Outcome()
        /** The sensors exist, but the phone does not deliver their data to this app. */
        object NoData : Outcome()
    }

    private class Recording {
        private var timesMs = DoubleArray(INITIAL_CAPACITY)
        private var values = DoubleArray(INITIAL_CAPACITY)
        var size = 0
            private set

        fun add(timeMs: Double, value: Double) {
            if (size > 0 && timeMs <= timesMs[size - 1]) return
            if (size == timesMs.size) {
                timesMs = timesMs.copyOf(size * 2)
                values = values.copyOf(size * 2)
            }
            timesMs[size] = timeMs
            values[size] = value
            size++
        }

        /** Returns times and values without the beginning, as the signal needs some time to settle. */
        fun settled(): Pair<DoubleArray, DoubleArray> {
            var start = 0
            while (start < size && timesMs[start] < timesMs[0] + SETTLE_MS) start++
            return timesMs.copyOfRange(start, size) to values.copyOfRange(start, size)
        }
    }

    /** One measurement with its own thread, so a cancelled one can not affect the next one. */
    private inner class Session : SensorEventListener {
        val recordings = LinkedHashMap<Sensor, Recording>()
        val thread = HandlerThread("StressRecorder").apply { start() }
        val handler = Handler(thread.looper)

        @Volatile
        var isActive = true

        fun start() {
            beatSensor?.let { recordings[it] = Recording() }
            rawSensors.forEach { recordings[it] = Recording() }
            recordings.keys.forEach {
                sensorManager.registerListener(this, it, SAMPLING_PERIOD_US, handler)
            }
            // Only for live feedback
            heartRateSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, handler)
            }
        }

        fun stop() {
            isActive = false
            sensorManager.unregisterListener(this)
            thread.quitSafely()
        }

        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.isEmpty()) return
            val value = event.values[0]
            if (event.sensor == heartRateSensor) {
                mainHandler.post { if (isActive) onHeartRate(value.toInt()) }
                return
            }
            // For the beat sensor, the value is the confidence that this was a beat
            if (event.sensor == beatSensor && value < 0.5f) return
            recordings[event.sensor]?.add(event.timestamp / 1e6, value.toDouble())
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            return
        }

        fun evaluate(): Outcome {
            for ((sensor, recording) in recordings) {
                val (timesMs, values) = recording.settled()
                val result = if (sensor == beatSensor) {
                    StressCalculator.fromBeats(listOf(timesMs))
                } else {
                    StressCalculator.fromPpg(timesMs, values)
                }
                if (result != null) return Outcome.Success(result)
            }
            return if (recordings.values.all { it.size == 0 }) Outcome.NoData else Outcome.PoorSignal
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val heartRateSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)
    private val beatSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_BEAT)
    private val rawSensors: List<Sensor> = sensorManager.getSensorList(Sensor.TYPE_ALL)
        .filter { isRawSensor(it.stringType, it.name) }
        .sortedBy { rawSensorPriority(it.stringType, it.name) }

    private var session: Session? = null

    val isSupported get() = beatSensor != null || rawSensors.isNotEmpty()

    fun start() {
        cancel()
        session = Session().apply { start() }
    }

    /** Stops without a result. */
    fun cancel() {
        session?.stop()
        session = null
    }

    /** Stops and calls [onOutcome] on the main thread, unless [cancel] or [start] is called before. */
    fun finish(onOutcome: (Outcome) -> Unit) {
        val finished = session ?: return
        sensorManager.unregisterListener(finished)
        finished.handler.post {
            val outcome = finished.evaluate()
            mainHandler.post {
                if (session === finished) {
                    cancel()
                    onOutcome(outcome)
                }
            }
        }
    }

    companion object {
        private const val SAMPLING_PERIOD_US = 10_000
        private const val SETTLE_MS = 5000
        private const val INITIAL_CAPACITY = 8192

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
