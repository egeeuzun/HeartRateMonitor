package me.ecogaming.heartratemonitor.history

import android.annotation.SuppressLint
import android.content.Context
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import me.ecogaming.heartratemonitor.databinding.ItemHistoryBinding
import me.ecogaming.heartratemonitor.widget.CookieShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Only creates views for the visible entries, as there may be hundreds of them. */
class MeasurementAdapter(context: Context) : RecyclerView.Adapter<MeasurementAdapter.EntryHolder>() {

    class EntryHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root) {
        val badge = CookieShape.createDrawable()

        init {
            binding.textBadge.background = badge
        }
    }

    private val timeFormat = SimpleDateFormat(
        DateFormat.getBestDateTimePattern(
            Locale.getDefault(), if (DateFormat.is24HourFormat(context)) "EEEdMMMHm" else "EEEdMMMhm"
        ), Locale.getDefault()
    )

    private var entries = emptyList<Measurement>()
    private var titleOf: (Int) -> Int = { 0 }
    private var colorOf: (Int) -> Int = { 0 }

    /** @param titleOf string resource for a value */
    @SuppressLint("NotifyDataSetChanged")
    fun setEntries(entries: List<Measurement>, titleOf: (Int) -> Int, colorOf: (Int) -> Int) {
        this.entries = entries
        this.titleOf = titleOf
        this.colorOf = colorOf
        notifyDataSetChanged()
    }

    override fun getItemCount() = entries.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        EntryHolder(ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: EntryHolder, position: Int) {
        val entry = entries[position]
        holder.binding.root.updateAppearance(position, entries.size)
        holder.binding.textBadge.text = entry.value.toString()
        holder.binding.textValue.setText(titleOf(entry.value))
        holder.binding.textTime.text = timeFormat.format(Date(entry.time))
        holder.badge.paint.color = ColorUtils.setAlphaComponent(colorOf(entry.value), 100)
        holder.badge.invalidateSelf()
    }
}
