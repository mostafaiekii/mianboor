package com.mianboor.vpn

/**
 * منطق خالص تصمیم‌های اتصال — بدون هیچ وابستگی اندروید تا با تست JVM واقعاً
 * قابل آزمایش باشد (v3.2). سرویس فقط مصرف‌کنندهٔ همین قواعد است.
 */
object RaceLogic {

    /** یک کاندید تمام‌شدهٔ تست موازی — ms = پینگ واقعی تونل (۰ یا منفی = مرد). */
    data class Cand(val index: Int, val ms: Long)

    /**
     * انتخاب برندهٔ تست موازی: سریع‌ترینِ موفق‌ها. هیچ عدد ساختگی در کار نیست —
     * فقط کاندیدهایی که پروب واقعی HTTPS از دل تونل را پاس کردند.
     */
    fun pick(finished: List<Cand>): Cand? =
        finished.filter { it.ms > 0 }.minByOrNull { it.ms }

    /**
     * پنجرهٔ بخشش: بعد از دیدن اولین موفقیت، تا graceMs صبر می‌کنیم تا اگر
     * کاندید تندتری هم جواب داد برندهٔ واقعی انتخاب شود — نه اولینِ تصادفی.
     */
    fun shouldWaitMore(firstSuccessAtMs: Long, nowMs: Long, graceMs: Long = 1_500L): Boolean =
        firstSuccessAtMs > 0 && (nowMs - firstSuccessAtMs) < graceMs

    /**
     * شمارش شکست متوالی پایش کیفیت؛ پروب موفق شمارنده را صفر می‌کند.
     */
    fun nextFailStreak(current: Int, probeOk: Boolean): Int = if (probeOk) 0 else current + 1

    /**
     * دو شکست متوالی پروب واقعی یعنی مسیر ناسالم است — سوییچ بی‌صدای سرویس
     * فقط با همین شرط انجام می‌شود تا یک لرزش لحظه‌ای شبکه قطع/وصل نسازد.
     */
    fun shouldHeal(failStreak: Int, threshold: Int = 2): Boolean = failStreak >= threshold

    /**
     * سهم بودجهٔ هر پلهٔ نردبان (همان فرمول v3.1 سرویس — به‌صورت خالص تا تست شود):
     * برندهٔ قبلی ۴۰٪ (کف ۱۲s) · پلهٔ اول خانواده ۳۰٪ (کف ۹s) · بقیهٔ خانواده ۱۵٪
     * (کف ۹s) · هر پلهٔ ضمانت ۲۲٪ (کف ۱۰s) — و همیشه ≤ باقی‌ماندهٔ کل.
     */
    fun shareMs(
        budgetMs: Long,
        isWinner: Boolean,
        isFirstFamilyRung: Boolean,
        inFamily: Boolean,
        leftMs: Long,
    ): Long {
        val share = when {
            isWinner -> (budgetMs * 0.40).toLong().coerceAtLeast(12_000L)
            isFirstFamilyRung -> (budgetMs * 0.30).toLong().coerceAtLeast(9_000L)
            inFamily -> (budgetMs * 0.15).toLong().coerceAtLeast(9_000L)
            else -> (budgetMs * 0.22).toLong().coerceAtLeast(10_000L)
        }
        return minOf(share, leftMs)
    }
}
