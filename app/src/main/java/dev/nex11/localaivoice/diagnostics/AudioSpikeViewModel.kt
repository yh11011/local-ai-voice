package dev.nex11.localaivoice.diagnostics

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.nex11.localaivoice.R
import dev.nex11.localaivoice.audio.AudioRecorder
import dev.nex11.localaivoice.audio.RecordedAudio
import dev.nex11.localaivoice.audio.WavDecoder
import dev.nex11.localaivoice.inference.InferenceBackend
import dev.nex11.localaivoice.inference.InferenceError
import dev.nex11.localaivoice.inference.LiteRtVoiceInferenceEngine
import dev.nex11.localaivoice.inference.TranscriptionMode
import dev.nex11.localaivoice.inference.VoiceInferenceEngine
import dev.nex11.localaivoice.inference.VoiceInferenceException
import dev.nex11.localaivoice.metrics.InferenceMetrics
import dev.nex11.localaivoice.model.LocalModelStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SpikeOperation {
    data object Idle : SpikeOperation
    data class Importing(val bytes: Long = 0, val total: Long? = null) : SpikeOperation
    data object Loading : SpikeOperation
    data object Recording : SpikeOperation
    data object Stopping : SpikeOperation
    data object ReadingAudio : SpikeOperation
    data object Processing : SpikeOperation
    data object Exporting : SpikeOperation
    data object Releasing : SpikeOperation
    data object Cancelling : SpikeOperation
}

data class SpikeState(
    val operation: SpikeOperation = SpikeOperation.Idle,
    val modelAvailable: Boolean = false,
    val modelReady: Boolean = false,
    val backend: InferenceBackend? = null,
    val initializationMs: Long? = null,
    val audioDurationMs: Long? = null,
    val audioBytes: Int? = null,
    val text: String = "",
    val metrics: InferenceMetrics? = null,
    val message: Int = R.string.spike_idle,
    val errorCode: String? = null,
) {
    val busy: Boolean get() = operation != SpikeOperation.Idle
}

/** Development-only orchestration; owns no IME or editor connection. */
class AudioSpikeViewModel(application: Application) : AndroidViewModel(application) {
    private val modelStore = LocalModelStore(application)
    private val inference: VoiceInferenceEngine = LiteRtVoiceInferenceEngine(File(application.cacheDir, "litert"))
    private val recorder = AudioRecorder()
    private var audio: RecordedAudio? = null
    private var stoppedAtMs: Long? = null
    private var operationJob: Job? = null
    private val generation = AtomicLong(0)
    private val mutableState = MutableStateFlow(SpikeState(modelAvailable = modelStore.modelFile.isFile))
    val state = mutableState.asStateFlow()

    fun importModel(uri: Uri) = runOperation(SpikeOperation.Importing(), R.string.spike_importing) { token ->
        mutableState.update { it.copy(modelReady = false, backend = null, initializationMs = null, text = "", metrics = null) }
        inference.close()
        modelStore.importModel(uri) { bytes, total ->
            if (generation.get() == token) mutableState.update { it.copy(operation = SpikeOperation.Importing(bytes, total)) }
        }
        mutableState.update { it.copy(modelAvailable = true, message = R.string.spike_imported) }
    }

    fun initialize(backend: InferenceBackend) = runOperation(SpikeOperation.Loading, R.string.spike_loading) {
        mutableState.update { it.copy(modelReady = false, backend = null, initializationMs = null, text = "", metrics = null) }
        val elapsed = inference.initialize(modelStore.modelFile, backend)
        mutableState.update { it.copy(modelReady = true, backend = backend, initializationMs = elapsed, message = R.string.spike_model_ready) }
    }

    fun startRecording() = runOperation(SpikeOperation.Recording, R.string.spike_recording) {
        audio = null
        stoppedAtMs = null
        mutableState.update { it.copy(audioDurationMs = null, audioBytes = null, text = "", metrics = null) }
        val recorded = recorder.capture()
        if (stoppedAtMs == null) stoppedAtMs = SystemClock.elapsedRealtime()
        setAudio(recorded)
    }

    fun stopRecording() {
        if (state.value.operation == SpikeOperation.Recording) {
            stoppedAtMs = SystemClock.elapsedRealtime()
            mutableState.update { it.copy(operation = SpikeOperation.Stopping, message = R.string.spike_stopping) }
            recorder.stop()
        }
    }

    fun importAudio(uri: Uri) = runOperation(SpikeOperation.ReadingAudio, R.string.spike_reading_audio) {
        audio = null
        stoppedAtMs = null
        mutableState.update { it.copy(audioDurationMs = null, audioBytes = null, text = "", metrics = null) }
        val recorded = withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= WavDecoder.MAX_FILE_BYTES) { "WAV is too large" }
                    output.write(buffer, 0, count)
                }
                WavDecoder.decode(output.toByteArray())
            } ?: error("Cannot read selected WAV")
        }
        stoppedAtMs = null // An imported fixture has no measured recording-stop timestamp.
        setAudio(recorded)
    }

    private fun setAudio(recorded: RecordedAudio) {
        audio = recorded
        mutableState.update { it.copy(
            audioDurationMs = recorded.durationMs, audioBytes = recorded.pcm.size,
            text = "", metrics = null, message = R.string.spike_audio_ready,
        ) }
    }

    fun exportAudio(uri: Uri) = runOperation(SpikeOperation.Exporting, R.string.spike_exporting) {
        val recorded = checkNotNull(audio)
        withContext(Dispatchers.IO) {
            val output = getApplication<Application>().contentResolver.openOutputStream(uri, "w")
                ?: error("Cannot write selected WAV")
            try { output.write(recorded.toWav()) } finally { output.close() }
        }
        mutableState.update { it.copy(message = R.string.spike_exported) }
    }

    fun transcribe(mode: TranscriptionMode) = runOperation(SpikeOperation.Processing, R.string.spike_processing) { token ->
        val recorded = checkNotNull(audio)
        mutableState.update { it.copy(text = "", metrics = null) }
        val result = inference.transcribeAndRewrite(recorded, mode, stoppedAtMs) { partial ->
            if (generation.get() == token) mutableState.update { it.copy(text = partial) }
        }
        mutableState.update { it.copy(text = result.text, metrics = result.metrics, message = R.string.spike_complete) }
    }

    fun releaseModel() = runOperation(SpikeOperation.Releasing, R.string.spike_releasing) {
        mutableState.update { it.copy(modelReady = false, backend = null) }
        inference.close()
        mutableState.update { it.copy(message = R.string.spike_released) }
    }

    fun cancel() {
        if (operationJob == null) return
        generation.incrementAndGet() // Reject callbacks from the cancelled request immediately.
        mutableState.update { it.copy(operation = SpikeOperation.Cancelling, message = R.string.spike_cancelling, text = "", metrics = null) }
        operationJob?.cancel()
    }

    fun onScreenStopped() {
        when (state.value.operation) {
            SpikeOperation.Recording, SpikeOperation.Stopping, SpikeOperation.Processing, SpikeOperation.Loading -> cancel()
            else -> Unit
        }
    }

    private fun runOperation(operation: SpikeOperation, message: Int, block: suspend (Long) -> Unit) {
        if (operationJob != null) return
        val token = generation.incrementAndGet()
        mutableState.update { it.copy(operation = operation, message = message, errorCode = null) }
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                block(token)
            } catch (cancelled: CancellationException) {
                mutableState.update { it.copy(message = R.string.spike_cancelled) }
                throw cancelled
            } catch (failure: Exception) {
                val error = (failure as? VoiceInferenceException)?.error
                val resource = when (error) {
                    InferenceError.MODEL_MISSING -> R.string.spike_model_missing
                    InferenceError.NOT_INITIALIZED -> R.string.spike_model_not_ready
                    InferenceError.UNSUPPORTED_RUNTIME -> R.string.spike_runtime_unsupported
                    InferenceError.INITIALIZATION -> R.string.spike_initialization_failed
                    InferenceError.GENERATION -> R.string.spike_generation_failed
                    InferenceError.EMPTY_RESULT -> R.string.spike_empty_result
                    null -> when (operation) {
                        is SpikeOperation.Importing -> R.string.spike_import_failed
                        SpikeOperation.ReadingAudio -> R.string.spike_audio_import_failed
                        SpikeOperation.Recording -> R.string.spike_recording_failed
                        SpikeOperation.Exporting -> R.string.spike_export_failed
                        else -> R.string.spike_operation_failed
                    }
                }
                // Do not display/log exception messages that could contain dictated content.
                mutableState.update { it.copy(message = resource, text = "", metrics = null, errorCode = error?.name ?: failure.javaClass.simpleName) }
            } finally {
                operationJob = null
                mutableState.update { it.copy(operation = SpikeOperation.Idle, modelAvailable = modelStore.modelFile.isFile) }
            }
        }
        operationJob = job
        job.start()
    }

    override fun onCleared() {
        generation.incrementAndGet()
        audio = null
        operationJob?.cancel()
        val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        cleanup.launch {
            try {
                inference.close()
            } catch (_: Exception) {
                // The screen is gone; a native cleanup failure must not crash the IME process.
            } finally {
                cleanup.cancel()
            }
        }
        super.onCleared()
    }
}
