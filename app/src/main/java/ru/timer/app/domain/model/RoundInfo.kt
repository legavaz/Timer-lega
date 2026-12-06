package ru.timer.app.domain.model

/**
 * Необязательные сведения об упражнении раунда: название, описание и теги.
 * Приходят из `.timerprog` (блок `exercises`) или задаются в редакторе.
 */
data class RoundInfo(
    val round: Int,
    val title: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = title.isBlank() && description.isBlank() && tags.isEmpty()

    companion object {
        const val MAX_TITLE_LENGTH = 80
        const val MAX_DESCRIPTION_LENGTH = 2000
        const val MAX_TAGS = 8
    }
}
