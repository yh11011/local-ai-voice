package dev.nex11.localaivoice.transcription

import dev.nex11.localaivoice.audio.AudioCaptureSource
import dev.nex11.localaivoice.audio.RecordedAudio
import dev.nex11.localaivoice.inference.InferenceBackend
import dev.nex11.localaivoice.inference.InferenceError
import dev.nex11.localaivoice.inference.InferenceResult
import dev.nex11.localaivoice.inference.TranscriptionMode
import dev.nex11.localaivoice.inference.VoiceInferenceEngine
import dev.nex11.localaivoice.inference.VoiceInferenceException
import dev.nex11.localaivoice.metrics.InferenceMetrics
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDictationControllerTest {
    private val sampleMetrics = InferenceMetrics(
        audioDurationMs = 1_000,
        preprocessingMs = 5,
        initializationMs = 120,
        firstOutputMs = 80,
        inferenceMs = 240,
        totalRequestMs = 245,
        postStopMs = 250,
        approximatePssKb = 512_000,
    )

    @Test
    fun recordsTranscribesAndReusesInitializedModelAcrossDictations() = runBlocking {
        val tempModel = Files.createTempFile("gemma-test", ".litertlm").toFile().apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
            deleteOnExit()
        }
        var stopCalled = false
        val fakeRecorder = object : AudioCaptureSource {
            override fun stop() { stopCalled = true }
            override suspend fun capture(): RecordedAudio = RecordedAudio(ByteArray(32_000) { 1 })
        }
        val initializedBackends = mutableListOf<InferenceBackend>()
        val usedModes = mutableListOf<TranscriptionMode>()
        val fakeEngine = object : VoiceInferenceEngine {
            override suspend fun initialize(model: File, backend: InferenceBackend): Long {
                initializedBackends.add(backend)
                return 120L
            }
            override suspend fun transcribeAndRewrite(
                audio: RecordedAudio,
                mode: TranscriptionMode,
                stoppedAtMs: Long?,
                onPartial: (String) -> Unit,
            ): InferenceResult {
                usedModes.add(mode)
                onPartial("我今天")
                return InferenceResult("我今天九點到。", sampleMetrics)
            }
            override suspend fun close() {}
        }

        val controller = VoiceDictationController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            recorder = fakeRecorder,
            inference = fakeEngine,
            modelFileProvider = { tempModel },
            clockMs = { 1_000L },
        )
        val committed = mutableListOf<String>()
        controller.startDictation { text ->
            committed.add(text)
            true
        }

        assertEquals( listOf("我今天九點到。"), committed)
        assertEquals(DictationStatus.COMMITTED, controller.state.value.status)
        assertEquals(InferenceBackend.GPU, controller.state.value.activeBackend)
        assertEquals(1, initializedBackends.size)
        assertEquals(listOf(TranscriptionMode.SMART), usedModes)

        // Second dictation with RAW mode should reuse the already initialized engine
        controller.setMode(TranscriptionMode.RAW)
        controller.startDictation { text ->
            committed.add(text)
            true
        }
        assertEquals(2, committed.size)
        assertEquals(1, initializedBackends.size)
        assertEquals(listOf(TranscriptionMode.SMART, TranscriptionMode.RAW), usedModes)
        assertFalse(stopCalled)
    }

    @Test
    fun fallsBackToCpuWhenGpuInitializationFails() = runBlocking {
        val tempModel = Files.createTempFile("gemma-fallback", ".litertlm").toFile().apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
            deleteOnExit()
        }
        val fakeRecorder = object : AudioCaptureSource {
            override fun stop() {}
            override suspend fun capture(): RecordedAudio = RecordedAudio(ByteArray(3_200) { 2 })
        }
        val attemptedBackends = mutableListOf<InferenceBackend>()
        val fakeEngine = object : VoiceInferenceEngine {
            override suspend fun initialize(model: File, backend: InferenceBackend): Long {
                attemptedBackends.add(backend)
                if (backend == InferenceBackend.GPU) {
                    throw VoiceInferenceException(InferenceError.INITIALIZATION)
                }
                return 250L
            }
            override suspend fun transcribeAndRewrite(
                audio: RecordedAudio,
                mode: TranscriptionMode,
                stoppedAtMs: Long?,
                onPartial: (String) -> Unit,
            ): InferenceResult = InferenceResult("不是一千五百，是一千五百五十。", sampleMetrics)
            override suspend fun close() {}
        }

        val controller = VoiceDictationController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            recorder = fakeRecorder,
            inference = fakeEngine,
            modelFileProvider = { tempModel },
            clockMs = { 2_000L },
        )
        var committedText: String? = null
        controller.startDictation { text ->
            committedText = text
            true
        }

        assertEquals(listOf(InferenceBackend.GPU, InferenceBackend.CPU), attemptedBackends)
        assertEquals(InferenceBackend.CPU, controller.state.value.activeBackend)
        assertEquals("不是一千五百，是一千五百五十。", committedText)
        assertEquals(DictationStatus.COMMITTED, controller.state.value.status)
    }

    @Test
    fun reportsModelMissingWithoutStartingRecorder() = runBlocking {
        val missingModel = File("build/non-existent-model.litertlm")
        var recorderCalled = false
        val fakeRecorder = object : AudioCaptureSource {
            override fun stop() {}
            override suspend fun capture(): RecordedAudio {
                recorderCalled = true
                return RecordedAudio(ByteArray(3_200) { 1 })
            }
        }
        val fakeEngine = object : VoiceInferenceEngine {
            override suspend fun initialize(model: File, backend: InferenceBackend): Long = 0L
            override suspend fun transcribeAndRewrite(
                audio: RecordedAudio,
                mode: TranscriptionMode,
                stoppedAtMs: Long?,
                onPartial: (String) -> Unit,
            ): InferenceResult = error("Should not be called")
            override suspend fun close() {}
        }

        val controller = VoiceDictationController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            recorder = fakeRecorder,
            inference = fakeEngine,
            modelFileProvider = { missingModel },
            clockMs = { 3_000L },
        )
        var committedText: String? = null
        controller.startDictation { text ->
            committedText = text
            true
        }

        assertFalse(recorderCalled)
        assertNull(committedText)
        assertEquals(DictationStatus.MODEL_MISSING, controller.state.value.status)
        assertEquals(InferenceError.MODEL_MISSING, controller.state.value.error)
    }

    @Test
    fun cancellationStopsRecordingAndPreventsCommit() = runBlocking {
        val tempModel = Files.createTempFile("gemma-cancel", ".litertlm").toFile().apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
            deleteOnExit()
        }
        val gate = CompletableDeferred<RecordedAudio>()
        var stopRequested = false
        val fakeRecorder = object : AudioCaptureSource {
            override fun stop() {
                stopRequested = true
            }
            override suspend fun capture(): RecordedAudio = gate.await()
        }
        val fakeEngine = object : VoiceInferenceEngine {
            override suspend fun initialize(model: File, backend: InferenceBackend): Long = 50L
            override suspend fun transcribeAndRewrite(
                audio: RecordedAudio,
                mode: TranscriptionMode,
                stoppedAtMs: Long?,
                onPartial: (String) -> Unit,
            ): InferenceResult = InferenceResult("不應送出", sampleMetrics)
            override suspend fun close() {}
        }

        val controller = VoiceDictationController(
            scope = CoroutineScope(Dispatchers.Unconfined),
            recorder = fakeRecorder,
            inference = fakeEngine,
            modelFileProvider = { tempModel },
            clockMs = { 4_000L },
        )
        var committed = false
        controller.startDictation {
            committed = true
            true
        }
        assertEquals(DictationOperation.Recording, controller.state.value.operation)

        controller.cancel()
        assertTrue(stopRequested)
        assertFalse(committed)
        assertEquals(DictationOperation.Idle, controller.state.value.operation)
        assertEquals(DictationStatus.CANCELLED, controller.state.value.status)
    }
}
