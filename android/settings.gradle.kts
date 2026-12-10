pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Mianboor"
include(":app")
// v2.12 — موتور دوم (بخش حرفه‌ای)؛ حذفش = پاک‌کردن این خط + خط وابستگی در app
// + کارت منو در HomeScreen + پوشهٔ engine — بدون هیچ آسیبی به میانپور.
include(":engine")
