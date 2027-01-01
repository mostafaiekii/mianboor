plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mianboor.vpn"
    // v2.12: 36 — لازم برای ماژول engine (core-ktx 1.15 / compileSdk 36)
    compileSdk = 36

    // ── release keystore (CI injects via -P props from GitHub secrets) ──
    // The -P path may be absolute (CI) or relative to the repo/module — try every
    // base so the keystore is ALWAYS found. If it were missing, release builds
    // would silently fall back to the debug key, which is REGENERATED RANDOMLY on
    // every CI runner — each release would get a different signature and users
    // could no longer update the app over the previous one.
    val mbStorePath = project.findProperty("MB_STORE_FILE") as String?
    val mbStoreFile: java.io.File? = mbStorePath?.let { raw ->
        listOfNotNull(
            file(raw),
            rootDir.resolve(raw),
            rootDir.parentFile?.resolve(raw),
        ).firstOrNull { it.exists() }
    }
    if (mbStoreFile == null) {
        logger.warn("MB_STORE_FILE keystore not found — release APK will be signed with the DEBUG key (unstable across CI runners).")
    }
    signingConfigs {
        if (mbStoreFile != null) {
            create("mianboorRelease") {
                storeFile = mbStoreFile
                storePassword = (project.findProperty("MB_STORE_PASSWORD") as String?) ?: ""
                keyAlias = (project.findProperty("MB_KEY_ALIAS") as String?) ?: "mianboor"
                keyPassword = (project.findProperty("MB_KEY_PASSWORD") as String?) ?: ""
            }
        }
    }

    defaultConfig {
        applicationId = "com.mianboor.vpn"
        minSdk = 26
        targetSdk = 34
        // v3.2 — نسخهٔ خودکار (ایدهٔ ۳۰): CI برای هر تگِ v*، versionCode را از
        // تاریخ/ساعت build (yyMMddHH — همیشه صعودی) و versionName را از خود تگ
        // می‌فرستد؛ محلی/پیش‌فرض همین مقادیر ثابت می‌مانند تا بیلد دستی هم کار کند.
        versionCode = (project.findProperty("MB_VERSION_CODE") as String?)?.toIntOrNull() ?: 71
        versionName = (project.findProperty("MB_VERSION_NAME") as String?)?.takeIf { it.isNotBlank() } ?: "3.2.0"

        ndk {
            abiFilters += "arm64-v8a"
        }

        // Injected at build time from GitHub Actions (or ./gradlew -P...).
        // SERVER_URL has a safe public fallback; the tokens below are secrets —
        // they are ONLY provided via -P props / CI secrets and are never
        // hardcoded in the repository. If empty, sync stays disabled.
        val serverUrl = (project.findProperty("MIANOOR_SERVER_URL") as String?)
            ?.takeIf { it.isNotBlank() } ?: "https://mianboor.vercel.app"
        val clientToken = (project.findProperty("MIANOOR_CLIENT_TOKEN") as String?)
            ?.takeIf { it.isNotBlank() } ?: ""
        val adminKey = (project.findProperty("MIANOOR_ADMIN_KEY") as String?)
            ?.takeIf { it.isNotBlank() } ?: ""
        // v2.17 — FCM push (اختیاری): وقتی از props CI داده شود، FirebaseApp دستی مقداردهی
        // می‌شود و پوش فوری فعال است؛ در غیر این صورت اپ فقط از پایش دوره‌ای سرور استفاده می‌کند.
        val fcmProjectId = (project.findProperty("MIANOOR_FCM_PROJECT_ID") as String?)?.trim() ?: ""
        val fcmAppId = (project.findProperty("MIANOOR_FCM_APP_ID") as String?)?.trim() ?: ""
        val fcmApiKey = (project.findProperty("MIANOOR_FCM_API_KEY") as String?)?.trim() ?: ""
        val fcmSenderId = (project.findProperty("MIANOOR_FCM_SENDER_ID") as String?)?.trim() ?: ""
        // v2.22 — تبلیغ کوتاه رایگان (تپسل پلاس): خالی = تبلیغ غیرفعال و بی‌صدا
        val tapsellKey = (project.findProperty("MIANOOR_TAPSELL_KEY") as String?)?.trim() ?: ""
        val tapsellZone = (project.findProperty("MIANOOR_TAPSELL_ZONE") as String?)?.trim() ?: ""
        if (clientToken.isBlank() || adminKey.isBlank()) {
            logger.warn("MIANOOR_CLIENT_TOKEN / MIANOOR_ADMIN_KEY not provided — sync tokens will be empty in this build.")
        }
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        buildConfigField("String", "CLIENT_TOKEN", "\"$clientToken\"")
        buildConfigField("String", "ADMIN_KEY", "\"$adminKey\"")
        buildConfigField("String", "FCM_PROJECT_ID", "\"$fcmProjectId\"")
        buildConfigField("String", "FCM_APP_ID", "\"$fcmAppId\"")
        buildConfigField("String", "FCM_API_KEY", "\"$fcmApiKey\"")
        buildConfigField("String", "FCM_SENDER_ID", "\"$fcmSenderId\"")
        buildConfigField("String", "TAPSELL_KEY", "\"$tapsellKey\"")
        buildConfigField("String", "TAPSELL_ZONE", "\"$tapsellZone\"")
    }

    buildTypes {
        release {
            // v2.36 — R8 روشن: dex حدود ۲۸ مگابایت بود (بدون minify)؛ با minify
            // + shrinkResources و قوانین محافظه‌کار proguard-rules.pro حجم اپ
            // به‌طور واقعی کم می‌شود بدون دست‌زدن به ساختار (JNI/سایفون/تپسل
            // با قوانین keep حفظ شده‌اند). Signed with the stable release key
            // (from CI secrets) when present — a consistent signature lowers
            // Play Protect flags across updates. Local builds fall back to
            // the debug key so they stay installable.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (mbStoreFile != null)
                signingConfigs.getByName("mianboorRelease")
            else
                signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Required so the bundled xray core binary is extracted to the
            // filesystem (nativeLibraryDir) and stays executable.
            useLegacyPackaging = true
        }
        resources {
            // Netty module merge (engine ships 4 netty artifacts)
            pickFirsts += listOf(
                "META-INF/INDEX.LIST",
                "META-INF/io.netty.versions.properties",
                "META-INF/NOTICE.md",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE.txt",
                "META-INF/LICENSE.txt",
            )
            // v2.36 — منابع PQ بلااستفادهٔ BouncyCastle (X25519 استفاده نمی‌کندشان):
            // حدود ۱٫۳ مگابایت خالص داخل APK
            excludes += listOf(
                "org/bouncycastle/pqc/**",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }
}

// Kotlin 2.x: the old kotlinOptions { jvmTarget = ... } DSL is an error now.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // v2: اسکن QR کانفیگ — دوربین + مجوز درون کتابخانه مدیریت می‌شود
    implementation("androidx.appcompat:appcompat:1.6.1")
    // v2.17 — پوش نوتیفیکیشن: FCM (فوری، وقتی اعتبارنامه تنظیم شده باشد)
    // + WorkManager (پایش دوره‌ای سرور خودمان — روی هر دستگاهی حتی بدون سرویس گوگل)
    implementation("com.google.firebase:firebase-messaging:24.1.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // v2.9.7: قفل اپ با اثر انگشت (BiometricPrompt — FragmentActivity لازم دارد)
    implementation("androidx.biometric:biometric:1.1.0")

    // v2.14.0: موتورهای واقعی بخش اینترنت رایگان
    // psiphon.aar — هستهٔ رسمی سایفون (حالت پروکسی، سوکس لوکال)
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))

    // v2.29 — X25519 برای ساخت جفت‌کلید Warp (WarpIdentity)؛ ماژول engine
    // در build نیست (settings.gradle فقط :app را include می‌کند) پس این
    // وابستگی باید مستقیم روی خود اپ باشد
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")

    // v2.22 — تپسل پلاس (تبلیغ بین‌رجی بعد از هر ۲ اتصال موفق رایگان) —
    // روی Maven Central است، مخزن جداگانه لازم ندارد. فقط لایهٔ نمایش:
    // هیچ وابستگی‌ای به سرویس VPN یا منطق اتصال ندارد.
    implementation("ir.tapsell.plus:tapsell-plus-sdk-android:2.3.3")

    // v3.2 — تست JVM واقعی برای منطق خالص اتصال (RaceLogic و …)
    testImplementation("junit:junit:4.13.2")
}
