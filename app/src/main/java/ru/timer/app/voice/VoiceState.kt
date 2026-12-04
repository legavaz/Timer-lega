package ru.timer.app.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class VoiceError {
    ModelLoadFailed,
    AudioInitFailed,
    PermissionDenied,
}

data class VoiceState(
    val isListening: Boolean = false,
    val isModelLoading: Boolean = false,
    val error: VoiceError? = null,
    val lastHeard: String = "",
)

/** Общее состояние микрофона для UI, уведомления и сервиса. */
class VoiceStateHolder {

    private val _state = MutableStateFlow(VoiceState())
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    fun update(transform: (VoiceState) -> VoiceState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = VoiceState()
    }
}
