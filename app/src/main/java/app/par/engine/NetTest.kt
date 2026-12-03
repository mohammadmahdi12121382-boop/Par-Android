package app.par.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/** تست پینگ و سرعت دانلود (۳ اتصال هم‌زمان، حداکثر ۸ ثانیه) با گزارش زنده. */
object NetTest {

    private val PING_URLS = listOf(
        "https://cp.cloudflare.com/generate_204",
        "https://www.gstatic.com/generate_204",
        "https://www.google.com/generate_204"
    )
    private val DOWN_URLS = listOf(
        "https://speed.cloudflare.com/__down?bytes=50000000",
        "https://proof.ovh.net/files/100Mb.dat",
        "https://cachefly.cachefly.net/50mb.test"
    )

    /** [کمترین پینگ، نوسان] به میلی‌ثانیه؛ null = نشد. */
    suspend fun ping(): IntArray? = withContext(Dispatchers.IO) {
        for (u in PING_URLS) {
            try {
                val times = (1..6).map {
                    val c = URL(u).openConnection() as HttpURLConnection
                    c.connectTimeout = 4000
                    c.readTimeout = 4000
                    c.useCaches = false
                    val t0 = System.nanoTime()
                    c.responseCode
                    val ms = ((System.nanoTime() - t0) / 1_000_000).toInt()
                    c.disconnect()
                    ms
                }
                // اولین درخواست هزینه‌ی اتصال داره؛ ازش رد می‌شیم
                val t = times.drop(1)
                val jitter = if (t.size > 1) t.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average().toInt() else 0
                return@withContext intArrayOf(t.min(), jitter)
            } catch (e: Exception) {
                // آدرس بعدی
            }
        }
        null
    }

    private fun pickUrl(): String? {
        for (u in DOWN_URLS) {
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 4000
                val ok = c.responseCode in 200..299
                c.disconnect()
                if (ok) return u
            } catch (e: Exception) {
                // بعدی
            }
        }
        return null
    }

    /** سرعت دانلود (Mbps)؛ onProgress هر ۲۰۰ میلی‌ثانیه سرعت لحظه‌ای رو می‌ده. -1.0 = نشد. */
    suspend fun download(onProgress: (Double) -> Unit): Double = coroutineScope {
        val url = withContext(Dispatchers.IO) { pickUrl() } ?: return@coroutineScope -1.0
        val total = AtomicLong(0)
        val t0 = System.nanoTime()
        val deadline = t0 + 8_000_000_000L

        val workers = (1..3).map {
            async(Dispatchers.IO) {
                val buf = ByteArray(64 * 1024)
                while (System.nanoTime() < deadline && isActive) {
                    try {
                        val c = URL(url).openConnection() as HttpURLConnection
                        c.connectTimeout = 4000
                        c.readTimeout = 4000
                        c.inputStream.use { input ->
                            while (System.nanoTime() < deadline && isActive) {
                                val r = input.read(buf)
                                if (r < 0) break
                                total.addAndGet(r.toLong())
                            }
                        }
                        c.disconnect()
                    } catch (e: Exception) {
                        delay(200)
                    }
                }
            }
        }

        var lastBytes = 0L
        var lastT = t0
        var smooth = 0.0
        var bytesAt1s = -1L
        var peak = 0.0
        val bins = ArrayList<Double>()
        var binT = t0
        var binB = 0L
        while (workers.any { it.isActive }) {
            delay(200)
            val now = System.nanoTime()
            val b = total.get()
            val inst = (b - lastBytes) * 8.0 / ((now - lastT) / 1e9) / 1e6
            smooth = if (smooth == 0.0) inst else smooth * 0.6 + inst * 0.4
            if (smooth > peak) peak = smooth
            lastBytes = b; lastT = now
            if (bytesAt1s < 0 && now - t0 > 1_000_000_000L) bytesAt1s = b
            if (now - binT >= 1_000_000_000L) {
                if (binT > t0) bins.add((b - binB) * 8.0 / ((now - binT) / 1e9) / 1e6)
                binT = now; binB = b
            }
            onProgress(smooth)
        }
        val end = System.nanoTime()
        val bytes = total.get()
        if (bytes <= 0) return@coroutineScope -1.0
        // میانه‌ی سرعت هر ثانیه (انفجارهای کوتاه مودم و بافر رو حساب نمی‌کنه)
        if (bins.size >= 3) return@coroutineScope bins.sorted()[bins.size / 2]
        val sec = (end - t0) / 1e9
        if (bytesAt1s >= 0 && sec > 2.0) (bytes - bytesAt1s) * 8.0 / (sec - 1.0) / 1e6
        else bytes * 8.0 / sec / 1e6
    }
}
