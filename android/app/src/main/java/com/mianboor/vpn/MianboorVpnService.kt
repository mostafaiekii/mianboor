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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import org.json.JSONArray
import org.json.JSONObject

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

        /** v2.16.0: پروتکل‌هایی که نردبان موتور مستقل خودشان را دارند (خارج از Xray) —
         *  aether=masque، wgae=وایرگارد، gool=گول، lan=لنترن؛ همه با هستهٔ مرجع. */
        val ENGINE_PROTOCOLS = setOf("tor", "psiphon", "aether", "wgae", "gool", "lan")
        // v2.9.2: فقط بخش اضطراری می‌فرستد — حالت سخت‌گیر را بدون دست‌زدن به تنظیمات کاربر تحمیل می‌کند
        const val EXTRA_STEALTH = "stealth_override"

        /**
         * v2.32.1 — سقف زمانی (میلی‌ثانیه) که اپ برای این اتصال تعیین می‌کند.
         * ریشهٔ «۱۰ دقیقه معطلی»: نردبان داخلی سرویس ۲۷۰ ثانیه بود و قطعِ اپ
         * (ACTION_DISCONNECT) کوروتین اتصال را لغو نمی‌کرد — پله‌ها روی هم
         * سوار می‌شدند و موتورها دقیقه‌ها کار می‌کردند. حالا اپ بودجهٔ هر
         * پله را می‌فرستد و سرویس با همان سقف تمام‌قد قضاوت می‌کند.
         * 0 = بدون سقف (اتصال‌های عادی — رفتار قدیمی).
         */
        const val EXTRA_BUDGET_MS = "budget_ms"

        /**
         * v3.2 — کاندیدهای «تست موازی» (JSON array از {link,name,country,frag}).
         * فقط پلهٔ اول نردبان سریع رایگان می‌فرستد: تا ۳ کاندید برتر هم‌زمان
         * بالا می‌آیند، پروب واقعی HTTPS از دل هر تونل می‌رود و سریع‌ترینِ
         * موفق برنده است — بقیه بلافاصله بسته می‌شوند.
         */
        const val EXTRA_CANDIDATES = "candidates"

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
    /** v2.33.0: هستهٔ sing-box برای پروتکل‌های Hysteria2/TUIC/AnyTLS/… */
    private var singbox: Process? = null
    /** v2.14.0: نشست فعلی با موتور مستقل (tor/psiphon/aether) بالاست؟ */
    private var engineActive = false
    private var statsJob: Job? = null

    /**
     * v2.32.1 — کوروتین اتصال جاری. قطع (ACTION_DISCONNECT) یا اتصال جدید
     * این را لغو می‌کند تا establishTunnel قبلی واقعاً تمام شود — قبلاً
     * هیچ‌وقت لغو نمی‌شد و پله‌های نردبان روی هم سوار می‌شدند (همان
     * «۱۰ دقیقه معطلی» و نوتیفی که مدام می‌آمد و می‌رفت).
     */
    private var connectJob: Job? = null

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

    /** v3.2: کاندیدهای تست موازی پلهٔ اول نردبان — بعد از اولین مصرف پاک می‌شود. */
    private var raceCandidates: String? = null

    override fun onCreate() {
        super.onCreate()
        registerNetworkWatch()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            VpnState.phase.value = Phase.DISCONNECTING
            // v2.32.1 — قطع واقعی: کوروتین اتصال لغو می‌شود (قبلاً ادامه
            // می‌داد و با پلهٔ بعدی نردبان تداخل می‌ساخت)
            connectJob?.cancel()
            connectJob = null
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
        // v2.32.1 — اتصال عادیِ جدید، اورراید پلهٔ قبلی نردبان را پاک می‌کند؛
        // وگرنه strictِ پلهٔ fragment-دار روی پلهٔ بعدی می‌ماند و هندشیک می‌شکند.
        if (intent?.hasExtra(EXTRA_STEALTH) == true) {
            stealthOverride = intent.getStringExtra(EXTRA_STEALTH)
        } else if (intent?.hasExtra(EXTRA_LINK) == true) {
            stealthOverride = null
        }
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

        // v3.2 — کاندیدهای موازی فقط با خود intent می‌آیند؛ اتصال عادی جدید
        // (بدون این extra) هر لیست قدیمی را پاک می‌کند تا مسیرهای ترمیم
        // (Kill Switch / تعویض خودکار) همیشه تک‌لینک و قابل پیش‌بینی باشند.
        raceCandidates = when {
            intent?.hasExtra(EXTRA_CANDIDATES) == true -> intent.getStringExtra(EXTRA_CANDIDATES)
            intent?.hasExtra(EXTRA_LINK) == true -> null
            else -> raceCandidates
        }

        // درخواست اتصال (اولین بار یا تعویض سرور): همه‌چیز از صفر برپا می‌شود
        // v2.32.1 — اتصال جدید، تلاش قبلیِ هنوز‌درگیر را لغو می‌کند؛ سرویس
        // بین پله‌های نردبان خاموش/روشن نمی‌شود (نوتیف دیگر چشمک نمی‌زند).
        val budgetMs = intent?.getLongExtra(EXTRA_BUDGET_MS, 0L) ?: 0L
        connectJob?.cancel()
        connectJob = scope.launch {
            val self = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
            try {
                currentLink = link
                currentName = name
                currentCountry = country
                establishTunnel(link ?: "", name, country, budgetMs)
                watchTunnel()
            } catch (t: Throwable) {
                // v2.32.1 — اگر این تلاش با اتصال جدید جایگزین شده، هیچ پاکسازی‌ای
                // نکن (TUN/هستهٔ تازه را می‌کُشد) — فقط بی‌صدا خارج شو.
                if (connectJob === self) {
                    // v2.16.0: لغو کاربر خطا نیست — بدون پیام قطع می‌شود
                    if (t !is java.util.concurrent.CancellationException) {
                        VpnState.errorMessage.value = friendlyError(t)
                    }
                    runCatching { fullShutdown() }
                    VpnState.phase.value = Phase.IDLE
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    // ------------------------------------------------------------------
    // Connection pipeline
    // ------------------------------------------------------------------

    /**
     * v2.16.0 — نردبان واقعی حمل‌ها (بازسازی بر اساس معماری مرجع).
     *
     * هر خانوادهٔ پروتکل، نردبان اختصاصی از «پله‌ها» می‌گیرد:
     *   aether (MASQUE) → H3+firewall → H3+aggressive → H2+fragment
     *   lan    (لنترن)  → H2+fragment → H2+gfw → H3+gfw  (مسیر ضد-DPI؛ UDP لازم ندارد)
     *   wgae  (وایرگارد)→ wg → gool → H3 (اسکن واقعی اندپوینت‌ها داخل هسته)
     *   gool  (WoW)     → gool → wg → H3
     *   tor             → تورِ هسته (arti + پل‌های داخلی) → sidecar Meek → Snowflake → obfs4
     *   psiphon         → هستهٔ سایفون → H3+fragment (پشتیبان)
     *
     * قواعد نردبان (همان پنج اصل مرجع):
     *  ۱) «هندشیک ≠ وصل» — پله فقط وقتی برنده است که درخواست واقعی HTTPS از
     *     دل سوکسش جواب بگیرد (RealPing.waitRealTraffic تا ددلاین پله).
     *  ۲) پلهٔ مرد بی‌سروصدا demote می‌شود و پلهٔ بعدی شروع می‌شود؛ هیچ حالت
     *     نمایشی‌ای وجود ندارد.
     *  ۳) آخرین پله‌ای که واقعاً ترافیک رد کرد به‌خاطر سپرده می‌شود
     *     (AppPrefs.freeLastWinner) و دفعهٔ بعد اول امتحان می‌شود.
     *  ۴) سقف کل نردبان ۲۷۰ ثانیه — بعد از آن یا تونل واقعی هست یا پیام
     *     صادقانه؛ هیچ‌وقت بی‌پایان نمی‌چرخد.
     *  ۵) هیچ کانفیگ جانبی کاری را نمی‌شکند: هر start در runCatching است.
     */
    private suspend fun runEngineLadder(protocol: String, rawLink: String, budgetMs: Long = 0L): Int? {
        // هر نردبان تازه از صفر شروع می‌شود — موتورِ نشست قبلی (هر چه بود) خاموش
        FreeEngine.stopAll()
        data class Rung(val key: String, val budgetMs: Long, val start: suspend (Long) -> Int?)

        fun aether(mode: AetherEngine.Mode): Rung = Rung(
            "ae-${mode.key}", mode.budgetMs,
            { budget -> runCatching { AetherEngine.start(this, mode, budget) }.getOrNull() },
        )
        fun torSidecar(rung: TorEngine.Rung, budget: Long): Rung = Rung(
            "tor-${rung.mode}", budget,
            { b -> runCatching { TorEngine.startRung(this, rung, b) }.getOrNull() },
        )
        val psiphonRung = Rung(
            "psiphon", 120_000,
            { budget -> runCatching { PsiphonEngine.start(this, budget) }.getOrNull() },
        )

        val family: List<Rung> = when (protocol) {
            "aether" -> listOf(aether(AetherEngine.Mode.MASQUE_H3_FIREWALL), aether(AetherEngine.Mode.MASQUE_H3_AGGRESSIVE), aether(AetherEngine.Mode.MASQUE_H2_FIREWALL))
            "lan" -> listOf(aether(AetherEngine.Mode.MASQUE_H2_FIREWALL), aether(AetherEngine.Mode.MASQUE_H2_GFW), aether(AetherEngine.Mode.MASQUE_H3_GFW))
            // v3.1 — وایرگارد واقعاً وصل نمی‌شد: نردبان قبلی کاملاً UDP بود
            // (WG → GOOL که وایرگارد داخل وایرگارد است → MASQUE روی H3/QUIC)،
            // و روی شبکه‌هایی که UDP بین‌المللی را می‌خفنند هر سه پله بی‌سروصدا
            // می‌مردند و بودجه پیش از رسیدن به پلهٔ TCP سر می‌کشید. حالا
            // MASQUE روی H2+فرگمنت (TCP خالص) پلهٔ دوم است — UDP مرده باشد
            // همین پله اتصال را نجات می‌دهد.
            "wgae" -> listOf(aether(AetherEngine.Mode.WG), aether(AetherEngine.Mode.MASQUE_H2_FIREWALL), aether(AetherEngine.Mode.GOOL))
            "gool" -> listOf(aether(AetherEngine.Mode.GOOL), aether(AetherEngine.Mode.WG), aether(AetherEngine.Mode.MASQUE_H3_FIREWALL))
            "tor" -> listOf(
                aether(AetherEngine.Mode.TOR),
                torSidecar(TorEngine.Rung.MEEK, 100_000),
                torSidecar(TorEngine.Rung.SNOWFLAKE, 110_000),
                torSidecar(TorEngine.Rung.OBFS4, 100_000),
            )
            "psiphon" -> listOf(psiphonRung, aether(AetherEngine.Mode.MASQUE_H3_FIREWALL))
            else -> listOf(aether(AetherEngine.Mode.MASQUE_H3_FIREWALL), aether(AetherEngine.Mode.MASQUE_H2_FIREWALL))
        }

        // ضمانت مشترک — بعد از شکست خانوادهٔ اصلی: سایفون، بعد مسیر ضد-DPI
        val guarantee: List<Rung> = listOf(
            psiphonRung,
            aether(AetherEngine.Mode.MASQUE_H3_AGGRESSIVE),
            aether(AetherEngine.Mode.MASQUE_H2_GFW),
        )

        // حافظهٔ برنده: اگر پله‌ای از همین خانواده قبلاً ترافیک رد کرده، اول بیاید
        // v3.1 — حافظهٔ مرده‌ها: پله‌ای که ۲ بار پشت‌هم ترافیک واقعی رد نکرد
        //   («پلهٔ مرده») در نردبانِ بودجه‌دار (اتصال هوشمند) رد می‌شود تا بودجه
        //   روی پله‌های زنده خرج شود؛ تپ مستقیم روی خانه (بدون بودجه) همچنان
        //   همهٔ پله‌ها را امتحان می‌کند — تصمیم کاربر مهم‌تر از حافظه است.
        // v3.2 — حافظهٔ برنده جدا برای WiFi/دیتا: پلهٔ زندهٔ یک شبکه لزوماً روی
        // شبکهٔ دیگر هم زنده نیست؛ اول برندهٔ همین شبکه، بعد برندهٔ سراسری.
        val net = currentNet()
        val winner = AppPrefs.freeLastWinnerNet(this, net).ifBlank { AppPrefs.freeLastWinner(this) }
        val deadRungs = runCatching {
            val j = JSONObject(AppPrefs.freeRungFails(this))
            j.keys().asSequence().filter { j.optInt(it) >= 2 }.toSet()
        }.getOrDefault(emptySet())
        val ladder = (family + guarantee).let { full ->
            val ordered = if (winner.isNotBlank()) {
                full.filter { it.key == winner } + full.filter { it.key != winner }
            } else full
            if (budgetMs > 0L && deadRungs.isNotEmpty()) {
                val alive = ordered.filter { it.key !in deadRungs }
                // همهٔ پله‌ها مرده‌اند؟ یعنی شبکهٔ همین الان بد است — از صفر امتحان کن
                if (alive.isNotEmpty()) alive else ordered
            } else ordered
        }
        val familyKeys = family.map { it.key }.toHashSet()

        // v2.32.1 — بودجهٔ اپ: اگر اپ برای این اتصال سقف فرستاده، سقف تمام‌قد
        // نردبان داخلی با همان عدد قضاوت می‌شود.
        // v2.35.1 — ریشهٔ واقعی «وایرگارد/لنترن وصل نمی‌شوند»: سقفِ اپ به‌صورت
        // ددلاینِ کل نردبان اعمال می‌شد و پلهٔ اول (بودجهٔ داخلی ۷۵ ثانیه‌ای‌اش)
        // کل سقف را می‌خورد؛ پله‌های پشتیبان (Gool، Masque، سایفون) هرگز اجرا
        // نمی‌شدند. حالا سقفِ اپ بین پله‌ها «توزیع» می‌شود (نسبت‌ها بالا ↙) و
        // پله‌های مرده از نردبان بودجه‌دار حذف می‌شوند تا بودجه واقعاً به پلهٔ
        // ضمانت (سایفون/مسیر TCP ضد-DPI) برسد. اگر باقی‌ماندهٔ سقف کمتر از حداقل
        // شد، نردبان صادقانه تمام می‌شود. برای اتصال‌های بدون سقف (تپ مستقیم)
        // بودجهٔ داخلی هر پله سر جایش است.
        val ladderDeadline = System.currentTimeMillis() +
            (if (budgetMs > 0L) budgetMs else 270_000L)
        var attempted = false
        var familyFirstUsed = false
        for (rung in ladder) {
            val phaseNow = VpnState.phase.value
            if (phaseNow != Phase.CONNECTING) {
                // کاربر لغو کرد — قطع بی‌صدا؛ هیچ پیام خطایی نباید ظاهر شود
                FreeEngine.stopAll()
                throw java.util.concurrent.CancellationException("user cancelled")
            }
            kotlin.coroutines.coroutineContext.ensureActive()
            val left = ladderDeadline - System.currentTimeMillis()
            // توزیع سقف اپ بین پله‌ها — نه خوردنِ همهٔ سقف توسط پلهٔ اول:
            // v3.1 — برندهٔ قبلی ۴۰٪ · پلهٔ اول خانواده ۳۰٪ · بقیهٔ خانواده ۱۵٪ ·
            // هر پلهٔ ضمانت ۲۲٪ — با کف حداقلی (خانواده ۹s، ضمانت ۱۰s، برنده ۱۲s)
            // سهم ضمانت بلندتر شده تا سایفون/مسیر ضد-DPI واقعاً فرصت اجرا داشته باشند
            // (قبلاً با سقف ۳۰s، سهمِ ضمانت زیر کف می‌افتاد و هرگز اجرا نمی‌شد).
            val share = if (budgetMs > 0L) {
                val inFam = rung.key in familyKeys
                val firstFam = inFam && !familyFirstUsed
                if (firstFam) familyFirstUsed = true
                // همان فرمول v3.1 — حالا در RaceLogic خالص است تا با تست JVM پوشیده شود
                RaceLogic.shareMs(budgetMs, rung.key == winner, firstFam, inFam, left)
            } else rung.budgetMs
            val budget = minOf(rung.budgetMs, share, left)
            // با بودجهٔ کوتاه فقط پلهٔ جاری حق اجرا دارد؛ بعد از آن بودجه تمام است
            if (budget < 9_000 && attempted) break
            attempted = true
            VpnState.coverMsg.value = CONNECT_MSGS.random()
            val t0 = System.currentTimeMillis()
            val port = runCatching { rung.start(budget) }.getOrNull()
            kotlin.coroutines.coroutineContext.ensureActive()
            if (port == null) {
                FreeEngine.stopAll()
                AppPrefs.bumpRungFail(this, rung.key)
                continue
            }
            // قرارداد «هندشیک ≠ وصل» — ترافیک واقعی تا پایان بودجهٔ پله باید رد شود
            val probeBudget = (budget - (System.currentTimeMillis() - t0)).coerceAtLeast(6_000L)
            val ping = RealPing.waitRealTraffic(port, probeBudget)
            kotlin.coroutines.coroutineContext.ensureActive()
            if (ping != null) {
                AppPrefs.setFreeLastWinner(this, rung.key)
                AppPrefs.setFreeLastWinnerNet(this, net, rung.key)
                AppPrefs.clearRungFail(this, rung.key)
                return port
            }
            FreeEngine.stopAll()
            AppPrefs.bumpRungFail(this, rung.key)
        }
        FreeEngine.stopAll()
        return null
    }

    // ── v3.2 — تست موازی کاندیدها (ایدهٔ ۱: اتصال موازی به‌جای نردبانی) ──────

    /** شبکهٔ جاری — برای حافظهٔ برندهٔ جدا برای WiFi/دیتا. */
    private fun currentNet(): String = runCatching {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) "wifi" else "cell"
    }.getOrDefault("cell")

    private data class RaceCand(val link: String, val name: String, val country: String, val frag: Boolean)

    private fun parseRaceJson(json: String): List<RaceCand> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val link = o.optString("link").trim()
            if (link.isBlank()) null
            else RaceCand(link, o.optString("name", ""), o.optString("country", ""), o.optBoolean("frag"))
        }
    }.getOrDefault(emptyList())

    /**
     * تا ۳ کاندید برتر هم‌زمان بالا می‌آیند (هر کدام هستهٔ xray خودش روی پورت
     * سوکسِ جدا) و پروب واقعی HTTPS از دل هر تونل موازی می‌رود. بعد از اولین
     * موفقیت، ۱٫۵ ثانیه فرصت هست تا کاندید تندتری هم جواب بدهد؛ برنده =
     * کمترین پینگ واقعی. بازنده‌ها بلافاصله بسته می‌شوند و فقط هستهٔ برنده
     * زنده می‌ماند — بقیهٔ خط لوله (خروجی/TUN) بدون تغییر از پورت برنده ادامه
     * می‌دهد. اگر هیچ‌کدام ترافیک رد نکردند null — نردبان اپ ادامه می‌دهد.
     */
    private suspend fun runCandidatesRace(json: String, fallbackName: String, budgetMs: Long): Pair<ParsedServer, Int>? {
        val probeable = parseRaceJson(json)
            .distinctBy { it.link }
            .mapNotNull { c ->
                XrayConfigBuilder.parseLink(c.link, c.name.ifBlank { fallbackName }, c.country)
                    ?.takeIf {
                        it.protocol !in ENGINE_PROTOCOLS &&
                            it.protocol != "mtproto" &&
                            !SingBox.isSingBoxProtocol(it.protocol)
                    }
                    ?.let { it to c }
            }
            .take(3)
        // با یک کاندید مسابقه معنا ندارد — مسیر عادی تک‌کانفیگ ادامه می‌دهد
        if (probeable.size < 2) return null
        val bin = File(applicationInfo.nativeLibraryDir, "libxray.so")
        if (!bin.exists()) return null

        val totalBudget = if (budgetMs > 0L) budgetMs else 18_000L
        val deadline = System.currentTimeMillis() + totalBudget
        VpnState.bumpProgress(18, "تست موازی " + probeable.size + " مسیر…")

        class Slot(val ps: ParsedServer, val frag: Boolean, val port: Int, val log: File) {
            var proc: Process? = null
        }

        val slots = ArrayList<Slot>(probeable.size)
        var next = AppPrefs.socksPort(this) + 1
        for ((ps, c) in probeable) {
            val port = freeSocksPort(next)
            next = port + 1
            slots.add(Slot(ps, c.frag, port, File(filesDir, "xray-race-" + port + ".log")))
        }

        val stealth = stealthOverride ?: AppPrefs.stealth(this)
        val confDir = filesDir
        var best: Slot? = null
        var bestMs = Long.MAX_VALUE
        try {
            val results = java.util.concurrent.ConcurrentLinkedQueue<Pair<Slot, Long>>()
            val jobs = slots.map { s ->
                scope.launch(Dispatchers.IO) {
                    // بوت هستهٔ این کاندید — مثل bootCore ولی روی پورت اسلات
                    val booted = runCatching {
                        val conf = File(confDir, "xray-race-" + s.port + ".json")
                        conf.writeText(
                            XrayConfigBuilder.buildConfigJson(
                                s.ps,
                                AppPrefs.blockQuic(this@MianboorVpnService),
                                stealth,
                                fragment = s.frag || AppPrefs.fragment(this@MianboorVpnService),
                                AppPrefs.dnsMode(this@MianboorVpnService),
                                AppPrefs.dnsCustom(this@MianboorVpnService),
                                null,
                                false,
                                mux = AppPrefs.mux(this@MianboorVpnService),
                                guardian = AppPrefs.guardian(this@MianboorVpnService),
                                blockIr = AppPrefs.blockIr(this@MianboorVpnService),
                                socksPort = s.port,
                                listenAll = false,
                                withHttpInbound = false,
                                minimal = false,
                            ),
                        )
                        val p = ProcessBuilder(bin.absolutePath, "run", "-c", conf.absolutePath)
                            .redirectErrorStream(true)
                            .start()
                        s.proc = p
                        Thread {
                            runCatching {
                                p.inputStream.bufferedReader().forEachLine { line ->
                                    runCatching { s.log.appendText(line + "\n") }
                                }
                            }
                        }.apply { isDaemon = true }.start()
                        waitForSocks(s.port, timeoutMs = 6000)
                    }.getOrDefault(false)
                    if (!booted) return@launch

                    // پروب واقعی از دل همین تونل — همان قرارداد «هندشیک ≠ وصل»
                    val left = deadline - System.currentTimeMillis()
                    if (left < 3_000L) return@launch
                    val ms = runCatching {
                        RealPing.probeThroughSocks(s.port, timeoutMs = left.toInt())
                    }.getOrNull()
                    if (ms != null && ms > 0) results.add(s to ms)
                }
            }
            // صبر تا پایان بودجه یا پنجرهٔ بخشش بعد از اولین موفقیت
            var firstOkAt = 0L
            while (true) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val now = System.currentTimeMillis()
                if (now >= deadline) break
                if (firstOkAt > 0 && RaceLogic.shouldWaitMore(firstOkAt, now, 1_500L) == false) break
                if (jobs.all { it.isCompleted } && results.isEmpty()) break
                var r = results.poll()
                while (r != null) {
                    if (r.second < bestMs) { best = r.first; bestMs = r.second; if (firstOkAt == 0L) firstOkAt = now }
                    r = results.poll()
                }
                delay(100)
            }
        } catch (t: Throwable) {
            // لغو کاربر وسط مسابقه — همهٔ اسلات‌ها بسته و خطا به بالا می‌رود
            slots.forEach { s -> runCatching { s.proc?.destroy() } }
            throw t
        }

        if (best == null) {
            // هیچ‌کدام ترافیک واقعی رد نکرد — صادقانه ببازیم تا نردبان ادامه یابد
            slots.forEach { s -> runCatching { s.proc?.destroy() } }
            return null
        }
        // بازنده‌ها بلافاصله خاموش — فقط هستهٔ برنده زنده می‌ماند
        slots.forEach { s -> if (s !== best) runCatching { s.proc?.destroy() } }
        val w = best!!
        xray = w.proc
        runCatching { File(filesDir, "xray.log").writeText(w.log.readText()) }
        VpnState.bumpProgress(35, "سریع‌ترین مسیر انتخاب شد — " + bestMs + "ms")
        return w.ps to w.port
    }

    private suspend fun establishTunnel(link: String, name: String, country: String, budgetMs: Long = 0L) {
        promoteToForeground()
        VpnState.phase.value = Phase.CONNECTING
        VpnState.coverMsg.value = CONNECT_MSGS.random()
        // v2.34 — درصد واقعی اتصال؛ هر عدد فقط در یک نقطهٔ واقعی از همین مسیر پر می‌شود
        VpnState.bumpProgress(8, "شروع اتصال")

        // 1) Parse the link into an xray outbound (never surfaced in UI)
        //    v2.1: در حالت پروکسی تلگرام socks به‌جای لینک، outbound socks خام ساخته می‌شود
        //    v2.3: در حالت mtproto، outbound به پل MTProto لوکال وصل می‌شود (اتصال داخل اپ)
        //    نکته: tgSocks/tgMtproto پروپرتی mutable هستند — برای smart cast اول در local val می‌گیریم
        val mp = tgMtproto
        val socks = tgSocks
        var server = when {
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
        //
        //    v3.1 — ریشهٔ واقعی «متصل میشه ولی اینستاگرام/سایت‌ها باز نمیشن» (بخش ۱):
        //    TUN قبلاً مسیر IPv6 (::/0) را هم می‌ربود؛ همهٔ موتورها با فلگ ۴- فقط
        //    IPv4 می‌فهمند و خیلی از خروجی‌های رایگان هم IPv6 ندارند — یعنی هر
        //    جریانی که آدرس IPv6 مقصد داشت داخل تونل می‌مُرد. از این نسخه TUN
        //    فقط IPv4 را می‌رباید؛ ترافیک IPv6 به شبکهٔ واقعی گوشی برمی‌گردد
        //    (جایی که IPv6 نبود، اپ فوراً روی IPv4 سقوط می‌کند و وارد تونل می‌شود).
        val proxyOnly = AppPrefs.proxyMode(this)
        if (tun == null && !proxyOnly) {
            val builder = Builder()
                .setSession("Mianboor")
                .setMtu(MTU)
                .addAddress("198.18.0.2", 32)
                .addDnsServer("8.8.8.8")
                .addDnsServer("1.1.1.1")
                .addRoute("0.0.0.0", 0)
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

        // v3.2 — تست موازی: تا ۳ کاندید برتر هم‌زمان، پروب واقعی از دل هر تونل،
        // برنده = کمترین پینگ واقعی. فقط مسیر «کانفیگ» (بدون موتور مستقل/
        // sing-box/پروکسی تلگرام). extra فقط یک‌بار مصرف می‌شود تا ترمیم‌های
        // بعدی (Kill Switch / تعویض خودکار) تک‌لینک و قابل پیش‌بینی بمانند.
        val raceJson = raceCandidates
        raceCandidates = null
        var raced = false
        if (raceJson != null && mp == null && socks == null && !proxyOnly) {
            // هستهٔ نشست قبلی (هر چه بود) قبل از مسابقه خاموش — پورت‌های اسلات‌ها
            // جدا هستند ولی خروج قبلی نباید زنده بماند (لِک حافظه/پورت)
            FreeEngine.stopAll()
            runCatching { xray?.destroy() }
            xray = null
            runCatching { singbox?.destroy() }
            singbox = null
            val r = runCandidatesRace(raceJson, name, budgetMs)
            if (r != null) {
                server = r.first
                socksPort = r.second
                raced = true
            }
        }

        // v2.16.0 — نردبان واقعی حمل‌ها (بازسازی بر اساس معماری مرجع).
        //
        // هر خانهٔ موتوردار یک نردبان اختصاصی از «پله‌ها» می‌گیرد؛ هر پله تا
        // ددلاین خودش فرصت دارد ترافیک واقعی رد کند (RealPing.waitRealTraffic).
        // پله‌ای که فقط listener بالا بیاورد اما داده رد نکند، بی‌سروصدا
        // demote می‌شود و پلهٔ بعدی شروع می‌شود — «هندشیک ≠ وصل».
        // پلهٔ برندهٔ آخرین اتصال (AppPrefs.freeLastWinner) اول امتحان می‌شود
        // تا reconnect سریع باشد.
        var engineMode = false
        var engineSocksPort = 0
        if (server.protocol in ENGINE_PROTOCOLS) {
            engineMode = true
            engineActive = true
            val port = runEngineLadder(server.protocol, server.rawLink, budgetMs)
            socksPort = port ?: throw ConnectFail(
                "هیچ مسیر واقعی روی این شبکه بالا نیامد",
                "نردبان کامل امتحان شد — خانهٔ دیگری را انتخاب کن یا اپراتور را عوض کن",
            )
            // v3.1 — پورت واقعی موتور جدا نگه داشته می‌شود تا اگر زنجیرهٔ فیلتر
            // (هستهٔ DNS/گاردین) به هر دلیلی ترافیک را پاس نکرد، بتوانیم مستقیم
            // به خود موتور برگردیم — اتصال مقدم بر فیلتر است.
            engineSocksPort = port
            // v2.34 — نردبان فقط وقتی برنده است که ترافیک واقعی رد شده باشد؛
            // پس اینجا همان نقطهٔ «تأیید واقعی» است
            VpnState.bumpProgress(70, "عبور ترافیک واقعی")
            VpnState.trafficVerified.value = true
            // v2.29 — گاردین در حالت موتور: یک هستهٔ xray سبک بین tun2socks و موتور:
            //   TUN → سوکسِ این هسته (قوانین گاردین اینجا اعمال می‌شود) → سوکسِ موتور
            //
            // v3.1 — «متصل ولی هیچ سایتی باز نمیشود» ریشهٔ دوم (بخش ۱): این هسته
            //   فقط وقتی گاردین روشن بود بالا می‌آمد؛ بدون آن، DNS (UDP/53) مستقیم
            //   به سوکسِ موتور می‌رفت — Tor اصلاً UDP نمی‌فهمد، سایفون هم قابل اعتماد
            //   نیست؛ نتیجه: هر نشست موتورداری که TCP-probe را پاس می‌کرد «متصل»
            //   نشان داده می‌شد ولی هیچ نام‌دامنه‌ای resolve نمی‌شد = اتصالِ دروغین.
            //   حالا این هسته «بدون شرط» بالای می‌آید: DNS همهٔ نشست‌های موتوردار
            //   از همین‌جا (رزولورهای در دسترس ایران، مستقیم) جواب می‌گیرد؛ قوانین
            //   گاردین اگر روشن باشند روی همان هسته اعمال می‌شوند. اگر بالا نیامد،
            //   مثل قبل مستقیم به موتور ادامه می‌دهیم — اتصال مقدم بر فیلتر است.
            val gset = AppPrefs.guardian(this@MianboorVpnService)
            val chainOk = runCatching {
                var appPort = AppPrefs.socksPort(this@MianboorVpnService)
                if (appPort == port || isPortBusy(appPort)) appPort = freeSocksPort(appPort)
                // هرگز پورت موتور را اشغال نکن — ورودی و خروجی یکی شود یعنی حلقهٔ بی‌پایان
                if (appPort == port) return@runCatching false
                val gFile = File(filesDir, "xray-guard.json")
                gFile.writeText(
                    XrayConfigBuilder.buildGuardianChainConfig(
                        gset,
                        AppPrefs.blockQuic(this@MianboorVpnService),
                        appPort,
                        port,
                        listenAll = AppPrefs.tetherOn(this@MianboorVpnService) && !proxyOnly,
                    ),
                )
                val gbin = File(applicationInfo.nativeLibraryDir, "libxray.so")
                if (!gbin.exists()) return@runCatching false
                runCatching { xray?.destroy() }
                runCatching { File(filesDir, "xray.log").writeText("") }
                val gproc = ProcessBuilder(gbin.absolutePath, "run", "-c", gFile.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                xray = gproc
                Thread {
                    runCatching {
                        gproc.inputStream.bufferedReader().forEachLine { line ->
                            runCatching { File(filesDir, "xray.log").appendText(line + "\n") }
                        }
                    }
                }.start()
                val up = waitForSocks(appPort, timeoutMs = 6000)
                if (up) socksPort = appPort
                up
            }.getOrDefault(false)
            if (!chainOk) {
                runCatching { xray?.destroy() }
                xray = null
                socksPort = port
            }
        } else {
            // نشست موتوردار قبلی (اگر بود) خاموش شود — xray جایگزین می‌شود
            engineActive = false
            FreeEngine.stopAll()
        }

        // v2.33.0 — پروتکل‌های هستهٔ sing-box (Hysteria2/TUIC/AnyTLS/Naive/
        // Snell/SSH/ShadowTLS/SOCKS/HTTP): کانفیگ با SingBox.buildConfig ساخته
        // و با libsingbox.so بالا می‌آید؛ بقیهٔ مسیر (TUN/probe/شمارنده) بدون
        // تغییر به همان سوکس پل می‌زند. مثل موتورها، xray بالا نمی‌آید.
        var sbMode = false
        if (mp == null && socks == null && SingBox.isSingBoxProtocol(server.protocol)) {
            runCatching { singbox?.destroy() }
            singbox = null
            var sbPort = AppPrefs.socksPort(this@MianboorVpnService)
            if (isPortBusy(sbPort)) sbPort = freeSocksPort(sbPort)
            val proc = SingBox.start(this@MianboorVpnService, server.rawLink, sbPort)
            val up = proc != null && waitForSocks(sbPort, timeoutMs = 6000)
            if (!up) {
                runCatching { proc?.destroy() }
                throw ConnectFail(
                    "هستهٔ این پروتکل راه نیفتاد",
                    "sing-box برای " + server.protocol + " بالا نیامد — کانفیگ ناقص است یا پورت اشغال",
                )
            }
            singbox = proc
            socksPort = sbPort
            sbMode = true
            VpnState.bumpProgress(35, "هستهٔ پروتکل بالا آمد")
        } else {
            runCatching { singbox?.destroy() }
            singbox = null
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
            if (engineMode || sbMode) return false  // موتور مستقل / هستهٔ sing-box — xray اصلاً بالا نمی‌آید
            // v2.8.1: ساخت کانفیگ هم گارد دارد — هر خطای غیرمنتظره پیام مرحله‌دار می‌گیرد
            val confJson = try {
                // v2.32 — دکمه‌های حالت (عادی/استریم/گیمینگ/دانلود) در v2.31 حذف
                // شدند؛ باقی‌ماندهٔ ذخیره‌شدهٔ آن حالت‌ها اینجا هنوز اعمال می‌شد:
                // کاربری که روزی «استریم» زده بود برای همیشه fragment روشن داشت
                // (هندشِ Reality/Vision را می‌شکند) و «دانلود» یعنی mux روشن
                // (Vision را می‌شکند) — دقیقاً گزارشِ «ویژن و ریلیتی کار نمی‌کند»
                // و کندی. حالا همیشه تنظیم خودِ کاربر اعمال می‌شود.
                XrayConfigBuilder.buildConfigJson(
                    server,
                    AppPrefs.blockQuic(this@MianboorVpnService),
                    stealthOverride ?: AppPrefs.stealth(this@MianboorVpnService),
                    fragment = AppPrefs.fragment(this@MianboorVpnService),
                    AppPrefs.dnsMode(this@MianboorVpnService),
                    AppPrefs.dnsCustom(this@MianboorVpnService),
                    tgSocks,
                    mp != null || socks != null,
                    mux = AppPrefs.mux(this@MianboorVpnService),
                    guardian = AppPrefs.guardian(this@MianboorVpnService),
                    blockIr = AppPrefs.blockIr(this@MianboorVpnService),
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
        //    v2.33.0: حالت sing-box هم — هستهٔ خودش بالاست
        if (!raced && !engineMode && !sbMode && !bootCore(minimal = false) && !bootCore(minimal = true)) {
            val dead = xray?.isAlive != true
            throw ConnectFail(
                if (dead) "هستهٔ اتصال راه نیفتاد"
                else "هستهٔ اتصال دیر جواب داد",
                xrayTail(),
            )
        }
        if (!raced) VpnState.bumpProgress(35, "هسته بالا آمد")
        kotlin.coroutines.coroutineContext.ensureActive() // v2.32.1 — قطع/اتصال جدید فوراً این مسیر را تمام می‌کند

        // v2.9.6 — تأیید واقعی تونل (قرارداد ویتوری): «پینگ داد» یعنی «وصل هم می‌شود».
        // اگر هسته بالا آمد ولی ترافیک واقعی از تونل رد نشد، یک بار با کانفیگ حداقلی
        // دوباره راه می‌افتد؛ باز هم رد شد → خطای صادقانه به‌جای «وصلِ دروغین».
        // (فقط حالت عادی — حالت پروکسی تلگرام قرارداد خودش را دارد)
        // v2.16.0: موتورهای مستقل قبل از رسیدن به این نقطه در نردبان خودشان
        // تأیید واقعی ترافیک گرفته‌اند — اینجا فقط نگهبانِ probe تکی است.
        if (!raced && socks == null && RealPing.probeThroughSocks(socksPort, timeoutMs = 6500) == null) {
            // v3.1 — اگر موتور زنده است ولی زنجیرهٔ فیلتر (هستهٔ DNS/گاردین) ترافیک
            // را پاس نمی‌کند، یک بار مستقیم روی خود موتور امتحان کن؛ درست بود →
            // بدون فیلتر ادامه بده (اتصال مقدم بر فیلتر).
            val engineDirectProbe = engineMode && engineSocksPort > 0 && socksPort != engineSocksPort &&
                runCatching {
                    runCatching { xray?.destroy() }
                    xray = null
                    socksPort = engineSocksPort
                    RealPing.probeThroughSocks(socksPort, timeoutMs = 6500) != null
                }.getOrDefault(false)
            if (!engineDirectProbe) {
                if (engineMode || sbMode) {
                    throw ConnectFail(
                        "تونل بالا آمد ولی ترافیک رد نشد",
                        "این مسیر روی این شبکه جواب نمی‌دهد — خانهٔ دیگری را امتحان کن",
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
        }
        // v2.34 — اینجا یعنی درخواست واقعی HTTPS از دل تونل جواب گرفته است
        VpnState.bumpProgress(70, "عبور ترافیک واقعی")
        VpnState.trafficVerified.value = true
        kotlin.coroutines.coroutineContext.ensureActive() // v2.32.1 — قطع/اتصال جدید فوراً این مسیر را تمام می‌کند

        // v2.28 — تأیید خروجی واقعی تونل: «وصل» یعنی ترافیک از خروج خارجی رد
        // می‌شود، نه اینکه فقط مسیر local-socks بالای بیاید و همه‌چیز مستقیم از
        // ایران رد شود (دقیقاً گزارشِ «متصل شدم ولی آی‌پی ایران نشان می‌دهد»).
        // فقط نشست‌های کامل (بدون پروکسی تلگرام، بدون حالت پروکسی) — چون در آن
        // حالت‌ها خروجِ ایران «عمداً» درست است. خودِ پروب اگر شکست بخورد (شبکهٔ
        // کند) هیچ تصمیمی نمی‌گیریم؛ فقط جواب قطعیِ IR قضاوت می‌کند و یک بار
        // خودترمیم با کانفیگ حداقلی تلاش می‌شود.
        if (mp == null && socks == null && !proxyOnly) {
            // v2.32 — ۹۰۰۰→۶۰۰۰: نردبان رایگان هر پله ۱۰ ثانیه سقف دارد؛
            // چک خروجی چند-سرویسه‌ست (ip-api/ipwho/cloudflare) و اگر ترافیک رد
            // شده باشد جواب در چند ثانیه می‌آید — سقف بلندتر فقط نردبان را کند می‌کند
            // v2.32.1 — در بودجهٔ کوتاه (نردبان سریع رایگان) چک خروجی حذف می‌شود؛
            // کانفیگ‌های نردبان قبلاً با RealPing واقعی تایید شده‌اند و این چک
            // پله را ۶ ثانیه سنگین‌تر می‌کرد — سقف ۱۰ ثانیه را می‌شکست.
            if (budgetMs <= 0L) {
                val exit = runCatching { RealPing.exitCodeThroughSocks(socksPort, 6000) }.getOrNull()
                if (exit == "IR") {
                    if (engineMode || sbMode) {
                        // موتور مستقل / هستهٔ sing-box خودش ترافیک را رد کرده ولی
                        // خروج ایران است — خودترمیمی اینجا معنا ندارد؛ پیام صادقانه و تمام
                        throw ConnectFail(
                            "تونل بالا آمد اما خروجی خارجی نداد",
                            "خروجی: IR — این مسیر ترافیک را مستقیم از ایران رد می‌کند؛ خانه یا سرور دیگری را امتحان کن",
                        )
                    }
                    val healed =
                        bootCore(minimal = true) &&
                            RealPing.probeThroughSocks(socksPort, timeoutMs = 6500) != null &&
                            runCatching { RealPing.exitCodeThroughSocks(socksPort, 6000) }
                                .getOrNull()?.let { it != "IR" } == true
                    if (!healed) throw ConnectFail(
                        "تونل بالا آمد اما خروجی خارجی نداد",
                        "خروجی: IR — این مسیر ترافیک را مستقیم از ایران رد می‌کند؛ خانه یا سرور دیگری را امتحان کن",
                    )
                }
            }
        }
        // v2.34 — خروجی خارجی تأیید شد (یا چک در بودجهٔ کوتاه رد شد)
        VpnState.bumpProgress(80, "تأیید خروجی")
        kotlin.coroutines.coroutineContext.ensureActive() // v2.32.1

        // v2.7: حالت پروکسی — بدون TUN؛ اتصال یعنی سوکس لوکال بالاست
        if (proxyOnly) {
            if (!link.isNullOrBlank()) AppPrefs.setLastServer(this, link, name, country)
            VpnState.serverName.value = server.name
            VpnState.serverCountry.value = country
            // v2.32 — هماهنگ با نشست کامل (پروتکل + پورت سوکس واقعی)
            VpnState.protocolName.value = protocolLabel(server.protocol, server.rawLink)
            VpnState.socksPort.value = socksPort
            VpnState.coverMsg.value = ""
            VpnState.errorMessage.value = null
            VpnState.connectedAt.value = System.currentTimeMillis()
            VpnState.connectProgress.value = 100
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
        // v2.34 — تونل امن روی کل سیستم برپا شد
        VpnState.bumpProgress(92, "برپایی تونل امن")

        // 6) Connected — remember for boot auto-connect, then start the stats loop
        //    (حالت پروکسی تلگرام لینک ندارد — برای auto-connect بوت ذخیره نمی‌شود)
        if (!link.isNullOrBlank()) AppPrefs.setLastServer(this, link, name, country)
        VpnState.serverName.value = server.name
        VpnState.serverCountry.value = country
        // v2.32 — پروتکل + پورت سوکس واقعی نشست؛ تست IP از این سوکس می‌رود و
        // نشان اتصال «پرچم + پروتکل + کانال» از همین برچسب پر می‌شود
        VpnState.protocolName.value = protocolLabel(server.protocol, server.rawLink)
        VpnState.socksPort.value = socksPort
        VpnState.coverMsg.value = ""
        VpnState.errorMessage.value = null
        // v2.13.1: زمان واقعی اتصال — شمارندهٔ مشترک صفحهٔ اصلی و بخش رایگان
        VpnState.connectedAt.value = System.currentTimeMillis()
        VpnState.connectProgress.value = 100
        VpnState.phase.value = Phase.CONNECTED
    }

    /**
     * حلقهٔ پایش تونل — خرابی موتور را می‌گیرد و طبق Kill Switch/Failover واکنش نشان می‌دهد.
     */
    private suspend fun watchTunnel() {
        statsJob?.cancel()
        statsJob = scope.launch {
            var retries = 0
            // v3.2 — پایش کیفیت واقعی: هر ۳۰ تیک (۳۰ ثانیه) یک پروب واقعی از دل
            // سوکس نشست؛ دو شکست متوالی = مسیر ناسالم → تعویض بی‌صدا.
            var probeTick = 0
            var qualityFails = 0
            val proxyOnly = AppPrefs.proxyMode(this@MianboorVpnService)
            while (isActive) {
                // v2.14.0: موتورهای مستقل — زنده‌بودنشان خودش چک می‌شود؛
                // در حالت پروکسی xray اصلاً بالا نمی‌آید و نباید حلقهٔ اتصال دوباره راه بیندازد.
                // v2.29: اگر زنجیرهٔ گاردین (هستهٔ فیلتر سبک) مرده باشد هم ترافیک
                // دیگر رد نمی‌شود — زنده‌بودنش هم شرط است تا Kill Switch/ری‌استارت برسد.
                val engineAlive = if (engineActive) FreeEngine.anyAlive() && (xray == null || xray?.isAlive == true)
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
                // v3.2 — سوییچ بی‌صدا بر اساس کیفیت واقعی (ایدهٔ ۱۰): کاربر هنوز
                // «وصل» می‌بیند ولی ما پشت‌صحنه اگر پروب واقعی ۲ بار پشت‌هم مرد،
                // همان مسیر Kill-Switch را بی‌سروصدا اجرا می‌کنیم (اول همین لینک،
                // بعد جایگزین از کش). فقط با failover روشن و فقط در نشست کامل.
                if (VpnState.phase.value == Phase.CONNECTED && !proxyOnly && tgSocks == null &&
                    AppPrefs.failover(this@MianboorVpnService)
                ) {
                    probeTick++
                    if (probeTick >= 30) {
                        probeTick = 0
                        val sp = VpnState.socksPort.value
                        if (sp > 0) {
                            val ok = runCatching {
                                RealPing.probeThroughSocks(sp, timeoutMs = 5000) != null
                            }.getOrDefault(false)
                            qualityFails = RaceLogic.nextFailStreak(qualityFails, ok)
                            if (RaceLogic.shouldHeal(qualityFails)) {
                                qualityFails = 0
                                VpnState.coverMsg.value = "تعویض به مسیر سالم…"
                                VpnState.phase.value = Phase.CONNECTING
                                val healed = runCatching {
                                    establishTunnel(currentLink ?: "", currentName, currentCountry)
                                }
                                if (healed.isFailure) {
                                    runCatching { fullShutdown() }
                                    if (AppPrefs.killSwitch(this@MianboorVpnService)) {
                                        // TUN باز می‌ماند — همان قرارداد Kill Switch
                                        VpnState.phase.value = Phase.BLOCKED
                                        updateNotification(getString(R.string.notif_blocked))
                                        continue
                                    }
                                    VpnState.errorMessage.value = "اتصال قطع شد؛ دوباره تلاش کن"
                                    VpnState.phase.value = Phase.IDLE
                                    stopSelf()
                                    break
                                }
                                continue
                            }
                        }
                    }
                }
                val st = TProxyService.stats()
                // v2.17 — تایمر قطع خودکار: پس از X دقیقه، حتی با اپ بسته، اتصال قطع
                // و نوتیف «زمان تمام شد» می‌آید (نیمهٔ دوم تایمر اتصال).
                val cutMin = AppPrefs.disconnectAfterMin(this@MianboorVpnService)
                if (cutMin > 0) {
                    val at = VpnState.connectedAt.value
                    if (at > 0L && System.currentTimeMillis() - at >= cutMin * 60_000L) {
                        val fa = AppPrefs.lang(this@MianboorVpnService) == "fa"
                        postSystemNotification(
                            this@MianboorVpnService, "notices", 4110, "Mianboor",
                            if (fa) "تایمر تمام شد — اتصال قطع شد"
                            else "Timer finished — VPN disconnected",
                        )
                        fullShutdown()
                        VpnState.phase.value = Phase.IDLE
                        stopSelf()
                        break
                    }
                }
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
        // v2.33.0: هستهٔ sing-box هم خاموش می‌شود
        runCatching { singbox?.destroy() }
        singbox = null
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
        // v2.32 — پورت سوکس و برچسب پروتکل نشست هم پاک می‌شوند
        VpnState.socksPort.value = 0
        VpnState.protocolName.value = ""
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun tunnelYaml(socksPort: Int = XrayConfigBuilder.SOCKS_PORT): String = """
        tunnel:
          mtu: $MTU
          ipv4: 198.18.0.1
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

    /**
     * v2.35.1 — اکشن «قطع اتصال» روی نوتیف: کاربر از خود نوار اعلان هم می‌تواند
     * تونل را قطع کند — همان ACTION_DISCONNECT سرویس، بدون باز شدن اپ.
     */
    private fun disconnectAction(): Notification.Action? {
        val pi = PendingIntent.getService(
            this, 20260101,
            Intent(this, MianboorVpnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return runCatching {
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_power),
                getString(R.string.notif_disconnect),
                pi,
            ).build()
        }.getOrNull()
    }

    private fun baseNotification(pi: PendingIntent): Notification {
        val b = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentIntent(pi)
            .setOngoing(true)
        disconnectAction()?.let { b.addAction(it) }
        return b.build()
    }

    /** به‌روزرسانی متن نوتیف در فاز BLOCKED — کاربر حتی بیرون از اپ می‌فهمد اینترنت بسته است. */
    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            val b = Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentIntent(pi)
                .setOngoing(true)
            disconnectAction()?.let { b.addAction(it) }
            nm.notify(NOTIF_ID, b.build())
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
