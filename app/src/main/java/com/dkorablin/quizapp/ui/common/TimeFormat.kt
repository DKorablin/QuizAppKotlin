package com.dkorablin.quizapp.ui.common

import java.util.Locale

private const val SECONDS_IN_MINUTE = 60L
private const val SECONDS_IN_HOUR = 3600L
private const val MILLIS_IN_SECOND = 1000L

/** Время в формате `чч:мм:сс` для таймера (FR-8). */
fun formatClock(totalSeconds: Long): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    return String.format(
        Locale.ROOT,
        "%02d:%02d:%02d",
        seconds / SECONDS_IN_HOUR,
        seconds % SECONDS_IN_HOUR / SECONDS_IN_MINUTE,
        seconds % SECONDS_IN_MINUTE
    )
}

/** Затраченное время для экрана результата: `мм:сс`, а при часе и более `ч:мм:сс`. */
fun formatElapsed(elapsedMillis: Long): String {
    val seconds = (elapsedMillis / MILLIS_IN_SECOND).coerceAtLeast(0)
    val hours = seconds / SECONDS_IN_HOUR
    val minutes = seconds % SECONDS_IN_HOUR / SECONDS_IN_MINUTE
    val rest = seconds % SECONDS_IN_MINUTE
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, rest)
    }
}
