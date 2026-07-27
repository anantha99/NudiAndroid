package com.apps.nudi.sarvam

object SarvamConfig {
    const val BASE_URL = "https://api.sarvam.ai/"
    const val TRANSCRIPTIONS_PATH = "speech-to-text"
    const val STT_MODEL = "saaras:v3"
    const val STT_MODE = "transcribe"
    const val REQUEST_TIMEOUT_SECONDS = 30L

    /** Sarvam rejects clips over 30 s; recordings are stopped a beat early to stay under it. */
    const val MAX_RECORDING_SECONDS = 29
}
