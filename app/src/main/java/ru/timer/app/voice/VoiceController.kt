package ru.timer.app.voice

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import ru.timer.app.R
import ru.timer.app.audio.SfxPlayer
import ru.timer.app.audio.TtsController
import ru.timer.app.audio.VibratorController
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.timer.WorkoutController

/**
 * Владелец Vosk-движка в foreground-сервисе. Загружает модель, слушает
 * микрофон, парсит команды и передаёт их роутеру.
 */
class VoiceController(
    private val context: Context,
    private val controller: WorkoutController,
    programs: ProgramRepository,
    private val exercises: ExerciseRepository,
    settings: SettingsRepository,
    private val tts: TtsController,
    private val sfx: SfxPlayer,
    private val vibration: VibratorController,
    private val voiceState: VoiceStateHolder,
    private val voiceLevel: VoiceLevelHolder,
    private val onCommandDetected: () -> Unit,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = VoskEngine(context)
    private val parser = CommandParser()
    private val router = CommandRouter(
        context = context,
        controller = controller,
        programs = programs,
        exercises = exercises,
        settings = settings,
        tts = tts,
        sfx = sfx,
        vibration = vibration,
    )

    @Volatile
    private var wantListening = false

    init {
        // Во время речи TTS распознавание приостановлено + защитная пауза 400 мс.
        scope.launch {
            tts.isSpeaking.collectLatest { speaking ->
                Log.d(TAG, "TTS speaking=$speaking")
                if (speaking) {
                    engine.pauseRecognition()
                } else {
                    delay(TTS_GUARD_MS)
                    engine.resumeRecognition()
                }
            }
        }
        scope.launch {
            settings.settings.collectLatest { current ->
                parser.setWakeWord(current.wakeWord)
            }
        }
    }

    fun start() {
        if (wantListening) return
        wantListening = true
        voiceState.update {
            it.copy(isListening = false, isModelLoading = true, error = null)
        }

        engine.loadModel(
            onReady = {
                if (!wantListening) return@loadModel
                scope.launch {
                    startAudio()
                }
            },
            onError = {
                if (!wantListening) return@loadModel
                wantListening = false
                scope.launch {
                    voiceState.update {
                        VoiceState(error = VoiceError.ModelLoadFailed)
                    }
                }
            },
        )
    }

    private fun startAudio() {
        engine.startRecognition(
            onResult = ::handleResult,
            onError = {
                wantListening = false
                voiceLevel.reset()
                scope.launch {
                    voiceState.update {
                        VoiceState(error = VoiceError.AudioInitFailed)
                    }
                }
            },
            onLevel = { level -> voiceLevel.update(level) },
        )
        // Одно атомарное обновление: сервис не должен увидеть промежуточное
        // состояние «не загружаюсь и ещё не слушаю» и остановить себя.
        voiceState.update {
            it.copy(isListening = true, isModelLoading = false, error = null)
        }
        Log.i(TAG, "Listening started, ready for commands")
        if (controller.signals.soundEnabled) sfx.playStart()
        if (controller.signals.vibrationEnabled) vibration.shortPulse()
    }

    fun stop() {
        wantListening = false
        engine.stop()
        voiceLevel.reset()
        val heard = voiceState.state.value.lastHeard
        voiceState.update { VoiceState(lastHeard = heard) }
    }

    fun release() {
        wantListening = false
        engine.release()
        voiceLevel.reset()
        voiceState.reset()
        scope.cancel()
    }

    private fun handleResult(result: RecognitionResult) {
        if (!wantListening) return

        val parsed = parser.parse(result.text)
        if (result.text.isNotBlank()) {
            voiceState.update { it.copy(lastHeard = result.text) }
        }
        if (parsed is ParseResult.NoPrefix) {
            Log.d(TAG, "no prefix, ignored: '${result.text}'")
            return
        }

        val confidence = commandConfidence(result)
        Log.d(
            TAG,
            "recognized='${result.text}' confidence=$confidence " +
                "words=${result.words.joinToString { "${it.word}:${it.confidence}" }}",
        )
        scope.launch {
            onCommandDetected()
            if (tts.isSpeaking.value) return@launch

            if (parsed is ParseResult.NotUnderstood || confidence < MIN_CONFIDENCE) {
                Log.d(TAG, "command rejected: parsed=$parsed confidence=$confidence")
                feedbackNotHeard()
                return@launch
            }
            router.route((parsed as ParseResult.Command).command)
        }
    }

    private fun commandConfidence(result: RecognitionResult): Double {
        val words = result.words
        if (words.isEmpty()) return 1.0
        val skip = parser.wakeWordTokenCount.coerceAtMost(words.size)
        val commandWords = words.drop(skip)
        return if (commandWords.isEmpty()) 1.0 else commandWords.map { it.confidence }.average()
    }

    private fun feedbackNotHeard() {
        if (controller.signals.soundEnabled) sfx.playError()
        if (controller.signals.vibrationEnabled) vibration.errorPulse()
        if (controller.signals.ttsEnabled) {
            tts.speak(context.getString(R.string.tts_not_heard), flush = true)
        }
    }

    private companion object {
        const val TAG = "TimerVoice"
        const val TTS_GUARD_MS = 400L
        const val MIN_CONFIDENCE = 0.75
    }
}
