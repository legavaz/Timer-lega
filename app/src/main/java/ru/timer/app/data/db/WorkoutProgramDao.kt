package ru.timer.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutProgramDao {

    @Query("SELECT * FROM workout_programs ORDER BY updatedAt DESC, id ASC")
    fun observeAll(): Flow<List<WorkoutProgramEntity>>

    @Query("SELECT * FROM workout_programs WHERE id = :id")
    fun observeById(id: Long): Flow<WorkoutProgramEntity?>

    @Query("SELECT * FROM workout_programs WHERE id = :id")
    suspend fun getById(id: Long): WorkoutProgramEntity?

    @Query("SELECT * FROM workout_programs WHERE nameKey = :nameKey LIMIT 1")
    suspend fun findByNameKey(nameKey: String): WorkoutProgramEntity?

    @Query("SELECT * FROM workout_programs ORDER BY id ASC")
    suspend fun getAll(): List<WorkoutProgramEntity>

    @Query(
        "SELECT * FROM workout_programs " +
            "WHERE mediaOptimized = 0 AND mediaJson != '[]' ORDER BY id ASC",
    )
    suspend fun getUnoptimizedMedia(): List<WorkoutProgramEntity>

    @Query(
        "UPDATE workout_programs SET mediaJson = :mediaJson, " +
            "mediaOptimized = :optimized WHERE id = :id",
    )
    suspend fun updateMedia(id: Long, mediaJson: String, optimized: Boolean)

    @Insert
    suspend fun insert(entity: WorkoutProgramEntity): Long

    @Update
    suspend fun update(entity: WorkoutProgramEntity)

    @Delete
    suspend fun delete(entity: WorkoutProgramEntity)

    @Query("DELETE FROM workout_programs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM workout_programs")
    suspend fun count(): Int
}
