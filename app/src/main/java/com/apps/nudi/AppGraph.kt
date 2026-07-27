package com.apps.nudi

import android.content.Context
import com.apps.nudi.accessibility.AccessibilityTextInjector
import com.apps.nudi.audio.PcmAudioRecorder
import com.apps.nudi.dictation.DictationCoordinator
import com.apps.nudi.groq.GroqClient
import com.apps.nudi.groq.GroqTranscriptionClient
import com.apps.nudi.sarvam.SarvamClient
import com.apps.nudi.sarvam.SarvamTranscriptionClient
import com.apps.nudi.settings.AndroidApiKeyStore
import com.apps.nudi.settings.AndroidOnboardingStore
import com.apps.nudi.settings.AndroidTranscriptionSettingsStore
import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.OnboardingStore
import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.transcription.TranscriptionRouter
import com.apps.nudi.whisper.WhisperCppTranscriptionClient
import com.apps.nudi.whisper.WhisperModelManager
import com.apps.nudi.whisper.WhisperNativeFactory

object AppGraph {
    @Volatile private var keyStore: ApiKeyStore? = null
    @Volatile private var onboardingStore: OnboardingStore? = null
    @Volatile private var transcriptionSettingsStore: TranscriptionSettingsStore? = null
    @Volatile private var whisperModelManager: WhisperModelManager? = null
    @Volatile private var transcriptionRouter: TranscriptionRouter? = null
    @Volatile private var coordinator: DictationCoordinator? = null

    fun apiKeyStore(context: Context): ApiKeyStore {
        return keyStore ?: synchronized(this) {
            keyStore ?: AndroidApiKeyStore(context.applicationContext).also { keyStore = it }
        }
    }

    fun onboardingStore(context: Context): OnboardingStore {
        return onboardingStore ?: synchronized(this) {
            onboardingStore ?: AndroidOnboardingStore(context.applicationContext).also { onboardingStore = it }
        }
    }

    fun transcriptionSettingsStore(context: Context): TranscriptionSettingsStore {
        return transcriptionSettingsStore ?: synchronized(this) {
            transcriptionSettingsStore ?: AndroidTranscriptionSettingsStore(context.applicationContext)
                .also { transcriptionSettingsStore = it }
        }
    }

    fun whisperModelManager(context: Context): WhisperModelManager {
        return whisperModelManager ?: synchronized(this) {
            whisperModelManager ?: WhisperModelManager(context.applicationContext).also { whisperModelManager = it }
        }
    }

    fun transcriptionRouter(context: Context): TranscriptionRouter {
        val appContext = context.applicationContext
        return transcriptionRouter ?: synchronized(this) {
            transcriptionRouter ?: TranscriptionRouter(
                settingsStore = transcriptionSettingsStore(appContext),
                apiKeyStore = apiKeyStore(appContext),
                sarvamProvider = SarvamTranscriptionClient(
                    apiKeyStore = apiKeyStore(appContext),
                    settingsStore = transcriptionSettingsStore(appContext),
                    sarvamClient = SarvamClient(),
                ),
                groqProvider = GroqTranscriptionClient(
                    apiKeyStore = apiKeyStore(appContext),
                    settingsStore = transcriptionSettingsStore(appContext),
                    groqClient = GroqClient(),
                ),
                offlineProvider = WhisperCppTranscriptionClient(
                    settingsStore = transcriptionSettingsStore(appContext),
                    modelManager = whisperModelManager(appContext),
                    native = WhisperNativeFactory.create(),
                ),
            ).also { transcriptionRouter = it }
        }
    }

    fun dictationCoordinator(context: Context): DictationCoordinator {
        val appContext = context.applicationContext
        return coordinator ?: synchronized(this) {
            coordinator ?: DictationCoordinator(
                audioRecorder = PcmAudioRecorder(appContext),
                transcriptionRouter = transcriptionRouter(appContext),
                textInjector = AccessibilityTextInjector(),
            ).also { coordinator = it }
        }
    }
}
