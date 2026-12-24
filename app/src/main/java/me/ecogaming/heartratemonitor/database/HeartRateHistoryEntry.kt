package me.ecogaming.heartratemonitor.database

import android.annotation.SuppressLint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HeartRateHistoryEntry(val dateTime: Date, val heartRateValue: Int) {

    companion object {
        /**
         * Creating a format is slow, so use the same one for several entries. The stored text must
         * not depend on the language, as some use other digits.
         */
        fun createFormat() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

        fun createWithString(
            dateTimeString: String, heartRateValue: Int, format: SimpleDateFormat = createFormat()
        ): HeartRateHistoryEntry {
            val date: Date = format.parse(dateTimeString) as Date
            return HeartRateHistoryEntry(date, heartRateValue)
        }
    }

    fun getDateTimeString(): String = createFormat().format(dateTime)

    @SuppressLint("SimpleDateFormat")
    override fun toString(): String {
        val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm")
        val formattedDate = dateFormat.format(dateTime)
        return "$formattedDate - $heartRateValue bpm"
    }
}