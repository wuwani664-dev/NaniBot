package dev.wuwani.nanibot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import org.json.JSONObject

/** What the laptop is doing: /info from AutoFarmers, else whether the helper answers. */
class BotStatus {
    var info by mutableStateOf<JSONObject?>(null)
    var helperUp by mutableStateOf<Boolean?>(null)
    var afUp by mutableStateOf(false)
    var owner by mutableStateOf(false)  // sync / friend push allowed (owner_tools on the laptop)
    var ownerPinSet by mutableStateOf(true)
    var poke by mutableStateOf(0)

    val running: List<String> get() = info?.optJSONArray("running")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()
    val paused: Boolean get() = (info?.optJSONArray("paused")?.length() ?: 0) > 0
}

@Composable
fun rememberBotStatus(prefs: Prefs, api: Api, active: Boolean): BotStatus {
    val st = remember { BotStatus() }
    LaunchedEffect(active, prefs.host, st.poke) {
        while (active && prefs.isSet) {
            val r = api.getJson("/info", timeoutMs = 4000)
            if (r.ok) { st.info = r.json(); st.afUp = true; st.helperUp = true; st.owner = st.info?.optBoolean("owner") == true
                st.ownerPinSet = st.info?.optBoolean("owner_pin_set", true) != false }
            else {
                st.info = null; st.afUp = false
                val h = api.getJson("/ping", helper = true, timeoutMs = 4000)
                st.helperUp = if (h.code == 0) false else h.ok
                if (h.ok) { st.owner = h.json().optBoolean("owner"); st.ownerPinSet = h.json().optBoolean("owner_pin_set", true) }
            }
            delay(2500)
        }
    }
    return st
}
