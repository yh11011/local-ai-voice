package dev.nex11.localaivoice.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class WavEncoderTest {
    @Test fun standardReaderCanLocateAndInterpretMonoPcm() {
        val pcm = byteArrayOf(0, 0, -1, 127, 0, -128)
        val wav = RecordedAudio(pcm).toWav()
        val reader = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals(wav.size - 8, reader.getInt(4))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals(16, reader.getInt(16))
        assertEquals(1, reader.getShort(20).toInt())
        assertEquals(1, reader.getShort(22).toInt())
        assertEquals(16_000, reader.getInt(24))
        assertEquals(32_000, reader.getInt(28))
        assertEquals(2, reader.getShort(32).toInt())
        assertEquals(16, reader.getShort(34).toInt())
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        assertEquals(pcm.size, reader.getInt(40))
        assertArrayEquals(pcm, wav.copyOfRange(44, wav.size))
    }

    @Test fun durationMatchesSamplesInsteadOfWallClock() {
        val audio = RecordedAudio(ByteArray(16_000 * 2 * 10))
        assertEquals(10_000L, audio.durationMs)
        assertEquals(audio.pcm.size + 44, audio.toWav().size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIncompleteSamples() { WavEncoder.encode(byteArrayOf(1), 16_000) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyAudio() { RecordedAudio(byteArrayOf()) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidRate() { WavEncoder.encode(byteArrayOf(0, 0), 0) }
}
