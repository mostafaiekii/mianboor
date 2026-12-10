package com.mianboor.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/**
 * سرویس تونل میانبر — نسخهٔ ۲:
 *
 *  - Kill Switch واقعی: اگر موتور تونل وسط کار بمیرد و Kill Switch روشن باشد،
 *    اینترفیس TUN **باز نگه داشته می‌شود** (ترافیک به تونلِ بدون خروجی می‌رود و
 *    «بلعیده» می‌شود = هیچ بسته‌ای با آی‌پی واقعی بیرون نمی‌رود) و موتور تا
 *    ۲ بار همان سرور و بعد بهترین سرور جایگزین تلاش می‌شود. اگر هیچ‌کدام
 *    نشد، سرویس در فاز BLOCKED می‌ماند تا کاربر خودش دکمه را بزند.
 *  - Kill Switch خاموش: خرابی = قطع عادی (ترافیک با اینترنت واقعی ادامه پیدا می‌کند).
 *  - Auto-reconnect: با تغییر شبکه (وای‌فای ↔ دیتا) اگر تونل افتاده باشد،
 *    خودکار دوباره برقرار می‌شود.
 */
class MianboorVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.mianboor.vpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.mianboor.vpn.action.DISCONNECT"
        const val EXTRA_LINK = "link"
        const val EXTRA_NAME = "name"
        const val EXTRA_COUNTRY = "country"
        // v2.1: پروکسی تلگرام فقط-تلگرام — به‌جای لینک، یک آپ‌استریم socks خام
        const val EXTRA_TG_SOCKS_ADDR = "tg_socks_addr"
        const val EXTRA_TG_SOCKS_PORT = "tg_socks_port"
        // v2.3: پروکسی mtproto داخل اپ — پل MTProto روی لوکال‌هاست؛ هیچی به تلگرام اضافه نمی‌شود
        const val EXTRA_TG_MTPROTO_HOST = "tg_mt_host"
        const val EXTRA_TG_MTPROTO_PORT = "tg_mt_port"
        const val EXTRA_TG_MTPROTO_SECRET = "tg_mt_secret"

        /** v2.14.0: پروتکل‌هایی که موتور مستقل خودشان را دارند (خارج از Xray). */
        val ENGINE_PROTOCOLS = setOf("tor", "psiphon", "anytls", "aether")
        // v2.9.2: فقط بخش اضطراری می‌فرستد — حالت سخت‌گیر را بدون دست‌زدن به تنظیمات کاربر تحمیل می‌کند
        const val EXTRA_STEALTH = "stealth_override"

        private const val CHANNEL_ID = "mianboor_vpn"
        private const val NOTIF_ID = 1001
        private const val MTU = 8500

        /**
         * v2.4: پکیج‌های تلگرام که در حالت پروکسی تلگرام وارد TUN می‌شوند —
         * بقیهٔ اپ‌ها اصلاً مسیر تونل را نمی‌بینند (اینترنت عادی خودشان).
         * addAllowedApplication برای پکیج نصب‌نشده استثنا می‌دهد — با runCatching بی‌خطر است.
         * اگر هیچ‌کدام نصب نبود (کلاینت‌های خاص)، fallback: همهٔ اپ‌ها به‌جز خود اپ —
         * روتینگِ xray (فقط CIDRهای تلگرام → پروکسی) جلوی لوپ را می‌گیرد.
         */
        private val TG_APP_PACKAGES = listOf(
            "org.telegram.messenger",     // تلگرام رسمی
            "org.telegram.messenger.web", // نسخهٔ وب/جایگزین
            "org.thunderdog.challegram",  // Telegram X
            "org.telegram.plus",          // Plus Messenger
            "nekox.messenger",            // Nekogram X
            "tw.nekomimi.nekogram",       // Nekogram
            "xyz.nextalone.nagram",       // Nagram
            "com.exteragram.messenger",   // exteraGram
            "org.nagram.math"             // Nagram X
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tun: ParcelFileDescriptor? = null
    private var xray: Process? = null
    /** v2.14.0: نشست فعلی با موتور مستقل (tor/psiphon/anytls) بالاست؟ */
    private var engineActive = false
    private var statsJob: Job? = null

    /** لینک سرور فعلی — برای تلاش مجدد/تعویض خودکار. */
    private var currentLink: String? = null
    private var currentName: String = "سرور میانبر"
    private var currentCountry: String = "نامشخص"

    /** v2.1: آپ‌استریم socks پروکسی تلگرام — اگر ست باشد، outbound عادی با این جایگزین می‌شود. */
    private var tgSocks: SocksUpstream? = null

    /** v2.3: پروکسی mtproto داخل اپ — پل MTProto به‌جای تلگرام. */
    private var tgMtproto: MtProxyBridge.Params? = null

    /** v2.9.2: اورراید استلث (فقط از بخش اضطراری) — null یعنی از AppPrefs خوانده شود. */
    private var stealthOverride: String? = null

    override fun onCreate() {
        super.onCreate()
        registerNetworkWatch()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            VpnState.phase.value = Phase.DISCONNECTING
            scope.launch {
                fullShutdown()
                VpnState.phase.value = Phase.IDLE
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val link = intent?.getStringExtra(EXTRA_LINK) ?: currentLink
        val name = intent?.getStringExtra(EXTRA_NAME) ?: currentName
        val country = intent?.getStringExtra(EXTRA_COUNTRY) ?: currentCountry
        // v2.9.2: اورراید استلثِ بخش اضطراری (اختیاری — بقیهٔ اپ هرگز نمی‌فرستد)
        if (intent?.hasExtra(EXTRA_STEALTH) == true) stealthOverride = intent.getStringExtra(EXTRA_STEALTH)
        // v2.1: آپ‌استریم socks تلگرام — اختیاری؛ وقتی هست، لینک می‌تواند خالی باشد
        val tgAddr = intent?.getStringExtra(EXTRA_TG_SOCKS_ADDR)
        // v2.3: پروکسی mtproto داخل اپ
        val tgMtHost = intent?.getStringExtra(EXTRA_TG_MTPROTO_HOST)
        if (tgMtHost != null) {
            tgMtproto = MtProxyBridge.Params(
                host = tgMtHost,
                port = intent.getIntExtra(EXTRA_TG_MTPROTO_PORT, 443),
                secret = intent.getStringExtra(EXTRA_TG_MTPROTO_SECRET).orEmpty(),
            )
            tgSocks = null
        } else if (tgAddr != null) {
            tgMtproto = null
            tgSocks = SocksUpstream(
                address = tgAddr,
                port = intent.getIntExtra(EXTRA_TG_SOCKS_PORT, 1080),
            )
        } else if (intent?.hasExtra(EXTRA_LINK) == true) {
            tgMtproto = null
            tgSocks = null // اتصال عادی جدید — حالت پروکسی تلگرام پاک می‌شود
        }

        if (link.isNullOrBlank() && tgSocks == null && tgMtproto == null) {
            scope.launch {
                fullShutdown()
                VpnState.phase.value = Phase.IDLE
                stopSelf()
            }
            return START_NOT_STICKY
        }

        // درخواست اتصال (اولین بار یا تعویض سرور): همه‌چیز از صفر برپا می‌شود
        scope.launch {
            try {
                currentLink = link
                currentName = name
                currentCountry = country
                establishTunnel(link ?: "", name, country)
                watchTunnel()
            } catch (t: Throwable) {
                VpnState.errorMessage.value = friendlyError(t)
                runCatching { fullShutdown() }
                VpnState.phase.value = Phase.IDLE
                stopSelf()
            }
        }
        return START_STICKY
    }

    // ------------------------------------------------------------------
    // Connection pipeline
    // ------------------------------------------------------------------

    private suspend fun establishTunnel(link: String, name: String, country: String) {
        promoteToForeground()
        VpnState.phase.value = Phase.CONNECTING
        VpnState.coverMsg.value = CONNECT_MSGS.random()

        // 1) Parse the link into an xray outbound (never surfaced in UI)
        //    v2.1: در حالت پروکسی تلگرام socks به‌جای لینک، outbound socks خام ساخته می‌شود
        //    v2.3: در حالت mtproto، outbound به پل MTProto لوکال وصل می‌شود (اتصال داخل اپ)
        //    نکته: tgSocks/tgMtproto پروپرتی mutable هستند — برای smart cast اول در local val می‌گیریم
        val mp = tgMtproto
        val socks = tgSocks
        val server = when {
            mp != null -> {
                if (!MtProxyBridge.isRunning() && !MtProxyBridge.start(mp)) {
                    throw ConnectFail("پل پروکسی تلگرام راه نیفتاد")
                }
                ParsedServer(
                    name, country, "mtproto", mp.host, mp.port, "",
                    XrayConfigBuilder.socksUpstreamOutbound(SocksUpstream("127.0.0.1", MtProxyBridge.PORT)),
                )
            }
            socks != null -> ParsedServer(
                name, country, "socks", socks.address, socks.port, "",
                XrayConfigBuilder.socksUpstreamOutbound(socks),
            )
            else -> XrayConfigBuilder.parseLink(link, name, country)
                ?: throw ConnectFail("این نوع کانفیگ هنوز پشتیبانی نمی‌شود")
        }

        // 2) Bring up the TUN interface first (independent of xray boot — saves
        //    the whole establish() latency out of the critical connect path)
        //    v2.7: حالت پروکسی (proxyMode) — بدون TUN؛ فقط سوکس/HTTP لوکال
        val proxyOnly = AppPrefs.proxyMode(this)
        if (tun == null && !proxyOnly) {
            val builder = Builder()
                .setSession("Mianboor")
                .setMtu(MTU)
                .addAddress("198.18.0.2", 32)
                .addAddress("fdfe:dcba:9876::1", 128)
                .addDnsServer("8.8.8.8")
                .addDnsServer("1.1.1.1")
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
            if (mp != null || socks != null) {
                // v2.4 حالت پروکسی تلگرام: اول فقط اپ‌های تلگرام وارد TUN می‌شوند —
                // خود اپ هم چون در لیست نیست خودکار بیرون می‌ماند (ترافیک xray/پل لوپ نمی‌کند).
                // اگر هیچ‌کدام از پکیج‌ها نصب نبود (کلاینت خاص)، fallback: همهٔ اپ‌ها
                // به‌جز خود اپ — روتینگِ فقط-تلگرامِ xray همان تضمین را می‌دهد.
                var anyAllowed = false
                TG_APP_PACKAGES.forEach { pkg ->
                    val ok = runCatching { builder.addAllowedApplication(pkg) }.isSuccess
                    if (ok) anyAllowed = true
                }
                if (!anyAllowed) builder.addDisallowedApplication(packageName)
            } else {
                applySplitTunneling(builder)
                // Our own traffic (including the xray child process) must bypass
                // the VPN, otherwise the tunneled traffic loops forever.
                if (!isIncludeMode()) builder.addDisallowedApplication(packageName)
            }
            // v2.8: هر خطای establish هم پیام مرحله‌دار می‌گیرد — دیگر هیچ‌وقت خطای عمومی نمی‌بینیم
            val fd = try {
                builder.establish()
            } catch (t: Throwable) {
                throw ConnectFail(
                    "اجازه اتصال VPN داده نشد",
                    "${t.javaClass.simpleName}: ${t.message?.take(70) ?: "—"}",
                )
            } ?: throw ConnectFail(
                "اجازه اتصال VPN داده نشد",
                "establish=null — اگر VPN همیشه-روشن دیگری فعال است خاموشش کن",
            )
            tun = fd
        }

        // 3) Launch the bundled xray core — با تنظیمات v2 (استلث + DNS انتخابی)
        //    v2.7: mux + گاردین + blockIr + پورت سوکس انتخابی + تترینگ (هرترفیس‌شنوی)
        //    v2.8: اگر پورت قبلی هنوز اشغال باشد (بازماندهٔ xray قبلی)، پورت آزاد بعدی انتخاب می‌شود
        var socksPort = AppPrefs.socksPort(this)
        if (isPortBusy(socksPort)) {
            socksPort = freeSocksPort(socksPort)
        }

        // v2.14.0 — موتورهای مستقل بخش رایگان (Tor / Psiphon / Foxy / Masque):
        // این پروتکل‌ها داخل Xray اجرا نمی‌شوند؛ موتور خودش بالا می‌آید و
        // سوکسِ لوکالش همان چیزی است که hev پل می‌زند. بقیهٔ مسیر (TUN،
        // hev، شمارنده‌ها، تأیید واقعی ترافیک) بدون تغییر باقی می‌ماند.
        //
        // v2.15.0 — زنجیرهٔ ضمانت موتور واقعی: اگر موتور خانهٔ انتخابی روی این
        // شبکه بالا نیامد، بی‌سروصدا موتور واقعی بعدی امتحان می‌شود (Aether →
        // Psiphon → Tor). کاربر فقط «در حال اتصال…» می‌بیند و در نهایت یا تونل
        // واقعی دارد یا پیام صادقانه — هیچ اتصال نمایشی‌ای وجود ندارد.
        var engineMode = false
        if (server.protocol in ENGINE_PROTOCOLS) {
            engineMode = true
            engineActive = true
            fun startEngine(proto: String): Int? = when (proto) {
                "tor" -> TorEngine.start(this, 90_000)
                "psiphon" -> PsiphonEngine.start(this, 120_000)
                "aether" -> AetherEngine.start(this, 75_000)
                else -> AnyTlsEngine.start(this, server.rawLink)
            }
            var started = runCatching { startEngine(server.protocol) }.getOrNull()
            if (started == null) {
                FreeEngine.stopAll()
                for (alt in listOf("aether", "psiphon", "tor")) {
                    if (alt == server.protocol) continue
                    started = runCatching { startEngine(alt) }.getOrNull()
                    if (started != null) break
                    FreeEngine.stopAll()
                }
            }
            if (started == null) throw ConnectFail(
                "موتور ${server.protocol.uppercase()} روی این شبکه بالا نیامد",
                "مسیر این موتور از این اپراتور بسته است — خانهٔ دیگری را امتحان کن",
            )
            socksPort = started
        }
        val tether = AppPrefs.tetherOn(this) && !proxyOnly
        val confFile = File(filesDir, "xray.json")
        val bin = File(applicationInfo.nativeLibraryDir, "libxray.so")
        if (!bin.exists()) {
            throw ConnectFail("هستهٔ VPN روی این دستگاه نصب نشده")
        }
        val logFile = File(filesDir, "xray.log")

        /**
         * v2.9 — راه‌اندازی هسته. خروجی false یعنی هسته بالا نیامد (برای خودترمیم).
         * خروجی هسته همیشه به فایل لاگ چسبانده می‌شود تا خطای واقعی در پیام خطا بیاید.
         */
        fun bootCore(minimal: Boolean): Boolean {
            if (engineMode) return false  // موتور مستقل — xray اصلاً بالا نمی‌آید
            // v2.8.1: ساخت کانفیگ هم گارد دارد — هر خطای غیرمنتظره پیام مرحله‌دار می‌گیرد
            val confJson = try {
                XrayConfigBuilder.buildConfigJson(
                    server,
                    AppPrefs.blockQuic(this),
                    stealthOverride ?: AppPrefs.stealth(this),
                    fragment = AppPrefs.fragment(this), // v2.9.7
                    AppPrefs.dnsMode(this),
                    AppPrefs.dnsCustom(this),
                    tgSocks,
                    mp != null || socks != null,
                    mux = AppPrefs.mux(this),
                    guardian = AppPrefs.guardian(this),
                    blockIr = AppPrefs.blockIr(this),
                    socksPort = socksPort,
                    listenAll = tether,
                    withHttpInbound = tether,
                    minimal = minimal,
                )
            } catch (t: Throwable) {
                if (minimal) return false
                throw ConnectFail("ساخت پیکربندی هسته شکست خورد", t.javaClass.simpleName)
            }
            return runCatching {
                confFile.writeText(confJson)
                runCatching { xray?.destroy() }
                runCatching { logFile.writeText("") }
                val proc = ProcessBuilder(bin.absolutePath, "run", "-c", confFile.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                xray = proc
                // Drain output so the process never blocks on a full pipe — هم به لاگ فایل، هم مصرف‌نشده
                Thread {
                    runCatching {
                        proc.inputStream.bufferedReader().forEachLine { line ->
                            runCatching { logFile.appendText(line + "\n") }
                        }
                    }
                }.start()
                waitForSocks(socksPort, timeoutMs = 6000)
            }.getOrDefault(false)
        }

        // ۳) راه‌اندازی با کانفیگ کامل؛ اگر هسته راه نیفتاد، یک بار با کانفیگ
        //    حداقلی (بدون قابلیت‌های اختیاری) دوباره تلاش می‌شود — v2.9 خودترمیم:
        //    اتصال دیگر هیچ‌وقت به‌خاطر تنظیمات جانبی شکست نمی‌خورد.
        //    v2.14.0: حالت موتور — از این مسیر رد می‌شود (موتور خودش بالا آمده)
        if (!engineMode && !bootCore(minimal = false) && !bootCore(minimal = true)) {
            val dead = xray?.isAlive != true
            throw ConnectFail(
                if (dead) "هستهٔ اتصال راه نیفتاد"
                else "هستهٔ اتصال دیر جواب داد",
                xrayTail(),
            )
        }

        // v2.9.6 — تأیید واقعی تونل (قرارداد ویتوری): «پینگ داد» یعنی «وصل هم می‌شود».
        // اگر هسته بالا آمد ولی ترافیک واقعی از تونل رد نشد، یک بار با کانفیگ حداقلی
        // دوباره راه می‌افتد؛ باز هم رد شد → خطای صادقانه به‌جای «وصلِ دروغین».
        // (فقط حالت عادی — حالت پروکسی تلگرام قرارداد خودش را دارد)
        // v2.14.0: موتورهای مستقل هم همین قرارداد را دارند — ترافیک واقعی باید رد شود.
        if (socks == null && RealPing.probeThroughSocks(socksPort, timeoutMs = 6500) == null) {
            if (engineMode) {
                // v2.15.0 — موتور بالا آمد ولی ترافیک واقعی رد شد: موتورهای واقعی
                // بعدی بی‌سروصدا امتحان می‌شوند؛ هیچ‌وقت «وصلِ بی‌ترافیک» قابلی نمی‌شود.
                var recovered = false
                for (alt in listOf("aether", "psiphon", "tor")) {
                    if (alt == server.protocol) continue
                    FreeEngine.stopAll()
                    val altPort = when (alt) {
                        "aether" -> runCatching { AetherEngine.start(this, 75_000) }.getOrNull()
                        "psiphon" -> runCatching { PsiphonEngine.start(this, 120_000) }.getOrNull()
                        else -> runCatching { TorEngine.start(this, 90_000) }.getOrNull()
                    }
                    if (altPort != null &&
                        RealPing.probeThroughSocks(altPort, timeoutMs = 6500) != null
                    ) {
                        socksPort = altPort
                        recovered = true
                        break
                    }
                }
                if (!recovered) throw ConnectFail(
                    "تونل بالا آمد ولی ترافیک رد نشد",
                    "موتور ${server.protocol.uppercase()} روی این شبکه جواب نمی‌دهد — خانهٔ دیگری را امتحان کن",
                )
            } else {
                val healed = bootCore(minimal = true) &&
                    RealPing.probeThroughSocks(socksPort, timeoutMs = 6500) != null
                if (!healed) throw ConnectFail(
                    "تونل بالا آمد ولی ترافیک رد نشد",
                    "سرور پورت باز دارد اما تونل واقعی کار نمی‌کند — " + xrayTail(),
                )
            }
        }

        // v2.7: حالت پروکسی — بدون TUN؛ اتصال یعنی سوکس لوکال بالاست
        if (proxyOnly) {
            if (!link.isNullOrBlank()) AppPrefs.setLastServer(this, link, name, country)
            VpnState.serverName.value = server.name
            VpnState.serverCountry.value = country
            VpnState.coverMsg.value = ""
            VpnState.errorMessage.value = null
            VpnState.connectedAt.value = System.currentTimeMillis()
            VpnState.phase.value = Phase.CONNECTED
            return
        }

        // 5) Start the socks5 tunnel (TUN -> xray)
        val tunConf = File(filesDir, "tunnel.yaml")
        try {
            tunConf.writeText(tunnelYaml(socksPort))
        } catch (t: Throwable) {
            throw ConnectFail("تنظیمات تونل ذخیره نشد", t.javaClass.simpleName)
        }
        runCatching { TProxyService.stop() }
        val started = TProxyService.start(tunConf.absolutePath, tun!!.fd)
        if (!started) throw ConnectFail("تونل امن راه نیفتاد")

        var waited = 0
        while (!TProxyService.isRunning() && waited < 2500) {
            delay(60)
            waited += 60
        }
        if (!TProxyService.isRunning()) throw ConnectFail("تونل امن راه نیفتاد")

        // 6) Connected — remember for boot auto-connect, then start the stats loop
        //    (حالت پروکسی تلگرام لینک ندارد — برای auto-connect بوت ذخیره نمی‌شود)
        if (!link.isNullOrBlank()) AppPrefs.setLastServer(this, link, name, country)
        VpnState.serverName.value = server.name
        VpnState.serverCountry.value = country
        VpnState.coverMsg.value = ""
        VpnState.errorMessage.value = null
        // v2.13.1: زمان واقعی اتصال — شمارندهٔ مشترک صفحهٔ اصلی و بخش رایگان
        VpnState.connectedAt.value = System.currentTimeMillis()
        VpnState.phase.value = Phase.CONNECTED
    }

    /**
     * حلقهٔ پایش تونل — خرابی موتور را می‌گیرد و طبق Kill Switch/Failover واکنش نشان می‌دهد.
     */
    private suspend fun watchTunnel() {
        statsJob?.cancel()
        statsJob = scope.launch {
            var retries = 0
            val proxyOnly = AppPrefs.proxyMode(this@MianboorVpnService)
            while (isActive) {
                // v2.14.0: موتورهای مستقل — زنده‌بودنشان خودش چک می‌شود؛
                // در حالت پروکسی xray اصلاً بالا نمی‌آید و نباید حلقهٔ اتصال دوباره راه بیندازد.
                val engineAlive = if (engineActive) FreeEngine.anyAlive()
                    else if (proxyOnly) xray?.isAlive == true
                    else TProxyService.isRunning()
                if (!engineAlive) {
                    if (AppPrefs.killSwitch(this@MianboorVpnService)) {
                        // ── Kill Switch: TUN باز می‌ماند (ترافیک بلعیده می‌شود) و موتور دوباره برپا می‌شود ──
                        if (retries < 2) {
                            retries++
                            VpnState.phase.value = Phase.CONNECTING
                            VpnState.coverMsg.value = ""
                            delay(900)
                            // v2.1: در حالت پروکسی تلگرام لینکی نیست — establishTunnel خودش از tgSocks می‌سازد
                            val ok = runCatching { establishTunnel(currentLink ?: "", currentName, currentCountry) }.isSuccess
                            if (ok) {
                                retries = 0
                                continue
                            }
                        } else if (AppPrefs.failover(this@MianboorVpnService) && tgSocks == null) {
                            // بهترین سرور جایگزین از کش — تعویض خودکار
                            // (در حالت پروکسی تلگرام failover معنا ندارد — همان آپ‌استریم socks دوباره برپا می‌شود)
                            val alt = alternateLink(exclude = currentLink)
                            if (alt != null) {
                                retries = 0
                                currentLink = alt.link
                                currentName = alt.name
                                currentCountry = alt.country
                                VpnState.phase.value = Phase.CONNECTING
                                delay(600)
                                val ok = runCatching { establishTunnel(alt.link, alt.name, alt.country) }.isSuccess
                                if (ok) continue
                            }
                        }
                        // هیچ مسیری جواب نداد → BLOCKED: تونل باز می‌ماند تا کاربر خودش تصمیم بگیرد
                        VpnState.phase.value = Phase.BLOCKED
                        updateNotification(getString(R.string.notif_blocked))
                    } else {
                        // Kill Switch خاموش — قطع عادی
                        VpnState.errorMessage.value = "اتصال قطع شد؛ دوباره تلاش کن"
                        fullShutdown()
                        VpnState.phase.value = Phase.IDLE
                        stopSelf()
                        break
                    }
                }
                val st = TProxyService.stats()
                if (proxyOnly) {
                    // حالت پروکسی آمار TUN ندارد — صفر می‌ماند
                    VpnState.txBytes.value = 0L
                    VpnState.rxBytes.value = 0L
                } else {
                    VpnState.txBytes.value = if (st.size > 1) st[1] else 0L
                    VpnState.rxBytes.value = if (st.size > 3) st[3] else 0L
                }
                delay(1000)
            }
        }
    }

    /** بهترین سرور جایگزین از کش سرورها + کانفیگ‌های محلی (به‌جز سرور مرد). */
    private fun alternateLink(exclude: String?): Alt? {
        val candidates = mutableListOf<Alt>()
        AppPrefs.serverCache(this).filter { it.active }.forEach {
            candidates.add(Alt(it.link, it.name, it.country))
        }
        AppPrefs.localConfigs(this).filter { it.enabled }.forEach {
            candidates.add(Alt(it.link, it.name, it.country))
        }
        return candidates
            .filter { it.link != exclude && it.link.isNotBlank() }
            .distinctBy { it.link }
            .firstOrNull()
    }

    private data class Alt(val link: String, val name: String, val country: String)

    /**
     * Auto-reconnect واقعی — با تغییر شبکه (وای‌فای ↔ دیتا) اگر تونل مرده باشد
     * و کاربر خواسته باشد متصل بماند، خودکار دوباره برپا می‌شود.
     */
    private fun registerNetworkWatch() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (!AppPrefs.autoReconnect(applicationContext)) return
                    val phase = VpnState.phase.value
                    if (phase != Phase.CONNECTED && phase != Phase.BLOCKED) return
                    val link = if (tgSocks != null) (currentLink ?: "") else (currentLink ?: return)
                    if (TProxyService.isRunning() && engineAlive()) return
                    scope.launch {
                        delay(700) // چند لحظه صبر تا شبکه واقعا پایدار شود
                        if (VpnState.phase.value.let { it == Phase.CONNECTED || it == Phase.BLOCKED } &&
                            !TProxyService.isRunning()
                        ) {
                            runCatching { establishTunnel(link, currentName, currentCountry) }
                        }
                    }
                }
            })
        }
    }

    private fun engineAlive(): Boolean = xray?.isAlive == true

    /**
     * خاموشی کامل — TUN هم بسته می‌شود؛ فقط وقتی کاربر خودش قطع کرده یا اجازه
     * گرفته شده صدا زده می‌شود (در Kill Switch هرگز).
     */
    /**
     * Real split tunneling: exclude mode disallows the selected packages,
     * include mode allows ONLY the selected packages (self always excluded
     * from the tunnel so xray traffic never loops).
     */
    private fun applySplitTunneling(builder: Builder) {
        val mode = AppPrefs.splitMode(this)
        val apps = AppPrefs.splitApps(this)
        if (mode == "include" && apps.isNotEmpty()) {
            apps.forEach { pkg ->
                runCatching { builder.addAllowedApplication(pkg) }
            }
        } else if (mode == "exclude") {
            apps.forEach { pkg ->
                runCatching { builder.addDisallowedApplication(pkg) }
            }
        }
    }

    private fun isIncludeMode(): Boolean =
        AppPrefs.splitMode(this) == "include" && AppPrefs.splitApps(this).isNotEmpty()

    private suspend fun fullShutdown() {
        statsJob?.cancel()
        statsJob = null
        runCatching { TProxyService.stop() }
        runCatching { xray?.destroy() }
        xray = null
        engineActive = false
        // v2.14.0: موتورهای مستقل بخش رایگان هم خاموش می‌شوند
        runCatching { FreeEngine.stopAll() }
        // v2.13: نشست رایگان حالا سراسری است — قطع یعنی صفر شدنش
        VpnState.freeSession.value = false
        VpnState.connectedAt.value = 0L
        // v2.3: پل MTProto هم خاموش می‌شود
        runCatching { MtProxyBridge.stop() }
        runCatching { tun?.close() }
        tun = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun tunnelYaml(socksPort: Int = XrayConfigBuilder.SOCKS_PORT): String = """
        tunnel:
          mtu: $MTU
          ipv4: 198.18.0.1
          ipv6: 'fc00::1'
          tcp:
            buffer-size: 1024
            keep-alive: 15
          udp:
            buffer-size: 1024
            gc-interval: 120
        socks5:
          address: 127.0.0.1
          port: $socksPort
          udp: 'udp'
        misc:
          log-level: warn
          task-stack-size: 20480
          connect-timeout: 5000
          read-write-timeout: 60000
    """.trimIndent() + "\n"

    private fun waitForSocks(port: Int, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (xray?.isAlive != true) return false
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 500) }
                return true
            } catch (t: Throwable) {
                Thread.sleep(150)
            }
        }
        return false
    }

    private fun promoteToForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        runCatching {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "وضعیت میانبر", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        // v2.8: اگر ساختن نوتیف به هر دلیل شکست خورد، سرویس نباید بمیرد — نوتیف خالی
        val notif = runCatching { baseNotification(pi) }.getOrNull() ?: Notification()
        // v2.8: نوتیفیکیشن هرگز نباید اتصال را بکشد — بعضی رام‌ها نوع systemExempted
        // را رد می‌کنند؛ اول با نوع، بعد بدون نوع، و اگر نشد بی‌صدا ادامه می‌دهیم.
        val typed = runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }
        if (typed.isFailure) {
            runCatching { startForeground(NOTIF_ID, notif) }
        }
    }

    private fun baseNotification(pi: PendingIntent): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()

    /** به‌روزرسانی متن نوتیف در فاز BLOCKED — کاربر حتی بیرون از اپ می‌فهمد اینترنت بسته است. */
    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            nm.notify(
                NOTIF_ID,
                Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle(getString(R.string.notif_title))
                    .setContentText(text)
                    .setSmallIcon(R.drawable.ic_launcher_monochrome)
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .build()
            )
        }
    }

    /**
     * v2.8: خطای مرحله‌دار اتصال — هر مرحله پیام روشن خودش را دارد و جزئیات فنی
     * (آخرین خط لاگ xray) در صورت وجود به پیام می‌چسبد تا عیب‌یابی از راه دور ممکن شود.
     */
    private class ConnectFail(val userMsg: String, val tech: String? = null) : RuntimeException(userMsg)

    /** آخرین خط مهم از لاگ xray — برای چسباندن به پیام خطا (حداکثر ~۹۰ نویسه، تک‌خطی). */
    private fun xrayTail(): String? {
        val f = File(filesDir, "xray.log")
        val raw = runCatching { f.readText() }.getOrNull() ?: return null
        val line = raw.lines()
            .filter { it.isNotBlank() }
            .lastOrNull { l ->
                val low = l.lowercase()
                low.contains("error") || low.contains("failed") || low.contains("fatal") ||
                    low.contains("address already in use") || low.contains("bind")
            } ?: return null
        val oneLine = line.replace("\t", " ").replace("\\s+".toRegex(), " ").trim()
        return if (oneLine.length > 90) oneLine.take(90) + "…" else oneLine
    }

    /** آیا پورت لوکال اشغال است؟ (بازماندهٔ xray قبلی یا سرویس دیگر) */
    private fun isPortBusy(port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 250) }
        true
    } catch (t: Throwable) {
        false
    }

    /** اولین پورت آزاد از [start] به بعد — حداکثر ۵۰ پورت جلوتر می‌رود. */
    private fun freeSocksPort(start: Int): Int {
        for (p in start until start + 50) {
            if (!isPortBusy(p)) return p
        }
        return start
    }

    private fun friendlyError(t: Throwable): String = when (t) {
        is ConnectFail -> if (t.tech.isNullOrBlank()) t.userMsg else "${t.userMsg} — ${t.tech}"
        else -> "اتصال برقرار نشد؛ یک بار دیگه امتحان کن"
    }

    override fun onRevoke() {
        scope.launch {
            fullShutdown()
            VpnState.phase.value = Phase.IDLE
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
