package ru.timer.app.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Нормализованный уровень микрофона 0..1 для визуальной волны. */
class VoiceLevelHolder {

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    fun update(value: Float) {
        _level.value = value.coerceIn(0f, 1f)
    }

    fun reset() {
        _level.value = 0f
    }
}
