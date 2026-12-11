package com.mianboor.vpn

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat

/**
 * v2.17 — تایمر اتصال (دو نیمهٔ مستقل):
 *
 * ۱) قطع خودکار بعد از X دقیقه — داخل خود MianboorVpnService (watchTunnel) چک
 *    می‌شود تا با اپِ بسته هم دقیق کار کند.
 *
 * ۲) اتصال خودکار در ساعت مشخص — AlarmManager روزانه: آلارم می‌آید به
 *    TimerReceiver → اگر مجوز VPN از قبل داده شده باشد، تونل با سرور آخرِ کاربر
 *    برقرار می‌شود و آلارمِ فردای همان ساعت دوباره تنظیم می‌شود.
 */
class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        VpnTimer.rearm(context) // آلارم بعدی — فردا همان ساعت
        if (!AppPrefs.isConfigured(context)) return
        val link = AppPrefs.lastLink(context)
        if (link.isBlank()) return
        // از برویوزر رضایت VPN گرفته نمی‌شود — فقط وقتی کاربر قبلاً اجازه داده وصل می‌کنیم
        if (VpnService.prepare(context) != null) return
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MianboorVpnService::class.java)
                    .setAction(MianboorVpnService.ACTION_CONNECT)
                    .putExtra(MianboorVpnService.EXTRA_LINK, link)
                    .putExtra(MianboorVpnService.EXTRA_NAME, AppPrefs.lastName(context))
                    .putExtra(MianboorVpnService.EXTRA_COUNTRY, AppPrefs.lastCountry(context)),
            )
        }
    }

    companion object { const val ACTION_FIRE = "com.mianboor.vpn.TIMER_FIRE" }
}

object VpnTimer {

    /** "23:30" → (23, 30)؛ فرمت بد → null. */
    fun parse(hhmm: String): Pair<Int, Int>? {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(hhmm.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h !in 0..23 || min !in 0..59) return null
        return h to min
    }

    /** تنظیم آلارم بعدی برای hhmm — اگر ساعت امروز گذشته باشد، فردا. */
    fun arm(context: Context, hhmm: String) {
        val t = parse(hhmm) ?: return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pi(context)
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, t.first)
            set(java.util.Calendar.MINUTE, t.second)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        runCatching {
            val exact = if (android.os.Build.VERSION.SDK_INT >= 31) am.canScheduleExactAlarms() else true
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    /** فقط اگر تنظیم فعال است دوباره مسلح می‌کند — از BootReceiver و onCreate صدا زده می‌شود. */
    fun rearm(context: Context) {
        val at = AppPrefs.autoConnectAt(context)
        if (at.isNotBlank()) arm(context, at)
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching { am.cancel(pi(context)) }
    }

    private fun pi(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 71,
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
