package ru.timer.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.timer.app.App
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.domain.timer.TimerPhase
import ru.timer.app.timer.WorkoutController
import ru.timer.app.voice.VoiceController
import ru.timer.app.voice.VoiceError
import ru.timer.app.voice.VoiceStateHolder

/**
 * Foreground-сервис тренировки и микрофона: уведомление с управлением,
 * wake lock, владение Vosk-движком. Микрофон запускается только из UI.
 */
class WorkoutService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var controller: WorkoutController
    private lateinit var notifications: Notifications
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var voiceStateHolder: VoiceStateHolder
    private lateinit var voiceController: VoiceController

    private var wakeLock: PowerManager.WakeLock? = null
    private var foregroundStarted = false
    private var autoOffJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val container = (application as App).container
        controller = container.workoutController
        notifications = container.notifications
        settingsRepository = container.settingsRepository
        voiceStateHolder = container.voiceState
        voiceController = VoiceController(
            context = this,
            controller = controller,
            programs = container.programRepository,
            exercises = container.exerciseRepository,
            settings = container.settingsRepository,
            tts = container.ttsController,
            sfx = container.sfxPlayer,
            vibration = container.vibratorController,
            voiceState = voiceStateHolder,
            voiceLevel = container.voiceLevel,
            onCommandDetected = { scheduleAutoOff() },
        )
        notifications.createChannel()

        scope.launch {
            combine(
                controller.state,
                voiceStateHolder.state,
            ) { timer, voice ->
                Snapshot(
                    phase = timer.phase,
                    remainingSeconds = timer.remainingSeconds,
                    isPaused = timer.isPaused,
                    holdWakeLock = (timer.isRunning && !timer.isPaused) ||
                        voice.isListening || voice.isModelLoading,
                    isListening = voice.isListening,
                    isModelLoading = voice.isModelLoading,
                )
            }
                .distinctUntilChanged()
                .collect { snapshot ->
                    if (!foregroundStarted) return@collect
                    if (snapshot.phase == TimerPhase.Idle &&
                        !snapshot.isListening &&
                        !snapshot.isModelLoading
                    ) {
                        stopSelf()
                        return@collect
                    }
                    ensureForeground()
                    updateWakeLock(snapshot.holdWakeLock)
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_LISTENING -> startListening()
            ACTION_STOP_LISTENING -> stopListening()
            ACTION_TOGGLE_MICROPHONE -> {
                // На Android 14+ включать микрофон из уведомления нельзя.
                if (isVoiceActive()) stopListening()
            }

            ACTION_TOGGLE_PAUSE -> controller.togglePause()
            ACTION_SKIP -> controller.skip()
            ACTION_STOP -> controller.stop()
            ACTION_START, null -> Unit
        }

        val timerState = controller.state.value
        val voiceState = voiceStateHolder.state.value
        if (timerState.phase == TimerPhase.Idle &&
            !voiceState.isListening &&
            !voiceState.isModelLoading
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureForeground()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        autoOffJob?.cancel()
        voiceController.release()
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            voiceStateHolder.update { it.copy(error = VoiceError.PermissionDenied) }
            return
        }
        voiceController.start()
        scheduleAutoOff()
    }

    private fun stopListening() {
        autoOffJob?.cancel()
        voiceController.stop()
    }

    private fun isVoiceActive(): Boolean {
        val voice = voiceStateHolder.state.value
        return voice.isListening || voice.isModelLoading
    }

    private fun ensureForeground() {
        val timerState = controller.state.value
        val voiceState = voiceStateHolder.state.value

        var types = 0
        if (timerState.phase != TimerPhase.Idle) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }
        if (voiceState.isListening || voiceState.isModelLoading) {
            // Тип microphone появился в Android 11 (API 30). На Android 10
            // используем mediaPlayback: тип не влияет на доступ к микрофону.
            types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
        }
        if (types == 0) {
            stopSelf()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            (types and ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) != 0 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            types = types and ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE.inv()
        }
        if (types == 0) {
            stopSelf()
            return
        }

        try {
            ServiceCompat.startForeground(
                this,
                Notifications.NOTIFICATION_ID,
                notifications.build(
                    state = timerState,
                    isListening = voiceState.isListening,
                    isModelLoading = voiceState.isModelLoading,
                    microphoneAction = true,
                ),
                types,
            )
            foregroundStarted = true
            updateWakeLock(
                (timerState.isRunning && !timerState.isPaused) ||
                    voiceState.isListening ||
                    voiceState.isModelLoading,
            )
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to start foreground service", exception)
            stopSelf()
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun updateWakeLock(hold: Boolean) {
        if (hold) {
            if (wakeLock == null) {
                val powerManager = getSystemService(PowerManager::class.java)
                wakeLock = powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    WAKE_LOCK_TAG,
                )?.apply { setReferenceCounted(false) }
            }
            val lock = wakeLock ?: return
            if (!lock.isHeld) {
                try {
                    lock.acquire()
                } catch (exception: SecurityException) {
                    Log.e(TAG, "Wake lock permission denied", exception)
                }
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
    }

    /** Автовыключение прослушивания после бездействия (0 — никогда). */
    private fun scheduleAutoOff() {
        autoOffJob?.cancel()
        autoOffJob = scope.launch {
            val minutes = settingsRepository.settings.first().listeningAutoOffMinutes
            if (minutes <= 0) return@launch
            delay(minutes * 60_000L)
            if (!voiceStateHolder.state.value.isListening) return@launch

            voiceController.stop()
            if (controller.state.value.phase == TimerPhase.Idle) stopSelf()
        }
    }

    private data class Snapshot(
        val phase: TimerPhase,
        val remainingSeconds: Int,
        val isPaused: Boolean,
        val holdWakeLock: Boolean,
        val isListening: Boolean,
        val isModelLoading: Boolean,
    )

    companion object {
        const val ACTION_START = "ru.timer.app.action.START"
        const val ACTION_START_LISTENING = "ru.timer.app.action.START_LISTENING"
        const val ACTION_STOP_LISTENING = "ru.timer.app.action.STOP_LISTENING"
        const val ACTION_TOGGLE_PAUSE = "ru.timer.app.action.TOGGLE_PAUSE"
        const val ACTION_SKIP = "ru.timer.app.action.SKIP"
        const val ACTION_STOP = "ru.timer.app.action.STOP"
        const val ACTION_TOGGLE_MICROPHONE = "ru.timer.app.action.TOGGLE_MICROPHONE"

        private const val TAG = "TimerService"
        private const val WAKE_LOCK_TAG = "Timer:Workout"
    }
}
