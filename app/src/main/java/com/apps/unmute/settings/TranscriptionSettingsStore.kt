package com.apps.unmute.settings

import com.apps.unmute.transcription.TranscriptionMode
import com.apps.unmute.whisper.WhisperModel

interface TranscriptionSettingsStore {
    fun getMode(): TranscriptionMode?
    fun saveMode(mode: TranscriptionMode)
    fun getOfflineModel(): WhisperModel
    fun saveOfflineModel(model: WhisperModel)
}
