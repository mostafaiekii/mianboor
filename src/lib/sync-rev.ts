import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import crypto from "node:crypto";

/**
 * v2.3 — «rev» وضعیت توزیع: اثری که با هر تغییر کانفیگ/پروکسی/نسخه عوض می‌شود.
 *
 * اپ اندروید هر ۳۰ ثانیه فقط همین اثر را می‌پرسد (پاسخ ~۱۰۰ بایت) و وقتی
 * عوض شده بود، همان لحظه سنک کامل می‌گیرد. یعنی کانفیگی که مدیر منتشر
 * می‌کند حداکثر ~۳۰ ثانیه بعد روی اپ‌های بازِ کاربران است — بدون پوش،
 * بدون اسکرول دستی، بدون «انگار افلاینه».
 *
 * خودِ اثر از داده واقعی ساخته می‌شود (تعداد + آخرین تغییر کانفیگ‌های فعال،
 * پروکسی‌های فعال تلگرام و نسخهٔ اعلامی) — هیچ شمارنده‌ای که ممکن است
 * جا بماند وجود ندارد؛ هر تغییری در دیتابیس، rev را عوض می‌کند.
 */
export async function syncRev(): Promise<string> {
  await ensureDb();
  const [cfgAgg, tgAgg, latest, flagRows] = await Promise.all([
    db.vpnConfig
      .aggregate({ _count: true, _max: { updatedAt: true }, where: { active: true } })
      .catch(() => null),
    db.tgProxy
      .aggregate({ _count: true, _max: { updatedAt: true }, where: { active: true } })
      .catch(() => null),
    db.appSetting
      .findMany({ where: { key: { in: ["latest_code", "pay_card"] } } })
      .catch(() => [] as { key: string; value: string }[]),
    // v2.4 — پرچم‌ها داخل هش هستند: تغییر حالت رایگان/فروش → rev عوض می‌شود → سنک کامل
    db.appSetting
      .findMany({ where: { key: { in: ["app_mode", "free_net"] } } })
      .catch(() => [] as { key: string; value: string }[]),
  ]);
  const cfg = cfgAgg ? `${cfgAgg._count}|${cfgAgg._max.updatedAt?.toISOString() ?? ""}` : "x";
  const tg = tgAgg ? `${tgAgg._count}|${tgAgg._max.updatedAt?.toISOString() ?? ""}` : "x";
  const ver = latest.find((s) => s.key === "latest_code")?.value ?? "";
  const pay = latest.find((s) => s.key === "pay_card")?.value ?? "";
  const fMode = flagRows.find((s) => s.key === "app_mode")?.value ?? "sell";
  const fNet = flagRows.find((s) => s.key === "free_net")?.value ?? "1";
  return crypto
    .createHash("sha1")
    .update(`${cfg}#${tg}#${ver}#${pay}#${fMode}#${fNet}`)
    .digest("hex")
    .slice(0, 12);
}
