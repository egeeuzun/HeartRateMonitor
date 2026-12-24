package me.ecogaming.heartratemonitor.fragments

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.SensorManager
import android.os.Bundle
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import me.ecogaming.heartratemonitor.R
import me.ecogaming.heartratemonitor.database.StressHistory
import me.ecogaming.heartratemonitor.database.StressHistoryEntry
import me.ecogaming.heartratemonitor.databinding.FragmentStressBinding
import me.ecogaming.heartratemonitor.stress.StressCalculator
import me.ecogaming.heartratemonitor.stress.StressLevel
import me.ecogaming.heartratemonitor.stress.StressNorm
import me.ecogaming.heartratemonitor.stress.StressRecorder
import me.ecogaming.heartratemonitor.stress.StressResult
import java.util.Date
import kotlin.math.roundToInt

class StressFragment : Fragment() {

    private var _binding: FragmentStressBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var recorder: StressRecorder
    private lateinit var stressHistory: StressHistory
    private var timer: CountDownTimer? = null

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                startMeasuring()
            } else {
                binding.textStressStatus.setText(R.string.body_sensors_permission_dialog_message)
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        recorder = StressRecorder(sensorManager) { heartRate ->
            binding.textStressHeartRate.text =
                if (heartRate > 0) getString(R.string.text_heart_rate, heartRate.toString()) else ""
        }
        stressHistory = StressHistory(requireContext())

        _binding = FragmentStressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.buttonMeasureStress.setOnClickListener {
            if (timer != null) {
                stopMeasuring()
                binding.textStressStatus.setText(R.string.stress_idle)
            } else if (ContextCompat.checkSelfPermission(
                    requireContext(), Manifest.permission.BODY_SENSORS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                startMeasuring()
            } else {
                requestPermissionLauncher.launch(Manifest.permission.BODY_SENSORS)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (timer != null) {
            stopMeasuring()
            binding.textStressStatus.setText(R.string.stress_idle)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun startMeasuring() {
        if (!recorder.isSupported) {
            binding.textStressStatus.setText(R.string.stress_unsupported)
            return
        }
        binding.groupStressResult.isVisible = false
        binding.progressStress.progress = 0
        binding.progressStress.isVisible = true
        binding.textStressStatus.setText(R.string.stress_measuring)
        binding.buttonMeasureStress.setText(R.string.button_measure_heart_rate_stop)
        binding.root.keepScreenOn = true

        recorder.start()
        timer = object : CountDownTimer(DURATION_MS, 500) {
            override fun onTick(millisUntilFinished: Long) {
                binding.progressStress.progress = (100 - millisUntilFinished * 100 / DURATION_MS).toInt()
            }

            override fun onFinish() {
                stopMeasuring()
                when (val outcome = recorder.evaluate()) {
                    is StressRecorder.Outcome.Success -> showResult(outcome.result)
                    StressRecorder.Outcome.PoorSignal -> binding.textStressStatus.setText(R.string.stress_poor_signal)
                    StressRecorder.Outcome.NoData -> binding.textStressStatus.setText(R.string.stress_no_data)
                }
            }
        }.start()
    }

    private fun stopMeasuring() {
        timer?.cancel()
        timer = null
        recorder.stop()
        binding.root.keepScreenOn = false
        binding.progressStress.isVisible = false
        binding.textStressHeartRate.text = ""
        binding.buttonMeasureStress.setText(R.string.button_measure_heart_rate)
    }

    private fun showResult(result: StressResult) {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val norm = StressNorm.of(sharedPreferences)
        val score = StressCalculator.score(result.rmssd, norm)
        // Compare to earlier measurements only, so query before saving
        val scores = stressHistory.queryList().map { StressCalculator.score(it.rmssd, norm) }
        val average = if (scores.isEmpty()) null else scores.average().roundToInt()

        binding.textStressStatus.setText(stressLevelName(StressLevel.of(score)))
        binding.gaugeStress.setScores(score, average)
        val details = getString(
            R.string.stress_details, score, result.rmssd.roundToInt(), result.heartRate
        )
        binding.textStressDetails.text = listOfNotNull(
            details,
            average?.let { getString(R.string.stress_average, it) },
            if (norm == null) getString(R.string.stress_set_age) else null
        ).joinToString("\n")
        binding.groupStressResult.isVisible = true

        if (sharedPreferences.getBoolean("pref_save_history", true)) {
            stressHistory.pushValue(
                StressHistoryEntry(Date(), result.rmssd, result.heartRate)
            )
        }
    }

    companion object {
        private const val DURATION_MS = 60_000L

        fun stressLevelName(level: StressLevel) = when (level) {
            StressLevel.LOW -> R.string.stress_level_low
            StressLevel.MEDIUM -> R.string.stress_level_medium
            StressLevel.HIGH -> R.string.stress_level_high
        }
    }
}
