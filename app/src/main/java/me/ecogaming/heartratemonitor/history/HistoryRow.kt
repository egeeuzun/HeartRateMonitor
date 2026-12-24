package me.ecogaming.heartratemonitor.history

import java.util.TimeZone

/** A row in the list of all measurements. */
sealed class HistoryRow {
    data class Day(val start: Long) : HistoryRow()

    /**
     * @param score stress score, or null if only the heart rate was measured
     * @param index position within the measurements of this day
     * @param count number of measurements on this day
     */
    data class Entry(
        val time: Long, val heartRate: Int, val score: Int?, val index: Int = 0, val count: Int = 1
    ) : HistoryRow()

    companion object {
        /** Returns every entry, newest first, below a heading for its day. */
        fun of(entries: List<Entry>, timeZone: TimeZone = TimeZone.getDefault()): List<HistoryRow> =
            entries.sortedByDescending { it.time }
                .groupBy { HistoryPeriod.containing(HistoryRange.DAY, it.time, timeZone).startTime }
                .flatMap { (start, ofDay) ->
                    listOf(Day(start)) + ofDay.mapIndexed { i, entry -> entry.copy(index = i, count = ofDay.size) }
                }
    }
}
