// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Full-screen mobile/tablet Observatory featuring a drift-free dual-timebase
// metronome: Classic Hz (3 decimals) & PanIpSys 16/23(pseudo-sec)/16/23 with
// lossless bidirectional value and phase preservation across timebase toggles.
// =============================================================================
package es.panipsys.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

class ObservatorioActivity : Activity() {
    private lateinit var cfg_act: CfgCap
    private lateinit var met_eng: MetronomoEng
    private lateinit var vis_esf: VistaEsf
    private val hnd_ui = Handler(Looper.getMainLooper())
    private var chr_sig_pul: Double = 0.0

    private val run_frm = object : Runnable {
        override fun run() {
            val aho = System.currentTimeMillis()
            if (cfg_act.met_act) {
                if (cfg_act.mod_pan) {
                    met_eng.synPanUtc(cfg_act, aho)
                } else {
                    val per_ms = MetronomoCalc.perActMs(cfg_act)
                    val aho_dbl = aho.toDouble()
                    if (chr_sig_pul <= 0.0 || (aho_dbl - chr_sig_pul) > per_ms * 2.0) {
                        chr_sig_pul = aho_dbl + per_ms
                    } else if (aho_dbl >= chr_sig_pul) {
                        met_eng.dspPul(cfg_act, aho)
                        chr_sig_pul += per_ms
                    }
                }
            }
            vis_esf.invalidate()
            hnd_ui.postDelayed(this, 16L)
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
        ).apply { setMargins(0, 96, 24, 0) }
        root.addView(btn_cfg, lp)

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        chr_sig_pul = 0.0
        met_eng.rstFas()
        hnd_ui.post(run_frm)
    }

    override fun onPause() {
        super.onPause()
        hnd_ui.removeCallbacks(run_frm)
    }

    private fun synWgt() {
        CfgStore.grdCfg(this, cfg_act)
        sendBroadcast(Intent("es.panipsys.widget.ACT_SUB").setPackage(packageName))
    }

    private fun abrCfgDlg() {
        val scr = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 28)
        }
        scr.addView(col)

        // 1. Classic Time Zone selector (PanIpSys always runs strictly in UTC)
        val tzs = intArrayOf(0, 1, 2, -5, -8)
        val btn_tz = Button(this).apply {
            text = "Classic TZ: UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off} (PanIpSys = UTC)"
            setOnClickListener {
                val idx = (tzs.indexOf(cfg_act.tz_off) + 1) % tzs.size
                cfg_act.tz_off = tzs[idx]
                text = "Classic TZ: UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off} (PanIpSys = UTC)"
                synWgt()
            }
        }
        col.addView(btn_tz)

        // 2. Dual Timebase Metronome Header & Live Telemetry Readout
        val txt_tel = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13.5f
            setPadding(0, 16, 0, 8)
        }
        col.addView(txt_tel)

        val lyt_cla = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lyt_pan = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val btn_mod = Button(this)
        val txt_pan_val = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 15f
            setPadding(0, 8, 0, 8)
        }

        fun refUI() {
            // Keep inactive coordinate system synchronized with the active tempo
            if (cfg_act.mod_pan) {
                MetronomoCalc.convPanACla(cfg_act)
            } else {
                MetronomoCalc.convClaAPan(cfg_act)
            }

            val per_teo = MetronomoCalc.perTeoMs(cfg_act)
            val per_act = MetronomoCalc.perActMs(cfg_act)
            val frq_hz = MetronomoCalc.frqTeoHz(cfg_act)
            val eqv_bpm = frq_hz * 60.0
            val mod_lbl = if (cfg_act.mod_pan) "PANIPSYS (16/23/16/23 · UTC)" else "CLASSIC (Hz · 3 dec)"
            btn_mod.text = "Timebase: $mod_lbl"

            val clp_not = if (per_teo < MetronomoCalc.MIN_PER_MS) " [clamped 50ms]" else ""
            txt_tel.text = String.format(
                Locale.US,
                "Tempo: %s  |  %.2f ms  |  %.1f BPM%s\nPanIpSys: %s  |  Rosary: %s",
                MetronomoCalc.fmtHz(cfg_act),
                per_act,
                eqv_bpm,
                clp_not,
                MetronomoCalc.fmtPan(cfg_act),
                if (cfg_act.cnt_ros == 0) "OFF" else "every ${cfg_act.cnt_ros}"
            )
            txt_pan_val.text = String.format(
                Locale.US,
                "f3(p-min):%02d  f4(p-seg):%02d  f5(1/16):%02d  f6(1/23):%02d",
                cfg_act.pan_f3, cfg_act.pan_f4, cfg_act.pan_f5, cfg_act.pan_f6
            )

            lyt_cla.visibility = if (cfg_act.mod_pan) View.GONE else View.VISIBLE
            lyt_pan.visibility = if (cfg_act.mod_pan) View.VISIBLE else View.GONE
            synWgt()
        }

        // Toggle timebase while preserving identical period/frequency and beat phase
        btn_mod.setOnClickListener {
            val aho = System.currentTimeMillis()
            if (cfg_act.mod_pan) {
                MetronomoCalc.convPanACla(cfg_act)
                cfg_act.mod_pan = false
                val per_ms = MetronomoCalc.perActMs(cfg_act)
                val ms_dia = Math.floorMod(aho, MetronomoCalc.DIA_MS_LNG).toDouble()
                chr_sig_pul = aho.toDouble() + (per_ms - (ms_dia % per_ms))
            } else {
                MetronomoCalc.convClaAPan(cfg_act)
                cfg_act.mod_pan = true
                met_eng.rstFas()
            }
            refUI()
        }
        col.addView(btn_mod)

        // 3A. Classic Mode Controls (Hz with 3 decimals + direct input + Tap Tempo)
        val fil_hz_1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addHzBtn(lbl: String, dlt_mhz: Int) {
            fil_hz_1.addView(Button(this).apply {
                text = lbl
                textSize = 12f
                setOnClickListener {
                    cfg_act.frq_mhz = (cfg_act.frq_mhz + dlt_mhz)
                        .coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    chr_sig_pul = 0.0
                    refUI()
                }
            })
        }
        addHzBtn("-0.100", -100)
        addHzBtn("-0.010", -10)
        addHzBtn("-0.001", -1)
        addHzBtn("+0.001", 1)
        addHzBtn("+0.010", 10)
        addHzBtn("+0.100", 100)
        lyt_cla.addView(fil_hz_1)

        val fil_hz_2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fil_hz_2.addView(Button(this).apply {
            text = "Set Hz (0.000)"
            setOnClickListener {
                val inp = EditText(this@ObservatorioActivity).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    setText(String.format(Locale.US, "%.3f", cfg_act.frq_mhz / 1000.0))
                }
                AlertDialog.Builder(this@ObservatorioActivity)
                    .setTitle("Classic Frequency (0.001 - 20.000 Hz)")
                    .setView(inp)
                    .setPositiveButton("OK") { _, _ ->
                        val val_dbl = inp.text.toString().replace(',', '.').toDoubleOrNull()
                        if (val_dbl != null) {
                            cfg_act.frq_mhz = (val_dbl * 1000.0)
                                .roundToInt()
                                .coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                            chr_sig_pul = 0.0
                            refUI()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        })

        val tap_ts = ArrayList<Long>()
        fil_hz_2.addView(Button(this).apply {
            text = "Tap Tempo (Hz)"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (tap_ts.isNotEmpty() && aho - tap_ts.last() > 3000L) tap_ts.clear()
                tap_ts.add(aho)
                if (tap_ts.size > 6) tap_ts.removeAt(0)
                if (tap_ts.size >= 2) {
                    val avg = (tap_ts.last() - tap_ts.first()).toDouble() / (tap_ts.size - 1)
                    if (avg >= 50.0) {
                        cfg_act.frq_mhz = (1_000_000.0 / avg)
                            .roundToInt()
                            .coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                        chr_sig_pul = 0.0
                        refUI()
                    }
                }
            }
        })
        lyt_cla.addView(fil_hz_2)
        col.addView(lyt_cla)

        // 3B. PanIpSys Mode Controls: f3(16) / f4(23 pseudo-sec) / f5(16) / f6(23)
        lyt_pan.addView(txt_pan_val)

        fun addPanRow(lbl: String, max_val: Int, getV: () -> Int, setV: (Int) -> Unit) {
            val fil = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val txt_lbl = TextView(this).apply {
                text = lbl
                typeface = Typeface.MONOSPACE
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            fil.addView(txt_lbl)
            fil.addView(Button(this).apply {
                text = "-1"
                setOnClickListener {
                    val nxt = if (getV() <= 0) max_val else getV() - 1
                    setV(nxt)
                    met_eng.rstFas()
                    refUI()
                }
            })
            fil.addView(Button(this).apply {
                text = "+1"
                setOnClickListener {
                    val nxt = if (getV() >= max_val) 0 else getV() + 1
                    setV(nxt)
                    met_eng.rstFas()
                    refUI()
                }
            })
            fil.addView(Button(this).apply {
                text = "0"
                setOnClickListener {
                    setV(0)
                    met_eng.rstFas()
                    refUI()
                }
            })
            lyt_pan.addView(fil)
        }

        addPanRow("f3 Pseudo-min (0..15)", 15, { cfg_act.pan_f3 }) { cfg_act.pan_f3 = it }
        addPanRow("f4 Pseudo-seg (0..22)", 22, { cfg_act.pan_f4 }) { cfg_act.pan_f4 = it }
        addPanRow("f5 Escala 16  (0..15)", 15, { cfg_act.pan_f5 }) { cfg_act.pan_f5 = it }
        addPanRow("f6 Escala 23  (0..22)", 22, { cfg_act.pan_f6 }) { cfg_act.pan_f6 = it }

        val fil_pre = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addPre(lbl: String, f3: Int, f4: Int, f5: Int, f6: Int) {
            fil_pre.addView(Button(this).apply {
                text = lbl
                textSize = 11.5f
                setOnClickListener {
                    cfg_act.pan_f3 = f3
                    cfg_act.pan_f4 = f4
                    cfg_act.pan_f5 = f5
                    cfg_act.pan_f6 = f6
                    met_eng.rstFas()
                    refUI()
                }
            })
        }
        addPre("1 p-seg", 0, 1, 0, 0)
        addPre("1/2 p-seg", 0, 0, 8, 0)
        addPre("1/4 p-seg", 0, 0, 4, 0)
        addPre("1 p-min", 1, 0, 0, 0)
        lyt_pan.addView(fil_pre)
        col.addView(lyt_pan)

        // 4. Rosary Accent controls
        val fil_ros = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        var ros_cnt = 0
        var ros_ult = 0L
        fil_ros.addView(Button(this).apply {
            text = "Ros -1"
            setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros - 1).coerceAtLeast(0); refUI() }
        })
        fil_ros.addView(Button(this).apply {
            text = "Ros +1"
            setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros + 1).coerceAtMost(999); refUI() }
        })
        fil_ros.addView(Button(this).apply {
            text = "Mark Rosary"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (aho - ros_ult > 2500L) ros_cnt = 0
                ros_cnt++
                ros_ult = aho
                cfg_act.cnt_ros = ros_cnt
                refUI()
            }
        })
        col.addView(fil_ros)

        // 5. Layer Checkboxes
        fun addChk(lbl: String, ini: Boolean, onChg: (Boolean) -> Unit) {
            col.addView(CheckBox(this).apply {
                text = lbl
                isChecked = ini
                setOnCheckedChangeListener { _, v ->
                    onChg(v)
                    synWgt()
                }
            })
        }

        addChk("Metronome Active", cfg_act.met_act) {
            cfg_act.met_act = it
            chr_sig_pul = 0.0
            met_eng.rstFas()
        }
        addChk("Metronome Dot (23 sections)", cfg_act.bpm_dot) { cfg_act.bpm_dot = it }
        addChk("Metronome Sound (PCM click)", cfg_act.bpm_snd) { cfg_act.bpm_snd = it }
        addChk("Metronome Vibration (Rosary)", cfg_act.bpm_vib) { cfg_act.bpm_vib = it }
        addChk("Classic Analog", cfg_act.cla_ana) { cfg_act.cla_ana = it }
        addChk("Classic Digital & Date", cfg_act.cla_dig) { cfg_act.cla_dig = it }
        addChk("Classic Grid", cfg_act.cla_grd) { cfg_act.cla_grd = it }
        addChk("PanIpSys Analog", cfg_act.pan_ana) { cfg_act.pan_ana = it }
        addChk("PanIpSys Digital & Date", cfg_act.pan_dig) { cfg_act.pan_dig = it }
        addChk("PanIpSys Grid", cfg_act.pan_grd) { cfg_act.pan_grd = it }

        col.addView(TextView(this).apply {
            text = "Note: Wear OS drives the 23-section ring from live wrist heart-rate biofeedback (BPM); Mobile & Tablet provide this dual Classic (Hz) / PanIpSys (16/23/16/23) metronome with lossless timebase conversion."
            textSize = 11.5f
            setPadding(0, 14, 0, 4)
        })

        refUI()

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
