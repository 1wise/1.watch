// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Circular transparent-exterior dial renderer for PanIpSys v1.7.2 with fine
// 16-ray radial star emblem reaching the innermost orbit (78f * esc), Classic
// & PanIpSys grids, glyphs, vertical clocks, inner dates, and 23-section dot.
// =============================================================================
package es.panipsys.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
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
        Color.parseColor("#5b57e6"), // Indigo-Blue
        Color.parseColor("#3dbb78"), // Green
        Color.parseColor("#eac445"), // Yellow
        Color.parseColor("#e45c67")  // Red
    )

    // PanIpSys 4-quarter color sequence across 16 radial rays (22.5 deg steps)
    private val col_ray_16 = intArrayOf(
        Color.parseColor("#5b57e6"),
        Color.parseColor("#3dbb78"),
        Color.parseColor("#eac445"),
        Color.parseColor("#e45c67")
    )

    fun rndBmp(chr_ts: Long, dim_px: Int, cfg: CfgCap, met: MetronomoEng, es_wgt: Boolean = false): Bitmap {
        val bmp = Bitmap.createBitmap(dim_px, dim_px, Bitmap.Config.ARGB_8888)
        val cnv = Canvas(bmp)
        dibEsf(cnv, chr_ts, cfg, met, es_wgt)
        return bmp
    }

    fun dibEsf(cnv: Canvas, chr_ts: Long, cfg: CfgCap, met: MetronomoEng, es_wgt: Boolean = false) {
        val w = cnv.width.toFloat()
        val h = cnv.height.toFloat()
        val tam = min(w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val esc = tam / 450f

        // Keep areas outside the circular dial transparent
        cnv.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val rad_esf = 220f * esc
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, rad_esf,
                intArrayOf(Color.parseColor("#0D171E"), Color.parseColor("#060A0E")),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        cnv.drawCircle(cx, cy, rad_esf, pnt)
        pnt.shader = null

        // Clip all dial contents strictly inside the circular face
        val pth_cir = Path().apply {
            addCircle(cx, cy, rad_esf, Path.Direction.CW)
        }
        cnv.save()
        cnv.clipPath(pth_cir)

        // Subtle circular rim border
        pnt.style = Paint.Style.STROKE
        pnt.strokeWidth = 2.0f * esc
        pnt.color = Color.parseColor("#283945")
        cnv.drawCircle(cx, cy, rad_esf - 1.0f * esc, pnt)

        val est = PanIpSysCore.calcEst(chr_ts)

        // 1. Fine 16-ray radial star reaching only up to the innermost orbit (78f * esc)
        drwEstRad16(cnv, cx, cy, 14f * esc, 78f * esc, 1.2f * esc)

        // 2. PanIpSys orbital grid (4 orbits + 23 radial ticks)
        if (cfg.pan_grd) {
            pnt.style = Paint.Style.STROKE
            pnt.strokeWidth = 1.2f * esc
            pnt.color = Color.parseColor("#354B59")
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

        // 3. Classic 12-hour outer tick grid
        if (cfg.cla_grd) {
            pnt.style = Paint.Style.STROKE
            for (k in 0 until 12) {
                val ang = (k * 30.0 - 90.0) * PI / 180.0
                val maj = (k % 3 == 0)
                pnt.color = if (maj) Color.parseColor("#EEF2F1") else Color.parseColor("#8899A0")
                pnt.strokeWidth = (if (maj) 2.6f else 1.6f) * esc
                val r1 = (if (maj) 196f else 202f) * esc
                val r2 = 214f * esc
                cnv.drawLine(
                    cx + (r1 * cos(ang)).toFloat(), cy + (r1 * sin(ang)).toFloat(),
                    cx + (r2 * cos(ang)).toFloat(), cy + (r2 * sin(ang)).toFloat(),
                    pnt
                )
            }
        }

        // 4. PanIpSys Analog Glyphs (Star=Day/Year, Square=f2/f1, Triangle=f4/f3)
        if (cfg.pan_ana) {
            val yr_idx = (est.ano_act - 1) % 16
            drwGlf(cnv, cx, cy, (est.dia_act - 1) * (360.0 / 23.0), (150f - (yr_idx / 4) * 24f) * esc, col_orb[yr_idx % 4], 9f * esc, 0)
            drwGlf(cnv, cx, cy, est.f2_sub * (360.0 / 23.0), (150f - (est.f1_hor / 4) * 24f) * esc, col_orb[est.f1_hor % 4], 8f * esc, 1)
            if (!es_wgt) drwGlf(cnv, cx, cy, est.f4_seg * (360.0 / 23.0), (150f - (est.f3_min / 4) * 24f) * esc, col_orb[est.f3_min % 4], 8f * esc, 2)
        }

        // 5. Blue BPM Metronome Dot jumping across 23 sections
        if (cfg.bpm_dot) {
            val ang = (met.idx_sec * (360.0 / 23.0) - 90.0) * PI / 180.0
            val r_dot = 180f * esc
            val dx = cx + (r_dot * cos(ang)).toFloat()
            val dy = cy + (r_dot * sin(ang)).toFloat()
            val age = (chr_ts - met.chr_ult).coerceIn(0L, 400L)
            val bst = if (met.flg_acc && age < 220L) 1.55f else 1.0f

            pnt.style = Paint.Style.FILL
            pnt.color = if (met.flg_acc) Color.parseColor("#eac445") else Color.parseColor("#5b57e6")
            cnv.drawCircle(dx, dy, 6.5f * esc * bst, pnt)
        }

        // 6. Classic Digital Column (left) + Inner Vertical Date
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = chr_ts + cfg.tz_off * 3_600_000L
        val h_tz = cal.get(Calendar.HOUR_OF_DAY)
        val m_tz = cal.get(Calendar.MINUTE)
        val s_tz = cal.get(Calendar.SECOND)

        if (cfg.cla_dig) {
            drwTxt(cnv, String.format(Locale.US, "%02d", h_tz), cx - 144f * esc, cy - 42f * esc, 38f * esc, "#EEF2F1")
            drwTxt(cnv, String.format(Locale.US, "%02d", m_tz), cx - 144f * esc, cy + 10f * esc, 38f * esc, "#EEF2F1")
            drwTxt(cnv, String.format(Locale.US, "%02d", s_tz), cx - 144f * esc, cy + 62f * esc, 38f * esc, "#3dbb78")

            drwTxt(cnv, String.format(Locale.US, "%02d", cal.get(Calendar.YEAR) % 100), cx - 82f * esc, cy - 28f * esc, 15f * esc, "#A6AFB0")
            drwTxt(cnv, String.format(Locale.US, "%02d", cal.get(Calendar.MONTH) + 1), cx - 82f * esc, cy + 0f * esc, 15f * esc, "#A6AFB0")
            drwTxt(cnv, String.format(Locale.US, "%02d", cal.get(Calendar.DAY_OF_MONTH)), cx - 82f * esc, cy + 28f * esc, 15f * esc, "#5b57e6")
        }

        // 7. PanIpSys Digital Column (right) + Inner Vertical Date
        if (cfg.pan_dig) {
            drwTxt(cnv, String.format(Locale.US, "A%02d", est.ano_act), cx + 82f * esc, cy - 28f * esc, 15f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.mes_act), cx + 82f * esc, cy + 0f * esc, 15f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.dia_act), cx + 82f * esc, cy + 28f * esc, 15f * esc, "#eac445")

            drwTxt(cnv, String.format(Locale.US, "%02d", est.f1_hor), cx + 144f * esc, cy - 58f * esc, 32f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.f2_sub), cx + 144f * esc, cy - 14f * esc, 32f * esc, "#C79CFF")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.f3_min), cx + 144f * esc, cy + 30f * esc, 32f * esc, "#D8B4FE")
            drwTxt(cnv, String.format(Locale.US, "%02d", est.f4_seg), cx + 144f * esc, cy + 74f * esc, 32f * esc, "#3dbb78")
        }

        // 8. Classic Analog Hands (TZ-aware)
        if (cfg.cla_ana && !es_wgt) {
            val a_h = (((h_tz % 12) + m_tz / 60.0) * 30.0 - 90.0) * PI / 180.0
            val a_m = ((m_tz + s_tz / 60.0) * 6.0 - 90.0) * PI / 180.0
            val a_s = (s_tz * 6.0 - 90.0) * PI / 180.0

            drwMan(cnv, cx, cy, a_h, 94f * esc, 4.2f * esc, "#EEF2F1")
            drwMan(cnv, cx, cy, a_m, 140f * esc, 2.8f * esc, "#EEF2F1")
            drwMan(cnv, cx, cy, a_s, 168f * esc, 1.5f * esc, "#3dbb78")
        }

        // Center hub dot
        pnt.style = Paint.Style.FILL
        pnt.color = Color.parseColor("#EEF2F1")
        cnv.drawCircle(cx, cy, 4.5f * esc, pnt)

        cnv.restore()
    
        // Optical circular strobe aligned to diastolic pulse cue (never baked into widget bitmap)
        if (!es_wgt && cfg.bpm_str && met.chr_ult > 0L && (chr_ts - met.chr_ult) in 0L..42L) {
            val str_cx = cnv.width / 2f
            val str_cy = cnv.height / 2f
            val str_esc = minOf(cnv.width, cnv.height) / 450f
            val p_str = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = if (met.flg_acc) Color.parseColor("#E6FF627A") else Color.parseColor("#E6EEF2F1")
                strokeWidth = 7.0f * str_esc
            }
            cnv.drawCircle(str_cx, str_cy, 212f * str_esc, p_str)
        }
    }

    // Fine 16-ray radial star emblem reaching only up to the innermost orbit (78f * esc)
    private fun drwEstRad16(cnv: Canvas, cx: Float, cy: Float, r_in: Float, r_out: Float, grs: Float) {
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = grs
            strokeCap = Paint.Cap.ROUND
            alpha = 215
        }
        for (i in 0 until 16) {
            val ang = (i * 22.5 - 90.0) * PI / 180.0
            pnt.color = col_ray_16[i % 4]
            cnv.drawLine(
                cx + (r_in * cos(ang)).toFloat(),
                cy + (r_in * sin(ang)).toFloat(),
                cx + (r_out * cos(ang)).toFloat(),
                cy + (r_out * sin(ang)).toFloat(),
                pnt
            )
        }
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
