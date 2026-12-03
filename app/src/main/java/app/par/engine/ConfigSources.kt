package app.par.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/** دریافت کانفیگ‌های رایگان از منابع عمومی (لیست منابع از مخزن پَر خونده می‌شه). */
object ConfigSources {
    private const val LIST_URL =
        "https://raw.githubusercontent.com/mohammadmahdi12121382-boop/Par-Android/main/sources.json"

    /** (منبع‌های سالم, کل منبع‌ها, کانفیگ خام) برای نمایش وضعیت */
    @Volatile var lastStat = Triple(0, 0, 0)

    private data class Src(val name: String, val urls: List<String>)

    private val BUILTIN = listOf(
        Src("barry-far", listOf(
            "https://raw.githubusercontent.com/barry-far/V2ray-Config/main/All_Configs_Sub.txt",
            "https://cdn.jsdelivr.net/gh/barry-far/V2ray-Config@main/All_Configs_Sub.txt")),
        Src("Epodonios", listOf(
            "https://raw.githubusercontent.com/Epodonios/v2ray-configs/main/All_Configs_Sub.txt",
            "https://cdn.jsdelivr.net/gh/Epodonios/v2ray-configs@main/All_Configs_Sub.txt")),
        Src("barry-far vless", listOf(
            "https://raw.githubusercontent.com/barry-far/V2ray-Config/main/Splitted-By-Protocol/vless.txt",
            "https://cdn.jsdelivr.net/gh/barry-far/V2ray-Config@main/Splitted-By-Protocol/vless.txt"))
    )

    private fun get(url: String, maxBytes: Int = 8_000_000): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        if (c.responseCode !in 200..299) null else {
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { i ->
                val buf = ByteArray(16 * 1024)
                while (out.size() < maxBytes) {
                    val r = i.read(buf)
                    if (r < 0) break
                    out.write(buf, 0, r)
                }
            }
            out.toString("UTF-8")
        }
    } catch (e: Exception) {
        null
    }

    private fun loadSources(): List<Src> = try {
        val arr = JSONArray(get(LIST_URL, 200_000) ?: throw Exception())
        val l = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val u = o.getJSONArray("urls")
            Src(o.getString("name"), (0 until u.length()).map { j -> u.getString(j) })
        }
        l.ifEmpty { BUILTIN }
    } catch (e: Exception) {
        BUILTIN
    }

    /** همه‌ی منابع هم‌زمان؛ هر منبع اولین آدرس سالمش. برمی‌گردونه حداکثر [limit] کانفیگ مخلوط از چند پروتکل. */
    suspend fun fetchCandidates(limit: Int = 48): List<ProxyNode> = withContext(Dispatchers.IO) {
        val srcs = loadSources()
        val all = coroutineScope {
            srcs.map { s ->
                async {
                    var res: List<ProxyNode> = emptyList()
                    val urls = s.urls.flatMap { u ->
                        if (u.startsWith("https://cdn.jsdelivr.net/")) listOf(u, u.replace("//cdn.", "//fastly."), u.replace("//cdn.", "//gcore."))
                        else listOf(u)
                    }
                    for (u in urls) {
                        val t = get(u) ?: continue
                        res = ProxyParser.parseList(t)
                        if (res.isNotEmpty()) break
                    }
                    res
                }
            }.map { it.await() }
        }
        lastStat = Triple(all.count { it.isNotEmpty() }, all.size, all.sumOf { it.size })
        val seen = HashSet<String>()
        val merged = all.flatten().filter { seen.add(it.key) }
        // مخلوط: از هر پروتکل به نوبت (تصادفی تا هر بار فرق کنه)
        val groups = merged.groupBy { it.proto }.values.map { it.shuffled().toMutableList() }
        val out = ArrayList<ProxyNode>()
        while (out.size < limit && groups.any { it.isNotEmpty() }) {
            for (g in groups) if (g.isNotEmpty() && out.size < limit) out.add(g.removeAt(0))
        }
        out
    }
}
