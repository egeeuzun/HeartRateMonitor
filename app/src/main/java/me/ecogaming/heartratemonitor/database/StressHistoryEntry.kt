package me.ecogaming.heartratemonitor.database

import java.util.Date

/** The score is not kept, because it depends on the age set by the user and can be recalculated. */
class StressHistoryEntry(val dateTime: Date, val rmssd: Double, val heartRate: Int)
