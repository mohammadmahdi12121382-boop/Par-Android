package app.par.engine

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

/**
 * عوض کردن DNS بدون root و بدون کامپیوتر: یک VPN محلی که فقط درخواست‌های DNS رو می‌گیره
 * و به DNS انتخابی می‌فرسته. بقیه‌ی ترافیک اصلاً وارد VPN نمی‌شه (سرعت کم نمی‌شه).
 */
class ParVpnService : VpnService() {

    data class Active(val name: String, val ips: List<String>)

    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    @Volatile
    private var alive = false
    private val pool = Executors.newFixedThreadPool(8)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdown()
                stopSelf()
            }
            ACTION_START -> {
                val name = intent.getStringExtra("name") ?: "DNS"
                val ips = intent.getStringArrayListExtra("ips") ?: arrayListOf()
                if (ips.isNotEmpty()) begin(name, ips)
            }
        }
        return START_NOT_STICKY
    }

    private fun begin(name: String, ips: List<String>) {
        shutdown()
        val fd = try {
            Builder()
                .setSession("Mirza DNS")
                .addAddress(VIRTUAL_CLIENT, 32)
                .addDnsServer(VIRTUAL_DNS)
                .addRoute(VIRTUAL_DNS, 32) // فقط همین آدرس وارد VPN می‌شه
                .setMtu(1500)
                .setBlocking(true)
                .establish()
        } catch (e: Exception) {
            null
        } ?: return
        tun = fd
        alive = true
        active.value = Active(name, ips)
        reader = Thread { loop(fd, ips) }.also { it.isDaemon = true; it.start() }
    }

    private fun shutdown() {
        alive = false
        try { tun?.close() } catch (_: IOException) {}
        tun = null
        reader = null
        active.value = null
    }

    override fun onRevoke() {
        shutdown()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun loop(fd: ParcelFileDescriptor, ips: List<String>) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        while (alive) {
            val n = try { input.read(buf) } catch (e: IOException) { break }
            if (n <= 0) continue
            val pkt = buf.copyOf(n)
            try {
                pool.execute { handle(pkt, ips, output) }
            } catch (e: Exception) {
                break
            }
        }
    }

    private fun handle(p: ByteArray, ips: List<String>, out: FileOutputStream) {
        if (p.size < 28 || (p[0].toInt() ushr 4) != 4) return
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (p[9].toInt() != 17 || p.size < ihl + 8) return // فقط UDP
        val srcPort = u16(p, ihl)
        val dstPort = u16(p, ihl + 2)
        if (dstPort != 53) return
        val udpLen = u16(p, ihl + 4)
        val end = minOf(p.size, ihl + udpLen)
        if (end <= ihl + 8) return
        val query = p.copyOfRange(ihl + 8, end)
        val reply = forward(query, ips) ?: return
        val resp = buildResponse(p, ihl, srcPort, reply)
        synchronized(out) {
            try { out.write(resp) } catch (_: IOException) {}
        }
    }

    private fun forward(query: ByteArray, ips: List<String>): ByteArray? {
        for (ip in ips) {
            try {
                DatagramSocket().use { s ->
                    protect(s) // این سوکت از VPN رد نشه، مستقیم بره
                    s.soTimeout = 2500
                    s.send(DatagramPacket(query, query.size, InetAddress.getByName(ip), 53))
                    val buf = ByteArray(4096)
                    val r = DatagramPacket(buf, buf.size)
                    s.receive(r)
                    return buf.copyOf(r.length)
                }
            } catch (e: Exception) {
                // DNS بعدی
            }
        }
        return null
    }

    private fun buildResponse(req: ByteArray, ihl: Int, srcPort: Int, dns: ByteArray): ByteArray {
        val total = 20 + 8 + dns.size
        val r = ByteArray(total)
        r[0] = 0x45
        r[2] = (total shr 8).toByte(); r[3] = total.toByte()
        r[6] = 0x40 // Don't Fragment
        r[8] = 64
        r[9] = 17
        System.arraycopy(req, 16, r, 12, 4) // مبدأ = مقصد قبلی
        System.arraycopy(req, 12, r, 16, 4) // مقصد = مبدأ قبلی
        var sum = 0
        var i = 0
        while (i < 20) {
            sum += ((r[i].toInt() and 0xFF) shl 8) or (r[i + 1].toInt() and 0xFF)
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        val ck = sum.inv() and 0xFFFF
        r[10] = (ck shr 8).toByte(); r[11] = ck.toByte()
        // UDP
        r[20] = 0; r[21] = 53
        r[22] = (srcPort shr 8).toByte(); r[23] = srcPort.toByte()
        val ul = 8 + dns.size
        r[24] = (ul shr 8).toByte(); r[25] = ul.toByte()
        System.arraycopy(dns, 0, r, 28, dns.size)
        return r
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    companion object {
        private const val VIRTUAL_CLIENT = "10.77.0.2"
        private const val VIRTUAL_DNS = "10.77.0.1"
        private const val ACTION_START = "app.par.DNS_START"
        private const val ACTION_STOP = "app.par.DNS_STOP"

        /** null = خاموش */
        val active = MutableStateFlow<Active?>(null)

        fun start(ctx: Context, name: String, ips: List<String>) {
            ctx.startService(
                Intent(ctx, ParVpnService::class.java)
                    .setAction(ACTION_START)
                    .putExtra("name", name)
                    .putStringArrayListExtra("ips", ArrayList(ips))
            )
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, ParVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}
