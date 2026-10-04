package dev.nex11.localaivoice.inference

import dev.nex11.localaivoice.audio.RecordedAudio
import dev.nex11.localaivoice.metrics.InferenceMetrics
import java.io.File

enum class InferenceBackend { GPU, CPU }
enum class TranscriptionMode { RAW, SMART }

enum class InferenceError { MODEL_MISSING, NOT_INITIALIZED, UNSUPPORTED_RUNTIME, INITIALIZATION, GENERATION, EMPTY_RESULT }
class VoiceInferenceException(val error: InferenceError, cause: Throwable? = null) : Exception(error.name, cause)

data class InferenceResult(val text: String, val metrics: InferenceMetrics)

/** Runtime-agnostic boundary. Audio carries its format; caller cancellation stops the request. */
interface VoiceInferenceEngine {
    suspend fun initialize(model: File, backend: InferenceBackend): Long
    suspend fun transcribeAndRewrite(
        audio: RecordedAudio,
        mode: TranscriptionMode,
        stoppedAtMs: Long?,
        onPartial: (String) -> Unit = {},
    ): InferenceResult
    suspend fun close()
}
