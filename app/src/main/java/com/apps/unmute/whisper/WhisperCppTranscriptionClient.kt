package com.apps.unmute.whisper

import com.apps.unmute.settings.TranscriptionSettingsStore
import com.apps.unmute.transcription.ProviderReadiness
import com.apps.unmute.transcription.TranscriptionErrorKind
import com.apps.unmute.transcription.TranscriptionException
import com.apps.unmute.transcription.TranscriptionMode
import com.apps.unmute.transcription.TranscriptionProvider
import com.apps.unmute.transcription.TranscriptionRequest
import com.apps.unmute.transcription.TranscriptionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class WhisperCppTranscriptionClient(
    private val settingsStore: TranscriptionSettingsStore,
    private val modelManager: WhisperModelManager,
    private val native: WhisperNative = UnavailableWhisperNative(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TranscriptionProvider {
    override val mode: TranscriptionMode = TranscriptionMode.Offline
    private val nativeMutex = Mutex()

    override fun readiness(): ProviderReadiness {
        if (!native.isAvailable) {
            return ProviderReadiness.NotReady(
                message = native.unavailableReason ?: "Offline transcription is not available on this device",
                kind = TranscriptionErrorKind.RuntimeUnavailable,
            )
        }

        return when (modelManager.state(settingsStore.getOfflineModel())) {
            is WhisperModelState.Installed -> ProviderReadiness.Ready
            WhisperModelState.Corrupt -> ProviderReadiness.NotReady(
                message = "Offline model is corrupt. Reinstall it from setup.",
                kind = TranscriptionErrorKind.ModelLoadFailed,
            )
            WhisperModelState.NotInstalled -> ProviderReadiness.NotReady(
                message = "Install offline model first",
                kind = TranscriptionErrorKind.ModelMissing,
            )
        }
    }

    override fun cancel() {
        native.cancel()
    }

    override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult = withContext(dispatcher) {
        val model = settingsStore.getOfflineModel()
        val installed = modelManager.state(model) as? WhisperModelState.Installed
            ?: throw TranscriptionException(TranscriptionErrorKind.ModelMissing, "Install offline model first")
        try {
            nativeMutex.withLock {
                TranscriptionResult(
                    text = native.transcribe(
                        modelPath = installed.path,
                        pcm16 = request.audio.pcm16,
                        sampleRate = request.audio.sampleRate,
                        language = model.language,
                    ),
                )
            }
        } catch (error: CancellationException) {
            native.cancel()
            throw error
        } catch (error: WhisperException) {
            throw TranscriptionException(
                kind = TranscriptionErrorKind.RuntimeUnavailable,
                message = error.message ?: "Offline transcription failed",
                cause = error,
            )
        } catch (error: IllegalArgumentException) {
            throw TranscriptionException(
                kind = TranscriptionErrorKind.InvalidAudio,
                message = error.message ?: "Offline transcription received invalid audio",
                cause = error,
            )
        } catch (error: IllegalStateException) {
            throw TranscriptionException(
                kind = TranscriptionErrorKind.ModelLoadFailed,
                message = error.message ?: "Offline Whisper model failed to run",
                cause = error,
            )
        } catch (error: Exception) {
            throw TranscriptionException(
                kind = TranscriptionErrorKind.Unknown,
                message = error.message ?: "Offline transcription failed",
                cause = error,
            )
        }
    }
}
