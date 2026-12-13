import { NextResponse, after } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { isAdminReq } from "@/lib/admin-auth";
import { fcmKickSync } from "@/lib/fcm";
import { syncRev } from "@/lib/sync-rev";
/** لیست همه کانفیگ‌ها — فقط مدیر (کوکی وب یا هدر x-admin-key اپ) */
export async function GET(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  await ensureDb();
  const configs = await db.vpnConfig.findMany({
    orderBy: { createdAt: "desc" },
  });
  return NextResponse.json({ ok: true, configs });
}

/** افزودن کانفیگ‌ها — هر خط یک لینک کانفیگ؛ premium یعنی فقط کاربران پرمیوم می‌گیرند
 *
 * country: اختیاری و عینی (verbatim) — مثلاً "gift" برای کانفیگ‌های هدیه با لوکیشن نامعلوم؛
 * اگر برای هر خط آرایهٔ countries فرستاده شود، کشور همان خط دقیقاً همان ذخیره می‌شود
 * و هرگز با تشخیص خودکار بازنویسی نمی‌شود.
 */
export async function POST(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  await ensureDb();
  try {
    const { name, country, countries, links, premium } = await req.json();
    const lines = String(links ?? "")
      .split("\n")
      .map((l: string) => l.trim())
      .filter((l: string) => l.length > 0);

    if (lines.length === 0) {
      return NextResponse.json(
        { ok: false, error: "حداقل یک کانفیگ وارد کنید" },
        { status: 400 }
      );
    }

    /* فقط پروتکل‌هایی که اپ اندروید واقعاً نمایش می‌دهد و وصل می‌شود.
     * چیزهایی مثل hysteria2/tuic/ssr قبلاً در سرور ذخیره می‌شدند ولی در اپ
     * هیچ‌وقت نمایش داده نمی‌شدند — یعنی «منتشر شده» ولی «دیده نشده».
     * از حالا هر چیزی که اینجا پذیرفته شود، همان لحظه در اپ همهٔ کاربران هم
     * همان دسته دیده می‌شود؛ بقیه با پیام روشن رد می‌شوند. */
    const SUPPORTED = /^(vmess|vless|trojan|ss|wg|wg2|tor|psiphon|anytls|aether|wgae|gool|lan):\/\//i;
    const valid = lines.filter((l: string) => SUPPORTED.test(l));
    if (valid.length === 0) {
      return NextResponse.json(
        {
          ok: false,
          error:
            "هیچ لینک معتبری نبود — پروتکل‌های قابل انتشار: vmess، vless، trojan، ss، wg، wg2، tor، psiphon، anytls، aether، wgae، gool، lan (hysteria/tuic/ssr در اپ پشتیبانی نمی‌شوند)",
        },
        { status: 400 }
      );
    }

    // کشور هر کانفیگ: مقدار عینی همان خط (در صورت وجود) → مقدار عینی کل → «نامشخص»
    const perLine: unknown[] = Array.isArray(countries) ? countries : [];
    const shared = typeof country === "string" ? country.trim() : "";
    const countryOf = (i: number) => {
      const own = typeof perLine[i] === "string" ? (perLine[i] as string).trim() : "";
      return own || shared || "نامشخص";
    };

    const created = await db.vpnConfig.createMany({
      data: valid.map((link: string, i: number) => ({
        name: valid.length > 1 ? `${name || "سرور"} ${i + 1}` : name || "سرور",
        country: countryOf(i),
        link,
        premium: premium === true,
      })),
    });

    // v2.3 — انتشار → رسیدن فوری: پوش بی‌صدای «سنک کن» به همهٔ اپ‌های آنلاین
    // (بعد از پاسخ؛ اگر FCM تنظیم نباشد بی‌صدا رد می‌شود و پایش rev پوشش می‌دهد)
    after(async () => {
      fcmKickSync(await syncRev().catch(() => ""));
    });

    return NextResponse.json({ ok: true, added: created.count });
  } catch {
    return NextResponse.json({ ok: false, error: "خطای سرور" }, { status: 500 });
  }
}
