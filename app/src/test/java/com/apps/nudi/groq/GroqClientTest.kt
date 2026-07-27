package com.apps.nudi.groq

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GroqClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: GroqClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = GroqClient(baseUrl = server.url("/openai/v1/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun transcribeWav_sendsGroqMultipartRequest() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"text":"hello world","duration":1.5}"""))

        val result = client.transcribeWav(byteArrayOf(1, 2, 3), "gsk_test")

        assertEquals("hello world", result.text)
        assertEquals(1.5, result.durationSeconds ?: 0.0, 0.0)

        val request = server.takeRequest()
        assertEquals("/openai/v1/audio/transcriptions", request.path)
        assertEquals("Bearer gsk_test", request.getHeader("Authorization"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("name=\"file\"; filename=\"audio.wav\""))
        assertTrue(body.contains("Content-Type: audio/wav"))
        assertTrue(body.contains("name=\"model\""))
        assertTrue(body.contains(GroqConfig.STT_MODEL))
        assertTrue(body.contains("name=\"response_format\""))
        assertTrue(body.contains(GroqConfig.RESPONSE_FORMAT))
        assertTrue(body.contains("name=\"temperature\""))
        // Default language is now auto-detect, so no language field is sent.
        assertTrue(!body.contains("name=\"language\""))
    }

    @Test
    fun transcribeWav_sendsLanguageWhenProvided() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"text":"hello"}"""))

        client.transcribeWav(byteArrayOf(1, 2, 3), "gsk_test", language = "kn")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("name=\"language\""))
        assertTrue(body.contains("kn"))
    }

    @Test
    fun transcribeWav_mapsUnauthorizedResponse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("bad key"))

        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), "bad")
        } catch (error: GroqException) {
            assertEquals(GroqErrorKind.Unauthorized, error.kind)
            return@runBlocking
        }

        throw AssertionError("Expected GroqException")
    }

    @Test
    fun transcribeWav_mapsRateLimitResponse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limited"))

        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), "gsk_test")
        } catch (error: GroqException) {
            assertEquals(GroqErrorKind.RateLimited, error.kind)
            return@runBlocking
        }

        throw AssertionError("Expected GroqException")
    }

    @Test
    fun transcribeWav_rejectsBlankKeyBeforeNetworkCall() = runBlocking {
        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), " ")
        } catch (error: GroqException) {
            assertEquals(GroqErrorKind.NoKey, error.kind)
            assertEquals(0, server.requestCount)
            return@runBlocking
        }

        throw AssertionError("Expected GroqException")
    }

    @Test
    fun transcribeWav_omitsLanguageWhenAuto() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"text":"hello"}"""))

        client.transcribeWav(byteArrayOf(1, 2, 3), "gsk_test", language = "auto")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(!body.contains("name=\"language\""))
    }

    @Test
    fun transcribeWav_mapsInvalidJson() = runBlocking {
        server.enqueue(MockResponse().setBody("not-json"))

        try {
            client.transcribeWav(byteArrayOf(1, 2, 3), "gsk_test")
        } catch (error: GroqException) {
            assertEquals(GroqErrorKind.InvalidResponse, error.kind)
            return@runBlocking
        }

        throw AssertionError("Expected GroqException")
    }

    @Test
    fun validateApiKey_usesModelsEndpoint() = runBlocking {
        server.enqueue(MockResponse().setBody("{}"))

        val result = client.validateApiKey("gsk_test")

        assertEquals(KeyValidationResult.Valid, result)
        val request = server.takeRequest()
        assertEquals("/openai/v1/models", request.path)
        assertEquals("Bearer gsk_test", request.getHeader("Authorization"))
    }

    @Test
    fun validateApiKey_mapsUnauthorizedResponse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))

        val result = client.validateApiKey("bad")

        assertEquals(KeyValidationResult.Invalid("Invalid API key"), result)
    }
}
