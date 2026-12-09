package com.mianboor.vpn

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * ── اینترنت رایگان (v2.9.8) — همان مکانیزم «SHARD» در MSN-GUARD ──
 *
 * MSN-GUARD شبکه‌های رایگانش را این‌طور می‌سازد (تحلیل مخزن mbm110/MSN-GUARD):
 *   ۱) یک ساب از سورس‌های عمومی گیتهاب می‌گیرد — سورس اصلی همان
 *      patterniha/Free-Configs است: استخری که خودشان با ۳ درخواست واقعیِ
 *      مستقل (cp.cloudflare / gstatic / captive.apple) از ۳۴ سورس عمومی
 *      ساخته و مدام تازه می‌کنند. بدون هیچ سرور شخصی.
 *   ۲) دریافت در زمان اجرا با سقف ۶ ساعت بین fetch + کش در filesDir +
 *      افتادن روی کش در صورت خرابی سورس.
 *   ۳) واریانت‌های محلی (127.0.0.1) که به «پل محلی خودشان» نیاز دارند دور
 *      ریخته می‌شوند و کانفیگ‌ها با تستِ واقعی عبور ترافیک سنجیده می‌شوند.
 *
 * اینجا دقیقاً همین الگو با همان سورس‌ها پیاده شده — با دو تفاوت صادقانه:
 *   • موتور اپ همان Xray موجود است (MSN-GUARD هم برای SHARD از libxray.so
 *     استفاده می‌کند) — پس فقط پروتکل‌های خانوادهٔ Xray (vless/vmess/trojan/ss)
 *     پشتیبانی می‌شوند. مسیرهای WARP/MASQUE/Psiphon/Tor آن پروژه موتورهای
 *     جدا (Rust core + psiphon.aar + libtor) می‌خواهند و در میان‌بوُر نیستند —
 *     ادعایی دربارهٔ آن‌ها نمی‌کنیم.
 *   • تست واقعی با همان RealPing خود اپ انجام می‌شود (هستهٔ Xray موقت +
 *     درخواست HTTPS از داخل تونل) — کانفیگ مرد = مرده، بدون عدد دروغین.
 *
 * مستقل از همهٔ بخش‌های اپ: هیچ تنظیم کاربر را لمس نمی‌کند (حتی fragment
 * کاربر تغییر نمی‌کند — لینک‌های ماسک‌دار فقط در تستِ خودِ این بخش با
 * fragment تست می‌شوند) و چیزی به فهرست سرورهای اصلی اپ اضافه نمی‌کند.
 */
object FreeNet {

    // سورس‌ها به‌ترتیب — اولی همان استخری که MSN-GUARD/SHARD مصرف می‌کند.
    // هر سورس یک آینهٔ jsDelivr هم دارد (raw.githubusercontent روی بعضی
    // اپراتورهای ایران گرم می‌شود؛ jsDelivr معمولاً رد می‌شود).
    private val SOURCES = listOf(
        "https://raw.githubusercontent.com/patterniha/Free-Configs/main/configs.txt",
        "https://cdn.jsdelivr.net/gh/patterniha/Free-Configs@main/configs.txt",
        "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/verified/configs.txt",
        "https://cdn.jsdelivr.net/gh/0xRadikal/Free-v2ray-Configs@main/verified/configs.txt",
        "https://raw.githubusercontent.com/mahsanet/MahsaFreeConfig/refs/heads/main/mtn/sub_1.txt",
        "https://cdn.jsdelivr.net/gh/mahsanet/MahsaFreeConfig@main/mtn/sub_1.txt",
    )

    /** واریانت‌های 127.0.0.1 در استخر patterniha به پل محلی MSN-GUARD نیاز دارند — اینجا بی‌فایده‌اند. */
    private val LOCAL_HOSTS = setOf("127.0.0.1", "::1", "localhost", "0.0.0.0")

    private const val CACHE_FILE = "free_pool.txt"
    private const val FLOOR_MS = 6 * 3_600_000L          // همان سقف ۶ ساعت MSN-GUARD
    private const val CONNECT_TIMEOUT_MS = 12_000        // همان تایم‌اوت‌های ShardSubscription
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_POOL = 90                      // سقف استخر بعد از پالایش — حافظهٔ گوشی نفس بکشد
    const val TEST_LIMIT = 24                            // سقف تست در هر اجرا (۳ هستهٔ موقت همزمان)
    private const val PARALLEL = 3

    /** یک گرهٔ رایگان بعد از پالایش. */
    data class FreeNode(
        val link: String,
        val name: String,
        val country: String,   // از پرچمِ اسم؛ خالی = ناشناخته
        val protocol: String,  // vless | vmess | trojan | ss
        val fm: Boolean,       // لینک ماسک fragment دارد (fm= یا fragment=)
    )

    // ── کش استخر ─────────────────────────────────────────────────────

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, CACHE_FILE)

    /** سن کش به میلی‌ثانیه؛ کشِ نبوده = MAX_VALUE. */
    fun cacheAge(ctx: Context): Long =
        runCatching { System.currentTimeMillis() - cacheFile(ctx).lastModified() }.getOrDefault(Long.MAX_VALUE)

    /** آیا استخرِ کش‌شده‌ای وجود دارد؟ (برای تفکیک «شبکه قطع» از «همه مردند») */
    fun hasPool(ctx: Context): Boolean = runCatching { cacheFile(ctx).exists() }.getOrDefault(false)

    /** true اگر متن تازه از سورس گرفته شد؛ false یعنی به کش تازه (یا هیچ) افتاد. */
    fun fetch(ctx: Context): Boolean {
        val cache = cacheFile(ctx)
        if (cache.exists() && cacheAge(ctx) < FLOOR_MS) return false   // کش تازه — همان رفتار MSN-GUARD
        for (url in SOURCES) {
            val text = runCatching { httpGet(url) }.getOrNull() ?: continue
            if (extractLinks(text).isNotEmpty()) {
                runCatching { cache.writeText(text) }
                return true
            }
        }
        return false   // سورس‌ها در دسترس نبودند — کش قبلی (اگر هست) هنوز کار می‌کند
    }

    /** فقط برای دکمهٔ «بررسی دوباره» — سقف ۶ ساعت را دور می‌زند. */
    fun forceFetch(ctx: Context): Boolean {
        val cache = cacheFile(ctx)
        for (url in SOURCES) {
            val text = runCatching { httpGet(url) }.getOrNull() ?: continue
            if (extractLinks(text).isNotEmpty()) {
                runCatching { cache.writeText(text) }
                return true
            }
        }
        return false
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
     * الگوی Regex برش‌های ۲٫۹٫۷ روی متن‌های چندلینکه (HTML سورس‌ها) هم می‌گیرد.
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

    /**
     * استخرِ کاندیدها از کش — با پالایش واریانت‌های لوکال، حذف تکراری و فیلتر پروتکل.
     * هیچ‌جا اپ دیگری را لمس نمی‌کند؛ خروجی فقط برای همین بخش است.
     */
    fun candidates(ctx: Context, protocol: String): List<FreeNode> {
        val cache = cacheFile(ctx)
        if (!cache.exists()) return emptyList()
        val links = extractLinks(runCatching { cache.readText() }.getOrDefault(""))
        val seen = HashSet<String>()
        val out = ArrayList<FreeNode>()
        for (link in links) {
            if (out.size >= MAX_POOL) break
            val parsed = runCatching { XrayConfigBuilder.parseLink(link, "", "xx") }.getOrNull() ?: continue
            if (parsed.host in LOCAL_HOSTS) continue
            if (protocol != "all" && parsed.protocol != protocol) continue
            val dedup = "${parsed.protocol}|${parsed.host}|${parsed.port}|${secretOf(link)}|${pathOf(parsed)}"
            if (!seen.add(dedup)) continue
            out += FreeNode(
                link = link,
                name = cleanName(parsed.name).ifBlank { "${parsed.host}:${parsed.port}" },
                country = countryOf(link),
                protocol = parsed.protocol,
                fm = hasFragment(link),
            )
        }
        return out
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

    /** لینک ماسک fragment دارد؟ (الگوی patterniha: fm=JSON یا fragment=0,104,tlshello,0) */
    fun hasFragment(link: String): Boolean =
        link.contains("fm=") || Regex("[?&]fragment=").containsMatchIn(link)

    // ── تست واقعی ─────────────────────────────────────────────────────

    /**
     * تست واقعی موازی (۳ هستهٔ Xray موقت — همان سقف RealPing).
     * هر کانفیگ اول با تنظیمات خودش تست می‌شود؛ اگر مرد و ماسک fragment داشت،
     * یک بار با fragment واقعی دوباره تست می‌شود — همان اصل MSN-GUARD:
     * «ماسک بعد از قبول‌شدن اعمال می‌شود». تنظیمات کاربر هیچ‌جا عوض نمی‌شود.
     *
     * viaFragment=true یعنی فقط با fragment زنده شد — هنگام اتصال باید برای
     * همان سشن حالت سخت‌گیر (fragment) تحمیل شود (مثل مسیر اضطراری)، وگرنه
     * تست دروغ گفته. onProgress ممکن است از ترد پس‌زمینه صدا زده شود.
     * ترتیب خروجی = ترتیب ورودی؛ delay=null یعنی مرده.
     */
    data class TestResult(val node: FreeNode, val delay: Long?, val viaFragment: Boolean)

    fun testNodes(
        ctx: Context,
        nodes: List<FreeNode>,
        limit: Int = TEST_LIMIT,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): List<TestResult> {
        val targets = nodes.take(limit.coerceAtLeast(1))
        if (targets.isEmpty()) return emptyList()
        val done = AtomicInteger(0)
        val results = arrayOfNulls<TestResult>(targets.size)
        val pool = Executors.newFixedThreadPool(PARALLEL)
        try {
            val futures = targets.mapIndexed { i, node ->
                // Callable صریح — همان الگوی RealPing.testAll (رفع ابهام Runnable/Callable)
                pool.submit(java.util.concurrent.Callable {
                    val plain = runCatching { RealPing.test(ctx, node.link) }.getOrNull()
                    var delay = plain
                    var viaFrag = false
                    if (delay == null && node.fm) {
                        // تلاش دوم با fragment واقعی — تنظیم کاربر دست‌نخورده
                        delay = runCatching { RealPing.test(ctx, node.link, true) }.getOrNull()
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
