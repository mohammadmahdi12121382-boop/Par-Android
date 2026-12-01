package app.par.engine

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Environment
import android.os.StatFs

data class Mem(val total: Long, val avail: Long) {
    val freeRatio: Float get() = if (total == 0L) 0f else avail.toFloat() / total
}

data class Storage(val total: Long, val avail: Long) {
    val freeRatio: Float get() = if (total == 0L) 0f else avail.toFloat() / total
}

object Booster {

    fun mem(ctx: Context): Mem {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return Mem(mi.totalMem, mi.availMem)
    }

    fun storage(): Storage {
        val st = StatFs(Environment.getDataDirectory().path)
        return Storage(st.blockCountLong * st.blockSizeLong, st.availableBlocksLong * st.blockSizeLong)
    }

    /** نمره‌ی تقریبی ۰ تا ۱۰۰ از روی رم و حافظه‌ی آزاد. */
    fun score(m: Mem, s: Storage): Int =
        (40f + 60f * m.freeRatio + 40f * s.freeRatio).toInt().coerceIn(0, 100)

    /**
     * برنامه‌های (غیرسیستمی) در حال اجرا در پس‌زمینه رو می‌بنده.
     * اندروید خودش بعضی‌ها رو دوباره بالا میاره؛ نتیجه موقتیه.
     * تعداد برنامه‌هایی که درخواست بستن براشون رفت رو برمی‌گردونه.
     */
    fun boost(ctx: Context): Int {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        var n = 0
        val safe = Protect.all(ctx)
        ctx.packageManager.getInstalledApplications(0).forEach { info ->
            val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!isSystem && info.packageName != ctx.packageName && info.packageName !in safe) {
                am.killBackgroundProcesses(info.packageName)
                n++
            }
        }
        return n
    }
}
