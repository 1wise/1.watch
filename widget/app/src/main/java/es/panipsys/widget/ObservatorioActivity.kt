// =============================================================================
// Timestamp: 2026-12-17
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Mobile & Tablet Observatory aligned with 1 Watch Pulse:
// - 4 lowered compact pills positioned right around the circular clock dial
// - On-dial ♥ BPM indicator & mode subtitle right below the center star
// - Dedicated high-contrast Biofeedback / AIM (+-5 BPM) / Red Alarm overlay
// - Upgraded Camera2 PPG (Auto-Torch, fixed WB, AE-lock, live waveform & HUD)
// =============================================================================
package es.panipsys.widget

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.text.InputType
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class ObservatorioActivity : Activity(), PpgCamSensor.EscPpg {

    companion object {
        private const val REQ_CAM_PRM = 4301
        private const val UMB_BIO_BPM = 2.0
    }

    private lateinit var cfg_act: CfgCap
    private lateinit var met_eng: MetronomoEng
    private lateinit var vis_esf: VistaEsf
    private lateinit var sys_ppg: PpgCamSensor

    // 4 compact dial-hugging buttons (positioned dynamically around the clock)
    private lateinit var btn_ppg: Button
    private lateinit var btn_lin: Button
    private lateinit var btn_cfg: Button
    private lateinit var btn_bio: Button

    // Dedicated watch-style Biofeedback / AIM / Red Alarm overlay
    private lateinit var pan_bio: ScrollView
    private lateinit var tit_bio: TextView
    private lateinit var txt_bio_est: TextView
    private lateinit var txt_ppg_pan: TextView
    private lateinit var txt_alm_pan: TextView
    private lateinit var btn_dir_pan: Button
    private lateinit var btn_aim_esc: Button
    private lateinit var btn_ppg_pan: Button
    private lateinit var btn_lin_pan: Button
    private lateinit var chk_snd_bio: CheckBox
    private lateinit var chk_vib_bio: CheckBox
    private lateinit var lyt_bio_rmp: LinearLayout
    private lateinit var lyt_aim_pan: LinearLayout
    private lateinit var lyt_aim_cla: LinearLayout
    private lateinit var lyt_aim_f16: LinearLayout

    private var chr_sig_pul: Double = 0.0
    private var chr_bio_ini: Long = 0L
    private var sys_cam: CameraManager? = null
    private var id_led: String? = null
    private var flg_act: Boolean = false
    private var ult_w: Int = 0
    private var ult_h: Int = 0

    // Live Camera PPG state
    private var bpm_ppg: Float = 0f
    private var ded_ppg: Boolean = false
    private var lin_ppg: Boolean = false
    private var flg_bpm_cap: Boolean = false
    private var flg_bio_anc: Boolean = false
    private var aim_err_ant: Double = -1.0
    private var msj_ppg_err: String = ""
    private val buf_ond = FloatArray(96)
    private var ult_ui_ref: Long = 0L
    private var cb_ref_dlg: (() -> Unit)? = null

    private val cor_vis = object : Choreographer.FrameCallback {
        override fun doFrame(frm_ns: Long) {
            if (!flg_act) return
            val aho = System.currentTimeMillis()

            if (cfg_act.alm_act && cfg_act.chr_alm_fin > 0L && aho >= cfg_act.chr_alm_fin) {
                disAlm(aho)
            }

            if (cfg_act.met_act) {
                val ult_ant = met_eng.chr_ult
                if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) {
                    if (chr_bio_ini == 0L) chr_bio_ini = aho
                    synBioFreq(aho)
                    met_eng.est_bio = calcEstBio()
                } else if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) {
                    actEstAim()
                } else {
                    met_eng.est_bio = 0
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
                        if (chr_sig_pul < aho_dbl) chr_sig_pul = aho_dbl + per_ms
                    }
                }

                if (cfg_act.bpm_str && met_eng.chr_ult != ult_ant && id_led != null && !sys_ppg.estaAct()) {
                    dspLed()
                }
            }

            if (aho - ult_ui_ref >= 400L) {
                ult_ui_ref = aho
                refBotAlr()
                if (pan_bio.visibility == View.VISIBLE) refPanBio(aho)
                cb_ref_dlg?.invoke()
            }

            if (pan_bio.visibility != View.VISIBLE) {
                vis_esf.invalidate()
            }
            Choreographer.getInstance().postFrameCallback(this)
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

    private fun calcBioPrg(aho: Long): Double {
        val dur_ms = (cfg_act.bio_min.coerceIn(1, 60) * 60_000L).toDouble()
        return ((aho - chr_bio_ini).coerceAtLeast(0L).toDouble() / dur_ms).coerceIn(0.0, 1.0)
    }

    private fun calcEstBio(): Int {
        if (!flg_bpm_cap || bpm_ppg < 35f) return 0
        val dlt = if (cfg_act.bio_act_dir) {
            bpm_ppg.toDouble() - cfg_act.bpm_ini.toDouble()
        } else {
            cfg_act.bpm_ini.toDouble() - bpm_ppg.toDouble()
        }
        return when {
            dlt >= UMB_BIO_BPM -> 1
            dlt <= -UMB_BIO_BPM -> -1
            else -> 0
        }
    }

    private fun actEstAim() {
        if (!flg_bpm_cap || bpm_ppg < 35f) {
            met_eng.est_bio = 0
            return
        }
        val tgt_aim = 60_000.0 / MetronomoCalc.perActMs(cfg_act)
        val err_act = abs(bpm_ppg.toDouble() - tgt_aim)
        val tol_d = cfg_act.aim_tol.toDouble()
        met_eng.est_bio = when {
            err_act <= tol_d -> { aim_err_ant = err_act; 1 }
            aim_err_ant < 0.0 -> { aim_err_ant = err_act; 0 }
            err_act >= aim_err_ant + 1.0 -> { aim_err_ant = err_act; -1 }
            err_act <= aim_err_ant - 1.0 -> { aim_err_ant = err_act; 0 }
            else -> 0
        }
    }

    override fun onCreate(bnd_est: Bundle?) {
        super.onCreate(bnd_est)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cfg_act = CfgStore.carCfg(this)
        met_eng = MetronomoEng(this)
        sys_ppg = PpgCamSensor(this, this)
        sys_ppg.fijModLin(cfg_act.ppg_lin_mod)
        chr_bio_ini = System.currentTimeMillis()
        iniLed()

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF080D11.toInt())

        vis_esf = VistaEsf(this)
        root.addView(vis_esf, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // 4 compact pills positioned dynamically right around the circular dial
        btn_ppg = Button(this).apply {
            textSize = 12.5f
            setOnClickListener { conmPpg() }
        }
        btn_cfg = Button(this).apply {
            text = "⚙"
            textSize = 17f
            setOnClickListener { abrCfgDlg() }
        }
        btn_lin = Button(this).apply {
            textSize = 12f
            setOnClickListener { cicModLin() }
        }
        btn_bio = Button(this).apply {
            text = "♥ Bio"
            textSize = 12.5f
            setOnClickListener { abrPanBio(cfg_act.mod_sel == MetronomoCalc.MOD_AIM) }
        }

        estPil(btn_ppg, 0xDD182733.toInt(), 0xFFFF627A.toInt())
        estPil(btn_cfg, 0xDD20183B.toInt(), 0xFFC79CFF.toInt())
        estPil(btn_lin, 0xDD2B2110.toInt(), 0xFFFFC45B.toInt())
        estPil(btn_bio, 0xDD2F1423.toInt(), 0xFF61F587.toInt())

        val lp_wrap = { FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START) }
        root.addView(btn_ppg, lp_wrap())
        root.addView(btn_cfg, lp_wrap())
        root.addView(btn_lin, lp_wrap())
        root.addView(btn_bio, lp_wrap())

        // Dynamically hug the circular watch dial on both portrait phones & landscape tablets
        vis_esf.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val nw = r - l
            val nh = b - t
            if (nw > 0 && nh > 0 && (nw != ult_w || nh != ult_h)) {
                ult_w = nw
                ult_h = nh
                vis_esf.post { ajtBotAlr(nw, nh) }
            }
        }

        // Dedicated full-screen watch-style Biofeedback / AIM / Red Alarm panel
        pan_bio = crePanBio()
        root.addView(pan_bio, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        refBotAlr()
        setContentView(root)
    }

    // Positions the 4 buttons neatly around the circular clock dial (lowered well below status bar)
    private fun ajtBotAlr(w: Int, h: Int) {
        val den = resources.displayMetrics.density
        val cx = w * 0.5f
        val cy = h * 0.5f
        val dim = min(w, h).toFloat()
        val r_esf = dim * 0.47f
        val mrg = (14f * den).roundToInt()

        fun medBtn(b: Button): Pair<Int, Int> {
            b.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)
            )
            return Pair(max(b.measuredWidth, (72f * den).roundToInt()), max(b.measuredHeight, (42f * den).roundToInt()))
        }

        val (w_ppg, h_ppg) = medBtn(btn_ppg)
        val (w_cfg, h_cfg) = medBtn(btn_cfg)
        val (w_lin, h_lin) = medBtn(btn_lin)
        val (w_bio, h_bio) = medBtn(btn_bio)

        fun posBtn(b: Button, x: Int, y: Int) {
            val lp = b.layoutParams as FrameLayout.LayoutParams
            lp.leftMargin = x.coerceIn(mrg, max(mrg, w - b.measuredWidth - mrg))
            lp.topMargin = y.coerceIn((40f * den).roundToInt(), max((40f * den).roundToInt(), h - b.measuredHeight - mrg))
            b.layoutParams = lp
        }

        if (h > w) {
            // Portrait phone: lowered comfortably right above & right below the circular dial
            val y_arr = max((48f * den).roundToInt(), (cy - r_esf - h_ppg - 10f * den).roundToInt())
            val y_aba = min((h - h_bio - 112f * den).roundToInt(), (cy + r_esf + 10f * den).roundToInt())
            val x_izq = max(mrg, (cx - r_esf + 4f * den).roundToInt())
            val x_der_c = min(w - w_cfg - mrg, (cx + r_esf - w_cfg - 4f * den).roundToInt())
            val x_der_b = min(w - w_bio - mrg, (cx + r_esf - w_bio - 4f * den).roundToInt())

            posBtn(btn_ppg, x_izq, y_arr)
            posBtn(btn_cfg, x_der_c, y_arr)
            posBtn(btn_lin, x_izq, y_aba)
            posBtn(btn_bio, x_der_b, y_aba)
        } else {
            // Landscape tablet: flanking left & right perimeter of the circular dial
            val x_izq_p = max(mrg, (cx - r_esf - w_ppg - 16f * den).roundToInt())
            val x_izq_l = max(mrg, (cx - r_esf - w_lin - 16f * den).roundToInt())
            val x_der = min(w - max(w_cfg, w_bio) - mrg, (cx + r_esf + 16f * den).roundToInt())
            val y_arr = (cy - r_esf * 0.58f).roundToInt()
            val y_aba = (cy + r_esf * 0.32f).roundToInt()

            posBtn(btn_ppg, x_izq_p, y_arr)
            posBtn(btn_cfg, x_der, y_arr)
            posBtn(btn_lin, x_izq_l, y_aba)
            posBtn(btn_bio, x_der, y_aba)
        }
    }

    private fun crePanBio(): ScrollView {
        val den = resources.displayMetrics.density
        val pad_h = (22f * den).roundToInt()
        val pad_v = (48f * den).roundToInt()

        val scr = ScrollView(this).apply {
            setBackgroundColor(0xFF060A0E.toInt())
            isFillViewport = true
            visibility = View.GONE
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad_h, pad_v, pad_h, pad_v)
        }
        scr.addView(col)

        tit_bio = TextView(this).apply {
            text = "♥ BIOFEEDBACK"
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 16f
            setTextColor(0xFFFF627A.toInt())
            gravity = Gravity.CENTER
        }
        col.addView(tit_bio)

        // Mode switcher: Bio Ramp vs Unlimited AIM (identical to watch)
        val fil_mod = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fil_mod.addView(Button(this).apply {
            text = "♥ Bio Ramp"
            setOnClickListener { abrPanBio(false) }
        })
        fil_mod.addView(Button(this).apply {
            text = "◎ Aim (∞)"
            tag = "AIM"
            setOnClickListener { abrPanBio(true) }
        })
        col.addView(fil_mod)

        txt_bio_est = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 13f
            setTextColor(0xFF61F587.toInt())
            gravity = Gravity.CENTER
            setPadding(0, (8f * den).roundToInt(), 0, (8f * den).roundToInt())
        }
        col.addView(txt_bio_est)

        // Start / Dial & Stop row
        val fil_top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fil_top.addView(Button(this).apply {
            text = "✓ Start / Dial"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (cfg_act.mod_sel != MetronomoCalc.MOD_AIM) cfg_act.mod_sel = MetronomoCalc.MOD_BIO
                cfg_act.met_act = true
                if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) synBioFreq(aho) else actEstAim()
                synWgt()
                cerPanBio()
            }
        })
        fil_top.addView(Button(this).apply {
            text = "⏹ Stop"
            setOnClickListener {
                val era_aim = (cfg_act.mod_sel == MetronomoCalc.MOD_AIM)
                cfg_act.mod_sel = MetronomoCalc.MOD_CLA
                met_eng.alm_rmp_ini = 0L
                aim_err_ant = -1.0
                chr_sig_pul = 0.0
                synWgt()
                cerPanBio()
                Toast.makeText(this@ObservatorioActivity, if (era_aim) "AIM stopped" else "Biofeedback stopped", Toast.LENGTH_SHORT).show()
            }
        })
        col.addView(fil_top)

        // Camera PPG live control row right inside Biofeedback panel
        txt_ppg_pan = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11.5f
            setTextColor(0xFFCFD8DC.toInt())
            gravity = Gravity.CENTER
            setPadding(0, (6f * den).roundToInt(), 0, (4f * den).roundToInt())
        }
        col.addView(txt_ppg_pan)

        val fil_ppg = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        btn_ppg_pan = Button(this).apply { setOnClickListener { conmPpg(); refPanBio(System.currentTimeMillis()) } }
        btn_lin_pan = Button(this).apply { setOnClickListener { cicModLin(); refPanBio(System.currentTimeMillis()) } }
        fil_ppg.addView(btn_ppg_pan)
        fil_ppg.addView(btn_lin_pan)
        col.addView(fil_ppg)

        // --- BIOFEEDBACK RAMP SECTION ---
        lyt_bio_rmp = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        btn_dir_pan = Button(this).apply {
            setOnClickListener {
                val aho = System.currentTimeMillis()
                cfg_act.bio_act_dir = !cfg_act.bio_act_dir
                cfg_act.mod_sel = MetronomoCalc.MOD_BIO
                if (flg_bpm_cap && bpm_ppg >= 38f) cfg_act.bpm_ini = bpm_ppg.roundToInt().coerceIn(30, 220)
                chr_bio_ini = aho
                synBioFreq(aho)
                synWgt()
                refPanBio(aho)
            }
        }
        lyt_bio_rmp.addView(btn_dir_pan)

        val fil_pct = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        for (pct_v in intArrayOf(5, 10, 15, 20)) {
            fil_pct.addView(Button(this).apply {
                text = "${pct_v}%"
                setOnClickListener {
                    val aho = System.currentTimeMillis()
                    cfg_act.mod_sel = MetronomoCalc.MOD_BIO
                    cfg_act.bio_pct = pct_v
                    chr_bio_ini = aho
                    synBioFreq(aho)
                    synWgt()
                    refPanBio(aho)
                }
            })
        }
        lyt_bio_rmp.addView(fil_pct)

        val fil_dur = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addDurB(lbl: String, act: () -> Unit) {
            fil_dur.addView(Button(this).apply {
                text = lbl
                setOnClickListener {
                    val aho = System.currentTimeMillis()
                    cfg_act.mod_sel = MetronomoCalc.MOD_BIO
                    act()
                    synBioFreq(aho)
                    synWgt()
                    refPanBio(aho)
                }
            })
        }
        addDurB("-1m") { cfg_act.bio_min = (cfg_act.bio_min - 1).coerceAtLeast(1) }
        addDurB("5m") { cfg_act.bio_min = 5; chr_bio_ini = System.currentTimeMillis() }
        addDurB("10m") { cfg_act.bio_min = 10; chr_bio_ini = System.currentTimeMillis() }
        addDurB("+1m") { cfg_act.bio_min = (cfg_act.bio_min + 1).coerceAtMost(60) }
        lyt_bio_rmp.addView(fil_dur)

        val fil_anc = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fil_anc.addView(Button(this).apply {
            text = "♥ Lock Real BPM"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                cfg_act.mod_sel = MetronomoCalc.MOD_BIO
                if (flg_bpm_cap && bpm_ppg >= 38f) {
                    cfg_act.bpm_ini = bpm_ppg.roundToInt().coerceIn(30, 220)
                    flg_bio_anc = true
                    Toast.makeText(this@ObservatorioActivity, "Anchored at ${cfg_act.bpm_ini} BPM", Toast.LENGTH_SHORT).show()
                } else {
                    if (!sys_ppg.estaAct()) conmPpg()
                    Toast.makeText(this@ObservatorioActivity, "Place fingertip on rear lens to lock real BPM", Toast.LENGTH_SHORT).show()
                }
                chr_bio_ini = aho
                synBioFreq(aho)
                synWgt()
                refPanBio(aho)
            }
        })
        fil_anc.addView(Button(this).apply {
            text = "-5"
            setOnClickListener { cfg_act.bpm_ini = (cfg_act.bpm_ini - 5).coerceAtLeast(30); chr_bio_ini = System.currentTimeMillis(); synBioFreq(chr_bio_ini); synWgt(); refPanBio(chr_bio_ini) }
        })
        fil_anc.addView(Button(this).apply {
            text = "+5"
            setOnClickListener { cfg_act.bpm_ini = (cfg_act.bpm_ini + 5).coerceAtMost(220); chr_bio_ini = System.currentTimeMillis(); synBioFreq(chr_bio_ini); synWgt(); refPanBio(chr_bio_ini) }
        })
        lyt_bio_rmp.addView(fil_anc)
        col.addView(lyt_bio_rmp)

        // --- UNLIMITED AIM (+-5 BPM) SECTION ---
        lyt_aim_pan = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        val fil_pre = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addAimP(lbl: String, act: () -> Unit) {
            fil_pre.addView(Button(this).apply {
                text = lbl; tag = "AIM"
                setOnClickListener {
                    val aho = System.currentTimeMillis()
                    cfg_act.mod_sel = MetronomoCalc.MOD_AIM
                    met_eng.alm_rmp_ini = 0L
                    act()
                    aim_err_ant = -1.0
                    chr_sig_pul = 0.0
                    met_eng.rstFas()
                    actEstAim()
                    synWgt()
                    refPanBio(aho)
                }
            })
        }
        addAimP("1s (60)") { cfg_act.aim_esc_pan = false; cfg_act.frq_mhz = 1000; MetronomoCalc.convClaAPan(cfg_act) }
        addAimP("Pan 16×23") {
            cfg_act.aim_esc_pan = true
            cfg_act.pan_f3 = 0; cfg_act.pan_f4 = 1; cfg_act.pan_f5 = 0; cfg_act.pan_f6 = 0
            MetronomoCalc.convPanACla(cfg_act)
        }
        addAimP("Pan 365") { cfg_act.aim_esc_pan = false; cfg_act.frq_mhz = 1555; MetronomoCalc.convClaAPan(cfg_act) }
        lyt_aim_pan.addView(fil_pre)

        val fil_tol = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        for (tol_v in intArrayOf(3, 5, 8, 10)) {
            fil_tol.addView(Button(this).apply {
                text = "±$tol_v"; tag = "AIM"
                setOnClickListener { cfg_act.aim_tol = tol_v; aim_err_ant = -1.0; actEstAim(); synWgt(); refPanBio(System.currentTimeMillis()) }
            })
        }
        lyt_aim_pan.addView(fil_tol)

        val fil_key = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fil_key.addView(Button(this).apply { text = "⌨ Hz (0.000)"; setOnClickListener { abrTecHz { refPanBio(System.currentTimeMillis()) } } })
        fil_key.addView(Button(this).apply { text = "⌨ 16/23/16/23"; setOnClickListener { abrTecPan { refPanBio(System.currentTimeMillis()) } } })
        lyt_aim_pan.addView(fil_key)

        btn_aim_esc = Button(this).apply {
            tag = "AIM"
            setOnClickListener { cfg_act.aim_esc_pan = !cfg_act.aim_esc_pan; synWgt(); refPanBio(System.currentTimeMillis()) }
        }
        lyt_aim_pan.addView(btn_aim_esc)

        lyt_aim_cla = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        val fil_abpm = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addABpm(lbl: String, dlt: Int) {
            fil_abpm.addView(Button(this).apply {
                text = lbl
                setOnClickListener {
                    val bpm_act = 60_000.0 / MetronomoCalc.perActMs(cfg_act)
                    val bpm_nvo = (bpm_act.roundToInt() + dlt).coerceIn(20, 300)
                    cfg_act.frq_mhz = ((bpm_nvo * 1000.0) / 60.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    cfg_act.aim_esc_pan = false; aim_err_ant = -1.0; MetronomoCalc.convClaAPan(cfg_act)
                    chr_sig_pul = 0.0; actEstAim(); synWgt(); refPanBio(System.currentTimeMillis())
                }
            })
        }
        addABpm("-5", -5); addABpm("-1", -1); addABpm("+1", 1); addABpm("+5", 5)
        lyt_aim_cla.addView(fil_abpm)

        val fil_ahz = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addAHz(lbl: String, dlt_m: Int) {
            fil_ahz.addView(Button(this).apply {
                text = lbl
                setOnClickListener {
                    cfg_act.frq_mhz = (cfg_act.frq_mhz + dlt_m).coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    cfg_act.aim_esc_pan = false; aim_err_ant = -1.0; MetronomoCalc.convClaAPan(cfg_act)
                    chr_sig_pul = 0.0; actEstAim(); synWgt(); refPanBio(System.currentTimeMillis())
                }
            })
        }
        addAHz("-.1", -100); addAHz("-.01", -10); addAHz("+.01", 10); addAHz("+.1", 100)
        lyt_aim_cla.addView(fil_ahz)
        lyt_aim_pan.addView(lyt_aim_cla)

        lyt_aim_f16 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        fun addAimPanR(lbl: String, max_v: Int, g: () -> Int, s: (Int) -> Unit) {
            val fil = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            fil.addView(TextView(this).apply { text = "$lbl "; typeface = Typeface.MONOSPACE; setTextColor(Color.WHITE); textSize = 12f })
            fil.addView(Button(this).apply {
                text = "-1"
                setOnClickListener {
                    s(if (g() <= 0) max_v else g() - 1)
                    cfg_act.aim_esc_pan = true; aim_err_ant = -1.0; MetronomoCalc.convPanACla(cfg_act)
                    met_eng.rstFas(); chr_sig_pul = 0.0; actEstAim(); synWgt(); refPanBio(System.currentTimeMillis())
                }
            })
            fil.addView(Button(this).apply {
                text = "+1"
                setOnClickListener {
                    s(if (g() >= max_v) 0 else g() + 1)
                    cfg_act.aim_esc_pan = true; aim_err_ant = -1.0; MetronomoCalc.convPanACla(cfg_act)
                    met_eng.rstFas(); chr_sig_pul = 0.0; actEstAim(); synWgt(); refPanBio(System.currentTimeMillis())
                }
            })
            lyt_aim_f16.addView(fil)
        }
        addAimPanR("f3(16)", 15, { cfg_act.pan_f3 }) { cfg_act.pan_f3 = it }
        addAimPanR("f4(23)", 22, { cfg_act.pan_f4 }) { cfg_act.pan_f4 = it }
        addAimPanR("f5(16)", 15, { cfg_act.pan_f5 }) { cfg_act.pan_f5 = it }
        addAimPanR("f6(23)", 22, { cfg_act.pan_f6 }) { cfg_act.pan_f6 = it }
        lyt_aim_pan.addView(lyt_aim_f16)
        col.addView(lyt_aim_pan)

        // --- RED COUNTDOWN ACTIVATION ALARM SECTION ---
        col.addView(TextView(this).apply {
            text = "⏰ ACTIVATION ALARM"
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 13.5f
            setTextColor(0xFFFF334B.toInt())
            gravity = Gravity.CENTER
            setPadding(0, (14f * den).roundToInt(), 0, (4f * den).roundToInt())
        })
        txt_alm_pan = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 12f
            setTextColor(0xFFFF334B.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (6f * den).roundToInt())
        }
        col.addView(txt_alm_pan)

        val fil_aq = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addAlmP(par: LinearLayout, lbl: String, act: () -> Unit) {
            par.addView(Button(this).apply { text = lbl; tag = "ALM"; setOnClickListener { act(); refPanBio(System.currentTimeMillis()) } })
        }
        addAlmP(fil_aq, "+1m") { prgAlm(60_000L) }
        addAlmP(fil_aq, "+5m") { prgAlm(300_000L) }
        addAlmP(fil_aq, "+15m") { prgAlm(900_000L) }
        addAlmP(fil_aq, "+30m") { prgAlm(1_800_000L) }
        col.addView(fil_aq)

        val fil_ac = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        addAlmP(fil_ac, "⌨ HH:MM") { abrTecAlm { refPanBio(System.currentTimeMillis()) } }
        addAlmP(fil_ac, "✕ Cancel") { canAlm() }
        col.addView(fil_ac)

        // Sound & Haptic quick toggles
        chk_snd_bio = CheckBox(this).apply {
            text = "🔊 Sound (PCM Click)"
            isChecked = cfg_act.bpm_snd
            setOnCheckedChangeListener { _, v -> cfg_act.bpm_snd = v; synWgt() }
        }
        chk_vib_bio = CheckBox(this).apply {
            text = "📳 Haptic (Vibration)"
            isChecked = cfg_act.bpm_vib
            setOnCheckedChangeListener { _, v -> cfg_act.bpm_vib = v; synWgt() }
        }
        col.addView(chk_snd_bio)
        col.addView(chk_vib_bio)

        estArb(scr)
        return scr
    }

    private fun abrPanBio(es_aim: Boolean) {
        val aho = System.currentTimeMillis()
        cfg_act.mod_sel = if (es_aim) MetronomoCalc.MOD_AIM else MetronomoCalc.MOD_BIO
        cfg_act.met_act = true
        if (!es_aim) {
            if (flg_bpm_cap && bpm_ppg >= 38f) cfg_act.bpm_ini = bpm_ppg.roundToInt().coerceIn(30, 220)
            if (chr_bio_ini == 0L) chr_bio_ini = aho
            synBioFreq(aho)
        } else {
            met_eng.alm_rmp_ini = 0L
            aim_err_ant = -1.0
            actEstAim()
        }
        synWgt()
        refPanBio(aho)
        btn_ppg.visibility = View.GONE
        btn_cfg.visibility = View.GONE
        btn_lin.visibility = View.GONE
        btn_bio.visibility = View.GONE
        pan_bio.visibility = View.VISIBLE
        pan_bio.bringToFront()
        pan_bio.scrollTo(0, 0)
    }

    private fun cerPanBio() {
        pan_bio.visibility = View.GONE
        btn_ppg.visibility = View.VISIBLE
        btn_cfg.visibility = View.VISIBLE
        btn_bio.visibility = View.VISIBLE
        refBotAlr()
        vis_esf.invalidate()
    }

    private fun refPanBio(aho: Long) {
        if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) synBioFreq(aho)
        else if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) {
            if (cfg_act.aim_esc_pan) MetronomoCalc.convPanACla(cfg_act) else MetronomoCalc.convClaAPan(cfg_act)
        }
        val frq_hz = MetronomoCalc.frqTeoHz(cfg_act)
        val eqv_bpm = frq_hz * 60.0
        val str_pan = MetronomoCalc.fmtPan(cfg_act)
        val mrk = when {
            met_eng.est_bio > 0 -> "✓"
            met_eng.est_bio < 0 -> "!"
            else -> "="
        }

        if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) {
            tit_bio.text = "◎ AIM · ±${cfg_act.aim_tol} BPM (∞)"
            tit_bio.setTextColor(0xFF2DD4BF.toInt())
            txt_bio_est.setTextColor(when {
                met_eng.est_bio > 0 -> 0xFF61F587.toInt()
                met_eng.est_bio < 0 -> 0xFFFF627A.toInt()
                else -> 0xFF2DD4BF.toInt()
            })
            val hr_s = if (flg_bpm_cap) String.format(Locale.US, "%.0f", bpm_ppg) else "?"
            txt_bio_est.text = String.format(
                Locale.US, "♥ %s → %.1f BPM (±%d) [%s]\n%.3f Hz · %s · ∞",
                hr_s, eqv_bpm, cfg_act.aim_tol, mrk, frq_hz, str_pan
            )
            btn_aim_esc.text = if (cfg_act.aim_esc_pan) "Scale: PanIpSys (16/23)" else "Scale: Classic (Hz/BPM)"
        } else {
            tit_bio.text = "♥ BIOFEEDBACK"
            tit_bio.setTextColor(0xFFFF627A.toInt())
            txt_bio_est.setTextColor(0xFF61F587.toInt())
            val sgn = if (cfg_act.bio_act_dir) 1.0 else -1.0
            val tgt_b = cfg_act.bpm_ini * (1.0 + sgn * (cfg_act.bio_pct / 100.0))
            val elp_s = ((aho - chr_bio_ini).coerceAtLeast(0L) / 1000L).coerceAtMost(cfg_act.bio_min * 60L)
            txt_bio_est.text = String.format(
                Locale.US, "♥ %d%s → %.1f BPM (%s%d%%) [%s]\n%02d:%02d / %02d:00 · %.3f Hz",
                cfg_act.bpm_ini, if (flg_bpm_cap) "" else "?", tgt_b,
                if (cfg_act.bio_act_dir) "+" else "-", cfg_act.bio_pct, mrk,
                elp_s / 60L, elp_s % 60L, cfg_act.bio_min, frq_hz
            )
        }

        btn_dir_pan.text = if (cfg_act.bio_act_dir) "Activate +${cfg_act.bio_pct}% (Fast)" else "Relax -${cfg_act.bio_pct}% (Slow)"
        btn_ppg_pan.text = if (sys_ppg.estaAct()) "⏹ Stop PPG" else "📷 Start PPG"
        btn_lin_pan.text = lblLin()
        btn_lin_pan.visibility = if (id_led != null || sys_ppg.tieneLed()) View.VISIBLE else View.GONE
        txt_ppg_pan.text = when {
            !sys_ppg.estaAct() -> "PPG: OFF · Tap Start PPG & cover rear lens"
            flg_bpm_cap -> String.format(Locale.US, "PPG: ♥ %.1f BPM · %s", bpm_ppg, sys_ppg.obtInfoDbg())
            ded_ppg -> "PPG: Detecting beats... hold still · ${sys_ppg.obtInfoDbg()}"
            else -> "PPG: Cover rear lens · ${sys_ppg.obtInfoDbg()}"
        }

        txt_alm_pan.text = if (cfg_act.alm_act && cfg_act.chr_alm_fin > aho) {
            val rem_s = (cfg_act.chr_alm_fin - aho + 999L) / 1000L
            val cal_f = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = cfg_act.chr_alm_fin + cfg_act.tz_off.toLong() * 3_600_000L
            }
            String.format(
                Locale.US, "RED COUNTDOWN %02d:%02d (at %02d:%02d)",
                rem_s / 60L, rem_s % 60L,
                cal_f.get(Calendar.HOUR_OF_DAY), cal_f.get(Calendar.MINUTE)
            )
        } else {
            "OFF · Tap preset or HH:MM"
        }

        if (chk_snd_bio.isChecked != cfg_act.bpm_snd) chk_snd_bio.isChecked = cfg_act.bpm_snd
        if (chk_vib_bio.isChecked != cfg_act.bpm_vib) chk_vib_bio.isChecked = cfg_act.bpm_vib

        val es_aim = (cfg_act.mod_sel == MetronomoCalc.MOD_AIM)
        lyt_bio_rmp.visibility = if (es_aim) View.GONE else View.VISIBLE
        lyt_aim_pan.visibility = if (es_aim) View.VISIBLE else View.GONE
        lyt_aim_cla.visibility = if (es_aim && !cfg_act.aim_esc_pan) View.VISIBLE else View.GONE
        lyt_aim_f16.visibility = if (es_aim && cfg_act.aim_esc_pan) View.VISIBLE else View.GONE
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (pan_bio.visibility == View.VISIBLE) {
            cerPanBio()
            return
        }
        super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        flg_act = true
        chr_sig_pul = 0.0
        met_eng.rstFas()
        Choreographer.getInstance().removeFrameCallback(cor_vis)
        Choreographer.getInstance().postFrameCallback(cor_vis)
    }

    override fun onPause() {
        super.onPause()
        flg_act = false
        Choreographer.getInstance().removeFrameCallback(cor_vis)
        if (sys_ppg.estaAct()) sys_ppg.detPpg()
        setLed(false)
        refBotAlr()
    }

    override fun onDestroy() {
        if (sys_ppg.estaAct()) sys_ppg.detPpg()
        met_eng.libAud()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(cod_req: Int, prm: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(cod_req, prm, res)
        if (cod_req == REQ_CAM_PRM) {
            if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) arrPpg()
            else Toast.makeText(this, "Camera permission needed for fingertip PPG", Toast.LENGTH_SHORT).show()
        }
    }

    override fun alBpmPpg(bpm_val: Float, ded_ok: Boolean, lin_enc: Boolean, ond_nor: Float) {
        ded_ppg = ded_ok
        lin_ppg = lin_enc
        msj_ppg_err = ""
        if (ded_ok && bpm_val >= 38f && bpm_val <= 195f) {
            bpm_ppg = bpm_val
            flg_bpm_cap = true
            val aho = System.currentTimeMillis()
            if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) {
                if (!flg_bio_anc) {
                    cfg_act.bpm_ini = bpm_val.roundToInt().coerceIn(30, 220)
                    chr_bio_ini = aho
                    flg_bio_anc = true
                    synBioFreq(aho)
                    synWgt()
                }
                met_eng.est_bio = calcEstBio()
            } else if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) {
                actEstAim()
            } else if (cfg_act.mod_sel == MetronomoCalc.MOD_BPM) {
                cfg_act.frq_mhz = ((bpm_val * 1000.0f) / 60.0f).roundToInt()
                    .coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                MetronomoCalc.convClaAPan(cfg_act)
            }
        } else if (!ded_ok) {
            flg_bpm_cap = false
        }
    }

    override fun alErrPpg(msj_err: String) {
        msj_ppg_err = msj_err
        ded_ppg = false
        lin_ppg = false
        flg_bpm_cap = false
        refBotAlr()
        Toast.makeText(this, "PPG: $msj_err", Toast.LENGTH_SHORT).show()
    }

    private fun conmPpg() {
        if (sys_ppg.estaAct()) {
            sys_ppg.detPpg()
            ded_ppg = false
            lin_ppg = false
            flg_bpm_cap = false
            refBotAlr()
            Toast.makeText(this, "Camera PPG stopped", Toast.LENGTH_SHORT).show()
        } else {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAM_PRM)
            } else {
                arrPpg()
            }
        }
    }

    private fun arrPpg() {
        setLed(false)
        flg_bio_anc = false
        flg_bpm_cap = false
        aim_err_ant = -1.0
        sys_ppg.fijModLin(cfg_act.ppg_lin_mod)
        sys_ppg.iniPpg()
        refBotAlr()
        Toast.makeText(this, "Cover main rear camera gently with fingertip", Toast.LENGTH_SHORT).show()
    }

    private fun cicModLin() {
        cfg_act.ppg_lin_mod = (cfg_act.ppg_lin_mod + 1) % 3
        sys_ppg.fijModLin(cfg_act.ppg_lin_mod)
        synWgt()
        refBotAlr()
    }

    private fun lblLin(): String = when (cfg_act.ppg_lin_mod) {
        PpgCamSensor.LIN_OFF -> "🔦 OFF"
        PpgCamSensor.LIN_ON -> "🔦 ON"
        else -> if (sys_ppg.estaAct() && lin_ppg) "🔦 AUTO*" else "🔦 AUTO"
    }

    private fun refBotAlr() {
        btn_ppg.text = when {
            !sys_ppg.estaAct() -> "📷 PPG"
            flg_bpm_cap -> String.format(Locale.US, "♥ %.0f", bpm_ppg)
            ded_ppg -> "♥ ..."
            else -> "📷 Finger"
        }
        val brd_ppg = when {
            !sys_ppg.estaAct() -> 0xFFFF627A.toInt()
            flg_bpm_cap -> 0xFF61F587.toInt()
            else -> 0xFFFFC45B.toInt()
        }
        estPil(btn_ppg, if (sys_ppg.estaAct()) 0xDD123626.toInt() else 0xDD182733.toInt(), brd_ppg)

        btn_lin.text = lblLin()
        val ver_pan = (pan_bio.visibility == View.VISIBLE)
        btn_lin.visibility = if (!ver_pan && (id_led != null || sys_ppg.tieneLed())) View.VISIBLE else View.GONE

        btn_bio.text = if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) "◎ Aim" else "♥ Bio"
        estPil(
            btn_bio,
            if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) 0xDD102E2C.toInt() else 0xDD2F1423.toInt(),
            if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) 0xFF2DD4BF.toInt() else 0xFF61F587.toInt()
        )
        if (ult_w > 0 && ult_h > 0 && !ver_pan) ajtBotAlr(ult_w, ult_h)
    }

    private fun estPil(btn: Button, col_fnd: Int, col_brd: Int) {
        val den = resources.displayMetrics.density
        val fnd = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20f * den
            setColor(col_fnd)
            setStroke(2, col_brd)
        }
        btn.background = fnd
        btn.setTextColor(Color.WHITE)
        btn.isAllCaps = false
        btn.typeface = Typeface.DEFAULT_BOLD
        btn.minWidth = 0; btn.minimumWidth = 0
        btn.minHeight = 0; btn.minimumHeight = 0
        btn.setPadding((14f * den).roundToInt(), (8f * den).roundToInt(), (14f * den).roundToInt(), (8f * den).roundToInt())
    }

    private fun estArb(grp: ViewGroup) {
        val es_hor = (grp is LinearLayout) && (grp.orientation == LinearLayout.HORIZONTAL)
        val num_hij = grp.childCount
        for (i in 0 until num_hij) {
            val vis = grp.getChildAt(i)
            when (vis) {
                is CheckBox -> {
                    vis.setTextColor(Color.WHITE)
                    vis.textSize = 13.5f
                    vis.typeface = Typeface.DEFAULT_BOLD
                    vis.buttonTintList = ColorStateList.valueOf(0xFF61F587.toInt())
                }
                is Button -> {
                    val txt = vis.text?.toString() ?: ""
                    val tag_v = vis.tag?.toString() ?: ""
                    var col_f = 0xFF182733.toInt()
                    var col_b = 0xFF38BDF8.toInt()
                    when {
                        tag_v == "ALM" -> { col_f = 0xFF331119.toInt(); col_b = 0xFFFF334B.toInt() }
                        tag_v == "AIM" -> { col_f = 0xFF102E2C.toInt(); col_b = 0xFF2DD4BF.toInt() }
                        txt.contains("Dial") || txt.contains("Start") -> { col_f = 0xFF123626.toInt(); col_b = 0xFF61F587.toInt() }
                        txt.contains("Bio") || txt.contains("Lock") || txt.contains("Stop") || txt.contains("Relax") || txt.contains("Activate") -> { col_f = 0xFF2F1423.toInt(); col_b = 0xFFFF627A.toInt() }
                        txt.contains("16/23") -> { col_f = 0xFF20183B.toInt(); col_b = 0xFFC79CFF.toInt() }
                        txt.contains("Hz") || txt.contains("🔦") -> { col_f = 0xFF2B2110.toInt(); col_b = 0xFFFFC45B.toInt() }
                    }
                    val den = resources.displayMetrics.density
                    val fnd = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 16f * den
                        setColor(col_f)
                        setStroke(2, col_b)
                    }
                    vis.background = fnd
                    vis.setTextColor(Color.WHITE)
                    vis.isAllCaps = false
                    vis.typeface = Typeface.DEFAULT_BOLD
                    vis.textSize = if (es_hor && num_hij >= 4) 12f else 13f
                    vis.minWidth = 0; vis.minimumWidth = 0
                    vis.minHeight = 0; vis.minimumHeight = 0
                    val ph = ((if (es_hor && num_hij >= 4) 10f else 14f) * den).roundToInt()
                    val pv = (9f * den).roundToInt()
                    vis.setPadding(ph, pv, ph, pv)
                    val lp = vis.layoutParams
                    if (lp is ViewGroup.MarginLayoutParams) {
                        val m = (4f * den).roundToInt()
                        lp.setMargins(m, m, m, m)
                    }
                }
                is ViewGroup -> estArb(vis)
            }
        }
    }

    private fun abrTecHz(al_ok: () -> Unit) {
        val inp = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(String.format(Locale.US, "%.3f", cfg_act.frq_mhz / 1000.0))
        }
        AlertDialog.Builder(this)
            .setTitle("Frequency (0.001 - 40.000 Hz)")
            .setView(inp)
            .setPositiveButton("OK") { _, _ ->
                val v = inp.text.toString().replace(',', '.').toDoubleOrNull()
                if (v != null) {
                    cfg_act.frq_mhz = (v * 1000.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    MetronomoCalc.convClaAPan(cfg_act)
                    if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) { cfg_act.aim_esc_pan = false; aim_err_ant = -1.0; actEstAim() }
                    chr_sig_pul = 0.0; synWgt(); al_ok()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun abrTecPan(al_ok: () -> Unit) {
        val inp = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE
            setText(MetronomoCalc.fmtPan(cfg_act))
        }
        AlertDialog.Builder(this)
            .setTitle("PanIpSys 16/23/16/23")
            .setView(inp)
            .setPositiveButton("OK") { _, _ ->
                val prt = inp.text.toString().trim().split(Regex("[^0-9]+")).filter { it.isNotEmpty() }
                if (prt.isNotEmpty()) {
                    cfg_act.pan_f3 = (prt.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, 15)
                    cfg_act.pan_f4 = (prt.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 22)
                    cfg_act.pan_f5 = (prt.getOrNull(2)?.toIntOrNull() ?: 0).coerceIn(0, 15)
                    cfg_act.pan_f6 = (prt.getOrNull(3)?.toIntOrNull() ?: 0).coerceIn(0, 22)
                    if (cfg_act.pan_f3 == 0 && cfg_act.pan_f4 == 0 && cfg_act.pan_f5 == 0 && cfg_act.pan_f6 == 0) cfg_act.pan_f6 = 1
                    MetronomoCalc.convPanACla(cfg_act)
                    if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) { cfg_act.aim_esc_pan = true; aim_err_ant = -1.0; actEstAim() }
                    else cfg_act.mod_sel = MetronomoCalc.MOD_PAN
                    met_eng.rstFas(); chr_sig_pul = 0.0; synWgt(); al_ok()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun abrTecAlm(al_ok: () -> Unit) {
        val cal_s = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = System.currentTimeMillis() + cfg_act.tz_off.toLong() * 3_600_000L + 900_000L
        }
        val inp = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
            setText(String.format(Locale.US, "%02d:%02d", cal_s.get(Calendar.HOUR_OF_DAY), cal_s.get(Calendar.MINUTE)))
        }
        AlertDialog.Builder(this)
            .setTitle("Alarm Time (UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off})")
            .setView(inp)
            .setPositiveButton("Set") { _, _ ->
                val prt = inp.text.toString().trim().split(Regex("[^0-9]+")).filter { it.isNotEmpty() }
                val hh = prt.getOrNull(0)?.toIntOrNull()
                val mm = prt.getOrNull(1)?.toIntOrNull()
                if (hh != null && mm != null && hh in 0..23 && mm in 0..59) {
                    val aho_n = System.currentTimeMillis()
                    val off_ms = cfg_act.tz_off.toLong() * 3_600_000L
                    val cal_t = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = aho_n + off_ms
                        set(Calendar.HOUR_OF_DAY, hh); set(Calendar.MINUTE, mm)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                    var tgt_utc = cal_t.timeInMillis - off_ms
                    if (tgt_utc <= aho_n + 5000L) tgt_utc += MetronomoCalc.DIA_MS_LNG
                    prgAlm(tgt_utc - aho_n)
                    al_ok()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun prgAlm(dur_ms: Long) {
        val aho = System.currentTimeMillis()
        val dur_ok = dur_ms.coerceAtLeast(15_000L)
        cfg_act.alm_act = true
        cfg_act.chr_alm_ini = aho
        cfg_act.chr_alm_fin = aho + dur_ok
        met_eng.alm_rmp_ini = 0L
        synWgt()
        val min_tot = (dur_ok.toDouble() / 60_000.0).roundToInt().coerceAtLeast(1)
        Toast.makeText(this, "⏰ Activation alarm in ${min_tot}m", Toast.LENGTH_SHORT).show()
    }

    private fun canAlm() {
        cfg_act.alm_act = false
        cfg_act.chr_alm_ini = 0L
        cfg_act.chr_alm_fin = 0L
        met_eng.alm_rmp_ini = 0L
        synWgt()
        Toast.makeText(this, "Alarm canceled", Toast.LENGTH_SHORT).show()
    }

    private fun disAlm(aho: Long) {
        cfg_act.alm_act = false
        cfg_act.chr_alm_ini = 0L
        cfg_act.chr_alm_fin = 0L
        cfg_act.mod_sel = MetronomoCalc.MOD_BIO
        cfg_act.bio_act_dir = true
        cfg_act.bpm_vib = true
        cfg_act.met_act = true
        if (flg_bpm_cap && bpm_ppg >= 38f) cfg_act.bpm_ini = bpm_ppg.roundToInt().coerceIn(30, 220)
        chr_bio_ini = aho
        met_eng.alm_rmp_ini = aho
        chr_sig_pul = 0.0
        synBioFreq(aho)
        synWgt()
        met_eng.vibDob()
        Toast.makeText(this, "⏰ Activation Ramp +${cfg_act.bio_pct}%", Toast.LENGTH_SHORT).show()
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
        if (sys_ppg.estaAct()) return
        Thread {
            if (!sys_ppg.estaAct()) setLed(true)
            try { Thread.sleep(25L) } catch (_: InterruptedException) {}
            if (!sys_ppg.estaAct()) setLed(false)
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

    // Full Observatory Settings dialog (opened via ⚙ around the clock)
    private fun abrCfgDlg() {
        val scr = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 26, 34, 26)
        }
        scr.addView(col)

        val fil_acc = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btn_abr_bio = Button(this).apply { text = "♥ Biofeedback" }
        val btn_abr_aim = Button(this).apply { text = "◎ Aim (±${cfg_act.aim_tol} ∞)" }
        fil_acc.addView(btn_abr_bio)
        fil_acc.addView(btn_abr_aim)
        col.addView(fil_acc)

        val tzs = intArrayOf(0, 1, 2, -5, -8)
        col.addView(Button(this).apply {
            text = "Classic TZ: UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off} (PanIpSys = UTC)"
            setOnClickListener {
                val idx = (tzs.indexOf(cfg_act.tz_off) + 1) % tzs.size
                cfg_act.tz_off = tzs[idx]
                text = "Classic TZ: UTC ${if (cfg_act.tz_off >= 0) "+" else ""}${cfg_act.tz_off} (PanIpSys = UTC)"
                synWgt()
            }
        })

        val txt_tel = TextView(this).apply { typeface = Typeface.MONOSPACE; textSize = 13f; setPadding(0, 10, 0, 8) }
        col.addView(txt_tel)

        val lyt_bpm = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lyt_cla = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lyt_pan = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val btn_mod = Button(this)
        val txt_pan_val = TextView(this).apply { typeface = Typeface.MONOSPACE; textSize = 13.5f; setPadding(0, 6, 0, 6) }

        fun refUI() {
            val aho = System.currentTimeMillis()
            if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) synBioFreq(aho)
            else if (cfg_act.mod_sel == MetronomoCalc.MOD_PAN || (cfg_act.mod_sel == MetronomoCalc.MOD_AIM && cfg_act.aim_esc_pan)) {
                MetronomoCalc.convPanACla(cfg_act)
            } else MetronomoCalc.convClaAPan(cfg_act)

            val per_act = MetronomoCalc.perActMs(cfg_act)
            val eqv_bpm = MetronomoCalc.frqTeoHz(cfg_act) * 60.0
            val mod_lbl = when (cfg_act.mod_sel) {
                MetronomoCalc.MOD_BPM -> "BPM (Beats / Min)"
                MetronomoCalc.MOD_CLA -> "CLASSIC (Hz · 3 dec)"
                MetronomoCalc.MOD_PAN -> "PANIPSYS (16/23/16/23 · UTC)"
                MetronomoCalc.MOD_AIM -> "AIM (±${cfg_act.aim_tol} BPM · ∞)"
                else -> if (cfg_act.bio_act_dir) "BIOFEEDBACK (Activate +${cfg_act.bio_pct}%)" else "BIOFEEDBACK (Relax -${cfg_act.bio_pct}%)"
            }
            btn_mod.text = "Mode: $mod_lbl"
            txt_tel.text = String.format(
                Locale.US, "Tempo: %.1f BPM | %s | %.2f ms\nPanIpSys: %s | Rosary: %s",
                eqv_bpm, MetronomoCalc.fmtHz(cfg_act), per_act, MetronomoCalc.fmtPan(cfg_act),
                if (cfg_act.cnt_ros == 0) "OFF" else "every ${cfg_act.cnt_ros}"
            )
            txt_pan_val.text = "f3:${cfg_act.pan_f3}  f4:${cfg_act.pan_f4}  f5:${cfg_act.pan_f5}  f6:${cfg_act.pan_f6} (${MetronomoCalc.fmtPan(cfg_act)})"
            lyt_bpm.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_BPM) View.VISIBLE else View.GONE
            lyt_cla.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_CLA) View.VISIBLE else View.GONE
            lyt_pan.visibility = if (cfg_act.mod_sel == MetronomoCalc.MOD_PAN) View.VISIBLE else View.GONE
            synWgt()
        }

        btn_mod.setOnClickListener {
            val aho = System.currentTimeMillis()
            val mod_nvo = (cfg_act.mod_sel + 1) % 5
            cfg_act.mod_sel = mod_nvo
            chr_sig_pul = 0.0; met_eng.rstFas()
            if (mod_nvo == MetronomoCalc.MOD_BIO) chr_bio_ini = aho
            refUI()
        }
        col.addView(btn_mod)

        val fil_bpm = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (dlt in intArrayOf(-10, -1, 1, 10)) {
            fil_bpm.addView(Button(this).apply {
                text = if (dlt > 0) "+$dlt" else "$dlt"
                setOnClickListener {
                    val bpm_nvo = (cfg_act.bpm_met + dlt).coerceIn(3, 2400)
                    cfg_act.frq_mhz = ((bpm_nvo * 1000.0) / 60.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
                    chr_sig_pul = 0.0; refUI()
                }
            })
        }
        lyt_bpm.addView(fil_bpm)
        col.addView(lyt_bpm)

        val fil_hz = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fil_hz.addView(Button(this).apply { text = "⌨ Hz (0.000)"; setOnClickListener { abrTecHz { refUI() } } })
        fil_hz.addView(Button(this).apply { text = "⌨ 16/23/16/23"; setOnClickListener { abrTecPan { refUI() } } })
        val tap_ts = ArrayList<Long>()
        fil_hz.addView(Button(this).apply {
            text = "Tap"
            setOnClickListener {
                val aho = System.currentTimeMillis()
                if (tap_ts.isNotEmpty() && aho - tap_ts.last() > 3000L) tap_ts.clear()
                tap_ts.add(aho)
                if (tap_ts.size > 6) tap_ts.removeAt(0)
                if (tap_ts.size >= 2) {
                    val avg = (tap_ts.last() - tap_ts.first()).toDouble() / (tap_ts.size - 1)
                    if (avg >= 25.0) { cfg_act.frq_mhz = (1_000_000.0 / avg).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ); chr_sig_pul = 0.0; refUI() }
                }
            }
        })
        lyt_cla.addView(fil_hz)
        col.addView(lyt_cla)

        lyt_pan.addView(txt_pan_val)
        fun addPanR(lbl: String, max_v: Int, g: () -> Int, s: (Int) -> Unit) {
            val fil = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            fil.addView(TextView(this).apply { text = lbl; typeface = Typeface.MONOSPACE; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            fil.addView(Button(this).apply { text = "-1"; setOnClickListener { s(if (g() <= 0) max_v else g() - 1); met_eng.rstFas(); refUI() } })
            fil.addView(Button(this).apply { text = "+1"; setOnClickListener { s(if (g() >= max_v) 0 else g() + 1); met_eng.rstFas(); refUI() } })
            lyt_pan.addView(fil)
        }
        addPanR("f3 (0..15)", 15, { cfg_act.pan_f3 }) { cfg_act.pan_f3 = it }
        addPanR("f4 (0..22)", 22, { cfg_act.pan_f4 }) { cfg_act.pan_f4 = it }
        addPanR("f5 (0..15)", 15, { cfg_act.pan_f5 }) { cfg_act.pan_f5 = it }
        addPanR("f6 (0..22)", 22, { cfg_act.pan_f6 }) { cfg_act.pan_f6 = it }
        col.addView(lyt_pan)

        val fil_ros = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fil_ros.addView(Button(this).apply { text = "Ros -1"; setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros - 1).coerceAtLeast(0); refUI() } })
        fil_ros.addView(Button(this).apply { text = "Ros +1"; setOnClickListener { cfg_act.cnt_ros = (cfg_act.cnt_ros + 1).coerceAtMost(999); refUI() } })
        col.addView(fil_ros)

        fun addChk(lbl: String, ini: Boolean, onChg: (Boolean) -> Unit) {
            col.addView(CheckBox(this).apply { text = lbl; isChecked = ini; setOnCheckedChangeListener { _, v -> onChg(v); synWgt() } })
        }
        addChk("Engine Active", cfg_act.met_act) { cfg_act.met_act = it; chr_sig_pul = 0.0; met_eng.rstFas() }
        addChk("Visual Orbital Dot (23)", cfg_act.bpm_dot) { cfg_act.bpm_dot = it }
        addChk("Sound (PCM click)", cfg_act.bpm_snd) { cfg_act.bpm_snd = it }
        addChk("Vibration (Haptic)", cfg_act.bpm_vib) { cfg_act.bpm_vib = it }
        addChk("Strobe Flash (Dial + LED)", cfg_act.bpm_str) { cfg_act.bpm_str = it }
        addChk("Classic Analog", cfg_act.cla_ana) { cfg_act.cla_ana = it }
        addChk("Classic Digital & Date", cfg_act.cla_dig) { cfg_act.cla_dig = it }
        addChk("Classic Grid", cfg_act.cla_grd) { cfg_act.cla_grd = it }
        addChk("PanIpSys Analog", cfg_act.pan_ana) { cfg_act.pan_ana = it }
        addChk("PanIpSys Digital & Date", cfg_act.pan_dig) { cfg_act.pan_dig = it }
        addChk("PanIpSys Grid", cfg_act.pan_grd) { cfg_act.pan_grd = it }

        refUI()
        cb_ref_dlg = { refUI() }

        val dlg = AlertDialog.Builder(this)
            .setTitle("1 Watch v1.7.2 · disalter.com (1wise.es)")
            .setView(scr)
            .setPositiveButton("Close", null)
            .create()
        btn_abr_bio.setOnClickListener { dlg.dismiss(); abrPanBio(false) }
        btn_abr_aim.setOnClickListener { dlg.dismiss(); abrPanBio(true) }
        dlg.setOnDismissListener { cb_ref_dlg = null }
        dlg.show()
    }

    private inner class VistaEsf(ctx: Context) : View(ctx) {
        private val pnt_ovl = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pnt_txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
        }
        private val pnt_mon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
        private val rct_arc = RectF()
        private val rct_bpm = RectF()
        private val rct_hud = RectF()
        private val pth_ond = Path()

        // Tapping ♥ BPM directly below the center star opens the Biofeedback / AIM panel
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                return rct_bpm.contains(ev.x, ev.y)
            }
            if (ev.actionMasked == MotionEvent.ACTION_UP && rct_bpm.contains(ev.x, ev.y)) {
                abrPanBio(cfg_act.mod_sel == MetronomoCalc.MOD_AIM)
                return true
            }
            return super.onTouchEvent(ev)
        }

        override fun onDraw(cnv: Canvas) {
            super.onDraw(cnv)
            val aho = System.currentTimeMillis()
            EsferaV172.dibEsf(cnv, aho, cfg_act, met_eng)

            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w * 0.5f
            val cy = h * 0.5f
            val dim = min(w, h)
            val esc = dim / 450f

            // 1. Biofeedback growing arc (green Relax / amber Activate)
            if (cfg_act.mod_sel == MetronomoCalc.MOD_BIO) {
                val prg = calcBioPrg(aho)
                if (prg > 0.0) {
                    val r_bio = dim * 0.435f
                    rct_arc.set(cx - r_bio, cy - r_bio, cx + r_bio, cy + r_bio)
                    pnt_ovl.style = Paint.Style.STROKE
                    pnt_ovl.strokeCap = Paint.Cap.ROUND
                    pnt_ovl.strokeWidth = 3.8f * esc
                    pnt_ovl.color = if (cfg_act.bio_act_dir) 0xFFEAC445.toInt() else 0xFF3DBB78.toInt()
                    cnv.drawArc(rct_arc, -90f, (360.0 * prg).toFloat(), false, pnt_ovl)
                }
            }

            // 2. Unlimited AIM full 360 ring
            if (cfg_act.mod_sel == MetronomoCalc.MOD_AIM) {
                val r_aim = dim * 0.435f
                pnt_ovl.style = Paint.Style.STROKE
                pnt_ovl.strokeWidth = 3.5f * esc
                pnt_ovl.color = when {
                    met_eng.est_bio > 0 -> 0xFF61F587.toInt()
                    met_eng.est_bio < 0 -> 0xFFFF627A.toInt()
                    else -> 0xFF2DD4BF.toInt()
                }
                cnv.drawCircle(cx, cy, r_aim, pnt_ovl)
            }

            // 3. Red Countdown Activation Alarm shrinking arc + MM:SS readout
            if (cfg_act.alm_act && cfg_act.chr_alm_fin > cfg_act.chr_alm_ini) {
                val rem_alm = cfg_act.chr_alm_fin - aho
                if (rem_alm > 0L) {
                    val tot_alm = (cfg_act.chr_alm_fin - cfg_act.chr_alm_ini).coerceAtLeast(1000L).toDouble()
                    val frc_alm = (rem_alm.toDouble() / tot_alm).coerceIn(0.0, 1.0).toFloat()
                    val es_dob = (cfg_act.mod_sel == MetronomoCalc.MOD_BIO || cfg_act.mod_sel == MetronomoCalc.MOD_AIM)
                    val r_alm = dim * (if (es_dob) 0.415f else 0.435f)
                    rct_arc.set(cx - r_alm, cy - r_alm, cx + r_alm, cy + r_alm)
                    pnt_ovl.style = Paint.Style.STROKE
                    pnt_ovl.strokeCap = Paint.Cap.ROUND
                    pnt_ovl.strokeWidth = 4.2f * esc
                    pnt_ovl.color = 0xFFFF334B.toInt()
                    cnv.drawArc(rct_arc, -90f, 360f * frc_alm, false, pnt_ovl)

                    val rem_s = (rem_alm + 999L) / 1000L
                    pnt_mon.textSize = 15f * esc
                    pnt_mon.color = 0xFFFF334B.toInt()
                    cnv.drawText(
                        String.format(Locale.US, "⏰ %02d:%02d", rem_s / 60L, rem_s % 60L),
                        cx, cy - dim * 0.30f, pnt_mon
                    )
                }
            }

            // 4. On-dial ♥ BPM indicator & cadence subtitle right below the center star (like the watch!)
            rct_bpm.set(cx - 88f * esc, cy + 66f * esc, cx + 88f * esc, cy + 136f * esc)
            val txt_bpm = when {
                flg_bpm_cap -> String.format(Locale.US, "♥ %.0f", bpm_ppg)
                sys_ppg.estaAct() && ded_ppg -> "♥ ..."
                sys_ppg.estaAct() -> "♥ ?"
                else -> "♥ --"
            }
            pnt_txt.textSize = 27f * esc
            pnt_txt.color = 0xFFFF627A.toInt()
            cnv.drawText(txt_bpm, cx, cy + 98f * esc, pnt_txt)

            val hz_act = MetronomoCalc.frqTeoHz(cfg_act)
            val txt_sub = when (cfg_act.mod_sel) {
                MetronomoCalc.MOD_BIO -> String.format(
                    Locale.US, "BIO %s%d%% · %.2f Hz",
                    if (cfg_act.bio_act_dir) "+" else "-", cfg_act.bio_pct, hz_act
                )
                MetronomoCalc.MOD_AIM -> String.format(Locale.US, "AIM ±%d · %.3f Hz", cfg_act.aim_tol, hz_act)
                else -> String.format(Locale.US, "%.3f Hz", hz_act)
            }
            pnt_txt.textSize = 13.5f * esc
            pnt_txt.color = when (cfg_act.mod_sel) {
                MetronomoCalc.MOD_BIO -> if (cfg_act.bio_act_dir) 0xFFEAC445.toInt() else 0xFF61F587.toInt()
                MetronomoCalc.MOD_AIM -> when {
                    met_eng.est_bio > 0 -> 0xFF61F587.toInt()
                    met_eng.est_bio < 0 -> 0xFFFF627A.toInt()
                    else -> 0xFF2DD4BF.toInt()
                }
                else -> 0xFFA6AFB0.toInt()
            }
            cnv.drawText(txt_sub, cx, cy + 123f * esc, pnt_txt)

            // 5. Bottom live PPG oscilloscope + lens telemetry strip when PPG is active
            if (sys_ppg.estaAct()) {
                val den = resources.displayMetrics.density
                val hud_w = min(w - 28f * den, dim * 0.94f)
                val hud_h = 84f * den
                val x0 = cx - hud_w * 0.5f
                val y1 = h - 18f * den
                val y0 = y1 - hud_h
                rct_hud.set(x0, y0, x0 + hud_w, y1)

                pnt_ovl.style = Paint.Style.FILL
                pnt_ovl.color = 0xDD101920.toInt()
                cnv.drawRoundRect(rct_hud, 16f * den, 16f * den, pnt_ovl)

                pnt_ovl.style = Paint.Style.STROKE
                pnt_ovl.strokeWidth = 2f
                pnt_ovl.color = if (flg_bpm_cap) 0xFF61F587.toInt() else 0xFFFFC45B.toInt()
                cnv.drawRoundRect(rct_hud, 16f * den, 16f * den, pnt_ovl)

                val lin_inf = when {
                    flg_bpm_cap -> String.format(Locale.US, "♥ %.1f BPM · %s", bpm_ppg, sys_ppg.obtInfoDbg())
                    ded_ppg -> "Measuring beats... hold still · ${sys_ppg.obtInfoDbg()}"
                    else -> "Cover main lens · ${sys_ppg.obtInfoDbg()}"
                }
                pnt_mon.textSize = 11.5f * den
                pnt_mon.color = Color.WHITE
                cnv.drawText(lin_inf, cx, y0 + 20f * den, pnt_mon)

                val cnt_m = sys_ppg.copOnd(buf_ond)
                if (cnt_m > 1) {
                    val ond_x0 = x0 + 14f * den
                    val ond_w = hud_w - 28f * den
                    val ond_cy = y0 + hud_h * 0.68f
                    val ond_amp = hud_h * 0.25f
                    pth_ond.reset()
                    for (i in 0 until cnt_m) {
                        val px = ond_x0 + (i.toFloat() / (cnt_m - 1).toFloat()) * ond_w
                        val py = ond_cy - buf_ond[i] * ond_amp
                        if (i == 0) pth_ond.moveTo(px, py) else pth_ond.lineTo(px, py)
                    }
                    pnt_ovl.style = Paint.Style.STROKE
                    pnt_ovl.strokeWidth = 3f
                    pnt_ovl.color = if (ded_ppg) 0xFF61F587.toInt() else 0xFFFF627A.toInt()
                    cnv.drawPath(pth_ond, pnt_ovl)
                }
            }
        }
    }
}
