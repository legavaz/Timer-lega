package ru.timer.app.domain.timer

/** Инъекция времени: в тестах — фейковые часы, в приложении — elapsedRealtime. */
fun interface Clock {
    fun nowMs(): Long
}
