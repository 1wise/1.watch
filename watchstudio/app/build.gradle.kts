// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Pure Java Wear OS companion APK (zero Kotlin bloat, release signed).
// =============================================================================
plugins {
    id("com.android.application")
}

configurations.all {
    exclude(group = "org.jetbrains.kotlin")
}

android {
    namespace = "es.panipsys.watchstudio"
    compileSdk = 36

    defaultConfig {
        applicationId = "es.panipsys.watchstudio"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.7.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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
