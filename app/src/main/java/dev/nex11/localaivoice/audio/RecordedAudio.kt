package dev.nex11.localaivoice.audio

/** PCM signed 16-bit little endian, mono, matching Gallery's recording baseline. */
data class RecordedAudio(val pcm: ByteArray, val sampleRate: Int = 16_000) {
    init {
        require(sampleRate > 0)
        require(pcm.isNotEmpty() && pcm.size % 2 == 0) { "PCM must contain complete 16-bit samples" }
    }

    val durationMs: Long get() = pcm.size.toLong() * 1000 / (sampleRate * 2)
    fun toWav(): ByteArray = WavEncoder.encode(pcm, sampleRate)
}
