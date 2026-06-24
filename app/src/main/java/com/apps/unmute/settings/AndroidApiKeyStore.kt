package com.apps.unmute.settings

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class AndroidApiKeyStore(context: Context) : ApiKeyStore {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun getApiKey(): String? = prefs.getString(KEY_GROQ_API_KEY, null)?.takeIf { it.isNotBlank() }

    override fun saveApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isBlank()) {
            clearApiKey()
            return
        }
        prefs.edit().putString(KEY_GROQ_API_KEY, trimmed).apply()
    }

    override fun clearApiKey() {
        prefs.edit().remove(KEY_GROQ_API_KEY).apply()
    }

    override fun getMaskedKey(): String? {
        val key = getApiKey() ?: return null
        val prefix = if (key.startsWith("gsk_")) "gsk_" else key.take(4)
        return "$prefix••••${key.takeLast(4)}"
    }

    private companion object {
        const val PREFS_NAME = "unmute_secure_prefs"
        const val KEY_GROQ_API_KEY = "groq_api_key"
    }
}
