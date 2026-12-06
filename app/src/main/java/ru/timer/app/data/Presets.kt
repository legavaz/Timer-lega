package ru.timer.app.data

/** Стартовые пресеты из PLAN.md. */
object Presets {
    data class PresetProgram(
        val name: String,
        val prepareSec: Int,
        val workSec: Int,
        val restSec: Int,
        val rounds: Int,
    )

    val programs: List<PresetProgram> = listOf(
        PresetProgram(
            name = "Табата 20/10 × 8",
            prepareSec = 3,
            workSec = 20,
            restSec = 10,
            rounds = 8,
        ),
        PresetProgram(
            name = "30/10 × 3",
            prepareSec = 3,
            workSec = 30,
            restSec = 10,
            rounds = 3,
        ),
        PresetProgram(
            name = "45/15 × 5",
            prepareSec = 3,
            workSec = 45,
            restSec = 15,
            rounds = 5,
        ),
    )
}
