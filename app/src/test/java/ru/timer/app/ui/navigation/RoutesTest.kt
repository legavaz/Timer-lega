package ru.timer.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {

    @Test
    fun `top level routes are unique`() {
        val topLevel = listOf(Routes.TIMER, Routes.LIBRARY, Routes.SETTINGS)
        assertEquals(topLevel.size, topLevel.toSet().size)
    }

    @Test
    fun `all routes are unique and not blank`() {
        val all = listOf(
            Routes.TIMER,
            Routes.LIBRARY,
            Routes.SETTINGS,
            Routes.ONBOARDING,
            Routes.WAKE_WORD,
            Routes.EDITOR,
        )
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { it.isNotBlank() })
    }

    @Test
    fun `editor route builds without program id`() {
        assertEquals("editor", Routes.editor())
    }

    @Test
    fun `editor route builds with program id`() {
        assertEquals("editor?programId=42", Routes.editor(42L))
    }

    @Test
    fun `editor route pattern declares program id argument`() {
        assertTrue(Routes.EDITOR.contains("{${Routes.PROGRAM_ID_ARG}}"))
    }
}
