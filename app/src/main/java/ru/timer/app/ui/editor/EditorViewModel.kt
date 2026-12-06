package ru.timer.app.ui.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.timer.app.data.media.MediaOptimizer
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.data.repository.ProgramSaveResult
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.model.ProgramValidator
import ru.timer.app.domain.model.RoundInfo
import ru.timer.app.domain.model.RoundMedia
import ru.timer.app.domain.model.RoundMediaType
import ru.timer.app.domain.model.WorkoutProgram

enum class MediaEditError {
    TooLarge,
    Unsupported,
}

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
    val mediaByRound: List<RoundMedia> = emptyList(),
    val mediaOptimized: Boolean = true,
    val infoByRound: List<RoundInfo> = emptyList(),
    val mediaBusy: Boolean = false,
    val mediaError: MediaEditError? = null,
    val orphanMediaPrompt: Boolean = false,
) {
    val totalDurationSec: Int
        get() = prepareSec + workSec * rounds + restSec * (rounds - 1).coerceAtLeast(0)

    val isEditing: Boolean
        get() = programId > 0L

    val mediaFileCount: Int
        get() = mediaByRound.sumOf { it.files.size }

    val mediaRoundCount: Int
        get() = mediaByRound.count { it.files.isNotEmpty() }

    val hasOrphanMedia: Boolean
        get() = mediaByRound.any { it.round > rounds && it.files.isNotEmpty() }
}

class EditorViewModel(
    private val programId: Long,
    private val repository: ProgramRepository,
    private val mediaStorage: MediaStorage,
    private val mediaOptimizer: MediaOptimizer,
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
                            rounds = program.rounds,
                            mediaByRound = program.mediaByRound,
                            mediaOptimized = program.mediaOptimized,
                            infoByRound = program.infoByRound,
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

    fun addImages(round: Int, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(mediaBusy = true, mediaError = null) }
            val imported = uris.mapNotNull { mediaStorage.importUri(it) }
            if (imported.isEmpty()) {
                _state.update { it.copy(mediaBusy = false, mediaError = MediaEditError.Unsupported) }
                return@launch
            }
            val current = _state.value
            val allFiles = current.mediaByRound.flatMap { it.files } + imported.map { it.name }
            if (mediaStorage.totalBytes(allFiles) > MediaStorage.MAX_PROGRAM_BYTES) {
                mediaStorage.delete(imported.map { it.name })
                _state.update { it.copy(mediaBusy = false, mediaError = MediaEditError.TooLarge) }
                return@launch
            }
            _state.update { state ->
                val existing = state.mediaByRound.firstOrNull { it.round == round }
                val updated = if (existing == null || existing.type != RoundMediaType.Images) {
                    RoundMedia(
                        round = round,
                        type = RoundMediaType.Images,
                        intervalSec = RoundMedia.DEFAULT_INTERVAL_SEC,
                        files = imported.map { it.name },
                    )
                } else {
                    existing.copy(
                        type = RoundMediaType.Images,
                        files = existing.files + imported.map { it.name },
                    )
                }
                state.copy(
                    mediaBusy = false,
                    mediaOptimized = false,
                    mediaByRound = state.mediaByRound.filterNot { it.round == round } + updated,
                )
            }
        }
    }

    fun addVideo(round: Int, uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(mediaBusy = true, mediaError = null) }
            val imported = mediaStorage.importUri(uri)
            if (imported == null) {
                _state.update { it.copy(mediaBusy = false, mediaError = MediaEditError.Unsupported) }
                return@launch
            }
            val current = _state.value
            val oldFiles = current.mediaByRound.firstOrNull { it.round == round }?.files.orEmpty()
            val allFiles = current.mediaByRound.flatMap { it.files } - oldFiles + imported.name
            if (mediaStorage.totalBytes(allFiles) > MediaStorage.MAX_PROGRAM_BYTES) {
                mediaStorage.delete(listOf(imported.name))
                _state.update { it.copy(mediaBusy = false, mediaError = MediaEditError.TooLarge) }
                return@launch
            }
            val type = mediaStorage.mimeType(imported.name).let { mime ->
                if (mime == "image/gif") RoundMediaType.Gif else RoundMediaType.Video
            }
            _state.update { state ->
                val updated = RoundMedia(
                    round = round,
                    type = type,
                    intervalSec = RoundMedia.DEFAULT_INTERVAL_SEC,
                    files = listOf(imported.name),
                )
                state.copy(
                    mediaBusy = false,
                    mediaOptimized = false,
                    mediaByRound = state.mediaByRound.filterNot { it.round == round } + updated,
                )
            }
        }
    }

    fun addCameraFile(round: Int, file: java.io.File) {
        if (!file.isFile) return
        val current = _state.value
        val allFiles = current.mediaByRound.flatMap { it.files } + file.name
        if (mediaStorage.totalBytes(allFiles) > MediaStorage.MAX_PROGRAM_BYTES) {
            file.delete()
            _state.update { it.copy(mediaError = MediaEditError.TooLarge) }
            return
        }
        _state.update { state ->
            val existing = state.mediaByRound.firstOrNull { it.round == round }
            val updated = if (existing == null || existing.type != RoundMediaType.Images) {
                RoundMedia(
                    round = round,
                    type = RoundMediaType.Images,
                    intervalSec = RoundMedia.DEFAULT_INTERVAL_SEC,
                    files = listOf(file.name),
                )
            } else {
                existing.copy(
                    type = RoundMediaType.Images,
                    files = existing.files + file.name,
                )
            }
            state.copy(
                mediaByRound = state.mediaByRound.filterNot { it.round == round } + updated,
                mediaOptimized = false,
                mediaError = null,
            )
        }
    }

    fun removeMediaFile(round: Int, name: String) {
        _state.update { state ->
            val updated = state.mediaByRound.mapNotNull { media ->
                if (media.round != round) return@mapNotNull media
                val files = media.files - name
                if (files.isEmpty()) null else media.copy(files = files)
            }
            state.copy(mediaByRound = updated)
        }
    }

    fun setMediaInterval(round: Int, seconds: Int) {
        _state.update { state ->
            state.copy(
                mediaByRound = state.mediaByRound.map { media ->
                    if (media.round == round) {
                        media.copy(intervalSec = seconds.coerceIn(1, 3600))
                    } else {
                        media
                    }
                },
            )
        }
    }

    fun clearRoundMedia(round: Int) {
        _state.update { state ->
            state.copy(mediaByRound = state.mediaByRound.filterNot { it.round == round })
        }
    }

    fun setRoundTitle(round: Int, value: String) {
        updateRoundInfo(round) {
            it.copy(title = value.take(RoundInfo.MAX_TITLE_LENGTH))
        }
    }

    fun setRoundDescription(round: Int, value: String) {
        updateRoundInfo(round) {
            it.copy(description = value.take(RoundInfo.MAX_DESCRIPTION_LENGTH))
        }
    }

    fun setRoundTags(round: Int, tags: List<String>) {
        updateRoundInfo(round) {
            it.copy(
                tags = tags
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .distinct()
                    .take(RoundInfo.MAX_TAGS),
            )
        }
    }

    private fun updateRoundInfo(round: Int, transform: (RoundInfo) -> RoundInfo) {
        _state.update { state ->
            val current = state.infoByRound.firstOrNull { it.round == round }
                ?: RoundInfo(round = round)
            val updated = transform(current).copy(round = round)
            state.copy(
                infoByRound = state.infoByRound.filterNot { it.round == round } + updated,
            )
        }
    }

    fun dismissMediaError() {
        _state.update { it.copy(mediaError = null) }
    }

    fun dismissOrphanPrompt() {
        _state.update { it.copy(orphanMediaPrompt = false) }
    }

    fun save(dropOrphanMedia: Boolean = false) {
        val current = _state.value
        if (current.isSaving) return
        if (current.hasOrphanMedia && !dropOrphanMedia) {
            _state.update { it.copy(orphanMediaPrompt = true) }
            return
        }

        val program = WorkoutProgram(
            id = current.programId,
            name = current.name.trim(),
            prepareSec = current.prepareSec,
            workSec = current.workSec,
            restSec = current.restSec,
            rounds = current.rounds,
            mediaByRound = current.mediaByRound.filter {
                it.round in 1..current.rounds && it.files.isNotEmpty()
            },
            mediaOptimized = current.mediaOptimized || current.mediaFileCount == 0,
            infoByRound = current.infoByRound.filter {
                it.round in 1..current.rounds && !it.isEmpty
            },
        )

        val validation = ProgramValidator.validate(program)
        if (validation != null) {
            applyError(validation)
            return
        }

        _state.update { it.copy(isSaving = true, saveFailed = false, saved = false) }
        viewModelScope.launch {
            when (val result = repository.save(program)) {
                is ProgramSaveResult.Success -> {
                    if (program.mediaByRound.any { it.files.isNotEmpty() }) {
                        runCatching { mediaOptimizer.optimizeProgram(result.id) }
                    }
                    _state.update {
                        it.copy(isSaving = false, programId = result.id, saved = true)
                    }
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
