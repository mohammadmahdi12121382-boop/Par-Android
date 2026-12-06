package app.par.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

/** ms: -2 هنوز تست نشده ، -1 نشد */
data class ProxyResult(val node: ProxyNode, val ms: Int, val mbps: Double = -1.0, val cc: String = "", val fav: Boolean = false) {
    /** پرچم کشور خروجی (ایموجی) */
    val flag: String get() = if (cc.length == 2) String(Character.toChars(0x1F1E6 + (cc[0].uppercaseChar() - 'A'))) + String(Character.toChars(0x1F1E6 + (cc[1].uppercaseChar() - 'A'))) else ""
}

/** تست اینکه هر کانفیگ چقدر سریع یوتیوب رو روی همین اینترنت باز می‌کنه. */
object ProxyTester {
    const val BASE_PORT = 21000

    suspend fun testAll(
        ctx: Context, nodes: List<ProxyNode>, batch: Int = 24, timeoutMs: Int = 5000, onResult: (ProxyResult) -> Unit
    ): List<ProxyResult> = withContext(Dispatchers.IO) {
        val results = ArrayList<ProxyResult>()
        for (chunk in nodes.chunked(batch)) {
            val runner = XrayRunner(ctx, "test")
            // آدرس سرورها رو خودمون از DNS عمومی می‌گیریم (مودم ممکنه DNS رو خراب کرده باشه)
            val resolved = coroutineScope { chunk.map { n -> async { n.resolved() } }.awaitAll() }
            val ok = runner.start(XrayConfig.test(resolved, BASE_PORT, Tweaks.fragment(ctx)), BASE_PORT)
            if (!ok) {
                runner.stop()
                chunk.forEach { val r = ProxyResult(it, -1); results.add(r); onResult(r) }
                continue
            }
            try {
                coroutineScope {
                    chunk.mapIndexed { i, n ->
                        async {
                            val ms = probe(BASE_PORT + i, timeoutMs)
                            val r = ProxyResult(n, ms, -1.0, if (ms >= 0) country(BASE_PORT + i) else "")
                            synchronized(results) { results.add(r) }
                            onResult(r)
                        }
                    }.awaitAll()
                }
            } finally {
                runner.stop()
            }
        }
        results
    }

    /** کشور واقعی خروجی (از دید یک سایت بیرونی)؛ خالی = نشد.
     *  ورکر کلودفلر نمی‌تونه به سایت‌های پشت کلودفلر وصل بشه، پس چند منبع از شبکه‌های مختلف امتحان می‌کنیم. */
    fun country(port: Int): String {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        val urls = listOf(
            "http://ip-api.com/line/?fields=countryCode",
            "https://ipinfo.io/country",
            "https://api.country.is/",
            "https://ipwho.is/",
            "https://ifconfig.co/country-iso"
        )
        for (u in urls) {
            try {
                val c = URL(u).openConnection(proxy) as HttpURLConnection
                c.connectTimeout = 3000; c.readTimeout = 3000; c.useCaches = false
                c.setRequestProperty("User-Agent", "curl/8.0")
                val t = c.inputStream.bufferedReader().readText().trim()
                c.disconnect()
                val v = if (t.startsWith("{")) {
                    val j = org.json.JSONObject(t)
                    j.optString("country").ifEmpty { j.optString("country_code") }
                } else t
                if (v.length == 2 && v.all { it.isLetter() }) return v.uppercase()
            } catch (e: Exception) { }
        }
        return ""
    }

    fun best(r: List<ProxyResult>): ProxyResult? = ProxyStore.sorted(r).firstOrNull { it.ms >= 0 }

    /** مرحله‌ی دوم: سرعت دانلود واقعی (Mbps) برای چند کانفیگ برتر؛ یکی‌یکی تا پهنای باند بینشون تقسیم نشه. */
    suspend fun speedTop(ctx: Context, top: List<ProxyResult>, onResult: (ProxyResult) -> Unit): List<ProxyResult> =
        withContext(Dispatchers.IO) {
            val out = ArrayList<ProxyResult>()
            if (top.isEmpty()) return@withContext out
            val runner = XrayRunner(ctx, "speed")
            val resolved = coroutineScope { top.map { r -> async { r.node.resolved() } }.awaitAll() }
            if (!runner.start(XrayConfig.test(resolved, BASE_PORT + 100, Tweaks.fragment(ctx)), BASE_PORT + 100)) {
                runner.stop()
                return@withContext top
            }
            try {
                top.forEachIndexed { i, r ->
                    val res = r.copy(mbps = throughput(BASE_PORT + 100 + i))
                    out.add(res); onResult(res)
                }
            } finally { runner.stop() }
            out
        }

    private val SPEED_URLS = listOf(
        "https://speed.cloudflare.com/__down?bytes=25000000",
        "https://proof.ovh.net/files/10Mb.dat"
    )

    /** سرعت دانلود از طریق پراکسی (Mbps)، ۴ ثانیه. */
    fun throughput(port: Int): Double {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        for (u in SPEED_URLS) {
            try {
                val c = URL(u).openConnection(proxy) as HttpURLConnection
                c.connectTimeout = 5000; c.readTimeout = 4000; c.useCaches = false
                var total = 0L
                var t0 = 0L
                c.inputStream.use { i ->
                    val buf = ByteArray(32 * 1024)
                    val end = System.nanoTime() + 4_500_000_000L
                    while (System.nanoTime() < end) {
                        val r = i.read(buf)
                        if (r < 0) break
                        if (t0 == 0L) t0 = System.nanoTime() // از اولین بایت
                        else total += r
                    }
                }
                c.disconnect()
                if (t0 != 0L && total > 20_000) {
                    return total * 8.0 / ((System.nanoTime() - t0) / 1e9) / 1e6
                }
            } catch (e: Exception) { }
        }
        return 0.0
    }

    /** زمان کل (میلی‌ثانیه) = باز کردن یوتیوب + دانلود یه تصویر از ytimg. -1 = نشد. */
    fun probe(port: Int, timeoutMs: Int = 5000): Int {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        return try {
            val t0 = System.nanoTime()
            val c1 = URL("https://www.youtube.com/generate_204").openConnection(proxy) as HttpURLConnection
            c1.connectTimeout = timeoutMs; c1.readTimeout = timeoutMs; c1.useCaches = false
            val code = c1.responseCode
            c1.disconnect()
            if (code != 204 && code != 200) return -1
            val c2 = URL("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg").openConnection(proxy) as HttpURLConnection
            c2.connectTimeout = timeoutMs; c2.readTimeout = timeoutMs; c2.useCaches = false
            var n = 0
            c2.inputStream.use { i ->
                val buf = ByteArray(8192)
                while (true) { val r = i.read(buf); if (r < 0) break; n += r }
            }
            c2.disconnect()
            if (n < 4000) -1 else ((System.nanoTime() - t0) / 1_000_000).toInt()
        } catch (e: Exception) {
            -1
        }
    }
}
