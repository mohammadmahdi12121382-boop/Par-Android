package app.par.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** تست ساده‌ی پینگ و سرعت دانلود. هیچ برنامه‌ای اینترنت رو «تندتر» نمی‌کنه؛ این فقط اندازه می‌گیره. */
object NetTest {

    private val PING_URLS = listOf(
        "https://cp.cloudflare.com/generate_204",
        "https://www.gstatic.com/generate_204"
    )
    private val DOWN_URLS = listOf(
        "https://speed.cloudflare.com/__down?bytes=15000000",
        "https://proof.ovh.net/files/10Mb.dat"
    )

    /** پینگ بر حسب میلی‌ثانیه؛ -1 یعنی نشد. */
    suspend fun ping(): Int = withContext(Dispatchers.IO) {
        for (u in PING_URLS) {
            try {
                val times = (1..3).map {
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
                return@withContext times.min()
            } catch (e: Exception) {
                // آدرس بعدی
            }
        }
        -1
    }

    /** سرعت دانلود بر حسب مگابیت بر ثانیه؛ -1.0 یعنی نشد. */
    suspend fun download(onProgress: (Double) -> Unit): Double = withContext(Dispatchers.IO) {
        for (u in DOWN_URLS) {
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 5000
                c.readTimeout = 8000
                c.useCaches = false
                val buf = ByteArray(32 * 1024)
                var total = 0L
                val t0 = System.nanoTime()
                c.inputStream.use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        total += r
                        val sec = (System.nanoTime() - t0) / 1e9
                        if (sec > 0.3) onProgress(total * 8 / sec / 1e6)
                        if (sec > 7.0) break
                    }
                }
                c.disconnect()
                val sec = (System.nanoTime() - t0) / 1e9
                if (total > 0 && sec > 0) return@withContext total * 8 / sec / 1e6
            } catch (e: Exception) {
                // آدرس بعدی
            }
        }
        -1.0
    }
}
