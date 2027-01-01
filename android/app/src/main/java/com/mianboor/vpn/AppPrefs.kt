package com.mianboor.vpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App-wide settings & state. Defaults come from BuildConfig (injected by CI);
 * the admin screen can override server settings at runtime.
 *
 * Everything the new demo-style UI needs is persisted here: language, theme,
 * split tunneling, entitlements, orders, usage quotas and the anti-fraud ledger.
 */
object AppPrefs {

    private const val FILE = "mianboor_prefs"

    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun ed(c: Context) = p(c).edit()

    // ── server / token ────────────────────────────────────────────────

    // SERVER_URL is a safe public fallback. Tokens are secrets: they come
    // ONLY from saved prefs (set in the panel) or BuildConfig (CI secrets) —
    // never hardcoded in the repository.
    private const val FALLBACK_SERVER_URL = "https://mianboor.vercel.app"

    /** ذخیره‌شده (اگر مدیر در پنل عوض کرده) ← BuildConfig ← خالی (بدون sync). */
    private fun prefOr(loaded: String?, built: String): String =
        loaded?.trim()?.takeIf { it.isNotEmpty() }
            ?: built.trim().takeIf { it.isNotEmpty() }
            ?: ""

    fun serverUrl(c: Context): String =
        prefOr(p(c).getString("server_url", null), BuildConfig.SERVER_URL)
            .ifBlank { FALLBACK_SERVER_URL }

    fun clientToken(c: Context): String =
        prefOr(p(c).getString("client_token", null), BuildConfig.CLIENT_TOKEN)

    fun isConfigured(c: Context): Boolean =
        serverUrl(c).startsWith("http") && clientToken(c).isNotBlank()

    fun save(c: Context, url: String, token: String) {
        ed(c).putString("server_url", url.trim()).putString("client_token", token.trim()).apply()
    }

    // ── ui: language / theme / toggles ────────────────────────────────

    fun lang(c: Context): String = p(c).getString("lang", "en") ?: "en"
    fun setLang(c: Context, v: String) { ed(c).putString("lang", v).apply() }

    fun theme(c: Context): String = p(c).getString("theme", "DARK") ?: "DARK"
    fun setTheme(c: Context, v: String) { ed(c).putString("theme", v).apply() }

    fun pingLive(c: Context): Boolean = p(c).getBoolean("ping_live", true)
    fun setPingLive(c: Context, v: Boolean) { ed(c).putBoolean("ping_live", v).apply() }

    /** بستن QUIC (UDP/443) — پیش‌فرض روشن: مرورگر روی HTTP/2-TCP از داخل تونل بسیار سریع‌تر است. */
    fun blockQuic(c: Context): Boolean = p(c).getBoolean("block_quic", true)
    fun setBlockQuic(c: Context, v: Boolean) { ed(c).putBoolean("block_quic", v).apply() }

    fun killSwitch(c: Context): Boolean = p(c).getBoolean("kill_switch", true)
    fun setKillSwitch(c: Context, v: Boolean) { ed(c).putBoolean("kill_switch", v).apply() }

    fun autoConnect(c: Context): Boolean = p(c).getBoolean("auto_connect", false)
    fun setAutoConnect(c: Context, v: Boolean) { ed(c).putBoolean("auto_connect", v).apply() }

    // ── v2: محافظت اتصال و تنظیمات ضد-فیلترینگ ──

    /** تعویض خودکار سرور وقتی سرور فعال می‌میرد. */
    fun failover(c: Context): Boolean = p(c).getBoolean("failover", true)
    fun setFailover(c: Context, v: Boolean) { ed(c).putBoolean("failover", v).apply() }

    /** اتصال مجدد خودکار بعد از تغییر شبکه (وای‌فای/دیتا). */
    fun autoReconnect(c: Context): Boolean = p(c).getBoolean("auto_reconnect", true)
    fun setAutoReconnect(c: Context, v: Boolean) { ed(c).putBoolean("auto_reconnect", v).apply() }

    /** حالت ضد-فیلترینگ: normal | strict (تیکه‌تیکه‌کردن TLS). */
    fun stealth(c: Context): String = p(c).getString("stealth", "normal") ?: "normal"
    fun setStealth(c: Context, v: String) { ed(c).putString("stealth", v).apply() }

    /** DNS رمزنگاری‌شده: auto | cf | google | custom. */
    fun dnsMode(c: Context): String = p(c).getString("dns_mode", "auto") ?: "auto"
    fun setDnsMode(c: Context, v: String) { ed(c).putString("dns_mode", v).apply() }

    fun dnsCustom(c: Context): String = p(c).getString("dns_custom", "") ?: ""
    fun setDnsCustom(c: Context, v: String) { ed(c).putString("dns_custom", v.trim()).apply() }

    /** سرورهای سنجاق‌شده (★) — کلید کانفیگ‌ها. */
    fun favorites(c: Context): Set<String> = stringSet(c, "favorites")
    fun setFavorites(c: Context, v: Set<String>) { setStringSet(c, "favorites", v) }

    /** سرورهای مرده (شبیه‌سازی قطعی از موتور پینگ) — برای Failover سریع سرویس. */
    fun deadServers(c: Context): Set<String> = stringSet(c, "dead_servers")
    fun setDeadServers(c: Context, v: Set<String>) { setStringSet(c, "dead_servers", v) }

    // ── v2.7: موتور پیشرفته + گاردین + لیست سرورها ──

    /** Multiplexer — چند استریم روی یک اتصال. */
    fun mux(c: Context): Boolean = p(c).getBoolean("mux", false)
    fun setMux(c: Context, v: Boolean) { ed(c).putBoolean("mux", v).apply() }

    /** حالت پروکسی (بدون TUN) — فقط سوکس/HTTP لوکال. */
    fun proxyMode(c: Context): Boolean = p(c).getBoolean("proxy_mode", false)
    fun setProxyMode(c: Context, v: Boolean) { ed(c).putBoolean("proxy_mode", v).apply() }

    /** اشتراک‌گذاری نقطه اتصال — سوکس روی همهٔ اینترفیس‌ها باز می‌شود. */
    fun tetherOn(c: Context): Boolean = p(c).getBoolean("tether_on", false)
    fun setTetherOn(c: Context, v: Boolean) { ed(c).putBoolean("tether_on", v).apply() }

    /** پورت سوکس/HTTP لوکال. */
    fun socksPort(c: Context): Int = p(c).getInt("socks_port", 10809)
    fun setSocksPort(c: Context, v: Int) { ed(c).putInt("socks_port", v.coerceIn(1024, 65535)).apply() }

    /** دسته‌بندی سرورها بر اساس کشور. */
    fun groupCountry(c: Context): Boolean = p(c).getBoolean("group_country", false)
    fun setGroupCountry(c: Context, v: Boolean) { ed(c).putBoolean("group_country", v).apply() }

    /** مرتب‌سازی لیست سرورها: ping | az. */
    fun sortMode(c: Context): String = p(c).getString("sort_mode", "ping") ?: "ping"
    fun setSortMode(c: Context, v: String) { ed(c).putString("sort_mode", v).apply() }

    /** دسته‌های فعال گاردین — پیش‌فرض: تبلیغات + ترکر + بزرگسال. */
    fun guardian(c: Context): Set<String> {
        val saved = stringSet(c, "guardian_cats")
        if (saved.isNotEmpty()) return saved
        return setOf("ads", "trackers", "adult")
    }
    fun setGuardian(c: Context, v: Set<String>) { setStringSet(c, "guardian_cats", v) }

    /** مسدود کردن اتصالات .ir حین اتصال — دامنه‌ها و IPهای ایرانی بیرون تونل می‌مانند (v2.9.7: با رنج‌های واقعی IP). */
    fun blockIr(c: Context): Boolean = p(c).getBoolean("block_ir", false)
    fun setBlockIr(c: Context, v: Boolean) { ed(c).putBoolean("block_ir", v).apply() }

    // ── v2.9.7: fragment / قفل بیومتریک / اشتراک ─────────────────────────

    /** Fragment — تیکه‌تیکه‌کردن TLS ClientHello برای رد شدن از فیلترینگ سنگین (مستقل از حالت سخت‌گیر). */
    fun fragment(c: Context): Boolean = p(c).getBoolean("fragment", false)
    fun setFragment(c: Context, v: Boolean) { ed(c).putBoolean("fragment", v).apply() }

    // ── v2.9.8: اینترنت رایگان — پروتکل انتخابی + نتایج تست‌های اخیر (فقط بخش رایگان) ──
    fun freeProtocol(c: Context): String = p(c).getString("free_proto", "all") ?: "all"
    fun setFreeProtocol(c: Context, v: String) { ed(c).putString("free_proto", v).apply() }
    fun freeDelays(c: Context): String = p(c).getString("free_delays", "") ?: ""
    fun setFreeDelays(c: Context, v: String) { ed(c).putString("free_delays", v).apply() }

    /** v2.13 — شبکهٔ «این نشست رایگان با آن وصل شده»؛ فقط ربط به بخش رایگان دارد */
    fun freeActiveFamily(c: Context): String = p(c).getString("free_active_family", "") ?: ""
    fun setFreeActiveFamily(c: Context, v: String) { ed(c).putString("free_active_family", v).apply() }

    /**
     * v2.16.0 — حافظهٔ برندهٔ نردبان (اصل مرجع: « Learned fallback ladder»).
     * کلیدِ پله‌ای که آخرین بار واقعاً ترافیک رد کرد؛ اتصال بعدی همان خانواده
     * اول همین پله را امتحان می‌کند تا reconnect سریع باشد.
     */
    fun freeLastWinner(c: Context): String = p(c).getString("free_last_winner", "") ?: ""
    fun setFreeLastWinner(c: Context, v: String) { ed(c).putString("free_last_winner", v.trim()).apply() }

    /**
     * v3.2 — حافظهٔ برندهٔ نردبان جدا برای وای‌فای و دیتای موبایل: پله‌ای که
     * روی WiFi زنده است لزوماً روی شبکهٔ اپراتور هم زنده نیست (و برعکس).
     * کلید = "wifi" / "cell". اتصال اول مثل همیشه از حافظهٔ سراسری شروع می‌کند.
     */
    fun freeLastWinnerNet(c: Context, net: String): String =
        p(c).getString("free_lw_" + net, "") ?: ""

    fun setFreeLastWinnerNet(c: Context, net: String, v: String) {
        ed(c).putString("free_lw_" + net, v.trim()).apply()
    }

    /**
     * v3.2 — آخرین نسخه‌ای که شیت «تازه‌ها» برایش نشان داده شده؛ با ذخیرهٔ
     * همین مقدار بعد از بستن شیت، دفعهٔ بعد نمایش تکرار نمی‌شود.
     */
    fun seenWhatsNew(c: Context): String = p(c).getString("seen_whats_new", "") ?: ""
    fun setSeenWhatsNew(c: Context, v: String) { ed(c).putString("seen_whats_new", v.trim()).apply() }

    /**
     * v3.1 — حافظهٔ پله‌های مردهٔ نردبان رایگان.
     * هر پله که ترافیک واقعی رد نکند یک شمارش می‌گیرد؛ پله‌ای که ۲ بار پشت‌هم
     * مرد در نردبان بودجه‌دار (اتصال هوشمند) رد می‌شود تا بودجه روی پله‌های
     * زنده خرج شود. برنده شدن شمارش را صفر می‌کند.
     */
    private const val RUNG_FAILS = "free_rung_fails"
    fun freeRungFails(c: Context): String = p(c).getString(RUNG_FAILS, "{}") ?: "{}"
    fun bumpRungFail(c: Context, key: String) {
        val j = runCatching { JSONObject(freeRungFails(c)) }.getOrDefault(JSONObject())
        j.put(key, j.optInt(key) + 1)
        ed(c).putString(RUNG_FAILS, j.toString()).apply()
    }
    fun clearRungFail(c: Context, key: String) {
        val j = runCatching { JSONObject(freeRungFails(c)) }.getOrDefault(JSONObject())
        if (j.optInt(key) > 0) {
            j.remove(key)
            ed(c).putString(RUNG_FAILS, j.toString()).apply()
        }
    }

    // ── v2.22: شمارندهٔ اتصال موفق رایگان برای تبلیغ — فقط لایهٔ نمایش،
    //    هیچ ربطی به منطق اتصال ندارد؛ عدد پایدار در prefs می‌ماند.
    fun freeConnectCount(c: Context): Int = p(c).getInt("free_connect_count", 0)

    /** یکی بالا می‌برد و شمارهٔ جدید را برمی‌گرداند. */
    fun bumpFreeConnectCount(c: Context): Int {
        val n = freeConnectCount(c) + 1
        ed(c).putInt("free_connect_count", n).apply()
        return n
    }

    /** قفل اپ — موقع باز شدن، اثر انگشت یا گذرواژهٔ قفل خواسته می‌شود. */
    fun bioLock(c: Context): Boolean = p(c).getBoolean("bio_lock", false)
    fun setBioLock(c: Context, v: Boolean) { ed(c).putBoolean("bio_lock", v).apply() }

    /** لینک اشتراک ذخیره‌شده — خالی یعنی اشتراکی وصل نیست. */
    fun subUrl(c: Context): String = p(c).getString("sub_url", "") ?: ""
    fun setSubUrl(c: Context, v: String) { ed(c).putString("sub_url", v.trim()).apply() }

    /** آپدیت خودکار اشتراک (وقتی اپ باز است). */
    fun subAuto(c: Context): Boolean = p(c).getBoolean("sub_auto", true)
    fun setSubAuto(c: Context, v: Boolean) { ed(c).putBoolean("sub_auto", v).apply() }

    /** آخرین بار که اشتراک با موفقیت تازه شد. */
    fun subLastAt(c: Context): Long = p(c).getLong("sub_last_at", 0L)
    fun setSubLastAt(c: Context, v: Long) { ed(c).putLong("sub_last_at", v).apply() }

    /** کانفیگ‌های آمده از اشتراک — جدا از ورود دستی تا آپدیت، دستی‌ها را خراب نکند. */
    fun subConfigs(c: Context): List<LocalConfig> {
        val a = JSONArray(p(c).getString("sub_links", "[]") ?: "[]")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            LocalConfig(
                id = o.optString("id"), name = o.optString("name"),
                country = o.optString("country"), link = o.optString("link"),
                premium = o.optBoolean("premium", false), enabled = o.optBoolean("enabled", true),
            )
        }
    }

    fun setSubConfigs(c: Context, list: List<LocalConfig>) {
        val a = JSONArray()
        list.forEach { l ->
            a.put(JSONObject()
                .put("id", l.id).put("name", l.name).put("country", l.country)
                .put("link", l.link).put("premium", l.premium).put("enabled", l.enabled))
        }
        ed(c).putString("sub_links", a.toString()).apply()
    }

    // ── v2.8: گذرواژهٔ قفل اپ + حذف حساب (پنل حساب) ───────────────────

    /** گذرواژهٔ محافظت حساب — خالی یعنی بدون قفل. */
    fun appPass(c: Context): String = p(c).getString("app_pass", "") ?: ""
    fun setAppPass(c: Context, v: String) { ed(c).putString("app_pass", v.trim()).apply() }

    /** حذف حساب: پاک‌کردن کامل داده‌های محلی (توکن، سرورها، تنظیمات). */
    fun wipeAll(c: Context) { p(c).edit().clear().commit() }

    // ── split tunneling ───────────────────────────────────────────────

    fun splitMode(c: Context): String = p(c).getString("split_mode", "exclude") ?: "exclude"
    fun setSplitMode(c: Context, v: String) { ed(c).putString("split_mode", v).apply() }

    fun splitApps(c: Context): List<String> =
        p(c).getString("split_apps", "")?.split(",").orEmpty().filter { it.isNotBlank() }

    fun setSplitApps(c: Context, apps: List<String>) {
        ed(c).putString("split_apps", apps.joinToString(",")).apply()
    }

    // ── v2.1: وضعیت قبلی تونل‌گذاری — پروکسی تلگرام موقتاً allowlist تلگرام می‌گذارد؛
    //    با اولین اتصال عادی بعد از آن، وضعیت واقعی کاربر از این کلیدها برمی‌گردد ──

    fun prevSplitMode(c: Context): String = p(c).getString("prev_split_mode", "") ?: ""

    fun prevSplitApps(c: Context): List<String> =
        p(c).getString("prev_split_apps", "")?.split(",").orEmpty().filter { it.isNotBlank() }

    fun setPrevSplit(c: Context, mode: String, apps: List<String>) {
        ed(c).putString("prev_split_mode", mode).putString("prev_split_apps", apps.joinToString(",")).apply()
    }

    fun clearPrevSplit(c: Context) {
        ed(c).remove("prev_split_mode").remove("prev_split_apps").apply()
    }

    // ── config overrides (admin) ───────────────────────────────────

    fun premiumOv(c: Context): Map<String, Boolean> {
        val o = JSONObject(p(c).getString("premium_ov", "{}") ?: "{}")
        val m = mutableMapOf<String, Boolean>()
        o.keys().forEach { k -> m[k] = o.optBoolean(k, false) }
        return m
    }

    fun setPremiumOv(c: Context, m: Map<String, Boolean>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        ed(c).putString("premium_ov", o.toString()).apply()
    }

    // ── کشورِ بازنویسی‌شده (تغییر پرچم از پنل مدیر — نسخهٔ ۲٫۱٫۱) ──
    // کلید = "srv:<id>" یا "loc:<id>" — مقدار = کد کشور یا "gift"
    fun countryOv(c: Context): Map<String, String> {
        val o = JSONObject(p(c).getString("country_ov", "{}") ?: "{}")
        val m = mutableMapOf<String, String>()
        o.keys().forEach { k -> m[k] = o.optString(k) }
        return m
    }

    fun setCountryOv(c: Context, m: Map<String, String>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        ed(c).putString("country_ov", o.toString()).apply()
    }

    fun stringSet(c: Context, key: String): Set<String> {
        val a = JSONArray(p(c).getString(key, "[]") ?: "[]")
        return buildSet { for (i in 0 until a.length()) add(a.optString(i)) }
    }

    fun setStringSet(c: Context, key: String, values: Set<String>) {
        val a = JSONArray()
        values.forEach { a.put(it) }
        ed(c).putString(key, a.toString()).apply()
    }

    // ── local (admin-added) configs ───────────────────────────────────

    data class LocalConfig(
        val id: String, val name: String, val country: String,
        val link: String, val premium: Boolean, val enabled: Boolean,
    )

    fun localConfigs(c: Context): List<LocalConfig> {
        val a = JSONArray(p(c).getString("local_configs", "[]") ?: "[]")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            LocalConfig(
                id = o.optString("id"), name = o.optString("name"),
                country = o.optString("country"), link = o.optString("link"),
                premium = o.optBoolean("premium", false), enabled = o.optBoolean("enabled", true),
            )
        }
    }

    fun setLocalConfigs(c: Context, list: List<LocalConfig>) {
        val a = JSONArray()
        list.forEach { l ->
            a.put(JSONObject()
                .put("id", l.id).put("name", l.name).put("country", l.country)
                .put("link", l.link).put("premium", l.premium).put("enabled", l.enabled))
        }
        ed(c).putString("local_configs", a.toString()).apply()
    }

    fun addLocalConfig(c: Context, name: String, country: String, link: String, premium: Boolean) {
        val cur = localConfigs(c).toMutableList()
        cur.add(0, LocalConfig("L${System.currentTimeMillis()}", name, country, link, premium, true))
        setLocalConfigs(c, cur)
    }

    // ── server cache (so the UI shows servers instantly) ──────────────

    data class CachedConfig(
        val id: String, val name: String, val country: String,
        val link: String, val premium: Boolean, val active: Boolean = true,
    )

    fun serverCache(c: Context): List<CachedConfig> {
        val a = JSONArray(p(c).getString("server_cache", "[]") ?: "[]")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            CachedConfig(
                id = o.optString("id"), name = o.optString("name"),
                country = o.optString("country"), link = o.optString("link"),
                premium = o.optBoolean("premium", false), active = o.optBoolean("active", true),
            )
        }
    }

    fun setServerCache(c: Context, list: List<CachedConfig>) {
        val a = JSONArray()
        list.forEach { s ->
            a.put(JSONObject()
                .put("id", s.id).put("name", s.name).put("country", s.country)
                .put("link", s.link).put("premium", s.premium).put("active", s.active))
        }
        ed(c).putString("server_cache", a.toString()).apply()
    }

    // ── v2.28 — اسنپ‌شات عمومی کلاینت (پشتیبان ایران‌بدون-VPN) ──
    // آخرین JSON سالم از /api/client/snapshot (سرور یا آینه‌های jsDelivr).
    // فقط دادهٔ عمومی: کانفیگ‌های رایگان، اعلان‌ها، پروکسی تلگرام، اعلام نسخه.

    fun snapshotJson(c: Context): String = p(c).getString("snapshot_json", "") ?: ""
    fun setSnapshotJson(c: Context, v: String) { ed(c).putString("snapshot_json", v).apply() }
    fun snapshotAt(c: Context): Long = p(c).getLong("snapshot_at", 0L)
    fun setSnapshotAt(c: Context, v: Long) { ed(c).putLong("snapshot_at", v).apply() }

    // ── selection ─────────────────────────────────────────────────────

    fun selectedKey(c: Context): String? = p(c).getString("selected_key", null)
    fun setSelectedKey(c: Context, v: String?) { ed(c).putString("selected_key", v).apply() }

    // ── entitlement (plan) ────────────────────────────────────────────

    fun plan(c: Context): String = p(c).getString("plan", "free") ?: "free"
    fun planExpiresAt(c: Context): Long = p(c).getLong("plan_expires_at", 0L)

    fun setPlan(c: Context, plan: String, expiresAt: Long) {
        ed(c).putString("plan", plan).putLong("plan_expires_at", expiresAt).apply()
    }

    // ── monthly usage quota ───────────────────────────────────────────

    private fun monthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    fun usageBytes(c: Context): Long {
        val key = monthKey()
        val stored = p(c).getString("usage_month", key) ?: key
        if (stored != key) return 0L            // new month → fresh quota
        return p(c).getLong("usage_bytes", 0L)
    }

    fun addUsage(c: Context, bytes: Long) {
        val cur = usageBytes(c)
        ed(c).putString("usage_month", monthKey()).putLong("usage_bytes", cur + bytes).apply()
    }

    fun resetUsage(c: Context) {
        ed(c).putString("usage_month", monthKey()).putLong("usage_bytes", 0L).apply()
    }

    // ── anti-fraud device ledger ──────────────────────────────────────

    fun deviceId(c: Context): String = p(c).getString("device_id", "") ?: ""
    fun setDeviceId(c: Context, v: String) { ed(c).putString("device_id", v).apply() }

    fun trialUsed(c: Context): Boolean = p(c).getBoolean("trial_used", false)
    fun setTrialUsed(c: Context, v: Boolean) { ed(c).putBoolean("trial_used", v).apply() }

    fun reinstalls(c: Context): Int = p(c).getInt("reinstalls", 0)
    fun setReinstalls(c: Context, v: Int) { ed(c).putInt("reinstalls", v).apply() }

    // ── orders ────────────────────────────────────────────────────────

    fun orders(c: Context): List<Order> {
        val a = JSONArray(p(c).getString("orders", "[]") ?: "[]")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Order(
                id = o.optString("id"), plan = o.optString("plan"), price = o.optLong("price"),
                device = o.optString("device"), via = o.optString("via"),
                at = o.optLong("at"), status = o.optString("status", "pending"),
            )
        }
    }

    fun setOrders(c: Context, list: List<Order>) {
        val a = JSONArray()
        list.forEach { o ->
            a.put(JSONObject()
                .put("id", o.id).put("plan", o.plan).put("price", o.price)
                .put("device", o.device).put("via", o.via)
                .put("at", o.at).put("status", o.status))
        }
        ed(c).putString("orders", a.toString()).apply()
    }

    fun addOrder(c: Context, o: Order) {
        setOrders(c, listOf(o) + orders(c))
    }

    // ── panel credentials (first login sets them — nothing hardcoded) ──

    fun adminUser(c: Context): String = p(c).getString("admin_user", "") ?: ""
    fun adminPass(c: Context): String = p(c).getString("admin_pass", "") ?: ""
    fun setAdminPass(c: Context, v: String) { ed(c).putString("admin_pass", v).apply() }

    /** First entry sets the credentials; afterwards they are required. */
    fun checkAdminLogin(c: Context, u: String, pass: String): Boolean {
        val saved = adminPass(c)
        if (saved.isBlank()) {
            if (pass.length < 6) return false
            ed(c).putString("admin_user", u.ifBlank { "admin" }).putString("admin_pass", pass).apply()
            return true
        }
        return u == adminUser(c) && pass == saved
    }

    /**
     * کلید مدیر سرور — پیش‌فرض از BuildConfig.ADMIN_KEY (که CI از secret تزریق می‌کند)
     * تا انتشار کانفیگ و مدیریت کاربران بدون تنظیم دستی کار کند. از تب Server قابل
     * تغییر است (مثلاً اگر کلید سرور عوض شد).
     */
    fun adminServerKey(c: Context): String =
        p(c).getString("admin_server_key", BuildConfig.ADMIN_KEY)?.trim() ?: ""
    fun setAdminServerKey(c: Context, v: String) { ed(c).putString("admin_server_key", v.trim()).apply() }

    /**
     * رمز مدیر سرور (ADMIN_PASSWORD روی هاست) — برای fallback کوکی وقتی سرور
     * قدیمی است و x-admin-key را نمی‌شناسد. پیش‌فرض خالی است؛ در تب Server
     * تنظیم می‌شود.
     */
    fun adminServerPass(c: Context): String =
        p(c).getString("admin_server_pass", "")?.trim() ?: ""
    fun setAdminServerPass(c: Context, v: String) {
        ed(c).putString("admin_server_pass", v.trim()).apply()
        com.mianboor.vpn.MianboorApi.adminResetCookie()
    }

    // ── last connected server (auto-connect on boot) ──────────────────

    fun lastLink(c: Context): String = p(c).getString("last_link", "") ?: ""
    fun lastName(c: Context): String = p(c).getString("last_name", "") ?: ""
    fun lastCountry(c: Context): String = p(c).getString("last_country", "") ?: ""

    fun setLastServer(c: Context, link: String, name: String, country: String) {
        ed(c).putString("last_link", link).putString("last_name", name).putString("last_country", country).apply()
    }

    // ── sync status (for the servers screen) ──────────────────────

    fun lastSyncAt(c: Context): Long = p(c).getLong("last_sync_at", 0L)
    fun lastSyncOk(c: Context): Boolean = p(c).getBoolean("last_sync_ok", false)

    fun setSyncStatus(c: Context, ok: Boolean) {
        ed(c).putLong("last_sync_at", System.currentTimeMillis()).putBoolean("last_sync_ok", ok).apply()
    }

    /** آخرین پیام خطای سنک — برای نمایش در بخش سرورها (دیاگ نوز). */
    fun lastSyncError(c: Context): String = p(c).getString("last_sync_error", "") ?: ""
    fun setSyncError(c: Context, msg: String) {
        ed(c).putString("last_sync_error", msg.take(160)).apply()
    }

    /** نسخهٔ جدید اعلام‌شده از سرور — لینک دانلود (fallback: releases گیت‌هاب). */
    fun latestUpdateUrl(c: Context): String = p(c).getString("latest_update_url", "") ?: ""
    fun setLatestUpdateUrl(c: Context, v: String) { ed(c).putString("latest_update_url", v.trim()).apply() }

    /** v2.13.1: آخرین نسخه‌ای که برای آن «نسخهٔ جدید» نوتیف سیستم فرستاده شده —
     *  تا هر نسخه فقط یک‌بار نوتیف بخورد، نه هر بار باز شدن اپ. */
    fun notifiedLatestName(c: Context): String = p(c).getString("notified_latest_name", "") ?: ""
    fun setNotifiedLatestName(c: Context, v: String) { ed(c).putString("notified_latest_name", v.trim()).apply() }

    /** نسخهٔ سرور که آخرین سنک از آن آمد ("2.0.0") — برای دیاگ نوز. */
    fun serverBuild(c: Context): String = p(c).getString("server_build", "") ?: ""
    fun setServerBuild(c: Context, v: String) { ed(c).putString("server_build", v.take(24)).apply() }

    /** v2.24 — اثر وضعیت توزیع سرور («rev») که آخرین سنک کامل از آن آمد؛
     *  در پایش سبک هر ۳۰ ثانیه مقایسه می‌شود — تغییرش یعنی سنک کامل لازم است. */
    fun serverRev(c: Context): String = p(c).getString("server_rev", "") ?: ""
    fun setServerRev(c: Context, v: String) { ed(c).putString("server_rev", v.take(32)).apply() }

    // ── v2.25 — پرچم‌های دسترس‌پذیری از سرور (پنل مدیر کنترل می‌کند) ──────
    // srv_app_mode: "sell" (پیش‌فرض) | "free_all" — حالت «همه‌چیز رایگان»:
    //   سرور همهٔ کانفیگ‌های فعال (حتی VIP) را می‌دهد و اپ UIهای فروش را مخفی می‌کند.
    // srv_free_net: بخش «اینترنت رایگان» دیده شود (true پیش‌فرض) یا نه.
    // هیچ‌وقت با مقادیر پیش‌فرضِ محلی قفل نمی‌شویم: مقدار نامعتبر = پیش‌فرض.
    fun serverAppMode(c: Context): String =
        p(c).getString("srv_app_mode", "sell")?.takeIf { it == "free_all" || it == "sell" } ?: "sell"
    fun setServerAppMode(c: Context, v: String) {
        ed(c).putString("srv_app_mode", if (v == "free_all") "free_all" else "sell").apply()
    }
    fun serverFreeNet(c: Context): Boolean = p(c).getBoolean("srv_free_net", true)
    fun setServerFreeNet(c: Context, v: Boolean) { ed(c).putBoolean("srv_free_net", v).apply() }

    // ── v2.24 — آخرین اتصال واقعیِ موفق هر خانوادهٔ بخش رایگان ─────
    // فقط زمان واقعیِ اتصال موفق ذخیره می‌شود (هیچ عدد ساختگی)؛ خانه‌های
    // موتوردار که تست زندهٔ ارزان ندارند، همین را نشان می‌دهند: «آخرین بار
    // واقعاً وصل شد» یا «موتور».

    /** JSON { "masque": 1730000000000, ... } — زمان آخرین اتصال موفق واقعی هر خانواده. */
    fun freeFamilyOk(c: Context): String = p(c).getString("free_family_ok", "") ?: ""
    fun setFreeFamilyOk(c: Context, v: String) { ed(c).putString("free_family_ok", v.take(900)).apply() }

    /** ثبت اتصال موفق خانوادهٔ فعال بخش رایگان — فقط زمان واقعی. */
    fun markFreeFamilyOk(c: Context, key: String) {
        if (key.isBlank()) return
        val j = runCatching { org.json.JSONObject(freeFamilyOk(c)) }.getOrDefault(org.json.JSONObject())
        j.put(key, System.currentTimeMillis())
        // سقف ۱۲ خانواده — قدیمی‌ترها حذف می‌شوند
        val keys = j.keys().asSequence().toList()
        if (keys.size > 12) {
            keys.sortedBy { j.optLong(it) }.take(keys.size - 12).forEach { j.remove(it) }
        }
        setFreeFamilyOk(c, j.toString())
    }

    /** آخرین اتصال موفق واقعی خانواده (ms) یا 0. */
    fun freeFamilyOkAt(c: Context, key: String): Long =
        runCatching { org.json.JSONObject(freeFamilyOk(c)).optLong(key, 0L) }.getOrDefault(0L)

    // ── origin IP cache (fetched BEFORE connecting, so it is the user's real IP) ──

    fun ipInfo(c: Context): Pair<String, String>? {
        val raw = p(c).getString("ip_info", null) ?: return null
        val a = raw.split("|")
        return if (a.size == 2 && a[0].isNotBlank()) a[0] to a[1] else null
    }

    fun setIpInfo(c: Context, ip: String, cc: String) {
        ed(c).putString("ip_info", "$ip|$cc").putLong("ip_at", System.currentTimeMillis()).apply()
    }

    fun ipInfoAge(c: Context): Long = p(c).getLong("ip_at", 0L)

    // ── update checker throttle ──

    fun lastUpdateCheck(c: Context): Long = p(c).getLong("update_check_at", 0L)
    fun setUpdateChecked(c: Context) { ed(c).putLong("update_check_at", System.currentTimeMillis()).apply() }

    // ── monthly per-app traffic (UsageTracker) ──

    fun appSnap(c: Context): String = p(c).getString("app_snap", "{}") ?: "{}"
    fun setAppSnap(c: Context, v: String) { ed(c).putString("app_snap", v).apply() }
    fun appMonthKey(c: Context): String = p(c).getString("app_month", "") ?: ""
    fun setAppMonth(c: Context, key: String, acc: String) { ed(c).putString("app_month", key).putString("app_acc", acc).apply() }
    fun appAcc(c: Context): String = p(c).getString("app_acc", "{}") ?: "{}"

    // ── v2: تاریخچهٔ مصرف روزانه (۱۴ روز اخیر) — برای نمودار ──

    private fun dayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** Map از "yyyy-MM-dd" به بایت‌های مصرف‌شدهٔ آن روز — فقط ۱۴ روز آخر نگه داشته می‌شود. */
    fun dailyUsage(c: Context): Map<String, Long> {
        val o = JSONObject(p(c).getString("daily_usage", "{}") ?: "{}")
        val m = mutableMapOf<String, Long>()
        o.keys().forEach { k -> m[k] = o.optLong(k, 0L) }
        return m
    }

    fun addDailyUsage(c: Context, bytes: Long) {
        if (bytes <= 0) return
        val o = JSONObject(p(c).getString("daily_usage", "{}") ?: "{}")
        val key = dayKey()
        o.put(key, o.optLong(key, 0L) + bytes)
        // فقط ۱۴ روز آخر
        val cutoff = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 14L * 86_400_000))
        o.keys().asSequence().toList().forEach { k -> if (k < cutoff) o.remove(k) }
        ed(c).putString("daily_usage", o.toString()).apply()
    }

    // ── monthly per-server traffic ──

    fun srvMonthKey(c: Context): String = p(c).getString("srv_month", "") ?: ""
    fun srvAcc(c: Context): String = p(c).getString("srv_acc", "{}") ?: "{}"
    fun setSrvAcc(c: Context, key: String, acc: String) { ed(c).putString("srv_month", key).putString("srv_acc", acc).apply() }

    // ── order outbox: orders that failed to reach the server — retried on every sync ──

    fun unsentOrders(c: Context): JSONArray = JSONArray(p(c).getString("unsent_orders", "[]") ?: "[]")
    fun setUnsentOrders(c: Context, a: JSONArray) { ed(c).putString("unsent_orders", a.toString()).apply() }

    // ── اعلان‌ها (صندوق + پاپ‌آپ) ──

    fun noticesCache(c: Context): List<Notice> {
        val a = JSONArray(p(c).getString("notices_cache", "[]") ?: "[]")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val kind = if (o.optString("kind") == "popup") "popup" else "inbox"
            val chArr = o.optJSONArray("ch")
            val channels = mutableListOf<String>()
            if (chArr != null) {
                for (j in 0 until chArr.length()) {
                    val v = chArr.optString(j)
                    if (v == "inbox" || v == "popup" || v == "push") channels.add(v)
                }
            }
            if (channels.isEmpty()) channels.add(kind)
            Notice(
                id = o.optString("id"), title = o.optString("title"),
                body = o.optString("body"),
                kind = kind,
                createdAt = o.optLong("at"), read = o.optBoolean("read", false),
                ntype = o.optString("nt", "info"), audience = o.optString("au", "all"),
                channels = channels,
            )
        }
    }

    fun setNoticesCache(c: Context, list: List<Notice>) {
        val a = JSONArray()
        list.forEach { n ->
            val ch = JSONArray()
            n.channels.forEach { ch.put(it) }
            a.put(JSONObject()
                .put("id", n.id).put("title", n.title).put("body", n.body)
                .put("kind", n.kind).put("at", n.createdAt).put("read", n.read)
                .put("nt", n.ntype).put("au", n.audience).put("ch", ch))
        }
        ed(c).putString("notices_cache", a.toString()).apply()
    }

    /** اعلان‌های پاپ‌آپ که یک‌بار نمایش داده شده‌اند — تا دوباره تکرار نشوند. */
    fun popupSeen(c: Context): Set<String> = stringSet(c, "popup_seen")
    fun addPopupSeen(c: Context, id: String) { setStringSet(c, "popup_seen", popupSeen(c) + id) }

    // ── v2.17: تایمر اتصال + حالت‌های سریع + پوش ──────────────────────

    /** قطع خودکار VPN بعد از X دقیقه — 0 یعنی خاموش. داخل خود سرویس چک می‌شود. */
    fun disconnectAfterMin(c: Context): Int = p(c).getInt("disconnect_after_min", 0)
    fun setDisconnectAfterMin(c: Context, v: Int) { ed(c).putInt("disconnect_after_min", v.coerceAtLeast(0)).apply() }

    /** اتصال خودکار در ساعت مشخص — "HH:MM" یا خالی (خاموش). AlarmManager روزانه. */
    fun autoConnectAt(c: Context): String = p(c).getString("auto_connect_at", "") ?: ""
    fun setAutoConnectAt(c: Context, v: String) { ed(c).putString("auto_connect_at", v.trim()).apply() }

    /** حالت سریع: normal | gaming | streaming | download — روی fragment/mux اثر واقعی دارد. */
    fun profileMode(c: Context): String = p(c).getString("profile_mode", "normal") ?: "normal"
    fun setProfileMode(c: Context, v: String) { ed(c).putString("profile_mode", v).apply() }

    /** اعلان‌های push که نوتیف سیستم برایشان فرستاده شده — تا پایش دوره‌ای تکرارشان نکند. */
    fun pushedNotices(c: Context): Set<String> = stringSet(c, "pushed_notices")
    fun addPushedNotice(c: Context, id: String) { setStringSet(c, "pushed_notices", pushedNotices(c) + id) }

    /**
     * v2.32.1 — ضدتکرار نوتیف صندوق (id 4101): اعلان‌هایی که برایشان نوتیف
     * سیستم فرستاده شده. ریشهٔ «نوتیف پشت‌سرهم»: مقایسهٔ شمارندهٔ نخوانده‌ها
     * بین دو منبع ناهمگون (سرور زنده ↔ اسنپ‌شات) مدام آستانه را رد می‌کرد.
     * حالا هر id اعلان فقط یک‌بار در عمر اپ نوتیف می‌گیرد — پاک‌شدنش توسط
     * کاربر دیگر دلیلی برای دوباره‌آمدن نیست.
     */
    fun sysNotifiedNotices(c: Context): Set<String> = stringSet(c, "sys_notified_notices")
    fun addSysNotifiedNotices(c: Context, ids: List<String>) {
        if (ids.isEmpty()) return
        val all = (sysNotifiedNotices(c) + ids).toMutableList()
        // مجموعهٔ dedupe محدود بماند
        while (all.size > 300) all.removeAt(0)
        setStringSet(c, "sys_notified_notices", all.toSet())
    }
}
