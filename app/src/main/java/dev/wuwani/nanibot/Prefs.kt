package dev.wuwani.nanibot

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where the laptop is: Tailscale IP, AutoFarmers page port, helper port, key. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nanibot", Context.MODE_PRIVATE)

    var host: String
        get() = sp.getString("host", "") ?: ""
        set(v) = sp.edit().putString("host", v.trim()).apply()
    var port: Int
        get() = sp.getInt("port", 8765)
        set(v) = sp.edit().putInt("port", v).apply()
    var helperPort: Int
        get() = sp.getInt("helperPort", 8766)
        set(v) = sp.edit().putInt("helperPort", v).apply()
    var key: String
        get() = sp.getString("key", "") ?: ""
        set(v) = sp.edit().putString("key", v.trim()).apply()
    var laptopQuality: Int  // 0 = fast, 1 = HD
        get() = sp.getInt("laptopQuality", 1)
        set(v) = sp.edit().putInt("laptopQuality", v).apply()
    private var toolsHiddenState by mutableStateOf(sp.getBoolean("toolsHidden", false))
    var toolsHidden: Boolean  // side buttons over the video tucked away (Live and Laptop share it)
        get() = toolsHiddenState
        set(v) { toolsHiddenState = v; sp.edit().putBoolean("toolsHidden", v).apply() }
    var demons: String
        get() = sp.getString("demons", "indura") ?: "indura"
        set(v) = sp.edit().putString("demons", v).apply()
    var demonDiff: String
        get() = sp.getString("demonDiff", "chaos") ?: "chaos"
        set(v) = sp.edit().putString("demonDiff", v).apply()

    var ownerPin: String  // owner tools PIN (Sync / Push friend version), remembered on this phone after unlocking
        get() = sp.getString("ownerPin", "") ?: ""
        set(v) = sp.edit().putString("ownerPin", v).apply()

    var statusNotif: Boolean  // farming status in the notification bar
        get() = sp.getBoolean("statusNotif", true)
        set(v) = sp.edit().putBoolean("statusNotif", v).apply()

    var builtIn: Boolean  // NaniBot's own Tailscale connection; on already for whoever signed in with the test version
        get() = sp.getBoolean("builtIn", java.io.File(tailnetDir).exists())
        set(v) = sp.edit().putBoolean("builtIn", v).apply()
    var tunnelStarting: Boolean  // still true at the next start = NaniBot died while starting the tunnel
        get() = sp.getBoolean("tunnelStarting", false)
        set(v) { sp.edit().putBoolean("tunnelStarting", v).commit() }
    var tunnelCrashed: Boolean
        get() = sp.getBoolean("tunnelCrashed", false)
        set(v) { sp.edit().putBoolean("tunnelCrashed", v).commit() }

    // noBackupFilesDir: the sign-in belongs to this phone, so it stays out of Google backups
    val tailnetDir: String = java.io.File(ctx.noBackupFilesDir, "tailnet").path

    val isSet: Boolean get() = host.isNotEmpty() && key.isNotEmpty()
    fun base(helper: Boolean = false) = "http://$host:${if (helper) helperPort else port}"
}
