// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Full-screen mobile/tablet Observatory with 3-layer programmable BPM metronome,
// granular layer checkboxes, TZ selector, Tap Tempo, and Rosary cycle tapper.
// =============================================================================
package es.panipsys.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class ObservatorioActivity : Activity() {
    private lateinit var cfg_act: CfgCap
    private lateinit var met_eng: MetronomoEng
    private lateinit var vis_esf: VistaEsf
    private val hnd_ui = Handler(Looper.getMainLooper())
    private var chr_sig_pul = 0L

    private val run_frm = object : Runnable {
        override fun run() {
            val aho = System.currentTimeMillis()
            if (cfg_act.met_act) {
                val int_ms = (60_000L / cfg_act.bpm_met.coerceIn(20, 300))
                if (chr_sig_pul == 0L) {
                    chr_sig_pul = aho + int_ms
                } else if (aho >= chr_sig_pul) {
                    met_eng.dspPul(cfg_act, aho)
                    chr_sig_pul = aho + int_ms
                }
            }
            vis_esf.invalidate()
            hnd_ui.postDelayed(this, 33L) // ~30 fps smooth dial + dot
        }
    }

    override fun onCreate(bnd_est: Bundle?) {
        super.onCreate(bnd_est)
        cfg_act = CfgStore.carCfg(this)
        met_eng = MetronomoEng(this)

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#080D11"))

        vis_esf = VistaEsf(this)
        root.addView(vis_esf)

        val btn_cfg = Button(this).apply {
            text = "⚙"
            textSize = 20f
            setTextColor(Color.parseColor("#EEF2F1"))
            setBackgroundColor(Color.parseColor("#44141F26"))
            setOnClickListener { abrCfgDlg() }
        }
        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END
        ).apply { setMargins(0, 36, 24, 0) }
        root.addView(btn_cfg, lp)

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        chr_sig_pul = 0L
        hnd_ui.post(run_frm)
    }

    override fun onPause() {
        super.onPause()
        hnd_ui.removeCallbacks(run_frm)
    }

    private fun abrCfgDlg() {
        val scr = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 32, 42, 32)
        }
        scr.addView(col)

        // 1. Time Zone cycle button
        val tzs = intArrayOf(0, 1, 2, -5, -8)
        val btn_tz = Button(this).apply {
            text = "Time Zone: UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off}"
            setOnClickListener {
                val idx = (tzs.indexOf(cfg_act.tz_off) + 1) % tzs.size
                cfg_act.tz_off = tzs[idx]
                text = "Time Zone: UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off}"
                CfgStore.grdCfg(this@ObservatorioActivity, cfg_act)
            }
        }
        col.addView(btn_tz)

        // 2. BPM + Tap Tempo + Rosary Accent controls
        val txt_bpm = TextView(this).apply {
            text = "BPM: ${cfg_act.bpm_met}  |  Rosary: ${if (cfg_act.cnt_ros == 0) "OFF" else "every ${cfg_act.cnt_ros}"}"
            textSize = 16f
            setPadding(0, 20, 0, 10)
        }
        col.addView(txt_bpm)

        fun refTxt() {
            txt_bpm.text = "BPM: ${cfg_act.bpm_met}  |  Rosary: ${if (cfg_act.cnt_ros == 0) "OFF" else "every ${cfg_act.cnt_ros}"}"
            CfgStore.grdCfg(this@ObservatorioActivity, cfg_act)
        }

        val fil_bpm = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tap_ts = ArrayList<Long>()
        fil_bpm.addView(Button(this).apply {
            text = "-5"
            setOnClickListener { cfg_act.bpm_met = (cfg_act.bpm_met - 5).coerceAtLeast(20); refTxt() }
        })
        fil_bpm.addView(Button(this).apply {
            text = "+5"
            setOnClickListener { cfg_act.bpm_met = (cfg_act.bpm_met + 5).coerceAtMost(300); refTxt() }
        })
        fil_bpm.addView(Button(this).apply {
            text = "Tap Tempo"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (tap_ts.isNotEmpty() && aho - tap_ts.last() > 2500L) tap_ts.clear()
                tap_ts.add(aho)
                if (tap_ts.size > 6) tap_ts.removeAt(0)
                if (tap_ts.size >= 2) {
                    val avg = (tap_ts.last() - tap_ts.first()).toDouble() / (tap_ts.size - 1)
                    if (avg > 100.0) {
                        cfg_act.bpm_met = (60_000.0 / avg).toInt().coerceIn(20, 300)
                        refTxt()
                    }
                }
            }
        })
        col.addView(fil_bpm)

        val fil_ros = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        var ros_cnt = 0
        var ros_ult = 0L
        fil_ros.addView(Button(this).apply {
            text = "Ros -1"
            setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros - 1).coerceAtLeast(0); refTxt() }
        })
        fil_ros.addView(Button(this).apply {
            text = "Ros +1"
            setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros + 1).coerceAtMost(999); refTxt() }
        })
        fil_ros.addView(Button(this).apply {
            text = "Mark Rosary"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (aho - ros_ult > 2500L) ros_cnt = 0
                ros_cnt++
                ros_ult = aho
                cfg_act.cnt_ros = ros_cnt
                refTxt()
            }
        })
        col.addView(fil_ros)

        // 3. Layer Checkboxes
        fun addChk(lbl: String, ini: Boolean, onChg: (Boolean) -> Unit) {
            col.addView(CheckBox(this).apply {
                text = lbl
                isChecked = ini
                setOnCheckedChangeListener { _, v ->
                    onChg(v)
                    CfgStore.grdCfg(this@ObservatorioActivity, cfg_act)
                }
            })
        }

        addChk("Metronome Active", cfg_act.met_act) { cfg_act.met_act = it; chr_sig_pul = 0L }
        addChk("BPM Blue Dot (23 sections)", cfg_act.bpm_dot) { cfg_act.bpm_dot = it }
        addChk("BPM Sound (PCM click)", cfg_act.bpm_snd) { cfg_act.bpm_snd = it }
        addChk("BPM Vibration (Rosary)", cfg_act.bpm_vib) { cfg_act.bpm_vib = it }
        addChk("Classic Analog", cfg_act.cla_ana) { cfg_act.cla_ana = it }
        addChk("Classic Digital & Date", cfg_act.cla_dig) { cfg_act.cla_dig = it }
        addChk("Classic Grid", cfg_act.cla_grd) { cfg_act.cla_grd = it }
        addChk("PanIpSys Analog", cfg_act.pan_ana) { cfg_act.pan_ana = it }
        addChk("PanIpSys Digital & Date", cfg_act.pan_dig) { cfg_act.pan_dig = it }
        addChk("PanIpSys Grid", cfg_act.pan_grd) { cfg_act.pan_grd = it }

        AlertDialog.Builder(this)
            .setTitle("1 Watch v1.7.2 Settings")
            .setView(scr)
            .setPositiveButton("Close", null)
            .show()
    }

    private inner class VistaEsf(ctx: Context) : View(ctx) {
        override fun onDraw(cnv: Canvas) {
            super.onDraw(cnv)
            EsferaV172.dibEsf(cnv, System.currentTimeMillis(), cfg_act, met_eng)
        }
    }
}
