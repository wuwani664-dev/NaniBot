package dev.wuwani.nanibot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

/**
 * The whole laptop screen.
 * Tap = click · double tap = double click · long press = right click · drag = hold and drag
 * Two fingers: pinch to zoom / move around, or slide up/down (not zoomed) to scroll.
 */
@Composable
fun LaptopScreen(prefs: Prefs, api: Api, active: Boolean, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var hd by remember { mutableStateOf(prefs.laptopQuality == 1) }
    val url = if (prefs.isSet) prefs.base(helper = true) + "/desktop/stream?" +
        (if (hd) "w=1600&q=70" else "w=1024&q=50") + "&fps=60" else null
    val stream = rememberStream(url, prefs.key, active)
    var keyboard by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    fun clampOffset(o: Offset, s: Float) = Offset(
        o.x.coerceIn(box.width * (1 - s), 0f), o.y.coerceIn(box.height * (1 - s), 0f))

    /** Touch point on screen -> fraction of the laptop screen. */
    fun frac(p: Offset, clamp: Boolean = false): Pair<Float, Float>? {
        val f = stream.frame ?: return null
        val content = (p - offset) / scale
        return fitFraction(content, box, f.width, f.height, clamp)
    }

    fun mouse(action: String, p: Offset? = null, dy: Int = 0) {
        val data = JSONObject().put("action", action)
        if (p != null) { val (fx, fy) = frac(p, clamp = action == "move" || action == "up") ?: return; data.put("fx", fx.toDouble()).put("fy", fy.toDouble()) }
        if (dy != 0) data.put("dy", dy)
        scope.launch { val m = api.postMsg("/desktop/mouse", data, helper = true, timeoutMs = 4000); if (m != "ok") toast(m) }
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f).fillMaxWidth().background(Color.Black).onSizeChanged { box = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { mouse("click", it) },
                        onDoubleTap = { mouse("doubleclick", it) },
                        onLongPress = { mouse("rightclick", it) },
                    )
                }
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var mode = 0  // 0 = undecided, 1 = drag, 2 = two fingers
                        var last = down.position
                        var lastSent = 0L
                        var zoomed = 0f
                        var scrollAcc = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                if (mode == 1) mouse("up", last)
                                mode = 2
                                val zoom = ev.calculateZoom()
                                val pan = ev.calculatePan()
                                val c = ev.calculateCentroid()
                                zoomed += abs(zoom - 1f)
                                if (scale > 1.01f || zoomed > 0.06f) {
                                    val ns = (scale * zoom).coerceIn(1f, 6f)
                                    offset = clampOffset(c - (c - offset) * (ns / scale) + pan, ns)
                                    scale = ns
                                } else {
                                    scrollAcc += pan.y
                                    val step = 28.dp.toPx()
                                    while (abs(scrollAcc) >= step) {  // fingers up = scroll down
                                        val dir = if (scrollAcc < 0) 1 else -1
                                        mouse("scroll", dy = 120 * dir)
                                        scrollAcc += step * dir
                                    }
                                }
                                ev.changes.forEach { it.consume() }
                            } else if (mode != 2) {
                                val ch = pressed[0]
                                if (mode == 0 && (ch.position - down.position).getDistance() > slop) {
                                    mode = 1; mouse("down", down.position)
                                }
                                if (mode == 1) {
                                    last = ch.position
                                    val now = System.currentTimeMillis()
                                    if (now - lastSent > 25) { lastSent = now; mouse("move", last) }
                                    if (ch.positionChange() != Offset.Zero) ch.consume()
                                }
                            }
                        }
                        if (mode == 1) mouse("up", last)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            stream.frame?.let {
                Image(it, "Laptop screen", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f); scaleX = scale; scaleY = scale
                    translationX = offset.x; translationY = offset.y
                })
            }
            if (!stream.live) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (prefs.isSet && stream.failCode != 0) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.height(10.dp))
                Text(when {
                    !prefs.isSet -> "Set up the laptop in Settings"
                    stream.failCode == 403 -> "Wrong key - check Settings"
                    stream.failCode == 0 -> "Can't reach the laptop's helper\n(asleep, Tailscale off, or firewall)"
                    else -> "Connecting…"
                }, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            // floating info + tools
            Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp)) {
                Text(if (stream.live) "● ${stream.fps} fps" + (if (scale > 1.01f) " · ${"%.1f".format(scale)}×" else "") else "○ offline",
                    color = if (stream.live) Good else Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Black.copy(alpha = 0.55f), contentColor = Color.White)
                FilledTonalIconButton(onClick = { mouse("scroll", dy = -360) }, colors = colors) { Icon(Icons.Rounded.KeyboardArrowUp, "Scroll up") }
                FilledTonalIconButton(onClick = { mouse("scroll", dy = 360) }, colors = colors) { Icon(Icons.Rounded.KeyboardArrowDown, "Scroll down") }
                FilledTonalIconButton(onClick = { scale = 1f; offset = Offset.Zero }, colors = colors) { Icon(Icons.Rounded.ZoomOutMap, "Fit") }
                FilledTonalIconButton(onClick = { hd = !hd; prefs.laptopQuality = if (hd) 1 else 0; toast(if (hd) "HD picture" else "Fast picture") },
                    colors = if (hd) IconButtonDefaults.filledTonalIconButtonColors(containerColor = Accent, contentColor = Color.White) else colors) {
                    Icon(Icons.Rounded.Hd, "Quality")
                }
                FilledTonalIconButton(onClick = { keyboard = !keyboard },
                    colors = if (keyboard) IconButtonDefaults.filledTonalIconButtonColors(containerColor = Accent, contentColor = Color.White) else colors) {
                    Icon(Icons.Rounded.Keyboard, "Keyboard")
                }
            }
        }
        AnimatedVisibility(keyboard) {
            LiveKeyboard(
                onText = { t -> scope.launch { api.postMsg("/desktop/key", JSONObject().put("text", t), helper = true) } },
                onKey = { k, mods -> scope.launch {
                    val m = api.postMsg("/desktop/key", JSONObject().put("key", k).put("mods", org.json.JSONArray(mods)), helper = true)
                    if (m != "ok") toast(m)
                } },
                keys = listOf(
                    "Esc" to "esc", "Tab" to "tab", "Del" to "delete", "←" to "left", "↑" to "up", "↓" to "down", "→" to "right",
                    "Home" to "home", "End" to "end", "Win" to "win", "Alt+Tab" to "alt+tab", "Ctrl+C" to "ctrl+c",
                    "Ctrl+V" to "ctrl+v", "Ctrl+Z" to "ctrl+z", "Ctrl+A" to "ctrl+a", "Alt+F4" to "alt+f4", "F5" to "f5",
                ),
                modifiers = true,
            )
        }
    }
}
