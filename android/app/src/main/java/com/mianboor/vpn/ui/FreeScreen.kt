package com.mianboor.vpn.ui

import android.content.Intent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.mianboor.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * ── اینترنت رایگان (v2.13) — شبکه‌ها با لوگوی خودشان + دکمهٔ پاور ──
 *
 * مثل طرح مرجع: دو ردیف چهارخانه، هر خانه لوگوی پروتکل + اسمش، انتخاب با
 * قرص سبز درخشان، و دکمهٔ پاور اصلی زیرش.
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

/** یک خانهٔ شبکه در گرید — لوگو + اسم. key همزمان کلید کاندیدها هم هست. */
private data class FreeCell(val key: String, val label: String, val logo: Int)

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

/** ترتیب خانه‌ها دقیقاً مثل طرح مرجع — ردیف بالا از چپ به راست. لوگو = آیکن رسمی هر پروتکل. */
private val FREE_ROW1 = listOf(
    FreeCell("masque", "MASQUE", R.drawable.ic_proto_masque),
    FreeCell("wireguard", "WireGuard", R.drawable.ic_proto_wireguard),
    FreeCell("wow", "WoW", R.drawable.ic_proto_wow),
    FreeCell("lantern", "Lantern", R.drawable.ic_proto_lantern),
)
private val FREE_ROW2 = listOf(
    FreeCell("psiphon", "Psiphon", R.drawable.ic_proto_psiphon),
    FreeCell("tor", "Tor", R.drawable.ic_proto_tor),
    FreeCell("foxy", "Foxy", R.drawable.ic_proto_foxy),
    FreeCell("shard", "SHARD", R.drawable.ic_proto_shard),
)
private val FREE_TILES = FREE_ROW1 + FREE_ROW2
private val FREE_KEYS = FREE_TILES.map { it.key }.toSet()

/** وایرگارد واقعی (تونل UDP) — خانه‌های وایرگارد و ووو. */
private fun isWgTile(key: String) = key == "wireguard" || key == "wow"

/**
 * v2.14.0 — خانه‌های موتوردار: Psiphon/Tor/Masque موتور مستقل خودشان را دارند و
 * Foxy هم وقتی نود anytls در استخر باشد با sidecar واقعی وصل می‌شود.
 * این خانه‌ها با هستهٔ Xray تست نمی‌شوند — مستقیم وصل می‌شوند.
 * v2.15.0: Masque هم موتوردار شد (همان موتور واقعی مرجع — MASQUE روی HTTP/3).
 */
private val ENGINE_TILES = setOf("psiphon", "tor", "foxy", "masque")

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
    val errorMessage by VpnState.errorMessage.collectAsState()
    // v2.13.1: داده‌های واقعی نشست برای کارت وضعیت وقتی وصل
    val tx by VpnState.txBytes.collectAsState()
    val rx by VpnState.rxBytes.collectAsState()
    val connectedAt by VpnState.connectedAt.collectAsState()

    val delayCache = remember {
        runCatching { org.json.JSONObject(AppPrefs.freeDelays(ctx)) }.getOrDefault(org.json.JSONObject())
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
     * ۶) باز هم هیچ؟ v2.15.0 — موتور واقعی (زنجیرهٔ ضمانت): Aether (MASQUE
     *    واقعی) و اگر خودش بالا نیاید سرویس بی‌سروصدا Psiphon/Tor را امتحان
     *    می‌کند. یعنی هر خانهٔ گرید — حتی Lantern — تا وقتی یک مسیر واقعی
     *    زنده باشد، واقعاً وصل می‌شود؛ نه نمادین.
     * ۷) سقف زمانی سخت: بعد از آن یا وصلیم یا پیام صادقانه — هیچ‌وقت بی‌پایان
     *    نمی‌چرخد (همان باگ «فقط در حال کانکت می‌مونه»).
     */
    fun runPipeline(force: Boolean, fallbackDone: Boolean = false, engineFallbackDone: Boolean = false) {
        previousKey = null
        pipelineJob = scope.launch {
            stage = FreeStage.WORKING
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
            val startedAt = System.currentTimeMillis()
            val key = cellKey
            // v2.14.0: سقف کل برای خانه‌های موتوردار متفاوت است — ثبت‌نام سایفون
            // تا ~۲ دقیقه فرصت دارد (EstablishTunnelTimeout خود موتور) و تور با
            // برج‌ها می‌تواند تا ۹۰ ثانیه بگیرد؛ بقیهٔ خانه‌ها همان ۴۵ ثانیه.
            val tileBudget = when {
                key == "psiphon" -> 150_000L
                key == "tor" -> 120_000L
                else -> PIPELINE_DEADLINE_MS
            }
            val deadline = startedAt + tileBudget
            // v2.14.0: استخر برای همهٔ خانه‌ها تازه می‌شود — بوت‌استرپ ثبت‌نام
            // Warp و نودهای anytls هم از همین استخر خوراک می‌گیرند.
            val wg = isWgTile(key)
            val fetched = withContext(Dispatchers.IO) { if (force) FreeNet.forceFetch(ctx) else FreeNet.fetch(ctx) }
            var list = withContext(Dispatchers.IO) { computeRows(key) }
            if (list.isEmpty()) {
                stage = if (wg || fetched || FreeNet.hasPool(ctx)) FreeStage.ERR_NONE else FreeStage.ERR_FETCH
                pipelineJob = null
                return@launch
            }
            // v2.15.0 — خانه‌های موتوردار (Psiphon/Tor/Masque/نودهای Foxy):
            // اولویت مطلق با موتور واقعی است — حتی اگر کانفیگ تازه‌ای در کش باشد.
            // موتور خودش بالا می‌آید و لیست سرورش داخل اپ است؛ تست با هستهٔ
            // Xray معنا ندارد. اتصال مستقیمِ اولین کاندید — سرویس خودش با
            // تأیید ترافیک واقعی، یا وصل است یا پیام صادقانه می‌دهد.
            // توجه: Foxy اگر نود anytls نداشت به خانوادهٔ استخر برمی‌گردد که
            // مسیر موج‌موجی خودش را دارد (انشعاب فقط روی کاندیدِ موتوری).
            val engineRow = list.firstOrNull { r ->
                r.node.link.startsWith("psiphon://") ||
                    r.node.link.startsWith("tor://") ||
                    r.node.link.startsWith("aether://") ||
                    r.node.link.startsWith("anytls://")
            }
            if (key in ENGINE_TILES && engineRow != null) {
                stage = FreeStage.IDLE
                pipelineJob = null
                connect(engineRow)
                return@launch
            }
            // قول یک کلیک: نتایج تازهٔ همین شبکه → اتصال بی‌درنگ
            if (!force) {
                val freshBest = list
                    .filter { (it.delay ?: 0) > 0 && System.currentTimeMillis() - it.ts < FRESH_MS }
                    .minByOrNull { it.delay ?: Long.MAX_VALUE }
                if (freshBest != null) {
                    stage = FreeStage.IDLE
                    pipelineJob = null
                    connect(freshBest)
                    return@launch
                }
            }
            // موج‌موجی — اولین زندهٔ هر موج کافی است؛ تایم‌اوت‌های کوتاه‌تر
            // (v2.13.1) تا هر موج سریع قضاوت شود و بودجهٔ کل پایا بماند
            val timeout = if (wg) 5_500 else 7_000
            val waveSize = if (wg) 6 else 9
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
                val tested = withContext(Dispatchers.IO) {
                    FreeNet.testNodes(ctx, wave.map { it.node }, limit = wave.size, timeoutMs = timeout) { _, _ -> }
                }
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
                stage = FreeStage.IDLE
                pipelineJob = null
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
                connect(
                    FreeRow(
                        FreeNet.FreeNode("aether://v1#Masque", "Masque", "", "aether", fm = false),
                        delay = 0L,
                        ts = System.currentTimeMillis(),
                    ),
                )
            } else {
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

    Column(
        Modifier
            .fillMaxSize()
            .background(mb.night)
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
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
        }
        Text(
            t.freeSub,
            color = mb.dim,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp, start = 34.dp),
        )

        // ── شبکه‌ها — گرید دو ردیفی دقیقاً مثل طرح مرجع ──
        // جهت کارت همیشه LTR است تا ترتیب خانه‌ها در فارسی و انگلیسی یکی باشد.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .background(mb.panel, RoundedCornerShape(30.dp))
                    .border(1.dp, mb.glow.copy(alpha = 0.40f), RoundedCornerShape(30.dp))
                    .padding(vertical = 8.dp),
            ) {
                // v2.13: click a network => instant connect (like Mianboor), silent switch while connected
                FreeProtoRow(FREE_ROW1, cellKey, mb, enabled = !busy) { picked ->
                    pickTile(picked)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .height(1.dp)
                        .background(mb.panelEdge),
                )
                FreeProtoRow(FREE_ROW2, cellKey, mb, enabled = !busy) { picked ->
                    pickTile(picked)
                }
            }
        }

        // ── دکمهٔ پاور — همان دکمهٔ صفحهٔ اصلی ──
        FreePowerRing(
            on = ringOn,
            busy = busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp),
            onTap = { powerTap() },
        )

        // ── وضعیت — تنها چیزی که کاربر می‌بیند ──
        // v2.13.1: مرحلهٔ جستجو هم «در حال اتصال…» می‌دهد — پیش‌تر حلقه می‌چرخید
        // ولی متن «آماده» می‌ماند و کاربر فکر می‌کرد هیچ کارمان نشده است.
        Text(
            when {
                stage == FreeStage.WORKING || phase == Phase.CONNECTING -> t.freeConnecting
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
        // v2.13: گرهٔ فعال وقتی وصل — همان معلول واقعی سرویس
        if (ringOn) {
            Text(
                serverName,
                color = mb.dim,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        // v2.13.1: کارت نشست وقتی وصل — مثل اپ اصلی: زمان + ارسال + دریافت.
        // داده از سرویس واقعی می‌آید (VpnState) — هیچ عدد نمایشی اینجا نیست.
        if (ringOn) {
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

/** یک ردیف گرید — خانه‌های هم‌عرض با جداکنندهٔ عمودی نازک.
 *  هر خانه: لوگوی پروتکل روی اسم — مثل طرح مرجع. */
@Composable
private fun FreeProtoRow(
    cells: List<FreeCell>,
    selected: String,
    mb: MbColors,
    enabled: Boolean,
    onPick: (FreeCell) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        cells.forEachIndexed { i, cell ->
            if (i > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(64.dp)
                        .background(mb.panelEdge),
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .clickable(enabled = enabled) { onPick(cell) }
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                val active = selected == cell.key
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (active) mb.glow.copy(alpha = 0.14f) else Color.Transparent)
                        .border(
                            if (active) 1.5.dp else 0.dp,
                            if (active) mb.glow else Color.Transparent,
                            RoundedCornerShape(18.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    Icon(
                        ic(cell.logo), cell.label,
                        tint = if (active) mb.glow else mb.ink.copy(alpha = 0.70f),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        cell.label,
                        color = if (active) Color.White else mb.ink.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * دکمهٔ پاور این صفحه — همان زبان بصری دکمهٔ پاور صفحهٔ اصلی:
 * حلقهٔ ساکن وقتی خاموش، حلقهٔ درخشان وقتی وصل، قوس چرخان هنگام کار.
 */
@Composable
private fun FreePowerRing(on: Boolean, busy: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val mb = LocalMb.current
    val spin = rememberInfiniteTransition(label = "freespin")
    val angle by spin.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "freeangle",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clickable { onTap() },
        ) {
            val r = size.minDimension / 2f - 2.dp.toPx()
            when {
                on -> {
                    drawCircle(mb.glow, radius = r, style = Stroke(4.dp.toPx()))
                    drawCircle(mb.glow.copy(alpha = 0.25f), radius = r, style = Stroke(9.dp.toPx()))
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
        Box(
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(mb.panel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                ic(R.drawable.ic_power), null,
                tint = if (on) mb.glow else mb.dim,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}
