package ru.timer.app.timer

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.timer.app.R
import ru.timer.app.audio.SfxPlayer
import ru.timer.app.audio.TtsController
import ru.timer.app.audio.TtsStatus
import ru.timer.app.audio.VibratorController
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.domain.model.RoundInfo
import ru.timer.app.domain.model.RoundMedia
import ru.timer.app.domain.model.WorkoutProgram
import ru.timer.app.domain.settings.SignalSettings
import ru.timer.app.domain.timer.TimerConfig
import ru.timer.app.domain.timer.TimerEngine
import ru.timer.app.domain.timer.TimerEvent
import ru.timer.app.domain.timer.TimerPhase
import ru.timer.app.domain.timer.TimerState
import ru.timer.app.service.WorkoutService

/** Содержимое раунда, скопированное кнопкой «+ раунд» на время тренировки. */
data class RuntimeRound(
    val media: RoundMedia?,
    val info: RoundInfo?,
)

/**
 * Application-scoped контроллер: владеет движком, гоняет тик 250 мс,
 * связывает состояние с озвучкой/сигналами и запускает foreground-сервис.
 */
class WorkoutController(
    private val context: Context,
    private val engine: TimerEngine,
    private val tts: TtsController,
    private val sfx: SfxPlayer,
    private val vibration: VibratorController,
    settingsRepository: SettingsRepository,
) {

    val state: StateFlow<TimerState> = engine.state
    val ttsStatus: StateFlow<TtsStatus> = tts.status
    val ttsSpeaking: StateFlow<Boolean> = tts.isSpeaking

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    var signals: SignalSettings = SignalSettings()

    private var countdownKey: Pair<TimerPhase, Int>? = null
    private var lastCountdownNumber = 0

    private var currentProgram: WorkoutProgram? = null
    private val _runtimeRounds = MutableStateFlow<Map<Int, RuntimeRound>>(emptyMap())
    val runtimeRounds: StateFlow<Map<Int, RuntimeRound>> = _runtimeRounds.asStateFlow()

    init {
        scope.launch {
            settingsRepository.settings.collect { settings ->
                signals = settings.toSignalSettings()
                Log.d(
                    TAG,
                    "settings tts=${settings.ttsEnabled} sound=${settings.soundEnabled} " +
                        "vibration=${settings.vibrationEnabled}",
                )
            }
        }

        scope.launch {
            engine.events.collect { event -> onTimerEvent(event) }
        }

        scope.launch {
            engine.state
                .map { it.isRunning && !it.isPaused }
                .distinctUntilChanged()
                .collectLatest { shouldTick ->
                    if (shouldTick) {
                        while (isActive) {
                            delay(ENGINE_TICK_MS)
                            engine.tick()
                        }
                    }
                }
        }

        scope.launch {
            engine.state.collect { onStateChanged(it) }
        }
    }

    fun startQuickTimer(seconds: Int) {
        currentProgram = null
        _runtimeRounds.value = emptyMap()
        engine.startQuickTimer(seconds)
        ensureService()
    }

    fun startProgram(program: WorkoutProgram) {
        currentProgram = program
        _runtimeRounds.value = emptyMap()
        engine.startProgram(program.toTimerConfig())
        ensureService()
    }

    /** Ад-хок интервалы из голосовой команды — без программы и медиа. */
    fun startProgram(config: TimerConfig) {
        currentProgram = null
        _runtimeRounds.value = emptyMap()
        engine.startProgram(config)
        ensureService()
    }

    fun togglePause() {
        val current = state.value
        if (!current.isRunning) return
        if (current.isPaused) {
            engine.resume()
        } else {
            engine.pause()
        }
    }

    fun pause() {
        if (state.value.isRunning && !state.value.isPaused) engine.pause()
    }

    fun resume() {
        if (state.value.isPaused) engine.resume()
    }

    fun skip() {
        engine.skip()
    }

    fun stop() {
        currentProgram = null
        _runtimeRounds.value = emptyMap()
        engine.stop()
    }

    fun addSeconds(seconds: Int) {
        engine.addSeconds(seconds)
    }

    fun addRound() {
        val state = this.state.value
        val program = currentProgram
        if (
            program != null &&
            state.isRunning &&
            state.phase != TimerPhase.Finished &&
            state.totalRounds < MAX_ROUNDS
        ) {
            val newRound = state.totalRounds + 1
            val sourceRound = state.round.coerceAtLeast(1)
            val runtime = _runtimeRounds.value[sourceRound]
            val media = program.mediaForRound(sourceRound) ?: runtime?.media
            val info = program.infoForRound(sourceRound) ?: runtime?.info
            if (media != null || info != null) {
                _runtimeRounds.value = _runtimeRounds.value +
                    (newRound to RuntimeRound(media = media, info = info))
            }
        }
        engine.addRound()
    }

    fun updateSignals(signals: SignalSettings) {
        this.signals = signals
    }

    private fun ensureService() {
        try {
            val intent = Intent(context, WorkoutService::class.java)
                .setAction(WorkoutService.ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to start WorkoutService", exception)
        }
    }

    private fun onTimerEvent(event: TimerEvent) {
        when (event) {
            is TimerEvent.PhaseStarted -> {
                if (signals.soundEnabled) sfx.playStart()
                if (signals.vibrationEnabled) vibration.shortPulse()
                if (signals.ttsEnabled) announcePhase(event)
            }

            is TimerEvent.PhaseFinished -> Unit

            is TimerEvent.Paused -> {
                if (signals.soundEnabled) sfx.playStart()
                if (signals.ttsEnabled) tts.speak(context.getString(R.string.tts_pause))
            }

            is TimerEvent.Resumed -> {
                if (signals.soundEnabled) sfx.playStart()
                if (signals.ttsEnabled) tts.speak(context.getString(R.string.tts_resume))
            }

            is TimerEvent.SecondsAdded -> {
                if (signals.soundEnabled) sfx.playStart()
            }

            is TimerEvent.RoundAdded -> {
                if (signals.soundEnabled) sfx.playStart()
            }

            is TimerEvent.Finished -> {
                if (signals.soundEnabled) sfx.playFinish()
                if (signals.vibrationEnabled) vibration.finishPattern()
                if (signals.ttsEnabled) {
                    tts.speak(
                        context.getString(
                            if (state.value.isQuickTimer) R.string.tts_time_up
                            else R.string.tts_finished,
                        ),
                    )
                }
            }

            is TimerEvent.Stopped -> {
                tts.stop()
                countdownKey = null
                lastCountdownNumber = 0
            }
        }
    }

    private fun announcePhase(event: TimerEvent.PhaseStarted) {
        when (event.phase) {
            TimerPhase.Prepare -> tts.speak(context.getString(R.string.tts_prepare))
            TimerPhase.Work -> {
                if (state.value.isQuickTimer) return
                if (event.totalRounds > 1) {
                    tts.speak(
                        context.getString(
                            R.string.tts_round,
                            event.round,
                            event.totalRounds,
                        ),
                    )
                }
                tts.speak(context.getString(R.string.tts_work))
            }

            TimerPhase.Rest -> tts.speak(context.getString(R.string.tts_rest))
            TimerPhase.Idle, TimerPhase.Finished -> Unit
        }
    }

    /**
     * Отсчёт 3-2-1 в последние 3 секунды фазы. Если фаза короче 4 секунд,
     * отсчёт не выполняется.
     */
    private fun onStateChanged(current: TimerState) {
        if (!current.isActive || current.isPaused) {
            countdownKey = null
            lastCountdownNumber = 0
            return
        }

        val key = current.phase to current.round
        if (key != countdownKey) {
            countdownKey = key
            lastCountdownNumber = 0
        }

        if (current.phaseDurationMs < MIN_COUNTDOWN_PHASE_MS) return
        if (!signals.ttsEnabled) return

        val seconds = current.remainingSeconds
        if (seconds in 1..3 && seconds != lastCountdownNumber) {
            lastCountdownNumber = seconds
            tts.speak(context.getString(R.string.tts_countdown, seconds))
        }
    }

    private companion object {
        const val TAG = "TimerController"
        const val ENGINE_TICK_MS = 250L
        const val MIN_COUNTDOWN_PHASE_MS = 4_000L
        const val MAX_ROUNDS = TimerEngine.MAX_ROUNDS
    }
}
