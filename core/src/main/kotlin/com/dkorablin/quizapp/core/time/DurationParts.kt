package com.dkorablin.quizapp.core.time

/**
 * Длительность в часах и минутах для карточки теста (FR-2): «ч мин» или «мин».
 * Неполная минута округляется вверх, чтобы показанное время не было меньше реального.
 */
data class DurationParts(val hours: Int, val minutes: Int) {
    companion object {
        private const val SECONDS_IN_MINUTE = 60
        private const val MINUTES_IN_HOUR = 60

        /** Раскладывает [totalSeconds] на часы и минуты. */
        fun fromSeconds(totalSeconds: Int): DurationParts {
            val totalMinutes = (totalSeconds + SECONDS_IN_MINUTE - 1) / SECONDS_IN_MINUTE
            return DurationParts(totalMinutes / MINUTES_IN_HOUR, totalMinutes % MINUTES_IN_HOUR)
        }
    }
}
