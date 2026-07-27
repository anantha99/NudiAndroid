package com.apps.nudi

import android.content.Context
import com.apps.nudi.accessibility.AccessibilityTextInjector
import com.apps.nudi.agent.AgentCoordinator
import com.apps.nudi.agent.SkillRegistry
import com.apps.nudi.audio.AudioRecorder
import com.apps.nudi.audio.PcmAudioRecorder
import com.apps.nudi.dictation.DictationCoordinator
import com.apps.nudi.groq.GroqClient
import com.apps.nudi.llm.GeminiClient
import com.apps.nudi.llm.LlmClient
import com.apps.nudi.groq.GroqTranscriptionClient
import com.apps.nudi.sarvam.SarvamClient
import com.apps.nudi.sarvam.SarvamTranscriptionClient
import com.apps.nudi.settings.AndroidApiKeyStore
import com.apps.nudi.settings.AndroidOnboardingStore
import com.apps.nudi.settings.AndroidTranscriptionSettingsStore
import com.apps.nudi.settings.ApiKeyStore
import com.apps.nudi.settings.OnboardingStore
import com.apps.nudi.settings.TranscriptionSettingsStore
import com.apps.nudi.results.AndroidResultHistoryStore
import com.apps.nudi.results.ResultHistoryStore
import com.apps.nudi.skills.RespondWithTextSkill
import com.apps.nudi.skills.device.ComposeMessageSkill
import com.apps.nudi.skills.device.CreateCalendarEventSkill
import com.apps.nudi.skills.device.OpenUrlSkill
import com.apps.nudi.skills.device.SetAlarmSkill
import com.apps.nudi.skills.device.SetTimerSkill
import com.apps.nudi.skills.files.ConvertImageSkill
import com.apps.nudi.skills.files.FileDelivery
import com.apps.nudi.skills.files.ImagesToPdfSkill
import com.apps.nudi.skills.files.PdfToImagesSkill
import com.apps.nudi.skills.files.TextToPdfSkill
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
    @Volatile private var audioRecorder: AudioRecorder? = null
    @Volatile private var llmClient: LlmClient? = null
    @Volatile private var agentCoordinatorInstance: AgentCoordinator? = null
    @Volatile private var resultHistoryStore: ResultHistoryStore? = null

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

    fun resultHistoryStore(context: Context): ResultHistoryStore {
        val appContext = context.applicationContext
        return resultHistoryStore ?: synchronized(this) {
            resultHistoryStore ?: AndroidResultHistoryStore(appContext).also { resultHistoryStore = it }
        }
    }

    fun audioRecorder(context: Context): AudioRecorder {
        val appContext = context.applicationContext
        return audioRecorder ?: synchronized(this) {
            audioRecorder ?: PcmAudioRecorder(appContext).also { audioRecorder = it }
        }
    }

    fun llmClient(context: Context): LlmClient {
        val appContext = context.applicationContext
        return llmClient ?: synchronized(this) {
            llmClient ?: GeminiClient(apiKeyStore = apiKeyStore(appContext)).also { llmClient = it }
        }
    }

    fun dictationCoordinator(context: Context): DictationCoordinator {
        val appContext = context.applicationContext
        return coordinator ?: synchronized(this) {
            coordinator ?: DictationCoordinator(
                audioRecorder = audioRecorder(appContext),
                transcriptionRouter = transcriptionRouter(appContext),
                textInjector = AccessibilityTextInjector(),
                agentBusy = { agentCoordinatorInstance?.busy == true },
            ).also { coordinator = it }
        }
    }

    fun agentCoordinator(context: Context): AgentCoordinator {
        val appContext = context.applicationContext
        return agentCoordinatorInstance ?: synchronized(this) {
            agentCoordinatorInstance ?: AgentCoordinator(
                audioRecorder = audioRecorder(appContext),
                transcriptionRouter = transcriptionRouter(appContext),
                llmClient = llmClient(appContext),
                skillRegistry = SkillRegistry(
                    buildList {
                        add(RespondWithTextSkill(appContext, AccessibilityTextInjector()))
                        val delivery = FileDelivery(appContext, resultHistoryStore(appContext))
                        add(ConvertImageSkill(delivery))
                        add(ImagesToPdfSkill(delivery))
                        add(PdfToImagesSkill(delivery))
                        add(TextToPdfSkill(delivery))
                        add(SetAlarmSkill(appContext))
                        add(SetTimerSkill(appContext))
                        add(CreateCalendarEventSkill(appContext))
                        add(OpenUrlSkill(appContext))
                        add(ComposeMessageSkill(appContext))
                    },
                ),
                dictationBusy = {
                    coordinator?.state?.value?.phase in setOf(
                        com.apps.nudi.dictation.DictationPhase.Recording,
                        com.apps.nudi.dictation.DictationPhase.Transcribing,
                    )
                },
            ).also { agentCoordinatorInstance = it }
        }
    }
}
