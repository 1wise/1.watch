// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.4.2
// Author & Credits: https://www.alawise.es/1-s
// Full-screen interactive PanIpSys observatory launched on widget tap.
// Renders smooth real-time motion while open and halts cleanly on pause.
// =============================================================================
package es.panipsys.widget

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.View

class ObservatorioActivity : Activity() {
    private lateinit var vis_esf: VisEsf

    override fun onCreate(bnd_est: Bundle?) {
        super.onCreate(bnd_est)
        vis_esf = VisEsf(this).apply {
            setOnClickListener { finish() }
        }
        setContentView(vis_esf)
    }

    override fun onResume() {
        super.onResume()
        vis_esf.act_viv = true
        vis_esf.postInvalidateOnAnimation()
    }

    override fun onPause() {
        vis_esf.act_viv = false
        super.onPause()
    }

    private class VisEsf(sys_ctx: Context) : View(sys_ctx) {
        var act_viv: Boolean = false

        override fun onDraw(cnv_vw: Canvas) {
            super.onDraw(cnv_vw)
            cnv_vw.drawColor(Color.parseColor("#060A0C"))
            val dim_min = minOf(width, height).toFloat() * 0.92f
            val est_pan = PanIpSysCore.calcEst(System.currentTimeMillis())
            EsferaCanvas.dibCnv(
                cnv_esf = cnv_vw,
                est_pan = est_pan,
                dim_px = dim_min,
                cx = width / 2f,
                cy = height / 2f,
                ver_dat = true,
                dib_agu = true
            )
            if (act_viv) {
                postInvalidateOnAnimation()
            }
        }
    }
}
