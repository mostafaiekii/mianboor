# Mianboor Engine — بخش دوم میانپور

یک هستهٔ تونل چندپروتکلی کامل (Xray fork با finalmask، Tor، Psiphon، Warp/WoW،
AnyTLS، Zeptun، Lantern، Foxy، Smart-Split، Shard) که به‌صورت یک ماژول Gradle
مستقل (`:engine`) داخل میانپور جا خوش کرده و از کارت «موتور میانپور» در صفحهٔ
اصلی باز می‌شود.

- پکیج کد: `com.msnguard.vpn` (داخلی — هیچ‌جا به کاربر نشان داده نمی‌شود)
- اسم کاربری: «Mianboor Engine» / «موتور میانپور»
- اپ‌دیتر و لینک‌های سازندهٔ پروژهٔ مرجع حذف/بی‌طرف شده‌اند
- رلهٔ هویت خالی است → ثبت هویت مستقیم روی API کلادفلر انجام می‌شود
- کانفیگ‌های ریموت (policy/smart-split) از مخزن خود میانپور خوانده می‌شوند:
  `remote/policy.json` و `remote/smart-split.json` در ریشهٔ همین مخزن
- نام کتابخانه‌های محلی که با میانپور تداخل داشتند عوض شده‌اند:
  `libxray-eng.so` و `libhev-socks5-tunnel-eng.so`

## حذف کامل (بدون آسیب به میانپور)

۱) `android/settings.gradle.kts` → خط `include(":engine")` را پاک کن
۲) `android/app/build.gradle.kts` → خط `implementation(project(":engine"))` را پاک کن
۳) `android/app/src/main/java/com/mianboor/vpn/ui/HomeScreen.kt` → کارت
   `onOpenEngine` (بلاک v2.12) را پاک کن
۴) `android/app/src/main/java/com/mianboor/vpn/MainActivity.kt` → بلاک
   `onOpenEngine = { ... }` را پاک کن
۵) پوشهٔ `android/engine/` را کلاً پاک کن
۶) (اختیاری) اگر خواستی کانفیگ‌های ریموت هم بروند: پوشهٔ `remote/` در ریشهٔ مخزن

هیچ فایل مشترک دیگری بین میانپور و این ماژول نیست — رشته‌ها/تم/رِس‌ها/تم‌های
کد اپ اصلاً لمس نشده‌اند.

## مجوزها

کد این ماژول بر پایهٔ پروژه‌ای با مجوز AGPL-3.0 است و اجزای داخلی آن
(GPL-3.0 برای رادیانس/Psiphon-Tun2Socks، BSD-3 برای badvpn/lwIP، MIT برای
hev) مجوزهای خودشان را دارند — فایل‌های مجوز در ریشهٔ ماژول مرجع باقی است و
متن کامل مجوز در مخزن عمومی میانپور در دسترس است.
