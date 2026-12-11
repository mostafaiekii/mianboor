package com.mianboor.vpn

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.17 — پشتیبان‌گیری/بازگردانی تنظیمات در یک فایل JSON.
 *
 * شامل: تنظیمات اپ، توکن اتصال به سرور، کانفیگ‌های دستی و اشتراک، علاقه‌مندی‌ها،
 * کلیدهای پنل، حالت سریع و تایمر.
 *
 * عمداً شامل نمی‌شود: شناسهٔ دستگاه و سابقهٔ آزمایش/نصب دوباره (ضد-تقلب)، آمار مصرف،
 * سفارش‌ها و کش اعلان‌ها — این‌ها مال خود دستگاه‌اند و جابه‌جاشاندن، اعتبارسنجی سرور
 * و سهمیه‌ها را خراب می‌کند.
 */
object BackupManager {

    private const val APP_TAG = "mianboor-backup"

    fun export(context: Context, uri: Uri): Boolean = runCatching {
        val c = context
        val prefs = JSONObject()
            .put("server_url", AppPrefs.serverUrl(c))
            .put("client_token", AppPrefs.clientToken(c))
            .put("lang", AppPrefs.lang(c))
            .put("theme", AppPrefs.theme(c))
            .put("ping_live", AppPrefs.pingLive(c))
            .put("block_quic", AppPrefs.blockQuic(c))
            .put("kill_switch", AppPrefs.killSwitch(c))
            .put("auto_connect", AppPrefs.autoConnect(c))
            .put("failover", AppPrefs.failover(c))
            .put("auto_reconnect", AppPrefs.autoReconnect(c))
            .put("stealth", AppPrefs.stealth(c))
            .put("dns_mode", AppPrefs.dnsMode(c))
            .put("dns_custom", AppPrefs.dnsCustom(c))
            .put("mux", AppPrefs.mux(c))
            .put("proxy_mode", AppPrefs.proxyMode(c))
            .put("tether_on", AppPrefs.tetherOn(c))
            .put("socks_port", AppPrefs.socksPort(c))
            .put("group_country", AppPrefs.groupCountry(c))
            .put("sort_mode", AppPrefs.sortMode(c))
            .put("block_ir", AppPrefs.blockIr(c))
            .put("fragment", AppPrefs.fragment(c))
            .put("bio_lock", AppPrefs.bioLock(c))
            .put("app_pass", AppPrefs.appPass(c))
            .put("sub_url", AppPrefs.subUrl(c))
            .put("sub_auto", AppPrefs.subAuto(c))
            .put("split_mode", AppPrefs.splitMode(c))
            .put("split_apps", AppPrefs.splitApps(c).joinToString(","))
            .put("selected_key", AppPrefs.selectedKey(c) ?: "")
            .put("profile_mode", AppPrefs.profileMode(c))
            .put("disconnect_after_min", AppPrefs.disconnectAfterMin(c))
            .put("auto_connect_at", AppPrefs.autoConnectAt(c))
            .put("admin_user", AppPrefs.adminUser(c))
            .put("admin_pass", AppPrefs.adminPass(c))
            .put("admin_server_key", AppPrefs.adminServerKey(c))
            .put("admin_server_pass", AppPrefs.adminServerPass(c))
            .put("favorites", JSONArray(AppPrefs.favorites(c)))
            .put("guardian_cats", JSONArray(AppPrefs.guardian(c)))

        val locals = JSONArray()
        AppPrefs.localConfigs(c).forEach { l ->
            locals.put(
                JSONObject()
                    .put("id", l.id).put("name", l.name).put("country", l.country)
                    .put("link", l.link).put("premium", l.premium).put("enabled", l.enabled),
            )
        }
        val subs = JSONArray()
        AppPrefs.subConfigs(c).forEach { l ->
            subs.put(
                JSONObject()
                    .put("id", l.id).put("name", l.name).put("country", l.country)
                    .put("link", l.link).put("premium", l.premium).put("enabled", l.enabled),
            )
        }

        val root = JSONObject()
            .put("app", APP_TAG)
            .put("v", 1)
            .put("prefs", prefs)
            .put("local_configs", locals)
            .put("sub_configs", subs)

        context.contentResolver.openOutputStream(uri, "wt")?.use { os ->
            os.write(root.toString(2).toByteArray(Charsets.UTF_8))
            os.flush()
        } ?: return false
        true
    }.getOrDefault(false)

    fun restore(context: Context, uri: Uri): Boolean = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: return false
        val root = JSONObject(text)
        if (root.optString("app") != APP_TAG) return false
        val p = root.getJSONObject("prefs")
        val c = context

        fun setOf(arr: JSONArray): Set<String> = buildSet { for (i in 0 until arr.length()) add(arr.optString(i)) }
        fun configs(arr: JSONArray): List<AppPrefs.LocalConfig> =
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AppPrefs.LocalConfig(
                    id = o.optString("id"), name = o.optString("name"),
                    country = o.optString("country"), link = o.optString("link"),
                    premium = o.optBoolean("premium", false), enabled = o.optBoolean("enabled", true),
                )
            }

        AppPrefs.save(c, p.optString("server_url"), p.optString("client_token"))
        AppPrefs.setLang(c, p.optString("lang", "en"))
        AppPrefs.setTheme(c, p.optString("theme", "MIDNIGHT"))
        AppPrefs.setPingLive(c, p.optBoolean("ping_live", true))
        AppPrefs.setBlockQuic(c, p.optBoolean("block_quic", true))
        AppPrefs.setKillSwitch(c, p.optBoolean("kill_switch", true))
        AppPrefs.setAutoConnect(c, p.optBoolean("auto_connect", false))
        AppPrefs.setFailover(c, p.optBoolean("failover", true))
        AppPrefs.setAutoReconnect(c, p.optBoolean("auto_reconnect", true))
        AppPrefs.setStealth(c, p.optString("stealth", "normal"))
        AppPrefs.setDnsMode(c, p.optString("dns_mode", "auto"))
        AppPrefs.setDnsCustom(c, p.optString("dns_custom", ""))
        AppPrefs.setMux(c, p.optBoolean("mux", false))
        AppPrefs.setProxyMode(c, p.optBoolean("proxy_mode", false))
        AppPrefs.setTetherOn(c, p.optBoolean("tether_on", false))
        AppPrefs.setSocksPort(c, p.optInt("socks_port", 10809))
        AppPrefs.setGroupCountry(c, p.optBoolean("group_country", false))
        AppPrefs.setSortMode(c, p.optString("sort_mode", "ping"))
        AppPrefs.setBlockIr(c, p.optBoolean("block_ir", false))
        AppPrefs.setFragment(c, p.optBoolean("fragment", false))
        AppPrefs.setBioLock(c, p.optBoolean("bio_lock", false))
        AppPrefs.setAppPass(c, p.optString("app_pass", ""))
        AppPrefs.setSubUrl(c, p.optString("sub_url", ""))
        AppPrefs.setSubAuto(c, p.optBoolean("sub_auto", true))
        AppPrefs.setSplitMode(c, p.optString("split_mode", "exclude"))
        AppPrefs.setSplitApps(c, p.optString("split_apps", "").split(",").filter { it.isNotBlank() })
        AppPrefs.setSelectedKey(c, p.optString("selected_key", "").ifBlank { null })
        AppPrefs.setProfileMode(c, p.optString("profile_mode", "normal"))
        AppPrefs.setDisconnectAfterMin(c, p.optInt("disconnect_after_min", 0))
        AppPrefs.setAutoConnectAt(c, p.optString("auto_connect_at", ""))
        AppPrefs.setFavorites(c, setOf(p.optJSONArray("favorites") ?: JSONArray()))
        AppPrefs.setGuardian(c, setOf(p.optJSONArray("guardian_cats") ?: JSONArray()))
        AppPrefs.setLocalConfigs(c, configs(root.optJSONArray("local_configs") ?: JSONArray()))
        AppPrefs.setSubConfigs(c, configs(root.optJSONArray("sub_configs") ?: JSONArray()))

        // اعتبارهای پنل — فقط مقدارهای واقعی نوشته می‌شوند؛ خالی یعنی به پیش‌فرض
        // (BuildConfig) برگردد، نه اینکه خالی روی کلید بنشیند
        val sp = c.getSharedPreferences("mianboor_prefs", Context.MODE_PRIVATE)
        val ae = sp.edit()
        val au = p.optString("admin_user", "")
        val ap = p.optString("admin_pass", "")
        val ak = p.optString("admin_server_key", "")
        val apw = p.optString("admin_server_pass", "")
        if (au.isNotBlank() || ap.isNotBlank()) {
            ae.putString("admin_user", au).putString("admin_pass", ap)
        }
        if (ak.isNotBlank()) ae.putString("admin_server_key", ak) else ae.remove("admin_server_key")
        if (apw.isNotBlank()) ae.putString("admin_server_pass", apw) else ae.remove("admin_server_pass")
        ae.apply()

        // آلارم تایمر با مقدار تازه تنظیم شود
        VpnTimer.rearm(c)
        true
    }.getOrDefault(false)
}
