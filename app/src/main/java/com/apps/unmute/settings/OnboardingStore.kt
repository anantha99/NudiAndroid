package com.apps.unmute.settings

interface OnboardingStore {
    fun isCompleted(): Boolean
    fun setCompleted(completed: Boolean)

    companion object {
        const val CURRENT_VERSION = 1
    }
}
