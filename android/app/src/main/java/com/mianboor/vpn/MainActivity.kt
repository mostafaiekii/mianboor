package com.mianboor.vpn

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import com.mianboor.vpn.ui.AccountScreen
import com.mianboor.vpn.ui.AdminLogin
import com.mianboor.vpn.ui.AdminPanel
import com.mianboor.vpn.ui.FREE_QUOTA_GB
import com.mianboor.vpn.ui.EmergencyScreen
import com.mianboor.vpn.ui.FreeScreen
import com.mianboor.vpn.ui.HomeScreen
import com.mianboor.vpn.ui.InboxScreen
import com.mianboor.vpn.ui.InstalledApp
import com.mianboor.vpn.ui.IpCheckScreen
import com.mianboor.vpn.ui.Lang
import com.mianboor.vpn.ui.LocalMb
import com.mianboor.vpn.ui.ReferralScreen
import com.mianboor.vpn.ui.SupportChatScreen
import com.mianboor.vpn.ui.TgProxySheet
import com.mianboor.vpn.ui.VerState
import com.mianboor.vpn.ui.VersionScreen
import com.mianboor.vpn.ui.GuardianScreen
import com.mianboor.vpn.ui.MbThemes
import com.mianboor.vpn.ui.PlansSheet
import com.mianboor.vpn.ui.ServersScreen
import com.mianboor.vpn.ui.SettingsScreen
import com.mianboor.vpn.ui.SplitScreen
import com.mianboor.vpn.ui.TG_SUPPORT
import com.mianboor.vpn.ui.ThemeName
import com.mianboor.vpn.ui.Vazir
import com.mianboor.vpn.ui.WhatsNew
import com.mianboor.vpn.ui.WhatsNewSheet
import com.mianboor.vpn.ui.consumeClicks
import com.mianboor.vpn.ui.drawableToBitmap
import com.mianboor.vpn.ui.fmtToman
import com.mianboor.vpn.ui.stringsOf
import com.mianboor.vpn.ui.ImportSheet
import com.mianboor.vpn.ui.PrivacyScreen
import com.mianboor.vpn.ui.SpeedTestSheet
import com.mianboor.vpn.ui.WalletScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

enum class Screen { HOME, SERVERS, ACCOUNT, SETTINGS, SPLIT, INBOX, REFERRAL, SUPPORT, WALLET, PRIVACY, LOGIN, ADMIN, GUARDIAN, VERSION, EMERGENCY, FREE, IPCHECK }

data class Entitlement(val plan: String, val expiresAt: Long)

private const val HOLD_MS = 5000L
private const val PING_INTERVAL_MS = 3000L
/** v2.9.7: اشتراک کهنه‌تر از این = آپدیت خودکار در اولین فرصت */
private const val SUB_REFRESH_INTERVAL_MS = 6L * 3600_000L

/** v2.13.1: لمس نوتیف «نسخهٔ جدید» → مستقیم صفحهٔ نسخه باز شود (top-level تا MbAppInner هم ببیند) */
private val openVersionTick = androidx.compose.runtime.mutableStateOf(0L)

/** v3.2 — تیک لمس ویجت خانه: activity فقط عدد را تازه می‌کند؛ تصمیم داخل UI. */
private val widgetTap = androidx.compose.runtime.mutableLongStateOf(0L)

// v2.9.7: FragmentActivity — برای BiometricPrompt (قفل اپ)
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v2.27 — لایهٔ مسیر زندهٔ سرور: شکست‌های شبکه روی اپراتورهای ایران را با
        // پل محلی fragment جبران می‌کند؛ بدون آن پنل مدیریت و سنک روی ایرانسل/همراه اول زیاد می‌شکنند
        ServerLink.init(this)
        // v2.17 — پوش: مقداردهی FCM (اگر اعتبارنامه در build باشد) + پایش دوره‌ای سرور
        // + مسلح‌کردن آلارم «اتصال خودکار در ساعت مشخص»
        PushInit.init(this)
        VpnTimer.rearm(this)
        handleRefDeepLink(intent)
        handleInstallResult(intent)
        handleWidgetTap(intent)
        if (intent?.getBooleanExtra("open_version", false) == true) {
            openVersionTick.value = System.currentTimeMillis()
        }
        setContent { MbApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleRefDeepLink(intent)
        handleInstallResult(intent)
        handleWidgetTap(intent)
        if (intent?.getBooleanExtra("open_version", false) == true) {
            openVersionTick.value = System.currentTimeMillis()
        }
    }

    /**
     * v3.2 — لمس ویجت خانه: فقط یک تیک برای UI می‌فرستد؛ تصمیمِ وصل/قطع با
     * همان منطق دکمهٔ اصلی داخل MbApp گرفته می‌شود.
     */
    private fun handleWidgetTap(intent: Intent?) {
        if (intent?.getBooleanExtra("widget_connect", false) == true) {
            widgetTap.value = System.currentTimeMillis()
        }
    }

    /**
     * v2.8.1 — ریشهٔ باگ «نصب هیچ اتفاقی نمی‌افتد»:
     * از اندروید ۱۲ به بعد PackageInstaller دیالوگ تأیید را خودش باز نمی‌کند؛
     * نتیجهٔ commit با STATUS_PENDING_USER_ACTION و یک Intent داخلی می‌آید که
     * باید همین‌جا startActivity شود — وگرنه هیچ دیالوگی هرگز ظاهر نمی‌شود.
     */
    private fun handleInstallResult(intent: Intent?) {
        if (intent?.action != "com.mianboor.vpn.INSTALL_RESULT") return
        val status = intent.getIntExtra(
            android.content.pm.PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE,
        )
        val fa = AppPrefs.lang(this) == "fa"
        when (status) {
            android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm != null) runCatching {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(confirm)
                }
            }
            android.content.pm.PackageInstaller.STATUS_SUCCESS ->
                hostToast(if (fa) "نسخهٔ جدید نصب شد ✓" else "New version installed ✓")
            Int.MIN_VALUE -> Unit // بدون وضعیت — بی‌خیال
            else -> {
                val detail = intent.getStringExtra(
                    android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE,
                ) ?: status.toString()
                hostToast(
                    if (fa) "نصب انجام نشد — دوباره تلاش کن ($detail)"
                    else "Install failed — try again ($detail)"
                )
            }
        }
    }

    private fun hostToast(msg: String) {
        runCatching {
            android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** دیپ‌لینک دعوت دوستان — mianboor://ref/CODE از صفحهٔ فرود سایت. */
    private fun handleRefDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "mianboor" && data.host == "ref") {
            val code = data.lastPathSegment?.trim()?.uppercase().takeUnless { it.isNullOrBlank() } ?: return
            VpnState.pendingRefCode.value = code
        }
    }
}

fun vibrateTick(context: Context) {
    runCatching {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

private fun computeDeviceId(context: Context): String {
    val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "mianboor"
    val digest = runCatching {
        MessageDigest.getInstance("MD5").digest(raw.toByteArray())
            .joinToString("") { String.format("%02X", it) }
    }.getOrDefault(raw.uppercase().padEnd(8, '0').take(8))
    return "MB-${digest.take(4)}-${digest.substring(4, 8)}"
}

@Composable
fun MbApp() {
    val context = LocalContext.current

    var lang by remember { mutableStateOf(if (AppPrefs.lang(context) == "fa") Lang.FA else Lang.EN) }
    var themeName by remember {
        mutableStateOf(MbThemes.themOf(AppPrefs.theme(context)))
    }
    val mb = MbThemes.of(themeName)

    // v2.36 — تم روشن: نوار وضعیت هم سفید می‌شود (آیکون تیره) و پس‌زمینه‌اش
    // رنگ همان تم؛ تم تیره رفتار همیشگی (نوار تیره، آیکون روشن) را دارد.
    // نکته: decorFits دست نمی‌زنیم — چیدمان فعلی همهٔ صفحات به آن وابسته است.
    (context as? android.app.Activity)?.window?.let { w ->
        w.setStatusBarColor(mb.night.toArgb())
        w.setNavigationBarColor(mb.night.toArgb())
        WindowCompat.getInsetsController(w, w.decorView).apply {
            isAppearanceLightStatusBars = mb.light
            isAppearanceLightNavigationBars = mb.light
        }
    }

    CompositionLocalProvider(
        LocalMb provides mb,
        LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = Vazir),
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (lang == Lang.FA) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            MbAppInner(lang, themeName, onLang = { l ->
                lang = l
                AppPrefs.setLang(context, if (l == Lang.FA) "fa" else "en")
            }, onTheme = { th ->
                themeName = th
                AppPrefs.setTheme(context, th.name)
            })
        }
    }
}

@Composable
private fun MbAppInner(
    lang: Lang,
    themeName: ThemeName,
    onLang: (Lang) -> Unit,
    onTheme: (ThemeName) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mb = LocalMb.current
    val t = stringsOf(lang)
    val rtl = lang == Lang.FA
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    // ── vpn engine state ──
    val phase by VpnState.phase.collectAsState()
    val coverMsg by VpnState.coverMsg.collectAsState()
    val errorMessage by VpnState.errorMessage.collectAsState()
    val rxBytes by VpnState.rxBytes.collectAsState()
    val txBytes by VpnState.txBytes.collectAsState()
    // v2.29 — نام/کشور واقعی نشست جاری از سرویس؛ برای نشان لوکیشن مقصد در خانه
    val liveServerName by VpnState.serverName.collectAsState()
    val liveServerCountry by VpnState.serverCountry.collectAsState()
    // v2.32 — برچسب پروتکل نشست جاری (Vision/Reality/WireGuard/…) برای نشان اتصال
    val liveProtocol by VpnState.protocolName.collectAsState()

    // ── ui state ──
    var screen by remember { mutableStateOf(Screen.HOME) }

    // v2.13.1: لمس نوتیف «نسخهٔ جدید» → مستقیم صفحهٔ نسخه باز شود
    LaunchedEffect(openVersionTick.value) {
        if (openVersionTick.value > 0L) screen = Screen.VERSION
    }
    var configs by remember { mutableStateOf<List<ConfigItem>>(emptyList()) }
    val pings = remember { mutableStateMapOf<String, Int>() }
    var selectedKey by remember { mutableStateOf(AppPrefs.selectedKey(context)) }
    var seconds by remember { mutableIntStateOf(0) }

    var entitlement by remember {
        mutableStateOf(Entitlement(AppPrefs.plan(context), AppPrefs.planExpiresAt(context)))
    }
    var orders by remember { mutableStateOf(AppPrefs.orders(context)) }
    var usedGb by remember { mutableDoubleStateOf(AppPrefs.usageBytes(context) / 1e9) }
    var trialUsed by remember { mutableStateOf(AppPrefs.trialUsed(context)) }
    var reinstalls by remember { mutableIntStateOf(AppPrefs.reinstalls(context)) }
    var deviceId by remember { mutableStateOf(AppPrefs.deviceId(context)) }

    // ── آی‌پی/کشور مبدا (برای فلش اتصال؛ قبل از اتصال گرفته و در AppPrefs کش می‌شود) ──
    var originCc by remember { mutableStateOf(AppPrefs.ipInfo(context)?.second ?: "ir") }
    var showFlash by remember { mutableStateOf(false) }
    var updateTag by remember { mutableStateOf<String?>(null) }
    var serverOld by remember { mutableStateOf(false) }

    // ── اعلان‌ها: صندوق + پاپ‌آپ ──
    var notices by remember { mutableStateOf(AppPrefs.noticesCache(context)) }
    var popupNotice by remember { mutableStateOf<Notice?>(null) }
    var otaDownloadId by remember { mutableLongStateOf(-1L) }

    // v2.28 — خودترمیمِ وضعیتِ به‌جامانده از نسخه‌های قدیمی: پروکسی تلگرامِ قبلی
    // وضعیت تونل‌گذاری کاربر را سراسری به include-تلگرام می‌ نوشت؛ اگر بعدش کاربر
    // از مسیر رایگان/سریع وصل می‌شد، مرورگر بیرون از تونل می‌ماند و آی‌پی ایران
    // دیده می‌شد. الان وضعیت واقعی کاربر در شروع اپ برمی‌گردد و کلیدهای موقت پاک
    // می‌شوند (نسخه‌های جدید دیگر اصلاً آن کلیدها را می‌نویسند).
    run {
        val legacyPrev = AppPrefs.prevSplitMode(context)
        if (legacyPrev.isNotBlank()) {
            AppPrefs.setSplitMode(context, legacyPrev)
            AppPrefs.setSplitApps(context, AppPrefs.prevSplitApps(context))
            AppPrefs.clearPrevSplit(context)
        }
    }

    var splitMode by remember { mutableStateOf(AppPrefs.splitMode(context)) }
    var splitApps by remember { mutableStateOf(AppPrefs.splitApps(context)) }
    var killSwitch by remember { mutableStateOf(AppPrefs.killSwitch(context)) }
    var autoConnect by remember { mutableStateOf(AppPrefs.autoConnect(context)) }
    var pingLive by remember { mutableStateOf(AppPrefs.pingLive(context)) }
    var blockQuic by remember { mutableStateOf(AppPrefs.blockQuic(context)) }

    // ── v2: محافظت اتصال + ضد-فیلترینگ + DNS ──
    var failover by remember { mutableStateOf(AppPrefs.failover(context)) }
    var autoReconn by remember { mutableStateOf(AppPrefs.autoReconnect(context)) }
    var stealth by remember { mutableStateOf(AppPrefs.stealth(context)) }
    var dnsMode by remember { mutableStateOf(AppPrefs.dnsMode(context)) }
    var dnsCustom by remember { mutableStateOf(AppPrefs.dnsCustom(context)) }
    // ── v2.7: موتور پیشرفته + گاردین + لیست سرورها ──
    var mux by remember { mutableStateOf(AppPrefs.mux(context)) }
    var proxyMode by remember { mutableStateOf(AppPrefs.proxyMode(context)) }
    var tetherOn by remember { mutableStateOf(AppPrefs.tetherOn(context)) }
    var socksPort by remember { mutableStateOf(AppPrefs.socksPort(context)) }
    var groupCountry by remember { mutableStateOf(AppPrefs.groupCountry(context)) }
    var sortMode by remember { mutableStateOf(AppPrefs.sortMode(context)) }
    var guardian by remember { mutableStateOf(AppPrefs.guardian(context)) }
    var blockIr by remember { mutableStateOf(AppPrefs.blockIr(context)) }
    var verState by remember { mutableStateOf<VerState>(VerState.Idle) }
    var batteryOff by remember {
        mutableStateOf(
            runCatching {
                val pm = context.getSystemService(android.os.PowerManager::class.java)
                pm != null && pm.isIgnoringBatteryOptimizations(context.packageName)
            }.getOrDefault(false)
        )
    }
    var favorites by remember { mutableStateOf(AppPrefs.favorites(context)) }

    // ── v2.17: حالت سریع + تایمر اتصال + نمودار سرعت زنده ──
    var profileMode by remember { mutableStateOf(AppPrefs.profileMode(context)) }
    var disconnectAfterMin by remember { mutableIntStateOf(AppPrefs.disconnectAfterMin(context)) }
    var autoConnectAt by remember { mutableStateOf(AppPrefs.autoConnectAt(context)) }
    val histDown = remember { mutableStateListOf<Long>() }
    val histUp = remember { mutableStateListOf<Long>() }
    var curDownBps by remember { mutableLongStateOf(0L) }
    var curUpBps by remember { mutableLongStateOf(0L) }

    // v2.17 — پشتیبان‌گیری/بازگردانی: SAF بدون مجوز ذخیره‌سازی؛ بعد از بازگردانی اپ
    // با یک مکث کوتاه از نو اجرا می‌شود تا همهٔ state از prefs تازه خوانده شود.
    fun uiToast(msg: String) {
        runCatching { android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show() }
    }
    val exportBackup = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = BackupManager.export(context, uri)
        uiToast(if (ok) t.backupOk else t.backupFailed)
    }
    val importBackup = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = BackupManager.restore(context, uri)
        uiToast(if (ok) t.backupRestored else t.backupFailed)
        if (ok) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching {
                    context.startActivity(
                        Intent(context, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    )
                }
                Runtime.getRuntime().exit(0)
            }, 450)
        }
    }

    // ── v2.9.7: fragment / قفل اپ / اشتراک / تست تک‌سرور ──
    var fragmentOn by remember { mutableStateOf(AppPrefs.fragment(context)) }
    var subAutoOn by remember { mutableStateOf(AppPrefs.subAuto(context)) }
    var bioLockOn by remember { mutableStateOf(AppPrefs.bioLock(context)) }
    var locked by remember { mutableStateOf(AppPrefs.bioLock(context)) }
    var showPassUnlock by remember { mutableStateOf(false) }
    var wentBg by remember { mutableStateOf(false) }
    var rowTesting by remember { mutableStateOf<Set<String>>(emptySet()) }
    var subInfo by remember { mutableStateOf<String?>(null) }
    var subUpdated by remember { mutableStateOf<String?>(null) }

    // v2.7: وضعیت باتری بعد از برگشت از صفحهٔ سیستم تازه شود
    // v2.8.1: وضعیت صفحهٔ نسخه هم بعد از برگشت از «اجازهٔ نصب» تازه شود —
    // بدون این، کاربر اجازه می‌دهد ولی دکمه «اجازهٔ نصب» می‌ماند تا خروج/ورود کامل.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            // v2.9.7: قفل اپ — برگشت از پس‌زمینه دوباره قفل می‌کند
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                wentBg = true
            }
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (bioLockOn && wentBg) {
                    wentBg = false
                    locked = true
                }
                batteryOff = runCatching {
                    val pm = context.getSystemService(android.os.PowerManager::class.java)
                    pm != null && pm.isIgnoringBatteryOptimizations(context.packageName)
                }.getOrDefault(batteryOff)
                if (verState is VerState.PermNeeded && Updater.canInstall(context)) {
                    val v = (verState as VerState.PermNeeded).version
                    verState = VerState.ReadyToInstall(v)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var adminCodes by remember { mutableStateOf<List<AdminCode>>(emptyList()) }
    // v2.1: پروکسی‌های تلگرام (پنل مدیر)
    var adminTgProxies by remember { mutableStateOf<List<TgProxy>>(emptyList()) }

    // ── v2: شیت‌های سرورها + کیف پول ──
    var speedOpen by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    // ── v2.1: شیت پروکسی تلگرام ──
    var tgOpen by remember { mutableStateOf(false) }
    var importBusy by remember { mutableStateOf(false) }
    var walletInfo by remember { mutableStateOf<WalletInfo?>(null) }
    var walletBusy by remember { mutableStateOf(false) }
    var refPrefill by remember { mutableStateOf("") }

    var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }

    var adminUnlocked by remember { mutableStateOf(false) }
    var adminNotices by remember { mutableStateOf<List<Notice>>(emptyList()) }
    var adminLatest by remember { mutableStateOf<AdminSettings?>(null) }
    var adminPass by remember { mutableStateOf(AppPrefs.adminPass(context)) }
    var premiumOv by remember { mutableStateOf(AppPrefs.premiumOv(context)) }
    // v2.1.1: پرچمِ بازنویسی‌شدهٔ کانفیگ‌ها (تغییر کشور بعد از ثبت)
    var countryOv by remember { mutableStateOf(AppPrefs.countryOv(context)) }
    var disabledOv by remember { mutableStateOf(AppPrefs.stringSet(context, "disabled_ov")) }
    var hiddenOv by remember { mutableStateOf(AppPrefs.stringSet(context, "hidden_ov")) }
    var blockRoot by remember { mutableStateOf(true) }

    // ── sync state (سرور مرجع نهایی است) ──
    var syncing by remember { mutableStateOf(false) }
    var syncOk by remember {
        mutableStateOf(if (AppPrefs.lastSyncAt(context) == 0L) null else AppPrefs.lastSyncOk(context))
    }
    var lastSyncAt by remember { mutableStateOf(AppPrefs.lastSyncAt(context)) }
    var payInfo by remember { mutableStateOf(PayInfo()) }
    var serverOrders by remember { mutableStateOf<List<RemoteOrder>>(emptyList()) }
    var serverDevices by remember { mutableStateOf<List<RemoteDevice>>(emptyList()) }
    var adminBusy by remember { mutableStateOf(false) }
    // v2.25 — پرچم‌های دسترس‌پذیری از سرور (پنل مدیر کنترل می‌کند) + خطای پنل
    var appMode by remember { mutableStateOf(AppPrefs.serverAppMode(context)) }
    var freeNetOn by remember { mutableStateOf(AppPrefs.serverFreeNet(context)) }
    var adminError by remember { mutableStateOf(false) }

    var plansReason by remember { mutableStateOf<String?>(null) }
    var showSetup by remember { mutableStateOf(false) }
    // v3.2 — شیت «تازه‌ها»: بعد از نصب نسخهٔ جدید، یک بار خلاصهٔ این نسخه
    var showWhatsNew by remember { mutableStateOf(false) }
    // v2.28 — هشدار صادقانهٔ «حالت پروکسی»: تونل ندارد و مرورگر با آی‌پی ایران می‌ماند
    var proxyModeWarn by remember { mutableStateOf(false) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastKey by remember { mutableLongStateOf(0L) }

    val premium = entitlement.plan != "free" && entitlement.expiresAt > System.currentTimeMillis()
    // v2.25 — حالت «همه‌چیز رایگان»: سرور همهٔ کانفیگ‌های فعال را می‌دهد و اپ
    // تمام UIهای فروش را مخفی می‌کند؛ کاربر هیچ ردی از VIP دیدن نمی‌کند.
    val freeAll = appMode == "free_all"
    val effectivePremium = premium || freeAll
    // v2.27 — در حالت «همه‌چیز رایگان» هیچ قفل آزمایشی/سهمیه‌ای معنا ندارد؛
    // دکمهٔ کانکت هرگز نباید کاربر را به شیت فروش بفرستد
    val trialLocked = if (freeAll) false else trialUsed || (!effectivePremium && usedGb >= FREE_QUOTA_GB)

    /** نوتیف سیستم — اعلان جدید در نوار وضعیت گوشی. */
    fun postNoticeNotification(unread: Int) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.createNotificationChannel(
                android.app.NotificationChannel("notices", "Mianboor", android.app.NotificationManager.IMPORTANCE_DEFAULT),
            )
            val fa = AppPrefs.lang(context) == "fa"
            val pi = android.app.PendingIntent.getActivity(
                context, 41, Intent(context, MainActivity::class.java),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            val notif = android.app.Notification.Builder(context, "notices")
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle("Mianboor")
                .setContentText(if (fa) "$unread اعلان جدید داری" else "You have $unread new notice(s)")
                .setContentIntent(pi)
                .setAutoCancel(true)
            nm.notify(4101, notif.build())
        } catch (t: Throwable) {
        }
    }

    /**
     * v2.13.1 — نوتیف سیستم برای «نسخهٔ جدید». قبلاً هیچ نوتیفی برای نسخهٔ جدید
     * فرستاده نمی‌شد و تنها راه دیدن آن، بنر کوچک خانه بود (که با یک سنک ناموفق
     * یا لمس «بعداً» برای همیشه غیب می‌شد) — ریشهٔ «از نسخهٔ ۲.۱۳ خبری نشد».
     * لمس نوتیف → صفحهٔ نسخه با دکمهٔ دانلود/نصب.
     */
    fun postUpdateNotification(version: String) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    android.app.NotificationChannel(
                        "updates",
                        if (AppPrefs.lang(context) == "fa") "به‌روزرسانی" else "Updates",
                        android.app.NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            }
            val fa = AppPrefs.lang(context) == "fa"
            val open = Intent(context, MainActivity::class.java)
                .putExtra("open_version", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = android.app.PendingIntent.getActivity(
                context, 42, open,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            val notif = android.app.Notification.Builder(context, "updates")
                .setSmallIcon(R.drawable.ic_git_branch)
                .setContentTitle("Mianboor")
                .setContentText(
                    if (fa) "نسخهٔ جدید $version آماده است — برای نصب بزن"
                    else "Version $version is ready — tap to install",
                )
                .setContentIntent(pi)
                .setAutoCancel(true)
            nm.notify(4102, notif.build())
        } catch (t: Throwable) {
        }
    }

    /**
     * v2.13.1 — مغز تشخیص «نسخهٔ جدید». همهٔ مسیرها (سنک، چکر دوره‌ای، صفحهٔ نسخه) از همین
     * رد می‌شوند تا رفتار یکسان باشد: بنر خانه + لینک دانلود مطلق + نوتیف سیستم (هر نسخه فقط یک‌بار).
     */
    fun handleNewerRelease(version: String, apkUrl: String) {
        Updater.latestVersionHint = version
        val u = apkUrl.trim()
        if (u.startsWith("/")) {
            val base = AppPrefs.serverUrl(context).trim().trimEnd('/')
            if (base.startsWith("http")) AppPrefs.setLatestUpdateUrl(context, base + u)
        } else if (u.isNotBlank()) {
            AppPrefs.setLatestUpdateUrl(context, u)
        }
        if (updateTag != version) updateTag = version
        if (AppPrefs.notifiedLatestName(context) != version) {
            AppPrefs.setNotifiedLatestName(context, version)
            postUpdateNotification(version)
        }
    }

    /** گرفتن اعلان‌ها از سرور: کش محلی + پاپ‌آپ جدید + نوتیف سیستم.
     *  لیست سرور مرجع است و کش گوشی را کامل جایگزین می‌کند — یعنی حذف یک اعلان از
     *  پنل مدیر، تا اولین سینک بعدی از روی گوشی کاربر هم پاک می‌شود. فقط جوابِ
     *  موفقِ سرور کش را جایگزین می‌کند (شکست شبکه = کش محلی دست‌نخورده). */
    fun refreshNotices() {
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        val dev = deviceId
        if (!url.startsWith("http") || token.isBlank() || dev.isBlank()) return
        scope.launch(Dispatchers.IO) {
            // v2.28 — وقتی سرور جواب نمی‌دهد (ایران بدون VPN)، اسنپ‌شات عمومی
            // اعلان‌ها را می‌آورد تا صندوق/پاپ‌آپ/نوتیف زنده می‌مانند. خوانده‌شدن‌های
            // محلی حفظ می‌شوند تا شمارندهٔ نخوانده‌ها غلط از آب درنیاید.
            val snapFallback = runCatching {
                val s = Snapshot.notices(context)
                if (s.isEmpty()) null
                else {
                    val readIds = AppPrefs.noticesCache(context).filter { it.read }.map { it.id }.toSet()
                    s.map { if (it.id in readIds) it.copy(read = true) else it }
                }
            }.getOrNull()
            val fresh = MianboorApi.noticesOrNull(url, token, dev, if (premium) "premium" else "free")
                ?: snapFallback
                ?: return@launch // شبکه/سرور جواب نداد و پشتیبانی هم نبود — کش محلی دست‌نخورده می‌ماند
            val beforeUnread = AppPrefs.noticesCache(context).count { !it.read }
            val unread = fresh.count { !it.read }
            AppPrefs.setNoticesCache(context, fresh)
            withContext(Dispatchers.Main) {
                notices = fresh
                val seen = AppPrefs.popupSeen(context)
                if (popupNotice == null) {
                    fresh.firstOrNull { it.channels.contains("popup") && !it.read && it.id !in seen }?.let { pn ->
                        popupNotice = pn
                        AppPrefs.addPopupSeen(context, pn.id)
                    }
                }
                if (unread > beforeUnread) {
                    // v2.32.1 — ضدتکرار واقعی: فقط اعلان‌هایی که تا حالا نوتیف
                    // نگرفته‌اند نوتیف می‌گیرند. مقایسهٔ صرف شمارنده بین دو منبع
                    // ناهمگون (سرور زنده ↔ اسنپ‌شات) بود که نوتیف را پشت‌سرهم
                    // می‌فرستاد — دقیقاً گزارشِ «پاک می‌کنم، چند ثانیه بعد دوباره میاد»
                    val unseenIds = fresh.filter { !it.read && it.id !in AppPrefs.sysNotifiedNotices(context) }
                        .map { it.id }
                    if (unseenIds.isNotEmpty()) {
                        AppPrefs.addSysNotifiedNotices(context, unseenIds)
                        postNoticeNotification(unseenIds.size)
                    }
                }
            }
        }
    }

    /**
     * v2.8: به‌روزرسانی کاملاً داخل اپ — بدون مرورگر و بدون لینک بیرونی.
     * چرخه: check (اول سرور خودمان، بعد گیت‌هاب) → Available → download (با درصد،
     * اول از سرور خودمان چون گیت‌هاب در ایران فیلتر است) → ReadyToInstall → نصب session.
     */
    fun checkForUpdate() {
        verState = VerState.Checking
        scope.launch(Dispatchers.IO) {
            val rel = Updater.checkLatest(AppPrefs.serverUrl(context), AppPrefs.latestUpdateUrl(context), context)
            if (rel != null) Updater.latestVersionHint = rel.version
            withContext(Dispatchers.Main) {
                verState = when {
                    rel == null -> VerState.CheckFailed
                    Updater.isNewer(rel.version, BuildConfig.VERSION_NAME) -> VerState.Available(rel.version, rel.sizeBytes)
                    else -> VerState.UpToDate
                }
                // v2.13.1: مسیر یکسان برای بنر + نوتیف — مثل بقیهٔ مسیرهای تشخیص
                if (rel != null) {
                    if (Updater.isNewer(rel.version, BuildConfig.VERSION_NAME)) {
                        handleNewerRelease(rel.version, rel.apkUrl)
                    } else {
                        AppPrefs.setLatestUpdateUrl(context, rel.apkUrl)
                    }
                }
            }
        }
    }

    fun downloadUpdate() {
        var url = AppPrefs.latestUpdateUrl(context)
        // v2.13.1: اگر لینک ذخیره‌شده خالی است، از روی نسخهٔ شناخته‌شده لینک پروکسی
        // سرور خودمان ساخته می‌شود — «بروزرسانی نمیشه» نباید به‌خاطر لینک خالی باشد.
        if (url.isBlank()) {
            val hintVer = (verState as? VerState.Available)?.version ?: Updater.latestVersionHint
            val base = AppPrefs.serverUrl(context).trim().trimEnd('/')
            if (hintVer != null && base.startsWith("http")) {
                url = "$base/api/client/update/download?v=$hintVer"
                AppPrefs.setLatestUpdateUrl(context, url)
            }
        }
        if (url.isBlank()) { verState = VerState.CheckFailed; return }
        // v2.9: نسخهٔ جدید و حجم فایل را از وضعیت فعلی می‌گیریم تا UI همان را نشان دهد
        val av = verState as? VerState.Available
        val ver = av?.version ?: Updater.latestVersionHint ?: BuildConfig.VERSION_NAME
        val size = av?.sizeBytes ?: -1L
        verState = VerState.Downloading(0, ver, size, 0)
        scope.launch(Dispatchers.IO) {
            runCatching {
                Updater.download(context, url, AppPrefs.serverUrl(context)) { pct, done, total ->
                    scope.launch(Dispatchers.Main) {
                        if (verState is VerState.Downloading) {
                            verState = VerState.Downloading(pct, ver, if (total > 0) total else size, done)
                        }
                    }
                }
            }.onSuccess {
                withContext(Dispatchers.Main) {
                    verState = if (Updater.canInstall(context)) VerState.ReadyToInstall(ver) else VerState.PermNeeded(ver)
                }
            }.onFailure {
                withContext(Dispatchers.Main) { verState = VerState.CheckFailed }
            }
        }
    }

    fun requestInstallPerm() {
        Updater.requestInstallPermission(context)
    }

    /** OTA قدیمی — برای سازگاری بنر خانه؛ حالا مسیر داخل-اپی را صدا می‌زند. */
    fun downloadAndInstallUpdate() {
        checkForUpdate()
        screen = Screen.VERSION
    }

    fun toast(msg: String) {
        toastMsg = msg
        toastKey = System.currentTimeMillis()
    }

    // v2.8.1: بعد از تعریف toast — توابع محلی ترتیبی‌اند
    fun installUpdate() {
        // v2.9: اگر APK روی گوشی کهنه باشد (نسخهٔ قبلی/همان فعلی — دقیقاً چیزی که
        // کاربر به‌عنوان «نسخهٔ قبلی» گزارش کرد)، اول دوباره دانلود می‌شود تا حتماً
        // نسخهٔ جدید نصب شود؛ نمایش شمارهٔ نسخهٔ درست هم در صفحهٔ نسخه انجام می‌شود.
        if (Updater.apkIsStale(context)) {
            toast(t.verStaleRe)
            downloadUpdate()
            return
        }
        val ok = Updater.installDownloaded(context)
        if (!ok) {
            // در ReadyToInstall بمان تا کاربر دوباره تلاش کند — CheckFailed گمراه‌کننده بود
            if (verState !is VerState.ReadyToInstall) {
                verState = VerState.ReadyToInstall(
                    (verState as? VerState.ReadyToInstall)?.version
                        ?: Updater.latestVersionHint ?: BuildConfig.VERSION_NAME,
                )
            }
            toast(if (lang == Lang.FA) "شروع نصب نشد — یک بار دیگر تلاش کن" else "Couldn’t start the install — try again")
        }
    }

    // v2.9: ورود به صفحهٔ نسخه = بررسی خودکار (مثل دمو)
    LaunchedEffect(screen) {
        if (screen == Screen.VERSION && verState is VerState.Idle) checkForUpdate()
    }

    LaunchedEffect(toastKey) {
        if (toastKey > 0) {
            delay(2800)
            toastMsg = null
        }
    }

    // ── config merging ──
    fun rebuildConfigs() {
        val cached = AppPrefs.serverCache(context)
        // v2.9.7: کانفیگ‌های اشتراک هم با پیشوند loc: می‌آیند (idهای S<index> پایدارند)
        val locals = AppPrefs.localConfigs(context) + AppPrefs.subConfigs(context)
        val list = buildList {
            cached.forEach { cc ->
                val parsed = XrayConfigBuilder.parseLink(cc.link, cc.name, cc.country) ?: return@forEach
                val key = "srv:${cc.id}"
                if (key in hiddenOv) return@forEach
                add(
                    ConfigItem(
                        key = key, name = cc.name,
                        // پرچمِ تغییرشده از پنل مدیر مقدم بر کشورِ سرور است
                        country = countryOv[key] ?: cc.country,
                        protocol = parsed.protocol, host = parsed.host, port = parsed.port,
                        ping = 90, premium = premiumOv[key] ?: cc.premium,
                        enabled = cc.active && key !in disabledOv, link = cc.link, local = false,
                    ),
                )
            }
            locals.forEach { lc ->
                val parsed = XrayConfigBuilder.parseLink(lc.link, lc.name, lc.country) ?: return@forEach
                val key = "loc:${lc.id}"
                add(
                    ConfigItem(
                        key = key, name = lc.name,
                        country = countryOv[key] ?: lc.country,
                        protocol = parsed.protocol, host = parsed.host, port = parsed.port,
                        ping = 90, premium = premiumOv[key] ?: lc.premium,
                        enabled = lc.enabled, link = lc.link, local = true,
                    ),
                )
            }
        }
        configs = list
    }

    /**
     * Sync از سرور — مرجع نهایی:
     *  - کانفیگ‌های مجاز این دستگاه (بر اساس پرمیوم بودنش روی سرور) کش می‌شود
     *  - وضعیت پرمیوم دستگاه از سرور خوانده و اعمال می‌شود (مدیر از پنل، دستگاه را پرمیوم کرده)
     *  - اطلاعات کارت‌به‌کارت برای صفحه خرید می‌آید
     *  - دستگاه روی سرور ثبت/به‌روز می‌شود (برای تب Users پنل مدیر)
     *  - دستگاه مدیر (با کلید سرور): علاوه بر این، لیست کامل مدیریتی را می‌گیرد
     */
    fun refreshRemote(onDone: (Boolean) -> Unit = {}) {
        if (!AppPrefs.isConfigured(context)) {
            onDone(false)
            return
        }
        if (syncing) {
            onDone(false)
            return
        }
        syncing = true
        scope.launch(Dispatchers.IO) {
            runCatching {
                val url = AppPrefs.serverUrl(context)
                val key = AppPrefs.adminServerKey(context)
                val hint = if (premium) "premium" else "free"
                var result = MianboorApi.sync(url, AppPrefs.clientToken(context), deviceId, hint)
                if (key.isNotBlank()) {
                    // دستگاه مدیر: لیست کامل (شامل غیرفعال‌ها) برای مدیریت —
                    // اگر سرور قدیمی است و کلید را نمی‌شناسد، sync عادی ادامه می‌یابد
                    val managed = runCatching {
                        MianboorApi.adminListConfigsAny(url, key, AppPrefs.adminServerPass(context))
                    }.getOrDefault(emptyList())
                    if (managed.isNotEmpty()) result = result.copy(configs = managed)
                }
                val newPremium = result.plan != null &&
                    result.plan == "premium" &&
                    result.premiumUntil > System.currentTimeMillis()
                withContext(Dispatchers.Main) {
                    // سرور مرجع است — فقط وقتی سرور جدید (plan != null) جواب داده
                    if (result.plan != null) {
                        if (entitlement.plan == "free" && newPremium) {
                            toast(t.orderApprovedToast)
                        }
                        entitlement =
                            if (newPremium) Entitlement("premium", result.premiumUntil)
                            else Entitlement("free", 0L)
                        AppPrefs.setPlan(context, entitlement.plan, entitlement.expiresAt)
                    }
                    payInfo = result.pay
                    AppPrefs.setServerCache(
                        context,
                        result.configs.map {
                            AppPrefs.CachedConfig(it.id, it.name, it.country, it.link, it.premium, it.active)
                        },
                    )
                    AppPrefs.setSyncStatus(context, true)
                    AppPrefs.setSyncError(context, "")
                    AppPrefs.setServerBuild(context, result.serverBuild ?: "")
                    // v2.24 — اثر وضعیت توزیع ذخیره می‌شود؛ پایش سبک هر ۳۰ ثانیه
                    // فقط وقتی این اثر عوض شده باشد سنک کامل می‌گیرد
                    if (result.rev.isNotBlank()) AppPrefs.setServerRev(context, result.rev)
                    // v2.25 — پرچم‌های دسترس‌پذیری ذخیره و اعمال می‌شوند
                    if (result.appMode != AppPrefs.serverAppMode(context)) {
                        AppPrefs.setServerAppMode(context, result.appMode)
                        appMode = result.appMode
                    }
                    if (result.freeNet != AppPrefs.serverFreeNet(context)) {
                        AppPrefs.setServerFreeNet(context, result.freeNet)
                        freeNetOn = result.freeNet
                    }
                    // نسخهٔ جدید اعلام‌شده از سرور — اولویت با سرور، گیت‌هاب فقط fallback
                    // v2.13.1: حالا نوتیف سیستم هم می‌فرستد (یک‌بار برای هر نسخه)
                    if (result.latestCode > BuildConfig.VERSION_CODE) {
                        handleNewerRelease(
                            result.latestName ?: "v${result.latestCode}",
                            result.latestUrl ?: "",
                        )
                    }
                    syncOk = true
                    lastSyncAt = System.currentTimeMillis()
                    // plan == null یعنی سرور قدیمی — بنر هشدار در پنل مدیر نشان داده می‌شود
                    serverOld = result.plan == null
                    rebuildConfigs()
                    refreshNotices()
                    onDone(true)
                    // سفارش‌های ارسال‌نشدهٔ قبلی را دوباره بفرست
                    val unsent = AppPrefs.unsentOrders(context)
                    if (unsent.length() > 0) {
                        scope.launch(Dispatchers.IO) {
                            val keep = org.json.JSONArray()
                            for (i in 0 until unsent.length()) {
                                val o = unsent.optJSONObject(i) ?: continue
                                val okId = runCatching {
                                    MianboorApi.submitOrder(
                                        AppPrefs.serverUrl(context), AppPrefs.clientToken(context), deviceId,
                                        o.optString("plan"), o.optString("via"),
                                    )
                                }.getOrNull()
                                if (okId == null) keep.put(o)
                            }
                            AppPrefs.setUnsentOrders(context, keep)
                        }
                    }
                }
            }.onFailure {
                withContext(Dispatchers.Main) {
                    AppPrefs.setSyncStatus(context, false)
                    // v2.21: پیام خطای همگام‌سازی گویا — مدیر/کاربر می‌فهمد مشکل چیست:
                    // 401 = توکن اپ با سرور نمی‌خواند؛ خطای شبکه = دامنه در دسترس نیست
                    val raw = it.message ?: it.javaClass.simpleName
                    val fa = AppPrefs.lang(context) == "fa"
                    val friendly = when {
                        raw.contains("نامعتبر") ->
                            if (fa) "توکن اپ با سرور نمی‌خواند (۴۰۱) — از صفحهٔ نسخه، اپ را به‌روز کن"
                            else "App token rejected by server (401) — update the app from the Version screen"
                        it is java.net.UnknownHostException || raw.contains("Unable to resolve") ->
                            if (fa) "دامنهٔ سرور پیدا نشد — احتمالاً مسدود است؛ با اینترنت دیگر یا VPN روشن امتحان کن"
                            else "Server domain unreachable — try another network or with VPN on"
                        raw.contains("timeout", ignoreCase = true) ->
                            if (fa) "پاسخ سرور کُند بود — دوباره امتحان کن"
                            else "Server timed out — try again"
                        else -> raw
                    }
                    AppPrefs.setSyncError(context, friendly)
                    syncOk = false
                    lastSyncAt = System.currentTimeMillis()
                    onDone(false)
                }
                // v2.28 — پشتیبان «ایران بدون VPN»: سنکِ مستقیم/پل نشد، اما اسنپ‌شات
                // (سرور خودمان ← آینه‌های jsDelivr ← کش ← باندل APK) کانفیگ‌های
                // رایگان را می‌آورد تا لیست کاربر هرگز خالی نماند. هیچ عدد یا
                // وضعیت ساختگی‌ای نیست؛ فقط دادهٔ عمومی واقعی. پرمیوم/پلن از این
                // مسیر دست نمی‌خورد — همان وضعیت محلی باقی می‌ماند.
                runCatching {
                    Snapshot.ensureFresh(context, AppPrefs.serverUrl(context))
                    val snap = Snapshot.freeConfigs(context)
                    if (snap.isNotEmpty()) {
                        AppPrefs.setServerCache(
                            context,
                            snap.map {
                                AppPrefs.CachedConfig(it.id, it.name, it.country, it.link, it.premium, it.active)
                            },
                        )
                        withContext(Dispatchers.Main) { rebuildConfigs() }
                    }
                }
            }
            withContext(Dispatchers.Main) { syncing = false }
        }
    }

    // ── دعوت دوستان (رفرال) ──
    var refInfo by remember { mutableStateOf<RefInfo?>(null) }
    var refBusy by remember { mutableStateOf(false) }

    fun loadReferral() {
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        if (!url.startsWith("http") || token.isBlank() || deviceId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val info = runCatching { MianboorApi.referralInfo(url, token, deviceId) }.getOrNull()
            withContext(Dispatchers.Main) { refInfo = info }
        }
    }

    fun registerReferralCode(code: String) {
        if (refBusy) return
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        if (!url.startsWith("http") || token.isBlank()) {
            toast(t.refOffline)
            return
        }
        refBusy = true
        scope.launch(Dispatchers.IO) {
            val err = runCatching { MianboorApi.referralRegister(url, token, deviceId, code) }.getOrDefault("error")
            withContext(Dispatchers.Main) {
                refBusy = false
                when (err) {
                    null -> {
                        toast(t.refOk)
                        loadReferral()
                    }
                    "already referred" -> toast(t.refAlready)
                    "self code" -> toast(t.refSelf)
                    "code not found" -> toast(t.refBad)
                    else -> toast(t.refOffline)
                }
            }
        }
    }

    fun claimRefGift() {
        if (refBusy) return
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        if (!url.startsWith("http") || token.isBlank()) {
            toast(t.refOffline)
            return
        }
        refBusy = true
        scope.launch(Dispatchers.IO) {
            val claimed = runCatching { MianboorApi.referralClaim(url, token, deviceId) }.getOrNull()
            withContext(Dispatchers.Main) {
                refBusy = false
                if (claimed != null) {
                    toast(t.claimedOk(claimed))
                    loadReferral()
                    scope.launch(Dispatchers.IO) { refreshRemote() }
                } else {
                    toast(t.refOffline)
                }
            }
        }
    }

    // ── v2: دیپ‌لینک دعوت — mianboor://ref/CODE از صفحهٔ فرود /r/ ──
    LaunchedEffect(Unit) {
        VpnState.pendingRefCode.collect { code ->
            if (!code.isNullOrBlank()) {
                refPrefill = code
                screen = Screen.REFERRAL
                VpnState.pendingRefCode.value = null
            }
        }
    }

    // ── v2: کیف پول ──
    fun loadWallet() {
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        if (!url.startsWith("http") || token.isBlank() || deviceId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val info = runCatching { MianboorApi.walletInfo(url, token, deviceId) }.getOrNull()
            withContext(Dispatchers.Main) { walletInfo = info }
        }
    }

    fun redeemWallet(code: String) {
        if (walletBusy) return
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        if (!url.startsWith("http") || token.isBlank()) {
            toast(t.walletOff)
            return
        }
        walletBusy = true
        scope.launch(Dispatchers.IO) {
            val amount = runCatching { MianboorApi.walletRedeem(url, token, deviceId, code) }.getOrNull()
            withContext(Dispatchers.Main) {
                walletBusy = false
                if (amount != null) {
                    toast(fmtToman(amount) + t.walletRedeemOk)
                    loadWallet()
                } else {
                    toast(t.walletRedeemBad)
                }
            }
        }
    }

    fun payWithWallet(plan: String, promo: String?) {
        if (walletBusy) return
        val url = AppPrefs.serverUrl(context)
        val token = AppPrefs.clientToken(context)
        if (!url.startsWith("http") || token.isBlank()) {
            toast(t.walletOff)
            return
        }
        walletBusy = true
        scope.launch(Dispatchers.IO) {
            val res = runCatching { MianboorApi.walletPay(url, token, deviceId, plan, promo) }.getOrNull()
            withContext(Dispatchers.Main) {
                walletBusy = false
                if (res != null) {
                    entitlement = Entitlement("premium", res.first)
                    AppPrefs.setPlan(context, "premium", res.first)
                    plansReason = null
                    toast(t.walletPayOk)
                    loadWallet()
                    scope.launch(Dispatchers.IO) { refreshRemote() }
                } else {
                    toast(t.walletPayLow)
                }
            }
        }
    }

    // ── v2: ورود کانفیگ — لینک اشتراکی/اشتراک/QR ──
    fun addLocalServer(name: String, country: String, link: String) {
        AppPrefs.addLocalConfig(context, name, country, link, false)
        rebuildConfigs()
        importOpen = false
        toast(t.importAdded)
    }

    // ── v2.9.7: اشتراک — ذخیرهٔ URL + آپدیت خودکار/دستی ──
    // کانفیگ‌های اشتراک جدا از ورود دستی ذخیره می‌شوند تا آپدیت، دستی‌ها را خراب نکند.
    fun parseSubLinks(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val raw = text.trim()
        val decoded = try {
            String(android.util.Base64.decode(raw, android.util.Base64.DEFAULT), Charsets.UTF_8)
        } catch (t: Throwable) { raw }
        return decoded.lines()
            .map { it.trim() }
            .filter { it.startsWith("vmess://") || it.startsWith("vless://") || it.startsWith("trojan://") || it.startsWith("ss://") }
            .distinct()
            .take(40)
    }

    fun updateSubInfo() {
        val url = AppPrefs.subUrl(context)
        if (url.isBlank()) {
            subInfo = null
            subUpdated = null
        } else {
            subInfo = t.subStatusLine(AppPrefs.subConfigs(context).size)
            val mins = ((System.currentTimeMillis() - AppPrefs.subLastAt(context)) / 60_000L).coerceAtLeast(0L)
            subUpdated = if (mins < 1) t.subUpdatedAgo(if (lang == Lang.FA) "<۱" else "<1")
            else t.subUpdatedAgo(mins.toString())
        }
    }

    fun applySubscription(links: List<String>, url: String, auto: Boolean, closeSheet: Boolean) {
        val subs = buildList {
            links.forEachIndexed { i, link ->
                val parsed = XrayConfigBuilder.parseLink(link, t.importDefaultName, "de")
                if (parsed != null) {
                    add(
                        AppPrefs.LocalConfig(
                            id = "S$i", name = parsed.name,
                            country = parsed.country.ifBlank { "de" },
                            link = link, premium = false, enabled = true,
                        )
                    )
                }
            }
        }
        AppPrefs.setSubConfigs(context, subs)
        AppPrefs.setSubUrl(context, url)
        AppPrefs.setSubLastAt(context, System.currentTimeMillis())
        rebuildConfigs()
        updateSubInfo()
        if (closeSheet) importOpen = false
        if (!auto) toast(t.importSubOk)
    }

    fun fetchSubscription(url: String) {
        importBusy = true
        scope.launch(Dispatchers.IO) {
            val links = runCatching { parseSubLinks(MianboorApi.fetchText(url)) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                importBusy = false
                if (links.isEmpty()) {
                    toast(t.importSubFail)
                } else {
                    applySubscription(links, url, auto = false, closeSheet = true)
                }
            }
        }
    }

    /** آپدیت اشتراک ذخیره‌شده — auto: بی‌صدا، فقط در صورت موفقیت لیست عوض می‌شود. */
    fun refreshSubscription(auto: Boolean) {
        val url = AppPrefs.subUrl(context)
        if (url.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val links = runCatching { parseSubLinks(MianboorApi.fetchText(url)) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                if (links.isNotEmpty()) {
                    applySubscription(links, url, auto = auto, closeSheet = false)
                } else if (!auto) {
                    toast(t.importSubFail)
                }
            }
        }
    }

    fun removeSubscription() {
        AppPrefs.setSubConfigs(context, emptyList())
        AppPrefs.setSubUrl(context, "")
        AppPrefs.setSubLastAt(context, 0L)
        rebuildConfigs()
        updateSubInfo()
        toast(t.subRemoved)
    }

    val qrLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        // zxing-embedded CaptureActivity نتیجه را در SCAN_RESULT برمی‌گرداند
        val content = res.data?.getStringExtra("SCAN_RESULT")
        if (!content.isNullOrBlank()) {
            val parsed = XrayConfigBuilder.parseLink(content.trim(), t.importDefaultName, "de")
            if (parsed == null) {
                toast(t.importInvalid)
            } else {
                addLocalServer(parsed.name, parsed.country.ifBlank { "de" }, content.trim())
            }
        }
    }

    fun scanQr() {
        val scan = Intent("com.google.zxing.client.android.SCAN")
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("SCAN_FORMATS", "QR_CODE")
            .putExtra("PROMPT_MESSAGE", t.qrPrompt)
        qrLauncher.launch(scan)
    }

    // ── v2: کدهای هدیه/تخفیف (پنل مدیر) ──
    fun loadAdminCodes() {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val list = runCatching { MianboorApi.adminCodes(url, key) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) { adminCodes = list }
        }
    }

    fun createCode(type: String, amount: Long, percent: Int, code: String) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val created = runCatching { MianboorApi.adminCreateCode(url, key, type, amount, percent, code) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (created != null) toast(t.codesCreated + created)
                loadAdminCodes()
            }
        }
    }

    fun deleteCode(type: String, code: String) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            runCatching { MianboorApi.adminDeleteCode(url, key, type, code) }
            withContext(Dispatchers.Main) { loadAdminCodes() }
        }
    }

    // ── v2.1: پروکسی‌های تلگرام (پنل مدیر) ──
    fun loadAdminTgProxies() {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val list = runCatching { MianboorApi.adminListTgProxies(url, key) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) { adminTgProxies = list }
        }
    }

    fun addAdminTgProxy(link: String, title: String) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        val fa = AppPrefs.lang(context) == "fa"
        // v2.21: کلید خالی قبلاً بی‌صدا return می‌شد و انگار «هیچی نشد» — حالا پیام روشن
        if (!url.startsWith("http")) {
            toast(if (fa) "آدرس سرور تنظیم نیست" else "Server URL not set")
            return
        }
        if (key.isBlank()) {
            toast(
                if (fa) "کلید سرور تنظیم نیست — اول در تب Server پنل مدیر ذخیره‌اش کن"
                else "No server key — save it first in Admin › Server tab"
            )
            return
        }
        scope.launch(Dispatchers.IO) {
            // پیام دقیق سرور گرفته می‌شود — مثلا «لینک پروکسی نامعتبر است»
            // v2.27 — دو تلاش با فاصله؛ اولی مستقیم، در شکست شبکه بعدی از پل می‌رود؛
            // موفقیت با break واقعی قطع می‌شود — POST دوباره یعنی پروکسی تکراری!
            var srvErr = ""
            var created: TgProxy? = null
            for (attempt in 0 until 2) {
                created = runCatching {
                    MianboorApi.adminAddTgProxy(url, key, link, title) { e -> srvErr = e }
                }.getOrNull()
                if (created != null) break
                if (attempt < 1) kotlinx.coroutines.delay(1500)
            }
            withContext(Dispatchers.Main) {
                when {
                    created != null -> toast(if (fa) "پروکسی اضافه شد" else "Proxy added")
                    srvErr.isNotBlank() -> toast(srvErr)
                    else -> toast(
                        if (fa) "افزودن ناموفق بود — لینک را چک کن" else "Add failed — check the link",
                    )
                }
                loadAdminTgProxies()
            }
        }
    }

    /** v2.1.1: تغییر پرچم پروکسی تلگرام از پنل مدیر (PATCH سرور + همین لحظه در لیست). */
    fun changeTgProxyFlag(id: String, cc: String) {
        adminTgProxies = adminTgProxies.map {
            if (it.id == id) it.copy(country = cc) else it
        }
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val ok = runCatching { MianboorApi.adminPatchTgProxy(url, key, id, cc) }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                val fa = AppPrefs.lang(context) == "fa"
                if (!ok) toast(if (fa) "تغییر پرچم ناموفق بود" else "Flag change failed")
            }
        }
    }

    /** v2.1.1: تغییر پرچم کانفیگ از پنل مدیر — سروری و محلی + بازنویسی محلی برای نمایش فوری. */
    fun changeConfigFlag(key: String, cc: String) {
        countryOv = countryOv + (key to cc)
        AppPrefs.setCountryOv(context, countryOv)
        rebuildConfigs()
        if (key.startsWith("srv:")) {
            val url = AppPrefs.serverUrl(context)
            val srvKey = AppPrefs.adminServerKey(context)
            if (!url.startsWith("http") || srvKey.isBlank()) return
            scope.launch(Dispatchers.IO) {
                // کشور واقعی روی سرور هم عوض می‌شود تا همهٔ گوشی‌ها بگیرندش
                runCatching {
                    MianboorApi.adminPatchConfig(url, srvKey, key.removePrefix("srv:"), JSONObject().put("country", cc))
                }
            }
        } else {
            // کانفیگ محلی — مستقیم در حافظهٔ دستگاه اصلاح می‌شود
            val id = key.removePrefix("loc:")
            AppPrefs.setLocalConfigs(
                context,
                AppPrefs.localConfigs(context).map { if (it.id == id) it.copy(country = cc) else it },
            )
        }
    }

    fun deleteAdminTgProxy(id: String) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            runCatching { MianboorApi.adminDeleteTgProxy(url, key, id) }
            withContext(Dispatchers.Main) { loadAdminTgProxies() }
        }
    }

    /** بارگذاری داده‌های پنل مدیر از سرور (سفارش‌ها + دستگاه‌ها).
     *  v2.25 — همهٔ درخواست‌ها موازی (قبلاً پشت‌سرهم بود و روی سرورِ سرد
     *  تا ~۱ دقیقه طول می‌کشید و پنل خالی می‌ماند) + هر کدام یک‌بار تلاش
     *  دوباره. اگر همه ناموفق بود، پنل به‌جای «خالیِ بی‌دلیل» یک نوار
     *  خطای صادقانه با دکمهٔ تلاش دوباره نشان می‌دهد. */
    fun loadAdminData() {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        adminBusy = true
        adminError = false
        scope.launch(Dispatchers.IO) {
            // یک‌بار تلاش دوباره با فاصلهٔ ۱٫۵ ثانیه — سرورِ سرد معمولاً بار دوم جواب می‌دهد
            suspend fun <T> fetch(f: () -> T): T? {
                repeat(2) { attempt ->
                    runCatching { return f() }
                    if (attempt == 0) delay(1500)
                }
                return null
            }
            // همهٔ درخواست‌ها هم‌زمان شروع می‌شوند — سرد بودن سرور دیگر ۶ برابر
            // طول نمی‌کشد؛ بدترین حالت = کندترین درخواست، نه مجموع همه
            var orders: List<RemoteOrder>? = null
            var devices: List<RemoteDevice>? = null
            var noticesList: List<Notice>? = null
            var codesList: List<AdminCode>? = null
            var tgList: List<TgProxy>? = null
            var settings: AdminSettings? = null
            coroutineScope {
                val o = async { fetch { MianboorApi.adminListOrders(url, key) } }
                val d = async { fetch { MianboorApi.adminListDevices(url, key) } }
                val n = async { fetch { MianboorApi.adminNotices(url, key) } }
                val c = async { fetch { MianboorApi.adminCodes(url, key) } }
                val g = async { fetch { MianboorApi.adminListTgProxies(url, key) } }
                val s = async { fetch { MianboorApi.adminGetSettings(url, key) } }
                orders = o.await()
                devices = d.await()
                noticesList = n.await()
                codesList = c.await()
                tgList = g.await()
                settings = s.await()
            }
            val allEmpty = orders == null && devices == null && noticesList == null &&
                codesList == null && tgList == null && settings == null
            withContext(Dispatchers.Main) {
                serverOrders = orders ?: emptyList()
                serverDevices = devices ?: emptyList()
                adminNotices = noticesList ?: emptyList()
                adminLatest = settings
                adminCodes = codesList ?: emptyList()
                adminTgProxies = tgList ?: emptyList()
                adminBusy = false
                adminError = allEmpty
                // پرچم‌های واقعی سرور هم با همین GET به‌روز می‌شوند تا سوئیچ‌ها
                // همیشه مقدار واقعی را نشان دهند
                settings?.appMode?.takeIf { it != AppPrefs.serverAppMode(context) }?.let {
                    AppPrefs.setServerAppMode(context, it)
                    appMode = it
                }
                settings?.freeNet?.let {
                    if (it != AppPrefs.serverFreeNet(context)) {
                        AppPrefs.setServerFreeNet(context, it)
                        freeNetOn = it
                    }
                }
                val pending = (orders ?: emptyList()).count { it.status == "pending" }
                if (pending > 0) toast(t.pendingOrders(pending))
            }
        }
    }

    /** Best-effort server-side admin change (toggle/delete/premium). */
    fun serverAdminSync(id: String, body: JSONObject? = null, delete: Boolean = false) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (!url.startsWith("http") || key.isBlank()) return
        scope.launch(Dispatchers.IO) {
            // v2.27 — دو تلاش با فاصله تا تغییرات پنل روی اپراتورهای ایران هم می‌نشیند؛
            // موفقی اولین تلاش با break واقعی قطع می‌شود (PATCH دوباره = چرخش rev بیهوده)
            for (attempt in 0 until 2) {
                val ok = runCatching {
                    if (delete) MianboorApi.adminDeleteConfig(url, key, id)
                    else MianboorApi.adminPatchConfig(url, key, id, body ?: JSONObject())
                }.getOrDefault(false)
                if (ok) break
                if (attempt < 1) kotlinx.coroutines.delay(1500)
            }
        }
    }

    val liveConfigs = configs.map { it.copy(ping = pings[it.key] ?: it.ping) }
    val enabledConfigs = liveConfigs.filter { it.enabled }
    val freeEnabled = enabledConfigs.filter { !it.premium }
    // v2.25 — در حالت «همه‌چیز رایگان» استخرِ انتخاب شامل کانفیگ‌های VIP هم هست
    val smartPool = if (premium || freeAll || freeEnabled.isEmpty()) enabledConfigs else freeEnabled
    val bestConfig = smartPool.minByOrNull { it.ping }
    val selectedConfig = enabledConfigs.find { it.key == selectedKey } ?: bestConfig

    // fallback when the selection disappears
    LaunchedEffect(enabledConfigs) {
        if (enabledConfigs.isNotEmpty() && enabledConfigs.none { it.key == selectedKey }) {
            selectedKey = bestConfig?.key
            AppPrefs.setSelectedKey(context, bestConfig?.key)
        }
    }

    // ── v2.9.7: تست واقعی تک‌سرور — لمس روی عدد پینگ در لیست سرورها ──
    fun testRow(key: String) {
        if (key in rowTesting) return
        val c = liveConfigs.firstOrNull { it.key == key } ?: return
        rowTesting = rowTesting + key
        scope.launch(Dispatchers.IO) {
            val ms = runCatching { RealPing.test(context, c.link) }.getOrNull()
            withContext(Dispatchers.Main) {
                pings[key] = ms?.toInt() ?: 999
                rowTesting = rowTesting - key
            }
        }
    }

    // ── v2.9.7: قفل اپ — بیومتریک یا گذرواژهٔ قفل ──
    fun bioHasBiometric(): Boolean = runCatching {
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    fun runBioUnlock() {
        if (!locked) return
        if (!bioHasBiometric()) {
            if (AppPrefs.appPass(context).isNotBlank()) showPassUnlock = true
            else locked = false // هیچ روش احرازی در دسترس نیست — قفل کور نمی‌شود
            return
        }
        val act = context as? FragmentActivity ?: run { locked = false; return }
        val prompt = BiometricPrompt(
            act,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                }

                override fun onAuthenticationError(code: Int, errString: CharSequence) {
                    // لغو/دکمهٔ منفی → گذرواژهٔ جایگزین اگر تعیین شده باشد
                    if (AppPrefs.appPass(context).isNotBlank()) showPassUnlock = true
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(t.bioPromptTitle)
            .setSubtitle(t.bioPromptSub)
            .setNegativeButtonText(if (AppPrefs.appPass(context).isNotBlank()) t.usePassBtn else t.cancel)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(locked, showPassUnlock) {
        if (locked && !showPassUnlock) runBioUnlock()
    }

    // محافظ ضدقفل‌شدگی: قفل روشن ولی نه بیومتریک نه گذرواژه → خودکار باز شود
    LaunchedEffect(Unit) {
        if (bioLockOn && !bioHasBiometric() && AppPrefs.appPass(context).isBlank()) {
            bioLockOn = false
            AppPrefs.setBioLock(context, false)
            locked = false
        }
    }

    // ── init: device id, cached configs, fresh fetch, installed apps ──
    LaunchedEffect(Unit) {
        if (deviceId.isBlank()) {
            deviceId = computeDeviceId(context)
            AppPrefs.setDeviceId(context, deviceId)
        }
        rebuildConfigs()
        launch(Dispatchers.IO) {
            // refresh installed apps for split tunneling
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = runCatching {
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { ri ->
                        val pkg = ri.activityInfo.packageName
                        if (pkg == context.packageName) return@mapNotNull null
                        InstalledApp(
                            pkg = pkg,
                            label = ri.loadLabel(pm).toString(),
                            icon = drawableToBitmap(runCatching { ri.loadIcon(pm) }.getOrNull()),
                        )
                    }
                    .sortedBy { it.label.lowercase() }
            }.getOrDefault(emptyList())
            installedApps = apps
        }
        launch(Dispatchers.IO) { refreshRemote() }
        // v2.9.7: وضعیت اشتراک + اگر کهنه‌تر از ۶ ساعت بود، آپدیت خودکار همین اول کار
        updateSubInfo()
        if (AppPrefs.subAuto(context) && AppPrefs.subUrl(context).isNotBlank() &&
            System.currentTimeMillis() - AppPrefs.subLastAt(context) > SUB_REFRESH_INTERVAL_MS
        ) {
            refreshSubscription(auto = true)
        }
    }

    // ── v2.24 — حلقهٔ همگام‌سازی خودکار وقتی اپ باز است ──
    // دو کار با یک تیک ۳۰ ثانیه‌ای:
    //  ۱) سنک قبلی شکست خورده؟ → همان لحظه تلاش دوباره (دامنه‌هایی که
    //     روی بعضی اپراتورها گرم می‌شوند، معمولاً بار دوم جواب می‌دهند)
    //  ۲) سنک سالم؟ → فقط «اثر وضعیت» (~۱۰۰ بایت) می‌پرسد؛ عوض شده بود
    //     یعنی مدیر کانفیگ/پروکسی جدید منتشر کرده — سنک کامل بلافاصله.
    // نتیجه: کانفیگ منتشرشده حداکثر ~۳۰ ثانیه بعد روی اپ‌های باز است و
    // کاربر دیگر «انگار افلاین» نمی‌بیند.
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000L)
            if (!AppPrefs.isConfigured(context)) continue
            if (AppPrefs.lastSyncAt(context) > 0L && !AppPrefs.lastSyncOk(context)) {
                refreshRemote()
                continue
            }
            val r = kotlinx.coroutines.withContext(Dispatchers.IO) {
                MianboorApi.rev(AppPrefs.serverUrl(context), AppPrefs.clientToken(context))
            }
            if (r == null) continue
            if (r.rev != AppPrefs.serverRev(context)) { refreshRemote(); continue }
            // v2.25 — پرچم‌ها حتی بدون تغییر rev تا سقف ۳۰ ثانیه به‌روز می‌شوند
            if (r.appMode != null && r.appMode != AppPrefs.serverAppMode(context)) {
                AppPrefs.setServerAppMode(context, r.appMode)
                appMode = r.appMode
            }
            if (r.freeNet != null && r.freeNet != AppPrefs.serverFreeNet(context)) {
                AppPrefs.setServerFreeNet(context, r.freeNet)
                freeNetOn = r.freeNet
            }
        }
    }

    // ── live ping engine: v2.9.5 — پینگ واقعی (Real Delay) به‌جای TCP ──
    //    عدد پینگ فقط از تونل واقعی می‌آید: هستهٔ موقت + درخواست اینترنتی واقعی.
    //    یعنی اگر پینگ عدد داد، همان کانفیگ واقعاً ترافیک رد کرده — مثل ویتوری.
    //    هر تیک چند سرور بعدی (چرخشی) سنجیده می‌شود تا گوشی زیر فشار نرود.
    val configsForPing by rememberUpdatedState(configs)
    LaunchedEffect(pingLive) {
        if (!pingLive) return@LaunchedEffect
        var cursor = 0
        var firstSweep = true
        while (true) {
            val targets = configsForPing.filter { it.enabled }
            if (targets.isNotEmpty()) {
                // اسکن اول کمی بزرگ‌تر (۴ همزمان)، بعد از آن ۲ در هر تیک
                val batchN = if (firstSweep) minOf(4, targets.size) else minOf(2, targets.size)
                firstSweep = false
                val batch = List(batchN) { targets[(cursor + it) % targets.size] }
                cursor = (cursor + batchN) % targets.size
                val res = withContext(Dispatchers.IO) {
                    RealPing.testAll(context, batch.map { it.link }, parallel = batchN)
                }
                pings.putAll(
                    batch.mapIndexed { i, c -> c.key to (res.getOrNull(i)?.toInt() ?: 999) }.toMap(),
                )
            }
            delay(PING_INTERVAL_MS * 2)
        }
    }

    // ── periodic notice refresh — حذف/تغییر اعلان‌های پنل مدیر تا حداکثر ~۱ دقیقه بعد
    //    روی گوشی کاربر هم اعمال می‌شود (حتی اگر صندوق باز نباشد) ──
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            refreshNotices()
        }
    }

    // ── v2.9.7: آپدیت خودکار اشتراک — هر ۳۰ دقیقه چک می‌شود؛ فقط وقتی کهنه شده (۶ ساعت) تازه می‌شود ──
    LaunchedEffect(subAutoOn) {
        if (!subAutoOn) return@LaunchedEffect
        while (true) {
            delay(30 * 60_000L)
            if (AppPrefs.subAuto(context) && AppPrefs.subUrl(context).isNotBlank() &&
                System.currentTimeMillis() - AppPrefs.subLastAt(context) > SUB_REFRESH_INTERVAL_MS
            ) {
                refreshSubscription(auto = true)
            }
        }
    }

    // ── نشست رایگان — حالا در VpnState است تا بخش «اینترنت رایگان» همیشه وضعیت واقعی را ببیند ──
    var pendingFree by remember { mutableStateOf(false) }
    /** کانفیگ رایگانِ فعلی — فقط برای نمایش کارت سرور در صفحهٔ اصلی. */
    var freeActiveConfig by remember { mutableStateOf<ConfigItem?>(null) }
    /** کانفیگ رایگان فقط با fragment زنده شد؟ برای همان سشن حالت سخت‌گیر تحمیل می‌شود. */
    var pendingFreeFrag by remember { mutableStateOf(false) }
    /** v2.29 — fragment تحمیلی نشست رایگانِ جاری؛ برای ری‌استارت نرم همان نشست لازم است. */
    var freeActiveFrag by remember { mutableStateOf(false) }
    /** v2.27 — اجازهٔ VPN بعد از «کانکت سریع رایگان» داده شد؟ ادامه از مسیر همان جا. */
    var pendingFreeFast by remember { mutableStateOf(false) }

    // ── connection timer ──
    LaunchedEffect(phase) {
        if (phase == Phase.CONNECTED) {
            seconds = 0
            while (true) {
                delay(1000)
                seconds++
            }
        }
    }

    // ── monthly usage accounting (بایت‌های خام برای کارت‌های مصرف در UI زنده هستند) ──
    var lastRx by remember { mutableLongStateOf(0L) }
    var lastTx by remember { mutableLongStateOf(0L) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(phase) {
        if (phase == Phase.CONNECTED) {
            lastRx = 0L; lastTx = 0L; tick = 0
            histDown.clear(); histUp.clear()
            curDownBps = 0L; curUpBps = 0L
            var pendingBytes = 0L
            var sessionBytes = 0L
            while (true) {
                delay(1000)
                val drx = (rxBytes - lastRx).coerceAtLeast(0L)
                val dtx = (txBytes - lastTx).coerceAtLeast(0L)
                // v2.17 — نمودار سرعت زنده: دلتای واقعی هر ثانیه (اولین تیک، کل نشست را
                // نشان می‌دهد و گمراه‌کننده است — از تیک دوم نمونه‌گیری می‌شود)
                if (lastRx > 0L || lastTx > 0L) {
                    histDown.add(drx)
                    histUp.add(dtx)
                    if (histDown.size > 48) histDown.removeAt(0)
                    if (histUp.size > 48) histUp.removeAt(0)
                    curDownBps = drx
                    curUpBps = dtx
                    // v2.9.8: نشست رایگان به سهمیهٔ اپ ربطی ندارد — فقط آمار زنده
                    if (!premium && !VpnState.freeSession.value) pendingBytes += drx + dtx
                    sessionBytes += drx + dtx
                }
                lastRx = rxBytes; lastTx = txBytes
                tick++
                if (tick % 5 == 0 && pendingBytes > 0) {
                    AppPrefs.addUsage(context, pendingBytes)
                    AppPrefs.addDailyUsage(context, pendingBytes)
                    usedGb = AppPrefs.usageBytes(context) / 1e9
                    pendingBytes = 0
                    if (!premium && usedGb >= FREE_QUOTA_GB && !trialUsed) {
                        trialUsed = true
                        AppPrefs.setTrialUsed(context, true)
                    }
                }
                // مصرف هر سرور (برای پرمیوم هم) — هویت سرور از آخرین اتصال ذخیره‌شده خوانده می‌شود
                if (tick % 5 == 0 && sessionBytes > 0L) {
                    UsageTracker.addServerBytes(
                        context, AppPrefs.lastName(context), AppPrefs.lastCountry(context), sessionBytes,
                    )
                    sessionBytes = 0L
                }
                // نمونه‌گیری مصرف به تفکیک اپ هر ۲۰ ثانیه
                if (tick % 20 == 0) withContext(Dispatchers.IO) { UsageTracker.samplePerApp(context) }
            }
        }
    }

    // ── آی‌پی و کشور مبدا: قبل از اتصال (تا IP واقعی کاربر باشد)، کش ۶ ساعته ──
    LaunchedEffect(Unit) {
        if (phase == Phase.CONNECTED) return@LaunchedEffect
        if (System.currentTimeMillis() - AppPrefs.ipInfoAge(context) < 6 * 3_600_000L && AppPrefs.ipInfo(context) != null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val o = fetchIpWhoIs()
            if (o != null) {
                AppPrefs.setIpInfo(context, o.first, o.second)
                withContext(Dispatchers.Main) {
                    originCc = o.second.lowercase()
                }
            }
        }
    }

    // ── فلش لحظه اتصال ──
    LaunchedEffect(phase) {
        if (phase == Phase.CONNECTED) {
            showFlash = true
            delay(4500)
            showFlash = false
        }
    }

    // ── v2.13.1: چکر نسخهٔ جدید — اول سرور خودمان (در ایران هم بدون VPN جواب می‌دهد) ──
    //    قبلاً این چکر فقط گیت‌هاب را می‌پرسید که فیلتر است و عملاً هرگز جواب نمی‌گرفت؛
    //    v2.18.1: کش ۱ ساعته حذف شد — «پیام نسخهٔ جدید» باید بعد از هر ریلیز سریع
    //    برسد، نه یک ساعت بعد. حالا: لحظهٔ باز شدن اپ چک می‌شود (و در همان اجرا
    //    حداکثر هر ۵ دقیقه یک تلاش)؛ فقط جواب موفقِ ۳ دقیقهٔ اخیر رد می‌شود تا
    //    باز و بستن پشت‌سرهم، درخواست اضافه نسازد. هر نسخهٔ جدید بنر خانه +
    //    یک نوتیف سیستم می‌گیرد (مسیر handleNewerRelease).
    var lastUpdAttempt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            if (now - lastUpdAttempt >= 5 * 60_000L &&
                now - AppPrefs.lastUpdateCheck(context) >= 3 * 60_000L
            ) {
                lastUpdAttempt = now
                val rel = withContext(Dispatchers.IO) {
                    runCatching {
                        Updater.checkLatest(AppPrefs.serverUrl(context), AppPrefs.latestUpdateUrl(context), context)
                    }.getOrNull()
                }
                if (rel != null) {
                    // فقط جواب موفق کش می‌شود — شکست ۲۰ دقیقه بعد دوباره تلاش می‌کند
                    AppPrefs.setUpdateChecked(context)
                    if (Updater.isNewer(rel.version, BuildConfig.VERSION_NAME)) {
                        handleNewerRelease(rel.version, rel.apkUrl)
                    }
                }
            }
            delay(60_000)
        }
    }

    // ── OTA: گیرندهٔ پایان دانلود → باز کردن خودکار نصب‌کننده ──
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                val id = i?.getLongExtra(android.app.DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: return
                if (id != otaDownloadId) return
                runCatching {
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                    val uri = dm.getUriForDownloadedFile(id) ?: return
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
        // RECEIVER_NOT_EXPORTED — on Android 14+ (targetSdk 34) a runtime receiver
        // must declare export behavior or some OEM ROMs throw SecurityException at
        // launch. System broadcasts (DownloadManager) still reach NOT_EXPORTED receivers.
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    // ── rotating cover messages while busy ──
    LaunchedEffect(phase, lang) {
        while (phase == Phase.SCANNING || phase == Phase.CONNECTING) {
            VpnState.coverMsg.value =
                (if (phase == Phase.SCANNING) t.scanningMsgs else t.connectingMsgs).random()
            delay(1400)
        }
    }

    // ── vpn start/stop ──
    var pendingTarget by remember { mutableStateOf<ConfigItem?>(null) }
    var pendingEmergency by remember { mutableStateOf(false) }
    var pendingTgSocks by remember { mutableStateOf<com.mianboor.vpn.TgProxy?>(null) }
    /** v2.1: تونل فعلی در حالت پروکسی تلگرام (socks فقط-تلگرام) است — failover عادی نباید آن را بشکند. */
    var tgActive by remember { mutableStateOf(false) }

    fun launchVpn(server: ConfigItem, stealthOverride: String? = null) {
        tgActive = false // اتصال عادی — حالت پروکسی تلگرام پایان می‌یابد (سرویس هم tgSocks را پاک می‌کند)
        VpnState.freeSession.value = false // v2.9.8: اتصال عادی/اضطراری — نشست رایگان (اگر بود) پایان می‌یابد
        freeActiveConfig = null
        // v2.1: اگر جلسهٔ قبل «فقط-تلگرام» بود، وضعیت واقعی تونل‌گذاری کاربر برگردد
        val prevMode = AppPrefs.prevSplitMode(context)
        if (prevMode.isNotBlank()) {
            val prevApps = AppPrefs.prevSplitApps(context)
            AppPrefs.setSplitMode(context, prevMode)
            AppPrefs.setSplitApps(context, prevApps)
            AppPrefs.clearPrevSplit(context)
            splitMode = prevMode
            splitApps = prevApps
        }
        val intent = Intent(context, MianboorVpnService::class.java)
            .setAction(MianboorVpnService.ACTION_CONNECT)
            .putExtra(MianboorVpnService.EXTRA_LINK, server.link)
            .putExtra(MianboorVpnService.EXTRA_NAME, server.name)
            .putExtra(MianboorVpnService.EXTRA_COUNTRY, server.country)
        // v2.9.2: فقط بخش اضطراری می‌فرستد — حالت سخت‌گیر بدون تغییر تنظیمات کاربر
        if (stealthOverride != null) intent.putExtra(MianboorVpnService.EXTRA_STEALTH, stealthOverride)
        VpnState.reset()
        VpnState.phase.value = Phase.CONNECTING
        ContextCompat.startForegroundService(context, intent)
    }

    /** v2.3: اتصال فقط-تلگرام داخل اپ — هر دو نوع (socks و mtproto). پروکسی به تلگرام اضافه نمی‌شود. */
    fun launchVpnTg(proxy: com.mianboor.vpn.TgProxy) {
        tgActive = true
        VpnState.freeSession.value = false // v2.9.8: پروکسی تلگرام جایگزین نشست رایگان می‌شود
        freeActiveConfig = null
        val intent = Intent(context, MianboorVpnService::class.java)
            .setAction(MianboorVpnService.ACTION_CONNECT)
            .putExtra(MianboorVpnService.EXTRA_NAME, proxy.title)
            .putExtra(MianboorVpnService.EXTRA_COUNTRY, proxy.country)
        if (proxy.kind == "mtproto") {
            // v2.3: کلاینت MTProto داخل خود اپ — پل لوکال + رمز obfuscated2/FakeTLS
            intent.putExtra(MianboorVpnService.EXTRA_TG_MTPROTO_HOST, proxy.server)
                .putExtra(MianboorVpnService.EXTRA_TG_MTPROTO_PORT, proxy.port)
                .putExtra(MianboorVpnService.EXTRA_TG_MTPROTO_SECRET, proxy.secret)
        } else {
            intent.putExtra(MianboorVpnService.EXTRA_TG_SOCKS_ADDR, proxy.server)
                .putExtra(MianboorVpnService.EXTRA_TG_SOCKS_PORT, proxy.port)
        }
        VpnState.reset()
        VpnState.phase.value = Phase.CONNECTING
        ContextCompat.startForegroundService(context, intent)
    }

    /**
     * راه‌اندازی واقعی تونل رایگان — کپی همین مسیر launchVpn بدون نوشتن selectedKey.
     * fragRequired: کانفیگ فقط با fragment زنده شد — برای همان سشن حالت سخت‌گیر
     * (EXTRA_STEALTH، همان سازوکار مسیر اضطراری) بدون دست‌زدن به تنظیم کاربر.
     * قبل از vpnPermission اعلان می‌شود چون callback آن آن را صدا می‌زند.
     */
    // ── v2.32.1 — بودجهٔ زمانی هر پله (میلی‌ثانیه) ──
    // ریشهٔ «۱۰ دقیقه معطلی»: سرویسِ بدون بودجه نردبان داخلی ۲۷۰ ثانیه‌ای داشت
    // و قطعِ اپ کوروتینش را لغو نمی‌کرد — پله‌ها روی هم سوار می‌شدند. حالا هر
    // پله بودجهٔ خودش را دارد.
    // v2.35.1 — ریشهٔ «وایرگارد/لنترن وصل نمی‌شوند»: بودجهٔ کوتاهِ قبلی با
    // ددلاینِ تک‌پله‌ای سرویس ترکیب شده بود و فقط پلهٔ اول نردبان اجرا می‌شد.
    // حالا سرویس سقف را بین پله‌ها توزیع می‌کند و بودجهٔ اینجا هم بلندتر شده
    // تا وایرگارد (اسکن + هندشیک UDP) و لنترن واقعاً شانس داشته باشند؛
    // تپ مستقیم روی خانهٔ موتوردار بلندتر از نردبان سریع است.
    // v3.1 — نردبان سریع: وایرگارد ۴۵s (اول UDP، بعد مسیر TCP) و بقیهٔ
    // موتورها ۳۰s؛ با توزیعِ جدیدِ سرویس، پلهٔ ضمانت (سایفون) هم واقعاً اجرا می‌شود.
    fun ladderBudgetMs(p: String): Long = when (p) {
        "wgae" -> 45_000L
        "tor" -> 30_000L
        "psiphon", "lan", "gool", "aether" -> 30_000L
        else -> 10_000L
    }

    /** تپ مستقیم روی خانهٔ موتوردار / وصل دوبارهٔ همان کانفیگ. */
    fun directBudgetMs(p: String): Long = when (p) {
        "wgae" -> 60_000L
        "tor" -> 45_000L
        "psiphon", "lan", "gool", "aether" -> 45_000L
        else -> 0L
    }

    fun launchVpnFree(server: ConfigItem, fragRequired: Boolean = false, budgetMs: Long = 0L, candidates: List<Pair<ConfigItem, Boolean>>? = null) {
        tgActive = false
        VpnState.freeSession.value = true
        freeActiveConfig = server
        freeActiveFrag = fragRequired
        val intent = Intent(context, MianboorVpnService::class.java)
            .setAction(MianboorVpnService.ACTION_CONNECT)
            .putExtra(MianboorVpnService.EXTRA_LINK, server.link)
            .putExtra(MianboorVpnService.EXTRA_NAME, server.name)
            .putExtra(MianboorVpnService.EXTRA_COUNTRY, server.country)
        // v3.2 — کاندیدهای تست موازی: تا ۳ کاندید برتر هم‌زمان بالا می‌آیند و
        // سریع‌ترینِ واقعاً‌زنده برنده است (پروب HTTPS از دل هر تونل).
        if (candidates != null && candidates.size >= 2) {
            val arr = org.json.JSONArray()
            candidates.take(3).forEach { (c, frag) ->
                arr.put(
                    org.json.JSONObject()
                        .put("link", c.link)
                        .put("name", c.name)
                        .put("country", c.country)
                        .put("frag", frag),
                )
            }
            intent.putExtra(MianboorVpnService.EXTRA_CANDIDATES, arr.toString())
        }
        // v2.32.1 — بودجهٔ پله: سرویس با همین سقف خودش را تمام می‌کند
        if (budgetMs > 0L) intent.putExtra(MianboorVpnService.EXTRA_BUDGET_MS, budgetMs)
        if (fragRequired) intent.putExtra(MianboorVpnService.EXTRA_STEALTH, "strict")
        VpnState.reset()
        VpnState.phase.value = Phase.CONNECTING
        ContextCompat.startForegroundService(context, intent)
    }

    /**
     * v2.27 — موتور «کانکت سریع رایگان» — همهٔ اعلان‌ها قبل از launcher اجازهٔ VPN
     * (توالی محلی مهم است: در کامپوزبل، مرجعِ جلوتر از تعریف مجاز نیست).
     *
     * «کانکت سریع رایگان» برای حالت همه‌رایگان و کاربرِ VIP-خاموش: وقتی هیچ
     * کانفیگ سروری در دسترس نیست، دکمهٔ کانکت خانه به‌جای ارور «سروری منتشر
     * نشده» کاربر را به سریع‌ترین مسیر زندهٔ بخش اینترنت رایگان وصل می‌کند:
     *   ۱) تازه‌سازی استخر اگر کش کهنه است (سقف ~۱۰ ثانیه، مثل بخش رایگان)
     *   ۲) پینگ‌های واقعیِ تازهٔ بخش رایگان (کش free_delays) — سریع‌ترین
     *   ۳) نبود؟ موج تست سریع (۸ کاندید، ۵ ثانیه سقف هر کدام — همان RealPing واقعی)
     *   ۴) هیچ‌کدام زنده نبود → پیام صادقانه؛ هیچ عدد ساختگی در کار نیست
     */

    /** کلید کش پینگ بخش رایگان — SHA-1 ۱۲ رقمی؛ همان قرارداد FreeNet. */
    fun linkKeyOf(link: String): String = runCatching {
        java.security.MessageDigest.getInstance("SHA-1")
            .digest(link.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format("%02x", it) }.take(12)
    }.getOrDefault(link.hashCode().toString())

    /** FreeNode → ConfigItem برای مسیر کانکت سریع رایگان (خارج از سیستم سرورهای اپ). */
    fun FreeNet.FreeNode.toFastConfigItem(): ConfigItem = ConfigItem(
        key = "free-fast:${linkKeyOf(link)}",
        name = name.ifBlank { "Free" },
        country = country,
        protocol = protocol,
        host = "",
        port = 0,
        ping = 0,
        premium = false,
        enabled = true,
        link = link,
        local = false,
    )

    /**
     * v2.35 — پیش‌گرم بخش رایگان: هنگام باز شدن اپ، یک‌بار در پس‌زمینه استخر
     * تازه می‌شود و ۱۰ کاندید برتر پینگ واقعی می‌گیرند (همان RealPing از دل
     * تونل موقت) و در کش free_delays می‌نشینند. نتیجه: وقتی کاربر روی دکمهٔ
     * کانکت می‌زند، اتصال از «سریع‌ترین پینگ تازه» شروع می‌شود — نه اسکن از صفر.
     * single-flight و فقط در حالت IDLE — هیچ مزاحمتی برای نشست فعلی ندارد.
     */
    var freePreheatJob: kotlinx.coroutines.Job? = null
    fun startFreePreheat() {
        if (freePreheatJob?.isActive == true) return
        freePreheatJob = scope.launch(Dispatchers.IO) {
            // v3.2 — تازه‌ساز دوره‌ای (ایدهٔ ۹): همیشه وقتی اپ باز است، هر ۵ دقیقه
            // در حالت IDLE استخر تازه می‌شود و برترها پینگ واقعی می‌گیرند —
            // دکمهٔ کانکت همیشه از کش گرم شروع می‌کند، نه اسکن از صفر.
            suspend fun preheatOnce() {
                val delays = runCatching { JSONObject(AppPrefs.freeDelays(context)) }.getOrDefault(JSONObject())
                val fresh = System.currentTimeMillis() - 2 * 3_600_000L
                var freshAlive = 0
                for (k in delays.keys()) {
                    val a = delays.optJSONArray(k) ?: continue
                    if (a.optLong(0) > 0 && a.optLong(1) >= fresh) freshAlive++
                }
                // کش تازه و پر؟ هیچ کاری لازم نیست — دکمهٔ کانکت همان را می‌خواند
                if (freshAlive >= 3) return
                if (!FreeNet.hasPool(context) || FreeNet.cacheAge(context) > 6 * 3_600_000L) {
                    FreeNet.fetch(context)
                }
                // کاربر وسط پیش‌گرم کانکت زد؟ بی‌صدا رد شو — نردبان خودش تست می‌کند
                if (VpnState.phase.value != Phase.IDLE) return
                val probeable = setOf("vless", "vmess", "trojan", "ss")
                val nodes = runCatching {
                    FreeNet.candidates(context, "shard").filter { it.protocol in probeable }
                }.getOrDefault(emptyList())
                if (nodes.isEmpty()) return
                // برتر = سریع‌ترین‌های کش قدیمی اول، بعد بی‌پینگ‌ها؛ ۱۰ کاندید، ۷ ثانیه سقف
                val top = nodes.sortedBy { n ->
                    delays.optJSONArray(linkKeyOf(n.link))?.optLong(0)?.takeIf { it > 0 } ?: Long.MAX_VALUE
                }.take(10)
                val results = runCatching {
                    FreeNet.testNodes(context, top, limit = 10, timeoutMs = 7_000)
                }.getOrDefault(emptyList())
                // ذخیره در همان کش پینگ بخش رایگان — نردبان و خانهٔ شارد از همین می‌خوانند
                val j = runCatching { JSONObject(AppPrefs.freeDelays(context)) }.getOrDefault(JSONObject())
                for (r in results) {
                    val ms = r.delay ?: continue
                    j.put(
                        linkKeyOf(r.node.link),
                        org.json.JSONArray().put(ms).put(System.currentTimeMillis()).put(r.viaFragment),
                    )
                }
                AppPrefs.setFreeDelays(context, j.toString())
            }
            while (true) {
                runCatching { preheatOnce() }
                kotlinx.coroutines.delay(5 * 60_000L)
            }
        }
    }

    /**
     * v2.32 — نردبان کامل «کانکت سریع رایگان».
     * v2.35.1 — ترتیب هوشمند بر اساس پینگ واقعی، نه کلاس فرضی:
     *
     *   ۱) سریع‌ترین کانفیگ‌های پینگ‌دار تازه — ترکیبی (Vision/Reality/ساده)
     *      صرفاً با تاخیر واقعی تونل، از تند به کند (کش ۲ ساعته)
     *   ۲) پینگ تازه نبود؟ موج تست واقعی و بعد همان ترتیب تندی
     *   ۳) WireGuard (wgae) — بدون پینگ؛ بعد از پینگ‌دارها
     *   ۴) کاندیدهای بدون پینگ تازه — سرویس واقعی‌سنجی می‌کند
     *   ۵) سایفون → Lantern → Masque → Tor — موتورهای مستقل؛ کندترین کلاس
     *
     * v2.32 — سقف هر پله بودجه‌دار است؛ لمس دکمه در حال اتصال کل نردبان را
     * لغو می‌کند (فاز DISCONNECTING — نه پیام «نشد»، نه اتصال خودکار دوباره).
     */
    suspend fun buildFreeFastLadder(): List<Pair<ConfigItem, Boolean>> = withContext(Dispatchers.IO) {
        val out = ArrayList<Pair<ConfigItem, Boolean>>()
        // استخر تازه — اگر کش نبود/کهنه بود، یک fetch با سقف ~۱۰ ثانیه
        if (!FreeNet.hasPool(context) || FreeNet.cacheAge(context) > 6 * 3_600_000L) {
            runCatching { FreeNet.fetch(context) }
        }
        // v2.32 — لغو حین اسکن: همین‌جا تمام؛ پله‌ای شروع نمی‌شود
        if (VpnState.phase.value == Phase.DISCONNECTING) return@withContext out
        val probeable = setOf("vless", "vmess", "trojan", "ss")
        val nodes = runCatching {
            FreeNet.candidates(context, "shard").filter { it.protocol in probeable }
        }.getOrDefault(emptyList())
        // v2.32 — نسل جدید پروتکل‌ها از دل همان استخر تست‌شده: ویزن و Reality
        val isVision = { link: String -> link.contains("xtls-rprx-vision") }
        val isReality = { link: String ->
            link.contains("security=reality", true) ||
                link.contains("?pbk=", true) || link.contains("&pbk=", true)
        }
        val visionNodes = nodes.filter { isVision(it.link) }
        val realityNodes = nodes.filter { !isVision(it.link) && isReality(it.link) }
        val plainNodes = nodes.filter { !isVision(it.link) && !isReality(it.link) }

        // v2.35.1 — «کانکت هوشمند» واقعی: اول سریع‌ترینِ پینگ‌دارهای تازه،
        // ترکیبی و صرفاً بر اساس تاخیر واقعی تونل (ویزن/ریلیتی/ساده با هم
        // رتبه‌بندی می‌شوند — هرچه پینگش کمتر است اول). وایرگاردِ بدون پینگ
        // بعد از آن‌ها می‌آید، بعد کاندیدهای بی‌پینگ، و موتورهای مستقل در انتها.
        // wgae برای پینگ TCP جواب نمی‌دهد — همین‌جا ساخته می‌شود و بعد از
        // پینگ‌دارها به نردبان اضافه می‌شود.
        val wgEntry = ConfigItem(
            key = "free-fast:wgae",
            name = "WireGuard",
            country = "",
            protocol = "wgae",
            host = "",
            port = 0,
            ping = 0,
            premium = false,
            enabled = true,
            link = "wgae://v1#WireGuard",
            local = false,
        ) to false

        // ۱) کش پینگ واقعی — فقط نتایج تازهٔ ۲ ساعت اخیر، به‌ترتیب تأخیر
        val delays = runCatching { JSONObject(AppPrefs.freeDelays(context)) }.getOrDefault(JSONObject())
        val fresh = System.currentTimeMillis() - 2 * 3_600_000L
        val alive = ArrayList<Triple<FreeNet.FreeNode, Long, Boolean>>()
        for (n in nodes) {
            val a = delays.optJSONArray(linkKeyOf(n.link)) ?: continue
            val ms = a.optLong(0)
            val ts = a.optLong(1)
            if (ms <= 0 || ts < fresh) continue
            alive.add(Triple(n, ms, a.optBoolean(2)))
        }
        alive.sortBy { it.second }
        // ۲) سریع‌ترین‌های تازه — ترکیبی، صرفاً با تاخیر واقعی (تا ۶ مسیر)
        alive.take(6).forEach { out.add(it.first.toFastConfigItem() to it.third) }

        // هیچ پینگ تازه‌ای نبود؟ موج تست واقعی — نسل جدید اول، بعد بقیه
        if (alive.isEmpty() && nodes.isNotEmpty()) {
            if (VpnState.phase.value == Phase.DISCONNECTING) return@withContext out
            val wave = visionNodes.take(6) + realityNodes.take(4) + plainNodes.take(4)
            val results = runCatching {
                FreeNet.testNodes(context, wave, limit = 14, timeoutMs = 5_000)
            }.getOrDefault(emptyList())
            val ok = results.filter { it.delay != null }.sortedBy { it.delay ?: Long.MAX_VALUE }
            ok.take(6).forEach { out.add(it.node.toFastConfigItem() to it.viaFragment) }
        }

        // ۳) وایرگارد — سریع‌ترین کلاس وقتی UDP زنده است؛ بعد از پینگ‌دارهای تازه
        // v3.1 — پلهٔ مرده (۲ بار پشت‌هم شکست) در نردبان هوشمند رد می‌شود؛
        //   تپ مستقیم روی خانهٔ وایرگارد همچنان کامل امتحان می‌کند
        val rungDead = { key: String ->
            runCatching {
                val j = org.json.JSONObject(AppPrefs.freeRungFails(context))
                j.optInt(key) >= 2
            }.getOrDefault(false)
        }
        if (!rungDead("ae-wg")) out.add(wgEntry)

        // ۴) تا ~۶ کاندید بدون پینگ تازه — سرویس واقعی‌سنجی می‌کند؛ مرد = پلهٔ بعدی
        val used = out.map { it.first.link }.toHashSet()
        visionNodes.filter { it.link !in used }.take(2).forEach {
            out.add(it.toFastConfigItem() to FreeNet.hasFragment(it.link))
        }
        realityNodes.filter { it.link !in used }.take(2).forEach {
            out.add(it.toFastConfigItem() to FreeNet.hasFragment(it.link))
        }
        plainNodes.filter { it.link !in used }.take(2).forEach {
            out.add(it.toFastConfigItem() to FreeNet.hasFragment(it.link))
        }

        // ۵) سایفون و بقیهٔ موتورها — کندترین کلاس؛ موتور واقعی بدون کانفیگ
        if (!rungDead("psiphon")) out.add(
            ConfigItem(
                key = "free-fast:psiphon",
                name = "Psiphon",
                country = "",
                protocol = "psiphon",
                host = "",
                port = 0,
                ping = 0,
                premium = false,
                enabled = true,
                link = "psiphon://v1#Psiphon",
                local = false,
            ) to false,
        )

        // موتورهای مستقل — نردبان داخلی خودشان در سرویس
        // v2.35 — گول (WoW) از نردبان حذف شد (خانه‌اش از بخش رایگان خارج شد)؛
        // ماسک به‌عنوان ضمانت پنهان می‌ماند — هرگز تبلیغ نمی‌شود ولی آخرین مسیر است
        val engines = listOf(
            "lan" to ("lan://v1" to "Lantern"),
            "aether" to ("aether://v1" to "Masque"),
            "tor" to ("tor://v1" to "Tor"),
        )
        // v3.1 — اولین پلهٔ زندهٔ هر موتور در نردبان سرویس معیار است؛
        //   کل پلهٔ موتوردار فقط وقتی رد می‌شود که پلهٔ اولش مرده باشد
        //   (لنترن → ae-masque-h2-fw، ماسک → ae-masque-h3-fw، تور → ae-tor)
        val engineFirstRung = mapOf("lan" to "ae-masque-h2-fw", "aether" to "ae-masque-h3-fw", "tor" to "ae-tor")
        for ((proto, marker) in engines) {
            if (rungDead(engineFirstRung[proto] ?: "")) continue
            val (link, label) = marker
            out.add(
                ConfigItem(
                    key = "free-fast:$proto",
                    name = label,
                    country = "",
                    protocol = proto,
                    host = "",
                    port = 0,
                    ping = 0,
                    premium = false,
                    enabled = true,
                    link = "$link#$label",
                    local = false,
                ) to false,
            )
        }
        out
    }

    /**
     * v2.29 — نتیجهٔ هر پلهٔ نردبان:
     *   1 = وصل شد · 0 = سرویس شکست را اعلام کرد · -1 = کاربر خودش قطع کرد
     *   2 = سقف زمانی پله (سرویس گیرکرده قطع می‌شود و پلهٔ بعدی شروع می‌شود)
     * v2.32 — سقف هر پله یکنواخت ۱۰ ثانیه است (تست تند هر پروتکل و تعویض
     * سریع؛ موتورهای مستقل هم با همین سقف قضاوت می‌شوند).
     */
    suspend fun awaitFreeConnectStep(timeoutMs: Long): Int {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            // v2.32 — لغو کاربر حتی وسط انتظارِ سقف هم نردبان را می‌بندد
            if (VpnState.fastCancel.value) return -1
            when (VpnState.phase.value) {
                Phase.CONNECTED -> return 1
                Phase.IDLE -> return 0           // سرویس شکست را اعلام کرد
                Phase.DISCONNECTING -> return -1 // کاربر خودش قطع کرد
                else -> Unit
            }
            kotlinx.coroutines.delay(300)
        }
        // سقف — سرویس گیرکرده را قطع کن
        withContext(Dispatchers.Main) {
            context.startService(
                Intent(context, MianboorVpnService::class.java)
                    .setAction(MianboorVpnService.ACTION_DISCONNECT),
            )
        }
        // v2.32.1 — سرویس حالا قطع واقعی دارد (لغو کوروتین)؛ ۶ ثانیه کافی است
        val stopBy = System.currentTimeMillis() + 6_000
        while (VpnState.phase.value != Phase.IDLE && System.currentTimeMillis() < stopBy) {
            kotlinx.coroutines.delay(200)
        }
        return 2
    }

    /**
     * اسکن + وصل بدون مراسم اجازه — فقط وقتی اجازهٔ VPN از قبل داده شده
     * (از launcher اجازه و از freeFastConnect) صدا می‌شود.
     * v2.29 — اجرای نردبان کامل: هر پله تا CONNECTED دنبال می‌شود، شکست پله
     * یعنی پلهٔ بعدی؛ تنها خروج زودهنگام، قطعِ خودِ کاربر است.
     * v2.32 — لمس دکمه حین اتصال (فاز DISCONNECTING) کل نردبان را می‌بندد —
     * نه پیام «نشد»، نه شروع دوبارهٔ خودکار.
     * v2.32.1 — هر پله بودجهٔ خودش را دارد (۱۰ ثانیه کانفیگ، ۱۵/۲۲/۳۰ موتورها)؛
     * بودجه با EXTRA_BUDGET_MS به سرویس می‌رود و سرویس با همان سقف تمام‌قد
     * خودش را تمام می‌کند — دیگر هیچ‌وقت دقیقه‌ها معطلی نیست.
     */
    fun runFreeFastConnect() {
        val ph = VpnState.phase.value
        if (ph == Phase.CONNECTING || ph == Phase.SCANNING || ph == Phase.DISCONNECTING || ph == Phase.CONNECTED) return
        VpnState.reset()
        VpnState.fastCancel.value = false // v2.32 — تلاش تازه: لغو قبلی پاک می‌شود
        VpnState.phase.value = Phase.SCANNING
        // v2.35 — درصد واقعی نردبان: هر عدد فقط وقتی یک پلهٔ واقعاً شروع می‌شود پر می‌شود
        VpnState.resetProgress()
        VpnState.bumpProgress(6, "شروع اسکن رایگان")
        scope.launch(Dispatchers.IO) {
            val ladder = buildFreeFastLadder()
            if (ladder.isEmpty()) {
                withContext(Dispatchers.Main) {
                    VpnState.phase.value = Phase.IDLE
                    val fa = AppPrefs.lang(context) == "fa"
                    toast(
                        if (fa) "فعلاً هیچ مسیر رایگانی جواب نداد — چند لحظه بعد دوباره امتحان کن"
                        else "No free route answered right now — try again in a moment",
                    )
                }
                return@launch
            }
            val engineProtos = setOf("tor", "psiphon", "aether", "wgae", "gool", "lan")
            var connected = false
            var userCancelled = false
            var stepIdx = 0
            // v3.2 — پله‌های موازی مصرف‌شدهٔ مسابقهٔ اول؛ پلهٔ بعد از آن‌ها ادامه می‌یابد
            var skipSteps = 0
            for ((ladderIdx, step) in ladder.withIndex()) {
                // کاربر بین پله‌ها قطع کرده؟ نردبان تمام — دوباره وصل نکن
                if (VpnState.fastCancel.value || VpnState.phase.value == Phase.DISCONNECTING) {
                    userCancelled = true
                    break
                }
                // v3.2 — تست موازی (ایدهٔ ۱): پله‌های اولِ کانفیگ‌دار (تا ۳ تا)
                // هم‌زمان بالا می‌آیند؛ سریع‌ترینِ واقعاً‌زنده برنده است. اگر کل
                // دسته مرد، همان پله‌ها از نردبان حذف می‌شوند — مسابقه خودش
                // جایگزینِ آن پله‌ها بوده است.
                val raceBatch = if (ladderIdx == 0) {
                    ladder.drop(ladderIdx).takeWhile { it.first.protocol !in engineProtos }.take(3)
                } else emptyList()
                if (raceBatch.size >= 2) {
                    val raceBudget = 16_000L
                    withContext(Dispatchers.Main) {
                        VpnState.bumpProgress(12, "تست موازی " + raceBatch.size + " مسیر سریع…")
                        // کاندیدهای مسابقه همگی از استخر shard می‌آیند
                        AppPrefs.setFreeActiveFamily(context, "shard")
                        launchVpnFree(raceBatch[0].first, false, raceBudget, candidates = raceBatch)
                    }
                    stepIdx++
                    skipSteps = raceBatch.size - 1
                    val verdict = awaitFreeConnectStep(raceBudget + 2_000L)
                    if (verdict == 1) {
                        connected = true
                        break
                    }
                    if (verdict == -1) {
                        userCancelled = true
                        break
                    }
                    kotlinx.coroutines.delay(400)
                    continue
                }
                if (skipSteps > 0) {
                    skipSteps--
                    continue
                }
                val isEngine = step.first.protocol in engineProtos
                // v2.32.1 — کلید ذخیره = کلید خانهٔ صفحهٔ رایگان ("wgae" → "wireguard"،
                // "lan" → "lantern"، "gool" → "wow"، "aether" → "masque")
                val familyKey = when (step.first.protocol) {
                    "wgae" -> "wireguard"
                    "lan" -> "lantern"
                    "gool" -> "wow"
                    "aether" -> "masque"
                    else -> step.first.protocol
                }
                // v2.32.1 — بودجهٔ پله به سرویس می‌رود: قطع واقعی کوروتین، بدون
                // هم‌پوشانی پله‌ها؛ هر پله با سقف خودش تمام می‌شود، نه دقیقه‌ها
                val stepBudget = ladderBudgetMs(step.first.protocol)
                withContext(Dispatchers.Main) {
                    // v2.35 — برچسب واقعی پله + درصد واقعی (هر پله که واقعاً شروع می‌شود)
                    VpnState.bumpProgress(
                        (12 + stepIdx * 10).coerceAtMost(85),
                        "اتصال از مسیر «" + step.first.name + "»…",
                    )
                    // خانهٔ فعال نشست رایگان — صفحهٔ رایگان با همین خانه باز می‌شود
                    AppPrefs.setFreeActiveFamily(context, if (isEngine) familyKey else "shard")
                    launchVpnFree(step.first, step.second, stepBudget)
                }
                stepIdx++
                // سقف پله = بودجهٔ سرویس + ۲ ثانیه حاشیه
                val verdict = awaitFreeConnectStep(stepBudget + 2_000L)
                if (verdict == 1) {
                    connected = true
                    break
                }
                if (verdict == -1) {
                    // قطع کاربر — ادامهٔ نردبان معنی ندارد
                    userCancelled = true
                    break
                }
                // شکست پله (سرویس مرد یا سقف خورد) — یک نفس کوتاه و پلهٔ بعدی
                kotlinx.coroutines.delay(400)
            }
            withContext(Dispatchers.Main) {
                // قطع کاربر پیام «نشد» نمی‌خواهد؛ اتمام کامل نردبان همیشه پیام صادقانه دارد
                if (!connected && !userCancelled) {
                    if (VpnState.phase.value == Phase.SCANNING) VpnState.phase.value = Phase.IDLE
                    val fa = AppPrefs.lang(context) == "fa"
                    toast(
                        if (fa) "هیچ مسیری از کل نردبان رایگان جواب نداد — کمی بعد دوباره امتحان کن"
                        else "No route in the whole free ladder answered — try again shortly",
                    )
                }
                // v2.32 — لغو کاربر: نه پیام، نه حالت گیرکرده؛ اگر سرویس هنوز
                // در قطع‌کردن است کوتاه صبر و بعد IDLE قطعی — اپ خودش وصل نمی‌شود
                if (!connected && VpnState.fastCancel.value && VpnState.phase.value == Phase.DISCONNECTING) {
                    kotlinx.coroutines.delay(1_500)
                    if (VpnState.phase.value == Phase.DISCONNECTING) VpnState.phase.value = Phase.IDLE
                }
                if (!connected) VpnState.fastCancel.value = false
            }
        }
    }

    val vpnPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val server = pendingTarget
        pendingTarget = null
        val emg = pendingEmergency
        pendingEmergency = false
        val tg = pendingTgSocks
        pendingTgSocks = null
        val free = pendingFree
        pendingFree = false
        val freeFrag = pendingFreeFrag
        pendingFreeFrag = false
        val fastFree = pendingFreeFast
        pendingFreeFast = false
        when {
            result.resultCode != Activity.RESULT_OK -> {
                VpnState.phase.value = Phase.IDLE
                VpnState.errorMessage.value = t.errPermission
            }
            tg != null -> launchVpnTg(tg)
            // v2.9.8: اتصال رایگان — بدون gate پرمیوم (به سرورهای اپ دست نمی‌زند)
            // v2.32.1 — بودجهٔ موتور در مسیر اجازهٔ VPN هم حفظ می‌شود؛ همهٔ موتورها
            free && server != null -> launchVpnFree(server, freeFrag, directBudgetMs(server.protocol))
            // v2.27: کانکت سریع رایگان — بعد از اجازهٔ VPN، اسکن + وصل
            // (runFreeFastConnect قبل از همین launcher تعریف شده؛ مرجع جلو مجاز است)
            fastFree -> runFreeFastConnect()
            // v2.9.2: اتصال اضطراری همیشه با حالت سخت‌گیر
            server != null -> launchVpn(server, if (emg) "strict" else null)
        }
    }

    // ── v2: Failover — سرور فعال مرد و کاربر خواسته؟ فوراً بهترین جایگزین ──
    // v2.35 — پیش‌گرم رایگان: ورود اپ → پینگ پس‌زمینهٔ پروتکل‌های رایگان تا
    // دکمهٔ کانکت همان لحظه به سریع‌ترین وصل شود
    LaunchedEffect(Unit) { startFreePreheat() }

    // v3.2 — شیت «تازه‌ها» فقط یک بار برای هر نسخه + haptic ملایم گذارهای اتصال
    LaunchedEffect(Unit) {
        if (WhatsNew.has(BuildConfig.VERSION_NAME) &&
            AppPrefs.seenWhatsNew(context) != BuildConfig.VERSION_NAME
        ) showWhatsNew = true
    }
    LaunchedEffect(Unit) {
        var prevPh: Phase? = null
        VpnState.phase.collect { ph ->
            if (ph == Phase.CONNECTED && prevPh != Phase.CONNECTED) buzz(context, 28)
            if (ph == Phase.BLOCKED && prevPh != Phase.BLOCKED) {
                buzz(context, 40)
                kotlinx.coroutines.delay(140)
                buzz(context, 40)
            }
            // v3.2 — ویجت خانه همیشه وضعیت واقعی را نشان بدهد
            HomeWidgetProvider.pushAll(context)
            prevPh = ph
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(2000)
            if (phase != Phase.CONNECTED || !AppPrefs.failover(context)) continue
            // v2.1: در حالت پروکسی تلگرام تعویض سرور عادی معنا ندارد — تونل فقط-تلگرام دست‌نخورده بماند
            if (tgActive) continue
            // v2.9.8: نشست رایگان به سیستم سرورهای اپ ربطی ندارد — failover عادی نباید آن را بشکند
            if (VpnState.freeSession.value) continue
            val target = selectedConfig ?: continue
            val ping = pings[target.key] ?: 0
            if (ping < 999) continue
            val best = configsForPing
                .filter { it.enabled && it.key != target.key && (pings[it.key] ?: 999) < 999 && (premium || !it.premium) }
                .minByOrNull { pings[it.key] ?: it.ping }
            if (best != null) {
                withContext(Dispatchers.Main) {
                    toast(t.failoverToast(best.name))
                    selectedKey = best.key
                    AppPrefs.setSelectedKey(context, best.key)
                    launchVpn(best)
                }
            }
        }
    }

    // ── v2.22 — تبلیغ کوتاه بعد از هر ۲ اتصال موفق بخش اینترنت رایگان ──
    // فقط لایهٔ نمایش: رخداد CONNECTED را در UI می‌شمارد و به AdManager (تپسل)
    // می‌دهد. هیچ تماسی با سرویس VPN یا خط لولهٔ اتصال ندارد؛ بدون کلید تپسل
    // همه‌چیز بی‌صدا رد می‌شود و اپ دقیقاً مثل قبل کار می‌کند.
    // v2.24 — همان رخداد، «آخرین اتصال موفق واقعی هر خانوادهٔ رایگان» را هم
    // ثبت می‌کند (فقط زمان واقعی) تا خانه‌های موتوردار بخش رایگان صادقانه
    // «آخرین بار وصل شد» نشان بدهند — بدون هیچ عدد ساختگی.
    LaunchedEffect(Unit) {
        AdManager.init(context)
        var prevPhase: Phase? = null
        VpnState.phase.collect { ph ->
            val wasConnected = prevPhase == Phase.CONNECTED
            prevPhase = ph
            // فقط گذارِ تازه به CONNECTED شمرده می‌شود + نشست باید رایگان باشد
            if (ph == Phase.CONNECTED && !wasConnected && VpnState.freeSession.value) {
                (context as? Activity)?.let { AdManager.onFreeConnected(it) }
                AppPrefs.markFreeFamilyOk(context, AppPrefs.freeActiveFamily(context))
            }
        }
    }

    /**
     * تونل وصل را با تنظیمات تازه (استلث/DNS/QUIC) دوباره برپا می‌کند.
     *
     * v2.1 — «اعمال فوری DNS»: سرویس DNS را فقط هنگام CONNECT می‌خواند
     * (MianboorVpnService.establishTunnel از AppPrefs.dnsMode/dnsCustom می‌خواند و
     * در buildConfigJson می‌ریزد)، پس مسیر تمیزِ اعمال فوری همین ری‌استارت نرم است:
     * قطع عادی + وصل‌شدن دوباره به همان سرور از همان مسیر connect موجود
     * (ACTION_DISCONNECT + delay + ACTION_CONNECT). اگر applyMsg داده شود،
     * قبل از ری‌استارت توست می‌شود؛ اگر تونل وصل نباشد هیچ‌ اتفاقی نمی‌افتد
     * (تنظیمات در اتصال بعدی اعمال می‌شود).
     *
     * v2.29 — نشست رایگان هم دیگر مستثنا نیست: قبلاً برای freeSession
     * early-return می‌شد و تغییر «حالت سریع» یا گاردین برای کاربران بخش
     * رایگان هیچ‌وقت واقعاً اعمال نمی‌شد — دقیقاً گزارشِ «دکمه‌ها کار واقعی
     * نمی‌کنند». حالا همان نشست رایگان (همان کانفیگ + fragment تحمیلی خودش)
     * دوباره برپا می‌شود و تنظیمات تازه در سرویس خوانده می‌شود.
     */
    fun reconnectWithPrefs(applyMsg: String? = null) {
        if (VpnState.phase.value != Phase.CONNECTED) return
        // v2.7: در حالت پروکسی تلگرام تعویض سرور عادی معنا ندارد
        if (tgActive) return
        val freeCfg = if (VpnState.freeSession.value) freeActiveConfig else null
        // v2.29 — اگر نشست رایگان هست اما کانفیگش را نداریم (مرگ پروسه بعد از اتصال)،
        // تونل را نمی‌کشیم که برگرداندنی نباشد؛ تنظیمات در اتصال بعدی اعمال می‌شود
        if (freeCfg == null && (VpnState.freeSession.value || selectedConfig == null)) return
        if (applyMsg != null) toast(applyMsg)
        VpnState.phase.value = Phase.DISCONNECTING
        context.startService(
            Intent(context, MianboorVpnService::class.java).setAction(MianboorVpnService.ACTION_DISCONNECT)
        )
        scope.launch {
            delay(900)
            if (freeCfg != null) {
                // v2.32.1 — وصل دوبارهٔ همان کانفیگ هم بودجه دارد تا نردبان داخلی
                // موتور بی‌سقف نماند (همان «۱۰ دقیقه معطلی»)
                launchVpnFree(freeCfg, freeActiveFrag, directBudgetMs(freeCfg.protocol))
            } else {
                val target = selectedConfig ?: return@launch
                launchVpn(target)
            }
        }
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /**
     * v2.27 — ورودیِ «کانکت سریع رایگان» (دکمهٔ کانکت خانه در حالت همه‌رایگان
     * و برای کاربرِ VIP-خاموش): مراسم اجازهٔ VPN + نوتیفیکیشن، بعد ادامهٔ کار
     * با runFreeFastConnect (که بالاتر، قبل از launcher اجازه، تعریف شده است).
     */
    fun freeFastConnect(skipPrepare: Boolean = false) {
        requestNotificationsIfNeeded()
        if (!skipPrepare) {
            val prepare = VpnService.prepare(context)
            if (prepare != null) {
                pendingFreeFast = true
                vpnPermission.launch(prepare)
                return
            }
        }
        runFreeFastConnect()
    }

    fun powerTap(allowProxy: Boolean = false) {
        when (phase) {
            Phase.CONNECTED -> {
                VpnState.phase.value = Phase.DISCONNECTING
                VpnState.freeSession.value = false // v2.9.8: قطع — نشست رایگان هم خاتمه یافته محسوب می‌شود
                freeActiveConfig = null
                context.startService(
                    Intent(context, MianboorVpnService::class.java)
                        .setAction(MianboorVpnService.ACTION_DISCONNECT),
                )
                seconds = 0
                return
            }
            Phase.DISCONNECTING -> return
            // v2.32 — لمس دکمه حین اتصال = لغو؛ نردبان رایگان با فاز
            // DISCONNECTING + پرچم fastCancel خودش را می‌بندد و سرویس هم قطع می‌شود
            Phase.CONNECTING, Phase.SCANNING -> {
                VpnState.fastCancel.value = true
                VpnState.phase.value = Phase.DISCONNECTING
                context.startService(
                    Intent(context, MianboorVpnService::class.java)
                        .setAction(MianboorVpnService.ACTION_DISCONNECT),
                )
                seconds = 0
                return
            }
            else -> Unit
        }
        requestNotificationsIfNeeded()
        if (!AppPrefs.isConfigured(context)) {
            showSetup = true
            return
        }
        if (!premium && trialLocked) {
            plansReason = "trial-over"
            toast(t.trialOverUpsell)
            return
        }
        // v2.28 — صداقت: حالت پروکسی (تنظیمات) TUN ندارد؛ اگر دکمهٔ اصلی اتصال با
        // آن وصل شود، کاربر «متصل» می‌بیند ولی مرورگرش با آی‌پی ایران می‌ماند —
        // دقیقاً گزارشِ «وصل شدم ولی IP ایران است». الان صادقانه می‌پرسیم:
        // اتصال واقعی VPN، یا ادامه با آگاهی در حالت پروکسی.
        if (!allowProxy && AppPrefs.proxyMode(context)) {
            proxyModeWarn = true
            return
        }
        // v2.27 — VIP خاموش؟ دکمهٔ کانکت خانه = سریع‌ترین نود زندهٔ بخش اینترنت
        // رایگان با همان پروتکل‌های موجود (vless/vmess/trojan/ss) بر اساس پینگ
        // واقعیِ تونل — نه عدد ساختگی، نه ارور «سروری منتشر نشده». منطق اتصال
        // بخش رایگان یک کاراکتر هم عوض نمی‌شود؛ این فقط مسیریابیِ دکمه است.
        // در حالت همه‌رایگان همهٔ کانفیگ‌ها برای همه آزاد است — همان مسیر عادی.
        if (!premium && !freeAll && freeNetOn) {
            freeFastConnect()
            return
        }
        val target = selectedConfig ?: bestConfig
        if (target == null) {
            // v2.27 — تا وقتی بخش اینترنت رایگان از پنل خاموش نشده، هیچ‌وقت
            // ارور «سروری منتشر نشده» نه — حتی برای کاربر VIP با لیست خالی؛
            // کاربر به سریع‌ترین مسیر زندهٔ بخش رایگان وصل می‌شود
            if (freeNetOn) {
                freeFastConnect()
                return
            }
            toast(t.noServers)
            return
        }
        // if the selected server looks dead, quietly fall back to the fastest one
        val chosen = if ((pings[target.key] ?: target.ping) >= 900) bestConfig ?: target else target
        selectedKey = chosen.key
        AppPrefs.setSelectedKey(context, chosen.key)
        val prepare = VpnService.prepare(context)
        if (prepare != null) {
            pendingTarget = chosen
            vpnPermission.launch(prepare)
        } else {
            launchVpn(chosen)
        }
    }

    // v3.2 — لمس ویجت خانه: وصل اگر وصل نیست، قطع اگر وصل/در حال اتصال است.
    // اینجا بعد از تعریف powerTap/freeFastConnect است — مرجع جلو در همان scope مجاز نیست.
    LaunchedEffect(widgetTap.longValue) {
        if (widgetTap.longValue <= 0L) return@LaunchedEffect
        kotlinx.coroutines.delay(350) // چند لحظه برای آماده‌شدن UI
        when (VpnState.phase.value) {
            Phase.CONNECTED, Phase.CONNECTING, Phase.BLOCKED -> powerTap()
            else -> freeFastConnect()
        }
    }

    /**
     * v2.9.8 — وصل‌شدن از بخش «اینترنت رایگان»: همان مسیر عادی (prepare → start)
     * ولی کانفیگ رایگان در سیستم سرورهای اپ ثبت نمی‌شود (selectedKey نمی‌گیرد)،
     * مصرفش در سهمیهٔ اپ حساب نمی‌شود و failover عادی آن را نمی‌بُرد.
     */
    fun freeConnect(server: ConfigItem, fragRequired: Boolean = false) {
        requestNotificationsIfNeeded()
        // v2.32.1 — تپ مستقیم روی خانهٔ موتوردار هم بودجه دارد؛ وگرنه نردبان
        // داخلی موتور تا ۲۷۰ ثانیه می‌توانست کار کند (همان «۱۰ دقیقه معطلی»)
        val engineBudget = directBudgetMs(server.protocol)
        val prepare = VpnService.prepare(context)
        if (prepare != null) {
            pendingTarget = server
            pendingFree = true
            pendingFreeFrag = fragRequired
            vpnPermission.launch(prepare)
        } else {
            launchVpnFree(server, fragRequired, engineBudget)
        }
    }

    /**
     * v2.9.2 — وصل‌شدن از بخش اضطراری: همان مسیر عادی (prepare → launchVpn) فقط
     * با تحمیل حالت سخت‌گیر (fragment). تنظیمات کاربر دست نمی‌خورد.
     */
    fun emergencyConnect(server: ConfigItem) {
        requestNotificationsIfNeeded()
        val prepare = VpnService.prepare(context)
        if (prepare != null) {
            pendingTarget = server
            pendingEmergency = true
            vpnPermission.launch(prepare)
        } else {
            launchVpn(server, "strict")
        }
    }

    // ── orders & entitlement ──
    /**
     * ثبت سفارش خرید — روی سرور ذخیره می‌شود تا در تب Orders پنل مدیر ظاهر شود.
     * onResult با شناسه‌ی واقعی سرور (یا شناسه محلی در حالت آفلاین) صدا می‌شود.
     */
    fun createOrder(plan: String, via: String, onResult: (String) -> Unit) {
        val price = when (plan) { "p1" -> 200_000L; "p3" -> 400_000L; else -> 700_000L }
        scope.launch(Dispatchers.IO) {
            val remoteId = runCatching {
                MianboorApi.submitOrder(
                    AppPrefs.serverUrl(context), AppPrefs.clientToken(context), deviceId, plan, via,
                )
            }.getOrNull()
            val id = remoteId ?: "MB-${(1000..9999).random()}"
            if (remoteId == null) {
                // آفلاین — سفارش محلی نگه داشته شود تا بعداً دنبال شود
                withContext(Dispatchers.Main) {
                    orders = listOf(Order(id, plan, price, deviceId, via, System.currentTimeMillis(), "pending")) + orders
                    AppPrefs.setOrders(context, orders)
                }
                // در صندوق ارسال هم بگذار تا با sync بعدی دوباره به سرور فرستاده شود
                val unsent = AppPrefs.unsentOrders(context)
                unsent.put(org.json.JSONObject().put("plan", plan).put("via", via))
                AppPrefs.setUnsentOrders(context, unsent)
            }
            withContext(Dispatchers.Main) {
                toast(t.orderPlacedToast)
                onResult(id)
            }
        }
    }

    /** تأیید/رد سفارش روی سرور — دستگاه خریدار با sync بعدی پرمیوم می‌شود.
     *  v2.27 — ۳ تلاش با فاصله + پیام صادقانه: «نرسیدیم» با «سرور رد کرد» فرق دارد. */
    fun serverOrderAction(id: String, action: String) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        val fa = AppPrefs.lang(context) == "fa"
        if (!url.startsWith("http") || key.isBlank()) {
            toast(if (fa) "اول کلید سرور را در تب Server ذخیره کن" else "Set the server key in the Server tab first")
            return
        }
        scope.launch(Dispatchers.IO) {
            var res: Boolean? = null
            for (attempt in 0 until 3) {
                res = runCatching { MianboorApi.adminOrderAction(url, key, id, action) }.getOrNull()
                if (res == true) break // v2.27: true = نشست — تلاش‌های بعدی قطع (تأیید دوباره ممنوع)
                if (attempt < 2) kotlinx.coroutines.delay(1500)
            }
            withContext(Dispatchers.Main) {
                toast(
                    when {
                        res == true && action == "approve" -> "Approved — user gets premium on their next sync"
                        res == true -> "Order rejected"
                        res == null -> if (fa) "ذخیره نشد — اتصال سرور را چک کن" else "Save failed — check server connection"
                        else -> if (fa) "سرور رد کرد — کلید مدیر را چک کن" else "Server rejected — check the admin key"
                    },
                )
                loadAdminData()
                refreshRemote()
            }
        }
    }

    /** پرمیوم‌کردن مستقیم دستگاه (خرید تلگرامی) یا لغو آن. days=0 یعنی لغو.
     *  v2.27 — ۳ تلاش با فاصله روی اپراتورهای ایران + پیام صادقانهٔ جدا برای
     *  «نرسیدیم» و «سرور رد کرد» — دیگر هیچ شکستی بی‌صدا یا گمراه‌کننده نیست. */
    fun serverDevicePremium(targetDevice: String, days: Int) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        val fa = AppPrefs.lang(context) == "fa"
        if (!url.startsWith("http") || key.isBlank()) {
            toast(if (fa) "اول کلید سرور را در تب Server ذخیره کن" else "Set the server key in the Server tab first")
            return
        }
        scope.launch(Dispatchers.IO) {
            var res: Boolean? = null
            for (attempt in 0 until 3) {
                res = runCatching { MianboorApi.adminDevicePremium(url, key, targetDevice, days) }.getOrNull()
                // v2.27: true = نشست — حلقه باید واقعاً بشکند؛ grant تجمعی است
                // (+30d سه بار = ۹۰ روز!) و order/premium هیچ‌وقت دوباره زده نشود
                if (res == true) break
                if (attempt < 2) kotlinx.coroutines.delay(1500)
            }
            withContext(Dispatchers.Main) {
                toast(
                    when {
                        res == true && days > 0 -> "$targetDevice premium for $days days — they get it on next sync"
                        res == true -> "$targetDevice downgraded to free"
                        res == null -> if (fa) "ذخیره نشد — اتصال سرور را چک کن" else "Save failed — check server connection"
                        else -> if (fa) "سرور رد کرد — کلید مدیر را چک کن" else "Server rejected — check the admin key"
                    },
                )
                loadAdminData()
                refreshRemote()
            }
        }
    }

    /** ذخیره‌ی اطلاعات کارت‌به‌کارت روی سرور (در اپ همه‌ی کاربران دیده می‌شود).
     *  v2.27 — پیام صادقانهٔ جدا برای «نرسیدیم» و «سرور رد کرد». */
    fun savePayInfo(info: PayInfo) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        val fa = AppPrefs.lang(context) == "fa"
        if (!url.startsWith("http") || key.isBlank()) {
            toast(if (fa) "اول کلید سرور را در تب Server ذخیره کن" else "Set the server key in the Server tab first")
            return
        }
        scope.launch(Dispatchers.IO) {
            // v2.27 — مثل سوییچ‌ها: ۳ تلاش با فاصله؛ مسیر پل در شکست از لایهٔ ServerLink
            var res: Boolean? = null
            for (attempt in 0 until 3) {
                res = runCatching { MianboorApi.adminSavePayInfo(url, key, info) }.getOrNull()
                if (res == true) break // موفق — تلاش‌های بعدی بیهوده است
                if (attempt < 2) kotlinx.coroutines.delay(1500)
            }
            withContext(Dispatchers.Main) {
                when {
                    res == true -> {
                        payInfo = info
                        toast(if (fa) "ذخیره شد — همین حالا برای همهٔ کاربران دیده می‌شود" else "Payment info saved — users see it instantly")
                    }
                    res == null -> toast(if (fa) "ذخیره نشد — اتصال سرور را چک کن" else "Save failed — check server connection")
                    else -> toast(if (fa) "سرور رد کرد — کلید مدیر را چک کن" else "Server rejected — check the admin key")
                }
            }
        }
    }

    /** تست کلید/رمز مدیر (دکمه در تب Server) — کلید یا کوکی هرکدام کار کند موفق. */
    fun testServerKey(key: String, onResult: (Boolean) -> Unit) {
        val url = AppPrefs.serverUrl(context)
        scope.launch(Dispatchers.IO) {
            // v2.25 — روی سرورِ سرد اولین تلاش ممکن است تایم‌اوت شود؛
            // یک‌بار بعد از ۱٫۵ ثانیه دوباره امتحان می‌شود
            var ok = MianboorApi.adminTestAny(url, key, AppPrefs.adminServerPass(context))
            if (!ok) {
                kotlinx.coroutines.delay(1500)
                ok = MianboorApi.adminTestAny(url, key, AppPrefs.adminServerPass(context))
            }
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }

    // ── v2.25 — کلیدهای دسترس‌پذیری اپ از پنل مدیر ──────────────────
    // فروش VIP روشن/خاموش (app_mode) + بخش اینترنت رایگان روشن/خاموش.
    // روی سرور ذخیره می‌شود؛ همهٔ اپ‌های باز تا ~۳۰ ثانیه بعد خودشان می‌گیرند.
    fun setAppFlags(sell: Boolean, freeNet: Boolean) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        val fa = AppPrefs.lang(context) == "fa"
        if (!url.startsWith("http") || key.isBlank()) {
            toast(if (fa) "اول کلید سرور را در همین تب ذخیره کن" else "Save the server key first")
            return
        }
        scope.launch(Dispatchers.IO) {
            // v2.27 — روی اپراتورهای ایران اولین تلاش زیاد تایم‌اوت می‌شود؛
            // ۳ بار با فاصلهٔ ۱٫۵ ثانیه + خود لایهٔ ServerLink در شکست، مسیر پل را می‌گذارد؛
            // موفقیت با break واقعی قطع می‌شود
            var ok = false
            for (attempt in 0 until 3) {
                ok = runCatching { MianboorApi.adminSetFlags(url, key, sell, freeNet) }.getOrDefault(false)
                if (ok) break
                if (attempt < 2) kotlinx.coroutines.delay(1500)
            }
            withContext(Dispatchers.Main) {
                if (ok) {
                    AppPrefs.setServerAppMode(context, if (sell) "sell" else "free_all")
                    AppPrefs.setServerFreeNet(context, freeNet)
                    appMode = if (sell) "sell" else "free_all"
                    freeNetOn = freeNet
                    toast(
                        when {
                            !sell && freeNet -> if (fa) "حالت همه‌رایگان فعال شد — فروش VIP مخفی شد" else "Everything-free mode is ON — VIP sales hidden"
                            !sell -> if (fa) "حالت همه‌رایگان فعال شد (رایگان هم خاموش است)" else "Everything-free mode is ON (free net also off)"
                            else -> if (fa) "ذخیره شد" else "Saved"
                        }
                    )
                } else {
                    toast(if (fa) "ذخیره نشد — اتصال سرور را چک کن" else "Save failed — check server connection")
                }
            }
        }
    }

    // ── split tunneling actions ──
    fun setSplitMode(mode: String) {
        splitMode = mode
        AppPrefs.setSplitMode(context, mode)
    }

    fun toggleSplitApp(pkg: String) {
        val next = if (pkg in splitApps) splitApps - pkg else splitApps + pkg
        splitApps = next
        AppPrefs.setSplitApps(context, next)
    }

    fun clearSplit() {
        splitApps = emptyList()
        AppPrefs.setSplitApps(context, emptyList())
    }

    // ── admin actions ──
    fun toggleConfig(key: String, v: Boolean) {
        if (key.startsWith("srv:")) {
            disabledOv = if (v) disabledOv - key else disabledOv + key
            AppPrefs.setStringSet(context, "disabled_ov", disabledOv)
            serverAdminSync(key.removePrefix("srv:"), JSONObject().put("active", v))
        } else {
            val locals = AppPrefs.localConfigs(context).map {
                if ("loc:${it.id}" == key) it.copy(enabled = v) else it
            }
            AppPrefs.setLocalConfigs(context, locals)
        }
        rebuildConfigs()
    }

    fun deleteConfig(key: String) {
        if (key.startsWith("srv:")) {
            hiddenOv = hiddenOv + key
            AppPrefs.setStringSet(context, "hidden_ov", hiddenOv)
            serverAdminSync(key.removePrefix("srv:"), delete = true)
        } else {
            AppPrefs.setLocalConfigs(
                context,
                AppPrefs.localConfigs(context).filter { "loc:${it.id}" != key },
            )
        }
        rebuildConfigs()
    }

    fun togglePremium(key: String) {
        val cur = premiumOv[key] == true
        premiumOv = premiumOv + (key to !cur)
        AppPrefs.setPremiumOv(context, premiumOv)
        rebuildConfigs()
        if (key.startsWith("srv:")) {
            serverAdminSync(key.removePrefix("srv:"), JSONObject().put("premium", !cur))
        }
    }

    /**
     * Add a config from the admin panel.
     * With a server key configured, the config is published to the server so
     * every device in the target category (free/premium) receives it on the
     * next sync. Without a key it stays on this device only.
     * v2.21: پیام خطای واقعی سرور نشان داده می‌شود — دیگر شکست بی‌صدا نیست.
     */
    fun addConfig(name: String, country: String, link: String, prem: Boolean) {
        val url = AppPrefs.serverUrl(context)
        val key = AppPrefs.adminServerKey(context)
        if (url.startsWith("http")) {
            if (key.isBlank()) {
                // قبلاً بی‌صدا فقط لوکال ذخیره می‌شد — حالا مدیر می‌فهمد چرا انتشار نشد
                AppPrefs.addLocalConfig(context, name, country, link, prem)
                rebuildConfigs()
                toast(if (AppPrefs.lang(context) == "fa") "کلید سرور تنظیم نیست — فقط روی همین گوشی ذخیره شد (تب Server پنل مدیر)" else "No server key — saved on this device only (Admin › Server tab)")
                return
            }
            scope.launch(Dispatchers.IO) {
                // کلید (سرور جدید) → اگر نشد کوکی با رمز مدیر (سرور قدیمی)
                // v2.27 — دو تلاش با فاصله روی اپراتورهای ایران؛ موفقیت با break
                // واقعی قطع می‌شود تا هیچ انتشارِ موفقی دوباره POST نشود
                var srvErr = ""
                var how = "none"
                for (attempt in 0 until 2) {
                    how = runCatching {
                        MianboorApi.adminAddConfigAny(
                            url, key, AppPrefs.adminServerPass(context), name, country, link, prem,
                        ) { e -> srvErr = e }
                    }.getOrDefault("none")
                    if (how != "none") break
                    if (attempt < 1) kotlinx.coroutines.delay(1500)
                }
                withContext(Dispatchers.Main) {
                    if (how != "none") {
                        toast(
                            if (prem) "Published — premium users only"
                            else "Published — all users"
                        )
                        refreshRemote()
                    } else {
                        AppPrefs.addLocalConfig(context, name, country, link, prem)
                        rebuildConfigs()
                        val hint = when {
                            srvErr.contains("دسترسی غیرمجاز") || srvErr.contains("401") ->
                                if (AppPrefs.lang(context) == "fa") " — کلید سرور را در تب Server چک/ذخیره کن"
                                else " — check/save the server key in the Server tab"
                            srvErr.contains("نامعتبر") || srvErr.contains("400") ->
                                if (AppPrefs.lang(context) == "fa") " — فرمت لینک پشتیبانی نمی‌شود"
                                else " — link format not supported"
                            else -> ""
                        }
                        toast(
                            (if (srvErr.isNotBlank()) srvErr
                            else if (AppPrefs.lang(context) == "fa") "انتشار روی سرور ناموفق بود" else "Server publish failed") +
                                hint +
                                (if (AppPrefs.lang(context) == "fa") " · روی همین گوشی ذخیره شد" else " · saved locally")
                        )
                    }
                }
            }
        } else {
            AppPrefs.addLocalConfig(context, name, country, link, prem)
            rebuildConfigs()
            toast("Saved locally — set the server key to publish")
        }
    }

    fun openTelegram() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TG_SUPPORT))) }
    }

    /**
     * v2.3: اقدام اتصال پروکسی تلگرام از شیت — هر دو نوع داخل اپ وصل می‌شوند:
     *  - mtproto: کلاینت MTProto-پروکسی خودِ اپ (پل obfuscated2/FakeTLS روی لوکال‌هاست) —
     *    لینک tg://proxy هرگز اجرا نمی‌شود؛ هیچ پروکسی‌ای به تلگرام کاربر اضافه نمی‌شود
     *    (با پایان اشتراک و حذف از پنل، دسترسی کامل قطع می‌شود).
     *  - socks: تونل VPN با آپ‌استریم socks همان پروکسی.
     *  v2.28 — ریشه‌کنی باگ «وصل ولی آی‌پی ایران»: هر دو نوع، allowlist
     *  «فقط-تلگرام» را خود سرویس VPN اعمال می‌کند (وقتی tg socks/mtproto در
     *  intent هست، TG_APP_PACKAGES وارد TUN می‌شود). دیگر وضعیت سراسری
     *  تونل‌گذاری کاربر دست‌کاری نمی‌شود؛ پس نشست بعدیِ عادی/رایگان/سریع
     *  هرگز allowlist تلگرام را به‌ارث نمی‌برد و مرورگر بیرون از تونل نمی‌ماند.
     */
    fun connectTgProxy(p: com.mianboor.vpn.TgProxy) {
        tgOpen = false
        requestNotificationsIfNeeded()
        val prepare = VpnService.prepare(context)
        if (prepare != null) {
            pendingTgSocks = p
            vpnPermission.launch(prepare)
        } else {
            launchVpnTg(p)
        }
        toast(t.tgInAppToast)
    }

    fun copyDeviceId() {
        clipboard.setText(AnnotatedString(deviceId))
        toast(t.copied)
    }

    // ── back handling ──
    // fresh pull every time the servers list is opened
    LaunchedEffect(screen) {
        if (screen == Screen.SERVERS) refreshRemote()
        if (screen == Screen.ADMIN) loadAdminData()
        if (screen == Screen.INBOX) {
            refreshNotices()
            // v2.32.1 — کاربر صندوق را باز کرد: نوتیفِ صندوق دیگر لازم نیست
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.cancel(4101)
            }
        }
        if (screen == Screen.REFERRAL) loadReferral()
    }
    BackHandler(enabled = screen in setOf(Screen.SERVERS, Screen.SETTINGS, Screen.SPLIT, Screen.INBOX, Screen.REFERRAL, Screen.SUPPORT, Screen.LOGIN, Screen.ACCOUNT, Screen.EMERGENCY, Screen.FREE, Screen.IPCHECK)) {
        screen = when (screen) {
            Screen.SERVERS, Screen.SETTINGS, Screen.INBOX -> Screen.HOME
            Screen.EMERGENCY, Screen.IPCHECK -> Screen.SETTINGS
            Screen.FREE -> Screen.HOME
            Screen.REFERRAL, Screen.SUPPORT -> Screen.ACCOUNT
            Screen.SPLIT -> Screen.ACCOUNT
            Screen.LOGIN -> Screen.ACCOUNT
            else -> Screen.HOME
        }
    }
    BackHandler(enabled = screen == Screen.ADMIN) {
        adminUnlocked = false
        screen = Screen.ACCOUNT
    }

    val uiState = when (phase) {
        Phase.CONNECTED -> "on"
        Phase.CONNECTING, Phase.SCANNING -> "connecting"
        Phase.BLOCKED -> "blocked"
        else -> "off"
    }

    val isAdmin = screen == Screen.LOGIN || screen == Screen.ADMIN

    // v2.29 — لوکیشن مقصد نشست جاری: کد کشور سرورِ وصل‌شده (عادی/رایگان/موتوری)
    // و اگر کشور آزاد نبود (خانه‌های موتوردار)، نام نمایشی همان خانه
    val liveCfg = if (VpnState.freeSession.value) freeActiveConfig else selectedConfig
    val destCc = liveCfg?.country?.takeIf { it.isNotBlank() && it != "xx" }
        ?: liveServerCountry.takeIf { it.isNotBlank() && it != "xx" }
    val destName = liveCfg?.name?.takeIf { it.isNotBlank() } ?: liveServerName

    Box(
        Modifier
            .fillMaxSize()
            .background(mb.night),
    ) {
        // ambient halo like the demo frame
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(320.dp, 220.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(mb.glow.copy(alpha = 0.08f), Color.Transparent),
                    ),
                ),
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    (fadeIn(androidx.compose.animation.core.tween(220)) +
                        slideInVertically(androidx.compose.animation.core.tween(220)) { it / 24 }) togetherWith
                        fadeOut(androidx.compose.animation.core.tween(160))
                },
                label = "screen",
                modifier = Modifier.weight(1f),
            ) { scr ->
                when (scr) {
                    Screen.HOME -> HomeScreen(
                        lang = lang,
                        state = uiState,
                        onToggle = { powerTap() },
                        seconds = seconds,
                        warn = when {
                            errorMessage != null -> errorMessage
                            !effectivePremium && trialLocked -> t.trialOverUpsell
                            else -> null
                        },
                        onPickServer = { if (!freeAll) screen = Screen.SERVERS },
                        onSupport = { openTelegram() },
                        unreadNotices = notices.count { !it.read },
                        onOpenInbox = { screen = Screen.INBOX },
                        downBytes = rxBytes,
                        upBytes = txBytes,
                        originCc = originCc,
                        showFlash = showFlash,
                        updateTag = updateTag,
                        onUpdateClick = { downloadAndInstallUpdate() },
                        onDismissUpdate = { updateTag = null },
                        quotaWarnPct = if (!effectivePremium && !trialLocked && usedGb >= FREE_QUOTA_GB * 0.8)
                            ((usedGb / FREE_QUOTA_GB) * 100).toInt().coerceIn(80, 99) else null,
                        expiryDays = if (premium) {
                            val d = ((entitlement.expiresAt - System.currentTimeMillis()) / 86_400_000L).toInt()
                            if (d in 0..3) d else null
                        } else null,
                        onRenew = { if (!freeAll) plansReason = "renew" },
                        stealthOn = stealth == "strict",
                        onOpenTgProxy = { tgOpen = true },
                        // v2.9.8: وقتی تونل رایگان فعاله، کارت سرور باید همان را نشان بدهد
                        server = if (VpnState.freeSession.value) freeActiveConfig else selectedConfig,
                        // v2.29 — لوکیشن کشور مقصد همیشه زیر وضعیت اتصال دیده می‌شود
                        destCc = destCc,
                        destName = destName,
                        // v2.32 — «هر اتصال فقط پرچم + پروتکل + کانال»
                        protocolName = liveProtocol,
                        // v2.25 — بخش رایگان فقط وقتی از پنل مدیر خاموش نشده دیده می‌شود
                        freeVisible = freeNetOn,
                        onOpenFree = { if (freeNetOn) screen = Screen.FREE else toast(t.freeDisabled) },
                        favServers = favorites
                            .mapNotNull { key -> liveConfigs.firstOrNull { it.key == key } },
                        onFavSelect = { key ->
                            selectedKey = key
                            AppPrefs.setSelectedKey(context, key)
                        },
                        // ── v2.17: نمودار زنده + حالت‌های سریع ──
                        downBps = curDownBps,
                        upBps = curUpBps,
                        histDown = histDown,
                        histUp = histUp,
                        profileMode = profileMode,
                        // v2.31 — onProfile حذف شد: دکمه‌های حالت از صفحهٔ اصلی برداشته شدند
                    )
                    Screen.INBOX -> InboxScreen(
                        lang = lang,
                        notices = notices,
                        onOpenNotice = { id ->
                            notices = notices.map { if (it.id == id) it.copy(read = true) else it }
                            AppPrefs.setNoticesCache(context, notices)
                            scope.launch(Dispatchers.IO) {
                                MianboorApi.markNoticeRead(AppPrefs.serverUrl(context), AppPrefs.clientToken(context), deviceId, id)
                            }
                        },
                        onMarkAll = {
                            val unreadIds = notices.filter { !it.read }.map { it.id }
                            notices = notices.map { it.copy(read = true) }
                            AppPrefs.setNoticesCache(context, notices)
                            scope.launch(Dispatchers.IO) {
                                unreadIds.forEach { id ->
                                    MianboorApi.markNoticeRead(AppPrefs.serverUrl(context), AppPrefs.clientToken(context), deviceId, id)
                                }
                            }
                        },
                        onBack = { screen = Screen.HOME },
                    )
                    Screen.SERVERS -> ServersScreen(
                        lang = lang,
                        configs = liveConfigs,
                        selectedKey = selectedKey,
                        premiumUser = effectivePremium,
                        syncing = syncing,
                        syncOk = syncOk,
                        lastSyncAt = lastSyncAt,
                        favorites = favorites,
                        onToggleFav = { key ->
                            val next = if (key in favorites) favorites - key else favorites + key
                            favorites = next
                            AppPrefs.setFavorites(context, next)
                        },
                        onSpeedTest = {
                            if (VpnState.phase.value == Phase.CONNECTED) speedOpen = true
                            else toast(t.speedNeedConn)
                        },
                        onImport = { importOpen = true },
                        onRefresh = { refreshRemote { ok -> if (!ok && syncOk != false) toast(t.errNetwork) } },
                        onSelect = { key ->
                            selectedKey = key
                            AppPrefs.setSelectedKey(context, key)
                            screen = Screen.HOME
                        },
                        onPremiumTap = { if (!freeAll) plansReason = "premium-lock" },
                        onBack = { screen = Screen.HOME },
                        groupCountry = groupCountry,
                        sortMode = sortMode,
                        onToggleSort = {
                            sortMode = if (sortMode == "ping") "az" else "ping"
                            AppPrefs.setSortMode(context, sortMode)
                        },
                        serverHost = runCatching {
                            android.net.Uri.parse(AppPrefs.serverUrl(context)).host ?: ""
                        }.getOrDefault(""),
                        syncError = AppPrefs.lastSyncError(context),
                        // ── v2.9.7: تست واقعی تک‌سرور ──
                        testing = rowTesting,
                        onTestRow = { key -> testRow(key) },
                    )
                    Screen.ACCOUNT -> AccountScreen(
                        lang = lang,
                        // v2.27 — لوگوی/کارت طلایی پرمیوم فقط با پرمیوم واقعی؛ در حالت
                        // «همه‌چیز رایگان» هیچ رد طلایی فروش نباید دیده شود
                        premium = premium,
                        // v2.25 — در حالت «همه‌چیز رایگان» تمام UIهای فروش مخفی می‌شوند
                        freeAll = freeAll,
                        planId = entitlement.plan,
                        expiresAt = entitlement.expiresAt,
                        trialLocked = trialLocked,
                        usedGb = usedGb,
                        splitCount = splitApps.size,
                        splitMode = splitMode,
                        deviceId = deviceId,
                        killSwitch = killSwitch,
                        onKillSwitch = { v -> killSwitch = v; AppPrefs.setKillSwitch(context, v) },
                        failover = failover,
                        onFailover = { v -> failover = v; AppPrefs.setFailover(context, v) },
                        autoReconnect = autoReconn,
                        onAutoReconnect = { v -> autoReconn = v; AppPrefs.setAutoReconnect(context, v) },
                        onOpenSplit = { screen = Screen.SPLIT },
                        // v2.27 — در حالت رایگان شیت فروش هرگز باز نمی‌شود
                        onUpgrade = { if (!freeAll) plansReason = "renew" },
                        onSupport = { openTelegram() },
                        onOpenReferral = { screen = Screen.REFERRAL },
                        // v3.1 — چت پشتیبانی ویژهٔ پرمیوم؛ دور زدن UI هم بسته است
                        // (این مسیر فقط از ردیف پرمیوم‌شدهٔ حساب باز می‌شود، ولی سفت‌کاریِ مضاعف)
                        onOpenSupportChat = { if (premium) screen = Screen.SUPPORT else plansReason = "renew" },
                        onOpenWallet = {
                            loadWallet()
                            screen = Screen.WALLET
                        },
                        onOpenPrivacy = { screen = Screen.PRIVACY },
                        onOpenInbox = { screen = Screen.INBOX },
                        unreadCount = notices.count { !it.read },
                        serverName = selectedConfig?.name ?: "",
                        serverHost = selectedConfig?.host ?: "",
                        vpnOn = phase == Phase.CONNECTED,
                        // v2.36 — در حالت همه‌رایگان بخش سرورها مخفی است؛ مسیر حساب هم بسته می‌شود
                        onOpenServers = { if (!freeAll) screen = Screen.SERVERS },
                        onDeleteAcc = {
                            AppPrefs.wipeAll(context)
                            toast(t.deleteAccDone)
                            context.startActivity(
                                Intent(context, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                            )
                            (context as? android.app.Activity)?.finish()
                        },
                        // ── v2.9.7: قفل اپ با اثر انگشت ──
                        bioLock = bioLockOn,
                        onBioLock = { v ->
                            val biometricOk = bioHasBiometric()
                            if (v && !biometricOk && AppPrefs.appPass(context).isBlank()) {
                                toast(t.bioNeedPass)
                            } else {
                                bioLockOn = v
                                AppPrefs.setBioLock(context, v)
                            }
                        },
                        giftDays = refInfo?.giftDays ?: 0,
                        toast = { toast(it) },
                    )
                    Screen.WALLET -> WalletScreen(
                        lang = lang,
                        wallet = walletInfo,
                        busy = walletBusy,
                        onRedeem = { redeemWallet(it) },
                        onBack = { screen = Screen.ACCOUNT },
                    )
                    Screen.PRIVACY -> PrivacyScreen(
                        lang = lang,
                        onBack = { screen = Screen.ACCOUNT },
                    )
                    Screen.REFERRAL -> ReferralScreen(
                        lang = lang,
                        code = refInfo?.code ?: "",
                        giftDays = refInfo?.giftDays ?: 0,
                        friends = refInfo?.friends ?: emptyList(),
                        busy = refBusy,
                        prefill = refPrefill,
                        onClaim = { claimRefGift() },
                        onRegister = { registerReferralCode(it) },
                        onBack = { screen = Screen.ACCOUNT },
                        toast = { toast(it) },
                    )
                    Screen.SUPPORT -> SupportChatScreen(
                        lang = lang,
                        serverUrl = AppPrefs.serverUrl(context),
                        onBack = { screen = Screen.ACCOUNT },
                        onHumanSupport = { openTelegram() },
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        lang = lang,
                        setLang = onLang,
                        theme = themeName,
                        setTheme = onTheme,
                        pingLive = pingLive,
                        setPingLive = { v -> pingLive = v; AppPrefs.setPingLive(context, v) },
                        blockQuic = blockQuic,
                        setBlockQuic = { v ->
                            blockQuic = v
                            AppPrefs.setBlockQuic(context, v)
                            // اگر VPN وصل است، تونل با تنظیم جدید دوباره برقرار شود
                            if (VpnState.phase.value == Phase.CONNECTED) {
                                val target = selectedConfig
                                if (target != null) {
                                    VpnState.phase.value = Phase.DISCONNECTING
                                    context.startService(
                                        Intent(context, MianboorVpnService::class.java).apply {
                                            action = MianboorVpnService.ACTION_DISCONNECT
                                        }
                                    )
                                    scope.launch {
                                        delay(900)
                                        launchVpn(target)
                                    }
                                }
                            }
                        },
                        killSwitch = killSwitch,
                        setKillSwitch = { v -> killSwitch = v; AppPrefs.setKillSwitch(context, v) },
                        failover = failover,
                        setFailover = { v -> failover = v; AppPrefs.setFailover(context, v) },
                        autoReconn = autoReconn,
                        setAutoReconn = { v -> autoReconn = v; AppPrefs.setAutoReconnect(context, v) },
                        stealth = stealth,
                        setStealth = { v ->
                            stealth = v
                            AppPrefs.setStealth(context, v)
                            reconnectWithPrefs()
                        },
                        dnsMode = dnsMode,
                        setDnsMode = { v ->
                            dnsMode = v
                            AppPrefs.setDnsMode(context, v)
                            // v2.1: اعمال فوری — تونل وصل با DNS جدید ری‌استارت می‌شود
                            reconnectWithPrefs(t.dnsAppliedToast)
                        },
                        dnsCustom = dnsCustom,
                        setDnsCustom = { v ->
                            dnsCustom = v
                            AppPrefs.setDnsCustom(context, v)
                            reconnectWithPrefs(t.dnsAppliedToast)
                        },
                        onOpenPrivacy = { screen = Screen.PRIVACY },
                        onSupport = { openTelegram() },
                        onBack = { screen = Screen.HOME },
                        // ── v2.7 ──
                        guardianOn = guardian.isNotEmpty(),
                        onOpenGuardian = { screen = Screen.GUARDIAN },
                        proxyMode = proxyMode,
                        setProxyMode = { v ->
                            proxyMode = v
                            AppPrefs.setProxyMode(context, v)
                            // تونل وصل باید با مود جدید دوباره برپا شود (TUN ↔ بدون TUN)
                            if (VpnState.phase.value == Phase.CONNECTED) reconnectWithPrefs()
                        },
                        mux = mux,
                        setMux = { v ->
                            mux = v
                            AppPrefs.setMux(context, v)
                            reconnectWithPrefs(t.applyNextConn)
                        },
                        tetherOn = tetherOn,
                        onToggleTether = { v ->
                            tetherOn = v
                            AppPrefs.setTetherOn(context, v)
                            if (v) toast(t.tetherOnToast)
                            if (VpnState.phase.value == Phase.CONNECTED) reconnectWithPrefs()
                        },
                        socksPort = socksPort,
                        setSocksPort = { v ->
                            if (v in 1024..65535) {
                                socksPort = v
                                AppPrefs.setSocksPort(context, v)
                            }
                        },
                        batteryOff = batteryOff,
                        onToggleBattery = {
                            runCatching {
                                context.startActivity(
                                    Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                        .setData(android.net.Uri.parse("package:${context.packageName}"))
                                )
                            }
                        },
                        groupCountry = groupCountry,
                        setGroupCountry = { v ->
                            groupCountry = v
                            AppPrefs.setGroupCountry(context, v)
                        },
                        blockIr = blockIr,
                        setBlockIr = { v ->
                            blockIr = v
                            AppPrefs.setBlockIr(context, v)
                            reconnectWithPrefs(t.applyNextConn)
                        },
                        // ── v2.9.7: fragment + آپدیت خودکار اشتراک ──
                        fragment = fragmentOn,
                        setFragment = { v ->
                            fragmentOn = v
                            AppPrefs.setFragment(context, v)
                            reconnectWithPrefs(t.applyNextConn)
                        },
                        subAuto = subAutoOn,
                        setSubAuto = { v ->
                            subAutoOn = v
                            AppPrefs.setSubAuto(context, v)
                        },
                        onOpenVersion = { screen = Screen.VERSION },
                        onEmergency = { screen = Screen.EMERGENCY },
                        // ── v2.17: ابزارها + تایمر + پشتیبان ──
                        onOpenIpCheck = { screen = Screen.IPCHECK },
                        disconnectAfterMin = disconnectAfterMin,
                        setDisconnectAfterMin = { v ->
                            disconnectAfterMin = v
                            AppPrefs.setDisconnectAfterMin(context, v)
                        },
                        autoConnectAt = autoConnectAt,
                        setAutoConnectAt = { v ->
                            autoConnectAt = v
                            AppPrefs.setAutoConnectAt(context, v)
                            if (v.isBlank()) VpnTimer.cancel(context) else VpnTimer.arm(context, v)
                        },
                        onExportBackup = { exportBackup.launch("mianboor-backup.json") },
                        onImportBackup = {
                            importBackup.launch(
                                arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"),
                            )
                        },
                    )
                    // v2.13: the free section is its own room; after connect stay there
                    Screen.FREE -> FreeScreen(
                        lang = lang,
                        onBack = { screen = Screen.HOME },
                        onConnect = { ci, frag ->
                            freeConnect(ci, frag)
                        },
                    )
                    Screen.EMERGENCY -> EmergencyScreen(
                        lang = lang,
                        serverUrl = AppPrefs.serverUrl(context),
                        clientToken = AppPrefs.clientToken(context),
                        onBack = { screen = Screen.SETTINGS },
                        onConnect = { ci ->
                            screen = Screen.HOME
                            emergencyConnect(ci)
                        },
                    )
                    Screen.IPCHECK -> IpCheckScreen(
                        lang = lang,
                        onBack = { screen = Screen.SETTINGS },
                    )
                    Screen.GUARDIAN -> GuardianScreen(
                        lang = lang,
                        enabled = guardian,
                        onToggle = { id ->
                            val next = if (id in guardian) guardian - id else guardian + id
                            guardian = next
                            AppPrefs.setGuardian(context, next)
                            reconnectWithPrefs(t.applyNextConn)
                        },
                        onBack = { screen = Screen.SETTINGS },
                    )
                    Screen.VERSION -> VersionScreen(
                        lang = lang,
                        version = BuildConfig.VERSION_NAME,
                        state = verState,
                        onCheck = { checkForUpdate() },
                        onDownload = { downloadUpdate() },
                        onInstall = { installUpdate() },
                        onPerm = { requestInstallPerm() },
                        onBack = { verState = VerState.Idle; screen = Screen.SETTINGS },
                    )
                    Screen.SPLIT -> SplitScreen(
                        lang = lang,
                        mode = splitMode,
                        apps = splitApps,
                        installed = installedApps,
                        onSetMode = { setSplitMode(it) },
                        onToggleApp = { toggleSplitApp(it) },
                        onClear = { clearSplit() },
                        onBack = { screen = Screen.ACCOUNT },
                    )
                    Screen.LOGIN -> AdminLogin(
                        check = { u, p -> AppPrefs.checkAdminLogin(context, u, p) },
                        onSuccess = {
                            adminUnlocked = true
                            screen = Screen.ADMIN
                        },
                        onCancel = { screen = Screen.ACCOUNT },
                    )
                    Screen.ADMIN -> AdminPanel(
                        codes = adminCodes,
                        onCodes = { loadAdminCodes() },
                        onCreateCode = { type, amount, percent, code -> createCode(type, amount, percent, code) },
                        onDeleteCode = { type, code -> deleteCode(type, code) },
                        tgProxies = adminTgProxies,
                        onTgRefresh = { loadAdminTgProxies() },
                        onAddTgProxy = { link, title -> addAdminTgProxy(link, title) },
                        onDeleteTgProxy = { id -> deleteAdminTgProxy(id) },
                        onTgFlag = { id, cc -> changeTgProxyFlag(id, cc) },
                        configs = configs,
                        orders = serverOrders,
                        devices = serverDevices,
                        ownDeviceId = deviceId,
                        blockRoot = blockRoot,
                        serverKey = AppPrefs.adminServerKey(context),
                        payInfo = payInfo,
                        adminBusy = adminBusy,
                        // v2.25 — خطای صادقانهٔ پنل + نوار تلاش دوباره، و کلیدهای حالت اپ
                        adminError = adminError,
                        onRetryAdmin = { loadAdminData() },
                        sellFlag = appMode != "free_all",
                        freeNetFlag = freeNetOn,
                        onSetFlags = { sell, free -> setAppFlags(sell, free) },
                        onServerKey = { k ->
                            AppPrefs.setAdminServerKey(context, k)
                            if (k.isNotBlank()) { refreshRemote(); loadAdminData() }
                            rebuildConfigs()
                        },
                        onTestKey = { k, cb -> testServerKey(k, cb) },
                        onSavePayInfo = { savePayInfo(it) },
                        notices = adminNotices,
                        onAddNotice = { title, body, ntype, aud, channels ->
                            scope.launch(Dispatchers.IO) {
                                val ok = MianboorApi.adminAddNotice(
                                    AppPrefs.serverUrl(context), AppPrefs.adminServerKey(context),
                                    title, body, ntype, aud, channels,
                                )
                                withContext(Dispatchers.Main) {
                                    val fa = AppPrefs.lang(context) == "fa"
                                    toast(if (ok) (if (fa) "اعلان ارسال شد" else "Notice sent") else (if (fa) "ارسال ناموفق بود" else "Send failed"))
                                    if (ok) loadAdminData()
                                }
                            }
                        },
                        onDeleteNotice = { id ->
                            scope.launch(Dispatchers.IO) {
                                MianboorApi.adminDeleteNotice(AppPrefs.serverUrl(context), AppPrefs.adminServerKey(context), id)
                                withContext(Dispatchers.Main) {
                                    loadAdminData()
                                    refreshNotices() // صندوق خودِ مدیر (سمت کاربر) هم بلافاصله تازه شود
                                }
                            }
                        },
                        latestSettings = adminLatest,
                        onPublishUpdate = { ver, code, u ->
                            if (AppPrefs.adminServerKey(context).isBlank()) {
                                toast(t.updNoKey)
                            } else {
                                scope.launch(Dispatchers.IO) {
                                    val ok = MianboorApi.adminSetLatest(AppPrefs.serverUrl(context), AppPrefs.adminServerKey(context), ver, code, u)
                                    withContext(Dispatchers.Main) {
                                        toast(if (ok) t.updOk else t.updFail)
                                        if (ok) loadAdminData()
                                    }
                                }
                            }
                        },
                        onRefreshAdmin = { loadAdminData(); refreshRemote() },
                        onDevicePremium = { dev, days -> serverDevicePremium(dev, days) },
                        onToggleConfig = { k, v -> toggleConfig(k, v) },
                        onDeleteConfig = { k -> deleteConfig(k) },
                        onTogglePremium = { k -> togglePremium(k) },
                        onConfigFlag = { k, cc -> changeConfigFlag(k, cc) },
                        onAddConfig = { n, c, l, p -> addConfig(n, c, l, p) },
                        onOrderAction = { id, action -> serverOrderAction(id, action) },
                        onBlockRoot = { blockRoot = it },
                        onChangePass = { p ->
                            adminPass = p
                            AppPrefs.setAdminPass(context, p)
                        },
                        onExit = {
                            adminUnlocked = false
                            screen = Screen.ACCOUNT
                        },
                        serverOld = serverOld,
                        toast = { toast(it) },
                    )
                }
            }

            // ── bottom navigation (always LTR, like the demo) ──
            if (!isAdmin) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    BottomNav(
                        lang = lang,
                        screen = screen,
                        // v2.36 — «سرورها» فقط وقتی بخش پرمیوم فعال است (حالت فروش)
                        showServers = !freeAll,
                        onHome = { screen = Screen.HOME },
                        onServers = { screen = Screen.SERVERS },
                        onSettings = { screen = Screen.SETTINGS },
                        onAccountTap = { screen = Screen.ACCOUNT },
                        onAdminHold = {
                            vibrateTick(context)
                            screen = if (adminUnlocked) Screen.ADMIN else Screen.LOGIN
                        },
                    )
                }
            }
        }

        // ── plans sheet ──
        // ── v2 sheets: اسپیدتست، ورود کانفیگ ──
        if (speedOpen) {
            SpeedTestSheet(lang = lang, server = selectedConfig, socksPort = socksPort, onClose = { speedOpen = false })
        }
        if (importOpen) {
            ImportSheet(
                lang = lang,
                busy = importBusy,
                onClose = { importOpen = false },
                onAddLink = { name, country, link -> addLocalServer(name, country, link) },
                onFetchSub = { fetchSubscription(it) },
                onScanQr = { scanQr() },
                toast = { toast(it) },
                // ── v2.9.7: وضعیت اشتراک ذخیره‌شده ──
                subInfo = subInfo,
                subUpdated = subUpdated,
                onSubRefresh = { refreshSubscription(auto = false) },
                onSubRemove = { removeSubscription() },
            )
        }

        // ── v2.1: شیت پروکسی تلگرام ──
        if (tgOpen) {
            TgProxySheet(
                lang = lang,
                onClose = { tgOpen = false },
                onConnect = { connectTgProxy(it) },
            )
        }

        PlansSheet(
            // v2.27 — در حالت «همه‌چیز رایگان» فروش برای کاربر اصلاً وجود ندارد؛
            // هر مسیر باز شدن شیت بسته است
            visible = plansReason != null && !freeAll,
            lang = lang,
            reason = plansReason ?: "renew",
            payInfo = payInfo,
            walletBalance = walletInfo?.balance ?: 0L,
            onOpenWallet = {
                plansReason = null
                loadWallet()
                screen = Screen.WALLET
            },
            onWalletPay = { plan, promo -> payWithWallet(plan, promo) },
            onCheckPromo = { code, cb ->
                scope.launch(Dispatchers.IO) {
                    val pct = runCatching {
                        MianboorApi.promoCheck(AppPrefs.serverUrl(context), AppPrefs.clientToken(context), deviceId, code)
                    }.getOrNull()
                    withContext(Dispatchers.Main) { cb(pct) }
                }
            },
            onClose = { plansReason = null },
            onCreateOrder = { plan, via, onResult -> createOrder(plan, via, onResult) },
        )

        // ── v3.2 — شیت «تازه‌ها»: خلاصهٔ کاربرمحور این نسخه، فقط یک بار ──
        if (showWhatsNew) {
            WhatsNewSheet(
                lang = lang,
                version = BuildConfig.VERSION_NAME,
                onClose = {
                    AppPrefs.setSeenWhatsNew(context, BuildConfig.VERSION_NAME)
                    showWhatsNew = false
                },
            )
        }

        // ── setup sheet (rare: when no token was injected at build time) ──
        if (showSetup) {
            SetupSheet(
                lang = lang,
                initialUrl = AppPrefs.serverUrl(context),
                initialToken = AppPrefs.clientToken(context),
                onClose = { showSetup = false },
                onSave = { url, token ->
                    AppPrefs.save(context, url, token)
                    showSetup = false
                    toast(t.savedToast)
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            val remote = MianboorApi.fetchConfigs(url, token)
                            AppPrefs.setServerCache(
                                context,
                                remote.map { AppPrefs.CachedConfig(it.id, it.name, it.country, it.link, it.premium) },
                            )
                            scope.launch { rebuildConfigs() }
                        }
                    }
                },
            )
        }

        // ── پاپ‌آپ اعلان مدیریت ──
        popupNotice?.let { pn ->
            AlertDialog(
                onDismissRequest = { popupNotice = null },
                containerColor = mb.panel,
                title = { Text(pn.title, color = mb.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
                text = { Text(pn.body, color = mb.dim, fontSize = 14.sp) },
                confirmButton = {
                    Text(
                        t.popupOk,
                        color = mb.gold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                popupNotice = null
                                notices = notices.map { if (it.id == pn.id) it.copy(read = true) else it }
                                AppPrefs.setNoticesCache(context, notices)
                                scope.launch(Dispatchers.IO) {
                                    MianboorApi.markNoticeRead(AppPrefs.serverUrl(context), AppPrefs.clientToken(context), deviceId, pn.id)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                },
            )
        }

        // ── v2.28 — دیالوگ صداقتِ «حالت پروکسی»: تونل ندارد ──
        if (proxyModeWarn) {
            val faLang = lang == Lang.FA
            AlertDialog(
                onDismissRequest = { proxyModeWarn = false },
                containerColor = mb.panel,
                title = {
                    Text(
                        if (faLang) "حالت پروکسی تونل ندارد"
                        else "Proxy mode has no tunnel",
                        color = mb.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    )
                },
                text = {
                    Text(
                        if (faLang)
                            "در حالت پروکسی هیچ تونلی روی ترافیک گوشی برپا نمی‌شود — مرورگر و اپ‌ها با آی‌پی ایران می‌مانند. برای عوض‌شدن آی‌پی، اتصال واقعی VPN را انتخاب کن."
                        else
                            "In proxy mode no tunnel is set up for device traffic — your browser and apps keep the Iranian IP. Choose a real VPN connection to change your IP.",
                        color = mb.dim, fontSize = 14.sp, lineHeight = 20.sp,
                    )
                },
                dismissButton = {
                    Text(
                        if (faLang) "ادامهٔ حالت پروکسی" else "Continue in proxy mode",
                        color = mb.dim,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                proxyModeWarn = false
                                // ادامهٔ آگاهانهٔ حالت پروکسی — تنظیم دست‌نخورده می‌ماند؛
                                // فقط این اتصال بدون تونل برپا می‌شود
                                powerTap(allowProxy = true)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                },
                confirmButton = {
                    Text(
                        if (faLang) "اتصال واقعی VPN" else "Real VPN connection",
                        color = mb.gold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                proxyModeWarn = false
                                AppPrefs.setProxyMode(context, false)
                                proxyMode = false
                                powerTap()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                },
            )
        }

        // ── toast ──
        com.mianboor.vpn.ui.ToastHost(
            message = toastMsg,
            visible = toastMsg != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 52.dp, start = 24.dp, end = 24.dp),
        )

        // ── v2.9.7: قفل اپ — روی همهٔ چیزها (آخرین فرزند Box) ──
        if (locked) {
            LockOverlay(
                lang = lang,
                hasPass = AppPrefs.appPass(context).isNotBlank(),
                onUnlock = { runBioUnlock() },
                onUsePass = { showPassUnlock = true },
            )
        }
        if (locked && showPassUnlock) {
            PassUnlockDialog(
                lang = lang,
                onDismiss = { showPassUnlock = false },
                onSuccess = {
                    showPassUnlock = false
                    locked = false
                },
                toast = { toast(it) },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// v2.9.7 — قفل اپ: اورلی + دیالوگ گذرواژهٔ جایگزین
// ---------------------------------------------------------------------------

@Composable
private fun LockOverlay(
    lang: Lang,
    hasPass: Boolean,
    onUnlock: () -> Unit,
    onUsePass: () -> Unit,
) {
    val mb = LocalMb.current
    val rtl = lang == Lang.FA
    Box(
        Modifier
            .fillMaxSize()
            .background(mb.night),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(mb.ink.copy(alpha = 0.08f))
                    .border(1.dp, mb.panelEdge, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    com.mianboor.vpn.ui.ic(com.mianboor.vpn.R.drawable.ic_fingerprint), null,
                    tint = mb.glow, modifier = Modifier.size(34.dp),
                )
            }
            Text(
                if (rtl) "میانبر" else "Mianboor",
                color = mb.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                stringsOf(lang).bioPromptSub,
                color = mb.dim, fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            Box(
                Modifier
                    .padding(top = 22.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(mb.glow)
                    .clickable { onUnlock() }
                    .padding(horizontal = 28.dp, vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringsOf(lang).unlockBtn,
                    color = mb.onGlow, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
            }
            if (hasPass) {
                Text(
                    stringsOf(lang).usePassBtn,
                    color = mb.dim, fontSize = 13.sp,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onUsePass() }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun PassUnlockDialog(
    lang: Lang,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit,
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val t = stringsOf(lang)
    val mb = LocalMb.current
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = mb.panel,
        title = { Text(t.bioPromptTitle, color = mb.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column {
                Text(t.passPlaceholder, color = mb.dim, fontSize = 13.sp)
                BasicTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    singleLine = true,
                    textStyle = TextStyle(color = mb.ink, fontSize = 15.sp),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(mb.night)
                        .border(1.dp, mb.panelEdge, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        },
        confirmButton = {
            Text(
                t.unlockBtn,
                color = mb.glow, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        val saved = AppPrefs.appPass(context)
                        if (saved.isNotBlank() && pass.trim() == saved) onSuccess()
                        else toast(t.bioWrongPass)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        },
        dismissButton = {
            Text(
                t.cancel,
                color = mb.dim, fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onDismiss() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        },
    )
}

// ---------------------------------------------------------------------------
// Bottom navigation with the 5s hold trigger on the Account tab
// ---------------------------------------------------------------------------

@Composable
private fun BottomNav(
    lang: Lang,
    screen: Screen,
    // v2.36 — دکمهٔ «سرورها» فقط وقتی بخش پرمیوم از پنل مدیر فعال است؛
    // بخش رایگان دیگر دکمهٔ نوار پایین ندارد — دکمهٔ طلایی صفحهٔ اصلی
    showServers: Boolean = true,
    onHome: () -> Unit,
    onServers: () -> Unit,
    onSettings: () -> Unit,
    onAccountTap: () -> Unit,
    onAdminHold: () -> Unit,
) {
    val t = stringsOf(lang)
    val mb = LocalMb.current

    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var fired by remember { mutableStateOf(false) }

    LaunchedEffect(holding) {
        if (holding) {
            val start = System.currentTimeMillis()
            while (holding && progress < 1f) {
                androidx.compose.runtime.withFrameNanos { }
                progress = ((System.currentTimeMillis() - start).toFloat() / HOLD_MS).coerceIn(0f, 1f)
            }
            if (progress >= 1f && !fired) {
                fired = true
                onAdminHold()
            }
        } else {
            progress = 0f
            fired = false
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(mb.panel.copy(alpha = 0.8f))
            .border(1.dp, mb.panelEdge, RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp),
    ) {
        NavBtn(
            iconRes = com.mianboor.vpn.R.drawable.ic_home,
            label = t.home,
            active = screen == Screen.HOME,
            modifier = Modifier.weight(1f),
            onClick = onHome,
        )
        // ── v2.36 — دکمهٔ «سرورها» فقط وقتی بخش پرمیوم از پنل مدیر فعال است ──
        if (showServers) {
            NavBtn(
                iconRes = com.mianboor.vpn.R.drawable.ic_globe,
                label = t.servers,
                active = screen == Screen.SERVERS,
                modifier = Modifier.weight(1f),
                onClick = onServers,
            )
        }
        // ── v2.13 بخش رایگان — v2.36: دکمهٔ نوار پایین حذف شد؛ دکمهٔ طلایی
        // صفحهٔ اصلی (با پروتکل‌های شناور) جای آن را می‌گیرد تا صفحه سبک‌تر شود
        Box(Modifier.weight(1f)) {
            NavBtn(
                iconRes = com.mianboor.vpn.R.drawable.ic_user,
                label = t.account,
                active = screen == Screen.ACCOUNT,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    // swallow the tap that follows a fired 5s hold
                    if (fired) fired = false else onAccountTap()
                },
                onPress = { holding = it },
            )
            if (holding && progress > 0.02f) {
                Canvas(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 2.dp)
                        .size(22.dp),
                ) {
                    drawArc(
                        color = mb.gold,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(2.5f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        // ── v2.1: تنظیمات — چهارمین آیتم نوار پایین (چرخ‌دنده از هدر حذف شد) ──
        NavBtn(
            iconRes = com.mianboor.vpn.R.drawable.ic_settings,
            label = t.settings,
            active = screen == Screen.SETTINGS,
            modifier = Modifier.weight(1f),
            onClick = onSettings,
        )
    }
}

@Composable
private fun NavBtn(
    iconRes: Int,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPress: ((Boolean) -> Unit)? = null,
) {
    val mb = LocalMb.current
    val tint = if (active) mb.glow else mb.dim
    val gesture = if (onPress != null) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { onClick() },
                onPress = {
                    onPress(true)
                    try {
                        awaitRelease()
                    } finally {
                        onPress(false)
                    }
                },
            )
        }
    } else {
        Modifier.clickable { onClick() }
    }
    Column(
        modifier
            .then(gesture)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            com.mianboor.vpn.ui.ic(iconRes), null,
            tint = tint, modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

// ---------------------------------------------------------------------------
// First-time setup sheet (only shown when no token was injected into the APK)
// ---------------------------------------------------------------------------

/**
 * v3.2 — لرزش ملایم گذارهای اتصال (وصل شدن / مسدودسازی Kill-Switch).
 * کوتاه و کم‌دامنه؛ فقط بازخورد لمسی واقعی، هیچ افکت نمایشی‌ای نیست.
 */
private fun buzz(context: Context, ms: Long) {
    runCatching {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(VibratorManager::class.java))?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (Build.VERSION.SDK_INT >= 26) {
            v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            v?.vibrate(ms)
        }
    }
}

@Composable
private fun SetupSheet(
    lang: Lang,
    initialUrl: String,
    initialToken: String,
    onClose: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val t = stringsOf(lang)
    val mb = LocalMb.current
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }

    Box(
        Modifier
            .fillMaxSize()
            .background(mb.night.copy(alpha = 0.7f))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(mb.panel)
                .border(1.dp, mb.panelEdge, RoundedCornerShape(18.dp))
                .padding(20.dp)
                .consumeClicks(),
        ) {
            Text(t.setupTitle, color = mb.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(t.setupDesc, color = mb.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            SetupField(url, { url = it }, "https://mianboor.example.com", Modifier.padding(top = 14.dp))
            SetupField(token, { token = it }, "client token", Modifier.padding(top = 8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(mb.glow)
                    .clickable { onSave(url.trim(), token.trim()) }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(t.saveBtn, color = mb.onGlow, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SetupField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val mb = LocalMb.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = mb.ink, fontSize = 14.sp),
        cursorBrush = SolidColor(mb.glow),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(mb.night)
                    .border(1.dp, mb.panelEdge, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (value.isEmpty()) Text(placeholder, color = mb.dim, fontSize = 14.sp)
                inner()
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/** https://ipwho.is/ → (ip, country_code) */
private fun fetchIpWhoIs(): Pair<String, String>? = runCatching {
    val conn = java.net.URL("https://ipwho.is/").openConnection() as java.net.HttpURLConnection
    conn.connectTimeout = 8000; conn.readTimeout = 10_000
    conn.setRequestProperty("Accept", "application/json")
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        val o = org.json.JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val ip = o.optString("ip"); val cc = o.optString("country_code")
        if (ip.isBlank() || cc.isBlank()) null else ip to cc
    } finally { conn.disconnect() }
}.getOrNull()
