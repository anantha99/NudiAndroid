package com.apps.nudi.settings

interface OnboardingStore {
    fun isCompleted(): Boolean
    fun setCompleted(completed: Boolean)

    /** Highest onboarding version this install has completed, 0 if never. */
    fun completedVersion(): Int

    companion object {
        const val CURRENT_VERSION = 2
    }
}
