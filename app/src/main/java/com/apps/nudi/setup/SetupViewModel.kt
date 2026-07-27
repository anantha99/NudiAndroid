package com.apps.nudi.setup

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apps.nudi.AppGraph
import com.apps.nudi.groq.GroqClient
import com.apps.nudi.groq.KeyValidationResult
import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.ApiProvider
import com.apps.nudi.settings.OnboardingStore
import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.transcription.SpeechLanguage
import com.apps.nudi.transcription.SttEngine
import com.apps.nudi.transcription.TranscriptionMode
import com.apps.nudi.transcription.TranscriptionRouter
import com.apps.nudi.whisper.WhisperModel
import com.apps.nudi.whisper.WhisperModelManager
import com.apps.nudi.whisper.WhisperModelState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SetupViewModel(
    private val apiKeyStore: ApiKeyStore,
    private val onboardingStore: OnboardingStore,
    private val settingsStore: TranscriptionSettingsStore,
    private val modelManager: WhisperModelManager,
    private val transcriptionRouter: TranscriptionRouter,
    private val groqClient: GroqClient = GroqClient(),
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<SetupUiState> = mutableUiState.asStateFlow()

    fun refresh() {
        mutableUiState.value = buildStatePreservingTransient()
    }

    fun selectMode(mode: TranscriptionMode) {
        settingsStore.saveMode(mode)
        refresh()
    }

    /** Persists the router's current default so the choice survives later key changes. */
    fun ensureEngineSelected() {
        if (settingsStore.getEngine() == null) {
            settingsStore.saveEngine(transcriptionRouter.selectedEngine())
            refresh()
        }
    }

    fun selectOfflineModel(model: WhisperModel) {
        settingsStore.saveOfflineModel(model)
        refresh()
    }

    fun selectSpeechLanguage(language: SpeechLanguage) {
        settingsStore.saveSpeechLanguage(language)
        refresh()
    }

    fun saveApiKey(key: String) {
        apiKeyStore.saveKey(ApiProvider.Groq, key)
        settingsStore.saveEngine(SttEngine.Groq)
        refresh()
    }

    fun saveSarvamKey(key: String) {
        apiKeyStore.saveKey(ApiProvider.Sarvam, key)
        settingsStore.saveEngine(SttEngine.Sarvam)
        refresh()
    }

    fun saveGeminiKey(key: String) {
        apiKeyStore.saveKey(ApiProvider.Gemini, key)
        refresh()
    }

    fun goToStep(step: OnboardingStep) {
        mutableUiState.value = mutableUiState.value.copy(currentStep = step)
    }

    fun advanceOnboarding() {
        mutableUiState.value = mutableUiState.value.copy(currentStep = mutableUiState.value.currentStep.nextStep())
    }

    fun completeOnboarding() {
        onboardingStore.setCompleted(true)
        mutableUiState.value = buildStatePreservingTransient().copy(
            onboardingCompleted = true,
            currentStep = OnboardingStep.AllSet,
        )
    }

    fun syncCompletedOnboardingStep(
        microphoneGranted: Boolean,
        overlayGranted: Boolean,
        accessibilityEnabled: Boolean,
        notificationsGranted: Boolean,
    ) {
        if (!onboardingStore.isCompleted()) return

        val target = requiredStep(
            microphoneGranted = microphoneGranted,
            overlayGranted = overlayGranted,
            accessibilityEnabled = accessibilityEnabled,
            notificationsGranted = notificationsGranted,
        ) ?: OnboardingStep.AllSet

        if (mutableUiState.value.currentStep != target) {
            mutableUiState.value = buildStatePreservingTransient().copy(
                onboardingCompleted = true,
                currentStep = target,
            )
        }
    }

    fun nextRequiredStep(
        microphoneGranted: Boolean,
        overlayGranted: Boolean,
        accessibilityEnabled: Boolean,
        notificationsGranted: Boolean,
    ) {
        val target = requiredStep(
            microphoneGranted = microphoneGranted,
            overlayGranted = overlayGranted,
            accessibilityEnabled = accessibilityEnabled,
            notificationsGranted = notificationsGranted,
        ) ?: OnboardingStep.AllSet
        mutableUiState.value = buildStatePreservingTransient().copy(currentStep = target)
    }

    fun prepareOfflineModelFolder() {
        modelManager.ensureModelDirectory()
        refresh()
    }

    fun downloadOfflineModel() {
        val model = settingsStore.getOfflineModel()
        viewModelScope.launch {
            mutableUiState.value = mutableUiState.value.copy(
                isDownloadingModel = true,
                modelDownloadMessage = "Starting download...",
            )
            try {
                modelManager.download(model) { progress ->
                    val message = progress.totalBytes?.let { total ->
                        "Downloading ${progress.downloadedBytes / (1024 * 1024)} / ${total / (1024 * 1024)} MB"
                    } ?: "Downloading ${progress.downloadedBytes / (1024 * 1024)} MB"
                    mutableUiState.value = mutableUiState.value.copy(modelDownloadMessage = message)
                }
                mutableUiState.value = buildState().copy(modelDownloadMessage = "Model installed")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableUiState.value = buildState().copy(
                    modelDownloadMessage = error.message ?: "Model download failed",
                    isDownloadingModel = false,
                )
            }
        }
    }

    fun validateApiKey(candidate: String) {
        val key = candidate.ifBlank { apiKeyStore.getKey(ApiProvider.Groq).orEmpty() }
        viewModelScope.launch {
            mutableUiState.value = mutableUiState.value.copy(isTestingKey = true, apiKeyStatusMessage = "Testing key...")
            val message = when (val result = groqClient.validateApiKey(key)) {
                KeyValidationResult.Valid -> "Key works"
                is KeyValidationResult.Invalid -> result.reason
            }
            mutableUiState.value = buildStatePreservingTransient().copy(
                apiKeyStatusMessage = message,
                isTestingKey = false,
            )
        }
    }

    private fun buildState(): SetupUiState {
        val selectedModel = settingsStore.getOfflineModel()
        val modelFile = modelManager.modelFile(selectedModel)
        val readiness = transcriptionRouter.readiness()
        val groqKey = apiKeyStore.getKey(ApiProvider.Groq)
        val sarvamKey = apiKeyStore.getKey(ApiProvider.Sarvam)
        val geminiKey = apiKeyStore.getKey(ApiProvider.Gemini)
        return SetupUiState(
            selectedMode = transcriptionRouter.selectedMode(),
            hasApiKey = !groqKey.isNullOrBlank(),
            apiKeyStatusMessage = apiKeyStore.maskedKey(ApiProvider.Groq)?.let { "Saved: $it" } ?: "No key saved",
            hasSarvamKey = !sarvamKey.isNullOrBlank(),
            sarvamKeyStatusMessage = apiKeyStore.maskedKey(ApiProvider.Sarvam)?.let { "Saved: $it" } ?: "No key saved",
            hasGeminiKey = !geminiKey.isNullOrBlank(),
            geminiKeyStatusMessage = apiKeyStore.maskedKey(ApiProvider.Gemini)?.let { "Saved: $it" } ?: "No key saved",
            speechLanguage = settingsStore.getSpeechLanguage(),
            providerReady = readiness.ready,
            providerMessage = readiness.message,
            offlineModel = selectedModel,
            offlineModelStatus = when (val state = modelManager.state(selectedModel)) {
                WhisperModelState.NotInstalled -> "Not installed"
                WhisperModelState.Corrupt -> "Corrupt or empty"
                is WhisperModelState.Installed -> "Installed (${state.sizeBytes / (1024 * 1024)} MB)"
            },
            offlineModelPath = modelFile.absolutePath,
        )
    }

    private fun buildInitialState(): SetupUiState {
        val completed = onboardingStore.isCompleted()
        return buildState().copy(
            onboardingCompleted = completed,
            currentStep = when {
                completed -> OnboardingStep.AllSet
                // A version-1 install already granted everything else; only show what's new.
                onboardingStore.completedVersion() >= 1 -> OnboardingStep.SarvamKey
                else -> OnboardingStep.Welcome
            },
        )
    }

    private fun buildStatePreservingTransient(): SetupUiState {
        val previous = mutableUiState.value
        return buildState().copy(
            isDownloadingModel = previous.isDownloadingModel,
            modelDownloadMessage = previous.modelDownloadMessage,
            isTestingKey = previous.isTestingKey,
            onboardingCompleted = onboardingStore.isCompleted(),
            currentStep = previous.currentStep,
        )
    }

    private fun requiredStep(
        microphoneGranted: Boolean,
        overlayGranted: Boolean,
        accessibilityEnabled: Boolean,
        notificationsGranted: Boolean,
    ): OnboardingStep? {
        val state = mutableUiState.value
        return firstMissingRequiredStep(
            SetupRequirements(
                microphoneGranted = microphoneGranted,
                overlayGranted = overlayGranted,
                accessibilityEnabled = accessibilityEnabled,
                notificationsGranted = notificationsGranted,
                hasApiKey = state.hasApiKey || state.hasSarvamKey,
            ),
        )
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SetupViewModel(
                        apiKeyStore = AppGraph.apiKeyStore(appContext),
                        onboardingStore = AppGraph.onboardingStore(appContext),
                        settingsStore = AppGraph.transcriptionSettingsStore(appContext),
                        modelManager = AppGraph.whisperModelManager(appContext),
                        transcriptionRouter = AppGraph.transcriptionRouter(appContext),
                    ) as T
                }
            }
        }
    }
}
