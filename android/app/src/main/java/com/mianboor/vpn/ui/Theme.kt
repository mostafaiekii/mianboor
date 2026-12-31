package com.mianboor.vpn.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.mianboor.vpn.R

/** Full palette of one Mianboor theme — mirrors the web demo CSS variables. */
data class MbColors(
    val night: Color,
    val panel: Color,
    val panelEdge: Color,
    val ink: Color,
    val dim: Color,
    val glow: Color,
    val onGlow: Color,
    val gold: Color,
    val danger: Color,
    val up: Color,
    val light: Boolean = false,
)

/**
 * v2.36 — دو تم تیره/روشن. v3.1 — خاکستری هم اضافه شد (بین مشکی و سفید،
 * محو و آرام). تم‌های قدیمی (Midnight/Forest/Rose/Slate/Sand) حذف شده‌اند؛
 * نام‌های ذخیره‌شدهٔ قدیمی با themOf مهاجرت می‌شوند.
 */
enum class ThemeName(val labelEn: String, val labelFa: String) {
    DARK("Dark", "تیره"),
    GREY("Grey", "خاکستری"),
    LIGHT("Light", "روشن"),
}

object MbThemes {

    private val GOLD = Color(0xFFF7C243)
    private val DANGER = Color(0xFFFF6367)
    private val UP = Color(0xFFB191EA)

    /** تیرهٔ مشکی — پس‌زمینهٔ تقریباً کامل مشکی با لهجه‌های همیشگی میانبر. */
    val DARK = MbColors(
        night = Color(0xFF060709), panel = Color(0xFF101216), panelEdge = Color(0xFF1F242B),
        ink = Color(0xFFEEF2F9), dim = Color(0xFFA9B2C3), glow = Color(0xFF49E9B8),
        onGlow = Color(0xFF001C1F), gold = GOLD, danger = DANGER, up = UP,
    )
    /** روشن سفید — پس‌زمینهٔ سفید با همان لهجه‌ها؛ حالت روشن واقعی (light=true). */
    val LIGHT = MbColors(
        night = Color(0xFFFFFFFF), panel = Color(0xFFF4F5F7), panelEdge = Color(0xFFDCDFE5),
        ink = Color(0xFF16181D), dim = Color(0xFF5C6470), glow = Color(0xFF04896A),
        onGlow = Color(0xFFF6FFF9), gold = Color(0xFF946D00), danger = Color(0xFFC92E3B),
        up = Color(0xFF6E519D), light = true,
    )

    /** v3.1 — خاکستری: بین مشکی و سفید؛ پس‌زمینهٔ خاکستریِ نرم با همان لهجه‌ها. */
    val GREY = MbColors(
        night = Color(0xFF191A1C), panel = Color(0xFF242628), panelEdge = Color(0xFF36393C),
        ink = Color(0xFFE9EAEC), dim = Color(0xFF9FA3A8), glow = Color(0xFF3DD6A4),
        onGlow = Color(0xFF001C14), gold = Color(0xFFE3B14E), danger = Color(0xFFE96870),
        up = Color(0xFFA391CE), light = false,
    )

    val ORDER: List<ThemeName> = ThemeName.values().toList()

    fun of(name: ThemeName): MbColors = when (name) {
        ThemeName.DARK -> DARK
        ThemeName.GREY -> GREY
        ThemeName.LIGHT -> LIGHT
    }

    /** مهاجرت نام‌های ذخیره‌شدهٔ قدیمی: تم‌های تیره → DARK، تم روشن → LIGHT. */
    fun themOf(raw: String): ThemeName = when (raw) {
        "LIGHT", "SAND" -> ThemeName.LIGHT
        "DARK" -> ThemeName.DARK
        else -> ThemeName.DARK      // MIDNIGHT/FOREST/ROSE/SLATE و هر نام ناشناخته
    }
}

/** Deep frame color behind cards (used for inset chips). */
val FrameColor = Color(0xFF04050D)

val LocalMb = staticCompositionLocalOf { MbThemes.DARK }

val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

/** Ping color tone — same thresholds as the web demo.
 *  سبز تا ۱۱۰ · نارنجی ۱۱۰ تا ۲۰۰ · قرمز بالای ۲۰۰ (999 = سرور مرده) */
fun pingColor(ping: Int, mb: MbColors): Color =
    if (ping <= 110) mb.glow else if (ping <= 200) mb.gold else mb.danger

/** Signal bar count for a ping value — boundaries aligned with the color zones. */
fun pingBars(ping: Int): Int =
    if (ping <= 70) 4 else if (ping <= 110) 3 else if (ping <= 200) 2 else 1
