package ru.timer.app.domain.settings

/** ASR-модель: встроенная small или загруженная полная. */
enum class AsrModel {
    Small,
    Full,
}

/** Пользовательские настройки приложения (DataStore Preferences). */
data class AppSettings(
    val ttsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val listeningAutoOffMinutes: Int = 0,
    val selectedProgramId: Long? = null,
    val lastQuickTimerSec: Int = 30,
    val activeModel: AsrModel = AsrModel.Small,
    val fullModelDownloaded: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val quickTimersSec: List<Int> = listOf(30, 60, 300, 600),
    val wakeWord: String = WakeWordPresets.TIMER,
    val wakeWordChosen: Boolean = false,
    val videoSoundEnabled: Boolean = false,
) {
    fun toSignalSettings(): SignalSettings = SignalSettings(
        ttsEnabled = ttsEnabled,
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
    )
}
