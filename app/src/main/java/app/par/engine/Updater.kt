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

    /** فایل رو دانلود و سالم بودنش رو چک می‌کنه. null = دانلود خراب/ناقص. */
    suspend fun download(ctx: Context, info: Info): File? = withContext(Dispatchers.IO) {
        try {
            progress.value = 0f
            val dir = File(ctx.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
            val f = File(dir, "Par.apk")
            val c = URL(info.url).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.size
            var got = 0L
            c.inputStream.use { input ->
                f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        got += r
                        if (total > 0) progress.value = (got.toFloat() / total).coerceAtMost(0.99f)
                    }
                }
            }
            if ((total > 0 && got != total) || ctx.packageManager.getPackageArchiveInfo(f.path, 0) == null) {
                f.delete()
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
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}
