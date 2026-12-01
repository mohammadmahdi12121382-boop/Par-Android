package app.par.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.Updater
import kotlinx.coroutines.launch

/** نوار «نسخه‌ی جدید» بالای صفحه؛ فقط وقتی آپدیت هست دیده می‌شه. */
@Composable
fun UpdateBanner() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val info by Updater.available.collectAsState()
    val p by Updater.progress.collectAsState()
    val i = info ?: return

    Column {
        GlassCard {
            Column {
                T(tr(fa, "نسخه‌ی جدید آماده‌ست 🎉", "New version available 🎉"), 16.sp, FontWeight.Bold)
                T(tr(fa, "ساخت ", "Build ") + num(fa, i.build), 13.sp, FontWeight.Normal)
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    when {
                        p in 0f..0.999f -> tr(fa, "در حال دانلود ", "Downloading ") + pct(fa, (p * 100).toInt()) +
                            (if (i.size > 0) " (" + fmtBytes((p * i.size).toLong(), fa) + ")" else "")
                        else -> tr(fa, "آپدیت و نصب", "Update & install")
                    },
                    accent = androidx.compose.ui.graphics.Color(0xFF3DDC84),
                    enabled = p < 0f || p >= 1f
                ) {
                    scope.launch {
                        val f = Updater.readyFile?.takeIf { it.exists() } ?: Updater.download(ctx, i)
                        if (f == null) {
                            Updater.progress.value = -1f
                            Toast.makeText(
                                ctx,
                                tr(fa, "دانلود ناقص بود؛ دوباره امتحان کن", "Download was incomplete; try again"),
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Updater.install(ctx, f)
                            Updater.progress.value = -1f
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                T(
                    tr(fa, "اگه دانلود گیر کرد، با مرورگر دانلود کن و فایل رو باز کن.",
                        "If the download stalls, download it with your browser and open the file."),
                    12.sp, FontWeight.Normal
                )
                Spacer(Modifier.height(6.dp))
                GlassButton(tr(fa, "دانلود با مرورگر", "Download with browser")) {
                    try {
                        ctx.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(i.url))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "No browser", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

/** شماره‌ی نسخه + دکمه‌ی «بررسی آپدیت» */
@Composable
fun VersionRow() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val scope = rememberCoroutineScope()
    val checking by Updater.checking.collectAsState()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        T(tr(fa, "نسخه ", "Version ") + Updater.installedName(ctx).let { if (fa) it.fa() else it }, 13.sp, FontWeight.Normal)
        GlassButton(
            if (checking) tr(fa, "در حال بررسی…", "Checking…") else tr(fa, "بررسی آپدیت", "Check for updates"),
            enabled = !checking
        ) {
            scope.launch {
                val r = Updater.check(ctx)
                val msg = when (r) {
                    true -> tr(fa, "نسخه‌ی جدید پیدا شد", "New version found")
                    false -> tr(fa, "آخرین نسخه رو داری ✓", "You're up to date ✓")
                    null -> tr(fa, "بررسی نشد؛ اینترنتت رو چک کن", "Couldn't check; check your connection")
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
