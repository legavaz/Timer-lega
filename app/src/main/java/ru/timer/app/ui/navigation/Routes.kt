package ru.timer.app.ui.navigation

/**
 * Маршруты навигации. Держим их в одном месте, чтобы тесты могли
 * проверять уникальность и корректность построения путей.
 */
object Routes {
    const val TIMER = "timer"
    const val EXERCISES = "exercises"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val ONBOARDING = "onboarding"
    const val WAKE_WORD = "wakeword"

    const val PROGRAM_ID_ARG = "programId"
    const val EXERCISE_ID_ARG = "exerciseId"
    const val EDITOR = "editor?$PROGRAM_ID_ARG={$PROGRAM_ID_ARG}"
    const val EXERCISE_EDITOR = "exercise-editor?$EXERCISE_ID_ARG={$EXERCISE_ID_ARG}"

    fun editor(programId: Long? = null): String =
        if (programId == null) "editor" else "editor?$PROGRAM_ID_ARG=$programId"

    fun exerciseEditor(exerciseId: Long? = null): String =
        if (exerciseId == null) "exercise-editor" else "exercise-editor?$EXERCISE_ID_ARG=$exerciseId"
}
