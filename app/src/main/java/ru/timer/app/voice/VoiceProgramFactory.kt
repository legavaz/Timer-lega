package ru.timer.app.voice

import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.ProgramItem
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.model.ProgramValidator
import ru.timer.app.domain.model.WorkoutProgram
import java.util.Locale

/** Чистое построение программы из голосовой команды — без Android и БД. */
object VoiceProgramFactory {

    sealed interface Result {
        data class Ready(val program: WorkoutProgram) : Result
        data object NameContainsDigits : Result
        data class Invalid(val error: ProgramValidationError) : Result
    }

    fun build(command: VoiceCommand.CreateProgram): Result {
        if (command.name.any(Char::isDigit)) {
            return Result.NameContainsDigits
        }

        val displayName = command.name
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

        val service = Exercise(externalId = "service:interval", name = "Интервальная работа")
        val program = WorkoutProgram(
            name = displayName,
            prepareSec = WorkoutProgram.DEFAULT_PREPARE_SEC,
            workSec = command.workSec,
            restSec = command.restSec,
            items = List(command.rounds) { index ->
                ProgramItem(position = index + 1, exercise = service)
            },
        )

        val validation = ProgramValidator.validate(program)
        return if (validation == null) {
            Result.Ready(program)
        } else {
            Result.Invalid(validation)
        }
    }
}
