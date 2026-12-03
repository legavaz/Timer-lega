package ru.timer.app.domain.settings

/** Настройки сигналов, влияющие на озвучку, звук и вибрацию. */
data class SignalSettings(
    val ttsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
)
