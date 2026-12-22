package dev.wuwani.nanibot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Agriculture
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch

object BuildConfigLite { var version = "" }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Bg.toArgb()), SystemBarStyle.dark(Bg.toArgb()))
        super.onCreate(savedInstanceState)
        BuildConfigLite.version = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        Tailnet.init(this)
        val prefs = Prefs(this)
        val api = Api(prefs)
        // Status in the notification bar: Android 13+ asks once for permission to show notifications
        val ask = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
            StatusService.sync(this)
        }
        if (prefs.statusNotif && !StatusService.canNotify(this) && android.os.Build.VERSION.SDK_INT >= 33) {
            ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { NaniTheme { App(prefs, api) } }
    }

    override fun onStart() { super.onStart(); Tailnet.visible(true) }

    override fun onStop() { super.onStop(); Tailnet.visible(false) }

    override fun onResume() {
        super.onResume()
        StatusService.sync(this)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@androidx.compose.runtime.Composable
fun App(prefs: Prefs, api: Api) {
    var tab by rememberSaveable { mutableIntStateOf(if (prefs.isSet) 0 else 4) }
    var version by remember { mutableIntStateOf(0) }  // bumps after Save so the streams reconnect
    var resumed by remember { mutableStateOf(true) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = { msg -> scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(msg) } }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {  // stop streaming while the app is in the background
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) resumed = true
            if (e == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // five labels side by side: they grow only a little with the phone's text size, so all stay the same size
    val labelSize = with(LocalDensity.current) { (13 * fontScale.coerceAtMost(1.1f)).dp.toSp() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) { Snackbar(it, shape = Sharp, containerColor = Surface2, contentColor = Ink) } },
        bottomBar = {
            NavigationBar(containerColor = Surface1, tonalElevation = 0.dp, modifier = Modifier.drawWithContent {
                drawContent()
                drawLine(Line, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx())
            }) {
                listOf(Triple("Live", Icons.Rounded.LiveTv, 0), Triple("Farmers", Icons.Rounded.Agriculture, 1),
                    Triple("Bot", Icons.Rounded.SmartToy, 2), Triple("Laptop", Icons.Rounded.Laptop, 3), Triple("Settings", Icons.Rounded.Settings, 4)).forEach { (label, icon, i) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, label) }, label = { Text(label, fontSize = labelSize, maxLines = 1, modifier = Modifier.shrinkToFit()) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent, selectedTextColor = Accent,
                            indicatorColor = Color.Transparent, unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        },
    ) { pad ->
        // no grid behind the two video screens
        Box((if (tab == 0 || tab == 3) Modifier else Modifier.neonGrid()).fillMaxSize().padding(pad)
            .consumeWindowInsets(pad).imePadding()) {  // the phone keyboard pushes the text boxes up instead of covering them
            Crossfade(targetState = tab to version, label = "tab") { (t, _) ->
                when (t) {
                    0 -> LiveScreen(prefs, api, active = resumed, toast = toast)
                    1 -> FarmersScreen(prefs, api, active = resumed, toast = toast)
                    2 -> BotScreen(prefs, api, active = resumed, toast = toast)
                    3 -> LaptopScreen(prefs, api, active = resumed, toast = toast)
                    else -> SettingsScreen(prefs, api, onSaved = { version++; tab = 0 }, toast = toast)
                }
            }
        }
    }
}
