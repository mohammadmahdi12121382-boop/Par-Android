package app.par.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import kotlin.random.Random

private class Star(val x: Float, val y: Float, val r: Float, val phase: Float)

/** پس‌زمینه‌ی تپه‌های سبز (روز) که نرم به آسمون شب بنفش تبدیل می‌شه. night: 0=روز ... 1=شب */
@Composable
fun ParBackground(night: Float, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "bg")
    val drift by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift"
    )
    val twinkle by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "twinkle"
    )
    val stars = remember {
        val rnd = Random(7)
        List(46) { Star(rnd.nextFloat(), rnd.nextFloat() * 0.34f, 1f + rnd.nextFloat() * 2f, rnd.nextFloat()) }
    }

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // آسمون
        drawRect(
            Brush.verticalGradient(
                listOf(
                    lerp(Color(0xFF6BA6BF), Color(0xFF0F1235), night),
                    lerp(Color(0xFFA9CFD8), Color(0xFF3A2278), night)
                ),
                endY = h * 0.45f
            )
        )

        // ستاره‌ها
        if (night > 0.01f) {
            stars.forEach { s ->
                val a = night * (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin((twinkle + s.phase) * 3.14f)))
                drawCircle(Color.White.copy(alpha = a), s.r, Offset(s.x * w, s.y * h))
            }
        }

        // خورشید / ماه
        val cx = w * 0.78f
        val cy = h * 0.11f + drift * 8f
        val sunColor = lerp(Color(0xFFFFF1A8), Color(0xFFE9E4FF), night)
        drawCircle(
            Brush.radialGradient(listOf(sunColor.copy(alpha = 0.55f), Color.Transparent), center = Offset(cx, cy), radius = 150f),
            radius = 150f, center = Offset(cx, cy)
        )
        drawCircle(sunColor, 34f, Offset(cx, cy))

        // تپه‌ی پشتی
        val back = Path().apply {
            moveTo(0f, h * 0.30f)
            cubicTo(w * 0.30f, h * (0.22f + 0.015f * drift), w * 0.62f, h * 0.37f, w, h * 0.27f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(back, lerp(Color(0xFF4C9A52), Color(0xFF2A2A6B), night))

        // تپه‌ی جلویی
        val front = Path().apply {
            moveTo(0f, h * 0.40f)
            cubicTo(w * 0.35f, h * (0.31f - 0.012f * drift), w * 0.68f, h * 0.52f, w, h * 0.37f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(
            front,
            Brush.verticalGradient(
                listOf(
                    lerp(Color(0xFF3E8E45), Color(0xFF1B1B4D), night),
                    lerp(Color(0xFF1E5A2B), Color(0xFF0C0B2A), night)
                ),
                startY = h * 0.3f, endY = h
            )
        )
    }
}
