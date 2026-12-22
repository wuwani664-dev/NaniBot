package dev.wuwani.nanibot

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.wuwani.tunnel.Host
import dev.wuwani.tunnel.Tunnel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * NaniBot's own Tailscale connection (the Go code in /tunnel). The phone shows up in Tailscale as "nanibot".
 * Test phase: only the Settings test uses it; the rest of the app still goes through the Tailscale app.
 */
object Tailnet {
    data class Status(val state: String = "Off", val url: String = "", val ip: String = "") {
        val connected get() = state == "Running"
        val off get() = state == "Off"
    }

    var status by mutableStateOf(Status())
        private set
    private var used = false  // the Go library is only loaded once it's needed

    /** Connects; gives back an error text, or null when it started. */
    suspend fun start(ctx: Context): String? = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        try {
            used = true
            // noBackupFilesDir: the sign-in belongs to this phone, so it stays out of Google backups
            Tunnel.start(File(app.noBackupFilesDir, "tailnet").path, NetworkInfo(app))
            null
        } catch (e: Throwable) { e.message ?: e.toString() }
    }.also { refresh() }

    suspend fun stop() { withContext(Dispatchers.IO) { if (used) Tunnel.stop() }; refresh() }

    suspend fun signOut(): String? = withContext(Dispatchers.IO) {
        try { Tunnel.signOut(); null } catch (e: Exception) { e.message ?: e.toString() }
    }.also { refresh() }

    suspend fun refresh() {
        if (!used) return
        status = withContext(Dispatchers.IO) {
            try {
                val j = JSONObject(Tunnel.status())
                Status(j.optString("state", "Off"), j.optString("url"), j.optString("ip"))
            } catch (e: Throwable) { Status() }
        }
    }

    /** HTTP code from the laptop through the built-in connection; 0 = not reachable. */
    suspend fun probe(url: String, key: String): Int = withContext(Dispatchers.IO) { Tunnel.probe(url, key).toInt() }

    suspend fun route(ip: String): String = withContext(Dispatchers.IO) { Tunnel.route(ip) }

    fun log(): String = if (used) Tunnel.log() else ""

    private class NetworkInfo(ctx: Context) : Host {
        private val cm = ctx.getSystemService(ConnectivityManager::class.java)

        override fun network(): String {
            val out = JSONObject()
            try {
                cm.getLinkProperties(cm.activeNetwork)?.let { lp ->
                    out.put("route", lp.interfaceName ?: "")
                    out.put("gateway", lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress ?: "")
                }
            } catch (e: Exception) { }
            val list = JSONArray()
            for (n in NetworkInterface.getNetworkInterfaces() ?: return out.put("ifaces", list).toString()) {
                try {
                    val addrs = JSONArray()
                    for (a in n.interfaceAddresses) {
                        val ip = a.address?.hostAddress?.substringBefore('%') ?: continue
                        addrs.put("$ip/${a.networkPrefixLength}")
                    }
                    list.put(JSONObject().put("name", n.name).put("index", n.index).put("mtu", n.mtu).put("up", n.isUp)
                        .put("loopback", n.isLoopback).put("p2p", n.isPointToPoint).put("multicast", n.supportsMulticast()).put("addrs", addrs))
                } catch (e: Exception) { }  // the interface went away while reading it
            }
            return out.put("ifaces", list).toString()
        }
    }
}
