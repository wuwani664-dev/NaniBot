package dev.wuwani.nanibot

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.wuwani.tunnel.Host
import dev.wuwani.tunnel.Tunnel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.URL
import kotlin.concurrent.thread

/**
 * NaniBot's own Tailscale connection (the Go code in /tunnel). The phone shows up in Tailscale as "nanibot".
 * Every request to the laptop goes through [open]: into the tunnel when it's switched on in Settings,
 * otherwise the normal way (through the Tailscale app).
 */
object Tailnet {
    data class Status(val state: String = "Off", val url: String = "", val ip: String = "") {
        val connected get() = state == "Running"
        val off get() = state == "Off"
    }

    var status by mutableStateOf(Status())
        private set
    var needsLogin by mutableStateOf(false)  // the last request failed because the sign-in is missing or ran out
        private set

    private lateinit var app: Context
    private lateinit var prefs: Prefs
    @Volatile private var used = false  // the Go library is only loaded once it's needed
    @Volatile private var port = 0
    @Volatile private var token = ""

    /** Call first, from every place Android can start NaniBot. Starts the tunnel when it's switched on. */
    @Synchronized fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        prefs = Prefs(app)
        if (prefs.tunnelStarting) {
            prefs.tunnelStarting = false
            if (lastExitWasCrash()) { prefs.builtIn = false; prefs.tunnelCrashed = true }  // never crash again and again
        }
        if (prefs.builtIn) thread { try { ensure() } catch (e: Throwable) { } }
    }

    private fun lastExitWasCrash(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return true
        val last = app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()
        return last?.reason in listOf(ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR)
    }

    /** Starts the tunnel if it isn't running. */
    @Synchronized private fun ensure() {
        if (port != 0 || !prefs.builtIn) return
        prefs.tunnelStarting = true
        used = true
        try {
            Tunnel.start(prefs.tailnetDir, NetworkInfo(app))
            token = Tunnel.proxyToken()
            port = Tunnel.proxyPort().toInt()
            watchNetwork()
            main.postDelayed({ prefs.tunnelStarting = false }, 15000)
        } catch (e: Exception) { prefs.tunnelStarting = false; throw e }
    }

    private var watching = false

    /** Wi-Fi / mobile data changed: look for the best route right away. */
    private fun watchNetwork() {
        if (watching) return
        watching = true
        val changed = { thread { try { Tunnel.networkChanged() } catch (e: Throwable) { } }; Unit }
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            private var last: String? = null
            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                val now = "$network ${lp.interfaceName} ${lp.linkAddresses}"
                if (now != last) { last = now; changed() }
            }
            override fun onLost(network: Network) { last = null; changed() }
        })
    }

    // ---- battery: no tunnel while nothing needs it ----
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var visible = false
    private val rest = Runnable { thread { restNow() } }

    /** NaniBot came to the front or left it. */
    fun visible(now: Boolean) {
        visible = now
        if (now) {
            main.removeCallbacks(rest)
            if (prefs.builtIn) thread { try { ensure(); Tunnel.networkChanged() } catch (e: Throwable) { } }
        } else restSoon()
    }

    /** Disconnects in 2 minutes, unless NaniBot is open again or the status notification needs the tunnel. */
    fun restSoon() { main.removeCallbacks(rest); main.postDelayed(rest, 120_000) }

    @Synchronized private fun restNow() {
        if (visible || port == 0 || StatusService.wanted(app)) return
        val signedIn = try { JSONObject(Tunnel.status()).optString("state") == "Running" } catch (e: Throwable) { true }
        if (signedIn) halt() else restSoon()  // stopping during the sign-in in the browser would break its link
    }

    @Synchronized private fun halt() { if (used) Tunnel.stop(); port = 0 }

    /** Connection to the laptop, not sent yet. Set the timeouts with [timeouts] and call [check] before reading it. */
    fun open(url: String): HttpURLConnection {
        if (!prefs.builtIn) return URL(url).openConnection() as HttpURLConnection
        ensure()
        val c = URL(url).openConnection(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port))) as HttpURLConnection
        c.setRequestProperty("X-Tunnel-Token", token)
        return c
    }

    /** Through the tunnel, reaching the laptop counts as waiting for the answer. */
    fun timeouts(c: HttpURLConnection, connectMs: Int, readMs: Int) {
        c.connectTimeout = connectMs
        c.readTimeout = if (prefs.builtIn) readMs + 3000 else readMs
    }

    /** Throws when the tunnel couldn't reach the laptop. */
    fun check(c: HttpURLConnection) {
        val error = c.getHeaderField("X-Tunnel-Error")
        needsLogin = error == "login"
        if (error != null) { c.errorStream?.close(); throw IOException("tunnel: $error") }
    }

    /** Switches between the built-in connection and the Tailscale app; gives back an error text, or null. */
    suspend fun use(on: Boolean): String? = withContext(Dispatchers.IO) {
        prefs.builtIn = on
        prefs.tunnelCrashed = false
        needsLogin = false
        try { if (on) ensure() else halt(); null } catch (e: Throwable) { e.message ?: e.toString() }
    }.also { refresh() }

    suspend fun signOut(): String? = withContext(Dispatchers.IO) {
        try { Tunnel.signOut(); prefs.builtIn = false; halt(); null } catch (e: Exception) { e.message ?: e.toString() }
    }.also { refresh() }

    suspend fun refresh() {
        if (!used) return
        status = withContext(Dispatchers.IO) {
            try {
                val j = JSONObject(Tunnel.status())
                Status(j.optString("state", "Off"), j.optString("url"), j.optString("ip"))
            } catch (e: Throwable) { Status() }
        }
        if (status.connected) needsLogin = false
    }

    /** "direct", "relay waw", or "" when unknown. */
    suspend fun route(ip: String): String = withContext(Dispatchers.IO) { if (used) Tunnel.route(ip) else "" }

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
