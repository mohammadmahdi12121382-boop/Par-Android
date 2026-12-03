package app.par.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin

/** زمینه: سه حباب رنگیِ آهسته‌شناور پشت کارت‌های شیشه‌ای تا شیشه‌بودنشون دیده بشه */
@Composable
fun ParBackground(modifier: Modifier = Modifier) {
    val pal = LocalPal.current
    val inf = rememberInfiniteTransition(label = "bg")
    val t by inf.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "t")
    val k = 0.20f + 0.10f * (1f - pal.night)
    Box(modifier.fillMaxSize().background(pal.bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            fun blob(c: Color, x: Float, y: Float, r: Float) =
                drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(x, y), r), r, Offset(x, y))
            blob(Orange.copy(alpha = k + 0.08f), w * (0.85f + 0.06f * sin(t)), h * (0.10f + 0.03f * cos(t)), w * 0.95f)
            blob(Color(0xFFFF4D6D).copy(alpha = k - 0.04f), w * (0.05f + 0.07f * cos(t * 1f + 1f)), h * (0.48f + 0.05f * sin(t + 2f)), w * 0.8f)
            blob(Color(0xFFFFB300).copy(alpha = k), w * (0.9f + 0.05f * sin(t + 4f)), h * (0.88f + 0.03f * cos(t + 1f)), w * 0.85f)
        }
    }
}
