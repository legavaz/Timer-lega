package ru.timer.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import ru.timer.app.domain.model.Exercise

@Entity(
    tableName = "exercises",
    indices = [Index(value = ["externalId"], unique = true)],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val externalId: String,
    val name: String,
    val description: String = "",
    val tagsJson: String = "[]",
    val mediaJson: String = "null",
    val mediaIntervalSec: Int = 10,
    val mediaOptimized: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toDomain(): Exercise = Exercise(
        id = id,
        externalId = externalId,
        name = name,
        description = description,
        tagSlugs = TagCodec.decode(tagsJson),
        media = ExerciseMediaCodec.decode(mediaJson),
        mediaIntervalSec = mediaIntervalSec,
        mediaOptimized = mediaOptimized,
    )

    companion object {
        fun fromDomain(
            exercise: Exercise,
            createdAt: Long,
            updatedAt: Long,
        ): ExerciseEntity = ExerciseEntity(
            id = exercise.id,
            externalId = exercise.externalId,
            name = exercise.name.trim(),
            description = exercise.description.trim(),
            tagsJson = TagCodec.encode(exercise.tagSlugs),
            mediaJson = ExerciseMediaCodec.encode(exercise.media),
            mediaIntervalSec = exercise.mediaIntervalSec.coerceIn(1, 3600),
            mediaOptimized = exercise.mediaOptimized,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}

/** Теги упражнения — JSON-массив слагов. */
object TagCodec {
    fun encode(slugs: List<String>): String {
        val array = org.json.JSONArray()
        slugs.distinct().forEach { array.put(it) }
        return array.toString()
    }

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val slug = array.optString(index, "")
                    if (slug.isNotBlank()) add(slug)
                }
            }
        }.getOrDefault(emptyList())
    }
}
