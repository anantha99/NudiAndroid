package com.apps.unmute.transcription

class TranscriptionException(
    val kind: TranscriptionErrorKind,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

enum class TranscriptionErrorKind {
    NotReady,
    NoKey,
    Unauthorized,
    RateLimited,
    Timeout,
    Offline,
    Network,
    Server,
    InvalidAudio,
    InvalidResponse,
    ModelMissing,
    ModelLoadFailed,
    RuntimeUnavailable,
    Cancelled,
    Unknown,
}
