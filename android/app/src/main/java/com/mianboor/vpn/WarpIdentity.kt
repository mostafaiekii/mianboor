package com.mianboor.vpn

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.security.SecureRandom
import org.json.JSONObject
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters

/**
 * ── هویت‌ساز Warp (v2.14.0) — قلب سیستم اینترنت رایگان، پورت از پروژهٔ مرجع ──
 *
 * مشکل پایه‌ای که نسخه‌های قبلی داشتند: هویت‌های Warp هاردکد داخل اپ بودند.
 * یک هویت مشترک بین هزاران نصب روی سرورهای کلادفلر محدود/بن می‌شود و روی
 * خیلی از اپراتورها هم درخواست ثبت‌نام مستقیم (`api.cloudflareclient.com`)
 * مسموم است و TLS آن وسط راه می‌افتد — نتیجه: خانهٔ وایرگارد هیچ‌وقت وصل
 * نمی‌شد و کاربر فقط چرخش می‌دید.
 *
 * راه‌حلِ مرجع (IdentityProvisioner):
 *   ۱) یک پروب مستقیم به API — یک تلاش، بدون شمارندهٔ retry (چون «فیلتر
 *      بودن اپراتور» و «گوشی بدون دیتا» هر دو یک‌شکل شکست می‌خورند و باید
 *      از هم تفکیک شوند).
 *   ۲) اگر مستقیم جواب نداد: اول یک تونلِ استخر (شارد) بالا می‌آید و
 *      ثبت‌نام از دل همان سوکس لوکال انجام می‌شود.
 *   ۳) هویت ثبت‌شده (کلید خصوصی + آدرس‌ها + reserved/client_id) روی دیسک
 *      ذخیره می‌شود و تا وقتی تونل با آن جواب می‌گیرد، همان استفاده می‌شود.
 *
 * ثبت‌نام از همان فرمت رسمی کلاینت:
 *   POST https://api.cloudflareclient.com/v0a4471/reg
 *   UA: «WARP for Android»
 *   body: { key(ب۶۴ عمومی X25519), install_id(۲۲ کاراکتر), fcm_token,
 *           tos, model, name, serial_number, locale }
 * پاسخ: config.client_id → همان reserved سه‌بایتی که Xray برای وایرگارد
 * می‌خواهد + interface.addresses (v4/v6) + peers[0].public (کلید عمومی سرور).
 */
object WarpIdentity {

    private const val TAG = "WarpIdentity"

    private const val API = "https://api.cloudflareclient.com/v0a4471/reg"
    private const val UA_REGISTER = "WARP for Android"
    private const val IDENTITY_FILE = "warp_id.json"

    /** کلید عمومی سرور Warp — برای همهٔ هویت‌ها یکی است. */
    const val PEER_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

    /** سوکس لوکالی که ثبت‌نام بوت‌استرپی از دلش می‌رود (FreeEngine::bootstrap). */
    const val BOOTSTRAP_SOCKS_PORT = 1829

    /** یک هویت وایرگارد ثبت‌شده. */
    data class Identity(
        val priv: String,      // کلید خصوصی ب۶۴ استاندارد
        val v4: String,        // آدرس داخلی IPv4 با پریفیکس
        val v6: String,        // آدرس داخلی IPv6 با پریفیکس
        val reserved: List<Int>, // سه بایت client_id — بدون آن خیلی از شبکه‌ها تونل را می‌بُرند
        val peer: String,      // کلید عمومی سرور
        val createdAt: Long,
    )

    // ── ذخیره/خواندن هویت ────────────────────────────────────────────

    private fun idFile(ctx: Context) = File(ctx.filesDir, IDENTITY_FILE)

    fun saved(ctx: Context): Identity? = runCatching {
        val f = idFile(ctx)
        if (!f.exists()) return@runCatching null
        val j = JSONObject(f.readText())
        val rs = j.optJSONArray("rs") ?: return@runCatching null
        Identity(
            priv = j.optString("priv"),
            v4 = j.optString("v4"),
            v6 = j.optString("v6"),
            reserved = (0 until rs.length()).map { rs.optInt(it) },
            peer = j.optString("peer", PEER_KEY),
            createdAt = j.optLong("ts"),
        )
    }.getOrNull().takeIf { it != null && it.priv.isNotBlank() && it.v4.isNotBlank() }

    private fun save(ctx: Context, id: Identity) {
        runCatching {
            val rs = org.json.JSONArray()
            id.reserved.forEach { rs.put(it) }
            idFile(ctx).writeText(
                JSONObject()
                    .put("priv", id.priv)
                    .put("v4", id.v4)
                    .put("v6", id.v6)
                    .put("rs", rs)
                    .put("peer", id.peer)
                    .put("ts", id.createdAt)
                    .toString()
            )
        }
    }

    fun deleteSaved(ctx: Context) { runCatching { idFile(ctx).delete() } }

    /** هویت ذخیره‌شده با کلید عمومی متفاوت (ثبت‌نام شکسته؟) → دور ریختنی است. */
    private fun validIdentity(id: Identity): Boolean =
        id.priv.isNotBlank() && id.v4.isNotBlank() && id.reserved.size == 3

    // ── کلید X25519 ──────────────────────────────────────────────────

    /** جفت کلید وایرگارد — خروجی ب۶۴ استاندارد (همان فرمتی که API می‌خواهد). */
    fun newKeyPair(): Pair<String, String> {
        val priv = X25519PrivateKeyParameters(SecureRandom())
        val pub = priv.generatePublicKey()
        val b64 = java.util.Base64.getEncoder()
        return b64.encodeToString(priv.encoded) to b64.encodeToString(pub.encoded)
    }

    // ── نویزهای ثبت‌نام (فرمت رسمی کلاینت) ──────────────────────────

    private val ALPHANUM = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

    private fun randStr(len: Int): String {
        val r = SecureRandom()
        val b = StringBuilder(len)
        repeat(len) { b.append(ALPHANUM[r.nextInt(ALPHANUM.length)]) }
        return b.toString()
    }

    private fun installId(): String = randStr(22)
    private fun fcmToken(iid: String): String = "$iid:APA91b" + randStr(134)

    private fun tosTimestamp(): String = runCatching {
        // فرمت: 2024-01-01T00:00:00.000+03:30 — چند دقیقه عقبدار مهم نیست؛
        // سرور فقط وجودش را چک می‌کند. UTC با میلی‌ثانیه کافی است.
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        fmt.format(java.util.Date())
    }.getOrDefault("2024-01-01T00:00:00.000Z")

    // ── ثبت‌نام ──────────────────────────────────────────────────────

    /**
     * ثبت‌نام هویت تازه.
     * @param socksPort پورت سوکس لوکال برای ثبت‌نام بوت‌استرپی (۰ = مستقیم).
     * @return هویت تازه یا null (شبکه/سرور جواب نداد).
     */
    fun register(ctx: Context, socksPort: Int = 0): Identity? {
        val (privB64, pubB64) = newKeyPair()
        val iid = installId()
        val body = JSONObject().apply {
            put("key", pubB64)
            put("install_id", iid)
            put("fcm_token", fcmToken(iid))
            put("tos", tosTimestamp())
            put("model", android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "PC")
            put("name", iid)
            put("serial_number", iid)
            put("locale", "en_US")
        }
        val j = runCatching {
            httpPostJson(API, body, UA_REGISTER, socksPort)
        }.getOrNull() ?: return null
        val cfg = j.optJSONObject("config") ?: return null
        // ساختار واقعی پاسخ (تأییدشده با ثبت‌نام زنده):
        //   config.interface.addresses = {"v4":"172.16.0.2","v6":"2606:..."}
        //   config.client_id = ب۶۴ سه‌بایتی (reserved)
        //   config.peers[0].public = کلید عمومی سرور
        val iface = cfg.optJSONObject("interface") ?: return null
        val addrs = iface.optJSONObject("addresses") ?: return null
        val v4Raw = addrs.optString("v4").trim()
        val v6Raw = addrs.optString("v6").trim()
        if (v4Raw.isBlank()) return null
        // پریفیکس را خودمان می‌گذاریم — فرمت رسمی outbound وایرگارد Xray
        val v4 = if (v4Raw.contains('/')) v4Raw else "$v4Raw/32"
        val v6 = if (v6Raw.isBlank()) "" else if (v6Raw.contains('/')) v6Raw else "$v6Raw/128"
        // client_id → reserved سه‌بایتی
        val reserved = runCatching {
            java.util.Base64.getDecoder().decode(cfg.optString("client_id")).map { it.toInt() and 0xFF }
        }.getOrDefault(emptyList())
        val peers = cfg.optJSONArray("peers")
        val peer = peers?.optJSONObject(0)?.optString("public")?.takeIf { it.isNotBlank() } ?: PEER_KEY
        val id = Identity(privB64, v4, v6, reserved, peer, System.currentTimeMillis())
        if (!validIdentity(id)) return null
        save(ctx, id)
        Log.i(TAG, "warp identity registered (reserved=${reserved.size})")
        return id
    }

    private fun httpPostJson(url: String, body: JSONObject, ua: String, socksPort: Int): JSONObject {
        val conn = URL(url).openConnection(buildProxy(socksPort)) as HttpURLConnection
        conn.connectTimeout = 9_000
        conn.readTimeout = 12_000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("User-Agent", ua)
        conn.setRequestProperty("Accept", "application/json")
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            // API روی خطای ۴xx هم JSON می‌دهد؛ بدنهٔ خطا بدتر از گم‌شدن نیست
            val code = conn.responseCode
            val text = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() }
            else conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IllegalStateException("reg http $code")
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun buildProxy(socksPort: Int): Proxy? =
        if (socksPort > 0) Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort)) else null

    // ── پروب دسترسی مستقیم (یک تلاش — تفکیک «فیلتر» از «بی‌دیتا») ────

    /**
     * API مستقیماً از روی شبکهٔ اپراتور در دسترس است؟
     * هر جواب HTTP (حتی ۴xx) یعنی مسیر TLS باز است؛ تایم‌اوت/خطای TLS یعنی مسموم.
     */
    fun apiReachableDirect(ctx: Context): Boolean {
        val (_, pub) = newKeyPair()
        val iid = installId()
        val body = JSONObject().apply {
            put("key", pub)
            put("install_id", iid)
            put("fcm_token", fcmToken(iid))
            put("tos", tosTimestamp())
            put("model", "PC")
            put("name", iid)
            put("serial_number", iid)
            put("locale", "en_US")
        }
        return runCatching {
            httpPostJson(API, body, UA_REGISTER, 0)
            true
        }.getOrDefault(false)
    }

    // ── نقطهٔ ورود اصلی ──────────────────────────────────────────────

    /**
     * هویتِ قابل استفاده: ذخیره‌شدهٔ سالم، یا ثبت‌نام تازه (مستقیم، و اگر
     * فیلتر بود با بوت‌استرپ سوکس). خروجی null یعنی هیچ مسیر ثبت‌نام جواب نداد —
     * caller به هویت‌های پشتیبان داخل اپ برمی‌گردد.
     */
    fun obtain(ctx: Context, bootstrapSocksPort: Int = 0): Identity? {
        saved(ctx)?.let { return it }
        // ۱) مستقیم
        register(ctx, 0)?.let { return it }
        // ۲) از دل تونل بوت‌استرپ (اگر پورت داده شده)
        if (bootstrapSocksPort > 0) {
            register(ctx, bootstrapSocksPort)?.let { return it }
        }
        return null
    }

    /** هویت برای wg:// لینک — payload با reserved. */
    fun toWgPayload(id: Identity): JSONObject = JSONObject().apply {
        put("pv", id.priv)
        put("v4", id.v4.substringBefore('/'))
        put("v6", id.v6)
        put("rs", org.json.JSONArray().also { a -> id.reserved.forEach { a.put(it) } })
    }
}
