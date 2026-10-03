package dev.nex11.localaivoice.ime

import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.nex11.localaivoice.R

class VoiceImeService : InputMethodService() {
    override fun onCreateInputView(): View {
        val p = (16 * resources.displayMetrics.density).toInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(p, p, p, p)
            addView(TextView(context).apply { text = "Local AI Voice · PoC"; textSize = 18f; gravity = Gravity.CENTER })
            addView(Button(context).apply {
                text = getString(R.string.test_commit)
                setOnClickListener { currentInputConnection?.commitText(getString(R.string.poc_text), 1) }
            })
            addView(Button(context).apply {
                text = getString(R.string.back_keyboard)
                setOnClickListener { returnToPreviousIme() }
            })
        }
    }

    private fun returnToPreviousIme() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && switchToPreviousInputMethod()) return
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }
}
