// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Wear OS Studio: 4 lossless modes (BPM Cardio, Classic Hz 3-dec, PanIpSys
// 16/23/16/23 UTC, and Biofeedback Relax -5..-20% / Activate +5..+20% over X
// minutes) with 4 outputs (23-ring, vibration, PCM click, optical/LED strobe).
// =============================================================================
package es.panipsys.watchface;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class BiofeedbackActivity extends Activity implements SensorEventListener {

    private static final String PREF_NOM = "panipsys_wch_bio_v172";
    private static final double DIA_MS_DBL = 86_400_000.0;
    private static final long DIA_MS_LNG = 86_400_000L;
    private static final double TOT_F6_DIA = 49_836_032.0;
    private static final long MAX_TIC_F6 = 49_836_031L;
    private static final int MIN_MHZ = 1;
    private static final int MAX_MHZ = 40_000;
    private static final double MIN_PER_MS = 25.0;
    private static final double FAS_DIA = 0.62; // Diastolic peak phase in cardiac cycle
    private static final int REQ_SEN_PRM = 4201;

    private static final int MOD_BPM = 0;
    private static final int MOD_CLA = 1;
    private static final int MOD_PAN = 2;
    private static final int MOD_BIO = 3;

    // Application state (abbreviated Spanish per 1wise standard)
    private int mod_sel = MOD_BIO;
    private boolean dir_act = false; // false = Relax (-%), true = Activate (+%)
    private int bio_pct = 10;        // 5, 10, 15, or 20 percent
    private int bio_min = 5;         // Ramp duration X in minutes (1..60)
    private long chr_bio_ini = 0L;   // Ramp start timestamp (ms)

    private boolean sal_vis = true;
    private boolean sal_vib = true;
    private boolean sal_snd = false;
    private boolean sal_str = false;

    private int frq_mhz = 1000;
    private int pan_f3 = 0;
    private int pan_f4 = 1;
    private int pan_f5 = 0;
    private int pan_f6 = 0;
    private int cnt_ros = 23;

    private float bpm_car = 75.0f;
    private float bpm_ini = 75.0f;
    private boolean sen_ok = false;

    private int idx_sec = 0;
    private long idx_pul = 0L;
    private boolean flg_acc = false;
    private long chr_str_fin = 0L;
    private double chr_sig_pul = 0.0;
    private long ult_utc_tic = -1L;

    // System handles (abbreviated Latin/Greek per 1wise standard)
    private SensorManager sys_sen;
    private Sensor sen_car;
    private Vibrator sys_vib;
    private CameraManager sys_cam;
    private String id_led = null;
    private final Handler hnd_ui = new Handler(Looper.getMainLooper());
    private final AtomicBoolean flg_aud = new AtomicBoolean(false);
    private short[] pcm_nor;
    private short[] pcm_acc;

    private AnilloView vis_ani;
    private View cap_str;
    private TextView txt_est;
    private TextView txt_pan;
    private TextView txt_bio;
    private Button btn_mod;
    private Button btn_dir;
    private LinearLayout lyt_cla;
    private LinearLayout lyt_pan;
    private LinearLayout lyt_bio;

    private final Runnable run_frm = new Runnable() {
        @Override
        public void run() {
            long aho = System.currentTimeMillis();
            if (mod_sel == MOD_BIO && chr_bio_ini == 0L) {
                chr_bio_ini = aho;
            }
            double per_ms = calcPerActMs(aho);

            if (mod_sel == MOD_PAN) {
                long ms_dia = Math.floorMod(aho, DIA_MS_LNG);
                long tic_act = (long) Math.floor((double) ms_dia / per_ms);
                if (ult_utc_tic < 0L) {
                    ult_utc_tic = tic_act;
                    idx_sec = (int) Math.floorMod(tic_act, 23L);
                } else if (tic_act != ult_utc_tic) {
                    ult_utc_tic = tic_act;
                    idx_sec = (int) Math.floorMod(tic_act, 23L);
                    dspPul(aho, false);
                }
            } else {
                double aho_dbl = (double) aho;
                if (chr_sig_pul <= 0.0 || (aho_dbl - chr_sig_pul) > per_ms * 2.0) {
                    chr_sig_pul = aho_dbl + ((mod_sel == MOD_BPM || mod_sel == MOD_BIO) ? (per_ms * FAS_DIA) : per_ms);
                } else if (aho_dbl >= chr_sig_pul) {
                    dspPul(aho, true);
                    chr_sig_pul += per_ms;
                }
            }

            if (mod_sel == MOD_BIO && (aho % 500L) < 20L) {
                synBioCoord(aho);
                refUi(aho);
            }

            boolean str_act = sal_str && (aho < chr_str_fin);
            cap_str.setVisibility(str_act ? View.VISIBLE : View.GONE);
            vis_ani.invalidate();

            hnd_ui.postDelayed(this, 16L);
        }
    };

    @Override
    protected void onCreate(Bundle bnd_est) {
        super.onCreate(bnd_est);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        carCfg();
        iniSen();
        iniUi();
        chr_bio_ini = System.currentTimeMillis();
        refUi(chr_bio_ini);
    }

    @Override
    protected void onResume() {
        super.onResume();
        chr_sig_pul = 0.0;
        ult_utc_tic = -1L;
        if (mod_sel == MOD_BIO || mod_sel == MOD_BPM) {
            regCar();
        }
        hnd_ui.post(run_frm);
    }

    @Override
    protected void onPause() {
        super.onPause();
        hnd_ui.removeCallbacks(run_frm);
        if (sys_sen != null) {
            sys_sen.unregisterListener(this);
        }
        setLed(false);
    }

    private void iniSen() {
        sys_sen = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sys_sen != null) {
            sen_car = sys_sen.getDefaultSensor(Sensor.TYPE_HEART_RATE);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm != null) sys_vib = vm.getDefaultVibrator();
        } else {
            @SuppressWarnings("deprecation")
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            sys_vib = v;
        }
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            try {
                sys_cam = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
                if (sys_cam != null) {
                    for (String cid : sys_cam.getCameraIdList()) {
                        Boolean fls = sys_cam.getCameraCharacteristics(cid)
                            .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                        if (Boolean.TRUE.equals(fls)) {
                            id_led = cid;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
                id_led = null;
            }
        }
        pcm_nor = genClk(880.0, 0.022, 0.45);
        pcm_acc = genClk(1560.0, 0.040, 0.85);
    }

    private void regCar() {
        if (sys_sen == null || sen_car == null) {
            sen_ok = false;
            return;
        }
        if (checkSelfPermission(Manifest.permission.BODY_SENSORS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BODY_SENSORS}, REQ_SEN_PRM);
            return;
        }
        sen_ok = sys_sen.registerListener(this, sen_car, SensorManager.SENSOR_DELAY_FASTEST);
    }

    @Override
    public void onRequestPermissionsResult(int cod_req, String[] prm, int[] res) {
        super.onRequestPermissionsResult(cod_req, prm, res);
        if (cod_req == REQ_SEN_PRM && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            regCar();
            refUi(System.currentTimeMillis());
        }
    }

    @Override
    public void onSensorChanged(SensorEvent evt) {
        if (evt.sensor.getType() == Sensor.TYPE_HEART_RATE && evt.values != null && evt.values.length > 0) {
            float val_bpm = evt.values[0];
            if (val_bpm >= 30.0f && val_bpm <= 220.0f) {
                long aho = System.currentTimeMillis();
                if (!sen_ok) {
                    bpm_ini = val_bpm;
                    chr_bio_ini = aho;
                }
                bpm_car = val_bpm;
                sen_ok = true;
                if (mod_sel == MOD_BIO) {
                    synBioCoord(aho);
                    refUi(aho);
                } else if (mod_sel == MOD_BPM) {
                    frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, Math.round((bpm_car * 1000.0f) / 60.0f)));
                    convClaAPan();
                    refUi(aho);
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void iniUi() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.parseColor("#080D11"));

        ScrollView scr = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(32, 42, 32, 58);
        scr.addView(col);

        TextView tit = new TextView(this);
        tit.setText("1 WATCH · DISALTER.COM\n1WISE.ES HID DIVISION");
        tit.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tit.setTextSize(11f);
        tit.setTextColor(Color.parseColor("#C79CFF"));
        tit.setGravity(Gravity.CENTER);
        col.addView(tit);

        vis_ani = new AnilloView(this);
        LinearLayout.LayoutParams lp_ani = new LinearLayout.LayoutParams(148, 148);
        lp_ani.topMargin = 6;
        lp_ani.bottomMargin = 6;
        col.addView(vis_ani, lp_ani);

        txt_est = new TextView(this);
        txt_est.setTypeface(Typeface.MONOSPACE);
        txt_est.setTextSize(10.5f);
        txt_est.setTextColor(Color.parseColor("#EEF2F1"));
        txt_est.setGravity(Gravity.CENTER);
        col.addView(txt_est);

        // Unified 4-Mode Selector (lossless value preservation across switches)
        btn_mod = new Button(this);
        btn_mod.setTextSize(11f);
        btn_mod.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            int mod_ant = mod_sel;
            int mod_nvo = (mod_sel + 1) % 4;

            if (mod_ant == MOD_PAN) {
                convPanACla();
            } else if (mod_ant == MOD_CLA) {
                convClaAPan();
            } else if (mod_ant == MOD_BIO) {
                synBioCoord(aho);
            }

            mod_sel = mod_nvo;
            chr_sig_pul = 0.0;
            ult_utc_tic = -1L;

            if (mod_sel == MOD_BIO || mod_sel == MOD_BPM) {
                if (mod_sel == MOD_BIO) {
                    bpm_ini = bpm_car;
                    chr_bio_ini = aho;
                    synBioCoord(aho);
                }
                regCar();
            } else {
                if (sys_sen != null) {
                    sys_sen.unregisterListener(this);
                }
                if (mod_sel == MOD_CLA) {
                    double per_ms = calcPerActMs(aho);
                    double ms_dia = (double) Math.floorMod(aho, DIA_MS_LNG);
                    chr_sig_pul = (double) aho + (per_ms - (ms_dia % per_ms));
                }
            }
            grdCfg();
            refUi(aho);
        });
        col.addView(btn_mod);

        // 1. Classic Hz controls (3 decimals, up to 40.000 Hz)
        lyt_cla = new LinearLayout(this);
        lyt_cla.setOrientation(LinearLayout.VERTICAL);
        lyt_cla.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout fil_hz_a = new LinearLayout(this);
        fil_hz_a.setOrientation(LinearLayout.HORIZONTAL);
        fil_hz_a.setGravity(Gravity.CENTER);
        addHzBtn(fil_hz_a, "-1", -1000);
        addHzBtn(fil_hz_a, "-.1", -100);
        addHzBtn(fil_hz_a, "+.1", 100);
        addHzBtn(fil_hz_a, "+1", 1000);
        lyt_cla.addView(fil_hz_a);

        LinearLayout fil_hz_b = new LinearLayout(this);
        fil_hz_b.setOrientation(LinearLayout.HORIZONTAL);
        fil_hz_b.setGravity(Gravity.CENTER);
        addHzBtn(fil_hz_b, "-.01", -10);
        addHzBtn(fil_hz_b, "-.001", -1);
        addHzBtn(fil_hz_b, "+.001", 1);
        addHzBtn(fil_hz_b, "+.01", 10);
        lyt_cla.addView(fil_hz_b);

        LinearLayout fil_pre_hz = new LinearLayout(this);
        fil_pre_hz.setOrientation(LinearLayout.HORIZONTAL);
        fil_pre_hz.setGravity(Gravity.CENTER);
        addPreWch(fil_pre_hz, "1Hz", 1000);
        addPreWch(fil_pre_hz, "1.567", 1567);
        addPreWch(fil_pre_hz, "4Hz", 4000);
        addPreWch(fil_pre_hz, "10Hz", 10000);
        lyt_cla.addView(fil_pre_hz);
        col.addView(lyt_cla);

        // 2. PanIpSys 16/23/16/23 controls + subsequent pseudo-second presets
        lyt_pan = new LinearLayout(this);
        lyt_pan.setOrientation(LinearLayout.VERTICAL);
        lyt_pan.setGravity(Gravity.CENTER_HORIZONTAL);

        txt_pan = new TextView(this);
        txt_pan.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txt_pan.setTextSize(12f);
        txt_pan.setTextColor(Color.parseColor("#61F587"));
        txt_pan.setGravity(Gravity.CENTER);
        lyt_pan.addView(txt_pan);

        addPanRow(lyt_pan, "f3(16)", 15, () -> pan_f3, v -> pan_f3 = v);
        addPanRow(lyt_pan, "f4(23)", 22, () -> pan_f4, v -> pan_f4 = v);
        addPanRow(lyt_pan, "f5(16)", 15, () -> pan_f5, v -> pan_f5 = v);
        addPanRow(lyt_pan, "f6(23)", 22, () -> pan_f6, v -> pan_f6 = v);

        LinearLayout fil_pan_pre = new LinearLayout(this);
        fil_pan_pre.setOrientation(LinearLayout.HORIZONTAL);
        fil_pan_pre.setGravity(Gravity.CENTER);
        addPanPreWch(fil_pan_pre, "1p-s", 0, 1, 0, 0);
        addPanPreWch(fil_pan_pre, "1/2", 0, 0, 8, 0);
        addPanPreWch(fil_pan_pre, "1/4", 0, 0, 4, 0);
        addPanPreWch(fil_pan_pre, "1/16", 0, 0, 1, 0);
        addPanPreWch(fil_pan_pre, "1/23", 0, 0, 0, 16);
        lyt_pan.addView(fil_pan_pre);
        col.addView(lyt_pan);

        // 3. Biofeedback controls: Relax (-%) / Activate (+%), 5/10/15/20%, X minutes
        lyt_bio = new LinearLayout(this);
        lyt_bio.setOrientation(LinearLayout.VERTICAL);
        lyt_bio.setGravity(Gravity.CENTER_HORIZONTAL);

        txt_bio = new TextView(this);
        txt_bio.setTypeface(Typeface.MONOSPACE);
        txt_bio.setTextSize(10.5f);
        txt_bio.setTextColor(Color.parseColor("#61F587"));
        txt_bio.setGravity(Gravity.CENTER);
        lyt_bio.addView(txt_bio);

        btn_dir = new Button(this);
        btn_dir.setTextSize(10.5f);
        btn_dir.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            dir_act = !dir_act;
            bpm_ini = bpm_car;
            chr_bio_ini = aho;
            synBioCoord(aho);
            grdCfg();
            refUi(aho);
        });
        lyt_bio.addView(btn_dir);

        LinearLayout fil_pct = new LinearLayout(this);
        fil_pct.setOrientation(LinearLayout.HORIZONTAL);
        fil_pct.setGravity(Gravity.CENTER);
        addBioBtn(fil_pct, "5%", () -> { bio_pct = 5; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "10%", () -> { bio_pct = 10; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "15%", () -> { bio_pct = 15; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "20%", () -> { bio_pct = 20; chr_bio_ini = System.currentTimeMillis(); });
        lyt_bio.addView(fil_pct);

        LinearLayout fil_dur = new LinearLayout(this);
        fil_dur.setOrientation(LinearLayout.HORIZONTAL);
        fil_dur.setGravity(Gravity.CENTER);
        addBioBtn(fil_dur, "-1m", () -> { bio_min = Math.max(1, bio_min - 1); });
        addBioBtn(fil_dur, "5m", () -> { bio_min = 5; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_dur, "10m", () -> { bio_min = 10; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_dur, "+1m", () -> { bio_min = Math.min(60, bio_min + 1); });
        lyt_bio.addView(fil_dur);

        Button btn_rst = new Button(this);
        btn_rst.setText("Reset Timer");
        btn_rst.setTextSize(10f);
        btn_rst.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            bpm_ini = bpm_car;
            chr_bio_ini = aho;
            synBioCoord(aho);
            refUi(aho);
        });
        lyt_bio.addView(btn_rst);
        col.addView(lyt_bio);

        // 4. Sensory outputs
        addChk(col, "Visual Ring (23)", sal_vis, v -> sal_vis = v);
        addChk(col, "Vibration (Rosary)", sal_vib, v -> sal_vib = v);
        addChk(col, "Sound (PCM Click)", sal_snd, v -> sal_snd = v);
        addChk(col, "Strobe Flash", sal_str, v -> sal_str = v);

        LinearLayout fil_ros = new LinearLayout(this);
        fil_ros.setOrientation(LinearLayout.HORIZONTAL);
        fil_ros.setGravity(Gravity.CENTER);
        Button btn_rm = new Button(this);
        btn_rm.setText("Ros -1");
        btn_rm.setTextSize(10.5f);
        btn_rm.setOnClickListener(v -> {
            cnt_ros = Math.max(0, cnt_ros - 1);
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        Button btn_rp = new Button(this);
        btn_rp.setText("Ros +1");
        btn_rp.setTextSize(10.5f);
        btn_rp.setOnClickListener(v -> {
            cnt_ros = Math.min(999, cnt_ros + 1);
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        fil_ros.addView(btn_rm);
        fil_ros.addView(btn_rp);
        col.addView(fil_ros);

        raiz.addView(scr);

        cap_str = new View(this);
        cap_str.setBackgroundColor(Color.parseColor("#B8EEF2F1"));
        cap_str.setVisibility(View.GONE);
        raiz.addView(cap_str, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(raiz);
    }

    private interface IntGet { int get(); }
    private interface IntSet { void set(int v); }
    private interface BoolSet { void set(boolean v); }

    private void addBioBtn(LinearLayout par, String lbl, Runnable act) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setTextSize(9.5f);
        b.setPadding(6, 4, 6, 4);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            act.run();
            synBioCoord(aho);
            grdCfg();
            refUi(aho);
        });
        par.addView(b);
    }

    private void addPreWch(LinearLayout par, String lbl, int mhz) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setTextSize(9.5f);
        b.setPadding(6, 4, 6, 4);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setOnClickListener(v -> {
            frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, mhz));
            convClaAPan();
            chr_sig_pul = 0.0;
            ult_utc_tic = -1L;
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        par.addView(b);
    }

    private void addPanPreWch(LinearLayout par, String lbl, int f3, int f4, int f5, int f6) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setTextSize(9f);
        b.setPadding(5, 4, 5, 4);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setOnClickListener(v -> {
            pan_f3 = f3;
            pan_f4 = f4;
            pan_f5 = f5;
            pan_f6 = f6;
            convPanACla();
            ult_utc_tic = -1L;
            chr_sig_pul = 0.0;
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        par.addView(b);
    }

    private void addHzBtn(LinearLayout par, String lbl, int dlt) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setTextSize(9.5f);
        b.setPadding(6, 4, 6, 4);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setOnClickListener(v -> {
            frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, frq_mhz + dlt));
            convClaAPan();
            chr_sig_pul = 0.0;
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        par.addView(b);
    }

    private void addPanRow(LinearLayout par, String lbl, int max_v, IntGet g, IntSet s) {
        LinearLayout fil = new LinearLayout(this);
        fil.setOrientation(LinearLayout.HORIZONTAL);
        fil.setGravity(Gravity.CENTER);
        TextView tv = new TextView(this);
        tv.setText(lbl + " ");
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(10.5f);
        tv.setTextColor(Color.parseColor("#CFD8DC"));
        fil.addView(tv);

        Button bm = new Button(this);
        bm.setText("-1");
        bm.setTextSize(10f);
        bm.setMinimumWidth(0);
        bm.setMinWidth(0);
        bm.setOnClickListener(v -> {
            s.set(g.get() <= 0 ? max_v : g.get() - 1);
            convPanACla();
            ult_utc_tic = -1L;
            grdCfg();
            refUi(System.currentTimeMillis());
        });

        Button bp = new Button(this);
        bp.setText("+1");
        bp.setTextSize(10f);
        bp.setMinimumWidth(0);
        bp.setMinWidth(0);
        bp.setOnClickListener(v -> {
            s.set(g.get() >= max_v ? 0 : g.get() + 1);
            convPanACla();
            ult_utc_tic = -1L;
            grdCfg();
            refUi(System.currentTimeMillis());
        });

        fil.addView(bm);
        fil.addView(bp);
        par.addView(fil);
    }

    private void addChk(LinearLayout par, String lbl, boolean ini, BoolSet onChg) {
        CheckBox cb = new CheckBox(this);
        cb.setText(lbl);
        cb.setTextSize(11f);
        cb.setTextColor(Color.parseColor("#EEF2F1"));
        cb.setChecked(ini);
        cb.setOnCheckedChangeListener((btn, val) -> {
            onChg.set(val);
            grdCfg();
        });
        par.addView(cb);
    }

    private double calcBioPrg(long aho) {
        long dur_ms = Math.max(60_000L, (long) bio_min * 60_000L);
        long elp_ms = Math.max(0L, aho - chr_bio_ini);
        return Math.min(1.0, (double) elp_ms / (double) dur_ms);
    }

    private double calcBpmGui(long aho) {
        double ini_d = Math.max(30.0, Math.min(220.0, (double) bpm_ini));
        double prg = calcBioPrg(aho);
        double sgn = dir_act ? 1.0 : -1.0;
        double gui = ini_d * (1.0 + sgn * ((double) bio_pct / 100.0) * prg);
        return Math.max(30.0, Math.min(240.0, gui));
    }

    private void synBioCoord(long aho) {
        double bpm_g = calcBpmGui(aho);
        frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, (int) Math.round((bpm_g * 1000.0) / 60.0)));
        convClaAPan();
    }

    private void refUi(long aho) {
        if (mod_sel == MOD_BIO) {
            synBioCoord(aho);
        } else if (mod_sel == MOD_BPM) {
            frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, Math.round((bpm_car * 1000.0f) / 60.0f)));
            convClaAPan();
        } else if (mod_sel == MOD_PAN) {
            convPanACla();
        } else {
            convClaAPan();
        }

        double per_ms = calcPerActMs(aho);
        double hz_val = 1000.0 / per_ms;
        double bpm_eq = hz_val * 60.0;

        if (mod_sel == MOD_BPM) {
            btn_mod.setText("Mode: BPM (Cardio)");
        } else if (mod_sel == MOD_CLA) {
            btn_mod.setText("Mode: CLASSIC (Hz)");
        } else if (mod_sel == MOD_PAN) {
            btn_mod.setText("Mode: PANIPSYS 16/23");
        } else {
            btn_mod.setText("Mode: BIOFEEDBACK");
        }

        btn_dir.setText(dir_act
            ? ("Activate +" + bio_pct + "% (Faster)")
            : ("Relax -" + bio_pct + "% (Slower)"));

        String str_pan = String.format(Locale.US, "%02d/%02d/%02d/%02d", pan_f3, pan_f4, pan_f5, pan_f6);
        txt_pan.setText("16/23: " + str_pan);

        long dur_s = (long) bio_min * 60L;
        long elp_s = Math.min(dur_s, Math.max(0L, (aho - chr_bio_ini) / 1000L));
        double tgt_b = bpm_ini * (1.0 + (dir_act ? 1.0 : -1.0) * (bio_pct / 100.0));
        txt_bio.setText(String.format(
            Locale.US,
            "♥ %.0f%s → %.1f BPM (%s%d%%)\nTime: %02d:%02d / %02d:00",
            bpm_ini,
            sen_ok ? "" : "(est)",
            tgt_b,
            dir_act ? "+" : "-",
            bio_pct,
            elp_s / 60L,
            elp_s % 60L,
            bio_min
        ));

        txt_est.setText(String.format(
            Locale.US,
            "%.1f BPM · %.3f Hz\n%.1f ms · %s · Ros /%s",
            bpm_eq,
            hz_val,
            per_ms,
            str_pan,
            cnt_ros == 0 ? "OFF" : String.valueOf(cnt_ros)
        ));

        lyt_cla.setVisibility(mod_sel == MOD_CLA ? View.VISIBLE : View.GONE);
        lyt_pan.setVisibility(mod_sel == MOD_PAN ? View.VISIBLE : View.GONE);
        lyt_bio.setVisibility(mod_sel == MOD_BIO ? View.VISIBLE : View.GONE);
    }

    private long ticPanF6() {
        long tot = (((long) pan_f3 * 23L + pan_f4) * 16L + pan_f5) * 23L + pan_f6;
        return tot <= 0L ? 1L : tot;
    }

    private void convClaAPan() {
        int mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, frq_mhz));
        double per_ms = 1_000_000.0 / (double) mhz;
        long tic = Math.max(1L, Math.min(MAX_TIC_F6, Math.round((per_ms * TOT_F6_DIA) / DIA_MS_DBL)));
        pan_f6 = (int) (tic % 23L);
        tic /= 23L;
        pan_f5 = (int) (tic % 16L);
        tic /= 16L;
        pan_f4 = (int) (tic % 23L);
        tic /= 23L;
        pan_f3 = (int) (tic % 16L);
    }

    private void convPanACla() {
        double per_ms = ((double) ticPanF6() * DIA_MS_DBL) / TOT_F6_DIA;
        int mhz = per_ms > 0.0 ? (int) Math.round(1_000_000.0 / per_ms) : MAX_MHZ;
        frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, mhz));
    }

    private double calcPerActMs(long aho) {
        double per_teo;
        if (mod_sel == MOD_BPM) {
            per_teo = 60_000.0 / Math.max(30.0, Math.min(220.0, (double) bpm_car));
        } else if (mod_sel == MOD_BIO) {
            per_teo = 60_000.0 / calcBpmGui(aho);
        } else if (mod_sel == MOD_PAN) {
            per_teo = ((double) ticPanF6() * DIA_MS_DBL) / TOT_F6_DIA;
        } else {
            per_teo = 1_000_000.0 / (double) Math.max(MIN_MHZ, Math.min(MAX_MHZ, frq_mhz));
        }
        return Math.max(MIN_PER_MS, per_teo);
    }

    private void dspPul(long aho, boolean inc_sec) {
        idx_pul++;
        if (inc_sec) {
            idx_sec = (idx_sec + 1) % 23;
        }
        flg_acc = (cnt_ros > 0) && ((idx_pul % (long) cnt_ros) == 0L);

        if (sal_vib) vibPul(flg_acc);
        if (sal_snd) tocPcm(flg_acc ? pcm_acc : pcm_nor);
        if (sal_str) {
            chr_str_fin = aho + 40L;
            if (id_led != null) {
                new Thread(() -> {
                    setLed(true);
                    try { Thread.sleep(25L); } catch (InterruptedException ignored) {}
                    setLed(false);
                }).start();
            }
        }
    }

    private void setLed(boolean enc) {
        if (sys_cam == null || id_led == null) return;
        try { sys_cam.setTorchMode(id_led, enc); } catch (Exception ignored) {}
    }

    private short[] genClk(double hz, double dur_s, double amp) {
        int sr = 22050;
        int len = (int) (sr * dur_s);
        short[] buf = new short[len];
        for (int i = 0; i < len; i++) {
            double t = (double) i / (double) sr;
            double env = Math.exp(-t * 95.0);
            buf[i] = (short) (Math.sin(2.0 * Math.PI * hz * t) * env * amp * Short.MAX_VALUE);
        }
        return buf;
    }

    private void tocPcm(short[] buf) {
        if (!flg_aud.compareAndSet(false, true)) return;
        new Thread(() -> {
            try {
                AudioTrack trk = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                    .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(22050)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                    .setBufferSizeInBytes(buf.length * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
                trk.write(buf, 0, buf.length);
                trk.play();
                Thread.sleep(45L);
                trk.release();
            } catch (Exception ignored) {
            } finally {
                flg_aud.set(false);
            }
        }).start();
    }

    private void vibPul(boolean acc) {
        if (sys_vib == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                sys_vib.vibrate(VibrationEffect.createOneShot(acc ? 65L : 20L, acc ? 255 : 115));
            } else {
                @SuppressWarnings("deprecation")
                long d = acc ? 65L : 20L;
                sys_vib.vibrate(d);
            }
        } catch (Exception ignored) {}
    }

    private void carCfg() {
        SharedPreferences p = getSharedPreferences(PREF_NOM, Context.MODE_PRIVATE);
        mod_sel = Math.max(0, Math.min(3, p.getInt("mod_sel", MOD_BIO)));
        dir_act = p.getBoolean("dir_act", false);
        bio_pct = p.getInt("bio_pct", 10);
        if (bio_pct != 5 && bio_pct != 10 && bio_pct != 15 && bio_pct != 20) bio_pct = 10;
        bio_min = Math.max(1, Math.min(60, p.getInt("bio_min", 5)));
        sal_vis = p.getBoolean("sal_vis", true);
        sal_vib = p.getBoolean("sal_vib", true);
        sal_snd = p.getBoolean("sal_snd", false);
        sal_str = p.getBoolean("sal_str", false);
        frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, p.getInt("frq_mhz", 1000)));
        pan_f3 = Math.max(0, Math.min(15, p.getInt("pan_f3", 0)));
        pan_f4 = Math.max(0, Math.min(22, p.getInt("pan_f4", 1)));
        pan_f5 = Math.max(0, Math.min(15, p.getInt("pan_f5", 0)));
        pan_f6 = Math.max(0, Math.min(22, p.getInt("pan_f6", 0)));
        cnt_ros = Math.max(0, Math.min(999, p.getInt("cnt_ros", 23)));
    }

    private void grdCfg() {
        getSharedPreferences(PREF_NOM, Context.MODE_PRIVATE).edit()
            .putInt("mod_sel", mod_sel)
            .putBoolean("dir_act", dir_act)
            .putInt("bio_pct", bio_pct)
            .putInt("bio_min", bio_min)
            .putBoolean("sal_vis", sal_vis)
            .putBoolean("sal_vib", sal_vib)
            .putBoolean("sal_snd", sal_snd)
            .putBoolean("sal_str", sal_str)
            .putInt("frq_mhz", frq_mhz)
            .putInt("pan_f3", pan_f3)
            .putInt("pan_f4", pan_f4)
            .putInt("pan_f5", pan_f5)
            .putInt("pan_f6", pan_f6)
            .putInt("cnt_ros", cnt_ros)
            .apply();
    }

    private class AnilloView extends View {
        private final Paint pnt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc_bnd = new RectF();

        AnilloView(Context ctx) { super(ctx); }

        @Override
        protected void onDraw(Canvas cnv) {
            super.onDraw(cnv);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float rad = Math.min(cx, cy) - 14f;

            pnt.setStyle(Paint.Style.STROKE);
            pnt.setColor(Color.parseColor("#283945"));
            pnt.setStrokeWidth(2f);
            cnv.drawCircle(cx, cy, rad, pnt);

            if (mod_sel == MOD_BIO) {
                double prg = calcBioPrg(System.currentTimeMillis());
                if (prg > 0.0) {
                    float r_in = rad - 10f;
                    arc_bnd.set(cx - r_in, cy - r_in, cx + r_in, cy + r_in);
                    pnt.setColor(dir_act ? Color.parseColor("#EAC445") : Color.parseColor("#3DBB78"));
                    pnt.setStrokeWidth(3f);
                    cnv.drawArc(arc_bnd, -90f, (float) (360.0 * prg), false, pnt);
                }
            }

            for (int i = 0; i < 23; i++) {
                double ang = Math.toRadians(i * (360.0 / 23.0) - 90.0);
                float px = cx + rad * (float) Math.cos(ang);
                float py = cy + rad * (float) Math.sin(ang);
                boolean act = sal_vis && (i == idx_sec);

                pnt.setStyle(Paint.Style.FILL);
                if (act) {
                    pnt.setColor(flg_acc ? Color.parseColor("#FF627A") : Color.parseColor("#38BDF8"));
                    cnv.drawCircle(px, py, flg_acc ? 8.5f : 6.5f, pnt);
                } else {
                    pnt.setColor(Color.parseColor("#6366F1"));
                    cnv.drawCircle(px, py, 2.2f, pnt);
                }
            }
        }
    }
}
