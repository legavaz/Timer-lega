package ru.timer.app.domain.settings

/** Пресеты слова-обращения. Пользователь может выбрать свой вариант. */
object WakeWordPresets {
    const val TIMER = "Таймер"
    const val ALICE = "Алиса"
    const val JARVIS = "Джарвис"

    val all: List<String> = listOf(TIMER, ALICE, JARVIS)

    fun normalize(value: String): String = value
        .trim()
        .replace(Regex("\\s+"), " ")
        .take(MAX_LENGTH)

    const val MAX_LENGTH = 32
}
