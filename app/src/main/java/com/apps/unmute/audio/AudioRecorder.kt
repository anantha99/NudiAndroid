package com.apps.unmute.audio

interface AudioRecorder {
    val isRecording: Boolean
    fun start()
    suspend fun stop(): RecordedAudio
    fun cancel()
}
