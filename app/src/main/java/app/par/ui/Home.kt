package app.par.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import app.par.engine.Automator
import app.par.engine.Booster
import app.par.engine.Cleaner
import app.par.engine.Mem
import app.par.engine.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Run { Idle, Running, Done }

@Composable
fun HomeTab(mem: Mem, storage: Storage, score: Int, onFinished: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(Run.Idle) }
    var progress by remember { mutableStateOf(0f) }
    var step by remember { mutableIntStateOf(0) }
    var res by remember { mutableStateOf<LongArray?>(null) } // رم، کش خود، تعداد بسته‌شده، کش‌پاک‌شده
    val prog by animateFloatAsState(progress, tween(500), label = "hp")

    fun run() {
        if (state == Run.Running) return
        scope.launch {
            state = Run.Running
            res = null
            progress = 0.1f; step = 1
            delay(600)

            progress = 0.35f; step = 2
            val cache = withContext(Dispatchers.IO) { Cleaner.clearOwn(ctx) }
            delay(500)

            var cleaned = 0L
            if (Automator.service != null && Cleaner.hasUsageAccess(ctx)) {
                progress = 0.55f; step = 3
                val apps = withContext(Dispatchers.IO) { Cleaner.appCaches(ctx) }
                if (Automator.start(cacheJobs(apps, 10))) {
                    cleaned = minOf(10, apps.size).toLong()
                    delay(1500)
                    while (Automator.running.value) delay(400)
                }
            }

            progress = 0.8f; step = 4
            val before = Booster.mem(ctx).avail
            val n = withContext(Dispatchers.IO) { Booster.boost(ctx) }
            delay(800)
            val freed = (Booster.mem(ctx).avail - before).coerceAtLeast(0L)

            progress = 1f
            delay(500)
            state = Run.Done; step = 5
            res = longArrayOf(freed, cache, n.toLong(), cleaned)
            onFinished()
            delay(5000)
            state = Run.Idle; step = 0
            progress = 0f
        }
    }

    val inf = rememberInfiniteTransition(label = "hb")
    val breathe by inf.animateFloat(
        1f, 1.18f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "br"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Pop(0) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(40.dp), brush = OrangeBrush, pad = 22) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.Bolt, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                        Spacer(Modifier.width(10.dp))
                        T(tr(fa, "سلامت گوشی", "Phone health"), 17.sp, FontWeight.Bold, Color.White)
                        Spacer(Modifier.weight(1f))
                        if (state == Run.Running) T(pct(fa, (prog * 100).toInt()), 15.sp, FontWeight.Bold, Color.White)
                    }
                    Spacer(Modifier.height(14.dp))
                    androidx.compose.material3.Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = 96.sp, fontWeight = FontWeight.Light)) { append(num(fa, score)) }
                            withStyle(SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.Light)) { append(if (fa) "٪" else "%") }
                        },
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    T(
                        when (step) {
                            1 -> tr(fa, "در حال اسکن فایل‌های اضافه…", "Scanning junk files…")
                            2 -> tr(fa, "پاک کردن کش…", "Clearing cache…")
                            3 -> tr(fa, "پاک کردن کش برنامه‌های دیگه…", "Clearing other apps' cache…")
                            4 -> tr(fa, "بستن برنامه‌های پس‌زمینه…", "Closing background apps…")
                            5 -> tr(fa, "تموم شد! گوشی سبک‌تر شد", "Done! Your phone is lighter")
                            else -> when {
                                score >= 80 -> tr(fa, "گوشی‌ت وضعیت خوبی داره", "Your phone is in good shape")
                                score >= 55 -> tr(fa, "گوشی‌ت می‌تونه سبک‌تر بشه", "Your phone could be lighter")
                                else -> tr(fa, "گوشی‌ت سنگینه و نیاز به بهینه‌سازی داره", "Your phone is heavy and needs a boost")
                            }
                        },
                        15.sp, FontWeight.SemiBold, Color.White
                    )
                    if (step == 0) {
                        Spacer(Modifier.height(2.dp))
                        T(
                            tr(fa, "این عدد از خالی بودن رم و حافظه حساب می‌شه. دکمه‌ی پایین رو بزن تا کش پاک بشه و برنامه‌های اضافه بسته بشن.",
                                "This number comes from free RAM and storage. Tap the button below to clear cache and close extra apps."),
                            12.sp, FontWeight.Normal, Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    // دکمه‌ی مشکی؛ موقع کار با نارنجی از چپ پر می‌شه
                    Box(
                        Modifier.fillMaxWidth().height(64.dp).clip(CircleShape).background(Color(0xFF17181C))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { run() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(prog).background(Orange.copy(alpha = 0.55f)).align(Alignment.CenterStart))
                        Crossfade(state, label = "ico") { st ->
                            when (st) {
                                Run.Idle -> Icon(Icons.Rounded.Bolt, null, tint = Orange, modifier = Modifier.size(32.dp).scale(breathe))
                                Run.Running -> Spin { Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                                Run.Done -> Icon(Icons.Rounded.Check, null, tint = Good, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                }
            }
        }

        Pop(1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StatTile(Icons.Rounded.Memory, tr(fa, "رم آزاد", "Free RAM"), pct(fa, (mem.freeRatio * 100).toInt()), mem.freeRatio, Modifier.weight(1f))
                StatTile(Icons.Rounded.Storage, tr(fa, "حافظه‌ی آزاد", "Free storage"), fmtBytes(storage.avail, fa), storage.freeRatio, Modifier.weight(1f))
            }
        }

        AnimatedVisibility(res != null, enter = expandVertically() + fadeIn()) {
            val r = res ?: return@AnimatedVisibility
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(Icons.Rounded.Memory, fmtBytes(r[0], fa), Modifier.weight(1f))
                Chip(Icons.Rounded.CleaningServices, fmtBytes(r[1], fa), Modifier.weight(1f))
                Chip(Icons.Rounded.Close, num(fa, r[2].toInt()), Modifier.weight(1f))
            }
        }

        Pop(2) { TrashFeedback() }

        Pop(3) { VersionRow() }
    }
}

@Composable
private fun StatTile(icon: ImageVector, caption: String, value: String, frac: Float, modifier: Modifier) {
    Tile(modifier, RoundedCornerShape(30.dp), pad = 16) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Orange, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                T(caption, 13.sp, FontWeight.SemiBold, LocalPal.current.sub)
            }
            Spacer(Modifier.height(10.dp))
            T(value, 26.sp, FontWeight.Light)
            Spacer(Modifier.height(10.dp))
            Bar(frac)
        }
    }
}

@Composable
private fun Chip(icon: ImageVector, text: String, modifier: Modifier) {
    val pal = LocalPal.current
    Row(
        modifier.clip(CircleShape).background(pal.card).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = Orange, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        T(text, 12.sp, FontWeight.SemiBold)
    }
}
