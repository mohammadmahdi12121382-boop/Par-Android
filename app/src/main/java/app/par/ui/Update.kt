package app.par.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.Updater
import kotlinx.coroutines.launch

/** نوار نسخه‌ی جدید: کارت نارنجی با یه دکمه‌ی دانلود؛ فقط وقتی آپدیت هست دیده می‌شه. */
@Composable
fun UpdateBanner() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val info by Updater.available.collectAsState()
    val p by Updater.progress.collectAsState()
    val i = info ?: return
    val downloading = p in 0f..0.999f

    Column {
        Tile(Modifier.fillMaxWidth(), RoundedCornerShape(30.dp), brush = OrangeBrush, pad = 14) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(tr(fa, "نسخه‌ی ", "Version ") + num(fa, i.build), 16.sp, FontWeight.Bold, Color.White)
                        if (downloading) T(pct(fa, (p * 100).toInt()), 13.sp, FontWeight.Normal, Color.White.copy(alpha = 0.9f))
                    }
                    RoundBtn(Icons.Rounded.OpenInNew, size = 44, bg = Color.White.copy(alpha = 0.25f)) {
                        try {
                            ctx.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(i.url))
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "No browser", Toast.LENGTH_SHORT).show()
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    RoundBtn(Icons.Rounded.Download, size = 48, bg = Color(0xFF17181C), enabled = !downloading) {
                        scope.launch {
                            val f = Updater.readyFile?.takeIf { it.exists() } ?: Updater.download(ctx, i)
                            if (f == null) {
                                Updater.progress.value = -1f
                                Toast.makeText(ctx, tr(fa, "دانلود ناقص بود؛ دوباره", "Incomplete; try again"), Toast.LENGTH_LONG).show()
                            } else {
                                Updater.install(ctx, f)
                                Updater.progress.value = -1f
                            }
                        }
                    }
                }
                if (downloading) {
                    Spacer(Modifier.height(10.dp))
                    Bar(p, h = 6, color = androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.White, Color.White)))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

/** شماره‌ی نسخه + دکمه‌ی گرد بررسی آپدیت */
@Composable
fun VersionRow() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val checking by Updater.checking.collectAsState()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        T("v" + Updater.installedName(ctx).let { if (fa) it.fa() else it }, 12.sp, FontWeight.Normal, pal.sub)
        Spacer(Modifier.width(10.dp))
        RoundBtn(Icons.Rounded.Refresh, size = 34, bg = pal.card, tint = pal.sub, enabled = !checking) {
            scope.launch {
                val r = Updater.check(ctx)
                val msg = when (r) {
                    true -> tr(fa, "نسخه‌ی جدید پیدا شد", "New version found")
                    false -> tr(fa, "آخرین نسخه رو داری ✓", "You're up to date ✓")
                    null -> tr(fa, "بررسی نشد", "Couldn't check")
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
