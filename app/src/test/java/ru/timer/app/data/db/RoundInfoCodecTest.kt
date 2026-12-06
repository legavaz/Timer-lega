package ru.timer.app.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.timer.app.domain.model.RoundInfo

class RoundInfoCodecTest {

    @Test
    fun `round trip keeps title description and tags`() {
        val items = listOf(
            RoundInfo(
                round = 1,
                title = "Приседания",
                description = "Спина прямая, колени по направлению стоп.",
                tags = listOf("Ноги", "Сила", "дома"),
            ),
            RoundInfo(round = 2),
        )

        val decoded = RoundInfoCodec.decode(RoundInfoCodec.encode(items))

        assertEquals(1, decoded.size)
        assertEquals("Приседания", decoded.first().title)
        assertEquals("Спина прямая, колени по направлению стоп.", decoded.first().description)
        assertEquals(listOf("Ноги", "Сила", "дома"), decoded.first().tags)
    }

    @Test
    fun `decode ignores broken and empty payloads`() {
        assertTrue(RoundInfoCodec.decode(null).isEmpty())
        assertTrue(RoundInfoCodec.decode("").isEmpty())
        assertTrue(RoundInfoCodec.decode("not json").isEmpty())
        assertTrue(RoundInfoCodec.decode("""[{"round":0,"title":"x"}]""").isEmpty())
        assertTrue(RoundInfoCodec.decode("""[{"round":1}]""").isEmpty())
    }
}
