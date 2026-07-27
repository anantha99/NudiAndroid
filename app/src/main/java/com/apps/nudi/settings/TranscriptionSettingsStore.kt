package com.apps.nudi.settings

import com.apps.nudi.transcription.SpeechLanguage
import com.apps.nudi.transcription.SttEngine
import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.whisper.WhisperModel

interface TranscriptionSettingsStore {
    /** Legacy binary mode, kept so installs from before [SttEngine] existed can be mapped. */
    fun getMode(): TranscriptionMode?
    fun saveMode(mode: TranscriptionMode)
    fun getEngine(): SttEngine?
    fun saveEngine(engine: SttEngine)
    fun getSpeechLanguage(): SpeechLanguage
    fun saveSpeechLanguage(language: SpeechLanguage)
    fun getOfflineModel(): WhisperModel
    fun saveOfflineModel(model: WhisperModel)
}
