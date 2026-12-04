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
import ru.timer.app.data.exchange.ProgramPackageManager
import ru.timer.app.data.exchange.ShareResult
import ru.timer.app.data.media.MediaOptimizer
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
    Imported,
    Replaced,
    Exported,
    ImportFailed,
    ExportFailed,
    TooLarge,
}

class LibraryViewModel(
    private val repository: ProgramRepository,
    private val controller: WorkoutController,
    private val settingsRepository: SettingsRepository,
    private val packageManager: ProgramPackageManager,
    private val mediaOptimizer: MediaOptimizer,
) : ViewModel() {

    val programs: StateFlow<List<WorkoutProgram>> = repository.programs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
    )

    private val _messages = MutableSharedFlow<LibraryMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val _pendingImport = MutableStateFlow<WorkoutProgram?>(null)
    val pendingImport: StateFlow<WorkoutProgram?> = _pendingImport.asStateFlow()

    private val _isWorking = MutableStateFlow(false)
    val isWorking: StateFlow<Boolean> = _isWorking.asStateFlow()

    private val _shareRequests = MutableSharedFlow<ShareResult.Success>(extraBufferCapacity = 1)
    val shareRequests = _shareRequests.asSharedFlow()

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

    fun import(uri: android.net.Uri) {
        if (_isWorking.value) return
        viewModelScope.launch {
            _isWorking.value = true
            try {
                when (val result = packageManager.import(uri)) {
                    is ImportResult.Success -> {
                        val existing = repository.findByName(result.program.name)
                        if (existing != null && existing.id != result.program.id) {
                            _pendingImport.value = result.program
                        } else {
                            saveImported(result.program, replace = false)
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
                runCatching { mediaOptimizer.optimizeProgram(programId) }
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

    private suspend fun saveImported(program: WorkoutProgram, replace: Boolean) {
        val target = if (replace) {
            val existing = repository.findByName(program.name)
            if (existing != null) {
                repository.replace(existing.id, program)
            } else {
                repository.save(program)
            }
        } else if (repository.findByName(program.name) != null) {
            repository.save(program.copy(name = repository.uniqueName(program.name)))
        } else {
            repository.save(program)
        }

        when (target) {
            is ProgramSaveResult.Success -> {
                if (program.mediaByRound.any { it.files.isNotEmpty() } && !program.mediaOptimized) {
                    runCatching { mediaOptimizer.optimizeProgram(target.id) }
                }
                _messages.tryEmit(if (replace) LibraryMessage.Replaced else LibraryMessage.Imported)
            }

            else -> {
                packageManager.discard(program)
                _messages.tryEmit(LibraryMessage.ImportFailed)
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
