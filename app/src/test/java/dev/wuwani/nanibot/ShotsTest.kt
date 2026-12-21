package dev.wuwani.nanibot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShotsTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val info = """{"running":["Demon farmer"],"paused":[],"owner":true,"owner_pin_set":true,"version":"sync 1a2b3c4","rewards":"",
      "session":{"farmer":"Demon farmer","uptime_s":45296,"wins":128,"losses":7,"clears":128,"max_clears":1000,"last_clear":"12:04:33","pots":14},
      "ram":{"game_gb":3.4,"limit_gb":4.0,"laptop_used_gb":14.2,"laptop_total_gb":15.9},
      "runs":{"farmer":"Demon farmer","avg_s":240,"items":[{"n":1,"at":"12:00","seconds":200,"won":true},{"n":2,"at":"12:05","seconds":260,"won":false}]}}"""
    private val args = """[{"key":"clears","label":"Number of clears before stopping","type":"text","value":"inf"},
      {"key":"diff","label":"Difficulty","type":"dropdown","choices":["extreme","hell","chaos"],"value":"chaos"},
      {"key":"pots","label":"Use stamina pots when it runs out","type":"checkbox","value":true},
      {"key":"daily","label":"Do dailies","type":"checkbox","value":false},
      {"key":"pw","label":"Password","type":"text","locked":true,"value":"set"}]"""
    private val catalog = """{"groups":[{"title":"Demons","farmers":[{"name":"Demon farmer","group":"Demons","args":$args},{"name":"Demons Join","group":"Demons","args":$args}]},
      {"title":"Demonic beasts","farmers":[{"name":"Floor 4 rotation","group":"Demonic beasts","args":$args}]}]}"""
    private val settings = """{"settings":[{"key":"a","label":"Restart the game above this memory (GB)","type":"float","value":4.25},
      {"key":"b","label":"Phone alerts on Discord","type":"bool","value":true},{"key":"c","label":"Hourly screenshot","type":"bool","value":false},
      {"key":"d","label":"Minutes before login","type":"int","value":30}]}"""

    private fun serve(): Int {
        val ss = ServerSocket(0)
        thread(isDaemon = true) { while (true) { val s = ss.accept(); thread(isDaemon = true) { runCatching {
            val r = s.getInputStream().bufferedReader(); val path = r.readLine().split(" ")[1]
            while (r.readLine().isNotEmpty()) {}
            val body = when { path.startsWith("/info") -> info; path.startsWith("/farmers/catalog") -> catalog
                path.startsWith("/bot_settings") -> settings; path.startsWith("/ping") -> """{"owner":true}"""; path.startsWith("/status") -> "{}"
                path.startsWith("/job") -> "{}"; else -> null }
            val b = (body ?: "").toByteArray()
            s.getOutputStream().write("HTTP/1.1 ${if (body == null) 404 else 200} X\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray() + b)
            s.close() } } } }
        return ss.localPort
    }

    private fun settle(n: Int = 12) = repeat(n) { rule.mainClock.advanceTimeBy(150); Thread.sleep(40); shadowOf(Looper.getMainLooper()).idle() }

    @Suppress("UNCHECKED_CAST")
    private fun shot(name: String) {
        settle()
        val c = Class.forName("android.view.WindowManagerGlobal")
        val g = c.getMethod("getInstance").invoke(null)
        val views = (c.getDeclaredField("mViews").apply { isAccessible = true }.get(g) as List<View>).filter { it.width > 0 }
        val base = views.maxByOrNull { it.width * it.height }!!
        val bmp = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        for (v in views) { cv.save()
            if (v !== base) { cv.drawColor(0x99000000.toInt()); cv.translate((base.width - v.width) / 2f, (base.height - v.height) / 2f) }
            v.draw(cv); cv.restore() }
        val f = File("shots/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${bmp.width}x${bmp.height}")
    }

    private fun tab(t: String) { rule.onNode(hasText(t) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); settle(8) }
    private fun desc(t: String) { rule.onNodeWithContentDescription(t).performClick(); settle(6) }

    private fun run(id: String, q: String, font: Float, all: Boolean = true) {
        RuntimeEnvironment.setQualifiers(q); RuntimeEnvironment.setFontScale(font)
        val p = serve()
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("nanibot", 0).edit()
            .putString("host", "127.0.0.1").putString("key", "k").putInt("port", p).putInt("helperPort", p).putBoolean("statusNotif", false).commit()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            fun step(n: String, f: () -> Unit) = try { f() } catch (e: Throwable) { println("STEP $id $n failed: ${e.toString().take(400)}") }
            step("live") { shot("$id-1live"); desc("Keyboard"); shot("$id-2livekb") }
            step("laptop") { tab("Laptop"); desc("Keyboard"); rule.onNodeWithText("Shift").performClick(); shot("$id-3laptopkb") }
            if (!all) return
            step("settings") { tab("Settings"); rule.onNodeWithText("Test").performClick(); settle(); shot("$id-4settings")
                rule.onNodeWithText("Status in notification bar").performScrollTo(); shot("$id-5settings2") }
            step("farmers") { tab("Farmers"); shot("$id-6farmers") }
            step("botset") { desc("Bot settings"); shot("$id-7botsettings"); desc("Back") }
            step("page") { rule.onNodeWithText("Demons Join").performClick(); settle()
                rule.onNodeWithText("Do dailies").performScrollTo(); shot("$id-8page"); desc("Back") }
            step("activity") { rule.onAllNodesWithText("Demon farmer").onFirst().performClick(); settle()
                rule.onNodeWithText("AVERAGE RUN").performScrollTo(); settle(); shot("$id-9activity") }
            step("bot") { tab("Bot"); shot("$id-abot"); rule.onAllNodesWithText("STOP").onFirst().also { it.performScrollTo(); settle() }.performClick(); shot("$id-bstop"); rule.onNodeWithText("Cancel").performClick(); settle() }
            step("pin") { rule.onNodeWithText("Unlock owner tools").also { it.performScrollTo(); settle() }.performClick(); shot("$id-cpin") }
        }
    }

    @Test fun normal() = run("normal", "w360dp-h740dp-port-xhdpi", 1f)
    @Test fun small() = run("small", "w320dp-h568dp-port-xhdpi", 1.3f)
    @Test fun huge() = run("huge", "w360dp-h740dp-port-xhdpi", 1.8f)
    @Test fun wide() = run("wide", "w740dp-h360dp-land-xhdpi", 1f, all = false)
}
