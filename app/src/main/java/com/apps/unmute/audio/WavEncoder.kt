package com.apps.unmute.audio

import java.io.ByteArrayOutputStream

object WavEncoder {
    fun encodePcm16Mono(pcmBytes: ByteArray, sampleRate: Int): ByteArray {
        val out = ByteArrayOutputStream(HEADER_SIZE + pcmBytes.size)
        val byteRate = sampleRate * BYTES_PER_SAMPLE
        val dataSize = pcmBytes.size
        val riffSize = 36 + dataSize

        out.writeAscii("RIFF")
        out.writeIntLE(riffSize)
        out.writeAscii("WAVE")
        out.writeAscii("fmt ")
        out.writeIntLE(16)
        out.writeShortLE(1) // PCM
        out.writeShortLE(1) // mono
        out.writeIntLE(sampleRate)
        out.writeIntLE(byteRate)
        out.writeShortLE(BYTES_PER_SAMPLE)
        out.writeShortLE(16)
        out.writeAscii("data")
        out.writeIntLE(dataSize)
        out.write(pcmBytes)
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeAscii(value: String) {
        write(value.toByteArray(Charsets.US_ASCII))
    }

    private fun ByteArrayOutputStream.writeIntLE(value: Int) {
        write(value and 0xff)
        write((value shr 8) and 0xff)
        write((value shr 16) and 0xff)
        write((value shr 24) and 0xff)
    }

    private fun ByteArrayOutputStream.writeShortLE(value: Int) {
        write(value and 0xff)
        write((value shr 8) and 0xff)
    }

    private const val HEADER_SIZE = 44
    private const val BYTES_PER_SAMPLE = 2
}
