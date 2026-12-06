package app.par.engine

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.random.Random

/**
 * ثبت دستگاه‌ها برای برنامه‌ی خانوادگی: هر گوشی با یه شناسه‌ی تصادفی و اسم مدلش (فقط همین دو تا) ثبت می‌شه
 * و صاحب برنامه می‌تونه تأیید یا بلاک کنه. سرور = یه Worker رایگان روی حساب خودِ صاحب برنامه.
 * اگه آدرس سرور تنظیم نشده یا در دسترس نیست، برنامه عادی کار می‌کنه.
 */
object Registry {
    private const val URL_FILE = "https://raw.githubusercontent.com/mohammadmahdi12121382-boop/Par-Android/main/registry.txt"

    /** "" = بدون محدودیت ، ok ، pending ، blocked */
    val status = MutableStateFlow("")
    private var lastCheck = 0L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("par", Context.MODE_PRIVATE)

    fun init(ctx: Context) { status.value = prefs(ctx).getString("reg_status", "") ?: "" }

    fun deviceId(ctx: Context): String {
        val p = prefs(ctx)
        return p.getString("reg_id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("reg_id", it).apply() }
    }

    fun model(): String = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).take(80)

    private fun http(method: String, url: String, body: String? = null): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10000; c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "Mirza")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        if (c.responseCode !in 200..299) null else c.inputStream.bufferedReader().readText()
    } catch (e: Exception) { null }

    /** آدرس سرور: اول چیزی که صاحب برنامه همین‌جا ساخته، وگرنه فایل registry.txt مخزن */
    fun serverUrl(ctx: Context): String? {
        val p = prefs(ctx)
        p.getString("dev_url", null)?.let { return it }
        val t = (http("GET", URL_FILE) ?: http("GET", "https://cdn.jsdelivr.net/gh/mohammadmahdi12121382-boop/Par-Android@main/registry.txt"))
            ?.trim()?.lineSequence()?.firstOrNull()?.trim()
        if (t != null && t.startsWith("https://")) { p.edit().putString("reg_url", t).apply(); return t }
        return p.getString("reg_url", null)
    }

    suspend fun check(ctx: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && System.currentTimeMillis() - lastCheck < 60_000) return@withContext
        lastCheck = System.currentTimeMillis()
        val url = serverUrl(ctx) ?: return@withContext
        val pw = prefs(ctx).getString("dev_pw", null)
        val body = JSONObject().put("id", deviceId(ctx)).put("model", model()).toString()
        val r = http("POST", url.trimEnd('/') + "/r" + (if (pw != null) "?t=" + java.net.URLEncoder.encode(pw, "UTF-8") else ""), body) ?: return@withContext
        val s = try { JSONObject(r).optString("status") } catch (e: Exception) { "" }
        if (s.isNotEmpty()) {
            prefs(ctx).edit().putString("reg_status", s).apply()
            status.value = s
        }
    }

    data class Dev(val id: String, val model: String, val seen: Long, val status: String)

    /** null = رمز اشتباه یا سرور در دسترس نیست */
    suspend fun list(ctx: Context, pw: String): List<Dev>? = withContext(Dispatchers.IO) {
        val url = serverUrl(ctx) ?: return@withContext null
        val r = http("GET", url.trimEnd('/') + "/list?t=" + java.net.URLEncoder.encode(pw, "UTF-8")) ?: return@withContext null
        try {
            val a: JSONArray = JSONObject(r).getJSONArray("devices")
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Dev(o.getString("id"), o.optString("model"), o.optLong("seen"), o.optString("status"))
            }
        } catch (e: Exception) { null }
    }

    suspend fun set(ctx: Context, pw: String, id: String, st: String): Boolean = withContext(Dispatchers.IO) {
        val url = serverUrl(ctx) ?: return@withContext false
        http("POST", url.trimEnd('/') + "/set?t=" + java.net.URLEncoder.encode(pw, "UTF-8"),
            JSONObject().put("id", id).put("status", st).toString()) != null
    }

    /** ساخت سرور روی حساب کلودفلر صاحب برنامه (رایگان): Worker + KV. کلید ذخیره نمی‌شه. */
    suspend fun deploy(ctx: Context, email: String, key: String, password: String): String = withContext(Dispatchers.IO) {
        val call = FanMirza::call
        val accs = call("GET", "/accounts", email, key, null, "application/json").optJSONArray("result")
        if (accs == null || accs.length() == 0) throw FanMirza.FanException("no account")
        val acc = accs.getJSONObject(0).getString("id")
        var sub: String? = try {
            call("GET", "/accounts/$acc/workers/subdomain", email, key, null, "application/json").optJSONObject("result")?.optString("subdomain")?.ifBlank { null }
        } catch (e: FanMirza.FanException) { null }
        if (sub == null) {
            var last: Exception? = null
            for (i in 0 until 4) {
                val name = "mirza" + Random.nextInt(10000, 99999)
                try {
                    call("PUT", "/accounts/$acc/workers/subdomain", email, key, JSONObject().put("subdomain", name).toString().toByteArray(), "application/json")
                    sub = name; break
                } catch (e: Exception) { last = e }
            }
            if (sub == null) throw FanMirza.FanException(last?.message ?: "subdomain")
        }
        val ns = call("POST", "/accounts/$acc/storage/kv/namespaces", email, key,
            JSONObject().put("title", "mirza-devices-" + Random.nextInt(1000, 9999)).toString().toByteArray(), "application/json")
            .getJSONObject("result").getString("id")
        val script = "mirza-admin-" + Random.nextInt(100000, 999999)
        val b = "----mirza" + Random.nextInt(100000, 999999)
        val out = ByteArrayOutputStream()
        fun part(s: String) = out.write(s.toByteArray())
        val meta = JSONObject().put("main_module", "worker.js").put("compatibility_date", "2024-09-23")
            .put("bindings", JSONArray().put(JSONObject().put("type", "kv_namespace").put("name", "DB").put("namespace_id", ns)))
        part("--$b\r\nContent-Disposition: form-data; name=\"metadata\"\r\nContent-Type: application/json\r\n\r\n")
        part(meta.toString())
        part("\r\n--$b\r\nContent-Disposition: form-data; name=\"worker.js\"; filename=\"worker.js\"\r\nContent-Type: application/javascript+module\r\n\r\n")
        part(ctx.assets.open("admin_worker.js").bufferedReader().readText().replace("__TOKEN__", password.replace("\\", "\\\\").replace("'", "\\'")))
        part("\r\n--$b--\r\n")
        call("PUT", "/accounts/$acc/workers/scripts/$script", email, key, out.toByteArray(), "multipart/form-data; boundary=$b")
        call("POST", "/accounts/$acc/workers/scripts/$script/subdomain", email, key, """{"enabled":true}""".toByteArray(), "application/json")
        val url = "https://$script.$sub.workers.dev"
        prefs(ctx).edit().putString("dev_url", url).putString("dev_pw", password).apply()
        url
    }
}
