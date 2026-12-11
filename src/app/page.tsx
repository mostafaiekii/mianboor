import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import type { ElementType } from "react";
import {
  Activity,
  Bell,
  ChevronDown,
  DatabaseBackup,
  Download,
  Fingerprint,
  Gauge,
  Gift,
  Globe,
  LayoutDashboard,
  MoonStar,
  PowerCircle,
  RefreshCw,
  RotateCw,
  Send,
  Shield,
  ShieldCheck,
  Split,
  Sun,
  Timer,
  Zap,
} from "lucide-react";
import { TunnelCanvas } from "@/components/site/tunnel-canvas";
import { Reveal } from "@/components/site/reveal";

/* نسخه از دیتابیس خودمان می‌آید (CI بعد از هر release ست می‌کند) — پس رندر باید
   در هر درخواست تازه باشد تا بازدیدکننده همیشه «آخرین نسخهٔ واقعی» را ببیند. */
export const dynamic = "force-dynamic";

const GITHUB_REPO = "mostafaiekii/mianboor";

async function getLatest(): Promise<{ version: string; code: number; apkUrl: string; dbNotes: string }> {
  try {
    await ensureDb();
    const settings = await db.appSetting.findMany({
      where: { key: { in: ["latest_code", "latest_name", "latest_notes"] } },
    });
    const get = (k: string) => settings.find((s) => s.key === k)?.value ?? "";
    const code = Number(get("latest_code")) || 0;
    const name = get("latest_name").trim();
    if (code > 0 && name) {
      return {
        version: name,
        code,
        apkUrl: `/api/client/update/download?v=${encodeURIComponent(name)}`,
        dbNotes: get("latest_notes").trim(),
      };
    }
  } catch {
    /* دیتابیس نبود — فال‌بک پایین */
  }

  // فال‌بک گیت‌هاب از سمت سرور — همان منطق check route؛ عدد جعلی هرگز
  try {
    const res = await fetch(`https://api.github.com/repos/${GITHUB_REPO}/releases/latest`, {
      headers: { Accept: "application/vnd.github+json" },
      cache: "no-store",
      signal: AbortSignal.timeout(8000),
    });
    if (res.ok) {
      const j = (await res.json()) as {
        tag_name?: string;
        assets?: Array<{ name?: string }>;
      };
      const tag = (j.tag_name ?? "").trim();
      const hasApk = (j.assets ?? []).some((a) => (a.name ?? "").endsWith(".apk"));
      if (/^v?\d/.test(tag) && hasApk) {
        const ver = tag.replace(/^v/, "");
        return {
          version: ver,
          code: 0,
          apkUrl: `/api/client/update/download?v=${encodeURIComponent(ver)}`,
          dbNotes: "",
        };
      }
    }
  } catch {
    /* گیت‌هاب هم در دسترس نبود */
  }

  return { version: "", code: 0, apkUrl: "/get", dbNotes: "" };
}

function parseNotes(body: string): string[] {
  return body
    .split("\n")
    .map((l) => l.trim())
    .filter((l) => /^[-*•]/.test(l))
    .map((l) => l.replace(/^[-*•]\s*/, ""))
    .filter(Boolean)
    .slice(0, 8);
}

/** یادداشت‌های ریلیز واقعی — اول از دیتابیس خودمان (CI با announce می‌فرستد)،
 *  وگرنه گیت‌هاب؛ اگر هیچ‌کدام در دسترس نبود، بخش مخفی می‌شود. */
async function getReleaseNotes(dbNotes: string): Promise<string[]> {
  if (dbNotes) return parseNotes(dbNotes);
  try {
    const res = await fetch(`https://api.github.com/repos/${GITHUB_REPO}/releases/latest`, {
      headers: { Accept: "application/vnd.github+json" },
      cache: "no-store",
      signal: AbortSignal.timeout(6000),
    });
    if (!res.ok) return [];
    const j = (await res.json()) as { body?: string };
    return parseNotes(j.body ?? "");
  } catch {
    return [];
  }
}

/* حجم واقعی APK — با HEAD از گیت‌هاب (از سمت سرور) و کش ۱۰دقیقه‌ای؛
   اگر در دسترس نبود، خط حجم اصلاً نشان داده نمی‌شود — عدد جعلی ممنوع. */
let sizeCache: { v: string; mb: number; at: number } | null = null;
async function getApkSizeMb(version: string): Promise<number | null> {
  if (!version) return null;
  if (sizeCache && sizeCache.v === version && Date.now() - sizeCache.at < 600_000) {
    return sizeCache.mb;
  }
  try {
    const res = await fetch(
      `https://github.com/${GITHUB_REPO}/releases/download/v${version}/Mianboor-v${version}.apk`,
      { method: "HEAD", redirect: "follow", cache: "no-store", signal: AbortSignal.timeout(7000) },
    );
    const len = Number(res.headers.get("content-length") ?? "-1");
    if (res.ok && Number.isFinite(len) && len > 0) {
      const mb = Math.round(len / 1048576);
      sizeCache = { v: version, mb, at: Date.now() };
      return mb;
    }
  } catch {
    /* بدون حجم هم اوکی است */
  }
  return null;
}

const FEATURES: Array<{ icon: ElementType; title: string; desc: string }> = [
  { icon: PowerCircle, title: "اتصال یک‌لمسی", desc: "دکمهٔ پاور را بزن و وصل شو — هیچ کلیدی لازم نیست؛ آدرس سرور و توکن از داخل خود اپ تنظیم شده." },
  { icon: Gauge, title: "سریع‌ترین سرور، خودکار", desc: "TCP-ping واقعی روی همهٔ سرورها و انتخاب بهترین؛ پینگ زندهٔ هر سرور با پرچم کشورش کنار لیست." },
  { icon: Activity, title: "نمودار سرعت زنده", desc: "منحنی واقعی دانلود/آپلود در حین اتصال — از آمار خود VpnService، نه عدد تزئینی." },
  { icon: Zap, title: "پروفایل‌های سریع", desc: "حالت استریم، گیم و دانلود — هر کدام با تنظیمات بهینه‌شده برای همان کار." },
  { icon: Send, title: "پروکسی تلگرام داخل اپ", desc: "MTProto/SOCKS با پینگ زنده و مرتب‌سازی؛ داخل خود اپ وصل می‌شود و هرگز به تلگرام کاربر اضافه نمی‌شود." },
  { icon: Globe, title: "TgTunnel — وبگردی", desc: "بازکردن سایت‌ها از پُل رمزی تلگرام، بدون VPS و بدون مرورگر اضافه." },
  { icon: Bell, title: "پوش نوتیفیکیشن واقعی", desc: "خبر آپدیت جدید و وضعیت سرورها حتی وقتی اپ بسته است (FCM + پایش دوره‌ای)." },
  { icon: RefreshCw, title: "آپدیت خودکار درون‌اپی", desc: "بررسی، دانلود و نصب نسخهٔ جدید همه از دامنهٔ خودمان — بدون گیت‌هاب و بدون فیلتر." },
  { icon: Split, title: "Split Tunneling", desc: "انتخاب اپ‌هایی که از تونل می‌گذرند یا از آن کنار می‌مانند (Include/Exclude)." },
  { icon: Shield, title: "Kill Switch", desc: "اگر تونل هر لحظه قطع شود، ترافیک کامل بسته می‌شود و IP واقعی لو نمی‌رود." },
  { icon: ShieldCheck, title: "بررسی «IP من»", desc: "نمایش IP و کشور فعلی + تست نشت DNS — تا مطمئن شوی VPN واقعاً کار می‌کند." },
  { icon: Timer, title: "تایمر اتصال", desc: "قطع خودکار بعد از X دقیقه یا اتصال خودکار در ساعت معین." },
  { icon: DatabaseBackup, title: "پشتیبان‌گیری و بازیابی", desc: "خروجی گرفتن تنظیمات در یک فایل و بازگرداندن آن بعد از نصب دوباره." },
  { icon: LayoutDashboard, title: "ویجت و Quick Settings", desc: "دکمهٔ وصل/قطع روی صفحهٔ اصلی گوشی و داخل پنل کشویی اندروید." },
  { icon: RotateCw, title: "اتصال خودکار", desc: "بعد از بوت گوشی و در صورت قطعی، خودش دوباره وصل می‌شود." },
  { icon: Fingerprint, title: "قفل بیومتریک", desc: "بازکردن اپ با اثر انگشت یا چهره." },
  { icon: Gift, title: "معرفی دوستان و کیف پول", desc: "لینک دعوت اختصاصی، اعتبار هدیه و پیگیری پلن‌ها." },
];

const PROTOCOLS = ["VLESS (با Reality)", "VMess", "Trojan", "Shadowsocks"];
const TRANSPORTS = ["tcp", "ws", "grpc", "h2", "httpupgrade", "xhttp"];

const CARD = "rounded-3xl border border-white/10 bg-black/55 backdrop-blur-md";
const STATION = "relative z-10 flex min-h-[90vh] items-center justify-center px-4 py-20";

export default async function Page() {
  const { version, code, apkUrl, dbNotes } = await getLatest();
  const notes = await getReleaseNotes(dbNotes);
  const sizeMb = await getApkSizeMb(version);

  return (
    <div
      dir="rtl"
      className="relative flex min-h-screen flex-col bg-zinc-950 text-zinc-100 [font-family:var(--font-vazir),system-ui,sans-serif]"
    >
      {/* فال‌بک اگر WebGL نبود: هالهٔ نورِ گرم پایین صفحه */}
      <div
        aria-hidden="true"
        className="fixed inset-0 bg-[radial-gradient(120%_90%_at_50%_115%,#3d2b12_0%,#18120b_38%,#09090b_72%)]"
      />

      {/* تونل سه‌بعدی — نماد میانبر */}
      <TunnelCanvas />

      {/* نشانگر سفر: از تاریکی (ماه) به نور (خورشید) */}
      <div
        aria-hidden="true"
        className="pointer-events-none fixed left-3 top-1/2 z-20 hidden -translate-y-1/2 flex-col items-center gap-3 sm:flex"
      >
        <MoonStar className="h-4 w-4 text-zinc-500" />
        <div className="relative h-36 w-px overflow-hidden bg-white/10">
          <div
            className="absolute inset-x-0 top-0 bg-gradient-to-b from-amber-500 to-amber-300"
            style={{ height: "calc(var(--tunnel-progress, 0) * 100%)" }}
          />
        </div>
        <Sun
          className="h-4 w-4 text-amber-400"
          style={{ opacity: "calc(0.25 + var(--tunnel-progress, 0) * 0.75)" }}
        />
      </div>

      {/* ── هدر شیشه‌ای ثابت ── */}
      <header className="fixed inset-x-0 top-0 z-30 border-b border-white/5 bg-zinc-950/55 backdrop-blur-md">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-4 py-3 sm:px-6">
          <a href="#top" className="flex items-center gap-2.5">
            <img src="/logo-512.png" alt="لوگوی میانبر" className="h-8 w-8 rounded-lg" />
            <span className="text-base font-extrabold">میانبر</span>
          </a>
          <div className="flex items-center gap-3">
            {version ? (
              <span className="hidden rounded-full border border-amber-500/30 bg-amber-500/10 px-3 py-1 text-xs font-bold text-amber-300 sm:inline">
                آخرین نسخه: {version}
              </span>
            ) : null}
            <a
              href="#download"
              className="inline-flex h-9 items-center gap-1.5 rounded-xl bg-amber-400 px-4 text-xs font-black text-zinc-950 transition hover:bg-amber-300"
            >
              <Download className="h-4 w-4" aria-hidden="true" />
              دریافت
            </a>
          </div>
        </div>
      </header>

      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{
          __html: JSON.stringify({
            "@context": "https://schema.org",
            "@type": "SoftwareApplication",
            name: "میانبر",
            operatingSystem: "Android",
            applicationCategory: "SecurityApplication",
            ...(version ? { softwareVersion: version } : {}),
            offers: { "@type": "Offer", price: "0", priceCurrency: "USD" },
            downloadUrl: `https://mianboor.vercel.app${apkUrl}`,
          }),
        }}
      />

      <main id="top" className="relative z-10 flex-1">
        {/* ── ایستگاه ۱: تاریکیِ آغاز — هیرو ── */}
        <section className="relative flex min-h-screen flex-col items-center justify-center px-4 pb-24 pt-28 text-center">
          <Reveal>
            <p className="mb-4 text-xs font-bold tracking-[0.3em] text-amber-300/80">
              میان‌بُرِ تو از تاریکی به نور
            </p>
            <h1 className="bg-gradient-to-b from-amber-100 via-amber-300 to-amber-500 bg-clip-text text-6xl font-black text-transparent drop-shadow-[0_0_40px_rgba(251,191,36,0.25)] sm:text-8xl">
              میانبر
            </h1>
          </Reveal>
          <Reveal delay={150}>
            <p className="mx-auto mt-6 max-w-xl text-sm leading-8 text-zinc-300 sm:text-base sm:leading-9">
              هرچه بیشتر دنبال معنا باشی، سریع‌تر و بهتر از تاریکی به نور می‌رسی.
            </p>
          </Reveal>
          <Reveal delay={300}>
            <p className="mt-4 text-xs leading-6 text-zinc-500">
              VPN اندروید با هستهٔ Xray — متن‌باز، ساخت همین ریپو
              {version ? ` · نسخهٔ ${version}` : ""}
            </p>
          </Reveal>
          <div className="mt-14 flex flex-col items-center gap-2 text-zinc-500" aria-hidden="true">
            <span className="text-xs">اسکرول کن — از دل تونل به سمت نور</span>
            <ChevronDown className="h-5 w-5 animate-bounce text-amber-400/80" />
          </div>
        </section>

        {/* ── ایستگاه ۲: چرا میانبر؟ — نماد تونل ── */}
        <section id="story" className={STATION} aria-labelledby="story-title">
          <Reveal className="w-full max-w-2xl">
            <div className={`${CARD} p-6 sm:p-8`}>
              <h2 id="story-title" className="mb-4 text-xl font-extrabold text-amber-300">
                چرا «میانبر»؟
              </h2>
              <p className="text-sm leading-8 text-zinc-300 sm:text-base sm:leading-9">
                این صفحه یک تونل است. کاربر ایرانی هر روز در تاریکیِ فیلترینگ حرکت می‌کند؛
                «میانبر» همان میان‌بُرِ امن است که از دل همین تاریکی، مستقیم به نورِ اینترنت
                آزاد می‌رسد.
              </p>
              <p className="mt-3 text-sm leading-8 text-zinc-400 sm:text-base sm:leading-9">
                هرچه پایین‌تر اسکرول کنی — یعنی هرچه بیشتر دنبال معنا باشی — هالهٔ نور در
                انتهای تونل روشن‌تر می‌شود. در پایان سفر، میانبر آنجاست.
              </p>
            </div>
          </Reveal>
        </section>

        {/* ── ایستگاه ۳: آخرین نسخه — همه‌چیز از دیتابیس واقعی ── */}
        <section id="version" className={STATION} aria-labelledby="version-title">
          <Reveal className="w-full max-w-2xl">
            <div className="rounded-3xl border border-amber-500/20 bg-black/55 p-6 backdrop-blur-md sm:p-8">
              <h2 id="version-title" className="text-xl font-extrabold">
                آخرین نسخهٔ اپ
              </h2>
              {version ? (
                <>
                  <div className="mt-4 flex flex-wrap items-baseline gap-x-3 gap-y-1">
                    <span className="text-4xl font-black text-amber-300">v{version}</span>
                    {code > 0 && (
                      <span className="text-xs text-zinc-500" dir="ltr">
                        versionCode {code}
                      </span>
                    )}
                    {sizeMb && <span className="text-xs text-zinc-500">· حدود {sizeMb} مگابایت</span>}
                  </div>
                  {notes.length > 0 && (
                    <ul className="mt-5 grid gap-2 text-sm leading-7 text-zinc-300">
                      {notes.slice(0, 6).map((n, i) => (
                        <li key={i} className="flex items-start gap-2">
                          <span className="mt-2.5 h-1.5 w-1.5 shrink-0 rounded-full bg-amber-400" aria-hidden="true" />
                          <span>{n}</span>
                        </li>
                      ))}
                    </ul>
                  )}
                  <a
                    href={apkUrl}
                    className="mt-6 inline-flex h-14 w-full items-center justify-center gap-2 rounded-2xl bg-amber-400 px-8 text-base font-black text-zinc-950 shadow-[0_0_40px_rgba(251,191,36,0.25)] transition hover:bg-amber-300 sm:h-12 sm:w-auto sm:rounded-xl"
                    aria-label={`دانلود مستقیم نسخهٔ ${version}`}
                  >
                    <Download className="h-5 w-5" aria-hidden="true" />
                    دانلود مستقیم APK — v{version}
                  </a>
                  <p className="mt-3 text-xs leading-6 text-zinc-500">
                    از سرور خودمان؛ در ایران بدون فیلترشکن باز می‌شود. نصب با «منابع ناشناس».
                  </p>
                </>
              ) : (
                <p className="mt-4 text-sm leading-7 text-zinc-400">
                  اطلاعات نسخه موقتاً در دسترس نیست — از{" "}
                  <a href="/get" className="text-amber-300 underline underline-offset-4">
                    صفحهٔ دانلود
                  </a>{" "}
                  بگیر.
                </p>
              )}
            </div>
          </Reveal>
        </section>

        {/* ── ایستگاه ۴: پروتکل‌ها و شبکه‌ها ── */}
        <section id="protocols" className={STATION} aria-labelledby="protocols-title">
          <Reveal className="w-full max-w-2xl">
            <div className={`${CARD} p-6 sm:p-8`}>
              <h2 id="protocols-title" className="mb-5 text-xl font-extrabold">
                پروتکل‌ها و شبکه‌های انتقال
              </h2>
              <p className="mb-4 text-xs leading-6 text-zinc-500">
                همه بر پایهٔ هستهٔ Xray — لینک کانفیگ‌ها فقط داخل اپ می‌ماند و به کاربر نهایی نشان داده نمی‌شود.
              </p>
              <div className="flex flex-wrap gap-2">
                {PROTOCOLS.map((p) => (
                  <span
                    key={p}
                    className="rounded-lg border border-amber-500/25 bg-amber-500/10 px-3 py-1.5 text-xs font-bold text-amber-300"
                  >
                    {p}
                  </span>
                ))}
              </div>
              <div className="mt-6 flex flex-wrap gap-2" dir="ltr">
                {TRANSPORTS.map((t) => (
                  <span key={t} className="rounded-lg border border-white/10 bg-white/5 px-3 py-1.5 font-mono text-xs text-zinc-300">
                    {t}
                  </span>
                ))}
              </div>
            </div>
          </Reveal>
        </section>

        {/* ── ایستگاه ۵: امکانات واقعی ── */}
        <section id="features" className="relative z-10 mx-auto w-full max-w-5xl px-4 py-24 sm:px-6" aria-labelledby="features-title">
          <Reveal className="mb-8 text-center">
            <h2 id="features-title" className="text-xl font-extrabold sm:text-2xl">
              امکانات اپ — همهٔ این‌ها واقعاً داخل اپ هست
            </h2>
            <p className="mt-2 text-xs text-zinc-500">
              هر آیتم به کدی واقعی در سورس همین ریپو وصل است؛ هیچ قابلیت نمایشی وجود ندارد.
            </p>
          </Reveal>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map((f, i) => (
              <Reveal key={f.title} delay={(i % 3) * 80}>
                <div className="h-full rounded-2xl border border-white/10 bg-black/55 p-5 backdrop-blur-md transition hover:border-amber-500/30 hover:bg-amber-500/[0.06]">
                  <div className="mb-3 flex h-9 w-9 items-center justify-center rounded-xl bg-amber-500/10 text-amber-400">
                    <f.icon className="h-5 w-5" aria-hidden="true" />
                  </div>
                  <h3 className="mb-1.5 text-sm font-extrabold">{f.title}</h3>
                  <p className="text-xs leading-6 text-zinc-400">{f.desc}</p>
                </div>
              </Reveal>
            ))}
          </div>
        </section>

        {/* ── ایستگاه ۶: حریم خصوصی و معماری ── */}
        <section id="privacy" className={STATION} aria-labelledby="privacy-title">
          <Reveal className="w-full max-w-2xl">
            <div className={`${CARD} p-6 sm:p-8`}>
              <h2 id="privacy-title" className="mb-4 text-xl font-extrabold">
                حریم خصوصی و معماری
              </h2>
              <ul className="grid gap-2.5 text-sm leading-7 text-zinc-300">
                <li className="flex items-start gap-2">
                  <ShieldCheck className="mt-1.5 h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
                  <span>لینک کانفیگ‌ها فقط در حافظهٔ اپ می‌ماند — کاربر نهایی هرگز لینک را نمی‌بیند؛ فقط نام و کشور سرور نمایش داده می‌شود.</span>
                </li>
                <li className="flex items-start gap-2">
                  <ShieldCheck className="mt-1.5 h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
                  <span>زنجیرهٔ اتصال: VpnService (TUN) → hev-socks5-tunnel → هستهٔ Xray روی SOCKS5 محلی → سرور.</span>
                </li>
                <li className="flex items-start gap-2">
                  <ShieldCheck className="mt-1.5 h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
                  <span>همهٔ آپدیت‌ها و کانفیگ‌ها از دامنهٔ خودمان می‌آیند — چون گیت‌هاب در ایران فیلتر است، هیچ چیز به دسترسی کاربر به گیت‌هاب وابسته نیست.</span>
                </li>
              </ul>
            </div>
          </Reveal>
        </section>

        {/* ── ایستگاه ۷: نصب در سه قدم ── */}
        <section id="install" className={STATION} aria-labelledby="install-title">
          <Reveal className="w-full max-w-3xl">
            <h2 id="install-title" className="mb-6 text-center text-xl font-extrabold">
              نصب در سه قدم
            </h2>
            <ol className="grid gap-3 sm:grid-cols-3">
              {[
                { n: "۱", t: "دانلود", d: "دکمهٔ «دانلود مستقیم APK» را بزن — فایل از همین دامنه می‌آید." },
                { n: "۲", t: "اجازهٔ نصب", d: "اندروید می‌پرسد «نصب از منابع ناشناس» — اجازه بده. اگر Play Protect هشدار داد: More details → Install anyway." },
                { n: "۳", t: "اتصال", d: "اپ را باز کن، دکمهٔ پاور را بزن — همین. هیچ توکن یا آدرسی لازم نیست." },
              ].map((s) => (
                <li key={s.n} className={`${CARD} p-5`}>
                  <div className="mb-2 flex h-8 w-8 items-center justify-center rounded-lg bg-amber-500/10 text-sm font-extrabold text-amber-400">
                    {s.n}
                  </div>
                  <h3 className="mb-1 text-sm font-extrabold">{s.t}</h3>
                  <p className="text-xs leading-6 text-zinc-400">{s.d}</p>
                </li>
              ))}
            </ol>
          </Reveal>
        </section>

        {/* ── ایستگاه پایانی: نور ── */}
        <section
          id="download"
          className="relative flex min-h-screen flex-col items-center justify-center px-4 py-24 text-center"
          aria-labelledby="download-title"
        >
          {/* هالهٔ نوری ایستگاه پایانی — رسیدن به بیرونِ تونل */}
          <div
            aria-hidden="true"
            className="absolute inset-0 bg-[radial-gradient(65%_55%_at_50%_45%,rgba(255,246,220,0.95)_0%,rgba(251,191,36,0.38)_48%,transparent_78%)]"
          />
          <Reveal className="relative">
            <Sun className="mx-auto mb-6 h-12 w-12 text-amber-600 drop-shadow-[0_0_30px_rgba(251,191,36,0.6)]" aria-hidden="true" />
            <h2 id="download-title" className="text-3xl font-black text-zinc-950 sm:text-5xl">
              به نور رسیدی
            </h2>
            <p className="mx-auto mt-4 max-w-lg text-sm leading-8 text-zinc-800 sm:text-base sm:leading-9">
              تونل تمام شد؛ از اینجا نور است. میانبرت را بردار — از تاریکی به نور، فقط یک لمس.
            </p>
            {version ? (
              <p className="mt-2 text-xs text-zinc-700">
                نسخهٔ {version}
                {code > 0 ? ` · versionCode ${code}` : ""}
              </p>
            ) : null}
            <a
              href={apkUrl}
              className="mt-8 inline-flex h-14 items-center justify-center gap-2 rounded-2xl bg-amber-500 px-10 text-base font-black text-zinc-950 shadow-[0_10px_50px_rgba(180,83,9,0.45)] transition hover:bg-amber-400"
              aria-label={`دریافت میانبر — نسخهٔ ${version || "جدید"}`}
            >
              <Download className="h-5 w-5" aria-hidden="true" />
              دریافت میانبر
            </a>
            <div className="mt-8 flex flex-wrap items-center justify-center gap-x-6 gap-y-2 text-xs font-bold text-zinc-700">
              <a href="/get" className="transition hover:text-amber-700">صفحهٔ دانلود</a>
              <a href={`https://github.com/${GITHUB_REPO}/releases/latest`} className="transition hover:text-amber-700">Releases</a>
              <a href={`https://github.com/${GITHUB_REPO}`} className="transition hover:text-amber-700">گیت‌هاب</a>
              <a href="https://t.me/member9" className="transition hover:text-amber-700">پشتیبانی</a>
            </div>
          </Reveal>
        </section>
      </main>

      {/* ── فوتر چسبان ── */}
      <footer className="relative z-10 mt-auto border-t border-white/10 bg-zinc-950/60 pb-[env(safe-area-inset-bottom)] backdrop-blur-md">
        <div className="mx-auto flex max-w-5xl flex-col items-center justify-between gap-3 px-4 py-5 text-xs text-zinc-500 sm:flex-row sm:px-6">
          <span>میانبر — VPN اندروید متن‌باز · تونل، نماد میانبر است</span>
          <nav aria-label="پیوندهای فوتر" className="flex items-center gap-5">
            <a href="/get" className="transition hover:text-amber-300">صفحهٔ دانلود</a>
            <a href={`https://github.com/${GITHUB_REPO}/releases/latest`} className="transition hover:text-amber-300">Releases</a>
            <a href={`https://github.com/${GITHUB_REPO}`} className="transition hover:text-amber-300">گیت‌هاب</a>
            <a href="https://t.me/member9" className="transition hover:text-amber-300">پشتیبانی</a>
          </nav>
        </div>
      </footer>
    </div>
  );
}
