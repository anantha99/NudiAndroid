package com.apps.nudi.transcription

interface TranscriptionProvider : TranscriptionClient {
    val mode: TranscriptionMode

    /** Longest recording this provider accepts in one request, or null for no limit. */
    val maxRecordingSeconds: Int?
        get() = null

    fun readiness(): ProviderReadiness
    fun cancel() = Unit
}
