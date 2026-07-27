package com.apps.nudi.transcription

import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import com.apps.nudi.settings.TranscriptionSettingsStore

class TranscriptionRouter(
    private val settingsStore: TranscriptionSettingsStore,
    private val apiKeyStore: ApiKeyStore,
    private val sarvamProvider: TranscriptionProvider,
    private val groqProvider: TranscriptionProvider,
    private val offlineProvider: TranscriptionProvider,
) : TranscriptionClient {
    fun selectedEngine(): SttEngine {
        settingsStore.getEngine()?.let { return it }
        // Installs from before SttEngine existed only stored the binary mode; Online meant Groq.
        settingsStore.getMode()?.let { legacy ->
            return when (legacy) {
                TranscriptionMode.Online -> SttEngine.Groq
                TranscriptionMode.Offline -> SttEngine.OfflineWhisper
            }
        }
        return when {
            !apiKeyStore.getKey(ApiProvider.Sarvam).isNullOrBlank() -> SttEngine.Sarvam
            !apiKeyStore.getKey(ApiProvider.Groq).isNullOrBlank() -> SttEngine.Groq
            else -> SttEngine.OfflineWhisper
        }
    }

    fun selectedMode(): TranscriptionMode = when (selectedEngine()) {
        SttEngine.OfflineWhisper -> TranscriptionMode.Offline
        else -> TranscriptionMode.Online
    }

    fun readiness(): ProviderReadiness = provider().readiness()

    fun selectedProvider(): TranscriptionProvider = provider()

    override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult {
        val readiness = readiness()
        if (!readiness.ready) {
            throw TranscriptionException(
                kind = (readiness as? ProviderReadiness.NotReady)?.kind ?: TranscriptionErrorKind.NotReady,
                message = readiness.message,
            )
        }
        return provider().transcribe(request)
    }

    private fun provider(): TranscriptionProvider = when (selectedEngine()) {
        SttEngine.Sarvam -> sarvamProvider
        SttEngine.Groq -> groqProvider
        SttEngine.OfflineWhisper -> offlineProvider
    }
}
