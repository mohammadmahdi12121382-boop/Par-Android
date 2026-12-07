package app.par.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Aether (هسته‌ی PattNG): WARP روی MASQUE (HTTP/3 یا HTTP/2) و اختیاری «WARP + Psiphon».
 * خروجی یه SOCKS محلیه که به Xray وصل می‌شه و کل گوشی از VPN می‌گذره.
 */
object AetherRunner : Tunnel {
    const val PORT_WARP = 1819
    const val PORT_PSI = 1821

    override val progress = MutableStateFlow(0)
    override val last = MutableStateFlow("")

    /** 0 = فقط WARP ، 1 = WARP + Psiphon */
    @Volatile var mode = 0

    private var proc: Process? = null
    private val ring = java.util.ArrayDeque<String>()
    override fun logText(): String = synchronized(ring) { ring.joinToString("\n") }

    fun port() = if (mode == 1) PORT_PSI else PORT_WARP
    fun isAetherPort(p: Int) = p == PORT_WARP || p == PORT_PSI
    fun available(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libaether.so").exists()

    override fun outbound(): JSONObject = JSONObject().put("protocol", "socks").put(
        "settings", JSONObject().put("servers", JSONArray().put(JSONObject().put("address", "127.0.0.1").put("port", port())))
    )

    private fun portOpen(p: Int) = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", p), 600); true }
    } catch (e: Exception) { false }

    private val ansi = Regex("\u001B\\[[0-9;]*[A-Za-z]")

    @Synchronized
    override fun start(ctx: Context): Boolean {
        stop()
        progress.value = 0
        last.value = ""
        synchronized(ring) { ring.clear() }
        try {
            if (!available(ctx)) { last.value = "libaether.so missing"; return false }
            val lib = ctx.applicationInfo.nativeLibraryDir
            val dir = File(ctx.filesDir, "aether").apply { mkdirs() }
            val args = arrayListOf(
                "$lib/libaether.so", "--masque", "-4", "--turbo", "--fragment", "--quick-reconnect",
                "--bind", "127.0.0.1:$PORT_WARP", "--config", File(dir, "aether.toml").path, "--log-level", "info"
            )
            if (mode == 1) args.addAll(listOf(
                "--psiphon", "--psiphon-bin", "$lib/libpsiphon.so",
                "--psiphon-bind", "127.0.0.1:$PORT_PSI", "--psiphon-dir", File(dir, "psiphon").path
            ))
            val pb = ProcessBuilder(args).directory(dir).redirectErrorStream(true)
            pb.environment()["HOME"] = dir.path
            pb.environment()["TMPDIR"] = ctx.cacheDir.path
            val p = pb.start()
            proc = p
            try { p.outputStream.close() } catch (e: Exception) { }
            progress.value = 8
            Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine { l ->
                        val c = ansi.replace(l, "").trim()
                        if (c.isNotEmpty()) { last.value = c.takeLast(120); synchronized(ring) { ring.add(c.takeLast(300)); while (ring.size > 80) ring.removeFirst() } }
                    }
                } catch (e: Exception) { }
            }.start()
            val want = port()
            val end = System.currentTimeMillis() + 200_000
            while (System.currentTimeMillis() < end) {
                try { p.exitValue(); break } catch (e: IllegalThreadStateException) { }
                if (portOpen(want)) {
                    progress.value = maxOf(progress.value, 60)
                    if (ProxyTester.probe(want, 7000) >= 0) { progress.value = 100; return true }
                } else if (progress.value < 50) progress.value = progress.value + 1
                Thread.sleep(1500)
            }
            stop()
            return false
        } catch (e: Throwable) {
            last.value = (e.message ?: e.javaClass.simpleName).take(120)
            stop()
            return false
        }
    }

    @Synchronized
    override fun stop() {
        try { proc?.destroy() } catch (e: Exception) { }
        proc = null
        progress.value = 0
    }
}
