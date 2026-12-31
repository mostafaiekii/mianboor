package com.mianboor.vpn.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * پس‌زمینهٔ تونل — هم‌زبان سایت میانبر (mianboor.vercel.app):
 *
 * v2.20 — جهت حرکت برعکس شد: حلقه‌ها از عمق (نقطهٔ گریز، همان نور انتهای تونل)
 * بیرون می‌زنند و بزرگ‌می‌شوند تا از کنار بیننده رد شوند — یعنی «در حال حرکت
 * به سمت نور خروج». حالت عادی: رانش بسیار آرام. وقتی اتصال موفق شد (`fast`)
 * حرکت نرم تندتر می‌شود و نور انتهای تونل بزرگ‌تر و پرنورتر می‌شود.
 *
 * v2.36 — سرعت با «درصد واقعی اتصال» بالا می‌رود: حین اتصال، هرچه درصدِ
 * واقعی جلوتر باشد حلقه‌ها تندتر رو به مرکزِ تونل (مرکز دقیق دکمهٔ اتصال)
 * می‌گذرند و نور خروج پرنورتر می‌شود — حس سرعت و موفقیت همراه خودِ عدد.
 *
 * `focus` مرکز تونل بر حسب پیکسل داخل همین Canvas است — هر صفحه آن را دقیقاً
 * روی مرکز دکمهٔ پاور خودش می‌گذارد (صفحهٔ اصلی و بخش رایگان). اگر null باشد
 * از مرکز پیش‌فرض استفاده می‌شود.
 *
 * فقط نقاشی پشت محتواست؛ به هیچ منطق اتصالی دست نمی‌زند و رویداد لمسی هم
 * نمی‌گیرد.
 */
@Composable
fun TunnelBackdrop(
    fast: Boolean,
    modifier: Modifier = Modifier,
    focus: Offset? = null,
    progress: Int = 0,
) {
    // سرعت رانش و نور خروج — با tween نرم بین حالت آرام، «با درصد واقعی» و
    // «رو به جلو» جابه‌جا می‌شوند: ۰٫۳ آرام → تا ~۱٫۲ در ۹۰٪ → ۱ بعد از وصل
    val speedTarget = if (fast) 1f else 0.30f + (progress.coerceIn(0, 100) / 100f) * 0.9f
    val speed by animateFloatAsState(speedTarget, tween(1200), label = "tunnelSpeed")
    val glowTarget = if (fast) 0.34f else 0.13f + (progress.coerceIn(0, 100) / 100f) * 0.12f
    val glowA by animateFloatAsState(glowTarget, tween(1200), label = "tunnelGlowA")
    val glowR by animateFloatAsState(if (fast) 0.34f else 0.20f, tween(1600), label = "tunnelGlowR")
    // فاز رانش — با حلقهٔ فریم به‌روز می‌شود؛ خواندنش داخل Canvas فقط «نقاشی» را
    // دوباره اجرا می‌کند، نه recompose کل صفحه
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                    phase = (phase + dt * 0.15f * speed) % 1f
                }
                last = now
            }
        }
    }
    Canvas(modifier) {
        // مرکز تونل = مرکز دکمهٔ پاور همان صفحه (focus)؛ نبودش → مرکز پیش‌فرض
        val cx = if (focus != null && focus.x > 0f) focus.x else size.width / 2f
        val cy = if (focus != null && focus.y > 0f) focus.y else size.height * 0.42f
        val minDim = size.minDimension
        val maxR = minDim * 2.1f
        // نور خروج تونل — گرم و مایل به سفید، مثل نور روز در انتهای تونلِ سایت؛
        // نفس کشیدن بسیار آرام تا حس «نزدیک‌شدن به نور» زنده بماند
        val breathe = 1f + 0.05f * kotlin.math.sin(phase * 6.2831853f)
        val glowRadius = minDim * glowR * 2.2f * breathe
        drawCircle(
            Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF1D4).copy(alpha = glowA),
                    Color(0xFFFFF1D4).copy(alpha = glowA * 0.35f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = Offset(cx, cy),
        )
        // حلقه‌های تونل — هر حلقه از نورِ مرکز بیرون می‌زند، بزرگ می‌شود و از کنار
        // بیننده رد می‌شود؛ درست مثل وقتی که در تونل به سمت خروج حرکت می‌کنیم.
        // z=1 دورترین (کنار نور، کوچک و محو) → z=0 روی بیننده (بزرگ، سپس محو)
        val rings = 18
        for (i in 0 until rings) {
            val z = ((i.toFloat() / rings) - phase).mod(1f)
            val depth = 0.10f + z * 1.7f
            val r = (minDim * 0.20f) / depth
            if (r > maxR) continue
            val alpha = (1f - z) * (1f - z) * 0.20f * (z * 6f).coerceIn(0f, 1f)
            if (alpha <= 0.004f) continue
            val w = 1.2f + (1f - z) * 2.6f
            drawCircle(Color.White.copy(alpha = alpha), radius = r, center = Offset(cx, cy), style = Stroke(w))
        }
    }
}
