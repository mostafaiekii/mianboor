package com.mianboor.vpn

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * v2.17 — پوش نوتیفیکیشن با دو مسیر مکمل (هیچ‌کدام تزئینی نیستند):
 *
 * ۱) FCM — فوری. وقتی مقدارهای Firebase از props CI تزریق شده باشند، FirebaseApp
 *    بدون google-services.json مقداردهی دستی می‌شود و اپ روی topic «mianboor_all»
 *    subscribe می‌کند. سرور از /api/admin/push به همین topic پیام می‌فرستد.
 *
 * ۲) پایش دوره‌ای — فال‌بک بدون گوگل: WorkManager هر ۱۵ دقیقه (فقط روی شبکه) از
 *    سرور خودمان اعلان‌ها را می‌گیرد؛ اعلان‌های دارای کانال «push» که هنوز نوتیف
 *    نشده‌اند → نوتیف سیستم. روی هر دستگاهی کار می‌کند، حتی بدون سرویس گوگل، و
 *    نسخهٔ جدید را هم با اپ بسته پیدا می‌کند.
 *
 * هر دو مسیر از یک سازندهٔ نوتیف مشترک (postSystemNotification) رد می‌شوند.
 */
class PushService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        // v2.24 — پوش بی‌صدای «سنک کن»: سرور بعد از هر انتشار کانفیگ/پروکسی
        // یک data-message بدون نوتیف می‌فرستد؛ اپ همان لحظه سنک کامل را
        // اجرا می‌کند — کانفیگ جدید در چند ثانیه روی همهٔ اپ‌های آنلاین است.
        if (message.data["type"] == "sync") {
            PushInit.syncNow(this)
            return
        }
        val n = message.notification ?: return
        postSystemNotification(
            this,
            "notices",
            ((System.currentTimeMillis() / 7) % 100_000L).toInt() + 4200,
            n.title ?: "Mianboor",
            n.body ?: "",
            openAppPending(this),
        )
    }

    /** topic-based — توکن ثبت نمی‌شود؛ همه از topic مشترک می‌گیرند. */
    override fun onNewToken(token: String) = Unit
}

/** لمس نوتیف → باز شدن اپ. */
fun openAppPending(context: Context): PendingIntent {
    val open = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context, 44, open,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** سازندهٔ نوتیف سیستم — مشترک بین FCM، پایش دوره‌ای و تایمر اتصال. */
fun postSystemNotification(
    context: Context,
    channel: String,
    id: Int,
    title: String,
    body: String,
    pi: PendingIntent? = null,
) {
    runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                android.app.NotificationChannel(
                    channel,
                    when {
                        AppPrefs.lang(context) == "fa" && channel == "updates" -> "به‌روزرسانی"
                        AppPrefs.lang(context) == "fa" -> "اعلان‌ها"
                        channel == "updates" -> "Updates"
                        else -> "Notices"
                    },
                    android.app.NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        val b = android.app.Notification.Builder(context, channel)
            .setSmallIcon(if (channel == "updates") R.drawable.ic_git_branch else R.drawable.ic_bell)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(android.app.Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
        if (pi != null) b.setContentIntent(pi)
        nm.notify(id, b.build())
    }
}

object PushInit {

    fun init(context: Context) {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) return
            val pid = BuildConfig.FCM_PROJECT_ID
            val aid = BuildConfig.FCM_APP_ID
            val key = BuildConfig.FCM_API_KEY
            val sid = BuildConfig.FCM_SENDER_ID
            // بدون اعتبارنامهٔ واقعی هیچ‌چیز دستی مقداردهی نمی‌شود — فال‌بک دوره‌ای تنها مسیر است
            if (pid.isBlank() || aid.isBlank() || key.isBlank() || sid.isBlank()) return
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId(pid)
                    .setApplicationId(aid)
                    .setApiKey(key)
                    .setGcmSenderId(sid)
                    .build(),
            )
            // subscribe به topic عمومی — نتیجه فایربیس خودش async می‌رساند
            runCatching { FirebaseMessaging.getInstance().subscribeToTopic("mianboor_all") }
        }
        scheduleNoticePoll(context)
    }

    /** پایش دوره‌ای — هر ۱۵ دقیقه، فقط روی شبکه؛ در ربات انرژی و بدون سرویس گوگل کار می‌کند. */
    fun scheduleNoticePoll(context: Context) {
        runCatching {
            val req = PeriodicWorkRequestBuilder<NoticePollWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "mianboor_notice_poll", ExistingPeriodicWorkPolicy.KEEP, req,
            )
        }
    }

    /**
     * v2.24 — سنک فوری: یک کارگر یک‌باری؛ دو مسیر آن را صدا می‌زنند:
     *  ۱) پوش بی‌صدای سرور بعد از انتشار کانفیگ/پروکسی (data.type == "sync")
     *  ۲) حلقهٔ خودکار اپ وقتی سنک قبلی شکست خورده بود
     * REPLACE یعنی اگر چند پوش پشت‌سرهم برسد، فقط یک سنک اجرا می‌شود.
     */
    fun syncNow(context: Context) {
        runCatching {
            val req = OneTimeWorkRequestBuilder<ConfigSyncWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "mianboor_config_sync_now", ExistingWorkPolicy.REPLACE, req,
            )
        }
    }
}

/**
 * v2.24 — هستهٔ مشترک سنک کامل پس‌زمینه — بدون UI، فقط prefs:
 * کانفیگ‌های منتشرشدهٔ مدیر + وضعیت پرمیوم دستگاه از سرور می‌آید و در
 * کش سرور ذخیره می‌شود؛ NoticePollWorker، ConfigSyncWorker و حلقهٔ
 * خودکار اپ همه از همین‌جا سنک می‌گیرند تا یک منطقِ واحد داشته باشیم.
 */
object SyncCore {

    /** سنک کامل یک‌باره؛ خروجی = موفقیت (کش به‌روز شد) یا شکست. */
    fun fullSync(context: Context): Boolean {
        val c = context.applicationContext
        ServerLink.init(c)
        val base = AppPrefs.serverUrl(c)
        val token = AppPrefs.clientToken(c)
        if (!base.startsWith("http") || token.isBlank()) return false
        return runCatching {
            val result = MianboorApi.sync(base, token, AppPrefs.deviceId(c), AppPrefs.plan(c))
            AppPrefs.setServerCache(
                c,
                result.configs.map {
                    AppPrefs.CachedConfig(it.id, it.name, it.country, it.link, it.premium, it.active)
                },
            )
            AppPrefs.setSyncStatus(c, true)
            AppPrefs.setSyncError(c, "")
            if (result.rev.isNotBlank()) AppPrefs.setServerRev(c, result.rev)
            // وضعیت پرمیوم مرجع سرور — فقط ذخیره می‌شود؛ اعمال واقعی موقع
            // باز شدن اپ از همین prefs خوانده می‌شود
            if (result.plan != null) {
                val isPremium = result.plan == "premium" &&
                    result.premiumUntil > System.currentTimeMillis()
                AppPrefs.setPlan(
                    c,
                    if (isPremium) "premium" else "free",
                    if (isPremium) result.premiumUntil else 0L,
                )
            }
            true
        }.getOrElse {
            AppPrefs.setSyncStatus(c, false)
            AppPrefs.setSyncError(c, (it.message ?: it.javaClass.simpleName).take(160))
            // v2.28 — پشتیبان «ایران بدون VPN»: اگر سنکِ مستقیم/پل به دامنهٔ سرور
            // نرسید، اسنپ‌شات عمومی (سرور ← آینه‌های jsDelivr ← کش ← باندل APK)
            // کانفیگ‌های رایگان را در کش سرور می‌گذارد تا لیست کاربر خالی نماند.
            // پرمیوم/پلن هرگز از این مسیر عوض نمی‌شود — فقط دادهٔ عمومی است.
            runCatching {
                if (Snapshot.refresh(c, base)) {
                    val free = Snapshot.freeConfigs(c)
                    if (free.isNotEmpty()) {
                        AppPrefs.setServerCache(
                            c,
                            free.map {
                                AppPrefs.CachedConfig(it.id, it.name, it.country, it.link, it.premium, it.active)
                            },
                        )
                    }
                }
            }
            false
        }
    }
}

/** v2.24 — کارگر یک‌باری سنک فوری (پوش انتشار / تلاش دوبارهٔ اپ). */
class ConfigSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) {
            SyncCore.fullSync(applicationContext)
        }
        return Result.success() // شکست شبکه پایان دنیا نیست — تیک بعدی دوباره امتحان می‌کند
    }
}

/**
 * کارگر پس‌زمینه: ۰) سینک کامل کانفیگ‌ها + وضعیت پرمیوم از سرور (هر ۱۵ دقیقه —
 * کانفیگ منتشرشدهٔ مدیر بدون باز کردن اپ به همه می‌رسد)؛ ۱) اعلان‌های «push»
 * خوانده‌نشده → نوتیف سیستم؛ ۲) چک نسخهٔ جدید — حتی وقتی اپ اصلاً باز نشده است.
 */
class NoticePollWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) {
            // ── سینک کامل پس‌زمینه (هر ۱۵ دقیقه، فقط روی شبکه) — منطق مشترک در SyncCore ──
            SyncCore.fullSync(applicationContext)

            runCatching {
                val c = applicationContext
                val base = AppPrefs.serverUrl(c)
                if (!base.startsWith("http")) return@runCatching
                // اگر کاربر نوتیف را کلاً بسته، فقط بخش اعلان‌ها رد می‌شود — سینک
                // کانفیگ‌ها بالا همیشه اجرا شده است
                val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (!nm.areNotificationsEnabled()) return@runCatching

                // ۱) اعلان‌های push — هر اعلان فقط یک‌بار نوتیف می‌گیرد
                // v2.28 — وقتی سرور در دسترس نیست، اسنپ‌شات عمومی اعلان‌ها را
                // می‌آورد تا نوتیف سیستم حتی بدون VPN روی اینترنت ایران می‌آید
                val live = MianboorApi.notices(
                    base, AppPrefs.clientToken(c), AppPrefs.deviceId(c), AppPrefs.plan(c),
                )
                val notices = if (live.isNotEmpty()) live
                else runCatching { Snapshot.notices(c) }.getOrDefault(emptyList())
                val seen = AppPrefs.pushedNotices(c)
                notices
                    .filter { it.channels.contains("push") && !seen.contains(it.id) }
                    .forEach { n ->
                        postSystemNotification(
                            c, "notices", (n.id.hashCode() % 100_000) + 4300,
                            n.title, n.body, openAppPending(c),
                        )
                        AppPrefs.addPushedNotice(c, n.id)
                    }
                // مجموعهٔ dedupe محدود بماند
                val all = AppPrefs.pushedNotices(c)
                if (all.size > 300) {
                    AppPrefs.setStringSet(c, "pushed_notices", all.drop(all.size - 300).toSet())
                }

                // ۲) نسخهٔ جدید — همان منطق handleNewerRelease اپ، مینیمال و بدون UI
                val rel = Updater.checkLatest(base, AppPrefs.latestUpdateUrl(c), c) ?: return@runCatching
                if (!Updater.isNewer(rel.version, BuildConfig.VERSION_NAME)) return@runCatching
                if (AppPrefs.notifiedLatestName(c) != rel.version) {
                    AppPrefs.setNotifiedLatestName(c, rel.version)
                    val u = rel.apkUrl.trim()
                    if (u.startsWith("/")) {
                        val b2 = base.trimEnd('/')
                        if (b2.startsWith("http")) AppPrefs.setLatestUpdateUrl(c, "$b2$u")
                    } else if (u.isNotBlank()) {
                        AppPrefs.setLatestUpdateUrl(c, u)
                    }
                    val fa = AppPrefs.lang(c) == "fa"
                    postSystemNotification(
                        c, "updates", 4102, "Mianboor",
                        if (fa) "نسخهٔ جدید ${rel.version} آماده است — برای نصب بزن"
                        else "Version ${rel.version} is ready — tap to install",
                        openAppPending(c),
                    )
                }
            }
        }
        return Result.success()
    }
}
