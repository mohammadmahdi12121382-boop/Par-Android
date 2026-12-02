package app.par.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * کادر نظر: همین‌که شروع به نوشتن کنی یه سطل زباله بیرون می‌پره؛
 * با زدن ارسال، نظرت می‌چرخه و پرت می‌شه توی سطل. (شوخیه؛ هیچ‌جا ارسال نمی‌شه.)
 */
@Composable
fun TrashFeedback() {
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dir = if (rtl) -1f else 1f
    var text by remember { mutableStateOf("") }
    var flying by remember { mutableStateOf(false) }
    var snippet by remember { mutableStateOf("") }
    var thanks by remember { mutableStateOf(false) }
    val fly = remember { Animatable(0f) }
    val wig = remember { Animatable(0f) }
    val trashScale by animateFloatAsState(
        if (text.isNotEmpty() || flying) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = 350f), label = "trash"
    )

    fun send() {
        if (text.isBlank() || flying) return
        snippet = text.trim().take(16)
        text = ""
        scope.launch {
            thanks = false
            flying = true
            fly.snapTo(0f)
            fly.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            wig.animateTo(-16f, tween(70)); wig.animateTo(16f, tween(110)); wig.animateTo(-8f, tween(90)); wig.animateTo(0f, spring())
            flying = false
            thanks = true
            delay(3500)
            thanks = false
        }
    }

    Tile(Modifier.fillMaxWidth(), RoundedCornerShape(32.dp), pad = 16) {
        Column {
            T(tr(fa, "نظرت رو بنویس", "Leave a comment"), 15.sp, FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                val trashPx = with(density) { 40.dp.toPx() }
                val hopPx = with(density) { 70.dp.toPx() }
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).height(52.dp).clip(CircleShape).background(pal.card2).padding(start = 18.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (text.isEmpty() && !flying) T(tr(fa, "هرچی دوست داری بگو…", "Say anything…"), 14.sp, FontWeight.Normal, pal.sub)
                            BasicTextField(
                                value = text,
                                onValueChange = { if (!flying) text = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 15.sp, color = pal.text),
                                cursorBrush = SolidColor(Orange),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { send() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        AnimatedVisibility(text.isNotBlank(), enter = scaleIn(spring(0.5f, 400f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
                            RoundBtn(Icons.Rounded.Send, size = 40) { send() }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(52.dp).scale(trashScale).rotate(wig.value).clip(CircleShape).background(Orange.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Delete, null, tint = Orange, modifier = Modifier.size(28.dp)) }
                }
                // نظری که داره پرت می‌شه
                if (flying) {
                    val f = fly.value
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .absoluteOffset { IntOffset((dir * f * (wPx - trashPx - 60f)).roundToInt(), (-sin(PI * f) * hopPx).toFloat().roundToInt()) }
                            .scale(1f - 0.8f * f)
                            .rotate(dir * 560f * f)
                            .graphicsLayer { alpha = if (f > 0.93f) (1f - f) / 0.07f else 1f }
                            .clip(CircleShape).background(Orange).padding(horizontal = 14.dp, vertical = 8.dp)
                    ) { T(snippet, 13.sp, FontWeight.SemiBold, Color.White) }
                }
            }
            AnimatedVisibility(thanks, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    T(
                        tr(fa, "ممنون! نظرت با موفقیت رفت تو سطل 🗑️😄", "Thanks! Your comment landed safely in the trash 🗑️😄"),
                        13.sp, FontWeight.SemiBold, Orange
                    )
                }
            }
        }
    }
}
