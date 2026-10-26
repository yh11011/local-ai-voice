package dev.nex11.localaivoice.inference

import android.os.Debug
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import dev.nex11.localaivoice.audio.RecordedAudio
import dev.nex11.localaivoice.metrics.InferenceMetrics
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Serializes native runtime ownership; every clip gets a fresh Conversation, reusing the Engine. */
class LiteRtVoiceInferenceEngine(private val cacheDirectory: File) : VoiceInferenceEngine {
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var initializationMs = 0L

    override suspend fun initialize(model: File, backend: InferenceBackend): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!model.isFile || model.length() == 0L) throw VoiceInferenceException(InferenceError.MODEL_MISSING)
            releaseEngine()
            val start = SystemClock.elapsedRealtime()
            var candidate: Engine? = null
            try {
                cacheDirectory.mkdirs()
                Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
                candidate = Engine(EngineConfig(
                    modelPath = model.absolutePath,
                    backend = if (backend == InferenceBackend.GPU) Backend.GPU() else Backend.CPU(),
                    audioBackend = Backend.CPU(),
                    maxNumTokens = 4096,
                    cacheDir = cacheDirectory.absolutePath,
                ))
                candidate.initialize()
                currentCoroutineContext().ensureActive()
                initializationMs = SystemClock.elapsedRealtime() - start
                engine = candidate
                initializationMs
            } catch (cancelled: CancellationException) {
                if (candidate?.isInitialized() == true) candidate.close()
                throw cancelled
            } catch (unsupported: LinkageError) {
                if (candidate?.isInitialized() == true) candidate.close()
                throw VoiceInferenceException(InferenceError.UNSUPPORTED_RUNTIME, unsupported)
            } catch (failure: Exception) {
                if (candidate?.isInitialized() == true) candidate.close()
                throw VoiceInferenceException(InferenceError.INITIALIZATION, failure)
            }
        }
    }

    override suspend fun transcribeAndRewrite(
        audio: RecordedAudio,
        mode: TranscriptionMode,
        stoppedAtMs: Long?,
        onPartial: (String) -> Unit,
    ): InferenceResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val runtime = engine ?: throw VoiceInferenceException(InferenceError.NOT_INITIALIZED)
            val requestStart = SystemClock.elapsedRealtime()
            val preprocessStart = requestStart
            val wav = audio.toWav() // AudioBytes expects encoded audio, not headerless microphone PCM.
            val preprocessingMs = SystemClock.elapsedRealtime() - preprocessStart
            val inferenceStart = SystemClock.elapsedRealtime()
            var conversation: com.google.ai.edge.litertlm.Conversation? = null
            var complete = false
            try {
                conversation = runtime.createConversation(ConversationConfig(
                    samplerConfig = SamplerConfig(topK = 1, topP = 0.95, temperature = 0.0),
                ))
                val request = Contents.of(listOf(
                    Content.AudioBytes(wav),
                    Content.Text(TranscriptionPrompts.forMode(mode)),
                ))
                val text = StringBuilder()
                var firstOutputMs: Long? = null
                // 0.11.0's callbackFlow uses trySend; prevent a full default buffer dropping text chunks.
                conversation.sendMessageAsync(request).buffer(Channel.UNLIMITED).collect { message ->
                    val chunk = message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    if (chunk.isNotEmpty()) {
                        if (firstOutputMs == null) firstOutputMs = SystemClock.elapsedRealtime() - inferenceStart
                        text.append(chunk)
                        onPartial(text.toString())
                    }
                }
                complete = true
                val finalText = text.toString().trim()
                if (TranscriptionPrompts.isNoSpeechPlaceholder(finalText)) {
                    throw VoiceInferenceException(InferenceError.EMPTY_RESULT)
                }
                val endedAt = SystemClock.elapsedRealtime()
                InferenceResult(finalText, InferenceMetrics(
                    audioDurationMs = audio.durationMs,
                    preprocessingMs = preprocessingMs,
                    initializationMs = initializationMs,
                    firstOutputMs = firstOutputMs,
                    inferenceMs = endedAt - inferenceStart,
                    totalRequestMs = endedAt - requestStart,
                    postStopMs = stoppedAtMs?.let { endedAt - it },
                    approximatePssKb = Debug.getPss(),
                ))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (known: VoiceInferenceException) {
                throw known
            } catch (unsupported: LinkageError) {
                throw VoiceInferenceException(InferenceError.UNSUPPORTED_RUNTIME, unsupported)
            } catch (failure: Exception) {
                throw VoiceInferenceException(InferenceError.GENERATION, failure)
            } finally {
                withContext(NonCancellable) {
                    conversation?.let {
                        try {
                            if (!complete) it.cancelProcess()
                        } finally {
                            it.close()
                        }
                    }
                }
            }
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) { mutex.withLock { releaseEngine() } }

    private fun releaseEngine() {
        engine?.let {
            engine = null
            if (it.isInitialized()) it.close()
        }
    }
}
