package ru.timer.app.domain.timer

/** Фаза тренировки. */
enum class TimerPhase {
    Idle,
    Prepare,
    Work,
    Rest,
    Finished,
}
