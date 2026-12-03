package ru.timer.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.data.repository.ProgramSaveResult
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.timer.WorkoutController

enum class LibraryMessage {
    Duplicated,
    Deleted,
    DuplicateFailed,
    DeleteFailed,
}

class LibraryViewModel(
    private val repository: ProgramRepository,
    private val controller: WorkoutController,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val programs: StateFlow<List<WorkoutProgram>> = repository.programs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
    )

    private val _messages = MutableSharedFlow<LibraryMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun start(program: WorkoutProgram) {
        controller.startProgram(program.toTimerConfig())
        viewModelScope.launch {
            settingsRepository.setSelectedProgramId(program.id)
        }
    }

    fun duplicate(id: Long) {
        viewModelScope.launch {
            when (repository.duplicate(id)) {
                is ProgramSaveResult.Success -> _messages.tryEmit(LibraryMessage.Duplicated)
                else -> _messages.tryEmit(LibraryMessage.DuplicateFailed)
            }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.delete(id)
            _messages.tryEmit(LibraryMessage.Deleted)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
