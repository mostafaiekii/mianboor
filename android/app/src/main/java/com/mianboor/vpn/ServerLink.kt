package com.mianboor.vpn

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.SocketTimeoutException
import java.net.ConnectException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * ── لایهٔ «مسیر زندهٔ سرور» (v2.27) ──
 *
 * چرا؟ روی اینترنت ایرانسل/همراه اول بدون VPN، اتصال مستقیم HTTPS به دامنهٔ سرور
 * زیاد تایم‌اوت می‌شود یا DPI دست‌دادن TLS را ریست می‌کند؛ نتیجه‌اش همان‌هاست که
 * مدیر می‌دید: «ذخیره نشد — اتصال سرور را چک کن»، سنک ناقص، پروکسی تلگرام تازه
 * که بالا نمی‌آید و آپدیت که پیدا نمی‌شود — همه با یک VPN دیگر درست می‌شد.
 *
 * راه‌حل — همهٔ کال‌های سرورِ خودمان دو مسیر دارند:
 *
 *   ۱) مستقیم (پیش‌فرض — وقتی شبکه اجازه می‌دهد، مثل قبل)
 *
 *   ۲) پلِ محلی: یک هستهٔ Xray کوچک روی ۱۲۷.۰.۰.۱ که ClientHello را تیکه‌تیکه
 *      می‌فرستد (همان تکنیک fragment که در اتصال‌های اپ جواب می‌دهد) و دامنه را
 *      با DNS داخلیِ دردسترس‌تر resolve می‌کند — فقط ترافیک سرور خودمان از آن
 *      می‌گذرد؛ هیچ تنظیم کاربر و هیچ بخش دیگری از اپ را لمس نمی‌کند.
 *
 * تصمیم مسیر خودکار و کم‌هزینه است:
 *   - اولین شکست شبکه‌ای → مستقیم «سرد» می‌شود و تلاش بعدی از پل می‌رود
 *   - حلقهٔ پایش هر ۳۰ ثانیه مستقیم را می‌سنجد؛ هر جواب HTTP یعنی مسیر باز →
 *     مستقیم برمی‌گردد و پل بعد از ۵ دقیقه بی‌استفاده‌گی خاموش می‌شود
 *   - در حالت عادی (مستقیم سالم) نه پروسه‌ای هست نه مصرف CPU/Battery
 *
 * این لایه فقط حمل‌ونقل است: هیچ عدد، وضعیت یا متن نمایشی‌ای نمی‌سازد.
 */
object ServerLink {

    private const val BRIDGE_PORT = 19533          // پورت پل محلی — دور از پورت‌های سرویس اصلی
    private const val BOOT_TIMEOUT_MS = 7_000L     // حداکثر بالا آمدن پل
    private const val PROBE_INTERVAL_MS = 30_000L  // کادنس پایش مسیر مستقیم
    private const val DIRECT_COOLDOWN_MS = 45_000L // بعد از شکست، این مدت مستقیم امتحان نمی‌شود
    private const val BRIDGE_IDLE_MS = 5 * 60_000L // پل بی‌استفاده → خاموش
    private const val PROBE_TIMEOUT_MS = 4_000     // پایش مستقیم باید سریع قضاوت کند

    // ری‌سولورهای داخلی پل — IPهای عمومیِ دردسترس روی اپراتورهای ایران؛
    // اگر یکی جواب نداد بعدی امتحان می‌شود. هیچ اسمی جایی نمایش داده نمی‌شود.
    private val DNS_SERVERS = listOf("178.22.122.100", "185.51.200.2", "8.8.8.8", "1.1.1.1")

    @Volatile private var appCtx: Context? = null
    @Volatile private var proc: Process? = null
    @Volatile private var bridgePort: Int = BRIDGE_PORT
    @Volatile private var bridgeUpAt: Long = 0L
    @Volatile private var lastBridgeUseAt: Long = 0L
    @Volatile private var directFailedAt: Long = 0L
    @Volatile private var directOkAt: Long = 0L
    @Volatile private var probeBase: String = ""
    @Volatile private var probeThread: Thread? = null

    /** آخرین URL باز‌شده روی همین ترد — برای ثبت شکست در catchهای بی‌صدا. */
    private val tlUrl = ThreadLocal<String?>()

    // ── راه‌اندازی ────────────────────────────────────────────────────

    /** یک‌بار در شروع اپ و ورکرها؛ بدون آن پل روشن نمی‌شود و فقط مسیر مستقیم است. */
    fun init(ctx: Context) {
        if (appCtx == null) appCtx = ctx.applicationContext
    }

    // ── باز کردن اتصال ────────────────────────────────────────────────

    /**
     * اتصال HTTP به سرور خودمان روی مسیرِ درست.
     * اگر پل سالم و مستقیم «سرد» است → از پل؛ وگرنه مستقیم (رفتار قبلی).
     */
    fun open(urlStr: String, connectMs: Int = 8000, readMs: Int = 12000): HttpURLConnection {
        tlUrl.set(urlStr)
        val url = URL(urlStr)
        val conn = if (proxyPreferred()) {
            url.openConnection(Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", bridgePort)))
        } else {
            url.openConnection()
        } as HttpURLConnection
        conn.connectTimeout = connectMs
        conn.readTimeout = readMs
        return conn
    }

    // ── ثبت نتیجه‌ها ─────────────────────────────────────────────────

    /** این خطا شبکه‌ای است؟ (خطای وضعیت HTTP شبکه‌ای نیست — سرور جواب داده) */
    fun isNetworkShape(t: Throwable?): Boolean = when (t) {
        null -> false
        is SocketTimeoutException, is ConnectException, is UnknownHostException, is SSLException -> true
        is java.io.IOException -> true // ریست اتصال، قطع لوله، SSL خالص — همه خانوادهٔ شبکه
        else -> false
    }

    /**
     * ثبت شکست شبکه‌ای از catchهای بی‌صدا — URL از همان تردِ open().
     * پل را برای درخواست بعدی روشن می‌کند.
     */
    fun noteNet(t: Throwable?) {
        if (!isNetworkShape(t)) return
        tlUrl.get()?.let { noteFailure(it) }
    }

    /** شکست شبکه‌ای روی این URL — مستقیم سرد می‌شود و پل (اگر نیست) بالا می‌آید. */
    fun noteFailure(urlStr: String) {
        directFailedAt = System.currentTimeMillis()
        directOkAt = 0L
        val base = baseUrlOf(urlStr)
        if (base.isNotBlank()) probeBase = base
        ensureBridge()
    }

    /** موفقیت روی مسیر مستقیم — مستقیم دوباره گرم می‌شود. */
    fun noteDirectOk() {
        directOkAt = System.currentTimeMillis()
        directFailedAt = 0L
    }

    /** منتظر آماده‌شدن سوکس پل — تا ms میلی‌ثانیه؛ false یعنی پل بالا نیامد. */
    fun awaitBridge(ms: Long): Boolean {
        val deadline = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < deadline) {
            val p = proc
            if (p != null && p.isAlive && socksUp()) return true
            try {
                Thread.sleep(200)
            } catch (ie: InterruptedException) {
                return false
            }
        }
        return false
    }

    // ── انتخاب مسیر ──────────────────────────────────────────────────

    private fun proxyPreferred(): Boolean {
        val p = proc ?: return false
        if (!p.isAlive) return false
        return directFailedAt > 0L || directOkAt == 0L
    }

    private fun baseUrlOf(urlStr: String): String = runCatching {
        val u = URL(urlStr)
        "${u.protocol}://${u.host}${if (u.port > 0 && u.port != u.defaultPort) ":${u.port}" else ""}"
    }.getOrDefault("")

    // ── پل محلی ──────────────────────────────────────────────────────

    /** پل بالا است و سوکسش جواب می‌دهد؟ */
    private fun bridgeAlive(): Boolean {
        val p = proc ?: return false
        return p.isAlive && socksUp()
    }

    private fun socksUp(): Boolean = try {
        Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", bridgePort), 600); true }
    } catch (t: Throwable) {
        false
    }

    /**
     * پل را در صورت نیاز روشن می‌کند — بلافاصله برمی‌گردد؛ آماده‌شدنِ واقعی را
     * حلقهٔ پایش و socksUp در انتخاب مسیر تضمین می‌کنند.
     */
    private fun ensureBridge() {
        val ctx = appCtx ?: return
        synchronized(this) {
            if (bridgeAlive()) {
                lastBridgeUseAt = System.currentTimeMillis()
                return
            }
            if (proc?.isAlive == true) return // در حال بالا آمدن
            runCatching { proc?.destroy() }
            val bin = File(ctx.applicationInfo.nativeLibraryDir, "libxray.so")
            if (!bin.exists()) return
            // پورت آزاد هر بار همان موقع انتخاب می‌شود تا با هیچ سرویسی تداخل نکند
            val port = freePort() ?: return
            val conf = bridgeConfig(port)
            val confFile = File(ctx.cacheDir, "server_link_bridge.json")
            runCatching { confFile.writeText(conf) }.getOrElse { return }
            val p = runCatching {
                ProcessBuilder(bin.absolutePath, "run", "-c", confFile.absolutePath)
                    .redirectErrorStream(true)
                    .start()
            }.getOrElse { return }
            proc = p
            bridgePort = port
            bridgeUpAt = System.currentTimeMillis()
            lastBridgeUseAt = bridgeUpAt
            // خالی‌کردن خروجی تا لوله پر نشود (همان الگوی RealPing)
            Thread {
                runCatching { p.inputStream.bufferedReader().readText() }
            }.apply { isDaemon = true }.start()
            startProbeLoop()
        }
    }

    /** پیکربندی پل: سوکس محلی → freedom با DNS داخلی → پشت آن fragment واقعی. */
    private fun bridgeConfig(port: Int): String {
        val dns = org.json.JSONArray(DNS_SERVERS)
        return org.json.JSONObject()
            .put("log", org.json.JSONObject().put("loglevel", "warning"))
            .put(
                "dns",
                org.json.JSONObject()
                    .put("servers", dns)
                    .put("queryStrategy", "UseIPv4"),
            )
            .put(
                "inbounds",
                org.json.JSONArray()
                    .put(
                        org.json.JSONObject()
                            .put("tag", "socks-in")
                            .put("listen", "127.0.0.1")
                            .put("port", port)
                            .put("protocol", "socks")
                            .put("settings", org.json.JSONObject().put("auth", "noauth").put("udp", false))
                            .put(
                                "sniffing",
                                org.json.JSONObject().put("enabled", true)
                                    .put("destOverride", org.json.JSONArray(listOf("http", "tls"))),
                            ),
                    ),
            )
            .put(
                "outbounds",
                org.json.JSONArray()
                    // خروجی اصلی: مستقیم، ولی dial از دل fragment — همان الگوی واقعی fragment اپ
                    .put(
                        org.json.JSONObject()
                            .put("tag", "out")
                            .put("protocol", "freedom")
                            .put("settings", org.json.JSONObject().put("domainStrategy", "UseIPv4"))
                            .put(
                                "streamSettings",
                                org.json.JSONObject().put(
                                    "sockopt",
                                    org.json.JSONObject().put("dialerProxy", "frag").put("tcpNoDelay", true),
                                ),
                            ),
                    )
                    .put(
                        org.json.JSONObject()
                            .put("tag", "frag")
                            .put("protocol", "freedom")
                            .put(
                                "settings",
                                org.json.JSONObject()
                                    .put("domainStrategy", "AsIs")
                                    .put(
                                        "fragment",
                                        org.json.JSONObject()
                                            .put("packets", "tlshello")
                                            .put("length", "100-200")
                                            .put("interval", "10-20"),
                                    ),
                            ),
                    )
                    .put(
                        org.json.JSONObject()
                            .put("tag", "block")
                            .put("protocol", "blackhole")
                            .put("settings", org.json.JSONObject()),
                    ),
            )
            .put(
                "routing",
                org.json.JSONObject()
                    .put("domainStrategy", "AsIs")
                    .put(
                        "rules",
                        org.json.JSONArray()
                            .put(
                                org.json.JSONObject()
                                    .put("type", "field")
                                    .put("outboundTag", "out")
                                    .put("network", "tcp,udp"),
                            ),
                    ),
            )
            .toString()
    }

    // ── حلقهٔ پایش مسیر مستقیم ───────────────────────────────────────

    private fun startProbeLoop() {
        if (probeThread?.isAlive == true) return
        val t = Thread {
            while (true) {
                val now = System.currentTimeMillis()
                val p = proc
                // پل مرده یا بی‌استفاده؟
                if (p == null || !p.isAlive) {
                    // اگر شکست اخیر داریم دوباره بالا بیاور، وگرنه حلقه تمام
                    if (System.currentTimeMillis() - directFailedAt < DIRECT_COOLDOWN_MS * 4) {
                        runCatching { p?.destroy() }
                        proc = null
                        ensureBridge()
                        if (proc == null) break
                    } else {
                        runCatching { p?.destroy() }
                        proc = null
                        break
                    }
                }
                if (now - lastBridgeUseAt > BRIDGE_IDLE_MS && directHealthy()) {
                    // مستقیم سالم + پل بی‌استفاده → خاموشی پل (بازگشت به رفتار عادی)
                    runCatching { proc?.destroy() }
                    proc = null
                    break
                }
                if (directHealthy()) {
                    // مستقیم برگشته — از این به بعد انتخاب مسیر مستقیم است؛
                    // پل تا سقف بی‌استفاده‌گی روشن می‌ماند تا اگر دوباره شکست خورد،
                    // تلاش بعدی بی‌درنگ از پل برود
                    directOkAt = System.currentTimeMillis()
                    directFailedAt = 0L
                }
                try {
                    Thread.sleep(PROBE_INTERVAL_MS)
                } catch (ie: InterruptedException) {
                    break
                }
            }
        }
        t.isDaemon = true
        probeThread = t
        t.start()
    }

    /** آیا مستقیم الان به سرور جواب می‌دهد؟ هر جواب HTTP (حتی 4xx/5xx) یعنی مسیر باز است. */
    private fun directHealthy(): Boolean {
        val base = probeBase
        if (!base.startsWith("http")) return false
        return try {
            val conn = URL("$base/api/health").openConnection() as HttpURLConnection
            conn.connectTimeout = PROBE_TIMEOUT_MS
            conn.readTimeout = PROBE_TIMEOUT_MS
            conn.requestMethod = "GET"
            try {
                conn.responseCode > 0
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            false
        }
    }

    /** یک پورت سوکس آزاد روی لوپ‌بک — همان الگوی RealPing. */
    private fun freePort(): Int? = runCatching {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
    }.getOrNull()
}
