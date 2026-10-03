package dev.nex11.localaivoice

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = (24 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p, p, p, p)
        }
        layout.addView(TextView(this).apply { text = getString(R.string.intro); textSize = 18f })
        layout.addView(Button(this).apply {
            text = getString(R.string.enable_ime)
            setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        })
        layout.addView(Button(this).apply {
            text = getString(R.string.choose_ime)
            setOnClickListener { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        })
        setContentView(layout)
    }
}
