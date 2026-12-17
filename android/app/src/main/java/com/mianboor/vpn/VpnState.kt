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

    fun reset() {
        coverMsg.value = ""
        serverName.value = ""
        serverCountry.value = ""
        errorMessage.value = null
        txBytes.value = 0L
        rxBytes.value = 0L
        connectedAt.value = 0L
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
