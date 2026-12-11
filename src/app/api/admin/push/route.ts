import { NextRequest, NextResponse } from "next/server";
import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import { isAdminReq } from "@/lib/admin-auth";
import crypto from "node:crypto";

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

const TOPIC_DEFAULT = "mianboor_all";
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const SEND_URL = "https://fcm.googleapis.com/v1/projects";

function b64url(input: string | Buffer): string {
  return Buffer.from(input).toString("base64url");
}

async function getAccessToken(clientEmail: string, privateKey: string): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(
    JSON.stringify({
      iss: clientEmail,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: TOKEN_URL,
      iat: now,
      exp: now + 3600,
    }),
  );
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(`${header}.${claims}`);
  const signature = signer.sign(privateKey.replace(/\\n/g, "\n")).toString("base64url");
  const jwt = `${header}.${claims}.${signature}`;

  const res = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
    signal: AbortSignal.timeout(10_000),
  });
  if (!res.ok) throw new Error(`token endpoint ${res.status}`);
  const j = (await res.json()) as { access_token?: string };
  if (!j.access_token) throw new Error("no access_token");
  return j.access_token;
}

async function readFcm(): Promise<{ projectId: string; clientEmail: string; privateKey: string }> {
  await ensureDb();
  const rows = await db.appSetting.findMany({
    where: { key: { in: ["fcm_project_id", "fcm_client_email", "fcm_private_key"] } },
  });
  const get = (k: string) => rows.find((r) => r.key === k)?.value?.trim() ?? "";
  return {
    projectId: get("fcm_project_id"),
    clientEmail: get("fcm_client_email"),
    privateKey: get("fcm_private_key"),
  };
}

export async function GET(req: Request) {
  if (!(await isAdminReq(req))) {
    return NextResponse.json({ ok: false, error: "دسترسی غیرمجاز" }, { status: 401 });
  }
  const fcm = await readFcm();
  const configured = Boolean(fcm.projectId && fcm.clientEmail && fcm.privateKey);
  return NextResponse.json({ ok: true, configured, projectId: configured ? fcm.projectId : "" });
}

export async function POST(req: NextRequest) {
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
  const topic = String(body.topic ?? TOPIC_DEFAULT).trim().slice(0, 80) || TOPIC_DEFAULT;
  if (!title || !text) {
    return NextResponse.json({ ok: false, error: "title و body لازم است" }, { status: 400 });
  }

  const fcm = await readFcm();
  if (!fcm.projectId || !fcm.clientEmail || !fcm.privateKey) {
    return NextResponse.json(
      { ok: false, error: "FCM تنظیم نشده — پایش دوره‌ای اپ همچنان فعال است" },
      { status: 400 },
    );
  }

  try {
    const token = await getAccessToken(fcm.clientEmail, fcm.privateKey);
    const res = await fetch(`${SEND_URL}/${encodeURIComponent(fcm.projectId)}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: {
          topic,
          notification: { title, body: text },
          android: { priority: "high" },
        },
      }),
      signal: AbortSignal.timeout(12_000),
    });
    const detail = await res.text();
    if (!res.ok) {
      return NextResponse.json(
        { ok: false, error: `FCM ${res.status}`, detail: detail.slice(0, 400) },
        { status: 502 },
      );
    }
    return NextResponse.json({ ok: true, topic });
  } catch (t) {
    return NextResponse.json(
      { ok: false, error: t instanceof Error ? t.message : "FCM send failed" },
      { status: 502 },
    );
  }
}
