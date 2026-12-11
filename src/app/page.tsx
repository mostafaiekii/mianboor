import { db } from "@/lib/db";
import { ensureDb } from "@/lib/ensure-db";
import type { ElementType } from "react";
import {
  Activity,
  Bell,
  DatabaseBackup,
  Download,
  Fingerprint,
  Gauge,
  Gift,
  Globe,
  LayoutDashboard,
  PowerCircle,
  RefreshCw,
  RotateCw,
  Send,
  Shield,
  ShieldCheck,
  Split,
  Timer,
  Zap,
} from "lucide-react";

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

export default async function Page() {
  const { version, code, apkUrl, dbNotes } = await getLatest();
  const notes = await getReleaseNotes(dbNotes);

  return (
    <div
      dir="rtl"
      className="flex min-h-screen flex-col bg-zinc-950 text-zinc-100 [font-family:var(--font-vazir),system-ui,sans-serif]"
    >
      {/* ── نوار بالا ── */}
      <header className="border-b border-white/10">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-4 py-3 sm:px-6">
          <div className="flex items-center gap-2.5">
            <img src="/logo-512.png" alt="لوگوی میانپور" className="h-8 w-8 rounded-lg" />
            <span className="text-base font-extrabold">میانپور</span>
          </div>
          {version ? (
            <span className="rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 text-xs font-bold text-emerald-400">
              آخرین نسخه: {version}
            </span>
          ) : (
            <span className="rounded-full border border-white/10 bg-white/5 px-3 py-1 text-xs text-zinc-400">
              اپ اندروید
            </span>
          )}
        </div>
      </header>

      <main className="flex-1">
        {/* ── هیرو ── */}
        <section className="mx-auto max-w-5xl px-4 pb-10 pt-12 sm:px-6 sm:pt-16">
          <h1 className="text-3xl font-extrabold leading-snug sm:text-4xl">
            VPN اندروید با هستهٔ Xray —
            <span className="text-emerald-400"> ساختِ همین ریپو</span>
          </h1>
          <p className="mt-4 max-w-2xl text-sm leading-7 text-zinc-400 sm:text-base sm:leading-8">
            میانپور اپ متن‌باز VPN برای اندروید است: Kotlin و Jetpack Compose با هستهٔ Xray.
            یک لمس وصل می‌شوی، سریع‌ترین سرور خودکار انتخاب می‌شود و آپدیت‌ها هم بدون گیت‌هاب —
            مستقیم از همین سایت — روی گوشی می‌آیند. این صفحه همیشه مربوط به{" "}
            <b className="text-zinc-200">آخرین نسخهٔ منتشرشده</b> است.
          </p>

          <div className="mt-8 flex flex-col gap-4 sm:flex-row sm:items-center">
            <a
              href={apkUrl}
              className="inline-flex h-14 items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-8 text-base font-extrabold text-emerald-950 transition hover:bg-emerald-400 sm:h-12 sm:rounded-xl"
              aria-label={`دانلود مستقیم نسخهٔ ${version || "جدید"}`}
            >
              <Download className="h-5 w-5" aria-hidden="true" />
              دانلود مستقیم APK{version ? ` — v${version}` : ""}
            </a>
            <div className="text-xs leading-6 text-zinc-500">
              <p>دانلود از سرور خودمان؛ در ایران بدون فیلترشکن باز می‌شود.</p>
              <p>
                {code > 0 ? `versionCode ${code} · ` : ""}حجم حدود ۵۱ مگابایت · نصب با «منابع ناشناس»
              </p>
            </div>
          </div>
        </section>

        {/* ── تازه‌های آخرین نسخه ── */}
        {notes.length > 0 && version && (
          <section className="mx-auto max-w-5xl px-4 sm:px-6" aria-labelledby="whats-new">
            <h2 id="whats-new" className="mb-4 text-lg font-extrabold">
              تازه‌های نسخهٔ {version}
            </h2>
            <ul className="grid gap-2.5 rounded-2xl border border-white/10 bg-white/[0.03] p-5 text-sm leading-7 text-zinc-300 sm:grid-cols-2">
              {notes.map((n, i) => (
                <li key={i} className="flex items-start gap-2">
                  <span className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-emerald-400" aria-hidden="true" />
                  <span>{n}</span>
                </li>
              ))}
            </ul>
          </section>
        )}

        {/* ── امکانات ── */}
        <section className="mx-auto max-w-5xl px-4 py-12 sm:px-6" aria-labelledby="features">
          <h2 id="features" className="mb-2 text-lg font-extrabold">
            امکانات اپ — همهٔ این‌ها واقعاً داخل اپ هست
          </h2>
          <p className="mb-6 text-xs text-zinc-500">
            هر آیتم به کدی واقعی در سورس همین ریپو وصل است؛ هیچ قابلیت نمایشی وجود ندارد.
          </p>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map((f) => (
              <div
                key={f.title}
                className="rounded-2xl border border-white/10 bg-white/[0.03] p-5 transition hover:border-emerald-500/30 hover:bg-emerald-500/[0.05]"
              >
                <div className="mb-3 flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-500/10 text-emerald-400">
                  <f.icon className="h-5 w-5" aria-hidden="true" />
                </div>
                <h3 className="mb-1.5 text-sm font-extrabold">{f.title}</h3>
                <p className="text-xs leading-6 text-zinc-400">{f.desc}</p>
              </div>
            ))}
          </div>
        </section>

        {/* ── پروتکل‌ها ── */}
        <section className="mx-auto max-w-5xl px-4 pb-12 sm:px-6" aria-labelledby="protocols">
          <h2 id="protocols" className="mb-4 text-lg font-extrabold">
            پروتکل‌ها و شبکه‌ها
          </h2>
          <div className="grid gap-3 md:grid-cols-2">
            <div className="rounded-2xl border border-white/10 bg-white/[0.03] p-5">
              <h3 className="mb-3 text-sm font-extrabold text-emerald-400">پروتکل‌های پشتیبانی‌شده</h3>
              <div className="flex flex-wrap gap-2">
                {PROTOCOLS.map((p) => (
                  <span key={p} className="rounded-lg border border-emerald-500/20 bg-emerald-500/10 px-3 py-1.5 text-xs font-bold text-emerald-300">
                    {p}
                  </span>
                ))}
              </div>
            </div>
            <div className="rounded-2xl border border-white/10 bg-white/[0.03] p-5">
              <h3 className="mb-3 text-sm font-extrabold text-emerald-400">شبکه‌های انتقال</h3>
              <div className="flex flex-wrap gap-2" dir="ltr">
                {TRANSPORTS.map((t) => (
                  <span key={t} className="rounded-lg border border-white/10 bg-white/5 px-3 py-1.5 font-mono text-xs text-zinc-300">
                    {t}
                  </span>
                ))}
              </div>
            </div>
          </div>
        </section>

        {/* ── حریم خصوصی ── */}
        <section className="mx-auto max-w-5xl px-4 pb-12 sm:px-6" aria-labelledby="privacy">
          <h2 id="privacy" className="mb-4 text-lg font-extrabold">
            حریم خصوصی و معماری
          </h2>
          <ul className="grid gap-2.5 rounded-2xl border border-white/10 bg-white/[0.03] p-5 text-sm leading-7 text-zinc-300">
            <li className="flex items-start gap-2">
              <ShieldCheck className="mt-1.5 h-4 w-4 shrink-0 text-emerald-400" aria-hidden="true" />
              <span>لینک کانفیگ‌ها فقط در حافظهٔ اپ می‌ماند — کاربر نهایی هرگز لینک را نمی‌بیند؛ فقط نام و کشور سرور نمایش داده می‌شود.</span>
            </li>
            <li className="flex items-start gap-2">
              <ShieldCheck className="mt-1.5 h-4 w-4 shrink-0 text-emerald-400" aria-hidden="true" />
              <span>زنجیرهٔ اتصال: VpnService (TUN) → hev-socks5-tunnel → هستهٔ Xray روی SOCKS5 محلی → سرور.</span>
            </li>
            <li className="flex items-start gap-2">
              <ShieldCheck className="mt-1.5 h-4 w-4 shrink-0 text-emerald-400" aria-hidden="true" />
              <span>همهٔ آپدیت‌ها و کانفیگ‌ها از دامنهٔ خودمان می‌آیند — چون گیت‌هاب در ایران فیلتر است، هیچ چیز به دسترسی کاربر به گیت‌هاب وابسته نیست.</span>
            </li>
          </ul>
        </section>

        {/* ── نصب ── */}
        <section className="mx-auto max-w-5xl px-4 pb-14 sm:px-6" aria-labelledby="install">
          <h2 id="install" className="mb-4 text-lg font-extrabold">
            نصب در سه قدم
          </h2>
          <ol className="grid gap-3 sm:grid-cols-3">
            {[
              { n: "۱", t: "دانلود", d: "دکمهٔ «دانلود مستقیم APK» را بزن — فایل از همین دامنه می‌آید." },
              { n: "۲", t: "اجازهٔ نصب", d: "اندروید می‌پرسد «نصب از منابع ناشناس» — اجازه بده. اگر Play Protect هشدار داد: More details → Install anyway." },
              { n: "۳", t: "اتصال", d: "اپ را باز کن، دکمهٔ پاور را بزن — همین. هیچ توکن یا آدرسی لازم نیست." },
            ].map((s) => (
              <li key={s.n} className="rounded-2xl border border-white/10 bg-white/[0.03] p-5">
                <div className="mb-2 flex h-8 w-8 items-center justify-center rounded-lg bg-emerald-500/10 text-sm font-extrabold text-emerald-400">
                  {s.n}
                </div>
                <h3 className="mb-1 text-sm font-extrabold">{s.t}</h3>
                <p className="text-xs leading-6 text-zinc-400">{s.d}</p>
              </li>
            ))}
          </ol>
        </section>
      </main>

      {/* ── فوتر چسبان ── */}
      <footer className="mt-auto border-t border-white/10 pb-[env(safe-area-inset-bottom)]">
        <div className="mx-auto flex max-w-5xl flex-col items-center justify-between gap-3 px-4 py-5 text-xs text-zinc-500 sm:flex-row sm:px-6">
          <span>میانپور — VPN اندروید متن‌باز</span>
          <nav aria-label="پیوندهای فوتر" className="flex items-center gap-5">
            <a href="https://mianboor.vercel.app/get" className="transition hover:text-emerald-400">
              صفحهٔ دانلود
            </a>
            <a
              href={`https://github.com/${GITHUB_REPO}/releases/latest`}
              className="transition hover:text-emerald-400"
            >
              Releases
            </a>
            <a href={`https://github.com/${GITHUB_REPO}`} className="transition hover:text-emerald-400">
              گیت‌هاب
            </a>
            <a href="https://t.me/member9" className="transition hover:text-emerald-400">
              پشتیبانی
            </a>
          </nav>
        </div>
      </footer>
    </div>
  );
}
