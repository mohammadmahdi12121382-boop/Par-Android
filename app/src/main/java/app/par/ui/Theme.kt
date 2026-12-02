package app.par.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

val Orange = Color(0xFFFF7300)
val OrangeDeep = Color(0xFFE85600)
val OrangeSoft = Color(0xFFFFB36B)
val Good = Color(0xFF3DDC84)
val Bad = Color(0xFFFF5A4A)

/** رنگ‌های روز و شب؛ night بین ۰ و ۱ نرم عوض می‌شه. */
class Pal(
    val bg: Color,
    val card: Color,
    val card2: Color,
    val text: Color,
    val sub: Color,
    val line: Color,
    val night: Float
)

fun palette(night: Float) = Pal(
    bg = lerp(Color(0xFFF3EFE9), Color(0xFF17181C), night),
    card = lerp(Color(0xFFFFFFFF), Color(0xFF212227), night),
    card2 = lerp(Color(0xFFE9E3DB), Color(0xFF2D2E35), night),
    text = lerp(Color(0xFF1C1B1F), Color(0xFFF5F2EC), night),
    sub = lerp(Color(0xFF8D877F), Color(0xFF9A9AA4), night),
    line = lerp(Color(0x14000000), Color(0x14FFFFFF), night),
    night = night
)

val LocalPal = compositionLocalOf { palette(0f) }
