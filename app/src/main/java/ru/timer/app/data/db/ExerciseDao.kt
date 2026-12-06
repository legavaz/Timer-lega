package ru.timer.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE externalId = :externalId LIMIT 1")
    suspend fun getByExternalId(externalId: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE externalId IN (:externalIds)")
    suspend fun getByExternalIds(externalIds: List<String>): List<ExerciseEntity>

    @Insert
    suspend fun insert(entity: ExerciseEntity): Long

    @Update
    suspend fun update(entity: ExerciseEntity)

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT mediaJson FROM exercises WHERE id = :id")
    suspend fun getMediaJson(id: Long): String?

    @Query("UPDATE exercises SET mediaJson = :mediaJson, mediaOptimized = 1 WHERE id = :id")
    suspend fun updateMedia(id: Long, mediaJson: String)
}
