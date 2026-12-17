// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Full-screen mobile/tablet Observatory with lossless 4-mode conversion (BPM,
// Classic Hz 3-dec, PanIpSys 16/23/16/23 UTC, and Biofeedback Relax -5..-20% /
// Activate +5..+20% over X minutes), presets, PCM sound, vibration, and strobe.
// =============================================================================
package es.panipsys.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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
    private var chr_bio_ini: Long = 0L
    private var sys_cam: CameraManager? = null
    private var id_led: String? = null

    private val run_frm = object : Runnable {
        override fun run() {
            val aho = System.currentTimeMillis()
            if (cfg_act.met_act) {
                val ult_ant = met_eng.chr_ult
                if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) {
                    if (chr_bio_ini == 0L) chr_bio_ini = aho
                    synBioFreq(aho)
                }
                if (cfg_act.mod_sel == MetronomoCalc.MOD_PAN) {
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
                if (cfg_act.bpm_str && met_eng.chr_ult != ult_ant && id_led != null) {
                    dspLed()
                }
            }
            vis_esf.invalidate()
            hnd_ui.postDelayed(this, 16L)
        }
    }

    private fun synBioFreq(aho: Long) {
        val dur_ms = (cfg_act.bio_min.coerceIn(1, 60) * 60_000L).toDouble()
        val prg = ((aho - chr_bio_ini).coerceAtLeast(0L).toDouble() / dur_ms).coerceIn(0.0, 1.0)
        val sgn = if (cfg_act.bio_act_dir) 1.0 else -1.0
        val gui_b = (cfg_act.bpm_ini.toDouble() * (1.0 + sgn * (cfg_act.bio_pct / 100.0) * prg)).coerceIn(30.0, 240.0)
        cfg_act.frq_mhz = ((gui_b * 1000.0) / 60.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
        MetronomoCalc.convClaAPan(cfg_act)
    }

    override fun onCreate(bnd_est: Bundle?) {
        super.onCreate(bnd_est)
        cfg_act = CfgStore.carCfg(this)
        met_eng = MetronomoEng(this)
        chr_bio_ini = System.currentTimeMillis()
        iniLed()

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
        setLed(false)
    }

    private fun iniLed() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) return
        try {
            sys_cam = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            sys_cam?.cameraIdList?.forEach { cid ->
                val fls = sys_cam?.getCameraCharacteristics(cid)?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)
                if (fls == true && id_led == null) id_led = cid
            }
        } catch (_: Exception) {
            id_led = null
        }
    }

    private fun dspLed() {
        Thread {
            setLed(true)
            try { Thread.sleep(25L) } catch (_: InterruptedException) {}
            setLed(false)
        }.start()
    }

    private fun setLed(enc: Boolean) {
        val cam = sys_cam ?: return
        val cid = id_led ?: return
        try { cam.setTorchMode(cid, enc) } catch (_: Exception) {}
    }

    private fun synWgt() {
        CfgStore.grdCfg(this, cfg_act)
        sendBroadcast(Intent("es.panipsys.widget.ACT_SUB").setPackage(packageName))
    }

    private fun abrCfgDlg() {
        val scr = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 26, 34, 26)
        }
        scr.addView(col)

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

        val txt_tel = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setPadding(0, 12, 0, 8)
        }
        col.addView(txt_tel)

        val lyt_bpm = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lyt_cla = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lyt_pan = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lyt_bio = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val btn_mod = Button(this)
        val txt_pan_val = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 14f
            setPadding(0, 6, 0, 6)
        }
        val txt_bio_inf = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setPadding(0, 6, 0, 6)
        }

        fun refUI() {
            val aho = System.currentTimeMillis()
            if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) synBioFreq(aho)
            else if (cfg_act.mod_sel == MetronomoCalc.MOD_PAN) MetronomoCalc.convPanACla(cfg_act)
            else MetronomoCalc.convClaAPan(cfg_act)

            val per_teo = MetronomoCalc.perTeoMs(cfg_act)
            val per_act = MetronomoCalc.perActMs(cfg_act)
            val frq_hz = MetronomoCalc.frqTeoHz(cfg_act)
            val eqv_bpm = frq_hz * 60.0

            val mod_lbl = when (cfg_act.mod_sel) {
                MetronomoCalc.MOD_BPM -> "BPM (Beats / Min)"
                MetronomoCalc.MOD_CLA -> "CLASSIC (Hz · 3 dec)"
                MetronomoCalc.MOD_PAN -> "PANIPSYS (16/23/16/23 · UTC)"
                else -> if (cfg_act.bio_act_dir) "BIOFEEDBACK (Activate +${cfg_act.bio_pct}%)" else "BIOFEEDBACK (Relax -${cfg_act.bio_pct}%)"
            }
            btn_mod.text = "Mode: $mod_lbl"

            val clp_not = if (per_teo < MetronomoCalc.MIN_PER_MS) " [clamped 25ms]" else ""
            txt_tel.text = String.format(
                Locale.US,
                "Tempo: %.1f BPM  |  %s  |  %.2f ms%s\nPanIpSys: %s  |  Rosary: %s",
                eqv_bpm, MetronomoCalc.fmtHz(cfg_act), per_act, clp_not,
                MetronomoCalc.fmtPan(cfg_act),
                if (cfg_act.cnt_ros == 0) "OFF" else "every ${cfg_act.cnt_ros}"
            )
            txt_pan_val.text = String.format(
                Locale.US, "f3(p-min):%02d  f4(p-seg):%02d  f5(1/16):%02d  f6(1/23):%02d",
                cfg_act.pan_f3, cfg_act.pan_f4, cfg_act.pan_f5, cfg_act.pan_f6
            )
            val sgn = if (cfg_act.bio_act_dir) 1.0 else -1.0
            val tgt_b = cfg_act.bpm_ini * (1.0 + sgn * (cfg_act.bio_pct / 100.0))
            val elp_s = ((aho - chr_bio_ini).coerceAtLeast(0L) / 1000L).coerceAtMost(cfg_act.bio_min * 60L)
            txt_bio_inf.text = String.format(
                Locale.US,
                "%s (%s%d%%) | Base %d → %.1f BPM | %02d:%02d / %02d:00",
                if (cfg_act.bio_act_dir) "ACTIVATE" else "RELAX",
                if (cfg_act.bio_act_dir) "+" else "-",
                cfg_act.bio_pct, cfg_act.bpm_ini, tgt_b,
                elp_s / 60L, elp_s % 60L, cfg_act.bio_min
            )

            lyt_bpm.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_BPM) View.VISIBLE else View.GONE
            lyt_cla.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_CLA) View.VISIBLE else View.GONE
            lyt_pan.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_PAN) View.VISIBLE else View.GONE
            lyt_bio.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) View.VISIBLE else View.GONE
            synWgt()
        }

        btn_mod.setOnClickListener {
            val aho = System.currentTimeMillis()
            val mod_ant = cfg_act.mod_sel
            val mod_nvo = (cfg_act.mod_sel + 1) % 4

            if (mod_ant == MetronomoCalc.MOD_PAN) MetronomoCalc.convPanACla(cfg_act)
            else MetronomoCalc.convClaAPan(cfg_act)

            cfg_act.mod_sel = mod_nvo
            if (mod_nvo == MetronomoCalc.MOD_PAN) {
                met_eng.rstFas()
            } else if (mod_nvo == MetronomoCalc.MOD_BIO) {
                cfg_act.bpm_ini = cfg_act.bpm_met.coerceIn(30, 220)
                chr_bio_ini = aho
                synBioFreq(aho)
                chr_sig_pul = 0.0
            } else if (mod_ant == MetronomoCalc.MOD_PAN) {
                val per_ms = MetronomoCalc.perActMs(cfg_act)
                val ms_dia = Math.floorMod(aho, MetronomoCalc.DIA_MS_LNG).toDouble()
                chr_sig_pul = aho.toDouble() + (per_ms - (ms_dia % per_ms))
            }
            refUI()
        }
        col.addView(btn_mod)

        // 3A. BPM Controls
        val fil_bpm = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addBpmBtn(lbl: String, dlt_bpm: Int) {
            fil_bpm.addView(Button(this).apply {
                text = lbl
                setOnClickListener {
                    val bpm_nvo = (cfg_act.bpm_met + dlt_bpm).coerceIn(3, 2400)
                    cfg_act.frq_mhz = ((bpm_nvo * 1000.0) / 60.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    chr_sig_pul = 0.0
                    refUI()
                }
            })
        }
        addBpmBtn("-10", -10); addBpmBtn("-1", -1); addBpmBtn("+1", 1); addBpmBtn("+10", 10)
        lyt_bpm.addView(fil_bpm)
        col.addView(lyt_bpm)

        // 3B. Classic Hz Controls (3 decimals, 0.001..40.000 Hz)
        val fil_hz_1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addHzBtn(lbl: String, dlt_mhz: Int) {
            fil_hz_1.addView(Button(this).apply {
                text = lbl
                textSize = 10.5f
                setOnClickListener {
                    cfg_act.frq_mhz = (cfg_act.frq_mhz + dlt_mhz).coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    chr_sig_pul = 0.0
                    refUI()
                }
            })
        }
        addHzBtn("-1.0", -1000); addHzBtn("-.10", -100); addHzBtn("-.01", -10); addHzBtn("-.001", -1)
        addHzBtn("+.001", 1); addHzBtn("+.01", 10); addHzBtn("+.10", 100); addHzBtn("+1.0", 1000)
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
                    .setTitle("Frequency (0.001 - 40.000 Hz)")
                    .setView(inp)
                    .setPositiveButton("OK") { _, _ ->
                        val val_dbl = inp.text.toString().replace(',', '.').toDoubleOrNull()
                        if (val_dbl != null) {
                            cfg_act.frq_mhz = (val_dbl * 1000.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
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
            text = "Tap Tempo"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (tap_ts.isNotEmpty() && aho - tap_ts.last() > 3000L) tap_ts.clear()
                tap_ts.add(aho)
                if (tap_ts.size > 6) tap_ts.removeAt(0)
                if (tap_ts.size >= 2) {
                    val avg = (tap_ts.last() - tap_ts.first()).toDouble() / (tap_ts.size - 1)
                    if (avg >= 25.0) {
                        cfg_act.frq_mhz = (1_000_000.0 / avg).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                        chr_sig_pul = 0.0
                        refUI()
                    }
                }
            }
        })
        lyt_cla.addView(fil_hz_2)
        col.addView(lyt_cla)

        // 3C. PanIpSys 16/23/16/23 Controls
        lyt_pan.addView(txt_pan_val)
        fun addPanRow(lbl: String, max_val: Int, getV: () -> Int, setV: (Int) -> Unit) {
            val fil = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            fil.addView(TextView(this).apply {
                text = lbl; typeface = Typeface.MONOSPACE; textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            fil.addView(Button(this).apply { text = "-1"; setOnClickListener { setV(if (getV() <= 0) max_val else getV() - 1); met_eng.rstFas(); refUI() } })
            fil.addView(Button(this).apply { text = "+1"; setOnClickListener { setV(if (getV() >= max_val) 0 else getV() + 1); met_eng.rstFas(); refUI() } })
            fil.addView(Button(this).apply { text = "0"; setOnClickListener { setV(0); met_eng.rstFas(); refUI() } })
            lyt_pan.addView(fil)
        }
        addPanRow("f3 Pseudo-min (0..15)", 15, { cfg_act.pan_f3 }) { cfg_act.pan_f3 = it }
        addPanRow("f4 Pseudo-seg (0..22)", 22, { cfg_act.pan_f4 }) { cfg_act.pan_f4 = it }
        addPanRow("f5 Escala 16  (0..15)", 15, { cfg_act.pan_f5 }) { cfg_act.pan_f5 = it }
        addPanRow("f6 Escala 23  (0..22)", 22, { cfg_act.pan_f6 }) { cfg_act.pan_f6 = it }
        col.addView(lyt_pan)

        // 3D. Biofeedback Controls: Relax (-%) / Activate (+%), 5/10/15/20%, X minutes
        lyt_bio.addView(txt_bio_inf)
        val fil_bio_1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fil_bio_1.addView(Button(this).apply {
            text = "Relax / Activate"
            setOnClickListener {
                cfg_act.bio_act_dir = !cfg_act.bio_act_dir
                chr_bio_ini = System.currentTimeMillis()
                refUI()
            }
        })
        fil_bio_1.addView(Button(this).apply {
            text = "Base -5"
            setOnClickListener { cfg_act.bpm_ini = (cfg_act.bpm_ini - 5).coerceAtLeast(30); chr_bio_ini = System.currentTimeMillis(); refUI() }
        })
        fil_bio_1.addView(Button(this).apply {
            text = "Base +5"
            setOnClickListener { cfg_act.bpm_ini = (cfg_act.bpm_ini + 5).coerceAtMost(220); chr_bio_ini = System.currentTimeMillis(); refUI() }
        })
        lyt_bio.addView(fil_bio_1)

        val fil_bio_pct = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (pct_v in intArrayOf(5, 10, 15, 20)) {
            fil_bio_pct.addView(Button(this).apply {
                text = "${pct_v}%"
                setOnClickListener {
                    cfg_act.bio_pct = pct_v
                    chr_bio_ini = System.currentTimeMillis()
                    refUI()
                }
            })
        }
        lyt_bio.addView(fil_bio_pct)

        val fil_bio_dur = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (min_v in intArrayOf(1, 3, 5, 10, 15, 20)) {
            fil_bio_dur.addView(Button(this).apply {
                text = "${min_v}m"
                textSize = 11f
                setOnClickListener {
                    cfg_act.bio_min = min_v
                    chr_bio_ini = System.currentTimeMillis()
                    refUI()
                }
            })
        }
        lyt_bio.addView(fil_bio_dur)
        col.addView(lyt_bio)

        // 4. Quick Presets: Hz + Subsequent Pseudo-Second subdivisions
        val fil_pre_hz = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addPreHz(lbl: String, mhz_val: Int) {
            fil_pre_hz.addView(Button(this).apply {
                text = lbl; textSize = 10.5f
                setOnClickListener {
                    cfg_act.frq_mhz = mhz_val.coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    MetronomoCalc.convClaAPan(cfg_act)
                    chr_sig_pul = 0.0; met_eng.rstFas(); refUI()
                }
            })
        }
        addPreHz("0.5Hz", 500); addPreHz("1Hz", 1000); addPreHz("1.567", 1567)
        addPreHz("4Hz", 4000); addPreHz("10Hz", 10000); addPreHz("12Hz", 12000)
        col.addView(fil_pre_hz)

        val fil_pre_pan = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addPrePan(lbl: String, f3: Int, f4: Int, f5: Int, f6: Int) {
            fil_pre_pan.addView(Button(this).apply {
                text = lbl; textSize = 10.5f
                setOnClickListener {
                    cfg_act.pan_f3 = f3; cfg_act.pan_f4 = f4; cfg_act.pan_f5 = f5; cfg_act.pan_f6 = f6
                    MetronomoCalc.convPanACla(cfg_act)
                    met_eng.rstFas(); chr_sig_pul = 0.0; refUI()
                }
            })
        }
        addPrePan("1 p-seg", 0, 1, 0, 0); addPrePan("1/2", 0, 0, 8, 0); addPrePan("1/4", 0, 0, 4, 0)
        addPrePan("1/8", 0, 0, 2, 0); addPrePan("1/16(f5)", 0, 0, 1, 0); addPrePan("1/23", 0, 0, 0, 16)
        col.addView(fil_pre_pan)

        // 5. Rosary Accent controls
        val fil_ros = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        var ros_cnt = 0; var ros_ult = 0L
        fil_ros.addView(Button(this).apply { text = "Ros -1"; setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros - 1).coerceAtLeast(0); refUI() } })
        fil_ros.addView(Button(this).apply { text = "Ros +1"; setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros + 1).coerceAtMost(999); refUI() } })
        fil_ros.addView(Button(this).apply {
            text = "Mark Rosary"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (aho - ros_ult > 2500L) ros_cnt = 0
                ros_cnt++; ros_ult = aho; cfg_act.cnt_ros = ros_cnt; refUI()
            }
        })
        col.addView(fil_ros)

        // 6. Output & Layer Checkboxes
        fun addChk(lbl: String, ini: Boolean, onChg: (Boolean) -> Unit) {
            col.addView(CheckBox(this).apply {
                text = lbl; isChecked = ini
                setOnCheckedChangeListener { _, v -> onChg(v); synWgt() }
            })
        }
        addChk("Engine Active", cfg_act.met_act) { cfg_act.met_act = it; chr_sig_pul = 0.0; met_eng.rstFas() }
        addChk("Visual Orbital Dot (23)", cfg_act.bpm_dot) { cfg_act.bpm_dot = it }
        addChk("Sound (PCM click)", cfg_act.bpm_snd) { cfg_act.bpm_snd = it }
        addChk("Vibration (Rosary)", cfg_act.bpm_vib) { cfg_act.bpm_vib = it }
        addChk("Strobe Flash (Dial + LED)", cfg_act.bpm_str) { cfg_act.bpm_str = it }
        addChk("Classic Analog", cfg_act.cla_ana) { cfg_act.cla_ana = it }
        addChk("Classic Digital & Date", cfg_act.cla_dig) { cfg_act.cla_dig = it }
        addChk("Classic Grid", cfg_act.cla_grd) { cfg_act.cla_grd = it }
        addChk("PanIpSys Analog", cfg_act.pan_ana) { cfg_act.pan_ana = it }
        addChk("PanIpSys Digital & Date", cfg_act.pan_dig) { cfg_act.pan_dig = it }
        addChk("PanIpSys Grid", cfg_act.pan_grd) { cfg_act.pan_grd = it }

        refUI()

        AlertDialog.Builder(this)
            .setTitle("1 Watch v1.7.2 · disalter.com (1wise.es)")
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
