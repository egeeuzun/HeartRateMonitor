package me.ecogaming.heartratemonitor.fragments

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import me.ecogaming.heartratemonitor.R
import me.ecogaming.heartratemonitor.database.HeartRateHistory
import me.ecogaming.heartratemonitor.database.StressHistory
import me.ecogaming.heartratemonitor.databinding.FragmentHistoryBinding
import me.ecogaming.heartratemonitor.stress.StressLevel
import java.text.DateFormat

class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private lateinit var heartRateHistory: HeartRateHistory
    private lateinit var stressHistory: StressHistory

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

        binding.buttonShowLastEntry.setOnClickListener {
            showEntries(heartRateHistory.queryList().map { it.toString() })
        }

        binding.buttonShowStressHistory.setOnClickListener {
            val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            showEntries(stressHistory.queryList().map {
                val level = getString(StressFragment.stressLevelName(StressLevel.of(it.score)))
                "${format.format(it.dateTime)} - $level (${it.score}/100)"
            })
        }
    }

    private fun showEntries(entries: List<String>) {
        if (entries.isNotEmpty()) {
            val builder: AlertDialog.Builder = AlertDialog.Builder(requireContext())
            builder.setTitle(R.string.alert_dialog_recent_measurements)
                .setMessage(entries.joinToString("\n"))
                .setNegativeButton(R.string.alert_dialog_close, null)
                .show()
        } else {
            Toast.makeText(requireContext(), R.string.history_no_entries, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun clearHistory() {
        val builder: AlertDialog.Builder = AlertDialog.Builder(requireContext())
        builder.setTitle(R.string.clear_history)
            .setMessage(R.string.clear_history_dialog_message)
            .setPositiveButton(R.string.clear_history) { _, _ ->
                heartRateHistory.clearList()
                stressHistory.clearList()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}