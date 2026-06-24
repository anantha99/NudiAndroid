package com.apps.unmute.settings

import android.content.Context
import com.apps.unmute.transcription.TranscriptionMode
import com.apps.unmute.whisper.WhisperModel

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

    override fun getOfflineModel(): WhisperModel {
        val stored = prefs.getString(KEY_OFFLINE_MODEL, null)
        return WhisperModel.entries.firstOrNull { it.id == stored } ?: WhisperModel.SmallEnglish
    }

    override fun saveOfflineModel(model: WhisperModel) {
        prefs.edit().putString(KEY_OFFLINE_MODEL, model.id).apply()
    }

    private companion object {
        const val PREFS_NAME = "unmute_transcription_settings"
        const val KEY_MODE = "transcription_mode"
        const val KEY_OFFLINE_MODEL = "offline_model"
    }
}
