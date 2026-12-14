package dev.wuwani.nanibot

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val pad = Ui.dp(this, 20)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        col.addView(Ui.title(this, "Laptop connection"))
        col.addView(Ui.muted(this, "Find the IP in the Tailscale app (the laptop, starts with 100.). " +
                "The key is in scripts\\config\\remote_web_key.txt on the laptop."))

        fun field(label: String, value: String, numeric: Boolean = false): EditText {
            col.addView(Ui.label(this, label))
            val e = EditText(this).apply {
                setText(value)
                setSingleLine()
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                setTextColor(getColor(R.color.text))
            }
            col.addView(e)
            return e
        }

        val host = field("Laptop Tailscale IP", prefs.host)
        val port = field("AutoFarmers page port", prefs.port.toString(), true)
        val helperPort = field("Helper port", prefs.helperPort.toString(), true)
        val key = field("Key", prefs.key)

        val result = Ui.muted(this, "")
        fun save() {
            prefs.host = host.text.toString()
            prefs.port = port.text.toString().toIntOrNull() ?: 8765
            prefs.helperPort = helperPort.text.toString().toIntOrNull() ?: 8766
            prefs.key = key.text.toString()
        }

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        row.addView(Button(this).apply {
            text = "Test"
            setOnClickListener {
                save()
                result.text = "Testing..."
                thread {
                    val api = Api(prefs)
                    val h = api.tryGet("/ping", helper = true)
                    val msg = when {
                        h.code == 0 -> "Can't reach the laptop. Is Tailscale on (phone and laptop) and the IP right?"
                        h.code == 403 -> "Laptop found, but the key is wrong."
                        !h.ok -> "Helper answered with error ${h.code}."
                        h.json().optBoolean("autofarmers") -> "✅ Connected to ${h.json().optString("machine")}, AutoFarmers is open."
                        else -> "✅ Connected to ${h.json().optString("machine")}, AutoFarmers is closed."
                    }
                    runOnUiThread { result.text = msg }
                }
            }
        })
        row.addView(Button(this).apply {
            text = "Save"
            setOnClickListener { save(); finish() }
        })
        col.addView(row)
        col.addView(result)

        setContentView(ScrollView(this).apply { addView(col) })
    }
}
