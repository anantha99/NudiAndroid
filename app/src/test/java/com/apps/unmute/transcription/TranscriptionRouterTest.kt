package com.apps.unmute.transcription

import com.apps.unmute.audio.RecordedAudio
import com.apps.unmute.settings.ApiKeyStore
import com.apps.unmute.settings.TranscriptionSettingsStore
import com.apps.unmute.whisper.WhisperModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptionRouterTest {
    @Test
    fun selectedMode_defaultsOnlineWhenKeyExists() {
        val router = router(mode = null, apiKey = "gsk_test")

        assertEquals(TranscriptionMode.Online, router.selectedMode())
    }

    @Test
    fun selectedMode_defaultsOfflineWhenNoKeyExists() {
        val router = router(mode = null, apiKey = null)

        assertEquals(TranscriptionMode.Offline, router.selectedMode())
    }

    @Test
    fun readiness_usesSelectedProvider() {
        val router = router(
            mode = TranscriptionMode.Offline,
            offlineReadiness = ProviderReadiness.NotReady("Install offline model first"),
        )

        val readiness = router.readiness()

        assertFalse(readiness.ready)
        assertEquals("Install offline model first", readiness.message)
    }

    @Test
    fun transcribe_offlineModeCallsOnlyOfflineProvider() = runBlocking {
        val online = FakeProvider(TranscriptionMode.Online, "online")
        val offline = FakeProvider(TranscriptionMode.Offline, "offline")
        val router = router(mode = TranscriptionMode.Offline, onlineProvider = online, offlineProvider = offline)

        val result = router.transcribe(TranscriptionRequest(RecordedAudio(byteArrayOf(1), 16_000)))

        assertEquals("offline", result.text)
        assertEquals(0, online.calls)
        assertEquals(1, offline.calls)
    }

    @Test
    fun transcribe_notReadyThrowsActionableError() = runBlocking {
        val router = router(
            mode = TranscriptionMode.Offline,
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
        mode: TranscriptionMode?,
        apiKey: String? = "gsk_test",
        onlineReadiness: ProviderReadiness = ProviderReadiness.Ready,
        offlineReadiness: ProviderReadiness = ProviderReadiness.Ready,
        onlineProvider: FakeProvider = FakeProvider(TranscriptionMode.Online, "online", onlineReadiness),
        offlineProvider: FakeProvider = FakeProvider(TranscriptionMode.Offline, "offline", offlineReadiness),
    ): TranscriptionRouter = TranscriptionRouter(
        settingsStore = FakeSettingsStore(mode),
        apiKeyStore = FakeApiKeyStore(apiKey),
        onlineProvider = onlineProvider,
        offlineProvider = offlineProvider,
    )

    private class FakeApiKeyStore(private val key: String?) : ApiKeyStore {
        override fun getApiKey(): String? = key
        override fun saveApiKey(key: String) = Unit
        override fun clearApiKey() = Unit
        override fun getMaskedKey(): String? = key
    }

    private class FakeSettingsStore(private val mode: TranscriptionMode?) : TranscriptionSettingsStore {
        override fun getMode(): TranscriptionMode? = mode
        override fun saveMode(mode: TranscriptionMode) = Unit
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
