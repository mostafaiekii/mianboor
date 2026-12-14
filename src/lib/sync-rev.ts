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
 * پروکسی‌های فعال تلگرام، وضعیت پرمیوم دستگاه‌ها و نسخهٔ اعلامی) — هیچ
 * شمارنده‌ای که ممکن است جا بماند وجود ندارد؛ هر تغییری در دیتابیس، rev را عوض می‌کند.
 *
 * v2.5 — وضعیت پرمیوم دستگاه‌ها هم داخل هش است: وقتی مدیر از پنل VIP یک
 * دستگاه را می‌بندد/باز می‌کند، rev عوض می‌شود و همان اپِ باز حداکثر ~۳۰
 * ثانیه بعد سنک کامل می‌گیرد — یعنی لوگوی طلایی اکانت و دسترسی VIP بیدرنگ
 * با سوییچ مدیر همگام می‌شود، نه بعد از ۱۵ دقیقه.
 */
export async function syncRev(): Promise<string> {
  await ensureDb();
  const [cfgAgg, tgAgg, devAgg, latest, flagRows] = await Promise.all([
    db.vpnConfig
      .aggregate({ _count: true, _max: { updatedAt: true }, where: { active: true } })
      .catch(() => null),
    db.tgProxy
      .aggregate({ _count: true, _max: { updatedAt: true }, where: { active: true } })
      .catch(() => null),
    // v2.5 — فقط دستگاه‌های پرمیومِ همین حالا (تعداد + دیرترین انقضا)؛
    // سوییچ VIP مدیر این دو را عوض می‌کند → rev عوض می‌شود → سنک کامل
    db.device
      .aggregate({
        _count: true,
        _max: { premiumUntil: true },
        where: { premiumUntil: { gt: new Date() } },
      })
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
  const dev = devAgg ? `${devAgg._count}|${devAgg._max.premiumUntil?.toISOString() ?? ""}` : "x";
  const ver = latest.find((s) => s.key === "latest_code")?.value ?? "";
  const pay = latest.find((s) => s.key === "pay_card")?.value ?? "";
  const fMode = flagRows.find((s) => s.key === "app_mode")?.value ?? "sell";
  const fNet = flagRows.find((s) => s.key === "free_net")?.value ?? "1";
  return crypto
    .createHash("sha1")
    .update(`${cfg}#${tg}#${dev}#${ver}#${pay}#${fMode}#${fNet}`)
    .digest("hex")
    .slice(0, 12);
}
