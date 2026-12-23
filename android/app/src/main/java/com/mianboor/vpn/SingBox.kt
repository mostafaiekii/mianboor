package com.mianboor.vpn

import android.content.Context
import android.util.Log
import java.io.File
import java.net.URLDecoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * ── هستهٔ دوم اپ: sing-box (v2.33.0) ──
 *
 * پروتکل‌هایی که Xray-core ندارد و با هستهٔ sing-box واقعاً اجرا می‌شوند:
 *   Hysteria2 (QUIC)، TUIC v5، AnyTLS، NaiveProxy، Snell، ShadowTLS،
 *   SSH Tunnel، SOCKS5، HTTP CONNECT.
 *
 * قرارداد همان همیشگی است: هر کانفیگ → یک هستهٔ موقت روی سوکس۵ لوکالِ
 * 127.0.0.1:PORT → بقیهٔ مسیر اپ (TUN + hev + تأیید ترافیک واقعی) بدون تغییر
 * به همان سوکس پل می‌زند. هیچ پروتکل فعلی حذف یا تغییر نمی‌کند.
 *
 * OpenVPN / OpenConnect / Tailscale هم در هستهٔ sing-box 1.14 پشتیبانی
 * Client دارند، ولی هیچ‌کدام منبع عمومیِ بدون اعتبارنامه ندارند (اکانت/
 * کلید/فایل ovpn شخصی لازم دارند) — به‌عنوان «سازگار با هسته، بدون کانفیگ
 * عمومی رایگان» گزارش می‌شوند و در این نسخه ورودی ندارند. Mieru هم از
 * sing-box 1.13 به بعد حذف شده و با این هسته قابل اجرا نیست.
 */
object SingBox {

    private const val TAG = "SingBox"

    /** پروتکل‌هایی که با هستهٔ sing-box اجرا می‌شوند (نه Xray). */
    val PROTOCOLS = setOf(
        "hysteria2", "tuic", "anytls", "naive", "snell", "ssh", "shadowtls", "socks", "http",
    )

    fun isSingBoxProtocol(p: String): Boolean = p in PROTOCOLS

    private fun b64d(s: String): String = runCatching {
        String(java.util.Base64.getMimeDecoder().decode(s), Charsets.UTF_8)
    }.getOrDefault(s)

    /** query string → map با کلیدهای lowercase */
    private fun queryOf(qs: String): Map<String, String> = buildMap {
        for (kv in qs.split('&')) {
            val i = kv.indexOf('=')
            if (i > 0) {
                put(kv.substring(0, i).lowercase(), runCatching { URLDecoder.decode(kv.substring(i + 1), "UTF-8") }.getOrDefault(kv.substring(i + 1)))
            } else if (kv.isNotBlank()) {
                put(kv.lowercase(), "")
            }
        }
    }

    private fun splitHostPort(hp: String): Pair<String, Int>? {
        val clean = hp.trim().trimEnd('/')
        val i = clean.lastIndexOf(':')
        if (i <= 0) return null
        val host = clean.substring(0, i).removeSurrounding("[", "]")
        val port = clean.substring(i + 1).filter { it.isDigit() }.toIntOrNull() ?: return null
        if (host.isBlank() || port <= 0 || port > 65535) return null
        return host to port
    }

    private fun tlsBlock(
        serverHost: String,
        sni: String?,
        insecure: Boolean,
        fingerprint: String? = null,
        alpn: List<String>? = null,
        pbk: String? = null,
        sid: String? = null,
    ): JSONObject {
        val t = JSONObject().put("enabled", true).put("insecure", insecure)
        t.put("server_name", sni?.takeIf { it.isNotBlank() } ?: serverHost)
        if (!fingerprint.isNullOrBlank()) {
            t.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
        }
        if (!alpn.isNullOrEmpty()) t.put("alpn", JSONArray(alpn))
        if (!pbk.isNullOrBlank()) {
            t.put("reality", JSONObject().put("enabled", true).put("public_key", pbk).put("short_id", sid ?: ""))
        }
        return t
    }

    /**
     * لینک‌های سهم جدید → خروجی (outbound) sing-box؛ null = قابل ساخت نیست.
     * فقط اسکیماهای شناخته‌شده را می‌گیرد — بقیه توسط XrayConfigBuilder پارس می‌شوند.
     */
    fun parseOutbound(link: String): JSONObject? {
        val raw = link.trim()
        val scheme = raw.substringBefore("://").lowercase()
        var rest = raw.substringAfter("://", "")
        val hashIdx = rest.indexOf('#')
        if (hashIdx >= 0) {
            rest = rest.substring(0, hashIdx)
        }
        return when (scheme) {
            "hysteria2", "hy2" -> parseHysteria2(rest)
            "tuic" -> parseTuic(rest)
            "anytls" -> parseAnytls(rest)
            "naive", "naive+https" -> parseNaive(rest)
            "snell" -> parseSnell(rest)
            "ssh" -> parseSsh(rest)
            "shadowtls" -> parseShadowTls(rest)
            "socks", "socks5" -> parseSocks(rest)
            "http" -> parseHttp(rest)
            else -> null
        }
    }

    private fun parseHysteria2(rest: String): JSONObject? {
        var body = rest
        var q: Map<String, String> = emptyMap()
        val qi = body.indexOf('?')
        if (qi >= 0) { q = queryOf(body.substring(qi + 1)); body = body.substring(0, qi) }
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val password = runCatching { URLDecoder.decode(body.substring(0, at), "UTF-8") }.getOrDefault(body.substring(0, at))
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val ob = JSONObject()
            .put("type", "hysteria2")
            .put("server", host)
            .put("server_port", port)
            .put("password", password)
        val obfs = q["obfs"]
        if (!obfs.isNullOrBlank() && obfs != "none") {
            ob.put("obfs", JSONObject().put("type", obfs).put("password", q["obfs-password"] ?: ""))
        }
        ob.put("tls", tlsBlock(host, q["sni"], q["insecure"] in setOf("1", "true")))
        return ob
    }

    private fun parseTuic(rest: String): JSONObject? {
        var body = rest
        var q: Map<String, String> = emptyMap()
        val qi = body.indexOf('?')
        if (qi >= 0) { q = queryOf(body.substring(qi + 1)); body = body.substring(0, qi) }
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val ui = body.substring(0, at)
        val sep = ui.indexOf(':')
        val uuid = if (sep > 0) ui.substring(0, sep) else ui
        val password = if (sep > 0) runCatching { URLDecoder.decode(ui.substring(sep + 1), "UTF-8") }.getOrDefault(ui.substring(sep + 1)) else ""
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val ob = JSONObject()
            .put("type", "tuic")
            .put("server", host)
            .put("server_port", port)
            .put("uuid", uuid)
            .put("password", password)
            .put("congestion_control", q["congestion_control"]?.takeIf { it.isNotBlank() } ?: "bbr")
            .put("udp_relay_mode", q["udp_relay_mode"]?.takeIf { it.isNotBlank() } ?: "native")
        ob.put(
            "tls",
            tlsBlock(
                host,
                q["sni"],
                q["allow_insecure"] in setOf("1", "true") || q["insecure"] in setOf("1", "true"),
                alpn = (q["alpn"] ?: "h3").split(',').map { it.trim() }.filter { it.isNotEmpty() },
            ),
        )
        return ob
    }

    private fun parseAnytls(rest: String): JSONObject? {
        var body = rest
        var q: Map<String, String> = emptyMap()
        val qi = body.indexOf('?')
        if (qi >= 0) { q = queryOf(body.substring(qi + 1)); body = body.substring(0, qi) }
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val password = runCatching { URLDecoder.decode(body.substring(0, at), "UTF-8") }.getOrDefault(body.substring(0, at))
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val ob = JSONObject()
            .put("type", "anytls")
            .put("server", host)
            .put("server_port", port)
            .put("password", password)
        ob.put("tls", tlsBlock(host, q["sni"], q["insecure"] in setOf("1", "true")))
        return ob
    }

    private fun parseNaive(rest: String): JSONObject? {
        var body = rest
        var q: Map<String, String> = emptyMap()
        val qi = body.indexOf('?')
        if (qi >= 0) { q = queryOf(body.substring(qi + 1)); body = body.substring(0, qi) }
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val ui = body.substring(0, at)
        val sep = ui.indexOf(':')
        if (sep <= 0) return null
        val user = runCatching { URLDecoder.decode(ui.substring(0, sep), "UTF-8") }.getOrDefault(ui.substring(0, sep))
        val pass = runCatching { URLDecoder.decode(ui.substring(sep + 1), "UTF-8") }.getOrDefault(ui.substring(sep + 1))
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val ob = JSONObject()
            .put("type", "naive")
            .put("server", host)
            .put("server_port", port)
            .put("username", user)
            .put("password", pass)
        // naive روی TLS با insecure پشتیبانی نمی‌شود — فقط server_name
        ob.put("tls", tlsBlock(host, q["sni"], insecure = false))
        return ob
    }

    private fun parseSnell(rest: String): JSONObject? {
        var body = rest
        var q: Map<String, String> = emptyMap()
        val qi = body.indexOf('?')
        if (qi >= 0) { q = queryOf(body.substring(qi + 1)); body = body.substring(0, qi) }
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val psk = runCatching { URLDecoder.decode(body.substring(0, at), "UTF-8") }.getOrDefault(body.substring(0, at))
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val ob = JSONObject()
            .put("type", "snell")
            .put("server", host)
            .put("server_port", port)
            .put("psk", psk)
            .put("version", q["version"]?.toIntOrNull() ?: 4)
        q["obfs"]?.takeIf { it.isNotBlank() && it != "none" }?.let {
            ob.put("obfs_mode", it)
            ob.put("obfs_host", q["obfs-host"] ?: "")
        }
        return ob
    }

    private fun parseSsh(rest: String): JSONObject? {
        var body = rest
        val qi = body.indexOf('?')
        if (qi >= 0) body = body.substring(0, qi)
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val ui = body.substring(0, at)
        val sep = ui.indexOf(':')
        val user = if (sep > 0) runCatching { URLDecoder.decode(ui.substring(0, sep), "UTF-8") }.getOrDefault(ui.substring(0, sep)) else "root"
        val password = if (sep > 0) runCatching { URLDecoder.decode(ui.substring(sep + 1), "UTF-8") }.getOrDefault(ui.substring(sep + 1)) else ""
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val ob = JSONObject()
            .put("type", "ssh")
            .put("server", host)
            .put("server_port", port)
            .put("user", user)
        if (password.isNotBlank()) ob.put("password", password)
        return ob
    }

    private fun parseShadowTls(rest: String): JSONObject? {
        var body = rest
        var q: Map<String, String> = emptyMap()
        val qi = body.indexOf('?')
        if (qi >= 0) { q = queryOf(body.substring(qi + 1)); body = body.substring(0, qi) }
        val at = body.lastIndexOf('@')
        if (at <= 0) return null
        val stlsPass = runCatching { URLDecoder.decode(body.substring(0, at), "UTF-8") }.getOrDefault(body.substring(0, at))
        val (host, port) = splitHostPort(body.substring(at + 1)) ?: return null
        val method = q["ss-method"] ?: q["method"] ?: return null
        val ssPass = q["ss-pass"] ?: q["password2"] ?: return null
        // shadowtls پوستهٔ TLS است؛ سایه‌سوکس داخلش مسیر واقعی را می‌سازد
        return JSONObject()
            .put("type", "shadowtls")
            .put("server", host)
            .put("server_port", port)
            .put("version", q["version"]?.toIntOrNull() ?: 3)
            .put("password", stlsPass)
            .put(
                "tls",
                JSONObject().put("enabled", true).put("insecure", q["insecure"] in setOf("1", "true")),
            )
            .put("_inner", JSONObject().put("method", method).put("password", ssPass))
    }

    private fun parseSocks(rest: String): JSONObject? {
        var body = rest
        val qi = body.indexOf('?')
        if (qi >= 0) body = body.substring(0, qi)
        val at = body.lastIndexOf('@')
        val ui: String
        val hp: String
        if (at > 0) {
            ui = body.substring(0, at)
            hp = body.substring(at + 1)
        } else {
            // کل بدنه base64(method-less socks) هم می‌تواند باشد — فقط host:port می‌پذیریم
            val decoded = b64d(body)
            ui = ""
            hp = if (decoded.contains('@')) decoded.substringAfter('@') else body
        }
        val (host, port) = splitHostPort(hp) ?: return null
        val ob = JSONObject()
            .put("type", "socks")
            .put("version", "5")
            .put("server", host)
            .put("server_port", port)
        if (ui.isNotBlank()) {
            val sep = ui.indexOf(':')
            if (sep > 0) {
                ob.put("username", runCatching { URLDecoder.decode(ui.substring(0, sep), "UTF-8") }.getOrDefault(ui.substring(0, sep)))
                ob.put("password", runCatching { URLDecoder.decode(ui.substring(sep + 1), "UTF-8") }.getOrDefault(ui.substring(sep + 1)))
            }
        }
        return ob
    }

    private fun parseHttp(rest: String): JSONObject? {
        var body = rest
        val qi = body.indexOf('?')
        if (qi >= 0) body = body.substring(0, qi)
        val at = body.lastIndexOf('@')
        val ui: String
        val hp: String
        if (at > 0) {
            ui = body.substring(0, at)
            hp = body.substring(at + 1)
        } else {
            ui = ""
            hp = body
        }
        val (host, port) = splitHostPort(hp) ?: return null
        val ob = JSONObject()
            .put("type", "http")
            .put("server", host)
            .put("server_port", port)
        if (ui.isNotBlank()) {
            val sep = ui.indexOf(':')
            if (sep > 0) {
                ob.put("username", runCatching { URLDecoder.decode(ui.substring(0, sep), "UTF-8") }.getOrDefault(ui.substring(0, sep)))
                ob.put("password", runCatching { URLDecoder.decode(ui.substring(sep + 1), "UTF-8") }.getOrDefault(ui.substring(sep + 1)))
            }
        }
        return ob
    }

    /**
     * کانفیگ کامل sing-box: سوکس۵ لوکال روی [socksPort] + خروجی واقعی کانفیگ.
     * null = کانفیگ قابل ساخت نیست (پروتکل ناشناخته/فیلدهای ناقص).
     */
    fun buildConfig(link: String, socksPort: Int): String? {
        val ob = parseOutbound(link) ?: return null
        val outbounds = JSONArray()
        // shadowtls → پوسته + سایه‌سوکسِ داخلش زنجیر می‌شوند
        val inner = ob.optJSONObject("_inner")
        if (inner != null) {
            ob.remove("_inner")
            ob.put("tag", "st-shell")
            outbounds.put(ob)
            outbounds.put(
                JSONObject()
                    .put("type", "shadowsocks")
                    .put("tag", "out")
                    .put("method", inner.optString("method"))
                    .put("password", inner.optString("password"))
                    .put("detour", "st-shell"),
            )
        } else {
            ob.put("tag", "out")
            outbounds.put(ob)
        }
        val cfg = JSONObject()
            .put(
                "log",
                JSONObject().put("level", "error"),
            )
            .put(
                "inbounds",
                JSONArray().put(
                    JSONObject()
                        .put("type", "socks")
                        .put("tag", "in")
                        .put("listen", "127.0.0.1")
                        .put("listen_port", socksPort),
                ),
            )
            .put("outbounds", outbounds)
            .put("route", JSONObject().put("final", "out"))
        return cfg.toString()
    }

    /**
     * هستهٔ sing-box را با این کانفیگ روی پورت داده‌شده بالا می‌آورد.
     * ورودی از /dev/null ریدایرکت می‌شود (قرارداد همهٔ موتورها — درس v2.16.0)؛
     * خروجی مصرف می‌شود تا پipe پر نکند. تأیید ترافیک واقعی با RealPing است.
     */
    fun start(ctx: Context, link: String, socksPort: Int): Process? {
        val bin = File(ctx.applicationInfo.nativeLibraryDir, "libsingbox.so")
        if (!bin.exists()) {
            Log.e(TAG, "libsingbox.so missing")
            return null
        }
        val conf = buildConfig(link, socksPort) ?: return null
        return try {
            val confFile = File(ctx.cacheDir, "singbox_$socksPort.json")
            confFile.writeText(conf)
            val proc = ProcessBuilder(bin.absolutePath, "run", "-c", confFile.absolutePath)
                .redirectErrorStream(true)
                .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
                .start()
            Thread {
                runCatching { proc.inputStream.bufferedReader().forEachLine { } }
            }.apply { isDaemon = true }.start()
            proc
        } catch (t: Throwable) {
            Log.e(TAG, "singbox exec failed: ${t.message}")
            null
        }
    }
}
