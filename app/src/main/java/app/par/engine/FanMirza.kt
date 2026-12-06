package app.par.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlin.random.Random

/**
 * «فن میرزا»: با API کلودفلر خود کاربر یک Worker (پروکسی VLESS) روی حساب خودش می‌سازه
 * و بعد بهترین آدرس کلودفلر رو برای اینترنت همون دستگاه پیدا می‌کنه.
 * کلید API فقط برای ساخت استفاده می‌شه و ذخیره نمی‌شه.
 */
object FanMirza {
    private const val API = "https://api.cloudflare.com/client/v4"

    class FanException(msg: String) : Exception(msg)

    data class Deployed(val host: String, val uuid: String, val ed: Boolean = false)

    fun saved(ctx: Context): Deployed? {
        val p = ctx.getSharedPreferences("par", Context.MODE_PRIVATE)
        val h = p.getString("fan_host", null) ?: return null
        val u = p.getString("fan_uuid", null) ?: return null
        return Deployed(h, u, p.getInt("fan_ver", 1) >= 2)
    }

    fun forget(ctx: Context) {
        ctx.getSharedPreferences("par", Context.MODE_PRIVATE).edit().remove("fan_host").remove("fan_uuid").remove("fan_name").apply()
    }

    internal fun call(
        method: String, path: String, email: String, key: String,
        body: ByteArray? = null, contentType: String = "application/json"
    ): JSONObject {
        val c = URL(API + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 30000
        if (email.isBlank()) c.setRequestProperty("Authorization", "Bearer " + key.trim())
        else {
            c.setRequestProperty("X-Auth-Email", email.trim())
            c.setRequestProperty("X-Auth-Key", key.trim())
        }
        c.setRequestProperty("Accept", "application/json")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", contentType)
            c.outputStream.use { it.write(body) }
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        val j = try { JSONObject(text) } catch (e: Exception) { JSONObject().put("success", false) }
        if (!j.optBoolean("success", code in 200..299)) {
            val errs = j.optJSONArray("errors")
            val msg = if (errs != null && errs.length() > 0) errs.getJSONObject(0).optString("message") else "HTTP $code"
            throw FanException(msg.ifBlank { "HTTP $code" })
        }
        return j
    }

    private fun worker(uuid: String, ctx: Context): String =
        ctx.assets.open("fan_worker.js").bufferedReader().readText().replace("__UUID__", uuid)

    /** مرحله‌ها: 1 حساب ، 2 زیردامنه ، 3 آپلود ، 4 فعال‌سازی */
    suspend fun deploy(ctx: Context, email: String, key: String, step: (Int) -> Unit): Deployed =
        withContext(Dispatchers.IO) {
            val prefs = ctx.getSharedPreferences("par", Context.MODE_PRIVATE)
            step(1)
            val accs = call("GET", "/accounts", email, key).optJSONArray("result")
            if (accs == null || accs.length() == 0) throw FanException("no account")
            val acc = accs.getJSONObject(0).getString("id")

            step(2)
            var sub: String? = try {
                call("GET", "/accounts/$acc/workers/subdomain", email, key).optJSONObject("result")?.optString("subdomain")?.ifBlank { null }
            } catch (e: FanException) { null }
            if (sub == null) {
                var last: Exception? = null
                for (i in 0 until 4) {
                    val name = "mirza" + Random.nextInt(10000, 99999)
                    try {
                        call("PUT", "/accounts/$acc/workers/subdomain", email, key, JSONObject().put("subdomain", name).toString().toByteArray())
                        sub = name; break
                    } catch (e: Exception) { last = e }
                }
                if (sub == null) throw FanException(last?.message ?: "subdomain")
            }

            step(3)
            val uuid = prefs.getString("fan_uuid", null) ?: UUID.randomUUID().toString()
            val script = prefs.getString("fan_name", null) ?: ("mirza-" + Random.nextInt(100000, 999999))
            val b = "----mirza" + Random.nextInt(100000, 999999)
            val out = ByteArrayOutputStream()
            fun part(s: String) = out.write(s.toByteArray())
            part("--$b\r\nContent-Disposition: form-data; name=\"metadata\"\r\nContent-Type: application/json\r\n\r\n")
            part("""{"main_module":"worker.js","compatibility_date":"2024-09-23"}""")
            part("\r\n--$b\r\nContent-Disposition: form-data; name=\"worker.js\"; filename=\"worker.js\"\r\nContent-Type: application/javascript+module\r\n\r\n")
            part(worker(uuid, ctx))
            part("\r\n--$b--\r\n")
            call("PUT", "/accounts/$acc/workers/scripts/$script", email, key, out.toByteArray(), "multipart/form-data; boundary=$b")

            step(4)
            call("POST", "/accounts/$acc/workers/scripts/$script/subdomain", email, key, """{"enabled":true}""".toByteArray())

            val host = "$script.$sub.workers.dev"
            prefs.edit().putString("fan_host", host).putString("fan_uuid", uuid).putString("fan_name", script).putInt("fan_ver", 2).apply()
            Deployed(host, uuid, true)
        }

    private val RANGES = listOf(
        "104.16", "104.17", "104.18", "104.19", "104.20", "104.21", "104.22", "104.24", "104.25", "104.26", "104.27",
        "172.64", "172.65", "172.66", "172.67", "162.159", "188.114.96", "188.114.97", "188.114.98", "188.114.99",
        "141.101", "108.162", "198.41", "173.245", "190.93", "103.21", "103.22", "103.31"
    )

    private fun randomIp(): String {
        val p = RANGES.random().split('.')
        val parts = ArrayList(p)
        while (parts.size < 4) parts.add(Random.nextInt(1, 255).toString())
        return parts.joinToString(".")
    }

    private fun link(addr: String, d: Deployed, name: String): String {
        val h = d.host
        // مثل کانفیگ‌های BPB: اثر انگشت کروم، ALPN مرورگر و (برای ورکر جدید) early-data با مسیر ثابتِ مخصوص
        val path = if (d.ed) "%2F" + d.uuid.replace("-", "").take(16) + "%3Fed%3D2560" else "%2F"
        return "vless://${d.uuid}@$addr:443?encryption=none&security=tls&sni=$h&fp=chrome&alpn=http%2F1.1&type=ws&host=$h&path=$path#" +
            URLEncoder.encode(name, "UTF-8").replace("+", "%20")
    }

    /** خود دامنه + چند آدرس تصادفی کلودفلر؛ تست می‌کنیم کدوم روی این اینترنت بهتره. */
    fun candidates(d: Deployed, ipCount: Int = 30): List<ProxyNode> {
        val list = ArrayList<ProxyNode>()
        ProxyParser.parse(link(d.host, d, "فن میرزا"))?.let { list.add(it) }
        val seen = HashSet<String>()
        while (list.size < ipCount + 1) {
            val ip = randomIp()
            if (!seen.add(ip)) continue
            ProxyParser.parse(link(ip, d, "فن میرزا · $ip"))?.let { list.add(it) }
        }
        return list
    }

    /** «IP ثابت»: خود دامنه + آدرس‌هایی که قبلاً روی این گوشی جواب داده‌ان (با هر جستجو آدرس عوض نمی‌شه) */
    fun stableCandidates(d: Deployed): List<ProxyNode> {
        val ctxless = ArrayList<ProxyNode>()
        ProxyParser.parse(link(d.host, d, "فن میرزا"))?.let { ctxless.add(it) }
        return ctxless
    }

    fun stableCandidates(ctx: Context, d: Deployed): List<ProxyNode> {
        val list = ArrayList<ProxyNode>()
        val seen = HashSet<String>()
        // آدرس‌هایی که قبلاً روی این گوشی جواب داده‌ان، اول
        for (c in Carrier.values()) {
            for (r in ProxyStore.load(ctx, c, "fan")) {
                val h = r.node.host
                if (r.ms >= 0 && h != d.host && HostResolver.isIp(h) && seen.add(h)) {
                    ProxyParser.parse(link(h, d, "فن میرزا · $h"))?.let { list.add(it) }
                }
            }
        }
        // هنوز آدرس سالم کافی نداریم (مثلاً بار اول): همین حالا اسکن می‌کنیم؛ برنده‌ها ذخیره می‌شن و دفعه‌ی بعد ثابت می‌مونن
        var guard = 0
        while (list.size < 30 && guard++ < 400) {
            val ip = randomIp()
            if (!seen.add(ip)) continue
            ProxyParser.parse(link(ip, d, "فن میرزا · $ip"))?.let { list.add(it) }
        }
        stableCandidates(d).forEach { list.add(it) }
        return list
    }
}
