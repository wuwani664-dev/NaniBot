package dev.wuwani.nanibot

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
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
