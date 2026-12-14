import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";

/**
 * v2.4 — پرچم‌های «دسترس‌پذیری اپ» — از پنل مدیریت کنترل می‌شوند:
 *
 *   app_mode  = "sell"     (پیش‌فرض) حالت عادی: کانفیگ‌های VIP فقط برای پرمیوم‌ها،
 *                          بخش فروش/کیف پول/پلن‌ها همه‌جا قابل دیدن.
 *   app_mode  = "free_all" حالت «همه‌چیز رایگان»: سرور همهٔ کانفیگ‌های فعال را
 *                          (حتی premium) به هر دستگاهی می‌دهد و اپ تمام UIهای
 *                          فروش را بی‌صدا مخفی می‌کند — کاربر هیچ ردی از فروش
 *                          VIP نمی‌بیند. با برگرداندن به "sell" همه‌چیز برمی‌گردد.
 *   free_net  = "1"|"0"    بخش «اینترنت رایگان» در اپ دیده شود یا نه (پیش‌فرض ۱).
 *
 * انتقال به اپ: در پاسخ /api/client/configs و /api/client/rev — و چون مقدار
 * پرچم‌ها داخل هش rev هم هست، تغییرِ هر کدام حداکثر ~۳۰ ثانیه بعد به اپ‌های
 * باز می‌رسد (سنک کامل خودکار).
 */
export type AppFlags = { app_mode: "sell" | "free_all"; free_net: "1" | "0" };

export const DEFAULT_FLAGS: AppFlags = { app_mode: "sell", free_net: "1" };

export function normalizeFlags(appMode?: string, freeNet?: string): AppFlags {
  return {
    app_mode: appMode === "free_all" ? "free_all" : "sell",
    free_net: freeNet === "0" ? "0" : "1",
  };
}

/** خواندن پرچم‌ها از AppSetting — همیشه جواب می‌دهد (پیش‌فرض در هر خطا). */
export async function readFlags(): Promise<AppFlags> {
  try {
    await ensureDb();
    const rows = await db.appSetting.findMany({
      where: { key: { in: ["app_mode", "free_net"] } },
    });
    const get = (k: string) => rows.find((r) => r.key === k)?.value ?? "";
    return normalizeFlags(get("app_mode"), get("free_net"));
  } catch {
    return DEFAULT_FLAGS;
  }
}
