package com.apps.nudi.transcription

import com.apps.nudi.audio.RecordedAudio
import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.whisper.WhisperModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TranscriptionRouterTest {
    @Test
    fun selectedEngine_prefersStoredEngine() {
        val router = router(engine = SttEngine.Groq, sarvamKey = "sk_test", groqKey = "gsk_test")

        assertEquals(SttEngine.Groq, router.selectedEngine())
    }

    @Test
    fun selectedEngine_mapsLegacyOnlineModeToGroq() {
        val router = router(engine = null, mode = TranscriptionMode.Online, sarvamKey = "sk_test")

        assertEquals(SttEngine.Groq, router.selectedEngine())
    }

    @Test
    fun selectedEngine_mapsLegacyOfflineModeToWhisper() {
        val router = router(engine = null, mode = TranscriptionMode.Offline, groqKey = "gsk_test")

        assertEquals(SttEngine.OfflineWhisper, router.selectedEngine())
    }

    @Test
    fun selectedEngine_defaultsToSarvamWhenSarvamKeyExists() {
        val router = router(engine = null, mode = null, sarvamKey = "sk_test", groqKey = "gsk_test")

        assertEquals(SttEngine.Sarvam, router.selectedEngine())
    }

    @Test
    fun selectedEngine_defaultsToGroqWhenOnlyGroqKeyExists() {
        val router = router(engine = null, mode = null, groqKey = "gsk_test")

        assertEquals(SttEngine.Groq, router.selectedEngine())
    }

    @Test
    fun selectedEngine_defaultsToOfflineWithoutKeys() {
        val router = router(engine = null, mode = null, groqKey = null)

        assertEquals(SttEngine.OfflineWhisper, router.selectedEngine())
        assertEquals(TranscriptionMode.Offline, router.selectedMode())
    }

    @Test
    fun readiness_usesSelectedProvider() {
        val router = router(
            engine = SttEngine.OfflineWhisper,
            offlineReadiness = ProviderReadiness.NotReady("Install offline model first"),
        )

        val readiness = router.readiness()

        assertFalse(readiness.ready)
        assertEquals("Install offline model first", readiness.message)
    }

    @Test
    fun transcribe_sarvamEngineCallsOnlySarvamProvider() = runBlocking {
        val sarvam = FakeProvider(TranscriptionMode.Online, "sarvam")
        val groq = FakeProvider(TranscriptionMode.Online, "groq")
        val offline = FakeProvider(TranscriptionMode.Offline, "offline")
        val router = router(engine = SttEngine.Sarvam, sarvamProvider = sarvam, groqProvider = groq, offlineProvider = offline)

        val result = router.transcribe(TranscriptionRequest(RecordedAudio(byteArrayOf(1), 16_000)))

        assertEquals("sarvam", result.text)
        assertEquals(1, sarvam.calls)
        assertEquals(0, groq.calls)
        assertEquals(0, offline.calls)
    }

    @Test
    fun transcribe_offlineEngineCallsOnlyOfflineProvider() = runBlocking {
        val groq = FakeProvider(TranscriptionMode.Online, "groq")
        val offline = FakeProvider(TranscriptionMode.Offline, "offline")
        val router = router(engine = SttEngine.OfflineWhisper, groqProvider = groq, offlineProvider = offline)

        val result = router.transcribe(TranscriptionRequest(RecordedAudio(byteArrayOf(1), 16_000)))

        assertEquals("offline", result.text)
        assertEquals(0, groq.calls)
        assertEquals(1, offline.calls)
    }

    @Test
    fun transcribe_notReadyThrowsActionableError() = runBlocking {
        val router = router(
            engine = SttEngine.OfflineWhisper,
            offlineReadiness = ProviderReadiness.NotReady("Install offline model first", TranscriptionErrorKind.ModelMissing),
        )

        try {
            router.transcribe(TranscriptionRequest(RecordedAudio(byteArrayOf(1), 16_000)))
        } catch (error: TranscriptionException) {
            assertEquals(TranscriptionErrorKind.ModelMissing, error.kind)
            assertEquals("Install offline model first", error.message)
            return@runBlocking
        }

        throw AssertionError("Expected TranscriptionException")
    }

    private fun router(
        engine: SttEngine?,
        mode: TranscriptionMode? = null,
        sarvamKey: String? = null,
        groqKey: String? = "gsk_test",
        offlineReadiness: ProviderReadiness = ProviderReadiness.Ready,
        sarvamProvider: FakeProvider = FakeProvider(TranscriptionMode.Online, "sarvam"),
        groqProvider: FakeProvider = FakeProvider(TranscriptionMode.Online, "groq"),
        offlineProvider: FakeProvider = FakeProvider(TranscriptionMode.Offline, "offline", offlineReadiness),
    ): TranscriptionRouter = TranscriptionRouter(
        settingsStore = FakeSettingsStore(mode, engine),
        apiKeyStore = FakeApiKeyStore(groqKey = groqKey, sarvamKey = sarvamKey),
        sarvamProvider = sarvamProvider,
        groqProvider = groqProvider,
        offlineProvider = offlineProvider,
    )

    private class FakeApiKeyStore(
        private val groqKey: String? = null,
        private val sarvamKey: String? = null,
        private val geminiKey: String? = null,
    ) : ApiKeyStore {
        override fun getKey(provider: ApiProvider): String? = when (provider) {
            ApiProvider.Groq -> groqKey
            ApiProvider.Sarvam -> sarvamKey
            ApiProvider.Gemini -> geminiKey
        }

        override fun saveKey(provider: ApiProvider, key: String) = Unit
        override fun clearKey(provider: ApiProvider) = Unit
        override fun maskedKey(provider: ApiProvider): String? = getKey(provider)
    }

    private class FakeSettingsStore(
        private val mode: TranscriptionMode?,
        private val engine: SttEngine?,
    ) : TranscriptionSettingsStore {
        override fun getMode(): TranscriptionMode? = mode
        override fun saveMode(mode: TranscriptionMode) = Unit
        override fun getEngine(): SttEngine? = engine
        override fun saveEngine(engine: SttEngine) = Unit
        override fun getSpeechLanguage(): SpeechLanguage = SpeechLanguage.Auto
        override fun saveSpeechLanguage(language: SpeechLanguage) = Unit
        override fun getOfflineModel(): WhisperModel = WhisperModel.SmallEnglish
        override fun saveOfflineModel(model: WhisperModel) = Unit
    }

    private class FakeProvider(
        override val mode: TranscriptionMode,
        private val text: String,
        private val readiness: ProviderReadiness = ProviderReadiness.Ready,
    ) : TranscriptionProvider {
        var calls = 0
            private set

        override fun readiness(): ProviderReadiness = readiness
        override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult {
            calls += 1
            return TranscriptionResult(text = text)
        }
    }
}
