package me.ecogaming.heartratemonitor.stress

import android.content.SharedPreferences
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Typical heart rate variability of people of the same age and sex. Variability declines strongly
 * with age, so the same value can be low for a young and normal for an older person.
 */
class StressNorm private constructor(private val meanLog: Double, private val deviationLog: Double) {

    /** 50 is typical, 25 points are one standard deviation. */
    fun score(rmssd: Double): Int {
        if (rmssd <= 0) return 100
        val z = (ln(rmssd) - meanLog) / deviationLog
        return (50 - 25 * z).roundToInt().coerceIn(0, 100)
    }

    companion object {
        const val PREF_AGE = "pref_age_group"
        const val PREF_SEX = "pref_sex"

        /**
         * RMSSD in ms (mean, standard deviation) from 5 minute ECG recordings of healthy people,
         * Voss et al. 2015, https://doi.org/10.1371/journal.pone.0118308
         */
        private val FEMALE = mapOf(
            "25" to (42.9 to 22.8), "35" to (35.4 to 18.5), "45" to (26.3 to 13.6),
            "55" to (21.4 to 11.9), "65" to (19.1 to 11.8)
        )
        private val MALE = mapOf(
            "25" to (39.7 to 19.9), "35" to (32.0 to 16.5), "45" to (23.0 to 10.9),
            "55" to (19.9 to 11.1), "65" to (19.1 to 10.7)
        )

        /** Returns null for an unknown age. Without a sex, the average of both is used. */
        fun of(ageGroup: String?, sex: String?): StressNorm? {
            val female = logNormal(FEMALE[ageGroup] ?: return null)
            val male = logNormal(MALE.getValue(ageGroup!!))
            return when (sex) {
                "female" -> female
                "male" -> male
                else -> StressNorm(
                    (female.meanLog + male.meanLog) / 2, (female.deviationLog + male.deviationLog) / 2
                )
            }
        }

        fun of(preferences: SharedPreferences) =
            of(preferences.getString(PREF_AGE, null), preferences.getString(PREF_SEX, null))

        /** RMSSD is roughly log-normally distributed, so convert the published linear values. */
        private fun logNormal(meanAndDeviation: Pair<Double, Double>): StressNorm {
            val (mean, deviation) = meanAndDeviation
            val variance = ln(1 + (deviation / mean) * (deviation / mean))
            return StressNorm(ln(mean) - variance / 2, sqrt(variance))
        }
    }
}
