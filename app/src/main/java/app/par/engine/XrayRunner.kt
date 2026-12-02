package app.par.engine

import android.content.Context
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/** اجرای هسته‌ی Xray (فایل libxray.so داخل برنامه) به‌صورت یه پردازش جدا. */
class XrayRunner(private val ctx: Context, private val tag: String) {
    private var proc: Process? = null

    companion object {
        fun binary(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libxray.so")
        fun tunLib(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libhev-socks5-tunnel.so")
        fun available(ctx: Context) = binary(ctx).exists() && tunLib(ctx).exists()
        fun testerAvailable(ctx: Context) = binary(ctx).exists()
    }

    /** true = شروع شد و روی اولین پورت جواب می‌ده. */
    fun start(json: String, waitPort: Int): Boolean {
        stop()
        return try {
            val cfg = File(ctx.filesDir, "xray-$tag.json")
            cfg.writeText(json)
            val bin = binary(ctx)
            if (!bin.exists()) return false
            val pb = ProcessBuilder(bin.absolutePath, "run", "-c", cfg.absolutePath)
                .directory(ctx.filesDir)
                .redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = ctx.filesDir.absolutePath
            val p = pb.start()
            proc = p
            val log = File(ctx.filesDir, "xray-$tag.log")
            Thread {
                try {
                    p.inputStream.use { i -> log.outputStream().use { o -> i.copyTo(o) } }
                } catch (e: Exception) { }
            }.start()
            val end = System.currentTimeMillis() + 5000
            while (System.currentTimeMillis() < end) {
                if (!alive()) return false
                try {
                    Socket().use { it.connect(InetSocketAddress("127.0.0.1", waitPort), 200) }
                    return true
                } catch (e: Exception) {
                    Thread.sleep(150)
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    fun alive(): Boolean = try { proc?.exitValue(); false } catch (e: IllegalThreadStateException) { proc != null } catch (e: Exception) { false }

    fun stop() {
        val p = proc ?: return
        proc = null
        try { p.destroy() } catch (e: Exception) { }
        try {
            if (!p.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly()
        } catch (e: Exception) { }
    }
}
