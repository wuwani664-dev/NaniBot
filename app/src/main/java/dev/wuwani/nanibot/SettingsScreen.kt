package dev.wuwani.nanibot

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(prefs: Prefs, api: Api, onSaved: () -> Unit, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf(prefs.host) }
    var port by remember { mutableStateOf(prefs.port.toString()) }
    var helperPort by remember { mutableStateOf(prefs.helperPort.toString()) }
    var key by remember { mutableStateOf(prefs.key) }
    var result by remember { mutableStateOf<Pair<String, androidx.compose.ui.graphics.Color>?>(null) }

    fun save() {
        prefs.host = host; prefs.key = key
        prefs.port = port.toIntOrNull() ?: 8765
        prefs.helperPort = helperPort.toIntOrNull() ?: 8766
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        NeonTitle("Settings")
        Spacer(Modifier.height(4.dp))
        Text("The laptop's Tailscale IP starts with 100. The key is in scripts\\config\\remote_web_key.txt.", color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(18.dp))
        SectionLabel("Connection")
        Spacer(Modifier.height(10.dp))
        NeonField(host, { host = it }, label = "Laptop Tailscale IP",
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonField(port, { port = it }, label = "Bot port",
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            NeonField(helperPort, { helperPort = it }, label = "Helper port",
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Spacer(Modifier.height(10.dp))
        NeonField(key, { key = it }, label = "Key",
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionButton("Test", Icons.Rounded.NetworkCheck, Modifier.weight(1f).heightIn(min = 50.dp)) {
                save()
                result = "Testing…" to Muted
                scope.launch {
                    val bot = api.getJson("/status", timeoutMs = 5000)
                    val helper = api.getJson("/ping", helper = true, timeoutMs = 5000)
                    fun word(r: Api.Result) = when {
                        r.ok -> "connected"; r.code == 403 -> "wrong key"; r.code == 0 -> "not reachable"; else -> "error ${r.code}"
                    }
                    val ok = bot.ok && helper.ok
                    result = ("Bot (port ${prefs.port}): ${word(bot)}\nHelper (port ${prefs.helperPort}): ${word(helper)}" +
                        if (!helper.ok && helper.code == 0 && bot.ok) "\n\nHelper blocked: run install_phone_helper.bat as administrator on the laptop."
                        else if (!bot.ok && helper.ok) "\n\nAutoFarmers is closed (the Bot tab can open it)." else "") to (if (ok) Good else Warn)
                }
            }
            NeonButton("Save", Accent, onClick = { save(); toast("Saved"); onSaved() },
                modifier = Modifier.weight(1f).heightIn(min = 50.dp), glowing = false)
        }
        result?.let { (t, c) ->
            Spacer(Modifier.height(14.dp))
            TerminalPanel("connection test") {
                for (line in t.lines()) Text(line, fontFamily = Mono, fontSize = 13.sp, lineHeight = 19.sp, color = when {
                    line.endsWith(": connected") -> Good
                    line.startsWith("Bot (") || line.startsWith("Helper (") -> Bad
                    else -> c
                })
            }
        }
        Spacer(Modifier.height(24.dp))
        TailnetSection(prefs, beforeTest = { save() }, toast = toast)
        Spacer(Modifier.height(24.dp))
        SectionLabel("Notifications")
        Spacer(Modifier.height(10.dp))
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var notif by remember { mutableStateOf(prefs.statusNotif) }
        val ask = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) toast("Allow notifications for NaniBot in Android settings to see the status.")
            StatusService.sync(ctx)
        }
        Section { Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Status in notification bar")
                Text("What it's farming, won / lost, time, with Pause and Stop", color = Muted, fontSize = 15.sp)
            }
            Spacer(Modifier.width(12.dp))
            NeonSwitch(checked = notif, onCheckedChange = { on ->
                notif = on; prefs.statusNotif = on
                if (on && !StatusService.canNotify(ctx) && android.os.Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                else StatusService.sync(ctx)
            })
        } }
        Spacer(Modifier.height(28.dp))
        Text("NaniBot ${BuildConfigLite.version}", color = Muted, fontFamily = Mono, fontSize = 12.sp)
    }
}

/** Built-in Tailscale, test phase: sign in, connect, and check that the laptop answers through it. */
@Composable
private fun TailnetSection(prefs: Prefs, beforeTest: () -> Unit, toast: (String) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val st = Tailnet.status
    var busy by remember { mutableStateOf(false) }
    var openLink by remember { mutableStateOf(false) }  // open the browser once, when the sign-in link arrives
    var result by remember { mutableStateOf<List<Pair<String, Color>>>(emptyList()) }

    fun browse(url: String) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) { toast("No browser found to sign in.") }
    }

    LaunchedEffect(Unit) { while (true) { Tailnet.refresh(); delay(1500) } }
    LaunchedEffect(st.url, openLink) { if (openLink && st.url.isNotEmpty()) { openLink = false; browse(st.url) } }
    LaunchedEffect(st.connected) { if (st.connected) openLink = false }

    SectionLabel("Built-in Tailscale (test)")
    Spacer(Modifier.height(10.dp))
    Text("NaniBot's own connection to the laptop. For now only the test below uses it. Turn the Tailscale app off while testing.",
        color = Muted, fontSize = 15.sp)
    Spacer(Modifier.height(10.dp))
    val (word, color) = when (st.state) {
        "Off" -> "Off" to Muted
        "Running" -> "Connected" to Good
        "NeedsLogin" -> (if (st.url.isEmpty()) "Getting the sign-in link…" else "Sign in needed") to Warn
        "NeedsMachineAuth" -> "Waiting for approval in Tailscale" to Warn
        else -> "Connecting…" to Warn
    }
    Section { Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Status", Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(word, color = color)
            if (st.connected && st.ip.isNotEmpty()) Text(st.ip, color = Muted, fontFamily = Mono, fontSize = 12.sp)
        }
    } }
    Spacer(Modifier.height(10.dp))
    val button = Modifier.heightIn(min = 50.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            st.off -> ActionButton("Connect", Icons.Rounded.Link, button.weight(1f), enabled = !busy) {
                busy = true; openLink = true; result = emptyList()
                scope.launch {
                    Tailnet.start(ctx)?.let { result = listOf("Didn't start: $it" to Bad); openLink = false }
                    busy = false
                }
            }
            st.connected -> ActionButton("Test laptop", Icons.Rounded.NetworkCheck, button.weight(1f), enabled = !busy) {
                beforeTest()
                busy = true; result = listOf("Testing…" to Muted)
                scope.launch {
                    fun line(name: String, code: Int) = when (code) {
                        in 200..299 -> "$name: connected" to Good
                        403 -> "$name: wrong key" to Bad
                        0 -> "$name: not reachable" to Bad
                        else -> "$name: error $code" to Bad
                    }
                    val bot = Tailnet.probe(prefs.base() + "/status", prefs.key)
                    val from = System.currentTimeMillis()
                    val helper = Tailnet.probe(prefs.base(helper = true) + "/ping", prefs.key)
                    val ms = System.currentTimeMillis() - from
                    val route = Tailnet.route(prefs.host)
                    result = listOfNotNull(line("Bot (port ${prefs.port})", bot), line("Helper (port ${prefs.helperPort})", helper),
                        if (helper in 200..299) "Reply in $ms ms" + (if (route.isEmpty()) "" else ", $route") to Muted else null)
                    busy = false
                }
            }
            else -> ActionButton("Sign in", Icons.Rounded.Link, button.weight(1f), enabled = st.url.isNotEmpty()) { browse(st.url) }
        }
        if (!st.off) ActionButton("Disconnect", Icons.Rounded.LinkOff, button.weight(1f), enabled = !busy) {
            busy = true; openLink = false; result = emptyList()
            scope.launch { Tailnet.stop(); busy = false }
        }
    }
    if (result.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        TerminalPanel("built-in tailscale test") {
            for ((t, c) in result) Text(t, fontFamily = Mono, fontSize = 13.sp, lineHeight = 19.sp, color = c)
        }
    }
    if (!st.off || result.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Copy log", Icons.Rounded.ContentCopy, button.weight(1f)) {
                clipboard.setText(AnnotatedString(Tailnet.log())); toast("Log copied")
            }
            if (st.connected) ActionButton("Sign out", Icons.AutoMirrored.Rounded.Logout, button.weight(1f), enabled = !busy, tone = Bad) {
                busy = true; result = emptyList()
                scope.launch { toast(Tailnet.signOut()?.let { "Couldn't sign out: $it" } ?: "Signed out"); busy = false }
            }
        }
    }
}
