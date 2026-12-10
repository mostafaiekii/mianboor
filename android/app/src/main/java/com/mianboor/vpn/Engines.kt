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
 * ── موتورهای واقعی بخش اینترنت رایگان (v2.14.0) — پورت از پروژهٔ مرجع ──
 *
 * تا حالا فقط هستهٔ Xray در اپ بود و خانه‌های گرید فقط «خانوادهٔ کانفیگ»
 * می‌گرفتند. حالا سه موتور مستقل واقعی، همان‌طور که در مرجع کار می‌کنند،
 * داخل اپ اجرا می‌شوند و ترافیک واقعی جابه‌جا می‌کنند:
 *
 *   Tor     → libtor.so + libobfs4proxy.so (هر دو «فایل اجرایی» هستند،
 *             نه کتابخانه؛ useLegacyPackaging باید روشن باشد تا استخراج شوند).
 *             برج‌های داخلی: مستقیم → Meek (CDN77) → Snowflake → obfs4.
 *             سوکس: 1828.
 *
 *   Psiphon → psiphon.aar رسمی (psiphon-tunnel-core) در حالت پروکسی؛
 *             سوکس: 1827. خودش لیست سرورها را از صرافی خودش می‌گیرد —
 *             هیچ کانفیگی لازم ندارد.
 *
 *   Foxy    → sidecar اجرایی anytls (libanytls.so) — همان نقشی که libxray
 *             برای vless دارد؛ نودها به‌شکل anytls:// از استخر می‌آیند.
 *             سوکس: 1826.
 *
 *   Masque  → موتور Aether (libaether.so) — همان موتور اصلی مرجع؛ MASQUE واقعی
 *             روی HTTP/3 با اسکن خودکار گیت‌وی و استتار ترافیک. برج‌ها:
 *             H3+firewall → H3+aggressive → H2+fragment. سوکس: 1830.
 *
 * قرارداد همهٔ موتورها یکی است: start(ctx) → پورت سوکس لوکال (اگر بالا
 * آمد) یا null؛ stop(). بقیهٔ مسیر اپ (TUN + hev + شمارنده‌ها) هیچ
 * چیزِ جدیدی نمی‌خواهد — hev به همان سوکس پل می‌زند.
 */
object FreeEngine {

    private const val TAG = "FreeEngine"

    const val TOR_SOCKS_PORT = 1828
    const val PSIPHON_SOCKS_PORT = 1827
    const val ANYTLS_SOCKS_PORT = 1826
    const val AETHER_SOCKS_PORT = 1830

    enum class Kind { TOR, PSIPHON, ANYTLS, AETHER }

    fun socksPort(kind: Kind): Int = when (kind) {
        Kind.TOR -> TOR_SOCKS_PORT
        Kind.PSIPHON -> PSIPHON_SOCKS_PORT
        Kind.ANYTLS -> ANYTLS_SOCKS_PORT
        Kind.AETHER -> AETHER_SOCKS_PORT
    }

    @Volatile private var stopRequested = false

    /** نشست موتوردار فعلی زنده است؟ — برای حلقهٔ پایش سرویس. */
    fun anyAlive(): Boolean =
        TorEngine.isRunning || PsiphonEngine.isRunning || AnyTlsEngine.isRunning || AetherEngine.isRunning

    fun stopAll() {
        stopRequested = true
        TorEngine.stop()
        PsiphonEngine.stop()
        AnyTlsEngine.stop()
        AetherEngine.stop()
    }

    // ── بوت‌استرپ سوکس (برای ثبت‌نام Warp وقتی API فیلتر است) ────────

    /**
     * ترتیبِ مرجع: اول تونل استخر (شارد) بالا می‌آید، بعد ثبت‌نام Warp از دل
     * سوکسِ همان تونل انجام می‌شود و هویت تازه روی دیسک می‌نشیند.
     * @return هویت تازه یا null (هیچ کاندیدی جواب نداد).
     */
    fun bootstrapRegister(ctx: Context, timeoutMs: Long = 60_000): WarpIdentity.Identity? {
        // v2.15.0: پس از هر stopAll این پرچم true می‌ماند و ثبت‌نام برای همیشه
        // بی‌اثر می‌شد — با شروع هر بوت‌استرپ تازه، پرچم ریست می‌شود.
        stopRequested = false
        if (stopRequested) return null
        val links = runCatching { FreeNet.poolLinks(ctx) }.getOrDefault(emptyList())
        if (links.isEmpty()) return null
        val deadLine = System.currentTimeMillis() + timeoutMs
        for (link in links.shuffled().take(12)) {
            if (stopRequested || System.currentTimeMillis() > deadLine) break
            val remain = (deadLine - System.currentTimeMillis()).coerceIn(4_000, 15_000)
            val port = runCatching {
                TempXraySocks.start(ctx, link, WarpIdentity.BOOTSTRAP_SOCKS_PORT, remain)
            }.getOrNull() ?: continue
            try {
                WarpIdentity.register(ctx, port)?.let { return it }
            } finally {
                runCatching { TempXraySocks.stop() }
            }
        }
        return null
    }
}

/**
 * هستهٔ Xray موقت با سوکسِ روی پورت مشخص — فقط برای بوت‌استرپ و تست.
 * کانفیگ حداقلی: outbound خام کاندید + inbound سوکس لوکال.
 */
object TempXraySocks {

    private var proc: Process? = null
    private var port = 0

    fun start(ctx: Context, link: String, socksPort: Int, waitMs: Long): Int? {
        stop()
        val parsed = XrayConfigBuilder.parseLink(link, "", "xx") ?: return null
        val bin = File(ctx.applicationInfo.nativeLibraryDir, "libxray.so")
        if (!bin.exists()) return null
        val dir = File(ctx.filesDir, "tmpx").apply { mkdirs() }
        val conf = File(dir, "tmp.json")
        conf.writeText(buildMinimalJson(parsed, socksPort))
        val log = File(dir, "tmp.log")
        val p = try {
            ProcessBuilder(bin.absolutePath, "run", "-c", conf.absolutePath)
                .redirectErrorStream(true)
                .directory(dir)
                .start()
        } catch (t: Throwable) {
            return null
        }
        proc = p
        port = socksPort
        Thread {
            runCatching { p.inputStream.bufferedReader().forEachLine { } }
        }.apply { isDaemon = true }.start()
        if (waitSocks(socksPort, waitMs)) return socksPort
        stop()
        return null
    }

    fun stop() {
        runCatching { proc?.destroy() }
        proc = null
        port = 0
    }

    private fun buildMinimalJson(server: ParsedServer, socksPort: Int): String {
        val proxy = JSONObject()
            .put("tag", "proxy")
            .put("protocol", server.protocol)
            .put("settings", server.outbound.optJSONObject("settings") ?: JSONObject())
        val stream = server.outbound.optJSONObject("streamSettings")
        if (stream != null && server.protocol != "wireguard") proxy.put("streamSettings", stream)
        val inbounds = JSONArray().put(
            JSONObject()
                .put("tag", "socks")
                .put("port", socksPort)
                .put("listen", "127.0.0.1")
                .put("protocol", "socks")
                .put("settings", JSONObject().put("udp", true).put("auth", "noauth"))
        )
        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", inbounds)
            .put("outbounds", JSONArray().put(proxy))
            .toString()
    }

    private fun waitSocks(port: Int, waitMs: Long): Boolean {
        val dead = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < dead) {
            if (proc?.isAlive != true) return false
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", port), 500)
                    return true
                }
            } catch (_: Throwable) {
            }
            Thread.sleep(250)
        }
        return false
    }
}

// ── موتور واقعی Tor ─────────────────────────────────────────────────

object TorEngine {

    private const val TAG = "TorEngine"
    private var proc: Process? = null
    private var started = false

    /** برج‌های داخلی — مستقیم، بعد Meek (CDN77)، بعد Snowflake، بعد obfs4. */
    enum class Rung(val mode: String, val bridges: List<String>) {
        DIRECT("direct", emptyList()),
        MEEK("meek", listOf(
            "meek_lite 192.0.2.20:80 url=https://1603026938.rsc.cdn77.org front=www.phpmyadmin.net utls=HelloRandomizedALPN",
        )),
        SNOWFLAKE("snowflake", listOf(
            "snowflake 192.0.2.3:80 2B280B23E1107BB62ABFC40DDCC8824814F80A72 " +
                "url=https://1098762253.rsc.cdn77.org/ front=www.cdn77.com " +
                "ice=stun:stun.antisip.com:3478,stun:stun.epygi.com:3478," +
                "stun:stun.uls.co.za:3478,stun:stun.voipgate.com:3478," +
                "stun:stun.mixvoip.com:3478,stun:stun.nextcloud.com:3478," +
                "stun:stun.bethesda.net:3478,stun:stun.nextcloud.com:443," +
                "stun:stun.sipgate.net:3478,stun:stun.sipgate.net:10000," +
                "stun:stun.sonetel.com:3478,stun:stun.voipia.net:3478 " +
                "utls-imitate=hellorandomizedalpn",
        )),
        OBFS4("obfs4", listOf(
            "obfs4 212.83.43.95:443 BFE712113A72899AD685764B211FACD30FF52C31 cert=ayq0XzCwhpdysn5o0EyDUbmSOx3X/oTEbzDMvczHOdBJKlvIdHHLJGkZARtT4dcBFArPPg iat-mode=1",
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
            appendLine("ClientUseIPv6 1")
            if (rung.bridges.isNotEmpty()) {
                appendLine("UseBridges 1")
                appendLine("ClientTransportPlugin meek_lite,snowflake,obfs4 exec $ptPath")
                rung.bridges.forEach { appendLine("Bridge $it") }
            }
        })
        val p: Process = try {
            val b = ProcessBuilder(torBin.absolutePath, "-f", torrc.absolutePath)
                .redirectErrorStream(true)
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

    /** لینک anytls:// از استخر → سوکس لوکال 1826. */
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

// ── موتور واقعی Masque (Aether — MASQUE روی HTTP/3 با اسکن گیت‌وی) ──

/**
 * همان موتور اصلیِ مرجع — باینری از پیش‌ساختهٔ رسمی اندروید (ARM64، NDK r26d).
 * هیچ کانفیگی لازم ندارد: خودش شبکهٔ گیت‌وی را اسکن می‌کند، مسیر زنده را
 * پیدا می‌کند، تونل MASQUE واقعی می‌زند و سوکس لوکال می‌دهد. استتار ترافیک
 * (--noize) برج اول روی شبکه‌های فایروالدار است؛ برج‌های بعدی جایگزین‌اند.
 */
object AetherEngine {

    private const val TAG = "AetherEngine"
    private var proc: Process? = null
    private var started = false

    /** برج‌ها — به‌ترتیب: استتار فایروالدار روی H3، استتار تهاجمی، H2+فرگمنت. */
    enum class Rung(val flags: List<String>) {
        H3_FIREWALL(listOf(
            "--masque", "-4", "--scan", "turbo", "--noize", "firewall", "--quick-reconnect",
        )),
        H3_AGGRESSIVE(listOf(
            "--masque", "-4", "--scan", "turbo", "--noize", "aggressive", "--quick-reconnect",
        )),
        H2_FRAGMENT(listOf(
            "--masque", "-4", "--h2", "--fragment", "--scan", "turbo", "--noize", "firewall",
        )),
    }

    fun start(ctx: Context, timeoutMs: Long = 90_000): Int? {
        stop()
        val native = ctx.applicationInfo.nativeLibraryDir
        val bin = File(native, "libaether.so")
        if (!bin.exists()) {
            Log.e(TAG, "libaether.so missing")
            return null
        }
        val dataDir = File(ctx.filesDir, "masque").apply { mkdirs() }
        val dead = System.currentTimeMillis() + timeoutMs
        started = true
        for (rung in Rung.values()) {
            if (!started || System.currentTimeMillis() > dead) break
            val rc = tryAetherRung(ctx, bin, dataDir, rung, dead - System.currentTimeMillis())
            if (rc != null) return rc
        }
        stop()
        return null
    }

    private fun tryAetherRung(ctx: Context, bin: File, dataDir: File, rung: Rung, budget: Long): Int? {
        val rungDir = File(dataDir, rung.name.lowercase()).apply { mkdirs() }
        val p: Process = try {
            val b = ProcessBuilder(
                bin.absolutePath,
                "--bind", "127.0.0.1:${FreeEngine.AETHER_SOCKS_PORT}",
                *rung.flags.toTypedArray(),
            ).redirectErrorStream(true)
            b.directory(rungDir)
            b.environment()["HOME"] = rungDir.absolutePath
            b.start()
        } catch (t: Throwable) {
            Log.e(TAG, "aether exec failed: ${t.message}")
            return null
        }
        proc = p
        Thread {
            runCatching { p.inputStream.bufferedReader().forEachLine { } }
        }.apply { isDaemon = true }.start()
        if (waitSocks(FreeEngine.AETHER_SOCKS_PORT, budget.coerceAtLeast(15_000))) {
            return FreeEngine.AETHER_SOCKS_PORT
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
