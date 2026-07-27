package com.apps.nudi.whisper

import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.transcription.TranscriptionErrorKind
import com.apps.nudi.transcription.TranscriptionMode
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperCppTranscriptionClientTest {
    @Test
    fun readiness_reportsRuntimeUnavailableBeforeModelState() {
        val client = WhisperCppTranscriptionClient(
            settingsStore = FakeSettingsStore(),
            modelManager = WhisperModelManager(Files.createTempDirectory("nudi-models").toFile()),
            native = UnavailableWhisperNative("native missing"),
        )

        val readiness = client.readiness()

        assertFalse(readiness.ready)
        assertEquals("native missing", readiness.message)
    }

    @Test
    fun readiness_reportsReadyWhenRuntimeAndVerifiedModelExist() {
        val directory = Files.createTempDirectory("nudi-models").toFile()
        val manager = WhisperModelManager(directory)
        manager.ensureModelDirectory()
        manager.modelFile(WhisperModel.SmallEnglish).writeBytes(byteArrayOf(1, 2, 3))
        manager.verifiedMarkerFile(WhisperModel.SmallEnglish).writeText("${WhisperModel.SmallEnglish.sha1}:3")
        val client = WhisperCppTranscriptionClient(
            settingsStore = FakeSettingsStore(),
            modelManager = manager,
            native = FakeAvailableNative(),
        )

        assertTrue(client.readiness().ready)
    }

    @Test
    fun readiness_reportsModelMissingWhenRuntimeAvailableButModelMissing() {
        val client = WhisperCppTranscriptionClient(
            settingsStore = FakeSettingsStore(),
            modelManager = WhisperModelManager(Files.createTempDirectory("nudi-models").toFile()),
            native = FakeAvailableNative(),
        )

        val readiness = client.readiness()

        assertFalse(readiness.ready)
        assertEquals(TranscriptionErrorKind.ModelMissing, (readiness as com.apps.nudi.transcription.ProviderReadiness.NotReady).kind)
    }

    private class FakeSettingsStore : TranscriptionSettingsStore {
        override fun getMode(): TranscriptionMode? = TranscriptionMode.Offline
        override fun saveMode(mode: TranscriptionMode) = Unit
        override fun getEngine(): com.apps.nudi.transcription.SttEngine? = com.apps.nudi.transcription.SttEngine.OfflineWhisper
        override fun saveEngine(engine: com.apps.nudi.transcription.SttEngine) = Unit
        override fun getSpeechLanguage(): com.apps.nudi.transcription.SpeechLanguage = com.apps.nudi.transcription.SpeechLanguage.Auto
        override fun saveSpeechLanguage(language: com.apps.nudi.transcription.SpeechLanguage) = Unit
        override fun getOfflineModel(): WhisperModel = WhisperModel.SmallEnglish
        override fun saveOfflineModel(model: WhisperModel) = Unit
    }

    private class FakeAvailableNative : WhisperNative {
        override val isAvailable: Boolean = true
        override val unavailableReason: String? = null
        override suspend fun transcribe(modelPath: String, pcm16: ByteArray, sampleRate: Int, language: String): String = "hello"
        override fun cancel() = Unit
    }
}
