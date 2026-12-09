// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.0.0
// Author & Credits: https://www.alawise.es/1-s
// Pure PanIpSys astronomical/civil calendar (23/23/23/22, 128-year cycle) and
// Euclidean intraday fractal engine (16 -> 23 -> 16 -> 23) shared across apps.
// =============================================================================
package es.panipsys.widget

data class EstPan(
    val ano_act: Int,
    val mes_act: Int,
    val dia_act: Int,
    val f1_hor: Int,
    val f2_sub: Int,
    val f3_min: Int,
    val f4_seg: Int,
    val utc_hor: Int,
    val utc_min: Int,
    val utc_seg: Int
)

object PanIpSysCore {
    // Epoch T0 = 2020-06-22T00:00:00Z -> A01 01/01 00:00:00:00
    private const val epc_ms: Long = 1_592_784_000_000L

    fun calcEst(chr_ts: Long): EstPan {
        val dt_ms = chr_ts - epc_ms
        val dia_tot = Math.floorDiv(dt_ms, 86_400_000L)
        val ms_dia = Math.floorMod(dt_ms, 86_400_000L)

        // 1. Secular 128-year cycle (46,751 days = 32 four-year quarters - 1 day)
        val c_128 = Math.floorDiv(dia_tot, 46_751L)
        val d_128 = Math.floorMod(dia_tot, 46_751L)
        val b_4 = d_128 / 1_461L
        val d_4 = d_128 % 1_461L
        val y_4 = if (d_4 >= 1_095L) 3L else d_4 / 365L

        val ano_act = (c_128 * 128L + b_4 * 4L + y_4 + 1L).toInt()
        val dia_ano = (d_4 - y_4 * 365L).toInt()

        // 2. Four quarters per year: [23,23,23,22]*3 + [23,23,23,23|24]
        val q_idx = if (dia_ano >= 273) 3 else dia_ano / 91
        val rem_q = dia_ano - q_idx * 91
        val m_q = if (rem_q >= 69) 3 else rem_q / 23

        val mes_act = q_idx * 4 + m_q + 1
        val dia_act = rem_q - m_q * 23 + 1

        // 3. Intraday UTC reset: 16 pseudo-hours (5,400s) -> 23 Euclidean subsections (235/234s)
        val f1_hor = (ms_dia / 5_400_000L).toInt()
        val s_dia = (ms_dia / 1_000L).toInt()
        val s_ph = s_dia % 5_400
        val q_sub = s_ph / 939
        val rem_s = s_ph % 939
        val idx_q = if (rem_s >= 705) 3 else rem_s / 235

        val f2_sub = q_sub * 4 + idx_q
        val s_ini_f2 = q_sub * 939 + idx_q * 235
        val dur_f2_ms = (if (idx_q == 3) 234L else 235L) * 1_000L
        val ms_en_f2 = (ms_dia % 5_400_000L) - (s_ini_f2 * 1_000L)

        val f3_min = ((ms_en_f2 * 16L) / dur_f2_ms).toInt()
        val f4_seg = (((ms_en_f2 * 368L) % dur_f2_ms) / (dur_f2_ms / 23.0)).toInt()

        val utc_hor = ((chr_ts % 86_400_000L) / 3_600_000L).toInt()
        val utc_min = ((chr_ts % 3_600_000L) / 60_000L).toInt()
        val utc_seg = ((chr_ts % 60_000L) / 1_000L).toInt()

        return EstPan(
            ano_act = ano_act,
            mes_act = mes_act,
            dia_act = dia_act,
            f1_hor = f1_hor,
            f2_sub = f2_sub,
            f3_min = f3_min,
            f4_seg = f4_seg,
            utc_hor = utc_hor,
            utc_min = utc_min,
            utc_seg = utc_seg
        )
    }
}
