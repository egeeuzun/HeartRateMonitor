package me.ecogaming.heartratemonitor.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import androidx.core.os.bundleOf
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
import me.ecogaming.heartratemonitor.database.HistoryChanges
import me.ecogaming.heartratemonitor.database.StressHistory
import me.ecogaming.heartratemonitor.databinding.FragmentHistoryBinding
import me.ecogaming.heartratemonitor.history.HistoryListAdapter
import me.ecogaming.heartratemonitor.history.HistoryRow
import me.ecogaming.heartratemonitor.stress.StressCalculator
import me.ecogaming.heartratemonitor.stress.StressLevel
import me.ecogaming.heartratemonitor.stress.StressNorm

/** Lists every saved measurement, newest first. The cards above open the charts of one type. */
class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var heartRateHistory: HeartRateHistory
    private lateinit var stressHistory: StressHistory
    private val adapter = HistoryListAdapter()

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

        binding.listHistory.adapter = adapter
        binding.listHistory.itemAnimator = null

        binding.cardHeartRate.textCardTitle.setText(R.string.heart_rate)
        binding.cardStress.textCardTitle.setText(R.string.stress_view)
        binding.cardHeartRate.root.setOnClickListener { showCharts(false) }
        binding.cardStress.root.setOnClickListener { showCharts(true) }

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
        // The newest entry of each type
        val entries = rows.filterIsInstance<HistoryRow.Entry>()
        val heartRate = entries.firstOrNull { it.score == null }?.heartRate
        val score = entries.firstNotNullOfOrNull { it.score }
        binding.cardHeartRate.textCardValue.text =
            if (heartRate == null) "–" else getString(R.string.text_heart_rate, heartRate.toString())
        binding.cardStress.textCardValue.text =
            if (score == null) "–" else getString(StressLevel.of(score).label)
        binding.listHistory.scrollToPosition(0)
        binding.textEmpty.isVisible = rows.isEmpty()
    }

    private fun showCharts(stress: Boolean) {
        val navController = findNavController()
        // Both cards may be pressed at the same time
        if (navController.currentDestination?.id != R.id.historyFragment) return
        navController.navigate(
            R.id.action_historyFragment_to_historyChartsFragment,
            bundleOf(
                HistoryChartsFragment.ARG_SHOW_STRESS to stress,
                HistoryChartsFragment.ARG_TITLE to getString(if (stress) R.string.stress_view else R.string.heart_rate)
            )
        )
    }

    private fun clearHistory() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.clear_history)
            .setMessage(R.string.clear_history_dialog_message)
            .setPositiveButton(R.string.clear_history) { _, _ ->
                heartRateHistory.clearList()
                stressHistory.clearList()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
