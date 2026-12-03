package ru.timer.app.voice

/** Распознанная голосовая команда (без префикса «Таймер»). */
sealed interface VoiceCommand {
    data class StartQuickTimer(val seconds: Int) : VoiceCommand

    data class StartIntervals(
        val prepareSec: Int = 3,
        val workSec: Int,
        val restSec: Int,
        val rounds: Int,
    ) : VoiceCommand

    data object Start : VoiceCommand

    data object Pause : VoiceCommand

    data object Resume : VoiceCommand

    data object Stop : VoiceCommand

    data object Skip : VoiceCommand

    data class AddSeconds(val seconds: Int) : VoiceCommand

    data object AddRound : VoiceCommand

    data class StartProgram(val nameQuery: String) : VoiceCommand

    data class CreateProgram(
        val name: String,
        val workSec: Int,
        val restSec: Int,
        val rounds: Int,
    ) : VoiceCommand
}

sealed interface ParseResult {
    data class Command(val command: VoiceCommand) : ParseResult
    data object NoPrefix : ParseResult
    data object NotUnderstood : ParseResult
}
