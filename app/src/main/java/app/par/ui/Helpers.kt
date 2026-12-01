package app.par.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale

// ───────────── زبان ─────────────

/** true = فارسی ، false = انگلیسی */
val LocalFa = compositionLocalOf { true }

fun tr(fa: Boolean, f: String, e: String): String = if (fa) f else e

@Composable
fun s(f: String, e: String): String = tr(LocalFa.current, f, e)

/** اعداد انگلیسی → فارسی */
fun String.fa(): String = map {
    when (it) {
        in '0'..'9' -> '۰' + (it - '0')
        '.' -> '٫'
        else -> it
    }
}.joinToString("")

fun Int.fa(): String = toString().fa()

/** عدد با رقم‌های درست زبان */
fun num(fa: Boolean, v: Int): String = if (fa) v.fa() else v.toString()

fun num(fa: Boolean, v: Double, digits: Int = 1): String {
    val t = String.format(Locale.US, "%.${digits}f", v)
    return if (fa) t.fa() else t
}

fun pct(fa: Boolean, v: Int): String = if (fa) "٪${v.fa()}" else "$v%"

fun fmtBytes(b: Long, fa: Boolean): String {
    val mb = b / 1048576.0
    return if (mb >= 1024) {
        num(fa, mb / 1024, 1) + tr(fa, " گیگابایت", " GB")
    } else {
        num(fa, mb, 0) + tr(fa, " مگابایت", " MB")
    }
}

// ───────────── متن و کمک‌ها ─────────────

/** متن سفید با سایه‌ی ملایم تا روی هر پس‌زمینه‌ای خونده بشه */
@Composable
fun T(
    text: String,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    align: TextAlign? = null
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        textAlign = align,
        style = TextStyle(
            fontSize = size,
            fontWeight = weight,
            shadow = Shadow(Color.Black.copy(alpha = 0.25f), Offset(0f, 2f), 6f)
        )
    )
}

/** وقتی کاربر از صفحه‌ی تنظیمات برمی‌گرده یه کاری انجام بده */
@Composable
fun OnResume(block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(block)
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) current()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}
