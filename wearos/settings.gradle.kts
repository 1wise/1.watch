/*
 * Timestamp: 2026-12-09
 * Version: 0.5.0-alpha
 * Author & Credits: https://www.alawise.es/1-s
 * Gradle repository and module settings for PanIpSys Watch Face.
 */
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
rootProject.name = "PanIpSysWatchFace"
include(":app")
