# میانپور | Mianboor VPN

اپلیکیشن VPN اندروید متن‌باز با رابط فارسی و هستهٔ Xray.

- **اپ اندروید**: Kotlin + Jetpack Compose + هستهٔ Xray (بیلد و انتشار خودکار APK با GitHub Actions)
- **سرور میانپور**: API توکن‌محور برای اپ کلاینت + همین صفحهٔ دانلود (Next.js)
- **حریم کانفیگ‌ها**: کاربر نهایی هرگز لینک کانفیگ را نمی‌بیند؛ فقط نام و کشور سرور نمایش داده می‌شود

## امکانات اپ

- اتصال یک‌لمسی + انتخاب خودکار سریع‌ترین سرور (TCP-ping واقعی) و پینگ زندهٔ هر سرور
- نمودار سرعت زندهٔ واقعی (دانلود/آپلود از آمار خود VpnService) و پروفایل‌های سریع استریم/گیم/دانلود
- **پوش نوتیفیکیشن واقعی** (FCM + پایش دوره‌ای): خبر آپدیت جدید و وضعیت سرورها حتی وقتی اپ بسته است
- **بررسی «IP من»**: نمایش IP و کشور فعلی + تست نشت DNS برای اطمینان از اتصال واقعی
- **تایمر اتصال**: قطع خودکار بعد از X دقیقه یا اتصال خودکار در ساعت معین
- **پشتیبان‌گیری و بازیابی**: خروجی تنظیمات در یک فایل و بازگرداندن آن بعد از نصب دوباره
- **پروکسی تلگرام**: MTProto/SOCKS با پینگ زنده و مرتب‌سازی، وصل‌شده **داخل خود اپ** (کلاینت MTProto داخلی با obfuscated2/FakeTLS) و هرگز به تلگرام کاربر اضافه نمی‌شود
- **TgTunnel**: وبگردی کامل از پُل رمزی تلگرام — بدون VPS و بدون مرورگر اضافه
- بخش اینترنت رایگان با استخر اضطراری و رفرش روزانه
- Split Tunneling (Exclude/Include)، Kill Switch، اتصال خودکار بعد از بوت و Reconnect
- ویجت صفحهٔ اصلی + آیکن Quick Settings + قفل بیومتریک
- دوزبانه (فارسی/انگلیسی) + تم‌ها
- معرفی دوستان (رفرال)، کیف پول، پیام‌های داخل اپ، چت پشتیبانی و آپدیت خودکار درون‌اپی
- پنل مدیریت (کانفیگ‌ها، پروکسی‌ها، سفارش‌ها، کاربران، کدها، اعلان‌ها، انتشار آپدیت)

## معماری

```
┌─────────────────────┐        ┌──────────────────────────────┐
│   اپ اندروید         │  GET   │  سرور میانپور (Next.js)       │
│  Mianboor Android   │ ─────► │  /api/client/configs?token=… │
│                     │  JSON  │  ┌────────────────────────┐  │
│  [VpnService TUN]   │ ◄───── │  │  دیتابیس (Prisma)       │  │
│   → hev-socks5-tunnel│       │  │  کانفیگ‌های فعال + پنل   │  │
│   → Xray core       │        │  └────────────────────────┘  │
└─────────────────────┘        └──────────────────────────────┘
        ▲
        │ فقط «نام و کشور» دیده می‌شود
        │ لینک کانفیگ هرگز نمایش داده نمی‌شود
```

**زنجیرهٔ اتصال در اندروید:**
`VpnService (TUN)` → `hev-socks5-tunnel` → `Xray core` (SOCKS5 محلی ۱۲۷٫۰٫۰٫۱:۱۰۸۰۹) → سرور

- پروتکل‌های پشتیبانی‌شده: `vmess` / `vless` (شامل Reality) / `trojan` / `ss` با شبکه‌های tcp، ws، grpc، h2، httpupgrade، xhttp.
- پروکسی تلگرام: MTProto (`tg://proxy?…` / `t.me/proxy?…`) و SOCKS (`t.me/socks?…`) — MTProto با لینک مستقیم به تلگرام، SOCKS با تونل فقط-تلگرام.

## ساختار ریپو

```
├── src/                          # سرور میانپور (Next.js 16 + Prisma)
│   ├── app/page.tsx              # صفحهٔ اصلی — معرفی آخرین نسخه + دانلود مستقیم
│   ├── app/get/                  # صفحهٔ نجات دانلود برای نسخه‌های با جریان نصب خراب
│   ├── app/r/[code]/             # فرود لینک دعوت (رفرال)
│   ├── app/api/client/…          # APIهای اپ: update (check/download)، configs، notices،
│   │                             #   referral، wallet، orders، ipinfo، telegram
│   ├── app/api/admin/…           # پنل مدیریت (هدر x-admin-key)
│   ├── app/api/tgtunnel/…        # پل وبگردی TgTunnel (session/fetch/media)
│   └── lib/                      # tg-link، ai-chat، db، lab
├── android/                      # اپ اندروید (Kotlin + Jetpack Compose)
│   └── app/src/main/java/com/mianboor/vpn/
│       ├── MainActivity.kt           # UI و منطق اصلی
│       ├── MianboorVpnService.kt     # VpnService + مدیریت هستهٔ Xray
│       ├── XrayConfigBuilder.kt      # پارسر vless/vmess/trojan/ss → کانفیگ Xray
│       ├── PushService.kt            # پوش نوتیفیکیشن (FCM)
│       ├── BackupManager.kt          # پشتیبان‌گیری/بازیابی تنظیمات
│       ├── ServerTester.kt           # انتخاب سریع‌ترین سرور (TCP ping)
│       ├── RealPing.kt               # پینگ واقعی
│       ├── TgProxyManager.kt         # پروکسی تلگرام + پینگ TCP همزمان
│       ├── TgTunnelClient.kt         # وبگردی از پُل تلگرام
│       ├── TimerSupport.kt           # تایمر اتصال
│       ├── TProxyService.kt          # پل JNI به hev-socks5-tunnel
│       └── MianboorTileService.kt    # آیکن Quick Settings
├── emergency/pool.json           # استخر کانفیگ‌های اضطراری
└── .github/workflows/            # بیلد خودکار APK + انتشار + اعلام نسخه روی سرور
```

## نصب اپ اندروید

1. از صفحهٔ [mianboor.vercel.app](https://mianboor.vercel.app) دکمهٔ «دانلود مستقیم APK» را بزن (یا از [Releases](https://github.com/mostafaiekii/mianboor/releases) آخرین `Mianboor-vX.Y.Z.apk` را بگیر).
2. فایل را نصب کن (اجازهٔ «نصب از منابع ناشناس» لازم است).
3. اگر Play Protect هشدار داد: **More details → Install anyway** را بزن. (چرا؟ پایین را بخوان: «هشدارهای نصب و Play Protect»)
4. همین! آدرس سرور و توکن از قبل داخل APK تزریق شده — دکمهٔ پاور را بزن و وصل شو. هیچ کلیدی لازم نیست.
5. کانفیگ‌ها و پروکسی‌های جدید به‌صورت خودکار در استارت اپ، هنگام باز کردن بخش سرورها و با دکمهٔ رفرش به همهٔ گوشی‌ها می‌رسد.

## راه‌اندازی سرور (وب‌اپ)

```bash
bun install
cp .env.example .env   # متغیرهای محرمانه را تنظیم کن
bun run db:push
bun run dev            # یا deploy روی هر هاست Node
```

- مقادیر محرمانه (توکن‌ها و رمزها) فقط از طریق Environment Variables روی هاست و GitHub Secrets مدیریت می‌شوند و هیچ پیش‌فرضی در کد یا مستندات قرار نمی‌گیرد.
- API کلاینت: `GET /api/client/configs?token=CLIENT_TOKEN&device=MB-…` → کانفیگ‌های فعال مجاز برای آن دستگاه + وضعیت پلن و اطلاعات پرداخت.
- بررسی نسخه: `GET /api/client/update/check` → آخرین نسخه + مسیر دانلود از دامنهٔ خودمان (گیت‌هاب در ایران فیلتر است؛ دانلود آپدیت همیشه از همین سرور انجام می‌شود).
- پنل مدیریت اپ: هدر `x-admin-key` روی `/api/admin/*` (کانفیگ‌ها، پروکسی‌های تلگرام، سفارش‌ها، دستگاه‌ها، کدها، اعلان‌ها، push).
- پس از پرداخت، پلن کاربر توسط تیم میانپور فعال می‌شود؛ پیگیری: [@member9](https://t.me/member9).

## تنظیم مقدارهای بیلد اندروید (اختیاری)

آدرس سرور و توکن کلاینت به‌صورت پیش‌فرض امن داخل APK تزریق می‌شوند — یعنی حتی بدون هیچ Secret، همگام‌سازی کانفیگ‌ها خودکار کار می‌کند.

Secretها فقط برای «تغییر سرور» یا «چرخاندن توکن» لازم‌اند (repo → Settings → Secrets and variables → Actions):

- `MIANOOR_SERVER_URL` — مثل `https://your-server.com`
- `MIANOOR_CLIENT_TOKEN` — همان مقدار `CLIENT_TOKEN` سرور
- `MIANOOR_ADMIN_KEY` — کلید انتشار سمت سرور

اگر `CLIENT_TOKEN` را روی سرور عوض کردید، حتماً secret `MIANOOR_CLIENT_TOKEN` را در GitHub هم همان مقدار بگذارید و تگ جدید بزنید، وگرنه اپ با توکن قدیمی 401 می‌گیرد.

برای امضای release (کاهش هشدارهای Play Protect بین آپدیت‌ها) این secret‌ها تنظیم شده‌اند:
- `MB_KEYSTORE_BASE64` — فایل keystore به‌صورت base64
- `MB_STORE_PASSWORD` / `MB_KEY_ALIAS` / `MB_KEY_PASSWORD`

بدون این secret‌ها بیلد با کلید debug امضا می‌شود (نصب‌پذیر، ولی ثبات امضا بین نسخه‌ها کمتر است).

## هشدارهای نصب و Play Protect

وقتی APK را از خارج از فروشگاه نصب می‌کنی، اندروید/Play Protect به هر حال هشدار می‌دهد. این کارها ریسک را کم می‌کند:

1. **امضای ثابت release**: همه نسخه‌ها با یک keystore امضا می‌شوند (بالا را ببین) — Play Protect به اپ‌های با امضای ثابت و نسخه‌بندی منظم اعتماد بیشتری می‌کند. اپ‌های debug-signed زودتر پرچم می‌خورند.
2. مسیر کاربر برای نصب: **More details → Install anyway** یا Play Protect → آیکن چرخ‌دنده → خاموش‌کردن «Scan apps with Play Protect» (فقط اگر مطمئنی).
3. مسیر قطعی: انتشار روی Google Play (هزینهٔ ثبت توسعه‌دهنده) یا مارکت‌های ایرانی مثل کافه‌بازار/مایکت — هشدارها کامل حذف می‌شود.

## بیلد دستی APK

```bash
cd android
./gradlew :app:assembleRelease \
  -PMIANOOR_SERVER_URL="https://your-server.com" \
  -PMIANOOR_CLIENT_TOKEN="your-token"
# خروجی: app/build/outputs/apk/release/app-release.apk
```

> نیازمندی: JDK 17. کتابخانه‌های نیتیو (`libhev-socks5-tunnel.so` و `libxray.so`) در CI دانلود/ساخت می‌شوند و در ریپو قرار نمی‌گیرند.

## امنیت

- `.env`، دیتابیس و هر مقدار محرمانه در گیت **commite نمی‌شوند** و پیش‌فرض محرمانه‌ای در کد/مستندات منتشر نمی‌شود.
- لینک کانفیگ فقط در حافظهٔ اپ نگه داشته می‌شود و در UI رندر نمی‌شود.
- APK release با keystore ثابت (GitHub Secrets) امضا می‌شود؛ خود keystore در گیت قرار نمی‌گیرد.
- توکن کلاینت ذاتاً داخل APK قرار می‌گیرد (مثل هر اپ کلاینت)؛ برای کنترل بیشتر توکن را به‌صورت دوره‌ای عوض کنید.
- در دسترس‌بودن IPv6 بستگی به شبکه دارد؛ مسیرهای IPv4 و IPv6 هر دو به تونل هدایت می‌شوند.

## پشتیبانی

تلگرام: [@member9](https://t.me/member9)

---

صفحهٔ اصلی و دانلود مستقیم آخرین نسخه: [mianboor.vercel.app](https://mianboor.vercel.app) · Releases: [github.com/mostafaiekii/mianboor/releases/latest](https://github.com/mostafaiekii/mianboor/releases/latest)
