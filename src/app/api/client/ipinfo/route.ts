import { NextRequest, NextResponse } from "next/server";

export const dynamic = "force-dynamic";

/**
 * v2.17 — «IP من چیست؟» — تست واقعی نشتی برای صفحهٔ بررسی IP اپ.
 *
 * اپ این نقطه را دو بار صدا می‌زند:
 *  ۱) عادی — وقتی VPN وصل است، این درخواست از داخل تونل می‌گذرد و IP خروجی تونل برمی‌گردد؛
 *     وقتی قطع است، IP اینترنت واقعی کاربر.
 *  ۲) با bind به شبکهٔ زیرین (بدون تونل) — همیشه IP اینترنت واقعی.
 *
 * مقایسهٔ دو جواب = حکم واقعی «آیا ترافیک از تونل می‌گذرد یا نشتی دارد؟»
 *
 * کشور/شهر از هدرهای ژئوی Vercel می‌آید (بر اساس IP لبه‌دیده‌شده) — بدون وابستگی
 * به سرویس خارجی؛ اینترفیس باید در ایران هم بی‌وقفه جواب دهد.
 */
export async function GET(req: NextRequest) {
  const h = req.headers;
  const fwd = (h.get("x-forwarded-for") ?? "").split(",")[0].trim();
  const cfIp = h.get("cf-connecting-ip")?.trim() ?? "";
  const ip = fwd || cfIp;
  const country = (h.get("x-vercel-ip-country") ?? "").toLowerCase();
  const cityRaw = h.get("x-vercel-ip-city") ?? "";
  const city = cityRaw ? (() => { try { return decodeURIComponent(cityRaw); } catch { return cityRaw; } })() : "";

  return NextResponse.json(
    { ok: true, ip, country, city },
    { headers: { "Cache-Control": "no-store" } },
  );
}
