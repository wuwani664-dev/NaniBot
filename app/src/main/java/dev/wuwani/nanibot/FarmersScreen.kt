package dev.wuwani.nanibot

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Farmer pictures from the laptop, kept in memory once loaded. */
private object FarmerImages {
    val cache = HashMap<String, ImageBitmap>()
}

@Composable
private fun FarmerImage(api: Api, file: String?, modifier: Modifier, crop: Boolean = true) {
    var bmp by remember(file) { mutableStateOf(file?.let { FarmerImages.cache[it] }) }
    LaunchedEffect(file) {
        if (file == null || bmp != null) return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { api.tryGet("/farmers/image?file=" + URLEncoder.encode(file, "UTF-8"), timeoutMs = 10000) }
        if (r.ok) {
            val b = withContext(Dispatchers.Default) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(r.body, 0, r.body.size, o)
                var sample = 1
                while (o.outWidth / (sample * 2) >= 720) sample *= 2
                BitmapFactory.decodeByteArray(r.body, 0, r.body.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if (b != null) {
                val img = b.asImageBitmap()
                FarmerImages.cache[file] = img
                bmp = img
            }
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = if (crop) ContentScale.Crop else ContentScale.Fit) }
    }
}

private fun minutes(seconds: Long): String = if (seconds < 60) "<1 min" else "${seconds / 60} min"

/** Current option values of one farmer page: key -> Boolean / String / List<String>. */
private fun initialValue(arg: JSONObject): Any = when (arg.optString("type")) {
    "checkbox" -> arg.optBoolean("value")
    "multiselect" -> arg.optJSONArray("value")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList<String>()
    else -> arg.opt("value")?.let { if (it == JSONObject.NULL) "" else it.toString() } ?: ""
}

private fun matches(want: Any?, have: Any?): Boolean = when (want) {
    is JSONArray -> have is List<*> && List(want.length()) { want.getString(it) }.toSet() == have.toSet()
    is Boolean -> have == want
    else -> want?.toString() == have?.toString()
}

/** The requirement text + picture that fit the options picked on the page. */
private fun pickVariant(f: JSONObject, values: Map<String, Any>): Pair<String, String?> {
    val req = f.optJSONObject("requirements") ?: return "" to f.optString("image", "")
    val texts = req.optJSONArray("texts")
    val variants = req.optJSONArray("variants")
    if (texts != null && variants != null) {
        for (i in 0 until variants.length()) {
            val v = variants.getJSONObject(i)
            val w = v.optJSONObject("when") ?: JSONObject()
            if (w.keys().asSequence().all { matches(w.opt(it), values[it]) }) {
                return texts.optString(v.optInt("text")) to v.optString("image").ifBlank { null }
            }
        }
    }
    return req.optString("text") to f.optString("image").ifBlank { null }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FarmersScreen(prefs: Prefs, api: Api, active: Boolean, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val status = rememberBotStatus(prefs, api, active)
    var catalog by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }

    LaunchedEffect(active, reload, prefs.host) {
        if (!active || !prefs.isSet) return@LaunchedEffect
        val r = api.getJson("/farmers/catalog", timeoutMs = 20000)
        when {
            r.ok -> { catalog = r.json(); error = null }
            r.code == 404 -> error = "AutoFarmers on the laptop is too old for this screen. Sync and restart it."
            r.code == 0 -> error = if (status.helperUp == true) "AutoFarmers is closed. Open it from the Bot tab." else "Couldn't reach the laptop."
            r.code == 403 -> error = "Wrong key - check Settings."
            else -> error = "Error ${r.code}"
        }
    }
    // Running state changes (started / stopped from anywhere): refresh the list's "Running" tags
    LaunchedEffect(status.running.joinToString()) { if (catalog != null) reload++ }

    BackHandler(enabled = selected != null || settingsOpen) {
        if (settingsOpen) settingsOpen = false else selected = null
    }

    fun cmd(text: String) = scope.launch {
        toast(api.cmd(text))
        status.poke++
    }

    val farmers: List<JSONObject> = remember(catalog) {
        val out = ArrayList<JSONObject>()
        catalog?.optJSONArray("groups")?.let { gs ->
            for (i in 0 until gs.length()) gs.getJSONObject(i).optJSONArray("farmers")?.let { fs ->
                for (j in 0 until fs.length()) out.add(fs.getJSONObject(j))
            }
        }
        out
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Top bar: Farmers + Settings, then the running farmer with pause / stop
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected != null || settingsOpen) {
                IconButton(onClick = { if (settingsOpen) settingsOpen = false else selected = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
            }
            Text(if (settingsOpen) "Settings" else "Farmers", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (!settingsOpen) {
                IconButton(onClick = { settingsOpen = true }) { Icon(Icons.Rounded.Settings, "Bot settings") }
            }
        }
        RunningBar(api, status, farmers, onOpen = { selected = it; settingsOpen = false },
            onPause = { cmd(if (status.paused) "!resume" else "!pause") }, onStop = { confirmStop = true })
        Spacer(Modifier.height(10.dp))

        val err = error
        when {
            !prefs.isSet -> Text("Set up the laptop in Settings first.", color = Muted)
            settingsOpen -> BotSettings(api, toast)
            err != null && catalog == null -> Column {
                Text(err, color = Warn)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { reload++ }) { Text("Try again") }
            }
            catalog == null -> Text("Loading farmers…", color = Muted)
            selected != null -> {
                val f = farmers.firstOrNull { it.optString("name") == selected }
                if (f == null) Text("That farmer isn't on the laptop.", color = Muted)
                else FarmerPage(api, f, status, toast, onStarted = {
                    status.poke++
                    scope.launch { delay(3000); reload++; status.poke++ }
                }, onPause = { cmd(if (status.paused) "!resume" else "!pause") }, onStop = { confirmStop = true })
            }
            else -> FarmerList(api, catalog!!, status.running) { selected = it }
        }
    }

    if (confirmStop) {
        AlertDialog(onDismissRequest = { confirmStop = false },
            title = { Text("Stop the farmer?") },
            confirmButton = { TextButton(onClick = { confirmStop = false; cmd("!stop") }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Cancel") } })
    }
}

@Composable
private fun RunningBar(api: Api, status: BotStatus, farmers: List<JSONObject>, onOpen: (String) -> Unit, onPause: () -> Unit, onStop: () -> Unit) {
    val info = status.info
    val name = status.running.firstOrNull()
    Card(Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        if (name == null) {
            Text(if (status.afUp) "Nothing is running" else "AutoFarmers isn't reachable", color = Muted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp))
            return@Card
        }
        val session = info?.optJSONObject("session")
        val wins = session?.optInt("wins") ?: 0
        val losses = session?.optInt("losses") ?: 0
        val up = session?.optLong("uptime_s") ?: 0L
        val sub = when {
            status.paused -> "Paused · ${minutes(up)}"
            wins + losses == 0 -> "On the first run · ${minutes(up)}"
            else -> "$wins of ${wins + losses} won, ${minutes(up)}"
        }
        val icon = farmers.firstOrNull { it.optString("name") == name }?.optString("icon")
        Row(Modifier.clickable { onOpen(name) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            FarmerImage(api, icon, Modifier.size(40.dp).clip(CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = if (status.paused) Warn else Muted, fontSize = 13.sp)
            }
            FilledTonalIconButton(onClick = onPause) {
                Icon(if (status.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (status.paused) "Resume" else "Pause")
            }
            FilledTonalIconButton(onClick = onStop) { Icon(Icons.Rounded.Stop, "Stop") }
        }
    }
}

@Composable
private fun FarmerList(api: Api, catalog: JSONObject, running: List<String>, onOpen: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val groups = catalog.optJSONArray("groups") ?: JSONArray()
    Column {
        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Search") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            for (i in 0 until groups.length()) {
                val g = groups.getJSONObject(i)
                val fs = g.optJSONArray("farmers") ?: continue
                val shown = (0 until fs.length()).map { fs.getJSONObject(it) }
                    .filter { query.isBlank() || it.optString("name").contains(query.trim(), ignoreCase = true) }
                if (shown.isEmpty()) continue
                item(key = "g_" + g.optString("title")) {
                    Text(g.optString("title"), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                }
                items(shown, key = { it.optString("name") }) { f ->
                    val name = f.optString("name")
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(name) }
                        .padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        FarmerImage(api, f.optString("icon").ifBlank { null }, Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(12.dp))
                        Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (name in running) Text("Running", color = Good, fontSize = 12.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun FarmerPage(api: Api, f: JSONObject, status: BotStatus, toast: (String) -> Unit,
                       onStarted: () -> Unit, onPause: () -> Unit, onStop: () -> Unit) {
    val scope = rememberCoroutineScope()
    val name = f.optString("name")
    val args = remember(f) { f.optJSONArray("args")?.let { a -> List(a.length()) { a.getJSONObject(it) } } ?: emptyList() }
    val values = remember(name) { mutableStateMapOf<String, Any>().apply { args.forEach { put(it.optString("key"), initialValue(it)) } } }
    var tab by remember(name) { mutableStateOf(if (name in status.running) 2 else 0) }
    var busy by remember { mutableStateOf(false) }
    val (reqText, reqImage) = pickVariant(f, values)
    val isRunning = name in status.running
    val other = status.running.filter { it != name }

    fun start() = scope.launch {
        busy = true
        val opts = JSONObject()
        for (a in args) {
            if (a.optBoolean("locked")) continue
            val k = a.optString("key")
            when (val v = values[k]) {
                is List<*> -> opts.put(k, JSONArray(v))
                null -> {}
                else -> opts.put(k, v)
            }
        }
        val body = JSONObject().put("farmer", name).put("options", opts).put("stop_running", other.isNotEmpty())
        val r = withContext(Dispatchers.IO) { api.tryPost("/farmers/start", body, timeoutMs = 20000) }
        busy = false
        toast(when (r.code) { 0 -> "Couldn't reach the laptop."; 403 -> "Wrong key - check Settings."; else -> r.json().optString("msg", "Error ${r.code}") })
        if (r.ok) { tab = 2; onStarted() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FarmerImage(api, reqImage ?: f.optString("image").ifBlank { null }, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(18.dp)))
        Spacer(Modifier.height(12.dp))
        Text(name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(f.optString("group"), color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        when {
            isRunning -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (status.paused) "Paused" else "Running", color = if (status.paused) Warn else Good, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                ActionButton(if (status.paused) "Resume" else "Pause", if (status.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, onClick = onPause)
                Spacer(Modifier.width(8.dp))
                ActionButton("Stop", Icons.Rounded.Stop, onClick = onStop)
            }
            else -> Button(onClick = { start() }, enabled = !busy && status.afUp, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text(if (other.isNotEmpty()) "Stop ${other.first()} and start this" else "Start")
            }
        }
        Spacer(Modifier.height(14.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Setup", "Team", "Activity").forEachIndexed { i, label ->
                SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, 3)) { Text(label) }
            }
        }
        Spacer(Modifier.height(12.dp))
        when (tab) {
            0 -> SetupTab(args, values, enabled = !isRunning)
            1 -> TeamTab(reqText)
            else -> ActivityTab(status, name)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupTab(args: List<JSONObject>, values: MutableMap<String, Any>, enabled: Boolean) {
    if (args.isEmpty()) { Text("This farmer has no options.", color = Muted); return }
    if (!enabled) {
        Text("Running with these options. Stop it to change them.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
    }
    Section {
        args.forEachIndexed { i, a ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            val key = a.optString("key")
            val label = a.optString("label")
            val choices = a.optJSONArray("choices")?.let { c -> List(c.length()) { c.getString(it) } } ?: emptyList()
            val labels = a.optJSONArray("labels")?.let { c -> List(c.length()) { c.getString(it) } } ?: choices
            val locked = a.optBoolean("locked")
            when (a.optString("type")) {
                "checkbox" -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f))
                    Switch(checked = values[key] == true, onCheckedChange = { values[key] = it }, enabled = enabled && !locked)
                }
                "dropdown", "multiselect" -> Column(Modifier.padding(vertical = 8.dp)) {
                    Text(label)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        choices.forEachIndexed { ci, c ->
                            val multi = a.optString("type") == "multiselect"
                            @Suppress("UNCHECKED_CAST")
                            val picked = if (multi) c in ((values[key] as? List<String>) ?: emptyList()) else values[key] == c
                            FilterChip(selected = picked, enabled = enabled && !locked, label = { Text(labels.getOrElse(ci) { c }) }, onClick = {
                                if (multi) {
                                    @Suppress("UNCHECKED_CAST")
                                    val cur = (values[key] as? List<String>) ?: emptyList()
                                    values[key] = choices.filter { x -> if (x == c) !picked else x in cur }
                                } else values[key] = c
                            })
                        }
                    }
                }
                else -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label)
                        if (locked) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, null, Modifier.size(12.dp), tint = Muted)
                            Spacer(Modifier.width(4.dp))
                            Text("Set on the laptop only", color = Muted, fontSize = 12.sp)
                        }
                    }
                    OutlinedTextField(value = values[key]?.toString() ?: "", onValueChange = { values[key] = it.take(40) },
                        enabled = enabled && !locked, singleLine = true, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(110.dp))
                }
            }
        }
    }
}

@Composable
private fun TeamTab(text: String) {
    Section {
        if (text.isBlank()) Text("No team needed for this farmer.", color = Muted, modifier = Modifier.padding(vertical = 8.dp))
        else Text(text, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 8.dp))
    }
    Spacer(Modifier.height(6.dp))
    Text("Follows the options picked in Setup.", color = Muted, fontSize = 12.sp)
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, color = Muted)
    }
}

@Composable
private fun ActivityTab(status: BotStatus, name: String) {
    val info = status.info
    val runs = info?.optJSONObject("runs")?.takeIf { it.optString("farmer") == name }
    val session = info?.optJSONObject("session")?.takeIf { it.optString("farmer") == name }
    if (session == null) {
        Section { Text("Not running. Start it to see each run here.", color = Muted, modifier = Modifier.padding(vertical = 10.dp)) }
        return
    }
    val items = runs?.optJSONArray("items")?.let { a -> List(a.length()) { a.getJSONObject(it) } } ?: emptyList()
    val avg = runs?.let { if (it.isNull("avg_s")) null else it.optLong("avg_s") }
    Section {
        StatRow("Won", "${session.optInt("wins")}")
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        StatRow("Lost", "${session.optInt("losses")}")
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        StatRow("Time", minutes(session.optLong("uptime_s")))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        StatRow("Average run", avg?.let { minutes(it) } ?: "Not yet")
    }
    Spacer(Modifier.height(12.dp))
    Section {
        Text("Log", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        if (items.isEmpty()) Text("On the first run", color = Muted, modifier = Modifier.padding(bottom = 8.dp))
        for (r in items.asReversed().take(30)) {
            val n = r.optInt("n")
            val s = r.optLong("seconds")
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(if (r.optBoolean("won")) "Run $n won in ${minutes(s)}" else "Run $n lost after ${minutes(s)}",
                    color = if (r.optBoolean("won")) MaterialTheme.colorScheme.onSurface else Bad, modifier = Modifier.weight(1f))
                Text(r.optString("at").take(5), color = Muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun BotSettings(api: Api, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<JSONObject>?>(null) }
    val edits = remember { mutableStateMapOf<String, Any>() }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val r = api.getJson("/bot_settings", timeoutMs = 8000)
        if (r.ok) {
            val a = r.json().optJSONArray("settings") ?: JSONArray()
            items = List(a.length()) { a.getJSONObject(it) }
            items!!.forEach { s -> edits[s.optString("key")] = if (s.optString("type") == "bool") s.optBoolean("value") else s.opt("value").toString() }
        } else failed = true
    }
    val list = items
    if (list == null) { Text(if (failed) "Couldn't load the bot settings (AutoFarmers closed or too old)." else "Loading…", color = Muted); return }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Section {
            list.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                val key = s.optString("key")
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.optString("label"), modifier = Modifier.weight(1f))
                    if (s.optString("type") == "bool") Switch(checked = edits[key] == true, onCheckedChange = { edits[key] = it })
                    else OutlinedTextField(value = edits[key]?.toString() ?: "", onValueChange = { edits[key] = it.take(8) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(90.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            scope.launch {
                val out = JSONObject()
                for (s in list) {
                    val k = s.optString("key")
                    val v = edits[k] ?: continue
                    when (s.optString("type")) {
                        "bool" -> out.put(k, v as Boolean)
                        "int" -> (v.toString().trim().toIntOrNull() ?: run { toast("${s.optString("label")}: a whole number"); return@launch }).let { out.put(k, it) }
                        else -> (v.toString().trim().replace(',', '.').toDoubleOrNull() ?: run { toast("${s.optString("label")}: a number"); return@launch }).let { out.put(k, it) }
                    }
                }
                toast(api.postMsg("/bot_settings", JSONObject().put("settings", out)))
            }
        }, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Accent)) { Text("Save") }
        Spacer(Modifier.height(6.dp))
        Text("Saved to the laptop's config. A running farmer uses the new values after its next start.", color = Muted, fontSize = 12.sp)
    }
}
