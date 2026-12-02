package app.par.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.AppUse
import app.par.engine.Automator
import app.par.engine.Booster
import app.par.engine.Cleaner
import app.par.engine.Mem
import app.par.engine.Protect
import app.par.engine.Usage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin

/** سرعت و باتری: نمودار میله‌ای گرد (مثل صفحه‌ی شارژ ساعت) + لیست برنامه‌های پرمصرف */
@Composable
fun BoostTab(mem: Mem, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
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
                heavy = it.first; idle = it.second
            }
        }
    }
    OnResume {
        access = Cleaner.hasUsageAccess(ctx)
        auto = Automator.isEnabled(ctx)
    }
    LaunchedEffect(access, running) { if (access && !running) load() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AutoProgress()

        // نمودار میله‌ای رم
        Pop(0) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), pad = 20) {
                Column {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            T(tr(fa, "رم در حال استفاده", "RAM in use"), 15.sp, FontWeight.SemiBold, pal.sub)
                            T(pct(fa, (used * 100).toInt()), 60.sp, FontWeight.Light)
                            T(fmtBytes(mem.total - mem.avail, fa) + " / " + fmtBytes(mem.total, fa), 12.sp, FontWeight.Normal, pal.sub)
                        }
                        RoundBtn(Icons.Rounded.Bolt, size = 60, enabled = !busy) {
                            scope.launch {
                                busy = true
                                val before = Booster.mem(ctx).avail
                                val n = withContext(Dispatchers.IO) { Booster.boost(ctx) }
                                delay(900)
                                val freed = (Booster.mem(ctx).avail - before).coerceAtLeast(0L)
                                busy = false
                                onChanged()
                                Toast.makeText(ctx, num(fa, n) + " • " + fmtBytes(freed, fa), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    BarsChart(used)
                }
            }
        }

        Pop(1) { AutoModeRow(auto) }

        // باتری
        Pop(2) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(32.dp), pad = 16) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BatteryChargingFull, null, tint = Orange, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(8.dp))
                        T(tr(fa, "برنامه‌های پرمصرف", "Heavy apps"), 15.sp, FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        val h = heavy.orEmpty()
                        val targets = h.filter { it.pkg !in prot }
                        RoundBtn(Icons.Rounded.BatteryChargingFull, size = 42, bg = pal.card2, tint = Orange) {
                            ctx.openSafely(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                        }
                        Spacer(Modifier.width(8.dp))
                        RoundBtn(Icons.Rounded.Stop, size = 42, enabled = !running && access && targets.isNotEmpty()) {
                            runJobs(ctx, fa, targets.map { Automator.Job(Automator.Kind.FORCE_STOP, it.pkg, it.label) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    InfoRow(
                        "", tr(fa,
                            "برنامه‌های پرمصرف ۲۴ ساعت اخیر. قفل 🔒 یعنی محافظت‌شده: هیچ‌وقت بسته نمی‌شه و نوتیفش (مثلاً تلگرام) قطع نمی‌شه. دکمه‌ی توقف بقیه رو می‌بنده؛ برنامه‌ی متوقف‌شده تا بازش نکنی نوتیف نمی‌ده. اندروید آمار دقیق باتری هر برنامه رو نمی‌ده، پس «مدت استفاده» ملاکه.",
                            "Most used in the last 24h. 🔒 = protected: never stopped, its notifications (e.g. Telegram) keep coming. The stop button closes the rest; a stopped app sends no notifications until opened. Android doesn't expose exact per-app battery, so screen time is used.")
                    )
                    Spacer(Modifier.height(6.dp))
                    if (!access) {
                        Row(
                            Modifier.fillMaxWidth().clip(CircleShape).background(pal.card2)
                                .clickable { ctx.openSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = Orange, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            T(tr(fa, "دسترسی مصرف", "Usage access"), 14.sp, FontWeight.SemiBold)
                        }
                    } else {
                        heavy?.forEach { a ->
                            val locked = a.pkg in prot
                            AppRow(a.label, num(fa, a.minutes) + tr(fa, "د", "m"), locked, onLock = {
                                Protect.set(ctx, a.pkg, !locked); prot = Protect.all(ctx)
                            }) { ctx.openApp(a.pkg) }
                        }
                        // محافظت‌شده‌هایی که الان توی لیست پرمصرف‌ها نیستن
                        val locks = remember(prot) { Protect.installedLabels(ctx) }
                            .filter { (pkg, _) -> heavy?.none { it.pkg == pkg } != false }
                        locks.forEach { (pkg, name) ->
                            AppRow(name, "", true, onLock = { Protect.set(ctx, pkg, false); prot = Protect.all(ctx) }) { ctx.openApp(pkg) }
                        }
                    }
                }
            }
        }

        if (idle.isNotEmpty()) {
            Pop(3) {
                Tile(Modifier.fillMaxWidth(), RoundedCornerShape(32.dp), pad = 16) {
                    Column {
                        T(tr(fa, "بی‌استفاده", "Unused"), 12.sp, FontWeight.SemiBold, pal.sub)
                        Spacer(Modifier.height(4.dp))
                        idle.forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { ctx.openApp(a.pkg) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                T(a.label, 15.sp, modifier = Modifier.weight(1f))
                                T(num(fa, a.daysIdle) + tr(fa, " روز", " d"), 13.sp, FontWeight.Bold, Orange)
                            }
                        }
                    }
                }
            }
        }

        Pop(4) {
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(pal.card)
                    .clickable { ctx.openSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Tune, null, tint = Orange, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                T("0.5×", 14.sp, FontWeight.Bold)
                Spacer(Modifier.weight(1f))
            }
        }
        Box(Modifier.padding(horizontal = 6.dp)) {
            InfoRow("", tr(fa,
                "برای حس سرعت بیشتر: توی گزینه‌های توسعه‌دهنده سه تا «Animation scale» رو روی ۰٫۵× بذار. (اگه نداری ۷ بار روی «Build number» توی «About phone» بزن.)",
                "To feel faster: in Developer options set the three \"Animation scale\" values to 0.5×. (Missing? Tap \"Build number\" in About phone 7 times.)"))
        }
    }
}

@Composable
private fun AppRow(label: String, value: String, locked: Boolean, onLock: () -> Unit, onOpen: () -> Unit) {
    val pal = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).clip(CircleShape).background(if (locked) Orange.copy(alpha = 0.18f) else pal.card2).clickable(onClick = onLock),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, tint = if (locked) Orange else pal.sub, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        T(label, 15.sp, modifier = Modifier.weight(1f).clickable(onClick = onOpen))
        if (value.isNotEmpty()) T(value, 13.sp, FontWeight.Bold, Orange)
    }
}

/** ۱۶ میله‌ی گرد؛ هرکدوم با تأخیر فنری بالا میاد و تا درصد مصرف نارنجیه */
@Composable
private fun BarsChart(used: Float) {
    val pal = LocalPal.current
    val n = 16
    val lit = (used * n).toInt().coerceIn(0, n)
    Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 0 until n) {
            var on by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(i * 35L); on = true }
            val hh by animateFloatAsState(
                if (on) 0.38f + 0.62f * ((sin(i * 0.9) + 1) / 2).toFloat() else 0.05f,
                spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow), label = "bh"
            )
            Box(
                Modifier.weight(1f).fillMaxWidth().height((120 * hh).dp).clip(CircleShape)
                    .background(if (i < lit) Orange else pal.card2)
            )
        }
    }
}
