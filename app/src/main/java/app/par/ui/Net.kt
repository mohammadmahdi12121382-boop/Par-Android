package app.par.ui

import android.app.Activity
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.DnsBench
import app.par.engine.DnsResult
import app.par.engine.NetTest
import app.par.engine.ParVpnService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val Teal = Color(0xFF5EEAD4)
private val Violet = Color(0xFFA78BFA)
private val Pink = Color(0xFFFF7AC6)
private val Gold = Color(0xFFFFB800)
private val Mint = Color(0xFF3DDC84)

@Composable
fun NetTab() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SpeedCard()
        DnsCard()
    }
}

// ═════════════════ تست سرعت ═════════════════

@Composable
private fun SpeedCard() {
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableIntStateOf(0) } // 0 آماده ، 1 پینگ ، 2 دانلود ، 3 تموم
    var speed by remember { mutableDoubleStateOf(0.0) }
    var ping by remember { mutableIntStateOf(-2) }
    var jitter by remember { mutableIntStateOf(-1) }
    var failed by remember { mutableStateOf(false) }

    fun start() {
        if (phase == 1 || phase == 2) return
        scope.launch {
            failed = false; speed = 0.0; ping = -2; jitter = -1
            phase = 1
            val p = NetTest.ping()
            if (p != null) { ping = p[0]; jitter = p[1] } else ping = -1
            phase = 2
            val r = NetTest.download { speed = it }
            if (r < 0) {
                failed = true; speed = 0.0; phase = 0
            } else {
                speed = r; phase = 3
            }
        }
    }

    val caption = when (phase) {
        1 -> tr(fa, "در حال سنجش پینگ…", "Checking ping…")
        2 -> tr(fa, "در حال سنجش دانلود…", "Measuring download…")
        3 -> when {
            speed < 5 -> tr(fa, "آهسته 🐢", "Slow 🐢")
            speed < 25 -> tr(fa, "معمولی 🙂", "Okay 🙂")
            speed < 80 -> tr(fa, "سریع 🚀", "Fast 🚀")
            else -> tr(fa, "خیلی سریع ⚡", "Super fast ⚡")
        }
        else -> tr(fa, "برای شروع بزن", "Tap to start")
    }

    GlassCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(tr(fa, "سرعت اینترنت", "Internet speed"), 16.sp, FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            SpeedGauge(speed, phase, caption) { start() }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DarkPill(
                    when {
                        ping >= 0 -> tr(fa, "پینگ ", "Ping ") + num(fa, ping) + tr(fa, " میلی‌ثانیه", " ms")
                        ping == -1 -> tr(fa, "پینگ: ناموفق", "Ping: failed")
                        else -> tr(fa, "پینگ: —", "Ping: —")
                    }
                )
                if (jitter >= 0) DarkPill(tr(fa, "نوسان ", "Jitter ") + num(fa, jitter) + tr(fa, " میلی‌ثانیه", " ms"))
            }
            Spacer(Modifier.height(12.dp))
            GlassButton(
                if (phase == 1 || phase == 2) tr(fa, "در حال تست…", "Testing…") else tr(fa, "شروع تست", "Start test"),
                enabled = phase != 1 && phase != 2
            ) { start() }
            if (failed) {
                Spacer(Modifier.height(8.dp))
                T(
                    tr(fa, "به سرورهای تست وصل نشد. اینترنتت رو چک کن (ممکنه روی شبکه‌ات بسته باشن).",
                        "Couldn't reach the test servers. Check your connection (they may be blocked on your network)."),
                    13.sp, FontWeight.Normal, align = TextAlign.Center
                )
            }
        }
    }
}

/** گیج رنگی با درخشش، عقربه‌ی نرم و حلقه‌ی چرخان وقتی در حال سنجشه */
@Composable
private fun SpeedGauge(value: Double, phase: Int, caption: String, onClick: () -> Unit) {
    val fa = LocalFa.current
    val running = phase == 1 || phase == 2
    val frac by animateFloatAsState(
        sqrt((value / 100.0).coerceIn(0.0, 1.0)).toFloat(),
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow), label = "gauge"
    )
    val shown by animateFloatAsState(value.toFloat(), tween(350), label = "num")
    val inf = rememberInfiniteTransition(label = "gi")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    val breathe by inf.animateFloat(
        0.5f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe"
    )

    Box(
        Modifier
            .size(250.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 18.dp.toPx()
            val pad = stroke / 2 + 16.dp.toPx()
            val tl = Offset(pad, pad)
            val sz = Size(size.width - pad * 2, size.height - pad * 2)
            val cx = size.width / 2
            val cy = size.height / 2
            val r = sz.width / 2

            // تیک‌های دور گیج
            for (i in 0..27) {
                val a = Math.toRadians(135.0 + 270.0 * i / 27)
                val r1 = r + stroke / 2 + 5.dp.toPx()
                val r2 = r1 + (if (i % 3 == 0) 8 else 4).dp.toPx()
                drawLine(
                    Color.White.copy(alpha = if (i / 27f <= frac) 0.7f else 0.28f),
                    Offset(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1),
                    Offset(cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2),
                    strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round
                )
            }
            // حلقه‌ی نرم و نفس‌کش داخلی
            drawCircle(
                Brush.radialGradient(listOf(Violet.copy(alpha = 0.22f * breathe), Color.Transparent), Offset(cx, cy), r),
                r, Offset(cx, cy)
            )
            // مسیر خالی
            drawArc(Color.White.copy(alpha = 0.16f), 135f, 270f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
            // درخشش
            if (frac > 0.001f) {
                drawArc(Pink.copy(alpha = 0.10f), 135f, 270f * frac, false, tl, sz, style = Stroke(stroke * 2.2f, cap = StrokeCap.Round))
                drawArc(Violet.copy(alpha = 0.10f), 135f, 270f * frac, false, tl, sz, style = Stroke(stroke * 1.6f, cap = StrokeCap.Round))
            }
            // قوس رنگی
            val brush = Brush.linearGradient(listOf(Teal, Violet, Pink), Offset(0f, size.height), Offset(size.width, 0f))
            if (frac > 0.001f) {
                drawArc(brush, 135f, 270f * frac, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            // حلقه‌ی چرخان وقتی هنوز عددی نیومده
            if (running && frac < 0.02f) {
                drawArc(Color.White.copy(alpha = 0.75f), spin, 50f, false, tl, sz, style = Stroke(stroke * 0.55f, cap = StrokeCap.Round))
            }
            // دکمه‌ی درخشان سر قوس
            if (frac > 0.001f || running) {
                val a = Math.toRadians(135.0 + 270.0 * frac)
                val p = Offset(cx + cos(a).toFloat() * r, cy + sin(a).toFloat() * r)
                drawCircle(Color.White.copy(alpha = 0.25f), 18.dp.toPx(), p)
                drawCircle(Color.White, 9.dp.toPx(), p)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T(
                when {
                    phase == 3 || value > 0 -> num(fa, shown.toDouble(), 1)
                    running -> "…"
                    else -> "—"
                },
                54.sp, FontWeight.Light
            )
            T(tr(fa, "مگابیت بر ثانیه", "Mbps"), 13.sp)
            Spacer(Modifier.height(4.dp))
            T(caption, 14.sp, FontWeight.SemiBold)
        }
    }
}

// ═════════════════ DNS هوشمند ═════════════════

@Composable
private fun DnsCard() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val active by ParVpnService.active.collectAsState()
    var phase by remember { mutableIntStateOf(0) } // 0 آماده ، 1 دریافت لیست ، 2 تست ، 3 تموم
    val rows = remember { mutableStateListOf<DnsResult>() }
    var winner by remember { mutableStateOf<DnsResult?>(null) }
    var before by remember { mutableIntStateOf(-1) }
    var after by remember { mutableIntStateOf(-1) }
    var pending by remember { mutableStateOf<DnsResult?>(null) }

    fun connect(r: DnsResult) {
        ParVpnService.start(ctx, r.provider.name, r.provider.ips)
        after = -1
        scope.launch {
            delay(1500)
            after = DnsBench.systemLookupMs()
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val p = pending
        pending = null
        if (res.resultCode == Activity.RESULT_OK && p != null) connect(p)
        else Toast.makeText(ctx, tr(fa, "اجازه داده نشد", "Permission not granted"), Toast.LENGTH_SHORT).show()
    }

    /** اولین بار اندروید یه اجازه‌ی VPN می‌خواد؛ بعدش مستقیم وصل می‌شه. */
    fun connectOrAsk(r: DnsResult) {
        val i = VpnService.prepare(ctx)
        if (i == null) connect(r) else {
            pending = r
            consent.launch(i)
        }
    }

    fun run() {
        if (phase == 1 || phase == 2) return
        scope.launch {
            phase = 1
            rows.clear(); winner = null; after = -1
            val list = DnsBench.loadList()
            if (active == null) before = DnsBench.systemLookupMs()
            rows.addAll(list.map { DnsResult(it, -2, 0, 0) })
            phase = 2
            val results = DnsBench.testAll(list) { r ->
                val i = rows.indexOfFirst { it.provider.name == r.provider.name }
                if (i >= 0) rows[i] = r
            }
            val best = DnsBench.best(results)
            winner = best
            phase = 3
            if (best != null) connectOrAsk(best)
            else Toast.makeText(ctx, tr(fa, "هیچ DNS جواب نداد", "No DNS answered"), Toast.LENGTH_LONG).show()
        }
    }

    val doneCount = rows.count { it.ms != -2 }
    val prog by animateFloatAsState(if (rows.isEmpty()) 0f else doneCount / rows.size.toFloat(), tween(400), label = "dnsprog")

    GlassCard {
        Column {
            T(tr(fa, "DNS هوشمند ✨", "Smart DNS ✨"), 16.sp, FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            T(
                tr(fa,
                    "پَر DNSهای معروف رو تست می‌کنه، سریع‌ترین رو پیدا می‌کنه و خودش وصل می‌شه. فقط درخواست‌های DNS از یه VPN داخلی رد می‌شن؛ بقیه‌ی اینترنتت دست‌نخورده می‌مونه. اندروید یه آیکون کلید نشون می‌ده.",
                    "Par tests famous public DNS servers, finds the fastest and connects by itself. Only DNS requests pass through an on-device VPN; the rest of your internet is untouched. Android shows a key icon."),
                13.sp, FontWeight.Normal
            )
            Spacer(Modifier.height(10.dp))

            // وضعیت اتصال
            val a = active
            if (a != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Mint.copy(alpha = 0.22f))
                        .padding(14.dp)
                ) {
                    Column {
                        T("✅ " + tr(fa, "وصله: ", "Connected: ") + a.name, 16.sp, FontWeight.Bold)
                        if (before >= 0 && after >= 0) {
                            Spacer(Modifier.height(4.dp))
                            T(
                                tr(fa, "زمان جواب DNS: ", "DNS answer time: ") + num(fa, before) + " → " + num(fa, after) + tr(fa, " میلی‌ثانیه", " ms"),
                                14.sp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        GlassButton(tr(fa, "قطع کردن", "Disconnect"), accent = Color(0xFFFF6B4A)) {
                            ParVpnService.stop(ctx)
                            Toast.makeText(ctx, tr(fa, "به DNS عادی برگشت", "Back to the default DNS"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            GlassButton(
                when (phase) {
                    1 -> tr(fa, "در حال دریافت لیست…", "Getting the list…")
                    2 -> tr(fa, "در حال تست ", "Testing ") + num(fa, doneCount) + "/" + num(fa, rows.size)
                    else -> if (a != null) tr(fa, "تست دوباره", "Test again") else tr(fa, "پیدا کردن سریع‌ترین و وصل شدن", "Find the fastest & connect")
                },
                accent = Mint, enabled = phase != 1 && phase != 2
            ) { run() }

            if (phase == 2) {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.2f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(prog.coerceIn(0.03f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Brush.horizontalGradient(listOf(Teal, Violet, Pink)))
                    )
                }
            }

            if (rows.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                val shown = if (phase == 3) {
                    rows.sortedWith(compareBy<DnsResult>({ if (it.ms < 0) 1 else 0 }, { it.ms }))
                } else rows.toList()
                val maxMs = maxOf(200, shown.maxOfOrNull { it.ms } ?: 0)
                shown.forEach { r ->
                    DnsRowItem(
                        r, isBest = winner?.provider?.name == r.provider.name, maxMs = maxMs,
                        isActive = active?.name == r.provider.name
                    ) { if (r.ms >= 0) connectOrAsk(r) }
                }
                Spacer(Modifier.height(6.dp))
                T(
                    tr(fa, "روی هر DNS بزنی، به همون وصل می‌شی. 🚫 یعنی جوابش صفحه‌ی فیلترینگ بود.",
                        "Tap any DNS to connect to it. 🚫 means it answered with a block page."),
                    12.sp, FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun DnsRowItem(r: DnsResult, isBest: Boolean, maxMs: Int, isActive: Boolean, onClick: () -> Unit) {
    val fa = LocalFa.current
    val inf = rememberInfiniteTransition(label = "pend")
    val pulse by inf.animateFloat(
        0.25f, 0.7f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "pulse"
    )
    val target = when {
        r.ms >= 0 -> (1f - r.ms / maxMs.toFloat()).coerceIn(0.08f, 1f)
        r.ms == -2 -> 0.35f
        else -> 0f
    }
    val frac by animateFloatAsState(target, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "bar")
    val barBrush = if (r.poisoned > 0) Brush.horizontalGradient(listOf(Color(0xFFFF6B4A), Pink))
    else Brush.horizontalGradient(listOf(Teal, Violet))

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isBest || isActive) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        T(
            when {
                isBest -> "🥇"
                r.ms == -2 -> "⏳"
                r.ms == -1 -> "✕"
                r.poisoned > 0 -> "🚫"
                else -> "•"
            },
            16.sp, modifier = Modifier.width(28.dp)
        )
        T(r.provider.name, 14.sp, if (isBest) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .width(84.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(frac.coerceAtLeast(0.001f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barBrush)
                    .let { if (r.ms == -2) it.background(Color.White.copy(alpha = pulse * 0.3f)) else it }
            )
        }
        T(
            when {
                r.ms >= 0 -> num(fa, r.ms) + tr(fa, " م‌ث", " ms")
                r.ms == -2 -> "…"
                else -> "—"
            },
            13.sp, FontWeight.SemiBold, modifier = Modifier.width(62.dp), align = TextAlign.End
        )
    }
}
