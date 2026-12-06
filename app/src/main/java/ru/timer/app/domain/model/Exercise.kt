package ru.timer.app.domain.model

import ru.timer.app.domain.model.RoundMediaType

/** Медиа упражнения: фото-слайдшоу или GIF. Видео в новой модели не используется. */
data class ExerciseMedia(
    val type: RoundMediaType = RoundMediaType.Images,
    val intervalSec: Int = DEFAULT_INTERVAL_SEC,
    val files: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = files.isEmpty()

    fun imageIndexAt(elapsedSec: Int): Int {
        if (files.isEmpty()) return 0
        val step = intervalSec.coerceAtLeast(1)
        return (elapsedSec.coerceAtLeast(0) / step) % files.size
    }

    companion object {
        const val DEFAULT_INTERVAL_SEC = 10
    }
}

/** Упражнение из справочника. */
data class Exercise(
    val id: Long = 0L,
    val externalId: String = "",
    val name: String = "",
    val description: String = "",
    val tagSlugs: List<String> = emptyList(),
    val media: ExerciseMedia? = null,
    val mediaIntervalSec: Int = ExerciseMedia.DEFAULT_INTERVAL_SEC,
    val mediaOptimized: Boolean = false,
) {
    val hasMedia: Boolean
        get() = media?.isEmpty == false

    val mediaFiles: List<String>
        get() = media?.files.orEmpty()

    companion object {
        const val MAX_NAME_LENGTH = 80
        const val MAX_DESCRIPTION_LENGTH = 2000
        const val MAX_TAGS = 12
        const val MAX_MEDIA_FILES = 8
    }
}
