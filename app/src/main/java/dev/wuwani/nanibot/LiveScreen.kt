package dev.wuwani.nanibot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

/** The game, as big as the screen allows. Tap / drag / type while nothing runs or the farmer is paused. */
@Composable
fun LiveScreen(prefs: Prefs, api: Api, active: Boolean, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val stream = rememberStream(if (prefs.isSet) prefs.base() + "/stream" else null, prefs.key, active)
    val status = rememberBotStatus(prefs, api, active)
    var touch by remember { mutableStateOf(false) }
    var keyboard by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val frame = stream.frame
    val running = status.running
    val paused = status.paused

    val (pillText, pillColor) = when {
        !prefs.isSet -> "Set up the laptop in Settings" to Warn
        stream.live && running.isNotEmpty() -> "${if (paused) "Paused" else "Running"} · ${stream.fps} fps" to (if (paused) Warn else Good)
        stream.live -> "Live · ${stream.fps} fps" to Accent
        status.afUp -> "Game window not visible" to Warn
        status.helperUp == true -> "AutoFarmers is closed" to Warn
        stream.failCode == 403 -> "Wrong key" to Bad
        status.helperUp == false -> (if (Tailnet.needsLogin) "Sign in to Tailscale (Settings)" else "Laptop unreachable") to Bad
        else -> "Connecting…" to Muted
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f).fillMaxWidth().background(Color.Black).onSizeChanged { box = it }
                .pointerInput(touch, frame?.width, frame?.height) {
                    if (!touch) return@pointerInput
                    detectTapGestures { p ->
                        val f = frame ?: return@detectTapGestures
                        val (fx, fy) = fitFraction(p, box, f.width, f.height) ?: return@detectTapGestures
                        scope.launch {
                            val m = api.postMsg("/tap", JSONObject().put("fx", fx.toDouble()).put("fy", fy.toDouble()))
                            if (!m.startsWith("Tapped")) toast(m)
                        }
                    }
                }
                .pointerInput(touch, frame?.width, frame?.height) {
                    if (!touch) return@pointerInput
                    var last = 0L
                    var pos = Offset.Zero
                    fun send(action: String) {
                        val f = frame ?: return
                        val (fx, fy) = fitFraction(pos, box, f.width, f.height, clamp = true) ?: return
                        scope.launch {
                            val m = api.postMsg("/mouse", JSONObject().put("action", action).put("fx", fx.toDouble()).put("fy", fy.toDouble()))
                            if (action == "down" && m != "ok") toast(m)
                        }
                    }
                    detectDragGestures(
                        onDragStart = { pos = it; send("down") },
                        onDrag = { ch, d ->
                            ch.consume(); pos += d
                            val now = System.currentTimeMillis()
                            if (now - last > 30) { last = now; send("move") }
                        },
                        onDragEnd = { send("up") },
                        onDragCancel = { send("up") },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            if (frame != null) Image(frame, "Game", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (!stream.live) NoSignal(pillText, busy = status.helperUp != false && prefs.isSet,
                extra = if (status.helperUp == true && !status.afUp) ({
                    ActionButton("Open AutoFarmers", Icons.Rounded.PowerSettingsNew) {
                        scope.launch { toast(api.postMsg("/launch", JSONObject(), helper = true)) }
                    }
                }) else null)
            StatusPill(pillText, pillColor, Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 10.dp, end = 72.dp))

            OverlayTools(prefs.toolsHidden, { prefs.toolsHidden = it }, Modifier.align(Alignment.CenterEnd), marked = touch) {
                OverlayButton(Icons.Rounded.TouchApp, "Touch", on = touch) { touch = !touch; toast(if (touch) "Touch on" else "Touch off") }
                if (running.isNotEmpty()) {
                    OverlayButton(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Resume" else "Pause", on = paused) {
                        scope.launch { toast(api.cmd(if (paused) "!resume" else "!pause")); status.poke++ }
                    }
                }
                OverlayButton(Icons.Rounded.Keyboard, "Keyboard", on = keyboard) { keyboard = !keyboard }
            }
        }
        AnimatedVisibility(keyboard) {
            LiveKeyboard(
                onText = { t -> scope.launch { api.postMsg("/key", JSONObject().put("text", t)).let { if (!it.startsWith("Typed")) toast(it) } } },
                onKey = { k, _ -> scope.launch { api.postMsg("/key", JSONObject().put("key", k)) } },
                keys = listOf("Esc" to "esc", "Tab" to "tab", "Enter" to "enter"),
                modifiers = false,
            )
        }
    }
}
