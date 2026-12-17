// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.1.0
// Author & Credits: https://www.alawise.es/1-s
// Release-signed widget build generating distinct movil and tablet packages.
// =============================================================================
plugins {
    id("com.android.application")
}

android {
    namespace = "es.panipsys.widget"
    compileSdk = 36

    defaultConfig {
        applicationId = "es.panipsys.widget"
        minSdk = 26
        targetSdk = 36
        versionCode = 29
        versionName = "1.7.2"
    }

    flavorDimensions += "formfactor"
    productFlavors {
        create("movil") {
            dimension = "formfactor"
        }
        create("tablet") {
            dimension = "formfactor"
        }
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
