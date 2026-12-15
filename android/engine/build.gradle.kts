plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.msnguard.vpn"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
        // v2.12 — داخل میانپور: رمز رلهٔ هویت خالی می‌ماند؛ کلاینت خودش به ثبت
        // مستقیم Cloudflare برمی‌گردد (مسیر enrollDirect) و همه‌چیز کار می‌کند.
        buildConfigField("String", "IDENTITY_RELAY_HMAC_B64", "\"\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// NOTE: no packaging block here — the host app module's
// packaging { jniLibs { useLegacyPackaging = true } } governs the final APK
// (required for libtor.so / libobfs4proxy.so, which are exec()ed processes).

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")
    implementation("io.netty:netty-handler:4.1.115.Final")
    implementation("io.netty:netty-codec-http2:4.1.115.Final")
    implementation("io.netty:netty-transport:4.1.115.Final")
    implementation("io.netty:netty-handler-proxy:4.1.115.Final")
    implementation("org.conscrypt:conscrypt-android:2.5.2")
    // api — نه implementation: WarpIdentity در ماژول app از X25519 استفاده می‌کند؛
    // implementation به ماژول مصرف‌کننده نشت نمی‌کند و build release را می‌شکند
    api("org.bouncycastle:bcpkix-jdk18on:1.78.1")
    implementation("org.tomlj:tomlj:2.2.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
}
