package com.apps.nudi.setup

import com.apps.nudi.transcription.SpeechLanguage
import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.whisper.WhisperModel

enum class OnboardingStep {
    Welcome,
    PrivacyPolicy,
    Microphone,
    Overlay,
    AccessibilityService,
    Notifications,
    GroqKey,
    SarvamKey,
    GeminiKey,
    AllSet,
}

data class SetupUiState(
    val selectedMode: TranscriptionMode = TranscriptionMode.Offline,
    val hasApiKey: Boolean = false,
    val apiKeyStatusMessage: String = "No key saved",
    val hasSarvamKey: Boolean = false,
    val sarvamKeyStatusMessage: String = "No key saved",
    val hasGeminiKey: Boolean = false,
    val geminiKeyStatusMessage: String = "No key saved",
    val speechLanguage: SpeechLanguage = SpeechLanguage.Auto,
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
