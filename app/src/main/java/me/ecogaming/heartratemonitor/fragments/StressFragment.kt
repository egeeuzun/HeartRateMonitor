package me.ecogaming.heartratemonitor.fragments

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.hardware.SensorManager
import android.os.Bundle
import android.os.CountDownTimer
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.google.android.material.transition.MaterialFadeThrough
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        recorder = StressRecorder(sensorManager) { heartRate ->
            binding.pulse.heartRate = heartRate
            binding.textHeroCaption.text =
                if (heartRate > 0) getString(R.string.text_heart_rate, heartRate.toString()) else ""
        }
        stressHistory = StressHistory(requireContext())

        _binding = FragmentStressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tileVariability.textTileLabel.setText(R.string.variability)
        binding.tileHeartRate.textTileLabel.setText(R.string.heart_rate)
        binding.tileAverage.textTileLabel.setText(R.string.your_average)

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
        binding.barStress.isVisible = false
        binding.textStressHint.isVisible = false
        binding.progressStress.progress = 0
        binding.progressStress.isVisible = true
        binding.pulse.heartRate = 0
        binding.pulse.isMeasuring = true
        showHeroText("", "")
        binding.textStressStatus.setText(R.string.stress_measuring)
        binding.buttonMeasureStress.setText(R.string.button_measure_heart_rate_stop)
        binding.buttonMeasureStress.setIconResource(R.drawable.ic_stop)
        binding.root.keepScreenOn = true

        recorder.start()
        timer = object : CountDownTimer(DURATION_MS, 100) {
            override fun onTick(millisUntilFinished: Long) {
                binding.progressStress.progress = (1000 - millisUntilFinished * 1000 / DURATION_MS).toInt()
                binding.textHero.text =
                    getString(R.string.seconds_left, ((millisUntilFinished + 999) / 1000).toInt())
            }

            override fun onFinish() {
                recorder.finish { outcome ->
                    stopMeasuring()
                    when (outcome) {
                        is StressRecorder.Outcome.Success -> showResult(outcome.result)
                        StressRecorder.Outcome.PoorSignal -> binding.textStressStatus.setText(R.string.stress_poor_signal)
                        StressRecorder.Outcome.NoData -> binding.textStressStatus.setText(R.string.stress_no_data)
                    }
                }
            }
        }.start()
    }

    private fun stopMeasuring() {
        timer?.cancel()
        timer = null
        recorder.cancel()
        binding.root.keepScreenOn = false
        binding.progressStress.isInvisible = true
        binding.pulse.isMeasuring = false
        binding.imageHero.isVisible = true
        binding.textHero.isVisible = false
        binding.textHeroCaption.isVisible = false
        binding.buttonMeasureStress.setText(R.string.button_measure_heart_rate)
        binding.buttonMeasureStress.setIconResource(R.drawable.ic_stress)
    }

    private fun showHeroText(text: String, caption: String) {
        binding.imageHero.isVisible = false
        binding.textHero.isVisible = true
        binding.textHeroCaption.isVisible = true
        binding.textHero.text = text
        binding.textHeroCaption.text = caption
    }

    private fun showResult(result: StressResult) {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val norm = StressNorm.of(sharedPreferences)
        val score = StressCalculator.score(result.rmssd, norm)

        showHeroText(score.toString(), getString(R.string.out_of_100))
        binding.textStressStatus.setText(StressLevel.of(score).label)
        binding.textStressHint.setText(R.string.stress_set_age)
        binding.textStressHint.isVisible = norm == null
        binding.barStress.isVisible = true
        binding.barStress.setScores(score, null, "")
        binding.tileVariability.textTileValue.text = result.rmssd.roundToInt().toString()
        binding.tileHeartRate.textTileValue.text = result.heartRate.toString()
        binding.tileAverage.textTileValue.text = "–"
        binding.groupStressResult.isVisible = true
        ViewCompat.performHapticFeedback(binding.root, HapticFeedbackConstantsCompat.CONFIRM)

        val entry = StressHistoryEntry(Date(), result.rmssd, result.heartRate)
        val save = sharedPreferences.getBoolean("pref_save_history", true)
        val history = stressHistory
        // Saving must also finish if the user leaves this screen, so it is not cancelled with the view
        requireActivity().lifecycleScope.launch {
            var savingFailed = false
            val average = withContext(Dispatchers.IO) {
                // Compare to earlier measurements only, so query before saving
                val scores = history.queryList().map { StressCalculator.score(it.rmssd, norm) }
                if (save) {
                    try {
                        history.pushValue(entry)
                    } catch (e: SQLiteException) {
                        Log.e("StressFragment", "Saving failed", e)
                        savingFailed = true
                    }
                }
                if (scores.isEmpty()) null else scores.average().roundToInt()
            }
            if (savingFailed) _binding?.textStressStatus?.setText(R.string.saving_failed)
            if (average != null) _binding?.let {
                it.tileAverage.textTileValue.text = average.toString()
                it.barStress.setScores(score, average, getString(R.string.your_average))
            }
        }
    }

    companion object {
        private const val DURATION_MS = 60_000L
    }
}
