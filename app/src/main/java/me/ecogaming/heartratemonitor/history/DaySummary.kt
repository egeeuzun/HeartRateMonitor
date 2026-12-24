package me.ecogaming.heartratemonitor.history

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

/** @param average null if there are no measurements on this day */
class DaySummary(val start: Long, val average: Int?) {

    companion object {
        private const val MIN_DAYS = 14
        private const val MAX_DAYS = 366

        /** Returns all days from the first measurement until now, without gaps. */
        fun of(
            measurements: List<Measurement>, now: Long, timeZone: TimeZone = TimeZone.getDefault()
        ): List<DaySummary> {
            val day = Calendar.getInstance(timeZone)
            day.timeInMillis = HistoryPeriod.containing(HistoryRange.DAY, now, timeZone).startTime

            // Go back in time together with the measurements
            val newestFirst = measurements.sortedByDescending { it.time }
            val days = ArrayList<DaySummary>()
            var next = 0
            while (days.size < MAX_DAYS && (days.size < MIN_DAYS || next < newestFirst.size)) {
                var sum = 0
                var count = 0
                while (next < newestFirst.size && newestFirst[next].time >= day.timeInMillis) {
                    sum += newestFirst[next++].value
                    count++
                }
                val average = if (count == 0) null else (sum.toDouble() / count).roundToInt()
                days.add(DaySummary(day.timeInMillis, average))
                day.add(Calendar.DAY_OF_MONTH, -1)
            }
            return days.asReversed()
        }
    }
}
