package ru.timer.app.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.Locale

enum class TtsStatus {
    Initializing,
    Ready,
    RussianUnavailable,
    Error,
}

/**
 * Очередь русских фраз TTS. Во время речи [isSpeaking] = true —
 * голосовое распознавание на это время ставится на паузу (этап 5).
 */
class TtsController(context: Context) {

    private val _status = MutableStateFlow(TtsStatus.Initializing)
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val pending = ArrayDeque<String>()
    private var utteranceCounter = 0L
    private var lastUtteranceId: String? = null
    private var textToSpeech: TextToSpeech? = null

    private val watchdogHandler = Handler(Looper.getMainLooper())
    private var watchdogDeadline = 0L
    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!_isSpeaking.value) return
            if (SystemClock.uptimeMillis() >= watchdogDeadline) {
                Log.w(TAG, "TTS watchdog fired; forcing isSpeaking=false")
                _isSpeaking.value = false
                lastUtteranceId = null
            } else {
                watchdogHandler.postDelayed(this, WATCHDOG_POLL_MS)
            }
        }
    }

    init {
        textToSpeech = TextToSpeech(context.applicationContext) { initStatus ->
            if (initStatus != TextToSpeech.SUCCESS) {
                Log.e(TAG, "TTS initialization failed: $initStatus")
                _status.value = TtsStatus.Error
                return@TextToSpeech
            }
            configureEngine()
        }
    }

    private fun configureEngine() {
        val engine = textToSpeech ?: return
        val result = engine.setLanguage(RUSSIAN)
        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            Log.w(TAG, "Russian TTS voice is unavailable: $result")
            _status.value = TtsStatus.RussianUnavailable
            return
        }

        engine.setSpeechRate(1.0f)
        engine.setPitch(1.0f)
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    finishUtterance(utteranceId)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    finishUtterance(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    finishUtterance(utteranceId)
                }
            },
        )

        _status.value = TtsStatus.Ready
        Log.i(TAG, "TTS ready, Russian voice available")
        while (pending.isNotEmpty()) {
            doSpeak(pending.removeFirst(), flush = false)
        }
    }

    fun speak(text: String, flush: Boolean = false) {
        if (text.isBlank()) return
        when (_status.value) {
            TtsStatus.Initializing -> {
                if (pending.size < MAX_PENDING) pending.addLast(text)
            }

            TtsStatus.Ready -> doSpeak(text, flush)
            TtsStatus.RussianUnavailable, TtsStatus.Error -> Unit
        }
    }

    private fun doSpeak(text: String, flush: Boolean) {
        val engine = textToSpeech ?: return
        if (flush) {
            engine.stop()
            pending.clear()
            _isSpeaking.value = false
        }

        val utteranceId = "timer-tts-${utteranceCounter++}"
        lastUtteranceId = utteranceId
        _isSpeaking.value = true
        Log.d(TAG, "speak: $text (flush=$flush, id=$utteranceId)")
        armWatchdog(text)
        val result = engine.speak(
            text,
            if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
            null,
            utteranceId,
        )
        if (result == TextToSpeech.ERROR) {
            Log.e(TAG, "TTS speak failed")
            if (lastUtteranceId == utteranceId) {
                _isSpeaking.value = false
            }
        }
    }

    private fun finishUtterance(utteranceId: String?) {
        Log.d(TAG, "utterance finished: $utteranceId")
        if (utteranceId == lastUtteranceId) {
            _isSpeaking.value = false
            watchdogHandler.removeCallbacks(watchdogRunnable)
        }
    }

    private fun armWatchdog(text: String) {
        val timeout = maxOf(
            MIN_WATCHDOG_MS,
            BASE_WATCHDOG_MS + text.length * PER_CHAR_WATCHDOG_MS,
        )
        watchdogDeadline = SystemClock.uptimeMillis() + timeout
        watchdogHandler.removeCallbacks(watchdogRunnable)
        watchdogHandler.postDelayed(watchdogRunnable, timeout)
    }

    fun stop() {
        pending.clear()
        lastUtteranceId = null
        _isSpeaking.value = false
        watchdogHandler.removeCallbacks(watchdogRunnable)
        textToSpeech?.stop()
    }

    fun shutdown() {
        stop()
        watchdogHandler.removeCallbacksAndMessages(null)
        textToSpeech?.shutdown()
        textToSpeech = null
    }

    private companion object {
        const val TAG = "TimerTts"
        const val MAX_PENDING = 8
        const val MIN_WATCHDOG_MS = 5_000L
        const val BASE_WATCHDOG_MS = 3_000L
        const val PER_CHAR_WATCHDOG_MS = 200L
        const val WATCHDOG_POLL_MS = 500L
        val RUSSIAN: Locale = Locale.forLanguageTag("ru-RU")
    }
}
