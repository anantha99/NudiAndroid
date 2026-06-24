package com.apps.unmute.groq

import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface SttClient {
    suspend fun transcribeWav(
        wavBytes: ByteArray,
        apiKey: String,
        language: String = GroqConfig.DEFAULT_LANGUAGE,
    ): GroqTranscription
}

class GroqClient(
    private val baseUrl: String = GroqConfig.BASE_URL,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(GroqConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(GroqConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(GroqConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SttClient {
    suspend fun validateApiKey(apiKey: String): KeyValidationResult = withContext(dispatcher) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) return@withContext KeyValidationResult.Invalid("Key is empty")

        val request = Request.Builder()
            .url(endpoint(GroqConfig.MODELS_PATH))
            .header("Authorization", "Bearer $trimmed")
            .get()
            .build()

        try {
            execute(request).use { response ->
                when {
                    response.isSuccessful -> KeyValidationResult.Valid
                    response.code == 401 -> KeyValidationResult.Invalid("Invalid API key")
                    response.code == 429 -> KeyValidationResult.Invalid("Groq rate limit or no credits")
                    else -> KeyValidationResult.Invalid("Groq returned ${response.code}")
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            KeyValidationResult.Invalid(readableNetworkError(error))
        }
    }

    override suspend fun transcribeWav(
        wavBytes: ByteArray,
        apiKey: String,
        language: String,
    ): GroqTranscription = withContext(dispatcher) {
        if (apiKey.isBlank()) throw GroqException(GroqErrorKind.NoKey, "Add a Groq API key first")
        if (wavBytes.isEmpty()) throw GroqException(GroqErrorKind.InvalidAudio, "Recording was empty")

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "audio.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType()),
            )
            .addFormDataPart("model", GroqConfig.STT_MODEL)
            .addFormDataPart("response_format", GroqConfig.RESPONSE_FORMAT)
            .addFormDataPart("temperature", "0")
            .apply {
                if (language.isNotBlank() && language != "auto") addFormDataPart("language", language)
            }
            .build()

        val request = Request.Builder()
            .url(endpoint(GroqConfig.TRANSCRIPTIONS_PATH))
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(multipart)
            .build()

        try {
            execute(request).use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw responseError(response.code, body)
                parseTranscription(body)
            }
        } catch (error: GroqException) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw GroqException(classifyNetworkError(error), readableNetworkError(error), error)
        }
    }

    private fun endpoint(path: String): String = baseUrl.trimEnd('/') + "/" + path.trimStart('/')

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

    private fun parseTranscription(body: String): GroqTranscription {
        try {
            val json = JSONObject(body)
            val duration = json.optDouble("duration", Double.NaN).takeUnless { it.isNaN() }
            return GroqTranscription(
                text = json.optString("text", ""),
                durationSeconds = duration,
            )
        } catch (error: JSONException) {
            throw GroqException(GroqErrorKind.InvalidResponse, "Groq returned invalid JSON", error)
        }
    }

    private fun responseError(code: Int, body: String): GroqException {
        val preview = body.take(200).ifBlank { "No response body" }
        return when (code) {
            401 -> GroqException(GroqErrorKind.Unauthorized, "Groq API key was rejected")
            429 -> GroqException(GroqErrorKind.RateLimited, "Groq rate limit or no credits")
            in 500..599 -> GroqException(GroqErrorKind.Server, "Groq transcription failed ($code): $preview")
            else -> GroqException(GroqErrorKind.Unknown, "Groq transcription failed ($code): $preview")
        }
    }

    private fun classifyNetworkError(error: Exception): GroqErrorKind = when (error) {
        is InterruptedIOException -> GroqErrorKind.Timeout
        is UnknownHostException -> GroqErrorKind.Offline
        else -> GroqErrorKind.Network
    }

    private fun readableNetworkError(error: Exception): String = when (classifyNetworkError(error)) {
        GroqErrorKind.Timeout -> "Groq request timed out"
        GroqErrorKind.Offline -> "No network connection"
        else -> error.message ?: "Network error"
    }
}

data class GroqTranscription(
    val text: String,
    val durationSeconds: Double?,
)

sealed interface KeyValidationResult {
    data object Valid : KeyValidationResult
    data class Invalid(val reason: String) : KeyValidationResult
}

enum class GroqErrorKind {
    NoKey,
    Unauthorized,
    RateLimited,
    Timeout,
    Offline,
    Network,
    Server,
    InvalidAudio,
    InvalidResponse,
    Unknown,
}

class GroqException(
    val kind: GroqErrorKind,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
