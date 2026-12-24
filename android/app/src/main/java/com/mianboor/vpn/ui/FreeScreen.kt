package com.mianboor.vpn.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mianboor.vpn.AppPrefs
import com.mianboor.vpn.ConfigItem
import com.mianboor.vpn.FreeNet
import com.mianboor.vpn.MianboorVpnService
import com.mianboor.vpn.Phase
import com.mianboor.vpn.R
import com.mianboor.vpn.RealPing
import com.mianboor.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * ── میانبر آزاد (بخش اینترنت رایگان) — خانه‌های اسمِ شبکه + دکمهٔ پاور ──
 *
 * v2.18 — نام و زبان بصری این بخش کاملاً خانوادگیِ «میانبر» شد؛ بدون حتی یک
 * ارجاع به پروژهٔ بیرونی. گرافیک هم‌تراز منوی اصلی شد: حلقهٔ ضربان‌دار و
 * هالهٔ تنفس دکمهٔ پاور، رفلکس ملوِ شیشه روی کارت شبکه‌ها و قرص مرکزی،
 * بازخورد لمس نرم خانه‌ها و ورود/خروج نرم کارت نشست. هیچ خطی از منطق اتصال
 * تغییر نکرده — این کامیت فقط لایهٔ نمایش است.
 *
 * v2.19 — پس‌زمینهٔ تونل، هم‌زبان سایت میانبر: حلقه‌های پرسپکتیو با رانش
 * بسیار آرام رو به نور؛ وقتی اتصال موفق شد حرکت تندتر می‌شود و نور انتهای
 * تونل بزرگ‌تر و پرنورتر می‌شود («رسیدن به نور»). هالهٔ پاور هم وقتی وصل
 * پخش‌تر می‌شود. لوگوی پروتکل‌ها حذف شد — فقط اسم‌ها با تایپ کمی بزرگ‌تر.
 *
 * v2.20 — جهت تونل اصلاح شد: حلقه‌ها از نورِ انتهای تونل بیرون می‌زنند و بزرگ
 * می‌شوند — انگار در حال حرکت به سمت نور خروجیم، نه وارد شدن به تونل. مرکز
 * تونل هم دقیقاً روی مرکز دکمهٔ پاور همین صفحه می‌نشیند.
 * دوباره: هیچ خطی از منطق اتصال عوض نشده — فقط لایهٔ نمایش.
 *
 * دو ردیف چهارخانه، هر خانه اسم پروتکل، انتخاب با قرص درخشان،
 * و دکمهٔ پاور اصلی زیرش.
 *
 * کاربر شبکه را انتخاب می‌کند و پاور را می‌زند؛ اپ خودش در پس‌زمینه کاندیدهای
 * همان شبکه را موج‌موجی با تست واقعی می‌سنجد و بی‌سروصدا به سریع‌ترین زندهٔ
 * همان موج وصل می‌شود — اولین موجی که زنده بدهد همان لحظه اتصال می‌شود، پس
 * کاربر معمولاً در چند ثانیه وصل است. هیچ جزئیات فنی جلوی کاربر نیست؛ فقط
 * وضعیت اتصال. پاور وقتی وصل است همان را قطع می‌کند (کانکت/دیسکانکت واقعی).
 */

private enum class FreeStage { IDLE, WORKING, ERR_FETCH, ERR_NONE }

/** d>0 = تاخیر سالم؛ d<0 = تست شد و مرد؛ null = هنوز تست نشده. fragPass = فقط با fragment زنده شد. */
private data class FreeRow(val node: FreeNet.FreeNode, val delay: Long?, val ts: Long, val fragPass: Boolean = false)

/** یک خانهٔ شبکه در گرید — اسم پروتکل (v2.19: بدون لوگو). key همزمان کلید کاندیدها هم هست. */
private data class FreeCell(val key: String, val label: String)

/**
 * v2.24 — وضعیت پینگ زندهٔ هر خانهٔ پروتکل.
 *  ms = null (هنوز سنجیده نشده) | >0 (تاخیر واقعی از دل تونل) | -1 (مرده)
 *  ts = زمان آخرین سنجش واقعی؛ testing = هستهٔ موقت الان در حال سنجش است («…»)
 *  engine = خانهٔ موتوردار — تست زندهٔ ارزان ندارد؛ فقط «زنده/موتور واقعی»
 *  v2.34 — tcpMs = پینگ فوری TCP (دست‌دادن واقعی به خودِ سرور) — عددی که
 *  در ~۱-۲ ثانیهٔ اول زیر هر خانه می‌آید؛ عدد سبز تونلِ واقعی بعداً جایگزینش می‌شود.
 */
private data class TilePing(
    val ms: Long? = null,
    val ts: Long = 0L,
    val testing: Boolean = false,
    val engine: Boolean = false,
    val tcpMs: Long? = null,
)

/** هر خانهٔ قابل‌تست حداکثر هر ۵ ثانیه یک‌بار با تونل واقعی از نو سنجیده می‌شود (v2.25 — قبلاً ۲۰ ثانیه). */
private const val TILE_PING_REFRESH_MS = 5_000L

/** سقف انتظار پاسخ واقعی هر کاندید در پینگ زنده — مرده‌ها زود قضاوت می‌شوند. */
private const val TILE_PING_TIMEOUT_MS = 4_000

/** حداکثر ۴ هستهٔ موقت همزمان — با کادنس ۵ ثانیه‌ای، کل صفحه هر ~۵-۶ ثانیه تازه می‌شود. */
private const val TILE_PING_PARALLEL = 4

/** فقط پروتکل‌هایی که هستهٔ موقت می‌تواند واقعاً بسازد و بسنجد —
 *  v2.33.0: سایه‌سوکس با «shadowsocks» می‌آید (اسم پارسر) + پروتکل‌های sing-box.
 *  میرو/ناایو/اس‌نل/اس‌اس‌اچ/شدوتل‌اس هم پارس و اجرا دارند ولی فعلاً در
 *  استخرهای عمومی کانفیگ زنده‌ای ندارند — اگر آمدند خودکار شنیده می‌شوند. */
private val TILE_PROBEABLE = setOf(
    "vless", "vmess", "trojan", "shadowsocks", "ss",
    "hysteria2", "tuic", "anytls", "socks", "http",
    "naive", "snell", "ssh", "shadowtls",
)

/** یک سلول آمار کارت نشست — برچسب زیر مقدار، مثل اپ اصلی. */
@Composable
private fun FreeStatCell(label: String, value: String, mb: MbColors) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            color = mb.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = mb.dim, fontSize = 10.sp)
    }
}

// fmtBytes از HomeScreen همان بسته استفاده می‌شود — تعریف تکراری ممنوع (v2.13.1)

/** ترتیب خانه‌ها — ردیف بالا از چپ به راست. v2.19: فقط اسم، بدون لوگو.
 *  v2.33.0 — ۱۰ خانوادهٔ پروتکل جدید: VLESS/VMess/Trojan/SS/SS2022/Hysteria2/
 *  TUIC/AnyTLS/SOCKS5/HTTP — هر کدام پینگ زندهٔ واقعی خودش را زیرش می‌گیرند.
 *  ردیف‌های ۳ تا ۵ در یک گرید اسکرول‌شونده با سقف ارتفاع نشسته‌اند. */
private val FREE_ROW1 = listOf(
    FreeCell("masque", "MASQUE"),
    FreeCell("wireguard", "WireGuard"),
    FreeCell("wow", "WoW"),
    FreeCell("lantern", "Lantern"),
)
private val FREE_ROW2 = listOf(
    FreeCell("psiphon", "Psiphon"),
    FreeCell("tor", "Tor"),
    FreeCell("reality", "Reality"),
    FreeCell("vision", "Vision"),
)
private val FREE_ROW3 = listOf(
    FreeCell("shard", "SHARD"),
    FreeCell("vless", "VLESS"),
    FreeCell("vmess", "VMess"),
    FreeCell("trojan", "Trojan"),
)
private val FREE_ROW4 = listOf(
    FreeCell("ss", "Shadowsocks"),
    FreeCell("ss2022", "SS2022"),
    FreeCell("hysteria2", "Hysteria2"),
    FreeCell("tuic", "TUIC"),
)
private val FREE_ROW5 = listOf(
    FreeCell("anytls", "AnyTLS"),
    FreeCell("socks", "SOCKS5"),
    FreeCell("http", "HTTP"),
)
private val FREE_TILES = FREE_ROW1 + FREE_ROW2 + FREE_ROW3 + FREE_ROW4 + FREE_ROW5
private val FREE_KEYS = FREE_TILES.map { it.key }.toSet()

/**
 * v2.16.0 — همهٔ خانه‌های موتوردار: هر خانه یک نردبان واقعی مستقل دارد و
 * با هستهٔ مرجع وصل می‌شود؛ با هستهٔ Xray تست نمی‌شوند — مستقیم وصل می‌شوند.
 *   masque/wireguard/wow/lantern → هستهٔ مرجع (MASQUE H3/H2، وایرگارد، گول)
 *   psiphon/tor                  → هستهٔ سایفون / تور با پل‌های تازه
 *   reality/vision               → نودهای REALITY / XTLS-Vision استخر (تست Xray)
 * v2.32 — فاکسی حذف شد؛ جای آن Reality و Vision (جدیدترین نسل Xray) نشسته‌اند.
 */
private val ENGINE_TILES = setOf("psiphon", "tor", "masque", "wireguard", "wow", "lantern")

private fun linkKey(link: String): String = runCatching {
    MessageDigest.getInstance("SHA-1").digest(link.toByteArray(Charsets.UTF_8))
        .joinToString("") { String.format("%02x", it) }.take(12)
}.getOrDefault(link.hashCode().toString())

private const val FRESH_MS = 2 * 3_600_000L   // نتایج تا ۲ ساعت برای «یک کلیک» معتبرند

/**
 * v2.13.1 — سقف کل جستجوی هر اجرا. پیش‌تر موج‌ها می‌توانستند دقیقه‌ها طول
 * بکشند و کاربر فقط یک حلقهٔ چرخان بی‌پایان می‌دید (همان «فقط در حال کانکت
 * می‌مونه»). حالا بعد از این سقف یا وصلیم یا یک پیام صادقانه — هیچ حالت
 * معلقِ بی‌پایانی وجود ندارد.
 */
private const val PIPELINE_DEADLINE_MS = 45_000L

/** fallback به استخر چرخشی فقط اگر هنوز بخش بزرگی از بودجه باقی باشد. */
private const val FALLBACK_GATE_MS = 22_000L

private fun sortRows(list: List<FreeRow>): List<FreeRow> = list.sortedWith(
    compareBy<FreeRow> { if ((it.delay ?: 0) > 0) 0 else if (it.delay == null) 1 else 2 }
        .thenBy { it.delay ?: Long.MAX_VALUE }
)

@Composable
fun FreeScreen(
    lang: Lang,
    onBack: () -> Unit,
    onConnect: (ConfigItem, Boolean) -> Unit,
) {
    val t = stringsOf(lang)
    val mb = LocalMb.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(FreeStage.IDLE) }

    // v2.24 — متن مرحلهٔ واقعی خط لوله — نه متن تزئینی:
    // هر چیزی که اینجا نمایش داده می‌شود همان است که همین الان واقعاً دارد
    // اتفاق می‌افتد (گرفتن استخر، تست موجی، راه‌اندازی موتور).
    var stageMsg by remember { mutableStateOf<String?>(null) }

    val savedProto = AppPrefs.freeProtocol(ctx)
    val savedActiveFamily = AppPrefs.freeActiveFamily(ctx)
    // v2.13: اگر نشست رایگان فعلی متصل است، همان شبکهٔ وصل‌شده پیش‌فرض است
    var cellKey by remember {
        mutableStateOf(
            when {
                VpnState.freeSession.value && savedActiveFamily in FREE_KEYS -> savedActiveFamily
                savedProto in FREE_KEYS -> savedProto
                else -> "shard"
            }
        )
    }

    /** شبکهٔ انتخابی قبل از سوییچ (اگر تونل فعال بود) — لغو سوییچ همان را برمی‌گرداند */
    var previousKey by remember { mutableStateOf<String?>(null) }

    /** pipeline فعال — لغو با فشار دوبارهٔ پاور */
    var pipelineJob by remember { mutableStateOf<Job?>(null) }

    val phase by VpnState.phase.collectAsState()
    val serverName by VpnState.serverName.collectAsState()
    val serverCountry by VpnState.serverCountry.collectAsState()
    val errorMessage by VpnState.errorMessage.collectAsState()
    // v2.13.1: داده‌های واقعی نشست برای کارت وضعیت وقتی وصل
    val tx by VpnState.txBytes.collectAsState()
    val rx by VpnState.rxBytes.collectAsState()
    val connectedAt by VpnState.connectedAt.collectAsState()
    // v2.34 — درصد اتصال واقعی (از خط لوله + سرویس؛ عدد فقط بالا می‌رود)
    val connectProgress by VpnState.connectProgress.collectAsState()
    val connectStage by VpnState.connectStage.collectAsState()

    // v2.24 — چرخش متن‌های واقعی هنگام CONNECTING سرویس (ساخت تونل + تأیید
    // عبور ترافیک واقعی — همان چیزی که سرویس در این فاز واقعاً انجام می‌دهد)
    var busyRotate by remember { mutableStateOf("") }
    LaunchedEffect(phase, lang) {
        while (phase == Phase.CONNECTING) {
            busyRotate = t.connectingMsgs.random()
            kotlinx.coroutines.delay(1400)
        }
        busyRotate = ""
    }

    val delayCache = remember {
        runCatching { org.json.JSONObject(AppPrefs.freeDelays(ctx)) }.getOrDefault(org.json.JSONObject())
    }

    // ── v2.24 — پینگ زندهٔ واقعی زیر هر پروتکل ──
    // تیک هر ۵ ثانیه؛ هر خانهٔ قابل‌تست حداکثر هر ۲۰ ثانیه یک‌بار با هستهٔ
    // Xray موقت و یک درخواست HTTPS واقعی از دل تونل سنجیده می‌شود (همان
    // RealPing «Real Delay» — نه فقط TCP). اگر عدد سبز دیدی، همان پروتکل
    // همین الان ترافیک واقعی رد کرده و می‌شود به آن وصل شد. خانه‌های
    // موتوردار تست زندهٔ ارزان ندارند — برایشان فقط واقعی‌ها نمایش داده
    // می‌شود: «زنده» (اتصال موفق واقعیِ کمتر از ۴۸ ساعت پیش) یا «موتور
    // واقعی». هیچ عدد ساختگی این صفحه وجود ندارد.
    val tilePings = remember { mutableStateMapOf<String, TilePing>() }
    var familyTick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        familyTick = System.currentTimeMillis()
        val probeLinks = HashMap<String, List<String>>()
        val cursor = HashMap<String, Int>()
        // کاندیدهای قابل‌تست هر خانه — یک‌بار در طول باز بودن صفحه
        for (key in FREE_KEYS) {
            val links = withContext(Dispatchers.IO) {
                runCatching {
                    FreeNet.candidates(ctx, key)
                        .filter { it.protocol in TILE_PROBEABLE }
                        .map { it.link }
                        .distinct()
                }.getOrDefault(emptyList())
            }
            probeLinks[key] = links
            tilePings[key] = if (links.isEmpty()) TilePing(engine = true) else TilePing()
        }
        // v2.34 — موج اول: پینگ TCP فوری برای همهٔ خانه‌ها به‌طور همزمان —
        // عدد واقعیِ «همان لحظه» زیر هر پروتکل، قبل از هر تست تونلی.
        // این فقط دست‌دادن TCP به خودِ سرور است (تایم‌اوت ۱٫۴s، دو تلاش)؛
        // عدد سبز تأیید تونل واقعی با RealPing بعداً جایگزین می‌شود.
        launch(Dispatchers.IO) {
            for (key in FREE_KEYS) {
                val st = tilePings[key] ?: continue
                if (st.engine) continue
                val links = probeLinks[key].orEmpty()
                if (links.isEmpty()) continue
                var bestMs: Long? = null
                for (l in links.take(2)) {
                    if (bestMs != null && bestMs!! < 90L) break   // خیلی سریع — کافی است
                    RealPing.tcpPing(l)?.let { if (bestMs == null || it < (bestMs ?: Long.MAX_VALUE)) bestMs = it }
                }
                withContext(Dispatchers.Main) {
                    val cur = tilePings[key] ?: return@withContext
                    // عدد سبز تونل اگر قبلاً آمده، TCP جایگزینش نمی‌شود
                    if ((cur.ms ?: 1L) <= 0 && !cur.testing) {
                        tilePings[key] = cur.copy(tcpMs = bestMs)
                    }
                }
            }
        }
        while (true) {
            familyTick = System.currentTimeMillis()
            val now = System.currentTimeMillis()
            var running = tilePings.values.count { it.testing }
            for (key in FREE_KEYS) {
                if (running >= TILE_PING_PARALLEL) break
                val st = tilePings[key] ?: continue
                if (st.engine || st.testing) continue
                if (st.ts > 0L && now - st.ts < TILE_PING_REFRESH_MS) continue
                val links = probeLinks[key].orEmpty()
                if (links.isEmpty()) continue
                // انتخاب کاندید: تا وقتی کاندیدِ قبلی زنده است همان دوباره سنجیده
                // می‌شود (عددِ تازه می‌دهد)؛ به‌محض مرگش چرخش روی کاندیدهای بعدی —
                // هیچ کاندید مرده‌ای دو بار پشت‌سرهم سنجیده نمی‌شود
                fun cachedD(l: String): Long {
                    val a = delayCache.optJSONArray(linkKey(l))
                    return a?.optLong(0) ?: 0L
                }
                val preferred = if ((st.ms ?: 1L) > 0) {
                    links.minByOrNull { cachedD(it) }?.takeIf { cachedD(it) > 0 }
                } else null
                val best = preferred ?: links[cursor.getOrDefault(key, 0) % links.size]
                if (preferred == null) {
                    cursor[key] = (cursor.getOrDefault(key, 0) + 1) % links.size
                }
                tilePings[key] = st.copy(testing = true)
                running++
                launch(Dispatchers.IO) {
                    val ms = runCatching {
                        RealPing.test(ctx, best, timeoutMs = TILE_PING_TIMEOUT_MS)
                    }.getOrNull()
                    // کش تأخیرها هم به‌روز می‌شود تا «یک کلیک» از همین نتایج استفاده کند
                    if (ms != null) {
                        runCatching {
                            val j = org.json.JSONObject(AppPrefs.freeDelays(ctx))
                            val old = j.optJSONArray(linkKey(best))
                            j.put(
                                linkKey(best),
                                org.json.JSONArray()
                                    .put(ms)
                                    .put(System.currentTimeMillis())
                                    .put(old?.optBoolean(2) ?: false),
                            )
                            AppPrefs.setFreeDelays(ctx, j.toString())
                        }
                    }
                    withContext(Dispatchers.Main) {
                        tilePings[key] = TilePing(
                            ms = ms ?: -1L,
                            ts = System.currentTimeMillis(),
                            testing = false,
                            tcpMs = tilePings[key]?.tcpMs,
                        )
                    }
                }
                cursor[key] = (cursor.getOrDefault(key, 0) + 1) % links.size
            }
            kotlinx.coroutines.delay(5_000)
        }
    }

    /** کاندیدهای یک شبکه + تاخیر کش‌شدهٔ هر کدام. روی ترد IO صدا زده می‌شود. */
    fun computeRows(key: String): List<FreeRow> {
        val list = FreeNet.candidates(ctx, key)
        return sortRows(list.map { node ->
            val k = linkKey(node.link)
            val arr = delayCache.optJSONArray(k)
            val d = arr?.optLong(0) ?: 0L
            val ts = arr?.optLong(1) ?: 0L
            val frag = arr?.optBoolean(2) ?: false
            FreeRow(node, when {
                d > 0 -> d
                d < 0 -> -1L
                else -> null
            }, ts, frag)
        })
    }

    /** ذخیرهٔ نتایج — فقط از بافت IO صدا زده می‌شود. [delay, ts, fragPass] */
    fun saveDelays(list: List<FreeRow>) {
        // حداکثر ۱۲۰ نتیجهٔ اخیر — پایان بی‌انتها نمی‌سازیم
        val j = org.json.JSONObject()
        list.sortedByDescending { it.ts }.take(120).forEach { r ->
            j.put(
                linkKey(r.node.link),
                org.json.JSONArray().put(r.delay ?: 0L).put(r.ts).put(r.fragPass),
            )
        }
        AppPrefs.setFreeDelays(ctx, j.toString())
    }

    fun connect(row: FreeRow) {
        // v2.13: شبکهٔ این نشست رایگان ذخیره می‌شود تا صفحه با همان شبکه پیش‌فرض شود
        AppPrefs.setFreeActiveFamily(ctx, cellKey)
        onConnect(
            ConfigItem(
                key = "free:${linkKey(row.node.link)}",
                name = row.node.name,
                country = row.node.country.ifBlank { "xx" },
                protocol = row.node.protocol,
                host = "",
                port = 0,
                ping = (row.delay ?: 0L).toInt(),
                premium = false,
                enabled = true,
                link = row.node.link,
                local = false,
            ),
            // فقط با fragment زنده شده؟ همان سشن حالت سخت‌گیر می‌گیرد — تنظیم کاربر دست‌نخورده
            row.fragPass,
        )
    }

    /** لغو pipeline — کاربر دوباره پاور زده */
    fun cancelPipeline() {
        pipelineJob?.cancel()
        pipelineJob = null
        stageMsg = null
        if (stage == FreeStage.WORKING) stage = FreeStage.IDLE
        if (phase == Phase.CONNECTED) {
            // سوییچ شبکه لغو شد — تونل فعلی حفظ می‌شود و شبکهٔ اصلی انتخاب می‌ماند
            val prev = previousKey
            if (prev != null && prev in FREE_KEYS) {
                cellKey = prev
                AppPrefs.setFreeProtocol(ctx, prev)
            }
        }
        previousKey = null
    }

    /**
     * کل خط لوله — کاربر فقط «در حال اتصال…» می‌بیند:
     * ۱) اگر تونل اشتراک روشن است، اول خاموش می‌شود و تا قطعِ کامل صبر می‌شود
     *    (اتصال رایگان هرگز روی بقایای سشن قبلی سوار نمی‌شود — v2.13.1)
     * ۲) کاندیدهای شبکه از استخر/بذر
     * ۳) نتایج تازهٔ همین شبکه → اتصال بی‌درنگ
     * ۴) وگرنه تست واقعی موج‌موجی؛ اولین زندهٔ هر موج همان لحظه اتصال
     * ۵) هیچ زنده‌ای؟ یک بار silent-fallback به استخر چرخشی (شارد)
     * ۶) باز هم هیچ؟ موتور واقعی (زنجیرهٔ ضمانت): سرویس نردبان کامل پله‌های
     *    واقعی را اجرا می‌کند — هر پله تا ددلاین خودش باید ترافیک واقعی رد
     *    کند، وگرنه پلهٔ بعدی (سایفون، بعد مسیر ضد-DPI). یعنی هر خانهٔ گرید —
     *    حتی Lantern — تا وقتی یک مسیر واقعی زنده باشد، واقعاً وصل می‌شود.
     * ۷) سقف زمانی سخت: بعد از آن یا وصلیم یا پیام صادقانه — هیچ‌وقت بی‌پایان
     *    نمی‌چرخد (همان باگ «فقط در حال کانکت می‌مونه»).
     */
    fun runPipeline(force: Boolean, fallbackDone: Boolean = false, engineFallbackDone: Boolean = false) {
        previousKey = null
        pipelineJob = scope.launch {
            stage = FreeStage.WORKING
            stageMsg = t.freeStepPool
            // v2.34 — درصد واقعی اتصال از همین‌جا شروع می‌شود؛ هر عدد فقط در یک
            // نقطهٔ واقعی پر می‌شود (دریافت استخر، موج‌های تست، سرویس) — هیچ تایمری نیست
            VpnState.resetProgress()
            VpnState.bumpProgress(4, t.freeStepPool)
            // تونل اشتراک فعلی؟ اول قطع — و تا خاموشی کامل صبر
            if (phase == Phase.CONNECTED && !VpnState.freeSession.value) {
                ctx.startService(
                    Intent(ctx, MianboorVpnService::class.java)
                        .setAction(MianboorVpnService.ACTION_DISCONNECT),
                )
                val stopBy = System.currentTimeMillis() + 5_000
                while ((phase == Phase.CONNECTED || phase == Phase.DISCONNECTING) &&
                    System.currentTimeMillis() < stopBy
                ) kotlinx.coroutines.delay(150)
            }
            VpnState.bumpProgress(10, t.freeStepPool)
            val startedAt = System.currentTimeMillis()
            val key = cellKey
            // v2.16.0: سقف فقط برای موج‌های استخر (شارد/Reality/Vision) است —
            // خانه‌های موتوردار قبل از این نقطه وصل می‌شوند و نردبان واقعی خودشان
            // را در سرویس اجرا می‌کنند؛ کاربر فقط «در حال اتصال…» می‌بیند.
            val deadline = startedAt + PIPELINE_DEADLINE_MS
            // v2.24 — سرعت: کش استخر فوراً خوانده می‌شود؛ مسیرهای اتصالِ بی‌درنگ
            // قبل از هر دریافت شبکه‌ای اجرا می‌شوند — نه حتی یک میلی‌ثانیه انتظار.
            var list = withContext(Dispatchers.IO) { computeRows(key) }
            VpnState.bumpProgress(14, t.freeStepPool)
            // اولویت مطلق موتور واقعی (v2.15.0) — حتی روی کشِ همین اول کار
            val engineRowNow = list.firstOrNull { r ->
                r.node.link.startsWith("psiphon://") ||
                    r.node.link.startsWith("tor://") ||
                    r.node.link.startsWith("aether://") ||
                    r.node.link.startsWith("wgae://") ||
                    r.node.link.startsWith("gool://") ||
                    r.node.link.startsWith("lan://")
            }
            if (key in ENGINE_TILES && engineRowNow != null) {
                stageMsg = t.freeStepEngine
                stage = FreeStage.IDLE
                pipelineJob = null
                connect(engineRowNow)
                return@launch
            }
            // قول یک کلیک: نتایج تازهٔ کش → اتصال بی‌درنگ، قبل از هر دریافت شبکه‌ای
            if (!force && list.isNotEmpty()) {
                val freshBest = list
                    .filter { (it.delay ?: 0) > 0 && System.currentTimeMillis() - it.ts < FRESH_MS }
                    .minByOrNull { it.delay ?: Long.MAX_VALUE }
                if (freshBest != null) {
                    stageMsg = null
                    stage = FreeStage.IDLE
                    pipelineJob = null
                    // v2.34 — نتیجهٔ تازهٔ کش انتخاب شد؛ سرویس ادامهٔ درصد را می‌گیرد
                    VpnState.bumpProgress(30, t.freeConnecting)
                    connect(freshBest)
                    return@launch
                }
            }
            // استخر برای همهٔ خانه‌ها تازه می‌شود.
            val fetched = withContext(Dispatchers.IO) { if (force) FreeNet.forceFetch(ctx) else FreeNet.fetch(ctx) }
            if (list.isEmpty() || fetched) list = withContext(Dispatchers.IO) { computeRows(key) }
            if (list.isEmpty()) {
                // v2.34 — هیچ کاندیدی برای این خانواده نبود (سورس‌ها در دسترس نبودند یا
                // استخر خالی است)؟ پیام خطا نه — زنجیرهٔ ضمانت: موتور واقعی (همان مسیر
                // همهٔ خانه‌ها) مستقیم وصل می‌شود؛ سرویس نردبان کامل را با تأیید
                // ترافیک واقعی اجرا می‌کند. نتیجه یا تونل واقعی است یا پیام صادقانه.
                stage = FreeStage.IDLE
                pipelineJob = null
                stageMsg = t.freeStepEngine
                VpnState.bumpProgress(62, t.freeStepEngine)
                connect(
                    FreeRow(
                        FreeNet.FreeNode("aether://v1#Masque", "Masque", "", "aether", fm = false),
                        delay = 0L,
                        ts = System.currentTimeMillis(),
                    ),
                )
                return@launch
            }
            // v2.15.0 — خانه‌های موتوردار (Psiphon/Tor/Masque):
            // اولویت مطلق با موتور واقعی است — حتی اگر کانفیگ تازه‌ای در کش باشد.
            // موتور خودش بالا می‌آید و لیست سرورش داخل اپ است؛ تست با هستهٔ
            // Xray معنا ندارد. اتصال مستقیمِ اولین کاندید — سرویس خودش با
            // تأیید ترافیک واقعی، یا وصل است یا پیام صادقانه می‌دهد.
            val engineRow = list.firstOrNull { r ->
                r.node.link.startsWith("psiphon://") ||
                    r.node.link.startsWith("tor://") ||
                    r.node.link.startsWith("aether://") ||
                    r.node.link.startsWith("wgae://") ||
                    r.node.link.startsWith("gool://") ||
                    r.node.link.startsWith("lan://")
            }
            if (key in ENGINE_TILES && engineRow != null) {
                stageMsg = t.freeStepEngine
                stage = FreeStage.IDLE
                pipelineJob = null
                connect(engineRow)
                return@launch
            }
            // قول یک کلیک: نتایج تازهٔ همین شبکه → اتصال بی‌درنگ
            // (در v2.24 این چک قبل از دریافت استخر هم انجام شده — اینجا فقط
            // برای مسیر force تکرار می‌شود که نتایج تازه از دست نروند)
            if (!force) {
                val freshBest = list
                    .filter { (it.delay ?: 0) > 0 && System.currentTimeMillis() - it.ts < FRESH_MS }
                    .minByOrNull { it.delay ?: Long.MAX_VALUE }
                if (freshBest != null) {
                    stageMsg = null
                    stage = FreeStage.IDLE
                    pipelineJob = null
                    connect(freshBest)
                    return@launch
                }
            }
            // موج‌موجی — اولین زندهٔ هر موج کافی است؛ تایم‌اوت کوتاه تا هر موج
            // سریع قضاوت شود و بودجهٔ کل پایا بماند
            val timeout = 7_000
            val waveSize = 9
            val toTest = list.filter { it.delay == null }.ifEmpty { list }.take(FreeNet.TEST_LIMIT)
            /** فقط نتایجِ همین اجرا در انتخاب گره شمرده می‌شوند — کش‌های کهنه که ممکن
             *  است مرده باشند دیگر گرهٔ غلط وصل نمی‌کنند. */
            val testedNow = HashSet<String>()
            var best: FreeRow? = null
            var cursor = 0
            while (best == null && cursor < toTest.size) {
                if (System.currentTimeMillis() >= deadline) break
                val wave = toTest.drop(cursor).take(waveSize)
                cursor += wave.size
                // متن واقعی مرحله — شمارهٔ موج واقعی، نه متن تزئینی
                stageMsg = t.freeStepWave("${(cursor + waveSize - 1) / waveSize}")
                val tested = withContext(Dispatchers.IO) {
                    FreeNet.testNodes(ctx, wave.map { it.node }, limit = wave.size, timeoutMs = timeout) { _, _ -> }
                }
                // v2.34 — درصد واقعی موج‌های تست‌شده (هر موج واقعاً سنجیده شده)
                VpnState.bumpProgress((30 + (cursor + waveSize - 1) / waveSize * 8).coerceAtMost(58), t.freeStepWave("${(cursor + waveSize - 1) / waveSize}"))
                list = list.map { r ->
                    tested.firstOrNull { it.node.link == r.node.link }?.let { hit ->
                        if ((hit.delay ?: 0) > 0) testedNow.add(r.node.link)
                        FreeRow(r.node, hit.delay ?: -1L, System.currentTimeMillis(), hit.viaFragment)
                    } ?: r
                }
                withContext(Dispatchers.IO) { saveDelays(list) }
                best = list.filter { r -> r.node.link in testedNow && (r.delay ?: 0) > 0 }
                    .minByOrNull { it.delay ?: Long.MAX_VALUE }
            }
            val picked = best
            if (picked != null) {
                stageMsg = null
                stage = FreeStage.IDLE
                pipelineJob = null
                VpnState.bumpProgress(60, t.freeConnecting)
                connect(picked)
            } else if (
                !fallbackDone &&
                key != "shard" &&
                (fetched || FreeNet.hasPool(ctx)) &&
                System.currentTimeMillis() - startedAt < FALLBACK_GATE_MS
            ) {
                // silent-fallback to the rolling pool once — last attempt with
                // no technical message; the user only sees "connecting"
                cellKey = "shard"
                AppPrefs.setFreeProtocol(ctx, "shard")
                runPipeline(force = force, fallbackDone = true, engineFallbackDone = engineFallbackDone)
            } else if (!engineFallbackDone) {
                // v2.15.0 — زنجیرهٔ ضمانت موتور واقعی: خانهٔ انتخابی هم مرد، چرخش
                // استخر هم مرد؟ موتور واقعی (Aether/MASQUE) مستقیم وصل می‌شود؛
                // سرویس هم اگر خودش بالا نیاید بی‌سروصدا Psiphon/Tor را امتحان
                // می‌کند. نتیجه یا تونل واقعی است یا پیام صادقانه — هیچ حالت
                // نمایشی‌ای وجود ندارد.
                stage = FreeStage.IDLE
                pipelineJob = null
                stageMsg = t.freeStepEngine
                VpnState.bumpProgress(62, t.freeStepEngine)
                connect(
                    FreeRow(
                        FreeNet.FreeNode("aether://v1#Masque", "Masque", "", "aether", fm = false),
                        delay = 0L,
                        ts = System.currentTimeMillis(),
                    ),
                )
            } else {
                stageMsg = null
                stage = FreeStage.ERR_NONE
                pipelineJob = null
            }
        }
    }

    /** کلیک روی خانهٔ شبکه — همان لحظه اتصال؛ اگر تونل فعال است، سوییچ silent */
    fun pickTile(cell: FreeCell) {
        if (phase == Phase.DISCONNECTING) return
        previousKey = if (phase == Phase.CONNECTED) cellKey else null
        cellKey = cell.key
        AppPrefs.setFreeProtocol(ctx, cell.key)
        if (stage == FreeStage.ERR_FETCH || stage == FreeStage.ERR_NONE) stage = FreeStage.IDLE
        pipelineJob?.cancel()
        runPipeline(force = false)
    }

    fun powerTap() {
        when (phase) {
            Phase.CONNECTED -> {
                // سوییچ شبکه در حال انجام است؟ پاور فقط همان را لغو می‌کند (تونل حفظ می‌شود)
                if (pipelineJob != null) {
                    cancelPipeline()
                    return
                }
                // تونل فعال — همان دکمه قطع می‌کند (مثل دکمهٔ پاور خانه)
                ctx.startService(
                    Intent(ctx, MianboorVpnService::class.java)
                        .setAction(MianboorVpnService.ACTION_DISCONNECT),
                )
            }
            Phase.CONNECTING -> {
                // اگر جستجو فعال است لغو؛ اگر تونل رفته است، قطع
                cancelPipeline()
                ctx.startService(
                    Intent(ctx, MianboorVpnService::class.java)
                        .setAction(MianboorVpnService.ACTION_DISCONNECT),
                )
            }
            Phase.DISCONNECTING -> Unit
            else -> {
                // v2.13.1: جستجو در جریان است و تونل هنوز نیست؟ پاور همان را لغو
                // می‌کند — نه اینکه خط لولهٔ دومِ موازی باز کند (اتصال دوبل)
                if (stage == FreeStage.WORKING && pipelineJob != null) {
                    cancelPipeline()
                } else {
                    runPipeline(force = false)
                }
            }
        }
    }

    val busy = phase == Phase.CONNECTING || phase == Phase.DISCONNECTING || stage == FreeStage.WORKING
    val ringOn = phase == Phase.CONNECTED

    // v2.20 — مرکز تونل = مرکز دقیق دکمهٔ پاور (نقطهٔ گریز روی خود دکمه می‌نشیند)
    var selfCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var powerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tunnelFocus = remember(selfCoords, powerCoords) {
        val s = selfCoords
        val p = powerCoords
        if (s != null && p != null && p.isAttached) {
            s.localPositionOf(p, Offset(p.size.width / 2f, p.size.height / 2f))
        } else null
    }

    // رفلکس ملو — هر ۶ ثانیه یک نور مورب آرام از روی کارت شبکه‌ها می‌گذرد
    val gridShine = rememberInfiniteTransition(label = "gridshine")
    val gridShineX by gridShine.animateFloat(
        initialValue = -1.8f,
        targetValue = 2.8f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 6000
                2.8f at 1800   // سویپ نور در ۱٫۸ ثانیهٔ اول
                2.8f at 6000   // بقیهٔ چرخه — خارج از کارت
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "gridshinex",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(mb.night)
            .onGloballyPositioned { selfCoords = it },
    ) {
        // ── v2.20: پس‌زمینهٔ تونل — مرکزش دقیقاً دکمهٔ پاور؛ حلقه‌ها رو به نور خروج ──
        TunnelBackdrop(fast = ringOn, focus = tunnelFocus, modifier = Modifier.matchParentSize())

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                // v2.34 — کل صفحه اسکرول‌شونده است؛ گرید کامل همهٔ پروتکل‌ها را
                // می‌بینی و دکمهٔ پاور/وضعیت همیشه قابل‌دسترس‌اند (بدون قابِ داخلی)
                .verticalScroll(rememberScrollState()),
        ) {
        // ── header ──
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                ic(if (lang == Lang.FA) R.drawable.ic_chevron_right else R.drawable.ic_chevron_left), "back",
                tint = mb.ink,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { onBack() },
            )
            Spacer(Modifier.width(10.dp))
            Text(t.freeTitle, color = mb.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            // نشان برند بخش — «میانبر آزاد»: نام خانوادگیِ خودِ میانبر، بدون هیچ نام بیرونی
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(mb.glow.copy(alpha = 0.10f))
                    .border(1.dp, mb.glow.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Icon(ic(R.drawable.ic_globe), null, tint = mb.glow, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                Text(t.freeBrand, color = mb.glow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            t.freeSub,
            color = mb.dim,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp, start = 34.dp),
        )

        // ── شبکه‌ها — گرید دو ردیفی دقیقاً مثل طرح مرجع ──
        // جهت کارت همیشه LTR است تا ترتیب خانه‌ها در فارسی و انگلیسی یکی باشد.
        // v2.24 — زیرنویس هر خانه = پینگ زندهٔ واقعی: عدد سبز یعنی همان
        // پروتکل همین الان با تونل واقعی ترافیک رد کرده؛ «…» یعنی در حال
        // سنجش؛ «—» یعنی سنجیده شد و مرد؛ خانه‌های موتوردار فقط
        // «زنده» (اتصال موفق واقعی اخیر) یا «موتور واقعی».
        val tileSubs = FREE_TILES.associate { cell ->
            val st = tilePings[cell.key]
            val line: Pair<String, Color>? = when {
                st == null -> null
                st.testing -> "…" to mb.dim
                st.engine -> {
                    val okAt = AppPrefs.freeFamilyOkAt(ctx, cell.key)
                    if (okAt > 0L && familyTick - okAt < 48L * 3_600_000L) t.freePingAlive to mb.glow
                    else t.freePingEngine to mb.dim
                }
                // v2.34 — عدد سبز = تأیید تونل واقعی؛ عدد طلایی = پینگ TCP زندهٔ
                // همین لحظه (سرور بالاست — تأیید تونل در جریان است)
                (st.ms ?: 0L) > 0 -> "${st.ms}ms" to mb.glow
                st.tcpMs != null && st.tcpMs > 0 -> "${st.tcpMs}ms" to mb.gold
                st.ms != null -> "—" to mb.dim
                else -> null
            }
            cell.key to line
        }.filterValues { it != null }.mapValues { it.value!! }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .background(mb.panel, RoundedCornerShape(30.dp))
                    .border(1.dp, mb.glow.copy(alpha = 0.40f), RoundedCornerShape(30.dp))
                    .drawWithContent {
                        drawContent()
                        // رفلکس نرم شیشه — هم‌زبان چیپ تلگرام در منوی اصلی
                        val w = size.width
                        val h = size.height
                        val x = gridShineX * w
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.18f),
                                    Color.Transparent,
                                ),
                                start = Offset(x, 0f),
                                end = Offset(x + w * 0.42f, h * 1.4f),
                            ),
                        )
                    }
                    .padding(vertical = 8.dp),
            ) {
                // v2.13: click a network => instant connect (like Mianboor), silent switch while connected
                // v2.34 — بخش‌بندی تمیز: «شبکه‌های اصلی» (موتورهای اپ) و «پروتکل‌های ضدسانسور»
                Text(
                    t.freeSecMain,
                    color = mb.dim,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp, start = 16.dp, bottom = 4.dp),
                )
                FreeProtoRow(FREE_ROW1, cellKey, mb, subs = tileSubs, enabled = !busy) { picked ->
                    pickTile(picked)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .height(1.dp)
                        .background(mb.panelEdge),
                )
                FreeProtoRow(FREE_ROW2, cellKey, mb, subs = tileSubs, enabled = !busy) { picked ->
                    pickTile(picked)
                }
                // v2.34 — خانواده‌های پروتکل: بدون قابِ داخلی — کل صفحه اسکرول می‌شود
                // و همهٔ ردیف‌ها با فاصلهٔ یکنواخت زیر عنوان خودشان می‌نشینند
                Text(
                    t.freeSecProto,
                    color = mb.dim,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 10.dp, start = 16.dp, bottom = 4.dp),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .height(1.dp)
                        .background(mb.panelEdge),
                )
                FreeProtoRow(FREE_ROW3, cellKey, mb, subs = tileSubs, enabled = !busy) { picked ->
                        pickTile(picked)
                    }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .height(1.dp)
                        .background(mb.panelEdge),
                )
                FreeProtoRow(FREE_ROW4, cellKey, mb, subs = tileSubs, enabled = !busy) { picked ->
                    pickTile(picked)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .height(1.dp)
                        .background(mb.panelEdge),
                )
                FreeProtoRow(FREE_ROW5, cellKey, mb, subs = tileSubs, enabled = !busy) { picked ->
                    pickTile(picked)
                }
            }
        }

        // ── دکمهٔ پاور — همان دکمهٔ صفحهٔ اصلی؛ حین اتصال قوسِ واقعی درصد پر می‌شود ──
        FreePowerRing(
            on = ringOn,
            busy = busy,
            progress = if (busy) connectProgress else 0,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp)
                .onGloballyPositioned { powerCoords = it },
            onTap = { powerTap() },
        )

        // ── وضعیت — تنها چیزی که کاربر می‌بیند ──
        // v2.24: متن‌های مرحلهٔ واقعی — هر چیزی که نمایش داده می‌شود همان است
        // که همین لحظه واقعاً در جریان است؛ هیچ متن تزئینی‌ای نیست.
        Text(
            when {
                stage == FreeStage.WORKING -> stageMsg ?: t.freeConnecting
                phase == Phase.CONNECTING -> busyRotate.ifBlank { t.freeConnecting }
                phase == Phase.DISCONNECTING -> t.freeDisconnecting
                ringOn -> t.freeConnected
                stage == FreeStage.ERR_FETCH -> t.freeErrFetch
                stage == FreeStage.ERR_NONE -> t.freeErrNone
                else -> t.freeReady
            },
            color = when {
                ringOn -> mb.glow
                stage == FreeStage.ERR_FETCH || stage == FreeStage.ERR_NONE -> mb.danger
                else -> mb.dim
            },
            fontSize = 14.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        )
        // v2.13: گرهٔ فعال وقتی وصل — همان معلول واقعی سرویس (ورود/خروج نرم)
        // v2.25: پرچم گرافیکی کشور مقصد کنار اسم — کاربر می‌داند به کجا وصل است
        AnimatedVisibility(
            visible = ringOn,
            enter = fadeIn(tween(300)) + expandVertically(tween(300)),
            exit = fadeOut(tween(200)) + shrinkVertically(tween(200)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (serverCountry.isNotBlank()) {
                    Flag(serverCountry, 13.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    serverName,
                    color = mb.dim,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        // v2.13.1: کارت نشست وقتی وصل — مثل اپ اصلی: زمان + ارسال + دریافت.
        // داده از سرویس واقعی می‌آید (VpnState) — هیچ عدد نمایشی اینجا نیست.
        AnimatedVisibility(
            visible = ringOn,
            enter = fadeIn(tween(300)) + expandVertically(tween(300)),
            exit = fadeOut(tween(200)) + shrinkVertically(tween(200)),
        ) {
            var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    kotlinx.coroutines.delay(1000)
                    nowTick = System.currentTimeMillis()
                }
            }
            val elapsedS = ((nowTick - connectedAt) / 1000L).coerceAtLeast(0L)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .background(mb.panel.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .border(1.dp, mb.panelEdge, RoundedCornerShape(16.dp))
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                FreeStatCell(t.freeStatTime, String.format("%d:%02d", elapsedS / 60, elapsedS % 60), mb)
                FreeStatCell(t.freeStatUp, fmtBytes(tx), mb)
                FreeStatCell(t.freeStatDown, fmtBytes(rx), mb)
            }
        }
        errorMessage?.let { err ->
            Text(
                err,
                color = mb.danger,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        }
    }
}

/** یک ردیف گرید — خانه‌های هم‌عرض با جداکنندهٔ عمودی نازک.
 *  v2.19: هر خانه فقط اسم پروتکل است (لوگو حذف شد) با تایپ کمی بزرگ‌تر —
 *  بازخورد لمس نرم و انتخاب رنگی آرام، هم‌زبان منوی اصلی.
 *  v2.24: زیرنویس پینگ زندهٔ واقعی زیر اسم هر خانه (عدد سبز / … / —).
 *  فقط نمایش؛ مسیر اتصال همان pickTile قبلی است. */
@Composable
private fun FreeProtoRow(
    cells: List<FreeCell>,
    selected: String,
    mb: MbColors,
    subs: Map<String, Pair<String, Color>> = emptyMap(),
    enabled: Boolean,
    onPick: (FreeCell) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        cells.forEachIndexed { i, cell ->
            if (i > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(46.dp)
                        .background(mb.panelEdge),
                )
            }
            val isi = remember { MutableInteractionSource() }
            val pressed by isi.collectIsPressedAsState()
            val scale by animateFloatAsState(
                if (pressed) 0.93f else 1f,
                tween(180),
                label = "freetileScale",
            )
            val active = selected == cell.key
            val bg by animateColorAsState(
                if (active) mb.glow.copy(alpha = 0.14f) else Color.Transparent,
                tween(250), label = "freetileBg",
            )
            val edge by animateColorAsState(
                if (active) mb.glow else Color.Transparent,
                tween(250), label = "freetileEdge",
            )
            val labelC by animateColorAsState(
                if (active) Color.White else mb.ink.copy(alpha = 0.72f),
                tween(250), label = "freetileLabel",
            )
            Box(
                Modifier
                    .weight(1f)
                    .scale(scale)
                    .clickable(
                        interactionSource = isi,
                        indication = null,
                        enabled = enabled,
                    ) { onPick(cell) }
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(bg)
                        .border(1.2.dp, edge, RoundedCornerShape(18.dp))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    // v2.19: فقط اسم — بدون لوگو؛ تایپ کمی بزرگ‌تر (13sp)
                    Text(
                        cell.label,
                        color = labelC,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    // v2.24 — زیرنویس پینگ زندهٔ واقعی (فقط نتایج حقیقی)
                    subs[cell.key]?.let { (txt, col) ->
                        Spacer(Modifier.height(3.dp))
                        Text(
                            txt,
                            color = col,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * دکمهٔ پاور این صفحه — دقیقاً همان زبان بصری دکمهٔ صفحهٔ اصلی:
 * حلقهٔ ضربان‌دار + هالهٔ تنفس وقتی وصل، قوس چرخان هنگام کار،
 * رفلکس نرم شیشه روی قرص مرکزی و بازخورد لمس نرم.
 * v2.34 — حین اتصال، قوسِ واقعیِ درصد (progress) پر می‌شود؛ هر درجه‌اش
 * یک نقطهٔ واقعی از خط لوله را نشان می‌دهد — نه انیمیشن نمایشی. عدد درصد
 * هم داخل قرص می‌نشیند؛ با ۱۰۰٪ اتصال تأیید شده است.
 */
@Composable
private fun FreePowerRing(on: Boolean, busy: Boolean, progress: Int = 0, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val mb = LocalMb.current
    val spin = rememberInfiniteTransition(label = "freespin")
    val angle by spin.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "freeangle",
    )
    // ضربان و تنفس — همان ثابت‌های دکمهٔ صفحهٔ اصلی
    val pulse = rememberInfiniteTransition(label = "freepulse")
    val pulseAlpha by pulse.animateFloat(
        0.85f, 0.25f, infiniteRepeatable(tween(1050), RepeatMode.Reverse), label = "freepulseA",
    )
    val pulseScale by pulse.animateFloat(
        1f, 1.09f, infiniteRepeatable(tween(1050), RepeatMode.Reverse), label = "freepulseS",
    )
    val breathe = rememberInfiniteTransition(label = "freebreathe")
    val ba by breathe.animateFloat(
        0.25f, 0.45f, infiniteRepeatable(tween(3200), RepeatMode.Reverse), label = "freeba",
    )
    // v2.19 — هالهٔ پاور وقتی وصل پخش‌تر می‌شود: شعاع نرم رشد می‌کند (تا ~۳۰۰dp
    // برای لایهٔ اصلی و ~۴۵۰dp برای لایهٔ بیرونی) — scale/alpha فقط رندر را عوض
    // می‌کنند و چیدمان ثابت می‌ماند؛ هاله همیشه نقاشی می‌شود تا رشد نرم باشد.
    val haloScale by animateFloatAsState(if (on) 1.34f else 0.9f, tween(1100), label = "freehaloS")
    val haloA by animateFloatAsState(if (on) 1f else 0f, tween(700), label = "freehaloA")
    // رفلکس شیشه — هر ۵ ثانیه یک نور مورب آرام از روی قرص مرکزی
    val shine = rememberInfiniteTransition(label = "freeshine")
    val shineX by shine.animateFloat(
        initialValue = -1.8f,
        targetValue = 2.8f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 5000
                2.8f at 1600
                2.8f at 5000
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "freeshinex",
    )
    // لمس نرم پاور
    val isi = remember { MutableInteractionSource() }
    val pressed by isi.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        tween(180),
        label = "freepress",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        // هالهٔ تنفس — لایهٔ اصلی؛ وقتی وصل بزرگ‌تر و پخش‌تر می‌شود
        Box(
            Modifier
                .size(224.dp)
                .scale(haloScale)
                .alpha(haloA)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            colors = listOf(mb.glow.copy(alpha = ba), Color.Transparent),
                            radius = size.minDimension / 2f,
                        ),
                    )
                },
        )
        // لایهٔ بیرونی‌تر — پراکندگی نرم نور تا اطراف قرص
        Box(
            Modifier
                .size(224.dp)
                .scale(haloScale * 1.5f)
                .alpha(haloA * 0.5f)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            colors = listOf(mb.glow.copy(alpha = ba * 0.55f), Color.Transparent),
                            radius = size.minDimension / 2f,
                        ),
                    )
                },
        )
        if (on) {
            // حلقهٔ ضربان‌دار پشت دکمه — پالس ملایم بیرون/درون
            Box(
                Modifier
                    .size(176.dp)
                    .scale(pulseScale)
                    .alpha(pulseAlpha)
                    .border(2.dp, mb.glow, CircleShape),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(176.dp)
                .scale(pressScale)
                .clickable(interactionSource = isi, indication = null) { onTap() },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 2.dp.toPx()
                when {
                    on -> {
                        drawCircle(mb.glow, radius = r, style = Stroke(4.dp.toPx()))
                        drawCircle(mb.glow.copy(alpha = 0.25f), radius = r, style = Stroke(9.dp.toPx()))
                    }
                    busy && progress > 0 -> {
                        // v2.34 — قوسِ واقعی پیشرفت: هر درجه = یک نقطهٔ واقعی از اتصال؛
                        // حلقهٔ کم‌رنگ مرجع + قوس پرشده به اندازهٔ درصد واقعی
                        drawCircle(mb.glow.copy(alpha = 0.18f), radius = r, style = Stroke(4.dp.toPx()))
                        drawArc(
                            mb.glow, startAngle = -90f, sweepAngle = (progress * 3.6f).coerceAtMost(360f),
                            useCenter = false,
                            style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2, r * 2),
                        )
                    }
                    busy -> {
                        drawCircle(mb.glow.copy(alpha = 0.25f), radius = r, style = Stroke(4.dp.toPx()))
                        rotate(angle, Offset(center.x, center.y)) {
                            drawArc(
                                mb.glow, startAngle = 0f, sweepAngle = 96f, useCenter = false,
                                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                                topLeft = Offset(center.x - r, center.y - r),
                                size = Size(r * 2, r * 2),
                            )
                        }
                    }
                    else -> drawCircle(mb.panelEdge, radius = r, style = Stroke(4.dp.toPx()))
                }
            }
            // قرص مرکزی + رفلکس نرم شیشه
            Box(
                Modifier
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(mb.panel)
                    .drawWithContent {
                        drawContent()
                        val w = size.width
                        val h = size.height
                        val x = shineX * w
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (on) 0.28f else 0.14f),
                                    Color.Transparent,
                                ),
                                start = Offset(x, 0f),
                                end = Offset(x + w * 0.42f, h * 1.4f),
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (!on && busy && progress > 0 && progress < 100) {
                    // v2.34 — عدد واقعی درصد داخل قرص؛ با ۱۰۰٪ اتصال تأیید شده است
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            ic(R.drawable.ic_power), null,
                            tint = mb.glow,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "$progress%",
                            color = mb.glow,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    Icon(
                        ic(R.drawable.ic_power), null,
                        tint = if (on) mb.glow else mb.dim,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
        }
    }
}
