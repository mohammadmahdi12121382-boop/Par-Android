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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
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
    var open by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }
    var deployed by remember { mutableStateOf(FanMirza.saved(ctx)) }
    var err by remember { mutableStateOf("") }
    val prefs = remember { ctx.getSharedPreferences("par", android.content.Context.MODE_PRIVATE) }
    var stable by remember { mutableStateOf(prefs.getBoolean("fan_stable", false)) }
    fun cands(d: FanMirza.Deployed) = if (stable) FanMirza.stableCandidates(ctx, d) else FanMirza.candidates(d)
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
                    InfoRow("", "", rich = { FanHelp(fa) })
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clip(CircleShape).background(pal.card2).padding(4.dp)) {
                        listOf(false to tr(fa, "سریع", "Fast"), true to tr(fa, "IP ثابت", "Fixed IP")).forEach { (v, label) ->
                            val sel = stable == v
                            Box(
                                Modifier.weight(1f).clip(CircleShape).background(if (sel) Orange else androidx.compose.ui.graphics.Color.Transparent)
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                        stable = v; prefs.edit().putBoolean("fan_stable", v).apply()
                                    }.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) { T(label, 13.sp, FontWeight.SemiBold, if (sel) androidx.compose.ui.graphics.Color.White else pal.sub) }
                        }
                    }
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
                                        onNodes(cands(d))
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
                            RoundBtn(Icons.Rounded.Search, size = 48, enabled = !busy) { onNodes(cands(d)); open = false }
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
internal fun Field(value: String, onChange: (String) -> Unit, hint: String, password: Boolean, type: KeyboardType) {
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


/** راهنمای فن میرزا: فقط همین چند خط، با لینک‌های قابل لمس */
@Composable
private fun FanHelp(fa: Boolean) {
    val pal = LocalPal.current
    val link = TextLinkStyles(SpanStyle(color = Orange, textDecoration = TextDecoration.Underline, fontWeight = FontWeight.SemiBold))
    val tokens = "https://dash.cloudflare.com/profile/api-tokens"
    val signup = "https://dash.cloudflare.com/sign-up"
    val text = buildAnnotatedString {
        if (fa) {
            append("لینک صفحه‌ی کلید API این است: ")
            withLink(LinkAnnotation.Url(tokens, link)) { append(tokens) }
            append("\nوارد حساب Cloudflare خودت شو. اگر حساب نداری، از ")
            withLink(LinkAnnotation.Url(signup, link)) { append(signup) }
            append(" یکی رایگان بساز.")
            append("\nدر همان صفحه، بخش API Keys را پیدا کن و جلوی Global API Key روی View بزن.")
            append("\nکلید را کپی کن. توی کارت «فن میرزا»، ایمیل حسابت را در کادر اول و کلید را در کادر دوم بنویس.")
        } else {
            append("The API key page: ")
            withLink(LinkAnnotation.Url(tokens, link)) { append(tokens) }
            append("\nSign in to your Cloudflare account. No account? Create a free one at ")
            withLink(LinkAnnotation.Url(signup, link)) { append(signup) }
            append(".")
            append("\nOn that page, find the API Keys section and tap View next to Global API Key.")
            append("\nCopy the key. In the Mirza Fan card, type your account email in the first box and the key in the second.")
        }
    }
    androidx.compose.material3.Text(text, color = pal.sub, style = TextStyle(fontSize = 12.sp, lineHeight = 20.sp))
}
