package dev.nex11.localaivoice.ime

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.nex11.localaivoice.R

class VoiceImeService : InputMethodService() {
    private var editorActive = false
    private var sensitiveEditor = false
    private var status: TextView? = null
    private var commitButton: Button? = null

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
        updateEditorState()
    }

    override fun onFinishInput() {
        editorActive = false
        updateEditorState()
        super.onFinishInput()
    }

    override fun onCreateInputView(): View {
        val padding = (16 * resources.displayMetrics.density).toInt()
        return LinearLayout(this).apply {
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
            commitButton = Button(context).apply {
                text = getString(R.string.test_commit)
                setOnClickListener {
                    val connection = currentInputConnection
                    if (!editorActive || sensitiveEditor || connection == null) {
                        updateEditorState()
                        return@setOnClickListener
                    }
                    val committed = connection.commitText(getString(R.string.poc_text), 1)
                    status?.setText(if (committed) R.string.commit_success else R.string.commit_failed)
                }
            }
            addView(commitButton)
            addView(Button(context).apply {
                text = getString(R.string.back_keyboard)
                setOnClickListener { returnToPreviousIme() }
            })
            updateEditorState()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun updateEditorState() {
        commitButton?.isEnabled = editorActive && !sensitiveEditor
        status?.setText(when {
            !editorActive -> R.string.editor_unavailable
            sensitiveEditor -> R.string.sensitive_editor
            else -> R.string.ime_ready
        })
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
