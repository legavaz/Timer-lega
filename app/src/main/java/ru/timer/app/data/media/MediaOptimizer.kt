package ru.timer.app.data.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.domain.model.RoundMediaType

data class MediaOptimizationState(
    val isRunning: Boolean = false,
    val doneFiles: Int = 0,
    val totalFiles: Int = 0,
)

/** Фоновая оптимизация картинок упражнений. GIF не перекодируется. */
class MediaOptimizer(
    private val repository: ExerciseRepository,
    private val mediaStorage: MediaStorage,
) {
    private val mutex = Mutex()

    private val _state = MutableStateFlow(MediaOptimizationState())
    val state: StateFlow<MediaOptimizationState> = _state.asStateFlow()

    suspend fun optimizeStale() {
        mutex.withLock {
            val exercises = repository.getUnoptimized()
            val total = exercises.sumOf { it.media?.files?.size ?: 0 }
            if (exercises.isEmpty() || total == 0) {
                _state.value = MediaOptimizationState()
                return@withLock
            }
            _state.value = MediaOptimizationState(true, 0, total)
            var done = 0
            exercises.forEach { exercise ->
                val media = exercise.media ?: return@forEach
                if (media.type != RoundMediaType.Images) return@forEach
                val files = media.files.map { name ->
                    val newName = mediaStorage.optimizeImage(name) ?: name
                    done++
                    _state.value = MediaOptimizationState(true, done, total)
                    newName
                }
                repository.updateMedia(exercise.id, media.copy(files = files))
            }
            _state.value = MediaOptimizationState(false, done, total)
        }
    }
}
