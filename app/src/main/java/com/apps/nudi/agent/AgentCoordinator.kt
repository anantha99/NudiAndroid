package com.apps.nudi.agent

import com.apps.nudi.attach.Attachment
import com.apps.nudi.attach.AttachmentKind
import com.apps.nudi.attach.AttachmentTray
import com.apps.nudi.audio.AudioRecorder
import com.apps.nudi.llm.LlmClient
import com.apps.nudi.llm.LlmPart
import com.apps.nudi.llm.ToolCall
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

/**
 * Drives an Ask Nudi session: record -> transcribe -> plan with the LLM -> confirm when needed ->
 * execute the chosen skill. Shaped like DictationCoordinator: a session id guards against stale
 * async results, and cancel always returns to Idle.
 */
class AgentCoordinator(
    private val audioRecorder: AudioRecorder,
    private val transcriptionRouter: TranscriptionRouter,
    private val llmClient: LlmClient,
    private val skillRegistry: SkillRegistry,
    private val attachmentTray: AttachmentTray = AttachmentTray.shared,
    private val dictationBusy: () -> Boolean = { false },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val mutableState = MutableStateFlow(AgentState())
    val state: StateFlow<AgentState> = mutableState.asStateFlow()

    private var currentSessionId = 0L
    private var activeJob: Job? = null
    private var autoStopJob: Job? = null
    private var pendingAction: PendingAction? = null

    val busy: Boolean
        get() = mutableState.value.phase !in setOf(AgentPhase.Idle, AgentPhase.Done, AgentPhase.Error)

    /** Long-press handler: starts listening, or stops-and-runs, or cancels a session in flight. */
    fun toggle() {
        when (mutableState.value.phase) {
            AgentPhase.Idle, AgentPhase.Done, AgentPhase.Error -> startListening()
            AgentPhase.Listening -> stopAndRun()
            else -> cancel()
        }
    }

    fun startListening() {
        if (mutableState.value.phase == AgentPhase.Listening) return
        if (dictationBusy()) {
            mutableState.value = AgentState(
                phase = AgentPhase.Error,
                message = "Finish dictation first",
            )
            return
        }
        val readiness = transcriptionRouter.readiness()
        if (!readiness.ready) {
            mutableState.value = AgentState(phase = AgentPhase.Error, message = readiness.message)
            return
        }
        if (!llmClient.isConfigured()) {
            mutableState.value = AgentState(
                phase = AgentPhase.Error,
                message = "Add a Gemini API key in Nudi setup to use Ask Nudi",
            )
            return
        }

        try {
            currentSessionId += 1
            pendingAction = null
            audioRecorder.start()
            mutableState.value = AgentState(
                phase = AgentPhase.Listening,
                message = "Listening... long-press again when done",
            )
            scheduleAutoStop(currentSessionId)
        } catch (error: Exception) {
            mutableState.value = AgentState(
                phase = AgentPhase.Error,
                message = error.message ?: "Could not start listening",
            )
        }
    }

    fun stopAndRun() {
        if (mutableState.value.phase != AgentPhase.Listening) return
        cancelAutoStop()
        val sessionId = currentSessionId
        activeJob = scope.launch {
            try {
                mutableState.value = AgentState(phase = AgentPhase.Transcribing, message = "Understanding...")
                val audio = audioRecorder.stop()
                val transcript = transcriptionRouter.transcribe(TranscriptionRequest(audio)).text.trim()
                if (sessionId != currentSessionId) return@launch
                if (transcript.isBlank()) {
                    mutableState.value = AgentState(phase = AgentPhase.Error, message = "Didn't catch that")
                    return@launch
                }

                mutableState.value = AgentState(
                    phase = AgentPhase.Thinking,
                    message = "Thinking...",
                    transcript = transcript,
                )
                val attachments = attachmentTray.current()
                val conversation = llmClient.newConversation(systemInstruction(), skillRegistry.toolSpecs())
                val response = conversation.send(buildParts(transcript, attachments))
                if (sessionId != currentSessionId) return@launch

                val toolCall = response.toolCall
                if (toolCall == null) {
                    mutableState.value = AgentState(
                        phase = AgentPhase.Done,
                        message = response.text ?: "Nudi had nothing to do",
                        transcript = transcript,
                    )
                    return@launch
                }

                val skill = skillRegistry.find(toolCall.name)
                if (skill == null) {
                    mutableState.value = AgentState(
                        phase = AgentPhase.Error,
                        message = "Nudi planned an unknown action (${toolCall.name})",
                        transcript = transcript,
                    )
                    return@launch
                }

                val action = PendingAction(sessionId, skill, toolCall, transcript, attachments)
                if (skill.requiresConfirmation) {
                    pendingAction = action
                    mutableState.value = AgentState(
                        phase = AgentPhase.AwaitingConfirmation,
                        message = describeAction(skill, toolCall),
                        transcript = transcript,
                    )
                } else {
                    execute(action)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (sessionId == currentSessionId) {
                    mutableState.value = AgentState(
                        phase = AgentPhase.Error,
                        message = error.message ?: "Ask Nudi failed",
                    )
                }
            }
        }
    }

    fun confirmPendingAction() {
        val action = pendingAction?.takeIf { it.sessionId == currentSessionId } ?: return
        pendingAction = null
        activeJob = scope.launch {
            try {
                execute(action)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (action.sessionId == currentSessionId) {
                    mutableState.value = AgentState(
                        phase = AgentPhase.Error,
                        message = error.message ?: "Ask Nudi failed",
                    )
                }
            }
        }
    }

    fun cancel() {
        currentSessionId += 1
        cancelAutoStop()
        pendingAction = null
        activeJob?.cancel()
        activeJob = null
        audioRecorder.cancel()
        mutableState.value = AgentState()
    }

    fun dismissResult() {
        if (mutableState.value.phase == AgentPhase.Done || mutableState.value.phase == AgentPhase.Error) {
            mutableState.value = AgentState()
        }
    }

    private suspend fun execute(action: PendingAction) {
        mutableState.value = AgentState(
            phase = AgentPhase.Working,
            message = "Working...",
            transcript = action.transcript,
        )
        val result = action.skill.execute(
            action.toolCall.argumentsJson,
            SkillExecutionContext(action.transcript, action.attachments),
        )
        if (action.sessionId != currentSessionId) return
        if (result.success) attachmentTray.clear()
        mutableState.value = AgentState(
            phase = if (result.success) AgentPhase.Done else AgentPhase.Error,
            message = result.message,
            transcript = action.transcript,
        )
    }

    private fun buildParts(transcript: String, attachments: List<Attachment>): List<LlmPart> {
        val parts = mutableListOf<LlmPart>()
        parts.add(LlmPart.Text("User request (spoken): $transcript"))
        attachments.forEach { attachment ->
            when {
                attachment.text != null -> parts.add(
                    LlmPart.Text("Attached ${attachment.kind.name.lowercase()}: ${attachment.text}"),
                )
                attachment.localFile != null && attachment.sizeBytes <= MAX_INLINE_BYTES &&
                    (attachment.kind == AttachmentKind.Image || attachment.kind == AttachmentKind.Pdf) -> parts.add(
                    LlmPart.InlineMedia(
                        mimeType = attachment.mimeType ?: "application/octet-stream",
                        bytes = attachment.localFile.readBytes(),
                    ),
                )
                else -> parts.add(
                    LlmPart.Text(
                        "Attached file (not inlined): ${attachment.displayName}, " +
                            "${attachment.mimeType ?: "unknown type"}, ${attachment.sizeBytes} bytes",
                    ),
                )
            }
        }
        return parts
    }

    private fun systemInstruction(): String =
        "You are Nudi, a voice assistant on Android reached from a floating bubble. " +
            "The user speaks in any Indian language, English, or a mix. " +
            "Decide what they want and call exactly one tool to do it. " +
            "When the task is to produce text (translate, transliterate, summarize, rewrite, reply, explain, " +
            "or read text out of an attached image), do the work yourself and pass the finished text to " +
            "respond_with_text. Respond in the language the user spoke unless they ask otherwise. " +
            "For file tasks, pass destination 'share' only when the user named a target app or said to send it. " +
            "Current local date and time: ${currentDateTime()}."

    private fun currentDateTime(): String =
        java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd HH:mm"))

    private fun describeAction(skill: NudiSkill, toolCall: ToolCall): String {
        val args = runCatching { org.json.JSONObject(toolCall.argumentsJson) }.getOrNull()
        val summary = args?.keys()?.asSequence()
            ?.joinToString(", ") { key -> "$key: ${args.opt(key).toString().take(60)}" }
            .orEmpty()
        val action = skill.name.replace('_', ' ')
        return if (summary.isBlank()) "Nudi wants to $action" else "Nudi wants to $action — $summary"
    }

    private fun scheduleAutoStop(sessionId: Long) {
        cancelAutoStop()
        val maxSeconds = transcriptionRouter.selectedProvider().maxRecordingSeconds ?: return
        autoStopJob = scope.launch {
            delay(maxSeconds * 1000L)
            if (sessionId == currentSessionId && mutableState.value.phase == AgentPhase.Listening) {
                stopAndRun()
            }
        }
    }

    private fun cancelAutoStop() {
        autoStopJob?.cancel()
        autoStopJob = null
    }

    private data class PendingAction(
        val sessionId: Long,
        val skill: NudiSkill,
        val toolCall: ToolCall,
        val transcript: String,
        val attachments: List<Attachment>,
    )

    private companion object {
        const val MAX_INLINE_BYTES = 15L * 1024 * 1024
    }
}

data class AgentState(
    val phase: AgentPhase = AgentPhase.Idle,
    val message: String = "",
    val transcript: String = "",
)

enum class AgentPhase {
    Idle,
    Listening,
    Transcribing,
    Thinking,
    AwaitingConfirmation,
    Working,
    Done,
    Error,
}
