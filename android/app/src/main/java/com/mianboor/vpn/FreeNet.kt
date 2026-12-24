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
 * ── اینترنت رایگان (v2.11.0) — همان سازوکارِ پروژهٔ مرجع، فقط با هستهٔ خود اپ ──
 *
 * هشت خانهٔ گرید، هر کدام یک مسیر واقعی و مستقل — بدون هیچ سرور شخصی:
 *
 * ۱) استخر عمومی + استخرِ بذری
 *    - استخر عمومی: سورس‌های عمومی گیتهاب که مدام تازه‌شان می‌کنند؛ دریافت در
 *      زمان اجرا با سقف ۶ ساعت بین fetch + کش در filesDir. واریانت‌های
 *      127.0.0.1 بدون پل محلی بی‌فایده‌اند و دور ریخته می‌شوند.
 *    - استخرِ بذری (assets/free_seed.txt): کانفیگ‌هایی که در زمان ساخت با
 *      تست واقعی (درخواست HTTPS از دل تونل با هستهٔ Xray واقعی) قبول شده‌اند.
 *      اگر هیچ سوری در دسترس نبود، همین بذرها کار را نگه می‌دارند — کانفیگ
 *      مرده = مرده، هیچ عدد دروغی اینجا نیست.
 *
 * ۲) خانه‌های موتوردار — موتور واقعی بدون هیچ کانفیگی:
 *      masque    → موتور مرجع (libaether.so): MASQUE واقعی روی HTTP/3 با
 *                  استتار ترافیک و اسکن گیت‌وی؛ نردبان پله‌ها در سرویس
 *      wireguard → وایرگارد واقعی (اسکن اندپوینت + هندشیک + تأیید داده داخل هسته)
 *      wow       → گول واقعی: وایرگارد در وایرگارد
 *      lantern   → مسیر ضد-DPI واقعی: MASQUE روی H2 با فرگمنت ClientHello —
 *                  حتی وقتی UDP کامل بسته است کار می‌کند
 *      psiphon   → هستهٔ سایفون (لیست سرورش داخل اپ است) + پشتیبان خانوادهٔ CDN
 *      tor       → تورِ هسته با پل‌های داخلی + sidecar با برج‌های تازه
 *      reality   → نودهای REALITY استخر (نسل جدید ضد-DPI)
 *      vision    → نودهای XTLS-Vision استخر (سریع‌ترین کلاس Xray)
 *      shard     → چرخش روی کل استخر
 *
 * ۳) استخر عمومی و خانواده‌ها → تست واقعی با همان RealPing خود اپ (هستهٔ
 *    Xray موقت + درخواست HTTPS از داخل تونل) — کانفیگ مرد = مرده، بدون
 *    عدد دروغین. اگر یک خانواده در استخر فعلی کم باشد، خانه روی مسیر
 *    گسترده‌تر همان خانواده می‌افتد تا هیچ خانه‌ای خالی نماند.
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
        // v2.34 — آینهٔ سرور خودمان اول: هرجا سورس‌های گیتهاب روی اپراتور گرم شده
        // باشند، استخر از دامنهٔ خود اپ می‌آید (کش سمت سرور، همان محتوا)
        BuildConfig.SERVER_URL + "/api/free/pool",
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
        // v2.15.0 — سورس‌های تازه‌تر از فهرست مرجع؛ استخر هر روز زنده‌تر می‌ماند
        "https://raw.githubusercontent.com/Mahdi0024/ProxyCollector/master/sub/proxies.txt",
        "https://raw.githubusercontent.com/luxxuria/harvester/refs/heads/main/speed_tested.txt",
        "https://raw.githubusercontent.com/4n0nymou3/multi-proxy-config-fetcher/refs/heads/main/configs/proxy_configs_tested.txt",
        "https://raw.githubusercontent.com/MatinGhanbari/v2ray-configs/main/subscriptions/v2ray/all_sub.txt",
        "https://raw.githubusercontent.com/Epodonios/v2ray-configs/main/All_Configs_Sub.txt",
        "https://raw.githubusercontent.com/iampedii/whitedns-sub/refs/heads/main/base64.txt",
        "https://raw.githubusercontent.com/ripaojiedian/freenode/main/sub",
        "https://raw.githubusercontent.com/SoliSpirit/v2ray-configs/refs/heads/main/all_configs.txt",
        "https://raw.githubusercontent.com/v2FreeHub/v2hub-configs/refs/heads/main/Sub-AutoUpdate",
        // v2.33.0 — سورس‌های پروتکل‌های sing-box: TUIC (مجموعه‌گر اختصاصی)،
        // anytls اضافه (NoMoreWalls)، و SOCKS5/HTTP CONNECT (فهرست تست‌شدهٔ روزانه)
        "https://raw.githubusercontent.com/MohammadBahemmat/V2ray-Collector/main/servers/tuic_servers.txt",
        "https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list_raw.txt",
        "https://raw.githubusercontent.com/morpheusadam/v2ray-config/main/proxies/all.txt",
        // v2.34 — SOCKS5/HTTP با اسکیم آماده (proxifly — چند هزار خط تازه هر روز)
        "https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/all/data.txt",
    )

    /** واریانت‌های 127.0.0.1 بدون پل محلی کار نمی‌کنند — دور ریخته می‌شوند. */
    private val LOCAL_HOSTS = setOf("127.0.0.1", "::1", "localhost", "0.0.0.0")

    private const val CACHE_FILE = "free_pool.txt"
    private const val SEED_ASSET = "free_seed.txt"
    private const val FLOOR_MS = 6 * 3_600_000L          // سقف ۶ ساعت بین fetch
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val FETCH_DEADLINE_MS = 10_000         // سقف کل دریافت — کاربر هیچ‌وقت معطل نمی‌ماند
    private const val MAX_POOL = 90                      // سقف استخر بعد از پالایش
    const val TEST_LIMIT = 30                            // سقف تست در هر اجرا
    private const val PARALLEL = 6                       // ۶ هستهٔ موقت همزمان — موج‌ها ۲ برابر سریع‌تر

    /** یک گرهٔ رایگان بعد از پالایش. */
    data class FreeNode(
        val link: String,
        val name: String,
        val country: String,   // از پرچمِ اسم؛ خالی = ناشناخته
        val protocol: String,  // vless | vmess | trojan | ss | wireguard
        val fm: Boolean,       // لینک ماسک fragment دارد (fm= یا fragment=)
    )

    // ── استخر بذری (داخل اپ) ─────────────────────────────────────────

    /**
     * لینک‌های خام استخر (کش + بذر) — برای بوت‌استرپ ثبت‌نام Warp.
     * ترتیب سورس حفظ می‌شود.
     */
    fun poolLinks(ctx: Context): List<String> {
        val poolText = runCatching { cacheFile(ctx).takeIf { it.exists() }?.readText().orEmpty() }.getOrDefault("")
        return extractLinks(poolText) + seedLinks(ctx)
    }

    /**
     * بذرهای داخل اپ — با تست واقعی قبول شده‌اند. هیچ‌وقت جای fetch تازه را
     * نمی‌گیرند؛ وقتی سورس‌ها در دسترس نبودند یا تازه‌کاری پایین بود، استخر را
     * پر می‌کنند تا «اولین اتصال» همیشه کار کند.
     */
    private fun seedLinks(ctx: Context): List<String> = runCatching {
        ctx.assets.open(SEED_ASSET).bufferedReader().readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
    }.getOrDefault(emptyList())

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

    /**
     * دریافت موازی — همهٔ سورس‌ها همزمان با سقف زمان کل (FETCH_DEADLINE_MS).
     * نسخهٔ قبلی پشت‌سرهم بود؛ روی اپراتوری که هر سورس را تا timeout نگه می‌دارد
     * یعنی بیش از دو دقیقه چرخش بی‌حاصل — همان چیزی که کاربر «فقط می‌چرخد»
     * می‌دید. حالا کل دریافت حداکثر ~۱۰ ثانیه است.
     *
     * v2.33.0 — سهمیهٔ هر پروتکل: قبلاً سقفِ کلِ ۴۰۰ لینک بود و سورس‌های
     * اولیه با vmess/vless سقف را پر می‌کردند — Hysteria2/TUIC/AnyTLS/SOCKS/HTTP
     * هیچ‌وقت به استخر نمی‌رسیدند و کاشی‌هایشان خالی می‌ماند. حالا هر پروتکل
     * سهمیهٔ خودش را دارد و سورس‌ها تا پرشدن همهٔ سهمیه‌ها جمع می‌شوند.
     */
    private fun fetchInto(cache: File): Boolean {
        val deadline = System.currentTimeMillis() + FETCH_DEADLINE_MS
        // v2.15.0: با ۲۰ سورس، سقف ۶ ترد یعنی هفت سورس آخر هیچ‌وقت شروع نمی‌شدند —
        // حالا تا ۱۲ ترد موازی؛ سقف زمان کل همان ۱۰ ثانیه می‌ماند.
        val pool = Executors.newFixedThreadPool(SOURCES.size.coerceAtMost(12))
        val texts = arrayOfNulls<String>(SOURCES.size)
        try {
            val futures = SOURCES.mapIndexed { i, url ->
                pool.submit(java.util.concurrent.Callable {
                    val remain = (deadline - System.currentTimeMillis()).toInt()
                    if (remain <= 0) null else httpGet(url, remain.coerceIn(3_000, CONNECT_TIMEOUT_MS))
                })
            }
            SOURCES.indices.forEach { i ->
                val remain = deadline - System.currentTimeMillis()
                texts[i] = if (remain <= 0) null else runCatching {
                    futures[i].get(remain, TimeUnit.MILLISECONDS)
                }.getOrNull()
            }
        } finally {
            pool.shutdownNow()
        }
        val combined = StringBuilder()
        var got = false
        for (text in texts) {
            val t = text ?: continue
            // v2.33.0 — فقط تا سقف سهمیهٔ هر پروتکل از هر سورس بردار —
            // وگرنه سورس‌های اولیه با هزاران vmess/vless همه‌چیز را می‌خوردند و
            // Hysteria2/TUIC/AnyTLS/SOCKS/HTTP هیچ‌وقت به استخر نمی‌رسیدند
            val need = remainingQuota(combined.toString())
            if (need.isEmpty()) break   // همهٔ سهمیه‌ها پر شد
            val links = extractLinks(t)
            if (links.isEmpty()) continue
            val kept = ArrayList<String>(links.size)
            val taken = HashMap<String, Int>(16)
            for (l in links) {
                val p = l.substringBefore("://")
                val room = need[p] ?: continue
                val used = taken.getOrDefault(p, 0)
                if (used >= room) continue
                taken[p] = used + 1
                kept.add(l)
            }
            if (kept.isNotEmpty()) {
                combined.append(kept.joinToString("\n")).append('\n')
                got = true
            }
        }
        if (got) runCatching {
            // v2.24 — نوشتن اتمی (tmp + rename): خواننده‌های همزمان (پینگ زندهٔ
            // خانه‌ها، خط لوله) هیچ‌وقت فایل نیمه‌نوشته نمی‌بینند — یا نسخهٔ
            // کامل قبلی است یا کامل جدید.
            val tmp = File(cache.parentFile, cache.name + ".tmp")
            tmp.writeText(combined.toString())
            if (!tmp.renameTo(cache)) runCatching { cache.writeText(combined.toString()) }
        }
        return got   // سورس‌ها در دسترس نبودند — کش قبلی (اگر هست) هنوز کار می‌کند
    }

    /** سهمیهٔ هر پروتکل در استخر — استخر متنوع بماند و سنگین نشود. */
    private val PROTO_QUOTA = mapOf(
        "vless" to 120, "vmess" to 120, "trojan" to 90, "ss" to 90,
        "hysteria2" to 90, "hy2" to 90, "tuic" to 30, "anytls" to 30,
        "socks" to 110, "socks5" to 110, "http" to 110,
        "naive" to 20, "snell" to 20, "ssh" to 20, "shadowtls" to 20,
    )

    /** ظرفیهٔ باقی‌ماندهٔ هر پروتکل — خالی یعنی همهٔ سهمیه‌ها پر شده. */
    private fun remainingQuota(poolText: String): Map<String, Int> {
        val counts = HashMap<String, Int>(16)
        for (l in extractLinks(poolText)) {
            val p = l.substringBefore("://")
            counts[p] = (counts[p] ?: 0) + 1
        }
        val need = HashMap<String, Int>(16)
        for ((p, q) in PROTO_QUOTA) {
            val left = q - (counts[p] ?: 0)
            if (left > 0) need[p] = left
        }
        return need
    }

    private fun httpGet(url: String, connectTimeoutMs: Int = CONNECT_TIMEOUT_MS): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = connectTimeoutMs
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
     * v2.14.0: چند-پروتکلی — vless/vmess/trojan/ss (بذر و کش).
     * v2.33.0: Hysteria2/TUIC/AnyTLS/Naive/Snell/SSH/ShadowTLS/SOCKS/HTTP هم.
     */
    fun extractLinks(body: String): List<String> {
        val raw = body.trim()
        val text = if (raw.contains("://")) raw
        else runCatching {
            String(java.util.Base64.getMimeDecoder().decode(raw), Charsets.UTF_8)
        }.getOrDefault(raw)
        val hits = Regex("(?:vless|vmess|trojan|ss|hysteria2|hy2|tuic|anytls|socks5|socks|http|naive\\+https|naive|snell|ssh|shadowtls)://[^\\s\"'<>|]+")
            .findAll(text)
            .map { it.value }
            .toList()
        // v2.33.0 — http:// و socks:// فقط وقتی «پروکسی» هستند که authority
        // پورت عددی دارد (با یا بدون user:pass@) — نه یک URL معمولی مثل t.me/…
        val proxyish = Regex(":[0-9]{1,5}$")
        val domain = Regex("^[A-Za-z0-9._-]+$")
        return hits.filter { h ->
            val s = h.substringBefore("://")
            if (s != "http" && s != "socks" && s != "socks5") return@filter true
            val auth = h.substringAfter("://").substringBefore('/')
            val hostPart = auth.substringAfterLast('@')
            val noPort = hostPart.substringBeforeLast(':')
            proxyish.containsMatchIn(hostPart) &&
                (auth.contains('@') || (domain.matches(noPort) && noPort.contains('.')))
        }
    }

    /** ورودی استخر با مشخصهٔ انتقال — برای فیلتر خانوادهٔ هر خانه. */
    private data class PoolEntry(val node: FreeNode, val net: String, val sec: String, val ss2022: Boolean = false)

    /**
     * v2.33.0 — خانواده‌های صریح پروتکل: کاندیدها فقط از همان پروتکل — حتی
     * اگر کم باشند (خانهٔ خالی بهتر از چرخش کل استخر است). انشعابِ >=۶ برای
     * خانواده‌های ماسک‌محور (Masque/Lantern/…) حفظ شده است.
     */
    private val STRICT_FAMILIES = setOf(
        "vless", "vmess", "trojan", "ss", "ss2022",
        "hysteria2", "tuic", "anytls", "socks", "http",
        "naive", "snell", "ssh", "shadowtls",
    )

    /** اسکیم‌های مجاز هر خانوادهٔ صریح — برای پارس سبک فقط لینک‌های خودش؛
     *  null یعنی خانوادهٔ ماسک‌محور/گردشی — کل استخر پارس می‌شود. */
    private fun strictSchemes(key: String): List<String>? = when (key) {
        "vless" -> listOf("vless://")
        "vmess" -> listOf("vmess://")
        "trojan" -> listOf("trojan://")
        "ss", "ss2022" -> listOf("ss://")
        "hysteria2" -> listOf("hysteria2://", "hy2://")
        "tuic" -> listOf("tuic://")
        "anytls" -> listOf("anytls://")
        "socks" -> listOf("socks://", "socks5://")
        "http" -> listOf("http://")
        "naive" -> listOf("naive://", "naive+https://")
        "snell" -> listOf("snell://")
        "ssh" -> listOf("ssh://")
        "shadowtls" -> listOf("shadowtls://")
        else -> null
    }

    /**
     * فیلترهای خانوادهٔ هر خانه — به‌ترتیب سخت‌گیر به ساده؛ اولین فیلتری که
     * کاندید کافی (≥۶) بدهد برنده است، وگرنه خانه روی مسیر گسترده‌تر همان
     * خانواده می‌افتد تا هیچ‌وقت خالی نماند.
     */
    private fun tileFilters(key: String): List<(PoolEntry) -> Boolean> = when (key) {
        // masque → ترانپورت‌های مبتنی بر HTTP روی لبهٔ شبکه (xhttp)، بعد Reality،
        //          در نهایت هر TLS
        "masque" -> listOf(
            { e -> e.net == "xhttp" || e.net == "splithttp" },
            { e -> e.sec == "reality" },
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
        // reality → امنیت REALITY بدون flow ویزن؛ اگر کم بود کل REALITY
        "reality" -> listOf(
            { e -> e.sec == "reality" && !e.node.link.contains("xtls-rprx-vision") },
            { e -> e.sec == "reality" },
        )
        // vision → نسل جدید: Reality + XTLS-Vision — سریع‌ترین کلاس Xray
        "vision" -> listOf(
            { e -> e.sec == "reality" && e.node.link.contains("xtls-rprx-vision") },
            { e -> e.sec == "reality" },
        )
        // ── v2.33.0 — خانواده‌های پروتکل‌های صریح ──
        // vless → VLESS خالص (ویزن/ریلیتی خانهٔ خودشان را دارند)
        "vless" -> listOf(
            { e -> e.node.protocol == "vless" && e.sec != "reality" },
        )
        "vmess" -> listOf({ e -> e.node.protocol == "vmess" })
        "trojan" -> listOf({ e -> e.node.protocol == "trojan" })
        // سایه‌سوکس معمولی (متد‌های کلاسیک) و سایه‌سوکس ۲۰۲۲ — دو خانهٔ جدا
        "ss" -> listOf({ e -> e.node.protocol == "shadowsocks" && !e.ss2022 })
        "ss2022" -> listOf({ e -> e.node.protocol == "shadowsocks" && e.ss2022 })
        // هستهٔ sing-box — پارسر و اجرا در SingBox.kt
        "hysteria2" -> listOf({ e -> e.node.protocol == "hysteria2" })
        "tuic" -> listOf({ e -> e.node.protocol == "tuic" })
        "anytls" -> listOf({ e -> e.node.protocol == "anytls" })
        "socks" -> listOf({ e -> e.node.protocol == "socks" })
        "http" -> listOf({ e -> e.node.protocol == "http" })
        "naive" -> listOf({ e -> e.node.protocol == "naive" })
        "snell" -> listOf({ e -> e.node.protocol == "snell" })
        "ssh" -> listOf({ e -> e.node.protocol == "ssh" })
        "shadowtls" -> listOf({ e -> e.node.protocol == "shadowtls" })
        // shard → چرخش روی کل استخر (بالا بسته نیست)
        else -> listOf({ _ -> true })
    }

    /**
     * استخرِ کاندیدها از کش + بذر — با پالایش واریانت‌های لوکال، حذف تکراری و
     * فیلتر خانوادهٔ خانه. خانهٔ وایرگارد/ووو از تونل واقعی می‌آیند؛ خانهٔ
     * shard چرخش گردش‌گردان بین همهٔ پروتکل‌هاست؛ بقیهٔ خانه‌ها خانوادهٔ
     * واقعی خودشان را از استخر برمی‌دارند. بذرها آخرِ لیستِ هر خانواده می‌نشینند
     * تا سورس تازه اولویت داشته باشد ولی اگر هیچ سوری نبود، استخر خالی نماند.
     * خروجی فقط برای همین بخش است؛ هیچ‌جای دیگر اپ لمس نمی‌شود.
     */
    fun candidates(ctx: Context, key: String): List<FreeNode> {
        // v2.16.0: همهٔ خانه‌های موتوردار — خودِ موتور واقعی، بدون هیچ کانفیگی:
        //   wireguard → نردبان واقعی Warp (اسکن اندپوینت + هندشیک + تأیید داده در هسته)
        //   wow       → گول واقعی: وایرگارد در وایرگارد با اسکن واقعی
        //   lantern   → مسیر ضد-DPI واقعی: MASQUE روی H2 با فرگمنت (بدون نیاز به UDP)
        //   masque    → MASQUE واقعی روی HTTP/3 با استتار و اسکن گیت‌وی
        //   psiphon   → هستهٔ سایفون (لیست سرورش داخل اپ است)
        //   tor       → تورِ هسته با پل‌های داخلی + sidecar با برج‌های تازه
        // هر خانه اول موتور خودش، بعد ضمانت مشترک در سرویس (نردبان v2.16.0).
        // v2.32 — فاکسی حذف شد؛ Reality و Vision خانوادهٔ استخری خودشان را دارند.
        if (key == "wireguard" || key == "wow" || key == "lantern" ||
            key == "psiphon" || key == "tor" || key == "masque"
        ) {
            val (marker, label) = when (key) {
                "wireguard" -> "wgae://v1" to "WireGuard"
                "wow" -> "gool://v1" to "WoW"
                "lantern" -> "lan://v1" to "Lantern"
                "psiphon" -> "psiphon://v1" to "Psiphon"
                "tor" -> "tor://v1" to "Tor"
                else -> "aether://v1" to "Masque"
            }
            val engine = listOf(FreeNode("$marker#$label", label, "", key, fm = false))
            // فقط psiphon/tor پشتیبان خانوادهٔ استخر دارند؛ بقیه موتور خالص‌اند
            return if (key == "psiphon" || key == "tor") engine + familyCandidates(ctx, key) else engine
        }
        return familyCandidates(ctx, key)
    }

    /** کاندیدهای خانوادهٔ یک خانه از استخر/بذر — مسیر قدیمی و همیشه‌کار.
     *  v2.33.0 — خانواده‌های صریح فقط لینک‌های اسکیم خودشان را پارس می‌کنند
     *  (پارس کل استخر برای هر خانواده ×۱۹ خانه سنگین بود). */
    private fun familyCandidates(ctx: Context, key: String): List<FreeNode> {
        val poolText = runCatching { cacheFile(ctx).takeIf { it.exists() }?.readText().orEmpty() }.getOrDefault("")
        val allLinks = extractLinks(poolText) + seedLinks(ctx)
        if (allLinks.isEmpty()) return emptyList()
        val schemes = strictSchemes(key)
        val links = if (schemes == null) allLinks else allLinks.filter { l ->
            schemes.any { l.startsWith(it) }
        }
        if (links.isEmpty()) return emptyList()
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
            // v2.33.0 — سایه‌سوکس ۲۰۲۲ از روی متدِ خروجی واقعی تشخیص داده می‌شود
            val ss2022 = parsed.protocol == "shadowsocks" &&
                runCatching {
                    parsed.outbound.optJSONObject("settings")?.optJSONArray("servers")?.optJSONObject(0)
                        ?.optString("method").orEmpty().contains("2022")
                }.getOrDefault(false)
            val node = FreeNode(
                link = link,
                name = cleanName(parsed.name).ifBlank { "${parsed.host}:${parsed.port}" },
                country = countryOf(link),
                protocol = parsed.protocol,
                fm = hasFragment(link),
            )
            perProto.getOrPut(parsed.protocol) { ArrayList() }.add(node)
            ordered += PoolEntry(node, net, sec, ss2022)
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
        // v2.33.0 — خانواده‌های صریح پروتکل: حتی با کاندید کم، همان خانوادهٔ
        // واقعی برمی‌گردد (نه کل استخر) — خانهٔ خالی بهتر از خانهٔ دروغین است
        if (key in STRICT_FAMILIES) {
            val f = tileFilters(key).first()
            return ordered.filter(f).map { it.node }.take(MAX_POOL)
        }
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
        val pool = Executors.newFixedThreadPool(PARALLEL.coerceIn(1, targets.size))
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
