package app.par.engine

import android.content.Context
import java.io.File

/** گزارش خطا: کرش جاوا + کرش نیتیو (با نشانه‌ی «در حال اتصال») رو برای نمایش توی برنامه نگه می‌داره. */
object CrashLog {
    private fun f(ctx: Context, n: String) = File(ctx.filesDir, n)

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { f(app, "crash.txt").writeText("Java crash in ${t.name}:\n" + e.stackTraceToString().take(3000)) } catch (x: Exception) { }
            old?.uncaughtException(t, e)
        }
    }

    fun mark(ctx: Context, what: String) { try { f(ctx, "marker.txt").writeText(what) } catch (e: Exception) { } }
    fun clearMark(ctx: Context) { try { f(ctx, "marker.txt").delete() } catch (e: Exception) { } }

    /** گزارش آخرین مشکل (یا null) */
    fun report(ctx: Context): String? {
        val sb = StringBuilder()
        val m = f(ctx, "marker.txt")
        if (m.exists()) sb.append("App died natively during: ${m.readText()}\n")
        val c = f(ctx, "crash.txt")
        if (c.exists()) sb.append(c.readText()).append('\n')
        val x = f(ctx, "xray-main.log")
        if (sb.isNotEmpty() && x.exists()) sb.append("--- xray log ---\n").append(x.readText().takeLast(800))
        return if (sb.isEmpty()) null else sb.toString()
    }

    fun note(ctx: Context, e: Throwable) { try { f(ctx, "crash.txt").writeText("Caught: " + e.stackTraceToString().take(2500)) } catch (x: Exception) { } }

    fun clear(ctx: Context) { f(ctx, "marker.txt").delete(); f(ctx, "crash.txt").delete() }
}
