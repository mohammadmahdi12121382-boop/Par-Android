package app.par.engine

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Process
import android.os.storage.StorageManager
import java.io.File

data class AppCache(val pkg: String, val label: String, val bytes: Long)

/**
 * پاک‌سازی کش.
 * اندروید اجازه نمی‌ده یه برنامه کش برنامه‌های دیگه رو مستقیم پاک کنه؛
 * پس: کش خودمون رو پاک می‌کنیم + کش بقیه رو اسکن و کاربر رو به صفحه‌ی همون برنامه می‌بریم.
 */
object Cleaner {

    private fun dirSize(f: File?): Long {
        if (f == null || !f.exists()) return 0L
        if (f.isFile) return f.length()
        return f.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun deleteChildren(dir: File?) {
        dir?.listFiles()?.forEach { it.deleteRecursively() }
    }

    fun ownCacheSize(ctx: Context): Long =
        dirSize(ctx.cacheDir) + dirSize(ctx.externalCacheDir) + dirSize(ctx.codeCacheDir)

    /** کش خود برنامه رو پاک می‌کنه و حجم آزادشده رو برمی‌گردونه. */
    fun clearOwn(ctx: Context): Long {
        val before = ownCacheSize(ctx)
        deleteChildren(ctx.cacheDir)
        deleteChildren(ctx.externalCacheDir)
        deleteChildren(ctx.codeCacheDir)
        return (before - ownCacheSize(ctx)).coerceAtLeast(0L)
    }

    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            ctx.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** لیست برنامه‌ها به ترتیب بیشترین حجم کش. باید روی thread پس‌زمینه صدا زده بشه. */
    fun appCaches(ctx: Context): List<AppCache> {
        val pm = ctx.packageManager
        val ssm = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val user = Process.myUserHandle()
        return pm.getInstalledApplications(0).mapNotNull { info ->
            try {
                val stats = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, info.packageName, user)
                if (stats.cacheBytes > 0L) {
                    AppCache(info.packageName, pm.getApplicationLabel(info).toString(), stats.cacheBytes)
                } else null
            } catch (e: Exception) {
                null
            }
        }.sortedByDescending { it.bytes }
    }
}
