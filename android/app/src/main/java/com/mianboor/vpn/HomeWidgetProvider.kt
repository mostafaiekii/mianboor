package com.mianboor.vpn

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/**
 * v3.2 — ویجت صفحهٔ گوشی (ایدهٔ ۲۴): نقطهٔ وضعیت + دکمهٔ وصل/قطع بدون باز کردن اپ.
 *
 * لمس ویجت = باز شدن MainActivity با فلگ widget_connect؛ تصمیم با همان منطق
 * کامل اپ گرفته می‌شود (اجازهٔ VPN، نردبان رایگان، قطع واقعی سرویس) — هیچ
 * منطق تکراری‌ای داخل ویجت نیست تا رفتارش دقیقاً همان دکمهٔ اصلی باشد.
 * تازه‌سازی وضعیت: از MainActivity (گذار فاز) و از خود سرویس (وقتی اپ بسته است).
 */
class HomeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> render(context, manager, id) }
    }

    companion object {
        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_mianboor)
            val ph = VpnState.phase.value
            val on = ph == Phase.CONNECTED
            val busy = ph == Phase.CONNECTING || ph == Phase.SCANNING || ph == Phase.DISCONNECTING
            views.setViewVisibility(R.id.widget_dot_on, if (on) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_dot_off, if (on) View.GONE else View.VISIBLE)
            views.setTextViewText(
                R.id.widget_status,
                context.getString(
                    when {
                        on -> R.string.widget_connected
                        busy || ph == Phase.BLOCKED -> R.string.widget_connecting
                        else -> R.string.widget_disconnected
                    },
                ),
            )
            views.setTextViewText(
                R.id.widget_toggle,
                context.getString(
                    if (on || busy || ph == Phase.BLOCKED) R.string.widget_disconnect else R.string.widget_connect,
                ),
            )
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("widget_connect", true)
            val pi = PendingIntent.getActivity(
                context,
                41,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(id, views)
        }

        /** همهٔ ویجت‌های روی صفحه را با وضعیت فعلی تازه می‌کند. */
        fun pushAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, HomeWidgetProvider::class.java))
                ids.forEach { id -> render(context, manager, id) }
            }
        }
    }
}
