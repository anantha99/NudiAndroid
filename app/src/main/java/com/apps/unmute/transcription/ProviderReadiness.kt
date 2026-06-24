package com.apps.unmute.transcription

sealed interface ProviderReadiness {
    val ready: Boolean
    val message: String

    data object Ready : ProviderReadiness {
        override val ready: Boolean = true
        override val message: String = "Ready"
    }

    data class NotReady(
        override val message: String,
        val kind: TranscriptionErrorKind = TranscriptionErrorKind.NotReady,
    ) : ProviderReadiness {
        override val ready: Boolean = false
    }
}
