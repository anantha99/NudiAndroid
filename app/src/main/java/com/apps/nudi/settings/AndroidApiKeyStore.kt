package com.apps.nudi.settings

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

    override fun getKey(provider: ApiProvider): String? =
        prefs.getString(prefKey(provider), null)?.takeIf { it.isNotBlank() }

    override fun saveKey(provider: ApiProvider, key: String) {
        val trimmed = key.trim()
        if (trimmed.isBlank()) {
            clearKey(provider)
            return
        }
        prefs.edit().putString(prefKey(provider), trimmed).apply()
    }

    override fun clearKey(provider: ApiProvider) {
        prefs.edit().remove(prefKey(provider)).apply()
    }

    override fun maskedKey(provider: ApiProvider): String? {
        val key = getKey(provider) ?: return null
        val prefix = if (key.startsWith("gsk_")) "gsk_" else key.take(4)
        return "$prefix••••${key.takeLast(4)}"
    }

    // Groq keeps the pre-multi-provider preference name so existing installs keep their key.
    private fun prefKey(provider: ApiProvider): String = when (provider) {
        ApiProvider.Groq -> "groq_api_key"
        ApiProvider.Sarvam -> "sarvam_api_key"
        ApiProvider.Gemini -> "gemini_api_key"
    }

    private companion object {
        const val PREFS_NAME = "nudi_secure_prefs"
    }
}
