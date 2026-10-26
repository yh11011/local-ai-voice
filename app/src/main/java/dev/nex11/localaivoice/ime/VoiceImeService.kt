package dev.nex11.localaivoice.ime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import dev.nex11.localaivoice.R
import dev.nex11.localaivoice.audio.AudioRecorder
import dev.nex11.localaivoice.diagnostics.AudioSpikeActivity
import dev.nex11.localaivoice.inference.InferenceError
import dev.nex11.localaivoice.inference.LiteRtVoiceInferenceEngine
import dev.nex11.localaivoice.inference.TranscriptionMode
import dev.nex11.localaivoice.model.LocalModelStore
import dev.nex11.localaivoice.transcription.DictationOperation
import dev.nex11.localaivoice.transcription.DictationState
import dev.nex11.localaivoice.transcription.DictationStatus
import dev.nex11.localaivoice.transcription.VoiceDictationController
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class VoiceImeService : InputMethodService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: VoiceDictationController
    private var stateJob: Job? = null

    private var editorActive = false
    private var sensitiveEditor = false
    private var status: TextView? = null
    private var preview: TextView? = null
    private var modeGroup: RadioGroup? = null
    private var dictationButton: Button? = null
    private var cancelButton: Button? = null
    private var setupButton: Button? = null
    private var commitButton: Button? = null

    override fun onCreate() {
        super.onCreate()
        val modelStore = LocalModelStore(applicationContext)
        controller = VoiceDictationController(
            scope = serviceScope,
            recorder = AudioRecorder(),
            inference = LiteRtVoiceInferenceEngine(File(cacheDir, "litert-ime")),
            modelFileProvider = { modelStore.modelFile },
        )
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        editorActive = attribute != null
        val inputType = attribute?.inputType ?: InputType.TYPE_NULL
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        sensitiveEditor = (inputClass == InputType.TYPE_CLASS_TEXT && variation in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        )) || (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (::controller.isInitialized) controller.refreshModelAvailability()
        render()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (::controller.isInitialized) controller.refreshModelAvailability()
        render()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (::controller.isInitialized) controller.cancel()
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        if (::controller.isInitialized) controller.cancel()
        editorActive = false
        render()
        super.onFinishInput()
    }

    override fun onCreateInputView(): View {
        val padding = (16 * resources.displayMetrics.density).toInt()
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(padding, padding, padding, padding)
            addView(TextView(context).apply {
                text = getString(R.string.ime_panel_title)
                textSize = 18f
                gravity = Gravity.CENTER
            })
            status = TextView(context).apply { gravity = Gravity.CENTER }
            addView(status)
            preview = TextView(context).apply {
                gravity = Gravity.CENTER
                visibility = View.GONE
            }
            addView(preview)
            modeGroup = RadioGroup(context).apply {
                id = R.id.ime_mode_group
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(RadioButton(context).apply {
                    id = R.id.ime_mode_smart
                    text = getString(R.string.spike_smart)
                })
                addView(RadioButton(context).apply {
                    id = R.id.ime_mode_raw
                    text = getString(R.string.spike_raw)
                })
                check(if (controller.state.value.mode == TranscriptionMode.RAW) R.id.ime_mode_raw else R.id.ime_mode_smart)
                setOnCheckedChangeListener { _, checkedId ->
                    controller.setMode(if (checkedId == R.id.ime_mode_raw) TranscriptionMode.RAW else TranscriptionMode.SMART)
                }
            }
            addView(modeGroup)
            dictationButton = Button(context).apply {
                text = getString(R.string.ime_start_dictation)
                setOnClickListener { onDictationClicked() }
            }
            addView(dictationButton)
            cancelButton = Button(context).apply {
                text = getString(R.string.ime_cancel_dictation)
                visibility = View.GONE
                setOnClickListener { controller.cancel() }
            }
            addView(cancelButton)
            setupButton = Button(context).apply {
                text = getString(R.string.ime_open_setup)
                visibility = View.GONE
                setOnClickListener { openSetupScreen() }
            }
            addView(setupButton)
            commitButton = Button(context).apply {
                text = getString(R.string.test_commit)
                setOnClickListener {
                    if (!commitToActiveEditor(getString(R.string.poc_text))) {
                        status?.setText(R.string.commit_failed)
                    } else {
                        status?.setText(R.string.commit_success)
                    }
                }
            }
            addView(commitButton)
            addView(Button(context).apply {
                text = getString(R.string.back_keyboard)
                setOnClickListener {
                    controller.cancel()
                    returnToPreviousIme()
                }
            })
        }
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            controller.state.collect { render(it) }
        }
        render()
        return view
    }

    override fun onDestroy() {
        stateJob?.cancel()
        if (::controller.isInitialized) controller.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun onDictationClicked() {
        val current = controller.state.value
        if (current.operation == DictationOperation.Recording) {
            controller.stopDictation()
            return
        }
        if (current.busy || !editorActive || sensitiveEditor) {
            render(current)
            return
        }
        if (!hasMicrophonePermission()) {
            status?.setText(R.string.ime_permission_missing)
            setupButton?.visibility = View.VISIBLE
            return
        }
        if (!controller.refreshModelAvailability()) {
            status?.setText(R.string.ime_model_missing)
            setupButton?.visibility = View.VISIBLE
            return
        }
        controller.startDictation { recognizedText ->
            commitToActiveEditor(recognizedText)
        }
    }

    private fun commitToActiveEditor(text: String): Boolean {
        val connection = currentInputConnection
        if (!editorActive || sensitiveEditor || connection == null) {
            render()
            return false
        }
        return connection.commitText(text, 1)
    }

    private fun openSetupScreen() {
        startActivity(Intent(this, AudioSpikeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun render(dictation: DictationState = if (::controller.isInitialized) controller.state.value else DictationState()) {
        val canInput = editorActive && !sensitiveEditor
        val hasMic = hasMicrophonePermission()
        val isRecording = dictation.operation == DictationOperation.Recording

        commitButton?.isEnabled = canInput && !dictation.busy
        dictationButton?.isEnabled = canInput && (!dictation.busy || isRecording)
        dictationButton?.setText(if (isRecording) R.string.ime_stop_dictation else R.string.ime_start_dictation)
        cancelButton?.visibility = if (dictation.busy && dictation.operation != DictationOperation.Cancelling) View.VISIBLE else View.GONE
        setupButton?.visibility = if (!hasMic || !dictation.modelAvailable) View.VISIBLE else View.GONE
        modeGroup?.let { group ->
            for (i in 0 until group.childCount) {
                group.getChildAt(i).isEnabled = canInput && !dictation.busy
            }
        }
        preview?.apply {
            if (dictation.partialText.isNotEmpty() && dictation.busy) {
                text = dictation.partialText
                visibility = View.VISIBLE
            } else {
                text = ""
                visibility = View.GONE
            }
        }
        status?.text = when {
            !editorActive -> getString(R.string.editor_unavailable)
            sensitiveEditor -> getString(R.string.sensitive_editor)
            dictation.status == DictationStatus.RECORDING -> getString(R.string.spike_recording)
            dictation.status == DictationStatus.STOPPING -> getString(R.string.spike_stopping)
            dictation.status == DictationStatus.LOADING_MODEL -> getString(R.string.spike_loading)
            dictation.status == DictationStatus.TRANSCRIBING -> getString(R.string.spike_processing)
            dictation.status == DictationStatus.COMMITTED -> getString(
                R.string.ime_dictation_committed,
                dictation.lastMetrics?.inferenceMs ?: 0L,
            )
            dictation.status == DictationStatus.COMMIT_FAILED -> getString(R.string.commit_failed)
            dictation.status == DictationStatus.CANCELLED -> getString(R.string.spike_cancelled)
            dictation.status == DictationStatus.MODEL_MISSING -> getString(R.string.ime_model_missing)
            dictation.status == DictationStatus.RECORDING_FAILED -> getString(R.string.spike_recording_failed)
            dictation.status == DictationStatus.INFERENCE_FAILED -> when (dictation.error) {
                InferenceError.UNSUPPORTED_RUNTIME -> getString(R.string.spike_runtime_unsupported)
                InferenceError.INITIALIZATION -> getString(R.string.spike_initialization_failed)
                InferenceError.EMPTY_RESULT -> getString(R.string.spike_empty_result)
                else -> getString(R.string.spike_generation_failed)
            }
            !hasMic -> getString(R.string.ime_permission_missing)
            !dictation.modelAvailable -> getString(R.string.ime_model_missing)
            else -> getString(R.string.ime_ready)
        }
    }

    private fun returnToPreviousIme() {
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                switchToPreviousInputMethod()
            } catch (_: IllegalStateException) {
                false
            }
        } else false
        if (!switched) {
            status?.setText(R.string.picker_fallback)
            getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        }
    }
}
