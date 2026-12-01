package app.par.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * فقط وقتی Automator کار داره و صفحه‌ی تنظیمات بازه عمل می‌کنه.
 * هیچ‌وقت روی «Clear data / Clear storage» نمی‌زنه؛ فقط «Clear cache»، «Force stop» و تنظیم DNS خصوصی.
 */
class ParAccessibilityService : AccessibilityService() {

    private val h = Handler(Looper.getMainLooper())
    private var job: Automator.Job? = null
    private var step = 0
    private var ticks = 0
    private var navTries = 0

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

    fun cancelAll() {
        h.removeCallbacksAndMessages(null)
        job = null
        repeat(3) { h.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 150L * it) }
        h.postDelayed({ bringAppToFront() }, 600)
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
        navTries = 0
        Automator.current.value = j.label
        try {
            val intent = when (j.kind) {
                Automator.Kind.SET_DNS -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
                else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${j.pkg}"))
            }
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
                        1 -> if (clickAny(root, CLEAR_CACHE)) { step = 9; Automator.markCleaned(j.pkg) }
                    }
                    Automator.Kind.FORCE_STOP -> when (step) {
                        0 -> if (clickAny(root, FORCE_STOP)) { step = 1; ticks = 0 }
                        1 -> if (clickById(root, "android:id/button1") || clickAny(root, CONFIRM)) { step = 9 }
                    }
                    Automator.Kind.SET_DNS -> dnsStep(root, j.pkg)
                }
            }

            val limit = if (j.kind == Automator.Kind.SET_DNS) 70 else 22
            when {
                step == 9 -> h.postDelayed({ jobFinished() }, 800)
                ticks > limit -> jobFinished() // نشد؛ رد شو
                else -> h.postDelayed(this, 450)
            }
        }
    }

    /** DNS خصوصی: «Private DNS» رو پیدا می‌کنه، «hostname» رو انتخاب، آدرس رو می‌نویسه و ذخیره می‌کنه. */
    private fun dnsStep(root: AccessibilityNodeInfo, host: String) {
        when (step) {
            0 -> {
                if (!root.findAccessibilityNodeInfosByText("provider hostname").isNullOrEmpty()) {
                    step = 1 // از قبل توی صفحه‌ی Private DNS هستیم
                } else if (clickAny(root, DNS_PAGE)) {
                    step = 1; ticks = 0
                } else if (navTries < 4 && clickAny(root, DNS_NAV)) {
                    navTries++
                } else {
                    scrollDown(root)
                }
            }
            1 -> {
                val label = if (host.isEmpty()) DNS_AUTO else DNS_HOSTNAME
                if (clickAny(root, label)) {
                    step = if (host.isEmpty()) 3 else 2
                }
            }
            2 -> {
                val edit = findByClass(root, "android.widget.EditText")
                if (edit != null) {
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, host)
                    }
                    if (edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) step = 3
                }
            }
            3 -> {
                if (clickAny(root, SAVE)) step = 9
            }
        }
    }

    private fun scrollDown(root: AccessibilityNodeInfo) {
        val sc = findScrollable(root) ?: return
        sc.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }

    private fun findScrollable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isScrollable) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            findScrollable(c)?.let { return it }
        }
        return null
    }

    private fun findByClass(n: AccessibilityNodeInfo, cls: String): AccessibilityNodeInfo? {
        if (n.className?.toString() == cls) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            findByClass(c, cls)?.let { return it }
        }
        return null
    }

    private fun jobFinished() {
        val backs = if (job?.kind == Automator.Kind.SET_DNS) 4 else 2
        repeat(backs) { h.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 250L * it) }
        Automator.done.value = Automator.done.value + 1
        h.postDelayed({ nextJob() }, 250L * backs + 500)
    }

    private fun finishAll() {
        job = null
        Automator.stop()
        bringAppToFront()
    }

    private fun bringAppToFront() {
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

        private val DNS_PAGE = listOf("Private DNS", "DNS خصوصی", "DNS شخصی")
        // قدم‌هایی که تا رسیدن به Private DNS لازمن (سامسونگ: Connections ← More connection settings)
        private val DNS_NAV = listOf("More connection settings", "More connections settings", "More settings", "Advanced", "تنظیمات بیشتر اتصال", "تنظیمات بیشتر", "پیشرفته")
        private val DNS_HOSTNAME = listOf("Private DNS provider hostname", "provider hostname", "hostname", "نام میزبان")
        private val DNS_AUTO = listOf("Automatic", "خودکار")
        private val SAVE = listOf("Save", "ذخیره", "OK", "تأیید", "تایید")
    }
}
