#!/usr/bin/env bash
# ==============================================================================
# Timestamp: 2026-12-09
# Version: 0.5.0-alpha
# Author & Credits: https://www.alawise.es/1-s
# Scaffolds the PanIpSys Observatory Watch Face Gradle project (WFF + GNSS)
# targeting Wear OS API 34+ on Fedora with OpenJDK 25.
# ==============================================================================

set -euo pipefail

# System & environment paths (Latin/Greek roots)
via_rad="$(pwd)"
chr_ts="$(date +%Y-%m-%d)"

# Application directory structure (abbreviated Spanish)
dir_app="${via_rad}/app"
dir_src="${dir_app}/src/main"
dir_ktl="${dir_src}/java/es/panipsys/watchface/gnss"
dir_res="${dir_src}/res"

echo "[*] Scaffolding PanIpSys Watch Face project in ${via_rad} (${chr_ts})..."

mkdir -p "${dir_ktl}" \
         "${dir_res}/raw" \
         "${dir_res}/drawable" \
         "${dir_res}/drawable-nodpi" \
         "${dir_res}/mipmap-anydpi-v26" \
         "${dir_res}/values" \
         "${dir_res}/xml" \
         "${via_rad}/assets" \
         "${via_rad}/tools"

# 1. Gradle settings (settings.gradle.kts)
cat << 'EOF' > "${via_rad}/settings.gradle.kts"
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
EOF

# 2. Root build.gradle.kts (AGP 8.7+ / 9.x compatible with JDK 25)
cat << 'EOF' > "${via_rad}/build.gradle.kts"
/*
 * Timestamp: 2026-12-09
 * Version: 0.5.0-alpha
 * Author & Credits: https://www.alawise.es/1-s
 * Root Gradle plugin declarations.
 */
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
}
EOF

# 3. Module app/build.gradle.kts (Wear OS WFF + ComplicationDataSourceService)
cat << 'EOF' > "${dir_app}/build.gradle.kts"
/*
 * Timestamp: 2026-12-09
 * Version: 0.5.0-alpha
 * Author & Credits: https://www.alawise.es/1-s
 * Wear OS module configuration for WFF dial and GNSS skyplot complication.
 */
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "es.panipsys.watchface"
    compileSdk = 34

    defaultConfig {
        applicationId = "es.panipsys.watchface"
        minSdk = 33
        targetSdk = 34
        versionCode = 1
        versionName = "0.5.0-alpha"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1")
}
EOF

# 4. Watch Face metadata XML (res/xml/watch_face_info.xml)
cat << 'EOF' > "${dir_res}/xml/watch_face_info.xml"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  Declarative Watch Face Format wallpaper metadata.
-->
<watch-face-info xmlns:android="http://schemas.android.com/apk/res/android" />
EOF

# 5. String resources (res/values/strings.xml)
cat << 'EOF' > "${dir_res}/values/strings.xml"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  Localized display labels for Google Play and Wear OS picker.
-->
<resources>
    <string name="app_name">PanIpSys Observatory</string>
    <string name="watch_face_name">PanIpSys 16/23 Skyplot</string>
    <string name="gnss_provider_name">PanIpSys GNSS Skyplot</string>
</resources>
EOF

# 6. Vector icon for GNSS complication provider & launcher (res/drawable/ic_gnss_sat.xml)
cat << 'EOF' > "${dir_res}/drawable/ic_gnss_sat.xml"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  Minimal vector icon for the GNSS Skyplot complication provider.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#7C5CFF"
        android:pathData="M12,2A10,10 0 1,0 22,12A10,10 0 0,0 12,2M12,4A8,8 0 1,1 4,12A8,8 0 0,1 12,4M12,7A5,5 0 1,0 17,12A5,5 0 0,0 12,7M12,10.5A1.5,1.5 0 1,1 10.5,12A1.5,1.5 0 0,1 12,10.5Z" />
</vector>
EOF

cat << 'EOF' > "${dir_res}/mipmap-anydpi-v26/ic_launcher.xml"
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@android:color/black" />
    <foreground android:drawable="@drawable/ic_gnss_sat" />
</adaptive-icon>
EOF

echo "[+] Scaffold ready!"
echo "    1. Save skyplot_grid_bg.svg and skyplot_aod_outline.svg into ${via_rad}/assets/"
echo "    2. Save watchface.xml into ${dir_res}/raw/watchface.xml"
echo "    3. Save GnssSkyplotProvider.kt into ${dir_ktl}/GnssSkyplotProvider.kt"
echo "    4. Save AndroidManifest.xml into ${dir_src}/AndroidManifest.xml"

