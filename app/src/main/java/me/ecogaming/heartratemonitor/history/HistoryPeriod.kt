package me.ecogaming.heartratemonitor.history

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class HistoryRange { DAY, WEEK, MONTH }

class Measurement(val time: Long, val value: Int)

/** One mark in the chart: a single measurement or all measurements of a day. */
data class ChartPoint(
    /** Horizontal position within the period, from 0 to 1. */
    val position: Float,
    val time: Long,
    val min: Int,
    val max: Int,
    val average: Int,
    val count: Int
)

/** A calendar day, week or month. */
class HistoryPeriod private constructor(val range: HistoryRange, private val start: Calendar) {

    /** Start of every day in this period, followed by the end of the period. */
    val dayStarts: List<Long> = ArrayList<Long>().apply {
        val day = start.clone() as Calendar
        val end = shifted(1).timeInMillis
        while (day.timeInMillis < end) {
            add(day.timeInMillis)
            day.add(Calendar.DAY_OF_MONTH, 1)
        }
        add(end)
    }
    val startTime get() = dayStarts.first()
    val endTime get() = dayStarts.last()

    fun move(periods: Int) = HistoryPeriod(range, shifted(periods))

    operator fun contains(time: Long) = time in startTime until endTime

    /** Single measurements for a day, daily summaries for longer periods. */
    fun chartPoints(measurements: List<Measurement>): List<ChartPoint> {
        val inPeriod = measurements.filter { it.time in this }.sortedBy { it.time }
        if (range == HistoryRange.DAY) {
            return inPeriod.map {
                val position = (it.time - startTime).toFloat() / (endTime - startTime)
                ChartPoint(position, it.time, it.value, it.value, it.value, 1)
            }
        }
        val days = dayStarts.size - 1
        return inPeriod.groupBy { m -> dayStarts.indexOfLast { it <= m.time } }.map { (day, entries) ->
            val values = entries.map { it.value }
            ChartPoint(
                (day + 0.5f) / days, dayStarts[day],
                values.min(), values.max(), values.average().roundToInt(), values.size
            )
        }
    }

    private fun shifted(periods: Int) = (start.clone() as Calendar).apply {
        when (range) {
            HistoryRange.DAY -> add(Calendar.DAY_OF_MONTH, periods)
            HistoryRange.WEEK -> add(Calendar.DAY_OF_MONTH, 7 * periods)
            HistoryRange.MONTH -> add(Calendar.MONTH, periods)
        }
    }

    companion object {
        fun containing(
            range: HistoryRange, time: Long,
            timeZone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()
        ): HistoryPeriod {
            val start = Calendar.getInstance(timeZone, locale)
            start.timeInMillis = time
            start.set(Calendar.HOUR_OF_DAY, 0)
            start.set(Calendar.MINUTE, 0)
            start.set(Calendar.SECOND, 0)
            start.set(Calendar.MILLISECOND, 0)
            when (range) {
                HistoryRange.DAY -> {}
                HistoryRange.WEEK -> {
                    val offset = (start.get(Calendar.DAY_OF_WEEK) - start.firstDayOfWeek + 7) % 7
                    start.add(Calendar.DAY_OF_MONTH, -offset)
                }
                HistoryRange.MONTH -> start.set(Calendar.DAY_OF_MONTH, 1)
            }
            return HistoryPeriod(range, start)
        }
    }
}
