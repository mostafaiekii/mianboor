import { NextResponse } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { clientToken, ADMIN_SYNC_KEY_set, ADMIN_PASSWORD_set, CLIENT_TOKEN_sha8, ADMIN_SYNC_KEY_sha8 } from "@/lib/admin-auth";

/**
 * نقطهٔ تشخیص سلامت + وضعیت زنجیرهٔ آنلاین — بدون افشای هیچ رازی:
 *   https://mianboor.vercel.app/api/health
 *
 * ستون‌های «زنجیرهٔ آنلاین» مدیر↔کاربر:
 *  - clientTokenSet  → اگر false باشد هیچ اپی نمی‌تواند کانفیگ بگیرد (401 برای همه)
 *  - adminKeySet     → اگر false باشد انتشار کانفیگ/پروکسی از اپ ممکن نیست
 *  - configs.active  → همان چیزی که کاربران واقعاً می‌بینند
 *  - devices.seen24h → اگر > 0 باشد یعنی اپ‌ها همین الان دارند همگام می‌شوند
 *  - lastSeenIso     → آخرین همگام‌سازی موفق هر دستگاه
 *
 * اگر build قدیمی بود یعنی Vercel هنوز آپدیت نکرده.
 */
const BUILD = "2.4.0";

export async function GET() {
  const out: Record<string, unknown> = {
    ok: true,
    build: BUILD,
    time: new Date().toISOString(),
  };

  // وضعیت متغیرهای محیطی — فقط ست/نبودِ ست، هرگز مقدار
  out.chain = {
    clientTokenSet: clientToken().length > 0,
    adminKeySet: ADMIN_SYNC_KEY_set(),
    adminPasswordSet: ADMIN_PASSWORD_set(),
  };

  // اثر انگشت توکن‌ها (۸ حرف اول sha256) — برای مقایسه با لاگ CI بدون افشای راز:
  // اگر client_token_sha8 در لاگ بیلد اپ با این مقدار برابر نبود، همان نسخه‌های
  // اپ ۴۰۱ می‌گیرند و کانفیگ‌ها را نمی‌بینند (ریشهٔ «انگار افلاینه»)
  out.fingerprint = {
    clientTokenSha8: CLIENT_TOKEN_sha8(),
    adminKeySha8: ADMIN_SYNC_KEY_sha8(),
  };

  try {
    await ensureDb();
    const [configsTotal, configsActive, configsPremium, tgTotal, tgActive] = await Promise.all([
      db.vpnConfig.count(),
      db.vpnConfig.count({ where: { active: true } }),
      db.vpnConfig.count({ where: { active: true, premium: true } }),
      db.tgProxy.count().catch(() => 0),
      db.tgProxy.count({ where: { active: true } }).catch(() => 0),
    ]);
    out.db = "connected";
    out.configs = {
      total: configsTotal,
      active: configsActive,
      free: Math.max(0, configsActive - configsPremium),
      premium: configsPremium,
    };
    out.tgProxies = { total: tgTotal, active: tgActive };

    // زنده‌بودن همگام‌سازی کاربران — آخرین بازدید دستگاه‌ها
    const since = new Date(Date.now() - 24 * 60 * 60 * 1000);
    const [seen24h, lastDevice] = await Promise.all([
      db.device.count({ where: { lastSeenAt: { gte: since } } }).catch(() => -1),
      db.device
        .findMany({ orderBy: { lastSeenAt: "desc" }, take: 1, select: { lastSeenAt: true } })
        .then((r) => r[0]?.lastSeenAt ?? null)
        .catch(() => null),
    ]);
    out.devices = {
      total: await db.device.count().catch(() => -1),
      seen24h,
      lastSeenIso: lastDevice ? lastDevice.toISOString() : null,
    };
  } catch (e) {
    out.db = "error";
    out.dbError = String(e).slice(0, 200);
  }

  return NextResponse.json(out, { headers: { "Cache-Control": "no-store" } });
}
