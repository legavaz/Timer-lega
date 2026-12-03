package ru.timer.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.timer.app.audio.TtsStatus
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.domain.settings.AppSettings
import ru.timer.app.timer.WorkoutController

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    controller: WorkoutController,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = AppSettings(),
    )

    val ttsStatus: StateFlow<TtsStatus> = controller.ttsStatus

    fun setTtsEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.setTtsEnabled(value) }
    }

    fun setSoundEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundEnabled(value) }
    }

    fun setVibrationEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.setVibrationEnabled(value) }
    }

    fun setKeepScreenOn(value: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(value) }
    }

    fun setListeningAutoOffMinutes(value: Int) {
        if (value !in ALLOWED_AUTO_OFF_MINUTES) return
        viewModelScope.launch { settingsRepository.setListeningAutoOffMinutes(value) }
    }

    fun setQuickTimer(index: Int, seconds: Int) {
        viewModelScope.launch { settingsRepository.setQuickTimer(index, seconds) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        val ALLOWED_AUTO_OFF_MINUTES = setOf(0, 15, 30, 60)
    }
}
