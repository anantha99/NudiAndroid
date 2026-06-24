package com.apps.unmute.whisper

import android.content.Context
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class WhisperModelManager(
    private val modelDirectory: File,
    private val client: OkHttpClient = OkHttpClient(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, MODEL_DIR))

    fun state(model: WhisperModel): WhisperModelState {
        val file = modelFile(model)
        val verifiedMarker = verifiedMarkerFile(model)
        return when {
            !file.exists() -> WhisperModelState.NotInstalled
            !file.isFile || file.length() <= 0L -> WhisperModelState.Corrupt
            !verifiedMarker.exists() -> WhisperModelState.Corrupt
            !isVerifiedMarkerValid(verifiedMarker, model, file) -> WhisperModelState.Corrupt
            else -> WhisperModelState.Installed(path = file.absolutePath, sizeBytes = file.length())
        }
    }

    fun modelFile(model: WhisperModel): File = File(modelDirectory, model.fileName)

    fun verifiedMarkerFile(model: WhisperModel): File = File(modelDirectory, "${model.fileName}.sha1")

    fun ensureModelDirectory(): File = modelDirectory.apply { mkdirs() }

    suspend fun download(model: WhisperModel, onProgress: (WhisperModelDownloadProgress) -> Unit = {}) = withContext(dispatcher) {
        ensureModelDirectory()
        val target = modelFile(model)
        val marker = verifiedMarkerFile(model)
        val temp = File(modelDirectory, "${model.fileName}.download")
        val request = Request.Builder().url(model.downloadUrl).get().build()
        val call = client.newCall(request)
        var completed = false
        val cancellationHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("Model download failed (${response.code})")
                val body = response.body ?: throw IOException("Model download returned no body")
                val contentLength = body.contentLength()
                if (contentLength > 0 && modelDirectory.usableSpace < contentLength) {
                    throw IOException("Not enough storage for offline model")
                }

                temp.outputStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var downloaded = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(WhisperModelDownloadProgress(downloaded, contentLength.takeIf { it > 0 }))
                        }
                    }
                }
            }

            coroutineContext.ensureActive()
            val actualSha1 = sha1(temp)
            coroutineContext.ensureActive()
            if (!actualSha1.equals(model.sha1, ignoreCase = true)) {
                throw IOException("Downloaded model failed integrity check")
            }

            coroutineContext.ensureActive()
            if (target.exists() && !target.delete()) throw IOException("Could not replace existing model")
            if (!temp.renameTo(target)) throw IOException("Could not save offline model")
            marker.writeText(verifiedMarkerContents(model, target))
            completed = true
        } finally {
            cancellationHandle?.dispose()
            if (!completed) temp.delete()
        }
    }

    private suspend fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun isVerifiedMarkerValid(marker: File, model: WhisperModel, file: File): Boolean {
        return runCatching { marker.readText().trim() }
            .map { it == verifiedMarkerContents(model, file) }
            .getOrDefault(false)
    }

    private fun verifiedMarkerContents(model: WhisperModel, file: File): String = "${model.sha1}:${file.length()}"

    private companion object {
        const val MODEL_DIR = "whisper-models"
    }
}

data class WhisperModelDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long?,
)

sealed interface WhisperModelState {
    data object NotInstalled : WhisperModelState
    data object Corrupt : WhisperModelState
    data class Installed(val path: String, val sizeBytes: Long) : WhisperModelState
}
