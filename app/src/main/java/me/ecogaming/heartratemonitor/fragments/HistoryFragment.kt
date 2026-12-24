package me.ecogaming.heartratemonitor.fragments

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.preference.PreferenceManager
import com.google.android.material.color.MaterialColors
import me.ecogaming.heartratemonitor.R
import me.ecogaming.heartratemonitor.database.HeartRateHistory
import me.ecogaming.heartratemonitor.database.StressHistory
import me.ecogaming.heartratemonitor.databinding.FragmentHistoryBinding
import me.ecogaming.heartratemonitor.databinding.ItemHistoryBinding
import me.ecogaming.heartratemonitor.history.ChartPoint
import me.ecogaming.heartratemonitor.history.HistoryChartView
import me.ecogaming.heartratemonitor.history.HistoryPeriod
import me.ecogaming.heartratemonitor.history.HistoryRange
import me.ecogaming.heartratemonitor.history.Measurement
import me.ecogaming.heartratemonitor.stress.StressCalculator
import me.ecogaming.heartratemonitor.stress.StressLevel
import me.ecogaming.heartratemonitor.stress.StressNorm
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var heartRateHistory: HeartRateHistory
    private lateinit var stressHistory: StressHistory

    private var showStress = true
    private var measurements = emptyList<Measurement>()
    private lateinit var period: HistoryPeriod

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        heartRateHistory = HeartRateHistory(requireContext())
        stressHistory = StressHistory(requireContext())

        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val menuHost: MenuHost = requireActivity()
        menuHost.addMenuProvider(
            object : MenuProvider {
                override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                    menuInflater.inflate(R.menu.menu_history, menu)
                }

                override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                    return when (menuItem.itemId) {
                        R.id.action_clear_history -> {
                            clearHistory()
                            true
                        }
                        else -> false
                    }
                }
            },
            viewLifecycleOwner, Lifecycle.State.RESUMED
        )

        binding.buttonPrevious.setOnClickListener { showPeriod(period.move(-1)) }
        binding.buttonNext.setOnClickListener { showPeriod(period.move(1)) }
        binding.chartHistory.onPointSelected = { showSelection(it) }
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // The toggle groups restore their checked buttons before this
        binding.toggleType.addOnButtonCheckedListener { _, _, isChecked -> if (isChecked) loadMeasurements() }
        binding.toggleRange.addOnButtonCheckedListener { _, _, isChecked -> if (isChecked) showCurrentPeriod() }
        loadMeasurements()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun loadMeasurements() {
        showStress = binding.toggleType.checkedButtonId == R.id.button_type_stress
        measurements = if (showStress) {
            val norm = StressNorm.of(PreferenceManager.getDefaultSharedPreferences(requireContext()))
            stressHistory.queryList().map {
                Measurement(it.dateTime.time, StressCalculator.score(it.rmssd, norm))
            }
        } else {
            heartRateHistory.queryList().map { Measurement(it.dateTime.time, it.heartRateValue) }
        }
        showCurrentPeriod()
    }

    private fun showCurrentPeriod() {
        val range = when (binding.toggleRange.checkedButtonId) {
            R.id.button_range_day -> HistoryRange.DAY
            R.id.button_range_month -> HistoryRange.MONTH
            else -> HistoryRange.WEEK
        }
        showPeriod(HistoryPeriod.containing(range, System.currentTimeMillis()))
    }

    private fun showPeriod(newPeriod: HistoryPeriod) {
        period = newPeriod
        val entries = measurements.filter { it.time in period }.sortedByDescending { it.time }

        binding.textPeriod.text = periodTitle()
        binding.buttonPrevious.isEnabled = measurements.any { it.time < period.startTime }
        binding.buttonNext.isEnabled = period.endTime <= System.currentTimeMillis()

        val average = if (entries.isEmpty()) null else entries.map { it.value }.average().roundToInt()
        binding.textAverage.text = average?.toString() ?: "–"
        binding.textLowest.text = entries.minOfOrNull { it.value }?.toString() ?: "–"
        binding.textHighest.text = entries.maxOfOrNull { it.value }?.toString() ?: "–"

        val ticks = if (showStress) {
            listOf(0, StressLevel.MEDIUM.minScore, StressLevel.HIGH.minScore, 100)
        } else {
            heartRateTicks(entries)
        }
        val zones = if (showStress) {
            StressLevel.values().mapIndexed { i, level ->
                HistoryChartView.Zone(ticks[i], ticks[i + 1], stressColor(level))
            }
        } else {
            emptyList()
        }
        binding.chartHistory.setData(period.chartPoints(measurements), axisLabels(), ticks, zones, average)
        binding.legendStress.isVisible = showStress
        showSelection(null)

        binding.textEmpty.isVisible = entries.isEmpty()
        showEntries(entries)
    }

    private fun showSelection(point: ChartPoint?) {
        binding.textSelection.text = when {
            point == null -> getString(if (showStress) R.string.chart_unit_stress else R.string.chart_unit_heart_rate)
            point.count == 1 && period.range == HistoryRange.DAY ->
                getString(R.string.chart_selection, formatTime(point.time), point.average)
            point.count == 1 -> getString(R.string.chart_selection, formatDay(point.time), point.average)
            else -> getString(
                R.string.chart_selection_range, formatDay(point.time), point.average, point.min, point.max
            )
        }
    }

    private fun showEntries(entries: List<Measurement>) {
        binding.listHistory.removeAllViews()
        for (entry in entries) {
            val item = ItemHistoryBinding.inflate(layoutInflater, binding.listHistory, true)
            val level = StressLevel.of(entry.value)
            item.textValue.text = if (showStress) {
                getString(StressFragment.stressLevelName(level))
            } else {
                getString(R.string.text_heart_rate, entry.value.toString())
            }
            item.textScore.text = if (showStress) entry.value.toString() else ""
            item.textTime.text = getString(
                R.string.history_entry_time, formatDay(entry.time), formatTime(entry.time)
            )
            val color = if (showStress) {
                stressColor(level)
            } else {
                MaterialColors.getColor(item.root, com.google.android.material.R.attr.colorPrimary)
            }
            item.viewColor.backgroundTintList = ColorStateList.valueOf(color)
        }
    }

    private fun stressColor(level: StressLevel) = ContextCompat.getColor(
        requireContext(), when (level) {
            StressLevel.LOW -> R.color.stress_low
            StressLevel.MEDIUM -> R.color.stress_medium
            StressLevel.HIGH -> R.color.stress_high
        }
    )

    /** Round limits around the shown values, at least from 50 to 100 bpm. */
    private fun heartRateTicks(entries: List<Measurement>): List<Int> {
        val lowest = minOf(50, (entries.minOfOrNull { it.value } ?: 50) / 25 * 25)
        val highest = maxOf(100, ((entries.maxOfOrNull { it.value } ?: 100) + 24) / 25 * 25)
        return (lowest / 25 * 25..highest step 25).toList()
    }

    private fun axisLabels(): List<HistoryChartView.Label> {
        val days = period.dayStarts.dropLast(1)
        return when (period.range) {
            HistoryRange.DAY -> listOf(0, 6, 12, 18, 24).map {
                HistoryChartView.Label(it / 24f, it.toString())
            }
            HistoryRange.WEEK -> {
                val format = SimpleDateFormat("EEE", Locale.getDefault())
                days.mapIndexed { i, day ->
                    HistoryChartView.Label((i + 0.5f) / days.size, format.format(Date(day)))
                }
            }
            HistoryRange.MONTH -> days.indices.filter { it % 7 == 0 }.map {
                HistoryChartView.Label((it + 0.5f) / days.size, (it + 1).toString())
            }
        }
    }

    private fun periodTitle(): String {
        val flags = when (period.range) {
            HistoryRange.DAY -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or
                    DateUtils.FORMAT_ABBREV_ALL
            HistoryRange.WEEK -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL
            HistoryRange.MONTH -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or
                    DateUtils.FORMAT_SHOW_YEAR
        }
        return DateUtils.formatDateRange(requireContext(), period.startTime, period.endTime - 1, flags)
    }

    private fun formatDay(time: Long) = DateUtils.formatDateTime(
        requireContext(), time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
    )

    private fun formatTime(time: Long) = DateFormat.getTimeFormat(requireContext()).format(Date(time))

    private fun clearHistory() {
        val builder: AlertDialog.Builder = AlertDialog.Builder(requireContext())
        builder.setTitle(R.string.clear_history)
            .setMessage(R.string.clear_history_dialog_message)
            .setPositiveButton(R.string.clear_history) { _, _ ->
                heartRateHistory.clearList()
                stressHistory.clearList()
                loadMeasurements()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
