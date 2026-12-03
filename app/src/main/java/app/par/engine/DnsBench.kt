package app.par.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import kotlin.random.Random

data class Provider(val name: String, val ips: List<String>)

/** نتیجه‌ی تست یک DNS. ms: -2 هنوز تست نشده ، -1 جواب نداد */
data class DnsResult(val provider: Provider, val ms: Int, val ok: Int, val poisoned: Int)

/**
 * لیست DNSهای معروف + تست سرعتشون.
 * لیست رو از GitHub مخزن پَر می‌گیره (می‌شه بدون آپدیت برنامه عوضش کرد)؛ اگه نشد، لیست داخلی.
 */
object DnsBench {
    private const val LIST_URL =
        "https://raw.githubusercontent.com/mohammadmahdi12121382-boop/Par-Android/main/dns.json"

    val BUILTIN = listOf(
        Provider("Cloudflare", listOf("1.1.1.1", "1.0.0.1")),
        Provider("Google", listOf("8.8.8.8", "8.8.4.4")),
        Provider("Quad9", listOf("9.9.9.9", "149.112.112.112")),
        Provider("OpenDNS", listOf("208.67.222.222", "208.67.220.220")),
        Provider("AdGuard", listOf("94.140.14.14", "94.140.15.15")),
        Provider("CleanBrowsing", listOf("185.228.168.9", "185.228.169.9")),
        Provider("Control D", listOf("76.76.2.0", "76.76.10.0")),
        Provider("Yandex", listOf("77.88.8.8", "77.88.8.1")),
        Provider("Verisign", listOf("64.6.64.6", "64.6.65.6")),
        Provider("Comodo", listOf("8.26.56.26", "8.20.247.20")),
        Provider("Level3", listOf("4.2.2.4", "4.2.2.2")),
        Provider("Shecan", listOf("178.22.122.100", "185.51.200.2")),
        Provider("Electro", listOf("78.157.42.100", "78.157.42.101")),
        Provider("Begzar", listOf("185.55.226.26", "185.55.225.25")),
        Provider("Pishgaman", listOf("5.202.100.100", "5.202.100.101")),
        Provider("403.online", listOf("10.202.10.202", "10.202.10.102")),
        Provider("Radar", listOf("10.202.10.10", "10.202.10.11"))
    )

    private val DOMAINS = listOf(
        "google.com", "instagram.com", "telegram.org", "digikala.com",
        "aparat.com", "youtube.com", "wikipedia.org", "whatsapp.com"
    )

    /** لیست آنلاین؛ اگه نشد، لیست داخلی. */
    suspend fun loadList(): List<Provider> = withContext(Dispatchers.IO) {
        try {
            val c = URL(LIST_URL).openConnection() as HttpURLConnection
            c.connectTimeout = 5000
            c.readTimeout = 5000
            val arr = JSONArray(c.inputStream.bufferedReader().readText())
            val out = ArrayList<Provider>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ips = o.getJSONArray("ips")
                out.add(Provider(o.getString("name"), (0 until ips.length()).map { ips.getString(it) }))
            }
            if (out.size >= 3) out else BUILTIN
        } catch (e: Exception) {
            BUILTIN
        }
    }

    /** تست همه‌ی DNSها (۵ تا هم‌زمان). onResult بعد از هر کدوم صدا زده می‌شه. */
    suspend fun testAll(list: List<Provider>, onResult: (DnsResult) -> Unit): List<DnsResult> = coroutineScope {
        val sem = Semaphore(5)
        list.map { p ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val r = test(p)
                    onResult(r)
                    r
                }
            }
        }.map { it.await() }
    }

    /** بهترین: سریع‌ترین بین اونایی که سالم جواب دادن و سانسور نشده‌ان. */
    fun best(results: List<DnsResult>): DnsResult? {
        val good = results.filter { it.ms >= 0 && it.ok >= 5 }
        val clean = good.filter { it.poisoned == 0 }
        return (clean.ifEmpty { good }).minByOrNull { it.ms + (DOMAINS.size - it.ok) * 60 + it.poisoned * 80 }
    }

    private fun test(p: Provider): DnsResult {
        val times = ArrayList<Int>()
        var poisoned = 0
        for (d in DOMAINS) {
            val a = ask(p.ips.first(), d) ?: continue
            times.add(a.first)
            if (a.second) poisoned++
        }
        if (times.size < 3) return DnsResult(p, -1, times.size, poisoned)
        times.sort()
        return DnsResult(p, times[times.size / 2], times.size, poisoned)
    }

    /** یک پرسش DNS (UDP). برمی‌گردونه (میلی‌ثانیه، سانسورشده؟) یا null. */
    private fun ask(ip: String, domain: String, timeoutMs: Int = 1500): Pair<Int, Boolean>? {
        return try {
            val id = Random.nextInt(0xFFFF)
            val q = ByteArrayOutputStream()
            q.write(id shr 8); q.write(id and 0xFF)
            q.write(0x01); q.write(0x00)       // RD
            q.write(0); q.write(1)             // QDCOUNT
            repeat(6) { q.write(0) }           // AN/NS/AR = 0
            for (label in domain.split('.')) {
                q.write(label.length); q.write(label.toByteArray())
            }
            q.write(0)
            q.write(0); q.write(1)             // A
            q.write(0); q.write(1)             // IN
            val bytes = q.toByteArray()
            DatagramSocket().use { s ->
                s.soTimeout = timeoutMs
                val t0 = System.nanoTime()
                s.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(ip), 53))
                val buf = ByteArray(1500)
                val r = DatagramPacket(buf, buf.size)
                s.receive(r)
                val ms = ((System.nanoTime() - t0) / 1_000_000).toInt()
                val rid = ((buf[0].toInt() and 0xFF) shl 8) or (buf[1].toInt() and 0xFF)
                val rcode = buf[3].toInt() and 0x0F
                val an = ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF)
                if (rid != id || rcode != 0 || an == 0) return null
                val first = firstA(buf, r.length)
                ms to (first != null && first.startsWith("10.10.34.")) // صفحه‌ی فیلترینگ
            }
        } catch (e: Exception) {
            null
        }
    }

    /** اولین رکورد A توی جواب */
    internal fun firstA(b: ByteArray, len: Int): String? {
        try {
            var i = 12
            while (i < len && b[i].toInt() != 0) i += (b[i].toInt() and 0xFF) + 1
            i += 5 // صفر آخر + QTYPE + QCLASS
            val an = ((b[6].toInt() and 0xFF) shl 8) or (b[7].toInt() and 0xFF)
            repeat(an) {
                // نام (اشاره‌گر یا برچسب‌ها)
                if ((b[i].toInt() and 0xC0) == 0xC0) i += 2 else {
                    while (i < len && b[i].toInt() != 0) i += (b[i].toInt() and 0xFF) + 1
                    i += 1
                }
                val type = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
                val rdlen = ((b[i + 8].toInt() and 0xFF) shl 8) or (b[i + 9].toInt() and 0xFF)
                i += 10
                if (type == 1 && rdlen == 4) {
                    return (0 until 4).joinToString(".") { (b[i + it].toInt() and 0xFF).toString() }
                }
                i += rdlen
            }
        } catch (e: Exception) {
            // جواب غیرعادی
        }
        return null
    }

    /** سرعت DNS فعلی سیستم (میانه‌ی چند پرسش با نام تصادفی، میلی‌ثانیه). -1 = نشد. */
    suspend fun systemLookupMs(): Int = withContext(Dispatchers.IO) {
        val t = ArrayList<Int>()
        for (d in DOMAINS.take(5)) {
            val t0 = System.nanoTime()
            try {
                InetAddress.getByName("p${Random.nextInt(1_000_000)}.$d")
            } catch (e: Exception) {
                // NXDOMAIN هم یعنی DNS جواب داده
            }
            t.add(((System.nanoTime() - t0) / 1_000_000).toInt())
        }
        t.sort()
        if (t.isEmpty()) -1 else t[t.size / 2]
    }

    /** آدرس A یک دامنه از طریق یک DNS مشخص (مثلاً 1.1.1.1)، یا null. */
    fun resolveA(server: String, domain: String, timeoutMs: Int = 1500): String? {
        return try {
            val id = Random.nextInt(0xFFFF)
            val q = ByteArrayOutputStream()
            q.write(id shr 8); q.write(id and 0xFF)
            q.write(0x01); q.write(0x00)
            q.write(0); q.write(1)
            repeat(6) { q.write(0) }
            for (label in domain.split('.')) { q.write(label.length); q.write(label.toByteArray()) }
            q.write(0); q.write(0); q.write(1); q.write(0); q.write(1)
            val bytes = q.toByteArray()
            DatagramSocket().use { sock ->
                sock.soTimeout = timeoutMs
                sock.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(server), 53))
                val buf = ByteArray(1500)
                val r = DatagramPacket(buf, buf.size)
                sock.receive(r)
                val rid = ((buf[0].toInt() and 0xFF) shl 8) or (buf[1].toInt() and 0xFF)
                if (rid != id || (buf[3].toInt() and 0x0F) != 0) return null
                firstA(buf, r.length)
            }
        } catch (e: Exception) {
            null
        }
    }
}
