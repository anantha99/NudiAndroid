package com.apps.nudi.sarvam

import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.transcription.ProviderReadiness
import com.apps.nudi.transcription.TranscriptionErrorKind
import com.apps.nudi.transcription.TranscriptionException
import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.transcription.TranscriptionProvider
import com.apps.nudi.transcription.TranscriptionRequest
import com.apps.nudi.transcription.TranscriptionResult

class SarvamTranscriptionClient(
    private val apiKeyStore: ApiKeyStore,
    private val settingsStore: TranscriptionSettingsStore,
    private val sarvamClient: SarvamClient = SarvamClient(),
) : TranscriptionProvider {
    override val mode: TranscriptionMode = TranscriptionMode.Online
    override val maxRecordingSeconds: Int = SarvamConfig.MAX_RECORDING_SECONDS

    override fun readiness(): ProviderReadiness {
        return if (apiKeyStore.getKey(ApiProvider.Sarvam).isNullOrBlank()) {
            ProviderReadiness.NotReady(
                message = "Add a Sarvam API key first",
                kind = TranscriptionErrorKind.NoKey,
            )
        } else {
            ProviderReadiness.Ready
        }
    }

    override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult {
        val key = apiKeyStore.getKey(ApiProvider.Sarvam)
            ?: throw TranscriptionException(TranscriptionErrorKind.NoKey, "Add a Sarvam API key first")
        val result = sarvamClient.transcribeWav(
            wavBytes = request.audio.wavBytes,
            apiKey = key,
            languageCode = settingsStore.getSpeechLanguage().sarvamCode,
        )
        return TranscriptionResult(text = result.text)
    }
}
