package dev.nex11.localaivoice.diagnostics

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.nex11.localaivoice.R
import dev.nex11.localaivoice.inference.InferenceBackend
import dev.nex11.localaivoice.inference.TranscriptionMode
import kotlinx.coroutines.launch

/** Isolated audio/runtime spike. Never commits text or accesses a target app's editor. */
class AudioSpikeActivity : AppCompatActivity() {
    private lateinit var model: AudioSpikeViewModel
    private lateinit var status: TextView
    private lateinit var modelStatus: TextView
    private lateinit var permissionStatus: TextView
    private lateinit var audioStatus: TextView
    private lateinit var result: TextView
    private lateinit var metrics: TextView
    private lateinit var backend: Spinner
    private lateinit var modes: RadioGroup
    private lateinit var importModel: Button
    private lateinit var load: Button
    private lateinit var release: Button
    private lateinit var record: Button
    private lateinit var stop: Button
    private lateinit var importAudio: Button
    private lateinit var exportAudio: Button
    private lateinit var transcribe: Button
    private lateinit var cancel: Button
    private lateinit var grantPermission: Button
    private lateinit var permissionSettings: Button

    private val modelPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { model.importModel(it) }
    }
    private val audioPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { model.importAudio(it) }
    }
    private val exportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        uri?.let { model.exportAudio(it) }
    }
    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        renderPermission()
        if (granted) model.startRecording()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[AudioSpikeViewModel::class.java]
        val padding = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        val scroll = ScrollView(this).apply { addView(column) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        fun label(resource: Int) = TextView(this).apply {
            setText(resource)
            textSize = 16f
            setPadding(0, padding / 2, 0, padding / 2)
            column.addView(this)
        }
        fun button(resource: Int, action: () -> Unit) = Button(this).apply {
            setText(resource)
            setOnClickListener { action() }
            column.addView(this)
        }
        label(R.string.spike_intro)
        status = label(R.string.spike_idle).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        modelStatus = label(R.string.spike_model_missing)
        button(R.string.spike_model_source) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/google/gemma-3n-E2B-it-litert-lm")))
        }
        importModel = button(R.string.spike_import_model) { modelPicker.launch(arrayOf("*/*")) }
        backend = Spinner(this).apply {
            id = R.id.backend_selector
            adapter = ArrayAdapter(this@AudioSpikeActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.spike_gpu), getString(R.string.spike_cpu)))
            column.addView(this)
        }
        load = button(R.string.spike_load_model) {
            model.initialize(if (backend.selectedItemPosition == 0) InferenceBackend.GPU else InferenceBackend.CPU)
        }
        release = button(R.string.spike_release_model) { model.releaseModel() }
        label(R.string.spike_audio_instructions)
        permissionStatus = label(R.string.spike_permission_needed)
        grantPermission = button(R.string.spike_grant_permission) { requestMicrophone() }
        permissionSettings = button(R.string.spike_permission_settings) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        record = button(R.string.spike_record) { requestMicrophone() }
        stop = button(R.string.spike_stop) { model.stopRecording() }
        importAudio = button(R.string.spike_import_audio) { audioPicker.launch(arrayOf("*/*")) }
        exportAudio = button(R.string.spike_export_audio) { exportPicker.launch("local-ai-voice-test.wav") }
        audioStatus = label(R.string.spike_no_audio)
        modes = RadioGroup(this).apply {
            id = R.id.transcription_modes
            addView(RadioButton(this@AudioSpikeActivity).apply { id = R.id.mode_smart; setText(R.string.spike_smart) })
            addView(RadioButton(this@AudioSpikeActivity).apply { id = R.id.mode_raw; setText(R.string.spike_raw) })
            check(R.id.mode_smart)
            column.addView(this)
        }
        transcribe = button(R.string.spike_transcribe) {
            model.transcribe(if (modes.checkedRadioButtonId == R.id.mode_raw) TranscriptionMode.RAW else TranscriptionMode.SMART)
        }
        cancel = button(R.string.spike_cancel) { model.cancel() }
        result = label(R.string.spike_result_placeholder).apply { setTextIsSelectable(true); isSaveEnabled = false }
        metrics = label(R.string.spike_metrics_placeholder).apply { setTextIsSelectable(true); isSaveEnabled = false }
        setContentView(scroll)
        render(model.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { model.state.collect { render(it) } }
        }
        ViewCompat.requestApplyInsets(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (::permissionStatus.isInitialized) renderPermission()
    }

    override fun onStop() {
        model.onScreenStopped()
        super.onStop()
    }

    private fun hasMicrophone() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestMicrophone() {
        if (model.state.value.busy) return
        if (hasMicrophone()) model.startRecording() else {
            getPreferences(MODE_PRIVATE).edit().putBoolean("microphone_requested", true).apply()
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun renderPermission() {
        val granted = hasMicrophone()
        val deniedPermanently = !granted && getPreferences(MODE_PRIVATE).getBoolean("microphone_requested", false) &&
            !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        permissionStatus.setText(when {
            granted -> R.string.spike_permission_granted
            deniedPermanently -> R.string.spike_permission_permanent
            else -> R.string.spike_permission_needed
        })
        grantPermission.visibility = if (granted) View.GONE else View.VISIBLE
        permissionSettings.visibility = if (granted) View.GONE else View.VISIBLE
    }

    private fun render(state: SpikeState) {
        renderPermission()
        status.text = if (state.operation is SpikeOperation.Importing) {
            val progress = state.operation
            getString(R.string.spike_import_progress, progress.bytes / (1024 * 1024), progress.total?.let { "${it / (1024 * 1024)} MB" } ?: "?")
        } else getString(state.message) + (state.errorCode?.let { "\n[$it]" } ?: "")
        modelStatus.text = when {
            state.modelReady -> getString(R.string.spike_ready_details, state.backend?.name ?: "", state.initializationMs ?: 0L)
            state.modelAvailable -> getString(R.string.spike_imported)
            else -> getString(R.string.spike_model_missing)
        }
        importModel.isEnabled = !state.busy
        load.isEnabled = !state.busy && state.modelAvailable
        release.isEnabled = !state.busy && state.modelReady
        backend.isEnabled = !state.busy
        record.isEnabled = !state.busy
        grantPermission.isEnabled = !state.busy
        permissionSettings.isEnabled = !state.busy
        stop.isEnabled = state.operation == SpikeOperation.Recording
        importAudio.isEnabled = !state.busy
        exportAudio.isEnabled = !state.busy && state.audioBytes != null
        transcribe.isEnabled = !state.busy && state.modelReady && state.audioBytes != null
        cancel.isEnabled = state.busy && state.operation != SpikeOperation.Cancelling
        for (index in 0 until modes.childCount) modes.getChildAt(index).isEnabled = !state.busy
        audioStatus.text = state.audioDurationMs?.let { getString(R.string.spike_audio_details, it, state.audioBytes ?: 0) }
            ?: getString(R.string.spike_no_audio)
        result.text = state.text.ifEmpty { getString(R.string.spike_result_placeholder) }
        metrics.text = state.metrics?.let {
            getString(R.string.spike_metrics, it.audioDurationMs, it.preprocessingMs, it.initializationMs,
                it.firstOutputMs?.toString() ?: "—", it.inferenceMs, it.totalRequestMs,
                it.postStopMs?.toString() ?: "—", it.approximatePssKb / 1024)
        } ?: getString(R.string.spike_metrics_placeholder)
    }
}
