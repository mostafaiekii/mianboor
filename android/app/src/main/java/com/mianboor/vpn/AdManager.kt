package com.mianboor.vpn

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import ir.tapsell.plus.AdRequestCallback
import ir.tapsell.plus.AdShowListener
import ir.tapsell.plus.TapsellPlus
import ir.tapsell.plus.TapsellPlusInitListener
import ir.tapsell.plus.model.AdNetworkError
import ir.tapsell.plus.model.AdNetworks
import ir.tapsell.plus.model.TapsellPlusAdModel
import ir.tapsell.plus.model.TapsellPlusErrorModel

/**
 * v2.22 — درآمد پایدار اپ: یک تبلیغ بین‌رجی کوتاه بعد از هر ۲ اتصال موفقِ
 * بخش اینترنت رایگان (فقط بخش رایگان — سرورهای VIP و بخش‌های دیگر تبلیغ ندارند).
 *
 * مرز سفت: این کلاس فقط لایهٔ نمایش است. هیچ تماسی با MianboorVpnService،
 * FreeNet یا هر خط لولهٔ اتصال ندارد — صرفاً بعد از اینکه UI «CONNECTED» را
 * دید، یک شمارنده در prefs بالا می‌برد و هر دو اتصال یک‌بار تبلیغ می‌دهد.
 *
 * کلیدها از CI می‌آیند (MIANOOR_TAPSELL_KEY / MIANOOR_TAPSELL_ZONE — secrets
 * ریپو). خالی بودن = تبلیغ غیرفعال؛ همهٔ مسیرها بی‌صدا رد می‌شوند و اپ بدون
 * تبلیغ هم دقیقاً همین‌طور کار می‌کند. هیچ خطایی از تپسل به جریان اتصال یا
 * UI نشت نمی‌کند — همهٔ فراخوانی‌ها داخل runCatching هستند.
 */
object AdManager {

    private const val TAG = "MianboorAd"

    /** هر چند اتصال موفق رایگان، یک تبلیغ. */
    private const val EVERY_N = 2

    /** مکث کوتاه بعد از «متصل شد» تا تبلیغ ناگهانی نیاید. */
    private const val SHOW_DELAY_MS = 900L

    private var initialized = false

    /** یک‌بار در شروع اپ صدا زده می‌شود — بدون کلید، هیچ‌کاری نمی‌کند. */
    fun init(context: Context) {
        if (initialized || BuildConfig.TAPSELL_KEY.isBlank()) return
        initialized = true
        runCatching {
            TapsellPlus.initialize(
                context.applicationContext,
                BuildConfig.TAPSELL_KEY,
                object : TapsellPlusInitListener {
                    override fun onInitializeSuccess(adNetworks: AdNetworks) {
                        Log.d(TAG, "tapsell ready: ${adNetworks.name}")
                    }

                    override fun onInitializeFailed(adNetworks: AdNetworks, error: AdNetworkError) {
                        Log.w(TAG, "tapsell init failed: ${error.errorMessage}")
                    }
                },
            )
        }
    }

    /**
     * بعد از هر اتصال موفق بخش رایگان صدا زده می‌شود (از MainActivity — لایهٔ UI).
     * شمارنده پایدار است (بین اجراها می‌ماند)؛ هر [EVERY_N] اتصال، یک تبلیغ کوتاه.
     */
    fun onFreeConnected(activity: Activity) {
        val zone = BuildConfig.TAPSELL_ZONE
        if (zone.isBlank()) return
        val n = runCatching { AppPrefs.bumpFreeConnectCount(activity) }.getOrDefault(0)
        if (n <= 0 || n % EVERY_N != 0) return
        requestThenShow(activity, zone)
    }

    private fun requestThenShow(activity: Activity, zone: String) {
        runCatching {
            TapsellPlus.requestInterstitialAd(
                activity,
                zone,
                object : AdRequestCallback() {
                    override fun response(model: TapsellPlusAdModel) {
                        super.response(model)
                        // مکث کوتاه روی ترد اصلی؛ اگر اکتیویتی مرده بود تبلیغ رد می‌شود
                        Handler(Looper.getMainLooper()).postDelayed({
                            val act = activity.takeIf { !it.isFinishing && !it.isDestroyed }
                            if (act == null) return@postDelayed
                            show(act, model.responseId)
                        }, SHOW_DELAY_MS)
                    }

                    override fun error(message: String) {
                        // بی‌صدا — تبلیغ هرگز نباید تجربهٔ اتصال را خراب کند
                        Log.w(TAG, "ad request error: $message")
                    }
                },
            )
        }.onFailure { Log.w(TAG, "ad request failed", it) }
    }

    private fun show(activity: Activity, responseId: String) {
        runCatching {
            TapsellPlus.showInterstitialAd(
                activity,
                responseId,
                object : AdShowListener() {
                    override fun onOpened(model: TapsellPlusAdModel) = Unit
                    override fun onClosed(model: TapsellPlusAdModel) = Unit
                    override fun onError(model: TapsellPlusErrorModel) {
                        Log.w(TAG, "ad show error: $model")
                    }
                },
            )
        }.onFailure { Log.w(TAG, "ad show failed", it) }
    }
}
