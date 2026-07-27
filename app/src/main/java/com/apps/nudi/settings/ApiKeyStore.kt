package com.apps.nudi.settings

enum class ApiProvider {
    Groq,
    Sarvam,
    Gemini,
}

interface ApiKeyStore {
    fun getKey(provider: ApiProvider): String?
    fun saveKey(provider: ApiProvider, key: String)
    fun clearKey(provider: ApiProvider)
    fun maskedKey(provider: ApiProvider): String?
}
