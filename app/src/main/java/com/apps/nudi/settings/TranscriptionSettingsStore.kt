package com.apps.nudi.settings

import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.whisper.WhisperModel

interface TranscriptionSettingsStore {
    fun getMode(): TranscriptionMode?
    fun saveMode(mode: TranscriptionMode)
    fun getOfflineModel(): WhisperModel
    fun saveOfflineModel(model: WhisperModel)
}
