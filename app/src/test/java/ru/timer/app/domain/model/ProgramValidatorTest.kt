package ru.timer.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgramValidatorTest {

    @Test
    fun `valid program passes`() {
        assertNull(
            ProgramValidator.validate(
                name = "Утренняя зарядка",
                prepareSec = 3,
                workSec = 30,
                restSec = 10,
                rounds = 3,
            ),
        )
    }

    @Test
    fun `blank name is rejected`() {
        assertEquals(
            ProgramValidationError.NameBlank,
            ProgramValidator.validate("   ", 3, 30, 10, 3),
        )
    }

    @Test
    fun `name longer than 40 characters is rejected`() {
        assertEquals(
            ProgramValidationError.NameTooLong,
            ProgramValidator.validate("а".repeat(41), 3, 30, 10, 3),
        )
    }

    @Test
    fun `invalid characters are rejected`() {
        assertEquals(
            ProgramValidationError.NameInvalidCharacters,
            ProgramValidator.validate("Утренняя (зарядка)", 3, 30, 10, 3),
        )
        assertEquals(
            ProgramValidationError.NameInvalidCharacters,
            ProgramValidator.validate("Зарядка!", 3, 30, 10, 3),
        )
    }

    @Test
    fun `preset symbols slash and multiplication sign are allowed`() {
        assertNull(ProgramValidator.validate("30/10 × 3", 3, 30, 10, 3))
        assertNull(ProgramValidator.validate("Табата 20/10 × 8", 3, 20, 10, 8))
    }

    @Test
    fun `field ranges are enforced`() {
        assertEquals(
            ProgramValidationError.PrepareOutOfRange,
            ProgramValidator.validate("Тест", 31, 30, 10, 3),
        )
        assertEquals(
            ProgramValidationError.WorkOutOfRange,
            ProgramValidator.validate("Тест", 3, 0, 10, 3),
        )
        assertEquals(
            ProgramValidationError.WorkOutOfRange,
            ProgramValidator.validate("Тест", 3, 3601, 10, 3),
        )
        assertEquals(
            ProgramValidationError.RestOutOfRange,
            ProgramValidator.validate("Тест", 3, 30, -1, 3),
        )
        assertEquals(
            ProgramValidationError.RestOutOfRange,
            ProgramValidator.validate("Тест", 3, 30, 3601, 3),
        )
        assertEquals(
            ProgramValidationError.RoundsOutOfRange,
            ProgramValidator.validate("Тест", 3, 30, 10, 0),
        )
        assertEquals(
            ProgramValidationError.RoundsOutOfRange,
            ProgramValidator.validate("Тест", 3, 30, 10, 101),
        )
    }

    @Test
    fun `total duration counts rest only between rounds`() {
        val exercise = Exercise(id = 1L, externalId = "e1", name = "Упражнение")
        val program = WorkoutProgram(
            name = "Тест",
            prepareSec = 3,
            workSec = 30,
            restSec = 10,
            items = List(3) { index -> ProgramItem(position = index + 1, exercise = exercise) },
        )
        assertEquals(3 + 30 * 3 + 10 * 2, program.totalDurationSec)
        assertEquals("30 / 10 × 3", program.scheme)
    }

    @Test
    fun `single round has no rest in total duration`() {
        val exercise = Exercise(id = 1L, externalId = "e1", name = "Упражнение")
        val program = WorkoutProgram(
            name = "Быстрая",
            prepareSec = 0,
            workSec = 45,
            restSec = 15,
            items = listOf(ProgramItem(position = 1, exercise = exercise)),
        )
        assertEquals(45, program.totalDurationSec)
    }

    @Test
    fun `name key ignores case and yo`() {
        assertEquals(
            normalizeProgramNameKey("  ЁЛКА   Зарядка "),
            normalizeProgramNameKey("елка зарядка"),
        )
    }
}
