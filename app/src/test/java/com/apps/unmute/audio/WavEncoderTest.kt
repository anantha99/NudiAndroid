package com.apps.unmute.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class WavEncoderTest {
    @Test
    fun encodePcm16Mono_writesValidWavHeader() {
        val pcm = byteArrayOf(1, 0, 2, 0)

        val wav = WavEncoder.encodePcm16Mono(pcm, sampleRate = 16_000)

        assertArrayEquals(byteArrayOf('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte()), wav.sliceArray(0..3))
        assertArrayEquals(byteArrayOf('W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte()), wav.sliceArray(8..11))
        assertEquals(40, wav.readIntLE(4))
        assertEquals(16_000, wav.readIntLE(24))
        assertEquals(4, wav.readIntLE(40))
        assertArrayEquals(pcm, wav.sliceArray(44 until wav.size))
    }

    private fun ByteArray.readIntLE(offset: Int): Int =
        (this[offset].toInt() and 0xff) or
            ((this[offset + 1].toInt() and 0xff) shl 8) or
            ((this[offset + 2].toInt() and 0xff) shl 16) or
            ((this[offset + 3].toInt() and 0xff) shl 24)
}
