package ru.timer.app.data

import ru.timer.app.domain.model.WorkoutProgram

/** Стартовые пресеты из PLAN.md. */
object Presets {
    val programs: List<WorkoutProgram> = listOf(
        WorkoutProgram(
            name = "Табата 20/10 × 8",
            prepareSec = 3,
            workSec = 20,
            restSec = 10,
            rounds = 8,
        ),
        WorkoutProgram(
            name = "30/10 × 3",
            prepareSec = 3,
            workSec = 30,
            restSec = 10,
            rounds = 3,
        ),
        WorkoutProgram(
            name = "45/15 × 5",
            prepareSec = 3,
            workSec = 45,
            restSec = 15,
            rounds = 5,
        ),
    )
}
