package me.ecogaming.heartratemonitor.history

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import me.ecogaming.heartratemonitor.R
import me.ecogaming.heartratemonitor.databinding.ItemHistoryBinding
import me.ecogaming.heartratemonitor.databinding.ItemHistoryDayBinding
import me.ecogaming.heartratemonitor.stress.StressLevel
import java.util.Date

/** All measurements, grouped by day. */
class HistoryListAdapter(
    private val onEntryClick: (HistoryRow.Entry) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private class DayHolder(val binding: ItemHistoryDayBinding) : RecyclerView.ViewHolder(binding.root)

    private class EntryHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    private var rows = emptyList<HistoryRow>()

    @SuppressLint("NotifyDataSetChanged")
    fun setRows(rows: List<HistoryRow>) {
        this.rows = rows
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) = when (rows[position]) {
        is HistoryRow.Day -> TYPE_DAY
        is HistoryRow.Entry -> TYPE_ENTRY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_DAY) DayHolder(ItemHistoryDayBinding.inflate(inflater, parent, false))
        else EntryHolder(ItemHistoryBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is HistoryRow.Day -> (holder as DayHolder).binding.root.text = dayTitle(holder, row)
            is HistoryRow.Entry -> bindEntry(holder as EntryHolder, row)
        }
    }

    private fun dayTitle(holder: DayHolder, day: HistoryRow.Day): CharSequence {
        // Today and yesterday are shown as words
        if (DateUtils.isToday(day.start) || DateUtils.isToday(day.start + DateUtils.DAY_IN_MILLIS)) {
            return DateUtils.getRelativeTimeSpanString(
                day.start, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
            )
        }
        return DateUtils.formatDateTime(
            holder.itemView.context, day.start, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
        )
    }

    private fun bindEntry(holder: EntryHolder, entry: HistoryRow.Entry) {
        val context = holder.itemView.context
        val color: Int
        if (entry.score == null) {
            color = MaterialColors.getColor(holder.itemView, androidx.appcompat.R.attr.colorPrimary)
            holder.binding.textType.setText(R.string.heart_rate)
            holder.binding.textValue.text = context.getString(R.string.text_heart_rate, entry.heartRate.toString())
        } else {
            val level = StressLevel.of(entry.score)
            color = ContextCompat.getColor(context, level.color)
            holder.binding.textType.setText(R.string.stress_view)
            holder.binding.textValue.setText(level.label)
        }
        holder.binding.textTime.text = DateFormat.getTimeFormat(context).format(Date(entry.time))
        holder.binding.viewDot.backgroundTintList = ColorStateList.valueOf(color)
        holder.binding.cardEntry.setOnClickListener { onEntryClick(entry) }
        holder.binding.root.updateAppearance(entry.index, entry.count)
    }

    companion object {
        private const val TYPE_DAY = 0
        private const val TYPE_ENTRY = 1
    }
}
