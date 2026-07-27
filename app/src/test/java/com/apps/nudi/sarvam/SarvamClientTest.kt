package com.apps.nudi.sarvam

import com.apps.nudi.transcription.TranscriptionErrorKind
import com.apps.nudi.transcription.TranscriptionException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SarvamClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: SarvamClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = SarvamClient(baseUrl = server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun transcribeWav_sendsSarvamMultipartRequest() = runBlocking {
        server.enqueue(
            MockResponse().setBody("""{"request_id":"req_1","transcript":"ನಮಸ್ಕಾರ","language_code":"kn-IN"}"""),
        )

        val result = client.transcribeWav(byteArrayOf(1, 2, 3), "sk_test")

        assertEquals("ನಮಸ್ಕಾರ", result.text)
        assertEquals("kn-IN", result.languageCode)
        assertEquals("req_1", result.requestId)

        val request = server.takeRequest()
        assertEquals("/speech-to-text", request.path)
        assertEquals("sk_test", request.getHeader("api-subscription-key"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("name=\"file\"; filename=\"audio.wav\""))
        assertTrue(body.contains("Content-Type: audio/wav"))
        assertTrue(body.contains("name=\"model\""))
        assertTrue(body.contains(SarvamConfig.STT_MODEL))
        assertTrue(body.contains("name=\"mode\""))
        assertTrue(body.contains(SarvamConfig.STT_MODE))
        assertTrue(!body.contains("name=\"language_code\""))
    }

    @Test
    fun transcribeWav_sendsLanguageCodeWhenProvided() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"transcript":"hello"}"""))

        client.transcribeWav(byteArrayOf(1, 2, 3), "sk_test", languageCode = "kn-IN")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("name=\"language_code\""))
        assertTrue(body.contains("kn-IN"))
    }

    @Test
    fun transcribeWav_mapsUnauthorizedResponse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))

        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), "bad")
        } catch (error: TranscriptionException) {
            assertEquals(TranscriptionErrorKind.Unauthorized, error.kind)
            return@runBlocking
        }

        throw AssertionError("Expected TranscriptionException")
    }

    @Test
    fun transcribeWav_mapsRateLimitResponse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limited"))

        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), "sk_test")
        } catch (error: TranscriptionException) {
            assertEquals(TranscriptionErrorKind.RateLimited, error.kind)
            return@runBlocking
        }

        throw AssertionError("Expected TranscriptionException")
    }

    @Test
    fun transcribeWav_rejectsBlankKeyBeforeNetworkCall() = runBlocking {
        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), " ")
        } catch (error: TranscriptionException) {
            assertEquals(TranscriptionErrorKind.NoKey, error.kind)
            assertEquals(0, server.requestCount)
            return@runBlocking
        }

        throw AssertionError("Expected TranscriptionException")
    }

    @Test
    fun transcribeWav_rejectsEmptyAudioBeforeNetworkCall() = runBlocking {
        try {
            client.transcribeWav(ByteArray(0), "sk_test")
        } catch (error: TranscriptionException) {
            assertEquals(TranscriptionErrorKind.InvalidAudio, error.kind)
            assertEquals(0, server.requestCount)
            return@runBlocking
        }

        throw AssertionError("Expected TranscriptionException")
    }

    @Test
    fun transcribeWav_mapsInvalidJson() = runBlocking {
        server.enqueue(MockResponse().setBody("not-json"))

        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), "sk_test")
        } catch (error: TranscriptionException) {
            assertEquals(TranscriptionErrorKind.InvalidResponse, error.kind)
            return@runBlocking
        }

        throw AssertionError("Expected TranscriptionException")
    }
}
