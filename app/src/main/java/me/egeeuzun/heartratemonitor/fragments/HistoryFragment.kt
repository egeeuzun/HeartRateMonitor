package me.egeeuzun.heartratemonitor.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceManager
import com.google.android.material.transition.MaterialFadeThrough
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.egeeuzun.heartratemonitor.R
import me.egeeuzun.heartratemonitor.database.HeartRateHistory
import me.egeeuzun.heartratemonitor.database.HistoryChanges
import me.egeeuzun.heartratemonitor.database.StressHistory
import me.egeeuzun.heartratemonitor.databinding.FragmentHistoryBinding
import me.egeeuzun.heartratemonitor.history.HistoryListAdapter
import me.egeeuzun.heartratemonitor.history.HistoryRow
import me.egeeuzun.heartratemonitor.stress.StressCalculator
import me.egeeuzun.heartratemonitor.stress.StressNorm

/** Lists every saved measurement, newest first. Pressing one opens the charts of its type. */
class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var heartRateHistory: HeartRateHistory
    private lateinit var stressHistory: StressHistory
    private val adapter = HistoryListAdapter { showCharts(it.score != null) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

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

        binding.listHistory.adapter = adapter
        binding.listHistory.itemAnimator = null

        val preferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        binding.cardSavingOff.isVisible = !preferences.getBoolean("pref_save_history", true)
        binding.buttonSavingOn.setOnClickListener {
            preferences.edit { putBoolean("pref_save_history", true) }
            binding.cardSavingOff.isVisible = false
        }

        // Loads the measurements now and again whenever one is saved
        viewLifecycleOwner.lifecycleScope.launch {
            HistoryChanges.version.collectLatest { loadRows() }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.listHistory.adapter = null
        _binding = null
    }

    private suspend fun loadRows() {
        val norm = StressNorm.of(PreferenceManager.getDefaultSharedPreferences(requireContext()))
        val rows = withContext(Dispatchers.IO) {
            HistoryRow.of(
                heartRateHistory.queryList().map {
                    HistoryRow.Entry(it.dateTime.time, it.heartRateValue, null)
                } + stressHistory.queryList().map {
                    HistoryRow.Entry(it.dateTime.time, it.heartRate, StressCalculator.score(it.rmssd, norm))
                }
            )
        }
        adapter.setRows(rows)
        binding.listHistory.scrollToPosition(0)
        binding.textEmpty.isVisible = rows.isEmpty()
    }

    private fun showCharts(stress: Boolean) {
        val navController = findNavController()
        // Two entries may be pressed at the same time
        if (navController.currentDestination?.id != R.id.historyFragment) return
        navController.navigate(
            R.id.action_historyFragment_to_historyChartsFragment,
            bundleOf(
                HistoryChartsFragment.ARG_SHOW_STRESS to stress,
                HistoryChartsFragment.ARG_TITLE to getString(if (stress) R.string.stress_view else R.string.heart_rate)
            )
        )
    }
}
