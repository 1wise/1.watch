// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.4.3
// Author & Credits: https://www.alawise.es/1-s
// Deterministic PanIpSys 128-year civil + 16/23 Euclidean fractal engine
// modeled after time.1-s.es UTC millisecond calculation (zero TZ mutation).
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
    // Reference Epoch T0: 2020-06-22T00:00:00Z -> A01 01/01 00:00:00:00
    private const val EPC_MS = 1_592_784_000_000L
    private const val DIA_MS = 86_400_000L
    private const val CIC_128 = 46_751L

    private val cfg_mes_com = intArrayOf(
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 23
    )
    private val cfg_mes_bis = intArrayOf(
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 22,
        23, 23, 23, 24
    )

    fun calcEst(chr_ts: Long): EstPan {
        // Compute civil date along the 128-year cycle (46,751 days) from UTC ms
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

        val tbl_mes = if (flg_bis) cfg_mes_bis else cfg_mes_com
        var mes_idx = 0
        while (mes_idx < 15 && dia_rem >= tbl_mes[mes_idx]) {
            dia_rem -= tbl_mes[mes_idx]
            mes_idx++
        }

        val ano_act = ano_idx + 1
        val mes_act = mes_idx + 1
        val dia_act = dia_rem + 1

        // Extract exact UTC time components directly from ms within the UTC day
        val ms_dia = Math.floorMod(chr_ts, DIA_MS)
        val seg_dia = (ms_dia / 1000L).toInt()
        val utc_hor = seg_dia / 3600
        val utc_min = (seg_dia % 3600) / 60
        val utc_seg = seg_dia % 60

        // Euclidean 16/23 intraday fractal (235/235/235/234 s per 939s block)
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

        // Integer-only f3_min and f4_seg matching the canonical Euclidean spec
        val f3_min = ((ms_f2 * 16L) / dur_f2).toInt()
        val f4_seg = ((((ms_f2 * 16L) % dur_f2) * 23L) / dur_f2).toInt()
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
