package com.mianboor.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mianboor.vpn.AppPrefs
import com.mianboor.vpn.ConfigItem
import com.mianboor.vpn.FreeNet
import com.mianboor.vpn.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

/**
 * ── اینترنت رایگان (v2.9.8) — صفحهٔ اتصال یک‌کلیکی ──
 *
 * همان قرارداد صادقانهٔ بقیهٔ اپ:
 *   • فقط کانفیگی «سالم» است که واقعاً از دل تونلِ موقت ترافیک رد کرده باشد
 *   • عدد پینگ = زمان یک درخواست HTTPS واقعی از داخل تونل (RealPing)
 *   • هیچ عدد ساختگی، هیچ «شاید وصل شد» — مرده صریح مرده است
 *
 * قولِ «یک کلیک»: اگر نتایج تست تازهٔ همین پروتکل موجود باشد، همان کلیک اول
 * مستقیم وصل می‌شود؛ وگرنه اول دریافت + تست واقعی انجام و بعد بهترین وصل.
 */

private enum class FreeStage { LOADING, IDLE, FETCHING, TESTING, CONNECTING, ERR_FETCH, ERR_NONE }

/** d>0 = تاخیر سالم؛ d<0 = تست شد و مرد؛ null = هنوز تست نشده. fragPass = فقط با fragment زنده شد. */
private data class FreeRow(val node: FreeNet.FreeNode, val delay: Long?, val ts: Long, val fragPass: Boolean = false)

private fun linkKey(link: String): String = runCatching {
    MessageDigest.getInstance("SHA-1").digest(link.toByteArray(Charsets.UTF_8))
        .joinToString("") { String.format("%02x", it) }.take(12)
}.getOrDefault(link.hashCode().toString())

private const val FRESH_MS = 2 * 3_600_000L   // نتایج تا ۲ ساعت برای «یک کلیک» معتبرند

@Composable
fun FreeScreen(
    lang: Lang,
    onBack: () -> Unit,
    onConnect: (ConfigItem, Boolean) -> Unit,
) {
    val t = stringsOf(lang)
    val mb = LocalMb.current
    val ctx = LocalContext.current
    val rtl = lang == Lang.FA
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(FreeStage.LOADING) }
    var proto by remember { mutableStateOf(AppPrefs.freeProtocol(ctx)) }
    var rows by remember { mutableStateOf(listOf<FreeRow>()) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }

    val delayCache = remember {
        runCatching { JSONObject(AppPrefs.freeDelays(ctx)) }.getOrDefault(JSONObject())
    }

    /** خالص و بدون نوشتن state — caller روی ترد اصلی rows را ست می‌کند. */
    fun computeRows(): List<FreeRow> {
        val list = FreeNet.candidates(ctx, proto).map { node ->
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
        }
        return sortRows(list)
    }

    /** ذخیرهٔ نتایج — فقط از بافت IO صدا زده می‌شود. [delay, ts, fragPass] */
    fun saveDelays(list: List<FreeRow>) {
        // حداکثر ۱۲۰ نتیجهٔ اخیر — مقبرهٔ بی‌انتها نمی‌سازیم
        val j = JSONObject()
        list.sortedByDescending { it.ts }.take(120).forEach { r ->
            j.put(
                linkKey(r.node.link),
                org.json.JSONArray().put(r.delay ?: 0L).put(r.ts).put(r.fragPass),
            )
        }
        AppPrefs.setFreeDelays(ctx, j.toString())
    }

    fun connect(row: FreeRow) {
        stage = FreeStage.CONNECTING
        val idx = rows.indexOfFirst { it.node.link == row.node.link }.coerceAtLeast(0)
        onConnect(
            ConfigItem(
                key = "free:$idx",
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

    fun runPipeline(force: Boolean) {
        scope.launch {
            stage = FreeStage.FETCHING
            val fresh = withContext(Dispatchers.IO) {
                if (force) FreeNet.forceFetch(ctx) else FreeNet.fetch(ctx)
            }
            rows = withContext(Dispatchers.IO) { computeRows() }
            if (rows.isEmpty()) {
                // هیچ استخری نیست — fetch هم جواب نداد → خطای واقعی شبکه؛
                // استخر هست ولی همه مردند/خالی → خطای نتیجه
                stage = if (fresh || FreeNet.hasPool(ctx)) FreeStage.ERR_NONE
                        else FreeStage.ERR_FETCH
                return@launch
            }
            val untested = rows.filter { it.delay == null }
            val targets = if (untested.isNotEmpty()) untested else rows   // دوباره‌آزمایی کامل
            stage = FreeStage.TESTING
            progressDone = 0
            progressTotal = targets.size.coerceAtMost(FreeNet.TEST_LIMIT)
            val tested = withContext(Dispatchers.IO) {
                FreeNet.testNodes(ctx, targets.map { it.node }) { d, m ->
                    // از ترد پول می‌آید — روی ترد اصلی به state اعمال می‌شود
                    scope.launch { progressDone = d; progressTotal = m }
                }
            }
            val merged = rows.map { r ->
                val hit = tested.firstOrNull { it.node.link == r.node.link }
                if (hit != null)
                    FreeRow(r.node, hit.delay ?: -1L, System.currentTimeMillis(), hit.viaFragment)
                else r
            }
            rows = sortRows(merged)
            withContext(Dispatchers.IO) { saveDelays(rows) }
            // اولویت: سالمِ بدون fragment؛ اگر نبود، سالمِ فقط-با-fragment (اتصال با حالت سخت‌گیر همان سشن)
            val plainAlive = rows.filter { (it.delay ?: 0) > 0 && !it.fragPass }
            val best = plainAlive.minByOrNull { it.delay ?: Long.MAX_VALUE }
                ?: rows.filter { (it.delay ?: 0) > 0 }.minByOrNull { it.delay ?: Long.MAX_VALUE }
            stage = if (best != null) FreeStage.IDLE else FreeStage.ERR_NONE
            best?.let { connect(it) }
        }
    }

    fun bigButton() {
        // قول یک کلیک: نتایج تازهٔ سالم → اتصال مستقیم؛ وگرنه دریافت + تست + اتصال
        val freshHealthy = rows.filter { (it.delay ?: 0) > 0 && System.currentTimeMillis() - it.ts < FRESH_MS }
        if (freshHealthy.isNotEmpty()) connect(freshHealthy.minByOrNull { it.delay ?: Long.MAX_VALUE }!!)
        else runPipeline(force = false)
    }

    // بار اول و هربار تعویض پروتکل: از کش
    LaunchedEffect(proto) {
        rows = withContext(Dispatchers.IO) { computeRows() }
        stage = FreeStage.IDLE
    }

    val busy = stage == FreeStage.FETCHING || stage == FreeStage.TESTING || stage == FreeStage.CONNECTING
    val hasPool = FreeNet.hasPool(ctx)
    val poolFresh = hasPool && FreeNet.cacheAge(ctx) < 6 * 3_600_000L
    val healthy = rows.count { (it.delay ?: 0) > 0 }
    val testedCount = rows.count { it.delay != null }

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
                ic(if (rtl) R.drawable.ic_chevron_right else R.drawable.ic_chevron_left), "back",
                tint = mb.ink,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { if (!busy) onBack() },
            )
            Spacer(Modifier.width(10.dp))
            Text(t.freeTitle, color = mb.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (hasPool) Text(
                if (poolFresh) t.freeFresh else t.freeCached,
                color = mb.dim,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(mb.panel)
                    .border(1.dp, mb.panelEdge, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // ── honest note ──
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(mb.panel)
                .border(1.dp, mb.panelEdge, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(ic(R.drawable.ic_info), null, tint = mb.dim, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
            Text(t.freeNote, color = mb.dim, fontSize = 12.sp, lineHeight = 18.sp)
        }

        // ── protocol chips ──
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("all" to t.freeProtoAll, "vless" to "vless", "vmess" to "vmess", "trojan" to "trojan", "ss" to "ss")
                .forEach { (value, label) ->
                    val active = proto == value
                    Text(
                        label,
                        color = if (active) mb.night else mb.ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) mb.gold else mb.panel)
                            .border(
                                1.dp,
                                if (active) mb.gold else mb.panelEdge,
                                RoundedCornerShape(50),
                            )
                            .clickable(enabled = !busy) {
                                proto = value
                                AppPrefs.setFreeProtocol(ctx, value)
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
        }

        // ── big action ──
        Text(
            when (stage) {
                FreeStage.FETCHING -> t.freeFetching
                FreeStage.TESTING -> t.freeTesting(progressDone, progressTotal)
                FreeStage.CONNECTING -> t.freeConnectingBest
                else -> if (healthy > 0) t.freeHealthyCount(healthy, testedCount) else t.freeSub
            },
            color = mb.dim,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 14.dp),
        )

        // نوار پیشرفت — فقط در حال تست واقعی
        if (stage == FreeStage.TESTING && progressTotal > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(mb.panelEdge),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progressDone.toFloat() / progressTotal.toFloat())
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(mb.glow),
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (busy) "…" else if (healthy > 0) t.freeGoQuick else t.freeGo,
                color = mb.night,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (busy) mb.gold.copy(alpha = 0.5f) else mb.gold)
                    .clickable(enabled = !busy) { bigButton() }
                    .padding(vertical = 14.dp),
            )
            Text(
                t.freeRefresh,
                color = mb.gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !busy) { runPipeline(force = true) }
                    .padding(horizontal = 10.dp, vertical = 14.dp),
            )
        }

        // ── خطاها — صادقانه، با تلاش دوباره ──
        if (stage == FreeStage.ERR_FETCH || stage == FreeStage.ERR_NONE) {
            Text(
                if (stage == FreeStage.ERR_FETCH) t.freeErrFetch else t.freeErrNone,
                color = mb.dim,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        // ── نتیجه‌ها ──
        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (busy) "…" else t.freeSub,
                    color = mb.dim,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(rows, key = { linkKey(it.node.link) }) { r ->
                    FreeRowCard(t, mb, r, rtl, enabled = !busy && (r.delay ?: 0) > 0) {
                        connect(r)
                    }
                }
            }
        }
    }
}

private fun sortRows(list: List<FreeRow>): List<FreeRow> = list.sortedWith(
    compareBy<FreeRow> { if ((it.delay ?: 0) > 0) 0 else if (it.delay == null) 1 else 2 }
        .thenBy { it.delay ?: Long.MAX_VALUE }
)

@Composable
private fun FreeRowCard(
    t: Strings,
    mb: MbColors,
    r: FreeRow,
    rtl: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val alive = (r.delay ?: 0) > 0
    val untested = r.delay == null
    PanelCard(
        Modifier.alpha(if (alive) 1f else 0.55f),
        onClick = if (enabled) onClick else null,
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (r.node.country.isNotBlank()) {
                Flag(r.node.country, 28.dp)
            } else {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(mb.glow.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ic(R.drawable.ic_globe), null, tint = mb.glow, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    r.node.name,
                    color = mb.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                )
                Text(
                    r.node.protocol.uppercase() + (if (r.node.fm) " · " + (if (rtl) "ماسک" else "mask") else ""),
                    color = mb.dim,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            val label = when {
                alive -> "${r.delay} ms"
                untested -> "—"
                else -> t.freeDead
            }
            Text(
                label,
                color = when {
                    alive -> pingColor((r.delay ?: 0).toInt().coerceAtMost(999), mb)
                    untested -> mb.dim
                    else -> mb.dim
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
