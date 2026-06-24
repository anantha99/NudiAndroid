package com.apps.nudi.settings

interface ApiKeyStore {
    fun getApiKey(): String?
    fun saveApiKey(key: String)
    fun clearApiKey()
    fun getMaskedKey(): String?
}
