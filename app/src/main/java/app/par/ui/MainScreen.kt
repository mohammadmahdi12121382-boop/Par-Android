package app.par.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.Booster
import app.par.engine.Updater
import androidx.compose.runtime.LaunchedEffect

@Composable
fun ParApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("par", Context.MODE_PRIVATE) }
    var night by rememberSaveable { mutableStateOf(false) }
    var fa by rememberSaveable { mutableStateOf(prefs.getBoolean("fa", true)) }
    val nightP by animateFloatAsState(if (night) 1f else 0f, tween(900), label = "night")

    CompositionLocalProvider(
        LocalFa provides fa,
        LocalLayoutDirection provides (if (fa) LayoutDirection.Rtl else LayoutDirection.Ltr)
    ) {
        Box(Modifier.fillMaxSize()) {
            ParBackground(nightP)
            MainContent(
                night = night,
                onNight = { night = it },
                fa = fa,
                onLang = { fa = it; prefs.edit().putBoolean("fa", it).apply() }
            )
        }
    }
}

@Composable
private fun MainContent(night: Boolean, onNight: (Boolean) -> Unit, fa: Boolean, onLang: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var mem by remember { mutableStateOf(Booster.mem(ctx)) }
    var storage by remember { mutableStateOf(Booster.storage()) }
    val refresh = {
        mem = Booster.mem(ctx)
        storage = Booster.storage()
    }
    OnResume { refresh() }
    LaunchedEffect(Unit) { Updater.check(ctx) }

    val score by animateIntAsState(Booster.score(mem, storage), tween(900), label = "score")

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LangSwitch(fa, onLang)
                GlassSwitch(checked = night, onChange = onNight)
            }
        }

        Spacer(Modifier.height(18.dp))

        // کارت اصلی (مثل ویجت هوا توی طرح)
        GlassCard {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        T(tr(fa, "سلامت گوشی", "Phone health"), 15.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            T(num(fa, score), 84.sp, FontWeight.Light)
                            T(if (fa) "٪" else "%", 26.sp, FontWeight.Light, modifier = Modifier.padding(bottom = 16.dp, start = 4.dp))
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DarkPill(tr(fa, "رم آزاد ", "Free RAM ") + pct(fa, (mem.freeRatio * 100).toInt()))
                        DarkPill(tr(fa, "حافظه آزاد ", "Free storage ") + fmtBytes(storage.avail, fa))
                    }
                }
                Spacer(Modifier.height(14.dp))
                TabPills(
                    if (fa) listOf("خانه", "پاک‌سازی", "سرعت", "اینترنت", "تحریم") else listOf("Home", "Clean", "Speed", "Net", "Bypass"),
                    tab, { tab = it }
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        UpdateBanner()

        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 10 }) togetherWith fadeOut(tween(150))
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = "tabs"
        ) { t ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp)
            ) {
                when (t) {
                    0 -> HomeTab(onFinished = refresh, onGo = { tab = it })
                    1 -> CleanTab(onChanged = refresh)
                    2 -> BoostTab(mem = mem, onChanged = refresh)
                    3 -> NetTab()
                    else -> BypassTab()
                }
            }
        }
    }
}
