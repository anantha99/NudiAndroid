package com.apps.unmute.whisper

enum class WhisperModel(
    val id: String,
    val displayName: String,
    val fileName: String,
    val language: String,
    val downloadUrl: String,
    val sha1: String,
) {
    SmallEnglish(
        id = "small.en",
        displayName = "Whisper small.en",
        fileName = "ggml-small.en.bin",
        language = "en",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.en.bin",
        sha1 = "db8a495a91d927739e50b3fc1cc4c6b8f6c2d022",
    ),
    SmallMultilingual(
        id = "small",
        displayName = "Whisper small",
        fileName = "ggml-small.bin",
        language = "auto",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin",
        sha1 = "55356645c2b361a969dfd0ef2c5a50d530afd8d5",
    ),
}
