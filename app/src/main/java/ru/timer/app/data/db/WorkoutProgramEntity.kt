package ru.timer.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.domain.model.normalizeProgramNameKey

@Entity(
    tableName = "workout_programs",
    indices = [Index(value = ["nameKey"], unique = true)],
)
data class WorkoutProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val nameKey: String,
    val prepareSec: Int = 3,
    val workSec: Int,
    val restSec: Int,
    val rounds: Int,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "[]")
    val mediaJson: String = "[]",
    @ColumnInfo(defaultValue = "0")
    val mediaOptimized: Boolean = false,
    @ColumnInfo(defaultValue = "[]")
    val infoJson: String = "[]",
) {
    fun toDomain(): WorkoutProgram = WorkoutProgram(
        id = id,
        name = name,
        prepareSec = prepareSec,
        workSec = workSec,
        restSec = restSec,
        rounds = rounds,
        mediaByRound = RoundMediaCodec.decode(mediaJson),
        mediaOptimized = mediaOptimized,
        infoByRound = RoundInfoCodec.decode(infoJson),
    )

    companion object {
        fun fromDomain(
            program: WorkoutProgram,
            createdAt: Long,
            updatedAt: Long,
        ): WorkoutProgramEntity = WorkoutProgramEntity(
            id = program.id,
            name = program.name.trim(),
            nameKey = normalizeProgramNameKey(program.name),
            prepareSec = program.prepareSec,
            workSec = program.workSec,
            restSec = program.restSec,
            rounds = program.rounds,
            createdAt = createdAt,
            updatedAt = updatedAt,
            mediaJson = RoundMediaCodec.encode(program.mediaByRound),
            mediaOptimized = program.mediaOptimized,
            infoJson = RoundInfoCodec.encode(program.infoByRound),
        )
    }
}
