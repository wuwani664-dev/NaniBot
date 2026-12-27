package dev.wuwani.nanibot

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Friend keys (owner only): the laptop's helper makes and changes them, and checks the owner PIN on every request. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KeysSheet(api: Api, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var keys by remember { mutableStateOf<List<JSONObject>?>(null) }
    var alerts by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var newKey by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // /getkey in Discord: what's saved on the server, and what is being typed here
    var saved by remember { mutableStateOf<JSONObject?>(null) }
    var getkey by remember { mutableStateOf(false) }
    var cooldown by remember { mutableStateOf("") }
    var perPerson by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun copy(key: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("friend key", key))
        msg = "Key copied."; bad = false
    }

    fun ask(op: String, quiet: Boolean = false, fill: JSONObject.() -> Unit = {}) {
        if (busy) return
        if (!quiet) busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                api.tryPost("/owner/keys", JSONObject().put("op", op).apply(fill), helper = true, timeoutMs = 60000)
            }
            val j = r.json()
            if (quiet) {  // new keys from Discord show up by themselves
                if (!busy && j.optBoolean("ok")) j.optJSONArray("keys")?.let { rows -> keys = List(rows.length()) { rows.getJSONObject(it) } }
                return@launch
            }
            busy = false
            bad = !j.optBoolean("ok")
            msg = when {
                r.code == 0 -> "Couldn't reach the laptop. Check the list before you try again."
                r.code == 404 && !j.has("ok") -> "The laptop's bot is too old for this. Update it first."
                else -> j.optString("msg", "Error ${r.code}")
            }
            if (!bad) {
                val rows = j.optJSONArray("keys")
                keys = List(rows?.length() ?: 0) { rows!!.getJSONObject(it) }
                alerts = j.optBoolean("alerts")
                j.optJSONObject("discord")?.takeIf { it.has("on") }?.let { d ->
                    if (saved == null || op == "discord") {  // don't overwrite what's being typed on a refresh
                        getkey = d.optBoolean("on"); cooldown = d.optInt("cooldown_hours").toString()
                        perPerson = d.optInt("max_keys").toString(); role = d.optString("role")
                    }
                    saved = d
                }
                if (op == "create") { newKey = j.optString("new_key"); name = "" }
            }
        }
    }
    LaunchedEffect(Unit) {
        ask("list")
        while (true) { delay(20000); if (keys != null) ask("list", quiet = true) }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp).navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState())) {
            NeonTitle("Friend keys", size = 18.sp)
            Spacer(Modifier.height(4.dp))
            Text("One key works on one PC and one Windows user.", color = Muted, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            NeonField(value = name, onValueChange = { name = it.take(60) }, label = "Friend's name", modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            NeonButton("Make key", Good, onClick = { ask("create") { put("label", name.trim()) } }, modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank() && !busy && keys != null, icon = Icons.Rounded.Add, glowing = false)
            if (busy || msg.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(if (busy) "Working…" else msg, color = if (!busy && bad) Bad else Muted, fontSize = 15.sp)
            }
            if (newKey.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                TerminalPanel("new key", onClose = { newKey = "" }) {
                    TerminalText(newKey, size = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    KeyButtons(newKey, ::copy, ctx)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Discord alerts", color = Ink, fontSize = 17.sp)
                    Text("When a key is tried on another PC", color = Muted, fontSize = 14.sp)
                }
                NeonSwitch(alerts, { on -> ask("alerts") { put("on", on) } }, enabled = keys != null && !busy)
            }
            Spacer(Modifier.height(16.dp))
            if (saved != null) {
                val number = KeyboardOptions(keyboardType = KeyboardType.Number)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("/getkey in Discord", color = Ink, fontSize = 17.sp)
                        Text("People in your server can get their own key while AutoFarmers is open", color = Muted, fontSize = 14.sp)
                    }
                    NeonSwitch(getkey, { getkey = it }, enabled = !busy)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonField(value = cooldown, onValueChange = { v -> cooldown = v.filter { it.isDigit() }.take(4) }, label = "Cooldown (hours)",
                        modifier = Modifier.weight(1f), keyboardOptions = number)
                    NeonField(value = perPerson, onValueChange = { v -> perPerson = v.filter { it.isDigit() }.take(2) }, label = "Keys per person",
                        modifier = Modifier.weight(1f), keyboardOptions = number)
                }
                Spacer(Modifier.height(8.dp))
                NeonField(value = role, onValueChange = { role = it.take(100) }, label = "Only this role (empty = everyone)", modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                val changed = saved?.let { d -> getkey != d.optBoolean("on") || cooldown != d.optInt("cooldown_hours").toString() ||
                    perPerson != d.optInt("max_keys").toString() || role.trim() != d.optString("role") } == true
                ActionButton(if (changed) "Save Discord settings" else "Saved", Icons.Rounded.Save,
                    enabled = changed && !busy && cooldown.isNotBlank() && perPerson.isNotBlank()) {
                    ask("discord") {
                        put("on", getkey); put("cooldown_hours", cooldown.toInt()); put("max_keys", perPerson.toInt()); put("role", role.trim())
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            SectionLabel("Keys")
            Spacer(Modifier.height(6.dp))
            if (keys?.isEmpty() == true) Text("No keys yet.", color = Muted, fontSize = 15.sp)
            keys?.asReversed()?.forEach { k ->
                val id = k.optInt("id")
                val label = k.optString("label")
                val blocked = k.optString("status") == "blocked"
                Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(Surface1).border(1.dp, Line).padding(12.dp)) {
                    Text(label, color = Ink, fontSize = 18.sp)
                    Text(when (k.optString("status")) { "blocked" -> "Blocked"; "used" -> "In use · last seen ${k.optString("last_seen")}"; else -> "Not used yet" },
                        color = when (k.optString("status")) { "blocked" -> Bad; "used" -> Good; else -> Muted }, fontSize = 15.sp)
                    if (k.optBoolean("discord")) Text("Got it with /getkey", color = Muted, fontSize = 14.sp)
                    if (k.optInt("other_pcs") > 0) Text("Tried on ${k.optInt("other_pcs")} other PC(s), ${k.optInt("tries")} time(s)", color = Warn, fontSize = 15.sp)
                    if (k.optBoolean("double")) Text("Ran in two places at once", color = Warn, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    TerminalText(k.optString("key").ifBlank { "…${k.optString("last4")} (made on another machine)" }, size = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    if (k.optString("key").isNotBlank()) {
                        KeyButtons(k.optString("key"), ::copy, ctx)
                        Spacer(Modifier.height(8.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("Reset", Icons.Rounded.RestartAlt, enabled = !busy) {
                            confirm = "Reset $label's key? The next PC that uses it gets it." to { ask("reset") { put("id", id) } }
                        }
                        ActionButton(if (blocked) "Unblock" else "Block", if (blocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            enabled = !busy, tone = if (blocked) Accent else Bad) {
                            confirm = (if (blocked) "Unblock $label's key?" else "Block $label's key?") to
                                { ask(if (blocked) "unblock" else "block") { put("id", id) } }
                        }
                        ActionButton("Delete", Icons.Rounded.Delete, enabled = !busy, tone = Bad) {
                            confirm = "Delete $label's key? It stops working for good and can't be brought back." to { ask("delete") { put("id", id) } }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    confirm?.let { (q, action) ->
        NeonDialog(q, confirm = "Yes", tone = if (q.startsWith("Block") || q.startsWith("Delete")) Bad else Accent,
            onConfirm = { confirm = null; action() }, onDismiss = { confirm = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyButtons(key: String, copy: (String) -> Unit, ctx: Context) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionButton("Copy", Icons.Rounded.ContentCopy) { copy(key) }
        ActionButton("Share", Icons.Rounded.Share) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, key)
            ctx.startActivity(Intent.createChooser(send, "Send key"))
        }
    }
}
