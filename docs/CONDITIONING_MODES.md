# Conditioning Modes, Haptic Vocabulary & Activation Alarm

> **Timestamp:** `2026-12-17` · **Version:** `1.7.2` · **Author & Credits:** [https://www.alawise.es/1-s](https://www.alawise.es/1-s)

`1 Watch Pulse` is designed as a quiet, screen-optional **sensory cadence instrument**. Every visual cue on the dial has a matching tactile signature on the wrist.

---

## 1. Gesture Map on the Borderless Dial

| Gesture | Visual Feedback | Result |
| :--- | :--- | :--- |
| **Hold 3 s on upper half** | Violet progress arc fills across top rim + `45 ms` confirmation tap | Opens **Settings** (`Hz` / `16/23` keyboards, TZ, Rosary `/N`, layers, Exit) |
| **Hold 3 s on lower half** | Pink progress arc fills across bottom rim + `45 ms` confirmation tap | Opens **Biofeedback / AIM / Activation Alarm** (stays on `AIM` if already active) |
| **Hardware Back** | — | Closes open overlay back to dial; exits app from dial |

---

## 2. The 5 Operating Modes

| Mode | Anchor | Time Limit | Rosary `/N` Accent | Use Case |
| :--- | :--- | :---: | :---: | :--- |
| **`BPM (Cardio)`** | Live smoothed optical BPM (`0.62` diastolic offset) | Unlimited | Active | Mirroring current cadence |
| **`CLASSIC (Hz)`** | Manual `0.001–40.000 Hz` (`1 mHz` steps) | Unlimited | Active | Metronome, calibration, breath/step pacing |
| **`PANIPSYS (16/23)`** | UTC-locked `f3/f4/f5/f6` fractal ticks | Unlimited | Active | Experiencing `16×23` fractal subdivisions |
| **`BIOFEEDBACK (Ramp)`** | Anchored real `bpm_ini` → `±5%..±20%` target | `1–60 min` | **Disabled** | Guided **Relax** (down-ramp) or **Activate** (up-ramp) |
| **`AIM (±5 BPM ∞)`** | Fixed target in Classic or PanIpSys scale | **Unlimited (`∞`)** | **Disabled** | Holding a chosen cadence zone without a timer |

---

## 3. Calm 3-Tier Directional Haptic Vocabulary (`BIOFEEDBACK` & `AIM`)

To keep conditioning comfortable and prevent any startle response, the `/23` Rosary accent is automatically turned off in both `BIOFEEDBACK` and `AIM`. Instead, every pulse communicates direction calmly:

| State | `BIOFEEDBACK` Condition (vs. `bpm_ini`) | `AIM` Condition (vs. target `±aim_tol`) | Haptic Pulse | Orbital Dot / Ring |
| :--- | :--- | :--- | :---: | :--- |
| **Positive `[✓]`** | Moved `>= 2 BPM` toward goal | Inside `±5 BPM` band (adjustable `±3/±5/±8/±10`) | **Brief & gentle** (`12 ms`, amp `85`) | **Green** |
| **Neutral `[=]` / `[↑↓]`** | Within `±2 BPM` hysteresis band (or sensor acquiring `?`) | Outside band, steady or approaching target | **Normal** (`22 ms`, amp `145`) | **Cyan / Teal** |
| **Opposite `[!]`** | Moved `>= 2 BPM` away from goal | Outside band and drifting `>= 1 BPM` further away | **Firmer** (`45 ms`, amp `235`) | **Pink** |

### Built-In `AIM` Presets
* **`1s (60)`** — Classic exact `1.000 Hz` (`60.0 BPM`).
* **`Pan 16×23`** — Exact pure PanIpSys pseudosecond `00/01/00/00` (`1.567407 Hz` / `94.04 BPM`).
* **`Pan 365`** — Euclidean `365`-step PanIpSys cadence (`1.555 Hz` / `93.3 BPM`).
* Both scales remain live-editable inside `AIM` via **`⌨ Hz (0.000)`**, **`⌨ 16/23/16/23`**, or **`Scale: Classic ↔ PanIpSys`**.

---

## 4. Red Countdown Activation Alarm

Located inside the lower-half panel (`⏰ ACTIVATION ALARM`):
* **Presets & Clock Input:** `+1m`, `+5m`, `+15m`, `+30m`, exact local clock **`⌨ HH:MM`**, and **`✕ Cancel`**.
* **Visual Cue:** Draws a shrinking **red countdown ring (`#FF334B`)** around the dial (`188f`, or nested at `180f` when Biofeedback/AIM is also running) plus a live `⏰ MM:SS` readout under `⚙`.
* **Wake Sequence:** At `00:00`, wakes the screen, plays a soft double-pulse signature (`35 ms – 80 ms – 35 ms`), switches automatically to **Activate**, and ramps haptic amplitude smoothly from `60` to `220` across the first `60` seconds before handing over to normal 3-tier guidance.

---

## 5. Wellness & Non-Medical Boundary

`Sensor.TYPE_HEART_RATE` returns a vendor-smoothed average BPM value — not raw ECG waveforms and not acoustic heart sounds. Any irregular sensation felt against a steady haptic pulse is perceptual contrast against the metronome, not arrhythmia or murmur detection. This software is strictly a general-wellness and educational timing instrument.

---

## 6. Mobile & Tablet Camera PPG PoC (`es.panipsys.widget`)

Phone and tablet builds (`ObservatorioActivity.kt` + `PpgCamSensor.java`) mirror the full Wear OS conditioning suite (`Biofeedback Ramp`, unlimited `AIM ±5 BPM`, and `Red Countdown Activation Alarm`) using pure **Camera2 fingertip Photoplethysmography (PPG)** as a proof-of-concept optical cadence input:

* **Optical Pipeline:** Captures low-resolution `YUV_420_888` frames at fixed ~30 fps, locks White Balance (`DAYLIGHT`), blends Green + Red reflection channels, and engages `CONTROL_AE_LOCK` after ~1.2 s of steady fingertip contact so Auto-Exposure stops suppressing the pulse waveform.
* **Auto-Torch (`OFF / AUTO / ON`):** Keeps the rear LED off whenever ambient light is sufficient, activates `FLASH_MODE_TORCH` with slight negative EV compensation only in dim conditions, backs off if saturated, and automatically yields the LED strobe while PPG is active. Tablets without a rear flash operate cleanly in ambient light.
* **Multi-Lens Camera Bars (e.g., Pixel 9 Pro):** On phones where the LED flash sits far from the primary wide lens, cover the primary lens (`cam0`) gently with the fingertip pad while letting LED light couple into the finger edge; live telemetry (`cam0 Y:.. Cr:.. G:.. AE:L`) in the bottom oscilloscope strip confirms contact and exposure lock.
