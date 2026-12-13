import { NextResponse } from "next/server";
import { isAdminReq } from "@/lib/admin-auth";
import { fcmConfigured, fcmSend } from "@/lib/fcm";

export const dynamic = "force-dynamic";

/**
 * v2.17 — ارسال پوش نوتیفیکیشن واقعی با FCM (HTTP v1).
 *
 * اعتبارنامهٔ Firebase از تنظیمات پنل می‌آید (AppSetting):
 *   fcm_project_id   — Project ID
 *   fcm_client_email — service account client_email
 *   fcm_private_key  — service account private_key (PEM با \n)
 *
 * پیام به topic «mianboor_all» فرستاده می‌شود؛ همهٔ اپ‌های نصب‌شده خودشان را
 * subscribe می‌کنند — نیاز به دیتابیس توکن نیست و روی همهٔ دستگاه‌ها می‌رسد.
 *
 * GET  /api/admin/push  → وضعیت تنظیم (بدون افشای کلید)
 * POST /api/admin/push  { title, body, topic? }
 *
 * اگر FCM تنظیم نشده باشد POST با ok:false جواب می‌دهد — پایش دوره‌ای سمت اپ
 * (WorkManager هر ۱۵ دقیقه) همچنان اعلان‌ها را می‌رساند؛ این مسیر فقط «فوری‌بودن» می‌دهد.
 */

export async function GET(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  const fcm = await fcmConfigured();
  return NextResponse.json({ ok: true, configured: fcm.configured, projectId: fcm.projectId });
}

export async function POST(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }

  let body: { title?: string; body?: string; topic?: string };
  try {
    body = await req.json();
  } catch {
    return NextResponse.json({ ok: false, error: "بدنه نامعتبر" }, { status: 400 });
  }
  const title = String(body.title ?? "").trim().slice(0, 120);
  const text = String(body.body ?? "").trim().slice(0, 600);
  const topic = String(body.topic ?? "").trim().slice(0, 80);
  if (!title || !text) {
    return NextResponse.json({ ok: false, error: "title و body لازم است" }, { status: 400 });
  }

  const sent = await fcmSend({ topic: topic || undefined, notification: { title, body: text } });
  if (!sent) {
    return NextResponse.json(
      { ok: false, error: "FCM تنظیم نشده یا ارسال شکست — پایش دوره‌ای اپ همچنان فعال است" },
      { status: 502 },
    );
  }
  return NextResponse.json({ ok: true, topic: topic || "mianboor_all" });
}
