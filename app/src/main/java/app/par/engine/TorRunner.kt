package app.par.engine

import IPtProxy.Controller
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * «تور» با پل Snowflake: خود IPtProxy پل رو بالا میاره و tor (libtor.so) رو به‌صورت یه پردازش جدا اجرا می‌کنیم.
 * خروجی یه SOCKS محلیه که به Xray وصل می‌شه.
 */
interface Tunnel {
    val progress: MutableStateFlow<Int>
    val last: MutableStateFlow<String>
    fun start(ctx: Context): Boolean
    fun stop()
    fun outbound(): JSONObject
    fun logText(): String = last.value
}

object TorRunner : Tunnel {
    const val SOCKS = 19050
    override val progress = MutableStateFlow(0)
    override val last = MutableStateFlow("")

    private var proc: Process? = null
    private var ctl: Controller? = null
    @Volatile private var failedLine = ""

    override fun outbound(): JSONObject = JSONObject().put("protocol", "socks").put(
        "settings", JSONObject().put("servers", JSONArray().put(JSONObject().put("address", "127.0.0.1").put("port", SOCKS)))
    )

    private fun bin(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libtor.so")

    /** true = تور کامل (۱۰۰٪) بالا اومد. روی ترد IO صدا بزن؛ تا ۱۵۰ ثانیه صبر می‌کنه. */
    @Synchronized
    override fun start(ctx: Context): Boolean {
        stop()
        progress.value = 0
        last.value = ""
        failedLine = ""
        try {
            if (!bin(ctx).exists()) { last.value = "libtor.so missing"; return false }
            val ptDir = File(ctx.filesDir, "pt").apply { mkdirs() }
            val c = Controller(ptDir.path, false, false, "INFO", object : IPtProxy.OnTransportEvents {
                override fun connected(p0: String?) {}
                override fun error(p0: String?, p1: Exception?) { failedLine = "$p0: ${p1?.message}" }
                override fun stopped(p0: String?, p1: Exception?) {}
            })
            ctl = c
            if (c.snowflakeIceServers.isNullOrBlank()) {
                c.snowflakeIceServers = "stun:stun.l.google.com:19302,stun:stun.antisip.com:3478,stun:stun.epygi.com:3478,stun:stun.uls.co.za:3478,stun:stun.voipgate.com:3478,stun:stun.mixvoip.com:3478,stun:stun.nextcloud.com:3478,stun:stun.bethesda.net:3478"
            }
            if (c.snowflakeBrokerUrl.isNullOrBlank()) c.snowflakeBrokerUrl = "https://1098762253.rsc.cdn77.org/"
            if (c.snowflakeFrontDomains.isNullOrBlank()) c.snowflakeFrontDomains = "app.datapacket.com,www.datapacket.com"
            c.start("snowflake", "")
            val pt = c.port("snowflake")

            val dir = File(ctx.filesDir, "tor").apply { mkdirs() }
            val rc = File(dir, "torrc")
            rc.writeText(
                "DataDirectory ${dir.absolutePath}/data\n" +
                    "SocksPort 127.0.0.1:$SOCKS\n" +
                    "UseBridges 1\n" +
                    "ClientTransportPlugin snowflake socks5 127.0.0.1:$pt\n" +
                    "Bridge snowflake 192.0.2.3:80 2B280B23E1107BB62ABFC40DDCC8824814F80A72\n" +
                    "Bridge snowflake 192.0.2.4:80 8838024498816A039FCBBAB14E6F40A0843051FA\n" +
                    "AvoidDiskWrites 1\nLog notice stdout\n"
            )
            val p = ProcessBuilder(bin(ctx).absolutePath, "-f", rc.absolutePath)
                .directory(dir).redirectErrorStream(true).start()
            proc = p
            Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine { l ->
                        last.value = l.substringAfter("] ", l).take(120)
                        Regex("Bootstrapped (\\d+)%").find(l)?.let { progress.value = it.groupValues[1].toInt() }
                    }
                } catch (e: Exception) { }
            }.start()
            val end = System.currentTimeMillis() + 150_000
            while (System.currentTimeMillis() < end) {
                if (progress.value >= 100) return true
                try { p.exitValue(); break } catch (e: IllegalThreadStateException) { }
                Thread.sleep(400)
            }
            if (failedLine.isNotEmpty()) last.value = failedLine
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
        try { ctl?.stop("snowflake") } catch (e: Throwable) { }
        ctl = null
        progress.value = 0
    }
}
