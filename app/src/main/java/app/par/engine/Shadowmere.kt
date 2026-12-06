package app.par.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * کانفیگ‌های سایت shadowmere.xyz (شدوساکس‌های تست‌شده). API رسمی مستند نیست؛ چند مسیر رو امتحان می‌کنیم
 * و هم خروجی JSON و هم لیست متنی/base64 رو می‌فهمیم. فیلتر کشور هم از متادیتای سایت هم از تست خروجی انجام می‌شه.
 */
object Shadowmere {
    val COUNTRIES = listOf("DE", "NL", "US", "GB", "FR", "FI", "SE", "CA", "JP", "SG", "TR", "AE", "CH", "PL")
    private const val BASE = "https://shadowmere.xyz"
    private val LINKS = listOf("ss://", "vless://", "vmess://", "trojan://")
    private val CCK = setOf("country", "location", "country_code", "countrycode", "cc", "country_iso")

    @Volatile var lastError = ""

    private fun get(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12000; c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Mirza")
        c.setRequestProperty("Accept", "application/json, text/plain, */*")
        if (c.responseCode !in 200..299) { lastError = "HTTP ${c.responseCode}"; null }
        else c.inputStream.bufferedReader().use { it.readText() }.also { if (it.length > 6_000_000) return null }
    } catch (e: Exception) {
        lastError = (e.message ?: e.javaClass.simpleName).take(60); null
    }

    private fun walk(x: Any?, out: MutableList<Pair<String, String?>>) {
        when (x) {
            is JSONArray -> for (i in 0 until x.length()) walk(x.opt(i), out)
            is JSONObject -> {
                var link: String? = null
                var cc: String? = null
                for (k in x.keys()) {
                    val v = x.opt(k)
                    if (v is String) {
                        if (link == null && LINKS.any { v.startsWith(it) }) link = v
                        else if (k.lowercase() in CCK && v.length == 2) cc = v.uppercase()
                    }
                }
                if (link != null) out.add(link to cc)
                else for (k in x.keys()) walk(x.opt(k), out)
            }
        }
    }

    private fun parseText(t0: String, out: MutableList<Pair<String, String?>>) {
        val t = t0.trim()
        if (t.startsWith("{") || t.startsWith("[")) {
            try { walk(if (t.startsWith("{")) JSONObject(t) else JSONArray(t), out) } catch (e: Exception) { }
        } else {
            ProxyParser.parseList(t).forEach { out.add(it.link to null) }
        }
    }

    /** برمی‌گردونه حداکثر 96 کانفیگ؛ cc خالی = همه‌ی کشورها */
    suspend fun fetch(cc: String): List<ProxyNode> = withContext(Dispatchers.IO) {
        lastError = ""
        val urls = ArrayList<String>()
        if (cc.isNotEmpty()) { urls.add("$BASE/api/proxies/?country=$cc"); urls.add("$BASE/api/sub/?country=$cc") }
        urls.add("$BASE/api/proxies/"); urls.add("$BASE/api/sub/"); urls.add("$BASE/api/b64sub/")
        val raw = ArrayList<Pair<String, String?>>()
        for (u in urls) {
            var next: String? = u
            var pages = 0
            while (next != null && pages++ < 4) {
                val t = get(next) ?: break
                parseText(t, raw)
                next = try { if (t.trimStart().startsWith("{")) JSONObject(t).optString("next").takeIf { it.startsWith("http") } else null } catch (e: Exception) { null }
            }
            if (raw.size >= 150) break
        }
        val seen = HashSet<String>()
        val nodes = raw.filter { cc.isEmpty() || it.second == null || it.second == cc }
            .mapNotNull { ProxyParser.parse(it.first) }.filter { seen.add(it.key) }.shuffled()
        nodes.take(96)
    }
}
