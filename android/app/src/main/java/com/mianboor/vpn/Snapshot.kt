package com.mianboor.vpn

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ── اسنپ‌شات عمومی کلاینت (v2.28) — ستون فقرات «ایران بدون VPN» ──
 *
 * مسئله: دامنهٔ سرور (vercel.app) روی اینترنت ایرانسل/همراه‌اول بدون VPN اغلب
 * فیلتر است. پلِ fragment داخل اپ (ServerLink) خیلی جاها بازش می‌کند، اما نه
 * همیشه. نتیجهٔ قبلی: کاربر بدون VPN نه لیست سرور می‌دید، نه اعلان می‌گرفت، نه
 * آپدیت پیدا می‌شد و نه لیست پروکسی تلگرام بالا می‌آمد.
 *
 * راه‌حل — چهار کانال مستقل برای همان دادهٔ عمومی (به‌ترتیب تازگی):
 *
 *   ۱) سرور خودمان  {base}/api/client/snapshot  (مسیر مستقیم یا پل ServerLink)
 *   ۲) آینه‌های jsDelivr  cdn.jsdelivr.net/gh/…@main/public/snapshot.json
 *      (+ فست‌لی/جی‌کور/تستینگ‌سی‌اف) — روی اپراتورهای ایران معمولاً باز است؛
 *      فایل هر ۳ ساعت توسط CI تازه می‌شود
 *   ۳) کش آخرین موفقیت داخل prefs
 *   ۴) فایل باندل‌شدهٔ APK (client_snapshot.json — هر بیلد CI تازه‌اش می‌کند)
 *
 * فقط دادهٔ «عمومی» در اسنپ‌شات هست: کانفیگ‌های رایگانِ فعال، اعلان‌های عمومی،
 * پروکسی‌های تلگرام و اعلام نسخهٔ جدید. وضعیت پرمیوم هر دستگاه فقط از sync
 * اصلی می‌آید — هیچ تصمیم دسترسی‌ای از این فایل گرفته نمی‌شود.
 *
 * این آبجکت «فقط حمل‌ونقل + خواندن» است: هیچ عدد ساختگی و هیچ وضعیت نمایشی‌ای
 * نمی‌سازد؛ لیست واقعی‌است یا نیست.
 */
object Snapshot {

    private const val MAX_AGE_MS = 30 * 60_000L // تازگی کش برای ensureFresh

    /** آینه‌های عمومی — همهٔ رسمیِ jsDelivr با بک‌اندهای CDN متفاوت. */
    private val MIRRORS = listOf(
        "https://cdn.jsdelivr.net/gh/mostafaiekii/mianboor@main/public/snapshot.json",
        "https://fastly.jsdelivr.net/gh/mostafaiekii/mianboor@main/public/snapshot.json",
        "https://gcore.jsdelivr.net/gh/mostafaiekii/mianboor@main/public/snapshot.json",
        "https://testingcf.jsdelivr.net/gh/mostafaiekii/mianboor@main/public/snapshot.json",
    )

    // ── تازه‌سازی ─────────────────────────────────────────────────────

    /**
     * تلاش برای گرفتن اسنپ‌شات تازه: اول سرور خودمان (با پل ServerLink در خطا)،
     * بعد آینه‌های عمومی. هر موفقیت در prefs کش می‌شود.
     * خروجی true یعنی دادهٔ تازهٔ سالم ذخیره شد.
     */
    fun refresh(context: Context, base: String): Boolean {
        val b = base.trim().trimEnd('/')
        if (b.startsWith("http")) {
            fetchViaServerLink("$b/api/client/snapshot")?.let { return store(context, it) }
        }
        // آینه‌ها: اتصال سادهٔ مستقیم — jsDelivr دامنهٔ سرور خودمان نیست و
        // نباید به ServerLink گزارش شود (پrobeBase فقط برای دامنهٔ خودمان است)
        for (m in MIRRORS) {
            fetchPlain(m)?.let { return store(context, it) }
        }
        return false
    }

    /** فقط وقتی کش کهنه/خالی است تازه‌سازی می‌کند — برای مسیرهای تعاملی UI. */
    fun ensureFresh(context: Context, base: String) {
        val at = AppPrefs.snapshotAt(context)
        if (at > 0L && System.currentTimeMillis() - at < MAX_AGE_MS) return
        runCatching { refresh(context, base) }
    }

    private fun store(context: Context, body: String): Boolean {
        val j = runCatching { JSONObject(body) }.getOrNull() ?: return false
        if (!j.optBoolean("ok", false)) return false
        AppPrefs.setSnapshotJson(context, j.toString())
        AppPrefs.setSnapshotAt(context, System.currentTimeMillis())
        return true
    }

    // ── خواندن (بدون شبکه — همیشه فوری و بی‌خطر برای UI) ─────────────

    /** منبع خواندن: کش prefs → باندل APK. null یعنی هیچ داده‌ای نیست. */
    private fun read(context: Context): JSONObject? {
        AppPrefs.snapshotJson(context).takeIf { it.isNotBlank() }?.let {
            val j = runCatching { JSONObject(it) }.getOrNull()
            if (j != null && j.optBoolean("ok", false)) return j
        }
        // آخرین پناه: فایل باندل‌شدهٔ همین APK (هر بیلد CI تازه‌اش می‌کند)
        return runCatching {
            context.assets.open("client_snapshot.json").bufferedReader().use { it.readText() }
        }.getOrNull()?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()?.takeIf { it.optBoolean("ok", false) }
        }
    }

    /** کانفیگ‌های رایگانِ فعال از اسنپ‌شات — برای پر کردن لیست وقتی sync نمی‌رسد. */
    fun freeConfigs(context: Context): List<RemoteConfig> {
        val j = read(context) ?: return emptyList()
        val arr = j.optJSONArray("configs") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val link = o.optString("link")
            if (link.isBlank()) return@mapNotNull null
            RemoteConfig(
                id = "snap:" + o.optString("id", link.hashCode().toString()),
                name = o.optString("name").ifBlank { "Free" },
                country = o.optString("country").ifBlank { "—" },
                link = link,
                premium = false, // اسنپ‌شات عمومی فقط رایگان دارد
                active = true,
            )
        }
    }

    /** اعلان‌های عمومی از اسنپ‌شات (شبکهٔ اصلی جواب نداده). */
    fun notices(context: Context): List<Notice> {
        val j = read(context) ?: return emptyList()
        val arr = j.optJSONArray("notices") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isBlank()) return@mapNotNull null
            val channels = mutableListOf<String>()
            o.optJSONArray("channels")?.let { ca ->
                for (k in 0 until ca.length()) {
                    val c = ca.optString(k)
                    if (c == "inbox" || c == "popup" || c == "push") channels.add(c)
                }
            }
            if (channels.isEmpty()) channels.add("inbox")
            Notice(
                id = id,
                title = o.optString("title").ifBlank { "Mianboor" },
                body = o.optString("body"),
                kind = if (channels.contains("popup")) "popup" else "inbox",
                createdAt = o.optLong("createdAt", 0L),
                read = false,
                ntype = listOf("info", "gift", "warn", "update").firstOrNull { it == o.optString("ntype") } ?: "info",
                audience = o.optString("audience").ifBlank { "all" },
                channels = channels,
            )
        }.filter { it.audience != "premium" }
    }

    /** پروکسی‌های تلگرام فعال از اسنپ‌شات. */
    fun tgProxies(context: Context): List<TgProxy> {
        val j = read(context) ?: return emptyList()
        val arr = j.optJSONArray("tgProxies") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val server = o.optString("server")
            val port = o.optInt("port", 0)
            if (server.isBlank() || port <= 0) return@mapNotNull null
            TgProxy(
                title = o.optString("title").ifBlank { server },
                server = server,
                port = port,
                kind = if (o.optString("kind") == "socks") "socks" else "mtproto",
                id = "",
                secret = o.optString("secret"),
                country = o.optString("country"),
                latency = 999,
            )
        }
    }

    /** اعلام نسخهٔ جدید از اسنپ‌شات — مسیر پشتیبان چک آپدیت. */
    fun update(context: Context, base: String): Updater.Release? {
        val j = read(context) ?: return null
        val u = j.optJSONObject("update") ?: return null
        val ver = u.optString("version").trim()
        if (ver.isBlank()) return null
        var url = u.optString("apkUrl").trim()
        if (url.startsWith("/")) url = base.trimEnd('/') + url
        return Updater.Release(
            version = Updater.cleanVer(ver),
            apkUrl = url,
            sizeBytes = -1L,
            notes = u.optString("notes").take(400),
        )
    }

    // ── حمل‌ونقل ─────────────────────────────────────────────────────

    /** از سرور خودمان — از لایهٔ مسیر زنده (پل fragment در شکست شبکه‌ای). */
    private fun fetchViaServerLink(urlStr: String): String? = runCatching {
        val conn = ServerLink.open(urlStr, 6000, 10000)
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode != 200) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.onFailure { ServerLink.noteNet(it) }.getOrNull()

    /** از آینه‌های عمومی — اتصال مستقیم ساده، بدون ServerLink. */
    private fun fetchPlain(urlStr: String): String? = runCatching {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 10000
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode != 200) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
