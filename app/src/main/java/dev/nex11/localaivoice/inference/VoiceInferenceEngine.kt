package dev.nex11.localaivoice.inference

/** Boundary between the Voice IME and the on-device AI runtime. */
interface VoiceInferenceEngine {
    suspend fun transcribeAndRewrite(audio: ByteArray): Result<String>
}
