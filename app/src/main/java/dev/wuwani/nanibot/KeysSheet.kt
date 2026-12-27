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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RestartAlt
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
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
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun copy(key: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("friend key", key))
        msg = "Key copied."; bad = false
    }

    fun ask(op: String, fill: JSONObject.() -> Unit = {}) {
        if (busy) return
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                api.tryPost("/owner/keys", JSONObject().put("op", op).apply(fill), helper = true, timeoutMs = 60000)
            }
            busy = false
            val j = r.json()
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
                if (op == "create") { newKey = j.optString("new_key"); name = "" }
            }
        }
    }
    LaunchedEffect(Unit) { ask("list") }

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
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    confirm?.let { (q, action) ->
        NeonDialog(q, confirm = "Yes", tone = if (q.startsWith("Block")) Bad else Accent,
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
