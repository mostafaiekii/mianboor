package com.mianboor.vpn

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

/**
 * A server parsed from a share link, holding the ready-to-use xray outbound.
 */
data class ParsedServer(
    val name: String,
    val country: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val rawLink: String,
    val outbound: JSONObject,
    /**
     * v2.11 — تونل تو‌در‌تو (WoW): خروجی دوم که ترافیک خروجی اصلی از داخل آن
     * می‌رود. فقط برای وایرگارد-روی-وایرگارد استفاده می‌شود؛ با
     * sockopt.dialerProxy روی خروجی اصلی زنجیر می‌شود.
     */
    val chain: JSONObject? = null
)

/**
 * خروجی SOCKS خام برای «پروکسی تلگرام فقط-تلگرام» (نسخهٔ ۲٫۱):
 * وقتی ست است، buildConfigJson به‌جای outbound سرور عادی، یک outbound
 * protocol="socks" با settings.servers[{address,port,users[user,pass]}] می‌سازد.
 */
data class SocksUpstream(
    val address: String,
    val port: Int,
    val user: String = "",
    val pass: String = "",
)

/**
 * Parses vmess/vless/trojan/ss share links and turns them into an
 * Xray-core JSON config with a SOCKS5 inbound on 127.0.0.1:10809.
 */
object XrayConfigBuilder {

    const val SOCKS_PORT = 10809

    // ------------------------------------------------------------------
    // Link parsing
    // ------------------------------------------------------------------

    fun parseLink(raw: String, name: String, country: String): ParsedServer? {
        val link = raw.trim()
        return try {
            when {
                link.startsWith("vmess://") -> parseVmess(link, name, country)
                link.startsWith("vless://") -> parseUserPassLink(link, name, country, "vless")
                link.startsWith("trojan://") -> parseUserPassLink(link, name, country, "trojan")
                link.startsWith("ss://") -> parseShadowsocks(link, name, country)
                link.startsWith("wg://") -> parseWarp(link, name, country)
                link.startsWith("wg2://") -> parseWarpChain(link, name, country)
                // v2.14.0: موتورهای واقعی بخش اینترنت رایگان — Tor / Psiphon / Aether
                // (بقیهٔ مسیر در MianboorVpnService از server.protocol انشعاب می‌کند)
                link.startsWith("tor://") -> parseEngine(link, name, country, "tor", FreeEngine.TOR_SOCKS_PORT)
                link.startsWith("psiphon://") -> parseEngine(link, name, country, "psiphon", FreeEngine.PSIPHON_SOCKS_PORT)
                link.startsWith("aether://") -> parseEngine(link, name, country, "aether", FreeEngine.AETHER_SOCKS_PORT)
                // v2.16.0: پله‌های واقعی وایرگارد / گول / لنترن — همه با همان هستهٔ
                // مرجع اجرا می‌شوند؛ نردبان هر خانواده در MianboorVpnService ساخته می‌شود
                link.startsWith("wgae://") -> parseEngine(link, name, country, "wgae", FreeEngine.AETHER_SOCKS_PORT)
                link.startsWith("gool://") -> parseEngine(link, name, country, "gool", FreeEngine.AETHER_SOCKS_PORT)
                link.startsWith("lan://") -> parseEngine(link, name, country, "lan", FreeEngine.AETHER_SOCKS_PORT)
                // v2.33.0 — پروتکل‌های هستهٔ sing-box: اینجا فقط معرفی می‌شوند
                // (host/port/اسم)؛ کانفیگ واقعی‌شان در SingBox.buildConfig ساخته
                // می‌شود و با libsingbox.so اجرا می‌شود، نه xray
                link.startsWith("hysteria2://") || link.startsWith("hy2://") ->
                    parseSbMarker(link, name, country, "hysteria2")
                link.startsWith("tuic://") -> parseSbMarker(link, name, country, "tuic")
                link.startsWith("anytls://") -> parseSbMarker(link, name, country, "anytls")
                link.startsWith("naive+https://") || link.startsWith("naive://") ->
                    parseSbMarker(link, name, country, "naive")
                link.startsWith("snell://") -> parseSbMarker(link, name, country, "snell")
                link.startsWith("ssh://") -> parseSbMarker(link, name, country, "ssh")
                link.startsWith("shadowtls://") -> parseSbMarker(link, name, country, "shadowtls")
                link.startsWith("socks5://") || link.startsWith("socks://") ->
                    parseSbMarker(link, name, country, "socks")
                link.startsWith("http://") -> parseSbMarker(link, name, country, "http")
                else -> null
            }
        } catch (t: Throwable) {
            null
        }
    }

    // ----- wg://<base64url(json)>@host:port#name -----
    // تونل وایرگارد واقعی به شبکهٔ Warp — بدنه یک JSON کوچک base64url است:
    // {"pv":"<کلید خصوصی ب۶۴>","v4":"172.16.0.2","v6":"<آدرس داخلی v6>"}
    // کلید عمومی سرور Warp برای همهٔ هویت‌ها یکی است.

    private const val WARP_PEER_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

    private fun parseWarp(link: String, name: String, country: String): ParsedServer? {
        val rest = link.removePrefix("wg://")
        val (body, fragment) = splitFragment(rest)
        val at = body.indexOf('@')
        if (at <= 0) return null
        val endpoint = body.substring(at + 1)
        val hp = splitHostPort(endpoint) ?: return null
        val payload = runCatching {
            JSONObject(String(b64Decode(body.substring(0, at)), Charsets.UTF_8))
        }.getOrNull() ?: return null
        val pv = payload.optString("pv")
        if (pv.isBlank()) return null
        val v4 = payload.optString("v4").ifBlank { "172.16.0.2" }
        val v6 = payload.optString("v6")
        val addrs = JSONArray().put(v4)
        if (v6.isNotBlank()) addrs.put(v6)
        // v2.14.0: reserved/client_id — سه‌بایتی که ثبت‌نام رسمی Warp می‌دهد؛
        // بدون آن خیلی از شبکه‌های اپراتوری تونل را در وسط راه می‌بُرند.
        val rs = payload.optJSONArray("rs")
        val settings = JSONObject()
            .put("secretKey", pv)
            .put("address", addrs)
            .put(
                "peers",
                JSONArray().put(
                    JSONObject()
                        .put("publicKey", WARP_PEER_KEY)
                        .put("endpoint", endpoint)
                )
            )
            .put("mtu", 1280)
        if (rs != null && rs.length() in 1..3) {
            settings.put("reserved", JSONArray().also { a -> for (i in 0 until rs.length()) a.put(rs.optInt(i)) })
        }
        val outbound = JSONObject().put("protocol", "wireguard").put("settings", settings)
        return ParsedServer(
            name = fragment?.takeIf { it.isNotBlank() } ?: name.ifBlank { "Warp" },
            country = country,
            protocol = "wireguard",
            host = hp.first,
            port = hp.second,
            rawLink = link,
            outbound = outbound,
        )
    }

    // ----- wg2://<b64داخلی>@<اندپوینت داخلی>@<b64بیرونی>@<اندپوینت بیرونی>#اسم -----
    // v2.11 — وایرگارد تو‌در‌تو (WoW): بدنهٔ هر دو تونل مثل wg:// است؛ فقط دو
    // جفت (هویت، اندپوینت) پشت سر هم می‌آیند. هویت‌ها فرق می‌کنند تا کلادفلر
    // دو نشست جدا ببیند. خروجی داخلی با sockopt.dialerProxy از دل خروجی
    // بیرونی می‌رود — همان کاری که هسته‌های اختصاصی WoW می‌کنند.
    private fun parseWarpChain(link: String, name: String, country: String): ParsedServer? {
        val rest = link.removePrefix("wg2://")
        val (body, fragment) = splitFragment(rest)
        val parts = body.split('@')
        if (parts.size != 4) return null
        val (inner, outer) = runCatching {
            parseWarp("wg://${parts[0]}@${parts[1]}#", name, country) to
                parseWarp("wg://${parts[2]}@${parts[3]}#", name, country)
        }.getOrNull() ?: return null
        if (inner == null || outer == null) return null
        val outbound = inner.outbound
        val hp = splitHostPort(parts[1]) ?: return null
        return ParsedServer(
            name = fragment?.takeIf { it.isNotBlank() } ?: name.ifBlank { "WoW" },
            country = country,
            protocol = "wireguard",
            host = hp.first,
            port = hp.second,
            rawLink = link,
            outbound = outbound,
            chain = outer.outbound,
        )
    }

    // ----- tor:// / psiphon:// / aether:// — نشانه‌گذاری موتورهای مستقل -----
    // این کانفیگ‌ها داخل Xray اجرا نمی‌شوند؛ هر کدام موتور خودش را بالا می‌آورد
    // و hev به سوکسِ همان موتور پل می‌زند. parseLink فقط آن‌ها را به‌شکل یکدست
    // معرفی می‌کند تا بقیهٔ مسیر اپ (تست/اتصال/نمایش) بدون انشعابِ پراکنده کار کند.
    // v2.32 — anytls (فاکسی) کامل حذف شد.
    private fun parseEngine(link: String, name: String, country: String, engine: String, port: Int): ParsedServer? {
        val (_, fragment) = splitFragment(link.removePrefix("$engine://"))
        return ParsedServer(
            name = fragment?.takeIf { it.isNotBlank() } ?: name.ifBlank { engine.uppercase() },
            country = country,
            protocol = engine,
            host = engine,
            port = port,
            rawLink = link,
            outbound = JSONObject().put("protocol", "freedom").put("settings", JSONObject()),
        )
    }

    // ----- v2.33.0 — معرفی پروتکل‌های sing-box برای بقیهٔ مسیر اپ -----
    // این کانفیگ‌ها داخل xray اجرا نمی‌شوند؛ outbound فقط نشانه است — مثل
    // parseEngine. ساخت کانفیگ واقعی و اجرا در SingBox.kt و RealPing/سرویس
    // با انشعابِ protocol انجام می‌شود.
    private fun parseSbMarker(link: String, name: String, country: String, proto: String): ParsedServer? {
        val rest = link.substringAfter("://")
        val body = rest.substringBefore('?').trimEnd('/')
        val hp = if (body.contains('@')) body.substringAfterLast('@') else body
        val (host, port) = splitHostPort(hp) ?: return null
        val frag = rest.substringAfter('#', "").takeIf { it.isNotBlank() }?.let {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
        }
        return ParsedServer(
            name = frag ?: name.ifBlank { proto },
            country = country,
            protocol = proto,
            host = host,
            port = port,
            rawLink = link,
            outbound = JSONObject().put("protocol", "freedom").put("settings", JSONObject()),
        )
    }

    // ----- vmess://<base64 json> -----

    private fun parseVmess(link: String, name: String, country: String): ParsedServer? {
        val json = String(b64Decode(link.removePrefix("vmess://")), Charsets.UTF_8)
        val j = JSONObject(json)
        val host = j.optString("add")
        val port = j.optInt("port", 0)
        if (host.isBlank() || port <= 0) return null

        val user = JSONObject()
            .put("id", j.optString("id"))
            .put("alterId", j.optInt("aid", j.optInt("alterId", 0)))
            .put("security", j.optString("scy").ifBlank { "auto" })
            .put("level", 0)

        val settings = JSONObject().put(
            "vnext",
            JSONArray().put(
                JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user))
            )
        )

        val query = mapOf<String, String>(
            "type" to j.optString("net", "tcp"),
            "security" to j.optString("tls", ""),
            "sni" to j.optString("sni", ""),
            "host" to j.optString("host", ""),
            "path" to j.optString("path", ""),
            "alpn" to j.optString("alpn", ""),
            "fp" to j.optString("fp", ""),
            "allowInsecure" to j.optString("allowInsecure", "")
        )

        val stream = buildStreamSettings(j.optString("net", "tcp"), j.optString("tls", ""), query, host)
        val outbound = JSONObject()
            .put("protocol", "vmess")
            .put("settings", settings)
        if (stream != null) outbound.put("streamSettings", stream)

        return ParsedServer(
            name = j.optString("ps").ifBlank { name },
            country = country,
            protocol = "vmess",
            host = host,
            port = port,
            rawLink = link,
            outbound = outbound
        )
    }

    // ----- vless://uuid@host:port?params#name | trojan://pass@host:port?params#name -----

    private fun parseUserPassLink(
        link: String,
        name: String,
        country: String,
        protocol: String
    ): ParsedServer? {
        val rest = link.removePrefix("$protocol://")
        val (body, fragment) = splitFragment(rest)
        val qIdx = body.indexOf('?')
        val authority = if (qIdx >= 0) body.substring(0, qIdx) else body
        val query = parseQuery(if (qIdx >= 0) body.substring(qIdx + 1) else "")

        val atIdx = authority.lastIndexOf('@')
        if (atIdx <= 0) return null
        val secret = URLDecoder.decode(authority.substring(0, atIdx), "UTF-8")
        val hostPort = authority.substring(atIdx + 1)
        val (host, port) = splitHostPort(hostPort) ?: return null

        val security = query["security"] ?: if (protocol == "trojan") "tls" else ""
        val network = query["type"] ?: "tcp"

        val settings: JSONObject = when (protocol) {
            "vless" -> JSONObject().put(
                "vnext",
                JSONArray().put(
                    JSONObject()
                        .put("address", host)
                        .put("port", port)
                        .put(
                            "users",
                            JSONArray().put(
                                JSONObject()
                                    .put("id", secret)
                                    .put("encryption", "none")
                                    .put("level", 0)
                                    .apply {
                                        query["flow"]?.takeIf { it.isNotBlank() }?.let { put("flow", it) }
                                    }
                            )
                        )
                )
            )
            else -> JSONObject().put( // trojan
                "servers",
                JSONArray().put(
                    JSONObject()
                        .put("address", host)
                        .put("port", port)
                        .put("password", secret)
                )
            )
        }

        val stream = buildStreamSettings(network, security, query, host)
        val outbound = JSONObject()
            .put("protocol", protocol)
            .put("settings", settings)
        if (stream != null) outbound.put("streamSettings", stream)

        return ParsedServer(
            name = fragment?.let { URLDecoder.decode(it, "UTF-8") }?.ifBlank { null } ?: name,
            country = country,
            protocol = protocol,
            host = host,
            port = port,
            rawLink = link,
            outbound = outbound
        )
    }

    // ----- ss://-----

    private fun parseShadowsocks(link: String, name: String, country: String): ParsedServer? {
        val rest = link.removePrefix("ss://")
        val (body, fragment) = splitFragment(rest)
        val qIdx = body.indexOf('?')
        val mainPart = if (qIdx >= 0) body.substring(0, qIdx) else body
        val query = parseQuery(if (qIdx >= 0) body.substring(qIdx + 1) else "")

        // Reject plugin-based configs (simple-obfs / v2ray-plugin) — unsupported.
        if (query["plugin"]?.isNotBlank() == true) return null

        val atIdx = mainPart.lastIndexOf('@')
        val decoded: String
        val hostPort: String
        if (atIdx > 0) {
            // SIP002: [base64(method:pass)]@host:port
            val userInfo = mainPart.substring(0, atIdx)
            hostPort = mainPart.substring(atIdx + 1)
            decoded = if (userInfo.contains(':')) {
                userInfo
            } else {
                String(b64Decode(userInfo), Charsets.UTF_8)
            }
        } else {
            // Fully base64-encoded: base64(method:pass@host:port)
            decoded = String(b64Decode(mainPart), Charsets.UTF_8)
            val dAt = decoded.lastIndexOf('@')
            if (dAt <= 0) return null
            hostPort = decoded.substring(dAt + 1)
        }

        val colon = decoded.indexOf(':')
        if (colon <= 0) return null
        val method = decoded.substring(0, colon)
        val password = decoded.substring(colon + 1)
        val (host, port) = splitHostPort(hostPort) ?: return null

        val outbound = JSONObject()
            .put("protocol", "shadowsocks")
            .put(
                "settings",
                JSONObject().put(
                    "servers",
                    JSONArray().put(
                        JSONObject()
                            .put("address", host)
                            .put("port", port)
                            .put("method", method)
                            .put("password", password)
                    )
                )
            )

        return ParsedServer(
            name = fragment?.let { URLDecoder.decode(it, "UTF-8") }?.ifBlank { null } ?: name,
            country = country,
            protocol = "shadowsocks",
            host = host,
            port = port,
            rawLink = link,
            outbound = outbound
        )
    }

    // ------------------------------------------------------------------
    // Stream settings builder
    // ------------------------------------------------------------------

    private fun buildStreamSettings(network: String, security: String, q: Map<String, String>, serverHost: String = ""): JSONObject? {
        val stream = JSONObject()
        val sec = security.lowercase()

        when (sec) {
            "tls" -> {
                val tls = JSONObject()
                    // v2.9.7: fallback کامل — sni ← host لینک ← آدرس خود سرور
                    .put("serverName", q["sni"]?.takeIf { it.isNotBlank() } ?: q["host"]?.takeIf { it.isNotBlank() } ?: serverHost)
                // v2.34 — allowInsecure فقط وقتی true نوشته می‌شود؛ هستهٔ 26.12.22
                // خودِ وجود فیلد را حتی با false هم رد می‌کند (پین به 26.11.9 زده شد
                // اما سازنده باید آینده‌پذیر بماند)
                if (q["allowInsecure"] == "1" || q["allowInsecure"] == "true") {
                    tls.put("allowInsecure", true)
                }
                q["alpn"]?.takeIf { it.isNotBlank() }?.let {
                    tls.put("alpn", JSONArray(it.split(',').map { a -> a.trim() }.filter { a -> a.isNotEmpty() }))
                }
                q["fp"]?.takeIf { it.isNotBlank() }?.let { tls.put("fingerprint", it) }
                stream.put("security", "tls").put("tlsSettings", tls)
            }
            "reality" -> {
                val reality = JSONObject()
                    // v2.9.7: fallback کامل — sni ← host لینک ← آدرس خود سرور
                    .put("serverName", q["sni"]?.takeIf { it.isNotBlank() } ?: q["host"]?.takeIf { it.isNotBlank() } ?: serverHost)
                    .put("fingerprint", q["fp"]?.takeIf { it.isNotBlank() } ?: "chrome")
                    .put("publicKey", q["pbk"] ?: "")
                    .put("shortId", q["sid"] ?: "")
                    .put("spiderX", q["spx"]?.takeIf { it.isNotBlank() } ?: "/")
                stream.put("security", "reality").put("realitySettings", reality)
            }
            "xtls" -> {
                // v2.9.7: لینک‌های قدیمی security=xtls — مثل tls کامل پردازش می‌شوند
                // (قبلاً alpn/fp/allowInsecure دور ریخته می‌شد و کانفیگ ناقص می‌ساخت)
                val tls = JSONObject()
                    .put("serverName", q["sni"]?.takeIf { it.isNotBlank() } ?: q["host"]?.takeIf { it.isNotBlank() } ?: serverHost)
                // v2.34 — فقط وقتی true (بنگر به توضیح شاخهٔ tls)
                if (q["allowInsecure"] == "1" || q["allowInsecure"] == "true") {
                    tls.put("allowInsecure", true)
                }
                q["alpn"]?.takeIf { it.isNotBlank() }?.let {
                    tls.put("alpn", JSONArray(it.split(',').map { a -> a.trim() }.filter { a -> a.isNotEmpty() }))
                }
                q["fp"]?.takeIf { it.isNotBlank() }?.let { tls.put("fingerprint", it) }
                stream.put("security", "tls").put("tlsSettings", tls)
            }
            else -> stream.put("security", "none")
        }

        when (network) {
            "ws" -> {
                // v2.9.7: نرمال‌سازی مسیر (بدون «/» اول) + پشتیبانی early-data («ed»)
                val rawPath = q["path"]?.takeIf { it.isNotBlank() } ?: "/"
                val ws = JSONObject().put("path", if (rawPath.startsWith("/")) rawPath else "/$rawPath")
                q["host"]?.takeIf { it.isNotBlank() }?.let {
                    ws.put("headers", JSONObject().put("Host", it))
                }
                // early-data: «ed=2048» در لینک = maxEarlyData + هدر استاندارد
                val ed = q["ed"]?.trim()?.toIntOrNull()
                if (ed != null && ed > 0) {
                    ws.put("maxEarlyData", ed)
                    ws.put("earlyDataHeaderName", q["earlyDataHeaderName"]?.takeIf { it.isNotBlank() } ?: "Sec-WebSocket-Protocol")
                }
                stream.put("network", "ws").put("wsSettings", ws)
            }
            "grpc" -> {
                val grpc = JSONObject().put(
                    "serviceName",
                    q["serviceName"]?.takeIf { it.isNotBlank() } ?: q["path"]?.takeIf { it.isNotBlank() } ?: ""
                )
                // v2.9.7: multiMode (لینک‌های mode=multi)
                if (q["mode"] == "multi") grpc.put("multiMode", true)
                stream.put("network", "grpc").put("grpcSettings", grpc)
            }
            "h2", "http" -> {
                val h2 = JSONObject().put("path", q["path"]?.takeIf { it.isNotBlank() } ?: "/")
                q["host"]?.takeIf { it.isNotBlank() }?.let {
                    h2.put("host", JSONArray(it.split(',').map { a -> a.trim() }.filter { a -> a.isNotEmpty() }))
                }
                stream.put("network", "h2").put("httpSettings", h2)
            }
            "httpupgrade" -> {
                val hu = JSONObject().put("path", q["path"]?.takeIf { it.isNotBlank() } ?: "/")
                q["host"]?.takeIf { it.isNotBlank() }?.let { hu.put("host", it) }
                stream.put("network", "httpupgrade").put("httpupgradeSettings", hu)
            }
            "xhttp", "splithttp" -> {
                val xh = JSONObject().put("path", q["path"]?.takeIf { it.isNotBlank() } ?: "/")
                q["host"]?.takeIf { it.isNotBlank() }?.let { xh.put("host", it) }
                // v2.9.7: mode لینک (auto/packet-up/stream-up/stream-one) پاس داده می‌شود
                q["mode"]?.takeIf { it.isNotBlank() }?.let { xh.put("mode", it) }
                stream.put("network", "xhttp").put("xhttpSettings", xh)
            }
            "tcp", "" -> {
                if (q["headerType"] == "http") {
                    val req = JSONObject()
                        .put("version", "1.1")
                        .put("method", "GET")
                        .put("path", JSONArray(listOf(q["path"]?.takeIf { it.isNotBlank() } ?: "/")))
                    q["host"]?.takeIf { it.isNotBlank() }?.let {
                        req.put("headers", JSONObject().put("Host", JSONArray(it.split(','))))
                    }
                    stream.put("network", "tcp").put(
                        "tcpSettings",
                        JSONObject().put("header", JSONObject().put("type", "http").put("request", req))
                    )
                } else {
                    stream.put("network", "tcp")
                }
            }
            else -> return null // kcp / quic unsupported
        }
        return stream
    }

    // ------------------------------------------------------------------
    // Full xray config
    // ------------------------------------------------------------------

    /**
     * Full xray config.
     *
     * تفاوت‌های سرعتی با نسخهٔ قدیمی (دلیل «کند بودن اپ نسبت به v2rayNG»):
     *  1) ماژول DNS با کش محلی + هِجِ UDP/53 — هر کوئری DNS قبلاً تا سرور می‌رفت
     *     و برمی‌گشت (یک RTT کامل به‌ازای هر دامنهٔ جدید!)؛ الان از کش محلی جواب
     *     می‌گیرد و فقط بار اول از مسیر پروکسی resolve می‌شود.
     *  2) queryStrategy=UseIPv4 — هیچ AAAA به اپ‌ها نمی‌رسد؛ پس هیچ سایتی روی
     *     IPv6 خرابِ مسیر گیر نمی‌کند و timeout نمی‌خورد (علت اصلی «کند باز شدن»).
     *  3) بستن QUIC (UDP/443) — مرورگر فوراً به HTTP/2 روی TCP برمی‌گردد که از
     *     دل تونل TCP بسیار سریع‌تر است؛ QUIC روی UDP-over-TCP همیشه سرکوب می‌شود.
     *
     * نسخهٔ ۲ — قابل انتخاب از تنظیمات:
     *  - stealth="strict": تیکه‌تیکه‌کردن TLS ClientHello (fragment) برای رد شدن
     *    از فیلترینگ سنگین — فقط روی TLS/Reality اعمال می‌شود و روی مسیرهای
     *    عادی هیچ تاثیری ندارد.
     *  - dnsMode: auto / cf (DoH کلودفلر) / google (DoH گوگل) / custom (IP دلخواه)
     *    — همیشه یک سرور سادهٔ پشتیبان هم در لیست هست تا اگر DoH از مسیر تونل
     *    جواب نداد، resolve هیچ‌وقت گیر نکند.
     */
    fun buildConfigJson(
        server: ParsedServer,
        blockQuic: Boolean = true,
        stealth: String = "normal",
        fragment: Boolean = false,
        dnsMode: String = "auto",
        dnsCustom: String = "",
        tgSocks: SocksUpstream? = null,
        tgOnly: Boolean = false,
        mux: Boolean = false,
        guardian: Set<String> = emptySet(),
        blockIr: Boolean = false,
        socksPort: Int = SOCKS_PORT,
        listenAll: Boolean = false,
        withHttpInbound: Boolean = false,
        minimal: Boolean = false,
    ): String {
        // v2.9 — حالت minimal (خودترمیم): اگر هسته با کانفیگ کامل بالا نیامد،
        // همهٔ قابلیت‌های اختیاری حذف می‌شوند تا هسته «حتماً» بالا بیاید.
        val effBlockQuic = if (minimal) false else blockQuic
        val effStealth = if (minimal) "normal" else stealth
        val effMux = if (minimal) false else mux
        // v2.29 — گاردین دیگر در کانفیگ حداقلی هم حذف نمی‌شود: قوانین گاردین همه
        // INLINE هستند (بدون geosite.dat) و هرگز عامل کرش هسته نبوده‌اند — حذفِ
        // بی‌سروصدا یعنی مسدودسازی بعد از خودترمیمی خاموش می‌شود (گزارش گاردین)
        val effGuardian = guardian
        val effFragment = if (minimal) false else fragment
        val listenAddr = if (listenAll) "0.0.0.0" else "127.0.0.1"
        val socksIn = JSONObject()
            .put("tag", "socks-in")
            .put("listen", listenAddr)
            .put("port", socksPort)
            .put("protocol", "socks")
            .put("settings", JSONObject().put("auth", "noauth").put("udp", true))
            .put(
                "sniffing",
                JSONObject().put("enabled", true).put("destOverride", JSONArray(listOf("http", "tls")))
            )

        // v2.7: ورودی HTTP لوکال — برای اشتراک نقطه اتصال و مرورگرها
        val httpIn = JSONObject()
            .put("tag", "http-in")
            .put("listen", listenAddr)
            .put("port", socksPort + 1)
            .put("protocol", "http")
            .put("settings", JSONObject())
            .put(
                "sniffing",
                JSONObject().put("enabled", true).put("destOverride", JSONArray(listOf("http", "tls")))
            )

        // حالت عادی: outbound سرور؛ حالت پروکسی تلگرام: outbound socks خام
        val proxy = if (tgSocks != null) socksUpstreamOutbound(tgSocks).put("tag", "proxy")
                    else server.outbound.put("tag", "proxy")
        // v2.9.7 — Fragment واقعی: در نسخه‌های قبل کلید «fragment» داخل streamSettings
        // گذاشته می‌شد که Xray آن را نادیده می‌گرفت (fragment صوری). مکانیزم درست
        // (همان الگوی v2rayNG): یک outbound آزاد freedom با settings.fragment و
        // sockopt.dialerProxy روی outbound اصلی.
        val wantFragment = !minimal && tgSocks == null &&
            (effFragment || effStealth == "strict")
        var fragmentOutbound: JSONObject? = null
        // v2.11: تونل تو‌در‌تو (WoW) — خروجی وایرگارد داخلی از دل خروجی بیرونی
        // می‌رود (همان الگوی dialerProxy که برای fragment داریم). با هسته‌های
        // جدید Xray واقعاً بالا می‌آید و تست واقعی تکلیفش را روشن می‌کند؛ اگر
        // هستهٔ دستگاه نپذیرد، کاندید مرد اعلام می‌شود و مسیر جایگزین می‌آید.
        var chainOutbound: JSONObject? = null
        if (server.protocol == "wireguard" && server.chain != null) {
            chainOutbound = server.chain.put("tag", "chain-out")
            proxy.put(
                "streamSettings",
                JSONObject().put("sockopt", JSONObject().put("dialerProxy", "chain-out"))
            )
        }
        // v2.9.9: تونل وایرگارد (wg://) — streamSettings/sockopt/mux/fragment
        // ندارند؛ outbound خام خودش کافی است (تست واقعی تأیید شده)
        if (tgSocks == null && server.protocol != "wireguard") {
            // بهینه‌سازی سرعت: حذف Nagle (tcpNoDelay) — دست‌دادن سریع‌تر و
            // تأخیر کمتر برای وب‌سوکت/CDN.
            // v2.32 — tcpFastOpen حذف شد: DPI اپراتورهای ایران بستهٔ دادهٔ TFO را
            // خیلی وقت‌ها بی‌صدا می‌اندازد؛ نتیجه «هندش گیر می‌کند» مخصوصاً روی
            // TLS/REALITY — کندی و مرگِ اتصال بدون هیچ پیام خطا. v2rayNG هم
            // پیش‌فرض TFO ندارد.
            val stream = proxy.optJSONObject("streamSettings") ?: JSONObject()
            // sockopt همیشه از نو ساخته می‌شود چون ParsedServer.outbound در جا
            // بازاستفاده می‌شود و بقایای dialerProxy ساخت قبلی باید پاک شوند
            val sock = JSONObject()
                .put("tcpNoDelay", true)
            val sec = stream.optString("security")
            if (wantFragment && (sec == "tls" || sec == "reality")) {
                // توجه: mux با dialerProxy سازگار نیست — وقتی fragment فعال است mux بی‌اثر می‌شود
                sock.put("dialerProxy", "fragment-out")
                fragmentOutbound = JSONObject()
                    .put("tag", "fragment-out")
                    .put("protocol", "freedom")
                    .put(
                        "settings",
                        JSONObject()
                            .put("domainStrategy", "AsIs")
                            .put(
                                "fragment",
                                JSONObject()
                                    .put("packets", "tlshello")
                                    .put("length", "100-200")
                                    .put("interval", "10-20")
                            )
                    )
            }
            stream.put("sockopt", sock)
            stream.remove("fragment") // کلید صوری نسخه‌های قدیمی — Xray آن را نمی‌فهمید
            proxy.put("streamSettings", stream)
            // v2.7: Multiplexer — چند استریم روی یک اتصال، بار handshake کمتر
            if (effMux && fragmentOutbound == null) {
                proxy.put(
                    "mux",
                    JSONObject().put("enabled", true).put("concurrency", 8)
                )
            } else {
                proxy.remove("mux") // بقایای ساخت قبلی هم پاک شود
            }
        }

        val direct = JSONObject().put("tag", "direct").put("protocol", "freedom").put("settings", JSONObject())
        val block = JSONObject().put("tag", "block").put("protocol", "blackhole").put("settings", JSONObject())
        // خروجی DNS: کوئری‌های هِج‌شدهٔ پورت ۵۳ را از ماژول DNS جواب می‌دهد
        val dnsOut = JSONObject().put("tag", "dns-out").put("protocol", "dns").put("settings", JSONObject())

        // ماژول DNS — سرورهای DNS از مسیر پروکسی resolve می‌شوند (دیدِ لوکیشن سرور) و جواب کش می‌شود.
        // آدرس‌های ساده: بدون outboundTag هم کوئری از اولین خروجی (proxy) می‌رود — سازگار با هر نسخهٔ Xray.
        // همیشه یک سرور سادهٔ پشتیبان آخر لیست هست تا resolve هیچ‌وقت گیر نکند.
        // حالت پروکسی تلگرام: کوئری‌های DNS مستقیم می‌روند (نه از تونل) — پس
        // رزولورهایی می‌خواهیم که در ایران هم جواب بدهند (شکن + گوگل پشتیبان)
        //
        // v3.1 — ریشهٔ سوم «متصل ولی سایت‌ها باز نمی‌شوند»: رزولور پیش‌فرض فقط
        //   plain UDP بود (8.8.8.8) و از دل خروجی رایگان پرسیده می‌شد؛ خیلی از
        //   خروجی‌های رایگان UDP را رد می‌کنند یا مفقود می‌کنند → resolve معلق.
        //   پیش‌فرض حالا DoH (TCP+TLS از دل تونل — روی هر خروجی زنده است) + پشتیبانِ
        //   plain؛ حالت‌های انتخابی کاربر (cf/google/custom) هم پشتیبانِ plain می‌گیرند.
        val dnsServers = if (tgOnly) {
            JSONArray().put("178.22.122.100").put("185.51.200.2").put("8.8.8.8")
        } else when (dnsMode) {
            "cf" -> JSONArray().put("https://1.1.1.1/dns-query").put("1.1.1.1").put("8.8.8.8")
            "google" -> JSONArray().put("https://8.8.8.8/dns-query").put("8.8.8.8").put("1.1.1.1")
            "custom" -> {
                val arr = JSONArray()
                val ip = dnsCustom.trim()
                if (ip.isNotEmpty()) arr.put(ip)
                arr.put("https://1.1.1.1/dns-query").put("8.8.8.8").put("1.1.1.1")
                arr
            }
            else -> JSONArray().put("https://1.1.1.1/dns-query").put("1.1.1.1").put("8.8.8.8")
        }
        val dns = JSONObject()
            .put("queryStrategy", "UseIPv4")
            .put("disableCache", false)
            .put("servers", dnsServers)

        val rules = JSONArray()
            // ۱) هِج DNS: همهٔ کوئری‌های پورت ۵۳ (UDP و TCP) از ماژول DNS محلی جواب می‌گیرند
            //    v3.1 — TCP هم افزوده شد: کوئری‌هایی که بعد از پاسخِ TC-bit یا سوختنِ UDP
            //    روی DNS-over-TCP می‌افتند قبلاً از تونل می‌رفتند و به UDP معلق می‌افتند
            .put(
                JSONObject().put("type", "field")
                    .put("inboundTag", JSONArray(listOf("socks-in")))
                    .put("port", 53).put("network", "tcp,udp")
                    .put("outboundTag", "dns-out")
            )
        if (effBlockQuic) {
            // ۲) بستن QUIC (UDP/443): مرورگر بلافاصله روی HTTP/2-TCP ادامه می‌دهد
            rules.put(
                JSONObject().put("type", "field")
                    .put("port", 443).put("network", "udp")
                    .put("outboundTag", "block")
            )
        }
        // v2.7: گاردین — مسدودسازی محتوا بر اساس دسته‌های انتخابی کاربر
        val guardianDomains = guardianRuleDomains(effGuardian)
        if (guardianDomains.isNotEmpty()) {
            rules.put(
                JSONObject().put("type", "field")
                    .put("domain", JSONArray(guardianDomains))
                    .put("outboundTag", "block")
            )
        }
        if (blockIr && !tgOnly && !minimal) {
            // v2.9.7 — «سایت‌های ایران، مستقیم»: دامنه‌های ایرانی + رنج‌های واقعی IP ایران
            // (دادهٔ RIPE) همگی INLINE — بدون هیچ geoip.dat که قبلاً هسته را CRASH می‌کرد.
            val irDomains = mutableListOf(
                "domain:ir", "domain:xn--mgba3a4f16a.ir", "domain:xn--mgba3a4fra.ir",
            )
            irDomains.addAll(IranRules.DOMAINS.map { "domain:$it" })
            rules.put(
                JSONObject().put("type", "field")
                    .put("domain", JSONArray(irDomains))
                    .put("outboundTag", "direct")
            )
            rules.put(
                JSONObject().put("type", "field")
                    .put("ip", JSONArray(IranRules.CIDRS))
                    .put("outboundTag", "direct")
            )
        }
        if (tgOnly) {
            // ۳) حالت پروکسی تلگرام (v2.4): فقط ترافیک MTProto (مقاصد IPِ دیتاسنترها)
            //    به پروکسی می‌رود. پروکسی MTProto از نظر پروتکل «فقط» جریان MTProto
            //    را می‌فهمد — HTTPS عادی (مثل صفحات وب core.telegram.org) داخلش
            //    garbage است و اتصال را قطع می‌کند؛ پس دامنه‌های تلگرام → مستقیم.
            rules.put(
                JSONObject().put("type", "field")
                    .put("domain", JSONArray(TG_DOMAINS))
                    .put("outboundTag", "direct")
            )
            rules.put(
                JSONObject().put("type", "field")
                    .put("ip", JSONArray(TG_IP_RANGES))
                    .put("outboundTag", "proxy")
            )
            // ۴) بقیهٔ ترافیک → مستقیم (اینترنت عادی گوشی)
            rules.put(
                JSONObject().put("type", "field").put("port", "0-65535").put("outboundTag", "direct")
            )
        } else {
            // ۳) بقیهٔ ترافیک → پروکسی
            rules.put(
                JSONObject().put("type", "field").put("port", "0-65535").put("outboundTag", "proxy")
            )
        }

        val inbounds = JSONArray().put(socksIn)
        if (withHttpInbound) inbounds.put(httpIn)

        val outbounds = JSONArray().put(proxy)
        fragmentOutbound?.let { outbounds.put(it) }
        chainOutbound?.let { outbounds.put(it) }
        outbounds.put(direct).put(block).put(dnsOut)

        val root = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("dns", dns)
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))

        return root.toString()
    }

    /**
     * v2.29 — زنجیرهٔ گاردین برای نشست‌های موتوردار (Psiphon/Tor/Masque/…).
     *
     * هستهٔ سبک «فقط فیلتر» بین tun2socks و سوکسِ موتور:
     *   TUN → سوکسِ این هسته (sniffing + قوانین گاردین) → سوکسِ موتور → اینترنت
     * DNS با رزولورهای در دسترسِ ایران مستقیم جواب می‌شود (الگوی tgOnly) تا
     * وابسته به پشتیبانی UDP سوکسِ موتور نباشد؛ بلاک‌کردن دامنه‌ها از راه
     * sniffingِ SNI انجام می‌شود — مستقل از مسیر DNS.
     */
    fun buildGuardianChainConfig(
        guardian: Set<String>,
        blockQuic: Boolean,
        socksPort: Int,
        upstreamPort: Int,
        listenAll: Boolean = false,
    ): String {
        val listenAddr = if (listenAll) "0.0.0.0" else "127.0.0.1"
        val socksIn = JSONObject()
            .put("tag", "socks-in")
            .put("listen", listenAddr)
            .put("port", socksPort)
            .put("protocol", "socks")
            .put("settings", JSONObject().put("auth", "noauth").put("udp", true))
            .put(
                "sniffing",
                JSONObject().put("enabled", true).put("destOverride", JSONArray(listOf("http", "tls")))
            )
        val proxy = socksUpstreamOutbound(SocksUpstream("127.0.0.1", upstreamPort)).put("tag", "proxy")
        // DNS مستقیم با رزولورهای در دسترسِ ایران — همان الگوی حالت پروکسی تلگرام
        val dnsServers = JSONArray()
            .put(JSONObject().put("address", "178.22.122.100").put("outboundTag", "direct"))
            .put(JSONObject().put("address", "185.51.200.2").put("outboundTag", "direct"))
            .put(JSONObject().put("address", "8.8.8.8").put("outboundTag", "direct"))
        val dns = JSONObject()
            .put("queryStrategy", "UseIPv4")
            .put("disableCache", false)
            .put("servers", dnsServers)
        val rules = JSONArray()
            // هِج DNS: کوئری‌های پورت ۵۳ (UDP و TCP) از ماژول DNS محلی جواب می‌گیرند
            // v3.1 — TCP هم افزوده شد (همان دلیلِ کانفیگ اصلی)
            .put(
                JSONObject().put("type", "field")
                    .put("inboundTag", JSONArray(listOf("socks-in")))
                    .put("port", 53).put("network", "tcp,udp")
                    .put("outboundTag", "dns-out")
            )
        if (blockQuic) {
            // بستن QUIC (UDP/443) — مرورگر روی HTTP/2-TCP ادامه می‌دهد و SNI دیده می‌شود
            rules.put(
                JSONObject().put("type", "field")
                    .put("port", 443).put("network", "udp")
                    .put("outboundTag", "block")
            )
        }
        val guardianDomains = guardianRuleDomains(guardian)
        if (guardianDomains.isNotEmpty()) {
            rules.put(
                JSONObject().put("type", "field")
                    .put("domain", JSONArray(guardianDomains))
                    .put("outboundTag", "block")
            )
        }
        // بقیهٔ ترافیک → از دل موتور
        rules.put(
            JSONObject().put("type", "field").put("port", "0-65535").put("outboundTag", "proxy")
        )
        val direct = JSONObject().put("tag", "direct").put("protocol", "freedom").put("settings", JSONObject())
        val block = JSONObject().put("tag", "block").put("protocol", "blackhole").put("settings", JSONObject())
        val dnsOut = JSONObject().put("tag", "dns-out").put("protocol", "dns").put("settings", JSONObject())
        val root = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("dns", dns)
            .put("inbounds", JSONArray().put(socksIn))
            .put("outbounds", JSONArray().put(proxy).put(direct).put(block).put(dnsOut))
            .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))
        return root.toString()
    }

    /**
     * v2.9 — ریشهٔ باگ «هیچ کانفیگی وصل نمی‌شه»:
     * باینری Xray اندروید فایل geosite.dat ندارد و اگر قانونی مثل
     * geosite:category-ads-all در کانفیگ باشد، هسته در همان ابتدا CRASH می‌کند
     * (failed to load geosite > geosite.dat: no such file) — پس هر اتصالی شکست
     * می‌خورد. حالا همهٔ دسته‌های گاردین با لیست دامنهٔ INLINE ساخته می‌شوند؛
     * هیچ وابستگی به geosite/geoip دیگر در کل کانفیگ وجود ندارد.
     */
    private fun guardianRuleDomains(cats: Set<String>): List<String> {
        val out = mutableListOf<String>()
        if ("ads" in cats) out.addAll(
            listOf(
                "domain:doubleclick.net", "domain:googlesyndication.com",
                "domain:googleadservices.com", "domain:adservice.google.com",
                "domain:admob.com", "domain:ads.yahoo.com", "domain:advertising.com",
                "domain:adnxs.com", "domain:adsrvr.org", "domain:pubmatic.com",
                "domain:rubiconproject.com", "domain:openx.net", "domain:criteo.com",
                "domain:criteo.net", "domain:taboola.com", "domain:outbrain.com",
                "domain:casalemedia.com", "domain:bidswitch.net", "domain:sharethrough.com",
                "domain:smartadserver.com", "domain:teads.tv", "domain:yieldmo.com",
                "domain:33across.com", "domain:moatads.com", "domain:amazon-adsystem.com",
                "domain:adcolony.com", "domain:applovin.com", "domain:mopub.com",
                "domain:ironsrc.com", "domain:chartboost.com", "domain:vungle.com",
                "domain:startapp.com", "domain:inmobi.com", "domain:unityads.unity3d.com",
                "domain:appsflyer.com", "domain:adjust.com", "domain:kochava.com",
                "domain:branch.io", "domain:zedo.com", "domain:ads-twitter.com",
                "domain:analytics.tiktok.com", "domain:ads.linkedin.com",
            )
        )
        if ("trackers" in cats) out.addAll(
            listOf(
                "domain:google-analytics.com", "domain:googletagmanager.com",
                "domain:analytics.google.com", "domain:doubleclick.net",
                "domain:hotjar.com", "domain:mixpanel.com", "domain:scorecardresearch.com",
                "domain:quantserve.com", "domain:segment.io", "domain:segment.com",
                "domain:amplitude.com", "domain:fullstory.com", "domain:clarity.ms",
                "domain:crashlytics.com", "domain:matomo.cloud", "domain:mouseflow.com",
                "domain:luckyorange.com", "domain:crazyegg.com",
            )
        )
        if ("adult" in cats) out.addAll(
            listOf(
                "domain:pornhub.com", "domain:xvideos.com", "domain:xnxx.com",
                "domain:xhamster.com", "domain:redtube.com", "domain:youporn.com",
                "domain:tube8.com", "domain:spankbang.com", "domain:youjizz.com",
                "domain:chaturbate.com", "domain:livejasmin.com", "domain:bongacams.com",
                "domain:stripchat.com", "domain:camsoda.com", "domain:onlyfans.com",
                "domain:brazzers.com", "domain:cam4.com", "domain:camfrog.com",
                "domain:hclips.com", "domain:hdzog.com", "domain:hotmovs.com",
                "domain:txxx.com", "domain:upornia.com", "domain:vjav.com",
                // v2.29 — پوشش بیشتر سایت‌های پورن پرترافیک (همه INLINE)
                "domain:eporner.com", "domain:missav.com", "domain:porndoe.com",
                "domain:pornone.com", "domain:daftsex.com", "domain:grabhentai.com",
            )
        )
        if ("yt" in cats) out.addAll(listOf("domain:youtube.com", "domain:ytimg.com", "domain:youtu.be", "domain:googlevideo.com"))
        if ("gambling" in cats) out.addAll(
            listOf(
                "domain:bet365.com", "domain:betfair.com", "domain:williamhill.com",
                "domain:betway.com", "domain:1xbet.com", "domain:pokerstars.com",
                "domain:partypoker.com", "domain:888.com", "domain:casino.com",
                "domain:unibet.com", "domain:bwin.com", "domain:parimatch.com",
                "domain:leonbets.com", "domain:melbet.com", "domain:pin-up.casino",
            )
        )
        if ("gov" in cats) out.addAll(listOf("domain:gov.ir", "domain:dolat.ir", "domain:president.ir"))
        if ("pay" in cats) out.addAll(listOf("domain:paypal.com", "domain:stripe.com", "domain:coinbase.com"))
        if ("social" in cats) out.addAll(
            listOf(
                "domain:instagram.com", "domain:facebook.com", "domain:twitter.com",
                "domain:x.com", "domain:tiktok.com", "domain:snapchat.com",
            )
        )
        if ("crypto" in cats) out.addAll(
            listOf(
                "domain:binance.com", "domain:coinbase.com", "domain:kraken.com",
                "domain:kucoin.com", "domain:okx.com", "domain:bybit.com",
                "domain:bitfinex.com", "domain:bithumb.com", "domain:coinex.com",
                "domain:nobitex.ir", "domain:wallex.ir", "domain:tabdeal.org",
            )
        )
        if ("fake" in cats) out.addAll(listOf("domain:infowars.com", "domain:brighteon.com"))
        return out
    }

    /**
     * رنج‌های IP دیتاسنترها/CDN تلگرام (نسخهٔ ۲٫۳٫۱) — برای روتینگ حالت پروکسی تلگرام.
     * منبع: لیست‌های رسمی/شناخته‌شدهٔ مسیریابی تلگرام (IPv4 + IPv6).
     */
    private val TG_IP_RANGES = listOf(
        "91.108.4.0/22", "91.108.8.0/22", "91.108.12.0/22", "91.108.16.0/22",
        "91.108.20.0/22", "91.108.56.0/22", "149.154.160.0/20", "95.161.64.0/20",
        "91.105.192.0/23", "185.76.151.0/24",
        "2001:67c:4e8::/48", "2001:b28:f23c::/48", "2001:b28:f23d::/48",
        "2001:b28:f23f::/48", "2a0a:f280::/32",
    )

    /** دامنه‌های تلگرام — با sniffing (http/tls) از SNI درمی‌آیند. */
    private val TG_DOMAINS = listOf(
        "domain:telegram.org", "domain:cdn-telegram.org", "domain:t.me",
        "domain:telegram.me", "domain:telesco.pe", "domain:telegra.ph",
        "domain:graph.org", "domain:tdesktop.com",
    )

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    /**
     * Outbound آمادهٔ socks برای آپ‌استریم تلگرام (نسخهٔ ۲٫۱) —
     * { protocol: "socks", settings: { servers: [{ address, port, users: [{user, pass}] }] } }
     * بدون user/pass یعنی socks بدون احراز هویت.
     */
    fun socksUpstreamOutbound(u: SocksUpstream): JSONObject {
        val srv = JSONObject().put("address", u.address).put("port", u.port)
        if (u.user.isNotBlank()) {
            srv.put(
                "users",
                JSONArray().put(JSONObject().put("user", u.user).put("pass", u.pass).put("level", 0))
            )
        }
        return JSONObject()
            .put("protocol", "socks")
            .put("settings", JSONObject().put("servers", JSONArray().put(srv)))
    }

    private fun splitFragment(rest: String): Pair<String, String?> {
        val i = rest.indexOf('#')
        return if (i >= 0) rest.substring(0, i) to rest.substring(i + 1) else rest to null
    }

    private fun parseQuery(q: String): Map<String, String> {
        if (q.isBlank()) return emptyMap()
        return q.split('&').mapNotNull { p ->
            val i = p.indexOf('=')
            if (i <= 0) null
            else try {
                URLDecoder.decode(p.substring(0, i), "UTF-8") to
                    URLDecoder.decode(p.substring(i + 1), "UTF-8")
            } catch (t: Throwable) {
                null
            }
        }.toMap()
    }

    /** Bracket-aware host:port splitter (handles IPv6). */
    private fun splitHostPort(hp: String): Pair<String, Int>? {
        val s = hp.trim()
        if (s.startsWith("[")) {
            val close = s.indexOf(']')
            if (close < 0) return null
            val host = s.substring(1, close)
            val portPart = s.substring(close + 1).removePrefix(":")
            val port = portPart.toIntOrNull() ?: return null
            return host to port
        }
        val i = s.lastIndexOf(':')
        if (i <= 0) return null
        val port = s.substring(i + 1).toIntOrNull() ?: return null
        return s.substring(0, i) to port
    }

    /** Tolerant base64: url-safe or standard, with or without padding. */
    private fun b64Decode(input: String): ByteArray {
        var s = input.trim().replace('-', '+').replace('_', '/').replace("\n", "").replace("\r", "")
        val pad = (4 - s.length % 4) % 4
        s += "=".repeat(pad)
        return try {
            Base64.decode(s, Base64.DEFAULT)
        } catch (t: Throwable) {
            Base64.decode(s, Base64.URL_SAFE)
        }
    }
}
