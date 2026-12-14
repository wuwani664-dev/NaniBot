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

    val isSet: Boolean get() = host.isNotEmpty() && key.isNotEmpty()
}
