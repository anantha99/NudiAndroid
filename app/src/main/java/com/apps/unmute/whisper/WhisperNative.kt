package com.apps.unmute.whisper

interface WhisperNative {
    val isAvailable: Boolean
    val unavailableReason: String?

    suspend fun transcribe(
        modelPath: String,
        pcm16: ByteArray,
        sampleRate: Int,
        language: String,
    ): String

    fun cancel()
}

class UnavailableWhisperNative(
    private val reason: String = "whisper.cpp runtime is not linked yet",
) : WhisperNative {
    override val isAvailable: Boolean = false
    override val unavailableReason: String = reason

    override suspend fun transcribe(modelPath: String, pcm16: ByteArray, sampleRate: Int, language: String): String {
        throw WhisperException(reason)
    }

    override fun cancel() = Unit
}

class JniWhisperNative : WhisperNative {
    override val isAvailable: Boolean = true
    override val unavailableReason: String? = null

    init {
        System.loadLibrary("unmute_whisper")
    }

    override suspend fun transcribe(modelPath: String, pcm16: ByteArray, sampleRate: Int, language: String): String =
        nativeTranscribe(modelPath, pcm16, sampleRate, language)

    override fun cancel() = nativeCancel()

    private external fun nativeTranscribe(modelPath: String, pcm16: ByteArray, sampleRate: Int, language: String): String
    private external fun nativeCancel()
}

object WhisperNativeFactory {
    fun create(): WhisperNative {
        return try {
            JniWhisperNative()
        } catch (error: UnsatisfiedLinkError) {
            UnavailableWhisperNative(error.message ?: "whisper.cpp runtime is not available on this device")
        } catch (error: SecurityException) {
            UnavailableWhisperNative(error.message ?: "whisper.cpp runtime could not be loaded")
        }
    }
}

class WhisperException : Exception {
    constructor(message: String) : super(message)
    constructor(message: String, cause: Throwable?) : super(message, cause)
}
