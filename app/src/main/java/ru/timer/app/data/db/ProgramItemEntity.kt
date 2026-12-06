package ru.timer.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "program_items",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["programId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["programId", "position"], unique = true),
        Index(value = ["exerciseId"]),
    ],
)
data class ProgramItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val programId: Long,
    val position: Int,
    val exerciseId: Long,
    val workSec: Int? = null,
    val pauseBeforeSec: Int? = null,
    val customTiming: Boolean = false,
)
