package ru.timer.app.domain.timer

/** События движка для озвучки, звука и вибрации. */
sealed interface TimerEvent {
    data class PhaseStarted(
        val phase: TimerPhase,
        val round: Int,
        val totalRounds: Int,
    ) : TimerEvent

    data class PhaseFinished(
        val phase: TimerPhase,
        val round: Int,
    ) : TimerEvent

    data class Paused(val remainingMs: Long) : TimerEvent

    data object Resumed : TimerEvent

    data class SecondsAdded(val seconds: Int) : TimerEvent

    data class RoundAdded(val totalRounds: Int) : TimerEvent

    data object Finished : TimerEvent

    data object Stopped : TimerEvent
}
