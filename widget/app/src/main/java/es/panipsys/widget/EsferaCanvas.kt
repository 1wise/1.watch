// =============================================================================
// Timestamp: 2026-12-10
// Version: 1.5.0
// Author & Credits: https://www.alawise.es/1-s
// Renders the PanIpSys observatory dial matching the Wear OS aesthetic:
// dark circular disc with radial scale, 4 orbital rings, leap Day 24 marker,
// and upper/lower internal readouts.
// =============================================================================
package es.panipsys.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

object EsferaCanvas {
    private val pal_col = intArrayOf(
        Color.parseColor("#38BDF8"), // Blue
        Color.parseColor("#61F587"), // Green
        Color.parseColor("#FFC45B"), // Yellow
        Color.parseColor("#FF627A")  // Coral Red
    )

    fun rndEsf(
        est_pan: EstPan,
        dim_px: Int = 512,
        ver_dat: Boolean = true,
        dib_agu: Boolean = false
    ): Bitmap {
        val bmp_esf = Bitmap.createBitmap(dim_px, dim_px, Bitmap.Config.ARGB_8888)
        val cnv_esf = Canvas(bmp_esf)
        cnv_esf.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        dibCnv(cnv_esf, est_pan, dim_px.toFloat(), dim_px / 2f, dim_px / 2f, ver_dat, dib_agu)
        return bmp_esf
    }

    fun dibCnv(
        cnv_esf: Canvas,
        est_pan: EstPan,
        dim_px: Float,
        cx: Float,
        cy: Float,
        ver_dat: Boolean,
        dib_agu: Boolean
    ) {
        val esc_f = dim_px / 450f
        val pnt = Paint(Paint.ANTI_ALIAS_FLAG)

        // 0. Wear OS circular dial disc (#090F13 -> #05080A)
        val rad_disc = 220f * esc_f
        val pnt_disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, rad_disc,
                intArrayOf(Color.parseColor("#0D1519"), Color.parseColor("#05080A")),
                floatArrayOf(0.0f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        cnv_esf.drawCircle(cx, cy, rad_disc, pnt_disc)

        // 1. Crosshairs & 4 dashed orbital tracks (r = 150, 126, 102, 78)
        pnt.style = Paint.Style.STROKE
        pnt.color = Color.parseColor("#66334155")
        pnt.strokeWidth = 1.1f * esc_f
        cnv_esf.drawLine(cx - 186f * esc_f, cy, cx + 186f * esc_f, cy, pnt)
        cnv_esf.drawLine(cx, cy - 186f * esc_f, cx, cy + 186f * esc_f, pnt)

        pnt.color = Color.parseColor("#88475569")
        pnt.pathEffect = DashPathEffect(floatArrayOf(2.5f * esc_f, 4f * esc_f), 0f)
        for (rad_orb in floatArrayOf(150f, 126f, 102f, 78f)) {
            cnv_esf.drawCircle(cx, cy, rad_orb * esc_f, pnt)
        }
        pnt.pathEffect = null

        // 2. Inner 16 perpendicular PanIpSys radial markers (r = 42..61)
        pnt.strokeCap = Paint.Cap.ROUND
        for (idx_16 in 0 until 16) {
            val ang_rad = Math.toRadians(idx_16 * 22.5 - 90.0)
            val es_card = (idx_16 % 4 == 0)
            val r_in = (if (es_card) 42f else 46f) * esc_f
            val r_out = (if (es_card) 61f else 57f) * esc_f
            pnt.strokeWidth = (if (es_card) 2.8f else 2.2f) * esc_f
            pnt.color = pal_col[idx_16 % 4]
            cnv_esf.drawLine(
                cx + r_in * cos(ang_rad).toFloat(),
                cy + r_in * sin(ang_rad).toFloat(),
                cx + r_out * cos(ang_rad).toFloat(),
                cy + r_out * sin(ang_rad).toFloat(),
                pnt
            )
        }

        // 3. Outer 23 perpendicular indigo markers (r = 183..196, #6366F1)
        pnt.color = Color.parseColor("#6366F1")
        pnt.strokeWidth = 2.6f * esc_f
        for (idx_23 in 0 until 23) {
            val ang_rad = Math.toRadians(idx_23 * (360.0 / 23.0) - 90.0)
            cnv_esf.drawLine(
                cx + 183f * esc_f * cos(ang_rad).toFloat(),
                cy + 183f * esc_f * sin(ang_rad).toFloat(),
                cx + 196f * esc_f * cos(ang_rad).toFloat(),
                cy + 196f * esc_f * sin(ang_rad).toFloat(),
                pnt
            )
        }

        // 4. 60 UTC markers + #7252DE outer ring
        for (idx_60 in 0 until 60) {
            val ang_rad = Math.toRadians(idx_60 * 6.0 - 90.0)
            val es_maj = (idx_60 % 5 == 0)
            pnt.color = if (es_maj) Color.parseColor("#F5F8FA") else Color.parseColor("#99CBD5E1")
            pnt.strokeWidth = (if (es_maj) 2.4f else 1.6f) * esc_f
            val r_in = (if (es_maj) 193f else 200f) * esc_f
            val r_out = 207f * esc_f
            cnv_esf.drawLine(
                cx + r_in * cos(ang_rad).toFloat(),
                cy + r_in * sin(ang_rad).toFloat(),
                cx + r_out * cos(ang_rad).toFloat(),
                cy + r_out * sin(ang_rad).toFloat(),
                pnt
            )
        }
        pnt.color = Color.parseColor("#7252DE")
        pnt.strokeWidth = 2.4f * esc_f
        cnv_esf.drawCircle(cx, cy, 216f * esc_f, pnt)

        // 5. Full Wear OS text stack inside upper & lower dial arcs
        if (ver_dat) {
            // Upper headers: UTC + COORDINATED UNIVERSAL TIME (native TextClock sits right below in widget)
            drwTxtInt(cnv_esf, "UTC", cx, cy - 118f * esc_f, 13.0f * esc_f, Color.parseColor("#C79CFF"), esc_f)
            drwTxtInt(cnv_esf, "COORDINATED UNIVERSAL TIME", cx, cy - 103f * esc_f, 7.5f * esc_f, Color.parseColor("#94A3B8"), esc_f)

            // Lower headers: PANIPSYS 16/23 + date/fractal line
            drwTxtInt(cnv_esf, "PANIPSYS · 16/23", cx, cy + 84f * esc_f, 8.0f * esc_f, Color.parseColor("#94A3B8"), esc_f)

            if (dib_agu) {
                val txt_utc = String.format(
                    Locale.US, "%02d:%02d:%02d UTC",
                    est_pan.utc_hor, est_pan.utc_min, est_pan.utc_seg
                )
                val txt_inf = String.format(
                    Locale.US, "A%02d %02d/%02d · %02d:%02d:%02d:%02d",
                    est_pan.ano_act, est_pan.mes_act, est_pan.dia_act,
                    est_pan.f1_hor, est_pan.f2_sub, est_pan.f3_min, est_pan.f4_seg
                )
                drwTxtInt(cnv_esf, txt_utc, cx, cy - 82f * esc_f, 15.0f * esc_f, Color.parseColor("#EEF2F1"), esc_f)
                drwTxtInt(cnv_esf, txt_inf, cx, cy + 102f * esc_f, 12.5f * esc_f, Color.parseColor("#D8B4FE"), esc_f)
            } else {
                val txt_pan = String.format(
                    Locale.US, "A%02d %02d/%02d · %02d:%02d",
                    est_pan.ano_act, est_pan.mes_act, est_pan.dia_act,
                    est_pan.f1_hor, est_pan.f2_sub
                )
                drwTxtInt(cnv_esf, txt_pan, cx, cy + 102f * esc_f, 13.0f * esc_f, Color.parseColor("#D8B4FE"), esc_f)
            }
        }

        // 6. PanIpSys Glyphs on 4 colors x 4 orbits (r = 150, 126, 102, 78)
        val orb_rads = floatArrayOf(150f, 126f, 102f, 78f)

        // Star (☆): Day (23 sections) + Year (4x4); leap Day 24 gets golden halo + dot
        val idx_ano = (est_pan.ano_act - 1) and 15
        val ang_est = Math.toRadians(((est_pan.dia_act - 1) % 23) * (360.0 / 23.0) - 90.0)
        val rad_est = orb_rads[idx_ano / 4] * esc_f
        val est_x = cx + rad_est * cos(ang_est).toFloat()
        val est_y = cy + rad_est * sin(ang_est).toFloat()
        if (est_pan.flg_d24) {
            val p_hal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.parseColor("#FDE047")
                strokeWidth = 2.0f * esc_f
            }
            cnv_esf.drawCircle(est_x, est_y, 13.5f * esc_f, p_hal)
            p_hal.style = Paint.Style.FILL
            cnv_esf.drawCircle(est_x, est_y, 2.8f * esc_f, p_hal)
        }
        drwEst(cnv_esf, est_x, est_y, 9.5f * esc_f, pal_col[idx_ano % 4], esc_f)

        // Square (□): Pseudo-hour (16 sections) + Subsection (4x4)
        val idx_sub = est_pan.f2_sub and 15
        val ang_cua = Math.toRadians(est_pan.f1_hor * 22.5 - 90.0)
        val rad_cua = orb_rads[idx_sub / 4] * esc_f
        pnt.color = pal_col[idx_sub % 4]
        pnt.strokeWidth = 2.0f * esc_f
        val qc_x = cx + rad_cua * cos(ang_cua).toFloat()
        val qc_y = cy + rad_cua * sin(ang_cua).toFloat()
        val med_c = 6.5f * esc_f
        cnv_esf.drawRect(qc_x - med_c, qc_y - med_c, qc_x + med_c, qc_y + med_c, pnt)

        // Triangle (△): animated by ViewFlipper in widget; full color/orbit in ObservatorioActivity
        if (dib_agu) {
            val idx_min = est_pan.f3_min and 15
            val ang_tri = Math.toRadians(est_pan.f4_seg * (360.0 / 23.0) - 90.0)
            val rad_tri = orb_rads[idx_min / 4] * esc_f
            drwTri(
                cnv_esf,
                cx + rad_tri * cos(ang_tri).toFloat(),
                cy + rad_tri * sin(ang_tri).toFloat(),
                8.0f * esc_f,
                pal_col[idx_min % 4],
                esc_f
            )
        }

        // 7. Live UTC hands when rendered inside ObservatorioActivity
        if (dib_agu) {
            val ang_hor = Math.toRadians(((est_pan.utc_hor % 12) + est_pan.utc_min / 60.0) * 30.0 - 90.0)
            val ang_min = Math.toRadians((est_pan.utc_min + est_pan.utc_seg / 60.0) * 6.0 - 90.0)
            val ang_seg = Math.toRadians(est_pan.utc_seg * 6.0 - 90.0)

            pnt.strokeCap = Paint.Cap.ROUND
            pnt.color = Color.WHITE
            pnt.strokeWidth = 6.0f * esc_f
            cnv_esf.drawLine(
                cx - 16f * esc_f * cos(ang_hor).toFloat(),
                cy - 16f * esc_f * sin(ang_hor).toFloat(),
                cx + 126f * esc_f * cos(ang_hor).toFloat(),
                cy + 126f * esc_f * sin(ang_hor).toFloat(),
                pnt
            )

            pnt.strokeWidth = 4.0f * esc_f
            cnv_esf.drawLine(
                cx - 18f * esc_f * cos(ang_min).toFloat(),
                cy - 18f * esc_f * sin(ang_min).toFloat(),
                cx + 171f * esc_f * cos(ang_min).toFloat(),
                cy + 171f * esc_f * sin(ang_min).toFloat(),
                pnt
            )

            pnt.color = Color.parseColor("#FF2B83")
            pnt.strokeWidth = 2.4f * esc_f
            cnv_esf.drawLine(
                cx - 26f * esc_f * cos(ang_seg).toFloat(),
                cy - 26f * esc_f * sin(ang_seg).toFloat(),
                cx + 189f * esc_f * cos(ang_seg).toFloat(),
                cy + 189f * esc_f * sin(ang_seg).toFloat(),
                pnt
            )

            pnt.style = Paint.Style.FILL
            pnt.color = Color.parseColor("#172025")
            cnv_esf.drawCircle(cx, cy, 9.0f * esc_f, pnt)
            pnt.color = Color.parseColor("#FF2B83")
            cnv_esf.drawCircle(cx, cy, 5.5f * esc_f, pnt)
        }
    }

    private fun drwTxtInt(cnv: Canvas, txt: String, px: Float, py: Float, tam: Float, col: Int, esc: Float) {
        val p_brd = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = tam
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * esc
            color = Color.parseColor("#D9060A0C")
        }
        val p_txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = tam
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            style = Paint.Style.FILL
            color = col
        }
        cnv.drawText(txt, px, py, p_brd)
        cnv.drawText(txt, px, py, p_txt)
    }

    private fun drwTri(cnv: Canvas, px: Float, py: Float, rad: Float, col: Int, esc: Float) {
        val pth = Path()
        for (i in 0 until 3) {
            val a = Math.toRadians(i * 120.0 - 90.0)
            val x = px + rad * cos(a).toFloat()
            val y = py + rad * sin(a).toFloat()
            if (i == 0) pth.moveTo(x, y) else pth.lineTo(x, y)
        }
        pth.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = col
            strokeWidth = 2.0f * esc
            strokeJoin = Paint.Join.ROUND
        }
        cnv.drawPath(pth, p)
    }

    private fun drwEst(cnv: Canvas, px: Float, py: Float, rad: Float, col: Int, esc: Float) {
        val pth = Path()
        val r_in = rad * 0.42f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) rad else r_in
            val a = Math.toRadians(i * 36.0 - 90.0)
            val x = px + r * cos(a).toFloat()
            val y = py + r * sin(a).toFloat()
            if (i == 0) pth.moveTo(x, y) else pth.lineTo(x, y)
        }
        pth.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = col
            strokeWidth = 1.8f * esc
            strokeJoin = Paint.Join.ROUND
        }
        cnv.drawPath(pth, p)
    }
}
