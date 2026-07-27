package com.apps.nudi.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingFlowTest {
    @Test
    fun firstMissingRequiredStepReturnsEarliestBlockingRequirement() {
        assertEquals(OnboardingStep.Microphone, completeRequirements().copy(microphoneGranted = false).firstMissing())
        assertEquals(OnboardingStep.Overlay, completeRequirements().copy(overlayGranted = false).firstMissing())
        assertEquals(OnboardingStep.AccessibilityService, completeRequirements().copy(accessibilityEnabled = false).firstMissing())
        assertEquals(OnboardingStep.GroqKey, completeRequirements().copy(hasApiKey = false).firstMissing())
        assertNull(completeRequirements().firstMissing())
    }

    @Test
    fun notificationsAreOnlyBlockingWhenExplicitlyRequired() {
        val requirements = completeRequirements().copy(notificationsGranted = false)

        assertNull(firstMissingRequiredStep(requirements))
        assertEquals(OnboardingStep.Notifications, firstMissingRequiredStep(requirements, requireNotifications = true))
    }

    @Test
    fun nextStepFollowsRequestedOnboardingOrder() {
        assertEquals(OnboardingStep.PrivacyPolicy, OnboardingStep.Welcome.nextStep())
        assertEquals(OnboardingStep.Microphone, OnboardingStep.PrivacyPolicy.nextStep())
        assertEquals(OnboardingStep.Overlay, OnboardingStep.Microphone.nextStep())
        assertEquals(OnboardingStep.AccessibilityService, OnboardingStep.Overlay.nextStep())
        assertEquals(OnboardingStep.Notifications, OnboardingStep.AccessibilityService.nextStep())
        assertEquals(OnboardingStep.GroqKey, OnboardingStep.Notifications.nextStep())
        assertEquals(OnboardingStep.SarvamKey, OnboardingStep.GroqKey.nextStep())
        assertEquals(OnboardingStep.GeminiKey, OnboardingStep.SarvamKey.nextStep())
        assertEquals(OnboardingStep.AllSet, OnboardingStep.GeminiKey.nextStep())
        assertEquals(OnboardingStep.AllSet, OnboardingStep.AllSet.nextStep())
    }

    private fun SetupRequirements.firstMissing(): OnboardingStep? = firstMissingRequiredStep(this)

    private fun completeRequirements(): SetupRequirements = SetupRequirements(
        microphoneGranted = true,
        overlayGranted = true,
        accessibilityEnabled = true,
        notificationsGranted = true,
        hasApiKey = true,
    )
}
