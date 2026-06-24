package com.apps.unmute.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

class PcmAudioRecorder(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AudioRecorder {
    private val appContext = context.applicationContext
    private val lock = Any()
    private val pcm = ByteArrayOutputStream()

    private var audioRecord: AudioRecord? = null
    private var readJob: Job? = null
    private var sampleRate: Int = PREFERRED_SAMPLE_RATE
    private var startedAtMs: Long = 0L
    private var recorderStoppedByReader = false
    @Volatile private var recording = false

    override val isRecording: Boolean
        get() = recording

    @SuppressLint("MissingPermission")
    override fun start() {
        if (recording) return
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw AudioRecorderException("Microphone permission is not granted")
        }

        val config = chooseConfig()
        sampleRate = config.sampleRate
        synchronized(lock) { pcm.reset() }

        val recorder = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(config.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(config.bufferSizeBytes)
                .build()
        } catch (error: Exception) {
            throw AudioRecorderException(error.message ?: "Could not open microphone")
        }

        try {
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw AudioRecorderException("Microphone did not enter recording state")
            }
        } catch (error: Exception) {
            recorder.release()
            audioRecord = null
            recording = false
            throw if (error is AudioRecorderException) error else AudioRecorderException(error.message ?: "Could not start recording")
        }

        audioRecord = recorder
        recording = true
        recorderStoppedByReader = false
        startedAtMs = System.currentTimeMillis()

        readJob = scope.launch {
            val buffer = ByteArray(config.bufferSizeBytes)
            while (recording) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    synchronized(lock) {
                        val remaining = maxPcmBytes(sampleRate) - pcm.size()
                        if (remaining > 0) {
                            pcm.write(buffer, 0, minOf(read, remaining))
                        }
                        if (pcm.size() >= maxPcmBytes(sampleRate)) stopFromReader(recorder)
                    }
                } else if (read < 0) {
                    stopFromReader(recorder)
                }
            }
        }
    }

    override suspend fun stop(): RecordedAudio {
        val recorder = audioRecord ?: throw AudioRecorderException("Recording was not started")
        recording = false
        readJob?.cancelAndJoin()
        readJob = null

        try {
            if (!recorderStoppedByReader) recorder.stop()
        } finally {
            recorder.release()
            audioRecord = null
            recorderStoppedByReader = false
        }

        val durationMs = System.currentTimeMillis() - startedAtMs
        val pcmBytes = synchronized(lock) { pcm.toByteArray() }
        if (durationMs < MIN_DURATION_MS || pcmBytes.isEmpty()) {
            throw AudioRecorderException("Recording was too short")
        }
        return RecordedAudio(pcm16 = pcmBytes, sampleRate = sampleRate)
    }

    override fun cancel() {
        recording = false
        readJob?.cancel()
        readJob = null
        runCatching { audioRecord?.stop() }
        audioRecord?.release()
        audioRecord = null
        recorderStoppedByReader = false
        synchronized(lock) { pcm.reset() }
    }

    private fun stopFromReader(recorder: AudioRecord) {
        if (!recording) return
        recording = false
        recorderStoppedByReader = true
        runCatching { recorder.stop() }
    }

    private fun chooseConfig(): RecorderConfig {
        for (rate in SAMPLE_RATE_CANDIDATES) {
            val minBuffer = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuffer > 0) return RecorderConfig(rate, minBuffer * 2)
        }
        throw AudioRecorderException("No supported microphone format found")
    }

    private data class RecorderConfig(val sampleRate: Int, val bufferSizeBytes: Int)

    private companion object {
        const val PREFERRED_SAMPLE_RATE = 16_000
        const val MIN_DURATION_MS = 350L
        const val MAX_DURATION_MS = 60_000L
        val SAMPLE_RATE_CANDIDATES = intArrayOf(16_000, 44_100)

        fun maxPcmBytes(sampleRate: Int): Int = (sampleRate * 2 * MAX_DURATION_MS / 1_000).toInt()
    }
}

class AudioRecorderException(message: String) : Exception(message)
