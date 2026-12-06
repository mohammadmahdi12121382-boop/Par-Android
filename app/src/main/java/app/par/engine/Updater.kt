package app.par.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** آپدیت از GitHub Releases: آخرین ساخت رو چک می‌کنه، دانلود می‌کنه و نصب‌کننده‌ی اندروید رو باز می‌کنه. */
object Updater {
    const val REPO = "mohammadmahdi12121382-boop/Par-Android"

    data class Info(val build: Int, val url: String, val size: Long)

    val available = MutableStateFlow<Info?>(null)

    /** -1 بیکار ، 0..1 در حال دانلود */
    val progress = MutableStateFlow(-1f)
    val checking = MutableStateFlow(false)

    @Volatile
    var readyFile: File? = null

    fun installedBuild(ctx: Context): Int {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else pi.versionCode
    }

    fun installedName(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    /** true = آپدیت هست ، false = آخرین نسخه‌ست ، null = نشد (اینترنت) */
    suspend fun check(ctx: Context): Boolean? = withContext(Dispatchers.IO) {
        checking.value = true
        try {
            val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.connectTimeout = 8000
            c.readTimeout = 8000
            val json = JSONObject(c.inputStream.bufferedReader().readText())
            val n = json.getString("tag_name").substringAfter("build-").toIntOrNull()
                ?: return@withContext null
            val assets = json.getJSONArray("assets")
            var url: String? = null
            var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) {
                    url = a.getString("browser_download_url")
                    size = a.optLong("size")
                    break
                }
            }
            if (url != null && n > installedBuild(ctx)) {
                if (available.value?.build != n) readyFile = null
                available.value = Info(n, url, size)
                true
            } else {
                available.value = null
                false
            }
        } catch (e: Exception) {
            null
        } finally {
            checking.value = false
        }
    }

    /**
     * دانلود با قابلیت ادامه: اگه اینترنت قطع شد، از همون بایت ادامه می‌ده (تا ۴۰ بار تلاش).
     * فایل ناقص بین تلاش‌ها نگه داشته می‌شه. null = نشد.
     */
    suspend fun download(ctx: Context, info: Info): File? = withContext(Dispatchers.IO) {
        try {
            progress.value = 0f
            val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
            dir.listFiles()?.forEach { if (!it.name.contains("-${info.build}.")) it.delete() }
            val part = File(dir, "Par-${info.build}.part")
            val total = info.size
            var failures = 0
            while (failures < 40) {
                val have = part.length()
                if (total > 0 && have == total) break
                try {
                    val c = URL(info.url).openConnection() as HttpURLConnection
                    c.connectTimeout = 10000
                    c.readTimeout = 12000
                    if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                    val code = c.responseCode
                    if (code == 416) break // قبلاً کامل شده
                    val append = code == 206
                    if (!append && have > 0) part.delete()
                    var got = if (append) have else 0L
                    var progressed = false
                    c.inputStream.use { input ->
                        java.io.FileOutputStream(part, append).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r < 0) break
                                out.write(buf, 0, r)
                                got += r
                                progressed = true
                                if (total > 0) progress.value = (got.toFloat() / total).coerceAtMost(0.99f)
                            }
                        }
                    }
                    if (total <= 0) break // اندازه‌ی مرجع نداریم؛ جریان تموم شد
                    if (progressed) failures = 0
                } catch (e: Exception) {
                    failures++
                    kotlinx.coroutines.delay(1200)
                }
            }
            val f = File(dir, "Par-${info.build}.apk")
            if (total > 0 && part.length() != total) return@withContext null
            f.delete()
            if (!part.renameTo(f) || ctx.packageManager.getPackageArchiveInfo(f.path, 0) == null) {
                f.delete(); part.delete()
                return@withContext null
            }
            progress.value = 1f
            readyFile = f
            f
        } catch (e: Exception) {
            null
        }
    }

    /** نصب‌کننده رو باز می‌کنه. false = اول باید «نصب از این منبع» رو اجازه بدی. */
    fun install(ctx: Context, f: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        try {
            val pi = ctx.packageManager.packageInstaller
            val params = android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(ctx.packageName)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = pi.createSession(params)
            pi.openSession(id).use { sess ->
                java.io.FileInputStream(f).use { input ->
                    sess.openWrite("par.apk", 0, f.length()).use { out ->
                        input.copyTo(out)
                        sess.fsync(out)
                    }
                }
                val intent = Intent(ctx, InstallReceiver::class.java).setPackage(ctx.packageName)
                val pend = android.app.PendingIntent.getBroadcast(
                    ctx, id, intent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE
                )
                sess.commit(pend.intentSender)
            }
        } catch (e: Exception) {
            // اگه نصب درون‌برنامه‌ای نشد، روش معمولی
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        return true
    }
}

/** نتیجه‌ی نصب درون‌برنامه‌ای: اگه اندروید تأیید خواست، همون صفحه‌ی تأیید رو باز می‌کنیم. */
class InstallReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -1)
        if (status == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { if (confirm != null) ctx.startActivity(confirm) } catch (e: Exception) { }
        }
    }
}
