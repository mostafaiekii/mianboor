import { NextResponse } from "next/server";
import { syncRev } from "@/lib/sync-rev";
import { clientToken } from "@/lib/admin-auth";
import { readFlags } from "@/lib/flags";

/**
 * v2.3 — پایش سبک توزیع: اپ هر ۳۰ ثانیه فقط «اثر وضعیت» را می‌پرسد؛
 * اگر عوض شده بود، خودش سنک کامل /api/client/configs را می‌گیرد.
 *
 * چرا این نقطه؟ سنک کامل لیست کانفیگ‌ها را برمی‌گرداند و روی اپراتورهایی
 * که دامنه را کُند/گرم می‌کنند، پایش مکررِ آن سنگین است؛ این پاسخ ~۱۰۰
 * بایت است و حتی روی بدترین شبکه در یک ثانیه جواب می‌دهد — یعنی
 * کانفیگ منتشرشدهٔ مدیر حداکثر ~۳۰ ثانیه بعد روی اپ کاربران است.
 *
 * lastSeen اینجا به‌روز نمی‌شود (سنک کامل که می‌شود) تا آمار «دستگاه‌های
 * واقعاً سنک‌گرفته» صادقانه بماند.
 *
 * فراخوانی: GET /api/client/rev?token=CLIENT_TOKEN
 */
export async function GET(req: Request) {
  const token = new URL(req.url).searchParams.get("token");
  if (!token || token !== clientToken()) {
    return NextResponse.json({ ok: false, error: "توکن نامعتبر" }, { status: 401 });
  }
  const rev = await syncRev().catch(() => "");
  // v2.4 — پرچم‌ها هم با همین پایش سبک منتقل می‌شوند؛ تغییر حالت رایگان/فروش
  // حداکثر ~۳۰ ثانیه بعد روی اپ‌های باز اعمال می‌شود
  const flags = await readFlags();
  return NextResponse.json(
    { ok: true, rev, flags },
    { headers: { "Cache-Control": "no-store" } },
  );
}
