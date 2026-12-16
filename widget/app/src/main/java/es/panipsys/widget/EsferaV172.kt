// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Full v1.7.2 vector renderer for mobile & tablet: Classic & PanIpSys grids,
// analog glyphs (Square on f2/23 with f1 orbit/color), +50% vertical clocks,
// inner vertical dates, and the blue BPM metronome dot stepping 23 sections.
// =============================================================================
package es.panipsys.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object EsferaV172 {
    private val col_orb = intArrayOf(
        Color.parseColor("#38BDF8"), // Blue
        Color.parseColor("#61F587"), // Green
        Color.parseColor("#FFC45B"), // Yellow
        Color.parseColor("#FF627A")  // Red
    )

    fun dibEsf(cnv: Canvas, chr_ts: Long, cfg: CfgCap, met: MetronomoEng) {
        val w = cnv.width.toFloat()
        val h = cnv.height.toFloat()
        val tam = min(w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val esc = tam / 450f

        cnv.drawColor(Color.parseColor("#080D11"))
        val est = PanIpSysCore.calcEst(chr_ts)

        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. PanIpSys orbital grid (4 orbits + 23 radial ticks)
        if (cfg.pan_grd) {
            pnt.style = Paint.Style.STROKE
            pnt.strokeWidth = 1.2f * esc
            pnt.color = Color.parseColor("#2A3B47")
            for (i in 0 until 4) {
                val rad = (150f - i * 24f) * esc
                cnv.drawCircle(cx, cy, rad, pnt)
            }
            for (k in 0 until 23) {
                val ang = (k * (360.0 / 23.0) - 90.0) * PI / 180.0
                val r1 = 154f * esc
                val r2 = 166f * esc
                cnv.drawLine(
                    cx + (r1 * cos(ang)).toFloat(), cy + (r1 * sin(ang)).toFloat(),
                    cx + (r2 * cos(ang)).toFloat(), cy + (r2 * sin(ang)).toFloat(),
                    pnt
                )
            }
        }

        // 2. Classic 12-hour outer tick grid
        if (cfg.cla_grd) {
            pnt.style = Paint.Style.STROKE
            for (k in 0 until 12) {
                val ang = (k * 30.0 - 90.0) * PI / 180.0
                val maj = (k % 3 == 0)
                pnt.color = if (maj) Color.parseColor("#EEF2F1") else Color.parseColor("#8899A0")
                pnt.strokeWidth = (if (maj) 2.6f else 1.6f) * esc
                val r1 = (if (maj) 202f else 208f) * esc
                val r2 = 218f * esc
                cnv.drawLine(
                    cx + (r1 * cos(ang)).toFloat(), cy + (r1 * sin(ang)).toFloat(),
                    cx + (r2 * cos(ang)).toFloat(), cy + (r2 * sin(ang)).toFloat(),
                    pnt
                )
            }
        }

        // 3. PanIpSys Analog Glyphs (Star=Day/Year, Square=f2/f1, Triangle=f4/f3)
        if (cfg.pan_ana) {
            // Star (day 1..23 angle, year 1..16 orbit/color)
            val yr_idx = (est.ano_act - 1) % 16
            drwGlf(cnv, cx, cy, (est.dia_act - 1) * (360.0 / 23.0), (150f - (yr_idx / 4) * 24f) * esc, col_orb[yr_idx % 4], 9f * esc, 0)
            // Square (f2 0..22 angle, f1 0..15 orbit/color)
            drwGlf(cnv, cx, cy, est.f2_sub * (360.0 / 23.0), (150f - (est.f1_hor / 4) * 24f) * esc, col_orb[est.f1_hor % 4], 8f * esc, 1)
            // Triangle (f4 0..22 angle, f3 0..15 orbit/color)
            drwGlf(cnv, cx, cy, est.f4_seg * (360.0 / 23.0), (150f - (est.f3_min / 4) * 24f) * esc, col_orb[est.f3_min % 4], 8f * esc, 2)
        }

        // 4. Blue BPM Metronome Dot jumping across 23 sections (glows on Rosary accent)
        if (cfg.bpm_dot) {
            val ang = (met.idx_sec * (360.0 / 23.0) - 90.0) * PI / 180.0
            val r_dot = 184f * esc
            val dx = cx + (r_dot * cos(ang)).toFloat()
            val dy = cy + (r_dot * sin(ang)).toFloat()
            val age = (chr_ts - met.chr_ult).coerceIn(0L, 400L)
            val bst = if (met.flg_acc && age < 220L) 1.55f else 1.0f

            pnt.style = Paint.Style.FILL
            pnt.color = if (met.flg_acc) Color.parseColor("#FFC45B") else Color.parseColor("#38BDF8")
            cnv.drawCircle(dx, dy, 6.5f * esc * bst, pnt)
        }

        // 5. Classic Digital Column (left) + Inner Vertical Date
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = chr_ts + cfg.tz_off * 3_600_000L
        val h_tz = cal.get(Calendar.HOUR_OF_DAY)
        val m_tz = cal.get(Calendar.MINUTE)
        val s_tz = cal.get(Calendar.SECOND)

        if (cfg.cla_dig) {
            drwTxt(cnv, String.format(Locale.US, "%02d", h_tz), cx - 148f * esc, cy - 42f * esc, 42f * esc, "#EEF2F1")
            drwTxt(cnv, String.format(Locale.US, "%02d", m_tz), cx - 148f * esc, cy + 12f * esc, 42f * esc, "#EEF2F1")
            drwTxt(cnv, String.format(Locale.US, "%02d", s_tz), cx - 148f * esc, cy + 66f * esc, 42f * esc, "#61F587")

            // Inner vertical date (YY / MM / DD)
            drwTxt(cnv, String.format(Locale.US, "%02d", cal.get(Calendar.YEAR) % 100), cx - 78f * esc, cy - 30f * esc, 16f * esc, "#A6AFB0")
            drwTxt(cnv, String.format(Locale.US, "%02d", cal.get(Calendar.MONTH) + 1), cx - 78f * esc, cy + 0f * esc, 16f * esc, "#A6AFB0")
            drwTxt(cnv, String.format(Locale.US, "%02d", cal.get(Calendar.DAY_OF_MONTH)), cx - 78f * esc, cy + 30f * esc, 16f * esc, "#38BDF8")
        }

        // 6. PanIpSys Digital Column (right) + Inner Vertical Date
        if (cfg.pan_dig) {
            drwTxt(cnv, String.format(Locale.US, "A%02d", est.ano_act), cx + 78f * esc, cy - 30f * esc, 16f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.mes_act), cx + 78f * esc, cy + 0f * esc, 16f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.dia_act), cx + 78f * esc, cy + 30f * esc, 16f * esc, "#FFC45B")

            drwTxt(cnv, String.format(Locale.US, "%02d", est.f1_hor), cx + 148f * esc, cy - 58f * esc, 36f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.f2_sub), cx + 148f * esc, cy - 12f * esc, 36f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.f3_min), cx + 148f * esc, cy + 34f * esc, 36f * esc, "#D8B4FE")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.f4_seg), cx + 148f * esc, cy + 80f * esc, 36f * esc, "#61F587")
        }

        // 7. Classic Analog Hands (TZ-aware)
        if (cfg.cla_ana) {
            val a_h = (((h_tz % 12) + m_tz / 60.0) * 30.0 - 90.0) * PI / 180.0
            val a_m = ((m_tz + s_tz / 60.0) * 6.0 - 90.0) * PI / 180.0
            val a_s = (s_tz * 6.0 - 90.0) * PI / 180.0

            drwMan(cnv, cx, cy, a_h, 96f * esc, 4.5f * esc, "#EEF2F1")
            drwMan(cnv, cx, cy, a_m, 146f * esc, 3.0f * esc, "#EEF2F1")
            drwMan(cnv, cx, cy, a_s, 174f * esc, 1.6f * esc, "#61F587")
        }

        // Center hub dot
        pnt.style = Paint.Style.FILL
        pnt.color = Color.parseColor("#EEF2F1")
        cnv.drawCircle(cx, cy, 4.5f * esc, pnt)
    }

    private fun drwMan(cnv: Canvas, cx: Float, cy: Float, ang: Double, len: Float, grs: Float, hex: String) {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = Color.parseColor(hex)
        pnt.strokeWidth = grs
        pnt.strokeCap = Paint.Cap.ROUND
        cnv.drawLine(cx, cy, cx + (len * cos(ang)).toFloat(), cy + (len * sin(ang)).toFloat(), pnt)
    }

    private fun drwTxt(cnv: Canvas, txt: String, px: Float, py: Float, tam: Float, hex: String) {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = Color.parseColor(hex)
        pnt.textSize = tam
        pnt.textAlign = Paint.Align.CENTER
        pnt.typeface = Typeface.MONOSPACE
        val fm = pnt.fontMetrics
        cnv.drawText(txt, px, py - (fm.ascent + fm.descent) * 0.5f, pnt)
    }

    private fun drwGlf(cnv: Canvas, cx: Float, cy: Float, deg: Double, rad: Float, col: Int, sz: Float, tip: Int) {
        val ang = (deg - 90.0) * PI / 180.0
        val px = cx + (rad * cos(ang)).toFloat()
        val py = cy + (rad * sin(ang)).toFloat()
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)
        pnt.color = col
        pnt.style = Paint.Style.STROKE
        pnt.strokeWidth = sz * 0.24f

        when (tip) {
            1 -> cnv.drawRect(px - sz, py - sz, px + sz, py + sz, pnt)
            2 -> {
                val pth = Path()
                pth.moveTo(px, py - sz)
                pth.lineTo(px + sz, py + sz)
                pth.lineTo(px - sz, py + sz)
                pth.close()
                cnv.drawPath(pth, pnt)
            }
            else -> cnv.drawCircle(px, py, sz, pnt)
        }
    }
}
