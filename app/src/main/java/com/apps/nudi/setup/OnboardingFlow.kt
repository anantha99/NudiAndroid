package com.apps.nudi.setup

data class SetupRequirements(
    val microphoneGranted: Boolean,
    val overlayGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationsGranted: Boolean,
    val hasApiKey: Boolean,
)

fun missingRequiredSetupSteps(
    requirements: SetupRequirements,
    requireNotifications: Boolean = false,
): List<OnboardingStep> = buildList {
    if (!requirements.microphoneGranted) {
        add(OnboardingStep.Microphone)
    }
    if (!requirements.overlayGranted) {
        add(OnboardingStep.Overlay)
    }
    if (!requirements.accessibilityEnabled) {
        add(OnboardingStep.AccessibilityService)
    }
    if (requireNotifications && !requirements.notificationsGranted) {
        add(OnboardingStep.Notifications)
    }
    if (!requirements.hasApiKey) {
        add(OnboardingStep.GroqKey)
    }
}

fun firstMissingRequiredStep(
    requirements: SetupRequirements,
    requireNotifications: Boolean = false,
): OnboardingStep? = missingRequiredSetupSteps(requirements, requireNotifications).firstOrNull()

fun OnboardingStep.nextStep(): OnboardingStep = when (this) {
    OnboardingStep.Welcome -> OnboardingStep.PrivacyPolicy
    OnboardingStep.PrivacyPolicy -> OnboardingStep.Microphone
    OnboardingStep.Microphone -> OnboardingStep.Overlay
    OnboardingStep.Overlay -> OnboardingStep.AccessibilityService
    OnboardingStep.AccessibilityService -> OnboardingStep.Notifications
    OnboardingStep.Notifications -> OnboardingStep.GroqKey
    OnboardingStep.GroqKey -> OnboardingStep.AllSet
    OnboardingStep.AllSet -> OnboardingStep.AllSet
}
