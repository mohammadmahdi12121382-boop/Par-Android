package app.par.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.AppCache
import app.par.engine.Automator

fun Context.openSafely(intent: Intent) {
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

fun Context.openApp(pkg: String) =
    openSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

fun Context.copy(text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("mirza", text))
}

/** فقط برنامه‌هایی که بیشتر از ۲ مگابایت کش دارن. */
fun cacheJobs(list: List<AppCache>, limit: Int) =
    list.filter { it.bytes > 2L * 1048576 }.take(limit)
        .map { Automator.Job(Automator.Kind.CLEAR_CACHE, it.pkg, it.label) }

/** کارها رو شروع می‌کنه؛ اگه حالت خودکار روشن نیست، صفحه‌ی روشن کردنش رو باز می‌کنه. */
fun runJobs(ctx: Context, fa: Boolean, jobs: List<Automator.Job>) {
    when {
        Automator.service == null -> ctx.openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        !Automator.start(jobs) -> Toast.makeText(
            ctx, tr(fa, "کاری برای انجام نیست", "Nothing to do"), Toast.LENGTH_SHORT
        ).show()
    }
}

/** چرخنده‌ی ساده */
@Composable
fun Spin(content: @Composable () -> Unit) {
    val inf = rememberInfiniteTransition(label = "spin")
    val r by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "r")
    Box(Modifier.rotate(r)) { content() }
}

/** وضعیت «حالت خودکار» (سرویس دسترسی). روشن = فقط یه نقطه‌ی سبز؛ خاموش = دو دکمه + راهنمای ؟ */
@Composable
fun AutoModeRow(enabled: Boolean) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), pad = 14) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (enabled) Good else Orange))
                Spacer(Modifier.width(10.dp))
                T(tr(fa, "خودکار", "Auto"), 14.sp, FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (!enabled) {
                    RoundBtn(Icons.Rounded.Info, size = 40, bg = pal.card2, tint = Orange) { ctx.openApp(ctx.packageName) }
                    Spacer(Modifier.width(8.dp))
                    RoundBtn(Icons.Rounded.PowerSettingsNew, size = 40) {
                        ctx.openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }
            }
            if (!enabled) {
                Spacer(Modifier.height(8.dp))
                InfoRow(
                    "", tr(fa,
                        "اگه اندروید گفت «Restricted setting»: ۱) دکمه‌ی ⓘ رو بزن ۲) بالا راست ⋮ ۳) Allow restricted settings ۴) برگرد و دکمه‌ی روشن‌کردن رو بزن و «میرزا» رو توی لیست روشن کن.",
                        "If Android says \"Restricted setting\": 1) tap ⓘ 2) tap ⋮ at the top right 3) Allow restricted settings 4) come back, tap the power button and switch Mirza on in the list.")
                )
            }
        }
    }
}

/** وقتی پاک‌سازی/توقف خودکار در جریانه */
@Composable
fun AutoProgress() {
    val fa = LocalFa.current
    val running by Automator.running.collectAsState()
    val done by Automator.done.collectAsState()
    val total by Automator.total.collectAsState()
    val cur by Automator.current.collectAsState()
    if (!running) return
    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), brush = OrangeBrush, pad = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spin { Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(num(fa, done) + "/" + num(fa, total), 16.sp, FontWeight.Bold, Color.White)
                T(cur ?: "", 12.sp, FontWeight.Normal, Color.White.copy(alpha = 0.85f))
            }
            RoundBtn(Icons.Rounded.Stop, size = 40, bg = Color(0xFF17181C), tint = Color.White) { Automator.cancel() }
        }
    }
}
