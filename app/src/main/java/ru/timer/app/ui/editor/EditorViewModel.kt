package ru.timer.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.data.repository.ProgramSaveResult
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.ProgramItem
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.model.WorkoutProgram

data class ProgramItemDraft(
    val key: String,
    val exercise: Exercise? = null,
    val customTiming: Boolean = false,
    val workSec: Int = 20,
    val pauseBeforeSec: Int = 3,
)

data class EditorUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val programId: Long = 0L,
    val name: String = "",
    val prepareSec: Int = 3,
    val workSec: Int = 20,
    val restSec: Int = 10,
    val items: List<ProgramItemDraft> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val error: ProgramValidationError? = null,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
    val saved: Boolean = false,
) {
    val isEditing: Boolean
        get() = programId > 0L

    val totalDurationSec: Int
        get() = items.indices.sumOf { index ->
            val item = items[index]
            val work = if (item.customTiming) item.workSec else workSec
            val pause = if (item.customTiming) {
                item.pauseBeforeSec
            } else if (index == 0) {
                prepareSec
            } else {
                restSec
            }
            work + pause
        }
}

class EditorViewModel(
    private val programId: Long,
    private val repository: ProgramRepository,
    private val exerciseRepository: ExerciseRepository,
) : ViewModel() {

    private val effectiveProgramId = programId.coerceAtLeast(0L)

    private val _state = MutableStateFlow(
        EditorUiState(
            isLoading = effectiveProgramId > 0L,
            programId = effectiveProgramId,
        ),
    )
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            exerciseRepository.exercises.collect { exercises ->
                _state.update { it.copy(exercises = exercises) }
            }
        }
        if (effectiveProgramId > 0L) {
            viewModelScope.launch {
                val program = repository.getProgram(effectiveProgramId)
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
                            items = program.items.map { item ->
                                ProgramItemDraft(
                                    key = "item-${item.position}",
                                    exercise = item.exercise,
                                    customTiming = item.customTiming,
                                    workSec = item.workSec ?: program.workSec,
                                    pauseBeforeSec = item.pauseBeforeSec
                                        ?: if (item.position == 1) program.prepareSec else program.restSec,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    fun setName(value: String) {
        _state.update { it.copy(name = value, error = null) }
    }

    fun setPrepareSec(value: Int) {
        _state.update { it.copy(prepareSec = value.coerceIn(0, 30), error = null) }
    }

    fun setWorkSec(value: Int) {
        _state.update { it.copy(workSec = value.coerceIn(1, 3600), error = null) }
    }

    fun setRestSec(value: Int) {
        _state.update { it.copy(restSec = value.coerceIn(0, 3600), error = null) }
    }

    fun addItem() {
        _state.update { state ->
            if (state.items.size >= WorkoutProgram.MAX_ITEMS) return@update state
            val next = ProgramItemDraft(
                key = "item-${System.nanoTime()}",
                exercise = state.exercises.firstOrNull(),
                customTiming = false,
                workSec = state.workSec,
                pauseBeforeSec = if (state.items.isEmpty()) state.prepareSec else state.restSec,
            )
            state.copy(items = state.items + next)
        }
    }

    fun repeatItem(index: Int) {
        _state.update { state ->
            if (state.items.size >= WorkoutProgram.MAX_ITEMS) return@update state
            val source = state.items.getOrNull(index) ?: return@update state
            val copy = source.copy(key = "item-${System.nanoTime()}")
            val items = state.items.toMutableList()
            items.add(index + 1, copy)
            state.copy(items = items)
        }
    }

    fun removeItem(index: Int) {
        _state.update { state ->
            state.copy(items = state.items.filterIndexed { position, _ -> position != index })
        }
    }

    fun setItemExercise(index: Int, exerciseId: Long) {
        _state.update { state ->
            val exercise = state.exercises.firstOrNull { it.id == exerciseId }
                ?: return@update state
            val items = state.items.toMutableList()
            items[index] = items[index].copy(exercise = exercise)
            state.copy(items = items)
        }
    }

    fun setCustomTiming(index: Int, enabled: Boolean) {
        _state.update { state ->
            val items = state.items.toMutableList()
            val item = items[index]
            items[index] = item.copy(
                customTiming = enabled,
                workSec = if (enabled) state.workSec else item.workSec,
                pauseBeforeSec = if (enabled) {
                    if (index == 0) state.prepareSec else state.restSec
                } else {
                    item.pauseBeforeSec
                },
            )
            state.copy(items = items)
        }
    }

    fun setItemWork(index: Int, value: Int) {
        _state.update { state ->
            val items = state.items.toMutableList()
            items[index] = items[index].copy(workSec = value.coerceIn(1, 3600))
            state.copy(items = items)
        }
    }

    fun setItemPause(index: Int, value: Int) {
        _state.update { state ->
            val items = state.items.toMutableList()
            items[index] = items[index].copy(pauseBeforeSec = value.coerceIn(0, 3600))
            state.copy(items = items)
        }
    }

    fun save() {
        val current = _state.value
        if (current.isSaving) return
        val items = current.items.mapIndexedNotNull { index, draft ->
            val exercise = draft.exercise ?: return@mapIndexedNotNull null
            ProgramItem(
                position = index + 1,
                exercise = exercise,
                workSec = if (draft.customTiming) draft.workSec else null,
                pauseBeforeSec = if (draft.customTiming) draft.pauseBeforeSec else null,
                customTiming = draft.customTiming,
            )
        }
        if (items.size != current.items.size) {
            _state.update { it.copy(saveFailed = true) }
            return
        }
        val program = WorkoutProgram(
            id = current.programId,
            name = current.name.trim(),
            prepareSec = current.prepareSec,
            workSec = current.workSec,
            restSec = current.restSec,
            items = items,
        )
        _state.update { it.copy(isSaving = true, saveFailed = false, saved = false) }
        viewModelScope.launch {
            when (val result = repository.save(program)) {
                is ProgramSaveResult.Success -> _state.update {
                    it.copy(isSaving = false, programId = result.id, saved = true)
                }

                is ProgramSaveResult.Invalid -> _state.update {
                    it.copy(isSaving = false, error = result.error)
                }

                ProgramSaveResult.NotFound -> _state.update {
                    it.copy(isSaving = false, saveFailed = true)
                }
            }
        }
    }

    fun clearSaved() {
        _state.update { it.copy(saved = false) }
    }

    fun dismissError() {
        _state.update { it.copy(error = null, saveFailed = false) }
    }
}
