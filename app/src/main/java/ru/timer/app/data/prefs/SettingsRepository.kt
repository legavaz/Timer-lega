package ru.timer.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.timer.app.domain.settings.AppSettings
import ru.timer.app.domain.settings.AsrModel
import ru.timer.app.domain.settings.WakeWordPresets
import java.io.IOException

private val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "timer_settings",
)

class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.timerDataStore

    val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences -> preferences.toAppSettings() }

    suspend fun setTtsEnabled(value: Boolean) {
        dataStore.edit { it[KEY_TTS_ENABLED] = value }
    }

    suspend fun setSoundEnabled(value: Boolean) {
        dataStore.edit { it[KEY_SOUND_ENABLED] = value }
    }

    suspend fun setVibrationEnabled(value: Boolean) {
        dataStore.edit { it[KEY_VIBRATION_ENABLED] = value }
    }

    suspend fun setKeepScreenOn(value: Boolean) {
        dataStore.edit { it[KEY_KEEP_SCREEN_ON] = value }
    }

    suspend fun setListeningAutoOffMinutes(value: Int) {
        dataStore.edit { it[KEY_LISTENING_AUTO_OFF_MINUTES] = value }
    }

    suspend fun setSelectedProgramId(id: Long?) {
        dataStore.edit { preferences ->
            if (id == null) {
                preferences.remove(KEY_SELECTED_PROGRAM_ID)
            } else {
                preferences[KEY_SELECTED_PROGRAM_ID] = id
            }
        }
    }

    suspend fun setLastQuickTimerSec(seconds: Int) {
        dataStore.edit { it[KEY_LAST_QUICK_TIMER_SEC] = seconds }
    }

    suspend fun setActiveModel(model: AsrModel) {
        dataStore.edit { it[KEY_ACTIVE_MODEL] = model.name }
    }

    suspend fun setFullModelDownloaded(value: Boolean) {
        dataStore.edit { it[KEY_FULL_MODEL_DOWNLOADED] = value }
    }

    suspend fun setOnboardingCompleted(value: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = value }
    }

    suspend fun setWakeWord(value: String) {
        val normalized = WakeWordPresets.normalize(value)
        if (normalized.isBlank()) return
        dataStore.edit {
            it[KEY_WAKE_WORD] = normalized
            it[KEY_WAKE_WORD_CHOSEN] = true
        }
    }

    suspend fun setWakeWordChosen(value: Boolean) {
        dataStore.edit { it[KEY_WAKE_WORD_CHOSEN] = value }
    }

    suspend fun setVideoSoundEnabled(value: Boolean) {
        dataStore.edit { it[KEY_VIDEO_SOUND_ENABLED] = value }
    }

    suspend fun setQuickTimer(index: Int, seconds: Int) {
        val key = when (index) {
            0 -> KEY_QUICK_TIMER_1
            1 -> KEY_QUICK_TIMER_2
            2 -> KEY_QUICK_TIMER_3
            3 -> KEY_QUICK_TIMER_4
            else -> return
        }
        dataStore.edit { it[key] = seconds.coerceIn(1, 3600) }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        ttsEnabled = this[KEY_TTS_ENABLED] ?: true,
        soundEnabled = this[KEY_SOUND_ENABLED] ?: true,
        vibrationEnabled = this[KEY_VIBRATION_ENABLED] ?: true,
        keepScreenOn = this[KEY_KEEP_SCREEN_ON] ?: false,
        listeningAutoOffMinutes = this[KEY_LISTENING_AUTO_OFF_MINUTES] ?: 0,
        selectedProgramId = this[KEY_SELECTED_PROGRAM_ID],
        lastQuickTimerSec = this[KEY_LAST_QUICK_TIMER_SEC] ?: 30,
        activeModel = when (this[KEY_ACTIVE_MODEL]) {
            AsrModel.Full.name -> AsrModel.Full
            else -> AsrModel.Small
        },
        fullModelDownloaded = this[KEY_FULL_MODEL_DOWNLOADED] ?: false,
        onboardingCompleted = this[KEY_ONBOARDING_COMPLETED] ?: false,
        quickTimersSec = listOf(
            this[KEY_QUICK_TIMER_1] ?: 30,
            this[KEY_QUICK_TIMER_2] ?: 60,
            this[KEY_QUICK_TIMER_3] ?: 300,
            this[KEY_QUICK_TIMER_4] ?: 600,
        ),
        wakeWord = this[KEY_WAKE_WORD] ?: WakeWordPresets.TIMER,
        wakeWordChosen = this[KEY_WAKE_WORD_CHOSEN] ?: false,
        videoSoundEnabled = this[KEY_VIDEO_SOUND_ENABLED] ?: false,
    )

    private companion object {
        val KEY_TTS_ENABLED = booleanPreferencesKey("ttsEnabled")
        val KEY_SOUND_ENABLED = booleanPreferencesKey("soundEnabled")
        val KEY_VIBRATION_ENABLED = booleanPreferencesKey("vibrationEnabled")
        val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keepScreenOn")
        val KEY_LISTENING_AUTO_OFF_MINUTES = intPreferencesKey("listeningAutoOffMinutes")
        val KEY_SELECTED_PROGRAM_ID = longPreferencesKey("selectedProgramId")
        val KEY_LAST_QUICK_TIMER_SEC = intPreferencesKey("lastQuickTimerSec")
        val KEY_ACTIVE_MODEL = stringPreferencesKey("activeModel")
        val KEY_FULL_MODEL_DOWNLOADED = booleanPreferencesKey("fullModelDownloaded")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboardingCompleted")
        val KEY_QUICK_TIMER_1 = intPreferencesKey("quickTimer1Sec")
        val KEY_QUICK_TIMER_2 = intPreferencesKey("quickTimer2Sec")
        val KEY_QUICK_TIMER_3 = intPreferencesKey("quickTimer3Sec")
        val KEY_QUICK_TIMER_4 = intPreferencesKey("quickTimer4Sec")
        val KEY_WAKE_WORD = stringPreferencesKey("wakeWord")
        val KEY_WAKE_WORD_CHOSEN = booleanPreferencesKey("wakeWordChosen")
        val KEY_VIDEO_SOUND_ENABLED = booleanPreferencesKey("videoSoundEnabled")
    }
}
