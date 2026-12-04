package app.par.engine

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import hev.htproxy.TProxyService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** VPN کامل: ترافیک گوشی → hev-socks5-tunnel → Xray (روی کانفیگ انتخاب‌شده) */
class ParProxyService : VpnService() {

    companion object {
        const val ACTION_START = "par.proxy.start"
        const val ACTION_STOP = "par.proxy.stop"
        const val PORT = 10808

        private val _active = MutableStateFlow<String?>(null)
        val active: StateFlow<String?> = _active
        private val _failed = MutableStateFlow(false)
        val failed: StateFlow<Boolean> = _failed

        fun start(ctx: Context, name: String, outbound: String) {
            ctx.startService(
                Intent(ctx, ParProxyService::class.java).setAction(ACTION_START)
                    .putExtra("name", name).putExtra("out", outbound)
            )
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, ParProxyService::class.java).setAction(ACTION_STOP))
        }
    }

    private var tun: ParcelFileDescriptor? = null
    private var xray: XrayRunner? = null
    private val lock = Any()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val name = intent.getStringExtra("name") ?: "?"
                val out = intent.getStringExtra("out") ?: return START_NOT_STICKY
                Thread { begin(name, out) }.start()
            }
            else -> {
                Thread { shutdown(); stopSelf() }.start()
            }
        }
        return START_NOT_STICKY
    }

    private fun begin(name: String, outJson: String) = synchronized(lock) {
        shutdown()
        _failed.value = false
        try {
            ParVpnService.stop(this) // VPN فقط‌DNS رو ببند؛ همزمان دو تا VPN نمی‌شه
            val outbound = org.json.JSONObject(outJson)
            CrashLog.clear(this)
            CrashLog.mark(this, "xray start")
            val x = XrayRunner(this, "main")
            if (!x.start(XrayConfig.single(outbound, PORT, Tweaks.fragment(this)), PORT)) {
                x.stop(); _failed.value = true; return@synchronized
            }
            xray = x
            CrashLog.clearMark(this)

            val b = Builder()
                .setSession("Mirza")
                .setMtu(1500)
                .addAddress("198.18.0.1", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("8.8.8.8")
            try { b.addDisallowedApplication(packageName) } catch (e: Exception) { }
            val fd = b.establish()
            if (fd == null) { x.stop(); xray = null; _failed.value = true; return@synchronized }
            tun = fd

            val yml = File(filesDir, "tproxy.yml")
            yml.writeText(
                "tunnel:\n  mtu: 1500\n  ipv4: 198.18.0.1\n" +
                "socks5:\n  port: $PORT\n  address: 127.0.0.1\n  udp: 'udp'\n" +
                "misc:\n  log-level: warn\n"
            )
            CrashLog.mark(this, "tunnel start")
            if (!TProxyService.loaded) throw IllegalStateException("tunnel library failed to load")
            if (!TProxyService.TProxyStartService(yml.absolutePath, fd.fd)) throw IllegalStateException("tunnel start returned false")
            _active.value = name
            Thread { try { Thread.sleep(4000) } catch (e: Exception) { }; CrashLog.clearMark(this) }.start()
        } catch (e: Throwable) {
            CrashLog.note(this, e)
            shutdown()
            _failed.value = true
        }
    }

    private fun shutdown() = synchronized(lock) {
        try { TProxyService.TProxyStopService() } catch (e: Throwable) { }
        xray?.stop(); xray = null
        try { tun?.close() } catch (e: Exception) { }
        tun = null
        _active.value = null
    }

    override fun onRevoke() {
        Thread { shutdown(); stopSelf() }.start()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }
}
