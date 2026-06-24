package com.apps.unmute.audio

data class RecordedAudio(
    val pcm16: ByteArray,
    val sampleRate: Int,
) {
    val wavBytes: ByteArray by lazy { WavEncoder.encodePcm16Mono(pcm16, sampleRate) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecordedAudio) return false
        return sampleRate == other.sampleRate && pcm16.contentEquals(other.pcm16)
    }

    override fun hashCode(): Int = 31 * pcm16.contentHashCode() + sampleRate
}
