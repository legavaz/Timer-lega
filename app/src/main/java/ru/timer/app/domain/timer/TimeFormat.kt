package ru.timer.app.domain.timer

import java.util.Locale

/** Форматирование остатка в мм:сс (минуты могут быть больше 59). */
fun formatMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
