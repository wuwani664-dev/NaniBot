package dev.wuwani.nanibot

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicReference

/** Live MJPEG picture: frame, real fps, and the HTTP code of the last failed try (0 = unreachable). */
class StreamState {
    var frame by mutableStateOf<ImageBitmap?>(null)
    var fps by mutableIntStateOf(0)
    var live by mutableStateOf(false)
    var failCode by mutableIntStateOf(-1)
}

@Composable
fun rememberStream(url: String?, key: String, enabled: Boolean = true): StreamState {
    val st = remember { StreamState() }
    LaunchedEffect(url, key, enabled) {
        st.live = false
        if (url == null || !enabled) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            while (isActive) {
                var code = 0
                try {
                    val c = Tailnet.open(url)
                    Tailnet.timeouts(c, 4000, 6000)
                    c.setRequestProperty("X-Key", key)
                    val reply = c.responseCode
                    Tailnet.check(c)
                    code = reply
                    if (code == 200) {
                        // Reader drains the connection as fast as frames arrive; the decoder only ever shows the
                        // newest one. So a slow phone skips frames instead of falling seconds behind the game.
                        val input = BufferedInputStream(c.inputStream, 1 shl 16)
                        val latest = AtomicReference<ByteArray?>(null)
                        val lock = Object()
                        val open = java.util.concurrent.atomic.AtomicBoolean(true)
                        val decoder = Thread {
                            var frames = 0
                            var since = System.currentTimeMillis()
                            while (open.get()) {
                                val buf = latest.getAndSet(null)
                                if (buf == null) {
                                    synchronized(lock) { if (open.get() && latest.get() == null) lock.wait(200) }
                                    continue
                                }
                                val bmp = BitmapFactory.decodeByteArray(buf, 0, buf.size) ?: continue
                                st.frame = bmp.asImageBitmap()
                                st.live = true
                                st.failCode = -1
                                frames++
                                val now = System.currentTimeMillis()
                                if (now - since >= 1000) {
                                    st.fps = (frames * 1000 / (now - since)).toInt()
                                    frames = 0; since = now
                                }
                            }
                        }.apply { isDaemon = true; start() }
                        try {
                            while (isActive) {
                                val len = readPartLength(input) ?: break
                                val buf = ByteArray(len)
                                var off = 0
                                while (off < len) {
                                    val n = input.read(buf, off, len - off)
                                    if (n < 0) break
                                    off += n
                                }
                                if (off < len) break
                                latest.set(buf)  // an older, not yet shown frame is simply dropped
                                synchronized(lock) { lock.notify() }
                            }
                        } finally {
                            open.set(false)
                            synchronized(lock) { lock.notify() }
                            decoder.join(500)
                        }
                    }
                    c.disconnect()
                } catch (e: Exception) {
                    // dropped: retry
                }
                st.live = false
                st.fps = 0
                st.failCode = if (code == 200) 503 else code
                if (isActive) delay(1500)
            }
        }
    }
    return st
}

/** Loads the picture for 6 seconds without showing it: "24 fps, 31 Mbit/s, longest pause 90 ms", or null if it fails. */
suspend fun measureStream(url: String, key: String): String? = withContext(Dispatchers.IO) {
    try {
        val c = Tailnet.open(url)
        Tailnet.timeouts(c, 4000, 6000)
        c.setRequestProperty("X-Key", key)
        val code = c.responseCode
        Tailnet.check(c)
        if (code != 200) return@withContext null
        val input = BufferedInputStream(c.inputStream, 1 shl 16)
        val buf = ByteArray(1 shl 16)
        var start = 0L; var last = 0L; var pause = 0L; var bytes = 0L; var frames = 0
        while (isActive) {
            var left = readPartLength(input) ?: break
            val size = left
            while (left > 0) { val n = input.read(buf, 0, minOf(left, buf.size)); if (n < 0) break; left -= n }
            if (left > 0) break
            val now = System.nanoTime() / 1_000_000
            if (start == 0L) { start = now; last = now; continue }  // the first picture only starts the clock
            frames++; bytes += size
            pause = maxOf(pause, now - last); last = now
            if (now - start >= 6000) break
        }
        c.disconnect()
        val ms = last - start
        if (frames == 0 || ms <= 0) null else "${frames * 1000L / ms} fps, ${bytes * 8 / 1000 / ms} Mbit/s, longest pause $pause ms"
    } catch (e: Exception) { null }
}

/** One part's headers ("--frame", "Content-Type", "Content-Length: N", blank line) -> N. */
private fun readPartLength(input: InputStream): Int? {
    var length: Int? = null
    var seenHeader = false
    val line = StringBuilder()
    while (true) {
        val b = input.read()
        if (b < 0) return null
        if (b == '\n'.code) {
            val text = line.toString().trim()
            line.setLength(0)
            if (text.isEmpty()) {
                if (seenHeader && length != null) return length
                continue
            }
            seenHeader = true
            if (text.startsWith("Content-Length:", ignoreCase = true)) {
                length = text.substringAfter(":").trim().toIntOrNull()
            }
        } else if (b != '\r'.code) {
            line.append(b.toChar())
            if (line.length > 200) line.setLength(0)
        }
    }
}
