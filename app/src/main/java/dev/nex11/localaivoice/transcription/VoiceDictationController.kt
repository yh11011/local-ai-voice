package dev.nex11.localaivoice.transcription

import android.os.SystemClock
import dev.nex11.localaivoice.audio.AudioCaptureSource
import dev.nex11.localaivoice.inference.InferenceBackend
import dev.nex11.localaivoice.inference.InferenceError
import dev.nex11.localaivoice.inference.InferenceResult
import dev.nex11.localaivoice.inference.TranscriptionMode
import dev.nex11.localaivoice.inference.VoiceInferenceEngine
import dev.nex11.localaivoice.inference.VoiceInferenceException
import dev.nex11.localaivoice.metrics.InferenceMetrics
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DictationOperation {
    data object Idle : DictationOperation
    data object Recording : DictationOperation
    data object Stopping : DictationOperation
    data object Loading : DictationOperation
    data object Processing : DictationOperation
    data object Cancelling : DictationOperation
}

enum class DictationStatus {
    IDLE,
    RECORDING,
    STOPPING,
    LOADING_MODEL,
    TRANSCRIBING,
    COMMITTED,
    COMMIT_FAILED,
    CANCELLED,
    MODEL_MISSING,
    RECORDING_FAILED,
    INFERENCE_FAILED,
}

data class DictationState(
    val operation: DictationOperation = DictationOperation.Idle,
    val status: DictationStatus = DictationStatus.IDLE,
    val mode: TranscriptionMode = TranscriptionMode.SMART,
    val preferredBackend: InferenceBackend = InferenceBackend.GPU,
    val activeBackend: InferenceBackend? = null,
    val modelAvailable: Boolean = false,
    val modelReady: Boolean = false,
    val partialText: String = "",
    val lastCommittedText: String = "",
    val lastMetrics: InferenceMetrics? = null,
    val error: InferenceError? = null,
) {
    val busy: Boolean get() = operation != DictationOperation.Idle
}

/**
 * Orchestrates microphone capture and local inference for the IME without coupling
 * InputMethodService to any specific model runtime or Android view hierarchy.
 */
class VoiceDictationController(
    private val scope: CoroutineScope,
    private val recorder: AudioCaptureSource,
    private val inference: VoiceInferenceEngine,
    private val modelFileProvider: () -> File,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private var operationJob: Job? = null
    private var stoppedAtMs: Long? = null
    private val generation = AtomicLong(0)
    private val mutableState = MutableStateFlow(
        DictationState(modelAvailable = isModelPresent())
    )
    val state = mutableState.asStateFlow()

    fun refreshModelAvailability(): Boolean {
        val available = isModelPresent()
        mutableState.update { current ->
            val stillReady = current.modelReady && available
            current.copy(
                modelAvailable = available,
                modelReady = stillReady,
                activeBackend = if (stillReady) current.activeBackend else null,
            )
        }
        return available
    }

    fun setMode(mode: TranscriptionMode) {
        if (state.value.busy) return
        mutableState.update { it.copy(mode = mode) }
    }

    fun startDictation(onCommit: (String) -> Boolean) {
        if (operationJob != null) return
        val modelFile = modelFileProvider()
        if (!modelFile.isFile || modelFile.length() == 0L) {
            mutableState.update {
                it.copy(
                    modelAvailable = false,
                    modelReady = false,
                    activeBackend = null,
                    status = DictationStatus.MODEL_MISSING,
                    error = InferenceError.MODEL_MISSING,
                )
            }
            return
        }
        val token = generation.incrementAndGet()
        stoppedAtMs = null
        mutableState.update {
            it.copy(
                operation = DictationOperation.Recording,
                status = DictationStatus.RECORDING,
                modelAvailable = true,
                partialText = "",
                lastMetrics = null,
                error = null,
            )
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            var recordingCompleted = false
            try {
                val recorded = recorder.capture()
                recordingCompleted = true
                if (stoppedAtMs == null) stoppedAtMs = clockMs()
                ensureModelReady(modelFile)
                mutableState.update {
                    it.copy(
                        operation = DictationOperation.Processing,
                        status = DictationStatus.TRANSCRIBING,
                        partialText = "",
                    )
                }
                val mode = mutableState.value.mode
                val result: InferenceResult = inference.transcribeAndRewrite(recorded, mode, stoppedAtMs) { partial ->
                    if (generation.get() == token) {
                        mutableState.update { it.copy(partialText = partial) }
                    }
                }
                if (generation.get() == token) {
                    val committed = onCommit(result.text)
                    mutableState.update {
                        it.copy(
                            status = if (committed) DictationStatus.COMMITTED else DictationStatus.COMMIT_FAILED,
                            partialText = result.text,
                            lastCommittedText = if (committed) result.text else it.lastCommittedText,
                            lastMetrics = result.metrics,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                mutableState.update {
                    it.copy(
                        status = DictationStatus.CANCELLED,
                        partialText = "",
                        lastMetrics = null,
                    )
                }
                throw cancelled
            } catch (failure: Exception) {
                val inferenceError = (failure as? VoiceInferenceException)?.error
                val failureStatus = when {
                    !recordingCompleted && inferenceError == null -> DictationStatus.RECORDING_FAILED
                    inferenceError == InferenceError.MODEL_MISSING -> DictationStatus.MODEL_MISSING
                    else -> DictationStatus.INFERENCE_FAILED
                }
                mutableState.update {
                    it.copy(
                        status = failureStatus,
                        partialText = "",
                        lastMetrics = null,
                        error = inferenceError,
                    )
                }
            } finally {
                operationJob = null
                mutableState.update {
                    it.copy(
                        operation = DictationOperation.Idle,
                        modelAvailable = isModelPresent(),
                    )
                }
            }
        }
        operationJob = job
        job.start()
    }

    fun stopDictation() {
        if (state.value.operation == DictationOperation.Recording) {
            stoppedAtMs = clockMs()
            mutableState.update {
                it.copy(
                    operation = DictationOperation.Stopping,
                    status = DictationStatus.STOPPING,
                )
            }
            recorder.stop()
        }
    }

    fun cancel() {
        val activeJob = operationJob ?: return
        generation.incrementAndGet()
        if (state.value.operation == DictationOperation.Recording) {
            recorder.stop()
        }
        mutableState.update {
            it.copy(
                operation = DictationOperation.Cancelling,
                status = DictationStatus.CANCELLED,
                partialText = "",
                lastMetrics = null,
            )
        }
        activeJob.cancel()
    }

    fun release() {
        cancel()
        scope.launch {
            try {
                inference.close()
            } catch (_: Exception) {
                // Prevent native cleanup errors from crashing the IME service on shutdown.
            }
        }
    }

    private suspend fun ensureModelReady(modelFile: File) {
        val current = mutableState.value
        if (current.modelReady && current.activeBackend != null) return
        mutableState.update {
            it.copy(
                operation = DictationOperation.Loading,
                status = DictationStatus.LOADING_MODEL,
            )
        }
        val preferred = current.preferredBackend
        try {
            inference.initialize(modelFile, preferred)
            mutableState.update {
                it.copy(modelReady = true, activeBackend = preferred)
            }
        } catch (gpuFailure: VoiceInferenceException) {
            if (preferred == InferenceBackend.GPU && gpuFailure.error == InferenceError.INITIALIZATION) {
                inference.initialize(modelFile, InferenceBackend.CPU)
                mutableState.update {
                    it.copy(modelReady = true, activeBackend = InferenceBackend.CPU)
                }
            } else {
                mutableState.update { it.copy(modelReady = false, activeBackend = null) }
                throw gpuFailure
            }
        }
    }

    private fun isModelPresent(): Boolean {
        val file = modelFileProvider()
        return file.isFile && file.length() > 0L
    }
}
