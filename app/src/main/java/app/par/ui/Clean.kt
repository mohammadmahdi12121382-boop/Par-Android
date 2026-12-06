package app.par.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import app.par.engine.AppCache
import app.par.engine.Automator
import app.par.engine.Booster
import app.par.engine.Cleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** پاک‌سازی: کارت نارنجی با عدد بزرگ + لیست «قرص‌های» پرشونده (هرچی کش بیشتر، پرتر) */
@Composable
fun CleanTab(onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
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

    val list = apps.orEmpty()
    val total = if (access) list.sumOf { it.bytes } else own
    val maxB = maxOf(1L, list.maxOfOrNull { it.bytes } ?: 1L)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AutoProgress()

        Pop(0) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), brush = OrangeBrush, pad = 22) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CleaningServices, null, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            T(tr(fa, "فایل‌های اضافه (کش)", "Junk files (cache)"), 15.sp, FontWeight.Bold, Color.White)
                        }
                        Spacer(Modifier.height(8.dp))
                        if (scanning) T("…", 44.sp, FontWeight.Light, Color.White)
                        else T(fmtBytes(total, fa), 44.sp, FontWeight.Light, Color.White)
                    }
                    RoundBtn(
                        Icons.Rounded.PlayArrow, size = 72, bg = Color(0xFF17181C), tint = Orange,
                        enabled = !running && (access && list.isNotEmpty())
                    ) { runJobs(ctx, fa, cacheJobs(list, 10)) }
                }
            }
        }

        Pop(1) { AutoModeRow(auto) }

        if (!access) {
            Pop(2) {
                Tile(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), pad = 14) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, null, tint = Orange, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            T(tr(fa, "دسترسی مصرف", "Usage access"), 14.sp, FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            RoundBtn(Icons.Rounded.PlayArrow, size = 40) {
                                ctx.openSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        InfoRow("", tr(fa, "برای دیدن حجم کش هر برنامه، «Usage access» رو برای میرزا روشن کن.",
                            "To see each app's cache size, turn on Usage access for Mirza."))
                    }
                }
            }
        }

        // کش خود برنامه
        Pop(3) {
            FillPill(
                label = tr(fa, "میرزا", "Mirza"), value = fmtBytes(own, fa), frac = own / maxB.toFloat().coerceAtLeast(own.toFloat()),
                trailing = Icons.Rounded.Delete
            ) {
                scope.launch {
                    val freed = withContext(Dispatchers.IO) { Cleaner.clearOwn(ctx) }
                    own = Cleaner.ownCacheSize(ctx)
                    Toast.makeText(ctx, fmtBytes(freed, fa), Toast.LENGTH_SHORT).show()
                    onChanged()
                }
            }
        }

        list.take(10).forEachIndexed { i, a ->
            Pop(4 + i) {
                FillPill(a.label, fmtBytes(a.bytes, fa), a.bytes / maxB.toFloat(), null) { ctx.openApp(a.pkg) }
            }
        }

        Pop(5) {
            Row(
                Modifier.fillMaxWidth().frosted(CircleShape, 8.dp)
                    .clickable { ctx.openSafely(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Storage, null, tint = Orange, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                T(fmtBytes(Booster.storage().avail, fa), 14.sp, FontWeight.SemiBold)
            }
        }
    }
}

/** قرص لیست با پس‌زمینه‌ی نارنجیِ نیمه‌شفاف که به اندازه‌ی مقدار پر می‌شه */
@Composable
fun FillPill(
    label: String, value: String, frac: Float,
    trailing: androidx.compose.ui.graphics.vector.ImageVector?, star: Boolean? = null, onStar: () -> Unit = {}, onClick: () -> Unit
) {
    val pal = LocalPal.current
    val f by animateFloatAsState(frac.coerceIn(0.04f, 1f), spring(dampingRatio = 0.8f, stiffness = 90f), label = "fp")
    Box(
        Modifier.fillMaxWidth().height(56.dp).frosted(CircleShape, 8.dp).clickable(onClick = onClick)
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Orange.copy(alpha = 0.22f)))
        Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            T(label, 15.sp, FontWeight.Medium, modifier = Modifier.weight(1f))
            T(value, 14.sp, FontWeight.Bold, Orange)
            if (star != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    if (star) Icons.Rounded.Star else Icons.Rounded.StarBorder, null,
                    tint = if (star) Orange else LocalPal.current.sub,
                    modifier = Modifier.size(26.dp).clip(CircleShape).clickable { onStar() }.padding(2.dp)
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                Icon(trailing, null, tint = Orange, modifier = Modifier.size(20.dp))
            }
        }
    }
}
