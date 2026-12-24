package me.ecogaming.heartratemonitor.database

import android.content.ContentValues
import android.content.Context
import java.util.Date

class StressHistory(context: Context) {
    private val database = Storage(context)

    fun pushValue(entry: StressHistoryEntry) {
        val values = ContentValues()
        values.put("timestamp", entry.dateTime.time)
        values.put("rmssd", entry.rmssd)
        values.put("heartRate", entry.heartRate)
        database.writableDatabase.use { it.insertOrThrow("stressHistory", null, values) }
        HistoryChanges.notifyChanged()
    }

    /** Returns the newest entries first. */
    fun queryList(limit: Int? = null): List<StressHistoryEntry> {
        val entries = ArrayList<StressHistoryEntry>()
        database.readableDatabase.use { db ->
            val columns = arrayOf("timestamp", "rmssd", "heartRate")
            db.query("stressHistory", columns, null, null, null, null, "id DESC", limit?.toString()).use {
                while (it.moveToNext()) {
                    entries.add(StressHistoryEntry(Date(it.getLong(0)), it.getDouble(1), it.getInt(2)))
                }
            }
        }
        return entries
    }

    fun clearList() {
        database.writableDatabase.use { it.delete("stressHistory", null, null) }
        HistoryChanges.notifyChanged()
    }
}
