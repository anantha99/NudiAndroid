package com.apps.unmute

import android.content.Context
import com.apps.unmute.accessibility.AccessibilityTextInjector
import com.apps.unmute.audio.PcmAudioRecorder
import com.apps.unmute.dictation.DictationCoordinator
import com.apps.unmute.groq.GroqClient
import com.apps.unmute.groq.GroqTranscriptionClient
import com.apps.unmute.settings.AndroidApiKeyStore
import com.apps.unmute.settings.AndroidOnboardingStore
import com.apps.unmute.settings.AndroidTranscriptionSettingsStore
import com.apps.unmute.settings.ApiKeyStore
import com.apps.unmute.settings.OnboardingStore
import com.apps.unmute.settings.TranscriptionSettingsStore
import com.apps.unmute.transcription.TranscriptionRouter
import com.apps.unmute.whisper.WhisperCppTranscriptionClient
import com.apps.unmute.whisper.WhisperModelManager
import com.apps.unmute.whisper.WhisperNativeFactory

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
                onlineProvider = GroqTranscriptionClient(
                    apiKeyStore = apiKeyStore(appContext),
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
