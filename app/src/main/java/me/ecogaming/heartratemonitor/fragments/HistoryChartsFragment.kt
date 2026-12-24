package me.ecogaming.heartratemonitor.fragments

import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.ecogaming.heartratemonitor.R
import me.ecogaming.heartratemonitor.database.HeartRateHistory
import me.ecogaming.heartratemonitor.database.HistoryChanges
import me.ecogaming.heartratemonitor.database.StressHistory
import me.ecogaming.heartratemonitor.databinding.FragmentHistoryChartsBinding
import me.ecogaming.heartratemonitor.history.ChartPoint
import me.ecogaming.heartratemonitor.history.DayStripAdapter
import me.ecogaming.heartratemonitor.history.DaySummary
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

/** Charts and averages of a day, week or month, shown within [HistoryFragment]. */
class HistoryChartsFragment : Fragment() {

    private var _binding: FragmentHistoryChartsBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var heartRateHistory: HeartRateHistory
    private lateinit var stressHistory: StressHistory
    private lateinit var dayAdapter: DayStripAdapter

    private var showStress = true
    /** Until the user chooses a type, the one which was measured last is shown. */
    private var typeChosen = false
    private var range = HistoryRange.DAY
    private var loading: Job? = null
    private var measurements = emptyList<Measurement>()
    private lateinit var period: HistoryPeriod

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            showStress = savedInstanceState.getBoolean(STATE_SHOW_STRESS)
            typeChosen = savedInstanceState.getBoolean(STATE_TYPE_CHOSEN)
            range = HistoryRange.values()[savedInstanceState.getInt(STATE_RANGE)]
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_STRESS, showStress)
        outState.putBoolean(STATE_TYPE_CHOSEN, typeChosen)
        outState.putInt(STATE_RANGE, range.ordinal)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        heartRateHistory = HeartRateHistory(requireContext())
        stressHistory = StressHistory(requireContext())

        _binding = FragmentHistoryChartsBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tileAverage.textTileLabel.setText(R.string.history_average)
        binding.tileLowest.textTileLabel.setText(R.string.history_lowest)
        binding.tileHighest.textTileLabel.setText(R.string.history_highest)

        dayAdapter = DayStripAdapter(requireContext()) {
            showPeriod(HistoryPeriod.containing(HistoryRange.DAY, it.start))
        }
        binding.listDays.adapter = dayAdapter
        binding.listDays.itemAnimator = null

        binding.toggleType.check(if (showStress) R.id.button_type_stress else R.id.button_type_heart_rate)
        binding.toggleRange.check(
            when (range) {
                HistoryRange.DAY -> R.id.button_range_day
                HistoryRange.WEEK -> R.id.button_range_week
                HistoryRange.MONTH -> R.id.button_range_month
            }
        )
        binding.toggleType.addOnButtonCheckedListener { _, checkedId, isChecked ->
            val stressChecked = checkedId == R.id.button_type_stress
            // Nothing to do if the type was set by loadMeasurements
            if (isChecked && stressChecked != showStress) {
                showStress = stressChecked
                typeChosen = true
                loadMeasurements()
            }
        }
        binding.toggleRange.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                range = when (checkedId) {
                    R.id.button_range_day -> HistoryRange.DAY
                    R.id.button_range_week -> HistoryRange.WEEK
                    else -> HistoryRange.MONTH
                }
                // Stay at the time which was shown before, but not in the future
                showPeriod(
                    HistoryPeriod.containing(range, minOf(period.endTime - 1, System.currentTimeMillis()))
                )
            }
        }
        binding.buttonPrevious.setOnClickListener { showPeriod(period.move(-1)) }
        binding.buttonNext.setOnClickListener { showPeriod(period.move(1)) }
        binding.chartHistory.onPointSelected = { showSelection(it) }

        showPeriod(HistoryPeriod.containing(range, System.currentTimeMillis()))
        // This also loads the measurements for the first time
        viewLifecycleOwner.lifecycleScope.launch {
            HistoryChanges.version.collect { loadMeasurements() }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun loadMeasurements() {
        val norm = StressNorm.of(PreferenceManager.getDefaultSharedPreferences(requireContext()))
        loading?.cancel()
        loading = viewLifecycleOwner.lifecycleScope.launch {
            if (!typeChosen) {
                showStress = withContext(Dispatchers.IO) { isStressLatest() }
                binding.toggleType.check(if (showStress) R.id.button_type_stress else R.id.button_type_heart_rate)
            }
            val loadStress = showStress
            val now = System.currentTimeMillis()
            val (loaded, days) = withContext(Dispatchers.IO) {
                val loaded = if (loadStress) {
                    stressHistory.queryList().map {
                        Measurement(it.dateTime.time, StressCalculator.score(it.rmssd, norm))
                    }
                } else {
                    heartRateHistory.queryList().map { Measurement(it.dateTime.time, it.heartRateValue) }
                }
                loaded.sortedByDescending { it.time } to DaySummary.of(loaded, now)
            }
            measurements = loaded
            if (loadStress) dayAdapter.setDays(days, 0, 100, ::valueColor)
            else dayAdapter.setDays(days, 40, 140, ::valueColor)
            (binding.listDays.layoutManager as LinearLayoutManager).scrollToPosition(days.lastIndex)
            showPeriod(HistoryPeriod.containing(range, now))
        }
    }

    private fun isStressLatest(): Boolean {
        val heartRate = heartRateHistory.queryList(1).firstOrNull() ?: return true
        val stress = stressHistory.queryList(1).firstOrNull() ?: return false
        return stress.dateTime >= heartRate.dateTime
    }

    private fun showPeriod(newPeriod: HistoryPeriod) {
        period = newPeriod
        val entries = measurements.filter { it.time in period }
        val values = entries.map { it.value }
        val average = if (values.isEmpty()) null else values.average().roundToInt()
        val isDay = period.range == HistoryRange.DAY

        if (isDay) dayAdapter.select(period.startTime)
        binding.listDays.isVisible = isDay
        binding.groupPeriod.isVisible = !isDay
        binding.textPeriod.text = periodTitle()
        binding.buttonPrevious.isEnabled = measurements.isNotEmpty() && measurements.last().time < period.startTime
        binding.buttonNext.isEnabled = period.endTime <= System.currentTimeMillis()

        binding.cardLevel.isVisible = showStress
        binding.groupSummary.isVisible = !showStress
        if (showStress) {
            showLevel(entries.firstOrNull(), average)
        } else {
            binding.tileAverage.textTileValue.text = average?.toString() ?: "–"
            binding.tileLowest.textTileValue.text = values.minOrNull()?.toString() ?: "–"
            binding.tileHighest.textTileValue.text = values.maxOrNull()?.toString() ?: "–"
        }

        val levels = StressLevel.values()
        val ticks = if (showStress) levels.map { it.minScore } + 100 else heartRateTicks(values)
        val zones = if (showStress) {
            levels.mapIndexed { i, level ->
                HistoryChartView.Zone(ticks[i], ticks[i + 1], ContextCompat.getColor(requireContext(), level.color))
            }
        } else {
            emptyList()
        }
        binding.chartHistory.setData(period.chartPoints(entries), axisLabels(), ticks, zones, average)
        showSelection(null)

        binding.distributionStress.isVisible = showStress && entries.isNotEmpty()
        if (showStress) binding.distributionStress.setScores(values)
        // For stress, the level card already says this
        binding.textEmpty.isVisible = entries.isEmpty() && !showStress
    }

    /** Shows the latest value of a day, or the average for longer periods. */
    private fun showLevel(latest: Measurement?, average: Int?) {
        val isDay = period.range == HistoryRange.DAY
        val score = if (isDay) latest?.value else average
        binding.textLevel.text = if (score == null) "–" else getString(StressLevel.of(score).label)
        binding.textLevelTime.text = when {
            latest == null -> getString(R.string.history_no_entries_period)
            isDay -> getString(
                R.string.latest_time, DateFormat.getTimeFormat(requireContext()).format(Date(latest.time))
            )
            else -> getString(R.string.history_average)
        }
        binding.barStress.setScores(score, if (isDay) average else null, getString(R.string.daily_average))
    }

    private fun showSelection(point: ChartPoint?) {
        binding.textSelection.text = when {
            point == null -> getString(
                when {
                    !showStress -> R.string.chart_unit_heart_rate
                    period.range == HistoryRange.DAY -> R.string.stress_through_day
                    else -> R.string.chart_unit_stress
                }
            )
            period.range == HistoryRange.DAY -> getString(
                R.string.chart_selection,
                DateFormat.getTimeFormat(requireContext()).format(Date(point.time)), point.average
            )
            point.count == 1 -> getString(R.string.chart_selection, formatDay(point.time), point.average)
            else -> getString(
                R.string.chart_selection_range, formatDay(point.time), point.average, point.min, point.max
            )
        }
    }

    private fun valueColor(value: Int) = if (showStress) {
        ContextCompat.getColor(requireContext(), StressLevel.of(value).color)
    } else {
        MaterialColors.getColor(requireContext(), androidx.appcompat.R.attr.colorPrimary, 0)
    }

    /** Round limits around the shown values, at least from 50 to 100 bpm. */
    private fun heartRateTicks(values: List<Int>): List<Int> {
        val lowest = minOf(50, (values.minOrNull() ?: 50) / 25 * 25)
        val highest = maxOf(100, ((values.maxOrNull() ?: 100) + 24) / 25 * 25)
        return (lowest..highest step 25).toList()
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
        val flags = if (period.range == HistoryRange.MONTH) {
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR
        } else {
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL
        }
        return DateUtils.formatDateRange(requireContext(), period.startTime, period.endTime - 1, flags)
    }

    private fun formatDay(time: Long) = DateUtils.formatDateTime(
        requireContext(), time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
    )

    companion object {
        private const val STATE_SHOW_STRESS = "show_stress"
        private const val STATE_TYPE_CHOSEN = "type_chosen"
        private const val STATE_RANGE = "range"
    }
}
