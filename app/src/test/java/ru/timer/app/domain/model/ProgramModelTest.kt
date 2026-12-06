package ru.timer.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgramModelTest {

    private val exercise = Exercise(
        id = 1L,
        externalId = "exercise-1",
        name = "Приседания",
        media = ExerciseMedia(
            type = RoundMediaType.Images,
            intervalSec = 10,
            files = listOf("a.webp", "b.webp"),
        ),
    )

    private fun program() = WorkoutProgram(
        name = "Тест",
        prepareSec = 3,
        workSec = 30,
        restSec = 10,
        items = listOf(
            ProgramItem(position = 1, exercise = exercise),
            ProgramItem(
                position = 2,
                exercise = exercise,
                workSec = 15,
                pauseBeforeSec = 5,
                customTiming = true,
            ),
        ),
    )

    @Test
    fun `total duration uses defaults and custom timing`() {
        assertEquals(3 + 30 + 5 + 15, program().totalDurationSec)
    }

    @Test
    fun `effective timing falls back to program defaults`() {
        val item = ProgramItem(position = 1, exercise = exercise)
        assertEquals(30, item.effectiveWork(30))
        assertEquals(3, item.effectivePause(3, 10, 0))
        assertEquals(10, item.effectivePause(3, 10, 1))
    }

    @Test
    fun `custom timing overrides defaults`() {
        val item = ProgramItem(
            position = 2,
            exercise = exercise,
            workSec = 15,
            pauseBeforeSec = 5,
            customTiming = true,
        )
        assertEquals(15, item.effectiveWork(30))
        assertEquals(5, item.effectivePause(3, 10, 1))
    }

    @Test
    fun `slideshow index advances by interval`() {
        val media = exercise.media!!
        assertEquals(0, media.imageIndexAt(0))
        assertEquals(0, media.imageIndexAt(9))
        assertEquals(1, media.imageIndexAt(10))
        assertEquals(0, media.imageIndexAt(20))
    }
}
