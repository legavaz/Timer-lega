package ru.timer.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    private val parser = CommandParser()

    private fun command(raw: String): VoiceCommand =
        (parser.parse(raw) as ParseResult.Command).command

    @Test
    fun `command without timer prefix is ignored`() {
        assertEquals(ParseResult.NoPrefix, parser.parse("30 секунд"))
        assertEquals(ParseResult.NoPrefix, parser.parse("пауза"))
        assertEquals(ParseResult.NoPrefix, parser.parse(""))
    }

    @Test
    fun `fuzzy first word timer is accepted`() {
        assertEquals(
            VoiceCommand.StartQuickTimer(30),
            command("тайме 30 секунд"),
        )
    }

    @Test
    fun `custom wake word replaces timer`() {
        val custom = CommandParser("Алиса")
        assertEquals(
            VoiceCommand.StartQuickTimer(30),
            (custom.parse("Алиса, 30 секунд") as ParseResult.Command).command,
        )
        assertEquals(ParseResult.NoPrefix, custom.parse("Таймер, 30 секунд"))
    }

    @Test
    fun `multi word wake phrase is supported`() {
        val custom = CommandParser("Маркер, таймер")
        assertEquals(2, custom.wakeWordTokenCount)
        assertEquals(
            VoiceCommand.Pause,
            (custom.parse("Маркер, таймер, пауза") as ParseResult.Command).command,
        )
        assertEquals(ParseResult.NoPrefix, custom.parse("Таймер, пауза"))
    }

    @Test
    fun `quick timer with digits and seconds`() {
        assertEquals(VoiceCommand.StartQuickTimer(30), command("Таймер, 30 секунд"))
    }

    @Test
    fun `quick timer in minutes`() {
        assertEquals(VoiceCommand.StartQuickTimer(300), command("Таймер, 5 минут"))
    }

    @Test
    fun `quick timer special forms`() {
        assertEquals(VoiceCommand.StartQuickTimer(30), command("Таймер, полминуты"))
        assertEquals(VoiceCommand.StartQuickTimer(30), command("Таймер, пол минуты"))
        assertEquals(VoiceCommand.StartQuickTimer(90), command("Таймер, полторы минуты"))
        assertEquals(VoiceCommand.StartQuickTimer(60), command("Таймер, минуту"))
        assertEquals(VoiceCommand.StartQuickTimer(60), command("Таймер, одна минута"))
    }

    @Test
    fun `quick timer number words`() {
        assertEquals(VoiceCommand.StartQuickTimer(30), command("Таймер, тридцать секунд"))
        assertEquals(VoiceCommand.StartQuickTimer(120), command("Таймер, две минуты"))
        assertEquals(VoiceCommand.StartQuickTimer(25), command("Таймер, двадцать пять секунд"))
    }

    @Test
    fun `bare number means seconds`() {
        assertEquals(VoiceCommand.StartQuickTimer(30), command("Таймер, 30"))
    }

    @Test
    fun `interval program is parsed`() {
        assertEquals(
            VoiceCommand.StartIntervals(
                prepareSec = 3,
                workSec = 30,
                restSec = 10,
                rounds = 3,
            ),
            command("Таймер, 30 работа, 10 отдых, 3 повтора"),
        )
    }

    @Test
    fun `interval program with units and round word`() {
        assertEquals(
            VoiceCommand.StartIntervals(3, 30, 10, 3),
            command("Таймер, 30 секунд работа 10 секунд отдых 3 раунда"),
        )
    }

    @Test
    fun `interval program without rest`() {
        assertEquals(
            VoiceCommand.StartIntervals(3, 30, 0, 3),
            command("Таймер, 30 работа 3 повтора"),
        )
    }

    @Test
    fun `control commands`() {
        assertEquals(VoiceCommand.Pause, command("Таймер, пауза"))
        assertEquals(VoiceCommand.Resume, command("Таймер, продолжай"))
        assertEquals(VoiceCommand.Stop, command("Таймер, стоп"))
        assertEquals(VoiceCommand.Skip, command("Таймер, пропусти"))
    }

    @Test
    fun `control commands tolerate one typo`() {
        assertEquals(VoiceCommand.Pause, command("Таймер, паузы"))
        assertEquals(VoiceCommand.Resume, command("Таймер, продолжал"))
        assertEquals(VoiceCommand.Skip, command("Таймер, пропустил"))
    }

    @Test
    fun `add seconds and add round`() {
        assertEquals(VoiceCommand.AddSeconds(15), command("Таймер, добавь 15 секунд"))
        assertEquals(VoiceCommand.AddSeconds(60), command("Таймер, добавь минуту"))
        assertEquals(VoiceCommand.AddRound, command("Таймер, ещё раунд"))
        assertEquals(VoiceCommand.AddRound, command("Таймер, добавь раунд"))
        assertEquals(VoiceCommand.AddRound, command("Таймер, добавь 1 раунд"))
        assertEquals(VoiceCommand.AddRound, command("Таймер, повтори"))
        assertEquals(VoiceCommand.AddRound, command("Таймер, повторить"))
    }

    @Test
    fun `start command`() {
        assertEquals(VoiceCommand.Start, command("Таймер, старт"))
    }

    @Test
    fun `start program by name`() {
        assertEquals(
            VoiceCommand.StartProgram("утренняя зарядка"),
            command("Таймер, запусти Утренняя зарядка"),
        )
        assertEquals(
            VoiceCommand.StartProgram("30 10 3"),
            command("Таймер, запусти программу 30/10 × 3"),
        )
    }

    @Test
    fun `launch with duration is a quick timer`() {
        assertEquals(VoiceCommand.StartQuickTimer(300), command("Таймер, запусти 5 минут"))
    }

    @Test
    fun `start with duration is a quick timer`() {
        assertEquals(VoiceCommand.StartQuickTimer(30), command("Таймер, старт тридцать секунд"))
        assertEquals(VoiceCommand.StartQuickTimer(300), command("Таймер, начни 5 минут"))
        assertEquals(VoiceCommand.Start, command("Таймер, старт"))
    }

    @Test
    fun `create program by voice`() {
        assertEquals(
            VoiceCommand.CreateProgram(
                name = "вечерняя",
                workSec = 40,
                restSec = 20,
                rounds = 5,
            ),
            command("Таймер, создай программу Вечерняя 40 работа 20 отдых 5 повторов"),
        )
        assertEquals(
            VoiceCommand.CreateProgram(
                name = "утренняя зарядка",
                workSec = 30,
                restSec = 10,
                rounds = 3,
            ),
            command("Таймер, создай программу Утренняя зарядка 30 работа 10 отдых 3 повтора"),
        )
    }

    @Test
    fun `out of range and unknown commands are not understood`() {
        assertEquals(ParseResult.NotUnderstood, parser.parse("Таймер, 0 секунд"))
        assertEquals(ParseResult.NotUnderstood, parser.parse("Таймер, 61 минута"))
        assertEquals(ParseResult.NotUnderstood, parser.parse("Таймер, непонятная команда"))
        assertEquals(ParseResult.NotUnderstood, parser.parse("Таймер"))
    }

    @Test
    fun `normalization removes punctuation and yo`() {
        val normalized = normalizeText("  ЁЖИК,   Таймер!!!  ")
        assertEquals("ежик таймер", normalized)
    }

    @Test
    fun `levenshtein distance basic cases`() {
        assertEquals(0, levenshtein("таймер", "таймер"))
        assertEquals(1, levenshtein("таймер", "тайме"))
        assertEquals(3, levenshtein("", "abc"))
        assertTrue(similarity("таймер", "таймер") == 1.0)
    }
}
