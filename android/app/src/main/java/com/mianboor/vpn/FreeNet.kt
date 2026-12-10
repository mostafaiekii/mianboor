package com.mianboor.vpn

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject

/**
 * ── اینترنت رایگان (v2.10.0) ──
 *
 * هشت خانهٔ گرید، همه با مسیر واقعی و تست واقعی — فقط با هستهٔ Xray خود اپ،
 * بدون هیچ سرور شخصی:
 *
 * ۱) استخر عمومی — کانفیگ‌های vless/vmess/trojan/ss که سورس‌های عمومی گیتهاب
 *    مدام تازه‌شان می‌کنند. دریافت در زمان اجرا با سقف ۶ ساعت بین fetch +
 *    کش در filesDir + افتادن روی کش در صورت خرابی سورس. واریانت‌های
 *    127.0.0.1 بدون پل محلی بی‌فایده‌اند و دور ریخته می‌شوند.
 *
 * ۲) تونل WireGuard واقعی به شبکهٔ Warp — هویت‌های ثبت‌شده داخل اپ تعبیه
 *    شده‌اند و با اندپوینت‌های مختلف جفت می‌شوند. روی هر شبکهٔ اپراتوری فقط
 *    اندپوینت‌هایی زنده‌اند که UDPشان رد می‌شود؛ پس هر ترکیب (هویت ×
 *    اندپوینت) یک کاندید است و مثل استخر عمومی با تست واقعی سنجیده می‌شود.
 *
 * ۳) خانه‌های گرید → هر کدام یک «خانوادهٔ واقعی» از استخر/تونل:
 *      masque   → کانفیگ‌های TLS نقاب‌دار (Reality و grpc روی TLS)
 *      wireguard → تونل وایرگارد واقعی (پورت استاندارد)
 *      wow      → همان تونل وایرگارد با درهای جایگزین UDP
 *      lantern  → وب‌سوکت روی TLS پشت CDN
 *      psiphon  → خانوادهٔ چندراهبردی CDN (grpc/httpupgrade/xhttp)
 *      tor      → ضد-DPI: کانفیگ‌های fragment‌دار و Reality
 *      foxy     → مسیرهای بدون TLS (plain)
 *      shard    → چرخش روی کل استخر
 *    اگر یک خانواده در استخر فعلی کم باشد، خانه روی مسیر گسترده‌تر همان
 *    خانواده می‌افتد (fallback) تا هیچ خانه‌ای هیچ‌وقت خالی نماند.
 *
 * تست واقعی با همان RealPing خود اپ انجام می‌شود (هستهٔ Xray موقت +
 * درخواست HTTPS از داخل تونل) — کانفیگ مرد = مرده، بدون عدد دروغین.
 *
 * مستقل از همهٔ بخش‌های اپ: هیچ تنظیم کاربر را لمس نمی‌کند و چیزی به فهرست
 * سرورهای اصلی اضافه نمی‌کند.
 */
object FreeNet {

    // ── استخر عمومی ───────────────────────────────────────────────────
    // سورس‌ها به‌ترتیب امتحان می‌شوند؛ هر کدام آینهٔ jsDelivr هم دارند
    // (raw.githubusercontent روی بعضی اپراتورهای ایران گرم می‌شود؛
    // jsDelivr معمولاً رد می‌شود).
    private val SOURCES = listOf(
        "https://raw.githubusercontent.com/patterniha/Free-Configs/main/configs.txt",
        "https://cdn.jsdelivr.net/gh/patterniha/Free-Configs@main/configs.txt",
        "https://raw.githubusercontent.com/itsyebekhe/PSG/main/subscriptions/xray/mix",
        "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/verified/configs.txt",
        "https://cdn.jsdelivr.net/gh/0xRadikal/Free-v2ray-Configs@main/verified/configs.txt",
        "https://raw.githubusercontent.com/roosterkid/openproxylist/main/V2RAY_RAW.txt",
        "https://cdn.jsdelivr.net/gh/roosterkid/openproxylist@main/V2RAY_RAW.txt",
        "https://raw.githubusercontent.com/mahsanet/MahsaFreeConfig/refs/heads/main/mtn/sub_1.txt",
        "https://cdn.jsdelivr.net/gh/mahsanet/MahsaFreeConfig@main/mtn/sub_1.txt",
        "https://raw.githubusercontent.com/arshiacomplus/v2rayExtractor/refs/heads/main/mix/sub.html",
        "https://raw.githubusercontent.com/zieng2/wl/main/vless_universal.txt",
    )

    /** واریانت‌های 127.0.0.1 بدون پل محلی کار نمی‌کنند — دور ریخته می‌شوند. */
    private val LOCAL_HOSTS = setOf("127.0.0.1", "::1", "localhost", "0.0.0.0")

    private const val CACHE_FILE = "free_pool.txt"
    private const val FLOOR_MS = 6 * 3_600_000L          // سقف ۶ ساعت بین fetch
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_POOL = 90                      // سقف استخر بعد از پالایش
    const val TEST_LIMIT = 24                            // سقف تست در هر اجرا
    private const val PARALLEL = 3

    /** یک گرهٔ رایگان بعد از پالایش. */
    data class FreeNode(
        val link: String,
        val name: String,
        val country: String,   // از پرچمِ اسم؛ خالی = ناشناخته
        val protocol: String,  // vless | vmess | trojan | ss | wireguard
        val fm: Boolean,       // لینک ماسک fragment دارد (fm= یا fragment=)
    )

    // ── تونل WireGuard (شبکهٔ Warp) ──────────────────────────────────
    // کلید عمومی سرور Warp برای همهٔ هویت‌ها یکی است.
    private const val WARP_PEER = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
    private const val WARP_V4 = "172.16.0.2"

    /**
     * هویت‌های ثبت‌شدهٔ Warp (کلید خصوصی + آدرس v6 داخلی) — هر هویت با تونل
     * واقعی تأیید شده است. چند هویت برای این است که اگر یکی موقتاً محدود شد،
     * بقیه کار کنند.
     */
    private val WARP_IDENTITIES = listOf(
        "qNte0DaN2Bka/3/Dk/eeECHBY4oOUH3Jx49QiV5kuUg=" to "2606:4700:110:8724:8e4d:c09d:b148:2caf",
        "KGJ3SQXf/B0eOPZUQvqn24D3yu+MHjwh7hgEBMhL5mQ=" to "2606:4700:110:8d35:38c4:5050:5e66:4178",
        "UO9fYCXk7V4wKTMBmhUQ1IsXSSd9h3RyWUAIFe4WpFA=" to "2606:4700:110:8793:3a4:d3e1:1bfe:2b1a",
        "+H+7cS6a6QY87QaY8A9/+b1EWi6JlWiJRb3QLaglhU4=" to "2606:4700:110:867b:f9f8:22df:4d59:a890",
        "KHU/qZSdWGTfxdwqKPuc/EGB0+5nrTdbHO9YcsHROVE=" to "2606:4700:110:84db:6fda:72e7:45c2:5955",
        "cAFhyn4SpPu0HtBr6zKa8CEWCJ8HvqlLm19ocTSNG1g=" to "2606:4700:110:89c1:521d:3f82:3188:4055",
        "qAN+xWsb3ahU6FIcLX04hAMxQKBv9nl2HpS5RKbS8m8=" to "2606:4700:110:8fc5:4f72:219f:a0d7:95cf",
    )

    // اندپوینت‌های خانوادهٔ Warp — لبه‌های واقعی و پرکاربرد روی اپراتورهای
    // ایران (162.159.192/193/195 و 188.114.96/97) با پورت استاندارد و درهای
    // جایگزین UDP؛ زنده‌بودنشان به شبکهٔ اپراتور بستگی دارد و تست واقعی
    // تکلیفش را روشن می‌کند.
    private val WG_ENDPOINTS_CLASSIC = listOf(
        "162.159.192.1:2408",
        "162.159.192.4:2408",
        "162.159.193.1:2408",
        "162.159.193.4:2408",
        "188.114.96.1:2408",
        "188.114.97.1:2408",
    )
    private val WG_ENDPOINTS_ALT = listOf(
        "162.159.192.1:4500",
        "162.159.192.4:4500",
        "162.159.192.1:500",
        "162.159.192.1:1701",
        "162.159.192.1:8943",
        "162.159.192.1:8886",
        "188.114.97.1:4500",
        "188.114.96.1:8943",
    )

    private const val MAX_WARP_CANDIDATES = 12

    /** wg:// — لینک تونل وایرگارد؛ parseLink آن را می‌فهمد. */
    private fun wgLink(pv: String, v6: String, endpoint: String): String {
        val payload = JSONObject()
            .put("pv", pv)
            .put("v4", WARP_V4)
            .put("v6", v6)
        val b64 = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
        return "wg://$b64@$endpoint#Warp"
    }

    /**
     * کاندیدهای تونل وایرگارد برای یک شبکه:
     *   "wireguard" → پورت استاندارد 2408
     *   "wow"       → درهای جایگزین UDP
     * ترتیب ثابت؛ تست واقعی بهترین را برمی‌گزیند.
     */
    fun warpCandidates(variant: String): List<FreeNode> {
        val eps = if (variant == "wireguard") WG_ENDPOINTS_CLASSIC else WG_ENDPOINTS_ALT
        val out = ArrayList<FreeNode>()
        for (i in 0 until WARP_IDENTITIES.size) {
            val (pv, v6) = WARP_IDENTITIES[i]
            for (ep in eps) {
                if (out.size >= MAX_WARP_CANDIDATES) return out
                out += FreeNode(
                    link = wgLink(pv, v6, ep),
                    name = "Warp · $ep",
                    country = "",
                    protocol = "wireguard",
                    fm = false,
                )
            }
        }
        return out
    }

    // ── کش استخر ─────────────────────────────────────────────────────

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, CACHE_FILE)

    /** سن کش به میلی‌ثانیه؛ کشِ نبوده = MAX_VALUE. */
    fun cacheAge(ctx: Context): Long =
        runCatching { System.currentTimeMillis() - cacheFile(ctx).lastModified() }.getOrDefault(Long.MAX_VALUE)

    /** آیا استخرِ کش‌شده‌ای وجود دارد؟ */
    fun hasPool(ctx: Context): Boolean = runCatching { cacheFile(ctx).exists() }.getOrDefault(false)

    /** true اگر متن تازه از سورس‌ها گرفته شد؛ false یعنی به کش تازه (یا هیچ) افتاد.
     *  چند سورس با هم جمع می‌شوند (تا سقف ۴۰۰ لینک) تا استخر همهٔ پروتکل‌ها را داشته باشد. */
    fun fetch(ctx: Context): Boolean {
        val cache = cacheFile(ctx)
        if (cache.exists() && cacheAge(ctx) < FLOOR_MS) return false   // کش تازه
        return fetchInto(cache)
    }

    /** فقط برای دریافت اجباری — سقف ۶ ساعت را دور می‌زند. */
    fun forceFetch(ctx: Context): Boolean = fetchInto(cacheFile(ctx))

    private fun fetchInto(cache: File): Boolean {
        val combined = StringBuilder()
        var got = false
        for (url in SOURCES) {
            val text = runCatching { httpGet(url) }.getOrNull() ?: continue
            if (extractLinks(text).isNotEmpty()) {
                combined.append(text).append('\n')
                got = true
                if (extractLinks(combined.toString()).size >= 400) break   // استخر کافی است
            }
        }
        if (got) runCatching { cache.writeText(combined.toString()) }
        return got   // سورس‌ها در دسترس نبودند — کش قبلی (اگر هست) هنوز کار می‌کند
    }

    private fun httpGet(url: String): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("User-Agent", "Mianboor-FreeNet")
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }.getOrNull()

    // ── استخراج و پالایش ─────────────────────────────────────────────

    /**
     * لینک‌ها از بدنهٔ خام یا ساب base64. خروجی ترتیب سورس را حفظ می‌کند.
     * Regex برش‌های متن‌های چندلینکه (HTML سورس‌ها) را هم می‌گیرد.
     */
    fun extractLinks(body: String): List<String> {
        val raw = body.trim()
        val text = if (raw.contains("://")) raw
        else runCatching {
            String(java.util.Base64.getMimeDecoder().decode(raw), Charsets.UTF_8)
        }.getOrDefault(raw)
        return Regex("(?:vless|vmess|trojan|ss)://[^\\s\"'<>]+").findAll(text)
            .map { it.value }
            .toList()
    }

    /** ورودی استخر با مشخصهٔ انتقال — برای فیلتر خانوادهٔ هر خانه. */
    private data class PoolEntry(val node: FreeNode, val net: String, val sec: String)

    /**
     * فیلترهای خانوادهٔ هر خانه — به‌ترتیب سخت‌گیر به ساده؛ اولین فیلتری که
     * کاندید کافی (≥۶) بدهد برنده است، وگرنه خانه روی مسیر گسترده‌تر همان
     * خانواده می‌افتد تا هیچ‌وقت خالی نماند.
     */
    private fun tileFilters(key: String): List<(PoolEntry) -> Boolean> = when (key) {
        // masque → TLS نقاب‌دار: Reality، grpc روی TLS، در نهایت هر TLS
        "masque" -> listOf(
            { e -> e.sec == "reality" },
            { e -> e.sec == "tls" && e.net == "grpc" },
            { e -> e.sec == "tls" },
        )
        // lantern → وب‌سوکت روی TLS پشت CDN
        "lantern" -> listOf(
            { e -> e.sec == "tls" && e.net == "ws" },
            { e -> e.sec == "tls" },
        )
        // psiphon → خانوادهٔ چندراهبردی CDN: grpc/httpupgrade/xhttp/h2
        "psiphon" -> listOf(
            { e -> e.net == "grpc" || e.net == "httpupgrade" || e.net == "xhttp" || e.net == "h2" },
            { e -> e.sec == "tls" },
        )
        // tor → ضد-DPI: fragment‌دارها، بعد Reality، بعد هر TLS
        "tor" -> listOf(
            { e -> e.node.fm },
            { e -> e.sec == "reality" },
            { e -> e.sec == "tls" },
        )
        // foxy → مسیرهای بدون TLS (plain)
        "foxy" -> listOf(
            { e -> e.sec != "tls" && e.sec != "reality" },
            { e -> e.net == "ws" },
            { _ -> true },
        )
        // shard → چرخش روی کل استخر (بالا بسته نیست)
        else -> listOf({ _ -> true })
    }

    /**
     * استخرِ کاندیدها از کش — با پالایش واریانت‌های لوکال، حذف تکراری و
     * فیلتر خانوادهٔ خانه. خانهٔ وایرگارد/ووو از تونل واقعی می‌آیند؛ خانهٔ
     * shard چرخش گردش‌گردان بین همهٔ پروتکل‌هاست؛ بقیهٔ خانه‌ها خانوادهٔ
     * واقعی خودشان را از استخر برمی‌دارند. خروجی فقط برای همین بخش است؛
     * هیچ‌جای دیگر اپ لمس نمی‌شود.
     */
    fun candidates(ctx: Context, key: String): List<FreeNode> {
        if (key == "wireguard" || key == "wow") return warpCandidates(key)
        val cache = cacheFile(ctx)
        if (!cache.exists()) return emptyList()
        val links = extractLinks(runCatching { cache.readText() }.getOrDefault(""))
        val seen = HashSet<String>()
        val perProto = LinkedHashMap<String, MutableList<FreeNode>>()
        val ordered = ArrayList<PoolEntry>()
        for (link in links) {
            val parsed = runCatching { XrayConfigBuilder.parseLink(link, "", "xx") }.getOrNull() ?: continue
            if (parsed.host in LOCAL_HOSTS) continue
            val dedup = "${parsed.protocol}|${parsed.host}|${parsed.port}|${secretOf(link)}|${pathOf(parsed)}"
            if (!seen.add(dedup)) continue
            val stream = runCatching { parsed.outbound.optJSONObject("streamSettings") }.getOrNull()
            val net = stream?.optString("network").orEmpty().lowercase()
            val sec = stream?.optString("security").orEmpty().lowercase()
            val node = FreeNode(
                link = link,
                name = cleanName(parsed.name).ifBlank { "${parsed.host}:${parsed.port}" },
                country = countryOf(link),
                protocol = parsed.protocol,
                fm = hasFragment(link),
            )
            perProto.getOrPut(parsed.protocol) { ArrayList() }.add(node)
            ordered += PoolEntry(node, net, sec)
        }
        if (ordered.isEmpty()) return emptyList()
        if (key == "shard" || key == "all") {
            // گردش‌گردان بین پروتکل‌ها — سقف کل همان MAX_POOL
            val out = ArrayList<FreeNode>()
            var idx = 0
            while (out.size < MAX_POOL) {
                var added = false
                for (list in perProto.values) {
                    if (idx < list.size) {
                        out += list[idx]
                        added = true
                        if (out.size >= MAX_POOL) break
                    }
                }
                if (!added) break
                idx++
            }
            return out
        }
        // خانه‌های خانواده‌دار — اولین فیلتری که کاندید کافی بدهد
        for (f in tileFilters(key)) {
            val hit = ordered.filter(f).map { it.node }
            if (hit.size >= 6) return hit.take(MAX_POOL)
        }
        return ordered.take(MAX_POOL).map { it.node }
    }

    private fun secretOf(link: String): String = link
        .removePrefix("vless://").removePrefix("vmess://")
        .removePrefix("trojan://").removePrefix("ss://")
        .substringBefore('@').substringBefore('?').take(64)

    private fun pathOf(p: ParsedServer): String = runCatching {
        p.outbound.optJSONObject("streamSettings")?.optJSONObject("wsSettings")?.optString("path").orEmpty()
    }.getOrDefault("")

    /** پرچم ایموجی اول اسم → کد کشور («🇨🇦» → «ca»)؛ بدون پرچم = خالی. */
    fun countryOf(text: String): String {
        var i = 0
        while (i < text.length) {
            val a = text.codePointAt(i)
            if (a in 0x1F1E6..0x1F1FF) {
                val next = i + Character.charCount(a)
                if (next < text.length) {
                    val b = text.codePointAt(next)
                    if (b in 0x1F1E6..0x1F1FF) {
                        val c1 = 'A' + (a - 0x1F1E6)
                        val c2 = 'A' + (b - 0x1F1E6)
                        return "${c1.lowercaseChar()}${c2.lowercaseChar()}"
                    }
                }
            }
            i += Character.charCount(a)
        }
        return ""
    }

    /** اسم تمیز برای نمایش — ایموجی‌ها و فاصله‌های اضافه حذف می‌شوند. */
    private fun cleanName(name: String): String = buildString {
        var i = 0
        while (i < name.length) {
            val cp = name.codePointAt(i)
            val isEmoji = cp in 0x1F1E6..0x1FAFF || cp in 0x2600..0x27BF
            if (!isEmoji) appendCodePoint(cp)
            i += Character.charCount(cp)
        }
    }.replace(Regex("\\s+"), " ").trim()

    /** لینک ماسک fragment دارد؟ (الگوی fm=JSON یا fragment=0,104,tlshello,0) */
    fun hasFragment(link: String): Boolean =
        link.contains("fm=") || Regex("[?&]fragment=").containsMatchIn(link)

    // ── تست واقعی ─────────────────────────────────────────────────────

    /**
     * تست واقعی موازی (۳ هستهٔ Xray موقت — همان سقف RealPing).
     * هر کانفیگ اول با تنظیمات خودش تست می‌شود؛ اگر مرد و ماسک fragment داشت،
     * یک بار با fragment واقعی دوباره تست می‌شود — اصل: «ماسک بعد از
     * قبول‌شدن اعمال می‌شود». تنظیمات کاربر هیچ‌جا عوض نمی‌شود.
     *
     * timeoutMs: سقف انتظار پاسخ هر کاندید (تونل‌های وایرگاردِ مرده زودتر
     * قضاوت می‌شوند تا صفحه بی‌دلیل معطل نماند). ترتیب خروجی = ترتیب ورودی؛
     * delay=null یعنی مرده.
     */
    data class TestResult(val node: FreeNode, val delay: Long?, val viaFragment: Boolean)

    fun testNodes(
        ctx: Context,
        nodes: List<FreeNode>,
        limit: Int = TEST_LIMIT,
        timeoutMs: Int = 12_000,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): List<TestResult> {
        val targets = nodes.take(limit.coerceAtLeast(1))
        if (targets.isEmpty()) return emptyList()
        val done = AtomicInteger(0)
        val results = arrayOfNulls<TestResult>(targets.size)
        val pool = Executors.newFixedThreadPool(PARALLEL)
        try {
            val futures = targets.mapIndexed { i, node ->
                pool.submit(java.util.concurrent.Callable {
                    val plain = runCatching { RealPing.test(ctx, node.link, timeoutMs = timeoutMs) }.getOrNull()
                    var delay = plain
                    var viaFrag = false
                    if (delay == null && node.fm) {
                        // تلاش دوم با fragment واقعی — تنظیم کاربر دست‌نخورده
                        delay = runCatching { RealPing.test(ctx, node.link, true, timeoutMs) }.getOrNull()
                        viaFrag = delay != null
                    }
                    results[i] = TestResult(node, delay, viaFrag)
                    onProgress(done.incrementAndGet(), targets.size)
                    Unit
                })
            }
            futures.forEach { f ->
                runCatching { f.get(120, TimeUnit.SECONDS) }
            }
        } finally {
            pool.shutdownNow()
        }
        return results.mapIndexed { i, r -> r ?: TestResult(targets[i], null, false) }
    }
}
