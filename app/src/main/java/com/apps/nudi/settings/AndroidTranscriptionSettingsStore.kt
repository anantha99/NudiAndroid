package com.apps.nudi.settings

import android.content.Context
import com.apps.nudi.transcription.SpeechLanguage
import com.apps.nudi.transcription.SttEngine
import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.whisper.WhisperModel

class AndroidTranscriptionSettingsStore(context: Context) : TranscriptionSettingsStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getMode(): TranscriptionMode? {
        return prefs.getString(KEY_MODE, null)?.let { stored ->
            runCatching { TranscriptionMode.valueOf(stored) }.getOrNull()
        }
    }

    override fun saveMode(mode: TranscriptionMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    override fun getEngine(): SttEngine? {
        return prefs.getString(KEY_ENGINE, null)?.let { stored ->
            runCatching { SttEngine.valueOf(stored) }.getOrNull()
        }
    }

    override fun saveEngine(engine: SttEngine) {
        prefs.edit()
            .putString(KEY_ENGINE, engine.name)
            .putString(
                KEY_MODE,
                when (engine) {
                    SttEngine.OfflineWhisper -> TranscriptionMode.Offline.name
                    else -> TranscriptionMode.Online.name
                },
            )
            .apply()
    }

    override fun getSpeechLanguage(): SpeechLanguage =
        SpeechLanguage.fromId(prefs.getString(KEY_SPEECH_LANGUAGE, null))

    override fun saveSpeechLanguage(language: SpeechLanguage) {
        prefs.edit().putString(KEY_SPEECH_LANGUAGE, language.id).apply()
    }

    override fun getOfflineModel(): WhisperModel {
        val stored = prefs.getString(KEY_OFFLINE_MODEL, null)
        return WhisperModel.entries.firstOrNull { it.id == stored } ?: WhisperModel.SmallEnglish
    }

    override fun saveOfflineModel(model: WhisperModel) {
        prefs.edit().putString(KEY_OFFLINE_MODEL, model.id).apply()
    }

    private companion object {
        const val PREFS_NAME = "nudi_transcription_settings"
        const val KEY_MODE = "transcription_mode"
        const val KEY_ENGINE = "stt_engine"
        const val KEY_SPEECH_LANGUAGE = "speech_language"
        const val KEY_OFFLINE_MODEL = "offline_model"
    }
}
