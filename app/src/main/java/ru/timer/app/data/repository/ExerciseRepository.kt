package ru.timer.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.timer.app.data.db.ExerciseDao
import ru.timer.app.data.db.ExerciseEntity
import ru.timer.app.data.db.ExerciseMediaCodec
import ru.timer.app.data.db.ProgramItemDao
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.domain.model.Exercise
import java.util.UUID

sealed interface ExerciseDeleteResult {
    data object Deleted : ExerciseDeleteResult
    data class InUse(val programIds: List<Long>) : ExerciseDeleteResult
    data object NotFound : ExerciseDeleteResult
}

class ExerciseRepository(
    private val dao: ExerciseDao,
    private val itemDao: ProgramItemDao,
    private val mediaStorage: MediaStorage,
    private val currentTimeMs: () -> Long = System::currentTimeMillis,
) {
    val exercises: Flow<List<Exercise>> = dao.observeAll().map { rows ->
        rows.map(ExerciseEntity::toDomain)
    }

    suspend fun getAll(): List<Exercise> = dao.getAll().map(ExerciseEntity::toDomain)

    suspend fun get(id: Long): Exercise? = dao.getById(id)?.toDomain()

    fun observe(id: Long): Flow<Exercise?> = dao.observeAll().map { rows ->
        rows.firstOrNull { it.id == id }?.toDomain()
    }

    suspend fun findByExternalId(externalId: String): Exercise? =
        dao.getByExternalId(externalId)?.toDomain()

    suspend fun getByExternalIds(externalIds: List<String>): Map<String, Exercise> =
        dao.getByExternalIds(externalIds).associate { it.externalId to it.toDomain() }

    suspend fun save(exercise: Exercise): Long {
        val now = currentTimeMs()
        val existing = if (exercise.id > 0L) dao.getById(exercise.id) else null
        val externalId = exercise.externalId.ifBlank { UUID.randomUUID().toString() }
        val entity = ExerciseEntity.fromDomain(
            exercise = exercise.copy(externalId = externalId),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        val savedId = if (existing == null) {
            dao.insert(entity)
        } else {
            dao.update(entity.copy(id = existing.id))
            existing.id
        }

        if (existing != null) {
            val oldFiles = ExerciseMediaCodec.decode(existing.mediaJson)?.files.orEmpty().toSet()
            val newFiles = exercise.media?.files.orEmpty().toSet()
            val stale = oldFiles - newFiles
            if (stale.isNotEmpty()) mediaStorage.delete(stale)
        }
        return savedId
    }

    suspend fun delete(id: Long): ExerciseDeleteResult {
        val existing = dao.getById(id) ?: return ExerciseDeleteResult.NotFound
        val programIds = itemDao.programIdsForExercise(id)
        if (programIds.isNotEmpty()) return ExerciseDeleteResult.InUse(programIds)
        val files = ExerciseMediaCodec.decode(existing.mediaJson)?.files.orEmpty()
        if (files.isNotEmpty()) mediaStorage.delete(files)
        dao.deleteById(id)
        return ExerciseDeleteResult.Deleted
    }

    suspend fun getUnoptimized(): List<Exercise> =
        dao.getAll().map(ExerciseEntity::toDomain).filter { it.hasMedia && !it.mediaOptimized }

    suspend fun ensureServiceExercise(): Exercise {
        findByExternalId(SERVICE_EXTERNAL_ID)?.let { return it }
        val exercise = Exercise(
            externalId = SERVICE_EXTERNAL_ID,
            name = "Интервальная работа",
            mediaOptimized = true,
        )
        val id = save(exercise)
        return exercise.copy(id = id)
    }

    suspend fun updateMedia(id: Long, media: ru.timer.app.domain.model.ExerciseMedia?) {
        dao.updateMedia(id, ExerciseMediaCodec.encode(media))
    }

    private companion object {
        const val SERVICE_EXTERNAL_ID = "service:interval"
    }
}
