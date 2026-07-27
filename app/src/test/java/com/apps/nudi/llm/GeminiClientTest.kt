package com.apps.nudi.llm

import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: GeminiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = GeminiClient(
            apiKeyStore = FakeApiKeyStore("AIza-test"),
            baseUrl = server.url("/").toString(),
            encodeBase64 = { bytes -> java.util.Base64.getEncoder().encodeToString(bytes) },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun send_buildsInteractionsRequest() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"id":"int_1","steps":[{"type":"model_output","content":[{"type":"text","text":"hello back"}]}]}""",
            ),
        )

        val conversation = client.newConversation("system prompt", listOf(toolSpec()))
        val response = conversation.send(
            listOf(
                LlmPart.Text("user words"),
                LlmPart.InlineMedia("image/jpeg", byteArrayOf(1, 2, 3)),
            ),
        )

        assertEquals("hello back", response.text)
        assertNull(response.toolCall)

        val request = server.takeRequest()
        assertEquals("/v1beta/interactions", request.path)
        assertEquals("AIza-test", request.getHeader("x-goog-api-key"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals(GeminiConfig.MODEL, body.getString("model"))
        assertEquals("system prompt", body.getString("system_instruction"))
        assertEquals("user words", body.getJSONArray("input").getJSONObject(0).getString("text"))
        assertEquals("image", body.getJSONArray("input").getJSONObject(1).getString("type"))
        assertEquals("respond_with_text", body.getJSONArray("tools").getJSONObject(0).getString("name"))
        assertTrue(!body.has("previous_interaction_id"))
    }

    @Test
    fun send_parsesFunctionCallStep() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"id":"int_1","steps":[{"type":"function_call","id":"call_1","name":"respond_with_text","arguments":{"text":"nam"}}]}""",
            ),
        )

        val response = client.newConversation("s", listOf(toolSpec())).send(listOf(LlmPart.Text("hi")))

        val call = response.toolCall
        assertEquals("call_1", call?.id)
        assertEquals("respond_with_text", call?.name)
        assertEquals("nam", JSONObject(call!!.argumentsJson).getString("text"))
    }

    @Test
    fun send_threadsPreviousInteractionIdOnSecondTurn() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"id":"int_1","steps":[{"type":"text","text":"first"}]}"""))
        server.enqueue(MockResponse().setBody("""{"id":"int_2","steps":[{"type":"text","text":"second"}]}"""))

        val conversation = client.newConversation("s", emptyList())
        conversation.send(listOf(LlmPart.Text("one")))
        conversation.send(listOf(LlmPart.ToolResult("call_1", "respond_with_text", """{"ok":true}""")))

        server.takeRequest()
        val second = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("int_1", second.getString("previous_interaction_id"))
        assertEquals("function_result", second.getJSONArray("input").getJSONObject(0).getString("type"))
    }

    @Test
    fun send_mapsUnauthorizedResponse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody("denied"))

        try {
            client.newConversation("s", emptyList()).send(listOf(LlmPart.Text("hi")))
        } catch (error: LlmException) {
            assertEquals("Gemini API key was rejected", error.message)
            return@runBlocking
        }

        throw AssertionError("Expected LlmException")
    }

    @Test
    fun send_withoutKeyFailsBeforeNetworkCall() = runBlocking {
        val keyless = GeminiClient(
            apiKeyStore = FakeApiKeyStore(null),
            baseUrl = server.url("/").toString(),
            encodeBase64 = { bytes -> java.util.Base64.getEncoder().encodeToString(bytes) },
        )

        try {
            keyless.newConversation("s", emptyList()).send(listOf(LlmPart.Text("hi")))
        } catch (error: LlmException) {
            assertEquals(0, server.requestCount)
            return@runBlocking
        }

        throw AssertionError("Expected LlmException")
    }

    private fun toolSpec(): ToolSpec = ToolSpec(
        name = "respond_with_text",
        description = "Deliver text",
        parameters = JSONObject("""{"type":"object","properties":{"text":{"type":"string"}}}"""),
    )

    private class FakeApiKeyStore(private val geminiKey: String?) : ApiKeyStore {
        override fun getKey(provider: ApiProvider): String? = if (provider == ApiProvider.Gemini) geminiKey else null
        override fun saveKey(provider: ApiProvider, key: String) = Unit
        override fun clearKey(provider: ApiProvider) = Unit
        override fun maskedKey(provider: ApiProvider): String? = getKey(provider)
    }
}
