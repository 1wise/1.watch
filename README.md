# 1 Watch · PanIpSys Dual-Time & Haptic Conditioning Suite (`v1.7.2`)

**Disalter (`disalter.com`) — Human Interface Device (HID) Division of `1wise.es`**
**Educational Open-Source Project · Cognitive Core & Credits:** [https://www.alawise.es/1-s](https://www.alawise.es/1-s)

* **Repository:** [https://github.com/1wise/1.watch](https://github.com/1wise/1.watch)
* **Official Release `v1.7.2`:** [https://github.com/1wise/1.watch/releases/tag/v1.7.2](https://github.com/1wise/1.watch/releases/tag/v1.7.2)
* **PanIpSys Time Specification:** [https://www.panipsys.es/al-tiempo/](https://www.panipsys.es/al-tiempo/)
* **Live Mirror & Checksums:** `time.1-s.es`

---

## 1. Educational Purpose & Project Overview

**1 Watch** is a four-application open-source educational suite built to study and experience **dual timebases** (Gregorian/UTC alongside the **PanIpSys `16/23/16/23` fractal calendar**) and **sensory cadence conditioning** (visual, PCM acoustic, optical strobe, and directional haptic feedback) across Wear OS watches, Android phones, and tablets.

Every component is deliberately engineered from first principles — zero third-party UI frameworks, zero telemetry, zero cloud dependencies, and crystal-clear Linux-style comments — so students, watchmakers, embedded developers, and forks can read the entire mathematics, rendering loop, and hardware timing pipeline directly from source.

### Documentation Library (`docs/`)

| Document | Topics Covered |
| :--- | :--- |
| [**`docs/TIME_MATHEMATICS.md`**](docs/TIME_MATHEMATICS.md) | PanIpSys epoch (`2020-06-22T00:00:00Z`), 4-year & 128-year leap rules, `49,836,032` `f6` ticks/day, exact `16×23` (`1.567407 Hz`) vs. Euclidean `365` (`1.554630 Hz`), and lossless 4-mode translator math |
| [**`docs/WEAROS_ENGINEERING.md`**](docs/WEAROS_ENGINEERING.md) | Pure zero-dex WFF v2 contract & Gradle `.dex` stripping, zero-GC `Choreographer` VSYNC rendering, `URGENT_AUDIO` `AudioTrack` thread, `WakeLock` >30s, API 36 `READ_HEART_RATE`, and adaptive SVG icon pipeline |
| [**`docs/CONDITIONING_MODES.md`**](docs/CONDITIONING_MODES.md) | All 5 operating modes (`BPM`, `CLASSIC`, `PANIPSYS`, `BIOFEEDBACK`, unlimited `AIM ±5 BPM`), diastolic `0.62` phase alignment, 3-tier calm haptics, Red Countdown Activation Alarm, and wellness scope |
| [**`docs/BUILDING_AND_FORKING.md`**](docs/BUILDING_AND_FORKING.md) | Reproducible builds for all 4 APKs & Play Store AABs, env-conditional keystore signing, GitHub Actions CI, and the `1wise` cross-app variable naming standard |

---

## 2. Suite Architecture & Release Manifest

<!-- BEGIN_RELEASE_MANIFEST -->
> **Release:** `v1.7.2` · **Updated:** `2026-12-17` · **Commit:** `0b42ea9` · **Target SDK:** Android 16 (API 36)

### Signed Release APKs (4 Targets)

| Target | Package ID | File | Size | SHA-256 (prefix) | Role |
| :--- | :--- | :--- | ---: | :--- | :--- |
| **Wear OS Watch Face (WFF v2)** | `es.panipsys.watchface` | `apk/1-watch-wearos-wff-v1.7.2.apk` | 192.9 KiB | `f41260bfa044` | Zero-dex XML watch face: dual UTC + PanIpSys dials, +50% dates/BPM, green/red toggles, Strobe Flash & Biofeedback |
| **Wear OS 1 Watch Pulse Studio (30s+)** | `es.panipsys.watchstudio` | `apk/1-watch-wearos-pulse-v1.7.2.apk` | 222.6 KiB | `ba94d32bc530` | Always-on VSYNC dial, 3s-hold Settings/Biofeedback, Bio Ramp, unlimited AIM (±5 BPM), Red Countdown Alarm, Hz/16/23 keyboards |
| **Android Mobile Observatory** | `es.panipsys.widget` | `apk/1-watch-mobile-v1.7.2.apk` | 131.6 KiB | `b484d5472cc0` | Live observatory, circular home widget, lossless 4-mode translator, PCM sound, haptic & optical/LED strobe |
| **Android Tablet Console** | `es.panipsys.widget` | `apk/1-watch-tablet-v1.7.2.apk` | 131.6 KiB | `61b082ab918e` | Large-format observatory, calibration deck & multi-scale reference display |

### Direct Offline Git Packs & Source Archives

| Pack | Web Path | Size | SHA-256 (prefix) | Contents |
| :--- | :--- | ---: | :--- | :--- |
| **Full Offline Suite Pack (.zip)** | `pack/1-watch-v1.7.2-suite-pack.zip` | 1.39 MiB | `0de7abc59841` | All 4 signed APKs + SHA256SUMS + LICENSE + complete offline Git bundle |
| **Offline Git Bundle (.bundle)** | `pack/1-watch-v1.7.2-git.bundle` | 890.0 KiB | `410ab1e59f82` | Complete repository history, branches & tags for air-gapped cloning |
| **Source Tarball (.tar.gz)** | `pack/1-watch-v1.7.2-source.tar.gz` | 917.1 KiB | `c57ec8382796` | Clean source tree snapshot at v1.7.2 (0b42ea9) |
| **Source Archive (.zip)** | `pack/1-watch-v1.7.2-source.zip` | 1005.4 KiB | `3dcc481fcca8` | Clean source tree snapshot at v1.7.2 (0b42ea9) |
<!-- END_RELEASE_MANIFEST -->

### Repository Layout

```text
1.watch/
├── wearos/                  # Pure Watch Face Format (WFF v2) XML watch face (0 .dex)
├── watchstudio/             # 1 Watch Pulse Studio: always-on VSYNC Wear OS companion (>30s)
├── widget/                  # Android Mobile (movil) & Tablet (tablet) observatory & widgets
├── web/                     # Static links2-friendly release page mirror
├── docs/                    # Educational manuals (math, Wear OS engineering, modes, builds)
├── apk/                     # Release APK checksums (SHA256SUMS.txt)
├── .github/workflows/       # GitHub Actions CI building all 4 modules & verifying 0 .dex AAB
├── LICENSE                  # Dual License: CC BY 4.0 (concept) + MIT (Android source code)
└── README.md                # This file
```

---

## 3. Core Capabilities

### Dual Timebases & Fractal Geometry
* **UTC Classic Layer:** Vertical digital clock (`HH / MM / SS`, green seconds), compact date (`YY / MM / DD`), 12-hour cardinal tick grid, and analog hour/minute/second hands.
* **PanIpSys Fractal Layer (`16/23/16/23`):** Anchored at **`2020-06-22T00:00:00Z` (`A01 / 01 / 01 · 00/00/00/00`)**. Divides the year into 4 seasons of 4 quarters (`23` days each, `1` day shorter in Q4, leap correction in 3 of 4 years plus the 128-year secular rule) and mirrors the same `16/23` fractal inside every 24-hour day using three concentric orbital glyphs (pentagram, square, triangle) over a 23-division outer ring.
* **Lossless 4-Mode Frequency Translator:** Converts seamlessly between **Hz (3 decimals, `0.001–40.000 Hz`)**, **BPM**, and **PanIpSys `f3/f4/f5/f6` (`16/23/16/23`)**, preserving the distinction between pure `16×23` (`1.567407 Hz` / `94.04 BPM`) and Euclidean `365`-step (`1.554630 Hz` / `93.28 BPM`).

### 1 Watch Pulse Studio — Touch Controls & Conditioning Modes
* **Borderless Intuitive Dial:** Zero frames or clutter around the dial.
  * **Hold 3 seconds on the upper half** (violet progress rim) → opens **Settings** (`Hz` and `16/23/16/23` keyboards, time zone, Rosary `/N`, layer checkboxes, `✕ Exit App`).
  * **Hold 3 seconds on the lower half** (pink progress rim) → opens **Biofeedback / AIM / Activation Alarm**.
* **5 Operating Modes:**
  1. **`BPM (Cardio)`** — Cadence synchronized to live optical heart-rate BPM (`0.62` diastolic phase offset).
  2. **`CLASSIC (Hz)`** — Precision quartz metronome from `0.001` to `40.000 Hz` with `±1 / ±0.1 / ±0.01 / ±0.001` steppers.
  3. **`PANIPSYS (16/23)`** — UTC-locked fractal cadence stepped directly on `f3(16) / f4(23) / f5(16) / f6(23)`.
  4. **`BIOFEEDBACK (Ramp)`** — Timed **Relax (`-5%` to `-20%`)** or **Activate (`+5%` to `+20%`)** ramp over `1–60` minutes with a growing green/amber progress arc and **3-tier directional haptics** (`12 ms` positive, `22 ms` neutral, `45 ms` opposite, `±2 BPM` hysteresis; Rosary `/23` disabled to prevent startles).
  5. **`AIM (±5 BPM ∞)`** — Unlimited-duration target zone mode with adjustable tolerance (**`±3` / `±5` / `±8` / `±10 BPM`**), one-tap presets (**`1s (60)`**, **`Pan 16×23`**, **`Pan 365`**), dual-scale fine adjustment in **Classic (Hz/BPM)** or **PanIpSys (`16/23`)**, and a continuous full-ring indicator.
* **Red Countdown Activation Alarm:** Programmable timer (`+1m`, `+5m`, `+15m`, `+30m`) or local clock time (`HH:MM`) displaying a shrinking **red countdown arc** on the dial. Uses `AlarmManager` + `AlarmReceiver` to wake the watch screen, deliver a gentle double-pulse signature, and start a 60-second progressive haptic activation ramp (`amp 60 → 220`).

> **Wellness & Educational Scope:** `1 Watch` and `1 Watch Pulse` are general-wellness cadence, timing, and sensory conditioning tools. Heart-rate readings come exclusively from Android's smoothed `Sensor.TYPE_HEART_RATE` average on-device, never leave the watch, and are **not** intended to diagnose, treat, cure, or monitor arrhythmias, murmurs, or any medical condition.

---

## 4. Quick Start, Offline Cloning & Verification

```bash
# Standard clone
git clone https://github.com/1wise/1.watch.git

# Air-gapped / offline clone from the downloaded Git bundle
git clone 1-watch-v1.7.2-git.bundle 1-watch

# Verify downloaded release APKs against SHA256SUMS.txt
sha256sum -c SHA256SUMS.txt
```

See [**`docs/BUILDING_AND_FORKING.md`**](docs/BUILDING_AND_FORKING.md) for Gradle build commands, Android 16 / Wear OS 6 ADB installation, and zero-dex AAB verification.

---

## 5. Dual License & Attribution

* **Concept & PanIpSys Time Architecture — Creative Commons Attribution 4.0 (CC BY 4.0):** Attribution is fulfilled by citing [https://www.panipsys.es/al-tiempo/](https://www.panipsys.es/al-tiempo/).
* **Android Mechanics & Source Code — MIT License:** Open for study, modification, and forks. Please preserve the repository & authorship reference [https://www.alawise.es/1-s](https://www.alawise.es/1-s) (see [`LICENSE`](LICENSE)).
