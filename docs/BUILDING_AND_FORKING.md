# Building, Signing, CI & Forking Guide

> **Timestamp:** `2026-12-17` · **Version:** `1.7.2` · **Author & Credits:** [https://www.alawise.es/1-s](https://www.alawise.es/1-s)

---

## 1. Prerequisites

* **JDK 17** (Temurin / OpenJDK 17)
* **Android SDK** with **Platform 36** (`compileSdk = 36`, `targetSdk = 36`) and current Build-Tools
* **Git** and optionally **ADB** (for direct Pixel Watch / Android deployment)

```bash
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
```

---

## 2. Building All 4 Targets Locally

### A. Wear OS Watch Face (WFF v2 — Zero-DEX)
```bash
cd wearos
./gradlew assembleRelease bundleRelease
# Verify 0 .dex inside APK and AAB
unzip -l app/build/outputs/apk/release/*.apk | grep -c '\.dex$' || true
```

### B. Wear OS 1 Watch Pulse Studio
```bash
cd watchstudio
./gradlew assembleDebug          # Debug APK (no keystore required)
./gradlew assembleRelease bundleRelease
```

### C. Android Mobile & Tablet Observatory / Widgets
```bash
cd widget
./gradlew assembleMovilDebug assembleTabletDebug
./gradlew assembleMovilRelease assembleTabletRelease bundleMovilRelease bundleTabletRelease
```

---

## 3. Secret-Free Release Signing

No `.jks` keystores or passwords are ever committed to this repository. Release signing activates automatically only when these environment variables are present on your build host:

```bash
export PAN_KEYSTORE="$HOME/.android/panipsys-release.jks"
export PAN_STOREPASS="<store-password>"
export PAN_KEYALIAS="panipsys_rel"
export PAN_KEYPASS="<key-password>"
```

When absent (such as in public forks and GitHub Actions PR builds), Gradle cleanly compiles unsigned/debug builds without failing.

### Installing on Wear OS with Multiple ADB Devices Connected

```bash
# List serials so ADB never fails with "more than one device/emulator"
adb devices -l
adb -s <WATCH_SERIAL> install -r watchstudio/app/build/outputs/apk/release/app-release.apk
adb -s <WATCH_SERIAL> shell pm grant es.panipsys.watchstudio android.permission.health.READ_HEART_RATE
adb -s <WATCH_SERIAL> shell am start -n es.panipsys.watchstudio/.StudioActivity
```

---

## 4. Coding & Documentation Standards (`1wise` Netiquette)

Forks and contributions are welcome! To keep scripts and Android modules consistent across the `1wise` / `Disalter` ecosystem:
1. **Standard File Header:** Include `Timestamp` (`YYYY-MM-DD`), `Version` (`X.Y.Z`), and `Author & Credits: https://www.alawise.es/1-s`.
2. **Cross-App Variable Nomenclature:**
   * **Application Logic Variables:** Abbreviated Spanish (`mod_sel`, `frq_mhz`, `est_bio`, `aim_tol`, `alm_act`).
   * **System / Hardware / OS Variables:** Abbreviated Latin or Greek (`sys_sen`, `sys_vib`, `sys_wkl`, `chr_ts`, `chr_bio_ini`).
   * **Public Web / GET / API Parameters:** Abbreviated US English (`vw_mod`, `out_fmt`, `api_act`).
3. **Comments & Frontend Strings:** Strict US English, clear Linux-style explanations of *why* hardware or mathematical decisions were made, written to encourage learning and forks.
4. **CI Verification:** Every push to `main` and every pull request runs `.github/workflows/build.yml`, compiling all 4 apps, asserting zero `.dex` in the WFF `.aab`, and uploading downloadable CI build artifacts.
