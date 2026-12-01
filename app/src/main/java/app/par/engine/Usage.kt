package app.par.engine

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo

data class AppUse(val pkg: String, val label: String, val minutes: Int, val daysIdle: Int)

/**
 * اندروید آمار واقعی باتریِ هر برنامه رو به برنامه‌های عادی نمی‌ده.
 * پس از «مدت استفاده» (تقریب خوب برای مصرف باتری) و «چند روزه استفاده نشده» استفاده می‌کنیم.
 * نیاز به دسترسی Usage access داره. روی thread پس‌زمینه صدا بزن.
 */
object Usage {

    private fun userApps(ctx: Context) = ctx.packageManager.getInstalledApplications(0)
        .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != ctx.packageName }

    /** پرمصرف‌های ۲۴ ساعت اخیر */
    fun heavyToday(ctx: Context, limit: Int = 8): List<AppUse> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24L * 3600_000, now)
            .groupBy { it.packageName }
            .mapValues { e -> e.value.sumOf { it.totalTimeInForeground } }
        val pm = ctx.packageManager
        return userApps(ctx).mapNotNull { a ->
            val ms = stats[a.packageName] ?: 0L
            if (ms < 60_000) null else AppUse(a.packageName, pm.getApplicationLabel(a).toString(), (ms / 60_000).toInt(), 0)
        }.sortedByDescending { it.minutes }.take(limit)
    }

    /** برنامه‌هایی که چند روزه بازشون نکردی */
    fun rarelyUsed(ctx: Context, days: Int = 14, limit: Int = 8): List<AppUse> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val last = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - 60L * 24 * 3600_000, now)
            .groupBy { it.packageName }
            .mapValues { e -> e.value.maxOf { it.lastTimeUsed } }
        val pm = ctx.packageManager
        return userApps(ctx).mapNotNull { a ->
            val t = last[a.packageName] ?: 0L
            val idle = if (t == 0L) 60 else ((now - t) / (24L * 3600_000)).toInt()
            if (idle >= days) AppUse(a.packageName, pm.getApplicationLabel(a).toString(), 0, idle) else null
        }.sortedByDescending { it.daysIdle }.take(limit)
    }
}
