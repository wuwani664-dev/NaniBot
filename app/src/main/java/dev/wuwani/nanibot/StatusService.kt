package dev.wuwani.nanibot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Keeps "what is farming" in the notification bar: the farmer, won / lost, time, last clear, with Pause and Stop.
 * Asks the laptop every 15 s; with the screen off only every 5 minutes, and right away when it turns on. Turned on/off in Settings ("Status in notification bar").
 */
class StatusService : Service() {

    companion object {
        private const val CHANNEL = "status"
        private const val ID = 7
        private const val ACTION_PAUSE = "dev.wuwani.nanibot.PAUSE"
        private const val ACTION_STOP = "dev.wuwani.nanibot.STOP"
        private const val ACTION_HIDE = "dev.wuwani.nanibot.HIDE"
        private const val ACTION_REFRESH = "dev.wuwani.nanibot.REFRESH"

        fun canNotify(ctx: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun wanted(ctx: Context): Boolean = Prefs(ctx).let { it.statusNotif && it.isSet } && canNotify(ctx)

        /** Start (or refresh) when it's switched on and the laptop is set up; stop otherwise. */
        fun sync(ctx: Context) {
            val intent = Intent(ctx, StatusService::class.java)
            if (wanted(ctx)) {
                try { ContextCompat.startForegroundService(ctx, intent.setAction(ACTION_REFRESH)) } catch (e: Exception) { }
            } else ctx.stopService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: Prefs
    private lateinit var api: Api
    private var paused = false
    private var started = false
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { wake.trySend(Unit) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Tailnet.init(this)
        prefs = Prefs(this)
        api = Api(prefs)
        registerReceiver(screen, IntentFilter(Intent.ACTION_SCREEN_ON))
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Farming status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "What the bot is farming right now"
                setShowBadge(false)
            })
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants the notification right away
        val first = build("NaniBot", "Checking the laptop…", running = false)
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(this, ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, first)
        }
        when (intent?.action) {
            ACTION_HIDE -> { prefs.statusNotif = false; stopSelf(); return START_NOT_STICKY }
            ACTION_PAUSE -> scope.launch { api.tryPost("/cmd", JSONObject().put("text", if (paused) "!resume" else "!pause"), timeoutMs = 20000); refresh() }
            ACTION_STOP -> scope.launch { api.tryPost("/cmd", JSONObject().put("text", "!stop"), timeoutMs = 20000); refresh() }
        }
        if (!started) {
            started = true
            scope.launch {
                while (isActive) {
                    if (!prefs.statusNotif || !prefs.isSet) { stopSelf(); break }
                    refresh()
                    val on = getSystemService(PowerManager::class.java).isInteractive
                    withTimeoutOrNull(if (on) 15_000L else 300_000L) { wake.receive() }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(screen)
        Tailnet.restSoon()
        super.onDestroy()
    }

    private fun minutes(s: Long): String = when {
        s < 60 -> "<1 min"
        s < 3600 -> "${s / 60} min"
        else -> "${s / 3600} h ${(s % 3600) / 60} min"
    }

    private fun refresh() {
        val r = api.tryGet("/info", timeoutMs = 6000)
        val n = if (!r.ok) {
            val h = api.tryGet("/ping", helper = true, timeoutMs = 5000)
            build("NaniBot", if (h.ok) "AutoFarmers is closed" else if (Tailnet.needsLogin) "Sign in to Tailscale again in Settings" else "Laptop unreachable", running = false)
        } else {
            val info = r.json()
            val running = info.optJSONArray("running")
            val name = if (running != null && running.length() > 0) running.getString(0) else null
            paused = (info.optJSONArray("paused")?.length() ?: 0) > 0
            if (name == null) build("Nothing is farming", "AutoFarmers is open", running = false)
            else {
                val s = info.optJSONObject("session")
                val wins = s?.optInt("wins") ?: 0
                val losses = s?.optInt("losses") ?: 0
                val clears = s?.optInt("clears") ?: 0
                val max = if (s == null || s.isNull("max_clears")) null else s.optInt("max_clears")
                val up = s?.optLong("uptime_s") ?: 0L
                val last = s?.optString("last_clear").orEmpty()
                val avg = info.optJSONObject("runs")?.let { if (it.isNull("avg_s")) null else it.optLong("avg_s") }
                val line = buildString {
                    append(if (wins + losses == 0) "On the first run" else "$wins of ${wins + losses} won")
                    append(" · ").append(minutes(up))
                }
                val details = buildString {
                    append(line)
                    append("\nClears: ").append(clears).append(if (max != null) " / $max" else "")
                    if (avg != null) append(" · avg run ").append(minutes(avg))
                    if (last.isNotBlank()) append("\nLast clear: ").append(last)
                }
                build("${if (paused) "⏸ " else ""}$name", line, running = true, details = details)
            }
        }
        if (canNotify(this)) getSystemService(NotificationManager::class.java).notify(ID, n)
    }

    private fun action(act: String, req: Int): PendingIntent =
        PendingIntent.getService(this, req, Intent(this, StatusService::class.java).setAction(act),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun build(title: String, text: String, running: Boolean, details: String? = null) =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .apply { if (details != null) setStyle(NotificationCompat.BigTextStyle().bigText(details)) }
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
            .apply {
                if (running) {
                    addAction(0, if (paused) "Resume" else "Pause", action(ACTION_PAUSE, 1))
                    addAction(0, "Stop", action(ACTION_STOP, 2))
                }
                addAction(0, "Hide", action(ACTION_HIDE, 3))
            }
            .build()
}
