package app.par.engine

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.LinkedList

/**
 * صف کارهای خودکار (پاک کردن کش / توقف اجباری / تنظیم DNS).
 * کار واقعی رو ParAccessibilityService انجام می‌ده: صفحه‌ی تنظیمات رو باز می‌کنه و دکمه‌ها رو خودش لمس می‌کنه.
 */
object Automator {
    enum class Kind { CLEAR_CACHE, FORCE_STOP, SET_DNS }

    /** برای SET_DNS: pkg = آدرس DNS (خالی = برگرد به حالت خودکار) */
    data class Job(val kind: Kind, val pkg: String, val label: String)

    val queue = LinkedList<Job>()
    val running = MutableStateFlow(false)
    val done = MutableStateFlow(0)
    val total = MutableStateFlow(0)
    val current = MutableStateFlow<String?>(null)

    @Volatile
    var service: ParAccessibilityService? = null

    // برنامه‌هایی که تازه کششون پاک شده؛ تا ۱۰ دقیقه دوباره بهشون سر نمی‌زنیم
    private val recent = HashMap<String, Long>()
    private const val COOLDOWN_MS = 10 * 60 * 1000L

    fun markCleaned(pkg: String) {
        recent[pkg] = System.currentTimeMillis()
    }

    fun isEnabled(ctx: Context): Boolean {
        val me = ComponentName(ctx, ParAccessibilityService::class.java).flattenToString()
        val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return list.split(':').any { it.equals(me, ignoreCase = true) }
    }

    /** true یعنی کار شروع شد. false: سرویس روشن نیست، کار جدیدی نبود یا کار دیگه‌ای در حال اجراست. */
    fun start(jobs: List<Job>): Boolean {
        val s = service ?: return false
        if (running.value) return false
        val now = System.currentTimeMillis()
        val fresh = jobs.distinctBy { it.kind to it.pkg }.filter {
            it.kind != Kind.CLEAR_CACHE || now - (recent[it.pkg] ?: 0L) > COOLDOWN_MS
        }
        if (fresh.isEmpty()) return false
        queue.clear()
        queue.addAll(fresh)
        total.value = fresh.size
        done.value = 0
        running.value = true
        s.begin()
        return true
    }

    /** وسط کار متوقفش کن. */
    fun cancel() {
        service?.cancelAll()
        stop()
    }

    fun stop() {
        queue.clear()
        running.value = false
        current.value = null
    }
}
