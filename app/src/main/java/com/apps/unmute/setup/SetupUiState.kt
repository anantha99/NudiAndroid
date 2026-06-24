package com.apps.unmute.setup

import com.apps.unmute.transcription.TranscriptionMode
import com.apps.unmute.whisper.WhisperModel

enum class OnboardingStep {
    Welcome,
    PrivacyPolicy,
    Microphone,
    Overlay,
    AccessibilityService,
    Notifications,
    GroqKey,
    AllSet,
}

data class SetupUiState(
    val selectedMode: TranscriptionMode = TranscriptionMode.Offline,
    val hasApiKey: Boolean = false,
    val apiKeyStatusMessage: String = "No key saved",
    val providerReady: Boolean = false,
    val providerMessage: String = "Ready",
    val offlineModel: WhisperModel = WhisperModel.SmallEnglish,
    val offlineModelStatus: String = "Not installed",
    val offlineModelPath: String = "",
    val isDownloadingModel: Boolean = false,
    val modelDownloadMessage: String = "",
    val isTestingKey: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val currentStep: OnboardingStep = OnboardingStep.Welcome,
)
