package ru.timer.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import ru.timer.app.AppContainer
import ru.timer.app.ui.editor.EditorViewModel
import ru.timer.app.ui.library.LibraryViewModel
import ru.timer.app.ui.settings.SettingsViewModel
import ru.timer.app.ui.timer.TimerViewModel

class AppViewModelFactory(
    private val container: AppContainer,
    private val editorProgramId: Long = -1L,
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
                controller = container.workoutController,
                settingsRepository = container.settingsRepository,
                packageManager = container.programPackageManager,
                mediaOptimizer = container.mediaOptimizer,
            )

            modelClass.isAssignableFrom(EditorViewModel::class.java) -> EditorViewModel(
                programId = editorProgramId,
                repository = container.programRepository,
                mediaStorage = container.mediaStorage,
                mediaOptimizer = container.mediaOptimizer,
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
