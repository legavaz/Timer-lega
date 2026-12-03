package ru.timer.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import ru.timer.app.R

/** Короткие сигналы SoundPool: старт фазы, финиш, ошибка. */
class SfxPlayer(context: Context) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val loadedIds = mutableSetOf<Int>()

    private val startId: Int = soundPool.load(context, R.raw.beep_start, 1)
    private val finishId: Int = soundPool.load(context, R.raw.beep_finish, 1)
    private val errorId: Int = soundPool.load(context, R.raw.beep_error, 1)

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds += sampleId
            }
        }
    }

    fun playStart() = play(startId)

    fun playFinish() = play(finishId)

    fun playError() = play(errorId)

    private fun play(soundId: Int) {
        if (soundId !in loadedIds) return
        soundPool.play(soundId, VOLUME, VOLUME, 1, 0, 1f)
    }

    fun release() {
        soundPool.release()
    }

    private companion object {
        const val VOLUME = 0.8f
    }
}
