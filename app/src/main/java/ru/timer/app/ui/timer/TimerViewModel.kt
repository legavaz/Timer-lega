package ru.timer.app.ui.timer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.timer.app.audio.TtsStatus
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.domain.settings.AppSettings
import ru.timer.app.domain.timer.TimerState
import ru.timer.app.timer.WorkoutController
import ru.timer.app.voice.VoiceControlManager

@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModel(
    private val controller: WorkoutController,
    private val settingsRepository: SettingsRepository,
    private val programRepository: ProgramRepository,
    private val voiceControl: VoiceControlManager,
) : ViewModel() {
    val timerState: StateFlow<TimerState> = controller.state
    val runtimeRounds = controller.runtimeRounds
    val ttsStatus: StateFlow<TtsStatus> = controller.ttsStatus
    val ttsSpeaking: StateFlow<Boolean> = controller.ttsSpeaking
    val voiceState: StateFlow<ru.timer.app.voice.VoiceState> = voiceControl.state
    val voiceLevel: StateFlow<Float> = voiceControl.level

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = AppSettings(),
    )

    val selectedProgram: StateFlow<WorkoutProgram?> = settings
        .map { it.selectedProgramId }
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else programRepository.observeProgram(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    fun startQuickTimer(seconds: Int) {
        if (seconds < 1 || seconds > 3600) return
        controller.startQuickTimer(seconds)
        viewModelScope.launch {
            settingsRepository.setLastQuickTimerSec(seconds)
        }
    }

    fun startLastQuickTimer() {
        startQuickTimer(settings.value.lastQuickTimerSec)
    }

    fun startProgram(program: WorkoutProgram) {
        controller.startProgram(program)
        viewModelScope.launch {
            settingsRepository.setSelectedProgramId(program.id)
        }
    }

    fun togglePause() = controller.togglePause()

    fun skip() = controller.skip()

    fun stop() = controller.stop()

    fun addSeconds(seconds: Int) = controller.addSeconds(seconds)

    fun addRound() = controller.addRound()

    fun startListening() = voiceControl.startListening()

    fun stopListening() = voiceControl.stopListening()

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
