package ru.timer.app

import android.content.Context
import android.os.SystemClock
import ru.timer.app.audio.SfxPlayer
import ru.timer.app.audio.TtsController
import ru.timer.app.audio.VibratorController
import ru.timer.app.data.db.TimerDatabase
import ru.timer.app.data.exchange.ProgramPackageManager
import ru.timer.app.data.media.MediaOptimizer
import ru.timer.app.data.media.MediaStorage
import ru.timer.app.data.prefs.SettingsRepository
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.data.repository.ProgramRepository
import ru.timer.app.domain.timer.Clock
import ru.timer.app.domain.timer.TimerEngine
import ru.timer.app.service.Notifications
import ru.timer.app.timer.WorkoutController
import ru.timer.app.voice.VoiceControlManager
import ru.timer.app.voice.VoiceLevelHolder
import ru.timer.app.voice.VoiceStateHolder

/**
 * Ручной DI без Hilt. Компоненты создаются лениво, чтобы холодный старт
 * не инициализировал TTS и звук без необходимости.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val timerEngine: TimerEngine = TimerEngine(
        Clock { SystemClock.elapsedRealtime() },
    )

    private val database: TimerDatabase by lazy { TimerDatabase.create(appContext) }

    val mediaStorage: MediaStorage by lazy { MediaStorage(appContext) }

    val programRepository: ProgramRepository by lazy {
        ProgramRepository(database)
    }

    val exerciseRepository: ExerciseRepository by lazy {
        ExerciseRepository(
            dao = database.exerciseDao(),
            itemDao = database.programItemDao(),
            mediaStorage = mediaStorage,
        )
    }

    val programPackageManager: ProgramPackageManager by lazy {
        ProgramPackageManager(appContext, mediaStorage)
    }

    val mediaOptimizer: MediaOptimizer by lazy {
        MediaOptimizer(exerciseRepository, mediaStorage)
    }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }

    val voiceState = VoiceStateHolder()
    val voiceLevel = VoiceLevelHolder()

    val voiceControl: VoiceControlManager by lazy {
        VoiceControlManager(appContext, voiceState, voiceLevel)
    }

    val notifications: Notifications by lazy { Notifications(appContext) }

    val ttsController: TtsController by lazy { TtsController(appContext) }

    val sfxPlayer: SfxPlayer by lazy { SfxPlayer(appContext) }

    val vibratorController: VibratorController by lazy { VibratorController(appContext) }

    val workoutController: WorkoutController by lazy {
        WorkoutController(
            context = appContext,
            engine = timerEngine,
            tts = ttsController,
            sfx = sfxPlayer,
            vibration = vibratorController,
            settingsRepository = settingsRepository,
        )
    }
}
