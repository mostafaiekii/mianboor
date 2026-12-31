# ── Mianboor R8 rules (v2.36 — minify+shrink برای حجم کمتر) ──────────────
# اصل: فقط چیزهایی keep می‌شوند که از روی اسم (JNI/سرویس‌های اعلان‌شده در
# مانیفست/SDKهای تبلیغاتی) به آن‌ها دسترسی هست — بقیه را R8 خودش با دنبال‌کردن
# مراجع استاتیک نگه می‌دارد و بقیه را حذف می‌کند.

# پل JNI تونل (hev-socks5-tunnel متدها را با اسم پیدا می‌کند)
-keep class com.mianboor.vpn.TProxyService { *; }
-keep class com.mianboor.vpn.BuildConfig { *; }

# هستهٔ رسمی سایفون (psiphon-tunnel-core — gojni از اسم کلاس/متد استفاده می‌کند)
-keep class ca.psiphon.** { *; }
-dontwarn ca.psiphon.**

# SDK تبلیغات تپسل پلاس — چرخهٔ حیاتش از داخل SDK با رفلکس مدیریت می‌شود
-keep class ir.tapsell.** { *; }
-dontwarn ir.tapsell.**

# BouncyCastle فقط برای X25519 (WarpIdentity) استفاده می‌شود — R8 کلاس‌های
# استفاده‌شده را استاتیک دنبال می‌کند؛ منابع PQ بلااستفاده بستهٔ نمک را
# packaging.resources.excludes در build.gradle.kts حذف می‌کند.
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**

# Kotlin coroutines / compose / androidx قانون مصرفی خودشان را دارند.
# فایربرس/FCM هم قوانین رسمی داخلی دارند؛ فقط هشدارهای بی‌ضرر را بی‌صدا می‌کنیم
-dontwarn com.google.firebase.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn net.bytebuddy.**

# رفع خطای R8 روی annotation های حذف‌شدهٔ جاوا ۹+
-dontwarn java.lang.invoke.**
-dontwarn android.support.**
-dontwarn com.google.android.gms.**
-dontwarn javax.annotation.**
-dontwarn java.awt.**
-dontwarn org.slf4j.**
-dontwarn org.joda.time.**

# نگه‌داشتن stack trace های خطا برای عیب‌یابی از راه دور (متن خطا مهم است؛
# شماره خط حذف می‌شود تا حجم کم بماند)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# enum ها با valueOf خوانده می‌شوند (تم/زبان/فاز) — R8 خودش نگه می‌دارد ولی
# برای اطمینان از rules کامپایلر پیروی می‌کنیم (انوم‌ها keepclasseswithmembers دارند)
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
