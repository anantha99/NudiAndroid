package com.apps.nudi.settings

import android.content.Context

class AndroidOnboardingStore(context: Context) : OnboardingStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isCompleted(): Boolean = completedVersion() >= OnboardingStore.CURRENT_VERSION

    override fun completedVersion(): Int = prefs.getInt(KEY_COMPLETED_VERSION, 0)

    override fun setCompleted(completed: Boolean) {
        prefs.edit().apply {
            if (completed) {
                putInt(KEY_COMPLETED_VERSION, OnboardingStore.CURRENT_VERSION)
            } else {
                remove(KEY_COMPLETED_VERSION)
            }
        }.apply()
    }

    private companion object {
        const val PREFS_NAME = "nudi_onboarding"
        const val KEY_COMPLETED_VERSION = "completed_version"
    }
}
