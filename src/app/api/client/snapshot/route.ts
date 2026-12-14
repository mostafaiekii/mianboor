import { NextResponse } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { syncRev } from "@/lib/sync-rev";

/**
 * اسنپ‌شات عمومی کلاینت (v2.28) — ستون فقرات «ایران بدون VPN».
 *
 * چرا؟ دامنهٔ سرور (vercel.app) روی اینترنت ایران بدون VPN بارها فیلتر می‌شود و
 * کانال اصلی (مسیر مستقیم + پل fragment داخل اپ) همیشه کافی نیست. این اندپوینت
 * داده‌های «عمومی و رایگان» را در یک JSON کوچک جمع می‌کند تا:
 *   ۱) CI هر ۳ ساعت آن را در public/snapshot.json کامیت کند → jsDelivr (معمولاً
 *      بدون VPN روی اپراتورهای ایران باز است) همان فایل را سرو می‌کند؛
 *   ۲) هر APK هنگام بیلد یک نسخهٔ تازه از همین اندپوینت را داخل خودش باندل کند
 *      (آخرین پناه وقتی هیچ شبکه‌ای جواب نمی‌دهد).
 *
 * امنیت: این اندپوینت «بدون توکن» است — پس فقط دادهٔ عمومی برمی‌گرداند:
 *   - فقط کانفیگ‌های رایگانِ فعال (هرگز کانفیگ‌های premium — حتی در حالت free_all)
 *   - اعلان‌های عمومی (بدون مخاطب premium)
 *   - پروکسی‌های تلگرام فعال (مدیر عمومی می‌فرستد)
 *   - اعلام نسخهٔ جدید (latest_*)
 * وضعیت پرمیوم هر دستگاه، سفارش‌ها و کیف پول — هرگز از این مسیر بیرون نمی‌رود.
 */
export async function GET() {
  await ensureDb();

  const [configs, notices, proxies, settings] = await Promise.all([
    db.vpnConfig
      .findMany({
        where: { active: true, premium: false },
        select: { id: true, name: true, country: true, link: true, premium: true },
        orderBy: { createdAt: "desc" },
        take: 400,
      })
      .catch(() => []),
    db.notice
      .findMany({ where: { active: true }, orderBy: { createdAt: "desc" }, take: 30 })
      .catch(() => []),
    db.tgProxy
      .findMany({ where: { active: true }, orderBy: { updatedAt: "desc" }, take: 60 })
      .catch(() => []),
    db.appSetting
      .findMany({
        where: { key: { in: ["latest_name", "latest_code", "latest_url", "latest_notes"] } },
      })
      .catch(() => []),
  ]);

  const get = (k: string) => settings.find((s) => s.key === k)?.value ?? "";
  const latestCode = Number(get("latest_code")) || 0;
  const latestVersion = get("latest_name").trim();
  const update =
    latestCode > 0 && latestVersion
      ? {
          version: latestVersion,
          code: latestCode,
          apkUrl: get("latest_url").trim(),
          notes: get("latest_notes").slice(0, 1500),
        }
      : null;

  const rev = await syncRev().catch(() => "");

  return NextResponse.json(
    {
      ok: true,
      generatedAt: Date.now(),
      serverBuild: "2.5.0",
      rev,
      // نام‌ها را کوتاه می‌کنیم — بعضی ردیف‌های پنل نام‌های چند‌هزار‌کاراکتری دارند
      // و اسنپ‌شات باید برای باندل/کش گوشی سبک بماند (sync اصلی نام کامل می‌دهد)
      configs: configs.map((c) => ({
        id: c.id,
        name: c.name.slice(0, 80),
        country: c.country.slice(0, 24),
        link: c.link,
        premium: c.premium,
      })),
      notices: notices
        .filter((n) => n.audience !== "premium")
        .map((n) => {
          let channels: string[] = [];
          try {
            const parsed = JSON.parse(n.channels);
            if (Array.isArray(parsed)) {
              channels = parsed.map(String).filter((c) => ["inbox", "popup", "push"].includes(c));
            }
          } catch {
            channels = [];
          }
          if (channels.length === 0) channels = [n.kind === "popup" ? "popup" : "inbox"];
          return {
            id: n.id,
            title: n.title.slice(0, 120),
            body: n.body.slice(0, 700),
            kind: n.kind,
            ntype: n.ntype,
            audience: n.audience,
            channels,
            createdAt: n.createdAt.getTime(),
            read: false,
          };
        }),
      tgProxies: proxies.map((p) => ({
        title: p.title,
        server: p.server,
        port: p.port,
        kind: p.kind,
        secret: p.secret ?? "",
        country: p.country ?? "",
      })),
      update,
    },
    { headers: { "Cache-Control": "no-store" } },
  );
}
