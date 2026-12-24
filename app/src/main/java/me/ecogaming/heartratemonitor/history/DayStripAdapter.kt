package me.ecogaming.heartratemonitor.history

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Horizontally scrolling days, each with its average and a line to the neighbouring days. */
class DayStripAdapter(
    context: Context, private val onDaySelected: (DaySummary) -> Unit
) : RecyclerView.Adapter<DayStripAdapter.DayHolder>() {

    class DayHolder(val view: DayView) : RecyclerView.ViewHolder(view)

    private val shortFormat = SimpleDateFormat("d", Locale.getDefault())
    private val longFormat = SimpleDateFormat(
        DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMM"), Locale.getDefault()
    )

    private var days = emptyList<DaySummary>()
    private var min = 0
    private var max = 100
    private var colorOf: (Int) -> Int = { 0 }
    var selectedPosition = RecyclerView.NO_POSITION
        private set

    init {
        // The line would be interrupted by the default change animation otherwise
        setHasStableIds(true)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setDays(days: List<DaySummary>, min: Int, max: Int, colorOf: (Int) -> Int) {
        this.days = days
        this.min = min
        this.max = max
        this.colorOf = colorOf
        selectedPosition = days.lastIndex
        notifyDataSetChanged()
    }

    /** Marks the day starting at this time, or none if it is not in the list. */
    fun select(start: Long) {
        val previous = selectedPosition
        val position = days.indexOfFirst { it.start == start }
        if (position == previous) return
        selectedPosition = position
        if (previous != RecyclerView.NO_POSITION) notifyItemChanged(previous)
        if (position != RecyclerView.NO_POSITION) notifyItemChanged(position)
    }

    override fun getItemCount() = days.size

    override fun getItemId(position: Int) = days[position].start

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DayHolder {
        val holder = DayHolder(DayView(parent.context))
        holder.view.setOnClickListener {
            if (holder.bindingAdapterPosition != RecyclerView.NO_POSITION) {
                onDaySelected(days[holder.bindingAdapterPosition])
            }
        }
        return holder
    }

    override fun onBindViewHolder(holder: DayHolder, position: Int) {
        val day = days[position]
        val date = Date(day.start)
        val isSelected = position == selectedPosition
        holder.view.isSelected = isSelected
        holder.view.label = (if (isSelected) longFormat else shortFormat).format(date)
        holder.view.value = fraction(position)
        holder.view.previous = fraction(position - 1)
        holder.view.next = fraction(position + 1)
        holder.view.dotColor = day.average?.let(colorOf) ?: 0
        holder.view.contentDescription =
            listOfNotNull(longFormat.format(date), day.average?.toString()).joinToString(": ")
        holder.view.invalidate()
    }

    private fun fraction(position: Int): Float? {
        val average = days.getOrNull(position)?.average ?: return null
        return ((average - min).toFloat() / (max - min)).coerceIn(0f, 1f)
    }

    class DayView(context: Context) : View(context) {
        var label = ""
        var value: Float? = null
        var previous: Float? = null
        var next: Float? = null
        var dotColor = 0

        private val density = resources.displayMetrics.density
        private val capsulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = themeColor(com.google.android.material.R.attr.colorSecondaryContainer)
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = themeColor(com.google.android.material.R.attr.colorOutline)
            strokeWidth = 1.5f * density
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 13 * density * resources.configuration.fontScale
            textAlign = Paint.Align.CENTER
        }
        private val textColor = themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
        private val selectedTextColor = themeColor(com.google.android.material.R.attr.colorOnSecondaryContainer)

        init {
            layoutParams = RecyclerView.LayoutParams((56 * density).toInt(), (96 * density).toInt())
        }

        private fun y(fraction: Float) = 16 * density + (1 - fraction) * (height - 58 * density)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val center = width / 2f
            if (isSelected) {
                val inset = 2 * density
                canvas.drawRoundRect(
                    inset, 0f, width - inset, height.toFloat(), center, center, capsulePaint
                )
            }
            value?.let { value ->
                // Both neighbours draw one half of the line between them. The earlier day is on the
                // right in right-to-left languages.
                val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
                val previousX = if (isRtl) width.toFloat() else 0f
                previous?.let { canvas.drawLine(previousX, (y(it) + y(value)) / 2, center, y(value), linePaint) }
                next?.let { canvas.drawLine(center, y(value), width - previousX, (y(it) + y(value)) / 2, linePaint) }
                dotPaint.color = dotColor
                canvas.drawCircle(center, y(value), (if (isSelected) 6 else 5) * density, dotPaint)
            }
            textPaint.color = if (isSelected) selectedTextColor else textColor
            textPaint.isFakeBoldText = isSelected
            canvas.drawText(label, center, height - 14 * density, textPaint)
        }

        private fun themeColor(attribute: Int) = MaterialColors.getColor(this, attribute)
    }
}
