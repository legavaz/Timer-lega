package ru.timer.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.timer.app.data.db.WorkoutProgramDao
import ru.timer.app.data.db.WorkoutProgramEntity
import ru.timer.app.domain.model.ProgramValidationError
import ru.timer.app.domain.model.WorkoutProgram

class ProgramRepositoryTest {

    private class FakeDao : WorkoutProgramDao {
        private val state = MutableStateFlow<List<WorkoutProgramEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<WorkoutProgramEntity>> = state.asStateFlow()

        override fun observeById(id: Long): Flow<WorkoutProgramEntity?> =
            state.map { entities -> entities.firstOrNull { it.id == id } }

        override suspend fun getById(id: Long): WorkoutProgramEntity? =
            state.value.firstOrNull { it.id == id }

        override suspend fun findByNameKey(nameKey: String): WorkoutProgramEntity? =
            state.value.firstOrNull { it.nameKey == nameKey }

        override suspend fun getAll(): List<WorkoutProgramEntity> =
            state.value.sortedBy { it.id }

        override suspend fun getUnoptimizedMedia(): List<WorkoutProgramEntity> =
            state.value.filter { !it.mediaOptimized && it.mediaJson != "[]" }

        override suspend fun updateMedia(id: Long, mediaJson: String, optimized: Boolean) {
            state.value = state.value.map {
                if (it.id == id) it.copy(mediaJson = mediaJson, mediaOptimized = optimized) else it
            }
        }

        override suspend fun insert(entity: WorkoutProgramEntity): Long {
            val id = nextId++
            state.value = state.value + entity.copy(id = id)
            return id
        }

        override suspend fun update(entity: WorkoutProgramEntity) {
            state.value = state.value.map {
                if (it.id == entity.id) entity.copy(createdAt = it.createdAt) else it
            }
        }

        override suspend fun delete(entity: WorkoutProgramEntity) {
            state.value = state.value.filterNot { it.id == entity.id }
        }

        override suspend fun deleteById(id: Long) {
            state.value = state.value.filterNot { it.id == id }
        }

        override suspend fun count(): Int = state.value.size
    }

    private fun sample(name: String = "Утренняя зарядка"): WorkoutProgram = WorkoutProgram(
        name = name,
        prepareSec = 3,
        workSec = 30,
        restSec = 10,
        rounds = 3,
    )

    @Test
    fun `save inserts a new program`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }

        val result = repository.save(sample())

        assertTrue(result is ProgramSaveResult.Success)
        val id = (result as ProgramSaveResult.Success).id
        assertEquals("Утренняя зарядка", repository.getProgram(id)?.name)
    }

    @Test
    fun `duplicate name is rejected case insensitive`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }
        repository.save(sample("Ёлка"))

        val result = repository.save(sample("елка"))

        assertEquals(
            ProgramSaveResult.Invalid(ProgramValidationError.DuplicateName),
            result,
        )
    }

    @Test
    fun `update keeps creation time and changes fields`() = runBlocking {
        var now = 1_000L
        val dao = FakeDao()
        val repository = ProgramRepository(dao) { now++ }

        val id = (repository.save(sample()) as ProgramSaveResult.Success).id
        val created = dao.getById(id)?.createdAt

        val updated = sample().copy(id = id, workSec = 45)
        val result = repository.save(updated)

        assertTrue(result is ProgramSaveResult.Success)
        val entity = dao.getById(id)
        assertEquals(created, entity?.createdAt)
        assertEquals(45, entity?.workSec)
    }

    @Test
    fun `duplicate creates unique copy names`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }
        val id = (repository.save(sample("30/10 × 3")) as ProgramSaveResult.Success).id

        val first = repository.duplicate(id)
        val second = repository.duplicate(id)

        assertTrue(first is ProgramSaveResult.Success)
        assertTrue(second is ProgramSaveResult.Success)
        val names = repository.getAllPrograms().map { it.name }
        assertTrue(names.contains("30/10 × 3 - копия"))
        assertTrue(names.contains("30/10 × 3 - копия 2"))
    }

    @Test
    fun `duplicate respects maximum name length`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }
        val longName = "а".repeat(40)
        val id = (repository.save(sample(longName)) as ProgramSaveResult.Success).id

        val result = repository.duplicate(id)

        assertTrue(result is ProgramSaveResult.Success)
        val copy = repository.getProgram((result as ProgramSaveResult.Success).id)
        assertNotNull(copy)
        assertTrue(copy!!.name.length <= 40)
        assertTrue(copy.name.endsWith(" - копия"))
    }

    @Test
    fun `delete removes a program`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }
        val id = (repository.save(sample()) as ProgramSaveResult.Success).id

        repository.delete(id)

        assertNull(repository.getProgram(id))
    }

    @Test
    fun `find by name ignores case and yo`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }
        repository.save(sample("Ёлочная зарядка"))

        assertNotNull(repository.findByName("елочная зарядка"))
    }

    @Test
    fun `invalid program is not saved`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }

        val result = repository.save(sample(" "))

        assertEquals(
            ProgramSaveResult.Invalid(ProgramValidationError.NameBlank),
            result,
        )
        assertTrue(repository.getAllPrograms().isEmpty())
    }

    @Test
    fun `update of missing program returns not found`() = runBlocking {
        val repository = ProgramRepository(FakeDao()) { 1_000L }

        assertEquals(
            ProgramSaveResult.NotFound,
            repository.save(sample().copy(id = 999L)),
        )
    }
}
