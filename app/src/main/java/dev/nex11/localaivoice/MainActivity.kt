package dev.nex11.localaivoice

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.nex11.localaivoice.ime.VoiceImeService
import dev.nex11.localaivoice.diagnostics.AudioSpikeActivity

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (24 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        val scroll = ScrollView(this).apply { addView(layout) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        layout.addView(TextView(this).apply {
            text = getString(R.string.intro)
            textSize = 18f
        })
        status = TextView(this).apply { textSize = 16f }
        layout.addView(status)
        layout.addView(Button(this).apply {
            text = getString(R.string.enable_ime)
            setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        })
        layout.addView(TextView(this).apply { text = getString(R.string.test_instructions) })
        layout.addView(EditText(this).apply {
            id = R.id.test_editor
            hint = getString(R.string.test_editor_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setSelectAllOnFocus(false)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(Button(this).apply {
            text = getString(R.string.choose_ime)
            setOnClickListener { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        })
        layout.addView(Button(this).apply {
            text = getString(R.string.open_audio_spike)
            setOnClickListener { startActivity(Intent(this@MainActivity, AudioSpikeActivity::class.java)) }
        })
        layout.addView(TextView(this).apply { text = getString(R.string.prototype_limitations) })
        setContentView(scroll)
        ViewCompat.requestApplyInsets(scroll)
    }

    override fun onResume() {
        super.onResume()
        val manager = getSystemService(InputMethodManager::class.java)
        val component = ComponentName(this, VoiceImeService::class.java)
        val enabled = manager.enabledInputMethodList.any {
            ComponentName(it.packageName, it.serviceName) == component
        }
        val selected = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let(ComponentName::unflattenFromString) == component
        status.setText(when {
            !enabled -> R.string.ime_disabled
            selected -> R.string.ime_selected
            else -> R.string.ime_enabled
        })
    }
}
