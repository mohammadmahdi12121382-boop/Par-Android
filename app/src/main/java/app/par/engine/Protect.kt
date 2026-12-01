package app.par.engine

import android.content.Context

/** برنامه‌های محافظت‌شده: هیچ‌وقت بسته یا متوقف نمی‌شن (مثلاً تلگرام که نوتیفش باید بیاد). */
object Protect {
    private val DEFAULTS = setOf(
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus",
        "org.thunderdog.challegram", "com.whatsapp", "com.whatsapp.w4b",
        "ir.eitaa.messenger", "ir.resaneh1.iptv", "ir.nasim",
        "org.thoughtcrime.securesms", "com.google.android.apps.messaging", "com.samsung.android.messaging"
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("par", Context.MODE_PRIVATE)

    fun all(ctx: Context): Set<String> {
        val p = prefs(ctx)
        return if (p.contains("prot")) HashSet(p.getStringSet("prot", emptySet()) ?: emptySet()) else DEFAULTS
    }

    fun set(ctx: Context, pkg: String, on: Boolean) {
        val s = all(ctx).toMutableSet()
        if (on) s.add(pkg) else s.remove(pkg)
        prefs(ctx).edit().putStringSet("prot", s).apply()
    }

    /** فقط اونایی که روی گوشی نصبن: پکیج به اسم برنامه */
    fun installedLabels(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        return all(ctx).mapNotNull { pkg ->
            try {
                pkg to pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.second }
    }
}
