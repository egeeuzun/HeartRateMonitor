package me.ecogaming.heartratemonitor.database

import android.annotation.SuppressLint
import java.text.SimpleDateFormat
import java.util.Date

class HeartRateHistoryEntry(val dateTime: Date, val heartRateValue: Int) {

    companion object {
        /** Creating a format is slow, so use the same one for several entries. */
        @SuppressLint("SimpleDateFormat")
        fun createFormat() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")

        fun createWithString(
            dateTimeString: String, heartRateValue: Int, format: SimpleDateFormat = createFormat()
        ): HeartRateHistoryEntry {
            val date: Date = format.parse(dateTimeString) as Date
            return HeartRateHistoryEntry(date, heartRateValue)
        }
    }

    @SuppressLint("SimpleDateFormat")
    fun getDateTimeString(): String {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
        return format.format(dateTime)
    }

    @SuppressLint("SimpleDateFormat")
    override fun toString(): String {
        val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm")
        val formattedDate = dateFormat.format(dateTime)
        return "$formattedDate - $heartRateValue bpm"
    }
}