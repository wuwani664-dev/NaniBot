package dev.wuwani.nanibot

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.hypot

/** Live view of the game on the laptop with tap-to-click and drag. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var api: Api
    private lateinit var status: TextView
    private lateinit var message: TextView
    private lateinit var live: ImageView
    private lateinit var openAf: Button

    private val control = Executors.newSingleThreadExecutor()  // taps/drags in order
    @Volatile private var running = false
    @Volatile private var frameW = 0
    @Volatile private var frameH = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        api = Api(prefs)
        val pad = Ui.dp(this, 12)

        status = TextView(this).apply {
            textSize = 15f; setTextColor(getColor(R.color.text))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        openAf = Button(this).apply {
            text = "Open AutoFarmers"; visibility = View.GONE
            setOnClickListener { launchAutoFarmers() }
        }
        val settings = Button(this).apply {
            text = "⚙"
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad / 2)
            addView(status); addView(openAf); addView(settings)
        }

        live = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
            setOnTouchListener { _, e -> onTouch(e); true }
        }
        val liveBox = FrameLayout(this).apply {
            addView(live, FrameLayout.LayoutParams(-1, -1))
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        message = Ui.muted(this, "Tap the picture to click, drag to drag.").apply {
            setPadding(pad, pad / 2, pad, pad)
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(top); addView(liveBox); addView(message)
        })
    }

    override fun onResume() {
        super.onResume()
        if (!prefs.isSet) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        running = true
        status.text = "Connecting..."
        Thread { frameLoop() }.start()
    }

    override fun onPause() {
        super.onPause()
        running = false
    }

    // ── live view: one continuous MJPEG stream (/stream), as many pictures a second as the laptop sends ──
    private fun frameLoop() {
        var fails = 0
        while (running) {
            var code = 0
            var got = false
            try {
                val c = java.net.URL("http://${prefs.host}:${prefs.port}/stream").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 5000
                c.setRequestProperty("X-Key", prefs.key)
                code = c.responseCode
                if (code == 200) {
                    val input = java.io.BufferedInputStream(c.inputStream, 1 shl 16)
                    val opts = BitmapFactory.Options().apply { inMutable = true }
                    var frames = 0
                    var since = System.currentTimeMillis()
                    while (running) {
                        val len = readPartLength(input) ?: break
                        val buf = ByteArray(len)
                        var off = 0
                        while (off < len) {
                            val n = input.read(buf, off, len - off)
                            if (n < 0) break
                            off += n
                        }
                        if (off < len) break
                        val bmp = BitmapFactory.decodeByteArray(buf, 0, len, opts) ?: continue
                        got = true; fails = 0
                        frameW = bmp.width; frameH = bmp.height
                        frames++
                        val now = System.currentTimeMillis()
                        val fpsText = if (now - since >= 1000) {
                            val t = "🟢 Live · ${frames * 1000 / (now - since)} fps"
                            frames = 0; since = now; t
                        } else null
                        runOnUiThread {
                            live.setImageBitmap(bmp)
                            openAf.visibility = View.GONE
                            if (fpsText != null) status.text = fpsText
                            else if (!status.text.startsWith("🟢")) status.text = "🟢 Live"
                        }
                    }
                }
                c.disconnect()
            } catch (e: Exception) {
                // dropped: reconnect below
            }
            if (!running) break
            if (!got) {
                fails++
                if (fails == 1 || fails % 5 == 0) checkLaptop(if (code == 200) 503 else code)
                Thread.sleep(1500)
            }
        }
    }

    /** Reads one part's headers ("--frame", "Content-Type", "Content-Length: N", blank line); returns N. */
    private fun readPartLength(input: java.io.InputStream): Int? {
        var length: Int? = null
        var seenHeader = false
        val line = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return null
            if (b == '\n'.code) {
                val text = line.toString().trim()
                line.setLength(0)
                if (text.isEmpty()) {
                    if (seenHeader && length != null) return length
                    continue
                }
                seenHeader = true
                if (text.startsWith("Content-Length:", ignoreCase = true)) {
                    length = text.substringAfter(":").trim().toIntOrNull()
                }
            } else if (b != '\r'.code) {
                line.append(b.toChar())
                if (line.length > 200) line.setLength(0)
            }
        }
    }

    /** The picture didn't come: ask the always-on helper what's going on. */
    private fun checkLaptop(frameCode: Int) {
        val h = api.tryGet("/ping", helper = true, timeoutMs = 4000)
        val (text, showOpen) = when {
            frameCode == 403 || h.code == 403 -> "🔑 Wrong key - check settings" to false
            frameCode == 503 -> "🟡 AutoFarmers is open, but the game window isn't visible" to false
            h.code == 0 -> "🔴 Laptop offline (asleep, or Tailscale off?)" to false
            h.json().optBoolean("autofarmers") -> "🟡 AutoFarmers is starting..." to false
            else -> "🟠 Laptop online, AutoFarmers is closed" to true
        }
        runOnUiThread {
            status.text = text
            openAf.visibility = if (showOpen) View.VISIBLE else View.GONE
        }
    }

    private fun launchAutoFarmers() {
        openAf.isEnabled = false
        control.execute {
            val r = api.tryPost("/launch", JSONObject(), helper = true)
            val msg = if (r.code == 0) "Couldn't reach the laptop." else r.json().optString("msg", "Error ${r.code}")
            runOnUiThread { message.text = msg; openAf.isEnabled = true }
        }
    }

    // ── tap and drag ──
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var lastMove = 0L

    /** Touch point -> fraction of the game picture (0..1), or null when outside it. */
    private fun toFraction(x: Float, y: Float): Pair<Float, Float>? {
        val bw = frameW; val bh = frameH
        if (bw == 0 || bh == 0) return null
        val vw = live.width.toFloat(); val vh = live.height.toFloat()
        val scale = minOf(vw / bw, vh / bh)
        val left = (vw - bw * scale) / 2; val top = (vh - bh * scale) / 2
        val fx = (x - left) / (bw * scale); val fy = (y - top) / (bh * scale)
        return if (fx in 0f..1f && fy in 0f..1f) fx to fy else null
    }

    private fun send(path: String, fx: Float, fy: Float, action: String? = null, showReply: Boolean = false) {
        val data = JSONObject().put("fx", fx.toDouble()).put("fy", fy.toDouble())
        if (action != null) data.put("action", action)
        control.execute {
            val r = api.tryPost(path, data, timeoutMs = 5000)
            if (showReply) {
                val msg = if (r.code == 0) "Couldn't reach the laptop." else r.json().optString("msg", "Error ${r.code}")
                runOnUiThread { message.text = msg }
            }
        }
    }

    private fun onTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(e.x - downX, e.y - downY) > Ui.dp(this, 12)) {
                    val start = toFraction(downX, downY) ?: return
                    dragging = true
                    send("/mouse", start.first, start.second, "down", showReply = true)
                }
                val now = System.currentTimeMillis()
                if (dragging && now - lastMove > 40) {
                    lastMove = now
                    val p = toFraction(e.x, e.y) ?: return
                    send("/mouse", p.first, p.second, "move")
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    val p = toFraction(e.x, e.y) ?: toFraction(downX, downY) ?: return
                    send("/mouse", p.first, p.second, "up")
                    dragging = false
                } else {
                    val p = toFraction(e.x, e.y) ?: return
                    send("/tap", p.first, p.second, showReply = true)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    val p = toFraction(downX, downY) ?: return
                    send("/mouse", p.first, p.second, "up")
                    dragging = false
                }
            }
        }
    }
}
