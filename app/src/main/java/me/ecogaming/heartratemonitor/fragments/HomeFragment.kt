package me.ecogaming.heartratemonitor.fragments

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.MaterialFadeThrough
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.ecogaming.heartratemonitor.R
import me.ecogaming.heartratemonitor.database.HeartRateHistory
import me.ecogaming.heartratemonitor.database.HeartRateHistoryEntry
import me.ecogaming.heartratemonitor.database.HistoryChanges
import me.ecogaming.heartratemonitor.database.StressHistory
import me.ecogaming.heartratemonitor.databinding.FragmentHomeBinding
import me.ecogaming.heartratemonitor.stress.StressCalculator
import me.ecogaming.heartratemonitor.stress.StressNorm
import java.util.Date

class HomeFragment : Fragment(), SensorEventListener {

    private var _binding: FragmentHomeBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var sensorManager: SensorManager
    private var heartRateSensor: Sensor? = null
    private var measure = false
    private val values = ArrayList<Int>()
    private var average = 0
    private lateinit var date: Date

    private lateinit var heartRateHistory: HeartRateHistory

    private val heartRateRequestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                measureHeartRate()
            } else {
                showBodySensorRationale(requireContext())
                measure = false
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

        sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        heartRateSensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)

        heartRateHistory = HeartRateHistory(requireContext())

        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val menuHost: MenuHost = requireActivity()
        menuHost.addMenuProvider(
            object : MenuProvider {
                override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                    menuInflater.inflate(R.menu.menu_main, menu)
                }

                override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                    return when (menuItem.itemId) {
                        R.id.action_settings -> {
                            findNavController().navigate(R.id.action_homeFragment_to_settingsFragment)
                            true
                        }
                        R.id.action_about -> {
                            findNavController().navigate(R.id.action_homeFragment_to_aboutFragment)
                            true
                        }
                        else -> false
                    }
                }
            },
            viewLifecycleOwner, Lifecycle.State.RESUMED
        )

        binding.tileHeartRate.textTileLabel.setText(R.string.latest_heart_rate)
        binding.tileStress.textTileLabel.setText(R.string.latest_stress)
        showLatest()

        binding.buttonMeasureHeartRate.setOnClickListener {
            measure = !measure
            if (measure) {
                measureHeartRate()
            } else {
                stopMeasuringHeartRate()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_HEART_RATE) {
            val heartRate = event.values[0]
            val heartRateInt = heartRate.toInt()
            showHeartRate(heartRateInt)
            binding.pulse.heartRate = heartRateInt
            if (heartRate > 0) {
                if (average == 0) {
                    date = Date()
                }
                values.add(heartRateInt)
                val sum = values.sum()
                average = sum / values.size
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        return
    }

    override fun onPause() {
        super.onPause()
        if (measure) {
            stopMeasuringHeartRate()
            measure = false
        }
    }

    private fun measureHeartRate() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.BODY_SENSORS) == PackageManager.PERMISSION_GRANTED) {
            values.clear()
            average = 0
            sensorManager.registerListener(this, heartRateSensor, SensorManager.SENSOR_DELAY_NORMAL)
            showHeartRate(0)
            binding.pulse.heartRate = 0
            binding.pulse.isMeasuring = true
            binding.textStatus.setText(R.string.heart_rate_measuring)
            binding.buttonMeasureHeartRate.setText(R.string.button_measure_heart_rate_stop)
            binding.buttonMeasureHeartRate.setIconResource(R.drawable.ic_stop)
        } else {
            if (ActivityCompat.shouldShowRequestPermissionRationale(requireActivity(), Manifest.permission.BODY_SENSORS)) {
                showBodySensorRationale(requireContext())
                measure = false
            } else {
                heartRateRequestPermissionLauncher.launch(Manifest.permission.BODY_SENSORS)
            }
        }
    }

    private fun stopMeasuringHeartRate() {
        sensorManager.unregisterListener(this)
        binding.pulse.isMeasuring = false
        binding.textStatus.setText(
            if (average > 0) R.string.heart_rate_result else R.string.heart_rate_not_detected
        )
        showHeartRate(average)
        binding.buttonMeasureHeartRate.setText(R.string.button_measure_heart_rate)
        binding.buttonMeasureHeartRate.setIconResource(R.drawable.ic_heart)

        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        if (sharedPreferences.getBoolean("pref_save_history", true) && average > 0) {
            val entry = HeartRateHistoryEntry(date, average)
            try {
                heartRateHistory.pushValue(entry)
            } catch (e: SQLiteException) {
                Log.e("HomeFragment", "Saving failed", e)
                binding.textStatus.setText(R.string.saving_failed)
            }
        }
    }

    /** Shows a heart instead of the value while it is 0. */
    private fun showHeartRate(heartRate: Int) {
        binding.imageHero.isVisible = heartRate <= 0
        binding.textHero.isVisible = heartRate > 0
        binding.textHeroCaption.isVisible = heartRate > 0
        binding.textHero.text = heartRate.toString()
        binding.textHeroCaption.setText(R.string.unit_bpm)
    }

    /** Keeps the latest values up to date. The view has to exist, because they are loaded in the background. */
    private fun showLatest() {
        val norm = StressNorm.of(PreferenceManager.getDefaultSharedPreferences(requireContext()))
        val stressHistory = StressHistory(requireContext())
        viewLifecycleOwner.lifecycleScope.launch {
            HistoryChanges.version.collectLatest {
                val (heartRate, stress) = withContext(Dispatchers.IO) {
                    heartRateHistory.queryList(1).firstOrNull()?.heartRateValue to
                            stressHistory.queryList(1).firstOrNull()?.let { StressCalculator.score(it.rmssd, norm) }
                }
                binding.groupLatest.isVisible = heartRate != null || stress != null
                binding.tileHeartRate.textTileValue.text = heartRate?.toString() ?: "–"
                binding.tileStress.textTileValue.text = stress?.toString() ?: "–"
            }
        }
    }

    private fun showBodySensorRationale(context: Context) {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.body_sensors_permission_dialog_title)
            .setMessage(R.string.body_sensors_permission_dialog_message)
            .setPositiveButton(R.string.body_sensors_permission_dialog_go_to_settings) { _, _ ->
                // Open app settings
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                val uri =
                    Uri.fromParts("package", context.packageName, null)
                intent.data = uri
                context.startActivity(intent)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}