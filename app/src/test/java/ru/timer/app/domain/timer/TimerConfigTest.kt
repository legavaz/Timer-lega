package ru.timer.app.domain.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TimerConfigTest {

    @Test
    fun `quick config is a single work round without prepare`() {
        val config = TimerConfig.quick(30)
        config.validate()

        assertEquals(30, config.workSec)
        assertEquals(1, config.rounds)
        assertEquals(0, config.prepareSec)
        assertEquals(0, config.restSec)
        assertEquals(true, config.isQuickTimer)
    }

    @Test
    fun `quick timer bounds are enforced`() {
        assertThrows(IllegalArgumentException::class.java) { TimerConfig.quick(0) }
        assertThrows(IllegalArgumentException::class.java) { TimerConfig.quick(3601) }
    }

    @Test
    fun `program bounds are enforced`() {
        assertThrows(IllegalArgumentException::class.java) {
            TimerConfig(workSec = 0).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimerConfig(workSec = 3601).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimerConfig(workSec = 30, restSec = 3601).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimerConfig(workSec = 30, rounds = 0).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimerConfig(workSec = 30, rounds = 101).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimerConfig(workSec = 30, prepareSec = 31).validate()
        }
    }

    @Test
    fun `valid program passes validation`() {
        TimerConfig(
            name = "Утренняя зарядка",
            prepareSec = 3,
            workSec = 40,
            restSec = 20,
            rounds = 5,
        ).validate()
    }
}
