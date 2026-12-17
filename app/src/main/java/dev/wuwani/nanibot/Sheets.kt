package dev.wuwani.nanibot

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { optString(it) }

class FarmArg(val key: String, val label: String, val type: String, val choices: List<String>, val labels: List<String>, val value: Any?)
class Farmer(val name: String, val running: Boolean, val args: List<FarmArg>)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FarmersSheet(api: Api, onStart: (String) -> Unit, onClose: () -> Unit) {
    var sections by remember { mutableStateOf<List<Pair<String, List<Farmer>>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<Farmer?>(null) }
    val values = remember { mutableStateMapOf<String, Any?>() }

    LaunchedEffect(Unit) {
        val r = api.getJson("/farmers", timeoutMs = 15000)
        if (!r.ok) { error = if (r.code == 0) "Couldn't reach AutoFarmers." else "Error ${r.code}"; return@LaunchedEffect }
        val j = r.json()
        if (j.has("error")) { error = j.optString("error"); return@LaunchedEffect }
        val secs = j.optJSONArray("sections") ?: JSONArray()
        sections = List(secs.length()) { i ->
            val s = secs.getJSONObject(i)
            val fs = s.optJSONArray("farmers") ?: JSONArray()
            s.optString("title") to List(fs.length()) { k ->
                val f = fs.getJSONObject(k)
                val args = f.optJSONArray("args") ?: JSONArray()
                Farmer(f.optString("name"), f.optBoolean("running"), List(args.length()) { n ->
                    val a = args.getJSONObject(n)
                    val v = a.opt("value").let { if (it == JSONObject.NULL) null else it }
                    FarmArg(a.optString("key"), a.optString("label"), a.optString("type"),
                        a.optJSONArray("choices").strings(), a.optJSONArray("labels").strings(),
                        if (v is JSONArray) v.strings() else v)
                })
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            val f = pick
            when {
                error != null -> Text("Could not load farmers: $error")
                sections == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Spacer(Modifier.size(12.dp)); Text("Loading farmers…")
                }
                f == null -> {
                    Text("Start a farmer", fontSize = 22.sp)
                    for ((title, farmers) in sections!!) {
                        Spacer(Modifier.height(14.dp))
                        Text(title, color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (farmer in farmers) {
                                FilterChip(selected = farmer.running, onClick = {
                                    values.clear()
                                    farmer.args.forEach { values[it.key] = it.value }
                                    pick = farmer
                                }, label = { Text(farmer.name) })
                            }
                        }
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { pick = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                        Text(f.name + if (f.running) " (running)" else "", fontSize = 22.sp)
                    }
                    if (f.args.isEmpty()) Text("No options, just start it.", color = Muted)
                    for (a in f.args) {
                        Spacer(Modifier.height(14.dp))
                        Text(a.label, color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        val v = values[a.key]
                        when (a.type) {
                            "dropdown" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                a.choices.forEachIndexed { i, c ->
                                    FilterChip(selected = v?.toString() == c, onClick = { values[a.key] = c },
                                        label = { Text(a.labels.getOrNull(i)?.ifBlank { c } ?: c) })
                                }
                            }
                            "checkbox" -> Switch(checked = v == true || v?.toString() == "true", onCheckedChange = { values[a.key] = it })
                            "multiselect" -> {
                                @Suppress("UNCHECKED_CAST") val list = (v as? List<String>) ?: emptyList()
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    a.choices.forEachIndexed { i, c ->
                                        FilterChip(selected = c in list, onClick = { values[a.key] = if (c in list) list - c else list + c },
                                            label = { Text(a.labels.getOrNull(i)?.ifBlank { c } ?: c) })
                                    }
                                }
                            }
                            else -> OutlinedTextField(value = v?.toString() ?: "", onValueChange = { values[a.key] = it },
                                singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = {
                        val parts = mutableListOf("!start", f.name)
                        for (a in f.args) {
                            val v = values[a.key]
                            when (a.type) {
                                "checkbox" -> parts += a.key + "=" + (if (v == true || v?.toString() == "true") "on" else "off")
                                "multiselect" -> {
                                    @Suppress("UNCHECKED_CAST") val list = a.choices.filter { it in ((v as? List<String>) ?: emptyList()) }
                                    if (list.isNotEmpty()) parts += a.key + "=" + list.joinToString(",")
                                }
                                else -> if (v != null && v.toString().isNotBlank()) parts += a.key + "=" + v.toString().trim()
                            }
                        }
                        onClose(); onStart(parts.joinToString(" "))
                    }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.size(6.dp)); Text("Start")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private val DEMONS = listOf("indura", "og", "bell", "red", "gray", "crimson")
private val DIFFS = listOf("extreme", "hell", "chaos")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DemonsSheet(prefs: Prefs, onStart: (String) -> Unit, onClose: () -> Unit) {
    val picked = remember { mutableStateListOf(*prefs.demons.split(",").filter { it in DEMONS }.toTypedArray()) }
    var diff by remember { mutableStateOf(prefs.demonDiff) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("Demons", fontSize = 22.sp)
            Spacer(Modifier.height(14.dp))
            Text("Which demons", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in DEMONS) FilterChip(selected = d in picked, onClick = { if (d in picked) picked.remove(d) else picked.add(d) },
                    label = { Text(d) })
            }
            Spacer(Modifier.height(14.dp))
            Text("Difficulty", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in DIFFS) FilterChip(selected = diff == d, onClick = { diff = d }, label = { Text(d) })
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = {
                val ordered = DEMONS.filter { it in picked }
                if (ordered.isEmpty()) return@Button
                prefs.demons = ordered.joinToString(","); prefs.demonDiff = diff
                onClose(); onStart("!start demon diff=$diff demons=${ordered.joinToString(",")}")
            }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.size(6.dp)); Text("Start")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsSheet(api: Api, onCommand: (String) -> Unit, onClose: () -> Unit) {
    // key = the line's stable id (the server keeps it while a repeat counter goes up), second = its text
    val lines = remember { mutableStateListOf<Pair<Int, String>>() }
    val list = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }
    var command by remember { mutableStateOf("") }
    val ctx = LocalContext.current

    LaunchedEffect(Unit) {
        var last = 0
        while (true) {
            val r = api.getJson("/logs?since=$last", timeoutMs = 5000)
            if (r.ok) {
                val j = r.json()
                val rows = j.optJSONArray("lines") ?: JSONArray()
                val full = j.optBoolean("full")
                if (full) lines.clear()
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONArray(i)
                    val id = row.getInt(0); val text = row.getString(1)
                    val key = row.optInt(2, id)  // older laptops send no key: then every row is new
                    val at = if (full) -1 else lines.indexOfFirst { it.first == key }
                    if (at >= 0) lines[at] = key to text   // same line, counter went up
                    else lines.add(key to text)
                }
                if (lines.size > 600) lines.removeRange(0, lines.size - 600)
                last = j.optInt("last", last)
                if (follow && lines.isNotEmpty()) list.scrollToItem(lines.size - 1)
            }
            delay(2000)
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Logs", fontSize = 22.sp, modifier = Modifier.weight(1f))
                FilterChip(selected = follow, onClick = { follow = !follow }, label = { Text("Follow") })
                IconButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("logs", lines.joinToString("\n") { it.second }))
                }) { Icon(Icons.Rounded.ContentCopy, "Copy") }
            }
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(lines, key = { it.first }) {
                    Text(it.second, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 15.sp,
                        modifier = Modifier.padding(vertical = 1.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                OutlinedTextField(value = command, onValueChange = { command = it }, singleLine = true,
                    placeholder = { Text("Command, e.g. !status") }, shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (command.isNotBlank()) { onCommand(command.trim()); command = "" } }),
                    modifier = Modifier.weight(1f))
                IconButton(onClick = { if (command.isNotBlank()) { onCommand(command.trim()); command = "" } }) {
                    Icon(Icons.AutoMirrored.Rounded.Send, "Send")
                }
            }
        }
    }
}
