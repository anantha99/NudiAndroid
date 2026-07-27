package com.apps.nudi.llm

import org.json.JSONObject

/**
 * Provider-neutral chat surface for the agent. Conversation state lives inside the
 * [LlmConversation] because backends carry it differently: Gemini threads a server-side
 * interaction id, an OpenAI-style backend resends the message list.
 */
interface LlmClient {
    fun isConfigured(): Boolean
    fun newConversation(systemInstruction: String, tools: List<ToolSpec>): LlmConversation
}

interface LlmConversation {
    suspend fun send(parts: List<LlmPart>): LlmResponse
}

sealed interface LlmPart {
    data class Text(val text: String) : LlmPart
    data class InlineMedia(val mimeType: String, val bytes: ByteArray) : LlmPart
    data class ToolResult(val callId: String, val name: String, val resultJson: String) : LlmPart
}

data class ToolSpec(
    val name: String,
    val description: String,
    /** JSON Schema for the tool's arguments. */
    val parameters: JSONObject,
)

data class ToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

data class LlmResponse(
    val text: String?,
    val toolCall: ToolCall?,
)

class LlmException(override val message: String, cause: Throwable? = null) : Exception(message, cause)
