package app.par.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.AppCache
import app.par.engine.AppUse
import app.par.engine.Automator
import app.par.engine.Booster
import app.par.engine.Cleaner
import app.par.engine.Dns
import app.par.engine.Mem
import app.par.engine.NetTest
import app.par.engine.Protect
import androidx.compose.foundation.shape.CircleShape
import app.par.engine.Usage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Mint = Color(0xFF3DDC84)

private fun Context.openSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(this, "Settings page not found", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun Context.openApp(pkg: String) =
    openSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

private fun Context.copy(text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("par", text))
}

// ═════════════════ کارت «حالت خودکار» (سرویس دسترسی) ═════════════════

@Composable
private fun AutoModeCard(enabled: Boolean) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    GlassCard {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(if (enabled) "✅" else "⚙️", 20.sp)
                T(tr(fa, "حالت خودکار", "Automatic mode"), 16.sp, FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            if (enabled) {
                T(
                    tr(fa, "روشنه. پَر می‌تونه خودش کش رو پاک کنه و برنامه‌ها رو متوقف کنه.",
                        "On. Par can clear caches and stop apps by itself."),
                    14.sp, FontWeight.Normal
                )
            } else {
                T(
                    tr(fa,
                        "اگه اندروید گفت «App was denied access / Restricted setting»، این ۴ قدم رو برو:\n" +
                            "۱) دکمه‌ی پایین رو بزن تا «اطلاعات پَر» باز شه\n" +
                            "۲) بالا سمت راست روی ⋮ (سه نقطه) بزن\n" +
                            "۳) «Allow restricted settings» رو بزن و تأیید کن\n" +
                            "۴) برگرد و «روشن کردن» رو بزن، بعد «پَر» رو توی لیست روشن کن",
                        "If Android says \"App was denied access / Restricted setting\", follow these 4 steps:\n" +
                            "1) Tap the first button to open Par's App info\n" +
                            "2) Tap ⋮ (three dots) at the top right\n" +
                            "3) Tap \"Allow restricted settings\" and confirm\n" +
                            "4) Come back, tap \"Turn on\", then switch Par on in the list"
                    ),
                    14.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(10.dp))
                GlassButton(tr(fa, "۱) باز کردن اطلاعات پَر", "1) Open Par's App info")) {
                    ctx.openApp(ctx.packageName)
                }
                Spacer(Modifier.height(8.dp))
                GlassButton(tr(fa, "۴) روشن کردن", "4) Turn on"), accent = Mint) {
                    ctx.openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }
    }
}

@Composable
private fun AutoProgress() {
    val fa = LocalFa.current
    val running by Automator.running.collectAsState()
    val done by Automator.done.collectAsState()
    val total by Automator.total.collectAsState()
    val cur by Automator.current.collectAsState()
    if (!running) return
    GlassCard {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                Column {
                    T(tr(fa, "در حال کار… ", "Working… ") + num(fa, done) + "/" + num(fa, total), 15.sp, FontWeight.SemiBold)
                    T(cur ?: "", 13.sp, FontWeight.Normal)
                }
            }
            Spacer(Modifier.height(10.dp))
            GlassButton(tr(fa, "توقف", "Stop"), accent = Color(0xFFFF6B4A)) { Automator.cancel() }
        }
    }
}

/** فقط برنامه‌هایی که بیشتر از ۲ مگابایت کش دارن (کش‌های ریز ارزش رفت‌وبرگشت ندارن). */
private fun cacheJobs(list: List<AppCache>, limit: Int) =
    list.filter { it.bytes > 2L * 1048576 }.take(limit)
        .map { Automator.Job(Automator.Kind.CLEAR_CACHE, it.pkg, it.label) }

/** کارها رو شروع می‌کنه؛ اگه حالت خودکار روشن نیست، صفحه‌ی روشن کردنش رو باز می‌کنه. */
private fun runJobs(ctx: Context, fa: Boolean, jobs: List<Automator.Job>) {
    when {
        Automator.service == null -> ctx.openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        !Automator.start(jobs) -> Toast.makeText(
            ctx,
            tr(fa, "کاری برای انجام نیست (یا تازه انجام شده)", "Nothing to do (or just done)"),
            Toast.LENGTH_SHORT
        ).show()
    }
}

// ═════════════════════ خانه ═════════════════════

@Composable
fun HomeTab(onFinished: () -> Unit, onGo: (Int) -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(OrbState.Idle) }
    var progress by remember { mutableStateOf(0f) }
    var step by remember { mutableIntStateOf(0) }
    var res by remember { mutableStateOf<LongArray?>(null) } // رم، کش خود، تعداد بسته‌شده، تعداد کش‌پاک‌شده

    val label = when (step) {
        1 -> tr(fa, "در حال اسکن فایل‌های اضافه…", "Scanning junk files…")
        2 -> tr(fa, "پاک کردن کش…", "Clearing cache…")
        3 -> tr(fa, "پاک کردن کش برنامه‌های دیگه…", "Clearing other apps' cache…")
        4 -> tr(fa, "بستن برنامه‌های پس‌زمینه…", "Closing background apps…")
        5 -> tr(fa, "تموم شد! 🎉", "All done! 🎉")
        else -> tr(fa, "با یک لمس گوشی رو بهینه کن", "Optimize your phone with one tap")
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(6.dp))
        OptimizeOrb(state, progress) {
            if (state == OrbState.Running) return@OptimizeOrb
            scope.launch {
                state = OrbState.Running
                res = null
                step = 1; progress = 0.1f
                delay(700)

                step = 2; progress = 0.35f
                val cache = withContext(Dispatchers.IO) { Cleaner.clearOwn(ctx) }
                delay(600)

                // پاک کردن کش بقیه‌ی برنامه‌ها، اگه حالت خودکار و دسترسی آماده باشه
                var cleaned = 0L
                if (Automator.service != null && Cleaner.hasUsageAccess(ctx)) {
                    step = 3; progress = 0.55f
                    val apps = withContext(Dispatchers.IO) { Cleaner.appCaches(ctx) }
                    if (Automator.start(cacheJobs(apps, 10))) {
                        cleaned = minOf(10, apps.size).toLong()
                        delay(1500)
                        while (Automator.running.value) delay(400)
                    }
                }

                step = 4; progress = 0.8f
                val before = Booster.mem(ctx).avail
                val n = withContext(Dispatchers.IO) { Booster.boost(ctx) }
                delay(900)
                val freed = (Booster.mem(ctx).avail - before).coerceAtLeast(0L)

                progress = 1f
                delay(500)
                state = OrbState.Done
                step = 5
                res = longArrayOf(freed, cache, n.toLong(), cleaned)
                onFinished()
                delay(5000)
                state = OrbState.Idle
                progress = 0f
                step = 0
            }
        }
        Spacer(Modifier.height(14.dp))
        T(label, 17.sp, FontWeight.SemiBold, align = TextAlign.Center)
        res?.let { r ->
            Spacer(Modifier.height(12.dp))
            GlassCard {
                T(
                    tr(fa, "رم آزادشده: ", "RAM freed: ") + fmtBytes(r[0], fa) + "\n" +
                        tr(fa, "کش پاک‌شده: ", "Cache cleared: ") + fmtBytes(r[1], fa) + "\n" +
                        tr(fa, "برنامه‌ی پس‌زمینه‌ی بسته‌شده: ", "Background apps closed: ") + num(fa, r[2].toInt()) +
                        (if (r[3] > 0) "\n" + tr(fa, "برنامه‌ی کش‌پاک‌شده: ", "Apps' cache cleared: ") + num(fa, r[3].toInt()) else ""),
                    15.sp, align = TextAlign.Start
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickCard("🧹", tr(fa, "کش برنامه‌های دیگه", "Other apps' cache"), Modifier.weight(1f)) { onGo(1) }
            QuickCard("🌐", tr(fa, "تست اینترنت", "Internet test"), Modifier.weight(1f)) { onGo(3) }
        }
        Spacer(Modifier.height(20.dp))
        VersionRow()
    }
}

@Composable
private fun QuickCard(emoji: String, title: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .glass(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        T(emoji, 26.sp)
        Spacer(Modifier.height(6.dp))
        T(title, 15.sp, FontWeight.SemiBold)
    }
}

// ═════════════════════ پاک‌سازی ═════════════════════

@Composable
fun CleanTab(onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val running by Automator.running.collectAsState()
    var own by remember { mutableLongStateOf(Cleaner.ownCacheSize(ctx)) }
    var access by remember { mutableStateOf(Cleaner.hasUsageAccess(ctx)) }
    var auto by remember { mutableStateOf(Automator.isEnabled(ctx)) }
    var apps by remember { mutableStateOf<List<AppCache>?>(null) }
    var scanning by remember { mutableStateOf(false) }

    fun scan() {
        scope.launch {
            scanning = true
            apps = withContext(Dispatchers.IO) { Cleaner.appCaches(ctx) }
            scanning = false
        }
    }

    OnResume {
        own = Cleaner.ownCacheSize(ctx)
        access = Cleaner.hasUsageAccess(ctx)
        auto = Automator.isEnabled(ctx)
    }
    LaunchedEffect(access, running) { if (access && !running) { scan(); onChanged() } }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AutoProgress()

        GlassCard {
            Column {
                T(tr(fa, "کش خود برنامه", "Par's own cache"), 15.sp)
                T(fmtBytes(own, fa), 30.sp, FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                GlassButton(tr(fa, "پاک کن", "Clear"), accent = Mint) {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { Cleaner.clearOwn(ctx) }
                        own = Cleaner.ownCacheSize(ctx)
                        Toast.makeText(ctx, fmtBytes(freed, fa) + tr(fa, " پاک شد", " cleared"), Toast.LENGTH_SHORT).show()
                        onChanged()
                    }
                }
            }
        }

        AutoModeCard(auto)

        GlassCard {
            Column {
                T(tr(fa, "کش برنامه‌های دیگه", "Other apps' cache"), 15.sp)
                Spacer(Modifier.height(6.dp))
                if (!access) {
                    T(
                        tr(fa,
                            "برای دیدن حجم کش هر برنامه، «دسترسی به اطلاعات مصرف» (Usage access) رو برای پَر روشن کن.",
                            "To see each app's cache size, turn on Usage access for Par."),
                        14.sp, FontWeight.Normal
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassButton(tr(fa, "روشن کردن دسترسی", "Grant access")) {
                        ctx.openSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                } else if (scanning || apps == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                        T(tr(fa, "در حال اسکن…", "Scanning…"))
                    }
                } else {
                    val list = apps.orEmpty()
                    T(fmtBytes(list.sumOf { it.bytes }, fa), 30.sp, FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    GlassButton(
                        if (auto) tr(fa, "پاک‌سازی خودکار همه", "Clean all automatically")
                        else tr(fa, "اول حالت خودکار رو روشن کن", "Turn on automatic mode first"),
                        accent = Mint, enabled = !running && list.isNotEmpty()
                    ) {
                        runJobs(ctx, fa, cacheJobs(list, 10))
                    }
                    Spacer(Modifier.height(4.dp))
                    T(
                        tr(fa, "حین کار، صفحه‌ی تنظیمات چند بار باز و بسته می‌شه؛ دستت رو نزن.",
                            "Settings will flash open and shut while it works; don't touch the screen."),
                        12.sp, FontWeight.Normal
                    )
                    Spacer(Modifier.height(8.dp))
                    list.take(10).forEach { a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { ctx.openApp(a.pkg) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            T(a.label, 15.sp)
                            T(fmtBytes(a.bytes, fa), 14.sp, FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        GlassCard {
            Column {
                T(tr(fa, "حافظه‌ی گوشی", "Phone storage"), 15.sp)
                Spacer(Modifier.height(4.dp))
                T(
                    tr(fa, "برای دیدن فایل‌های بزرگ، صفحه‌ی حافظه‌ی خود اندروید رو باز کن.",
                        "Open Android's storage page to see large files."),
                    14.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(10.dp))
                GlassButton(tr(fa, "باز کردن حافظه", "Open storage")) {
                    ctx.openSafely(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
                }
            }
        }
    }
}

// ═════════════════════ سرعت و باتری ═════════════════════

@Composable
fun BoostTab(mem: Mem, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val running by Automator.running.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var access by remember { mutableStateOf(Cleaner.hasUsageAccess(ctx)) }
    var auto by remember { mutableStateOf(Automator.isEnabled(ctx)) }
    var heavy by remember { mutableStateOf<List<AppUse>?>(null) }
    var idle by remember { mutableStateOf<List<AppUse>>(emptyList()) }
    var prot by remember { mutableStateOf(Protect.all(ctx)) }
    val used by animateFloatAsState(1f - mem.freeRatio, tween(700), label = "ram")

    fun load() {
        scope.launch {
            withContext(Dispatchers.IO) { Usage.heavyToday(ctx) to Usage.rarelyUsed(ctx) }.let {
                heavy = it.first
                idle = it.second
            }
        }
    }
    OnResume {
        access = Cleaner.hasUsageAccess(ctx)
        auto = Automator.isEnabled(ctx)
    }
    LaunchedEffect(access, running) { if (access && !running) load() }

    fun stopJobs(list: List<AppUse>) = list.map { Automator.Job(Automator.Kind.FORCE_STOP, it.pkg, it.label) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AutoProgress()

        GlassCard {
            Column {
                T(tr(fa, "رم در حال استفاده", "RAM in use"), 15.sp)
                T(pct(fa, (used * 100).toInt()), 40.sp, FontWeight.Light)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = 0.2f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(used.coerceIn(0.02f, 1f))
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(androidx.compose.ui.graphics.lerp(Mint, Color(0xFFFF6B4A), used))
                    )
                }
                Spacer(Modifier.height(6.dp))
                T(fmtBytes(mem.total - mem.avail, fa) + tr(fa, " از ", " of ") + fmtBytes(mem.total, fa), 13.sp, FontWeight.Normal)
                Spacer(Modifier.height(12.dp))
                GlassButton(if (busy) tr(fa, "صبر کن…", "Wait…") else tr(fa, "آزادسازی رم", "Free up RAM"), enabled = !busy) {
                    scope.launch {
                        busy = true
                        val before = Booster.mem(ctx).avail
                        val n = withContext(Dispatchers.IO) { Booster.boost(ctx) }
                        delay(900)
                        val freed = (Booster.mem(ctx).avail - before).coerceAtLeast(0L)
                        busy = false
                        onChanged()
                        Toast.makeText(
                            ctx,
                            num(fa, n) + tr(fa, " برنامه بسته شد • ", " apps closed • ") + fmtBytes(freed, fa) + tr(fa, " آزاد شد", " freed"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                Spacer(Modifier.height(6.dp))
                T(
                    tr(fa, "اندروید بعضی برنامه‌ها رو خودش دوباره باز می‌کنه، پس اثرش موقتیه.",
                        "Android restarts some apps by itself, so the effect is temporary."),
                    12.sp, FontWeight.Normal
                )
            }
        }

        AutoModeCard(auto)

        GlassCard {
            Column {
                T(tr(fa, "باتری", "Battery"), 16.sp, FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                if (!access) {
                    T(
                        tr(fa, "برای دیدن برنامه‌های پرمصرف، «دسترسی به اطلاعات مصرف» رو روشن کن.",
                            "Turn on Usage access to see which apps use the most."),
                        14.sp, FontWeight.Normal
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassButton(tr(fa, "روشن کردن دسترسی", "Grant access")) {
                        ctx.openSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                } else {
                    val h = heavy
                    if (h == null) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                    } else {
                        T(tr(fa, "پرمصرف‌ترین‌ها توی ۲۴ ساعت گذشته", "Most used in the last 24 hours"), 14.sp)
                        Spacer(Modifier.height(4.dp))
                        if (h.isEmpty()) T(tr(fa, "چیزی پیدا نشد.", "Nothing found."), 14.sp, FontWeight.Normal)
                        h.forEach { a ->
                            val locked = a.pkg in prot
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            Protect.set(ctx, a.pkg, !locked)
                                            prot = Protect.all(ctx)
                                        }
                                        .padding(6.dp)
                                ) { T(if (locked) "🔒" else "🔓", 18.sp) }
                                T(a.label, 15.sp, modifier = Modifier.weight(1f).clickable { ctx.openApp(a.pkg) })
                                T(num(fa, a.minutes) + tr(fa, " دقیقه", " min"), 14.sp, FontWeight.SemiBold)
                            }
                        }
                        if (h.isNotEmpty()) {
                            val targets = h.filter { it.pkg !in prot }
                            Spacer(Modifier.height(8.dp))
                            GlassButton(
                                if (auto) tr(fa, "توقف خودکار (", "Stop automatically (") + num(fa, targets.size) + tr(fa, " برنامه)", " apps)")
                                else tr(fa, "اول حالت خودکار رو روشن کن", "Turn on automatic mode first"),
                                enabled = !running && (targets.isNotEmpty() || !auto)
                            ) {
                                runJobs(ctx, fa, stopJobs(targets))
                            }
                            Spacer(Modifier.height(4.dp))
                            T(
                                tr(fa, "🔒 یعنی محافظت‌شده: هیچ‌وقت بسته نمی‌شه، پس نوتیفش قطع نمی‌شه (مثلاً تلگرام). برنامه‌ی متوقف‌شده تا بازش نکنی نوتیف نمی‌ده.",
                                    "🔒 means protected: never stopped, so its notifications keep coming (e.g. Telegram). A stopped app sends no notifications until you open it."),
                                12.sp, FontWeight.Normal
                            )
                        }
                        val locks = remember(prot) { Protect.installedLabels(ctx) }
                        if (locks.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            T(tr(fa, "🔒 محافظت‌شده‌ها (هیچ‌وقت بسته نمی‌شن)", "🔒 Protected (never closed)"), 14.sp)
                            Spacer(Modifier.height(4.dp))
                            locks.forEach { (pkg, name) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                Protect.set(ctx, pkg, false)
                                                prot = Protect.all(ctx)
                                            }
                                            .padding(6.dp)
                                    ) { T("🔓", 18.sp) }
                                    T(name, 15.sp, modifier = Modifier.weight(1f))
                                }
                            }
                            T(tr(fa, "برای برداشتن محافظت روی 🔓 بزن.", "Tap 🔓 to remove protection."), 12.sp, FontWeight.Normal)
                        }
                        if (idle.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            T(tr(fa, "چند روزه بازشون نکردی", "Not opened for a while"), 14.sp)
                            Spacer(Modifier.height(4.dp))
                            idle.forEach { a ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { ctx.openApp(a.pkg) }
                                        .padding(vertical = 9.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    T(a.label, 15.sp)
                                    T(num(fa, a.daysIdle) + tr(fa, " روز", " days"), 14.sp, FontWeight.SemiBold)
                                }
                            }
                            T(
                                tr(fa, "روی هر کدوم بزنی صفحه‌ی حذفش باز می‌شه.", "Tap one to open its page and uninstall it."),
                                12.sp, FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                T(
                    tr(fa, "اندروید آمار دقیق باتری هر برنامه رو به برنامه‌های عادی نمی‌ده؛ اینجا «مدت استفاده» ملاکه.",
                        "Android doesn't give apps exact per-app battery numbers, so screen time is used instead."),
                    12.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(8.dp))
                GlassButton(tr(fa, "مصرف باتری (اندروید)", "Battery usage (Android)")) {
                    ctx.openSafely(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                }
            }
        }

        GlassCard {
            Column {
                T(tr(fa, "ترفند: گوشی رو «تندتر حس» کن", "Tip: make it feel faster"), 15.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                T(
                    tr(fa,
                        "توی گزینه‌های توسعه‌دهنده، سه تا «Animation scale» رو روی ۰٫۵× بذار. (اگه گزینه‌های توسعه‌دهنده رو نداری، ۷ بار روی «Build number» توی «About phone» بزن.)",
                        "In Developer options set the three \"Animation scale\" values to 0.5×. (No Developer options? Tap \"Build number\" in About phone 7 times.)"),
                    14.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(10.dp))
                GlassButton(tr(fa, "باز کردن تنظیمات", "Open settings")) {
                    ctx.openSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                }
            }
        }
    }
}

// ═════════════════════ اینترنت ═════════════════════

@Composable
fun NetTab() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var speed by remember { mutableDoubleStateOf(0.0) }
    var ping by remember { mutableIntStateOf(-2) } // -2 هنوز نسنجیده، -1 ناموفق
    var failed by remember { mutableStateOf(false) }
    val autoRun by Automator.running.collectAsState()
    var canWrite by remember { mutableStateOf(Dns.canWrite(ctx)) }
    var auto by remember { mutableStateOf(Automator.isEnabled(ctx)) }
    var dnsMode by remember { mutableStateOf(Dns.mode(ctx)) }
    var dnsHost by remember { mutableStateOf(Dns.host(ctx)) }
    var wanted by remember { mutableStateOf<String?>(null) } // آدرسی که از خودکار خواستیم
    val frac by animateFloatAsState((speed / 100.0).coerceIn(0.0, 1.0).toFloat(), tween(400), label = "gauge")

    fun reread() {
        canWrite = Dns.canWrite(ctx)
        auto = Automator.isEnabled(ctx)
        dnsMode = Dns.mode(ctx)
        dnsHost = Dns.host(ctx)
    }
    OnResume { reread() }

    // وقتی کار خودکار تموم شد، ببین DNS واقعاً عوض شده یا نه
    LaunchedEffect(autoRun) {
        if (!autoRun && wanted != null) {
            delay(500)
            reread()
            val w = wanted
            wanted = null
            val ok = if (w == "") dnsMode != "hostname" else (dnsMode == "hostname" && dnsHost == w)
            Toast.makeText(
                ctx,
                if (ok) tr(fa, "DNS عوض شد ✓", "DNS changed ✓")
                else tr(fa, "نشد؛ پایین‌تر دستی تنظیمش کن", "Didn't work; set it by hand below"),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun applyDirect(host: String?) {
        val ok = if (host == null) Dns.automatic(ctx) else Dns.use(ctx, host)
        reread()
        Toast.makeText(
            ctx,
            if (ok) tr(fa, "DNS عوض شد ✓", "DNS changed ✓") else tr(fa, "اجازه نبود", "Permission missing"),
            Toast.LENGTH_SHORT
        ).show()
    }

    fun applyAuto(host: String, name: String) {
        wanted = host
        runJobs(ctx, fa, listOf(Automator.Job(Automator.Kind.SET_DNS, host, name)))
        if (!Automator.running.value) wanted = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AutoProgress()

        GlassCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(190.dp)) {
                        val stroke = 14.dp.toPx()
                        val inset = stroke / 2
                        val sz = Size(size.width - stroke, size.height - stroke)
                        drawArc(Color.White.copy(alpha = 0.2f), 135f, 270f, false, Offset(inset, inset), sz, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(Color(0xFFFFB800), 135f, 270f * frac, false, Offset(inset, inset), sz, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        T(if (speed > 0) num(fa, speed, 1) else "—", 44.sp, FontWeight.Light)
                        T(tr(fa, "مگابیت بر ثانیه", "Mbps"), 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                DarkPill(
                    when {
                        ping >= 0 -> tr(fa, "پینگ ", "Ping ") + num(fa, ping) + tr(fa, " میلی‌ثانیه", " ms")
                        ping == -1 -> tr(fa, "پینگ: ناموفق", "Ping: failed")
                        else -> tr(fa, "پینگ: —", "Ping: —")
                    }
                )
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    if (running) tr(fa, "در حال تست…", "Testing…") else tr(fa, "شروع تست", "Start test"),
                    enabled = !running
                ) {
                    scope.launch {
                        running = true; failed = false; speed = 0.0; ping = -2
                        ping = NetTest.ping()
                        val r = NetTest.download { speed = it }
                        if (r < 0) failed = true else speed = r
                        running = false
                    }
                }
                if (failed) {
                    Spacer(Modifier.height(8.dp))
                    T(tr(fa, "تست انجام نشد. اتصال اینترنتت رو چک کن.", "Test failed. Check your connection."), 13.sp, FontWeight.Normal)
                }
            }
        }

        GlassCard {
            Column {
                T(tr(fa, "DNS سریع‌تر", "Faster DNS"), 16.sp, FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                T(
                    tr(fa, "هیچ برنامه‌ای سرعت دانلود رو واقعاً بیشتر نمی‌کنه (اون دست اپراتوره)، ولی DNS بهتر باعث می‌شه سایت‌ها و برنامه‌ها زودتر باز شن.",
                        "No app can truly raise download speed (that's up to your carrier), but a better DNS makes sites and apps start faster."),
                    14.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(10.dp))
                val now = when (dnsMode) {
                    "hostname" -> dnsHost ?: "?"
                    "opportunistic" -> tr(fa, "خودکار", "Automatic")
                    "off" -> tr(fa, "خاموش", "Off")
                    else -> "—"
                }
                DarkPill(tr(fa, "الان: ", "Now: ") + now)
                Spacer(Modifier.height(10.dp))
                if (canWrite || auto) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton("Cloudflare", accent = Mint, enabled = !autoRun) {
                            if (canWrite) applyDirect(Dns.CLOUDFLARE) else applyAuto(Dns.CLOUDFLARE, "Cloudflare DNS")
                        }
                        GlassButton("Google", accent = Mint, enabled = !autoRun) {
                            if (canWrite) applyDirect(Dns.GOOGLE) else applyAuto(Dns.GOOGLE, "Google DNS")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    GlassButton(tr(fa, "برگردون به حالت عادی", "Back to default"), enabled = !autoRun) {
                        if (canWrite) applyDirect(null) else applyAuto("", tr(fa, "DNS عادی", "Default DNS"))
                    }
                    if (!canWrite) {
                        Spacer(Modifier.height(6.dp))
                        T(
                            tr(fa, "پَر خودش تنظیمات رو باز می‌کنه و DNS رو وارد می‌کنه (حدود ۱۵ ثانیه). دستت رو نزن.",
                                "Par opens Settings and enters the DNS itself (about 15 seconds). Don't touch the screen."),
                            12.sp, FontWeight.Normal
                        )
                    }
                } else {
                    T(
                        tr(fa, "برای اینکه پَر خودش DNS رو عوض کنه، «حالت خودکار» رو روشن کن (کارت پایین). یا دستی:",
                            "Turn on Automatic mode (card below) so Par can change DNS for you. Or by hand:"),
                        13.sp, FontWeight.Normal
                    )
                }
                Spacer(Modifier.height(14.dp))
                T(tr(fa, "دستی (اگه خودکار نشد):", "By hand (if automatic fails):"), 13.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                DnsRow("Cloudflare", Dns.CLOUDFLARE)
                Spacer(Modifier.height(8.dp))
                DnsRow("Google", Dns.GOOGLE)
            }
        }

        if (!canWrite && !auto) AutoModeCard(false)
    }
}

@Composable
private fun DnsRow(name: String, host: String) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            T(name, 15.sp, FontWeight.SemiBold)
            T(host, 12.sp, FontWeight.Normal)
        }
        GlassButton(tr(fa, "کپی و باز کردن", "Copy & open")) {
            ctx.copy(host)
            Toast.makeText(ctx, tr(fa, "کپی شد: ", "Copied: ") + host, Toast.LENGTH_SHORT).show()
            ctx.openSafely(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }
    }
}
