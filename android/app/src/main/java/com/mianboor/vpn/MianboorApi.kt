package com.mianboor.vpn

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RemoteConfig(
    val id: String,
    val name: String,
    val country: String,
    val link: String,
    val premium: Boolean = false,
    val active: Boolean = true,
)

/** اطلاعات پرداخت کارت‌به‌کارت که مدیر از پنل تنظیم می‌کند. */
data class PayInfo(
    val card: String = "",
    val holder: String = "",
    val note: String = "",
)

/**
 * یک پروکسی تلگرام (نسخهٔ ۲٫۱) — mtproto (کلاینت داخل اپ) یا socks (تونل فقط-تلگرام).
 * نسخهٔ ۲٫۳: هر دو نوع داخل اپ وصل می‌شوند و هرگز به تلگرام کاربر اضافه نمی‌شوند.
 * latency حاصل TCP-handshake ping است (۹۹۹ = نامرئی) — TgProxyManager مرتبش می‌کند.
 */
data class TgProxy(
    val title: String,
    val server: String,
    val port: Int,
    val kind: String,               // mtproto | socks
    val id: String = "",
    val secret: String = "",
    val country: String = "",
    val latency: Int = 999,
)

/**
 * نتیجه‌ی کامل همگام‌سازی با سرور:
 *  - configs: کانفیگ‌های مجاز این دستگاه (free → فقط رایگان‌ها)
 *  - plan / premiumUntil: وضعیت پرمیوم مرجع (سرور تصمیم می‌گیرد) — null یعنی سرور قدیمی
 *  - pay: اطلاعات کارت‌به‌کارت برای صفحه خرید
 */
data class SyncResult(
    val configs: List<RemoteConfig>,
    val plan: String?,
    val premiumUntil: Long,
    val pay: PayInfo,
    val serverBuild: String? = null,
    val latestCode: Int = 0,
    val latestName: String? = null,
    val latestUrl: String? = null,
    val rev: String = "",
    // v2.25 — پرچم‌های دسترس‌پذیری از سرور؛ سرور قدیمی این فیلد را ندارد →
    // پیش‌فرض یعنی رفتار همیشگی (فروش فعال + بخش رایگان روشن)
    val appMode: String = "sell",
    val freeNet: Boolean = true,
)

/** v2.25 — پاسخ پایش سبک rev + پرچم‌ها (سرور قدیمی فقط rev دارد). */
data class RevCheck(
    val rev: String,
    val appMode: String?,
    val freeNet: Boolean?,
)

/** ردیف دستگاه برای پنل مدیر (تب Users). */
data class RemoteDevice(
    val id: String,
    val premium: Boolean,
    val premiumUntil: Long,
    val label: String,
    val lastSeenAt: Long,
)

/** سفارش خرید روی سرور (تب Orders پنل مدیر). */
data class RemoteOrder(
    val id: String,
    val deviceId: String,
    val plan: String,
    val price: Long,
    val via: String,
    val status: String,
    val createdAt: Long,
)

/**
 * Connection to the Mianboor server.
 *
 * - sync: GET {serverUrl}/api/client/configs?token=…&device=MB-…&plan=…
 *   سرور بر اساس وضعیت پرمیومِ دستگاهِ شناسه‌شده، کانفیگ‌های مجاز را برمی‌گرداند؛
 *   لینک‌های پرمیوم هرگز به دستگاه رایگان حتی نمی‌رسد.
 * - admin* helpers با هدر x-admin-key کانفیگ منتشر می‌کنند، سفارش‌ها را تأیید
 *   می‌کنند و دستگاه‌ها را پرمیوم می‌کنند.
 *
 * Raw config links are only ever held in memory — never shown in the UI.
 */
object MianboorApi {

    // ------------------------------------------------------------------
    // حمل‌ونقل مقاوم (v2.27) — همهٔ کال‌ها از ServerLink.open می‌گذند؛
    // شکست شبکه‌ای ثبت می‌شود تا تلاش بعدی از پل fragment برود.
    // برای مسیرهای حیاتی، netRetry همان درخواست را یک‌بار دیگر از مسیر پل می‌زند.
    // ------------------------------------------------------------------

    /** تلاش دوباره روی مسیر پل — فقط برای خطای شبکه‌ای واقعی. */
    private inline fun <T> netRetry(url: String, block: () -> T): T {
        try {
            val r = block()
            ServerLink.noteDirectOk()
            return r
        } catch (t: Throwable) {
            if (!ServerLink.isNetworkShape(t)) throw t
            ServerLink.noteFailure(url) // مستقیم سرد + پل بالا می‌آید
            // تا سوکس پل آماده شود — اگر پل نیامد، تلاش دوم همان خطا را می‌دهد
            ServerLink.awaitBridge(2500)
            return block() // تلاش دوم — open() حالا مسیر پل را برمی‌دارد
        }
    }

    // ------------------------------------------------------------------
    // Client API
    // ------------------------------------------------------------------

    /** همگام‌سازی کامل: کانفیگ‌ها + وضعیت پرمیوم دستگاه + اطلاعات پرداخت. */
    fun sync(serverUrl: String, clientToken: String, deviceId: String, planHint: String = "free"): SyncResult {
        val base = serverUrl.trim().trimEnd('/')
        require(base.startsWith("http")) { "آدرس سرور معتبر نیست" }
        require(clientToken.isNotBlank()) { "توکن کلاینت تنظیم نشده" }

        val url = "$base/api/client/configs?token=" + URLEncoder.encode(clientToken, "UTF-8") +
            "&device=" + URLEncoder.encode(deviceId, "UTF-8") +
            "&plan=" + URLEncoder.encode(planHint, "UTF-8")
        return netRetry(url) { syncOnce(url) }
    }

    /** یک تلاش سنک — خطای شبکه بالا می‌آید تا netRetry مسیر پل را امتحان کند. */
    private fun syncOnce(url: String): SyncResult {
        val conn = ServerLink.open(url, 8000, 12000)
        conn.setRequestProperty("Accept", "application/json")
        conn.requestMethod = "GET"
        try {
            when (conn.responseCode) {
                401 -> throw IllegalStateException("توکن کلاینت نامعتبر است")
                404 -> throw IllegalStateException("سرور میانبر پیدا نشد؛ آدرس را بررسی کن")
                200 -> Unit
                else -> throw IllegalStateException("سرور پاسخ ${conn.responseCode} داد")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseBody(body)
        } finally {
            conn.disconnect()
        }
    }

    /** سازگاری با ساختار قدیمی (آرایه خام یا { configs }). */
    fun fetchConfigs(serverUrl: String, clientToken: String, plan: String = "free"): List<RemoteConfig> =
        sync(serverUrl, clientToken, "", plan).configs

    /**
     * v2.24 — پایش سبک توزیع: فقط «اثر وضعیت» را می‌پرسد (پاسخ ~۱۰۰ بایت).
     * اگر با اثرِ ذخیره‌شده فرق داشت، سنک کامل لازم است؛ کانفیگ منتشرشدهٔ
     * مدیر حداکثر ~۳۰ ثانیه بعد روی اپ‌های باز می‌رسد. null = نرسید/خراب —
     * هیچ تصمیمی با null گرفته نمی‌شود (فقط صبر تا تیک بعدی).
     * v2.25 — پرچم‌های دسترس‌پذیری هم با همین پایش منتقل می‌شوند.
     */
    fun rev(serverUrl: String, clientToken: String): RevCheck? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank()) return null
        val url = "$base/api/client/rev?token=" + URLEncoder.encode(clientToken, "UTF-8")
        return runCatching { netRetry(url) { revOnce(url) } }.getOrNull()
    }

    /** یک تلاش rev — HTTP غیر 200 = null (بدون ریترایت؛ فقط خطای شبکه ریترایت می‌شود). */
    private fun revOnce(url: String): RevCheck? {
        val conn = ServerLink.open(url, 6000, 8000)
        conn.setRequestProperty("Accept", "application/json")
        conn.requestMethod = "GET"
        try {
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body)
            val f = o.optJSONObject("flags")
            return RevCheck(
                rev = o.optString("rev").takeIf { it.isNotBlank() } ?: return null,
                appMode = f?.optString("app_mode")?.takeIf { it.isNotBlank() },
                freeNet = f?.let { if (it.has("free_net")) it.optString("free_net") != "0" else null },
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun parseSyncConfigs(arr: JSONArray): List<RemoteConfig> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val link = o.optString("link")
            if (link.isNullOrBlank()) return@mapNotNull null
            RemoteConfig(
                id = o.optString("id"),
                name = o.optString("name").ifBlank { "سرور" },
                country = o.optString("country").ifBlank { "نامشخص" },
                link = link,
                premium = o.optBoolean("premium", false),
            )
        }

    private fun parseSync(obj: JSONObject): SyncResult {
        val configs = parseSyncConfigs(obj.optJSONArray("configs") ?: JSONArray())
        val pay = obj.optJSONObject("pay")
        val latest = obj.optJSONObject("latest")
        val flags = obj.optJSONObject("flags")
        return SyncResult(
            configs = configs,
            plan = if (obj.optString("plan") == "premium") "premium" else "free",
            premiumUntil = parseEpochMillis(obj.opt("premiumUntil")),
            pay = PayInfo(
                card = pay?.optString("card")?.orEmpty() ?: "",
                holder = pay?.optString("holder")?.orEmpty() ?: "",
                note = pay?.optString("note")?.orEmpty() ?: "",
            ),
            serverBuild = obj.optString("serverBuild").takeIf { it.isNotBlank() },
            latestCode = latest?.optInt("code", 0) ?: 0,
            latestName = latest?.optString("name")?.takeIf { it.isNotBlank() },
            latestUrl = latest?.optString("url")?.takeIf { it.isNotBlank() },
            rev = obj.optString("rev").orEmpty(),
            // v2.25 — پرچم‌ها؛ سرور قدیمی flags ندارد → پیش‌فرض یعنی مثل قبل
            appMode = flags?.optString("app_mode")?.takeIf { it == "free_all" || it == "sell" } ?: "sell",
            freeNet = flags?.let { if (it.has("free_net")) it.optString("free_net") != "0" else true } ?: true,
        )
    }

    /** سازگاری با هر دو شکل پاسخ: آرایه خام (سرورهای قدیمی) و شیء { ok, configs, … }. */
    private fun parseBody(body: String): SyncResult {
        val trimmed = body.trim()
        return if (trimmed.startsWith("[")) {
            // سرور قدیمی: فقط آرایه کانفیگ — plan=null یعنی سرور درباره پرمیوم تصمیم نمی‌گیرد
            val arr = JSONArray(trimmed)
            SyncResult(parseSyncConfigs(arr), null, 0L, PayInfo())
        } else {
            parseSync(JSONObject(trimmed))
        }
    }

    /**
     * premiumUntil ممکن است عدد (epoch ms — سرور جدید) یا رشتهٔ ISO (فرمت‌های دیگر)
     * باشد — هر دو را به میلی‌ثانیه تبدیل می‌کنیم تا پرمیوم هرگز به‌خاطر فرمت دور ریخته نشود.
     */
    private fun parseEpochMillis(v: Any?): Long = when (v) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: runCatching {
            val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
            f.timeZone = java.util.TimeZone.getTimeZone("UTC")
            f.parse(v.trim())?.time ?: 0L
        }.getOrDefault(0L)
        else -> 0L
    }

    // ------------------------------------------------------------------
    // Telegram proxies — v2.1
    // ------------------------------------------------------------------

    /**
     * v2.7: لیست دموی جعلی حذف شد — سکرت‌های ساختگی هیچ‌وقت کار نمی‌کنند و کاربر
     * را گول می‌زدند. حالا اگر سرور جواب نداد یا لیست خالی بود، خالی برمی‌گردد و
     * شیت پیام «پروکسی در دسترس نیست» نشان می‌دهد.
     */
    private val FALLBACK_TG_PROXIES: List<TgProxy> = emptyList()

    /**
     * GET /api/client/telegram/proxies — با همان احراز هویت getConfigs (توکن در کوئری).
     * پاسخ: { ok, proxies:[{id,title,server,port,kind,secret,country}] } یا { ok:false, demo:true, proxies:[…] }.
     * ok=false یا هر خطای شبکه → لیست خالی (شیت حالت خالی را نشان می‌دهد).
     */
    fun getTgProxies(serverUrl: String, clientToken: String): List<TgProxy> {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank()) return FALLBACK_TG_PROXIES
        val url = "$base/api/client/telegram/proxies?token=" + URLEncoder.encode(clientToken, "UTF-8")
        return runCatching { netRetry(url) { tgOnce(url) } }.getOrDefault(FALLBACK_TG_PROXIES)
    }

    /** یک تلاش خواندن پروکسی‌های تلگرام از سرور. */
    private fun tgOnce(url: String): List<TgProxy> {
        val conn = ServerLink.open(url, 8000, 12000)
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode != 200) return FALLBACK_TG_PROXIES
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            if (!obj.optBoolean("ok", false)) return FALLBACK_TG_PROXIES
            val arr = obj.optJSONArray("proxies") ?: return FALLBACK_TG_PROXIES
            val list = (0 until arr.length()).mapNotNull { i ->
                val p = arr.optJSONObject(i) ?: return@mapNotNull null
                val host = p.optString("server")
                val port = p.optInt("port", 0)
                if (host.isBlank() || port <= 0) return@mapNotNull null
                TgProxy(
                    id = p.optString("id"),
                    title = p.optString("title").ifBlank { "Telegram Proxy" },
                    server = host,
                    port = port,
                    kind = listOf("mtproto", "socks").firstOrNull { it == p.optString("kind") } ?: "mtproto",
                    secret = p.optString("secret"),
                    country = p.optString("country").lowercase(),
                )
            }
            return if (list.isEmpty()) FALLBACK_TG_PROXIES else list
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------
    // پنل مدیر — مدیریت پروکسی‌های تلگرام (نسخهٔ ۲٫۱)
    // ------------------------------------------------------------------

    /** تجزیهٔ مشترک آرایهٔ proxies از پاسخ سرور. */
    private fun parseTgProxyArray(arr: org.json.JSONArray): List<TgProxy> =
        (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val host = p.optString("server")
            val port = p.optInt("port", 0)
            if (host.isBlank() || port <= 0) return@mapNotNull null
            TgProxy(
                id = p.optString("id"),
                title = p.optString("title").ifBlank { "Telegram Proxy" },
                server = host,
                port = port,
                kind = listOf("mtproto", "socks").firstOrNull { it == p.optString("kind") } ?: "mtproto",
                secret = p.optString("secret"),
                country = p.optString("country").lowercase(),
            )
        }

    /** GET /api/admin/tgproxies — همهٔ پروکسی‌های ثبت‌شده (پنل مدیر). */
    fun adminListTgProxies(serverUrl: String, adminKey: String): List<TgProxy> = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/tgproxies", "GET")
        try {
            if (conn.responseCode != 200) return@runCatching emptyList()
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val arr = o.optJSONArray("proxies") ?: return@runCatching emptyList()
            parseTgProxyArray(arr)
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(emptyList())

    /**
     * POST /api/admin/tgproxies {link} — افزودن با «لینک کامل» tg://proxy یا t.me/proxy
     * (بدون ورود دستی فیلدها). خروجی: رکورد ساخته‌شده یا null.
     * onErr (اختیاری): پیام خطای سرور — مثلا «لینک پروکسی نامعتبر است» — برای توست دقیق.
     */
    fun adminAddTgProxy(serverUrl: String, adminKey: String, link: String, title: String, onErr: (String) -> Unit = {}): TgProxy? = runCatching {
        val parsed = TgProxyManager.parseLink(link)
            ?: throw IllegalArgumentException("لینک پروکسی نامعتبر است")
        val conn = adminConn(serverUrl, adminKey, "/api/admin/tgproxies", "POST")
        try {
            val payload = JSONObject().put("link", link.trim())
            if (title.isNotBlank()) payload.put("title", title.trim())
            // پرچم پیش‌فرض هدیه — لوکیشن از لینک معلوم نیست (مدیر بعداً عوض می‌کند)
            payload.put("country", "gift")
            sendJson(conn, payload)
            if (conn.responseCode !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val errMsg = runCatching {
                    JSONObject(errBody ?: "").optString("error")
                }.getOrNull().takeIf { !it.isNullOrBlank() }
                onErr(errMsg ?: ("HTTP " + conn.responseCode))
                return@runCatching null
            }
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (!o.optBoolean("ok", false)) return@runCatching null
            val p = o.optJSONObject("proxy") ?: return@runCatching null
            TgProxy(
                id = p.optString("id"),
                title = p.optString("title").ifBlank { parsed.title },
                server = p.optString("server").ifBlank { parsed.server },
                port = p.optInt("port", parsed.port),
                kind = listOf("mtproto", "socks").firstOrNull { it == p.optString("kind") } ?: parsed.kind,
                secret = p.optString("secret").ifBlank { parsed.secret },
                country = p.optString("country").ifBlank { parsed.country }.lowercase(),
            )
        } finally {
            conn.disconnect()
        }
    }.onFailure {
        ServerLink.noteNet(it)
        onErr(it.message ?: "")
    }.getOrNull()

    /** PATCH /api/admin/tgproxies/[id] — تغییر پرچم/کشور پروکسی بعد از ثبت (نسخهٔ ۲٫۱٫۱). */
    fun adminPatchTgProxy(serverUrl: String, adminKey: String, id: String, country: String): Boolean = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/tgproxies/$id", "PATCH")
        try {
            sendJson(conn, JSONObject().put("country", country))
            conn.responseCode in 200..299
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    /** DELETE /api/admin/tgproxies?id=… — حذف پروکسی (پنل مدیر). */
    fun adminDeleteTgProxy(serverUrl: String, adminKey: String, id: String): Boolean = runCatching {
        val conn = adminConn(
            serverUrl, adminKey,
            "/api/admin/tgproxies?id=" + URLEncoder.encode(id, "UTF-8"),
            "DELETE",
        )
        try {
            conn.responseCode in 200..299
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    /** ثبت سفارش خرید روی سرور تا در تب Orders پنل مدیر ظاهر شود. */
    fun submitOrder(serverUrl: String, clientToken: String, deviceId: String, plan: String, via: String): String? {
        val base = serverUrl.trim().trimEnd('/')
        require(base.startsWith("http")) { "آدرس سرور معتبر نیست" }
        val payload = JSONObject()
            .put("token", clientToken)
            .put("device", deviceId)
            .put("plan", plan)
            .put("via", via)
        val conn = ServerLink.open("$base/api/client/orders", 8000, 12000)
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        return try {
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).optJSONObject("order")?.optString("id")?.takeIf { it.isNotBlank() }
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            null
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------
    // Notices — صندوق اعلان‌ها و پاپ‌آپ
    // ------------------------------------------------------------------

    /**
     * اعلان‌های فعال سرور + پرچم خوانده‌شده برای همین دستگاه (planHint: free/premium).
     * خروجی null یعنی خودِ درخواست شکست خورده (شبکه/سرور) — با «سرور گفت لیست خالی است» فرق دارد.
     * این تمایز برای sync حذف اعلان‌ها حیاتی است: فقط جواب موفق باید کش گوشی را جایگزین کند.
     */
    fun noticesOrNull(serverUrl: String, clientToken: String, deviceId: String, planHint: String = ""): List<Notice>? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank()) return null
        val url = "$base/api/client/notices?token=" + URLEncoder.encode(clientToken, "UTF-8") +
            "&device=" + URLEncoder.encode(deviceId, "UTF-8") +
            (if (planHint.isNotBlank()) "&plan=" + URLEncoder.encode(planHint, "UTF-8") else "")
        return runCatching { netRetry(url) { noticesOnce(url) } }.getOrNull()
    }

    /** یک تلاش خواندن اعلان‌ها — خطای شبکه بالا می‌آید برای netRetry. */
    private fun noticesOnce(url: String): List<Notice>? {
        val conn = ServerLink.open(url, 8000, 12000)
        conn.setRequestProperty("Accept", "application/json")
        return try {
            if (conn.responseCode != 200) null
            else parseNotices(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    /** سازگاری با فراخوان‌های قدیمی: جواب موفق → لیست (حتا خالی)؛ شکست → لیست خالی. */
    fun notices(serverUrl: String, clientToken: String, deviceId: String, planHint: String = ""): List<Notice> =
        noticesOrNull(serverUrl, clientToken, deviceId, planHint) ?: emptyList()

    private fun parseNotices(body: String): List<Notice> =
        runCatching {
            val arr = JSONObject(body).optJSONArray("notices") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                if (id.isBlank()) return@mapNotNull null
                // کانال‌های ارسال — سازگار با ردیف‌های قدیمی که فقط kind دارند
                val channels = mutableListOf<String>()
                o.optJSONArray("channels")?.let { ca ->
                    for (j in 0 until ca.length()) {
                        val c = ca.optString(j)
                        if (c == "inbox" || c == "popup" || c == "push") channels.add(c)
                    }
                }
                if (channels.isEmpty()) channels.add(if (o.optString("kind") == "popup") "popup" else "inbox")
                Notice(
                    id = id,
                    title = o.optString("title").ifBlank { "Mianboor" },
                    body = o.optString("body"),
                    kind = if (channels.contains("popup")) "popup" else "inbox",
                    createdAt = parseEpochMillis(o.opt("createdAt")),
                    read = o.optBoolean("read", false),
                    ntype = listOf("info", "gift", "warn", "update").firstOrNull { it == o.optString("ntype") } ?: "info",
                    audience = listOf("all", "free", "premium").firstOrNull { it == o.optString("audience") } ?: "all",
                    channels = channels,
                )
            }
        }.getOrDefault(emptyList())

    /** علامت‌گذاری یک اعلان به‌عنوان خوانده‌شده برای این دستگاه. */
    fun markNoticeRead(serverUrl: String, clientToken: String, deviceId: String, id: String) {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank() || id.isBlank()) return
        val payload = JSONObject().put("token", clientToken).put("device", deviceId).put("id", id)
        val conn = ServerLink.open("$base/api/client/notices", 8000, 12000)
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        try {
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
        } finally {
            conn.disconnect()
        }
    }

    /** فهرست همهٔ اعلان‌ها برای تب Notices پنل مدیر. */
    fun adminNotices(serverUrl: String, adminKey: String): List<Notice> = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/notices", "GET")
        try {
            if (conn.responseCode != 200) emptyList()
            else parseNotices(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(emptyList())

    /** ارسال اعلان جدید از پنل مدیر — نوع، مخاطب و کانال‌های ارسال کامل. */
    fun adminAddNotice(
        serverUrl: String,
        adminKey: String,
        title: String,
        body: String,
        ntype: String,
        audience: String,
        channels: List<String>,
    ): Boolean = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/notices", "POST")
        try {
            val ch = JSONArray()
            channels.forEach { ch.put(it) }
            sendJson(
                conn,
                JSONObject()
                    .put("title", title).put("body", body)
                    .put("ntype", ntype).put("audience", audience)
                    .put("channels", ch),
            )
            readOk(conn)
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    /** حذف اعلان از پنل مدیر. */
    fun adminDeleteNotice(serverUrl: String, adminKey: String, id: String): Boolean = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/notices?id=" + URLEncoder.encode(id, "UTF-8"), "DELETE")
        try {
            readOk(conn)
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    // ------------------------------------------------------------------
    // Referral — دعوت دوستان و روزهای هدیه
    // ------------------------------------------------------------------

    /** وضعیت دعوت این دستگاه: کد معرف، دوستان، روزهای هدیهٔ دریافت‌نشده. */
    fun referralInfo(serverUrl: String, clientToken: String, deviceId: String): RefInfo? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank() || deviceId.isBlank()) return null
        val url = "$base/api/client/referral?token=" + URLEncoder.encode(clientToken, "UTF-8") +
            "&device=" + URLEncoder.encode(deviceId, "UTF-8")
        val conn = ServerLink.open(url, 8000, 12000)
        conn.setRequestProperty("Accept", "application/json")
        return try {
            if (conn.responseCode != 200) null
            else runCatching {
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                if (!o.optBoolean("ok", false)) return@runCatching null
                val friends = mutableListOf<RefFriend>()
                o.optJSONArray("friends")?.let { fa ->
                    for (i in 0 until fa.length()) {
                        val f = fa.optJSONObject(i) ?: continue
                        friends.add(
                            RefFriend(
                                id = f.optString("id"),
                                label = f.optString("label").ifBlank { f.optString("id") },
                                at = f.optLong("at"),
                                premium = f.optBoolean("premium", false),
                            ),
                        )
                    }
                }
                RefInfo(
                    code = o.optString("code"),
                    giftDays = o.optInt("giftDays", 0),
                    invitedCount = o.optInt("invitedCount", friends.size),
                    friends = friends,
                )
            }.getOrNull()
        } catch (t: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /** ثبت کد معرف دوست — هر دو طرف ۳ روز هدیه می‌گیرند. خروجی: null=موفق، وگرنه پیام خطا. */
    fun referralRegister(serverUrl: String, clientToken: String, deviceId: String, code: String): String? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank() || deviceId.isBlank()) return "offline"
        val conn = ServerLink.open("$base/api/client/referral", 8000, 12000)
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        return try {
            conn.doOutput = true
            conn.outputStream.use {
                it.write(
                    JSONObject()
                        .put("token", clientToken).put("device", deviceId)
                        .put("code", code.trim().uppercase())
                        .toString().toByteArray(Charsets.UTF_8),
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = runCatching { JSONObject(body) }.getOrDefault(JSONObject())
            if (conn.responseCode == 200 && o.optBoolean("ok", false)) null
            else o.optString("error").ifBlank { "error" }
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            "error"
        } finally {
            conn.disconnect()
        }
    }

    /** دریافت روزهای هدیه — تعداد روزهایی که به پرمیوم اضافه شد، یا null. */
    fun referralClaim(serverUrl: String, clientToken: String, deviceId: String): Int? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank() || deviceId.isBlank()) return null
        val conn = ServerLink.open("$base/api/client/referral", 8000, 12000)
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        return try {
            conn.doOutput = true
            conn.outputStream.use {
                it.write(
                    JSONObject()
                        .put("token", clientToken).put("device", deviceId)
                        .put("action", "claim")
                        .toString().toByteArray(Charsets.UTF_8),
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = runCatching { JSONObject(body) }.getOrDefault(JSONObject())
            if (conn.responseCode == 200 && o.optBoolean("ok", false)) o.optInt("claimed", 0).takeIf { it > 0 }
            else null
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            null
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------
    // Support chat — پشتیبانی آنلاین (AI روی سرور)
    // ------------------------------------------------------------------

    /** یک پیام ردوبدل‌شده در چت پشتیبانی. */
    data class ChatMsg(val role: String, val content: String)

    /** پرسش از دستیار پشتیبانی سرور — پاسخ متنی یا null در خطا. */
    fun supportChat(serverUrl: String, lang: String, messages: List<ChatMsg>): String? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http")) return null
        val conn = ServerLink.open("$base/api/support-chat", 9000, 65000)
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        return try {
            conn.doOutput = true
            val arr = JSONArray()
            messages.takeLast(10).forEach { m ->
                arr.put(JSONObject().put("role", m.role).put("content", m.content))
            }
            conn.outputStream.use {
                it.write(JSONObject().put("lang", lang).put("messages", arr).toString().toByteArray(Charsets.UTF_8))
            }
            if (conn.responseCode != 200) null
            else {
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val reply = o.optString("reply").trim()
                reply.ifBlank { null }
            }
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            null
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------
    // Admin settings — تب Update پنل مدیر (اعلام نسخهٔ جدید)
    // ------------------------------------------------------------------

    /** تنظیمات فعلی سرور شامل اعلام نسخه. */
    fun adminGetSettings(serverUrl: String, adminKey: String): AdminSettings? = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/settings", "GET")
        try {
            if (conn.responseCode != 200) return@runCatching null
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            AdminSettings(
                latestVersion = o.optString("latestVersion"),
                latestCode = o.optInt("latestCode", 0),
                latestUrl = o.optString("latestUrl"),
                // v2.25 — پرچم‌های دسترس‌پذیری؛ سرور قدیمی این فیلدها را ندارد → null = نامعلوم
                appMode = o.optString("appMode").takeIf { it.isNotBlank() },
                freeNet = if (o.has("freeNet")) o.optString("freeNet") != "0" else null,
            )
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrNull()

    /**
     * v2.25 — کلیدهای دسترس‌پذیری اپ از پنل مدیر:
     * sellOn = فروش VIP روشن (app_mode=sell) / خاموش یعنی «همه‌چیز رایگان»
     * freeNetOn = بخش اینترنت رایگان دیده شود یا نه.
     */
    fun adminSetFlags(serverUrl: String, adminKey: String, sellOn: Boolean, freeNetOn: Boolean): Boolean =
        runCatching {
            val conn = adminConn(serverUrl, adminKey, "/api/admin/settings", "PUT")
            try {
                sendJson(
                    conn,
                    JSONObject()
                        .put("appMode", if (sellOn) "sell" else "free_all")
                        .put("freeNet", if (freeNetOn) "1" else "0"),
                )
                readOk(conn)
            } finally {
                conn.disconnect()
            }
        }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    /** اعلام نسخهٔ جدید به همهٔ کاربران (همان مسیر CI). */
    fun adminSetLatest(serverUrl: String, adminKey: String, version: String, code: Int, url: String): Boolean =
        runCatching {
            val conn = adminConn(serverUrl, adminKey, "/api/admin/settings", "PUT")
            try {
                sendJson(
                    conn,
                    JSONObject()
                        .put("latestVersion", version.trim())
                        .put("latestCode", code)
                        .put("latestUrl", url.trim()),
                )
                readOk(conn)
            } finally {
                conn.disconnect()
            }
        }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    // ------------------------------------------------------------------
    // Server management API (key-authenticated)
    // ------------------------------------------------------------------

    // کوکی احراز مدیر سرور — برای سرورهای قدیمی که x-admin-key را نمی‌شناسند.
    // جریان: اول کلید (سرور جدید) → 401 خورد → لاگین با رمز و کوکی (سرور قدیمی).
    private var cookieCache: Pair<String, String>? = null

    /** ورود با رمز مدیر سرور (POST /api/admin/auth) و گرفتن کوکی mb_admin. */
    fun adminCookieLogin(serverUrl: String, password: String): String? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || password.isBlank()) return null
        cookieCache?.takeIf { it.first == base }?.let { return it.second }
        return try {
            val conn = ServerLink.open("$base/api/admin/auth", 8000, 12000)
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.doOutput = true
            conn.outputStream.use {
                it.write(JSONObject().put("password", password).toString().toByteArray(Charsets.UTF_8))
            }
            val ok = conn.responseCode == 200
            val cookie = if (ok) {
                conn.headerFields["Set-Cookie"]
                    ?.firstOrNull { it.startsWith("mb_admin=") }
                    ?.substringBefore(';')
            } else null
            conn.disconnect()
            if (cookie != null) { cookieCache = base to cookie; cookie } else null
        } catch (t: Throwable) {
            null
        }
    }

    /** کوکی معتبر برای سرور — کش‌شده یا با لاگین تازه؛ null یعنی هر دو روش شکست. */
    private fun cookieFor(serverUrl: String, adminKey: String, serverPass: String): String? {
        adminCookieLogin(serverUrl, serverPass)?.let { return it }
        // بعضی سرورها پسورد مدیر را همان کلید sync قرار می‌دهند
        return if (adminKey.isNotBlank() && adminKey != serverPass) adminCookieLogin(serverUrl, adminKey) else null
    }

    /** حذف کش کوکی (مثلاً بعد از تغییر رمز در پنل). */
    fun adminResetCookie() { cookieCache = null }

    /** اتصال با کوکی مدیر — بدون هدر کلید (سرور قدیمی). */
    private fun adminCookieConn(serverUrl: String, cookie: String, path: String, method: String): HttpURLConnection {
        val base = serverUrl.trim().trimEnd('/')
        val conn = ServerLink.open("$base$path", 8000, 12000)
        conn.requestMethod = method
        conn.setRequestProperty("Cookie", cookie)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        return conn
    }

    /**
     * درج کانفیگ با هر دو مکانیزم احراز:
     * اول x-admin-key (سرور جدید)؛ اگر نشد کوکی با رمز مدیر (سرور قدیمی) —
     * تا انتشار کانفیگ حتی قبل از به‌روز شدن سرور کار کند.
     */
    fun adminAddConfigAny(
        serverUrl: String,
        adminKey: String,
        serverPass: String,
        name: String,
        country: String,
        link: String,
        premium: Boolean,
        onErr: (String) -> Unit = {},
    ): String {
        // کلید ممکن است خالی باشد (require داخل adminAddConfig) — اینجا امن بگیر
        var lastErr = ""
        val keyOk = runCatching {
            adminAddConfig(serverUrl, adminKey, name, country, link, premium) { lastErr = it }
        }.getOrDefault(false)
        if (keyOk) return "key"
        val cookie = cookieFor(serverUrl, adminKey, serverPass) ?: run {
            // هر دو مسیر شکست خورد — فقط همین‌جا خطا گزارش می‌شود
            if (lastErr.isNotBlank()) onErr(lastErr)
            return "none"
        }
        val payload = JSONObject()
            .put("name", name)
            .put("country", country)
            .put("links", link)
            .put("premium", premium)
        val conn = adminCookieConn(serverUrl, cookie, "/api/admin/configs", "POST")
        return try {
            sendJson(conn, payload)
            if (readOk(conn)) "cookie" else {
                if (lastErr.isNotBlank()) onErr(lastErr)
                "none"
            }
        } catch (t: Throwable) {
            runCatching { conn.disconnect() }
            if (lastErr.isNotBlank()) onErr(lastErr)
            "none"
        }
    }

    private fun adminConn(serverUrl: String, adminKey: String, path: String, method: String): HttpURLConnection {
        val base = serverUrl.trim().trimEnd('/')
        require(base.startsWith("http")) { "آدرس سرور معتبر نیست" }
        require(adminKey.isNotBlank()) { "کلید مدیر سرور تنظیم نشده" }
        val conn = ServerLink.open("$base$path", 8000, 12000)
        conn.requestMethod = method
        conn.setRequestProperty("x-admin-key", adminKey)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        return conn
    }

    private fun sendJson(conn: HttpURLConnection, body: JSONObject) {
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
    }

    private fun readOk(conn: HttpURLConnection): Boolean = try {
        val code = conn.responseCode
        if (code in 200..299) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).optBoolean("ok", true)
        } else false
    } catch (t: Throwable) {
        ServerLink.noteNet(t)
        false
    } finally {
        conn.disconnect()
    }

    /** تست سریع کلید مدیر — برای دکمه «تست اتصال» پنل (با fallback کوکی). */
    fun adminTestKey(serverUrl: String, adminKey: String): Boolean {
        if (!serverUrl.trim().startsWith("http") || adminKey.isBlank()) return false
        return try {
            val conn = adminConn(serverUrl, adminKey, "/api/admin/configs", "GET")
            val ok = conn.responseCode == 200
            conn.disconnect()
            ok
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            false
        }
    }

    /** تست اتصال پنل مدیر: کلید یا کوکی هرکدام کار کند موفق است. */
    fun adminTestAny(serverUrl: String, adminKey: String, serverPass: String): Boolean {
        if (!serverUrl.trim().startsWith("http")) return false
        if (adminTestKey(serverUrl, adminKey)) return true
        return cookieFor(serverUrl, adminKey, serverPass) != null
    }

    /** Full config list for the admin panel (incl. inactive). Throws on failure. */
    fun adminListConfigs(serverUrl: String, adminKey: String): List<RemoteConfig> {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/configs", "GET")
        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("admin list failed: ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).optJSONArray("configs") ?: JSONArray()
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val link = o.optString("link")
                if (link.isNullOrBlank()) return@mapNotNull null
                RemoteConfig(
                    id = o.optString("id"),
                    name = o.optString("name").ifBlank { "سرور" },
                    country = o.optString("country").ifBlank { "نامشخص" },
                    link = link,
                    premium = o.optBoolean("premium", false),
                    active = o.optBoolean("active", true),
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * لیست کامل کانفیگ‌ها با fallback کوکی — برای سرورهای قدیمی.
     * اول کلید؛ اگر شکست خورد، لاگین با رمز مدیر و کوکی.
     */
    fun adminListConfigsAny(serverUrl: String, adminKey: String, serverPass: String): List<RemoteConfig> {
        return try {
            adminListConfigs(serverUrl, adminKey)
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            val cookie = cookieFor(serverUrl, adminKey, serverPass)
                ?: throw IllegalStateException("no admin auth")
            val conn = adminCookieConn(serverUrl, cookie, "/api/admin/configs", "GET")
            try {
                if (conn.responseCode != 200) throw IllegalStateException("admin list failed: ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONObject(body).optJSONArray("configs") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    val link = o.optString("link")
                    if (link.isNullOrBlank()) return@mapNotNull null
                    RemoteConfig(
                        id = o.optString("id"),
                        name = o.optString("name").ifBlank { "سرور" },
                        country = o.optString("country").ifBlank { "نامشخص" },
                        link = link,
                        premium = o.optBoolean("premium", false),
                        active = o.optBoolean("active", true),
                    )
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    /** Publish a new config to the server — every user in its category gets it. */
    fun adminAddConfig(
        serverUrl: String,
        adminKey: String,
        name: String,
        country: String,
        link: String,
        premium: Boolean,
        onErr: (String) -> Unit = {},
    ): Boolean {
        val payload = JSONObject()
            .put("name", name)
            .put("country", country)
            .put("links", link)
            .put("premium", premium)
        val conn = try {
            adminConn(serverUrl, adminKey, "/api/admin/configs", "POST")
        } catch (t: Throwable) {
            // کلید خالی یا آدرس بد — پیام روشن به‌جای شکست بی‌صدا
            onErr(t.message ?: "")
            return false
        }
        return try {
            sendJson(conn, payload)
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val errMsg = runCatching {
                    JSONObject(errBody ?: "").optString("error")
                }.getOrNull().takeIf { !it.isNullOrBlank() }
                onErr(errMsg ?: "HTTP $code")
                false
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val ok = JSONObject(body).optBoolean("ok", true)
                if (!ok) onErr("سرور ok:false داد")
                ok
            }
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            onErr(t.message ?: "خطای شبکه")
            runCatching { conn.disconnect() }
            false
        }
    }

    /** Toggle active / premium flag of a server config. */
    fun adminPatchConfig(serverUrl: String, adminKey: String, id: String, body: JSONObject): Boolean {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/configs/$id", "PATCH")
        return try {
            sendJson(conn, body)
            readOk(conn)
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            runCatching { conn.disconnect() }
            false
        }
    }

    /** Delete a config from the server (stops distributing it to everyone). */
    fun adminDeleteConfig(serverUrl: String, adminKey: String, id: String): Boolean {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/configs/$id", "DELETE")
        return readOk(conn)
    }

    // ------------------------------------------------------------------
    // Admin API — orders (server-wide, all devices)
    // ------------------------------------------------------------------

    /** لیست سفارش‌های همه‌ی کاربران. Throws on failure. */
    fun adminListOrders(serverUrl: String, adminKey: String): List<RemoteOrder> {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/orders", "GET")
        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("orders list failed: ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).optJSONArray("orders") ?: JSONArray()
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RemoteOrder(
                    id = o.optString("id"),
                    deviceId = o.optString("deviceId"),
                    plan = o.optString("plan"),
                    price = o.optLong("price"),
                    via = o.optString("via"),
                    status = o.optString("status", "pending"),
                    createdAt = o.optLong("createdAt", 0L),
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    /** تأیید یا رد سفارش. action = "approve" | "reject" — v2.27 سه‌حالته: true نشست / null شبکه نشد / false سرور رد کرد. */
    fun adminOrderAction(serverUrl: String, adminKey: String, id: String, action: String): Boolean? {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/orders/$id", "POST")
        return try {
            sendJson(conn, JSONObject().put("action", action))
            if (conn.responseCode in 200..299) readOk(conn) else false
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            runCatching { conn.disconnect() }
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    // ------------------------------------------------------------------
    // Admin API — devices (premium management, e.g. Telegram purchases)
    // ------------------------------------------------------------------

    /** لیست دستگاه‌های متصل. Throws on failure. */
    fun adminListDevices(serverUrl: String, adminKey: String): List<RemoteDevice> {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/devices", "GET")
        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("devices list failed: ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).optJSONArray("devices") ?: JSONArray()
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RemoteDevice(
                    id = o.optString("id"),
                    premium = o.optBoolean("premium", false),
                    premiumUntil = if (o.isNull("premiumUntil")) 0L else o.optLong("premiumUntil", 0L),
                    label = o.optString("label"),
                    lastSeenAt = o.optLong("lastSeenAt", 0L),
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * پرمیوم‌کردن دستگاه (days روز؛ 0 یعنی لغو).
     * v2.27 — خروجی سه‌حالته است تا پنل پیام صادقانه بدهد:
     *   true  = روی سرور نشست
     *   null  = خودمان نرسیدیم (خطای شبکه — مسیر پل هم جواب نداد)
     *   false = سرور جواب داد و رد کرد (کلید اشتباه/دستگاه نامعلوم)
     */
    fun adminDevicePremium(serverUrl: String, adminKey: String, deviceId: String, days: Int): Boolean? {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/devices/$deviceId", "POST")
        return try {
            sendJson(conn, JSONObject().put("action", if (days > 0) "premium" else "revoke").put("days", days))
            if (conn.responseCode in 200..299) readOk(conn) else false
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            runCatching { conn.disconnect() }
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    // ------------------------------------------------------------------
    // Admin API — payment info (card-to-card)
    // ------------------------------------------------------------------

    /** خواندن تنظیمات پرداخت فعلی. */
    fun adminGetPayInfo(serverUrl: String, adminKey: String): PayInfo? {
        return try {
            val conn = adminConn(serverUrl, adminKey, "/api/admin/settings", "GET")
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val o = JSONObject(body)
            PayInfo(
                card = o.optString("payCard"),
                holder = o.optString("payHolder"),
                note = o.optString("payNote"),
            )
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            null
        }
    }

    /** ذخیره‌ی تنظیمات پرداخت — v2.27 سه‌حالته: true نشست / null شبکه نشد / false سرور رد کرد. */
    fun adminSavePayInfo(serverUrl: String, adminKey: String, info: PayInfo): Boolean? {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/settings", "PUT")
        return try {
            sendJson(
                conn,
                JSONObject()
                    .put("payCard", info.card)
                    .put("payHolder", info.holder)
                    .put("payNote", info.note),
            )
            if (conn.responseCode in 200..299) readOk(conn) else false
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            runCatching { conn.disconnect() }
            null
        }
    }

    // ------------------------------------------------------------------
    // v2 — کیف پول، کدهای هدیه/تخفیف، ورود اشتراک
    // ------------------------------------------------------------------

    /** وضعیت کیف پول دستگاه: موجودی + تراکنش‌ها. */
    fun walletInfo(serverUrl: String, clientToken: String, deviceId: String): WalletInfo? {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank() || deviceId.isBlank()) return null
        val url = "$base/api/client/wallet?token=" + URLEncoder.encode(clientToken, "UTF-8") +
            "&device=" + URLEncoder.encode(deviceId, "UTF-8")
        val conn = ServerLink.open(url, 8000, 12000)
        conn.setRequestProperty("Accept", "application/json")
        return try {
            if (conn.responseCode != 200) null
            else runCatching {
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                if (!o.optBoolean("ok", false)) return@runCatching null
                val txs = mutableListOf<WalletTx>()
                o.optJSONArray("txs")?.let { ta ->
                    for (i in 0 until ta.length()) {
                        val t = ta.optJSONObject(i) ?: continue
                        txs.add(
                            WalletTx(
                                id = t.optString("id"),
                                kind = t.optString("kind"),
                                amount = t.optLong("amount"),
                                label = t.optString("label"),
                                at = t.optLong("at"),
                            ),
                        )
                    }
                }
                WalletInfo(balance = o.optLong("balance", 0L), txs = txs)
            }.getOrNull()
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            null
        } finally {
            conn.disconnect()
        }
    }

    /** اجرای یک اکشن کیف پول. خروجی: Pair(ok, پیام خطا/مقدار JSON). */
    private fun walletAction(
        serverUrl: String,
        clientToken: String,
        deviceId: String,
        payload: JSONObject,
    ): Pair<Boolean, JSONObject> {
        val base = serverUrl.trim().trimEnd('/')
        if (!base.startsWith("http") || clientToken.isBlank() || deviceId.isBlank()) {
            return false to JSONObject()
        }
        val conn = ServerLink.open("$base/api/client/wallet", 8000, 15000)
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        return try {
            conn.doOutput = true
            conn.outputStream.use {
                it.write(payload.put("token", clientToken).put("device", deviceId).toString().toByteArray(Charsets.UTF_8))
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = runCatching { JSONObject(body) }.getOrDefault(JSONObject())
            (conn.responseCode == 200 && o.optBoolean("ok", false)) to o
        } catch (t: Throwable) {
            ServerLink.noteNet(t)
            false to JSONObject()
        } finally {
            conn.disconnect()
        }
    }

    /** ردیم کد هدیه — مقدار تومان اضافه‌شده یا null. */
    fun walletRedeem(serverUrl: String, clientToken: String, deviceId: String, code: String): Long? {
        val (ok, o) = walletAction(
            serverUrl, clientToken, deviceId,
            JSONObject().put("action", "redeem").put("code", code.trim().uppercase()),
        )
        return if (ok) o.optLong("amount", 0L) else null
    }

    /** بررسی کد تخفیف — درصد معتبر یا null. */
    fun promoCheck(serverUrl: String, clientToken: String, deviceId: String, code: String): Int? {
        val (ok, o) = walletAction(
            serverUrl, clientToken, deviceId,
            JSONObject().put("action", "promo").put("code", code.trim().uppercase()),
        )
        return if (ok) o.optInt("percent", 0).takeIf { it > 0 } else null
    }

    /**
     * پرداخت پلن از کیف پول — فعال‌سازی آنی.
     * خروجی: Pair(premiumUntil epoch, balance جدید) یا null در خطا.
     */
    fun walletPay(
        serverUrl: String,
        clientToken: String,
        deviceId: String,
        plan: String,
        promo: String?,
    ): Pair<Long, Long>? {
        val payload = JSONObject().put("action", "pay").put("plan", plan)
        if (!promo.isNullOrBlank()) payload.put("promo", promo.trim().uppercase())
        val (ok, o) = walletAction(serverUrl, clientToken, deviceId, payload)
        return if (ok) o.optLong("premiumUntil", 0L).takeIf { it > 0 }?.let { it to o.optLong("balance", 0L) } else null
    }

    /** فهرست کدهای هدیه/تخفیف (پنل مدیر). */
    fun adminCodes(serverUrl: String, adminKey: String): List<AdminCode> = runCatching {
        val conn = adminConn(serverUrl, adminKey, "/api/admin/codes", "GET")
        try {
            if (conn.responseCode != 200) return@runCatching emptyList()
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val out = mutableListOf<AdminCode>()
            o.optJSONArray("gift")?.let { a ->
                for (i in 0 until a.length()) {
                    val c = a.optJSONObject(i) ?: continue
                    out.add(
                        AdminCode("gift", c.optString("code"), c.optLong("amount"), 0, c.optString("usedBy"), true),
                    )
                }
            }
            o.optJSONArray("promo")?.let { a ->
                for (i in 0 until a.length()) {
                    val c = a.optJSONObject(i) ?: continue
                    out.add(
                        AdminCode("promo", c.optString("code"), 0, c.optInt("percent"), "", c.optBoolean("active", true)),
                    )
                }
            }
            out
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrDefault(emptyList())

    /** ساخت کد هدیه/تخفیف (پنل مدیر) — کد ساخته‌شده یا null. */
    fun adminCreateCode(serverUrl: String, adminKey: String, type: String, amount: Long, percent: Int, code: String): String? =
        runCatching {
            val conn = adminConn(serverUrl, adminKey, "/api/admin/codes", "POST")
            try {
                val payload = JSONObject().put("type", type)
                if (type == "gift") payload.put("amount", amount) else payload.put("percent", percent)
                if (code.isNotBlank()) payload.put("code", code.trim().uppercase())
                sendJson(conn, payload)
                if (conn.responseCode != 200) return@runCatching null
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                if (!o.optBoolean("ok", false)) null else o.optString("code").ifBlank { null }
            } finally {
                conn.disconnect()
            }
        }.onFailure { ServerLink.noteNet(it) }.getOrNull()

    /** حذف کد هدیه/تخفیف (پنل مدیر). */
    fun adminDeleteCode(serverUrl: String, adminKey: String, type: String, code: String): Boolean =
        runCatching {
            val conn = adminConn(
                serverUrl, adminKey,
                "/api/admin/codes?type=$type&code=" + URLEncoder.encode(code, "UTF-8"),
                "DELETE",
            )
            try {
                readOk(conn)
            } finally {
                conn.disconnect()
            }
        }.onFailure { ServerLink.noteNet(it) }.getOrDefault(false)

    /**
     * دانلود متن لینک اشتراک (ورود کانفیگ v2) — متن خام یا null.
     * خروجی می‌تواند base64 کل یا خط‌به‌خط لینک باشد؛ پارس در ImportSheet انجام می‌شود.
     */
    fun fetchText(url: String, timeoutMs: Int = 15000): String? {
        val u = url.trim()
        if (!u.startsWith("http")) return null
        val conn = URL(u).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.setRequestProperty("Accept", "*/*")
        conn.setRequestProperty("User-Agent", "Mianboor/2.0")
        return try {
            if (conn.responseCode != 200) null
            else conn.inputStream.bufferedReader().use { it.readText() }.take(512_000)
        } catch (t: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }
}
