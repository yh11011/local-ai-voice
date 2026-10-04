package dev.nex11.localaivoice.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The spike intentionally accepts only the recorder's deterministic 16 kHz / mono / PCM16 format. */
object WavDecoder {
    const val MAX_FILE_BYTES = 2_000_000

    fun decode(wav: ByteArray): RecordedAudio {
        require(wav.size in 44..MAX_FILE_BYTES) { "WAV file size is unsupported" }
        val reader = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(offset: Int) = String(wav, offset, 4, Charsets.US_ASCII)
        require(tag(0) == "RIFF" && tag(8) == "WAVE") { "Not a RIFF/WAVE file" }
        val declaredEnd = reader.getInt(4).toLong() + 8
        require(declaredEnd in 44..wav.size.toLong()) { "Truncated WAV" }
        var offset = 12
        var formatSeen = false
        var pcm: ByteArray? = null
        while (offset.toLong() + 8 <= declaredEnd) {
            val length = reader.getInt(offset + 4).toLong()
            val dataStart = offset + 8
            val dataEnd = dataStart.toLong() + length
            require(length >= 0 && dataEnd <= declaredEnd) { "Invalid WAV chunk" }
            when (tag(offset)) {
                "fmt " -> {
                    require(!formatSeen && length >= 16) { "Invalid WAV format" }
                    require(reader.getShort(dataStart).toInt() == 1 &&
                        reader.getShort(dataStart + 2).toInt() == 1 &&
                        reader.getInt(dataStart + 4) == 16_000 &&
                        reader.getInt(dataStart + 8) == 32_000 &&
                        reader.getShort(dataStart + 12).toInt() == 2 &&
                        reader.getShort(dataStart + 14).toInt() == 16) {
                        "Use 16 kHz mono PCM16 WAV"
                    }
                    formatSeen = true
                }
                "data" -> {
                    require(pcm == null && length in 2..960_000 && length % 2 == 0L) {
                        "Use a non-empty WAV clip up to 30 seconds"
                    }
                    pcm = wav.copyOfRange(dataStart, dataEnd.toInt())
                }
            }
            offset = (dataEnd + length % 2).toInt()
        }
        require(formatSeen && pcm != null) { "WAV is missing format or audio" }
        return RecordedAudio(pcm)
    }
}
