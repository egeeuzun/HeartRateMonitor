package me.ecogaming.heartratemonitor.database

import android.content.ContentValues
import android.content.Context
import java.util.Date

class StressHistory(context: Context) {
    private val database = Storage(context)

    fun pushValue(entry: StressHistoryEntry) {
        val values = ContentValues()
        values.put("timestamp", entry.dateTime.time)
        values.put("score", entry.score)
        values.put("rmssd", entry.rmssd)
        values.put("heartRate", entry.heartRate)
        database.writableDatabase.use { it.insert("stressHistory", null, values) }
    }

    /** Returns all entries, newest first. */
    fun queryList(): List<StressHistoryEntry> {
        val entries = ArrayList<StressHistoryEntry>()
        database.readableDatabase.use { db ->
            val columns = arrayOf("timestamp", "score", "rmssd", "heartRate")
            db.query("stressHistory", columns, null, null, null, null, "id DESC").use {
                while (it.moveToNext()) {
                    entries.add(StressHistoryEntry(Date(it.getLong(0)), it.getInt(1), it.getDouble(2), it.getInt(3)))
                }
            }
        }
        return entries
    }

    fun clearList() {
        database.writableDatabase.use { it.delete("stressHistory", null, null) }
    }
}
