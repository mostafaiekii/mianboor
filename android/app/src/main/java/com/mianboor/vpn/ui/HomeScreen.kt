package com.mianboor.vpn.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import com.mianboor.vpn.ConfigItem
import com.mianboor.vpn.R
import java.util.Locale

fun fmtTimer(sec: Int): String = String.format(
    Locale.US, "%02d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60,
)

/** ۱٫۲ GB / ۳۴۰ MB — حجم مصرف‌شده به‌جای سرعت لحظه‌ای. */
fun fmtBytes(b: Long): String {
    if (b < 1024L) return "$b B"
    val kb = b / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) {
        return String.format(Locale.US, if (mb < 100.0) "%.1f MB" else "%.0f MB", mb)
    }
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

/** v2.17 — سرعت لحظه‌ای: 340 KB/s / 1.5 MB/s — از دلتای واقعی آمار تونل، هر ثانیه. */
fun fmtSpeed(bps: Long): String {
    if (bps < 0L) return "0 KB/s"
    if (bps < 1024L) return "$bps B/s"
    val kb = bps / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB/s", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, if (mb < 100.0) "%.1f MB/s" else "%.0f MB/s", mb)
    return String.format(Locale.US, "%.2f GB/s", mb / 1024.0)
}

@Composable
fun HomeScreen(
    lang: Lang,
    state: String,                    // "off" | "connecting" | "on" | "blocked"
    onToggle: () -> Unit,
    seconds: Int,
    server: ConfigItem?,
    warn: String?,
    onPickServer: () -> Unit,
    onSupport: () -> Unit,
    downBytes: Long,
    upBytes: Long,
    originCc: String = "ir",
    showFlash: Boolean = false,
    updateTag: String? = null,
    onUpdateClick: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    unreadNotices: Int = 0,
    onOpenInbox: () -> Unit = {},
    // ── v2 ──
    quotaWarnPct: Int? = null,
    expiryDays: Int? = null,
    onRenew: () -> Unit = {},
    stealthOn: Boolean = false,
    // ── v2.1: پروکسی تلگرام ──
    onOpenTgProxy: () -> Unit = {},
    // ── v2.7: نوار فشردهٔ «اضافه‌شده» — سرورهای سنجاق‌شده بالای کارت‌های مصرف ──
    favServers: List<ConfigItem> = emptyList(),
    onFavSelect: (String) -> Unit = {},
    // ── v2.9.8: اینترنت رایگان — کارت ورودی ──
    onOpenFree: () -> Unit = {},
    // ── v2.17: نمودار سرعت زنده ──
    // v2.31 — دکمه‌های حالت (عادی/گیمینگ/استریم/دانلود) حذف شدند — صفحه جا نداشت؛
    // تنظیمات واقعی هسته در پس‌زمینه با همان مقدار ذخیره‌شده قبلی می‌ماند
    downBps: Long = 0,
    upBps: Long = 0,
    histDown: List<Long> = emptyList(),
    histUp: List<Long> = emptyList(),
    profileMode: String = "normal",
    // v2.31 — پارامتر onProfile حذف شد (UI دکمه‌ها برداشته شد)
    // v2.25 — بخش «اینترنت رایگان» فقط وقتی از پنل مدیر خاموش نشده دیده می‌شود
    freeVisible: Boolean = true,
    // v2.29 — لوکیشن مقصد: کد کشور واقعی سرورِ وصل‌شده (حتی نشست رایگان/موتوری)
    // + نام نمایشی برای وقتی که کشور آزاد نیست (خانه‌های موتوردار مثل Psiphon)
    destCc: String? = null,
    destName: String = "",
    // v2.32 — برچسب پروتکل نشست جاری؛ نشان اتصال فقط «پرچم + پروتکل + کانال» است
    protocolName: String = "",
) {
    val t = stringsOf(lang)
    val mb = LocalMb.current
    val rtl = lang == Lang.FA
    // v2.30 — برای باز کردن کانال رسمی تلگرام (@Mianboor) از نشان کنار لوکیشن مقصد
    val context = LocalContext.current
    val on = state == "on"
    val busy = state == "connecting"
    val blocked = state == "blocked"
    // v2.35 — درصد اتصال واقعی + برچسب مرحلهٔ واقعی (از خط لوله/سرویس)
    val connectProgress by com.mianboor.vpn.VpnState.connectProgress.collectAsState()
    val connectStage by com.mianboor.vpn.VpnState.connectStage.collectAsState()
    val label = when {
        blocked -> t.blockedTitle
        on -> t.connected
        busy -> t.connecting
        else -> t.notConnected
    }

    // v2.20 — مرکز تونل = مرکز دقیق دکمهٔ اتصال (نقطهٔ گریز روی خود دکمه می‌نشیند)
    var selfCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var btnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tunnelFocus = remember(selfCoords, btnCoords) {
        val s = selfCoords
        val b = btnCoords
        if (s != null && b != null && b.isAttached) {
            s.localPositionOf(b, Offset(b.size.width / 2f, b.size.height / 2f))
        } else null
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { selfCoords = it },
    ) {
        // پس‌زمینهٔ تونل — حلقه‌ها رو به نور خروج؛ مرکز دقیقاً دکمهٔ اتصال؛
        // v2.36 — حین اتصال سرعت با درصد واقعی بالا می‌رود؛ وصل = تندتر
        TunnelBackdrop(fast = on, focus = tunnelFocus, progress = if (busy) connectProgress else 0, modifier = Modifier.matchParentSize())

        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {

            // ── بنر نسخهٔ جدید ──
            if (updateTag != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(mb.gold.copy(alpha = 0.1f))
                        .border(1.dp, mb.gold.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(mb.gold.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(ic(R.drawable.ic_crown), null, tint = mb.gold, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.updateTitle, color = mb.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            t.updateSub(updateTag), color = mb.dim, fontSize = 12.sp,
                            maxLines = 1, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            t.updateBtn, color = mb.night, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(mb.gold)
                                .clickable { onUpdateClick() }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                        Text(
                            t.updateLater, color = mb.dim, fontSize = 11.sp,
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .clickable { onDismissUpdate() },
                        )
                    }
                }
            }

            // ── بنرهای هشدار: مصرف ۸۰٪ و انقضای نزدیک پلن (نسخهٔ ۲) ──
            if (quotaWarnPct != null || expiryDays != null) {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    if (quotaWarnPct != null) {
                        HomeWarnBanner(
                            text = t.quotaWarn(quotaWarnPct), cta = t.quotaWarnCta, onClick = onRenew,
                        )
                    }
                    if (expiryDays != null) {
                        Box(Modifier.height(8.dp))
                        HomeWarnBanner(
                            text = t.expiryWarn(expiryDays), cta = t.expiryWarnCta, onClick = onRenew,
                        )
                    }
                }
            }

            // ── header ──
            Row(
                // v2.1: عنوان کمی پایین‌تر بنشیند — فقط یک پدینگ کوچک بالای هدر
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v2.9.1: لوگوی مینی‌اپ داخل Brand() هست — شیلد قدیمی حذف شد
                Brand(lang)
                Spacer(Modifier.weight(1f))
                Box {
                    Icon(
                        ic(R.drawable.ic_bell), t.inbox,
                        tint = if (unreadNotices > 0) mb.gold else mb.dim,
                        modifier = Modifier.size(21.dp).clickable { onOpenInbox() },
                    )
                    if (unreadNotices > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-4).dp)
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(mb.gold),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "$unreadNotices",
                                color = mb.night,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Icon(
                    ic(R.drawable.ic_send), t.support,
                    tint = mb.dim, modifier = Modifier.size(20.dp).clickable { onSupport() },
                )
                // v2.1: آیکون چرخ‌دنده از هدر حذف شد — تنظیمات حالا در نوار پایین است
            }

            // ── v2.32 — نشان بالای صفحه هنگام اتصال: فقط پرچم + پروتکل + کانال @Mianboor ──
            if (on && !showFlash && (destCc != null || destName.isNotBlank() || protocolName.isNotBlank())) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(mb.panel)
                            .border(1.dp, mb.glow.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        // پرچم کشور مقصد — خانه‌های موتوردار کشور ندارند؛ فقط پروتکل می‌آید
                        if (destCc != null) {
                            Flag(destCc, 16.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            protocolName.ifBlank {
                                destCc?.uppercase(Locale.US) ?: destName
                            },
                            color = mb.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                    // v3.2 — نشان «ترافیک واقعی تایید شد»: فقط وقتی یک درخواست واقعی
                    // HTTPS از دل تونل جواب گرفته — «وصل» یعنی واقعاً وصل (ایدهٔ ۲۰)
                    val trafficVerified by com.mianboor.vpn.VpnState.trafficVerified.collectAsState()
                    if (trafficVerified) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(mb.glow.copy(alpha = 0.14f))
                                .border(1.dp, mb.glow.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(ic(R.drawable.ic_shield_check), null, tint = mb.glow, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                t.trafficOk,
                                color = mb.glow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    // v3.2 — زمان نشست: شمارندهٔ زندهٔ واقعی از لحظهٔ اتصال (ایدهٔ ۲۵)
                    if (on) SessionChip()
                    // کانال رسمی تلگرام — لمس → باز شدن @Mianboor
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(mb.gold.copy(alpha = 0.10f))
                            .border(1.dp, mb.gold.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TG_CHANNEL)))
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(ic(R.drawable.ic_send), null, tint = mb.gold, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "@Mianboor",
                            color = mb.gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // ── power ring ──
            Box(
                Modifier.fillMaxWidth().padding(top = 26.dp).height(192.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (on) {
                    // حلقهٔ ضربان‌دار پشت دکمه — پالس ملایم بیرون/درون
                    val pulse = rememberInfiniteTransition(label = "pulse")
                    val pulseAlpha by pulse.animateFloat(
                        0.85f, 0.25f, infiniteRepeatable(tween(1050), RepeatMode.Reverse), label = "pulseA",
                    )
                    val pulseScale by pulse.animateFloat(
                        1f, 1.09f, infiniteRepeatable(tween(1050), RepeatMode.Reverse), label = "pulseS",
                    )
                    Box(
                        Modifier
                            .size(176.dp)
                            .scale(pulseScale)
                            .alpha(pulseAlpha)
                            .border(2.dp, mb.glow, CircleShape),
                    )
                }
                if (on) {
                    val breathe = rememberInfiniteTransition(label = "breathe")
                    val ba by breathe.animateFloat(
                        0.25f, 0.45f,
                        infiniteRepeatable(tween(3200), RepeatMode.Reverse), label = "ba",
                    )
                    Box(
                        Modifier
                            .size(224.dp)
                            .drawBehind {
                                drawCircle(
                                    Brush.radialGradient(
                                        colors = listOf(mb.glow.copy(alpha = ba), Color.Transparent),
                                        radius = size.minDimension / 2f,
                                    ),
                                )
                            },
                    )
                }
                PowerRing(
                    on = on, busy = busy, blocked = blocked,
                    progress = if (busy) connectProgress else 0,
                    onTap = onToggle,
                    modifier = Modifier
                        .size(176.dp)
                        .onGloballyPositioned { btnCoords = it },
                )
            }

            // ── status ──
            Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    label,
                    color = when {
                        blocked -> mb.danger
                        on -> mb.glow
                        else -> mb.ink
                    },
                    fontSize = 24.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        blocked -> t.blockedSub
                        on -> fmtTimer(seconds)
                        else -> t.tapProtect
                    },
                    color = mb.dim, fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
                // v2.35 — خط مرحلهٔ واقعی حین اتصال: هر چیزی که اینجا می‌آید
                // همین لحظه واقعاً در جریان است + درصد واقعی، با حرکت نرم
                if (busy && connectProgress > 0 && connectProgress < 100) {
                    Text(
                        if (connectStage.isNotBlank()) "$connectStage  •  $connectProgress%"
                        else "$connectProgress%",
                        color = mb.dim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (stealthOn && on) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(mb.glow.copy(alpha = 0.10f))
                            .border(1.dp, mb.glow.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Icon(ic(R.drawable.ic_shield_alert), null, tint = mb.glow, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t.stealthBadge, color = mb.glow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                // v2.31 — نشان مقصد به بالای صفحه منتقل شد؛ اینجا فقط فلش لحظهٔ اتصال و هشدارها می‌مانند
                if (showFlash && on) {
                    // فلش لحظه اتصال: پرچم مبدا → متن → پرچم سرور
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(mb.glow.copy(alpha = 0.10f))
                            .border(1.dp, mb.glow.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Flag(originCc, 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            t.connectFlash(
                                countryName(originCc, lang),
                                destCc?.let { countryName(it, lang) }.takeUnless { it.isNullOrBlank() } ?: destName.ifBlank { countryName(originCc, lang) },
                            ),
                            color = mb.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("→", color = mb.dim, fontSize = 12.sp)
                        Spacer(Modifier.width(6.dp))
                        Flag(destCc ?: "xx", 18.dp)
                    }
                }
                if (warn != null && !on) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(mb.danger.copy(alpha = 0.1f))
                            .border(1.dp, mb.danger.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(ic(R.drawable.ic_shield_alert), null, tint = mb.danger, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(warn, color = mb.danger, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // ── v2.1+v2.2: زیر دکمهٔ اتصال اصلی — «پروکسی تلگرام» و «وبگردی کامل» کنار هم ──
            // افکت شیشه‌ای: هر ۵ ثانیه یک رفلکس نور مورب از روی دکمهٔ تلگرام می‌گذرد
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                val shine = rememberInfiniteTransition(label = "tgshine")
                val shineX by shine.animateFloat(
                    initialValue = -1.8f,
                    targetValue = 2.8f,
                    animationSpec = infiniteRepeatable(
                        animation = keyframes {
                            durationMillis = 5000
                            2.8f at 1600   // سویپ نور در ۱٫۶ ثانیهٔ اول
                            2.8f at 5000   // بقیهٔ چرخه — خارج از دکمه
                        },
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "tgshinex",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(mb.gold.copy(alpha = 0.10f))
                        .border(1.dp, mb.gold.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .drawWithContent {
                            drawContent()
                            // باند نور مورب — شیشه‌ای که نور به آن می‌خورد
                            val w = size.width
                            val h = size.height
                            val x = shineX * w
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.40f),
                                        Color.Transparent,
                                    ),
                                    start = Offset(x, 0f),
                                    end = Offset(x + w * 0.42f, h * 1.4f),
                                ),
                            )
                        }
                        .clickable { onOpenTgProxy() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(ic(R.drawable.ic_send), null, tint = mb.gold, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(t.tgProxy, color = mb.gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // ── current server card ──
            // v2.36 — وقتی وصل است یا سروری انتخاب نیست، این کارت مخفی می‌شود:
            // نشان اتصال بالای صفحه همه‌چیز را می‌گوید و «سروری پیدا نشد»
            // فقط صفحه را شلوغ می‌کرد. کاربر پرمیوم سرورِ انتخابی‌اش را در
            // حالت آماده می‌بیند و با لمس به سرورها می‌رود.
            if (!on && !busy && server != null) {
                PanelCard(
                    Modifier.padding(top = 20.dp),
                    onClick = onPickServer,
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Flag(server.country, 40.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            // v2.30 — مخفف کشور کنار نام سرور تا کارت اطلاعات اتصال با نشان اصلی هم‌خوان باشد
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(server.name, color = mb.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                if (server.country.isNotBlank() && server.country != "xx") {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        server.country.uppercase(Locale.US),
                                        color = mb.glow, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(mb.glow.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Bars(server.ping)
                                Spacer(Modifier.width(8.dp))
                                Text("${server.ping} ms", color = mb.dim, fontSize = 13.sp)
                            }
                        }
                        FwdChevron(rtl)
                    }
                }
            }

            // ── v3.1 — دکمهٔ طلایی «پروتکل های رایگان» — نسخهٔ سبک کارت قبلی ──
            // دکمهٔ «رایگان» از نوار پایین به همین‌جا منتقل شد؛ پروتکل‌ها شناور
            // داخل دکمه‌اند و هر ۱۰ ثانیه یک رفلکس نور مورب از روی آن می‌گذرد.
            // لمس دکمه = صفحهٔ کامل بخش رایگان با پینگ واقعی هر خانه.
            // v2.25: فقط وقتی از پنل مدیر خاموش نشده باشد
            if (freeVisible) {
                val freeShine = rememberInfiniteTransition(label = "freeshine")
                val freeShineX by freeShine.animateFloat(
                    initialValue = -1.8f,
                    targetValue = 2.8f,
                    animationSpec = infiniteRepeatable(
                        animation = keyframes {
                            durationMillis = 10000
                            2.8f at 2600   // سویپ نور — حدود ۲٫۶ ثانیه
                            2.8f at 10000  // بقیهٔ چرخهٔ ۱۰ ثانیه‌ای — نور بیرون از دکمه
                        },
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "freeshinex",
                )
                // شناوری نرم پروتکل‌ها — هر اسم با فاز خودش بالا/پایین می‌آید
                val bob = rememberInfiniteTransition(label = "freebob")
                val bobA by bob.animateFloat(
                    -1f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobA",
                )
                val bobB by bob.animateFloat(
                    1f, -1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobB",
                )
                val bobC by bob.animateFloat(
                    -1f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobC",
                )
                val bobs = listOf(bobA, bobB, bobC, bobB, bobA)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(mb.gold.copy(alpha = 0.10f))
                        .border(1.dp, mb.gold.copy(alpha = 0.38f), RoundedCornerShape(50))
                        .drawWithContent {
                            drawContent()
                            // رفلکس نور مورب — هر ۱۰ ثانیه یک‌بار
                            val w = size.width
                            val h = size.height
                            val x = freeShineX * w
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.30f),
                                        Color.Transparent,
                                    ),
                                    start = Offset(x, 0f),
                                    end = Offset(x + w * 0.45f, h * 1.35f),
                                ),
                            )
                        }
                        .clickable { onOpenFree() }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Icon(ic(R.drawable.ic_globe), null, tint = mb.gold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t.freeProtoTitle, color = mb.gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                    // پروتکل‌های شناور — فقط اسم‌ها، کوچک و آرام، بدون شلوغی
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val protoNames = listOf("WireGuard", "Lantern", "Psiphon", "Tor", "Shard")
                        protoNames.forEachIndexed { i, p ->
                            Text(
                                p,
                                color = mb.gold.copy(alpha = if (on) 0.85f else 0.62f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.offset(y = (bobs[i % bobs.size] * 1.6f).dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FwdChevron(rtl)
                }
            }

            // ── v2.13: بخش رایگان حالا دکمهٔ مخصوص خودش را در نوار پایین دارد ──

            // ── v2.7: نوار فشردهٔ «اضافه‌شده» — سرورهای سنجاق‌شده با ارتفاع کم،
            //    تا کارت‌های دانلود/آپلود بالاتر بیایند (缩 تاریخچه) ──
            if (favServers.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.favSection, color = mb.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Text("${favServers.size}", color = mb.dim, fontSize = 11.sp)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        favServers.forEach { f ->
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (server?.key == f.key) mb.glow.copy(alpha = 0.14f) else mb.panel)
                                    .border(
                                        1.dp,
                                        if (server?.key == f.key) mb.glow.copy(alpha = 0.5f) else mb.panelEdge,
                                        RoundedCornerShape(50),
                                    )
                                    .clickable { onFavSelect(f.key) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Flag(f.country, 20.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(f.name, color = mb.ink, fontSize = 11.sp, maxLines = 1)
                                Spacer(Modifier.width(4.dp))
                                Text("${f.ping}", color = pingColor(f.ping, mb), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            // ── کارت‌های مصرف — فقط وقتی وصل؛ خاموش، دو کارت خالی «۰ B» زیر
            // حالت‌های سریع بود که نه کار می‌کرد و نه چیزی نشان می‌داد ──
            if (on) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UsageCard(t.download, R.drawable.ic_arrow_down, downBytes, mb.glow, Modifier.weight(1f))
                    UsageCard(t.upload, R.drawable.ic_arrow_up, upBytes, mb.up, Modifier.weight(1f))
                }
            }

            // ── v2.17: نمودار سرعت زنده — از دلتای واقعی آمار تونل (VpnState)، نه عدد تزئینی ──
            if (on) SpeedChart(t.liveSpeed, histDown, histUp, downBps, upBps)

            // v2.1: نوار «آی‌پی مبدا» حذف شد — گرفتن IP و کش آن در MainActivity سر جایش است
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun UsageCard(title: String, icon: Int, bytes: Long, tint: Color, modifier: Modifier = Modifier) {
    val mb = LocalMb.current
    PanelCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ic(icon), null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, color = mb.dim, fontSize = 13.sp)
            }
            Text(
                fmtBytes(bytes), color = mb.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp), maxLines = 1,
            )
        }
    }
}

/**
 * v2.17 — نمودار سرعت زنده. داده از دلتای واقعی آمار تونل می‌آید (هر ثانیه یک نمونه
 * در MainActivity) — نمودار فقط نمایش آن است، نه عدد تولیدی.
 */
@Composable
private fun SpeedChart(title: String, histDown: List<Long>, histUp: List<Long>, downBps: Long, upBps: Long) {
    val mb = LocalMb.current
    PanelCard(Modifier.padding(top = 12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = mb.dim, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "${fmtSpeed(downBps)} ↓   ${fmtSpeed(upBps)} ↑",
                    color = mb.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(top = 12.dp),
            ) {
                val n = maxOf(histDown.size, histUp.size)
                if (n >= 2) {
                    val maxV = maxOf(
                        (histDown.maxOrNull() ?: 0L),
                        (histUp.maxOrNull() ?: 0L),
                        1L,
                    ).toFloat()
                    fun pathOf(hist: List<Long>): Path {
                        val p = Path()
                        val step = size.width / (n - 1).coerceAtLeast(1)
                        hist.forEachIndexed { i, v ->
                            val x = i * step
                            val y = size.height - (v.toFloat() / maxV) * size.height * 0.92f - 2f
                            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                        }
                        return p
                    }
                    drawPath(
                        pathOf(histDown),
                        color = mb.glow,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawPath(
                        pathOf(histUp),
                        color = mb.up.copy(alpha = 0.85f),
                        style = Stroke(width = 1.5f, cap = StrokeCap.Round),
                    )
                } else {
                    // یک خط پایهٔ خنثی — هنوز نمونهٔ کافی نیامده
                    drawLine(
                        color = mb.panelEdge,
                        start = Offset(0f, size.height - 2f),
                        end = Offset(size.width, size.height - 2f),
                        strokeWidth = 2f,
                    )
                }
            }
        }
    }
}

/**
 * The demo power button: static panel-edge ring when off, glowing double ring
 * when on, spinning arc when connecting — and a red blocked ring for Kill Switch.
 * v2.35 — حین اتصال، قوسِ واقعی درصد با حرکت نرم پر می‌شود و عدد داخل قرص می‌نشیند.
 */
@Composable
private fun PowerRing(on: Boolean, busy: Boolean, blocked: Boolean = false, progress: Int = 0, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val mb = LocalMb.current
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "angle",
    )
    // v2.35 — حرکت نرم قوس درصد (عدد همچنان واقعی است)
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0, 100).toFloat(),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "hprogress",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clickable { onTap() },
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rOuter = size.minDimension / 2f - 2.dp.toPx()
            if (on) {
                drawCircle(mb.glow, radius = rOuter, style = Stroke(4.dp.toPx()))
                drawCircle(mb.glow.copy(alpha = 0.25f), radius = rOuter, style = Stroke(9.dp.toPx()))
            } else if (blocked) {
                drawCircle(mb.danger, radius = rOuter, style = Stroke(4.dp.toPx()))
                drawCircle(mb.danger.copy(alpha = 0.25f), radius = rOuter, style = Stroke(9.dp.toPx()))
            } else if (busy && progress > 0) {
                // v2.35 — قوسِ واقعی درصد + حلقهٔ کم‌رنگ مرجع
                drawCircle(mb.glow.copy(alpha = 0.18f), radius = rOuter, style = Stroke(4.dp.toPx()))
                drawArc(
                    mb.glow, startAngle = -90f,
                    sweepAngle = (smoothProgress * 3.6f).coerceIn(0f, 360f), useCenter = false,
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                    topLeft = Offset(cx - rOuter, cy - rOuter),
                    size = androidx.compose.ui.geometry.Size(rOuter * 2, rOuter * 2),
                )
            } else if (busy) {
                rotate(angle, Offset(cx, cy)) {
                    drawArc(
                        mb.glow, startAngle = 0f, sweepAngle = 96f, useCenter = false,
                        style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                        topLeft = Offset(cx - rOuter, cy - rOuter),
                        size = androidx.compose.ui.geometry.Size(rOuter * 2, rOuter * 2),
                    )
                }
                drawCircle(mb.glow.copy(alpha = 0.25f), radius = rOuter, style = Stroke(4.dp.toPx()))
            } else {
                drawCircle(mb.panelEdge, radius = rOuter, style = Stroke(4.dp.toPx()))
            }
        }
        // v3.1 — قرص شیشه‌ای خیلی نرم: پایهٔ نیمه‌شفاف به‌جای پنلِ توپر،
        // لبهٔ بالایی روشن‌تر از پایین، یک هایلایت مایلِ ثابت و یک خطِ لبهٔ
        // شیشه — ترکیبی که حس «بلورِ نرم» می‌دهد بدون هزینهٔ blur واقعی.
        Box(
            Modifier
                .size(128.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        0f to mb.panel.copy(alpha = if (mb.light) 0.62f else 0.50f),
                        0.55f to mb.panel.copy(alpha = if (mb.light) 0.48f else 0.34f),
                        1f to mb.panel.copy(alpha = if (mb.light) 0.38f else 0.22f),
                    ),
                )
                .drawWithContent {
                    drawContent()
                    // هایلایت شیشه — موج نوری ثابت از بالا-راست به پایین-چپ
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (mb.light) 0.50f else 0.22f),
                                Color.White.copy(alpha = 0.04f),
                                Color.Transparent,
                                Color.Transparent,
                            ),
                            start = Offset(size.width * 0.12f, 0f),
                            end = Offset(size.width * 0.72f, size.height),
                        ),
                    )
                    // هستهٔ نور مرکزی — عمقِ شیشه
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (mb.light) 0.28f else 0.10f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.34f),
                            radius = size.width * 0.55f,
                        ),
                        radius = size.width * 0.55f,
                        center = Offset(size.width * 0.5f, size.height * 0.34f),
                    )
                }
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (mb.light) 0.75f else 0.42f),
                        1f to Color.White.copy(alpha = if (mb.light) 0.10f else 0.05f),
                    ),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (!on && busy && progress > 0 && progress < 100) {
                // v2.35 — عدد واقعی درصد داخل قرص حین اتصال
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        ic(R.drawable.ic_power), null,
                        tint = mb.glow,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "$progress%",
                        color = mb.glow,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Icon(
                    ic(R.drawable.ic_power), null,
                    tint = when {
                        on -> mb.glow
                        blocked -> mb.danger
                        else -> mb.dim
                    },
                    modifier = Modifier.size(48.dp),
                )
            }
        }
    }
}

/** بنر هشدار خانه — متن + دکمهٔ اقدام (نسخهٔ ۲). */
@Composable
private fun HomeWarnBanner(text: String, cta: String, onClick: () -> Unit) {
    val mb = LocalMb.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(mb.gold.copy(alpha = 0.10f))
            .border(1.dp, mb.gold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ic(R.drawable.ic_crown), null, tint = mb.gold, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = mb.ink, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(
            cta, color = mb.night, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(mb.gold)
                .clickable { onClick() }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

/**
 * v3.2 — چیپ «زمان نشست»: شمارندهٔ زندهٔ واقعی از لحظهٔ اتصال
 * (VpnState.connectedAt که سرویس در لحظهٔ CONNECTED واقعی ست می‌کند).
 */
@Composable
private fun SessionChip() {
    val connectedAt by com.mianboor.vpn.VpnState.connectedAt.collectAsState()
    if (connectedAt <= 0L) return
    val mb = LocalMb.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(connectedAt) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val secs = ((now - connectedAt) / 1000L).coerceAtLeast(0L)
    val h = secs / 3600L
    val m = (secs % 3600L) / 60L
    val s = secs % 60L
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(mb.panel)
            .border(1.dp, mb.panelEdge, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s),
            color = mb.dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}
