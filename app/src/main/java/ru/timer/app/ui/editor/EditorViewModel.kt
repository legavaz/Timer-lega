package ru.timer.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.data.repository.ProgramSaveResult
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.model.ProgramValidator
import ru.timer.app.domain.model.WorkoutProgram

data class EditorUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val programId: Long = 0L,
    val name: String = "",
    val prepareSec: Int = 3,
    val workSec: Int = 30,
    val restSec: Int = 10,
    val rounds: Int = 3,
    val nameError: ProgramValidationError? = null,
    val prepareError: ProgramValidationError? = null,
    val workError: ProgramValidationError? = null,
    val restError: ProgramValidationError? = null,
    val roundsError: ProgramValidationError? = null,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
    val saved: Boolean = false,
) {
    val totalDurationSec: Int
        get() = prepareSec + workSec * rounds + restSec * (rounds - 1).coerceAtLeast(0)

    val isEditing: Boolean
        get() = programId > 0L
}

class EditorViewModel(
    private val programId: Long,
    private val repository: ProgramRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(
        EditorUiState(
            isLoading = programId > 0L,
            programId = programId,
        ),
    )
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    init {
        if (programId > 0L) {
            viewModelScope.launch {
                val program = repository.getProgram(programId)
                if (program == null) {
                    _state.update { it.copy(isLoading = false, loadFailed = true) }
                } else {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            programId = program.id,
                            name = program.name,
                            prepareSec = program.prepareSec,
                            workSec = program.workSec,
                            restSec = program.restSec,
                            rounds = program.rounds,
                        )
                    }
                }
            }
        }
    }

    fun setName(value: String) {
        _state.update { it.copy(name = value, nameError = null) }
    }

    fun setPrepareSec(value: Int) {
        _state.update {
            it.copy(prepareSec = value.coerceIn(0, 9999), prepareError = null)
        }
    }

    fun setWorkSec(value: Int) {
        _state.update {
            it.copy(workSec = value.coerceIn(0, 9999), workError = null)
        }
    }

    fun setRestSec(value: Int) {
        _state.update {
            it.copy(restSec = value.coerceIn(0, 9999), restError = null)
        }
    }

    fun setRounds(value: Int) {
        _state.update {
            it.copy(rounds = value.coerceIn(0, 9999), roundsError = null)
        }
    }

    fun save() {
        val current = _state.value
        if (current.isSaving) return

        val program = WorkoutProgram(
            id = current.programId,
            name = current.name.trim(),
            prepareSec = current.prepareSec,
            workSec = current.workSec,
            restSec = current.restSec,
            rounds = current.rounds,
        )

        val validation = ProgramValidator.validate(program)
        if (validation != null) {
            applyError(validation)
            return
        }

        _state.update { it.copy(isSaving = true, saveFailed = false, saved = false) }
        viewModelScope.launch {
            when (val result = repository.save(program)) {
                is ProgramSaveResult.Success -> _state.update {
                    it.copy(isSaving = false, programId = result.id, saved = true)
                }

                is ProgramSaveResult.Invalid -> {
                    _state.update { it.copy(isSaving = false) }
                    applyError(result.error)
                }

                ProgramSaveResult.NotFound -> _state.update {
                    it.copy(isSaving = false, saveFailed = true)
                }
            }
        }
    }

    fun clearSavedFlag() {
        _state.update { it.copy(saved = false) }
    }

    private fun applyError(error: ProgramValidationError) {
        _state.update {
            when (error) {
                ProgramValidationError.NameBlank,
                ProgramValidationError.NameTooLong,
                ProgramValidationError.NameInvalidCharacters,
                ProgramValidationError.DuplicateName,
                -> it.copy(nameError = error, saveFailed = false)

                ProgramValidationError.PrepareOutOfRange -> it.copy(prepareError = error)
                ProgramValidationError.WorkOutOfRange -> it.copy(workError = error)
                ProgramValidationError.RestOutOfRange -> it.copy(restError = error)
                ProgramValidationError.RoundsOutOfRange -> it.copy(roundsError = error)
            }
        }
    }
}
