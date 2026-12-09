// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.0.0
// Author & Credits: https://www.alawise.es/1-s
// Root Gradle settings for Calendario y Reloj 1 Android Phone & Tablet Widget.
// =============================================================================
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
rootProject.name = "PanIpSysWidget"
include(":app")
