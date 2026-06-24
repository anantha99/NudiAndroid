package com.apps.nudi.audio

interface AudioRecorder {
    val isRecording: Boolean
    fun start()
    suspend fun stop(): RecordedAudio
    fun cancel()
}
