package com.mianboor.vpn.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mianboor.vpn.AppPrefs
import com.mianboor.vpn.Phase
import com.mianboor.vpn.RealPing
import com.mianboor.vpn.R
import com.mianboor.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * v2.17 — «بررسی IP و نشتی» — تست واقعی، بدون تزئین:
 *
 * ۱) درخواست عادی به سرور خودمان → وقتی VPN وصل است از تونل می‌گذرد و «IP تونل»
 *    را نشان می‌دهد؛ کشور آن هم ژئوی واقعی همان IP است.
 *    v2.32 — نکتهٔ حیاتی: ترافیک خودِ اپ از TUN حذف می‌شود
 *    (addDisallowedApplication/allowed-list — برای حلقه‌نشدن)؛ پس درخواست عادی
 *    اپ هرگز از تونل نمی‌گذرد و همیشه IP ایران می‌بیند! حالا وقتی وصلیم،
 *    «IP تونل» از سوکسِ لوکالِ همین هسته (127.0.0.1:socksPort) گرفته می‌شود —
 *    همان مسیری که ترافیک واقعی از دلش می‌گذرد — و کشور خروج هم از
 *    ip-api/ipwho/cloudflare (از دل همان سوکس) می‌آید. تست واقعی تونل، نه
 *    مسیر حذف‌شده.
 * ۲) درخواست با bind صریح به شبکهٔ زیرین (Wi-Fi/دیتا، بدون تونل) → «IP واقعی».
 *
 * مقایسهٔ این دو: تفاوت = تونل همه‌چیز را می‌گیرد (سلامت)؛ برابری = نشتی واقعی.
 * اگر مسیر مستقیم اصلاً باز نشود یعنی تونل مسیر بای‌پس را هم بلعیده (بدون نشتی).
 * ۳) DoH به dns.google — از داخل تونل باید باز شود (DNS هم رمز‌شده در تونل است).
 */
@Composable
fun IpCheckScreen(lang: Lang, onBack: () -> Unit) {
    val t = stringsOf(lang)
    val mb = LocalMb.current
    val rtl = lang == Lang.FA
    val context = LocalContext.current
    val okColor = Color(0xFF3FBF6F)

    var busy by remember { mutableStateOf(false) }
    var tunnelIp by remember { mutableStateOf<String?>(null) }
    var tunnelCc by remember { mutableStateOf<String?>(null) }
    var realIp by remember { mutableStateOf<String?>(null) }
    var realCc by remember { mutableStateOf<String?>(null) }
    var directReachable by remember { mutableStateOf<Boolean?>(null) }
    var dnsOk by remember { mutableStateOf<Boolean?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var retestTick by remember { mutableIntStateOf(0) }

    // اولین اجرا + هر بار «تست دوباره»
    LaunchedEffect(retestTick) {
        busy = true
        err = null
        val under = underlyingNetwork(context)
        // v2.32 — وقتی وصلیم: «IP تونل» = خروج واقعی از دل سوکسِ هسته؛
        // سوکس نبود (پورت هنوز ست نشده/خروج قدیمی)؟ مسیر عادی مثل قبل.
        val viaTunnel = if (VpnState.phase.value == Phase.CONNECTED && VpnState.socksPort.value > 0) {
            withContext(Dispatchers.IO) {
                runCatching {
                    RealPing.exitInfoThroughSocks(VpnState.socksPort.value, 9000)
                }.getOrNull()
            } ?: fetchIpInfo(context, null)
        } else {
            fetchIpInfo(context, null)
        }
        val viaDirect = if (under != null) fetchIpInfo(context, under) else null
        tunnelIp = viaTunnel?.first
        tunnelCc = viaTunnel?.second
        realIp = viaDirect?.first
        realCc = viaDirect?.second
        directReachable = if (under == null) null else viaDirect != null
        dnsOk = dohReachable(context)
        if (tunnelIp.isNullOrBlank()) err = t.ipErr
        busy = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Icon(
            ic(if (rtl) R.drawable.ic_chevron_right else R.drawable.ic_chevron_left),
            "back", tint = mb.dim,
            modifier = Modifier.size(24.dp).clickable { onBack() },
        )
        Text(t.ipCheckTitle, color = mb.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(t.ipCheckSub, color = mb.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))

        // ── حکم کلی ──
        val verdict: Pair<String, Color>? = when {
            busy -> null
            tunnelIp.isNullOrBlank() -> t.ipErr to mb.up
            realIp != null && tunnelIp != realIp -> t.ipVerdictOk to okColor
            realIp != null && tunnelIp == realIp -> t.ipVerdictLeak to mb.up
            directReachable == false -> t.ipVerdictForced to mb.glow
            else -> null
        }
        verdict?.let { v ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(v.second.copy(alpha = 0.14f))
                    .border(1.dp, v.second.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
            ) {
                Text(v.first, color = mb.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // ── IP تونل ──
        PanelCard(Modifier.padding(top = 14.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(t.ipTunnel, color = mb.dim, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text(
                        tunnelIp ?: (if (busy) t.testing else "—"),
                        color = mb.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(10.dp))
                    tunnelCc?.takeIf { it.isNotBlank() }?.let { cc ->
                        Flag(cc, 22.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(cc.uppercase(), color = mb.dim, fontSize = 12.sp)
                    }
                }
            }
        }

        // ── IP واقعی (بدون تونل) ──
        PanelCard(Modifier.padding(top = 12.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(t.ipReal, color = mb.dim, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    val shown = realIp ?: when {
                        busy -> t.testing
                        directReachable == false -> t.ipVerdictForced
                        else -> "—"
                    }
                    Text(shown, color = mb.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    realCc?.takeIf { it.isNotBlank() }?.let { cc ->
                        Flag(cc, 22.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(cc.uppercase(), color = mb.dim, fontSize = 12.sp)
                    }
                }
            }
        }

        // ── DNS از داخل تونل ──
        PanelCard(Modifier.padding(top = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(mb.glow.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ic(R.drawable.ic_globe), null, tint = mb.glow, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.dnsRow, color = mb.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            busy -> t.testing
                            dnsOk == true -> t.dnsOk
                            else -> t.dnsFail
                        },
                        color = mb.dim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(
                    when {
                        busy -> "…"
                        dnsOk == true -> "OK"
                        else -> "✕"
                    },
                    color = if (dnsOk == true && !busy) okColor else mb.up,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }

        // ── تست دوباره ──
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 24.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(mb.glow.copy(alpha = 0.14f))
                .clickable(enabled = !busy) { retestTick++ }
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (busy) t.testing else t.retest, color = mb.glow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        err?.let {
            Text(it, color = mb.up, fontSize = 12.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

// ── منطق تست (خارج از کامپوزابل — بدون state) ──

/** شبکهٔ زیرین (بدون تونل) — اولین Wi-Fi/دیتای واقعی که اینترنت دارد. */
private fun underlyingNetwork(context: Context): Network? {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
    return cm.allNetworks.firstOrNull { n ->
        val caps = cm.getNetworkCapabilities(n)
        caps != null &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
    }
}

/** GET /api/client/ipinfo — network=null یعنی مسیر عادی (از داخل تونل وقتی وصل است). */
private suspend fun fetchIpInfo(context: Context, network: Network?): Pair<String, String>? =
    withContext(Dispatchers.IO) {
        runCatching {
            val base = AppPrefs.serverUrl(context).trim().trimEnd('/')
            if (!base.startsWith("http")) return@runCatching null
            val url = URL("$base/api/client/ipinfo")
            val conn = (network?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Cache-Control", "no-store")
            if (conn.responseCode != 200) { conn.disconnect(); return@runCatching null }
            val j = JSONObject(conn.inputStream.bufferedReader().readText())
            val ip = j.optString("ip").trim()
            if (ip.isBlank()) null else ip to j.optString("country").trim().lowercase()
        }.getOrNull()
    }

/** DoH به dns.google — مسنجری برای اینکه DNS هم از تونل می‌گذرد یا نه. */
private suspend fun dohReachable(context: Context): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://dns.google/resolve?name=mianboor.vercel.app&type=A")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 8000
            val ok = conn.responseCode == 200
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }
