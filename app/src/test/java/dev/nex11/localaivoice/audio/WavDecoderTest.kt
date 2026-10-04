package dev.nex11.localaivoice.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class WavDecoderTest {
    @Test fun fixtureRoundTripPreservesEverySample() {
        val pcm = ByteArray(32_000) { (it % 251).toByte() }
        val decoded = WavDecoder.decode(WavEncoder.encode(pcm, 16_000))
        assertArrayEquals(pcm, decoded.pcm)
        assertEquals(1_000L, decoded.durationMs)
    }

    @Test fun skipsPaddedMetadataChunks() {
        val original = WavEncoder.encode(byteArrayOf(0, 0), 16_000)
        val extended = original.copyOfRange(0, 12) + byteArrayOf(74, 85, 78, 75, 1, 0, 0, 0, 99, 0) + original.copyOfRange(12, original.size)
        ByteBuffer.wrap(extended).order(ByteOrder.LITTLE_ENDIAN).putInt(4, extended.size - 8)
        assertArrayEquals(byteArrayOf(0, 0), WavDecoder.decode(extended).pcm)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedPayload() { WavDecoder.decode(WavEncoder.encode(ByteArray(10), 16_000).dropLast(1).toByteArray()) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCompressedAudio() {
        val wav = WavEncoder.encode(ByteArray(10), 16_000)
        ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).putShort(20, 3)
        WavDecoder.decode(wav)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedRate() { WavDecoder.decode(WavEncoder.encode(ByteArray(10), 44_100)) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedClip() { WavDecoder.decode(WavEncoder.encode(ByteArray(960_002), 16_000)) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsChunkLengthOverflow() {
        val wav = WavEncoder.encode(ByteArray(10), 16_000)
        ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).putInt(40, Int.MAX_VALUE)
        WavDecoder.decode(wav)
    }
}
