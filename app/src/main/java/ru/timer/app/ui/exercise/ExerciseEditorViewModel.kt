package ru.timer.app.ui.exercise

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.ExerciseMedia
import ru.timer.app.domain.model.RoundMediaType
import java.util.UUID

enum class ExerciseEditError {
    TooLarge,
    Unsupported,
    Empty,
}

data class ExerciseEditorUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val exerciseId: Long = 0L,
    val externalId: String = "",
    val name: String = "",
    val description: String = "",
    val tagSlugs: List<String> = emptyList(),
    val media: ExerciseMedia? = null,
    val mediaIntervalSec: Int = ExerciseMedia.DEFAULT_INTERVAL_SEC,
    val mediaBusy: Boolean = false,
    val error: ExerciseEditError? = null,
    val saved: Boolean = false,
    val loadFailed: Boolean = false,
) {
    val isEditing: Boolean
        get() = exerciseId > 0L
}

class ExerciseEditorViewModel(
    private val exerciseId: Long,
    private val repository: ExerciseRepository,
    private val mediaStorage: MediaStorage,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ExerciseEditorUiState(isLoading = exerciseId > 0L, exerciseId = exerciseId.coerceAtLeast(0)),
    )
    val state: StateFlow<ExerciseEditorUiState> = _state.asStateFlow()

    init {
        if (exerciseId > 0L) {
            viewModelScope.launch {
                val exercise = repository.get(exerciseId)
                if (exercise == null) {
                    _state.update { it.copy(isLoading = false, loadFailed = true) }
                } else {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            externalId = exercise.externalId,
                            name = exercise.name,
                            description = exercise.description,
                            tagSlugs = exercise.tagSlugs,
                            media = exercise.media,
                            mediaIntervalSec = exercise.mediaIntervalSec,
                        )
                    }
                }
            }
        }
    }

    fun setName(value: String) {
        _state.update { it.copy(name = value.take(Exercise.MAX_NAME_LENGTH), error = null) }
    }

    fun setDescription(value: String) {
        _state.update {
            it.copy(description = value.take(Exercise.MAX_DESCRIPTION_LENGTH), error = null)
        }
    }

    fun toggleTag(slug: String) {
        _state.update { state ->
            val tags = if (slug in state.tagSlugs) {
                state.tagSlugs - slug
            } else if (state.tagSlugs.size >= Exercise.MAX_TAGS) {
                state.tagSlugs
            } else {
                state.tagSlugs + slug
            }
            state.copy(tagSlugs = tags)
        }
    }

    fun setInterval(value: Int) {
        _state.update { it.copy(mediaIntervalSec = value.coerceIn(1, 3600)) }
    }

    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(mediaBusy = true, error = null) }
            val imported = uris.mapNotNull { mediaStorage.importUri(it) }
                .map { mediaStorage.ensureStandardImage(it.name) }
                .map { mediaStorage.file(it) }
            if (imported.isEmpty()) {
                _state.update { it.copy(mediaBusy = false, error = ExerciseEditError.Unsupported) }
                return@launch
            }
            val current = _state.value
            val existingFiles = current.media?.takeIf { it.type == RoundMediaType.Images }?.files.orEmpty()
            val all = (existingFiles + imported.map { it.name }).take(Exercise.MAX_MEDIA_FILES)
            val dropped = (existingFiles + imported.map { it.name }) - all.toSet()
            if (dropped.isNotEmpty()) mediaStorage.delete(dropped)
            if (mediaStorage.totalBytes(all) > MEDIA_LIMIT) {
                mediaStorage.delete(imported.map { it.name })
                _state.update { it.copy(mediaBusy = false, error = ExerciseEditError.TooLarge) }
                return@launch
            }
            _state.update {
                it.copy(
                    mediaBusy = false,
                    media = ExerciseMedia(
                        type = RoundMediaType.Images,
                        intervalSec = it.mediaIntervalSec,
                        files = all,
                    ),
                )
            }
        }
    }

    fun addGif(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(mediaBusy = true, error = null) }
            val imported = mediaStorage.importUri(uri)
            if (imported == null || mediaStorage.mimeType(imported.name) != "image/gif") {
                _state.update { it.copy(mediaBusy = false, error = ExerciseEditError.Unsupported) }
                return@launch
            }
            if (imported.length() > MEDIA_LIMIT) {
                mediaStorage.delete(listOf(imported.name))
                _state.update { it.copy(mediaBusy = false, error = ExerciseEditError.TooLarge) }
                return@launch
            }
            val oldFiles = _state.value.media?.files.orEmpty()
            mediaStorage.delete(oldFiles)
            _state.update {
                it.copy(
                    mediaBusy = false,
                    media = ExerciseMedia(
                        type = RoundMediaType.Gif,
                        intervalSec = it.mediaIntervalSec,
                        files = listOf(imported.name),
                    ),
                )
            }
        }
    }

    fun addCameraFile(file: java.io.File) {
        if (!file.isFile) return
        val normalized = mediaStorage.ensureStandardImage(file.name)
        val current = _state.value
        val existingFiles = current.media?.takeIf { it.type == RoundMediaType.Images }?.files.orEmpty()
        val all = (existingFiles + normalized).take(Exercise.MAX_MEDIA_FILES)
        if (mediaStorage.totalBytes(all) > MEDIA_LIMIT) {
            mediaStorage.delete(listOf(normalized))
            _state.update { it.copy(error = ExerciseEditError.TooLarge) }
            return
        }
        _state.update {
            it.copy(
                media = ExerciseMedia(
                    type = RoundMediaType.Images,
                    intervalSec = it.mediaIntervalSec,
                    files = all,
                ),
                error = null,
            )
        }
    }

    fun removeFile(name: String) {
        viewModelScope.launch {
            val current = _state.value
            val media = current.media ?: return@launch
            val files = media.files - name
            mediaStorage.delete(listOf(name))
            _state.update {
                it.copy(
                    media = if (files.isEmpty()) null else media.copy(files = files),
                )
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun save() {
        val current = _state.value
        if (current.isSaving) return
        if (current.name.trim().isEmpty()) {
            _state.update { it.copy(error = ExerciseEditError.Empty) }
            return
        }
        val exercise = Exercise(
            id = current.exerciseId,
            externalId = current.externalId.ifBlank { UUID.randomUUID().toString() },
            name = current.name.trim(),
            description = current.description.trim(),
            tagSlugs = current.tagSlugs.take(Exercise.MAX_TAGS),
            media = current.media?.copy(intervalSec = current.mediaIntervalSec.coerceIn(1, 3600)),
            mediaIntervalSec = current.mediaIntervalSec.coerceIn(1, 3600),
            mediaOptimized = true,
        )
        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val id = repository.save(exercise)
            _state.update { it.copy(isSaving = false, exerciseId = id, externalId = exercise.externalId, saved = true) }
        }
    }

    fun clearSaved() {
        _state.update { it.copy(saved = false) }
    }

    companion object {
        const val MEDIA_LIMIT = 1L * 1024L * 1024L
    }
}
