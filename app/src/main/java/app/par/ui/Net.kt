package app.par.ui

import android.app.Activity
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.DnsBench
import app.par.engine.DnsResult
import app.par.engine.NetTest
import app.par.engine.ParVpnService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NetTab() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Pop(0) { SpeedCard() }
        Pop(1) { DnsCard() }
    }
}

// ═════════════════ تست سرعت: کارت تیره با نمودار خطی درخشان ═════════════════

@Composable
private fun SpeedCard() {
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableIntStateOf(0) } // 0 آماده ، 1 پینگ ، 2 دانلود ، 3 تموم
    var speed by remember { mutableDoubleStateOf(0.0) }
    var ping by remember { mutableIntStateOf(-2) }
    var jitter by remember { mutableIntStateOf(-1) }
    val samples = remember { mutableStateListOf<Float>() }
    val shown by animateFloatAsState(speed.toFloat(), tween(300), label = "spd")

    fun start() {
        if (phase == 1 || phase == 2) return
        scope.launch {
            speed = 0.0; ping = -2; jitter = -1; samples.clear()
            phase = 1
            val p = NetTest.ping()
            if (p != null) { ping = p[0]; jitter = p[1] } else ping = -1
            phase = 2
            val r = NetTest.download {
                speed = it
                samples.add(it.toFloat())
                if (samples.size > 60) samples.removeAt(0)
            }
            if (r < 0) { speed = 0.0; phase = 0 } else { speed = r; phase = 3 }
        }
    }

    val dark = Color(0xFF1B1C21)
    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(38.dp), brush = Brush.verticalGradient(listOf(Color(0xFF30313A), Color(0xFF16171B))), pad = 20) {
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, null, tint = Orange, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        T(tr(fa, "سرعت اینترنت", "Internet speed"), 15.sp, FontWeight.SemiBold, Color.White)
                    }
                    Spacer(Modifier.height(6.dp))
                    T(
                        when {
                            phase == 3 || speed > 0 -> num(fa, shown / 8.0, 1)
                            phase == 1 || phase == 2 -> "…"
                            else -> "—"
                        },
                        64.sp, FontWeight.Light, Color.White
                    )
                    T(tr(fa, "مگابایت بر ثانیه", "MB/s") + (if (speed > 0) "  •  " + num(fa, shown.toDouble(), 1) + " Mbps" else ""), 13.sp, FontWeight.Medium, Color(0xFF9A9AA4))
                }
                RoundBtn(Icons.Rounded.PlayArrow, size = 64, enabled = phase != 1 && phase != 2) { start() }
            }
            Spacer(Modifier.height(14.dp))
            SpeedChart(samples.toList(), running = phase == 1 || phase == 2)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniChip(
                    when {
                        ping >= 0 -> num(fa, ping) + " ms"
                        ping == -1 -> "✕"
                        else -> "— ms"
                    }
                )
                if (jitter >= 0) MiniChip("± " + num(fa, jitter))
            }
        }
    }
}

@Composable
private fun MiniChip(text: String) {
    Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 14.dp, vertical = 7.dp)) {
        T(text, 12.sp, FontWeight.SemiBold, Color(0xFFD6D3CD))
    }
}

/** نمودار نرم با درخشش نارنجی و نقطه‌ی سر خط */
@Composable
private fun SpeedChart(data: List<Float>, running: Boolean) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "chart")
    val ph by inf.animateFloat(
        0f, 6.283f,
        androidx.compose.animation.core.infiniteRepeatable(tween(2600, easing = androidx.compose.animation.core.LinearEasing)),
        label = "ph"
    )
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val w = size.width
        val h = size.height
        val pts: List<Offset> =
            if (data.size < 2) {
                // خط تزئینی ملایم تا وقتی داده نیومده
                (0..40).map { i ->
                    val x = w * i / 40f
                    Offset(x, h * 0.62f - (if (running) 18f else 8f) * kotlin.math.sin(i * 0.35f + ph))
                }
            } else {
                val mx = maxOf(10f, data.max()) * 1.1f
                data.mapIndexed { i, v -> Offset(w * i / (data.size - 1), h - (v / mx) * (h - 14f) - 6f) }
            }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val mx = (pts[i - 1].x + pts[i].x) / 2
                val my = (pts[i - 1].y + pts[i].y) / 2
                quadraticBezierTo(pts[i - 1].x, pts[i - 1].y, mx, my)
            }
            lineTo(pts.last().x, pts.last().y)
        }
        val area = Path().apply {
            addPath(path); lineTo(pts.last().x, h); lineTo(pts[0].x, h); close()
        }
        val live = data.size >= 2
        drawPath(area, Brush.verticalGradient(listOf(Orange.copy(alpha = if (live) 0.35f else 0.12f), Color.Transparent)))
        drawPath(path, Orange.copy(alpha = 0.25f), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, Orange, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        if (live) {
            drawCircle(Orange.copy(alpha = 0.3f), 11.dp.toPx(), pts.last())
            drawCircle(Color.White, 5.dp.toPx(), pts.last())
        }
    }
}

// ═════════════════ DNS هوشمند ═════════════════

@Composable
private fun DnsCard() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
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
    val prog = if (rows.isEmpty()) 0f else doneCount / rows.size.toFloat()
    val busy = phase == 1 || phase == 2

    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), pad = 18) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Dns, null, tint = Orange, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                val a = active
                if (a != null) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Good))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        T(a.name, 15.sp, FontWeight.Bold)
                        if (before >= 0 && after >= 0) T(num(fa, before) + " → " + num(fa, after) + " ms", 12.sp, FontWeight.Normal, pal.sub)
                    }
                    RoundBtn(Icons.Rounded.Close, size = 44, bg = Bad.copy(alpha = 0.9f)) {
                        ParVpnService.stop(ctx)
                        Toast.makeText(ctx, tr(fa, "به DNS عادی برگشت", "Back to default DNS"), Toast.LENGTH_SHORT).show()
                    }
                    Spacer(Modifier.width(8.dp))
                } else {
                    Column(Modifier.weight(1f)) {
                        T(tr(fa, "DNS هوشمند", "Smart DNS"), 16.sp, FontWeight.Bold)
                        T(tr(fa, "سریع‌ترین DNS رو پیدا می‌کنم و وصل می‌شم", "I find the fastest DNS and connect"), 12.sp, FontWeight.Normal, pal.sub)
                    }
                }
                RoundBtn(Icons.Rounded.PlayArrow, size = 52, enabled = !busy) { run() }
            }
            Spacer(Modifier.height(10.dp))
            InfoRow(
                "", tr(fa,
                    "میرزا DNSهای معروف رو تست می‌کنه، سریع‌ترین رو پیدا می‌کنه و خودش وصل می‌شه. فقط درخواست‌های DNS از یه VPN داخلی رد می‌شن. روی هر ردیف بزنی به همون وصل می‌شی. 🚫 یعنی جوابش صفحه‌ی فیلترینگ بود.",
                    "Mirza tests famous DNS servers, finds the fastest and connects by itself. Only DNS requests go through an on-device VPN. Tap a row to connect to it. 🚫 = it answered with a block page.")
            )
            if (busy) {
                Spacer(Modifier.height(10.dp))
                Bar(prog)
            }
            if (rows.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val shown = if (phase == 3) rows.sortedWith(compareBy<DnsResult>({ if (it.ms < 0) 1 else 0 }, { it.ms })) else rows.toList()
                val maxMs = maxOf(200, shown.maxOfOrNull { it.ms } ?: 0)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    shown.forEach { r ->
                        val frac = when {
                            r.ms >= 0 -> 1f - r.ms / maxMs.toFloat()
                            r.ms == -2 -> 0.12f
                            else -> 0f
                        }
                        FillPill(
                            label = (if (winner?.provider?.name == r.provider.name) "★ " else "") + r.provider.name + (if (r.poisoned > 0) " 🚫" else ""),
                            value = when { r.ms >= 0 -> num(fa, r.ms) + " ms"; r.ms == -2 -> "…"; else -> "✕" },
                            frac = frac,
                            trailing = if (active?.name == r.provider.name) Icons.Rounded.Check else null
                        ) { if (r.ms >= 0) connectOrAsk(r) }
                    }
                }
            }
        }
    }
}
