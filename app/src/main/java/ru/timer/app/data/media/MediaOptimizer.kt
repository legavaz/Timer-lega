package ru.timer.app.data.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.domain.model.RoundMedia
import ru.timer.app.domain.model.RoundMediaType

data class MediaOptimizationState(
    val isRunning: Boolean = false,
    val doneFiles: Int = 0,
    val totalFiles: Int = 0,
)

/**
 * Фоновая оптимизация статичных картинок. Видео и GIF не перекодируются.
 * Старые программы проверяются при запуске, новые — после сохранения.
 */
class MediaOptimizer(
    private val repository: ProgramRepository,
    private val mediaStorage: MediaStorage,
) {

    private val mutex = Mutex()

    private val _state = MutableStateFlow(MediaOptimizationState())
    val state: StateFlow<MediaOptimizationState> = _state.asStateFlow()

    suspend fun optimizeStale() {
        mutex.withLock {
            val programs = repository.getUnoptimizedMediaPrograms()
            val total = programs.sumOf { staticFileCount(it.mediaByRound) }
            if (programs.isEmpty()) {
                _state.value = MediaOptimizationState()
                return@withLock
            }
            if (total == 0) {
                programs.forEach { repository.updateOptimizedMedia(it.id, it.mediaByRound) }
                _state.value = MediaOptimizationState()
                return@withLock
            }
            _state.value = MediaOptimizationState(
                isRunning = true,
                doneFiles = 0,
                totalFiles = total,
            )
            var done = 0
            programs.forEach { program ->
                done = optimizeInternal(program, done, total)
            }
            _state.value = MediaOptimizationState(
                isRunning = false,
                doneFiles = done,
                totalFiles = total,
            )
        }
    }

    suspend fun optimizeProgram(programId: Long) {
        mutex.withLock {
            val program = repository.getProgram(programId) ?: return@withLock
            if (program.mediaOptimized || program.mediaByRound.isEmpty()) return@withLock
            val total = staticFileCount(program.mediaByRound)
            _state.value = MediaOptimizationState(
                isRunning = true,
                doneFiles = 0,
                totalFiles = total,
            )
            var done = 0
            done = optimizeInternal(program, done, total)
            _state.value = MediaOptimizationState(
                isRunning = false,
                doneFiles = done,
                totalFiles = total,
            )
        }
    }

    private suspend fun optimizeInternal(
        program: ru.timer.app.domain.model.WorkoutProgram,
        doneBefore: Int,
        total: Int,
    ): Int {
        var done = doneBefore
        val oldNames = mutableListOf<String>()
        val optimized = program.mediaByRound.map { media ->
            if (media.type != RoundMediaType.Images) return@map media
            val files = media.files.map { name ->
                val newName = mediaStorage.optimizeImage(name) ?: name
                if (newName != name) oldNames += name
                done++
                _state.value = MediaOptimizationState(
                    isRunning = true,
                    doneFiles = done,
                    totalFiles = total,
                )
                newName
            }
            media.copy(files = files)
        }
        repository.updateOptimizedMedia(program.id, optimized)
        oldNames.forEach { repository.deleteMediaIfUnreferenced(it) }
        return done
    }

    private fun staticFileCount(media: List<RoundMedia>): Int =
        media.filter { it.type == RoundMediaType.Images }.sumOf { it.files.size }
}
