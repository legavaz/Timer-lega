package ru.timer.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoundMediaTest {

    @Test
    fun `slideshow index advances by interval and wraps`() {
        val media = RoundMedia(
            round = 1,
            type = RoundMediaType.Images,
            intervalSec = 10,
            files = listOf("a.jpg", "b.jpg", "c.jpg"),
        )

        assertEquals(0, media.imageIndexAt(0))
        assertEquals(0, media.imageIndexAt(9))
        assertEquals(1, media.imageIndexAt(10))
        assertEquals(2, media.imageIndexAt(25))
        assertEquals(0, media.imageIndexAt(30))
    }

    @Test
    fun `mediaForRound ignores empty and other rounds`() {
        val program = WorkoutProgram(
            name = "Test",
            workSec = 30,
            restSec = 10,
            rounds = 3,
            mediaByRound = listOf(
                RoundMedia(1, files = listOf("a.jpg")),
                RoundMedia(2, files = emptyList()),
                RoundMedia(3, type = RoundMediaType.Video, files = listOf("v.mp4")),
            ),
        )

        assertEquals("a.jpg", program.mediaForRound(1)?.files?.first())
        assertNull(program.mediaForRound(2))
        assertEquals(RoundMediaType.Video, program.mediaForRound(3)?.type)
        assertEquals(2, program.mediaFileCount)
    }
}
