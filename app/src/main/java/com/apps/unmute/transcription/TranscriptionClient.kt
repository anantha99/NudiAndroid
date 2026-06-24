package com.apps.unmute.transcription

import com.apps.unmute.audio.RecordedAudio

data class TranscriptionRequest(
    val audio: RecordedAudio,
)

data class TranscriptionResult(
    val text: String,
    val durationSeconds: Double? = null,
)

interface TranscriptionClient {
    suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult
}
