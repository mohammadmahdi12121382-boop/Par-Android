package app.par.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** اپراتور/نوع اینترنت: کانفیگ‌ها برای هر کدوم جدا ذخیره و رتبه‌بندی می‌شن. */
enum class Carrier(val id: String, val fa: String, val en: String) {
    IRANCELL("irancell", "ایرانسل", "Irancell"),
    MCI("mci", "همراه اول", "MCI"),
    TCI("tci", "مخابرات / وای‌فای", "TCI / Wi-Fi"),
    OTHER("other", "دیگر", "Other");

    companion object {
        fun byId(id: String?) = values().firstOrNull { it.id == id }

        /** حدس خودکار: وای‌فای = مخابرات/ثابت؛ وگرنه از روی سیم‌کارت (MCC-MNC) */
        fun detect(ctx: Context): Carrier {
            try {
                val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return TCI
                val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                val op = tm.networkOperator.ifEmpty { tm.simOperator }
                return when (op) {
                    "43235", "43232" -> IRANCELL
                    "43211", "43214" -> MCI
                    else -> OTHER
                }
            } catch (e: Exception) {
                return OTHER
            }
        }
    }
}

/** کانفیگ‌های تست‌شده‌ی هر اپراتور روی حافظه می‌مونن تا هر بار لازم نباشه دوباره پیدا بشن. */
object ProxyStore {
    private const val KEEP = 30

    private fun file(ctx: Context, c: Carrier, tag: String = "") =
        File(ctx.filesDir, "saved_" + (if (tag.isEmpty()) "" else tag + "_") + c.id + ".json")

    fun load(ctx: Context, c: Carrier, tag: String = ""): List<ProxyResult> = try {
        val arr = JSONArray(file(ctx, c, tag).readText())
        (0 until arr.length()).mapNotNull {
            val o = arr.getJSONObject(it)
            val n = ProxyParser.parse(o.getString("link")) ?: return@mapNotNull null
            ProxyResult(n, o.optInt("ms", -1), o.optDouble("mbps", -1.0), o.optString("cc", ""))
        }
    } catch (e: Exception) {
        emptyList()
    }

    /** ترتیب: اول اونایی که سرعت دانلودشون اندازه گرفته شده (بیشترین Mbps)، بعد بقیه با کمترین تأخیر */
    fun sorted(l: List<ProxyResult>): List<ProxyResult> = l.sortedWith(
        compareBy<ProxyResult>({ if (it.ms < 0) 2 else if (it.mbps > 0) 0 else 1 }, { -it.mbps }, { it.ms })
    )

    /** نتیجه‌های تازه رو با ذخیره‌شده‌ها ادغام می‌کنه (فقط سالم‌ها) و بهترین‌ها رو نگه می‌داره. */
    fun merge(ctx: Context, c: Carrier, fresh: List<ProxyResult>, keepOld: Boolean = true, tag: String = ""): List<ProxyResult> {
        val map = LinkedHashMap<String, ProxyResult>()
        if (keepOld) load(ctx, c, tag).forEach { map[it.node.key] = it }
        fresh.forEach { if (it.ms >= 0) map[it.node.key] = it else map.remove(it.node.key) }
        val out = sorted(map.values.toList()).take(KEEP)
        try {
            val arr = JSONArray()
            out.forEach {
                arr.put(JSONObject().put("link", it.node.link).put("ms", it.ms).put("mbps", it.mbps).put("cc", it.cc))
            }
            file(ctx, c, tag).writeText(arr.toString())
        } catch (e: Exception) { }
        return out
    }
}
