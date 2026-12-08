package app.par.ui

import android.app.Activity
import android.content.Context
import android.net.VpnService
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import app.par.engine.Shadowmere
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.par.engine.Carrier
import app.par.engine.ConfigSources
import app.par.engine.CrashLog
import app.par.engine.ParProxyService
import app.par.engine.ProxyNode
import app.par.engine.Tweaks
import app.par.engine.ProxyParser
import app.par.engine.TorRunner
import app.par.engine.ProxyResult
import app.par.engine.ProxyStore
import app.par.engine.ProxyTester
import app.par.engine.resolved
import app.par.engine.XrayRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun ConnectPage(tag: String, fan: Boolean, warp: Boolean = false, shadow: Boolean = false, zeus: Boolean = false, onBack: () -> Unit) {
    val special = fan || warp || shadow || zeus
    val accentC = if (warp) Color(0xFFFFB020) else if (shadow) Color(0xFF4DA3FF) else if (zeus) Color(0xFFB57BFF) else FanRed
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("par", Context.MODE_PRIVATE) }
    val active by ParProxyService.active.collectAsState()
    val failed by ParProxyService.failed.collectAsState()
    var carrier by remember { mutableStateOf(Carrier.byId(prefs.getString("carrier", null)) ?: Carrier.detect(ctx)) }
    var phase by remember { mutableIntStateOf(0) } // 0 آماده ، 1 دریافت ، 2 تأخیر ، 3 سرعت
    val rows = remember { mutableStateListOf<ProxyResult>() }
    var saved by remember { mutableStateOf(ProxyStore.sorted(ProxyStore.load(ctx, carrier, tag))) }
    var ytMs by remember { mutableIntStateOf(-3) }
    var zSub by remember { mutableStateOf(prefs.getString("zeus_sub", "") ?: "") }
    var zPanel by remember { mutableStateOf(prefs.getString("zeus_panel", "") ?: "") }
    var showPanel by remember { mutableStateOf(false) }
    var scc by remember { mutableStateOf(prefs.getString("shadow_cc", "") ?: "") }
    var starting by remember { mutableStateOf(false) }
    var stat by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<ProxyNode?>(null) }
    var crash by remember { mutableStateOf(CrashLog.report(ctx)) }
    val ready = remember { XrayRunner.available(ctx) }
    val busy = phase != 0

    fun connect(n: ProxyNode) {
        ytMs = -3
        starting = true
        scope.launch {
            val rn = withContext(Dispatchers.IO) { n.resolved() }
            ParProxyService.start(ctx, n.name, rn.outbound.toString())
            delay(2500)
            if (ParProxyService.active.value != null) {
                ytMs = withContext(Dispatchers.IO) { ProxyTester.probe(ParProxyService.PORT) }
            }
            starting = false
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val p = pending
        pending = null
        if (res.resultCode == Activity.RESULT_OK && p != null) connect(p)
        else Toast.makeText(ctx, tr(fa, "اجازه داده نشد", "Permission not granted"), Toast.LENGTH_SHORT).show()
    }

    fun connectOrAsk(n: ProxyNode) {
        val i = VpnService.prepare(ctx)
        if (i == null) connect(n) else {
            pending = n
            consent.launch(i)
        }
    }

    fun pickCarrier(c: Carrier) {
        if (busy) return
        carrier = c
        prefs.edit().putString("carrier", c.id).apply()
        saved = ProxyStore.sorted(ProxyStore.load(ctx, c, tag))
        rows.clear()
    }

    /** fetch=true: کانفیگ تازه می‌گیره؛ false: فقط ذخیره‌شده‌ها رو دوباره می‌سنجه */
    fun run(fetch: Boolean, custom: List<ProxyNode>? = null) {
        if (busy) return
        val c = carrier
        scope.launch {
            rows.clear(); ytMs = -3
            val nodes: List<ProxyNode>
            if (custom != null) nodes = custom
            else if (fetch) {
                phase = 1
                nodes = ConfigSources.fetchCandidates(96)
            } else nodes = saved.map { it.node }
            val keepOld = fetch || custom != null
            if (nodes.isEmpty()) {
                phase = 0
                val st = ConfigSources.lastStat
                stat = tr(fa, "منبعی در دسترس نبود (${num(fa, st.first)}/${num(fa, st.second)}) — اینترنت یا فیلترینگ GitHub", "No source reachable (${st.first}/${st.second}) — internet or GitHub blocked")
                Toast.makeText(ctx, tr(fa, "کانفیگی پیدا نشد", "No configs found"), Toast.LENGTH_LONG).show()
                return@launch
            }
            rows.addAll(nodes.map { ProxyResult(it, -2) })
            phase = 2
            val slow = c == Carrier.TCI || c == Carrier.OTHER
            val res = ProxyTester.testAll(ctx, nodes, batch = if (warp) 12 else if (slow) 16 else 24, timeoutMs = if (warp) 9000 else if (slow) 8000 else 5000) { r ->
                val i = rows.indexOfFirst { it.node.key == r.node.key }
                if (i >= 0) rows[i] = r
            }
            saved = ProxyStore.merge(ctx, c, res, keepOld = keepOld, tag = tag)
            val okN = res.count { it.ms >= 0 }
            val st = ConfigSources.lastStat
            stat = if (fetch && custom == null) tr(fa, "از ${num(fa, nodes.size)} کانفیگ، ${num(fa, okN)} تا یوتیوب رو باز کرد (منبع: ${num(fa, st.first)}/${num(fa, st.second)})",
                "$okN of ${nodes.size} configs opened YouTube (sources ${st.first}/${st.second})")
            else tr(fa, "${num(fa, okN)} از ${num(fa, nodes.size)} هنوز کار می‌کنه", "$okN of ${nodes.size} still work")
            val top = ProxyStore.sorted(res).filter { it.ms >= 0 }.take(8)
            if (top.isNotEmpty()) {
                phase = 3
                val sp = ProxyTester.speedTop(ctx, top) { r ->
                    val i = rows.indexOfFirst { it.node.key == r.node.key }
                    if (i >= 0) rows[i] = r
                }
                val all = res.map { r -> sp.firstOrNull { it.node.key == r.node.key } ?: r }
                saved = ProxyStore.merge(ctx, c, all, keepOld = keepOld, tag = tag)
            }
            rows.clear()
            phase = 0
            val best = saved.firstOrNull { it.ms >= 0 && (!shadow || scc.isEmpty() || it.cc == scc) }
            if (best != null) connectOrAsk(best.node)
            else Toast.makeText(ctx, tr(fa, "هیچ کانفیگی یوتیوب رو باز نکرد", "No config could open YouTube"), Toast.LENGTH_LONG).show()
        }
    }

    fun warpSearch() {
        scope.launch {
            stat = tr(fa, "در حال ساخت حساب وارپ…", "Creating WARP account…")
            try {
                val a = withContext(Dispatchers.IO) { app.par.engine.Warp.account(ctx) }
                stat = ""
                run(false, app.par.engine.Warp.candidates(a))
            } catch (e: Exception) {
                stat = tr(fa, "ساخت حساب وارپ نشد (${(e.message ?: "").take(60)})", "Could not create a WARP account (${(e.message ?: "").take(60)})")
            }
        }
    }

    fun zeusSearch() {
        scope.launch {
            val u = zSub.trim()
            if (!u.startsWith("http")) { stat = tr(fa, "لینک اشتراک را بنویس", "Enter the subscription link"); return@launch }
            prefs.edit().putString("zeus_sub", u).apply()
            stat = tr(fa, "در حال گرفتن اشتراک…", "Fetching subscription…")
            val nodes = withContext(Dispatchers.IO) {
                try {
                    val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 12000; c.readTimeout = 15000
                    c.setRequestProperty("User-Agent", "v2rayNG/1.8.0")
                    val t = c.inputStream.bufferedReader().readText()
                    ProxyParser.parseList(t).take(96)
                } catch (e: Exception) { emptyList() }
            }
            if (nodes.isEmpty()) stat = tr(fa, "از این لینک کانفیگی نیامد", "No configs came from this link")
            else { stat = ""; run(false, nodes) }
        }
    }

    fun shadowSearch() {
        scope.launch {
            stat = tr(fa, "در حال گرفتن کانفیگ از شادومیر…", "Fetching from Shadowmere…")
            val nodes = Shadowmere.fetch(scc)
            if (nodes.isEmpty()) {
                stat = tr(fa, "از شادومیر چیزی نیامد (${Shadowmere.lastError.ifEmpty { "لیست خالی" }})", "Nothing from Shadowmere (${Shadowmere.lastError.ifEmpty { "empty list" }})")
            } else { stat = ""; run(false, nodes) }
        }
    }

    fun refreshSaved() { saved = ProxyStore.sorted(ProxyStore.load(ctx, carrier, tag)) }
    val listAll = if (shadow && scc.isNotEmpty()) saved.filter { it.cc.isEmpty() || it.cc == scc } else saved

    val doneCount = rows.count { it.ms != -2 }
    val prog = if (rows.isEmpty()) 0f else doneCount / rows.size.toFloat()
    val orbState = when {
        active != null -> 2
        busy || starting -> 1
        else -> 0
    }
    if (showPanel) ZeusPanelDialog(zPanel) { showPanel = false }
    val best = listAll.firstOrNull { it.ms >= 0 }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val cr = crash
        if (cr != null) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = Bad.copy(alpha = 0.18f), pad = 12) {
                Column {
                    T(tr(fa, "دفعه‌ی قبل موقع اتصال بسته شد. این متن رو بفرست:", "Closed while connecting last time. Send this text:"), 12.sp, FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    T(cr.take(900), 10.sp, FontWeight.Normal, pal.sub)
                    Spacer(Modifier.height(6.dp))
                    T("✕", 14.sp, FontWeight.Bold, Orange, Modifier.clickable { CrashLog.clear(ctx); crash = null }.padding(4.dp))
                }
            }
        }

        if (!ready) {
            Tile(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = Bad.copy(alpha = 0.18f), pad = 14) {
                T(tr(fa, "این نسخه موتور اتصال نداره (ساختش ناموفق بود).", "This build has no connection engine (it failed to build)."), 13.sp)
            }
            return@Column
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Icons.Rounded.ArrowBack, size = 44, bg = pal.card, tint = Orange) { onBack() }
            Spacer(Modifier.width(12.dp))
            T(if (fan) tr(fa, "فن میرزا", "Mirza Fan") else if (warp) tr(fa, "وارپ", "WARP") else if (shadow) tr(fa, "شادومیر", "Shadowmere") else if (zeus) "ZEUS" else tr(fa, "حالت سریع", "Fast mode"), 18.sp, FontWeight.Bold)
        }
        if (fan) FanCard(busy) { nodes -> run(false, nodes) }

        // دکمه‌ی بزرگ اتصال
        Pop(0) {
            val tap: () -> Unit = {
                when {
                    orbState == 2 -> { ParProxyService.stop(ctx); Toast.makeText(ctx, tr(fa, "قطع شد", "Disconnected"), Toast.LENGTH_SHORT).show() }
                    orbState == 1 -> {}
                    best != null -> connectOrAsk(best.node)
                    fan -> {}
                    warp -> warpSearch()
                    shadow -> shadowSearch()
                    zeus -> zeusSearch()
                    else -> run(true)
                }
            }
            if (special) {
                Tile(
                    Modifier.fillMaxWidth(), RoundedCornerShape(40.dp),
                    brush = Brush.verticalGradient(listOf(if (warp) Color(0xFF3A2A10) else if (shadow) Color(0xFF12283F) else if (zeus) Color(0xFF2B1B45) else Color(0xFF3A1416), Color(0xFF15161A))), pad = 4
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (warp) ConnectOrb(orbState, Color(0xFFFFB020), Color(0xFFE58A00), Color(0xFFFFE2A8)) { tap() }
                        else if (zeus) ConnectOrb(orbState, Color(0xFFB57BFF), Color(0xFF7B3FD1), Color(0xFFE3CCFF)) { tap() }
                        else if (shadow) ConnectOrb(orbState, Color(0xFF4DA3FF), Color(0xFF2A6FC4), Color(0xFFB8D9FF)) { tap() }
                        else ConnectOrb(orbState, FanRed, FanRedDeep, Color(0xFFFF9A8F)) { tap() }
                    }
                }
            } else {
                ConnectOrb(orbState) { tap() }
            }
        }

        // یک خط وضعیت
        Box(Modifier.heightIn(min = 26.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            T(
                when {
                    phase == 1 -> "…"
                    phase == 2 -> num(fa, doneCount) + " / " + num(fa, rows.size)
                    phase == 3 -> "Mbps …"
                    active != null && ytMs >= 0 -> "YouTube  " + num(fa, ytMs) + " ms"
                    active != null && ytMs == -1 -> "YouTube ✕"
                    active != null -> "…"
                    failed -> "✕"
                    stat.isNotEmpty() -> stat
                    best != null -> tr(fa, "برای وصل شدن لمس کن", "Tap to connect")
                    else -> tr(fa, "برای پیدا کردن کانفیگ لمس کن", "Tap to find a config")
                },
                14.sp, FontWeight.SemiBold, if (active != null && ytMs >= 0) Good else pal.sub, align = TextAlign.Center
            )
        }

        if (phase == 2) Bar(prog, Modifier.padding(horizontal = 40.dp))

        if (!warp) Pop(1) { FragmentRow() }

        // اپراتور
        Pop(1) {
            Row(Modifier.fillMaxWidth().frosted(CircleShape, 8.dp).padding(4.dp)) {
                Carrier.values().forEach { c ->
                    val sel = c == carrier
                    val bgA by animateFloatAsState(if (sel) 1f else 0f, tween(250), label = "cs")
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(Orange.copy(alpha = bgA))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pickCarrier(c) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        T(tr(fa, c.fa.substringBefore(" /"), c.en.substringBefore(" /")), 11.sp, FontWeight.SemiBold,
                            if (sel) Color.White else pal.sub, align = TextAlign.Center)
                    }
                }
            }
        }

        if (zeus) Pop(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), pad = 14) {
                    Column {
                        T("ZEUS PANEL", 15.sp, FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        T(tr(fa, "پنل مدیریت پروکسی روی Cloudflare، ساخته‌ی PANEL_ZEUS. اگر راضی بودی، به مخزنش در گیت‌هاب ستاره بده.",
                            "A Cloudflare proxy-management panel by PANEL_ZEUS. If you like it, please star its GitHub repo."), 12.sp, FontWeight.Normal, pal.sub)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RoundBtn(Icons.Rounded.Star, size = 44, bg = pal.card2, tint = Orange) {
                                try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/panel-zeus/Z-E-U-S")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
                            }
                        }
                    }
                }
                Field(zSub, { zSub = it }, tr(fa, "لینک اشتراک (Subscription) از پنل ZEUS", "Subscription link from your ZEUS panel"), false, androidx.compose.ui.text.input.KeyboardType.Uri)
                Field(zPanel, { zPanel = it; prefs.edit().putString("zeus_panel", it).apply() }, tr(fa, "آدرس پنل ZEUS خودت", "Your ZEUS panel address"), false, androidx.compose.ui.text.input.KeyboardType.Uri)
                if (zPanel.startsWith("http")) RoundBtn(Icons.Rounded.Public, size = 48, bg = pal.card, tint = Orange) { showPanel = true }
            }
        }

        if (shadow) Pop(2) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val opts = listOf("") + Shadowmere.COUNTRIES
                opts.forEach { c ->
                    val sel = scc == c
                    Box(
                        Modifier.clip(CircleShape).background(if (sel) accentC else pal.card)
                            .clickable { if (!busy) { scc = c; prefs.edit().putString("shadow_cc", c).apply() } }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        val flag = if (c.isEmpty()) "\uD83C\uDF10" else String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
                        T(if (c.isEmpty()) flag + " " + tr(fa, "همه", "All") else "$flag $c", 13.sp, FontWeight.SemiBold, if (sel) Color.White else pal.sub)
                    }
                }
            }
        }

        Pop(2) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (special) Spacer(Modifier.weight(1f)) else Box(Modifier.weight(1f)) {
                    InfoRow(
                        "", tr(fa,
                            "میرزا کانفیگ‌های رایگان رو می‌گیره، روی اینترنت خودت با یوتیوب (تأخیر و سرعت دانلود) تست می‌کنه و بهترین‌ها رو برای هر اپراتور جدا نگه می‌داره. دکمه‌ی وسط به بهترین ذخیره‌شده وصل می‌شه. ⚠️ کانفیگ‌های رایگان عمومی ناشناسن و صاحبشون می‌تونه ترافیکت رو ببینه؛ برای بانک و حساب‌های حساس استفاده نکن.",
                            "Mirza fetches free configs, tests them on your connection with YouTube (latency + download speed) and keeps the best per carrier. The big button connects to the best saved one. ⚠️ Free public configs are run by unknown people who can see your traffic; don't use them for banking or sensitive accounts.")
                    )
                }
                if (saved.isNotEmpty()) {
                    if (saved.any { it.fav }) {
                        RoundBtn(Icons.Rounded.DeleteForever, size = 44, bg = pal.card, tint = Bad, enabled = !busy) {
                            saved = ProxyStore.clear(ctx, carrier, false, tag)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    RoundBtn(Icons.Rounded.Delete, size = 44, bg = pal.card, tint = Bad, enabled = !busy) {
                        saved = ProxyStore.clear(ctx, carrier, true, tag)
                    }
                    Spacer(Modifier.width(8.dp))
                    RoundBtn(Icons.Rounded.Refresh, size = 44, bg = pal.card, tint = Orange, enabled = !busy) { run(false) }
                    Spacer(Modifier.width(8.dp))
                }
                if (!fan) RoundBtn(Icons.Rounded.Search, size = 44, enabled = !busy) { if (warp) warpSearch() else if (shadow) shadowSearch() else if (zeus) zeusSearch() else run(true) }
            }
        }

        val shown: List<ProxyResult> =
            if (busy && rows.isNotEmpty()) ProxyStore.sorted(rows.toList()).filter { it.ms != -1 }.take(12)
            else listAll.take(15)
        if (special) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.chunked(2).forEachIndexed { ri, pair ->
                    Pop(3 + minOf(ri, 8)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { r ->
                                val isActive = active == r.node.name
                                Tile(
                                    Modifier.weight(1f).clickable { if (r.ms >= 0 && !busy) connectOrAsk(r.node) },
                                    RoundedCornerShape(22.dp), pad = 12
                                ) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            T((if (r.ms >= 0) (r.flag.ifEmpty { "\uD83C\uDF10" }) + "  " else "") + r.node.name.substringAfter("· ", "").ifEmpty { tr(fa, "دامنه", "Domain") }.take(15), 11.sp, FontWeight.Medium, pal.sub, Modifier.weight(1f))
                                            if (isActive) Icon(Icons.Rounded.Check, null, tint = Good, modifier = Modifier.size(16.dp))
                                            if (r.ms >= 0 || r.fav) Icon(
                                                if (r.fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, null,
                                                tint = if (r.fav) accentC else pal.sub,
                                                modifier = Modifier.size(24.dp).clip(CircleShape).clickable { saved = ProxyStore.toggleFav(ctx, carrier, r.node.key, tag) }.padding(2.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        T(
                                            when {
                                                r.ms >= 0 && r.mbps > 0 -> num(fa, r.mbps / 8, 1) + " MB/s"
                                                r.ms >= 0 -> num(fa, r.ms) + " ms"
                                                r.ms == -2 -> "…"
                                                else -> "✕"
                                            },
                                            17.sp, FontWeight.Bold, accentC
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEachIndexed { i, r ->
                Pop(3 + minOf(i, 8)) {
                    FillPill(
                        label = (if (r.ms >= 0) (r.flag.ifEmpty { "\uD83C\uDF10" }) + "  " else "") + r.node.proto.uppercase() + "  " + r.node.name.take(16),
                        value = when {
                            r.ms >= 0 && r.mbps > 0 -> num(fa, r.mbps / 8, 1) + " MB/s"
                            r.ms >= 0 -> num(fa, r.ms) + " ms"
                            r.ms == -2 -> "…"
                            else -> "✕"
                        },
                        frac = when {
                            r.ms >= 0 && r.mbps > 0 -> (r.mbps / 20.0).toFloat()
                            r.ms >= 0 -> 0.25f
                            else -> 0.1f
                        },
                        trailing = if (active == r.node.name) Icons.Rounded.Check else null,
                        star = if (r.ms >= 0 || r.fav) r.fav else null,
                        onStar = { saved = ProxyStore.toggleFav(ctx, carrier, r.node.key, tag) }
                    ) { if (r.ms >= 0 && !busy) connectOrAsk(r.node) }
                }
            }
        }
    }
}

/** دکمه‌ی اتصال: بی‌حال → ستاره‌ی چرخان با نقطه‌های شناور → دایره‌ی نارنجی با موج مایع */
@Composable
private fun ConnectOrb(state: Int, accent: Color = Orange, accent2: Color = OrangeDeep, dots: Color = Color(0xFF1B1C21), onClick: () -> Unit) {
    val pal = LocalPal.current
    val inf = rememberInfiniteTransition(label = "orb")
    val t by inf.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "t")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing)), label = "sp")
    val glow by inf.animateFloat(0.6f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "gl")
    val on by animateFloatAsState(if (state == 2) 1f else 0f, tween(700), label = "on")
    val press = remember { MutableInteractionSource() }

    Box(
        Modifier.size(300.dp).clickable(interactionSource = press, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        // نقطه‌های شناور وقتی در حال اتصاله
        if (state == 1) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2; val cy = size.height / 2
                for (i in 0 until 16) {
                    val r = 100.dp.toPx() + (i % 5) * 9.dp.toPx()
                    val a = t * (if (i % 2 == 0) 1 else -1) * (0.6f + (i % 3) * 0.35f) + i * 0.39f
                    val p = Offset(cx + cos(a) * r, cy + sin(a) * r)
                    drawCircle(dots.copy(alpha = 0.35f + 0.4f * ((i % 4) / 4f)), (2 + i % 3).dp.toPx(), p)
                }
            }
        }
        // هاله‌ی نارنجی وقتی وصله
        if (on > 0.01f) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.35f * on * glow), Color.Transparent), center, size.width / 2),
                    size.width / 2
                )
            }
        }
        // خود دایره
        Box(
            Modifier.size(170.dp).scale(0.94f + 0.06f * on)
                .clip(CircleShape)
                .background(if (on > 0.5f) Brush.verticalGradient(listOf(accent, accent2)) else Brush.verticalGradient(listOf(pal.card, pal.card2)))
        ) {
            // موج‌ها
            if (on > 0.01f) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(0f, 0f, w, h)) }
                    clipPath(circle) {
                        for (k in 0 until 3) {
                            val path = Path()
                            val base = h * (0.38f + 0.12f * k) + 6.dp.toPx() * sin(t * (1 + k) + k)
                            path.moveTo(0f, h)
                            var x = 0f
                            while (x <= w + 4f) {
                                val y = base + 10.dp.toPx() * sin(x / w * 2f * PI.toFloat() * (1.2f + 0.4f * k) + t * (if (k % 2 == 0) 2 else -2) + k)
                                path.lineTo(x, y); x += 6f
                            }
                            path.lineTo(w, h); path.close()
                            drawPath(path, Color.White.copy(alpha = (0.13f + 0.08f * k) * on))
                        }
                    }
                }
            }
            Crossfade(state, animationSpec = tween(450), label = "orbIcon", modifier = Modifier.fillMaxSize()) { st ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (st) {
                        0 -> Icon(Icons.Rounded.PowerSettingsNew, null, tint = accent.copy(alpha = 0.9f), modifier = Modifier.size(64.dp))
                        1 -> Canvas(Modifier.size(54.dp).scale(1f)) {
                            val c = Offset(size.width / 2, size.height / 2)
                            val R = size.width / 2
                            val path = Path()
                            for (i in 0 until 8) {
                                val a = (spin + i * 45f) * (PI.toFloat() / 180f)
                                val rr = if (i % 2 == 0) R else R * 0.3f
                                val p = Offset(c.x + cos(a) * rr, c.y + sin(a) * rr)
                                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                            }
                            path.close()
                            drawPath(path, Color(0xFF1B1C21))
                        }
                        else -> Icon(Icons.Rounded.PowerSettingsNew, null, tint = Color.White, modifier = Modifier.size(64.dp))
                    }
                }
            }
        }
    }
}


/** صفحه‌ی اصلی تحریم: مثل منوی گوشی، هر روش یه آیکون با اسم زیرش */
@Composable
fun BypassTab() {
    val fa = LocalFa.current
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page != 0) { page = 0 }
    androidx.compose.animation.AnimatedContent(
        targetState = page,
        transitionSpec = { (androidx.compose.animation.fadeIn(tween(260)) + androidx.compose.animation.scaleIn(tween(260), 0.94f)) togetherWith androidx.compose.animation.fadeOut(tween(120)) },
        label = "bypassPage"
    ) { pg ->
        when (pg) {
            1 -> ConnectPage("", false) { page = 0 }
            2 -> ConnectPage("fan", true) { page = 0 }
            3 -> ConnectPage("warp", false, true) { page = 0 }
            4 -> TorPage(TorRunner, "Tor", tr(fa, "تور", "Tor")) { page = 0 }
            6 -> TorPage(app.par.engine.AetherRunner, "Aether", "Aether", true) { page = 0 }
            5 -> ConnectPage("shadow", false, false, true) { page = 0 }
            7 -> ConnectPage("zeus", false, false, false, true) { page = 0 }
            else -> Box(
                Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(36.dp))
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(app.par.R.drawable.mirza_bg), null,
                    Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.62f to Color.Transparent, 1f to Color(0xCC000000))
                    )
                )
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pop(0, Modifier.weight(1f)) { AppIcon(Icons.Rounded.Bolt, tr(fa, "حالت سریع", "Fast mode")) { page = 1 } }
                        Pop(1, Modifier.weight(1f)) { AppIcon(Icons.Rounded.AutoAwesome, tr(fa, "فن میرزا", "Mirza Fan")) { page = 2 } }
                        Pop(2, Modifier.weight(1f)) { AppIcon(Icons.Rounded.Cloud, tr(fa, "وارپ", "WARP")) { page = 3 } }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pop(3, Modifier.weight(1f)) { AppIcon(Icons.Rounded.Security, tr(fa, "تور", "Tor")) { page = 4 } }
                        Pop(4, Modifier.weight(1f)) { AppIcon(Icons.Rounded.Public, tr(fa, "شادومیر", "Shadowmere")) { page = 5 } }
                        Pop(5, Modifier.weight(1f)) { AppIcon(Icons.Rounded.VpnLock, tr(fa, "اتر", "Aether")) { page = 6 } }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pop(6, Modifier.weight(1f)) { AppIcon(Icons.Rounded.Bolt, "ZEUS") { page = 7 } }
                        Spacer(Modifier.weight(2f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "ai")
    Column(
        Modifier.fillMaxWidth().scale(sc).clickable(interactionSource = src, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(76.dp).clip(RoundedCornerShape(26.dp)).background(OrangeBrush), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(8.dp))
        T(label, 12.sp, FontWeight.SemiBold, Color.White, align = TextAlign.Center)
    }
}

private val FanRed = Color(0xFFE5483F)
private val FanRedDeep = Color(0xFFB02A28)


/** کلید «تکه‌تکه کردن» (فرگمنت TLS) برای دور زدن فیلتر SNI */
@Composable
private fun FragmentRow() {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    var on by remember { mutableStateOf(Tweaks.fragment(ctx)) }
    val knob by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 400f), label = "frag")
    InfoRow(
        tr(fa, "فرگمنت", "Fragment"),
        tr(fa, "بسته‌ی اول اتصال امن را تکه‌تکه می‌فرستد تا فیلتر نتواند اسم سایت را ببیند. اگر وصل نشد خاموشش کن و دوباره جستجو کن.",
            "Splits the first secure-connection packet so the filter can't read the site name. If it won't connect, turn it off and search again."),
        trailing = {
            Box(
                Modifier.width(52.dp).height(30.dp).clip(CircleShape)
                    .background(if (on) Orange else pal.card2)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        on = !on; Tweaks.setFragment(ctx, on)
                    }.padding(3.dp)
            ) {
                Box(Modifier.padding(start = (22f * knob.coerceIn(0f, 1f)).dp).size(24.dp).clip(CircleShape).background(Color.White))
            }
        }
    )
}


/** «تور» با پل Snowflake؛ همه‌چیز داخل برنامه، بدون اپ دیگه */
@Composable
private fun TorPage(tun: app.par.engine.Tunnel, name: String, title: String, aether: Boolean = false, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val fa = LocalFa.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val active by ParProxyService.active.collectAsState()
    val pct by tun.progress.collectAsState()
    val line by tun.last.collectAsState()
    var starting by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val orbState = if (active == name) 2 else if (starting) 1 else 0
    val purple = Color(0xFF8E5AB5)

    fun go() {
        err = ""
        starting = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { tun.start(ctx) }
            if (ok) {
                ParProxyService.start(ctx, name, tun.outbound().toString())
                delay(2500)
                if (ParProxyService.active.value == null) err = tr(fa, "VPN بالا نیامد", "VPN did not start")
            } else err = tr(fa, "وصل نشد", "Could not connect") + ": " + tun.last.value
            starting = false
        }
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) go()
        else Toast.makeText(ctx, tr(fa, "اجازه داده نشد", "Permission not granted"), Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Icons.Rounded.ArrowBack, size = 44, bg = pal.card, tint = Orange) { onBack() }
            Spacer(Modifier.width(12.dp))
            T(title, 18.sp, FontWeight.Bold)
        }
        if (aether) {
            var m by remember { mutableIntStateOf(app.par.engine.AetherRunner.mode) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(tr(fa, "وارپ", "WARP"), tr(fa, "وارپ + سایفون", "WARP + Psiphon")).forEachIndexed { i, lbl ->
                    val sel = m == i
                    Box(
                        Modifier.weight(1f).clip(CircleShape).background(if (sel) Orange else pal.card)
                            .clickable { if (orbState == 0) { m = i; app.par.engine.AetherRunner.mode = i } }.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) { T(lbl, 13.sp, FontWeight.SemiBold, if (sel) Color.White else pal.sub) }
                }
            }
        }
        Pop(0) {
            Tile(
                Modifier.fillMaxWidth(), RoundedCornerShape(40.dp),
                brush = Brush.verticalGradient(listOf(Color(0xFF2E1B3D), Color(0xFF15161A))), pad = 4
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ConnectOrb(orbState, purple, Color(0xFF5E3A80), Color(0xFFD3B4EE)) {
                        when (orbState) {
                            2 -> { ParProxyService.stop(ctx); tun.stop() }
                            1 -> {}
                            else -> {
                                val i = VpnService.prepare(ctx)
                                if (i == null) go() else consent.launch(i)
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.heightIn(min = 26.dp).padding(horizontal = 12.dp).fillMaxWidth().clickable {
            try {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("log", tun.logText()))
                Toast.makeText(ctx, tr(fa, "گزارش کپی شد", "Log copied"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { }
        }, contentAlignment = Alignment.Center) {
            T(
                when {
                    orbState == 2 -> tr(fa, "وصل است", "Connected")
                    starting -> num(fa, pct) + "٪  " + line.take(90)
                    err.isNotEmpty() -> err
                    else -> tr(fa, "برای وصل شدن لمس کن", "Tap to connect")
                },
                14.sp, FontWeight.SemiBold, if (orbState == 2) Good else if (err.isNotEmpty()) Bad else pal.sub, align = TextAlign.Center
            )
        }
        if (starting) Bar(pct / 100f, Modifier.padding(horizontal = 40.dp))
        InfoRow(
            "", if (aether) tr(fa, "هسته‌ی Aether (همان PattNG): WARP روی MASQUE که شبیه ترافیک عادی وب است. «وارپ + سایفون» ترافیک را از WARP و بعد سایفون رد می‌کند. بار اول پیدا کردن مسیر ممکن است تا چند دقیقه طول بکشد.",
                "Aether core (same as PattNG): WARP over MASQUE that looks like ordinary web traffic. \"WARP + Psiphon\" chains traffic through WARP then Psiphon. The first route search can take a few minutes.")
            else tr(fa, "از پل Snowflake استفاده می‌کند. بار اول ممکن است تا دو دقیقه طول بکشد و سرعتش از بقیه‌ی روش‌ها کمتر است؛ در عوض سخت‌تر از همه بسته می‌شود.",
                "Uses Snowflake bridges. First connect may take up to two minutes and it is slower than other methods, but it is the hardest to block.")
        )
    }
}


/** پنل ZEUS خودِ کاربر داخل برنامه (فقط نمایش صفحه‌ی خودش) */
@Composable
private fun ZeusPanelDialog(url: String, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF15161A))) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    android.webkit.WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = android.webkit.WebViewClient()
                        loadUrl(url)
                    }
                }
            )
            RoundBtn(Icons.Rounded.ArrowBack, size = 44, bg = Color(0xCC15161A), tint = Orange) { onClose() }
        }
    }
}
