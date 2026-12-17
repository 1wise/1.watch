// =============================================================================
// Timestamp: 2026-12-17
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// 1 Watch Pulse Studio (Disalter · disalter.com / 1wise.es HID Division):
// - Renders the identical circular 1 Watch dial with FLAG_KEEP_SCREEN_ON so
//   both classic UTC seconds and PanIpSys pseudo-seconds stay live beyond 30s
// - Tap 12 o'clock gear icon to open settings (Keyboard Hz 3-dec, Keyboard
//   16/23/16/23, Sound PCM, Haptic, Strobe, Biofeedback +-5..20pct over X min)
// =============================================================================
package es.panipsys.watchstudio;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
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
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;

public class StudioActivity extends Activity implements SensorEventListener {

    private static final String PREF_NOM = "panipsys_wch_std_v172";
    private static final long EPC_PAN_MS = 1_592_784_000_000L; // 2020-06-22T00:00:00Z
    private static final double DIA_MS_DBL = 86_400_000.0;
    private static final long DIA_MS_LNG = 86_400_000L;
    private static final double TOT_F6_DIA = 49_836_032.0;
    private static final long MAX_TIC_F6 = 49_836_031L;
    private static final int MIN_MHZ = 1;
    private static final int MAX_MHZ = 40_000;
    private static final double MIN_PER_MS = 25.0;
    private static final double FAS_DIA = 0.62;
    private static final int REQ_SEN_PRM = 4201;

    private static final int MOD_BPM = 0;
    private static final int MOD_CLA = 1;
    private static final int MOD_PAN = 2;
    private static final int MOD_BIO = 3;

    // Application state (abbreviated Spanish per 1wise standard)
    private int mod_sel = MOD_CLA;
    private int tz_off = 1;
    private boolean dir_act = false; // false = Relax (-pct), true = Activate (+pct)
    private int bio_pct = 10;
    private int bio_min = 5;
    private long chr_bio_ini = 0L;

    private boolean sal_vis = true;
    private boolean sal_vib = true;
    private boolean sal_snd = true;
    private boolean sal_str = false;

    private boolean cla_ana = true;
    private boolean cla_dig = true;
    private boolean cla_grd = true;
    private boolean pan_ana = true;
    private boolean pan_dig = true;
    private boolean pan_grd = true;
    private boolean bpm_dig = true;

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
    private double fas_pul = 0.0;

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

    private EsferaRelojView vis_esf;
    private ScrollView pan_cfg;
    private TextView txt_est;
    private TextView txt_pan;
    private TextView txt_bio;
    private Button btn_mod;
    private Button btn_dir;
    private Button btn_tz;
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
                double pos_flt = (double) ms_dia / per_ms;
                long tic_act = (long) Math.floor(pos_flt);
                fas_pul = pos_flt - Math.floor(pos_flt);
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
                    boolean es_car = (mod_sel == MOD_BPM || mod_sel == MOD_BIO);
                    chr_sig_pul = aho_dbl + (es_car ? (per_ms * FAS_DIA) : per_ms);
                } else if (aho_dbl >= chr_sig_pul) {
                    dspPul(aho, true);
                    chr_sig_pul += per_ms;
                }
                double rem = Math.max(0.0, chr_sig_pul - aho_dbl);
                fas_pul = 1.0 - Math.min(1.0, rem / per_ms);
            }

            if (mod_sel == MOD_BIO && (aho % 500L) < 20L) {
                synBioCoord(aho);
                if (pan_cfg.getVisibility() == View.VISIBLE) {
                    refUi(aho);
                }
            }

            vis_esf.invalidate();
            hnd_ui.postDelayed(this, 16L);
        }
    };

    @Override
    protected void onCreate(Bundle bnd_est) {
        super.onCreate(bnd_est);
        // Keep Wear OS screen awake indefinitely (>30s WFF limit) for full sessions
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
                } else if (mod_sel == MOD_BPM) {
                    frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, Math.round((bpm_car * 1000.0f) / 60.0f)));
                    convClaAPan();
                }
                if (pan_cfg.getVisibility() == View.VISIBLE) {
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

        // 1. Full-screen identical 1 Watch circular dial (always-on >30s)
        vis_esf = new EsferaRelojView(this);
        raiz.addView(vis_esf, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // 2. Subtle 12 o'clock tap target to toggle Settings overlay
        Button btn_cfg_top = new Button(this);
        btn_cfg_top.setText("⚙");
        btn_cfg_top.setTextSize(14f);
        btn_cfg_top.setTextColor(Color.parseColor("#C79CFF"));
        btn_cfg_top.setBackgroundColor(Color.TRANSPARENT);
        btn_cfg_top.setPadding(0, 0, 0, 0);
        btn_cfg_top.setOnClickListener(v -> {
            refUi(System.currentTimeMillis());
            pan_cfg.setVisibility(View.VISIBLE);
        });
        FrameLayout.LayoutParams lp_top = new FrameLayout.LayoutParams(56, 56, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp_top.topMargin = 14;
        raiz.addView(btn_cfg_top, lp_top);

        // 3. Scrollable Settings Overlay (hidden by default so the watch dial is front & center)
        pan_cfg = new ScrollView(this);
        pan_cfg.setBackgroundColor(Color.parseColor("#EE080D11"));
        pan_cfg.setVisibility(View.GONE);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(28, 36, 28, 60);
        pan_cfg.addView(col);

        Button btn_cer = new Button(this);
        btn_cer.setText("✓ Back to Dial");
        btn_cer.setTextSize(11f);
        btn_cer.setOnClickListener(v -> pan_cfg.setVisibility(View.GONE));
        col.addView(btn_cer);

        TextView tit = new TextView(this);
        tit.setText("1 WATCH · DISALTER.COM\n1WISE.ES HID DIVISION");
        tit.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tit.setTextSize(9.5f);
        tit.setTextColor(Color.parseColor("#C79CFF"));
        tit.setGravity(Gravity.CENTER);
        col.addView(tit);

        txt_est = new TextView(this);
        txt_est.setTypeface(Typeface.MONOSPACE);
        txt_est.setTextSize(10.5f);
        txt_est.setTextColor(Color.parseColor("#EEF2F1"));
        txt_est.setGravity(Gravity.CENTER);
        col.addView(txt_est);

        // Direct Keyboard Entry Bar: [Hz (0.000)] & [16/23/16/23]
        LinearLayout fil_key = new LinearLayout(this);
        fil_key.setOrientation(LinearLayout.HORIZONTAL);
        fil_key.setGravity(Gravity.CENTER);

        Button btn_key_hz = new Button(this);
        btn_key_hz.setText("⌨ Hz (0.000)");
        btn_key_hz.setTextSize(10f);
        btn_key_hz.setOnClickListener(v -> abrTecHz());
        fil_key.addView(btn_key_hz);

        Button btn_key_pan = new Button(this);
        btn_key_pan.setText("⌨ 16/23/16/23");
        btn_key_pan.setTextSize(10f);
        btn_key_pan.setOnClickListener(v -> abrTecPan());
        fil_key.addView(btn_key_pan);
        col.addView(fil_key);

        // Sensory Output Toggles
        addChk(col, "🔊 Sound (PCM Click)", sal_snd, v -> sal_snd = v);
        addChk(col, "📳 Haptic (Vibration)", sal_vib, v -> sal_vib = v);
        addChk(col, "🔵 Pulse Dot (23)", sal_vis, v -> sal_vis = v);
        addChk(col, "⚡ Strobe Flash", sal_str, v -> sal_str = v);

        // Unified 4-Mode Selector
        btn_mod = new Button(this);
        btn_mod.setTextSize(11f);
        btn_mod.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            int mod_ant = mod_sel;
            int mod_nvo = (mod_sel + 1) % 4;
            if (mod_ant == MOD_PAN) convPanACla();
            else if (mod_ant == MOD_CLA) convClaAPan();
            else if (mod_ant == MOD_BIO) synBioCoord(aho);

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
                if (sys_sen != null) sys_sen.unregisterListener(this);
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

        // Classic Hz fine controls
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
        col.addView(lyt_cla);

        // PanIpSys 16/23/16/23 controls
        lyt_pan = new LinearLayout(this);
        lyt_pan.setOrientation(LinearLayout.VERTICAL);
        lyt_pan.setGravity(Gravity.CENTER_HORIZONTAL);
        txt_pan = new TextView(this);
        txt_pan.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txt_pan.setTextSize(11.5f);
        txt_pan.setTextColor(Color.parseColor("#61F587"));
        txt_pan.setGravity(Gravity.CENTER);
        lyt_pan.addView(txt_pan);
        addPanRow(lyt_pan, "f3(16)", 15, () -> pan_f3, v -> pan_f3 = v);
        addPanRow(lyt_pan, "f4(23)", 22, () -> pan_f4, v -> pan_f4 = v);
        addPanRow(lyt_pan, "f5(16)", 15, () -> pan_f5, v -> pan_f5 = v);
        addPanRow(lyt_pan, "f6(23)", 22, () -> pan_f6, v -> pan_f6 = v);
        col.addView(lyt_pan);

        // Biofeedback controls: Relax (-pct) / Activate (+pct), 5/10/15/20, X min
        lyt_bio = new LinearLayout(this);
        lyt_bio.setOrientation(LinearLayout.VERTICAL);
        lyt_bio.setGravity(Gravity.CENTER_HORIZONTAL);
        txt_bio = new TextView(this);
        txt_bio.setTypeface(Typeface.MONOSPACE);
        txt_bio.setTextSize(10f);
        txt_bio.setTextColor(Color.parseColor("#61F587"));
        txt_bio.setGravity(Gravity.CENTER);
        lyt_bio.addView(txt_bio);

        btn_dir = new Button(this);
        btn_dir.setTextSize(10f);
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
        addBioBtn(fil_pct, "5", () -> { bio_pct = 5; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "10", () -> { bio_pct = 10; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "15", () -> { bio_pct = 15; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "20", () -> { bio_pct = 20; chr_bio_ini = System.currentTimeMillis(); });
        lyt_bio.addView(fil_pct);

        LinearLayout fil_dur = new LinearLayout(this);
        fil_dur.setOrientation(LinearLayout.HORIZONTAL);
        fil_dur.setGravity(Gravity.CENTER);
        addBioBtn(fil_dur, "-1m", () -> { bio_min = Math.max(1, bio_min - 1); });
        addBioBtn(fil_dur, "5m", () -> { bio_min = 5; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_dur, "10m", () -> { bio_min = 10; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_dur, "+1m", () -> { bio_min = Math.min(60, bio_min + 1); });
        lyt_bio.addView(fil_dur);
        col.addView(lyt_bio);

        // Time Zone & Rosary controls
        final int[] tzs = new int[]{0, 1, 2, -5, -8};
        btn_tz = new Button(this);
        btn_tz.setTextSize(10f);
        btn_tz.setOnClickListener(v -> {
            int pos = 0;
            for (int i = 0; i < tzs.length; i++) if (tzs[i] == tz_off) pos = i;
            tz_off = tzs[(pos + 1) % tzs.length];
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        col.addView(btn_tz);

        LinearLayout fil_ros = new LinearLayout(this);
        fil_ros.setOrientation(LinearLayout.HORIZONTAL);
        fil_ros.setGravity(Gravity.CENTER);
        Button btn_rm = new Button(this);
        btn_rm.setText("Ros -1");
        btn_rm.setTextSize(10f);
        btn_rm.setOnClickListener(v -> { cnt_ros = Math.max(0, cnt_ros - 1); grdCfg(); refUi(System.currentTimeMillis()); });
        Button btn_rp = new Button(this);
        btn_rp.setText("Ros +1");
        btn_rp.setTextSize(10f);
        btn_rp.setOnClickListener(v -> { cnt_ros = Math.min(999, cnt_ros + 1); grdCfg(); refUi(System.currentTimeMillis()); });
        fil_ros.addView(btn_rm);
        fil_ros.addView(btn_rp);
        col.addView(fil_ros);

        // Layer visibility toggles (matching WFF watch face layers)
        addChk(col, "🟢 Cla Ana", cla_ana, v -> cla_ana = v);
        addChk(col, "🟢 Cla Dig", cla_dig, v -> cla_dig = v);
        addChk(col, "🟢 Cla Grd", cla_grd, v -> cla_grd = v);
        addChk(col, "🟢 Pan Ana", pan_ana, v -> pan_ana = v);
        addChk(col, "🟢 Pan Dig", pan_dig, v -> pan_dig = v);
        addChk(col, "🟢 Pan Grd", pan_grd, v -> pan_grd = v);
        addChk(col, "🟢 BPM Dig", bpm_dig, v -> bpm_dig = v);

        raiz.addView(pan_cfg, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(raiz);
    }

    private void abrTecHz() {
        EditText inp = new EditText(this);
        inp.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        inp.setGravity(Gravity.CENTER);
        inp.setText(String.format(Locale.US, "%.3f", frq_mhz / 1000.0));
        inp.selectAll();

        new AlertDialog.Builder(this)
            .setTitle("Hertz (0.001 - 40.000)")
            .setView(inp)
            .setPositiveButton("OK", (dlg, w) -> {
                String txt = inp.getText().toString().trim().replace(',', '.');
                try {
                    double val_hz = Double.parseDouble(txt);
                    frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, (int) Math.round(val_hz * 1000.0)));
                    convClaAPan();
                    if (mod_sel == MOD_BPM || mod_sel == MOD_BIO) {
                        mod_sel = MOD_CLA;
                        if (sys_sen != null) sys_sen.unregisterListener(this);
                    }
                    chr_sig_pul = 0.0;
                    ult_utc_tic = -1L;
                    grdCfg();
                    refUi(System.currentTimeMillis());
                } catch (Exception ignored) {
                    Toast.makeText(this, "Invalid Hz", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void abrTecPan() {
        EditText inp = new EditText(this);
        inp.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        inp.setGravity(Gravity.CENTER);
        inp.setHint("00/01/00/00");
        inp.setText(String.format(Locale.US, "%02d/%02d/%02d/%02d", pan_f3, pan_f4, pan_f5, pan_f6));
        inp.selectAll();

        new AlertDialog.Builder(this)
            .setTitle("PanIpSys 16/23/16/23")
            .setView(inp)
            .setPositiveButton("OK", (dlg, w) -> {
                String raw = inp.getText().toString().trim();
                String[] prt = raw.split("[^0-9]+");
                try {
                    int[] v = new int[]{0, 0, 0, 0};
                    int cnt = 0;
                    for (String s : prt) {
                        if (!s.isEmpty() && cnt < 4) v[cnt++] = Integer.parseInt(s);
                    }
                    if (cnt == 0) throw new IllegalArgumentException();
                    pan_f3 = Math.max(0, Math.min(15, v[0]));
                    pan_f4 = Math.max(0, Math.min(22, v[1]));
                    pan_f5 = Math.max(0, Math.min(15, v[2]));
                    pan_f6 = Math.max(0, Math.min(22, v[3]));
                    if (pan_f3 == 0 && pan_f4 == 0 && pan_f5 == 0 && pan_f6 == 0) pan_f6 = 1;
                    convPanACla();
                    mod_sel = MOD_PAN;
                    if (sys_sen != null) sys_sen.unregisterListener(this);
                    ult_utc_tic = -1L;
                    chr_sig_pul = 0.0;
                    grdCfg();
                    refUi(System.currentTimeMillis());
                } catch (Exception ignored) {
                    Toast.makeText(this, "Format: 16/23/16/23", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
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
        tv.setTextSize(10f);
        tv.setTextColor(Color.parseColor("#CFD8DC"));
        fil.addView(tv);

        Button bm = new Button(this);
        bm.setText("-1");
        bm.setTextSize(9.5f);
        bm.setMinimumWidth(0);
        bm.setMinWidth(0);
        bm.setOnClickListener(v -> { s.set(g.get() <= 0 ? max_v : g.get() - 1); convPanACla(); ult_utc_tic = -1L; grdCfg(); refUi(System.currentTimeMillis()); });

        Button bp = new Button(this);
        bp.setText("+1");
        bp.setTextSize(9.5f);
        bp.setMinimumWidth(0);
        bp.setMinWidth(0);
        bp.setOnClickListener(v -> { s.set(g.get() >= max_v ? 0 : g.get() + 1); convPanACla(); ult_utc_tic = -1L; grdCfg(); refUi(System.currentTimeMillis()); });

        fil.addView(bm);
        fil.addView(bp);
        par.addView(fil);
    }

    private void addChk(LinearLayout par, String lbl, boolean ini, BoolSet onChg) {
        CheckBox cb = new CheckBox(this);
        cb.setText(lbl);
        cb.setTextSize(10.5f);
        cb.setTextColor(Color.parseColor("#EEF2F1"));
        cb.setChecked(ini);
        cb.setOnCheckedChangeListener((btn, val) -> { onChg.set(val); grdCfg(); });
        par.addView(cb);
    }

    private double calcBioPrg(long aho) {
        long dur_ms = Math.max(60_000L, (long) bio_min * 60_000L);
        return Math.min(1.0, (double) Math.max(0L, aho - chr_bio_ini) / (double) dur_ms);
    }

    private double calcBpmGui(long aho) {
        double ini_d = Math.max(30.0, Math.min(220.0, (double) bpm_ini));
        double gui = ini_d * (1.0 + (dir_act ? 1.0 : -1.0) * ((double) bio_pct / 100.0) * calcBioPrg(aho));
        return Math.max(30.0, Math.min(240.0, gui));
    }

    private void synBioCoord(long aho) {
        frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, (int) Math.round((calcBpmGui(aho) * 1000.0) / 60.0)));
        convClaAPan();
    }

    private void refUi(long aho) {
        if (mod_sel == MOD_BIO) synBioCoord(aho);
        else if (mod_sel == MOD_BPM) {
            frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, Math.round((bpm_car * 1000.0f) / 60.0f)));
            convClaAPan();
        } else if (mod_sel == MOD_PAN) convPanACla();
        else convClaAPan();

        double per_ms = calcPerActMs(aho);
        double hz_val = 1000.0 / per_ms;
        double bpm_eq = hz_val * 60.0;

        if (mod_sel == MOD_BPM) btn_mod.setText("Mode: BPM (Cardio)");
        else if (mod_sel == MOD_CLA) btn_mod.setText("Mode: CLASSIC (Hz)");
        else if (mod_sel == MOD_PAN) btn_mod.setText("Mode: PANIPSYS 16/23");
        else btn_mod.setText("Mode: BIOFEEDBACK");

        btn_dir.setText(dir_act ? ("Activate +" + bio_pct + "pct (Fast)") : ("Relax -" + bio_pct + "pct (Slow)"));
        btn_tz.setText("Classic TZ: UTC " + (tz_off >= 0 ? "+" : "") + tz_off);

        String str_pan = String.format(Locale.US, "%02d/%02d/%02d/%02d", pan_f3, pan_f4, pan_f5, pan_f6);
        txt_pan.setText("16/23: " + str_pan);

        long dur_s = (long) bio_min * 60L;
        long elp_s = Math.min(dur_s, Math.max(0L, (aho - chr_bio_ini) / 1000L));
        double tgt_b = bpm_ini * (1.0 + (dir_act ? 1.0 : -1.0) * (bio_pct / 100.0));
        txt_bio.setText(String.format(Locale.US, "♥ %.0f%s → %.1f BPM\n%02d:%02d / %02d:00",
            bpm_ini, sen_ok ? "" : "(est)", tgt_b, elp_s / 60L, elp_s % 60L, bio_min));

        txt_est.setText(String.format(Locale.US, "%.1f BPM · %.3f Hz\n%.1f ms · %s · Ros /%s",
            bpm_eq, hz_val, per_ms, str_pan, cnt_ros == 0 ? "OFF" : String.valueOf(cnt_ros)));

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
        long tic = Math.max(1L, Math.min(MAX_TIC_F6, Math.round(((1_000_000.0 / mhz) * TOT_F6_DIA) / DIA_MS_DBL)));
        pan_f6 = (int) (tic % 23L); tic /= 23L;
        pan_f5 = (int) (tic % 16L); tic /= 16L;
        pan_f4 = (int) (tic % 23L); tic /= 23L;
        pan_f3 = (int) (tic % 16L);
    }

    private void convPanACla() {
        double per_ms = ((double) ticPanF6() * DIA_MS_DBL) / TOT_F6_DIA;
        frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, per_ms > 0.0 ? (int) Math.round(1_000_000.0 / per_ms) : MAX_MHZ));
    }

    private double calcPerActMs(long aho) {
        double per_teo;
        if (mod_sel == MOD_BPM) per_teo = 60_000.0 / Math.max(30.0, Math.min(220.0, (double) bpm_car));
        else if (mod_sel == MOD_BIO) per_teo = 60_000.0 / calcBpmGui(aho);
        else if (mod_sel == MOD_PAN) per_teo = ((double) ticPanF6() * DIA_MS_DBL) / TOT_F6_DIA;
        else per_teo = 1_000_000.0 / (double) Math.max(MIN_MHZ, Math.min(MAX_MHZ, frq_mhz));
        return Math.max(MIN_PER_MS, per_teo);
    }

    private void dspPul(long aho, boolean inc_sec) {
        idx_pul++;
        if (inc_sec) idx_sec = (idx_sec + 1) % 23;
        flg_acc = (cnt_ros > 0) && ((idx_pul % (long) cnt_ros) == 0L);

        if (sal_vib) vibPul(flg_acc);
        if (sal_snd) tocPcm(flg_acc ? pcm_acc : pcm_nor);
        if (sal_str) {
            chr_str_fin = aho + 42L;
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
            buf[i] = (short) (Math.sin(2.0 * Math.PI * hz * t) * Math.exp(-t * 95.0) * amp * Short.MAX_VALUE);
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
        mod_sel = Math.max(0, Math.min(3, p.getInt("mod_sel", MOD_CLA)));
        tz_off = p.getInt("tz_off", 1);
        dir_act = p.getBoolean("dir_act", false);
        bio_pct = p.getInt("bio_pct", 10);
        if (bio_pct != 5 && bio_pct != 10 && bio_pct != 15 && bio_pct != 20) bio_pct = 10;
        bio_min = Math.max(1, Math.min(60, p.getInt("bio_min", 5)));
        sal_vis = p.getBoolean("sal_vis", true);
        sal_vib = p.getBoolean("sal_vib", true);
        sal_snd = p.getBoolean("sal_snd", true);
        sal_str = p.getBoolean("sal_str", false);
        cla_ana = p.getBoolean("cla_ana", true);
        cla_dig = p.getBoolean("cla_dig", true);
        cla_grd = p.getBoolean("cla_grd", true);
        pan_ana = p.getBoolean("pan_ana", true);
        pan_dig = p.getBoolean("pan_dig", true);
        pan_grd = p.getBoolean("pan_grd", true);
        bpm_dig = p.getBoolean("bpm_dig", true);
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
            .putInt("tz_off", tz_off)
            .putBoolean("dir_act", dir_act)
            .putInt("bio_pct", bio_pct)
            .putInt("bio_min", bio_min)
            .putBoolean("sal_vis", sal_vis)
            .putBoolean("sal_vib", sal_vib)
            .putBoolean("sal_snd", sal_snd)
            .putBoolean("sal_str", sal_str)
            .putBoolean("cla_ana", cla_ana)
            .putBoolean("cla_dig", cla_dig)
            .putBoolean("cla_grd", cla_grd)
            .putBoolean("pan_ana", pan_ana)
            .putBoolean("pan_dig", pan_dig)
            .putBoolean("pan_grd", pan_grd)
            .putBoolean("bpm_dig", bpm_dig)
            .putInt("frq_mhz", frq_mhz)
            .putInt("pan_f3", pan_f3)
            .putInt("pan_f4", pan_f4)
            .putInt("pan_f5", pan_f5)
            .putInt("pan_f6", pan_f6)
            .putInt("cnt_ros", cnt_ros)
            .apply();
    }

    // Identical 450x450 circular watch face renderer (both second hands always live)
    private class EsferaRelojView extends View {
        private final Paint pnt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc_bnd = new RectF();
        private final Path pth_glf = new Path();
        private final int[] col_orb = new int[]{
            Color.parseColor("#38BDF8"),
            Color.parseColor("#61F587"),
            Color.parseColor("#FFC45B"),
            Color.parseColor("#FF627A")
        };

        EsferaRelojView(Context ctx) { super(ctx); }

        @Override
        protected void onDraw(Canvas cnv) {
            super.onDraw(cnv);
            long aho = System.currentTimeMillis();
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;
            float esc = Math.min(w, h) / 450f;

            cnv.drawColor(Color.parseColor("#080D11"));

            // 1. PanIpSys radial grid (23 outer indigo ticks + 4 orbital rings)
            if (pan_grd) {
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setColor(Color.parseColor("#243340"));
                pnt.setStrokeWidth(1.2f * esc);
                for (int r = 0; r < 4; r++) {
                    cnv.drawCircle(cx, cy, (150f - r * 24f) * esc, pnt);
                }
                pnt.setColor(Color.parseColor("#6366F1"));
                pnt.setStrokeWidth(2.0f * esc);
                for (int i = 0; i < 23; i++) {
                    double ang = Math.toRadians(i * (360.0 / 23.0) - 90.0);
                    float r1 = 200f * esc;
                    float r2 = 212f * esc;
                    cnv.drawLine(cx + r1 * (float) Math.cos(ang), cy + r1 * (float) Math.sin(ang),
                                 cx + r2 * (float) Math.cos(ang), cy + r2 * (float) Math.sin(ang), pnt);
                }
            }

            // 2. Classic 12-hour outer ticks
            if (cla_grd) {
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 12; i++) {
                    boolean crd = (i % 3 == 0);
                    pnt.setColor(crd ? Color.parseColor("#EEF2F1") : Color.parseColor("#A6AFB0"));
                    pnt.setStrokeWidth((crd ? 2.4f : 1.6f) * esc);
                    double ang = Math.toRadians(i * 30.0 - 90.0);
                    float r1 = 209f * esc;
                    float r2 = 221f * esc;
                    cnv.drawLine(cx + r1 * (float) Math.cos(ang), cy + r1 * (float) Math.sin(ang),
                                 cx + r2 * (float) Math.cos(ang), cy + r2 * (float) Math.sin(ang), pnt);
                }
            }

            // Biofeedback progress arc
            if (mod_sel == MOD_BIO) {
                double prg = calcBioPrg(aho);
                if (prg > 0.0) {
                    float r_bio = 188f * esc;
                    arc_bnd.set(cx - r_bio, cy - r_bio, cx + r_bio, cy + r_bio);
                    pnt.setStyle(Paint.Style.STROKE);
                    pnt.setColor(dir_act ? Color.parseColor("#EAC445") : Color.parseColor("#3DBB78"));
                    pnt.setStrokeWidth(3.0f * esc);
                    cnv.drawArc(arc_bnd, -90f, (float) (360.0 * prg), false, pnt);
                }
            }

            // Compute exact PanIpSys civil & intraday coordinates
            long d_epc = Math.floorDiv(aho - EPC_PAN_MS, DIA_MS_LNG);
            long d_cyc = Math.floorMod(d_epc, 1461L);
            long ano_n = (Math.floorDiv(d_epc, 1461L) * 4L) + (d_cyc >= 1095L ? 3L : d_cyc / 365L) + 1L;
            long d_ano = d_cyc >= 1095L ? (d_cyc - 1095L) : (d_cyc % 365L);
            long est_n = d_ano >= 273L ? 3L : (d_ano / 91L);
            long d_crt = d_ano >= 273L ? (d_ano - 273L) : (d_ano % 91L);
            long mes_n = est_n * 4L + (d_crt >= 69L ? 3L : (d_crt / 23L)) + 1L;
            long dia_n = d_crt >= 69L ? (d_crt - 69L + 1L) : ((d_crt % 23L) + 1L);

            double ms_dia = (double) Math.floorMod(aho - EPC_PAN_MS, DIA_MS_LNG);
            int f1_v = (int) Math.floor(ms_dia / 5_400_000.0);
            double r_f1 = ms_dia % 5_400_000.0;
            double u_f2 = 5_400_000.0 / 23.0;
            int f2_v = (int) Math.floor(r_f1 / u_f2);
            double pas_365 = Math.floor(((r_f1 % u_f2) / u_f2) * 365.0);
            int p_est = pas_365 >= 273.0 ? 3 : (int) Math.floor(pas_365 / 91.0);
            double p_crt = pas_365 >= 273.0 ? (pas_365 - 273.0) : (pas_365 % 91.0);
            int f3_v = p_est * 4 + (p_crt >= 69.0 ? 3 : (int) Math.floor(p_crt / 23.0));
            int f4_v = (int) (p_crt >= 69.0 ? (p_crt - 69.0) : (p_crt % 23.0));

            // 3. PanIpSys Analog Glyphs (Pentagram, Square, and always-live Pseudo-Second Triangle)
            if (pan_ana) {
                int ano_0 = (int) Math.floorMod(ano_n - 1L, 16L);
                dibPnt(cnv, cx, cy, esc, (float) ((dia_n - 1L) % 23L) * (360f / 23f), 150f - (ano_0 / 4) * 24f, col_orb[ano_0 % 4]);
                dibCua(cnv, cx, cy, esc, f2_v * (360f / 23f), 150f - (f1_v / 4) * 24f, col_orb[f1_v % 4]);
                dibTri(cnv, cx, cy, esc, f4_v * (360f / 23f), 150f - (f3_v / 4) * 24f, col_orb[f3_v % 4]);
            }

            // 4. Orbital Pulse Dot (23 sections) + Strobe Flash
            if (sal_vis) {
                double ang_p = Math.toRadians(idx_sec * (360.0 / 23.0) - 90.0);
                float r_p = 206f * esc;
                float px = cx + r_p * (float) Math.cos(ang_p);
                float py = cy + r_p * (float) Math.sin(ang_p);
                float rad_d = (float) (7.0 * (1.18 - 0.28 * fas_pul)) * esc;
                pnt.setStyle(Paint.Style.FILL);
                pnt.setColor(flg_acc ? Color.parseColor("#FF627A") : Color.parseColor("#38BDF8"));
                cnv.drawCircle(px, py, rad_d, pnt);
            }

            if (sal_str && aho < chr_str_fin) {
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setColor(flg_acc ? Color.parseColor("#E6FF627A") : Color.parseColor("#E6EEF2F1"));
                pnt.setStrokeWidth(6.5f * esc);
                cnv.drawCircle(cx, cy, 214f * esc, pnt);
            }

            // 5. Classic Digital Vertical Clock & +50% Dates (left side)
            if (cla_dig) {
                long ms_loc = aho + (long) tz_off * 3_600_000L;
                Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                cal.setTimeInMillis(ms_loc);
                int hh = cal.get(Calendar.HOUR_OF_DAY);
                int mm = cal.get(Calendar.MINUTE);
                int ss = cal.get(Calendar.SECOND);
                int yy = cal.get(Calendar.YEAR) % 100;
                int mo = cal.get(Calendar.MONTH) + 1;
                int dd = cal.get(Calendar.DAY_OF_MONTH);

                dibTxt(cnv, String.format(Locale.US, "%02d", hh), 76f * esc, 184f * esc, 42f * esc, Color.parseColor("#EEF2F1"));
                dibTxt(cnv, String.format(Locale.US, "%02d", mm), 76f * esc, 238f * esc, 42f * esc, Color.parseColor("#EEF2F1"));
                dibTxt(cnv, String.format(Locale.US, "%02d", ss), 76f * esc, 292f * esc, 42f * esc, Color.parseColor("#61F587"));

                dibTxt(cnv, String.format(Locale.US, "%02d", yy), 152f * esc, 184f * esc, 24f * esc, Color.parseColor("#A6AFB0"));
                dibTxt(cnv, String.format(Locale.US, "%02d", mo), 152f * esc, 220f * esc, 24f * esc, Color.parseColor("#A6AFB0"));
                dibTxt(cnv, String.format(Locale.US, "%02d", dd), 152f * esc, 256f * esc, 24f * esc, Color.parseColor("#38BDF8"));
            }

            // 6. PanIpSys Digital Vertical Clock & +50% Dates (right side, f4 pseudo-second always green)
            if (pan_dig) {
                dibTxt(cnv, String.format(Locale.US, "A%02d", ano_n), 297f * esc, 184f * esc, 24f * esc, Color.parseColor("#C79CFF"));
                dibTxt(cnv, String.format(Locale.US, "%02d", mes_n), 297f * esc, 220f * esc, 24f * esc, Color.parseColor("#C79CFF"));
                dibTxt(cnv, String.format(Locale.US, "%02d", dia_n), 297f * esc, 256f * esc, 24f * esc, Color.parseColor("#FFC45B"));

                dibTxt(cnv, String.format(Locale.US, "%02d", f1_v), 375f * esc, 168f * esc, 36f * esc, Color.parseColor("#C79CFF"));
                dibTxt(cnv, String.format(Locale.US, "%02d", f2_v), 375f * esc, 214f * esc, 36f * esc, Color.parseColor("#C79CFF"));
                dibTxt(cnv, String.format(Locale.US, "%02d", f3_v), 375f * esc, 260f * esc, 36f * esc, Color.parseColor("#D8B4FE"));
                dibTxt(cnv, String.format(Locale.US, "%02d", f4_v), 375f * esc, 306f * esc, 36f * esc, Color.parseColor("#61F587"));
            }

            // 7. Center +50% BPM Digital & Active Frequency Readout
            if (bpm_dig) {
                dibTxt(cnv, String.format(Locale.US, "♥ %.0f", bpm_car), cx, 320f * esc, 27f * esc, Color.parseColor("#FF627A"));
                double hz_act = 1000.0 / calcPerActMs(aho);
                dibTxt(cnv, String.format(Locale.US, "%.3f Hz", hz_act), cx, 344f * esc, 14f * esc, Color.parseColor("#A6AFB0"));
            }

            // 8. Pure UTC Classic Analog Hands (including always-live Red Second Hand)
            if (cla_ana) {
                float ang_h = (float) (((aho % 43_200_000L) / 43_200_000.0) * 360.0);
                float ang_m = (float) (((aho % 3_600_000L) / 3_600_000.0) * 360.0);
                float ang_s = (float) (Math.floor((aho % 60_000L) / 1000.0) * 6.0);

                dibMan(cnv, cx, cy, ang_h, 126f * esc, 16f * esc, 6f * esc, Color.parseColor("#F5F5F5"));
                dibMan(cnv, cx, cy, ang_m, 171f * esc, 18f * esc, 4f * esc, Color.parseColor("#F5F5F5"));
                dibMan(cnv, cx, cy, ang_s, 189f * esc, 26f * esc, 2.2f * esc, Color.parseColor("#FF2B83"));

                pnt.setStyle(Paint.Style.FILL);
                pnt.setColor(Color.parseColor("#FF2B83"));
                cnv.drawCircle(cx, cy, 8f * esc, pnt);
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setColor(Color.parseColor("#172025"));
                pnt.setStrokeWidth(3.5f * esc);
                cnv.drawCircle(cx, cy, 8f * esc, pnt);
            }
        }

        private void dibTxt(Canvas cnv, String txt, float x, float y, float sz, int col) {
            pnt.setStyle(Paint.Style.FILL);
            pnt.setColor(col);
            pnt.setTextSize(sz);
            pnt.setTypeface(Typeface.SANS_SERIF);
            pnt.setTextAlign(Paint.Align.CENTER);
            cnv.drawText(txt, x, y, pnt);
        }

        private void dibMan(Canvas cnv, float cx, float cy, float ang, float lon, float col_l, float gro, int col) {
            cnv.save();
            cnv.rotate(ang, cx, cy);
            pnt.setStyle(Paint.Style.STROKE);
            pnt.setStrokeCap(Paint.Cap.ROUND);
            pnt.setColor(col);
            pnt.setStrokeWidth(gro);
            cnv.drawLine(cx, cy + col_l, cx, cy - lon, pnt);
            cnv.restore();
        }

        private void dibCua(Canvas cnv, float cx, float cy, float esc, float ang, float rad, int col) {
            cnv.save();
            cnv.rotate(ang, cx, cy);
            pnt.setStyle(Paint.Style.STROKE);
            pnt.setColor(col);
            pnt.setStrokeWidth(1.8f * esc);
            float s = 6f * esc;
            float y = cy - rad * esc;
            cnv.drawRect(cx - s, y - s, cx + s, y + s, pnt);
            cnv.restore();
        }

        private void dibTri(Canvas cnv, float cx, float cy, float esc, float ang, float rad, int col) {
            cnv.save();
            cnv.rotate(ang, cx, cy);
            pnt.setStyle(Paint.Style.STROKE);
            pnt.setColor(col);
            pnt.setStrokeWidth(1.9f * esc);
            float y = cy - rad * esc;
            pth_glf.reset();
            pth_glf.moveTo(cx, y - 7.5f * esc);
            pth_glf.lineTo(cx + 6.5f * esc, y + 5.0f * esc);
            pth_glf.lineTo(cx - 6.5f * esc, y + 5.0f * esc);
            pth_glf.close();
            cnv.drawPath(pth_glf, pnt);
            cnv.restore();
        }

        private void dibPnt(Canvas cnv, float cx, float cy, float esc, float ang, float rad, int col) {
            cnv.save();
            cnv.rotate(ang, cx, cy);
            pnt.setStyle(Paint.Style.STROKE);
            pnt.setColor(col);
            pnt.setStrokeWidth(1.6f * esc);
            float y = cy - rad * esc;
            pth_glf.reset();
            for (int i = 0; i < 10; i++) {
                float r_p = (i % 2 == 0 ? 8.5f : 3.6f) * esc;
                double a = Math.toRadians(i * 36.0 - 90.0);
                float px = cx + r_p * (float) Math.cos(a);
                float py = y + r_p * (float) Math.sin(a);
                if (i == 0) pth_glf.moveTo(px, py);
                else pth_glf.lineTo(px, py);
            }
            pth_glf.close();
            cnv.drawPath(pth_glf, pnt);
            cnv.restore();
        }
    }
}
