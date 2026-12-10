// =============================================================================
// Timestamp: 2026-12-10
// Version: 1.5.2
// Author & Credits: https://www.alawise.es/1-s
// Deterministic PanIpSys 128-year civil + 16/23 Euclidean fractal engine
// enforcing the exact 4-quarter distribution (23,23,23,22 x3 + 23,23,23,23 = 365)
// for both calendar months and intraday f3_min/f4_seg steps.
// =============================================================================
package es.panipsys.widget

data class EstPan(
    val ano_act: Int,
    val mes_act: Int,
    val dia_act: Int,
    val flg_d24: Boolean,
    val utc_hor: Int,
    val utc_min: Int,
    val utc_seg: Int,
    val f1_hor: Int,
    val f2_sub: Int,
    val f3_min: Int,
    val f4_seg: Int,
    val ms_nxt: Long
)

object PanIpSysCore {
    private const val EPC_MS = 1_592_784_000_000L
    private const val DIA_MS = 86_400_000L
    private const val CIC_128 = 46_751L
    private const val PAS_SUB = 365L

    // Exact 4-quarter table: 91 + 91 + 91 + 92 = 365
    private val cfg_crt_com = intArrayOf(
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 23
    )
    private val cfg_crt_bis = intArrayOf(
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 24
    )

    fun calcEst(chr_ts: Long): EstPan {
        // 1. Civil 128-year cycle (46,751 days)
        val dia_epc = Math.floorDiv(chr_ts - EPC_MS, DIA_MS)
        var dia_rem = Math.floorMod(dia_epc, CIC_128).toInt()
        var ano_idx = 0
        var flg_bis = false

        while (ano_idx < 128) {
            flg_bis = ((ano_idx + 1) % 4 == 0) && ((ano_idx + 1) != 128)
            val dur_ano = if (flg_bis) 366 else 365
            if (dia_rem < dur_ano) break
            dia_rem -= dur_ano
            ano_idx++
        }

        val tbl_mes = if (flg_bis) cfg_crt_bis else cfg_crt_com
        var mes_idx = 0
        while (mes_idx < 15 && dia_rem >= tbl_mes[mes_idx]) {
            dia_rem -= tbl_mes[mes_idx]
            mes_idx++
        }

        val ano_act = ano_idx + 1
        val mes_act = mes_idx + 1
        val dia_act = dia_rem + 1

        // 2. Pure UTC extraction
        val ms_dia = Math.floorMod(chr_ts, DIA_MS)
        val seg_dia = (ms_dia / 1000L).toInt()
        val utc_hor = seg_dia / 3600
        val utc_min = (seg_dia % 3600) / 60
        val utc_seg = seg_dia % 60

        // 3. Intraday fractal: 16 -> 23 (235/235/235/234 s) -> 4 quarters (365 steps)
        val f1_hor = (ms_dia / 5_400_000L).toInt()
        val ms_f1 = ms_dia % 5_400_000L
        val seg_f1 = (ms_f1 / 1000L).toInt()

        val blq_f2 = seg_f1 / 939
        val rem_f2 = seg_f1 % 939
        val sub_blq = minOf(3, rem_f2 / 235)
        val f2_sub = blq_f2 * 4 + sub_blq

        val dur_f2 = if (sub_blq == 3) 234_000L else 235_000L
        val ini_f2 = (blq_f2 * 939L + sub_blq * 235L) * 1000L
        val ms_f2 = ms_f1 - ini_f2

        // Map ms_f2 onto 365 steps respecting 23,23,23,22 / 23,23,23,23 quarters
        var pas_rem = ((ms_f2 * PAS_SUB) / dur_f2).toInt().coerceIn(0, 364)
        var f3_min = 0
        while (f3_min < 15 && pas_rem >= cfg_crt_com[f3_min]) {
            pas_rem -= cfg_crt_com[f3_min]
            f3_min++
        }
        val f4_seg = pas_rem
        val ms_nxt = maxOf(1000L, dur_f2 - ms_f2)

        return EstPan(
            ano_act = ano_act,
            mes_act = mes_act,
            dia_act = dia_act,
            flg_d24 = (dia_act == 24),
            utc_hor = utc_hor,
            utc_min = utc_min,
            utc_seg = utc_seg,
            f1_hor = f1_hor,
            f2_sub = f2_sub,
            f3_min = f3_min,
            f4_seg = f4_seg,
            ms_nxt = ms_nxt
        )
    }
}
