package dev.nex11.localaivoice.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.os.Build
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

interface AudioCaptureSource {
    fun stop()
    suspend fun capture(): RecordedAudio
}

/** One capture at a time. Caller owns permission and cancels its Job on lifecycle interruption. */
class AudioRecorder : AudioCaptureSource {
    private val running = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)

    override fun stop() { stopRequested.set(true) }

    @SuppressLint("MissingPermission") // Checked by the foreground test Activity or IME before capture.
    override suspend fun capture(): RecordedAudio {
        check(running.compareAndSet(false, true)) { "A recording is already active" }
        stopRequested.set(false)
        return try {
            withContext(Dispatchers.IO) { captureOnWorker() }
        } finally {
            running.set(false)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun captureOnWorker(): RecordedAudio {
        var recorder: AudioRecord? = null
        try {
            val sampleRate = 16_000
            val minimum = AudioRecord.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            )
            check(minimum > 0) { "16 kHz mono PCM is unavailable on this device" }
            val device = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(minimum, 6_400))
                .build()
            recorder = device
            check(device.state == AudioRecord.STATE_INITIALIZED) { "Microphone initialization failed" }
            device.startRecording()
            check(device.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone start failed" }
            val buffer = ByteArray(3_200)
            val output = ByteArrayOutputStream()
            val maxBytes = sampleRate * 2 * 30
            val startedAt = SystemClock.elapsedRealtime()
            while (!stopRequested.get() && output.size() < maxBytes &&
                SystemClock.elapsedRealtime() - startedAt < 30_000) {
                currentCoroutineContext().ensureActive()
                check(Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || device.activeRecordingConfiguration?.isClientSilenced != true) {
                    "Microphone capture was silenced or interrupted"
                }
                val count = device.read(buffer, 0, minOf(buffer.size, maxBytes - output.size()), AudioRecord.READ_NON_BLOCKING)
                check(count >= 0) { "Microphone read failed ($count)" }
                if (count > 0) output.write(buffer, 0, count) else delay(10)
            }
            currentCoroutineContext().ensureActive()
            return RecordedAudio(output.toByteArray())
        } finally {
            recorder?.let { device ->
                try {
                    if (device.recordingState == AudioRecord.RECORDSTATE_RECORDING) device.stop()
                } finally {
                    device.release()
                }
            }
        }
    }
}
