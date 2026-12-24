package me.ecogaming.heartratemonitor.database

import java.util.Date

class StressHistoryEntry(val dateTime: Date, val score: Int, val rmssd: Double, val heartRate: Int)
