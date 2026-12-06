package ru.timer.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgramItemDao {

    @Query("SELECT * FROM program_items WHERE programId = :programId ORDER BY position ASC")
    fun observeForProgram(programId: Long): Flow<List<ProgramItemEntity>>

    @Query("SELECT * FROM program_items ORDER BY programId, position")
    fun observeAll(): Flow<List<ProgramItemEntity>>

    @Query("SELECT * FROM program_items WHERE programId = :programId ORDER BY position ASC")
    suspend fun getForProgram(programId: Long): List<ProgramItemEntity>

    @Query("SELECT * FROM program_items ORDER BY programId, position")
    suspend fun getAll(): List<ProgramItemEntity>

    @Insert
    suspend fun insertAll(items: List<ProgramItemEntity>)

    @Query("DELETE FROM program_items WHERE programId = :programId")
    suspend fun deleteForProgram(programId: Long)

    @Query("SELECT COUNT(*) FROM program_items WHERE exerciseId = :exerciseId")
    suspend fun countByExercise(exerciseId: Long): Int

    @Query("SELECT DISTINCT programId FROM program_items WHERE exerciseId = :exerciseId")
    suspend fun programIdsForExercise(exerciseId: Long): List<Long>
}
