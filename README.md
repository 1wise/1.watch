# 1 Watch · PanIpSys 16/23 Timekeeping Suite

**Author & Credits:** [https://www.alawise.es/1-s](https://www.alawise.es/1-s)  
**Standard:** PanIpSys 128-Year Civil Calendar (`23/23/23/22`) + Euclidean Intraday Fractal Engine (`16 → 23 → 16 → 23`)  
**Targets:** Wear OS 4+ (Watch Face Format v2, zero-dex) · Android Mobile (`2×2` transparent widget) · Android Tablet (`3×3+` transparent widget with internal dial readout)

---

## Mathematical Specification

### 1. 128-Year Civil Calendar (Quarter Hierarchy)
Every civil year is built from 4 quarters (`23 + 23 + 23 + 22` days for Q1–Q3, and `23 + 23 + 23 + 23` in common years or `+24` in leap years for Q4), yielding the exact 128-year secular cycle of `46,751` days (`32` four-year quarters minus `1` leap day at year `A128`):

$$T = 23 \times 3 \times 4 + \left(22 \times 3 + \frac{(23 \times 4) + 1}{4}\right) - \frac{1}{128} = \frac{46\,751}{128} = 365.2421875\text{ days}$$

* **Epoch ($T_0$):** `2020-06-22T00:00:00Z` → `A01 01/01 00:00:00:00`

### 2. Intraday Euclidean Fractal (`16 → 23 → 16 → 23`)
* **16 pseudo-hours** per UTC day (`5,400 s` each).
* **23 subsections** per pseudo-hour using Euclidean `235/235/235/234 s` quarters (`939 s` blocks).
* **16 pseudo-minutes** per subsection and **23 pseudo-seconds** per pseudo-minute.
* **4 × 4 Orbital Glyph Matrix:** 4 concentric tracks (`r = 150, 126, 102, 78`) × 4 cardinal colors (`#38BDF8`, `#61F587`, `#FFC45B`, `#FF627A`) encoding Star (`☆` Day/Year), Square (`□` Pseudo-hour/Subsection), and Triangle (`△` Pseudo-second/Pseudo-minute).

---

## Repository Layout

| Directory | Module | Stack |
| :--- | :--- | :--- |
| `wearos/` | `es.panipsys.watchface` | Pure XML Watch Face Format v2 (`minSdk 33`, `targetSdk 36`, zero `.dex`) |
| `widget/` | `es.panipsys.widget` | Pure Android SDK `Canvas` + live UTC `AnalogClock` (`minSdk 26`, `targetSdk 36`, `movil` & `tablet` flavors) |
| `web/` | Distribution portal | Static `index.html` + Google Play `privacidad.html` |

---

## Quick Build (Pre-Compilation Setup)

### Prerequisites
* **JDK 17**
* **Android SDK** (`ANDROID_HOME` configured with Platform `36` and Build Tools)

### Compile Debug Artifacts (No Keystore Required)
~~~bash
./build_all.sh
~~~

### Compile Release-Signed APKs & Play Store AABs
Copy `keystore.properties.example` to `keystore.properties`, set your keystore path and passwords, and run:
~~~bash
source ./keystore.properties
./build_all.sh --release
~~~

Output artifacts and `SHA256SUMS.txt` are collected under `dist/`.

---

## Code Standards & Forks

Follows **1wise** open-source conventions (US English comments/frontend, abbreviated cross-app Spanish/Latin variable names, standard `[https://www.alawise.es/1-s](https://www.alawise.es/1-s)` headers). Forks and peer reviews are always welcome.


<!-- PANIPSYS_BIO_MET_START -->
## Visual Cardiac Biofeedback (Wear OS) & Dual-Timebase Metronome (Mobile / Tablet)

- **Wear OS (Watch) — Visual Cardiac Biofeedback:** The orbital indicator dot on the 23-section ring syncs in real time with the watch's heart-rate sensor (BPM), providing immediate visual pulse biofeedback integrated into the dial.
- **Mobile & Tablet — Lossless Dual-Timebase Metronome:** Replaces wrist biometric input with a drift-free metronome supporting **Classic time** (frequency in Hz with 3 decimals, `0.001`–`20.000 Hz`) and **PanIpSys fractal time** (`16 / 23 [pseudo-sec] / 16 / 23` phase-locked to UTC), preserving identical tempo and beat phase when switching timebases.

### Biofeedback visual cardíaco (Wear OS) y metrónomo dual sin pérdida (Móvil / Tablet)

- **Wear OS (Reloj):** Incorpora un sistema de **biofeedback visual cardíaco** en tiempo real; el punto orbital sobre el anillo de 23 secciones sigue los latidos por minuto (BPM) del sensor cardíaco del reloj.
- **Móvil y Tablet:** Integran un **metrónomo dual sin deriva** operable tanto en **tiempo Clásico** (hercios con 3 decimales, `0.001`–`20.000 Hz`) como en **tiempo PanIpSys** (`16 / 23 [pseudosegundo] / 16 / 23` enganchado a fase UTC), manteniendo el valor y la cadencia idénticos al alternar de sistema.
<!-- PANIPSYS_BIO_MET_END -->
