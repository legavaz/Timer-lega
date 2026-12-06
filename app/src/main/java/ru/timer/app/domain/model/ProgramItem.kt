package ru.timer.app.domain.model

/** Один пункт линейной программы: упражнение и его тайминги. */
data class ProgramItem(
    val position: Int,
    val exercise: Exercise,
    val workSec: Int? = null,
    val pauseBeforeSec: Int? = null,
    val customTiming: Boolean = false,
) {
    fun effectiveWork(defaultWorkSec: Int): Int =
        if (customTiming) workSec ?: defaultWorkSec else defaultWorkSec

    fun effectivePause(
        defaultPrepareSec: Int,
        defaultRestSec: Int,
        index: Int,
    ): Int {
        val fallback = if (index == 0) defaultPrepareSec else defaultRestSec
        return if (customTiming) pauseBeforeSec ?: fallback else fallback
    }
}
