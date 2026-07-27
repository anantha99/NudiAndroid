package com.apps.nudi.transcription

/**
 * Language the user speaks while dictating. [sarvamCode] is the BCP-47 style code Sarvam expects,
 * [whisperCode] the ISO-639-1 code Groq's Whisper endpoint expects. Null means "let the model detect".
 */
enum class SpeechLanguage(
    val id: String,
    val sarvamCode: String?,
    val whisperCode: String?,
    val displayName: String,
) {
    Auto("auto", null, null, "Auto-detect"),
    Bengali("bn-IN", "bn-IN", "bn", "Bengali"),
    EnglishIndia("en-IN", "en-IN", "en", "English"),
    Gujarati("gu-IN", "gu-IN", "gu", "Gujarati"),
    Hindi("hi-IN", "hi-IN", "hi", "Hindi"),
    Kannada("kn-IN", "kn-IN", "kn", "Kannada"),
    Malayalam("ml-IN", "ml-IN", "ml", "Malayalam"),
    Marathi("mr-IN", "mr-IN", "mr", "Marathi"),
    Odia("od-IN", "od-IN", "or", "Odia"),
    Punjabi("pa-IN", "pa-IN", "pa", "Punjabi"),
    Tamil("ta-IN", "ta-IN", "ta", "Tamil"),
    Telugu("te-IN", "te-IN", "te", "Telugu"),
    ;

    companion object {
        fun fromId(id: String?): SpeechLanguage = entries.firstOrNull { it.id == id } ?: Auto
    }
}
