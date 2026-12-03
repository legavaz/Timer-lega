package ru.timer.app.voice

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

data class RecognizedWord(val word: String, val confidence: Double)

data class RecognitionResult(
    val text: String,
    val words: List<RecognizedWord>,
)

/**
 * Vosk-движок: установка модели, AudioRecord 16 кГц моно PCM16,
 * непрерывное распознавание в отдельном потоке.
 */
class VoskEngine(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var model: Model? = null

    @Volatile
    private var released = false

    private val modelLock = Any()
    private var modelLoading = false
    private val pendingModelCallbacks =
        mutableListOf<Pair<() -> Unit, (Throwable) -> Unit>>()

    @Volatile
    private var recognizer: Recognizer? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    private var resetRequested = false

    private var audioThread: Thread? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    fun loadModel(onReady: () -> Unit, onError: (Throwable) -> Unit) {
        var readyNow = false
        synchronized(modelLock) {
            if (released) return
            if (model != null) {
                readyNow = true
            } else if (modelLoading) {
                pendingModelCallbacks += onReady to onError
                return
            } else {
                modelLoading = true
            }
        }
        if (readyNow) {
            onReady()
            return
        }

        Thread({
            var loaded: Model? = null
            var failure: Throwable? = null
            try {
                val modelDir = ModelInstaller.ensureInstalled(appContext)
                loaded = Model(modelDir.absolutePath)
            } catch (throwable: Throwable) {
                Log.e(TAG, "Failed to load Vosk model", throwable)
                failure = throwable
            }

            var wasReleased = false
            val queued = synchronized(modelLock) {
                modelLoading = false
                wasReleased = released
                if (!released && failure == null) {
                    model = loaded
                }
                val callbacks = pendingModelCallbacks.toList()
                pendingModelCallbacks.clear()
                callbacks
            }

            if (wasReleased) {
                loaded?.close()
                return@Thread
            }

            if (failure == null) {
                onReady()
                queued.forEach { (ready, _) -> ready() }
            } else {
                onError(failure)
                queued.forEach { (_, error) -> error(failure) }
            }
        }, "vosk-model-loader").start()
    }

    fun startRecognition(
        onResult: (RecognitionResult) -> Unit,
        onError: (Throwable) -> Unit,
        onLevel: (Float) -> Unit,
    ) {
        if (running) return
        val loadedModel = model ?: run {
            onError(IllegalStateException("Vosk model is not loaded"))
            return
        }

        running = true
        paused = false
        resetRequested = false
        audioThread = Thread({
            runAudioLoop(loadedModel, onResult, onError, onLevel)
        }, "vosk-audio").also { it.start() }
    }

    private fun runAudioLoop(
        loadedModel: Model,
        onResult: (RecognitionResult) -> Unit,
        onError: (Throwable) -> Unit,
        onLevel: (Float) -> Unit,
    ) {
        var activeRecord: AudioRecord? = null
        var localRecognizer: Recognizer? = null
        try {
            if (ContextCompat.checkSelfPermission(
                    appContext,
                    android.Manifest.permission.RECORD_AUDIO,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                error("RECORD_AUDIO permission is not granted")
            }

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuffer <= 0) {
                error("AudioRecord.getMinBufferSize failed: $minBuffer")
            }

            activeRecord = createAudioRecord(
                source = MediaRecorder.AudioSource.VOICE_RECOGNITION,
                minBuffer = minBuffer,
            )
            activeRecord.startRecording()
            audioRecord = activeRecord
            Log.i(
                TAG,
                "Audio loop started source=VOICE_RECOGNITION state=${activeRecord.state} " +
                    "session=${activeRecord.audioSessionId}",
            )

            // Эффекты включаем после старта записи: на части прошивок (Honor/EMUI)
            // включение AEC/NS до startRecording останавливает вход.
            enableAudioEffects(activeRecord.audioSessionId)

            localRecognizer = Recognizer(loadedModel, SAMPLE_RATE.toFloat()).apply {
                setWords(true)
            }
            recognizer = localRecognizer

            val buffer = ShortArray(AUDIO_SAMPLES)
            var readCount = 0
            var zeroReads = 0
            var effectsFallbackDone = false
            var sourceFallbackDone = false
            var smoothedLevel = 0f
            var reportedLevel = 0f

            while (running) {
                if (paused) {
                    if (reportedLevel > 0.01f) {
                        smoothedLevel = 0f
                        reportedLevel = 0f
                        onLevel(0f)
                    }
                    Thread.sleep(PAUSE_POLL_MS)
                    continue
                }
                if (resetRequested) {
                    localRecognizer.reset()
                    resetRequested = false
                }

                val current = activeRecord ?: error("AudioRecord is null")
                val read = current.read(buffer, 0, buffer.size)
                if (read < 0) {
                    error("AudioRecord read failed: $read")
                }
                if (read == 0) {
                    zeroReads++
                    when {
                        zeroReads == ZERO_READS_BEFORE_EFFECTS && !effectsFallbackDone -> {
                            Log.w(TAG, "No audio data; disabling AEC/NS and restarting input")
                            releaseAudioEffects()
                            runCatching {
                                current.stop()
                                current.startRecording()
                            }.onFailure { failure ->
                                Log.e(TAG, "Failed to restart recording after effects", failure)
                            }
                            effectsFallbackDone = true
                            zeroReads = 0
                        }

                        zeroReads == ZERO_READS_BEFORE_SOURCE && !sourceFallbackDone -> {
                            Log.w(TAG, "Still no audio; switching source to MIC")
                            releaseAudioEffects()
                            runCatching { current.stop() }
                            runCatching { current.release() }
                            activeRecord = createAudioRecord(
                                source = MediaRecorder.AudioSource.MIC,
                                minBuffer = minBuffer,
                            ).also { record ->
                                record.startRecording()
                                audioRecord = record
                            }
                            sourceFallbackDone = true
                            zeroReads = 0
                        }

                        zeroReads > ZERO_READS_BEFORE_FAILURE -> {
                            error("No audio data from microphone after fallbacks")
                        }
                    }
                    Thread.sleep(20)
                    continue
                }
                zeroReads = 0
                if (paused) continue

                readCount++
                var peak = 0
                for (index in 0 until read) {
                    val value = kotlin.math.abs(buffer[index].toInt())
                    if (value > peak) peak = value
                }

                if (readCount % 2 == 0) {
                    val target = (peak / LEVEL_FULL_SCALE).coerceIn(0f, 1f)
                    smoothedLevel = if (target > smoothedLevel) {
                        smoothedLevel + (target - smoothedLevel) * LEVEL_ATTACK
                    } else {
                        smoothedLevel * LEVEL_RELEASE
                    }
                    reportedLevel = smoothedLevel
                    onLevel(smoothedLevel)
                }

                if (readCount % 32 == 0) {
                    Log.d(TAG, "mic peak=$peak level=$smoothedLevel partial=${localRecognizer.partialResult}")
                }

                if (localRecognizer.acceptWaveForm(buffer, read)) {
                    val rawResult = localRecognizer.result
                    Log.d(TAG, "final=$rawResult")
                    val recognition = parseResult(rawResult)
                    if (recognition.text.isNotBlank()) {
                        onResult(recognition)
                    }
                }
            }
        } catch (throwable: Throwable) {
            if (running) {
                Log.e(TAG, "Audio loop failed", throwable)
                onError(throwable)
            }
        } finally {
            running = false
            try {
                activeRecord?.stop()
            } catch (ignored: IllegalStateException) {
                // Запись уже остановлена.
            }
            activeRecord?.release()
            audioRecord = null
            localRecognizer?.close()
            recognizer = null
            releaseAudioEffects()
            onLevel(0f)
            Log.i(TAG, "Audio loop stopped")
        }
    }

    private fun createAudioRecord(source: Int, minBuffer: Int): AudioRecord {
        val record = AudioRecord(
            source,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer * 2, MIN_AUDIO_BUFFER_BYTES),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("AudioRecord is not initialized for source=$source")
        }
        return record
    }

    fun pauseRecognition() {
        paused = true
    }

    fun resumeRecognition() {
        paused = false
        resetRequested = true
    }

    fun stop() {
        running = false
        paused = false
        try {
            audioRecord?.stop()
        } catch (ignored: IllegalStateException) {
            // Запись уже остановлена.
        }
        audioThread?.join(1_000L)
        audioThread = null
    }

    fun release() {
        released = true
        stop()
        model?.close()
        model = null
    }

    private fun enableAudioEffects(audioSessionId: Int) {
        val aecAvailable = AcousticEchoCanceler.isAvailable()
        val nsAvailable = NoiseSuppressor.isAvailable()
        Log.i(TAG, "Audio effects: AEC=$aecAvailable NS=$nsAvailable")
        runCatching {
            if (aecAvailable) {
                echoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "AEC enabled=${echoCanceler?.enabled}")
            }
        }
        runCatching {
            if (nsAvailable) {
                noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "NS enabled=${noiseSuppressor?.enabled}")
            }
        }
    }

    private fun releaseAudioEffects() {
        echoCanceler?.release()
        echoCanceler = null
        noiseSuppressor?.release()
        noiseSuppressor = null
    }

    private fun parseResult(json: String): RecognitionResult {
        val root = runCatching { JSONObject(json) }.getOrElse {
            return RecognitionResult("", emptyList())
        }
        val text = root.optString("text")
        val words = mutableListOf<RecognizedWord>()
        val result = root.optJSONArray("result")
        if (result != null) {
            for (index in 0 until result.length()) {
                val item = result.optJSONObject(index) ?: continue
                val word = item.optString("word")
                val confidence = item.optDouble("conf", 0.0)
                if (word.isNotBlank()) {
                    words += RecognizedWord(word, confidence)
                }
            }
        }
        return RecognitionResult(text, words)
    }

    private companion object {
        const val TAG = "TimerVosk"
        const val SAMPLE_RATE = 16_000
        const val AUDIO_SAMPLES = 2_048
        const val MIN_AUDIO_BUFFER_BYTES = 8_192
        const val PAUSE_POLL_MS = 50L
        const val ZERO_READS_BEFORE_EFFECTS = 50
        const val ZERO_READS_BEFORE_SOURCE = 100
        const val ZERO_READS_BEFORE_FAILURE = 300
        const val LEVEL_FULL_SCALE = 2200f
        const val LEVEL_ATTACK = 0.65f
        const val LEVEL_RELEASE = 0.72f
    }
}
