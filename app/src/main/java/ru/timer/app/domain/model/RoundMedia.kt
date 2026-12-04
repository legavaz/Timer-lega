package ru.timer.app.domain.model

/** Тип медиа, привязанного к раунду. */
enum class RoundMediaType {
    Images,
    Gif,
    Video,
}

/**
 * Медиа одного раунда. Для [RoundMediaType.Images] — несколько картинок,
 * которые меняются каждые [intervalSec] секунд. Для GIF/видео — ровно один файл.
 */
data class RoundMedia(
    val round: Int,
    val type: RoundMediaType = RoundMediaType.Images,
    val intervalSec: Int = DEFAULT_INTERVAL_SEC,
    val files: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = files.isEmpty()

    /** Для статичных картинок — следующий индекс слайд-шоу. */
    fun imageIndexAt(elapsedSec: Int): Int {
        if (files.isEmpty()) return 0
        val step = intervalSec.coerceAtLeast(1)
        return (elapsedSec.coerceAtLeast(0) / step) % files.size
    }

    companion object {
        const val DEFAULT_INTERVAL_SEC = 10
    }
}
