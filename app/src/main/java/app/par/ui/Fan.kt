package app.par.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.FanMirza
import app.par.engine.ProxyNode
import kotlinx.coroutines.launch

/** «فن میرزا»: ساخت کانفیگ شخصی روی حساب کلودفلر خود کاربر و پیدا کردن بهترین آدرس برای اینترنتش */
@Composable
fun FanCard(busy: Boolean, onNodes: (List<ProxyNode>) -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }
    var deployed by remember { mutableStateOf(FanMirza.saved(ctx)) }
    var err by remember { mutableStateOf("") }
    val working = step in 1..4

    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(32.dp), pad = 16) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(OrangeBrush), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    T(tr(fa, "فن میرزا", "Mirza Fan"), 16.sp, FontWeight.Bold)
                    T(
                        if (deployed != null) tr(fa, "کانفیگ شخصی ساخته شده", "Personal config ready")
                        else tr(fa, "کانفیگ مخصوص اینترنت خودت", "A config made for your internet"),
                        12.sp, FontWeight.Normal, pal.sub
                    )
                }
            }
            AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    InfoRow(
                        "", tr(fa,
                            "یه Worker شخصی روی حساب Cloudflare خودت ساخته می‌شه و بعد میرزا بهترین آدرس Cloudflare رو برای اینترنت همین گوشی پیدا می‌کنه. ایمیل و «Global API Key» رو بنویس (Cloudflare ← My Profile ← API Tokens ← Global API Key). اگه توکن API داری، ایمیل رو خالی بذار. کلید فقط همین یه بار برای ساخت استفاده می‌شه و ذخیره نمی‌شه. حساب رایگان روزی ۱۰۰ هزار درخواست می‌ده و Cloudflare ممکنه استفاده‌ی پروکسی از Workers رو خلاف قوانینش بدونه؛ مسئولیتش با خودته.",
                            "Creates a personal Worker on your own Cloudflare account, then Mirza finds the best Cloudflare address for this phone's internet. Enter your email and Global API Key (Cloudflare → My Profile → API Tokens → Global API Key). With an API token, leave the email empty. The key is used only once to build and is not stored. A free account allows 100k requests/day, and Cloudflare may consider proxy use of Workers against its terms; that's on you.")
                    )
                    Spacer(Modifier.height(10.dp))
                    if (deployed == null || working) {
                        Field(email, { email = it }, tr(fa, "ایمیل Cloudflare", "Cloudflare email"), false, KeyboardType.Email)
                        Spacer(Modifier.height(8.dp))
                        Field(key, { key = it }, "API Key", true, KeyboardType.Password)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                T(
                                    when {
                                        err.isNotEmpty() -> err
                                        step == 1 -> tr(fa, "۱/۴ بررسی حساب…", "1/4 Checking account…")
                                        step == 2 -> tr(fa, "۲/۴ آماده‌سازی دامنه…", "2/4 Preparing domain…")
                                        step == 3 -> tr(fa, "۳/۴ ساخت Worker…", "3/4 Building Worker…")
                                        step == 4 -> tr(fa, "۴/۴ فعال‌سازی…", "4/4 Activating…")
                                        else -> ""
                                    },
                                    12.sp, FontWeight.SemiBold, if (err.isNotEmpty()) Bad else pal.sub
                                )
                            }
                            RoundBtn(Icons.Rounded.Bolt, size = 52, enabled = !working && !busy && key.isNotBlank()) {
                                scope.launch {
                                    err = ""
                                    try {
                                        val d = FanMirza.deploy(ctx, email, key) { step = it }
                                        deployed = d
                                        key = ""
                                        step = 0
                                        open = false
                                        Toast.makeText(ctx, tr(fa, "ساخته شد؛ در حال پیدا کردن بهترین آدرس…", "Created; finding the best address…"), Toast.LENGTH_LONG).show()
                                        onNodes(FanMirza.candidates(d))
                                    } catch (e: Exception) {
                                        step = 0
                                        err = (e.message ?: "error").take(120)
                                    }
                                }
                            }
                        }
                    } else {
                        val d = deployed!!
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                T(d.host, 12.sp, FontWeight.Medium, pal.sub)
                            }
                            RoundBtn(Icons.Rounded.Search, size = 48, enabled = !busy) { onNodes(FanMirza.candidates(d)); open = false }
                            Spacer(Modifier.width(8.dp))
                            RoundBtn(Icons.Rounded.Delete, size = 48, bg = Bad, enabled = !busy) {
                                FanMirza.forget(ctx); deployed = null
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, password: Boolean, type: KeyboardType) {
    val pal = LocalPal.current
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(pal.card2).padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) T(hint, 14.sp, FontWeight.Normal, pal.sub)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(fontSize = 15.sp, color = pal.text),
            cursorBrush = SolidColor(Orange),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
