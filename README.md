# 1 Watch · v1.7.2

**Disalter (`disalter.com`) — HID Division of `1wise.es`**  
Author & Credits: [https://www.alawise.es/1-s](https://www.alawise.es/1-s)

## Suite Components (v1.7.2)

| Target | Package | APK | Role |
| :--- | :--- | :--- | :--- |
| **Wear OS Watch Face (WFF v2)** | `es.panipsys.watchface` | `apk/1-watch-wearos-wff-v1.7.2.apk` | Pure zero-dex circular dial, +50% dates/BPM, green/red layer toggles, Strobe Flash & calibrated Mode/Biofeedback |
| **Wear OS Pulse Studio (>30s)** | `es.panipsys.watchstudio` | `apk/1-watch-wearos-pulse-v1.7.2.apk` | Identical always-on circular dial with both live second hands (UTC + PanIpSys), keyboard Hz (3 dec) & `16/23/16/23`, PCM sound & haptic vibration |
| **Android Mobile** | `es.panipsys.widget` | `apk/1-watch-mobile-v1.7.2.apk` | Full-screen observatory, transparent circular widget, lossless 4-mode translator, PCM click, vibration & optical/LED strobe |
| **Android Tablet** | `es.panipsys.widget` | `apk/1-watch-tablet-v1.7.2.apk` | Large-format observatory & calibration console |

## Key Calibration & Biofeedback Features

* **Dual Timebases:** Pure UTC Classic (`HH:MM:SS`) alongside PanIpSys fractal time (`16/23/16/23` anchored to `2020-06-22T00:00:00Z`), distinguishing pure `16×23` (`1.567407 Hz`) and Euclidean `365`-step (`1.554630 Hz`) cadences.
* **Lossless Translator:** Direct entry in **Hz (3 decimals, `0.001–40.000 Hz`)**, **BPM**, or **PanIpSys (`16/23/16/23`)**, preserving the closest equivalent value and phase when switching systems.
* **Biofeedback Ramps:** Guided **Relax (`-5%`, `-10%`, `-15%`, `-20%`)** or **Activate (`+5%`, `+10%`, `+15%`, `+20%`)** over `X` minutes, aligned to the **diastolic peak (`0.62` phase)**.
* **Multifunctional Outputs:** 23-section orbital dot, Rosary accent counter, synthesized PCM click, haptic vibration, and optical/LED Strobe Flash.

## License

* **Concept & Time Architecture (Creative Commons CC BY 4.0):** Attribution is fulfilled by mentioning [https://www.panipsys.es/al-tiempo/](https://www.panipsys.es/al-tiempo/).
* **Android Mechanics & Source Code (MIT License):** Open for forks and reuse; keep the Git reference [https://www.alawise.es/1-s](https://www.alawise.es/1-s).
