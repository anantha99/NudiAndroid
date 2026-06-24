package com.apps.nudi.transcription

import com.apps.nudi.audio.RecordedAudio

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
