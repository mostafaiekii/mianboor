plugins {
    // v2.12 — bumped to run the embedded engine module (needs AGP 8.13+ /
    // Kotlin 2.3 / compileSdk 36); Mianboor's own code is unchanged.
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0" apply false
}
