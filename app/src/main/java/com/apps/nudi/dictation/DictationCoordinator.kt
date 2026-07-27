package com.apps.nudi.dictation

import com.apps.nudi.audio.AudioRecorder
import com.apps.nudi.transcription.TranscriptionException
import com.apps.nudi.transcription.TranscriptionProvider
import com.apps.nudi.transcription.TranscriptionRequest
import com.apps.nudi.transcription.TranscriptionRouter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DictationCoordinator(
    private val audioRecorder: AudioRecorder,
    private val transcriptionRouter: TranscriptionRouter,
    private val textInjector: TextInjector,
    /** The agent shares the microphone; neither side may record while the other is mid-session. */
    private val agentBusy: () -> Boolean = { false },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val mutableState = MutableStateFlow(DictationState())
    val state: StateFlow<DictationState> = mutableState.asStateFlow()
    private var currentSessionId = 0L
    private var activeTranscriptionJob: Job? = null
    private var activeProvider: TranscriptionProvider? = null
    private var successResetJob: Job? = null
    private var autoStopJob: Job? = null

    fun toggleRecording() {
        when (mutableState.value.phase) {
            DictationPhase.Idle,
            DictationPhase.Success,
            DictationPhase.Error -> startRecording()
            DictationPhase.Recording -> stopAndTranscribe()
            DictationPhase.Transcribing -> cancelTranscription()
        }
    }

    fun startRecording() {
        if (mutableState.value.phase == DictationPhase.Recording) return
        if (agentBusy()) {
            mutableState.value = DictationState(
                phase = DictationPhase.Error,
                message = "Ask Nudi is busy",
            )
            return
        }
        cancelSuccessReset()
        val provider = transcriptionRouter.selectedProvider()
        val readiness = provider.readiness()
        if (!readiness.ready) {
            mutableState.value = DictationState(
                phase = DictationPhase.Error,
                message = readiness.message,
            )
            return
        }

        try {
            activeTranscriptionJob?.cancel()
            activeProvider = provider
            currentSessionId += 1
            audioRecorder.start()
            mutableState.value = DictationState(
                phase = DictationPhase.Recording,
                message = "Recording... tap again to stop",
            )
            scheduleAutoStop(provider, currentSessionId)
        } catch (error: Exception) {
            mutableState.value = DictationState(
                phase = DictationPhase.Error,
                message = error.message ?: "Could not start recording",
            )
        }
    }

    fun stopAndTranscribe() {
        if (mutableState.value.phase != DictationPhase.Recording) return
        cancelAutoStop()
        val sessionId = currentSessionId
        activeTranscriptionJob = scope.launch {
            mutableState.value = DictationState(
                phase = DictationPhase.Transcribing,
                message = "Transcribing...",
            )

            try {
                val audio = audioRecorder.stop()
                val provider = activeProvider ?: transcriptionRouter.selectedProvider()
                val transcript = provider.transcribe(TranscriptionRequest(audio)).text.trim()
                if (sessionId != currentSessionId) return@launch
                if (transcript.isBlank()) {
                    mutableState.value = DictationState(
                        phase = DictationPhase.Error,
                        message = "Didn't catch that",
                    )
                    activeProvider = null
                    return@launch
                }

                val injection = textInjector.injectText(transcript)
                if (sessionId != currentSessionId) return@launch

                mutableState.value = DictationState(
                    phase = DictationPhase.Success,
                    message = when {
                        injection.inserted -> "Inserted"
                        else -> injection.message
                    },
                    transcript = transcript,
                    injectionOutcome = injection.outcome,
                )
                scheduleSuccessReset(sessionId)
                activeProvider = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: TranscriptionException) {
                if (sessionId == currentSessionId) {
                    mutableState.value = DictationState(
                        phase = DictationPhase.Error,
                        message = error.message,
                    )
                }
                activeProvider = null
            } catch (error: Exception) {
                if (sessionId == currentSessionId) {
                    mutableState.value = DictationState(
                        phase = DictationPhase.Error,
                        message = error.message ?: "Dictation failed",
                    )
                }
                activeProvider = null
            }
        }
    }

    fun cancelTranscription() {
        currentSessionId += 1
        cancelAutoStop()
        cancelSuccessReset()
        activeProvider?.cancel()
        activeProvider = null
        activeTranscriptionJob?.cancel()
        activeTranscriptionJob = null
        mutableState.value = DictationState()
    }

    fun cancelRecording() {
        currentSessionId += 1
        cancelAutoStop()
        cancelSuccessReset()
        activeProvider?.cancel()
        activeProvider = null
        activeTranscriptionJob?.cancel()
        activeTranscriptionJob = null
        audioRecorder.cancel()
        mutableState.value = DictationState()
    }

    /** Providers with a per-request duration cap (Sarvam: 30 s) get stopped just before it, keeping the audio. */
    private fun scheduleAutoStop(provider: TranscriptionProvider, sessionId: Long) {
        cancelAutoStop()
        val maxSeconds = provider.maxRecordingSeconds ?: return
        autoStopJob = scope.launch {
            delay(maxSeconds * 1000L)
            if (sessionId == currentSessionId && mutableState.value.phase == DictationPhase.Recording) {
                stopAndTranscribe()
            }
        }
    }

    private fun cancelAutoStop() {
        autoStopJob?.cancel()
        autoStopJob = null
    }

    private fun scheduleSuccessReset(sessionId: Long) {
        cancelSuccessReset()
        successResetJob = scope.launch {
            delay(SUCCESS_CONFIRMATION_MILLIS)
            if (sessionId == currentSessionId && mutableState.value.phase == DictationPhase.Success) {
                mutableState.value = DictationState()
            }
        }
    }

    private fun cancelSuccessReset() {
        successResetJob?.cancel()
        successResetJob = null
    }

    private companion object {
        const val SUCCESS_CONFIRMATION_MILLIS = 1_200L
    }
}

data class DictationState(
    val phase: DictationPhase = DictationPhase.Idle,
    val message: String = "Ready",
    val transcript: String = "",
    val injectionOutcome: TextInjectionOutcome? = null,
)

enum class DictationPhase {
    Idle,
    Recording,
    Transcribing,
    Success,
    Error,
}
