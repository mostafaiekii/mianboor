import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import crypto from "node:crypto";

/**
 * v2.3 — فرستندهٔ FCM مشترک (HTTP v1) — دو نوع پیام:
 *
 *  - notification: نوتیف سیستم روی همهٔ دستگاه‌های topic (همان مسیر قبلی پنل)
 *  - data: پیام بی‌صدا بدون نوتیف — onMessageReceived اپ آن را می‌گیرد و
 *    بلافاصله سنک کامل را اجرا می‌کند. برای «انتشار کانفیگ → رسیدن فوری
 *    به همهٔ اپ‌های آنلاین» است؛ اگر FCM تنظیم نباشد بی‌صدا رد می‌شود و
 *    پایش rev هر ۳۰ ثانیه (اپ باز) + کارگر ۱۵ دقیقه‌ای (پس‌زمینه) همان کار
 *    را با چند ده ثانیه تأخیر انجام می‌دهند.
 *
 * اعتبارنامهٔ Firebase از تنظیمات پنل می‌آید (AppSetting):
 *   fcm_project_id / fcm_client_email / fcm_private_key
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

/** FCM تنظیم شده؟ (برای وضعیت پنل — بدون افشای کلید) */
export async function fcmConfigured(): Promise<{ configured: boolean; projectId: string }> {
  const f = await readFcm();
  const configured = Boolean(f.projectId && f.clientEmail && f.privateKey);
  return { configured, projectId: configured ? f.projectId : "" };
}

/**
 * ارسال پیام به topic — notification یا data (بی‌صدا).
 * خطاها هرگز به بیرون درز نمی‌کنند؛ caller فقط نتیجهٔ true/false می‌گیرد.
 */
export async function fcmSend(opts: {
  topic?: string;
  notification?: { title: string; body: string };
  data?: Record<string, string>;
}): Promise<boolean> {
  try {
    const f = await readFcm();
    if (!f.projectId || !f.clientEmail || !f.privateKey) return false;
    const token = await getAccessToken(f.clientEmail, f.privateKey);
    const message: Record<string, unknown> = {
      topic: opts.topic?.trim().slice(0, 80) || TOPIC_DEFAULT,
      android: { priority: "high" },
    };
    if (opts.notification) message.notification = opts.notification;
    if (opts.data) message.data = opts.data;
    const res = await fetch(`${SEND_URL}/${encodeURIComponent(f.projectId)}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message }),
      signal: AbortSignal.timeout(12_000),
    });
    return res.ok;
  } catch {
    return false;
  }
}

/**
 * پوش بی‌صدای «سنک کن» بعد از هر انتشار مدیریتی — با `after()` پاسخِ
 * درخواست را بلاک نمی‌کند و حتی اگر FCM نباشد خطایی به پنل نمی‌رسد.
 */
export function fcmKickSync(rev?: string): void {
  const payload: Record<string, string> = { type: "sync" };
  if (rev) payload.rev = rev;
  void fcmSend({ data: payload }).catch(() => {});
}
