#!/usr/bin/env python3
# ==============================================================================
# Timestamp: 2026-12-09
# Version: 1.2.2
# Author & Credits: https://www.alawise.es/1-s
# Independent acceptance test suite verifying the closed-form WFF v2 PanIpSys
# civil calendar, intraday 16/23 subdivisions, and continuous heart-rate phase
# against the iterative reference specification.
# ==============================================================================

from datetime import datetime, timezone
import math

epc_ms = 1592784000000  # 2020-06-22T00:00:00Z


def dias_antes_de_ano(ano_comp: int) -> int:
    # Cumulative days before completed PanIpSys years (starting at A1 -> ano_comp=0)
    return 365 * ano_comp + (ano_comp // 4) - (ano_comp // 128)


def dias_mes(ano_num: int) -> list[int]:
    # Civil month lengths for PanIpSys year A1, A2, ...
    lst_mes = [23, 23, 23, 22] * 3 + [23, 23, 23, 23]
    if ano_num % 4 == 0 and ano_num % 128 != 0:
        lst_mes[-1] = 24
    return lst_mes


def calc_ref_iter(chr_ts: int) -> tuple[int, int, int, int, int, int, int]:
    # Iterative ground-truth solver from the audit specification
    dt_ms = chr_ts - epc_ms
    dia_tot = dt_ms // 86400000
    ms_dia = dt_ms % 86400000

    ano_comp = 0
    while dias_antes_de_ano(ano_comp + 1) <= dia_tot:
        ano_comp += 1
    ano_act = ano_comp + 1
    dia_ano = dia_tot - dias_antes_de_ano(ano_comp)

    lst_mes = dias_mes(ano_act)
    mes_idx = 0
    while dia_ano >= lst_mes[mes_idx]:
        dia_ano -= lst_mes[mes_idx]
        mes_idx += 1

    mes_act = mes_idx + 1
    dia_act = dia_ano + 1

    f1_hor = int(math.floor(ms_dia / 5400000.0))
    f2_sub = int(math.floor((ms_dia % 5400000.0) / (5400000.0 / 23.0)))
    f3_min = int(math.floor((ms_dia % (5400000.0 / 23.0)) / (5400000.0 / 368.0)))
    f4_seg = int(math.floor((ms_dia % (5400000.0 / 368.0)) / (5400000.0 / 8464.0)))
    return ano_act, mes_act, dia_act, f1_hor, f2_sub, f3_min, f4_seg


def calc_wff_cerrado(chr_ts: int) -> tuple[int, int, int, int, int, int, int]:
    # Closed-form arithmetic identical to watchface.xml expressions
    dt_ms = float(chr_ts - epc_ms)
    dia_tot = math.floor(dt_ms / 86400000.0)
    ms_dia = dt_ms % 86400000.0

    c_128 = math.floor(dia_tot / 46751.0)
    d_128 = dia_tot % 46751.0
    b_4 = math.floor(d_128 / 1461.0)
    d_4 = d_128 % 1461.0
    y_4 = 3.0 if d_4 >= 1095.0 else math.floor(d_4 / 365.0)

    ano_act = int(c_128 * 128.0 + b_4 * 4.0 + y_4 + 1)
    dia_ano = d_4 - y_4 * 365.0

    q_idx = 3.0 if dia_ano >= 273.0 else math.floor(dia_ano / 91.0)
    rem_q = dia_ano - q_idx * 91.0
    m_q = 3.0 if rem_q >= 69.0 else math.floor(rem_q / 23.0)

    mes_act = int(q_idx * 4.0 + m_q + 1)
    dia_act = int(rem_q - m_q * 23.0 + 1)

    f1_hor = int(math.floor(ms_dia / 5400000.0))
    f2_sub = int(math.floor((ms_dia % 5400000.0) / (5400000.0 / 23.0)))
    f3_min = int(math.floor((ms_dia % (5400000.0 / 23.0)) / (5400000.0 / 368.0)))
    f4_seg = int(math.floor((ms_dia % (5400000.0 / 368.0)) / (5400000.0 / 8464.0)))
    return ano_act, mes_act, dia_act, f1_hor, f2_sub, f3_min, f4_seg


def iso_a_ms(cad_iso: str) -> int:
    dt_obj = datetime.fromisoformat(cad_iso.replace("Z", "+00:00")).astimezone(timezone.utc)
    return int(round(dt_obj.timestamp() * 1000))


# Account for 2024-02-29 falling inside PanIpSys leap year A04 (2023-06-22..2024-06-21)
cas_pru = [
    ("P2.1 Epoch start", "2020-06-22T00:00:00Z", (1, 1, 1, 0, 0, 0, 0)),
    ("P2.2 First anniversary", "2021-06-22T00:00:00Z", (2, 1, 1, 0, 0, 0, 0)),
    ("P2.3a Leap A4 M16/D23", "2024-06-20T00:00:00Z", (4, 16, 23, 0, 0, 0, 0)),
    ("P2.3b Leap A4 M16/D24", "2024-06-21T00:00:00Z", (4, 16, 24, 0, 0, 0, 0)),
    ("P2.3c Transition A5 M1/D1", "2024-06-22T00:00:00Z", (5, 1, 1, 0, 0, 0, 0)),
    ("P2.4 Current date 2026-12-09", "2026-12-09T00:00:00Z", (7, 8, 11, 0, 0, 0, 0)),
    ("P2.5 Pre-midnight UTC", "2026-12-09T23:59:59.999Z", (7, 8, 11, 15, 22, 15, 22)),
    ("P2.5 Exact midnight UTC", "2026-12-10T00:00:00Z", (7, 8, 12, 0, 0, 0, 0)),
]

for lbl_cas, cad_iso, esp_tup in cas_pru:
    chr_ts = iso_a_ms(cad_iso)
    res_itr = calc_ref_iter(chr_ts)
    res_cer = calc_wff_cerrado(chr_ts)
    assert res_itr == esp_tup, f"{lbl_cas}: iterative {res_itr} != expected {esp_tup}"
    assert res_cer == esp_tup, f"{lbl_cas}: closed-form {res_cer} != expected {esp_tup}"
    print(f"[OK] {lbl_cas:28s} | {cad_iso:24s} -> A{res_cer[0]:02d} {res_cer[1]:02d}/{res_cer[2]:02d} "
          f"{res_cer[3]:02d}:{res_cer[4]:02d}:{res_cer[5]:02d}:{res_cer[6]:02d}")

# P2.7 Heart-rate phase continuity across minute boundary (:59.900 -> :00.100)
for bpm_val in (60.0, 85.0, 120.0):
    ts_ant = iso_a_ms("2026-12-09T11:21:59.900Z")
    ts_des = iso_a_ms("2026-12-09T11:22:00.100Z")
    fas_ant = ((ts_ant - epc_ms) * (bpm_val / 60000.0)) % 23.0
    fas_des = ((ts_des - epc_ms) * (bpm_val / 60000.0)) % 23.0
    dif_fas = (fas_des - fas_ant) % 23.0
    esp_dif = 0.200 * (bpm_val / 60.0)
    assert abs(dif_fas - esp_dif) < 1e-6, f"Phase jump at {bpm_val} BPM: {dif_fas} != {esp_dif}"
    print(f"[OK] P2.7 Heart-rate continuity @ {bpm_val:5.1f} BPM -> d_phase={dif_fas:.6f} steps/200ms")

# Check secular 128-year exception (A128 has 365 days, A129 starts on day 46751)
assert calc_wff_cerrado(epc_ms + 46750 * 86400000)[:3] == (128, 16, 23)
assert calc_wff_cerrado(epc_ms + 46751 * 86400000)[:3] == (129, 1, 1)
print("[OK] 128-year secular leap exception verified (A128 16/23 -> A129 01/01)")
