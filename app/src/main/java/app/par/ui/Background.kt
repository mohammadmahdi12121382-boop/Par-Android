package app.par.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** زمینه‌ی ساده‌ی روز/شب با یه درخشش نارنجی خیلی ملایم بالای صفحه */
@Composable
fun ParBackground(modifier: Modifier = Modifier) {
    val pal = LocalPal.current
    Box(modifier.fillMaxSize().background(pal.bg)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Orange.copy(alpha = 0.10f + 0.10f * pal.night), Color.Transparent),
                    Offset(size.width * 0.85f, 0f), size.width * 0.9f
                ),
                size.width * 0.9f, Offset(size.width * 0.85f, 0f)
            )
        }
    }
}
