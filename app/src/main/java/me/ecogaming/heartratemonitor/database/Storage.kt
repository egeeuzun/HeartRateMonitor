package me.ecogaming.heartratemonitor.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Storage(context: Context): SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "database.db"
        private const val DATABASE_VERSION = 2
    }


    override fun onCreate(db: SQLiteDatabase) {
        // All the tables
        db.execSQL("CREATE TABLE IF NOT EXISTS heartRateHistory (id INTEGER PRIMARY KEY, dateTime DATETIME, heartRateValue INTEGER)")
        createStressHistory(db)
    }

    // The score column is unused, the score is calculated from rmssd when shown
    private fun createStressHistory(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS stressHistory (id INTEGER PRIMARY KEY, timestamp INTEGER, score INTEGER, rmssd REAL, heartRate INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createStressHistory(db)
        }
    }
}