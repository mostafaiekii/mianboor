import { db } from "@/lib/db";

/**
 * خودترمیمی اسکیمای دیتابیس (idempotent)
 *
 * جدول‌ها/ستون‌های جدید را با DDL خام می‌سازد تا استقرار روی Vercel بدون
 * هیچ مرحله‌ی دستی (prisma db push) کار کند. برای هر پروسه یک بار اجرا
 * می‌شود و نتیجه کش می‌شود.
 *
 * جهت سازگاری با محیط dev محلی (sqlite) و production (postgres)،
 * دیالکت بر اساس DATABASE_URL تشخیص داده می‌شود.
 */

const isSqlite = (process.env.DATABASE_URL ?? "").startsWith("file:");

const POSTGRES_DDL = [
  `CREATE TABLE IF NOT EXISTS "VpnConfig" (
     "id" TEXT NOT NULL,
     "name" TEXT NOT NULL,
     "link" TEXT NOT NULL,
     "country" TEXT NOT NULL DEFAULT 'نامشخص',
     "active" BOOLEAN NOT NULL DEFAULT true,
     "premium" BOOLEAN NOT NULL DEFAULT false,
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "VpnConfig_pkey" PRIMARY KEY ("id")
   )`,
  `CREATE TABLE IF NOT EXISTS "Device" (
     "id" TEXT NOT NULL,
     "premiumUntil" TIMESTAMP(3),
     "label" TEXT NOT NULL DEFAULT '',
     "appVersion" TEXT NOT NULL DEFAULT '',
     "refCode" TEXT NOT NULL DEFAULT '',
     "referredBy" TEXT NOT NULL DEFAULT '',
     "refGiftPending" INTEGER NOT NULL DEFAULT 0,
     "refCount" INTEGER NOT NULL DEFAULT 0,
     "lastSeenAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "Device_pkey" PRIMARY KEY ("id")
   )`,
  `CREATE TABLE IF NOT EXISTS "Order" (
     "id" TEXT NOT NULL,
     "deviceId" TEXT NOT NULL,
     "plan" TEXT NOT NULL,
     "price" INTEGER NOT NULL,
     "via" TEXT NOT NULL,
     "status" TEXT NOT NULL DEFAULT 'pending',
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "Order_pkey" PRIMARY KEY ("id")
   )`,
  `CREATE TABLE IF NOT EXISTS "AppSetting" (
     "key" TEXT NOT NULL,
     "value" TEXT NOT NULL,
     CONSTRAINT "AppSetting_pkey" PRIMARY KEY ("key")
   )`,
  `CREATE TABLE IF NOT EXISTS "Notice" (
     "id" TEXT NOT NULL,
     "title" TEXT NOT NULL,
     "body" TEXT NOT NULL,
     "kind" TEXT NOT NULL DEFAULT 'inbox',
     "ntype" TEXT NOT NULL DEFAULT 'info',
     "audience" TEXT NOT NULL DEFAULT 'all',
     "channels" TEXT NOT NULL DEFAULT '["inbox"]',
     "active" BOOLEAN NOT NULL DEFAULT true,
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "Notice_pkey" PRIMARY KEY ("id")
   )`,
  `CREATE TABLE IF NOT EXISTS "NoticeRead" (
     "noticeId" TEXT NOT NULL,
     "deviceId" TEXT NOT NULL,
     "readAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "NoticeRead_pkey" PRIMARY KEY ("noticeId","deviceId")
   )`,
  // ستون‌هایی که ممکن است در نسخه‌های قدیمی دیتابیس نباشند
  `ALTER TABLE "VpnConfig" ADD COLUMN IF NOT EXISTS "premium" BOOLEAN NOT NULL DEFAULT false`,
  `ALTER TABLE "VpnConfig" ADD COLUMN IF NOT EXISTS "country" TEXT NOT NULL DEFAULT 'نامشخص'`,
  // v2.3 — ستون به‌روزرسانی برای «rev توزیع» (تغییر هر ردیف → اثرِ عوض می‌شود)
  `ALTER TABLE "VpnConfig" ADD COLUMN IF NOT EXISTS "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP`,
  `ALTER TABLE "TgProxy" ADD COLUMN IF NOT EXISTS "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP`,
  // رفرال — دعوت دوستان و روزهای هدیه
  `ALTER TABLE "Device" ADD COLUMN IF NOT EXISTS "refCode" TEXT NOT NULL DEFAULT ''`,
  `ALTER TABLE "Device" ADD COLUMN IF NOT EXISTS "referredBy" TEXT NOT NULL DEFAULT ''`,
  `ALTER TABLE "Device" ADD COLUMN IF NOT EXISTS "refGiftPending" INTEGER NOT NULL DEFAULT 0`,
  `ALTER TABLE "Device" ADD COLUMN IF NOT EXISTS "refCount" INTEGER NOT NULL DEFAULT 0`,
  `CREATE INDEX IF NOT EXISTS "Device_refCode_idx" ON "Device" ("refCode")`,
  // اعلان‌ها — نوع، مخاطب و کانال‌های ارسال
  `ALTER TABLE "Notice" ADD COLUMN IF NOT EXISTS "ntype" TEXT NOT NULL DEFAULT 'info'`,
  `ALTER TABLE "Notice" ADD COLUMN IF NOT EXISTS "audience" TEXT NOT NULL DEFAULT 'all'`,
  `ALTER TABLE "Notice" ADD COLUMN IF NOT EXISTS "channels" TEXT NOT NULL DEFAULT '["inbox"]'`,
  `CREATE INDEX IF NOT EXISTS "Order_deviceId_idx" ON "Order" ("deviceId")`,
  // کیف پول + کدهای هدیه/تخفیف (نسخهٔ ۲)
  `CREATE TABLE IF NOT EXISTS "WalletTx" (
     "id" TEXT NOT NULL,
     "deviceId" TEXT NOT NULL,
     "kind" TEXT NOT NULL,
     "amount" INTEGER NOT NULL,
     "label" TEXT NOT NULL DEFAULT '',
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "WalletTx_pkey" PRIMARY KEY ("id")
   )`,
  `CREATE TABLE IF NOT EXISTS "GiftCode" (
     "code" TEXT NOT NULL,
     "amount" INTEGER NOT NULL,
     "usedBy" TEXT NOT NULL DEFAULT '',
     "usedAt" TIMESTAMP(3),
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "GiftCode_pkey" PRIMARY KEY ("code")
   )`,
  `CREATE TABLE IF NOT EXISTS "PromoCode" (
     "code" TEXT NOT NULL,
     "percent" INTEGER NOT NULL,
     "active" BOOLEAN NOT NULL DEFAULT true,
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "PromoCode_pkey" PRIMARY KEY ("code")
   )`,
  `CREATE INDEX IF NOT EXISTS "WalletTx_deviceId_idx" ON "WalletTx" ("deviceId")`,
  // پروکسی‌های تلگرام (نسخهٔ ۲)
  `CREATE TABLE IF NOT EXISTS "TgProxy" (
     "id" TEXT NOT NULL,
     "title" TEXT NOT NULL,
     "server" TEXT NOT NULL,
     "port" INTEGER NOT NULL,
     "kind" TEXT NOT NULL DEFAULT 'mtproto',
     "secret" TEXT,
     "country" TEXT,
     "active" BOOLEAN NOT NULL DEFAULT true,
     "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
     CONSTRAINT "TgProxy_pkey" PRIMARY KEY ("id")
   )`,
];

const SQLITE_DDL = [
  `CREATE TABLE IF NOT EXISTS "VpnConfig" (
     "id" TEXT NOT NULL PRIMARY KEY,
     "name" TEXT NOT NULL,
     "link" TEXT NOT NULL,
     "country" TEXT NOT NULL DEFAULT 'نامشخص',
     "active" BOOLEAN NOT NULL DEFAULT true,
     "premium" BOOLEAN NOT NULL DEFAULT false,
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
     "updatedAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "Device" (
     "id" TEXT NOT NULL PRIMARY KEY,
     "premiumUntil" DATETIME,
     "label" TEXT NOT NULL DEFAULT '',
     "appVersion" TEXT NOT NULL DEFAULT '',
     "refCode" TEXT NOT NULL DEFAULT '',
     "referredBy" TEXT NOT NULL DEFAULT '',
     "refGiftPending" INTEGER NOT NULL DEFAULT 0,
     "refCount" INTEGER NOT NULL DEFAULT 0,
     "lastSeenAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "Order" (
     "id" TEXT NOT NULL PRIMARY KEY,
     "deviceId" TEXT NOT NULL,
     "plan" TEXT NOT NULL,
     "price" INTEGER NOT NULL,
     "via" TEXT NOT NULL,
     "status" TEXT NOT NULL DEFAULT 'pending',
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "AppSetting" (
     "key" TEXT NOT NULL PRIMARY KEY,
     "value" TEXT NOT NULL
   )`,
  `CREATE TABLE IF NOT EXISTS "Notice" (
     "id" TEXT NOT NULL PRIMARY KEY,
     "title" TEXT NOT NULL,
     "body" TEXT NOT NULL,
     "kind" TEXT NOT NULL DEFAULT 'inbox',
     "ntype" TEXT NOT NULL DEFAULT 'info',
     "audience" TEXT NOT NULL DEFAULT 'all',
     "channels" TEXT NOT NULL DEFAULT '["inbox"]',
     "active" BOOLEAN NOT NULL DEFAULT true,
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "NoticeRead" (
     "noticeId" TEXT NOT NULL,
     "deviceId" TEXT NOT NULL,
     "readAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
     PRIMARY KEY ("noticeId","deviceId")
   )`,
  `CREATE TABLE IF NOT EXISTS "WalletTx" (
     "id" TEXT NOT NULL PRIMARY KEY,
     "deviceId" TEXT NOT NULL,
     "kind" TEXT NOT NULL,
     "amount" INTEGER NOT NULL,
     "label" TEXT NOT NULL DEFAULT '',
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "GiftCode" (
     "code" TEXT NOT NULL PRIMARY KEY,
     "amount" INTEGER NOT NULL,
     "usedBy" TEXT NOT NULL DEFAULT '',
     "usedAt" DATETIME,
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "PromoCode" (
     "code" TEXT NOT NULL PRIMARY KEY,
     "percent" INTEGER NOT NULL,
     "active" BOOLEAN NOT NULL DEFAULT true,
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
  `CREATE TABLE IF NOT EXISTS "TgProxy" (
     "id" TEXT NOT NULL PRIMARY KEY,
     "title" TEXT NOT NULL,
     "server" TEXT NOT NULL,
     "port" INTEGER NOT NULL,
     "kind" TEXT NOT NULL DEFAULT 'mtproto',
     "secret" TEXT,
     "country" TEXT,
     "active" BOOLEAN NOT NULL DEFAULT true,
     "createdAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
     "updatedAt" DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
   )`,
];

let ready: Promise<void> | null = null;
/** نتیجهٔ پروب سبک — بعد از اولین موفقیت دیگر هرگز DDL اجرا نمی‌شود. */
let probeOk = false;

/**
 * یک بار در طول عمر پروسه اجرا می‌شود؛ خطای «جدول وجود دارد» نادیده گرفته می‌شود.
 *
 * v2.4 — مسیر سریع: اول یک پروب سبک (۱ کوئری) می‌زنیم؛ اگر جدول‌ها و ستون‌های
 * جدید از قبل موجود باشند، کل زنجیرهٔ DDL رد می‌شود. چرا؟ در هر cold-start
 * سرور، اجرای ~۲۵ دستور DDL پشت‌سرهم روی دیتابیس راه‌دور، ~۷ ثانیه به اولین
 * درخواست اضافه می‌کرد و اپ‌های موبایل با تایم‌اوت ۸/۱۲ ثانیه‌ای، پنل مدیر را
 * «تایم‌اوت» می‌دیدند. با پروب، شروع سرد زیر ~۳ ثانیه می‌آید.
 */
export function ensureDb(): Promise<void> {
  if (probeOk) return Promise.resolve();
  if (!ready) {
    ready = (async () => {
      // پروب: جدیدترین جدول/ستون زنجیرهٔ DDL (TgProxy.updatedAt) — اگر این
      // جواب داد، یعنی همهٔ DDL قبلاً یک‌بار کامل اجرا شده و اسکیمای کامل است.
      try {
        await db.$queryRawUnsafe(`SELECT "updatedAt" FROM "TgProxy" LIMIT 1`);
        probeOk = true;
        return;
      } catch {
        // جدول/ستون نیست → زنجیرهٔ کامل DDL اجرا می‌شود
      }
      const ddl = isSqlite ? SQLITE_DDL : POSTGRES_DDL;
      for (const stmt of ddl) {
        try {
          await db.$executeRawUnsafe(stmt);
        } catch (e) {
          const msg = String(e);
          // فقط خطاهای «از قبل موجود» بی‌خطرند؛ بقیه را لاگ می‌کنیم ولی مسیر را نمی‌بندیم
          if (!/already exists|duplicate/i.test(msg)) {
            console.error("[ensure-db]", msg.slice(0, 300));
          }
        }
      }
      // بعد از اجرای کامل، پروب دوباره — اگر این‌بار جواب داد، مسیرهای بعدی سبک‌اند
      try {
        await db.$queryRawUnsafe(`SELECT "updatedAt" FROM "TgProxy" LIMIT 1`);
        probeOk = true;
      } catch {
        // دیتابیس هنوز ناقص است — دفعهٔ بعد دوباره تلاش می‌شود
        ready = null;
      }
    })();
  }
  return ready;
}
