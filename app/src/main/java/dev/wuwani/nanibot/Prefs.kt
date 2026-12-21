package dev.wuwani.nanibot

import android.content.Context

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

    val isSet: Boolean get() = host.isNotEmpty() && key.isNotEmpty()
    fun base(helper: Boolean = false) = "http://$host:${if (helper) helperPort else port}"
}
