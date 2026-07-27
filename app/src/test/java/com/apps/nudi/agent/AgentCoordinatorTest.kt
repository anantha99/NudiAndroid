package com.apps.nudi.agent

import com.apps.nudi.attach.Attachment
import com.apps.nudi.attach.AttachmentKind
import com.apps.nudi.attach.AttachmentTray
import com.apps.nudi.audio.AudioRecorder
import com.apps.nudi.audio.RecordedAudio
import com.apps.nudi.llm.LlmClient
import com.apps.nudi.llm.LlmConversation
import com.apps.nudi.llm.LlmPart
import com.apps.nudi.llm.LlmResponse
import com.apps.nudi.llm.ToolCall
import com.apps.nudi.llm.ToolSpec
import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.transcription.ProviderReadiness
import com.apps.nudi.transcription.SpeechLanguage
import com.apps.nudi.transcription.SttEngine
import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.transcription.TranscriptionProvider
import com.apps.nudi.transcription.TranscriptionRequest
import com.apps.nudi.transcription.TranscriptionResult
import com.apps.nudi.transcription.TranscriptionRouter
import com.apps.nudi.whisper.WhisperModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentCoordinatorTest {
    @Test
    fun toggle_runsFullPipelineAndClearsTray() = runTest {
        val skill = FakeSkill("respond_with_text")
        val tray = tray()
        tray.add(textAttachment("ctx", "attached words"))
        val coordinator = coordinator(
            llm = FakeLlmClient(LlmResponse(null, ToolCall("c1", "respond_with_text", """{"text":"hi"}"""))),
            skill = skill,
            tray = tray,
        )

        coordinator.toggle()
        assertEquals(AgentPhase.Listening, coordinator.state.value.phase)

        coordinator.toggle()
        runCurrent()

        assertEquals(AgentPhase.Done, coordinator.state.value.phase)
        assertEquals("did respond_with_text", coordinator.state.value.message)
        assertEquals("kannada request", coordinator.state.value.transcript)
        assertEquals(1, skill.calls)
        assertTrue(tray.items.value.isEmpty())
    }

    @Test
    fun startListening_refusesWhileDictationBusy() = runTest {
        val coordinator = coordinator(dictationBusy = { true })

        coordinator.toggle()

        assertEquals(AgentPhase.Error, coordinator.state.value.phase)
        assertEquals("Finish dictation first", coordinator.state.value.message)
    }

    @Test
    fun startListening_requiresConfiguredLlm() = runTest {
        val coordinator = coordinator(llm = FakeLlmClient(configured = false))

        coordinator.toggle()

        assertEquals(AgentPhase.Error, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.message.contains("Gemini"))
    }

    @Test
    fun confirmationSkill_waitsForConfirmThenExecutes() = runTest {
        val skill = FakeSkill("set_alarm", requiresConfirmation = true)
        val coordinator = coordinator(
            llm = FakeLlmClient(LlmResponse(null, ToolCall("c1", "set_alarm", """{"time":"6:00"}"""))),
            skill = skill,
        )

        coordinator.toggle()
        coordinator.toggle()
        runCurrent()

        assertEquals(AgentPhase.AwaitingConfirmation, coordinator.state.value.phase)
        assertEquals(0, skill.calls)

        coordinator.confirmPendingAction()
        runCurrent()

        assertEquals(AgentPhase.Done, coordinator.state.value.phase)
        assertEquals(1, skill.calls)
    }

    @Test
    fun cancel_midThinkingReturnsToIdleWithoutExecuting() = runTest {
        val gate = CompletableDeferred<LlmResponse>()
        val skill = FakeSkill("respond_with_text")
        val coordinator = coordinator(llm = FakeLlmClient(gate = gate), skill = skill)

        coordinator.toggle()
        coordinator.toggle()
        runCurrent()
        assertEquals(AgentPhase.Thinking, coordinator.state.value.phase)

        coordinator.cancel()
        gate.complete(LlmResponse(null, ToolCall("c1", "respond_with_text", "{}")))
        runCurrent()

        assertEquals(AgentPhase.Idle, coordinator.state.value.phase)
        assertEquals(0, skill.calls)
    }

    @Test
    fun listening_autoStopsAtProviderCap() = runTest {
        val coordinator = coordinator(
            llm = FakeLlmClient(LlmResponse(null, ToolCall("c1", "respond_with_text", """{"text":"hi"}"""))),
            maxRecordingSeconds = 29,
        )

        coordinator.toggle()
        assertEquals(AgentPhase.Listening, coordinator.state.value.phase)

        advanceTimeBy(29_000L)
        runCurrent()

        assertEquals(AgentPhase.Done, coordinator.state.value.phase)
    }

    @Test
    fun unknownTool_reportsActionableError() = runTest {
        val coordinator = coordinator(
            llm = FakeLlmClient(LlmResponse(null, ToolCall("c1", "no_such_skill", "{}"))),
        )

        coordinator.toggle()
        coordinator.toggle()
        runCurrent()

        assertEquals(AgentPhase.Error, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.message.contains("no_such_skill"))
    }

    @Test
    fun noToolCall_showsModelTextAsResult() = runTest {
        val coordinator = coordinator(llm = FakeLlmClient(LlmResponse("just an answer", null)))

        coordinator.toggle()
        coordinator.toggle()
        runCurrent()

        assertEquals(AgentPhase.Done, coordinator.state.value.phase)
        assertEquals("just an answer", coordinator.state.value.message)
    }

    private fun TestScope.coordinator(
        llm: FakeLlmClient = FakeLlmClient(LlmResponse("ok", null)),
        skill: FakeSkill = FakeSkill("respond_with_text"),
        tray: AttachmentTray = tray(),
        dictationBusy: () -> Boolean = { false },
        maxRecordingSeconds: Int? = null,
    ): AgentCoordinator = AgentCoordinator(
        audioRecorder = FakeAudioRecorder(),
        transcriptionRouter = TranscriptionRouter(
            settingsStore = FakeSettingsStore(),
            apiKeyStore = FakeApiKeyStore(),
            sarvamProvider = FakeTranscriptionProvider("kannada request", maxRecordingSeconds),
            groqProvider = FakeTranscriptionProvider("kannada request", null),
            offlineProvider = FakeTranscriptionProvider("kannada request", null),
        ),
        llmClient = llm,
        skillRegistry = SkillRegistry(listOf(skill)),
        attachmentTray = tray,
        dictationBusy = dictationBusy,
        scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
    )

    private fun tray(): AttachmentTray = AttachmentTray(clock = { 0L })

    private fun textAttachment(id: String, text: String): Attachment = Attachment(
        id = id,
        kind = AttachmentKind.Text,
        mimeType = "text/plain",
        displayName = id,
        localFile = null,
        text = text,
        sizeBytes = text.length.toLong(),
        sourcePackage = null,
        addedAtMillis = 0L,
    )

    private class FakeLlmClient(
        private val response: LlmResponse = LlmResponse("ok", null),
        private val configured: Boolean = true,
        private val gate: CompletableDeferred<LlmResponse>? = null,
    ) : LlmClient {
        override fun isConfigured(): Boolean = configured
        override fun newConversation(systemInstruction: String, tools: List<ToolSpec>): LlmConversation =
            object : LlmConversation {
                override suspend fun send(parts: List<LlmPart>): LlmResponse = gate?.await() ?: response
            }
    }

    private class FakeSkill(
        override val name: String,
        override val requiresConfirmation: Boolean = false,
    ) : NudiSkill {
        var calls = 0
            private set

        override val description: String = "fake"
        override val parameters: JSONObject = JSONObject("""{"type":"object","properties":{}}""")

        override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
            calls += 1
            return SkillResult("did $name")
        }
    }

    private class FakeAudioRecorder : AudioRecorder {
        override var isRecording: Boolean = false
            private set

        override fun start() {
            isRecording = true
        }

        override suspend fun stop(): RecordedAudio {
            isRecording = false
            return RecordedAudio(byteArrayOf(1, 2, 3), 16_000)
        }

        override fun cancel() {
            isRecording = false
        }
    }

    private class FakeApiKeyStore : ApiKeyStore {
        override fun getKey(provider: ApiProvider): String? = "key"
        override fun saveKey(provider: ApiProvider, key: String) = Unit
        override fun clearKey(provider: ApiProvider) = Unit
        override fun maskedKey(provider: ApiProvider): String? = "key"
    }

    private class FakeSettingsStore : TranscriptionSettingsStore {
        override fun getMode(): TranscriptionMode? = null
        override fun saveMode(mode: TranscriptionMode) = Unit
        override fun getEngine(): SttEngine = SttEngine.Sarvam
        override fun saveEngine(engine: SttEngine) = Unit
        override fun getSpeechLanguage(): SpeechLanguage = SpeechLanguage.Auto
        override fun saveSpeechLanguage(language: SpeechLanguage) = Unit
        override fun getOfflineModel(): WhisperModel = WhisperModel.SmallEnglish
        override fun saveOfflineModel(model: WhisperModel) = Unit
    }

    private class FakeTranscriptionProvider(
        private val text: String,
        override val maxRecordingSeconds: Int?,
    ) : TranscriptionProvider {
        override val mode: TranscriptionMode = TranscriptionMode.Online
        override fun readiness(): ProviderReadiness = ProviderReadiness.Ready
        override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult =
            TranscriptionResult(text = text)
    }
}
