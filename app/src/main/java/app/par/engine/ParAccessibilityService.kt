package app.par.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * فقط وقتی Automator کار داره و صفحه‌ی تنظیمات بازه عمل می‌کنه.
 * هیچ‌وقت روی «Clear data / Clear storage» نمی‌زنه؛ فقط «Clear cache» و «Force stop».
 */
class ParAccessibilityService : AccessibilityService() {

    private val h = Handler(Looper.getMainLooper())
    private var job: Automator.Job? = null
    private var step = 0
    private var ticks = 0

    override fun onServiceConnected() {
        Automator.service = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Automator.service = null
        h.removeCallbacksAndMessages(null)
        Automator.stop()
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun begin() {
        h.removeCallbacksAndMessages(null)
        nextJob()
    }

    private fun nextJob() {
        val j = Automator.queue.poll()
        if (j == null) {
            finishAll()
            return
        }
        job = j
        step = 0
        ticks = 0
        Automator.current.value = j.label
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${j.pkg}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            jobFinished()
            return
        }
        h.postDelayed(tick, 900)
    }

    private val tick = object : Runnable {
        override fun run() {
            val j = job ?: return
            ticks++
            val root = rootInActiveWindow
            val inSettings = root?.packageName?.toString()?.contains("settings", ignoreCase = true) == true ||
                root?.packageName?.toString()?.contains("packageinstaller", ignoreCase = true) == true

            if (root != null && inSettings) {
                when (j.kind) {
                    Automator.Kind.CLEAR_CACHE -> when (step) {
                        0 -> if (clickAny(root, STORAGE)) { step = 1; ticks = 0 }
                        1 -> if (clickAny(root, CLEAR_CACHE)) { step = 9 }
                    }
                    Automator.Kind.FORCE_STOP -> when (step) {
                        0 -> if (clickAny(root, FORCE_STOP)) { step = 1; ticks = 0 }
                        1 -> if (clickById(root, "android:id/button1") || clickAny(root, CONFIRM)) { step = 9 }
                    }
                }
            }

            when {
                step == 9 -> {
                    // یه لحظه صبر تا اثر کار ثبت بشه، بعد برگرد
                    h.postDelayed({ jobFinished() }, 700)
                }
                ticks > 22 -> jobFinished() // نشد؛ رد شو
                else -> h.postDelayed(this, 450)
            }
        }
    }

    private fun jobFinished() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        h.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 250)
        Automator.done.value = Automator.done.value + 1
        h.postDelayed({ nextJob() }, 700)
    }

    private fun finishAll() {
        job = null
        Automator.stop()
        // برگرد به برنامه‌ی پَر
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    private fun clickAny(root: AccessibilityNodeInfo, labels: List<String>): Boolean {
        for (l in labels) {
            val nodes = root.findAccessibilityNodeInfosByText(l) ?: continue
            for (n in nodes) {
                var x: AccessibilityNodeInfo? = n
                while (x != null && !x.isClickable) x = x.parent
                if (x != null && x.isEnabled && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
        }
        return false
    }

    private fun clickById(root: AccessibilityNodeInfo, id: String): Boolean {
        val nodes = root.findAccessibilityNodeInfosByViewId(id) ?: return false
        return nodes.any { it.isEnabled && it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
    }

    companion object {
        // متن‌ها به انگلیسی و فارسی. هیچ‌کدوم «پاک کردن داده‌ها» رو شامل نمی‌شه.
        private val STORAGE = listOf("Storage & cache", "Storage usage", "Storage", "حافظه و حافظه نهان", "حافظه‌ی پنهان و ذخیره‌سازی", "فضای ذخیره‌سازی", "حافظه")
        private val CLEAR_CACHE = listOf("Clear cache", "پاک کردن حافظه نهان", "پاک کردن حافظه پنهان", "پاک کردن کش", "حافظه پنهان را پاک", "حافظه نهان را پاک")
        private val FORCE_STOP = listOf("Force stop", "Force Stop", "توقف اجباری", "اجبار به توقف", "توقف")
        private val CONFIRM = listOf("Force stop", "OK", "تأیید", "تایید", "باشه", "توقف")
    }
}
