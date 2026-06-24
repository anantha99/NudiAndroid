package com.apps.unmute.transcription

import com.apps.unmute.settings.ApiKeyStore
import com.apps.unmute.settings.TranscriptionSettingsStore

class TranscriptionRouter(
    private val settingsStore: TranscriptionSettingsStore,
    private val apiKeyStore: ApiKeyStore,
    private val onlineProvider: TranscriptionProvider,
    private val offlineProvider: TranscriptionProvider,
) : TranscriptionClient {
    fun selectedMode(): TranscriptionMode {
        return settingsStore.getMode() ?: if (apiKeyStore.getApiKey().isNullOrBlank()) {
            TranscriptionMode.Offline
        } else {
            TranscriptionMode.Online
        }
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

    private fun provider(): TranscriptionProvider = when (selectedMode()) {
        TranscriptionMode.Online -> onlineProvider
        TranscriptionMode.Offline -> offlineProvider
    }
}
