package ru.timer.app.domain.timer

/** Полное состояние таймера для UI, уведомления и голосового роутера. */
data class TimerState(
    val phase: TimerPhase = TimerPhase.Idle,
    val round: Int = 0,
    val totalRounds: Int = 0,
    val remainingMs: Long = 0L,
    val phaseDurationMs: Long = 0L,
    val isPaused: Boolean = false,
    val isRunning: Boolean = false,
    val programName: String = "",
    val isQuickTimer: Boolean = false,
    val totalRemainingMs: Long = 0L,
) {
    /** Остаток в секундах с округлением вверх, чтобы 0:01 не показывалось раньше времени. */
    val remainingSeconds: Int
        get() = ((remainingMs + 999L) / 1_000L).toInt()

    val totalRemainingSeconds: Int
        get() = ((totalRemainingMs + 999L) / 1_000L).toInt()

    val isActive: Boolean
        get() = isRunning && phase != TimerPhase.Finished

    val isPreparing: Boolean
        get() = phase == TimerPhase.Prepare

    val isWork: Boolean
        get() = phase == TimerPhase.Work

    val isRest: Boolean
        get() = phase == TimerPhase.Rest

    val isFinished: Boolean
        get() = phase == TimerPhase.Finished
}
