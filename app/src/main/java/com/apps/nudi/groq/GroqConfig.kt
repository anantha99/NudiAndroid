package com.apps.nudi.groq

object GroqConfig {
    const val BASE_URL = "https://api.groq.com/openai/v1/"
    const val TRANSCRIPTIONS_PATH = "audio/transcriptions"
    const val MODELS_PATH = "models"
    const val STT_MODEL = "whisper-large-v3-turbo"
    const val RESPONSE_FORMAT = "verbose_json"
    const val DEFAULT_LANGUAGE = "auto"
    const val REQUEST_TIMEOUT_SECONDS = 15L
}
