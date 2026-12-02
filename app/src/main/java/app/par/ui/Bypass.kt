package app.par.ui

import android.app.Activity
import android.content.Context
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.Carrier
import app.par.engine.ConfigSources
import app.par.engine.CrashLog
import app.par.engine.ProxyStore
import app.par.engine.ParProxyService
import app.par.engine.ProxyNode
import app.par.engine.ProxyResult
import app.par.engine.ProxyTester
import app.par.engine.XrayRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Teal = Color(0xFF5EEAD4)
private val Violet = Color(0xFFA78BFA)
private val Pink = Color(0xFFFF7AC6)
private val Mint = Color(0xFF3DDC84)

@Composable
fun BypassTab() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("par", Context.MODE_PRIVATE) }
    val active by ParProxyService.active.collectAsState()
    val failed by ParProxyService.failed.collectAsState()
    var carrier by remember { mutableStateOf(Carrier.byId(prefs.getString("carrier", null)) ?: Carrier.detect(ctx)) }
    var phase by remember { mutableIntStateOf(0) } // 0 آماده ، 1 دریافت ، 2 تأخیر ، 3 سرعت
    val rows = remember { mutableStateListOf<ProxyResult>() }
    var saved by remember { mutableStateOf(ProxyStore.load(ctx, carrier).let { ProxyStore.sorted(it) }) }
    var ytMs by remember { mutableIntStateOf(-3) }
    var pending by remember { mutableStateOf<ProxyNode?>(null) }
    var crash by remember { mutableStateOf(CrashLog.report(ctx)) }
    val ready = remember { XrayRunner.available(ctx) }
    val busy = phase != 0

    fun connect(n: ProxyNode) {
        ytMs = -3
        ParProxyService.start(ctx, n.name, n.outbound.toString())
        scope.launch {
            delay(2500)
            if (ParProxyService.active.value != null) {
                ytMs = withContext(Dispatchers.IO) { ProxyTester.probe(ParProxyService.PORT) }
            }
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val p = pending
        pending = null
        if (res.resultCode == Activity.RESULT_OK && p != null) connect(p)
        else Toast.makeText(ctx, tr(fa, "اجازه داده نشد", "Permission not granted"), Toast.LENGTH_SHORT).show()
    }

    fun connectOrAsk(n: ProxyNode) {
        val i = VpnService.prepare(ctx)
        if (i == null) connect(n) else {
            pending = n
            consent.launch(i)
        }
    }

    fun pickCarrier(c: Carrier) {
        if (busy) return
        carrier = c
        prefs.edit().putString("carrier", c.id).apply()
        saved = ProxyStore.sorted(ProxyStore.load(ctx, c))
        rows.clear()
    }

    /** fetch=true: کانفیگ‌های تازه می‌گیره؛ false: فقط ذخیره‌شده‌ها رو دوباره می‌سنجه */
    fun run(fetch: Boolean) {
        if (busy) return
        val c = carrier
        scope.launch {
            rows.clear(); ytMs = -3
            val nodes: List<ProxyNode>
            if (fetch) {
                phase = 1
                nodes = ConfigSources.fetchCandidates(96)
            } else nodes = saved.map { it.node }
            if (nodes.isEmpty()) {
                phase = 0
                Toast.makeText(ctx, tr(fa, "کانفیگی پیدا نشد؛ اینترنتت رو چک کن", "No configs found; check your internet"), Toast.LENGTH_LONG).show()
                return@launch
            }
            rows.addAll(nodes.map { ProxyResult(it, -2) })
            phase = 2
            val res = ProxyTester.testAll(ctx, nodes) { r ->
                val i = rows.indexOfFirst { it.node.key == r.node.key }
                if (i >= 0) rows[i] = r
            }
            saved = ProxyStore.merge(ctx, c, res, keepOld = fetch)
            // مرحله‌ی دوم: سرعت واقعی ۸ تای برتر
            val top = ProxyStore.sorted(res).filter { it.ms >= 0 }.take(8)
            if (top.isNotEmpty()) {
                phase = 3
                val sp = ProxyTester.speedTop(ctx, top) { r ->
                    val i = rows.indexOfFirst { it.node.key == r.node.key }
                    if (i >= 0) rows[i] = r
                }
                val all = res.map { r -> sp.firstOrNull { it.node.key == r.node.key } ?: r }
                saved = ProxyStore.merge(ctx, c, all, keepOld = fetch)
            }
            rows.clear()
            phase = 0
            val best = saved.firstOrNull { it.ms >= 0 }
            if (best != null) connectOrAsk(best.node)
            else Toast.makeText(ctx, tr(fa, "هیچ کانفیگی یوتیوب رو باز نکرد", "No config could open YouTube"), Toast.LENGTH_LONG).show()
        }
    }

    val doneCount = rows.count { it.ms != -2 }
    val prog by animateFloatAsState(if (rows.isEmpty()) 0f else doneCount / rows.size.toFloat(), tween(400), label = "bprog")

    GlassCard {
        Column {
            T(tr(fa, "دور زدن تحریم 🌍", "Bypass restrictions 🌍"), 16.sp, FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            T(
                tr(fa,
                    "پَر کانفیگ‌های رایگان رو می‌گیره، روی اینترنت خودت با یوتیوب (تأخیر + سرعت دانلود واقعی) تست می‌کنه و بهترین‌ها رو برای هر اپراتور جدا ذخیره می‌کنه؛ دفعه‌ی بعد لازم نیست دوباره جستجو کنی.",
                    "Par fetches free configs, tests them on your connection with YouTube (latency + real download speed) and saves the best ones per carrier, so you don't need to search again next time."),
                13.sp, FontWeight.Normal
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFFFB800).copy(alpha = 0.22f)).padding(12.dp)
            ) {
                T(
                    tr(fa,
                        "⚠️ کانفیگ‌های رایگان عمومی ناشناسن و صاحب‌شون می‌تونه ترافیکت رو ببینه. برای بانک، ایمیل مهم و حساب‌های حساس ازش استفاده نکن.",
                        "⚠️ Free public configs are run by unknown people who can see your traffic. Don't use them for banking, important email or sensitive accounts."),
                    12.sp, FontWeight.Normal
                )
            }
            Spacer(Modifier.height(10.dp))

            val cr = crash
            if (cr != null) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFF6B4A).copy(alpha = 0.25f)).padding(12.dp)
                ) {
                    Column {
                        T(tr(fa, "دفعه‌ی قبل برنامه موقع اتصال بسته شد. این متن رو برای من بفرست:", "The app closed while connecting last time. Send me this text:"), 12.sp, FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        T(cr.take(900), 10.sp, FontWeight.Normal)
                        Spacer(Modifier.height(6.dp))
                        T(tr(fa, "بستن پیام", "Dismiss"), 12.sp, FontWeight.Bold,
                            modifier = Modifier.clickable { CrashLog.clear(ctx); crash = null })
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (!ready) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFFFF6B4A).copy(alpha = 0.25f)).padding(14.dp)
                ) {
                    T(
                        tr(fa,
                            "این نسخه‌ی ساخته‌شده موتور اتصال رو ندارد (ساختش توی GitHub Actions ناموفق بود). لاگ ساخت رو برای من بفرست تا درستش کنم.",
                            "This build doesn't include the connection engine (it failed to build in GitHub Actions). Send me the build log and I'll fix it."),
                        13.sp
                    )
                }
                return@Column
            }

            // انتخاب اپراتور
            T(tr(fa, "اینترنت شما:", "Your internet:"), 12.sp, FontWeight.Normal)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Carrier.values().forEach { c ->
                    val sel = c == carrier
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) Color.White else Color.White.copy(alpha = 0.16f))
                            .clickable { pickCarrier(c) }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        T(tr(fa, c.fa, c.en), 11.sp, FontWeight.SemiBold,
                            color = if (sel) Color(0xFF1E4D2B) else Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            val a = active
            if (a != null) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Mint.copy(alpha = 0.22f)).padding(14.dp)
                ) {
                    Column {
                        T("✅ " + tr(fa, "وصله: ", "Connected: ") + a, 15.sp, FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        T(
                            when {
                                ytMs == -3 -> tr(fa, "در حال بررسی یوتیوب…", "Checking YouTube…")
                                ytMs >= 0 -> tr(fa, "یوتیوب باز شد در ", "YouTube opened in ") + num(fa, ytMs) + tr(fa, " میلی‌ثانیه", " ms")
                                else -> tr(fa, "یوتیوب جواب نداد؛ یکی دیگه رو از لیست بزن", "YouTube didn't respond; pick another from the list")
                            }, 14.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        GlassButton(tr(fa, "قطع کردن", "Disconnect"), accent = Color(0xFFFF6B4A)) {
                            ParProxyService.stop(ctx)
                            Toast.makeText(ctx, tr(fa, "قطع شد", "Disconnected"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            } else if (failed) {
                T(tr(fa, "اتصال برقرار نشد؛ یکی دیگه رو امتحان کن.", "Couldn't connect; try another one."), 13.sp)
                Spacer(Modifier.height(8.dp))
            }

            val best = saved.firstOrNull { it.ms >= 0 }
            if (best != null && a == null) {
                GlassButton(tr(fa, "وصل شدن به بهترین ذخیره‌شده", "Connect to best saved"), accent = Mint, enabled = !busy) {
                    connectOrAsk(best.node)
                }
                Spacer(Modifier.height(8.dp))
            }
            GlassButton(
                when (phase) {
                    1 -> tr(fa, "در حال دریافت کانفیگ‌ها…", "Getting configs…")
                    2 -> tr(fa, "تست تأخیر ", "Latency ") + num(fa, doneCount) + "/" + num(fa, rows.size)
                    3 -> tr(fa, "اندازه‌گیری سرعت دانلود…", "Measuring download speed…")
                    else -> tr(fa, "جستجوی کانفیگ جدید", "Search new configs")
                },
                accent = Violet, enabled = !busy
            ) { run(true) }
            if (saved.isNotEmpty() && !busy) {
                Spacer(Modifier.height(8.dp))
                GlassButton(tr(fa, "تست دوباره‌ی ذخیره‌شده‌ها", "Re-test saved"), accent = Teal) { run(false) }
            }

            if (phase == 2) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.2f))) {
                    Box(
                        Modifier.fillMaxWidth(prog.coerceIn(0.03f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp))
                            .background(Brush.horizontalGradient(listOf(Teal, Violet, Pink)))
                    )
                }
            }

            // در حال تست: ردیف‌های زنده (فقط سالم‌ها/در انتظار)؛ وگرنه لیست ذخیره‌شده
            val shown: List<ProxyResult> =
                if (busy && rows.isNotEmpty()) ProxyStore.sorted(rows.toList()).filter { it.ms != -1 }.take(14)
                else saved.take(15)
            if (shown.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                T(
                    if (busy) tr(fa, "نتیجه‌ی زنده", "Live results")
                    else tr(fa, "ذخیره‌شده برای ", "Saved for ") + tr(fa, carrier.fa, carrier.en),
                    12.sp, FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                val maxMs = maxOf(2000, shown.maxOfOrNull { it.ms } ?: 0)
                shown.forEachIndexed { idx, r ->
                    BypassRow(r, idx == 0 && !busy, maxMs, a == r.node.name) {
                        if (r.ms >= 0 && !busy) connectOrAsk(r.node)
                    }
                }
                Spacer(Modifier.height(6.dp))
                T(
                    tr(fa, "روی هر کدوم بزنی به همون وصل می‌شی. بالاتر = سریع‌تر.",
                        "Tap any one to connect to it. Higher = faster."),
                    12.sp, FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun BypassRow(r: ProxyResult, isBest: Boolean, maxMs: Int, isActive: Boolean, onClick: () -> Unit) {
    val fa = LocalFa.current
    val inf = rememberInfiniteTransition(label = "bpend")
    val pulse by inf.animateFloat(
        0.25f, 0.7f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "bpulse"
    )
    val target = when {
        r.ms >= 0 && r.mbps > 0 -> (r.mbps / 20.0).toFloat().coerceIn(0.1f, 1f)
        r.ms >= 0 -> (0.6f * (1f - r.ms / maxMs.toFloat())).coerceIn(0.06f, 0.6f)
        r.ms == -2 -> 0.35f
        else -> 0f
    }
    val frac by animateFloatAsState(target, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "bbar")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (isBest || isActive) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = r.ms >= 0, onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(92.dp)) {
            T((if (isBest) "🏆 " else "") + r.node.proto.uppercase(), 13.sp, FontWeight.SemiBold)
            T(r.node.name.take(14), 10.sp, FontWeight.Normal)
        }
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.15f))) {
            if (frac > 0f) {
                Box(
                    Modifier.fillMaxWidth(frac).height(8.dp).clip(RoundedCornerShape(4.dp))
                        .background(
                            if (r.ms == -2) Brush.horizontalGradient(listOf(Color.White.copy(alpha = pulse), Color.White.copy(alpha = pulse)))
                            else Brush.horizontalGradient(listOf(Teal, Violet))
                        )
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
            T(
                when {
                    r.ms >= 0 && r.mbps > 0 -> num(fa, r.mbps, 1) + " Mbps"
                    r.ms >= 0 -> num(fa, r.ms) + tr(fa, " م‌ث", " ms")
                    r.ms == -2 -> "…"
                    else -> "✕"
                }, 12.sp
            )
        }
    }
}
