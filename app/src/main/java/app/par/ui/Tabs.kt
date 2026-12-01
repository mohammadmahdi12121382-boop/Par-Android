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
import app.par.engine.Booster
import app.par.engine.Cleaner
import app.par.engine.NetTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.openSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(this, "این صفحه توی گوشی شما پیدا نشد", Toast.LENGTH_SHORT).show()
        }
    }
}

// ═════════════════════ خانه ═════════════════════

@Composable
fun HomeTab(onFinished: () -> Unit, onGo: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(OrbState.Idle) }
    var progress by remember { mutableStateOf(0f) }
    var label by remember { mutableStateOf("با یک لمس گوشی رو بهینه کن") }
    var result by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(6.dp))
        OptimizeOrb(state, progress) {
            if (state == OrbState.Running) return@OptimizeOrb
            scope.launch {
                state = OrbState.Running
                result = null
                progress = 0.1f
                label = "در حال اسکن فایل‌های اضافه…"
                delay(700)

                progress = 0.45f
                label = "پاک کردن کش…"
                val cache = withContext(Dispatchers.IO) { Cleaner.clearOwn(ctx) }
                delay(700)

                progress = 0.75f
                label = "بستن برنامه‌های پس‌زمینه…"
                val before = Booster.mem(ctx).avail
                val n = withContext(Dispatchers.IO) { Booster.boost(ctx) }
                delay(1000)
                val freed = (Booster.mem(ctx).avail - before).coerceAtLeast(0L)

                progress = 1f
                delay(500)
                state = OrbState.Done
                label = "تموم شد! 🎉"
                result = "رم آزاد‌شده: ${fmtBytes(freed)}\nکش پاک‌شده: ${fmtBytes(cache)}\n${n.fa()} برنامه‌ی پس‌زمینه بسته شد"
                onFinished()
                delay(4000)
                state = OrbState.Idle
                progress = 0f
                label = "با یک لمس گوشی رو بهینه کن"
            }
        }
        Spacer(Modifier.height(14.dp))
        T(label, 17.sp, FontWeight.SemiBold)
        result?.let {
            Spacer(Modifier.height(12.dp))
            GlassCard { T(it, 15.sp, align = TextAlign.Start) }
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickCard("🧹", "کش برنامه‌های دیگه", Modifier.weight(1f)) { onGo(1) }
            QuickCard("🌐", "تست اینترنت", Modifier.weight(1f)) { onGo(3) }
        }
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
    val scope = rememberCoroutineScope()
    var own by remember { mutableLongStateOf(Cleaner.ownCacheSize(ctx)) }
    var access by remember { mutableStateOf(Cleaner.hasUsageAccess(ctx)) }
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
    }
    LaunchedEffect(access) { if (access) scan() }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard {
            Column {
                T("کش خود برنامه", 15.sp)
                T(fmtBytes(own), 30.sp, FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                GlassButton("پاک کن", accent = Color(0xFF3DDC84)) {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { Cleaner.clearOwn(ctx) }
                        own = Cleaner.ownCacheSize(ctx)
                        Toast.makeText(ctx, "${fmtBytes(freed)} پاک شد", Toast.LENGTH_SHORT).show()
                        onChanged()
                    }
                }
            }
        }

        GlassCard {
            Column {
                T("کش برنامه‌های دیگه", 15.sp)
                Spacer(Modifier.height(6.dp))
                if (!access) {
                    T(
                        "اندروید اجازه نمی‌ده برنامه‌ها کش همدیگه رو پاک کنن، ولی من می‌تونم نشونت بدم کدوم برنامه چقدر کش داره و تا صفحه‌ی پاک کردنش ببرمت. برای دیدن حجم‌ها باید «دسترسی به اطلاعات مصرف» رو برای پَر روشن کنی.",
                        14.sp, FontWeight.Normal
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassButton("روشن کردن دسترسی") {
                        ctx.openSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                } else if (scanning || apps == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                        T("در حال اسکن…")
                    }
                } else {
                    val list = apps.orEmpty()
                    T(fmtBytes(list.sumOf { it.bytes }), 30.sp, FontWeight.Bold)
                    T("روی هر برنامه بزن ← «حافظه» ← «پاک کردن کش»", 13.sp, FontWeight.Normal)
                    Spacer(Modifier.height(8.dp))
                    list.take(10).forEach { a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    ctx.openSafely(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                                    )
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            T(a.label, 15.sp)
                            T(fmtBytes(a.bytes), 14.sp, FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    GlassButton("اسکن دوباره", accent = Color(0xFF3DDC84)) { scan() }
                }
            }
        }

        GlassCard {
            Column {
                T("حافظه‌ی گوشی", 15.sp)
                Spacer(Modifier.height(4.dp))
                T("برای دیدن فایل‌های بزرگ و پاک کردنشون، صفحه‌ی حافظه‌ی خود اندروید رو باز کن.", 14.sp, FontWeight.Normal)
                Spacer(Modifier.height(10.dp))
                GlassButton("باز کردن حافظه") {
                    ctx.openSafely(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
                }
            }
        }
    }
}

// ═════════════════════ سرعت ═════════════════════

@Composable
fun BoostTab(mem: app.par.engine.Mem, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val used by animateFloatAsState(1f - mem.freeRatio, tween(700), label = "ram")

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard {
            Column {
                T("رم در حال استفاده", 15.sp)
                T("٪${(used * 100).toInt().fa()}", 40.sp, FontWeight.Light)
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
                            .background(
                                androidx.compose.ui.graphics.lerp(Color(0xFF3DDC84), Color(0xFFFF6B4A), used)
                            )
                    )
                }
                Spacer(Modifier.height(6.dp))
                T("${fmtBytes(mem.total - mem.avail)} از ${fmtBytes(mem.total)}", 13.sp, FontWeight.Normal)
                Spacer(Modifier.height(12.dp))
                GlassButton(if (busy) "صبر کن…" else "آزادسازی رم", enabled = !busy) {
                    scope.launch {
                        busy = true
                        val before = Booster.mem(ctx).avail
                        val n = withContext(Dispatchers.IO) { Booster.boost(ctx) }
                        delay(900)
                        val freed = (Booster.mem(ctx).avail - before).coerceAtLeast(0L)
                        busy = false
                        onChanged()
                        Toast.makeText(ctx, "${n.fa()} برنامه بسته شد • ${fmtBytes(freed)} آزاد شد", Toast.LENGTH_LONG).show()
                    }
                }
                Spacer(Modifier.height(6.dp))
                T("اندروید بعضی برنامه‌ها رو خودش دوباره باز می‌کنه، پس اثرش موقتیه.", 12.sp, FontWeight.Normal)
            }
        }

        GlassCard {
            Column {
                T("ترفند: گوشی رو «تندتر حس» کن", 15.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                T(
                    "توی گزینه‌های توسعه‌دهنده، سه تا «Animation scale» رو روی ۰٫۵× بذار. انیمیشن‌ها نصف زمان می‌گیرن و گوشی فرز‌تر می‌شه. (اگه گزینه‌های توسعه‌دهنده رو نداری، ۷ بار روی «شماره‌ی ساخت» توی «درباره‌ی گوشی» بزن.)",
                    14.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(10.dp))
                GlassButton("باز کردن تنظیمات") {
                    ctx.openSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                }
            }
        }

        GlassCard {
            Column {
                T("برنامه‌های سنگین", 15.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                T("برنامه‌هایی که کمتر استفاده می‌کنی ولی باتری و رم می‌خورن رو توی صفحه‌ی باتری ببین و حذف یا محدودشون کن.", 14.sp, FontWeight.Normal)
                Spacer(Modifier.height(10.dp))
                GlassButton("مصرف باتری") {
                    ctx.openSafely(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                }
            }
        }
    }
}

// ═════════════════════ اینترنت ═════════════════════

@Composable
fun NetTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var speed by remember { mutableDoubleStateOf(0.0) }
    var ping by remember { mutableIntStateOf(-2) } // -2 هنوز نسنجیده، -1 ناموفق
    var failed by remember { mutableStateOf(false) }
    val frac by animateFloatAsState((speed / 100.0).coerceIn(0.0, 1.0).toFloat(), tween(400), label = "gauge")

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(190.dp)) {
                        val stroke = 14.dp.toPx()
                        val inset = stroke / 2
                        val s = Size(size.width - stroke, size.height - stroke)
                        drawArc(Color.White.copy(alpha = 0.2f), 135f, 270f, false, Offset(inset, inset), s, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(Color(0xFFFFB800), 135f, 270f * frac, false, Offset(inset, inset), s, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        T(
                            if (speed > 0) String.format(java.util.Locale.US, "%.1f", speed).fa() else "—",
                            44.sp, FontWeight.Light
                        )
                        T("مگابیت بر ثانیه", 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkPill(
                        when {
                            ping >= 0 -> "پینگ ${ping.fa()} میلی‌ثانیه"
                            ping == -1 -> "پینگ: ناموفق"
                            else -> "پینگ: —"
                        }
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlassButton(if (running) "در حال تست…" else "شروع تست", enabled = !running) {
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
                    T("تست انجام نشد. اتصال اینترنتت رو چک کن.", 13.sp, FontWeight.Normal)
                }
            }
        }

        GlassCard {
            Column {
                T("DNS سریع‌تر", 15.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                T(
                    "هیچ برنامه‌ای واقعاً سرعت دانلود اینترنت رو بیشتر نمی‌کنه (اون دست اپراتوره). ولی DNS بهتر باعث می‌شه سایت‌ها و برنامه‌ها زودتر باز شن. با دکمه‌ی زیر آدرس کپی می‌شه؛ توی تنظیمات «DNS خصوصی» رو پیدا کن، «نام میزبان ارائه‌دهنده» رو انتخاب کن و بچسبون.",
                    14.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(10.dp))
                DnsRow("Cloudflare", "one.one.one.one")
                Spacer(Modifier.height(8.dp))
                DnsRow("Google", "dns.google")
            }
        }
    }
}

@Composable
private fun DnsRow(name: String, host: String) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            T(name, 15.sp, FontWeight.SemiBold)
            T(host, 12.sp, FontWeight.Normal)
        }
        GlassButton("کپی و باز کردن") {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("dns", host))
            Toast.makeText(ctx, "کپی شد: $host", Toast.LENGTH_SHORT).show()
            ctx.openSafely(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }
    }
}
