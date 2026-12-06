package ru.timer.app.voice

import android.content.Context
import kotlinx.coroutines.flow.first
import ru.timer.app.R
import ru.timer.app.audio.SfxPlayer
import ru.timer.app.audio.TtsController
import ru.timer.app.audio.VibratorController
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.data.repository.ProgramSaveResult
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.timer.TimerConfig
import ru.timer.app.timer.WorkoutController

/** Превращает распознанную команду в действия таймера и голосовую обратную связь. */
class CommandRouter(
    private val context: Context,
    private val controller: WorkoutController,
    private val programs: ProgramRepository,
    private val exercises: ExerciseRepository,
    private val settings: SettingsRepository,
    private val tts: TtsController,
    private val sfx: SfxPlayer,
    private val vibration: VibratorController,
) {

    private val nameMatcher = NameMatcher()

    suspend fun route(command: VoiceCommand) {
        when (command) {
            is VoiceCommand.StartQuickTimer -> {
                controller.startQuickTimer(command.seconds)
                settings.setLastQuickTimerSec(command.seconds)
                speak(
                    context.resources.getQuantityString(
                        R.plurals.tts_starting_seconds,
                        command.seconds,
                        command.seconds,
                    ),
                )
            }

            is VoiceCommand.StartIntervals -> {
                controller.startProgram(
                    TimerConfig(
                        name = context.getString(
                            R.string.timer_intervals_name,
                            command.workSec,
                            command.restSec,
                            command.rounds,
                        ),
                        prepareSec = command.prepareSec,
                        workSec = command.workSec,
                        restSec = command.restSec,
                        rounds = command.rounds,
                        isQuickTimer = false,
                    ),
                )
                speak(
                    context.getString(
                        R.string.tts_starting_intervals,
                        command.workSec,
                        command.restSec,
                        command.rounds,
                    ),
                )
            }

            VoiceCommand.Start -> startLastOrSelected()

            VoiceCommand.Pause -> {
                val state = controller.state.value
                if (state.isRunning && !state.isPaused) controller.pause()
            }

            VoiceCommand.Resume -> {
                if (controller.state.value.isPaused) controller.resume()
            }

            VoiceCommand.Stop -> {
                if (controller.state.value.phase != ru.timer.app.domain.timer.TimerPhase.Idle) {
                    controller.stop()
                    if (controller.signals.soundEnabled) sfx.playStart()
                }
            }

            VoiceCommand.Skip -> controller.skip()

            is VoiceCommand.AddSeconds -> {
                controller.addSeconds(command.seconds)
            }

            VoiceCommand.AddRound -> {
                if (controller.state.value.isRunning) {
                    controller.addRound()
                    speak(context.getString(R.string.tts_round_added))
                }
            }

            is VoiceCommand.StartProgram -> startProgramByName(command.nameQuery)

            is VoiceCommand.CreateProgram -> createProgram(command)
        }
    }

    private suspend fun startLastOrSelected() {
        val state = controller.state.value
        if (state.isPaused) {
            controller.resume()
            return
        }
        if (state.isRunning) return

        val currentSettings = settings.settings.first()
        val selected = currentSettings.selectedProgramId?.let { programs.getProgram(it) }
        if (selected != null) {
            controller.startProgram(selected)
            speak(context.getString(R.string.tts_starting_program, selected.name))
            return
        }

        val seconds = currentSettings.lastQuickTimerSec
        controller.startQuickTimer(seconds)
        speak(
            context.resources.getQuantityString(
                R.plurals.tts_starting_seconds,
                seconds,
                seconds,
            ),
        )
    }

    private suspend fun startProgramByName(query: String) {
        val allPrograms = programs.getAllPrograms()
        when (val result = nameMatcher.match(query, allPrograms)) {
            is NameMatchResult.Match -> {
                controller.startProgram(result.program)
                settings.setSelectedProgramId(result.program.id)
                speak(context.getString(R.string.tts_starting_program, result.program.name))
            }

            NameMatchResult.NotFound -> {
                errorFeedback()
                speak(context.getString(R.string.tts_program_not_found))
            }

            is NameMatchResult.Ambiguous -> {
                errorFeedback()
                speak(context.getString(R.string.tts_program_ambiguous))
            }
        }
    }

    private suspend fun createProgram(command: VoiceCommand.CreateProgram) {
        val ready = when (val result = VoiceProgramFactory.build(command)) {
            is VoiceProgramFactory.Result.Ready -> result.program
            VoiceProgramFactory.Result.NameContainsDigits -> {
                errorFeedback()
                speak(context.getString(R.string.tts_name_has_digits))
                return
            }

            is VoiceProgramFactory.Result.Invalid -> {
                errorFeedback()
                speak(context.getString(R.string.tts_create_failed))
                return
            }
        }

        val service = exercises.ensureServiceExercise()
        val created = ready.copy(
            items = ready.items.mapIndexed { index, item ->
                item.copy(position = index + 1, exercise = service)
            },
        )

        when (val result = programs.save(created)) {
            is ProgramSaveResult.Success -> {
                settings.setSelectedProgramId(result.id)
                speak(
                    context.getString(
                        R.string.tts_created_program,
                        created.name,
                        created.workSec,
                        created.restSec,
                        created.items.size,
                    ),
                )
            }

            is ProgramSaveResult.Invalid -> {
                errorFeedback()
                speak(
                    context.getString(
                        if (result.error == ProgramValidationError.DuplicateName) {
                            R.string.tts_duplicate_program
                        } else {
                            R.string.tts_create_failed
                        },
                    ),
                )
            }

            ProgramSaveResult.NotFound -> {
                errorFeedback()
                speak(context.getString(R.string.tts_create_failed))
            }
        }
    }

    private fun speak(text: String) {
        if (controller.signals.ttsEnabled) {
            tts.speak(text)
        }
    }

    private fun errorFeedback() {
        if (controller.signals.soundEnabled) sfx.playError()
        if (controller.signals.vibrationEnabled) vibration.errorPulse()
    }
}
