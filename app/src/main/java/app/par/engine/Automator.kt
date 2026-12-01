package app.par.engine

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.LinkedList

/**
 * صف کارهای خودکار (پاک کردن کش / توقف اجباری).
 * کار واقعی رو ParAccessibilityService انجام می‌ده: صفحه‌ی «اطلاعات برنامه» رو باز می‌کنه و دکمه‌ها رو خودش لمس می‌کنه.
 */
object Automator {
    enum class Kind { CLEAR_CACHE, FORCE_STOP }
    data class Job(val kind: Kind, val pkg: String, val label: String)

    val queue = LinkedList<Job>()
    val running = MutableStateFlow(false)
    val done = MutableStateFlow(0)
    val total = MutableStateFlow(0)
    val current = MutableStateFlow<String?>(null)

    @Volatile
    var service: ParAccessibilityService? = null

    fun isEnabled(ctx: Context): Boolean {
        val me = ComponentName(ctx, ParAccessibilityService::class.java).flattenToString()
        val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return list.split(':').any { it.equals(me, ignoreCase = true) }
    }

    /** true یعنی کار شروع شد؛ false یعنی سرویس روشن نیست، صف خالیه یا کار دیگه‌ای در حال اجراست. */
    fun start(jobs: List<Job>): Boolean {
        val s = service ?: return false
        if (jobs.isEmpty() || running.value) return false
        queue.clear()
        queue.addAll(jobs)
        total.value = jobs.size
        done.value = 0
        running.value = true
        s.begin()
        return true
    }

    fun stop() {
        queue.clear()
        running.value = false
        current.value = null
    }
}
