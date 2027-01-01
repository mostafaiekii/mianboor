package com.mianboor.vpn

import kotlinx.coroutines.flow.MutableStateFlow

enum class Phase { IDLE, SCANNING, CONNECTING, CONNECTED, BLOCKED, DISCONNECTING }

/**
 * Shared state between the VPN service and the UI (same process).
 */
object VpnState {
    val phase = MutableStateFlow(Phase.IDLE)
    /** Friendly cover message shown while technical work happens behind the scenes. */
    val coverMsg = MutableStateFlow("")
    val serverName = MutableStateFlow("")
    val serverCountry = MutableStateFlow("")
    val errorMessage = MutableStateFlow<String?>(null)
    /** Cumulative bytes reported by the tunnel. */
    val txBytes = MutableStateFlow(0L)
    val rxBytes = MutableStateFlow(0L)

    /** کد دعوت دریافتی از دیپ‌لینک mianboor://ref/CODE (نسخهٔ ۲). */
    val pendingRefCode: MutableStateFlow<String?> = MutableStateFlow(null)

    /**
     * v2.13 — نشست «اینترنت رایگان» فعال است؟
     * حالا سراسری است تا بخش اینترنت رایگان همیشه وضعیت واقعی خودش را ببیند.
     * در fullShutdown سرویس صفر می‌شود — در هر جای دیگرِ اپ با «قطع» محو می‌شود.
     */
    val freeSession = MutableStateFlow(false)

    /**
     * v2.13.1 — لحظهٔ واقعی برقراری نشست جاری (epoch ms)؛ ۰ = متصل نیست.
     * سرویس هنگام اتصال واقعی ست می‌کند و در خاموشی صفر — شمارندهٔ زمان
     * بخش رایگان از همین می‌خواند تا مثل اپ اصلی یک شمارندهٔ مشترک باشد.
     */
    val connectedAt = MutableStateFlow(0L)

    /**
     * v2.32 — درخواست لغو کاربر حین اتصال (لمس دکمه در حال اتصال).
     * نردبان رایگان در اولین بازرسی تمام می‌شود — حتی وسط انتظارِ قطعِ
     * سقف‌خورده؛ فاز به‌تنهایی کافی نیست چون قطع سقف هم DISCONNECTING است.
     */
    val fastCancel = MutableStateFlow(false)

    /**
     * v2.32 — پورت سوکسِ واقعی نشست جاری (سرویس موقع اتصال ست می‌کند).
     * ترافیک خودِ اپ از TUN حذف می‌شود (حلقه‌نشدن)؛ پس «تست IP» باید از همین
     * سوکسِ لوکال برود تا واقعاً از دل تونل بگذرد — وگرنه همیشه IP ایران می‌بیند.
     */
    val socksPort = MutableStateFlow(0)

    /**
     * v2.32 — برچسب پروتکل نشست جاری برای نشان اتصال (Vision/Reality/WireGuard/…).
     * سرویس موقع اتصال واقعی ست می‌کند؛ «هر اتصال فقط پرچم + پروتکل + کانال».
     */
    val protocolName = MutableStateFlow("")

    /**
     * v2.34 — درصد اتصال واقعی (۰ تا ۱۰۰). هیچ تایمر نمایشی‌ای وجود ندارد؛
     * هر عدد فقط در یک نقطهٔ واقعی از خط لوله پر می‌شود:
     *   ۸  → شروع اتصال
     *   ۳۵ → هسته/موتور بالا آمد
     *   ۷۰ → ترافیک واقعی از دل تونل رد شد (probe)
     *   ۸۰ → خروجی خارجی تأیید شد
     *   ۹۲ → تونل امن روی کل سیستم برپا شد (TUN)
     *   ۱۰۰ → وصل (فقط بعد از تأیید واقعی)
     * فازهای خط لولهٔ بخش رایگان هم همان‌جا عدد واقعی خودشان را می‌زنند
     * (دریافت استخر/موج‌ها) — عدد فقط بالا می‌رود و هرگز پرش نمایشی ندارد.
     */
    val connectProgress = MutableStateFlow(0)

    /** v2.34 — برچسب مرحلهٔ واقعی پیشرفت (متن کوتاه زیر درصد). */
    val connectStage = MutableStateFlow("")

    /**
     * v3.2 — نشان «ترافیک واقعی تایید شد». سرویس فقط وقتی ست می‌کند که یک
     * درخواست HTTPS واقعی از دل تونل جواب گرفته باشد (پروب واقعی، نه listener).
     * با هر اتصال جدید صفر می‌شود تا نشان همیشه نتیجهٔ همین نشست باشد.
     */
    val trafficVerified = MutableStateFlow(false)

    /** v2.34 — افزایش یک‌طرفهٔ درصد: عدد فقط تا رسیدن به ۱۰۰ بالا می‌رود. */
    fun bumpProgress(v: Int, stage: String = "") {
        if (v > connectProgress.value) {
            connectProgress.value = v.coerceIn(0, 100)
            if (stage.isNotBlank()) connectStage.value = stage
        } else if (stage.isNotBlank() && v == connectProgress.value) {
            connectStage.value = stage
        }
    }

    /** v2.34 — صفر کردن درصد (شروع اتصال جدید / قطع). */
    fun resetProgress() {
        connectProgress.value = 0
        connectStage.value = ""
        trafficVerified.value = false
    }

    fun reset() {
        coverMsg.value = ""
        serverName.value = ""
        serverCountry.value = ""
        errorMessage.value = null
        txBytes.value = 0L
        rxBytes.value = 0L
        connectedAt.value = 0L
        socksPort.value = 0
        protocolName.value = ""
        connectProgress.value = 0
        connectStage.value = ""
        trafficVerified.value = false
    }
}

/**
 * v2.32 — برچسب نمایشی پروتکل نشست برای نشان اتصال («هر اتصال فقط پرچم +
 * پروتکل + کانال»). نسل جدید Xray هم دقیق نامش می‌آید: کانفیگ vless با flow
 * ویزن → «Vision»، بقیهٔ Realityها → «Reality»، بعد VLESS خالص.
 */
fun protocolLabel(protocol: String, link: String): String {
    val l = link
    return when {
        protocol == "vless" && l.contains("xtls-rprx-vision") -> "Vision"
        protocol == "vless" &&
            (l.contains("security=reality", true) || l.contains("pbk=", true)) -> "Reality"
        protocol == "vless" -> "VLESS"
        protocol == "vmess" -> "VMess"
        protocol == "trojan" -> "Trojan"
        protocol == "shadowsocks" -> "Shadowsocks"
        protocol == "wireguard" || protocol == "wgae" -> "WireGuard"
        protocol == "psiphon" -> "Psiphon"
        protocol == "tor" -> "Tor"
        protocol == "aether" -> "Masque"
        protocol == "gool" -> "WoW"
        protocol == "lan" -> "Lantern"
        protocol == "mtproto" -> "MTProto"
        protocol == "socks" -> "SOCKS"
        // v2.33.0 — پروتکل‌های هستهٔ sing-box
        protocol == "hysteria2" -> "Hysteria2"
        protocol == "tuic" -> "TUIC"
        protocol == "anytls" -> "AnyTLS"
        protocol == "naive" -> "NaiveProxy"
        protocol == "snell" -> "Snell"
        protocol == "ssh" -> "SSH"
        protocol == "shadowtls" -> "ShadowTLS"
        protocol == "http" -> "HTTP"
        else -> protocol.uppercase().ifBlank { "" }
    }
}

/** Cover messages while scanning for the fastest server. */
val SCAN_MSGS = listOf(
    "در حال بررسی مسیرهای امن…",
    "داریم بهترین میان‌برها رو پیدا می‌کنیم…",
    "چند مسیر جایگزین آماده می‌شه…",
    "داریم شبکه رو بهینه می‌کنیم…"
)

/** Cover messages while the tunnel is being established. */
val CONNECT_MSGS = listOf(
    "در حال برقراری تونل امن…",
    "کلیدهای رمزنگاری رد و بدل می‌شن…",
    "اتصالت داره ایمن می‌شه…",
    "تقریباً آماده‌ای…"
)
