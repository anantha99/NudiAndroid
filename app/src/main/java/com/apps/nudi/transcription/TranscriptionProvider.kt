package com.apps.nudi.transcription

interface TranscriptionProvider : TranscriptionClient {
    val mode: TranscriptionMode
    fun readiness(): ProviderReadiness
    fun cancel() = Unit
}
