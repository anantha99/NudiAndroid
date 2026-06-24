package com.apps.unmute.settings

interface ApiKeyStore {
    fun getApiKey(): String?
    fun saveApiKey(key: String)
    fun clearApiKey()
    fun getMaskedKey(): String?
}
