package dev.wuwani.nanibot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotScreen(prefs: Prefs, api: Api, active: Boolean, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val stream = rememberStream(if (prefs.isSet) prefs.base() + "/stream" else null, prefs.key, active)

    var info by remember { mutableStateOf<JSONObject?>(null) }
    var helperUp by remember { mutableStateOf<Boolean?>(null) }
    var afUp by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf<String?>(null) }
    var touch by remember { mutableStateOf(true) }
    var keyboard by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }  // "", "farmers", "demons", "logs"
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    // status: /info from AutoFarmers, else ask the helper
    LaunchedEffect(active, prefs.host) {
        while (active && prefs.isSet) {
            val r = api.getJson("/info", timeoutMs = 4000)
            if (r.ok) { info = r.json(); afUp = true; helperUp = true }
            else {
                info = null; afUp = false
                val h = api.getJson("/ping", helper = true, timeoutMs = 4000)
                helperUp = if (h.code == 0) false else h.ok
            }
            delay(3000)
        }
    }

    fun run(text: String, long: Boolean = false) = scope.launch {
        val msg = api.cmd(text)
        if (long || msg.length > 80 || '\n' in msg) reply = msg else toast(msg)
    }

    val running = info?.optJSONArray("running")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()
    val paused = info?.optJSONArray("paused")?.length()?.let { it > 0 } ?: false
    val (pillText, pillColor) = when {
        !prefs.isSet -> "Set up the laptop in Settings" to Warn
        stream.live && running.isNotEmpty() -> "${if (paused) "Paused" else "Running"}: ${running.joinToString()} · ${stream.fps} fps" to (if (paused) Warn else Good)
        stream.live -> "Nothing running · ${stream.fps} fps" to Accent
        afUp -> "Game window not visible" to Warn
        helperUp == true -> "AutoFarmers is closed" to Warn
        helperUp == false && stream.failCode == 403 -> "Wrong key" to Bad
        helperUp == false -> "Laptop unreachable" to Bad
        else -> "Connecting…" to Muted
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bot", fontSize = 28.sp, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                FilterChip(selected = touch, onClick = { touch = !touch },
                    label = { Text(if (touch) "Touch on" else "Touch off") },
                    leadingIcon = { Icon(Icons.Rounded.TouchApp, null, Modifier.size(18.dp)) })
            }
            Spacer(Modifier.height(8.dp))
            StatusPill(pillText, pillColor)
            Spacer(Modifier.height(12.dp))

            // live game picture
            val frame = stream.frame
            val ratio = frame?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
            Box(
                Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(18.dp))
                    .background(Color.Black).onSizeChanged { box = it }
                    .pointerInput(touch, frame?.width) {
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
                    .pointerInput(touch, frame?.width) {
                        if (!touch) return@pointerInput
                        var last = 0L
                        var pos = androidx.compose.ui.geometry.Offset.Zero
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
                if (!stream.live) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (helperUp != false && prefs.isSet) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(pillText, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                        if (helperUp == true && !afUp) {
                            Spacer(Modifier.height(10.dp))
                            ActionButton("Open AutoFarmers", Icons.Rounded.PowerSettingsNew) {
                                scope.launch { toast(api.postMsg("/launch", JSONObject(), helper = true)) }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Farm", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Farmers", Icons.Rounded.PlayArrow) { sheet = "farmers" }
                ActionButton("Demons", Icons.Rounded.Whatshot) { sheet = "demons" }
                ActionButton(if (paused) "Resume" else "Pause", if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause) {
                    run(if (paused) "!resume" else "!pause")
                }
                ActionButton("Stop", Icons.Rounded.Stop) { confirm = "Stop the farmer?" to { run("!stop") } }
                ActionButton("Restart farmer", Icons.Rounded.RestartAlt) {
                    confirm = "Restart the farmer with the same options?" to { run("!restartfarmer") }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Tools", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Status", Icons.Rounded.Info) { run("!status", long = true) }
                ActionButton("Logs", Icons.AutoMirrored.Rounded.Article) { sheet = "logs" }
                ActionButton("Keyboard", Icons.Rounded.Keyboard) { keyboard = !keyboard }
                ActionButton("Update & restart", Icons.Rounded.Sync) {
                    confirm = "Sync from GitHub, restart AutoFarmers and resume the same farmer?" to { run("!update") }
                }
                ActionButton("Refresh", Icons.Rounded.Refresh) { info = null; helperUp = null }
            }

            info?.optString("rewards")?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(14.dp))
                InfoCard("Indura rewards", it)
            }
            info?.let { i ->
                val v = i.optString("version"); val u = i.optString("last_update")
                if (v.isNotBlank() || u.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    InfoCard("Bot version", listOf(v, u.substringAfter("result: ", "")).filter { it.isNotBlank() }.joinToString("\n"))
                }
            }
            AnimatedVisibility(reply != null) {
                Card(Modifier.fillMaxWidth().padding(top = 14.dp), shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Row(Modifier.padding(start = 14.dp, top = 6.dp, end = 4.dp)) {
                        Text("Reply", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(top = 10.dp))
                        IconButton(onClick = { reply = null }) { Icon(Icons.Rounded.Close, "Close") }
                    }
                    Text(reply ?: "", fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.padding(14.dp, 0.dp, 14.dp, 14.dp))
                }
            }
        }
        AnimatedVisibility(keyboard) {
            LiveKeyboard(
                onText = { t -> scope.launch { api.postMsg("/key", JSONObject().put("text", t)).let { if (it != "Typed." && !it.startsWith("Typed")) toast(it) } } },
                onKey = { k, _ -> scope.launch { api.postMsg("/key", JSONObject().put("key", k)) } },
                keys = listOf("Esc" to "esc", "Tab" to "tab", "Enter" to "enter"),
                modifiers = false,
            )
        }
    }

    when (sheet) {
        "farmers" -> FarmersSheet(api, onStart = { run(it) }, onClose = { sheet = "" })
        "demons" -> DemonsSheet(prefs, onStart = { run(it) }, onClose = { sheet = "" })
        "logs" -> LogsSheet(api, onCommand = { run(it, long = true) }, onClose = { sheet = "" })
    }
    confirm?.let { (q, action) ->
        AlertDialog(onDismissRequest = { confirm = null }, text = { Text(q) },
            confirmButton = { TextButton(onClick = { confirm = null; action() }) { Text("Yes") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } })
    }
}

@Composable
fun InfoCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(body, fontSize = 14.sp)
        }
    }
}
