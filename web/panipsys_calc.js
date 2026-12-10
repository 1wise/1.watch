// =============================================================================
// Timestamp: 2026-12-10
// Version: 1.5.2
// Author & Credits: https://www.alawise.es/1-s
// Web PanIpSys calculator matching PanIpSysCore.kt (exact 4-quarter 365-step
// rule: 23,23,23,22 x3 + 23,23,23,23) fed by nowMs from time.1-s.es.
// =============================================================================
'use strict';

const EPC_MS_1S = 1592784000000;
const DIA_MS_1S = 86400000;
const CIC_128_1S = 46751;
const CRT_COM_1S = [23, 23, 23, 22, 23, 23, 23, 22, 23, 23, 23, 22, 23, 23, 23, 23];
const CRT_BIS_1S = [23, 23, 23, 22, 23, 23, 23, 22, 23, 23, 23, 22, 23, 23, 23, 24];

function calcPanIpSysFromMs(chr_ts) {
  const dia_epc = Math.floor((chr_ts - EPC_MS_1S) / DIA_MS_1S);
  let dia_rem = ((dia_epc % CIC_128_1S) + CIC_128_1S) % CIC_128_1S;
  let ano_idx = 0;
  let flg_bis = false;

  while (ano_idx < 128) {
    flg_bis = ((ano_idx + 1) % 4 === 0) && ((ano_idx + 1) !== 128);
    const dur_ano = flg_bis ? 366 : 365;
    if (dia_rem < dur_ano) break;
    dia_rem -= dur_ano;
    ano_idx++;
  }

  const tbl_mes = flg_bis ? CRT_BIS_1S : CRT_COM_1S;
  let mes_idx = 0;
  while (mes_idx < 15 && dia_rem >= tbl_mes[mes_idx]) {
    dia_rem -= tbl_mes[mes_idx];
    mes_idx++;
  }

  const ms_dia = ((chr_ts % DIA_MS_1S) + DIA_MS_1S) % DIA_MS_1S;
  const f1_hor = Math.floor(ms_dia / 5400000);
  const ms_f1 = ms_dia % 5400000;
  const seg_f1 = Math.floor(ms_f1 / 1000);

  const blq_f2 = Math.floor(seg_f1 / 939);
  const sub_blq = Math.min(3, Math.floor((seg_f1 % 939) / 235));
  const f2_sub = blq_f2 * 4 + sub_blq;

  const dur_f2 = (sub_blq === 3) ? 234000 : 235000;
  const ms_f2 = ms_f1 - (blq_f2 * 939 + sub_blq * 235) * 1000;

  let pas_rem = Math.min(364, Math.max(0, Math.floor((ms_f2 * 365) / dur_f2)));
  let f3_min = 0;
  while (f3_min < 15 && pas_rem >= CRT_COM_1S[f3_min]) {
    pas_rem -= CRT_COM_1S[f3_min];
    f3_min++;
  }
  const f4_seg = pas_rem;

  const p2 = n => String(n).padStart(2, '0');
  return {
    ano_act: ano_idx + 1,
    mes_act: mes_idx + 1,
    dia_act: dia_rem + 1,
    flg_d24: (dia_rem + 1) === 24,
    f1_hor,
    f2_sub,
    f3_min,
    f4_seg,
    fecha_str: `A${p2(ano_idx + 1)} ${p2(mes_idx + 1)}/${p2(dia_rem + 1)}`,
    fractal_str: `${p2(f1_hor)}:${p2(f2_sub)}:${p2(f3_min)}:${p2(f4_seg)}`
  };
}
