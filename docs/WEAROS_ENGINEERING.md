# Wear OS & Android Engineering Notes

> **Timestamp:** `2026-12-17` · **Version:** `1.7.2` · **Author & Credits:** [https://www.alawise.es/1-s](https://www.alawise.es/1-s)

This guide documents the low-level Android 16 (API 36) and Wear OS 6 engineering solutions built into `1 Watch` so students and forks can avoid the sharpest platform pitfalls.

---

## 1. Zero-DEX Watch Face Format v2 (`wearos/`)

Google Play rejects any Wear OS Watch Face Format (WFF) bundle containing Dalvik bytecode (`.dex`). Even an XML-only Gradle module with zero `.java`/`.kt` sources can accidentally receive an empty `R`-class stub `classes.dex` from Android Gradle Plugin (AGP).

* **Enforcement:** `wearos/app/build.gradle.kts` hooks post-packaging to strip any residual `.dex` entries before signing, and `.github/workflows/build.yml` runs a Python `zipfile` assertion on every push:

```bash
python3 -c 'import zipfile, glob; f=glob.glob("app/build/outputs/bundle/release/*.aab")[0]; dex=[n for n in zipfile.ZipFile(f).namelist() if n.endswith(".dex")]; assert not dex, dex; print("[OK] 0 .dex in", f)'
```

* **Play Console Note:** Always disable Google Play's *Automatic Integrity Protection* for `es.panipsys.watchface`, as integrity wrappers inject code into `.aab` files and break the zero-dex WFF contract.

---

## 2. Rock-Steady Second Hands: VSYNC + Zero-Allocation `onDraw()`

On Wear OS, driving a watch dial with `Handler.postDelayed(..., 16)` while calling `Calendar.getInstance()`, `Color.parseColor()`, and `String.format()` inside `onDraw()` creates thousands of short-lived objects per second. ART garbage-collection pauses then cause visibly irregular second hands.

`StudioActivity.java` eliminates jitter completely via three rules:
1. **Hardware VSYNC:** `Choreographer.getInstance().postFrameCallback()` synchronizes every dial draw to the OLED refresh clock, pausing dial redraws whenever `pan_cfg` or `pan_bio` overlays are visible.
2. **Zero-GC Draw Path:** All colors are `static final int` constants, a single `Calendar` instance (`cal_utc`) is reused, two-digit strings come from a precomputed `DIG_2[100]` lookup table, and composite strings (`cad_bpm`, `cad_sub`, `cad_alm`) rebuild only when their underlying integer changes.
3. **Decoupled Metronome Thread:** Pulse scheduling runs on a dedicated `HandlerThread("pan_pul_thr", Process.THREAD_PRIORITY_URGENT_AUDIO)` anchored to monotonic `SystemClock.uptimeMillis()` (`postAtTime`) with two pre-allocated `AudioTrack.MODE_STATIC` buffers (`trk_nor`, `trk_acc`) replayed via `reloadStaticData()` — zero per-beat thread creation.

---

## 3. Staying Awake >30 Seconds & Preventing Accidental Exits

* **WakeLock + Window Flag:** Wear OS watch faces time out rapidly; `1 Watch Pulse` combines `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` with a non-reference-counted `SCREEN_BRIGHT_WAKE_LOCK | ON_AFTER_RELEASE` (capped at 60 minutes per acquisition, refreshed on touch, and released cleanly in `onPause()`/`onDestroy()`).
* **Swipe-to-Dismiss Guard:** `styles.xml` sets `android:windowSwipeToDismiss="false"` so scrolling inside Settings/Biofeedback or holding the dial for 3 seconds never accidentally closes the app. Users exit intentionally via `✕ Exit App` or hardware back.
* **Activity-Level Touch Capture:** The 3-second top/bottom hold gesture runs inside `Activity.dispatchTouchEvent()`, cancels cleanly on multi-touch/palm (`ACTION_POINTER_DOWN`) or drag `> 95 px`, and swallows the matching `ACTION_UP` (`flg_ign_up`) so lifting your finger never triggers a button inside the newly opened panel.

---

## 4. Android 16 (API 36) Heart-Rate Permission & Activation Alarm

* **Permission Split:** On `Build.VERSION.SDK_INT >= 36`, `Sensor.TYPE_HEART_RATE` requires `android.permission.health.READ_HEART_RATE` instead of legacy `BODY_SENSORS`. Both are declared in `AndroidManifest.xml`, `obtPrmCar()` selects the right runtime string per API level, `flg_prm_ped` prevents dialog flicker loops, and `SensorManager.SENSOR_DELAY_NORMAL` avoids `HIGH_SAMPLING_RATE_SENSORS` security exceptions.
* **Lock-Screen Wake Alarm:** `AlarmReceiver` acquires a brief `ACQUIRE_CAUSES_WAKEUP` lock and relaunches `StudioActivity` (`launchMode="singleTop"`, `showWhenLocked="true"`, `turnScreenOn="true"`). Scheduling uses `AlarmManager.setAlarmClock()` when `canScheduleExactAlarms()` is true and falls back gracefully to `setAndAllowWhileIdle()` without crashing on restricted devices.
