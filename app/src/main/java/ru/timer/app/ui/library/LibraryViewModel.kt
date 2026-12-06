package ru.timer.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.timer.app.data.exchange.ImportResult
import ru.timer.app.data.exchange.ImportedProgram
import ru.timer.app.data.exchange.ProgramPackageManager
import ru.timer.app.data.exchange.ShareResult
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.data.repository.ProgramSaveResult
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.timer.WorkoutController

enum class LibraryMessage {
    Duplicated,
    Deleted,
    DuplicateFailed,
    DeleteFailed,
    Imported,
    Replaced,
    Exported,
    ImportFailed,
    ExportFailed,
    TooLarge,
}

class LibraryViewModel(
    private val repository: ProgramRepository,
    private val exerciseRepository: ExerciseRepository,
    private val controller: WorkoutController,
    private val settingsRepository: SettingsRepository,
    private val packageManager: ProgramPackageManager,
) : ViewModel() {

    val programs: StateFlow<List<WorkoutProgram>> = repository.programs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
    )

    private val _messages = MutableSharedFlow<LibraryMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val _pendingImport = MutableStateFlow<ImportedProgram?>(null)
    val pendingImport: StateFlow<ImportedProgram?> = _pendingImport.asStateFlow()

    private val _isWorking = MutableStateFlow(false)
    val isWorking: StateFlow<Boolean> = _isWorking.asStateFlow()

    private val _shareRequests = MutableSharedFlow<ShareResult.Success>(extraBufferCapacity = 1)
    val shareRequests = _shareRequests.asSharedFlow()

    fun start(program: WorkoutProgram) {
        controller.startProgram(program)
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

    fun import(uri: android.net.Uri) {
        if (_isWorking.value) return
        viewModelScope.launch {
            _isWorking.value = true
            try {
                when (val result = packageManager.import(uri)) {
                    is ImportResult.Success -> {
                        val existing = repository.findByName(result.imported.program.name)
                        if (existing != null) {
                            _pendingImport.value = result.imported
                        } else {
                            saveImported(result.imported, replace = false)
                        }
                    }

                    is ImportResult.Failure -> {
                        _messages.tryEmit(
                            if (result.error == ru.timer.app.data.exchange.ImportError.TooLarge) {
                                LibraryMessage.TooLarge
                            } else {
                                LibraryMessage.ImportFailed
                            },
                        )
                    }
                }
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun resolveImport(replace: Boolean) {
        val pending = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            _isWorking.value = true
            try {
                saveImported(pending, replace)
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun cancelImport() {
        _pendingImport.value?.let(packageManager::discard)
        _pendingImport.value = null
    }

    fun share(programId: Long) {
        if (_isWorking.value) return
        viewModelScope.launch {
            _isWorking.value = true
            try {
                val program = repository.getProgram(programId)
                if (program == null) {
                    _messages.tryEmit(LibraryMessage.ExportFailed)
                    return@launch
                }
                when (val result = packageManager.exportForShare(program)) {
                    is ShareResult.Success -> _shareRequests.emit(result)
                    ShareResult.TooLarge -> _messages.tryEmit(LibraryMessage.TooLarge)
                    ShareResult.IoError -> _messages.tryEmit(LibraryMessage.ExportFailed)
                }
            } finally {
                _isWorking.value = false
            }
        }
    }

    private suspend fun saveImported(imported: ImportedProgram, replace: Boolean) {
        val savedExercises = mutableMapOf<String, Exercise>()
        imported.exercises.forEach { exercise ->
            val existing = exerciseRepository.findByExternalId(exercise.externalId)
            val candidate = if (existing != null) {
                exercise.copy(id = existing.id)
            } else {
                exercise
            }
            val id = exerciseRepository.save(candidate)
            savedExercises[exercise.externalId] = candidate.copy(id = id)
        }

        val programWithExercises = imported.program.copy(
            id = 0L,
            items = imported.program.items.map { item ->
                item.copy(
                    exercise = savedExercises[item.exercise.externalId] ?: item.exercise,
                )
            },
        )

        val target = if (replace) {
            val existing = repository.findByName(programWithExercises.name)
            if (existing != null) {
                repository.replace(existing.id, programWithExercises)
            } else {
                repository.save(programWithExercises)
            }
        } else if (repository.findByName(programWithExercises.name) != null) {
            repository.save(
                programWithExercises.copy(name = repository.uniqueName(programWithExercises.name)),
            )
        } else {
            repository.save(programWithExercises)
        }

        when (target) {
            is ProgramSaveResult.Success -> {
                _messages.tryEmit(if (replace) LibraryMessage.Replaced else LibraryMessage.Imported)
            }

            else -> {
                _messages.tryEmit(LibraryMessage.ImportFailed)
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
