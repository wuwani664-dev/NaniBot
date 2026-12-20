package dev.wuwani.nanibot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
        Text("Settings", fontSize = 28.sp)
        Spacer(Modifier.height(4.dp))
        Text("The laptop's Tailscale IP starts with 100. The key is in scripts\\config\\remote_web_key.txt.", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(host, { host = it }, label = { Text("Laptop Tailscale IP") }, singleLine = true,
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(port, { port = it }, label = { Text("Bot port") }, singleLine = true,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(helperPort, { helperPort = it }, label = { Text("Helper port") }, singleLine = true,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(key, { key = it }, label = { Text("Key") }, singleLine = true,
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = {
                save()
                result = "Testing…" to Muted
                scope.launch {
                    val bot = api.getJson("/status", timeoutMs = 5000)
                    val helper = api.getJson("/ping", helper = true, timeoutMs = 5000)
                    fun word(r: Api.Result) = when {
                        r.ok -> "✅ connected"; r.code == 403 -> "🔑 wrong key"; r.code == 0 -> "❌ not reachable"; else -> "error ${r.code}"
                    }
                    val ok = bot.ok && helper.ok
                    result = ("Bot (port ${prefs.port}): ${word(bot)}\nHelper (port ${prefs.helperPort}): ${word(helper)}" +
                        if (!helper.ok && helper.code == 0 && bot.ok) "\n\nHelper blocked: run install_phone_helper.bat as administrator on the laptop."
                        else if (!bot.ok && helper.ok) "\n\nAutoFarmers is closed (the Bot tab can open it)." else "") to (if (ok) Good else Warn)
                }
            }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(50.dp)) { Text("Test") }
            Button(onClick = { save(); toast("Saved"); onSaved() }, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(50.dp)) { Text("Save") }
        }
        result?.let { (t, c) ->
            Spacer(Modifier.height(14.dp))
            StatusPill(t.lineSequence().first(), c)
            if ('\n' in t) { Spacer(Modifier.height(8.dp)); Text(t.substringAfter('\n'), fontSize = 14.sp) }
        }
        Spacer(Modifier.height(24.dp))
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var notif by remember { mutableStateOf(prefs.statusNotif) }
        val ask = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) toast("Allow notifications for NaniBot in Android settings to see the status.")
            StatusService.sync(ctx)
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Status in notification bar")
                Text("What it's farming, won / lost, time, with Pause and Stop", color = Muted, fontSize = 13.sp)
            }
            androidx.compose.material3.Switch(checked = notif, onCheckedChange = { on ->
                notif = on; prefs.statusNotif = on
                if (on && !StatusService.canNotify(ctx) && android.os.Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                else StatusService.sync(ctx)
            })
        }
        Spacer(Modifier.height(28.dp))
        Text("NaniBot ${BuildConfigLite.version}", color = Muted, fontSize = 12.sp)
    }
}
