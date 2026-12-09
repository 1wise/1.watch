#!/usr/bin/env bash
# ==============================================================================
# Timestamp: 2026-12-09
# Version: 1.0.1
# Author & Credits: [https://www.alawise.es/1-s](https://www.alawise.es/1-s)
# Unified build helper for 1 Watch (Wear OS WFF v2 + Android Mobile/Tablet).
# Usage: ./build_all.sh [--release]
# ==============================================================================
set -euo pipefail

dir_rad="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
dir_dst="${dir_rad}/dist"
mod_rel=0

if [ "${1:-}" = "--release" ]; then
    mod_rel=1
fi

mkdir -p "$dir_dst"

if [ "$mod_rel" -eq 1 ]; then
    echo "[1/2] Building Wear OS release APK & zero-dex AAB..."
    (cd "${dir_rad}/wearos" && ./gradlew clean assembleRelease bundleRelease)
    cp -f "${dir_rad}"/wearos/app/build/outputs/apk/release/*.apk "${dir_dst}/1-watch-wearos.apk"
    cp -f "${dir_rad}"/wearos/app/build/outputs/bundle/release/*.aab "${dir_dst}/1-watch-wearos.aab"

    # Sanity-check BundleTool zero-dex rule before Play Store ever sees it
    python3 -c 'import zipfile, sys; dex=[n for n in zipfile.ZipFile(sys.argv[1]).namelist() if n.endswith(".dex")]; assert not dex, dex; print("[OK] Verified 0 .dex files in Wear OS AAB")' "${dir_dst}/1-watch-wearos.aab"

    echo "[2/2] Building Android Mobile & Tablet release APKs & AABs..."
    (cd "${dir_rad}/widget" && ./gradlew clean assembleMovilRelease assembleTabletRelease bundleMovilRelease bundleTabletRelease)
    cp -f "${dir_rad}"/widget/app/build/outputs/apk/movil/release/*.apk "${dir_dst}/1-watch-movil.apk"
    cp -f "${dir_rad}"/widget/app/build/outputs/bundle/movilRelease/*.aab "${dir_dst}/1-watch-movil.aab"
    cp -f "${dir_rad}"/widget/app/build/outputs/apk/tablet/release/*.apk "${dir_dst}/1-watch-tablet.apk"
    cp -f "${dir_rad}"/widget/app/build/outputs/bundle/tabletRelease/*.aab "${dir_dst}/1-watch-tablet.aab"
else
    echo "[1/2] Building Wear OS debug APK..."
    (cd "${dir_rad}/wearos" && ./gradlew assembleDebug)
    cp -f "${dir_rad}"/wearos/app/build/outputs/apk/debug/*.apk "${dir_dst}/1-watch-wearos-debug.apk"

    echo "[2/2] Building Android Mobile & Tablet debug APKs..."
    (cd "${dir_rad}/widget" && ./gradlew assembleMovilDebug assembleTabletDebug)
    cp -f "${dir_rad}"/widget/app/build/outputs/apk/movil/debug/*.apk "${dir_dst}/1-watch-movil-debug.apk"
    cp -f "${dir_rad}"/widget/app/build/outputs/apk/tablet/debug/*.apk "${dir_dst}/1-watch-tablet-debug.apk"
fi

(cd "$dir_dst" && sha256sum 1-watch-* > SHA256SUMS.txt)
echo "[DONE] Artifacts ready in ${dir_dst}:"
ls -lh "$dir_dst"
