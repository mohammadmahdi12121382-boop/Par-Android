package app.par.ui

import android.app.Activity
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.par.engine.Booster
import app.par.engine.Updater

@Composable
fun ParApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("par", Context.MODE_PRIVATE) }
    var night by rememberSaveable { mutableStateOf(prefs.getBoolean("night", true)) }
    var fa by rememberSaveable { mutableStateOf(prefs.getBoolean("fa", true)) }
    val nightP by animateFloatAsState(if (night) 1f else 0f, tween(700), label = "night")
    val pal = palette(nightP)

    // آیکون‌های نوار وضعیت: روز = تیره ، شب = روشن
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = !night
        c.isAppearanceLightNavigationBars = !night
    }

    CompositionLocalProvider(
        LocalFa provides fa,
        LocalPal provides pal,
        LocalLayoutDirection provides (if (fa) LayoutDirection.Rtl else LayoutDirection.Ltr)
    ) {
        Box(Modifier.fillMaxSize()) {
            ParBackground()
            val regSt by app.par.engine.Registry.status.collectAsState()
            LaunchedEffect(Unit) { app.par.engine.Registry.init(ctx); app.par.engine.Registry.check(ctx, true) }
            if (regSt == "pending" || regSt == "blocked") LockScreen() else
            MainContent(
                night = night,
                onNight = { night = it; prefs.edit().putBoolean("night", it).apply() },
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
    var showDev by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val rscope = androidx.compose.runtime.rememberCoroutineScope()
    OnResume { refresh(); rscope.launch { app.par.engine.Registry.check(ctx) } }
    LaunchedEffect(Unit) { Updater.check(ctx) }

    val score by animateIntAsState(Booster.score(mem, storage), tween(900), label = "score")

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                val now = System.currentTimeMillis()
                taps = if (now - lastTap < 1500) taps + 1 else 1
                lastTap = now
                if (taps >= 7) { taps = 0; showDev = true }
            }) { LogoMark(40) }
            Spacer(Modifier.width(10.dp))
            T(if (fa) "میرزا" else "Mirza", 22.sp, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Share, size = 40) {
                try {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Mirza", "https://github.com/mohammadmahdi12121382-boop/Par-Android/releases/latest/download/Par.apk"))
                    android.widget.Toast.makeText(ctx, tr(fa, "لینک دانلود میرزا کپی شد", "Mirza download link copied"), android.widget.Toast.LENGTH_SHORT).show()
                } catch (e: Exception) { }
            }
            Spacer(Modifier.width(8.dp))
            LangSwitch(fa, onLang)
            Spacer(Modifier.width(8.dp))
            GlassSwitch(checked = night, onChange = onNight)
        }

        Spacer(Modifier.height(16.dp))
        UpdateBanner()

        if (showDev) Box(Modifier.fillMaxWidth().weight(1f)) { DevPanel { showDev = false } } else AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 12 }) togetherWith fadeOut(tween(140))
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
            label = "tabs"
        ) { t ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp)
            ) {
                when (t) {
                    0 -> HomeTab(mem, storage, score, onFinished = refresh)
                    1 -> CleanTab(onChanged = refresh)
                    2 -> BoostTab(mem = mem, onChanged = refresh)
                    3 -> NetTab()
                    else -> BypassTab()
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        BottomNav(
            listOf(Icons.Rounded.Home, Icons.Rounded.CleaningServices, Icons.Rounded.BatteryChargingFull, Icons.Rounded.Wifi, Icons.Rounded.Public),
            if (fa) listOf("خانه", "پاک‌سازی", "سرعت", "اینترنت", "تحریم") else listOf("Home", "Clean", "Boost", "Net", "Bypass"),
            tab, { tab = it }
        )
        Spacer(Modifier.height(10.dp))
    }
}
