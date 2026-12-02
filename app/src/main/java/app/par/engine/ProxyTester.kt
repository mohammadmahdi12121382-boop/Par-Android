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
data class ProxyResult(val node: ProxyNode, val ms: Int)

/** تست اینکه هر کانفیگ چقدر سریع یوتیوب رو روی همین اینترنت باز می‌کنه. */
object ProxyTester {
    const val BASE_PORT = 21000
    private const val BATCH = 16

    suspend fun testAll(
        ctx: Context, nodes: List<ProxyNode>, onResult: (ProxyResult) -> Unit
    ): List<ProxyResult> = withContext(Dispatchers.IO) {
        val results = ArrayList<ProxyResult>()
        for (chunk in nodes.chunked(BATCH)) {
            val runner = XrayRunner(ctx, "test")
            val ok = runner.start(XrayConfig.test(chunk, BASE_PORT), BASE_PORT)
            if (!ok) {
                runner.stop()
                chunk.forEach { val r = ProxyResult(it, -1); results.add(r); onResult(r) }
                continue
            }
            try {
                coroutineScope {
                    chunk.mapIndexed { i, n ->
                        async {
                            val r = ProxyResult(n, probe(BASE_PORT + i))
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

    fun best(r: List<ProxyResult>): ProxyResult? = r.filter { it.ms >= 0 }.minByOrNull { it.ms }

    /** زمان کل (میلی‌ثانیه) = باز کردن یوتیوب + دانلود یه تصویر از ytimg. -1 = نشد. */
    fun probe(port: Int): Int {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        return try {
            val t0 = System.nanoTime()
            val c1 = URL("https://www.youtube.com/generate_204").openConnection(proxy) as HttpURLConnection
            c1.connectTimeout = 5000; c1.readTimeout = 5000; c1.useCaches = false
            val code = c1.responseCode
            c1.disconnect()
            if (code != 204 && code != 200) return -1
            val c2 = URL("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg").openConnection(proxy) as HttpURLConnection
            c2.connectTimeout = 5000; c2.readTimeout = 5000; c2.useCaches = false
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
