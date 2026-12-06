package app.par.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.Registry
import kotlinx.coroutines.launch

/** صفحه‌ی قفل: گوشی هنوز تأیید نشده یا بلاک شده */
@Composable
fun LockScreen() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val st by Registry.status.collectAsState()
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        LogoMark(84)
        Spacer(Modifier.height(20.dp))
        T(
            if (st == "blocked") tr(fa, "دسترسی این گوشی بسته شده", "This phone has been blocked")
            else tr(fa, "منتظر تأیید صاحب برنامه", "Waiting for the owner's approval"),
            18.sp, FontWeight.Bold, align = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        T(Registry.model(), 14.sp, FontWeight.Medium, pal.sub, align = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        T(tr(fa, "مدل گوشی برای تأیید به صاحب برنامه فرستاده شده.", "Your phone model was sent to the app owner for approval."),
            12.sp, FontWeight.Normal, pal.sub, align = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        RoundBtn(Icons.Rounded.Refresh, size = 52) { scope.launch { Registry.check(ctx, true) } }
    }
}

private fun ago(fa: Boolean, t: Long): String {
    if (t <= 0) return ""
    val m = ((System.currentTimeMillis() - t) / 60000).coerceAtLeast(0)
    return when {
        m < 2 -> tr(fa, "همین الان", "just now")
        m < 60 -> num(fa, m.toInt()) + tr(fa, " دقیقه پیش", " min ago")
        m < 1440 -> num(fa, (m / 60).toInt()) + tr(fa, " ساعت پیش", " h ago")
        else -> num(fa, (m / 1440).toInt()) + tr(fa, " روز پیش", " d ago")
    }
}

/** حالت توسعه‌دهنده: ساخت سرور رایگان و مدیریت گوشی‌ها */
@Composable
fun DevPanel(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("par", Context.MODE_PRIVATE) }
    var pw by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var made by remember { mutableStateOf<String?>(null) }
    var unlocked by remember { mutableStateOf<String?>(null) }
    val devs = remember { mutableStateListOf<Registry.Dev>() }
    val hasServer = prefs.getString("dev_url", null) != null || prefs.getString("reg_url", null) != null

    fun load(p: String) {
        scope.launch {
            busy = true
            val l = Registry.list(ctx, p)
            busy = false
            if (l == null) { msg = tr(fa, "رمز اشتباه است یا سرور جواب نداد", "Wrong password or server unreachable"); return@launch }
            msg = ""
            unlocked = p
            prefs.edit().putString("dev_pw", p).apply()
            devs.clear(); devs.addAll(l)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Icons.Rounded.ArrowBack, size = 44, bg = pal.card, tint = Orange) { onClose() }
            Spacer(Modifier.width(12.dp))
            T(tr(fa, "توسعه‌دهنده", "Developer"), 18.sp, FontWeight.Bold)
        }

        val u = unlocked
        if (u != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(num(fa, devs.size) + tr(fa, " گوشی", " phones"), 14.sp, FontWeight.SemiBold, pal.sub, Modifier.weight(1f))
                RoundBtn(Icons.Rounded.Refresh, size = 40, bg = pal.card, tint = Orange, enabled = !busy) { load(u) }
            }
            devs.forEach { d ->
                Tile(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), pad = 14) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                T(d.model.ifEmpty { "?" }, 15.sp, FontWeight.Bold)
                                T(ago(fa, d.seen), 12.sp, FontWeight.Normal, pal.sub)
                            }
                            T(
                                when (d.status) { "ok" -> tr(fa, "تأییدشده", "Approved"); "blocked" -> tr(fa, "بلاک", "Blocked"); else -> tr(fa, "در انتظار", "Pending") },
                                12.sp, FontWeight.SemiBold,
                                when (d.status) { "ok" -> Good; "blocked" -> Bad; else -> Orange }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            fun act(st: String) = scope.launch { if (Registry.set(ctx, u, d.id, st)) load(u) }
                            RoundBtn(Icons.Rounded.Check, size = 42, bg = pal.card2, tint = Good) { act("ok") }
                            RoundBtn(Icons.Rounded.Close, size = 42, bg = pal.card2, tint = Bad) { act("blocked") }
                            RoundBtn(Icons.Rounded.Delete, size = 42, bg = pal.card2, tint = pal.sub) { act("delete") }
                        }
                    }
                }
            }
        } else if (made != null) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), pad = 14) {
                Column {
                    T(tr(fa, "سرور ساخته شد. این آدرس را کپی کن:", "Server created. Copy this address:"), 13.sp, FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    T(made!!, 12.sp, FontWeight.Medium, Orange)
                    Spacer(Modifier.height(10.dp))
                    RoundBtn(Icons.Rounded.ContentCopy, size = 44) {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Mirza", made))
                        Toast.makeText(ctx, tr(fa, "کپی شد", "Copied"), Toast.LENGTH_SHORT).show()
                    }
                    Spacer(Modifier.height(10.dp))
                    T(
                        tr(fa, "برای اینکه گوشی‌های دیگر پیدایش کنند، در مخزن گیت‌هاب یک فایل به اسم registry.txt بساز و فقط همین آدرس را داخلش بگذار. بعد در همین صفحه با رمز وارد شو.",
                            "So other phones can find it, create a file named registry.txt in the GitHub repo containing only this address. Then unlock here with your password."),
                        12.sp, FontWeight.Normal, pal.sub
                    )
                }
            }
            Field(pw, { pw = it }, tr(fa, "رمز", "Password"), true, KeyboardType.Password)
            RoundBtn(Icons.Rounded.Check, size = 50, enabled = pw.isNotEmpty() && !busy) { load(pw) }
        } else {
            if (hasServer) {
                Field(pw, { pw = it }, tr(fa, "رمز توسعه‌دهنده", "Developer password"), true, KeyboardType.Password)
                RoundBtn(Icons.Rounded.Check, size = 50, enabled = pw.isNotEmpty() && !busy) { load(pw) }
            } else {
                T(tr(fa, "یک رمز انتخاب کن و حساب Cloudflare را بده؛ سرور رایگان ساخته می‌شود.", "Pick a password and give your Cloudflare account; a free server is created."),
                    13.sp, FontWeight.Normal, pal.sub)
                Field(pw, { pw = it }, tr(fa, "رمز دلخواه", "New password"), true, KeyboardType.Password)
                Field(email, { email = it }, tr(fa, "ایمیل Cloudflare", "Cloudflare email"), false, KeyboardType.Email)
                Field(key, { key = it }, tr(fa, "Global API Key", "Global API Key"), true, KeyboardType.Password)
                RoundBtn(Icons.Rounded.Check, size = 50, enabled = pw.length >= 4 && key.isNotBlank() && !busy) {
                    scope.launch {
                        busy = true; msg = ""
                        try {
                            made = Registry.deploy(ctx, email, key, pw)
                            key = ""
                        } catch (e: Exception) {
                            msg = tr(fa, "نشد: ", "Failed: ") + (e.message ?: "").take(100)
                        }
                        busy = false
                    }
                }
            }
        }
        if (busy) T("…", 16.sp, FontWeight.Bold, Orange, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (msg.isNotEmpty()) T(msg, 13.sp, FontWeight.SemiBold, Bad)
    }
}
