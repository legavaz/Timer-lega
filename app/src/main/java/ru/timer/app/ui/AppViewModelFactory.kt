package ru.timer.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import ru.timer.app.AppContainer
import ru.timer.app.ui.editor.EditorViewModel
import ru.timer.app.ui.exercise.ExerciseEditorViewModel
import ru.timer.app.ui.exercise.ExerciseListViewModel
import ru.timer.app.ui.library.LibraryViewModel
import ru.timer.app.ui.settings.SettingsViewModel
import ru.timer.app.ui.timer.TimerViewModel

class AppViewModelFactory(
    private val container: AppContainer,
    private val editorProgramId: Long = -1L,
    private val exerciseId: Long = -1L,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val viewModel: ViewModel = when {
            modelClass.isAssignableFrom(TimerViewModel::class.java) -> TimerViewModel(
                controller = container.workoutController,
                settingsRepository = container.settingsRepository,
                programRepository = container.programRepository,
                voiceControl = container.voiceControl,
            )

            modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(
                repository = container.programRepository,
                exerciseRepository = container.exerciseRepository,
                controller = container.workoutController,
                settingsRepository = container.settingsRepository,
                packageManager = container.programPackageManager,
            )

            modelClass.isAssignableFrom(EditorViewModel::class.java) -> EditorViewModel(
                programId = editorProgramId,
                repository = container.programRepository,
                exerciseRepository = container.exerciseRepository,
            )

            modelClass.isAssignableFrom(ExerciseListViewModel::class.java) -> ExerciseListViewModel(
                repository = container.exerciseRepository,
            )

            modelClass.isAssignableFrom(ExerciseEditorViewModel::class.java) -> ExerciseEditorViewModel(
                exerciseId = exerciseId,
                repository = container.exerciseRepository,
                mediaStorage = container.mediaStorage,
            )

            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                settingsRepository = container.settingsRepository,
                controller = container.workoutController,
                voiceControl = container.voiceControl,
            )

            else -> error("Unknown ViewModel class: ${modelClass.name}")
        }
        return viewModel as T
    }
}
