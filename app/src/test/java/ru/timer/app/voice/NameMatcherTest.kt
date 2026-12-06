package ru.timer.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.timer.app.domain.model.Exercise
import ru.timer.app.domain.model.ProgramItem
import ru.timer.app.domain.model.WorkoutProgram

class NameMatcherTest {

    private val matcher = NameMatcher()

    private var nextId = 1L

    private fun program(id: Long, name: String) = WorkoutProgram(
        id = id,
        name = name,
        prepareSec = 3,
        workSec = 30,
        restSec = 10,
        items = List(3) { index ->
            ProgramItem(
                position = index + 1,
                exercise = Exercise(id = nextId++, externalId = "e$id-$index", name = "Упражнение"),
            )
        },
    )

    @Test
    fun `exact match ignores case and yo`() {
        val target = program(1, "Ёлочная зарядка")
        val result = matcher.match("елочная зарядка", listOf(target))
        assertEquals(NameMatchResult.Match(target), result)
    }

    @Test
    fun `typo within two characters matches`() {
        val target = program(1, "Утренняя зарядка")
        val result = matcher.match("утрения зарядка", listOf(target))
        assertTrue(result is NameMatchResult.Match)
        assertEquals(target, (result as NameMatchResult.Match).program)
    }

    @Test
    fun `unrelated name is not found`() {
        val result = matcher.match(
            "вечерняя тренировка",
            listOf(program(1, "Утренняя зарядка")),
        )
        assertEquals(NameMatchResult.NotFound, result)
    }

    @Test
    fun `equal candidates require clarification`() {
        val programs = listOf(
            program(1, "Тест 1"),
            program(2, "Тест 2"),
        )
        val result = matcher.match("тест", programs)
        assertTrue(result is NameMatchResult.Ambiguous)
        assertEquals(2, (result as NameMatchResult.Ambiguous).candidates.size)
    }

    @Test
    fun `exact match wins over fuzzy`() {
        val exact = program(1, "Зарядка")
        val other = program(2, "Зарядка 2")
        val result = matcher.match("зарядка", listOf(other, exact))
        assertEquals(NameMatchResult.Match(exact), result)
    }

    @Test
    fun `preset names with digits are matched literally`() {
        val target = program(1, "30/10 × 3")
        val result = matcher.match("30 10 3", listOf(target))
        assertTrue(result is NameMatchResult.Match)
    }

    @Test
    fun `number words match numeric preset names`() {
        val target = program(1, "30/10 × 3")
        val result = matcher.match("тридцать десять три", listOf(target))
        assertTrue(result is NameMatchResult.Match)
        assertEquals(target, (result as NameMatchResult.Match).program)
    }

    @Test
    fun `compound number words match`() {
        val target = program(1, "45/15 × 5")
        val result = matcher.match("сорок пять пятнадцать пять", listOf(target))
        assertTrue(result is NameMatchResult.Match)
    }
}
