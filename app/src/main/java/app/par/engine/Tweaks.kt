package app.par.engine

import android.content.Context

/** تنظیمات اختیاری روی اتصال‌ها */
object Tweaks {
    fun fragment(ctx: Context) = ctx.getSharedPreferences("par", Context.MODE_PRIVATE).getBoolean("fragment", false)
    fun setFragment(ctx: Context, on: Boolean) = ctx.getSharedPreferences("par", Context.MODE_PRIVATE).edit().putBoolean("fragment", on).apply()
}
