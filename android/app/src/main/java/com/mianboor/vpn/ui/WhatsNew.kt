package com.mianboor.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeClicks
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mianboor.vpn.R

/**
 * v3.2 — شیت «تازه‌ها» (ایدهٔ ۲۷): بعد از نصب نسخهٔ جدید، یک بار خلاصهٔ
 * کاربرمحورِ همان نسخه فارسی/انگلیسی نشان داده می‌شود. محتوا فقط چیزهایی است
 * که کاربر واقعاً می‌بیند — همان قاعدهٔ «چانج‌لاگ کاربرمحور»؛ هیچ اصطلاح
 * فنی/داخلی در آن نیست.
 */
object WhatsNew {

    /** هر نسخه = فهرست کوتاه کاربرمحور. نسخه‌های قدیمی‌تر حذف می‌شوند تا فایل سبک بماند. */
    val map: Map<String, List<String>> = mapOf(
        "3.2.0" to listOf(
            "اتصال سریع‌تر: ۳ مسیر برتر هم‌زمان تست می‌شوند و سریع‌ترینِ واقعاً‌زنده انتخاب می‌شود",
            "نشان سبز «ترافیک واقعی تایید شد» — وصل بودن یعنی واقعاً وصل بودن",
            "اگر کیفیت مسیر وسط کار افت کند، خودکار و بی‌صدا به مسیر سالم تعویض می‌شود",
            "حافظهٔ جدا برای وای‌فای و دیتا — هر شبکه سریع‌ترین مسیر خودش را یاد می‌گیرد",
            "نمودار و انیمیشن تونل حالا با ترافیک واقعی نفس می‌کشند",
            "زمان نشست روی صفحهٔ اصلی + لرزش ملایم لحظهٔ وصل شدن",
            "ویجت صفحهٔ گوشی: بدون باز کردن اپ وصل/قطع کن",
            "شیشه‌ای نرم‌تر روی پنجره‌ها + شیت «تازه‌ها»",
        ),
        "3.1.0" to listOf(
            "رفع ریشه‌ای «متصل است ولی هیچ سایتی باز نمی‌شود»",
            "وایرگارد و لنترن با نردبان واقعی خودشان",
            "تم خاکستری + دکمهٔ روشن/خاموش شیشه‌ای",
        ),
    )

    fun has(version: String): Boolean = map.containsKey(version)

    fun bullets(version: String): List<String> = map[version] ?: emptyList()
}

@Composable
fun WhatsNewSheet(
    lang: Lang,
    version: String,
    onClose: () -> Unit,
) {
    val t = stringsOf(lang)
    val mb = LocalMb.current
    val bullets = WhatsNew.bullets(version)
    Box(
        Modifier
            .fillMaxSize()
            .background(mb.night.copy(alpha = 0.72f))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .fillMaxWidth()
                .clipSheetGlass()
                .consumeClicks()
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ic(R.drawable.ic_globe), null, tint = mb.glow, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.whatsNewTitle, color = mb.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("v" + version, color = mb.dim, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                bullets.forEach { b ->
                    Row(Modifier.padding(vertical = 5.dp)) {
                        Text("•", color = mb.glow, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(b, color = mb.ink, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(mb.glow.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                    .clickable { onClose() }
                    .padding(vertical = 12.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Text(t.whatsNewOk, color = mb.panel, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * v3.2 — شیشهٔ نرم مشترک: پس‌زمینهٔ نیمه‌شفاف با لبهٔ ملایم و موج نور ثابت —
 * همان زبان بصری دکمهٔ شیشه‌ای، حالا روی شیت‌ها و پنجره‌ها هم (ایدهٔ ۱۴).
 * composable است چون رنگ‌ها را از تم فعلی می‌خواند.
 */
@Composable
fun Modifier.clipSheetGlass(): Modifier {
    val mb = LocalMb.current
    return this
        .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
        .background(
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.055f),
                    androidx.compose.ui.graphics.Color.Transparent,
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.03f),
                ),
            ),
            RoundedCornerShape(18.dp),
        )
        .background(mb.panel.copy(alpha = 0.965f), RoundedCornerShape(18.dp))
}
