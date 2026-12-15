import crypto from "crypto";
import { cookies } from "next/headers";

/**
 * همهٔ مقادیر محرمانه فقط از Environment Variables خوانده می‌شوند و
 * هیچ پیش‌فرضی در سورس یا مستندات منتشر نمی‌شود.
 * روی هاست (مثلاً Vercel) این متغیرها را مقداردهی کنید:
 *   ADMIN_PASSWORD  — رمز ورود وب
 *   ADMIN_SYNC_KEY  — کلید همگام‌سازی کلاینت‌ها (x-admin-key)
 *   CLIENT_TOKEN    — توکن کلاینت‌ها برای دریافت کانفیگ‌ها
 */
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD ?? "";
const ADMIN_SYNC_KEY = process.env.ADMIN_SYNC_KEY ?? "";

export function adminToken(): string {
  return crypto
    .createHmac("sha256", ADMIN_PASSWORD)
    .update("mianboor-admin-v1")
    .digest("hex");
}

export function checkPassword(password: string): boolean {
  if (ADMIN_PASSWORD.length === 0) return false;
  // مقایسهٔ زمان‌ثابت — جلوی نشت طول/پیشوند رمز از طریق زمان پاسخ را می‌گیرد
  const a = crypto.createHash("sha256").update(password).digest();
  const b = crypto.createHash("sha256").update(ADMIN_PASSWORD).digest();
  return crypto.timingSafeEqual(a, b);
}

export async function isAdmin(): Promise<boolean> {
  const store = await cookies();
  return store.get("mb_admin")?.value === adminToken();
}

/**
 * کلاینت‌ها (بدون کوکی) با هدر x-admin-key احراز می‌شوند.
 */
export function adminKeyValid(req: Request): boolean {
  const key = req.headers.get("x-admin-key") ?? "";
  if (key.length === 0) return false;
  const k = crypto.createHash("sha256").update(key).digest();
  for (const secret of [ADMIN_SYNC_KEY, ADMIN_PASSWORD]) {
    if (secret.length > 0 && crypto.timingSafeEqual(k, crypto.createHash("sha256").update(secret).digest())) {
      return true;
    }
  }
  return false;
}

export async function isAdminReq(req: Request): Promise<boolean> {
  return (await isAdmin()) || adminKeyValid(req);
}

export function clientToken(): string {
  return process.env.CLIENT_TOKEN ?? "";
}

/* وضعیت تنظیم‌بودن رازها — فقط boolean، هرگز مقدار (برای /api/health) */
export function ADMIN_SYNC_KEY_set(): boolean {
  return ADMIN_SYNC_KEY.length > 0;
}
export function ADMIN_PASSWORD_set(): boolean {
  return ADMIN_PASSWORD.length > 0;
}

/**
 * اثر انگشت امن رازها — ۸ حرف اول sha256؛ برای مقایسهٔ توکن اپ (لاگ CI) با
 * توکن سرور بدون افشای هیچ مقداری. مقدار برابر ⇒ اثر برابر؛ راز هرگز لاگ نمی‌شود.
 */
function sha8(v: string): string | null {
  return v.length > 0 ? crypto.createHash("sha256").update(v).digest("hex").slice(0, 8) : null;
}

export function CLIENT_TOKEN_sha8(): string | null {
  return sha8(clientToken());
}

export function ADMIN_SYNC_KEY_sha8(): string | null {
  return sha8(ADMIN_SYNC_KEY);
}

/* ── v2.30.1 — محدودیت تلاش ورود مدیر (ضد brute-force) ─────────────────────
 * ۵ رمز اشتباه ⇒ قفل ۱۰ دقیقه برای همان IP. حافظهٔ همین instance است؛
 * در سرورلس هم باز موج رمزهای سریع را می‌بندد و با cold start خشش می‌خورد
 * (مهاجم هیچ‌وقت بیش از یک موج سریع ندارد) — به‌علاوهٔ تأخیر خطا.
 */
type LoginAttempt = { count: number; lockedUntil: number };
const loginAttempts = new Map<string, LoginAttempt>();
const MAX_ATTEMPTS = 5;
const LOCK_MS = 10 * 60 * 1000;

export function clientIp(req: Request): string {
  const xf = req.headers.get("x-forwarded-for") ?? "";
  return xf.split(",")[0]?.trim() || "unknown";
}

/** ثانیه‌های باقی‌ماندهٔ قفل — صفر یعنی باز است. */
export function loginLockedSeconds(ip: string): number {
  const a = loginAttempts.get(ip);
  if (!a || a.lockedUntil === 0) return 0;
  const remain = a.lockedUntil - Date.now();
  if (remain <= 0) {
    loginAttempts.delete(ip);
    return 0;
  }
  return Math.ceil(remain / 1000);
}

/** یک تلاش ناموفق ثبت می‌کند؛ با رسیدن به سقف، قفل شروع می‌شود. */
export function registerLoginFail(ip: string): void {
  const a = loginAttempts.get(ip) ?? { count: 0, lockedUntil: 0 };
  a.count += 1;
  if (a.count >= MAX_ATTEMPTS) {
    a.lockedUntil = Date.now() + LOCK_MS;
    a.count = 0;
  }
  loginAttempts.set(ip, a);
  // پاکسازی گاه‌به‌گاه تا حافظه رشد نکند
  if (loginAttempts.size > 500) {
    const now = Date.now();
    for (const [k, v] of loginAttempts) {
      if (v.lockedUntil !== 0 && v.lockedUntil < now) loginAttempts.delete(k);
      if (loginAttempts.size <= 400) break;
    }
  }
}

/** ورود موفق — تمام شمارنده‌های آن IP پاک می‌شود. */
export function registerLoginSuccess(ip: string): void {
  loginAttempts.delete(ip);
}
