package ru.timer.app.domain.timer

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {

    @Test
    fun `formats zero`() {
        assertEquals("00:00", formatMmSs(0))
    }

    @Test
    fun `formats seconds with leading zero`() {
        assertEquals("00:05", formatMmSs(5))
    }

    @Test
    fun `formats minutes and seconds`() {
        assertEquals("01:05", formatMmSs(65))
    }

    @Test
    fun `formats one hour as sixty minutes`() {
        assertEquals("60:00", formatMmSs(3600))
    }

    @Test
    fun `clamps negative values`() {
        assertEquals("00:00", formatMmSs(-1))
    }
}
