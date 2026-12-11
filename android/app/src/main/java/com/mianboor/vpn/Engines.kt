package com.mianboor.vpn

import android.content.Context
import android.util.Log
import ca.psiphon.PsiphonTunnel
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject

/**
 * ── موتورهای واقعی بخش اینترنت رایگان (v2.16.0 — بازسازی بر اساس معماری مرجع) ──
 *
 * معماری همان قرارداد همیشگی است: «یک مالک TUN، چند مسیر حمل». هر موتور فقط
 * یک سوکس۵ لوکال روی loopback بالا می‌آورد؛ بقیهٔ مسیر اپ (TUN + hev +
 * شمارنده‌ها) بدون تغییر به همان سوکس پل می‌زند.
 *
 *   Aether  → libaether.so — موتور واقعی مرجع: MASQUE روی HTTP/3 و HTTP/2
 *             (با فرگمنت ClientHello)، وایرگارد، گول (وایرگارد در وایرگارد)
 *             و تور (arti جاسازی‌شده با پل‌های داخلی و PT خارجی).
 *             هویت در filesDir/aether/<پله> ماندگار است — ثبت‌نام فقط یک بار
 *             انجام می‌شود و اتصال‌های بعدی با lastconn سریع برمی‌گردند.
 *             سوکس: ۱۸۳۰.
 *
 *   Tor     → libtor.so + libobfs4proxy.so (هر دو «فایل اجرایی» هستند؛
 *             useLegacyPackaging باید روشن باشد). برج‌ها: Meek (CDN77) →
 *             Snowflake (لبه‌های تازهٔ CDN77/datapacket) → obfs4. سوکس: ۱۸۲۸.
 *
 *   Psiphon → psiphon.aar رسمی (psiphon-tunnel-core) در حالت پروکسی؛ لیست
 *             سرورها داخل اپ است (assets/server_entries.txt). سوکس: ۱۸۲۷.
 *
 *   Foxy    → sidecar اجرایی anytls (libanytls.so) — نودها به‌شکل anytls://
 *             از استخر می‌آیند. سوکس: ۱۸۲۶.
 *
 * قرارداد همهٔ موتورها یکی است: start(ctx, budgetMs) → پورت سوکس لوکال (اگر
 * listener بال آمد) یا null. «listener بالا» ≠ «وصل» — تأیید واقعی ترافیک
 * (RealPing.waitRealTraffic) بر عهدهٔ نردبان سرویس است، نه موتور.
 *
 * درس v2.16.0: stdin همهٔ فرایندهای اجرایی از /dev/null ریدایرکت می‌شود —
 * اگر موتوری در مسیر راه‌اندازی از ورودی استاندارد سؤالی بپرسد، بدون این
 * ریدایرکت برای همیشه روی همان خواندن قفل می‌شود و «کانکتینگ بی‌پایان» می‌سازد.
 */
object FreeEngine {

    const val TOR_SOCKS_PORT = 1828
    const val PSIPHON_SOCKS_PORT = 1827
    const val ANYTLS_SOCKS_PORT = 1826
    const val AETHER_SOCKS_PORT = 1830

    /** نشست موتوردار فعلی زنده است؟ — برای حلقهٔ پایش سرویس. */
    fun anyAlive(): Boolean =
        TorEngine.isRunning || PsiphonEngine.isRunning || AnyTlsEngine.isRunning || AetherEngine.isRunning

    fun stopAll() {
        TorEngine.stop()
        PsiphonEngine.stop()
        AnyTlsEngine.stop()
        AetherEngine.stop()
    }
}

/**
 * ریدایرکت ورودی استاندارد فرایند از /dev/null.
 * موتورهایی که در مسیر راه‌اندازی سؤال می‌پرسند (انتخاب بین چند گزینه) با
 * EOF بلافاصله به انتخاب پیش‌فرض می‌روند؛ با pipe بازِ بدون داده برای همیشه
 * قفل می‌کنند — همان باگ «فقط می‌چرخد».
 */
private fun nullStdin() = ProcessBuilder.Redirect.from(File("/dev/null"))

// ── موتور واقعی Aether — یک هسته، چند مسیر حمل (v2.16.0) ────────────

/**
 * هر Mode یک «پله» از نردبان واقعی است — دقیقاً همان‌طور که مرجع روی شبکه‌های
 * متخاصم بالا می‌آید: اول MASQUE روی H3 با استتار، بعد استتار سنگین‌تر، بعد
 * H2+فرگمنت (راه نجات وقتی UDP کامل بسته است)، بعد وایرگارد، بعد گول، و در
 * آخر تورِ داخل همان هسته با پل‌های داخلی.
 */
object AetherEngine {

    private const val TAG = "AetherEngine"

    enum class Mode(val key: String, val flags: List<String>, val budgetMs: Long) {
        MASQUE_H3_FIREWALL(
            "masque-h3-fw",
            listOf("--masque", "-4", "--scan", "turbo", "--noize", "firewall", "--quick-reconnect"),
            75_000,
        ),
        MASQUE_H3_AGGRESSIVE(
            "masque-h3-ag",
            listOf("--masque", "-4", "--scan", "turbo", "--noize", "aggressive", "--quick-reconnect"),
            75_000,
        ),
        MASQUE_H3_GFW(
            "masque-h3-gfw",
            listOf("--masque", "-4", "--scan", "turbo", "--noize", "gfw", "--quick-reconnect"),
            75_000,
        ),
        MASQUE_H2_FIREWALL(
            "masque-h2-fw",
            listOf("--h2", "--fragment", "-4", "--scan", "turbo", "--noize", "firewall"),
            75_000,
        ),
        MASQUE_H2_GFW(
            "masque-h2-gfw",
            listOf("--h2", "--fragment", "-4", "--scan", "turbo", "--noize", "gfw"),
            75_000,
        ),
        WG(
            "wg",
            listOf("--protocol", "wg", "-4", "--scan", "turbo", "--noize", "firewall", "--quick-reconnect"),
            75_000,
        ),
        GOOL(
            "gool",
            listOf("--gool", "-4", "--scan", "turbo", "--quick-reconnect"),
            90_000,
        ),
        TOR(
            "tor",
            listOf("--tor-only"),
            120_000,
        ),
    }

    private var proc: Process? = null

    /**
     * پله را بالا می‌آورد و پورت سوکس لوکال را برمی‌گرداند (اگر listener
     * bind شد) یا null. تأیید ترافیک واقعی با RealPing.waitRealTraffic در
     * نردبان سرویس انجام می‌شود — اینجا فقط «listener بالا آمد» جواب است.
     */
    fun start(ctx: Context, mode: Mode, timeoutMs: Long = mode.budgetMs): Int? {
        stop()
        val bin = File(ctx.applicationInfo.nativeLibraryDir, "libaether.so")
        if (!bin.exists()) {
            Log.e(TAG, "libaether.so missing")
            return null
        }
        // هویت + lastconn در همین دایرکتوری ماندگار می‌شوند: ثبت‌نام هویت فقط
        // یک بار انجام می‌شود و اتصال بعدی روی همین شبکه با quick-reconnect
        // در چند ثانیه برمی‌گردد.
        val dir = File(ctx.filesDir, "aether/${mode.key}").apply { mkdirs() }
        val p: Process = try {
            val args = mutableListOf(
                bin.absolutePath,
                "--bind", "127.0.0.1:${FreeEngine.AETHER_SOCKS_PORT}",
            )
            // تورِ داخل همان هسته: پل‌های داخلی مرجع (obfs4/snowflake/webtunnel
            // تازه) + PT خارجی — arti پلاگین‌های حمل را از این دایرکتوری
            // پیدا می‌کند؛ obfs4proxy همان libobfs4proxy.so است که با نام
            // استانداردش کپی شده تا discovery آن را ببیند.
            if (mode == Mode.TOR) {
                val pt = File(dir, "pt").apply { mkdirs() }
                val src = File(ctx.applicationInfo.nativeLibraryDir, "libobfs4proxy.so")
                if (src.exists()) {
                    val obfs = File(pt, "obfs4proxy")
                    runCatching {
                        if (!obfs.exists() || obfs.length() != src.length()) src.copyTo(obfs, overwrite = true)
                        obfs.setExecutable(true)
                    }
                }
            }
            args.addAll(mode.flags)
            val b = ProcessBuilder(args)
                .redirectErrorStream(true)
                .redirectInput(nullStdin())
            b.directory(dir)
            b.environment()["HOME"] = dir.absolutePath
            if (mode == Mode.TOR) {
                b.environment()["AETHER_TOR_DIR"] = File(dir, "state").apply { mkdirs() }.absolutePath
                b.environment()["AETHER_TOR_PT_DIR"] = File(dir, "pt").absolutePath
            }
            b.start()
        } catch (t: Throwable) {
            Log.e(TAG, "aether exec failed: ${t.message}")
            return null
        }
        proc = p
        Thread {
            runCatching { p.inputStream.bufferedReader().forEachLine { } }
        }.apply { isDaemon = true }.start()
        // بودجهٔ listener: سهم کامل پله نیست — bind سوکس معمولاً زیر یک ثانیه
        // است؛ ۲۰ ثانیه فرصتِ سخاوتمندانه‌ای برای همین کار است.
        if (waitSocks(FreeEngine.AETHER_SOCKS_PORT, (timeoutMs / 3).coerceIn(15_000, 20_000))) {
            return FreeEngine.AETHER_SOCKS_PORT
        }
        Log.e(TAG, "aether ${mode.key} listener never came up")
        stop()
        return null
    }

    fun stop() {
        runCatching { proc?.destroy() }
        proc = null
    }

    val isRunning: Boolean
        get() = proc?.isAlive == true

    private fun waitSocks(port: Int, waitMs: Long): Boolean {
        val dead = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < dead) {
            if (proc?.isAlive != true) return false
            try {
                Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", port), 500) }
                return true
            } catch (_: Throwable) {
            }
            Thread.sleep(300)
        }
        return false
    }
}

// ── موتور واقعی Tor ─────────────────────────────────────────────────

object TorEngine {

    private const val TAG = "TorEngine"
    private var proc: Process? = null
    private var started = false

    /**
     * برج‌ها — لبه‌های تازه (منبع: فهرست پل مرجع): اول Meek روی CDN77،
     * بعد Snowflake با لبه‌های تازهٔ CDN77/datapacket، بعد obfs4 با
     * اثرانگشت‌های تازه. مستقیم بی‌پل در ایران جواب نمی‌دهد؛ دنبال نمی‌شود.
     */
    enum class Rung(val mode: String, val bridges: List<String>) {
        MEEK("meek", listOf(
            "meek_lite 192.0.2.20:80 url=https://1603026938.rsc.cdn77.org front=www.phpmyadmin.net utls=HelloRandomizedALPN",
        )),
        SNOWFLAKE("snowflake", listOf(
            "snowflake 192.0.2.3:80 2B280B23E1107BB62ABFC40DDCC8824814F80A72 fingerprint=2B280B23E1107BB62ABFC40DDCC8824814F80A72 " +
                "url=https://1098762253.rsc.cdn77.org/ fronts=app.datapacket.com,www.datapacket.com " +
                "ice=stun:stun.epygi.com:3478,stun:stun.uls.co.za:3478,stun:stun.voipgate.com:3478," +
                "stun:stun.mixvoip.com:3478,stun:stun.nextcloud.com:443,stun:stun.sipgate.net:3478," +
                "stun:stun.sonetel.com:3478,stun:stun.voipia.net:3478 utls-imitate=hellorandomizedalpn",
            "snowflake 192.0.2.4:80 8838024498816A039FCBBAB14E6F40A0843051FA fingerprint=8838024498816A039FCBBAB14E6F40A0843051FA " +
                "url=https://1098762253.rsc.cdn77.org/ fronts=app.datapacket.com,www.datapacket.com " +
                "ice=stun:stun.epygi.com:3478,stun:stun.uls.co.za:3478,stun:stun.voipgate.com:3478," +
                "stun:stun.mixvoip.com:3478,stun:stun.nextcloud.com:443,stun:stun.sipgate.net:3478," +
                "stun:stun.sonetel.com:3478,stun:stun.voipia.net:3478 utls-imitate=hellorandomizedalpn",
        )),
        OBFS4("obfs4", listOf(
            "obfs4 209.148.46.65:443 74FAD13168806246602538555B5521A0383A1875 cert=ssH+9rP8dG2NLDN2XuFw63hIO/9MNNinLmxQDpVa+7kTOa9/m+tGWT1SmSYpQ9uTBGa6Hw iat-mode=0",
            "obfs4 45.145.95.6:27015 C5B7CD6946FF10C5B3E89691A7D3F2C122D2117C cert=TD7PbUO0/0k6xYHMPW3vJxICfkMZNdkRrb63Zhl5j9dW3iRGiCx0A7mPhe5T2EDzQ35+Zw iat-mode=0",
            "obfs4 51.222.13.177:80 5EDAC3B810E12B01F6FD8050D2FD3E277B289A08 cert=2uplIpLQ0q9+0qMFrK5pkaYRDOe460LL9WHBvatgkuRr/SL31wBOEupaMMJ6koRE6Ld0ew iat-mode=0",
            "obfs4 212.83.43.74:443 39562501228A4D5E27FCA4C0C81A01EE23AE3EE4 cert=PBwr+S8JTVZo6MPdHnkTwXJPILWADLqfMGoVvhZClMq/Urndyd42BwX9YFJHZnBB3H0XCw iat-mode=1",
        )),
    }

    fun start(ctx: Context, timeoutMs: Long = 90_000): Int? {
        stop()
        val native = ctx.applicationInfo.nativeLibraryDir
        val torBin = File(native, "libtor.so")
        val ptBin = File(native, "libobfs4proxy.so")
        if (!torBin.exists()) {
            Log.e(TAG, "libtor.so missing")
            return null
        }
        val dataDir = File(ctx.filesDir, "tor").apply { mkdirs() }
        val dead = System.currentTimeMillis() + timeoutMs
        started = true
        for (rung in Rung.values()) {
            if (!started || System.currentTimeMillis() > dead) break
            val rc = tryTorRung(ctx, torBin, ptBin, dataDir, rung, dead - System.currentTimeMillis())
            if (rc != null) return rc
        }
        stop()
        return null
    }

    /**
     * v2.16.0 — فقط یک برج را با بودجهٔ مشخص بالا می‌آورد. نردبان سرویس هر برج
     * را جداگانه صدا می‌زند تا «هندشیک ≠ وصل» برای هر برج مستقل اجرا شود، نه
     * اینکه همهٔ برج‌ها پشت هم بدون تأیید ترافیک چرخیده باشند.
     */
    fun startRung(ctx: Context, rung: Rung, budgetMs: Long): Int? {
        val native = ctx.applicationInfo.nativeLibraryDir
        val torBin = File(native, "libtor.so")
        val ptBin = File(native, "libobfs4proxy.so")
        if (!torBin.exists()) return null
        val dataDir = File(ctx.filesDir, "tor").apply { mkdirs() }
        started = true
        return tryTorRung(ctx, torBin, ptBin, dataDir, rung, budgetMs)
    }

    private fun tryTorRung(ctx: Context, torBin: File, ptBin: File, dataDir: File, rung: Rung, budget: Long): Int? {
        val rungDir = File(dataDir, rung.mode).apply { mkdirs() }
        val torrc = File(rungDir, "torrc")
        val ptPath = ptBin.absolutePath
        torrc.writeText(buildString {
            appendLine("SocksPort 127.0.0.1:${FreeEngine.TOR_SOCKS_PORT}")
            appendLine("DataDirectory ${rungDir.absolutePath}")
            appendLine("ClientOnly 1")
            appendLine("SocksPolicy accept 127.0.0.0/8")
            appendLine("SocksPolicy reject *")
            appendLine("Log info stdout")
            appendLine("SafeLogging 0")
            appendLine("AvoidDiskWrites 1")
            appendLine("NumEntryGuards 1")
            appendLine("LearnCircuitBuildTimeout 0")
            appendLine(
                "CircuitBuildTimeout " + when (rung) {
                    Rung.MEEK, Rung.SNOWFLAKE -> 120
                    else -> 60
                }
            )
            appendLine("KeepalivePeriod 30")
            appendLine("ClientUseIPv4 1")
            if (rung.bridges.isNotEmpty()) {
                appendLine("UseBridges 1")
                appendLine("ClientTransportPlugin meek_lite,snowflake,obfs4 exec $ptPath")
                rung.bridges.forEach { appendLine("Bridge $it") }
            }
        })
        val p: Process = try {
            val b = ProcessBuilder(torBin.absolutePath, "-f", torrc.absolutePath)
                .redirectErrorStream(true)
                .redirectInput(nullStdin())
            b.directory(rungDir)
            b.environment()["HOME"] = rungDir.absolutePath
            b.start()
        } catch (t: Throwable) {
            Log.e(TAG, "tor exec failed: ${t.message}")
            return null
        }
        proc = p
        Thread {
            runCatching { p.inputStream.bufferedReader().forEachLine { } }
        }.apply { isDaemon = true }.start()
        if (waitSocks(FreeEngine.TOR_SOCKS_PORT, budget.coerceAtLeast(15_000))) {
            return FreeEngine.TOR_SOCKS_PORT
        }
        runCatching { p.destroy() }
        return null
    }

    fun stop() {
        started = false
        runCatching { proc?.destroy() }
        proc = null
    }

    val isRunning: Boolean
        get() = proc?.isAlive == true

    private fun waitSocks(port: Int, waitMs: Long): Boolean {
        val dead = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < dead) {
            if (proc?.isAlive != true) return false
            try {
                Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", port), 500) }
                return true
            } catch (_: Throwable) {
            }
            Thread.sleep(400)
        }
        return false
    }
}

// ── موتور واقعی Psiphon (psiphon.aar — حالت پروکسی) ─────────────────

object PsiphonEngine {

    private const val TAG = "PsiphonEngine"

    private val tunnelRef = AtomicReference<PsiphonTunnel?>(null)

    /** ورودی‌های سرور از assets — فهرست واقعی صرافی سایفون داخل اپ. */
    private fun serverEntries(ctx: Context): String = runCatching {
        ctx.assets.open("server_entries.txt").bufferedReader().readText().trim()
    }.getOrDefault("")

    fun start(ctx: Context, timeoutMs: Long = 120_000): Int? {
        stop()
        val dir = File(ctx.filesDir, "psiphon").apply { mkdirs() }
        val config = JSONObject().apply {
            put("PropagationChannelId", "FFFFFFFFFFFFFFFF")
            put("SponsorId", "1111111111111111")
            put("EgressRegion", "")
            put("EstablishTunnelTimeoutSeconds", (timeoutMs / 1000).toInt())
            put("DataDirectory", dir.absolutePath)
            put("ClientVersion", "1")
            put("TunnelProtocol", "")
            put("RemoteServerListURL", "")
            put("LocalSocksProxyPort", FreeEngine.PSIPHON_SOCKS_PORT)
            put(
                "RemoteServerListSignaturePublicKey",
                "MIICIDANBgkqhkiG9w0BAQEFAAOCAg0AMIICCAKCAgEAt7Ls+/39r+T6zNW7GiVpJfzq/xvL9SBH5rIFnk0RXYEYavax3WS6HOD35eTAqn8AniOwiH+DOkvgSKF2caqk/y1dfq47Pdymtwzp9ikpB1C5OfAysXzBiwVJlCdajBKvBZDerV1cMvRzCKvKwRmvDmHgphQQ7WfXIGbRbmmk6opMBh3roE42KcotLFtqp0RRwLtcBRNtCdsrVsjiI1Lqz/lH+T61sGjSjQ3CHMuZYSQJZo/KrvzgQXpkaCTdbObxHqb6/+i1qaVOfEsvjoiyzTxJADvSytVtcTjijhPEV6XskJVHE1Zgl+7rATr/pDQkw6DPCNBS1+Y6fy7GstZALQXwEDN/qhQI9kWkHijT8ns+i1vGg00Mk/6J75arLhqcodWsdeG/M/moWgqQAnlZAGVtJI1OgeF5fsPpXu4kctOfuZlGjVZXQNW34aOzm8r8S0eVZitPlbhcPiR4gT/aSMz/wd8lZlzZYsje/Jr8u/YtlwjjreZrGRmG8KMOzukV3lLmMppXFMvl4bxv6YFEmIuTsOhbLTwFgh7KYNjodLj/LsqRVfwz31PgWQFTEPICV7GCvgVlPRxnofqKSjgTWI4mxDhBpVcATvaoBl1L/6WLbFvBsoAUBItWwctO2xalKxF5szhGm8lccoc5MZr8kfE0uxMgsxz4er68iCID+rsCAQM=",
            )
            put("ServerEntrySignaturePublicKey", "sHuUVTWaRyh5pZwy4UguSgkwmBe0EHtJJkoF5WrxmvA=")
            put("ExchangeObfuscationKey", "DpXzloJk1Hw6aSzmKKky0xcahsEHubch81Mi6K0XMlU=")
        }.toString()

        val connected = java.util.concurrent.CountDownLatch(1)
        val configHolder = AtomicReference(config)
        val host = object : PsiphonTunnel.HostService {
            // حالت پروکسی (setVpnMode(false)) — سوکس لوکال خودش محصول است
            override fun getContext(): android.content.Context = ctx
            override fun getPsiphonConfig(): String = configHolder.get() ?: ""
            override fun onListeningSocksProxyPort(port: Int) { connected.countDown() }
            override fun onListeningHttpProxyPort(port: Int) {}
            override fun onConnecting() {}
            override fun onConnected() { connected.countDown() }
            override fun onExiting() {}
            override fun onClientAddress(address: String?) {}
            override fun onHomepage(homepage: String?) {}
            override fun onClientRegion(region: String?) {}
            override fun onAvailableEgressRegions(regions: MutableList<String>?) {}
            override fun onConnectedServerRegion(region: String?) {}
            override fun onBytesTransferred(sent: Long, received: Long) {}
            override fun onDiagnosticMessage(message: String) {
                Log.d(TAG, "psiphon: ${message.take(120)}")
            }
        }
        val tunnel = try {
            PsiphonTunnel.newPsiphonTunnel(host)
        } catch (t: Throwable) {
            Log.e(TAG, "psiphon create failed: ${t.message}")
            return null
        }
        tunnel.setVpnMode(false)
        tunnelRef.set(tunnel)
        return try {
            tunnel.startTunneling(serverEntries(ctx))
        } catch (t: Throwable) {
            Log.e(TAG, "psiphon start failed: ${t.message}")
            stop()
            return null
        }.let {
            if (connected.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                FreeEngine.PSIPHON_SOCKS_PORT
            } else {
                stop()
                null
            }
        }
    }

    fun stop() {
        runCatching { tunnelRef.getAndSet(null)?.stop() }
    }

    val isRunning: Boolean
        get() = tunnelRef.get() != null
}

// ── موتور واقعی Foxy (sidecar اجرایی anytls) ────────────────────────

object AnyTlsEngine {

    private const val TAG = "AnyTlsEngine"
    private var proc: Process? = null

    data class Node(val host: String, val port: Int, val password: String, val sni: String, val insecure: Boolean)

    /** لینک anytls://password@host:port?sni=..&insecure=1#name → Node. */
    fun parseNode(link: String): Node? {
        val rest = link.removePrefix("anytls://")
        val noFrag = rest.substringBefore('#')
        val at = noFrag.indexOf('@')
        if (at <= 0) return null
        val password = noFrag.substring(0, at)
        val hostPortQ = noFrag.substring(at + 1)
        val q = hostPortQ.indexOf('?')
        val hostPort = if (q >= 0) hostPortQ.substring(0, q) else hostPortQ
        val params = if (q >= 0) hostPortQ.substring(q + 1) else ""
        val hp = hostPort.split(":")
        if (hp.size != 2) return null
        val port = hp[1].toIntOrNull() ?: return null
        var sni = ""
        var insecure = false
        params.split('&').forEach { kv ->
            val i = kv.indexOf('=')
            if (i > 0) {
                val k = kv.substring(0, i).lowercase()
                val v = kv.substring(i + 1)
                when (k) {
                    "sni" -> sni = java.net.URLDecoder.decode(v, "UTF-8")
                    "insecure" -> insecure = v == "1" || v == "true"
                }
            }
        }
        return Node(hp[0], port, password, sni, insecure)
    }

    /** لینک anytls:// از استخر → سوکس لوکال ۱۸۲۶. */
    fun start(ctx: Context, nodeLink: String, timeoutMs: Long = 15_000): Int? {
        stop()
        val bin = File(ctx.applicationInfo.nativeLibraryDir, "libanytls.so")
        if (!bin.exists()) {
            Log.e(TAG, "libanytls.so missing")
            return null
        }
        val node = parseNode(nodeLink) ?: return null
        val dir = File(ctx.filesDir, "anytls").apply { mkdirs() }
        val conf = File(dir, "live.json")
        conf.writeText(
            JSONObject()
                .put("log_level", "warn")
                .put(
                    "servers",
                    JSONArray().put(
                        JSONObject().apply {
                            put("listen", "127.0.0.1:${FreeEngine.ANYTLS_SOCKS_PORT}")
                            put("server", "${node.host}:${node.port}")
                            put("password", node.password)
                            if (node.sni.isNotBlank()) put("sni", node.sni)
                            put("insecure", node.insecure)
                            put("min_idle_session", 5)
                        }
                    )
                )
                .toString()
        )
        val p = try {
            val b = ProcessBuilder(bin.absolutePath, "-c", conf.absolutePath)
                .redirectErrorStream(true)
                .redirectInput(nullStdin())
            b.directory(dir)
            b.environment()["HOME"] = ctx.filesDir.absolutePath
            b.start()
        } catch (t: Throwable) {
            Log.e(TAG, "anytls exec failed: ${t.message}")
            return null
        }
        proc = p
        Thread {
            runCatching { p.inputStream.bufferedReader().forEachLine { } }
        }.apply { isDaemon = true }.start()
        if (waitSocks(FreeEngine.ANYTLS_SOCKS_PORT, timeoutMs)) return FreeEngine.ANYTLS_SOCKS_PORT
        stop()
        return null
    }

    fun stop() {
        runCatching { proc?.destroy() }
        proc = null
    }

    val isRunning: Boolean
        get() = proc?.isAlive == true

    private fun waitSocks(port: Int, waitMs: Long): Boolean {
        val dead = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < dead) {
            if (proc?.isAlive != true) return false
            try {
                Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", port), 500) }
                return true
            } catch (_: Throwable) {
            }
            Thread.sleep(300)
        }
        return false
    }
}
