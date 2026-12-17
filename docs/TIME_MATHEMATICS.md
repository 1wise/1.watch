# PanIpSys Time Mathematics & Lossless Frequency Translation

> **Timestamp:** `2026-12-17` · **Version:** `1.7.2` · **Author & Credits:** [https://www.alawise.es/1-s](https://www.alawise.es/1-s)
> **Conceptual Reference:** [https://www.panipsys.es/al-tiempo/](https://www.panipsys.es/al-tiempo/)

This document explains the exact arithmetic implemented identically across `wearos/` (WFF XML expressions), `watchstudio/` (`StudioActivity.java`), and `widget/` (Mobile & Tablet observatory).

---

## 1. Epoch & Civil Calendar (`A / M / D`)

* **Epoch (`1/1/1 00:00:00 UTC`):** `2020-06-22T00:00:00Z` (`1_592_784_000_000 ms` Unix UTC).
* **Solar Structure:** Each year consists of **4 seasons** of **4 quarters** (`16` months/quarters per year):
  * Quarters 1–3 of every season have **23 days** (`3 × 23 = 69` days).
  * Quarter 4 of seasons 1–3 has **22 days** (`69 + 22 = 91` days per season; `3 × 91 = 273` days).
  * Season 4 has `92` days in normal years (`273 + 92 = 365` days) and `93` days in leap years (`366` days), following the 4-year cycle (`1461` days) with the 128-year secular leap omission (`365.2421875` days/year mean tropical match).

```text
d_epc = floorDiv(now_ms - 1_592_784_000_000, 86_400_000)
d_cyc = floorMod(d_epc, 1461)
year  = floorDiv(d_epc, 1461) * 4 + (3 if d_cyc >= 1095 else d_cyc // 365) + 1
d_yr  = (d_cyc - 1095) if d_cyc >= 1095 else (d_cyc % 365)
seas  = 3 if d_yr >= 273 else (d_yr // 91)
d_qtr = (d_yr - 273) if d_yr >= 273 else (d_yr % 91)
month = seas * 4 + (3 if d_qtr >= 69 else d_qtr // 23) + 1
day   = (d_qtr - 69 + 1) if d_qtr >= 69 else (d_qtr % 23 + 1)
```

---

## 2. Intraday Fractal Grid (`f1 / f2 / f3 / f4 / f5 / f6`)

The exact same `16 × 23` rhythm divides every 24-hour UTC day (`86,400,000 ms`):

| Level | Radix | Units per Day | Duration | Display Role |
| :--- | :---: | ---: | :--- | :--- |
| **`f1`** | `16` | `16` | `5,400,000 ms` (`90 min`) | Outer orbital ring (`4` color phases × `4` radii) |
| **`f2`** | `23` | `368` | `234,782.609 ms` (`3.913 min`) | Square glyph angle (`360° / 23`) |
| **`f3`** | `16` | `5,888` | `14,673.913 ms` | Triangle orbital radius & color |
| **`f4`** | `23` | `135,424` | `637.996 ms` (**`1.567407 Hz`**) | PanIpSys **pseudosecond** (`00/01/00/00`) |
| **`f5`** | `16` | `2,166,784` | `39.875 ms` | Fine sub-beat subdivision |
| **`f6`** | `23` | **`49,836,032`** | `1.733686 ms` | Finest discrete translator tick (`TOT_F6_DIA`) |

### Pure `16×23` vs. Euclidean `365`-Step Display Cadence

* **Pure `16×23` pseudosecond (`f4`):** `135,424 / 86,400 = 1.5674074... Hz` (`94.044 BPM`, `637.996 ms`). Used in the **`Pan 16×23`** preset (`pan_f3=0, pan_f4=1, pan_f5=0, pan_f6=0`).
* **Euclidean `365`-step intraday display (`f3/f4`):** Maps the `365`-day calendar geometry inside each `f2` interval (`368 × 365 = 134,320` steps/day → **`1.5546296... Hz`** / `93.278 BPM` / `643.240 ms`). Used in the **`Pan 365`** preset (`1.555 Hz`).

---

## 3. Lossless 4-Mode Translator Formulas

All timing modes convert cleanly through integer millihertz (`frq_mhz`, `1..40,000 mHz` = `0.001..40.000 Hz`, minimum period clamp `25.0 ms`) and total `f6` ticks (`tic_f6` in `1..49,836,031`):

```text
# PanIpSys (f3, f4, f5, f6) -> Period (ms) & Millihertz
tic_f6 = (((f3 * 23 + f4) * 16 + f5) * 23) + f6
per_ms = (tic_f6 * 86_400_000.0) / 49_836_032.0
frq_mhz = round(1_000_000.0 / per_ms)
bpm_eq  = 60_000.0 / per_ms

# Classic (frq_mhz) -> PanIpSys (f3, f4, f5, f6)
per_ms = 1_000_000.0 / frq_mhz
tic_f6 = clamp(round((per_ms * 49_836_032.0) / 86_400_000.0), 1, 49_836_031)
f6 = tic_f6 % 23;  tic_f6 //= 23
f5 = tic_f6 % 16;  tic_f6 //= 16
f4 = tic_f6 % 23;  tic_f6 //= 23
f3 = tic_f6 % 16
```

In **PanIpSys mode** (and **AIM mode** when PanIpSys scale is active), the scheduler computes `per_ms` directly from `tic_f6` rather than rounding through `frq_mhz`, preserving exact sub-millisecond phase alignment to UTC midnight.
