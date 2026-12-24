package me.ecogaming.heartratemonitor.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class HistoryPeriodTest {

    private val berlin = TimeZone.getTimeZone("Europe/Berlin")
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { timeZone = berlin }

    private fun time(text: String) = format.parse(text)!!.time
    private fun period(range: HistoryRange, text: String, locale: Locale = Locale.GERMANY) =
        HistoryPeriod.containing(range, time(text), berlin, locale)

    @Test
    fun weekStartsAccordingToLocale() {
        assertEquals("2026-12-21 00:00", format.format(period(HistoryRange.WEEK, "2026-12-27 23:59").startTime))
        assertEquals("2026-12-27 00:00", format.format(period(HistoryRange.WEEK, "2026-12-27 23:59", Locale.US).startTime))
    }

    @Test
    fun handlesDaylightSavingTime() {
        // This week is one hour shorter
        val week = period(HistoryRange.WEEK, "2026-03-29 12:00")
        assertEquals(8, week.dayStarts.size)
        assertEquals("2026-03-30 00:00", format.format(week.endTime))
        assertEquals(6.5f / 7, week.chartPoints(listOf(Measurement(time("2026-03-29 23:30"), 50))).single().position, 1e-4f)
    }

    @Test
    fun movesBetweenMonths() {
        val month = period(HistoryRange.MONTH, "2026-03-31 12:00").move(-1)
        assertEquals("2026-02-01 00:00", format.format(month.startTime))
        assertEquals(29, month.dayStarts.size)
        assertTrue(time("2026-02-28 23:59") in month)
        assertFalse(time("2026-03-01 00:00") in month)
    }

    @Test
    fun summarizesDays() {
        val points = period(HistoryRange.WEEK, "2026-12-24 12:00").chartPoints(
            listOf(
                Measurement(time("2026-12-24 20:00"), 60), Measurement(time("2026-12-24 08:00"), 20),
                Measurement(time("2026-12-21 08:00"), 30), Measurement(time("2026-12-20 08:00"), 99)
            )
        )
        assertEquals(listOf(30, 40), points.map { it.average })
        assertEquals(ChartPoint(3.5f / 7, time("2026-12-24 00:00"), 20, 60, 40, 2), points[1])
    }

    @Test
    fun listsAllDaysUntilNow() {
        val measurements = listOf(
            Measurement(time("2026-12-24 00:00"), 10), Measurement(time("2026-12-24 23:00"), 21),
            Measurement(time("2026-10-01 12:00"), 50)
        )
        // Includes the end of daylight saving time
        val days = DaySummary.of(measurements, time("2026-12-24 23:30"), berlin)
        assertEquals(85, days.size)
        assertEquals("2026-10-01 00:00", format.format(days.first().start))
        assertEquals("2026-12-24 00:00", format.format(days.last().start))
        assertEquals(listOf(50, 16), days.mapNotNull { it.average })
        assertEquals(14, DaySummary.of(emptyList(), time("2026-12-24 23:30"), berlin).size)
    }

    @Test
    fun showsSingleMeasurementsOfDay() {
        val points = period(HistoryRange.DAY, "2026-12-24 12:00").chartPoints(
            listOf(Measurement(time("2026-12-24 18:00"), 60), Measurement(time("2026-12-24 06:00"), 20))
        )
        assertEquals(listOf(0.25f, 0.75f), points.map { it.position })
        assertEquals(listOf(20, 60), points.map { it.average })
    }
}
