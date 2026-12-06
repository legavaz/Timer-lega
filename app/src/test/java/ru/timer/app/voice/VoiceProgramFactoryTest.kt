package ru.timer.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.timer.app.domain.model.ProgramValidationError

class VoiceProgramFactoryTest {

    private fun create(name: String = "вечерняя", work: Int = 40, rest: Int = 20, rounds: Int = 5) =
        VoiceCommand.CreateProgram(name = name, workSec = work, restSec = rest, rounds = rounds)

    @Test
    fun `builds program and capitalizes name`() {
        val result = VoiceProgramFactory.build(create())

        assertTrue(result is VoiceProgramFactory.Result.Ready)
        val program = (result as VoiceProgramFactory.Result.Ready).program
        assertEquals("Вечерняя", program.name)
        assertEquals(40, program.workSec)
        assertEquals(20, program.restSec)
        assertEquals(5, program.items.size)
        assertEquals(3, program.prepareSec)
    }

    @Test
    fun `name with digits is rejected with constructor recommendation`() {
        val result = VoiceProgramFactory.build(create(name = "программа 30 10 3"))

        assertEquals(VoiceProgramFactory.Result.NameContainsDigits, result)
    }

    @Test
    fun `invalid name is rejected`() {
        val result = VoiceProgramFactory.build(create(name = "а".repeat(41)))

        assertEquals(
            VoiceProgramFactory.Result.Invalid(ProgramValidationError.NameTooLong),
            result,
        )
    }

    @Test
    fun `invalid ranges are rejected`() {
        assertEquals(
            VoiceProgramFactory.Result.Invalid(ProgramValidationError.WorkOutOfRange),
            VoiceProgramFactory.build(create(work = 0)),
        )
        assertEquals(
            VoiceProgramFactory.Result.Invalid(ProgramValidationError.RestOutOfRange),
            VoiceProgramFactory.build(create(rest = 3601)),
        )
        assertEquals(
            VoiceProgramFactory.Result.Invalid(ProgramValidationError.RoundsOutOfRange),
            VoiceProgramFactory.build(create(rounds = 0)),
        )
    }

    @Test
    fun `parser and factory produce a ready program end to end`() {
        val parsed = CommandParser().parse(
            "Таймер, создай программу Вечерняя 40 работа 20 отдых 5 повторов",
        )
        assertTrue(parsed is ParseResult.Command)
        val command = (parsed as ParseResult.Command).command
        assertTrue(command is VoiceCommand.CreateProgram)

        val result = VoiceProgramFactory.build(command as VoiceCommand.CreateProgram)
        assertTrue(result is VoiceProgramFactory.Result.Ready)
        val program = (result as VoiceProgramFactory.Result.Ready).program
        assertEquals("Вечерняя", program.name)
        assertEquals(40, program.workSec)
        assertEquals(20, program.restSec)
        assertEquals(5, program.items.size)
    }
}
