package com.mianboor.vpn

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * ── پینگِ واقعی (v2.9.6) — همان «Real Delay» ویتوری/v2rayNG ──
 *
 * تفاوت با ServerTester (TCP):
 *   ServerTester  → فقط می‌گوید پورت سرور باز است (TCP handshake) — سرور ممکن است
 *                   روشن باشد ولی تونل اصلاً کار نکند (فیلتر DPI، هندشیک شکسته…)
 *   RealPing      → برای هر کانفیگ یک هستهٔ Xray موقت روی پورت سوکسِ آزاد بالا
 *                   می‌آید، یک درخواست HTTPS واقعی از «داخل تونل» به
 *                   generate_204 می‌فرستد و زمان پاسخ = تاخیر واقعی.
 *                   اگر کانفیگ واقعاً اینترنت رد نکند → null (مرده).
 *
 * نکتهٔ مهم (درس v2.9.5): کانفیگ هستهٔ موقت باید از همان سازندهٔ کانفیگ سرویس
 * اصلی (buildConfigJson) ساخته شود — با ماژول DNS و sniffing — وگرنه روی
 * اندروید resolve شدنِ دامنهٔ خود سرور شکست می‌خورد و کانفیگی که در ویتوری
 * جواب می‌دهد، اینجا بی‌دلیل «مرده» اعلام می‌شود.
 *
 * کاملاً مستقل است: هیچ وابستگی به سرویس VPN/ServerTester ندارد.
 * با اتصال فعال هم تداخل ندارد (پورت تصادفی + هستهٔ جدا).
 */
object RealPing {

    // آدرس‌های تست — به‌ترتیب امتحان می‌شوند:
    //  ۱) cp.cloudflare (بررسی captive-portal کلادفلر؛ در ایران فیلتر/پویسنی نمی‌شود)
    //  ۲) همان با HTTP ساده — بدون دست‌دادن TLS، سریع‌ترین سنجهٔ عبور ترافیک
    //  ۳) گالری گوگل (فال‌بک نهایی؛ همان پیش‌فرض ویتوری)
    private val TEST_URLS = listOf(
        "https://cp.cloudflare.com/generate_204",
        "http://cp.cloudflare.com/generate_204",
        "https://www.gstatic.com/generate_204",
    )

    private const val BOOT_TIMEOUT_MS = 6000L    // حداکثر بوت هستهٔ موقت
    private const val HTTP_TIMEOUT_MS = 12000    // حداکثر انتظار برای پاسخ واقعی
    private const val MAX_PARALLEL = 3           // همزمان حداکثر ۳ هستهٔ موقت — گوشی نفس بکشد

    /**
     * یک لینک کانفیگ → تاخیر واقعی (ms) یا null اگر تونل واقعاً کار نکرد.
     * v2.9.8: useFragment — فقط بخش «اینترنت رایگان» از آن استفاده می‌کند
     * (تلاش دوبارهٔ لینک‌های ماسک‌دار با fragment واقعی، بدون دست‌زدن به
     * تنظیم کاربر). null = همان تنظیم fragment کاربر — رفتار قبلی.
     * v2.9.9: timeoutMs — سقف انتظار پاسخ واقعی؛ تونل‌های وایرگارد مرده
     * زودتر قضاوت می‌شوند (پیش‌فرض بدون تغییر برای بقیهٔ مسیرها).
     */
    fun test(ctx: Context, link: String, useFragment: Boolean? = null, timeoutMs: Int = HTTP_TIMEOUT_MS): Long? {
        val parsed = runCatching { XrayConfigBuilder.parseLink(link, "realping", "—") }.getOrNull()
            ?: return null
        // v2.33.0 — پروتکل‌های sing-box (Hysteria2/TUIC/AnyTLS/Naive/Snell/SSH/
        // ShadowTLS/SOCKS/HTTP) با هستهٔ sing-box سنجیده می‌شوند، نه xray
        val useSingBox = SingBox.isSingBoxProtocol(parsed.protocol)
        val bin = if (useSingBox) {
            File(ctx.applicationInfo.nativeLibraryDir, "libsingbox.so")
        } else {
            File(ctx.applicationInfo.nativeLibraryDir, "libxray.so")
        }
        if (!bin.exists()) return null
        val port = freePort() ?: return null
        val confFile = File(ctx.cacheDir, "realping_$port.json")
        var proc: Process? = null
        try {
            val confJson = if (useSingBox) {
                // sing-box: کانفیگ کامل با سوکس لوکال از سازندهٔ خودش — بدون
                // تنظیمات جانبی (fragment/mux مال xray‌اند و معنا ندارند)
                runCatching { SingBox.buildConfig(parsed.rawLink, port) }.getOrNull() ?: return null
            } else {
                // همان سازندهٔ کانفیگ سرویس اصلی — با ماژول DNS؛ فقط ساده و بدون تنظیمات جانبی
                runCatching {
                    XrayConfigBuilder.buildConfigJson(
                        parsed,
                        blockQuic = false,
                        stealth = "normal",
                        fragment = useFragment ?: AppPrefs.fragment(ctx), // v2.9.8: override برای بخش رایگان
                        dnsMode = "auto",
                        tgSocks = null,
                        tgOnly = false,
                        mux = false,
                        guardian = emptySet(),
                        blockIr = false,
                        socksPort = port,
                        listenAll = false,
                        withHttpInbound = false,
                        minimal = false,
                    )
                }.getOrNull() ?: return null
            }
            confFile.writeText(confJson)
            proc = ProcessBuilder(bin.absolutePath, "run", "-c", confFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            // خالی‌کردن خروجی تا لولهٔ پر نشود و هسته قفل نکند
            val p = proc
            Thread { runCatching { p.inputStream.bufferedReader().readText() } }
                .apply { isDaemon = true; start() }
            if (!waitSocksUp(port, BOOT_TIMEOUT_MS)) return null
            return probeThroughSocks(port, timeoutMs)
        } catch (t: Throwable) {
            return null
        } finally {
            runCatching { proc?.destroy() }
            runCatching { confFile.delete() }
        }
    }

    /**
     * v2.34 — پینگِ فوری TCP: دست‌دادن واقعی TCP به host:port خودِ کانفیگ.
     * عدد در کمتر از ~۲ ثانیه آماده می‌شود — برای نمایش «همان لحظه» زیر هر
     * پروتکل، قبل از هر تست تونلی. این پینگ فقط باز بودن پورت سرور را می‌سنجد
     * (تونل را تأیید نمی‌کند)؛ تأیید نهایی همان RealPing.test است که عدد سبزِ
     * تونل واقعی را می‌دهد. دو تلاش — بهترین عدد.
     * لینک‌های موتوردار (psiphon:// …) host واقعی ندارند → null.
     */
    fun tcpPing(link: String, timeoutMs: Int = 1400, tries: Int = 2): Long? {
        val parsed = runCatching { XrayConfigBuilder.parseLink(link, "tcping", "—") }.getOrNull()
            ?: return null
        val host = parsed.host
        val port = parsed.port
        if (host.isBlank() || port <= 0) return null
        var best: Long? = null
        repeat(tries) {
            val ms = runCatching {
                val t0 = System.currentTimeMillis()
                Socket().use { s -> s.connect(InetSocketAddress(host, port), timeoutMs) }
                System.currentTimeMillis() - t0
            }.getOrNull()
            if (ms != null && (best == null || ms < (best ?: Long.MAX_VALUE))) best = ms
        }
        return best
    }

    /**
     * چند کانفیگ را موازی (حداکثر ۳ هستهٔ همزمان) واقعاً می‌سنجد.
     * خروجی هم‌تراز ورودی است — null یعنی آن کانفیگ تونل واقعی نداشت.
     */
    fun testAll(ctx: Context, links: List<String>, parallel: Int = MAX_PARALLEL): List<Long?> {
        if (links.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(parallel.coerceIn(1, MAX_PARALLEL))
        val results = arrayOfNulls<Long>(links.size)
        try {
            val futures = links.mapIndexed { i, l ->
                pool.submit(Callable { i to runCatching { test(ctx, l) }.getOrNull() })
            }
            futures.forEach { f ->
                try {
                    val (i, ms) = f.get(45, TimeUnit.SECONDS)
                    results[i] = ms
                } catch (t: Throwable) {
                    // همان اندیس null می‌ماند = مرده
                }
            }
        } finally {
            pool.shutdownNow()
        }
        return results.toList()
    }

    /**
     * یک درخواست واقعی از داخل تونلِ سوکسی که همین حالا روی این پورت بالاست.
     * توسط خود سرویس هم استفاده می‌شود تا «وصل‌شدن» را واقعاً تأیید کند —
     * عدد پینگ بدون عبور ترافیک بی‌معناست (همان قرارداد ویتوری).
     */
    fun probeThroughSocks(port: Int, timeoutMs: Int = HTTP_TIMEOUT_MS): Long? {
        for (u in TEST_URLS) {
            httpThroughSocks(port, u, timeoutMs)?.let { return it }
        }
        return null
    }

    /**
     * v2.16.0 — قرارداد «هندشیک ≠ وصل» برای موتورهای مستقل.
     *
     * موتورها (Aether/Psiphon/Tor) سوکس لوکال را خیلی زود bind می‌کنند، اما
     * تونل واقعی ممکن است ۳۰ تا ۶۰ ثانیه بعد (اسکن + ثبت‌نام هویت + دست‌دادن)
     * بیاید. یک probe تک‌باری همان‌کاری را می‌کند که نسخه‌های قبلی می‌کرد:
     * موتور را قبل از رسیدن تونل «مرده» اعلام می‌کند. این حلقه تا ددلاینِ
     * پله، هر ۱.۲ ثانیه یک درخواست واقعی می‌زند؛ اولین پاسخ زنده = برنده.
     */
    fun waitRealTraffic(port: Int, deadlineMs: Long, tickTimeoutMs: Int = 6_000): Long? {
        val dead = System.currentTimeMillis() + deadlineMs
        val urls = listOf(
            "https://cp.cloudflare.com/generate_204",
            "http://cp.cloudflare.com/generate_204",
        )
        while (System.currentTimeMillis() < dead) {
            for (u in urls) {
                httpThroughSocks(port, u, tickTimeoutMs)?.let { return it }
            }
            Thread.sleep(1_200)
        }
        return null
    }

    /**
     * v2.28 — کد کشور خروجی واقعی تونل (از دل سوکسِ همین هسته).
     * «IR» یعنی ترافیک به‌جای خروج خارجی، مستقیم از ایران رد شده — همان
     * گزارشِ «وصل شدم ولی آی‌پی ایران است». خودِ پروب اگر شکست بخورد (شبکهٔ
     * کند) null برمی‌گرداند — قضاوت فقط با جوابِ قطعیِ مثبت گرفته می‌شود.
     * v2.32 — چند-سرویسه شد («چک از چند طریق»): ip-api سقف درخواست دارد و
     * روی خروج مشترک زود 429 می‌دهد؛ ipwho.is و cloudflare-trace پشتیبانند تا
     * قضاوتِ خروجی هرگز به‌خاطر ری‌لیمیت یک سرویس، null نشود.
     */
    fun exitCodeThroughSocks(port: Int, timeoutMs: Int): String? = exitInfoThroughSocks(port, timeoutMs)?.second

    /**
     * v2.32 — (IP، کد کشور) خروجی واقعی تونل از دل سوکس — سه سرویس پشت‌سرهم:
     *   ۱) ip-api.com  (HTTP — سریع، countryCode در همان پاسخ)
     *   ۲) ipwho.is    (HTTPS — country_code)
     *   ۳) cloudflare trace (loc=XX — تقریباً همیشه در دسترس)
     */
    fun exitInfoThroughSocks(port: Int, timeoutMs: Int): Pair<String, String>? {
        getThroughSocks(port, "http://ip-api.com/json/?fields=status,countryCode,query", timeoutMs)?.let { body ->
            val j = runCatching { JSONObject(body) }.getOrNull()
            if (j != null && j.optString("status") == "success") {
                val ip = j.optString("query").trim()
                val cc = j.optString("countryCode").trim().uppercase()
                if (ip.isNotBlank() && cc.isNotBlank()) return ip to cc
            }
        }
        getThroughSocks(port, "https://ipwho.is/", timeoutMs)?.let { body ->
            val j = runCatching { JSONObject(body) }.getOrNull()
            if (j != null && j.optBoolean("success", true)) {
                val ip = j.optString("ip").trim()
                val cc = j.optString("country_code").trim().uppercase()
                if (ip.isNotBlank() && cc.isNotBlank()) return ip to cc
            }
        }
        getThroughSocks(port, "https://www.cloudflare.com/cdn-cgi/trace", timeoutMs)?.let { body ->
            val ip = Regex("(?m)^ip=(.+)$").find(body)?.groupValues?.get(1)?.trim()
            val loc = Regex("(?m)^loc=(..)$").find(body)?.groupValues?.get(1)
            if (!ip.isNullOrBlank() && loc != null && loc.length == 2) return ip to loc.uppercase()
        }
        return null
    }

    /** بدنهٔ پاسخ یک GET از داخل تونل سوکس → String یا null. */
    private fun getThroughSocks(port: Int, urlStr: String, timeoutMs: Int): String? = runCatching {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        val conn = URL(urlStr).openConnection(proxy) as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", "Mianboor-ExitCheck")
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText().take(4000) }
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }.getOrNull()

    private fun waitSocksUp(port: Int, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (socksUp(port)) return true
            Thread.sleep(120)
        }
        return false
    }

    private fun socksUp(port: Int): Boolean = try {
        Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", port), 500); true }
    } catch (t: Throwable) {
        false
    }

    /** درخواست HTTPS واقعی از داخل تونل سوکس → ms یا null. */
    private fun httpThroughSocks(port: Int, urlStr: String, timeoutMs: Int): Long? = runCatching {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        val conn = URL(urlStr).openConnection(proxy) as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", "Mianboor-RealPing")
        val t0 = System.currentTimeMillis()
        try {
            val code = conn.responseCode
            if (code in 200..399) System.currentTimeMillis() - t0 else null
        } finally {
            runCatching { conn.inputStream?.close() }
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }.getOrNull()

    private fun freePort(): Int? = runCatching {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
    }.getOrNull()
}
