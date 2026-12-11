import { NextResponse } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { isAdminReq } from "@/lib/admin-auth";

/**
 * تنظیمات پرداخت کارت‌به‌کارت — شماره کارت/نام صاحب حساب/توضیح که در اپ کاربران
 * هنگام خرید نمایش داده می‌شود. از سمت مدیریت ویرایش می‌شود.
 * + latestVersion/latestCode/latestUrl: اعلام نسخهٔ جدید برای نوتیف درون‌برنامه‌ای
 *   (CI بعد از هر release این‌ها را ست می‌کند).
 * + emergencyLinks: کانفیگ‌های اضطراری (هر خط یک لینک) — استخرِ بخش اضطراری اپ.
 *
 * PUT /api/admin/settings  { payCard, payHolder, payNote, latestVersion?, latestCode?, latestUrl?, emergencyLinks?,
 *                            fcmProjectId?, fcmClientEmail?, fcmPrivateKey? }
 * GET  /api/admin/settings → خواندن مقادیر فعلی
 *
 * fcm* (v2.17): اعتبارنامهٔ Firebase برای پوش نوتیفیکیشن — فقط نوشتنی هستند؛
 * GET هرگز کلید خصوصی را برنمی‌گرداند، فقط fcmConfigured می‌گوید.
 */
const KEYS = ["pay_card", "pay_holder", "pay_note"] as const;
const OTA_KEYS = ["latest_name", "latest_code", "latest_url", "latest_notes"] as const;
const FCM_KEYS = ["fcm_project_id", "fcm_client_email", "fcm_private_key"] as const;

export async function GET(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  await ensureDb();
  const rows = await db.appSetting.findMany({ where: { key: { in: [...KEYS, ...OTA_KEYS, "emergency_links", ...FCM_KEYS] } } });
  const get = (k: string) => rows.find((r) => r.key === k)?.value ?? "";
  const fcmConfigured = Boolean(get("fcm_project_id") && get("fcm_client_email") && get("fcm_private_key"));
  return NextResponse.json({
    ok: true,
    payCard: get("pay_card"),
    payHolder: get("pay_holder"),
    payNote: get("pay_note"),
    latestVersion: get("latest_name"),
    latestCode: Number(get("latest_code")) || 0,
    latestUrl: get("latest_url"),
    latestNotes: get("latest_notes"),
    emergencyLinks: get("emergency_links"),
    fcmConfigured,
  });
}

export async function PUT(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  let body: {
    payCard?: string; payHolder?: string; payNote?: string;
    latestVersion?: string; latestCode?: number; latestUrl?: string; latestNotes?: string;
    emergencyLinks?: string;
    fcmProjectId?: string; fcmClientEmail?: string; fcmPrivateKey?: string;
  };
  try {
    body = await req.json();
  } catch {
    return NextResponse.json({ ok: false, error: "بدنه نامعتبر" }, { status: 400 });
  }

  await ensureDb();

  const pairs: Array<[string, string]> = [
    ["pay_card", String(body.payCard ?? "").trim().slice(0, 40)],
    ["pay_holder", String(body.payHolder ?? "").trim().slice(0, 60)],
    ["pay_note", String(body.payNote ?? "").trim().slice(0, 200)],
  ];
  for (const [key, value] of pairs) {
    await db.appSetting.upsert({ where: { key }, create: { key, value }, update: { value } });
  }

  // کانفیگ‌های اضطراری — استخرِ بخش اضطراری اپ (فقط وقتی فیلد ارسال شده باشد)
  if (body.emergencyLinks !== undefined) {
    const emg = String(body.emergencyLinks ?? "")
      .split(/[\n\r]+/).map((s) => s.trim()).filter(Boolean)
      .filter((s) => /^(vless|vmess|trojan|ss):\/\//.test(s))
      .join("\n")
      .slice(0, 20_000);
    await db.appSetting.upsert({ where: { key: "emergency_links" }, create: { key: "emergency_links", value: emg }, update: { value: emg } });
  }

  // v2.17 — اعتبارنامهٔ FCM (فقط وقتی ارسال شده باشند تا بقیهٔ PUTها پاکشان نکند؛
  // مقدار خالی یعنی پاک‌کردن عمدی)
  if (body.fcmProjectId !== undefined || body.fcmClientEmail !== undefined || body.fcmPrivateKey !== undefined) {
    const fcmPairs: Array<[string, string]> = [
      ["fcm_project_id", String(body.fcmProjectId ?? "").trim().slice(0, 120)],
      ["fcm_client_email", String(body.fcmClientEmail ?? "").trim().slice(0, 200)],
      ["fcm_private_key", String(body.fcmPrivateKey ?? "").slice(0, 4000)],
    ];
    for (const [key, value] of fcmPairs) {
      await db.appSetting.upsert({ where: { key }, create: { key, value }, update: { value } });
    }
  }

  // اعلام نسخهٔ جدید (فقط وقتی فیلدها ارسال شده باشند — تا PUT پرداخت، نسخه را پاک نکند)
  if (body.latestVersion !== undefined || body.latestCode !== undefined || body.latestUrl !== undefined) {
    const ver = String(body.latestVersion ?? "").trim().slice(0, 20);
    const code = Math.max(0, Math.min(1_000_000, Number(body.latestCode) || 0));
    const url = String(body.latestUrl ?? "").trim().slice(0, 300);
    await db.appSetting.upsert({ where: { key: "latest_name" }, create: { key: "latest_name", value: ver }, update: { value: ver } });
    await db.appSetting.upsert({ where: { key: "latest_code" }, create: { key: "latest_code", value: String(code) }, update: { value: String(code) } });
    await db.appSetting.upsert({ where: { key: "latest_url" }, create: { key: "latest_url", value: url }, update: { value: url } });
  }

  // یادداشت‌های ریلیز (CI همراه با announce می‌فرستد) — فقط وقتی فیلد ارسال شده باشد
  if (body.latestNotes !== undefined) {
    const notes = String(body.latestNotes ?? "").trim().slice(0, 2000);
    await db.appSetting.upsert({ where: { key: "latest_notes" }, create: { key: "latest_notes", value: notes }, update: { value: notes } });
  }
  return NextResponse.json({ ok: true });
}
