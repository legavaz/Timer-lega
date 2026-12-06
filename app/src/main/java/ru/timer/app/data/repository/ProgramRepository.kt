package ru.timer.app.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import ru.timer.app.data.db.ExerciseEntity
import ru.timer.app.data.db.ProgramItemEntity
import ru.timer.app.data.db.TimerDatabase
import ru.timer.app.data.db.WorkoutProgramEntity
import ru.timer.app.domain.model.ProgramItem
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
    private val database: TimerDatabase,
    private val currentTimeMs: () -> Long = System::currentTimeMillis,
) {
    private val programDao = database.workoutProgramDao()
    private val itemDao = database.programItemDao()
    private val exerciseDao = database.exerciseDao()

    val programs: Flow<List<WorkoutProgram>> = combine(
        programDao.observeAll(),
        itemDao.observeAll(),
        exerciseDao.observeAll(),
    ) { programRows, itemRows, exerciseRows ->
        val exercises = exerciseRows.associateBy { it.id }
        val itemsByProgram = itemRows.groupBy { it.programId }
        programRows.map { row ->
            row.toDomain(
                items = itemsByProgram[row.id].orEmpty().toDomainItems(exercises),
            )
        }
    }

    fun observeProgram(id: Long): Flow<WorkoutProgram?> = combine(
        programDao.observeById(id),
        itemDao.observeForProgram(id),
        exerciseDao.observeAll(),
    ) { program, items, exerciseRows ->
        if (program == null) return@combine null
        val exercises = exerciseRows.associateBy { it.id }
        program.toDomain(items.toDomainItems(exercises))
    }

    suspend fun getProgram(id: Long): WorkoutProgram? {
        val program = programDao.getById(id) ?: return null
        return program.toDomain(loadItems(id))
    }

    suspend fun getAllPrograms(): List<WorkoutProgram> {
        val exercises = exerciseDao.getAll().associateBy { it.id }
        val itemsByProgram = itemDao.getAll().groupBy { it.programId }
        return programDao.getAll().map { row ->
            row.toDomain(itemsByProgram[row.id].orEmpty().toDomainItems(exercises))
        }
    }

    suspend fun findByName(name: String): WorkoutProgram? {
        val entity = programDao.findByNameKey(normalizeProgramNameKey(name)) ?: return null
        return entity.toDomain(loadItems(entity.id))
    }

    suspend fun save(program: WorkoutProgram): ProgramSaveResult {
        val validation = ProgramValidator.validate(program)
        if (validation != null) return ProgramSaveResult.Invalid(validation)

        val nameKey = normalizeProgramNameKey(program.name)
        val duplicate = programDao.findByNameKey(nameKey)
        if (duplicate != null && duplicate.id != program.id) {
            return ProgramSaveResult.Invalid(ProgramValidationError.DuplicateName)
        }

        val now = currentTimeMs()
        var savedId = program.id
        database.withTransaction {
            if (program.id == 0L) {
                savedId = programDao.insert(
                    WorkoutProgramEntity.fromDomain(program, createdAt = now, updatedAt = now),
                )
            } else {
                val existing = programDao.getById(program.id)
                    ?: return@withTransaction
                programDao.update(
                    WorkoutProgramEntity.fromDomain(
                        program = program,
                        createdAt = existing.createdAt,
                        updatedAt = now,
                    ).copy(id = existing.id),
                )
                itemDao.deleteForProgram(existing.id)
            }

            if (savedId > 0L) {
                itemDao.insertAll(
                    program.items.mapIndexed { index, item ->
                        ProgramItemEntity(
                            programId = savedId,
                            position = index + 1,
                            exerciseId = item.exercise.id,
                            workSec = item.workSec,
                            pauseBeforeSec = item.pauseBeforeSec,
                            customTiming = item.customTiming,
                        )
                    },
                )
            }
        }

        return if (savedId > 0L) {
            ProgramSaveResult.Success(savedId)
        } else {
            ProgramSaveResult.NotFound
        }
    }

    suspend fun duplicate(id: Long): ProgramSaveResult {
        val source = getProgram(id) ?: return ProgramSaveResult.NotFound
        val copy = source.copy(
            id = 0L,
            name = uniqueCopyName(source.name),
        )
        return save(copy)
    }

    suspend fun delete(id: Long) {
        programDao.deleteById(id)
    }

    /** Заменяет существующую программу импортированной. */
    suspend fun replace(id: Long, program: WorkoutProgram): ProgramSaveResult {
        delete(id)
        return save(program.copy(id = 0L))
    }

    suspend fun uniqueName(baseName: String): String = uniqueCopyName(baseName)

    private suspend fun loadItems(programId: Long): List<ProgramItem> {
        val items = itemDao.getForProgram(programId)
        if (items.isEmpty()) return emptyList()
        val exercises = exerciseDao.getByIds(items.map { it.exerciseId }.distinct())
            .associateBy { it.id }
        return items.toDomainItems(exercises)
    }

    private fun List<ProgramItemEntity>.toDomainItems(
        exercises: Map<Long, ExerciseEntity>,
    ): List<ProgramItem> = mapNotNull { item ->
        val exercise = exercises[item.exerciseId] ?: return@mapNotNull null
        ProgramItem(
            position = item.position,
            exercise = exercise.toDomain(),
            workSec = item.workSec,
            pauseBeforeSec = item.pauseBeforeSec,
            customTiming = item.customTiming,
        )
    }.sortedBy { it.position }

    private suspend fun uniqueCopyName(baseName: String): String {
        val trimmedBase = baseName.trim()
        var counter = 1
        while (counter <= MAX_COPY_ATTEMPTS) {
            val suffix = if (counter == 1) " - копия" else " - копия $counter"
            val allowedLength = (ProgramValidator.MAX_NAME_LENGTH - suffix.length).coerceAtLeast(1)
            val candidate = trimmedBase.take(allowedLength).trimEnd() + suffix
            if (programDao.findByNameKey(normalizeProgramNameKey(candidate)) == null) {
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
