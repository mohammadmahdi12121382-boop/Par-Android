package app.par.engine

import android.content.Context
import org.json.JSONObject
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import android.util.Base64
import kotlin.random.Random

/** تنظیمات اختیاری روی اتصال‌ها */
object Tweaks {
    fun fragment(ctx: Context) = ctx.getSharedPreferences("par", Context.MODE_PRIVATE).getBoolean("fragment", false)
    fun setFragment(ctx: Context, on: Boolean) = ctx.getSharedPreferences("par", Context.MODE_PRIVATE).edit().putBoolean("fragment", on).apply()
}

/**
 * «وارپ»: یک حساب رایگان WARP کلودفلر روی خود گوشی ساخته می‌شه (کلید روی همین دستگاه می‌مونه)
 * و بعد بهترین آدرس (IP و پورت) برای اینترنتِ همین گوشی پیدا می‌شه. خروجی WireGuard خود Xray.
 */
object Warp {
    class WarpException(msg: String) : Exception(msg)

    data class Account(val priv: String, val peerPub: String, val v4: String, val v6: String, val reserved: String)

    private const val REG = "https://api.cloudflareclient.com/v0a2158/reg"

    private val P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24 = BigInteger.valueOf(121665)

    private fun le(b: ByteArray) = BigInteger(1, b.reversedArray())
    private fun enc(v: BigInteger): ByteArray {
        val be = v.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        val out = ByteArray(32)
        for (i in be.indices) out[i] = be[be.size - 1 - i]
        return out
    }

    private fun clamp(k: ByteArray): ByteArray {
        val c = k.copyOf()
        c[0] = (c[0].toInt() and 248).toByte()
        c[31] = (c[31].toInt() and 127).toByte()
        c[31] = (c[31].toInt() or 64).toByte()
        return c
    }

    /** X25519 (RFC 7748) */
    fun x25519(priv: ByteArray, u: ByteArray): ByteArray {
        val k = le(clamp(priv))
        val ub = u.copyOf(); ub[31] = (ub[31].toInt() and 127).toByte()
        val x1 = le(ub)
        var x2 = BigInteger.ONE; var z2 = BigInteger.ZERO
        var x3 = x1; var z3 = BigInteger.ONE
        var swap = 0
        for (t in 254 downTo 0) {
            val kt = if (k.testBit(t)) 1 else 0
            swap = swap xor kt
            if (swap == 1) { val a = x2; x2 = x3; x3 = a; val b = z2; z2 = z3; z3 = b }
            swap = kt
            val a = x2.add(z2).mod(P); val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P); val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P); val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P); val cb = c.multiply(b).mod(P)
            x3 = da.add(cb).mod(P).let { it.multiply(it).mod(P) }
            z3 = x1.multiply(da.subtract(cb).mod(P).let { it.multiply(it).mod(P) }).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
        }
        if (swap == 1) { val a = x2; x2 = x3; x3 = a; val b = z2; z2 = z3; z3 = b }
        return enc(x2.multiply(z2.modPow(P.subtract(BigInteger.TWO), P)).mod(P))
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    fun saved(ctx: Context): Account? {
        val p = ctx.getSharedPreferences("par", Context.MODE_PRIVATE)
        val priv = p.getString("warp_priv", null) ?: return null
        return Account(priv, p.getString("warp_peer", "") ?: "", p.getString("warp_v4", "") ?: "",
            p.getString("warp_v6", "") ?: "", p.getString("warp_res", "") ?: "")
    }

    fun forget(ctx: Context) {
        ctx.getSharedPreferences("par", Context.MODE_PRIVATE).edit()
            .remove("warp_priv").remove("warp_peer").remove("warp_v4").remove("warp_v6").remove("warp_res").apply()
    }

    /** حساب ذخیره‌شده، وگرنه یکی تازه می‌سازه. (روی ترد IO صدا بزن) */
    fun account(ctx: Context): Account = saved(ctx) ?: register(ctx)

    private fun register(ctx: Context): Account {
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val priv = clamp(raw)
        val base = ByteArray(32).also { it[0] = 9 }
        val pub = x25519(priv, base)
        val body = JSONObject()
            .put("key", b64(pub)).put("install_id", "").put("fcm_token", "")
            .put("tos", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date()))
            .put("model", "PC").put("serial_number", "").put("locale", "en_US")
        val c = URL(REG).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "okhttp/3.12.1")
        c.setRequestProperty("CF-Client-Version", "a-6.3-1922")
        c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        c.doOutput = true
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) throw WarpException("HTTP $code")
        val j = JSONObject(text)
        val cfg = j.getJSONObject("config")
        val peerPub = cfg.getJSONArray("peers").getJSONObject(0).getString("public_key")
        val addr = cfg.getJSONObject("interface").getJSONObject("addresses")
        val res = try {
            Base64.decode(cfg.optString("client_id"), Base64.DEFAULT).joinToString(",") { (it.toInt() and 255).toString() }
        } catch (e: Exception) { "" }
        val acc = Account(b64(priv), peerPub, addr.optString("v4"), addr.optString("v6"), res)
        ctx.getSharedPreferences("par", Context.MODE_PRIVATE).edit()
            .putString("warp_priv", acc.priv).putString("warp_peer", acc.peerPub)
            .putString("warp_v4", acc.v4).putString("warp_v6", acc.v6).putString("warp_res", acc.reserved).apply()
        return acc
    }

    private val PREFIX = listOf("162.159.192.", "162.159.193.", "162.159.195.", "188.114.96.", "188.114.97.", "188.114.98.", "188.114.99.")
    private val PORTS = listOf(2408, 500, 4500, 854, 859, 864, 878, 880, 890, 891, 894, 903, 908, 928, 934, 939, 942, 943, 945, 946, 955, 968, 987, 988, 1002, 1010, 1014, 1018, 1070, 1074, 1180, 1387, 1701, 1843, 2371, 2506, 3138, 3476, 3581, 3854, 4177, 4198, 4233, 5279, 5956, 7103, 7152, 7156, 7281, 7559, 8319, 8742, 8854, 8886)

    private fun link(a: Account, ip: String, port: Int): String =
        "warp://" + URLEncoder.encode(a.priv, "UTF-8") + "@$ip:$port?pub=" + URLEncoder.encode(a.peerPub, "UTF-8") +
            "&a4=" + URLEncoder.encode(a.v4, "UTF-8") + "&a6=" + URLEncoder.encode(a.v6, "UTF-8") +
            "&res=" + a.reserved + "#" + URLEncoder.encode("وارپ · $ip:$port", "UTF-8").replace("+", "%20")

    /** آدرس‌های تصادفی WARP؛ تست می‌کنیم کدوم روی این اینترنت جواب می‌ده. */
    fun candidates(a: Account, count: Int = 24): List<ProxyNode> {
        val seen = HashSet<String>()
        val out = ArrayList<ProxyNode>()
        var guard = 0
        while (out.size < count && guard++ < count * 10) {
            val ip = PREFIX.random() + Random.nextInt(1, 255)
            val port = if (Random.nextInt(3) == 0) 2408 else PORTS.random()
            if (!seen.add("$ip:$port")) continue
            ProxyParser.parse(link(a, ip, port))?.let { out.add(it) }
        }
        return out
    }
}
