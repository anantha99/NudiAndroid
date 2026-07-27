package com.apps.nudi.sarvam

import com.apps.nudi.transcription.TranscriptionErrorKind
import com.apps.nudi.transcription.TranscriptionException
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
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SarvamClient(
    private val baseUrl: String = SarvamConfig.BASE_URL,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(SarvamConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(SarvamConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(SarvamConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun transcribeWav(
        wavBytes: ByteArray,
        apiKey: String,
        languageCode: String? = null,
    ): SarvamTranscription = withContext(dispatcher) {
        if (apiKey.isBlank()) throw TranscriptionException(TranscriptionErrorKind.NoKey, "Add a Sarvam API key first")
        if (wavBytes.isEmpty()) throw TranscriptionException(TranscriptionErrorKind.InvalidAudio, "Recording was empty")

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "audio.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType()),
            )
            .addFormDataPart("model", SarvamConfig.STT_MODEL)
            .addFormDataPart("mode", SarvamConfig.STT_MODE)
            .apply {
                if (!languageCode.isNullOrBlank()) addFormDataPart("language_code", languageCode)
            }
            .build()

        val request = Request.Builder()
            .url(endpoint(SarvamConfig.TRANSCRIPTIONS_PATH))
            .header("api-subscription-key", apiKey.trim())
            .post(multipart)
            .build()

        try {
            execute(request).use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw responseError(response.code, body)
                parseTranscription(body)
            }
        } catch (error: TranscriptionException) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw TranscriptionException(classifyNetworkError(error), readableNetworkError(error), error)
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

    private fun parseTranscription(body: String): SarvamTranscription {
        try {
            val json = JSONObject(body)
            return SarvamTranscription(
                text = json.optString("transcript", ""),
                languageCode = json.optString("language_code", "").takeIf { it.isNotBlank() },
                requestId = json.optString("request_id", "").takeIf { it.isNotBlank() },
            )
        } catch (error: JSONException) {
            throw TranscriptionException(TranscriptionErrorKind.InvalidResponse, "Sarvam returned invalid JSON", error)
        }
    }

    private fun responseError(code: Int, body: String): TranscriptionException {
        val preview = body.take(200).ifBlank { "No response body" }
        return when (code) {
            401, 403 -> TranscriptionException(TranscriptionErrorKind.Unauthorized, "Sarvam API key was rejected")
            429 -> TranscriptionException(TranscriptionErrorKind.RateLimited, "Sarvam rate limit or no credits")
            in 500..599 -> TranscriptionException(TranscriptionErrorKind.Server, "Sarvam transcription failed ($code): $preview")
            else -> TranscriptionException(TranscriptionErrorKind.Unknown, "Sarvam transcription failed ($code): $preview")
        }
    }

    private fun classifyNetworkError(error: Exception): TranscriptionErrorKind = when (error) {
        is InterruptedIOException -> TranscriptionErrorKind.Timeout
        is UnknownHostException -> TranscriptionErrorKind.Offline
        else -> TranscriptionErrorKind.Network
    }

    private fun readableNetworkError(error: Exception): String = when (classifyNetworkError(error)) {
        TranscriptionErrorKind.Timeout -> "Sarvam request timed out"
        TranscriptionErrorKind.Offline -> "No network connection"
        else -> error.message ?: "Network error"
    }
}

data class SarvamTranscription(
    val text: String,
    val languageCode: String?,
    val requestId: String?,
)
