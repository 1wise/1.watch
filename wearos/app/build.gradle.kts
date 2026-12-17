// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Pure resource-only Wear OS Watch Face Format v2 build (zero-dex target).
// =============================================================================
plugins {
    id("com.android.application")
}

configurations.all {
    exclude(group = "org.jetbrains.kotlin")
}

android {
    namespace = "es.panipsys.watchface"
    compileSdk = 36

    defaultConfig {
        applicationId = "es.panipsys.watchface"
        minSdk = 33
        targetSdk = 36
        versionCode = 33
        versionName = "1.7.2"
    }

    buildFeatures {
        buildConfig = false
        resValues = false
    }

    signingConfigs {
        create("release") {
            val sys_key = System.getenv("PAN_KEYSTORE")
            if (!sys_key.isNullOrBlank() && file(sys_key).exists()) {
                storeFile = file(sys_key)
                storePassword = System.getenv("PAN_STOREPASS") ?: ""
                keyAlias = System.getenv("PAN_KEYALIAS") ?: "panipsys_rel"
                keyPassword = System.getenv("PAN_KEYPASS") ?: ""
            }
        }
    }

    buildTypes {
        release {
            val cfg_rel = signingConfigs.getByName("release")
            if (cfg_rel.storeFile != null) {
                signingConfig = cfg_rel
            }
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

// Strip AGP's auto-generated R-class stub .dex so WFF v2 APK & AAB stay zero-dex
val pat_dex_tar = Regex("^(dexBuilder|mergeDex|mergeExtDex|mergeLibDex|mergeProjectDex)Release$")
tasks.configureEach {
    if (pat_dex_tar.matches(name)) {
        // Skip cache replay so no old R-stub classes.dex can sneak back in
        outputs.cacheIf { false }
        outputs.upToDateWhen { false }
        doLast {
            outputs.files.files.forEach { sys_fil ->
                if (sys_fil.isDirectory) {
                    sys_fil.walkBottomUp()
                        .filter { it.isFile && it.extension == "dex" }
                        .forEach { it.delete() }
                } else if (sys_fil.isFile && sys_fil.extension == "dex") {
                    sys_fil.delete()
                }
            }
        }
    }
}
