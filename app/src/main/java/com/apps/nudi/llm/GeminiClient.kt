package com.apps.nudi.llm

import android.util.Base64
import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Gemini Interactions API client. History stays server-side via previous_interaction_id. */
class GeminiClient(
    private val apiKeyStore: ApiKeyStore,
    private val baseUrl: String = GeminiConfig.BASE_URL,
    private val model: String = GeminiConfig.MODEL,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(GeminiConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(GeminiConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(GeminiConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val encodeBase64: (ByteArray) -> String = { bytes ->
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    },
) : LlmClient {
    override fun isConfigured(): Boolean = !apiKeyStore.getKey(ApiProvider.Gemini).isNullOrBlank()

    override fun newConversation(systemInstruction: String, tools: List<ToolSpec>): LlmConversation =
        GeminiConversation(systemInstruction, tools)

    private inner class GeminiConversation(
        private val systemInstruction: String,
        private val tools: List<ToolSpec>,
    ) : LlmConversation {
        private var previousInteractionId: String? = null

        override suspend fun send(parts: List<LlmPart>): LlmResponse = withContext(dispatcher) {
            val apiKey = apiKeyStore.getKey(ApiProvider.Gemini)
                ?: throw LlmException("Add a Gemini API key first")

            val body = JSONObject().apply {
                put("model", model)
                put("input", JSONArray().apply { parts.forEach { put(it.toJson()) } })
                put("system_instruction", systemInstruction)
                if (tools.isNotEmpty()) {
                    put("tools", JSONArray().apply { tools.forEach { put(it.toJson()) } })
                }
                previousInteractionId?.let { put("previous_interaction_id", it) }
            }

            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/" + GeminiConfig.INTERACTIONS_PATH)
                .header("x-goog-api-key", apiKey.trim())
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                execute(request).use { response ->
                    val responseBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw responseError(response.code, responseBody)
                    parseResponse(responseBody)
                }
            } catch (error: LlmException) {
                throw error
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                throw LlmException(readableNetworkError(error), error)
            }
        }

        private fun parseResponse(body: String): LlmResponse {
            try {
                val json = JSONObject(body)
                json.optString("id", "").takeIf { it.isNotBlank() }?.let { previousInteractionId = it }

                var toolCall: ToolCall? = null
                val textPieces = mutableListOf<String>()
                val steps = json.optJSONArray("steps") ?: JSONArray()
                for (index in 0 until steps.length()) {
                    val step = steps.optJSONObject(index) ?: continue
                    when (step.optString("type")) {
                        "function_call" -> if (toolCall == null) {
                            toolCall = ToolCall(
                                id = step.optString("id", ""),
                                name = step.optString("name", ""),
                                argumentsJson = (step.optJSONObject("arguments") ?: JSONObject()).toString(),
                            )
                        }
                        else -> collectText(step, textPieces)
                    }
                }
                json.optString("output_text", "").takeIf { it.isNotBlank() }?.let { textPieces.add(it) }

                return LlmResponse(
                    text = textPieces.joinToString("\n").takeIf { it.isNotBlank() },
                    toolCall = toolCall,
                )
            } catch (error: JSONException) {
                throw LlmException("Gemini returned invalid JSON", error)
            }
        }

        private fun collectText(step: JSONObject, into: MutableList<String>) {
            step.optString("text", "").takeIf { it.isNotBlank() }?.let { into.add(it) }
            val content = step.optJSONArray("content") ?: return
            for (index in 0 until content.length()) {
                val part = content.optJSONObject(index) ?: continue
                part.optString("text", "").takeIf { it.isNotBlank() }?.let { into.add(it) }
            }
        }
    }

    private fun LlmPart.toJson(): JSONObject = when (this) {
        is LlmPart.Text -> JSONObject().put("type", "text").put("text", text)
        is LlmPart.InlineMedia -> JSONObject()
            .put("type", if (mimeType.startsWith("image/")) "image" else "file")
            .put("mime_type", mimeType)
            .put("data", encodeBase64(bytes))
        is LlmPart.ToolResult -> JSONObject()
            .put("type", "function_result")
            .put("id", callId)
            .put("name", name)
            .put("result", resultJson)
    }

    private fun ToolSpec.toJson(): JSONObject = JSONObject()
        .put("type", "function")
        .put("name", name)
        .put("description", description)
        .put("parameters", parameters)

    private suspend fun execute(request: Request): Response = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        try {
            val response = call.execute()
            if (continuation.isActive) continuation.resume(response) else response.close()
        } catch (error: Exception) {
            if (continuation.isActive) continuation.resumeWithException(error)
        }
    }

    private fun responseError(code: Int, body: String): LlmException {
        val preview = body.take(200).ifBlank { "No response body" }
        return when (code) {
            400 -> LlmException("Gemini rejected the request: $preview")
            401, 403 -> LlmException("Gemini API key was rejected")
            429 -> LlmException("Gemini rate limit reached")
            in 500..599 -> LlmException("Gemini is unavailable ($code)")
            else -> LlmException("Gemini request failed ($code): $preview")
        }
    }

    private fun readableNetworkError(error: Exception): String = when (error) {
        is InterruptedIOException -> "Gemini request timed out"
        is UnknownHostException -> "No network connection"
        else -> error.message ?: "Network error"
    }
}
