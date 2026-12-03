package ru.timer.app.voice

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.StateFlow
import ru.timer.app.service.WorkoutService

/** Запуск/остановка прослушивания из UI (сервис стартует только из видимого экрана). */
class VoiceControlManager(
    context: Context,
    private val voiceStateHolder: VoiceStateHolder,
    private val voiceLevelHolder: VoiceLevelHolder,
) {

    private val appContext = context.applicationContext

    val state: StateFlow<VoiceState> = voiceStateHolder.state
    val level: StateFlow<Float> = voiceLevelHolder.level

    fun startListening() {
        try {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, WorkoutService::class.java)
                    .setAction(WorkoutService.ACTION_START_LISTENING),
            )
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to start listening", exception)
            voiceStateHolder.update { it.copy(error = VoiceError.AudioInitFailed) }
        }
    }

    fun stopListening() {
        try {
            appContext.startService(
                Intent(appContext, WorkoutService::class.java)
                    .setAction(WorkoutService.ACTION_STOP_LISTENING),
            )
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to stop listening", exception)
        }
    }

    private companion object {
        const val TAG = "TimerVoiceControl"
    }
}
