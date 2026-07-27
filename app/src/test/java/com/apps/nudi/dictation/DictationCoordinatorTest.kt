package com.apps.nudi.dictation

import com.apps.nudi.audio.AudioRecorder
import com.apps.nudi.audio.RecordedAudio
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DictationCoordinatorTest {
    @Test
    fun stopAndTranscribe_insertsSuccessfulTranscriptWithoutClipboardFallback() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "hello"),
            injector = FakeTextInjector(TextInjectionResult(TextInjectionOutcome.InsertedWithSetText, "Inserted")),
        )

        coordinator.startRecording()
        coordinator.stopAndTranscribe()
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)
        assertEquals("Inserted", coordinator.state.value.message)
        assertEquals("hello", coordinator.state.value.transcript)
    }

    @Test
    fun stopAndTranscribe_doesNotAutoCopyWhenNoFocusedField() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "fallback text"),
            injector = FakeTextInjector(TextInjectionResult(TextInjectionOutcome.NoFocusedField, "No focused field")),
        )

        coordinator.startRecording()
        coordinator.stopAndTranscribe()
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)
        assertEquals("No focused field", coordinator.state.value.message)
    }

    @Test
    fun stopAndTranscribe_doesNotCopySecureFieldTranscript() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "secret"),
            injector = FakeTextInjector(TextInjectionResult(TextInjectionOutcome.SecureField, "Secure fields are not supported")),
        )

        coordinator.startRecording()
        coordinator.stopAndTranscribe()
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)
        assertEquals("Secure fields are not supported", coordinator.state.value.message)
    }

    @Test
    fun stopAndTranscribe_doesNotCopyWhenInjectorAlreadyCopiedForPasteFallback() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "pasted text"),
            injector = FakeTextInjector(
                TextInjectionResult(
                    TextInjectionOutcome.CopiedToClipboardFallback,
                    "Copied — paste manually",
                    copiedToClipboard = true,
                ),
            ),
        )

        coordinator.startRecording()
        coordinator.stopAndTranscribe()
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)
        assertEquals("Copied — paste manually", coordinator.state.value.message)
    }

    @Test
    fun stopAndTranscribe_resetsSuccessToIdleAfterConfirmationWindow() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "hello"),
            injector = FakeTextInjector(TextInjectionResult(TextInjectionOutcome.InsertedWithSetText, "Inserted")),
        )

        coordinator.startRecording()
        coordinator.stopAndTranscribe()
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)

        advanceTimeBy(1_200)
        runCurrent()

        assertEquals(DictationPhase.Idle, coordinator.state.value.phase)
        assertEquals("Ready", coordinator.state.value.message)
        assertEquals("", coordinator.state.value.transcript)
    }

    @Test
    fun stopAndTranscribe_blankTranscriptBecomesError() = runTest {
        val coordinator = coordinator(onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "  "))

        coordinator.startRecording()
        coordinator.stopAndTranscribe()
        advanceUntilIdle()

        assertEquals(DictationPhase.Error, coordinator.state.value.phase)
        assertEquals("Didn't catch that", coordinator.state.value.message)
    }

    @Test
    fun startRecording_onlineModeRequiresApiKey() = runTest {
        val coordinator = coordinator(
            mode = TranscriptionMode.Online,
            apiKey = null,
            onlineProvider = FakeTranscriptionProvider(
                mode = TranscriptionMode.Online,
                text = "",
                readiness = ProviderReadiness.NotReady("Add a Groq API key first"),
            ),
        )

        coordinator.startRecording()

        assertEquals(DictationPhase.Error, coordinator.state.value.phase)
        assertEquals("Add a Groq API key first", coordinator.state.value.message)
    }

    @Test
    fun startRecording_offlineModeDoesNotRequireApiKeyWhenReady() = runTest {
        val coordinator = coordinator(
            mode = TranscriptionMode.Offline,
            apiKey = null,
            offlineProvider = FakeTranscriptionProvider(TranscriptionMode.Offline, "local transcript"),
        )

        coordinator.startRecording()

        assertEquals(DictationPhase.Recording, coordinator.state.value.phase)
    }

    @Test
    fun startRecording_offlineModeBlocksWhenModelMissing() = runTest {
        val coordinator = coordinator(
            mode = TranscriptionMode.Offline,
            apiKey = null,
            offlineProvider = FakeTranscriptionProvider(
                mode = TranscriptionMode.Offline,
                text = "",
                readiness = ProviderReadiness.NotReady("Install offline model first"),
            ),
        )

        coordinator.startRecording()

        assertEquals(DictationPhase.Error, coordinator.state.value.phase)
        assertEquals("Install offline model first", coordinator.state.value.message)
    }

    @Test
    fun stopAndTranscribe_usesProviderSelectedWhenRecordingStarted() = runTest {
        val settingsStore = FakeTranscriptionSettingsStore(TranscriptionMode.Offline)
        val coordinator = DictationCoordinator(
            audioRecorder = FakeAudioRecorder(),
            transcriptionRouter = TranscriptionRouter(
                settingsStore = settingsStore,
                apiKeyStore = FakeApiKeyStore("gsk_test"),
                sarvamProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "sarvam transcript"),
                groqProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "online transcript"),
                offlineProvider = FakeTranscriptionProvider(TranscriptionMode.Offline, "offline transcript"),
            ),
            textInjector = FakeTextInjector(TextInjectionResult(TextInjectionOutcome.InsertedWithSetText, "Inserted")),
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
        )

        coordinator.startRecording()
        settingsStore.saveMode(TranscriptionMode.Online)
        coordinator.stopAndTranscribe()
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)
        assertEquals("offline transcript", coordinator.state.value.transcript)
    }

    @Test
    fun startRecording_autoStopsAtProviderCapKeepingAudio() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "capped transcript", maxRecordingSeconds = 29),
        )

        coordinator.startRecording()
        assertEquals(DictationPhase.Recording, coordinator.state.value.phase)

        advanceTimeBy(29_000L)
        runCurrent()

        assertEquals(DictationPhase.Success, coordinator.state.value.phase)
        assertEquals("capped transcript", coordinator.state.value.transcript)
    }

    @Test
    fun startRecording_noAutoStopWithoutProviderCap() = runTest {
        val coordinator = coordinator(
            onlineProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "hello"),
        )

        coordinator.startRecording()
        advanceTimeBy(120_000L)
        runCurrent()

        assertEquals(DictationPhase.Recording, coordinator.state.value.phase)
        coordinator.cancelRecording()
    }

    private fun kotlinx.coroutines.test.TestScope.coordinator(
        mode: TranscriptionMode? = TranscriptionMode.Online,
        apiKey: String? = "gsk_test",
        onlineProvider: TranscriptionProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "hello"),
        offlineProvider: TranscriptionProvider = FakeTranscriptionProvider(TranscriptionMode.Offline, "hello"),
        injector: TextInjector = FakeTextInjector(TextInjectionResult(TextInjectionOutcome.InsertedWithSetText, "Inserted")),
    ): DictationCoordinator {
        val settingsStore = FakeTranscriptionSettingsStore(mode)
        val keyStore = FakeApiKeyStore(apiKey)
        return DictationCoordinator(
            audioRecorder = FakeAudioRecorder(),
            transcriptionRouter = TranscriptionRouter(
                settingsStore = settingsStore,
                apiKeyStore = keyStore,
                sarvamProvider = FakeTranscriptionProvider(TranscriptionMode.Online, "sarvam"),
                groqProvider = onlineProvider,
                offlineProvider = offlineProvider,
            ),
            textInjector = injector,
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
        )
    }

    private class FakeApiKeyStore(private val key: String?) : ApiKeyStore {
        override fun getKey(provider: ApiProvider): String? = if (provider == ApiProvider.Groq) key else null
        override fun saveKey(provider: ApiProvider, key: String) = Unit
        override fun clearKey(provider: ApiProvider) = Unit
        override fun maskedKey(provider: ApiProvider): String? = getKey(provider)
    }

    private class FakeTranscriptionSettingsStore(
        private var mode: TranscriptionMode?,
    ) : TranscriptionSettingsStore {
        private var offlineModel = WhisperModel.SmallEnglish
        override fun getMode(): TranscriptionMode? = mode
        override fun saveMode(mode: TranscriptionMode) {
            this.mode = mode
        }
        override fun getEngine(): SttEngine? = null
        override fun saveEngine(engine: SttEngine) = Unit
        override fun getSpeechLanguage(): SpeechLanguage = SpeechLanguage.Auto
        override fun saveSpeechLanguage(language: SpeechLanguage) = Unit
        override fun getOfflineModel(): WhisperModel = offlineModel
        override fun saveOfflineModel(model: WhisperModel) {
            offlineModel = model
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

    private class FakeTranscriptionProvider(
        override val mode: TranscriptionMode,
        private val text: String,
        private val readiness: ProviderReadiness = ProviderReadiness.Ready,
        override val maxRecordingSeconds: Int? = null,
    ) : TranscriptionProvider {
        override fun readiness(): ProviderReadiness = readiness
        override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult =
            TranscriptionResult(text = text, durationSeconds = 1.0)
    }

    private class FakeTextInjector(private val result: TextInjectionResult) : TextInjector {
        override fun injectText(text: String): TextInjectionResult = result
    }
}
