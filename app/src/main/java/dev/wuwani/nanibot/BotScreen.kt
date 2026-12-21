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
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Lock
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
    val status = rememberBotStatus(prefs, api, active)
    val info = status.info
    var reply by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf("") }  // "", "farmers", "demons", "logs"
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var unlocked by remember { mutableStateOf(prefs.ownerPin.isNotBlank()) }
    var pinDialog by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<JSONObject?>(null) }
    var jobPoke by remember { mutableStateOf(0) }
    val jobRunning = job?.optBoolean("running") == true
    LaunchedEffect(active, jobPoke) {  // how the last sync / friend push went (fast while one runs)
        while (active && prefs.isSet) {
            val r = api.getJson("/job", helper = true, timeoutMs = 4000)
            if (r.ok) job = r.json()
            delay(if (job?.optBoolean("running") == true) 1500 else 8000)
        }
    }

    fun run(text: String, long: Boolean = false) = scope.launch {
        val msg = api.cmd(text)
        status.poke++
        if (long || msg.length > 80 || '\n' in msg) reply = msg else toast(msg)
    }

    val running = status.running
    val paused = status.paused
    val (pillText, pillColor) = when {
        !prefs.isSet -> "Set up the laptop in Settings" to Warn
        running.isNotEmpty() -> "${if (paused) "Paused" else "Running"}: ${running.joinToString()}" to (if (paused) Warn else Good)
        status.afUp -> "AutoFarmers open · nothing running" to Accent
        status.helperUp == true -> "AutoFarmers is closed" to Warn
        status.helperUp == false -> "Laptop unreachable" to Bad
        else -> "Connecting…" to Muted
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Bot", fontSize = 28.sp, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            StatusPill(pillText, pillColor)
            info?.optJSONObject("ram")?.let { RamCard(it) }
            info?.optJSONObject("session")?.let { SessionCard(it) }
            Spacer(Modifier.height(12.dp))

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
                if (status.owner && unlocked) ActionButton("Update & restart", Icons.Rounded.Sync) {
                    confirm = "Sync from GitHub, restart AutoFarmers and resume the same farmer?" to { run("!update") }
                }
                ActionButton("Refresh", Icons.Rounded.Refresh) { status.poke++ }
            }
            Spacer(Modifier.height(14.dp))
            Text("Game & AutoFarmers", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fun helper(path: String) = scope.launch {
                    toast(api.postMsg(path, JSONObject(), helper = true, timeoutMs = 60000)); status.poke++
                }
                ActionButton("Restart helper", Icons.Rounded.Refresh, enabled = status.helperUp == true) {
                    confirm = "Restart the laptop helper (loads its newest code, no admin prompt)?" to { helper("/restart_helper") }
                }
                ActionButton("Restart 7DS", Icons.Rounded.SportsEsports, enabled = status.helperUp == true && !jobRunning) {
                    confirm = "Close 7DS and open it again? A running farmer logs back in and carries on." to {
                        scope.launch { toast(api.postMsg("/restart_game", JSONObject(), helper = true)); jobPoke++ }
                    }
                }
                if (status.afUp) {
                    ActionButton("Restart AutoFarmers", Icons.Rounded.RestartAlt) {
                        confirm = "Stop the farmers and restart AutoFarmers?" to { toast("Restarting…"); helper("/restart") }
                    }
                    ActionButton("Close AutoFarmers", Icons.Rounded.PowerSettingsNew) {
                        confirm = "Stop the farmers and close AutoFarmers?" to { helper("/close") }
                    }
                } else {
                    ActionButton("Open AutoFarmers", Icons.Rounded.PowerSettingsNew, enabled = status.helperUp == true) { helper("/launch") }
                    ActionButton("Force restart", Icons.Rounded.RestartAlt, enabled = status.helperUp == true) {
                        confirm = "Close any frozen AutoFarmers and open it again?" to { helper("/restart") }
                    }
                }
            }

            if (status.owner && !unlocked) {
                Spacer(Modifier.height(14.dp))
                Text("GitHub", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                ActionButton(if (status.ownerPinSet) "Unlock owner tools" else "Set owner PIN", Icons.Rounded.Lock) { pinDialog = true }
            }
            if (status.owner && unlocked) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GitHub", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = { prefs.ownerPin = ""; unlocked = false; toast("Owner tools locked on this phone.") }) {
                    Text("Lock", fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Sync laptop ↔ PC", Icons.Rounded.Sync, enabled = !jobRunning) {
                    if (status.afUp) confirm = "Sync now? AutoFarmers restarts and resumes the same farmer." to { run("!update") }
                    else confirm = "Run sync.bat on the laptop?" to {
                        scope.launch { toast(api.postMsg("/job/sync", JSONObject(), helper = true)); jobPoke++ }
                    }
                }
                ActionButton("Push friend version", Icons.Rounded.CloudUpload, enabled = !jobRunning) {
                    confirm = "Sync, then push the friend version to clanker main and make a release?" to {
                        scope.launch { toast(api.postMsg("/job/friend", JSONObject(), helper = true)); jobPoke++ }
                    }
                }
            }
            }
            job?.let { j ->
                if (j.optString("name").isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(14.dp)) {
                            val ok = if (j.isNull("ok")) null else j.optBoolean("ok")
                            StatusPill(
                                when { j.optBoolean("running") -> "Running ${j.optString("name")}…"; ok == true -> "${j.optString("name")} done"; else -> "${j.optString("name")} failed" },
                                when { j.optBoolean("running") -> Accent; ok == true -> Good; else -> Bad })
                            Spacer(Modifier.height(8.dp))
                            Text(j.optString("output").trim().lines().takeLast(8).joinToString("\n"),
                                fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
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
    }

    when (sheet) {
        "farmers" -> FarmersSheet(api, onStart = { run(it) }, onClose = { sheet = "" })
        "demons" -> DemonsSheet(prefs, onStart = { run(it) }, onClose = { sheet = "" })
        "logs" -> LogsSheet(api, onCommand = { run(it, long = true) }, onClose = { sheet = "" })
    }
    if (pinDialog) {
        var pin by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val setting = !status.ownerPinSet
        AlertDialog(onDismissRequest = { pinDialog = false },
            title = { Text(if (setting) "Set owner PIN" else "Owner PIN") },
            text = {
                Column {
                    Text(if (setting) "4-12 digits. Needed for Sync and Push friend version, even with the laptop's key."
                         else "Unlocks Sync and Push friend version on this phone.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(value = pin, onValueChange = { v -> pin = v.filter { it.isDigit() }.take(12) },
                        singleLine = true, label = { Text("PIN") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword))
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(enabled = pin.length >= 4 && !busy, onClick = {
                    busy = true
                    scope.launch {
                        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            api.tryPost(if (setting) "/owner/set_pin" else "/owner/check", JSONObject().put("pin", pin), helper = true, timeoutMs = 10000)
                        }
                        busy = false
                        val msg = if (r.code == 0) "Couldn't reach the laptop." else r.json().optString("msg", "Error ${r.code}")
                        toast(msg)
                        if (r.ok) { prefs.ownerPin = pin; unlocked = true; pinDialog = false; status.poke++ }
                    }
                }) { Text(if (setting) "Set" else "Unlock") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pinDialog = false }) { Text("Cancel") } })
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

/** 7DS memory (with the auto-restart limit) and the laptop's memory. */
@Composable
fun RamCard(ram: JSONObject) {
    val game = ram.optDouble("game_gb", 0.0)
    val limit = ram.optDouble("limit_gb", 0.0)
    val used = ram.optDouble("laptop_used_gb", 0.0)
    val total = ram.optDouble("laptop_total_gb", 0.0)
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text("Memory", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            if (game > 0) {
                val frac = if (limit > 0) (game / limit).toFloat().coerceIn(0f, 1f) else 0f
                RamRow("7DS", "%.1f GB".format(game) + if (limit > 0) " / %.1f GB limit".format(limit) else "",
                    frac, if (frac > 0.9f) Bad else if (frac > 0.75f) Warn else Good)
            } else {
                Text("7DS isn't running", fontSize = 14.sp)
            }
            if (total > 0) {
                Spacer(Modifier.height(10.dp))
                val frac = (used / total).toFloat().coerceIn(0f, 1f)
                RamRow("Laptop", "%.1f / %.1f GB".format(used, total), frac,
                    if (frac > 0.9f) Bad else if (frac > 0.8f) Warn else Accent)
            }
        }
    }
}

@Composable
private fun RamRow(label: String, value: String, frac: Float, color: androidx.compose.ui.graphics.Color) {
    Row {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = Muted)
    }
    Spacer(Modifier.height(6.dp))
    androidx.compose.material3.LinearProgressIndicator(
        progress = { frac }, color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
    )
}

/** The running farmer's session: uptime, clears, wins / losses, last clear (same numbers as the GUI). */
@Composable
fun SessionCard(st: JSONObject) {
    val up = st.optLong("uptime_s", 0)
    val clears = st.optInt("clears", 0)
    val max = if (st.isNull("max_clears")) null else st.optInt("max_clears")
    val wins = st.optInt("wins", 0)
    val losses = st.optInt("losses", 0)
    val total = wins + losses
    val rate = if (total > 0) wins * 100 / total else 0
    val pots = st.optInt("pots", 0)
    val last = st.optString("last_clear")
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text("Session · " + st.optString("farmer"), color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row {
                StatBox("Uptime", "%d:%02d:%02d".format(up / 3600, (up % 3600) / 60, up % 60), Modifier.weight(1f))
                StatBox("Clears", if (max != null) "$clears / $max" else "$clears", Modifier.weight(1f))
                StatBox("Last clear", last.ifBlank { "--" }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row {
                StatBox("Wins", "$wins", Modifier.weight(1f), Good)
                StatBox("Losses", "$losses", Modifier.weight(1f), if (losses > 0) Bad else null)
                StatBox("Win rate", if (total > 0) "$rate%" else "--", Modifier.weight(1f))
            }
            if (total > 0) {
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { rate / 100f }, color = Good, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
            }
            if (pots > 0) {
                Spacer(Modifier.height(8.dp))
                Text("Stamina pots used: $pots", fontSize = 13.sp, color = Muted)
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color? = null) {
    Column(modifier) {
        Text(label, fontSize = 12.sp, color = Muted)
        Text(value, fontSize = 17.sp, color = color ?: MaterialTheme.colorScheme.onSurface)
    }
}
