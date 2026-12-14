import { NextResponse } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { clientToken } from "@/lib/admin-auth";
import { syncRev } from "@/lib/sync-rev";
import { readFlags } from "@/lib/flags";

/**
 * نقطه اتصال اپ اندروید (و سایر کلاینت‌ها)
 *
 * توزیع هدفمند کانفیگ‌ها بر اساس دسته‌ی کاربر:
 *  - device=MB-… ارسال شود → سرور وضعیت پرمیوم دستگاه را از دیتابیس می‌خواند
 *    (از سمت مدیریت دستگاه می‌تواند پرمیوم شود) و کانفیگ‌های مجاز همان
 *    دسته را برمی‌گرداند؛ خروجی plan/premiumUntil هم دارد تا اپ همگام شود.
 *  - فقط plan=free|premium (نسخه‌های قدیمی اپ) → همان رفتار قبلی.
 *
 * کاربران هرگز لینک‌ها را در UI نمی‌بینند و لینک خام هرگز داخل اپ باندل نمی‌شود.
 * فراخوانی: GET /api/client/configs?token=CLIENT_TOKEN[&device=MB-…][&plan=free|premium]
 */
export async function GET(req: Request) {
  const { searchParams } = new URL(req.url);
  const token = searchParams.get("token");
  const device = (searchParams.get("device") ?? "").trim().toUpperCase();
  const planParam = (searchParams.get("plan") ?? "").toLowerCase();

  if (!token || token !== clientToken()) {
    return NextResponse.json(
      { ok: false, error: "توکن نامعتبر" },
      { status: 401 },
    );
  }

  await ensureDb();

  // وضعیت پرمیوم دستگاه از سرور (مرجع نهایی)
  let premium = false;
  // تاریخ انقضا به‌صورت epoch-millisecond (عدد) — اپ اندروید این را عددی می‌خواند
  let premiumUntil: number | null = null;
  if (device) {
    const dev = await db.device
      .upsert({
        where: { id: device },
        create: { id: device, lastSeenAt: new Date() },
        update: { lastSeenAt: new Date() },
      })
      .catch(() => null);
    if (dev?.premiumUntil && dev.premiumUntil.getTime() > Date.now()) {
      premium = true;
      premiumUntil = dev.premiumUntil.getTime();
    } else if (dev?.premiumUntil) {
      // انقضا گذشته — وضعیت به روز شود
      premiumUntil = null;
    }
  }

  const plan = device ? (premium ? "premium" : "free") : planParam || "free";

  // v2.4 — پرچم‌های دسترس‌پذیری؛ در حالت free_all همهٔ کانفیگ‌های فعال به همه
  // دستگاه‌ها می‌رسد و اپ UI فروش را مخفی می‌کند. نسخه‌های قدیمی اپ فیلد
  // ناشناختهٔ flags را نادیده می‌گیرند (پس رفتارشان تغییری نمی‌کند).
  const flags = await readFlags();
  const everyoneFree = flags.app_mode === "free_all";

  const configs = await db.vpnConfig.findMany({
    where: {
      active: true,
      // دسته‌بندی توزیع: پرمیوم فقط برای پرمیوم‌ها — مگر در حالت «همه‌چیز رایگان»
      ...(plan === "premium" || everyoneFree ? {} : { premium: false }),
    },
    select: { id: true, name: true, country: true, link: true, premium: true },
    orderBy: { createdAt: "desc" },
  });

  // اطلاعات پرداخت کارت‌به‌کارت (از تنظیمات پنل ادمین)
  const settings = await db.appSetting.findMany({
    where: { key: { in: ["pay_card", "pay_holder", "pay_note", "latest_code", "latest_name", "latest_url"] } },
  }).catch(() => []);
  const get = (k: string) => settings.find((s) => s.key === k)?.value ?? "";

  // نسخهٔ جدید منتشرشده (برای نوتیف درون‌برنامه‌ای اپ) — CI بعد از هر release این را ست می‌کند
  const latestCode = Number(get("latest_code")) || 0;
  const latest = latestCode > 0
    ? { code: latestCode, name: get("latest_name"), url: get("latest_url") }
    : null;

  // v2.3 — اثر وضعیت توزیع: اپ آن را ذخیره می‌کند و در پایش بعدیِ
  // /api/client/rev مقایسه می‌کند؛ تغییرِ آن یعنی سنک کامل بعدی.
  const rev = await syncRev().catch(() => "");

  return NextResponse.json(
    {
      ok: true,
      configs,
      plan,
      premiumUntil,
      rev,
      flags,
      serverTime: Date.now(),
      serverBuild: "2.4.0",
      latest,
      pay: {
        card: get("pay_card") || "6037-9977-XXXX-XXXX",
        holder: get("pay_holder") || "MIANBOOR",
        note: get("pay_note") || "شناسه دستگاه خود را در شرح پرداخت بنویسید",
      },
    },
    { headers: { "Cache-Control": "no-store" } },
  );
}
