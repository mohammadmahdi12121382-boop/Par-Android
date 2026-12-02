package app.par.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───────────── شیشه ─────────────

fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp)): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f))))
    .border(
        1.dp,
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.45f))),
        shape
    )

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().glass().padding(20.dp)) { content() }
}

/** حباب تیره مثل «↑28°» توی طرح */
@Composable
fun DarkPill(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) { T(text, 14.sp, FontWeight.SemiBold) }
}

// ───────────── دکمه‌ی شیشه‌ای ─────────────

@Composable
fun GlassButton(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFFFB800),
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "btn")
    Box(
        modifier
            .scale(s)
            .shadow(16.dp, CircleShape, ambientColor = accent, spotColor = accent)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.62f))))
            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) { T(text, 16.sp, FontWeight.Bold) }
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
                T(if (fa) "روز" else "Day", 15.sp, FontWeight.SemiBold)
            }
            Box(Modifier.align(Alignment.CenterStart).padding(start = 14.dp).graphicsLayer { alpha = t }) {
                T(if (fa) "شب" else "Night", 15.sp, FontWeight.SemiBold)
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

// ───────────── تب‌ها (مثل MON TUE WED… توی طرح) ─────────────

@Composable
fun TabPills(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(46.dp)) {
        val itemW = maxWidth / labels.size
        val x by animateDpAsState(itemW * selected, spring(dampingRatio = 0.62f, stiffness = 320f), label = "pill")
        Box(
            Modifier
                .offset(x = x)
                .width(itemW)
                .fillMaxHeight()
                .padding(2.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val c by animateColorAsState(
                    if (i == selected) Color(0xFF1E4D2B) else Color.White, tween(250), label = "tabc"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    T(label, if (labels.size > 4) 12.sp else 15.sp, FontWeight.SemiBold, color = c)
                }
            }
        }
    }
}

// ───────────── دکمه‌ی بزرگ بهینه‌سازی ─────────────

enum class OrbState { Idle, Running, Done }

@Composable
fun OptimizeOrb(state: OrbState, progress: Float, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "orb")
    val pulse by inf.animateFloat(
        1f, 1.05f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    val spin by inf.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin"
    )
    val prog by animateFloatAsState(progress, tween(600), label = "prog")
    val accent by animateColorAsState(
        if (state == OrbState.Done) Color(0xFF3DDC84) else Color(0xFFFFB800), tween(500), label = "acc"
    )
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.45f, stiffness = 450f), label = "press")
    val idleScale = if (state == OrbState.Idle) pulse else 1f

    Box(
        Modifier
            .size(220.dp)
            .scale(idleScale * press)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2 + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.50f), Color.Transparent)),
                radius = size.minDimension / 2
            )
            drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (state != OrbState.Idle) {
                drawArc(accent, -90f, 360f * prog, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            if (state == OrbState.Running) {
                drawArc(Color.White.copy(alpha = 0.55f), spin, 36f, false, Offset(inset, inset), arcSize, style = Stroke(stroke / 2, cap = StrokeCap.Round))
            }
        }
        Box(
            Modifier.size(150.dp).glass(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                when (state) {
                    OrbState.Idle -> {
                        T(s("شروع", "Start"), 28.sp, FontWeight.Bold)
                        T(s("بهینه‌سازی", "Optimize"), 14.sp)
                    }
                    OrbState.Running -> T(pct(LocalFa.current, (prog * 100).toInt()), 30.sp, FontWeight.Bold)
                    OrbState.Done -> {
                        T("✓", 44.sp, FontWeight.Bold)
                        T(s("تموم شد", "Done"), 14.sp)
                    }
                }
            }
        }
    }
}

// ───────────── سوییچ زبان (فا | EN) ─────────────

@Composable
fun LangSwitch(fa: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val t by animateFloatAsState(if (fa) 0f else 1f, spring(dampingRatio = 0.62f, stiffness = 320f), label = "lang")
    val w = 40.dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier
                .width(w * 2 + 6.dp)
                .height(36.dp)
                .glass(CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!fa) }
        ) {
            Box(
                Modifier
                    .offset(x = 3.dp + w * t, y = 3.dp)
                    .width(w)
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
            Row(Modifier.matchParentSize()) {
                listOf("فا", "EN").forEachIndexed { i, l ->
                    val sel = (i == 0) == fa
                    val c by animateColorAsState(if (sel) Color(0xFF1E4D2B) else Color.White, tween(250), label = "lc")
                    Box(Modifier.width(w + 3.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        T(l, 14.sp, FontWeight.Bold, color = c)
                    }
                }
            }
        }
    }
}
