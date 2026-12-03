package app.par.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.R
import kotlinx.coroutines.delay

// ───────────── پایه‌ها ─────────────

/** شیشه‌ی ملایم (برای دکمه‌ی شب/روز) */
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp)): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f))))
    .border(
        1.dp,
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.45f))),
        shape
    )

/** شیشه‌ی مات برجسته: گرادیان نیمه‌شفاف + لبه‌ی روشن + سایه‌ی نرم */
@Composable
fun Modifier.frosted(shape: Shape = RoundedCornerShape(28.dp), elevation: Dp = 14.dp): Modifier {
    val n = LocalPal.current.night
    val top = lerp(Color.White.copy(alpha = 0.82f), Color.White.copy(alpha = 0.18f), n)
    val bot = lerp(Color.White.copy(alpha = 0.48f), Color.White.copy(alpha = 0.05f), n)
    val b1 = lerp(Color.White.copy(alpha = 0.98f), Color.White.copy(alpha = 0.50f), n)
    val b2 = lerp(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f), n)
    val sh = lerp(Color(0x66784A1E), Color(0xCC000000), n)
    return this
        .shadow(elevation, shape, ambientColor = sh, spotColor = sh)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bot)))
        .border(1.2.dp, Brush.linearGradient(listOf(b1, b2, b1.copy(alpha = b1.alpha * 0.5f))), shape)
}

/** کاشی گرد: پیش‌فرض شیشه‌ای؛ با brush نارنجیِ براق؛ با color یه رنگ ساده */
@Composable
fun Tile(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    color: Color = Color.Unspecified,
    brush: Brush? = null,
    pad: Int = 18,
    content: @Composable BoxScope.() -> Unit
) {
    val m = when {
        brush != null -> modifier
            .shadow(20.dp, shape, ambientColor = Color(0x66000000), spotColor = Color(0x99FF5A00))
            .clip(shape)
            .background(brush)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), endY = size.height * 0.5f))
            }
            .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.35f))), shape)
        color != Color.Unspecified -> modifier
            .shadow(10.dp, shape).clip(shape).background(color)
            .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
        else -> modifier.frosted(shape, 14.dp)
    }
    Box(m.padding(pad.dp), content = content)
}

val OrangeBrush get() = Brush.linearGradient(listOf(Orange, OrangeDeep))

/** ورود نرم با تأخیر پله‌ای */
@Composable
fun Pop(index: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(index * 55L); shown = true }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(420), label = "pa")
    val dy by animateFloatAsState(if (shown) 0f else 36f, spring(dampingRatio = 0.7f, stiffness = 260f), label = "pd")
    Box(modifier.graphicsLayer { alpha = a; translationY = dy }) { content() }
}

/** دکمه‌ی گرد آیکونی با فنر */
@Composable
fun RoundBtn(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Int = 48,
    bg: Color = Orange,
    tint: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "rb")
    val a by animateFloatAsState(if (enabled) 1f else 0.4f, tween(200), label = "rba")
    Box(
        modifier
            .size(size.dp)
            .scale(sc)
            .graphicsLayer { alpha = a }
            .shadow(8.dp, CircleShape, ambientColor = bg.copy(alpha = 0.5f), spotColor = bg.copy(alpha = 0.7f))
            .clip(CircleShape)
            .background(bg)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.32f), Color.Transparent), endY = this.size.height * 0.55f))
            }
            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.46f).dp)) }
}

/** نوار پر شونده‌ی گرد */
@Composable
fun Bar(frac: Float, modifier: Modifier = Modifier, h: Int = 8, color: Brush = OrangeBrush) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), spring(dampingRatio = 0.75f, stiffness = 120f), label = "bar")
    Box(modifier.fillMaxWidth().height(h.dp).clip(CircleShape).background(LocalPal.current.card2)) {
        if (f > 0.005f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** عنوان + علامت سؤال کوچک که با لمس توضیح کوتاه رو باز می‌کنه */
@Composable
fun InfoRow(title: String, info: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    val pal = LocalPal.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (title.isNotEmpty()) T(title, 15.sp, FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .background(if (open) Orange else pal.card2)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = !open },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.QuestionMark, null, tint = if (open) Color.White else pal.sub, modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.weight(1f))
            trailing()
        }
        AnimatedVisibility(open, enter = expandVertically(spring(0.8f, 300f)) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.card2).padding(12.dp)) {
                T(info, 12.sp, FontWeight.Normal, pal.sub)
            }
        }
    }
}

/** لوگوی میرزا روی مربع نارنجی */
@Composable
fun LogoMark(size: Int = 36) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.3f).dp)).background(OrangeBrush),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(R.drawable.mirza_logo), null, Modifier.size((size * 0.9f).dp), contentScale = ContentScale.Fit)
    }
}

/** FA / EN */
@Composable
fun LangSwitch(fa: Boolean, onChange: (Boolean) -> Unit) {
    val pal = LocalPal.current
    val t by animateFloatAsState(if (fa) 0f else 1f, spring(dampingRatio = 0.7f, stiffness = 300f), label = "lang")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.width(72.dp).height(36.dp).frosted(CircleShape, 8.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!fa) }
        ) {
            Box(Modifier.offset(x = 3.dp + 33.dp * t, y = 3.dp).size(width = 33.dp, height = 30.dp).clip(CircleShape).background(OrangeBrush))
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    T("FA", 12.sp, FontWeight.Bold, if (fa) Color.White else pal.sub)
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    T("EN", 12.sp, FontWeight.Bold, if (!fa) Color.White else pal.sub)
                }
            }
        }
    }
}

/** منوی پایین: دایره‌ی نارنجی با هر انتخاب کمی به قرص باز می‌شه و اسم بخش رو نشون می‌ده؛ آیکون‌های کناری هل داده می‌شن و چیزی روی هم نمیفته */
@Composable
fun BottomNav(icons: List<ImageVector>, labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val pal = LocalPal.current
    var expanded by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        expanded = true
        delay(1500)
        expanded = false
    }
    val exRaw by animateFloatAsState(if (expanded) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 220f), label = "ex")
    val ex = exRaw.coerceIn(0f, 1f)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier.fillMaxWidth().height(68.dp)
                .frosted(CircleShape, 18.dp)
        ) {
            icons.forEachIndexed { i, ic ->
                val sel = i == selected
                val e = if (sel) ex else 0f
                val pillRaw by animateFloatAsState(if (sel) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "pill")
                val pill = pillRaw.coerceIn(0f, 1f)
                Box(
                    Modifier.weight(1f + 0.95f * e).fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.fillMaxSize().padding(horizontal = 7.dp, vertical = 8.dp)
                            .graphicsLayer { alpha = pill; scaleX = 0.6f + 0.4f * pillRaw; scaleY = 0.6f + 0.4f * pillRaw }
                            .clip(CircleShape).background(OrangeBrush)
                            .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.Transparent), endY = size.height * 0.55f)) }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(ic, null, tint = lerp(pal.sub, Color.White, pill), modifier = Modifier.size(26.dp))
                        if (sel && e > 0.01f) {
                            Box(Modifier.width((58 * e).dp).padding(start = (6 * e).dp).clipToBounds().graphicsLayer { alpha = e }) {
                                androidx.compose.material3.Text(
                                    labels[i], maxLines = 1, softWrap = false, color = Color.White,
                                    style = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────── سوییچ شیشه‌ای (مثل ویدیو) ─────────────
// لمس → حباب کش میاد؛ رها → فنری می‌لغزه؛ رنگ و درخشش نرم عوض می‌شه.

@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val fa = LocalFa.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val t by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 170f), label = "t")
    val knobW by animateDpAsState(if (pressed) 60.dp else 44.dp, spring(dampingRatio = 0.5f, stiffness = 420f), label = "kw")

    val trackW = 108.dp
    val trackH = 44.dp
    val pad = 3.dp
    val color = lerp(Color(0xFFFFB800), Color(0xFF8A1CFF), t) // روز = کهربایی ، شب = بنفش

    // سوییچ همیشه چپ→راست حرکت کنه، حتی توی صفحه‌ی راست‌به‌چپ
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier
                .width(trackW)
                .height(trackH)
                .shadow(14.dp, CircleShape, ambientColor = color, spotColor = color)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.95f))))
                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                .clickable(interactionSource = src, indication = null) { onChange(!checked) }
        ) {
            // برچسب‌ها
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).graphicsLayer { alpha = 1f - t }) {
                T(if (fa) "روز" else "Day", 15.sp, FontWeight.SemiBold, Color.White)
            }
            Box(Modifier.align(Alignment.CenterStart).padding(start = 14.dp).graphicsLayer { alpha = t }) {
                T(if (fa) "شب" else "Night", 15.sp, FontWeight.SemiBold, Color.White)
            }
            // حباب شیشه‌ای
            Box(
                Modifier
                    .offset(x = pad + (trackW - pad * 2 - knobW) * t, y = pad)
                    .width(knobW)
                    .height(trackH - pad * 2)
                    .glass(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(targetState = checked, animationSpec = tween(250), label = "icon") { night ->
                    Icon(
                        imageVector = if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

