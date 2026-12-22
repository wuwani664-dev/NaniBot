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
                    val from = System.currentTimeMillis()
                    val helper = api.getJson("/ping", helper = true, timeoutMs = 5000)
                    val ms = System.currentTimeMillis() - from
                    val route = if (prefs.builtIn) Tailnet.route(prefs.host).ifEmpty { "built-in" } else "Tailscale app"
                    fun word(r: Api.Result) = when {
                        r.ok -> "connected"; r.code == 403 -> "wrong key"; r.code == 0 -> "not reachable"; else -> "error ${r.code}"
                    }
                    val ok = bot.ok && helper.ok
                    result = (("Bot (port ${prefs.port}): ${word(bot)}\nHelper (port ${prefs.helperPort}): ${word(helper)}" +
                        if (!helper.ok && helper.code == 0 && bot.ok) "\n\nHelper blocked: run install_phone_helper.bat as administrator on the laptop."
                        else if (Tailnet.needsLogin) "\n\nSign in to Tailscale below."
                        else if (!bot.ok && helper.ok) "\n\nAutoFarmers is closed (the Bot tab can open it)." else "") +
                        (if (helper.ok) "\n\nReply in $ms ms, $route" else "")) to (if (ok) Good else Warn)
                    if (helper.ok) {  // how smooth the picture is: compare built-in and Tailscale app with it
                        val (text, tone) = result!!
                        result = "$text\nPicture: measuring…" to tone
                        val picture = measureStream(prefs.base(helper = true) + "/desktop/stream?w=1600&q=70&fps=60", prefs.key)
                        result = "$text\nPicture: ${picture ?: "didn't load"}" to tone
                    }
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
                    line.startsWith("Reply in") || line.startsWith("Picture:") -> Muted
                    line.startsWith("Bot (") || line.startsWith("Helper (") -> Bad
                    else -> c
                })
            }
        }
        Spacer(Modifier.height(24.dp))
        TailnetSection(prefs, toast)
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

/** Built-in Tailscale: switch, sign-in and status. Off = everything goes through the Tailscale app, as before. */
@Composable
private fun TailnetSection(prefs: Prefs, toast: (String) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val st = Tailnet.status
    var on by remember { mutableStateOf(prefs.builtIn) }
    var busy by remember { mutableStateOf(false) }
    var openLink by remember { mutableStateOf(false) }  // open the browser once, when the sign-in link arrives
    var error by remember { mutableStateOf(if (prefs.tunnelCrashed) "Switched off: NaniBot crashed while starting it." else "") }

    fun browse(url: String) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) { toast("No browser found to sign in.") }
    }

    LaunchedEffect(Unit) { while (true) { Tailnet.refresh(); delay(1500) } }
    LaunchedEffect(st.url, openLink) { if (openLink && st.url.isNotEmpty()) { openLink = false; browse(st.url) } }
    LaunchedEffect(st.connected) { if (st.connected) openLink = false }

    SectionLabel("Built-in Tailscale")
    Spacer(Modifier.height(10.dp))
    Section {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Use built-in Tailscale")
                Text("On: the Tailscale app isn't needed. Off: NaniBot goes through the Tailscale app.", color = Muted, fontSize = 15.sp)
            }
            Spacer(Modifier.width(12.dp))
            NeonSwitch(checked = on, enabled = !busy, onCheckedChange = { want ->
                on = want; busy = true; openLink = want; error = ""
                scope.launch { Tailnet.use(want)?.let { error = "Didn't start: $it" }; busy = false }
            })
        }
        if (on) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val (word, color) = when (st.state) {
                "Running" -> "Connected" to Good
                "NeedsLogin" -> (if (st.url.isEmpty()) "Getting the sign-in link…" else "Sign in needed") to Warn
                "NeedsMachineAuth" -> "Waiting for approval in Tailscale" to Warn
                else -> (if (error.isEmpty()) "Connecting…" else "Off") to Warn
            }
            Text("Status", Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(word, color = color)
                if (st.connected && st.ip.isNotEmpty()) Text(st.ip, color = Muted, fontFamily = Mono, fontSize = 12.sp)
            }
        }
    }
    if (error.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text(error, color = Bad, fontSize = 15.sp) }
    if (on) {
        Spacer(Modifier.height(10.dp))
        val button = Modifier.heightIn(min = 50.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (st.url.isNotEmpty()) ActionButton("Sign in", Icons.Rounded.Link, button.weight(1f)) { browse(st.url) }
            ActionButton("Copy log", Icons.Rounded.ContentCopy, button.weight(1f)) {
                clipboard.setText(AnnotatedString(Tailnet.log())); toast("Log copied")
            }
            if (st.connected) ActionButton("Sign out", Icons.AutoMirrored.Rounded.Logout, button.weight(1f), enabled = !busy, tone = Bad) {
                busy = true
                scope.launch {
                    val problem = Tailnet.signOut()
                    if (problem == null) on = false
                    toast(problem?.let { "Couldn't sign out: $it" } ?: "Signed out"); busy = false
                }
            }
        }
    }
}
