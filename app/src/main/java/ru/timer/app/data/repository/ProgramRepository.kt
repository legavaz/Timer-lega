package ru.timer.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.timer.app.data.db.RoundMediaCodec
import ru.timer.app.data.db.WorkoutProgramDao
import ru.timer.app.data.db.WorkoutProgramEntity
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.model.ProgramValidator
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.domain.model.normalizeProgramNameKey

sealed interface ProgramSaveResult {
    data class Success(val id: Long) : ProgramSaveResult
    data class Invalid(val error: ProgramValidationError) : ProgramSaveResult
    data object NotFound : ProgramSaveResult
}

class ProgramRepository(
    private val dao: WorkoutProgramDao,
    private val mediaStorage: MediaStorage? = null,
    private val currentTimeMs: () -> Long = System::currentTimeMillis,
) {

    val programs: Flow<List<WorkoutProgram>> = dao.observeAll()
        .map { entities -> entities.map(WorkoutProgramEntity::toDomain) }

    fun observeProgram(id: Long): Flow<WorkoutProgram?> = dao.observeById(id)
        .map { entity -> entity?.toDomain() }

    suspend fun getProgram(id: Long): WorkoutProgram? = dao.getById(id)?.toDomain()

    suspend fun getAllPrograms(): List<WorkoutProgram> =
        dao.getAll().map(WorkoutProgramEntity::toDomain)

    suspend fun getUnoptimizedMediaPrograms(): List<WorkoutProgram> =
        dao.getUnoptimizedMedia().map(WorkoutProgramEntity::toDomain)

    suspend fun updateOptimizedMedia(id: Long, media: List<ru.timer.app.domain.model.RoundMedia>) {
        dao.updateMedia(
            id = id,
            mediaJson = RoundMediaCodec.encode(media),
            optimized = true,
        )
    }

    suspend fun deleteMediaIfUnreferenced(name: String) {
        if (mediaStorage == null) return
        val referenced = dao.getAll().any { entity ->
            RoundMediaCodec.decode(entity.mediaJson).any { media -> name in media.files }
        }
        if (!referenced) mediaStorage.delete(listOf(name))
    }

    suspend fun findByName(name: String): WorkoutProgram? =
        dao.findByNameKey(normalizeProgramNameKey(name))?.toDomain()

    suspend fun save(program: WorkoutProgram): ProgramSaveResult {
        val validation = ProgramValidator.validate(program)
        if (validation != null) return ProgramSaveResult.Invalid(validation)

        val nameKey = normalizeProgramNameKey(program.name)
        val duplicate = dao.findByNameKey(nameKey)
        if (duplicate != null && duplicate.id != program.id) {
            return ProgramSaveResult.Invalid(ProgramValidationError.DuplicateName)
        }

        val now = currentTimeMs()
        if (program.id == 0L) {
            val id = dao.insert(
                WorkoutProgramEntity.fromDomain(
                    program = program,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            return ProgramSaveResult.Success(id)
        }

        val existing = dao.getById(program.id) ?: return ProgramSaveResult.NotFound
        val oldFiles = RoundMediaCodec.decode(existing.mediaJson)
            .flatMap { it.files }
            .toSet()
        dao.update(
            WorkoutProgramEntity.fromDomain(
                program = program,
                createdAt = existing.createdAt,
                updatedAt = now,
            ),
        )
        val newFiles = program.mediaByRound.flatMap { it.files }.toSet()
        deleteUnreferenced(oldFiles - newFiles)
        return ProgramSaveResult.Success(program.id)
    }

    suspend fun duplicate(id: Long): ProgramSaveResult {
        val source = dao.getById(id)?.toDomain() ?: return ProgramSaveResult.NotFound
        val copy = source.copy(
            id = 0L,
            name = uniqueCopyName(source.name),
        )
        return save(copy)
    }

    suspend fun delete(id: Long) {
        val files = dao.getById(id)?.let { entity ->
            RoundMediaCodec.decode(entity.mediaJson).flatMap { it.files }.toSet()
        }.orEmpty()
        dao.deleteById(id)
        deleteUnreferenced(files)
    }

    /** Заменяет существующую программу импортированной. */
    suspend fun replace(id: Long, program: WorkoutProgram): ProgramSaveResult {
        delete(id)
        return save(program.copy(id = 0L))
    }

    /** Уникальное имя для «оставить обе» при импорте. */
    suspend fun uniqueName(baseName: String): String = uniqueCopyName(baseName)

    private suspend fun deleteUnreferenced(candidates: Set<String>) {
        if (candidates.isEmpty() || mediaStorage == null) return
        val referenced = dao.getAll()
            .flatMap { entity -> RoundMediaCodec.decode(entity.mediaJson).flatMap { it.files } }
            .toSet()
        mediaStorage.delete(candidates - referenced)
    }

    private suspend fun uniqueCopyName(baseName: String): String {
        val trimmedBase = baseName.trim()
        var counter = 1
        while (counter <= MAX_COPY_ATTEMPTS) {
            val suffix = if (counter == 1) " - копия" else " - копия $counter"
            val allowedLength = (ProgramValidator.MAX_NAME_LENGTH - suffix.length).coerceAtLeast(1)
            val candidate = trimmedBase.take(allowedLength).trimEnd() + suffix
            if (dao.findByNameKey(normalizeProgramNameKey(candidate)) == null) {
                return candidate
            }
            counter++
        }
        return (trimmedBase.take(ProgramValidator.MAX_NAME_LENGTH - 10).trimEnd() + " - копия")
    }

    private companion object {
        const val MAX_COPY_ATTEMPTS = 999
    }
}
