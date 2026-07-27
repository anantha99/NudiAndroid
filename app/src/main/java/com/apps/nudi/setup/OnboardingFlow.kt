package com.apps.nudi.setup

data class SetupRequirements(
    val microphoneGranted: Boolean,
    val overlayGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationsGranted: Boolean,
    /** True when any online STT key (Groq or Sarvam) is saved. */
    val hasApiKey: Boolean,
)

fun firstMissingRequiredStep(
    requirements: SetupRequirements,
    requireNotifications: Boolean = false,
): OnboardingStep? = when {
    !requirements.microphoneGranted -> OnboardingStep.Microphone
    !requirements.overlayGranted -> OnboardingStep.Overlay
    !requirements.accessibilityEnabled -> OnboardingStep.AccessibilityService
    requireNotifications && !requirements.notificationsGranted -> OnboardingStep.Notifications
    !requirements.hasApiKey -> OnboardingStep.GroqKey
    else -> null
}

fun OnboardingStep.nextStep(): OnboardingStep = when (this) {
    OnboardingStep.Welcome -> OnboardingStep.PrivacyPolicy
    OnboardingStep.PrivacyPolicy -> OnboardingStep.Microphone
    OnboardingStep.Microphone -> OnboardingStep.Overlay
    OnboardingStep.Overlay -> OnboardingStep.AccessibilityService
    OnboardingStep.AccessibilityService -> OnboardingStep.Notifications
    OnboardingStep.Notifications -> OnboardingStep.GroqKey
    OnboardingStep.GroqKey -> OnboardingStep.SarvamKey
    OnboardingStep.SarvamKey -> OnboardingStep.GeminiKey
    OnboardingStep.GeminiKey -> OnboardingStep.AllSet
    OnboardingStep.AllSet -> OnboardingStep.AllSet
}
