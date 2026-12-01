package app.par.engine

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * DNS خصوصی اندروید. تغییرش به مجوز WRITE_SECURE_SETTINGS نیاز داره که فقط با یک دستور adb (یک بار) داده می‌شه.
 */
object Dns {
    const val CLOUDFLARE = "one.one.one.one"
    const val GOOGLE = "dns.google"

    fun canWrite(ctx: Context): Boolean =
        ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

    fun adbCommand(ctx: Context) = "adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS"

    /** off / opportunistic / hostname */
    fun mode(ctx: Context): String? = Settings.Global.getString(ctx.contentResolver, "private_dns_mode")

    fun host(ctx: Context): String? = Settings.Global.getString(ctx.contentResolver, "private_dns_specifier")

    fun use(ctx: Context, hostname: String): Boolean = try {
        Settings.Global.putString(ctx.contentResolver, "private_dns_specifier", hostname)
        Settings.Global.putString(ctx.contentResolver, "private_dns_mode", "hostname")
        true
    } catch (e: SecurityException) {
        false
    }

    fun automatic(ctx: Context): Boolean = try {
        Settings.Global.putString(ctx.contentResolver, "private_dns_mode", "opportunistic")
        true
    } catch (e: SecurityException) {
        false
    }
}
