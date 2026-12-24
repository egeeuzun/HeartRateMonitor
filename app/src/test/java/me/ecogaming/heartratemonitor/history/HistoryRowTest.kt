package me.ecogaming.heartratemonitor.history

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class HistoryRowTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 24 * 60 * 60 * 1000L

    @Test
    fun listsAllTypesNewestFirstBelowTheirDay() {
        val old = HistoryRow.Entry(day + 5, 60, null)
        val stress = HistoryRow.Entry(2 * day + 5, 70, 40)
        val newest = HistoryRow.Entry(2 * day + 9, 80, null)
        assertEquals(
            listOf(
                HistoryRow.Day(2 * day), newest.copy(index = 0, count = 2), stress.copy(index = 1, count = 2),
                HistoryRow.Day(day), old
            ),
            HistoryRow.of(listOf(old, newest, stress), utc)
        )
    }

    @Test
    fun hasNoRowsWithoutMeasurements() = assertEquals(emptyList<HistoryRow>(), HistoryRow.of(emptyList(), utc))
}
