package com.apps.unmute.groq

import com.apps.unmute.settings.ApiKeyStore
import com.apps.unmute.transcription.ProviderReadiness
import com.apps.unmute.transcription.TranscriptionErrorKind
import com.apps.unmute.transcription.TranscriptionException
import com.apps.unmute.transcription.TranscriptionMode
import com.apps.unmute.transcription.TranscriptionProvider
import com.apps.unmute.transcription.TranscriptionRequest
import com.apps.unmute.transcription.TranscriptionResult

class GroqTranscriptionClient(
    private val apiKeyStore: ApiKeyStore,
    private val groqClient: GroqClient = GroqClient(),
) : TranscriptionProvider {
    override val mode: TranscriptionMode = TranscriptionMode.Online

    override fun readiness(): ProviderReadiness {
        return if (apiKeyStore.getApiKey().isNullOrBlank()) {
            ProviderReadiness.NotReady(
                message = "Add a Groq API key first",
                kind = TranscriptionErrorKind.NoKey,
            )
        } else {
            ProviderReadiness.Ready
        }
    }

    override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult {
        val key = apiKeyStore.getApiKey()
            ?: throw TranscriptionException(TranscriptionErrorKind.NoKey, "Add a Groq API key first")
        try {
            val result = groqClient.transcribeWav(request.audio.wavBytes, key)
            return TranscriptionResult(text = result.text, durationSeconds = result.durationSeconds)
        } catch (error: GroqException) {
            throw error.toTranscriptionException()
        }
    }
}

private fun GroqException.toTranscriptionException(): TranscriptionException {
    return TranscriptionException(
        kind = when (kind) {
            GroqErrorKind.NoKey -> TranscriptionErrorKind.NoKey
            GroqErrorKind.Unauthorized -> TranscriptionErrorKind.Unauthorized
            GroqErrorKind.RateLimited -> TranscriptionErrorKind.RateLimited
            GroqErrorKind.Timeout -> TranscriptionErrorKind.Timeout
            GroqErrorKind.Offline -> TranscriptionErrorKind.Offline
            GroqErrorKind.Network -> TranscriptionErrorKind.Network
            GroqErrorKind.Server -> TranscriptionErrorKind.Server
            GroqErrorKind.InvalidAudio -> TranscriptionErrorKind.InvalidAudio
            GroqErrorKind.InvalidResponse -> TranscriptionErrorKind.InvalidResponse
            GroqErrorKind.Unknown -> TranscriptionErrorKind.Unknown
        },
        message = message,
        cause = this,
    )
}
