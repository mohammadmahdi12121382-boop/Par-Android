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
            ProxyResult(n, o.optInt("ms", -1), o.optDouble("mbps", -1.0), o.optString("cc", ""), o.optBoolean("fav", false))
        }
    } catch (e: Exception) {
        emptyList()
    }

    /** ترتیب: اول اونایی که سرعت دانلودشون اندازه گرفته شده (بیشترین Mbps)، بعد بقیه با کمترین تأخیر */
    fun sorted(l: List<ProxyResult>): List<ProxyResult> = l.sortedWith(
        compareBy<ProxyResult>({ if (it.ms < 0) 2 else if (it.mbps > 0) 0 else 1 }, { -it.mbps }, { it.ms })
    )

    private fun write(ctx: Context, c: Carrier, tag: String, list: List<ProxyResult>) {
        try {
            val arr = JSONArray()
            list.forEach {
                arr.put(JSONObject().put("link", it.node.link).put("ms", it.ms).put("mbps", it.mbps).put("cc", it.cc).put("fav", it.fav))
            }
            file(ctx, c, tag).writeText(arr.toString())
        } catch (e: Exception) { }
    }

    /** نتیجه‌های تازه رو با ذخیره‌شده‌ها ادغام می‌کنه. ستاره‌دارها هیچ‌وقت پاک نمی‌شن؛ بقیه فقط سالم‌ها و بهترین‌ها. */
    fun merge(ctx: Context, c: Carrier, fresh: List<ProxyResult>, keepOld: Boolean = true, tag: String = ""): List<ProxyResult> {
        val old = load(ctx, c, tag)
        val favs = old.filter { it.fav }.associateBy { it.node.key }
        val map = LinkedHashMap<String, ProxyResult>()
        if (keepOld) old.forEach { map[it.node.key] = it }
        fresh.forEach {
            val r = it.copy(fav = favs.containsKey(it.node.key))
            if (r.ms >= 0 || r.fav) map[r.node.key] = r else map.remove(r.node.key)
        }
        favs.forEach { (k, v) -> if (!map.containsKey(k)) map[k] = v }
        val all = sorted(map.values.toList())
        val out = all.filter { it.fav } .let { f -> sorted(f + all.filter { !it.fav }.take(KEEP)) }
        write(ctx, c, tag, out)
        return out
    }

    fun toggleFav(ctx: Context, c: Carrier, key: String, tag: String = ""): List<ProxyResult> {
        val l = load(ctx, c, tag).map { if (it.node.key == key) it.copy(fav = !it.fav) else it }
        write(ctx, c, tag, l)
        return sorted(l)
    }

    /** keepFav=true: فقط ستاره‌نخورده‌ها پاک می‌شن؛ false: کل لیست این بخش */
    fun clear(ctx: Context, c: Carrier, keepFav: Boolean, tag: String = ""): List<ProxyResult> {
        val l = if (keepFav) load(ctx, c, tag).filter { it.fav } else emptyList()
        write(ctx, c, tag, l)
        return sorted(l)
    }
}
