// =============================================================================
// Timestamp: 2026-12-17
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// 1 Watch Pulse Studio (Disalter · disalter.com / 1wise.es HID Division):
// - Zero-GC VSYNC dial + URGENT_AUDIO metronome thread + WakeLock (>30s)
// - 3-second hold top half -> Settings, 3-second hold bottom half -> Biofeedback
// - 3-tier directional Biofeedback haptics (+-2 BPM, no Rosary jolt in BIO)
// - Programmable Haptic Activation Alarm with live Red Countdown Arc on dial
// =============================================================================
package es.panipsys.watchstudio;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.text.InputType;
import android.util.Log;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

public class StudioActivity extends Activity implements SensorEventListener {

    public static final String EXT_ALM_DIS = "ext_alm_dis";

    private static final String LOG_TAG = "PAN_PULSE";
    private static final String PREF_NOM = "panipsys_wch_std_v172";
    private static final String PRM_HR_36 = "android.permission.health.READ_HEART_RATE";
    private static final long EPC_PAN_MS = 1_592_784_000_000L; // 2020-06-22T00:00:00Z
    private static final double DIA_MS_DBL = 86_400_000.0;
    private static final long DIA_MS_LNG = 86_400_000L;
    private static final double TOT_F6_DIA = 49_836_032.0;
    private static final long MAX_TIC_F6 = 49_836_031L;
    private static final int MIN_MHZ = 1;
    private static final int MAX_MHZ = 40_000;
    private static final double MIN_PER_MS = 25.0;
    private static final double FAS_DIA = 0.62;
    private static final double UMB_BIO_BPM = 2.0;
    private static final long DUR_PRS_MS = 3000L;
    private static final long ALM_RMP_MS = 60_000L; // 60s gentle haptic amplitude ramp
    private static final long LIM_WKL_MS = 3_600_000L;
    private static final int REQ_SEN_PRM = 4201;
    private static final int REQ_ALM_COD = 4202;

    private static final int MOD_BPM = 0;
    private static final int MOD_CLA = 1;
    private static final int MOD_PAN = 2;
    private static final int MOD_BIO = 3;
    private static final int MOD_AIM = 4;

    // Pre-parsed color palette (zero allocations inside onDraw)
    private static final int COL_FND = 0xFF080D11;
    private static final int COL_MEN = 0xFF060A0E;
    private static final int COL_GRD = 0xFF243340;
    private static final int COL_IND = 0xFF6366F1;
    private static final int COL_BLA = 0xFFEEF2F1;
    private static final int COL_MAN = 0xFFF5F5F5;
    private static final int COL_GRI = 0xFFA6AFB0;
    private static final int COL_VIO = 0xFFC79CFF;
    private static final int COL_VCL = 0xFFD8B4FE;
    private static final int COL_VER = 0xFF61F587;
    private static final int COL_BIO_R = 0xFF3DBB78;
    private static final int COL_BIO_A = 0xFFEAC445;
    private static final int COL_ALM = 0xFFFF334B; // Crisp red countdown arc
    private static final int COL_AIM = 0xFF2DD4BF; // Steady teal AIM ring
    private static final int COL_AMB = 0xFFFFC45B;
    private static final int COL_CIA = 0xFF38BDF8;
    private static final int COL_ROS = 0xFFFF627A;
    private static final int COL_SEG = 0xFFFF2B83;
    private static final int COL_PIV = 0xFF172025;
    private static final int COL_STR_A = 0xE6FF627A;
    private static final int COL_STR_N = 0xE6EEF2F1;

    private static final String[] DIG_2 = new String[100];
    static {
        for (int i = 0; i < 100; i++) {
            DIG_2[i] = (i < 10 ? "0" : "") + i;
        }
    }

    // Application state (abbreviated Spanish per 1wise standard)
    private volatile int mod_sel = MOD_CLA;
    private volatile int tz_off = 1;
    private volatile boolean dir_act = false; // false = Relax (-pct), true = Activate (+pct)
    private volatile int bio_pct = 10;
    private volatile int bio_min = 5;
    private volatile long chr_bio_ini = 0L;

    // Haptic Activation Alarm state (Red countdown arc)
    private volatile boolean alm_act = false;
    private volatile long chr_alm_ini = 0L;
    private volatile long chr_alm_fin = 0L;
    private volatile long alm_rmp_ini = 0L;

    private volatile boolean sal_vis = true;
    private volatile boolean sal_vib = true;
    private volatile boolean sal_snd = true;
    private volatile boolean sal_str = false;

    private volatile boolean cla_ana = true;
    private volatile boolean cla_dig = true;
    private volatile boolean cla_grd = true;
    private volatile boolean pan_ana = true;
    private volatile boolean pan_dig = true;
    private volatile boolean pan_grd = true;
    private volatile boolean bpm_dig = true;

    private volatile int frq_mhz = 1000;
    private volatile int pan_f3 = 0;
    private volatile int pan_f4 = 1;
    private volatile int pan_f5 = 0;
    private volatile int pan_f6 = 0;
    private volatile int cnt_ros = 23;

    private volatile float bpm_car = 75.0f;
    private volatile float bpm_ini = 75.0f;
    private volatile boolean sen_ok = false;
    private volatile boolean flg_bpm_cap = false;
    private boolean flg_prm_ped = false;

    private volatile int idx_sec = 0;
    private volatile long idx_pul = 0L;
    private volatile boolean flg_acc = false;
    private volatile int est_bio = 0;

    // Unlimited AIM mode: target +-BPM window (default +-5 BPM) & active scale
    private volatile int aim_tol = 5;
    private volatile boolean aim_esc_pan = false;
    private volatile double aim_err_ant = -1.0;
    private volatile long chr_str_fin = 0L;
    private volatile long ult_pul_up = 0L;
    private volatile double ult_per_ms = 1000.0;
    private double chr_sig_up = 0.0;
    private long ult_utc_tic = -1L;

    // 3-second hold tracking
    private float tap_x0 = 0f;
    private float tap_y0 = 0f;
    private long tap_t0 = 0L;
    private volatile boolean flg_prs = false;
    private boolean flg_dis = false;
    private boolean flg_ign_up = false;
    private volatile int zon_prs = 0; // 1 = top half (Settings), 2 = bottom half (Biofeedback)
    private volatile boolean flg_act = false;

    // System handles (abbreviated Latin/Greek per 1wise standard)
    private SensorManager sys_sen;
    private Sensor sen_car;
    private Vibrator sys_vib;
    private CameraManager sys_cam;
    private PowerManager.WakeLock sys_wkl;
    private String id_led = null;
    private final Handler hnd_ui = new Handler(Looper.getMainLooper());
    private HandlerThread sys_pul_thr;
    private Handler sys_pul_hnd;
    private AudioTrack trk_nor;
    private AudioTrack trk_acc;

    private EsferaRelojView vis_esf;
    private ScrollView pan_cfg;
    private ScrollView pan_bio;
    private TextView txt_est;
    private TextView txt_pan;
    private TextView txt_bio;
    private TextView txt_alm;
    private Button btn_mod;
    private Button btn_dir;
    private Button btn_tz;
    private CheckBox chk_snd_cfg;
    private CheckBox chk_vib_cfg;
    private CheckBox chk_snd_bio;
    private CheckBox chk_vib_bio;
    private TextView tit_bio;
    private Button btn_aim_esc;
    private LinearLayout lyt_cla;
    private LinearLayout lyt_pan;
    private LinearLayout lyt_bio_rmp;
    private LinearLayout lyt_aim;
    private LinearLayout lyt_aim_cla;
    private LinearLayout lyt_aim_pan;

    private final Runnable run_prs = new Runnable() {
        @Override
        public void run() {
            if (!flg_prs || flg_dis) return;
            flg_dis = true;
            flg_prs = false;
            flg_ign_up = true;
            int zon_act = zon_prs;
            zon_prs = 0;
            vibCon();
            if (zon_act == 1) abrPanCfg();
            else if (zon_act == 2) abrPanBio();
        }
    };

    // Drift-free URGENT_AUDIO metronome thread
    private final Runnable run_pul = new Runnable() {
        @Override
        public void run() {
            if (!flg_act) return;
            try {
                long aho_wal = System.currentTimeMillis();
                long aho_up = SystemClock.uptimeMillis();

                // Trigger armed Activation Alarm right on time while app is awake
                if (alm_act && chr_alm_fin > 0L && aho_wal >= chr_alm_fin) {
                    hnd_ui.post(() -> disAlm(System.currentTimeMillis()));
                }

                if (mod_sel == MOD_BIO && chr_bio_ini == 0L) chr_bio_ini = aho_wal;

                double per_ms = calcPerActMs(aho_wal);
                ult_per_ms = per_ms;
                long esp_ms;

                if (mod_sel == MOD_PAN) {
                    long ms_dia = Math.floorMod(aho_wal, DIA_MS_LNG);
                    long tic_act = (long) Math.floor((double) ms_dia / per_ms);
                    if (ult_utc_tic < 0L) {
                        ult_utc_tic = tic_act;
                        idx_sec = (int) Math.floorMod(tic_act, 23L);
                        ult_pul_up = aho_up;
                    } else if (tic_act != ult_utc_tic) {
                        ult_utc_tic = tic_act;
                        idx_sec = (int) Math.floorMod(tic_act, 23L);
                        ult_pul_up = aho_up;
                        dspPul(aho_wal, false);
                    }
                    double sig_wal = (double) (tic_act + 1L) * per_ms;
                    esp_ms = Math.max(4L, Math.min(250L, Math.round(sig_wal - (double) ms_dia)));
                } else {
                    if (chr_sig_up <= 0.0 || ((double) aho_up - chr_sig_up) > per_ms * 2.0) {
                        boolean es_car = (mod_sel == MOD_BPM || mod_sel == MOD_BIO);
                        chr_sig_up = (double) aho_up + (es_car ? (per_ms * FAS_DIA) : per_ms);
                        ult_pul_up = aho_up;
                    } else if ((double) aho_up >= chr_sig_up) {
                        ult_pul_up = aho_up;
                        dspPul(aho_wal, true);
                        chr_sig_up += per_ms;
                        if (chr_sig_up < (double) aho_up) chr_sig_up = (double) aho_up + per_ms;
                    }
                    esp_ms = Math.max(4L, Math.min(250L, Math.round(chr_sig_up - (double) aho_up)));
                }

                if (sys_pul_hnd != null && flg_act) {
                    sys_pul_hnd.postAtTime(this, aho_up + esp_ms);
                }
            } catch (Throwable err) {
                regErr("run_pul", err);
            }
        }
    };

    private long ult_ui_ref = 0L;
    private final Choreographer.FrameCallback cor_vis = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frm_ns) {
            if (!flg_act) return;
            try {
                boolean pan_abr = (pan_bio != null && pan_bio.getVisibility() == View.VISIBLE)
                    || (pan_cfg != null && pan_cfg.getVisibility() == View.VISIBLE);

                long aho = System.currentTimeMillis();
                if ((mod_sel == MOD_BIO || mod_sel == MOD_AIM || alm_act) && (aho - ult_ui_ref) >= 500L) {
                    ult_ui_ref = aho;
                    if (mod_sel == MOD_BIO) synBioCoord(aho);
                    if (pan_abr) refUi(aho);
                }

                if (!pan_abr && vis_esf != null) {
                    vis_esf.invalidate();
                }
            } catch (Throwable err) {
                regErr("cor_vis", err);
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    @Override
    protected void onCreate(Bundle bnd_est) {
        super.onCreate(bnd_est);
        final Thread.UncaughtExceptionHandler hnd_ant = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thr, err) -> {
            regErr("UNCAUGHT_" + thr.getName(), err);
            if (hnd_ant != null) hnd_ant.uncaughtException(thr, err);
        });

        // Allow activation alarm to turn on and display over the lock screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        carCfg();
        iniSen();
        iniAud();
        iniUi();
        long aho = System.currentTimeMillis();
        chr_bio_ini = aho;

        // If woken by AlarmReceiver or if an armed alarm already expired, fire immediately
        boolean es_alm_int = getIntent() != null && getIntent().getBooleanExtra(EXT_ALM_DIS, false);
        if (es_alm_int || (alm_act && chr_alm_fin > 0L && aho >= chr_alm_fin)) {
            disAlm(aho);
        } else {
            refUi(aho);
        }
        Log.i(LOG_TAG, "StudioActivity ready (VSYNC + WakeLock + Red Countdown Alarm)");
    }

    @Override
    protected void onNewIntent(Intent int_nvo) {
        super.onNewIntent(int_nvo);
        setIntent(int_nvo);
        if (int_nvo != null && int_nvo.getBooleanExtra(EXT_ALM_DIS, false)) {
            disAlm(System.currentTimeMillis());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        flg_act = true;
        chr_sig_up = 0.0;
        ult_utc_tic = -1L;
        adqWkl();
        if (bpm_dig || mod_sel == MOD_BIO || mod_sel == MOD_AIM || mod_sel == MOD_BPM) regCar(false);
        if (sys_pul_hnd != null) {
            sys_pul_hnd.removeCallbacks(run_pul);
            sys_pul_hnd.post(run_pul);
        }
        Choreographer.getInstance().removeFrameCallback(cor_vis);
        Choreographer.getInstance().postFrameCallback(cor_vis);
    }

    @Override
    protected void onPause() {
        super.onPause();
        flg_act = false;
        canPrs();
        flg_ign_up = false;
        Choreographer.getInstance().removeFrameCallback(cor_vis);
        if (sys_pul_hnd != null) sys_pul_hnd.removeCallbacks(run_pul);
        if (sys_sen != null) {
            try { sys_sen.unregisterListener(this); } catch (Throwable ignored) {}
        }
        libWkl();
        setLed(false);
    }

    @Override
    protected void onDestroy() {
        flg_act = false;
        canPrs();
        hnd_ui.removeCallbacksAndMessages(null);
        if (sys_pul_hnd != null) sys_pul_hnd.removeCallbacksAndMessages(null);
        if (sys_pul_thr != null) sys_pul_thr.quitSafely();
        libTrk(trk_nor);
        libTrk(trk_acc);
        libWkl();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if ((pan_bio != null && pan_bio.getVisibility() == View.VISIBLE)
                || (pan_cfg != null && pan_cfg.getVisibility() == View.VISIBLE)) {
            cerPan();
            return;
        }
        super.onBackPressed();
    }

    private void adqWkl() {
        try {
            if (sys_wkl != null && !sys_wkl.isHeld()) sys_wkl.acquire(LIM_WKL_MS);
        } catch (Throwable err) {
            regErr("adqWkl", err);
        }
    }

    private void libWkl() {
        try {
            if (sys_wkl != null && sys_wkl.isHeld()) sys_wkl.release();
        } catch (Throwable ignored) {}
    }

    private void canPrs() {
        hnd_ui.removeCallbacks(run_prs);
        flg_prs = false;
        zon_prs = 0;
    }

    private void regErr(String ctx_err, Throwable err) {
        try {
            StringWriter sw = new StringWriter();
            err.printStackTrace(new PrintWriter(sw));
            String chr_log_err = ctx_err + ": " + sw.toString();
            Log.e(LOG_TAG, chr_log_err);
            File sys_fil_err = new File(getFilesDir(), "last_crash.txt");
            try (FileWriter fw = new FileWriter(sys_fil_err, false)) {
                fw.write(chr_log_err);
            }
        } catch (Throwable ignored) {}
    }

    // Schedules the Haptic Activation Alarm and arms the red countdown arc
    private void prgAlm(long dur_ms) {
        long aho = System.currentTimeMillis();
        long dur_ok = Math.max(15_000L, dur_ms);
        alm_act = true;
        chr_alm_ini = aho;
        chr_alm_fin = aho + dur_ok;
        alm_rmp_ini = 0L;
        grdCfg();
        agndSysAlm(chr_alm_fin);
        refUi(aho);
        long min_tot = Math.max(1L, Math.round((double) dur_ok / 60_000.0));
        Toast.makeText(this, "⏰ Activation alarm in " + min_tot + "m", Toast.LENGTH_SHORT).show();
    }

    private void canAlm() {
        alm_act = false;
        chr_alm_ini = 0L;
        chr_alm_fin = 0L;
        alm_rmp_ini = 0L;
        try {
            AlarmManager sys_alm = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (sys_alm != null) sys_alm.cancel(crePiAlm());
        } catch (Throwable ignored) {}
        grdCfg();
        refUi(System.currentTimeMillis());
        Toast.makeText(this, "Alarm canceled", Toast.LENGTH_SHORT).show();
    }

    private PendingIntent crePiAlm() {
        Intent int_rcv = new Intent(this, AlarmReceiver.class);
        return PendingIntent.getBroadcast(
            this, REQ_ALM_COD, int_rcv,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private void agndSysAlm(long fin_ms) {
        try {
            AlarmManager sys_alm = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (sys_alm == null) return;
            PendingIntent pi_alm = crePiAlm();
            sys_alm.cancel(pi_alm);

            boolean pue_exa = (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) || sys_alm.canScheduleExactAlarms();
            if (pue_exa) {
                Intent int_ver = new Intent(this, StudioActivity.class);
                PendingIntent pi_ver = PendingIntent.getActivity(
                    this, REQ_ALM_COD + 1, int_ver,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                sys_alm.setAlarmClock(new AlarmManager.AlarmClockInfo(fin_ms, pi_ver), pi_alm);
            } else {
                // Play-Store safe fallback when exact alarm grant is not enabled
                sys_alm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fin_ms, pi_alm);
            }
        } catch (SecurityException err) {
            try {
                AlarmManager sys_alm = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                if (sys_alm != null) {
                    sys_alm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fin_ms, crePiAlm());
                }
            } catch (Throwable ignored) {}
        } catch (Throwable err) {
            regErr("agndSysAlm", err);
        }
    }

    // Fires when the red countdown hits 00:00: double haptic cue + gentle 60s Activate ramp
    private void disAlm(long aho) {
        if (alm_rmp_ini > 0L && (aho - alm_rmp_ini) < 4000L) return; // Debounce duplicate triggers
        alm_act = false;
        chr_alm_ini = 0L;
        chr_alm_fin = 0L;

        adqWkl();
        mod_sel = MOD_BIO;
        dir_act = true; // Activate (+pct) progressive conditioning ramp
        sal_vib = true;
        if (flg_bpm_cap) bpm_ini = bpm_car;
        chr_bio_ini = aho;
        alm_rmp_ini = aho;
        chr_sig_up = 0.0;
        ult_utc_tic = -1L;

        regCar(false);
        synBioCoord(aho);
        grdCfg();
        refChk();
        refUi(aho);
        cerPan();
        vibDob();
        Toast.makeText(this, "⏰ Activation Ramp +" + bio_pct + "%", Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        try {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) adqWkl();

            if (flg_ign_up) {
                int acc_i = ev.getActionMasked();
                if (acc_i == MotionEvent.ACTION_UP || acc_i == MotionEvent.ACTION_CANCEL) flg_ign_up = false;
                return true;
            }

            boolean pan_abr = (pan_cfg != null && pan_cfg.getVisibility() == View.VISIBLE)
                || (pan_bio != null && pan_bio.getVisibility() == View.VISIBLE);

            if (pan_abr) {
                canPrs();
                return super.dispatchTouchEvent(ev);
            }

            if (vis_esf != null && vis_esf.getWidth() > 0 && vis_esf.getHeight() > 0) {
                int acc = ev.getActionMasked();
                float tx = ev.getX();
                float ty = ev.getY();
                float esc = Math.min(vis_esf.getWidth(), vis_esf.getHeight()) / 450f;

                if (acc == MotionEvent.ACTION_DOWN) {
                    canPrs();
                    tap_x0 = tx;
                    tap_y0 = ty;
                    tap_t0 = System.currentTimeMillis();
                    flg_prs = true;
                    flg_dis = false;
                    zon_prs = (ty < (vis_esf.getHeight() / 2f)) ? 1 : 2;
                    hnd_ui.postDelayed(run_prs, DUR_PRS_MS);
                    return true;
                } else if (acc == MotionEvent.ACTION_POINTER_DOWN) {
                    canPrs();
                    return true;
                } else if (acc == MotionEvent.ACTION_MOVE) {
                    if (flg_prs && Math.hypot(tx - tap_x0, ty - tap_y0) > 95f * esc) canPrs();
                    return true;
                } else if (acc == MotionEvent.ACTION_UP || acc == MotionEvent.ACTION_CANCEL) {
                    canPrs();
                    return true;
                }
            }
        } catch (Throwable err) {
            regErr("dispatchTouchEvent", err);
        }
        return super.dispatchTouchEvent(ev);
    }

    private void iniSen() {
        PowerManager sys_pwr = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (sys_pwr != null) {
            @SuppressWarnings("deprecation")
            int flg_wkl = PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE;
            sys_wkl = sys_pwr.newWakeLock(flg_wkl, "panipsys:watchstudio_awake");
            sys_wkl.setReferenceCounted(false);
        }

        sys_sen = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sys_sen != null) sen_car = sys_sen.getDefaultSensor(Sensor.TYPE_HEART_RATE);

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
                        if (Boolean.TRUE.equals(fls)) { id_led = cid; break; }
                    }
                }
            } catch (Exception ignored) { id_led = null; }
        }
    }

    private void iniAud() {
        sys_pul_thr = new HandlerThread("pan_pul_thr", Process.THREAD_PRIORITY_URGENT_AUDIO);
        sys_pul_thr.start();
        sys_pul_hnd = new Handler(sys_pul_thr.getLooper());
        trk_nor = creTrk(genClk(880.0, 0.022, 0.45));
        trk_acc = creTrk(genClk(1560.0, 0.040, 0.85));
    }

    private AudioTrack creTrk(short[] buf) {
        try {
            int min_b = AudioTrack.getMinBufferSize(
                22050, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int tam_sht = Math.max(buf.length, Math.max(min_b / 2, 1024));
            short[] buf_pad = new short[tam_sht];
            System.arraycopy(buf, 0, buf_pad, 0, buf.length);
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
                .setBufferSizeInBytes(buf_pad.length * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
            trk.write(buf_pad, 0, buf_pad.length);
            return trk;
        } catch (Throwable err) {
            regErr("creTrk", err);
            return null;
        }
    }

    private void libTrk(AudioTrack trk) {
        if (trk == null) return;
        try { trk.stop(); } catch (Throwable ignored) {}
        try { trk.release(); } catch (Throwable ignored) {}
    }

    private String obtPrmCar() {
        return (Build.VERSION.SDK_INT >= 36) ? PRM_HR_36 : Manifest.permission.BODY_SENSORS;
    }

    private void regCar(boolean for_ped) {
        if (sys_sen == null || sen_car == null) { sen_ok = false; return; }
        String prm_car = obtPrmCar();
        if (checkSelfPermission(prm_car) != PackageManager.PERMISSION_GRANTED) {
            if (for_ped || !flg_prm_ped) {
                flg_prm_ped = true;
                requestPermissions(new String[]{prm_car}, REQ_SEN_PRM);
            }
            return;
        }
        try {
            sen_ok = sys_sen.registerListener(this, sen_car, SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Throwable err) {
            regErr("regCar", err);
            sen_ok = false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int cod_req, String[] prm, int[] res) {
        super.onRequestPermissionsResult(cod_req, prm, res);
        if (cod_req == REQ_SEN_PRM && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            regCar(false);
            refUi(System.currentTimeMillis());
        }
    }

    @Override
    public void onSensorChanged(SensorEvent evt) {
        if (evt.sensor.getType() == Sensor.TYPE_HEART_RATE && evt.values != null && evt.values.length > 0) {
            float val_bpm = evt.values[0];
            if (val_bpm >= 30.0f && val_bpm <= 220.0f) {
                long aho = System.currentTimeMillis();
                if (!flg_bpm_cap) {
                    bpm_ini = val_bpm;
                    chr_bio_ini = aho;
                    flg_bpm_cap = true;
                }
                bpm_car = val_bpm;
                sen_ok = true;
                if (mod_sel == MOD_BIO) {
                    synBioCoord(aho);
                } else if (mod_sel == MOD_AIM) {
                    actEstAim(aho);
                } else if (mod_sel == MOD_BPM) {
                    frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, Math.round((bpm_car * 1000.0f) / 60.0f)));
                    convClaAPan();
                }
                if (pan_bio.getVisibility() == View.VISIBLE || pan_cfg.getVisibility() == View.VISIBLE) {
                    refUi(aho);
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void iniUi() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(COL_FND);

        vis_esf = new EsferaRelojView(this);
        raiz.addView(vis_esf, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Biofeedback + Activation Alarm overlay (hold lower half 3s)
        pan_bio = new ScrollView(this);
        pan_bio.setBackgroundColor(COL_MEN);
        pan_bio.setFillViewport(true);
        pan_bio.setVisibility(View.GONE);
        LinearLayout col_bio = new LinearLayout(this);
        col_bio.setOrientation(LinearLayout.VERTICAL);
        col_bio.setGravity(Gravity.CENTER_HORIZONTAL);
        col_bio.setPadding(24, 34, 24, 68);
        pan_bio.addView(col_bio);

        tit_bio = new TextView(this);
        tit_bio.setText("♥ BIOFEEDBACK");
        tit_bio.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tit_bio.setTextSize(13.5f);
        tit_bio.setTextColor(COL_ROS);
        tit_bio.setGravity(Gravity.CENTER);
        col_bio.addView(tit_bio);

        LinearLayout fil_mod_bio = new LinearLayout(this);
        fil_mod_bio.setOrientation(LinearLayout.HORIZONTAL);
        fil_mod_bio.setGravity(Gravity.CENTER);
        Button btn_mod_bio = new Button(this);
        btn_mod_bio.setText("♥ Bio Ramp");
        btn_mod_bio.setOnClickListener(v -> abrPanBioForz());
        Button btn_mod_aim = new Button(this);
        btn_mod_aim.setText("◎ Aim (∞)");
        btn_mod_aim.setTag("AIM");
        btn_mod_aim.setOnClickListener(v -> abrPanAim());
        fil_mod_bio.addView(btn_mod_bio);
        fil_mod_bio.addView(btn_mod_aim);
        col_bio.addView(fil_mod_bio);

        txt_bio = new TextView(this);
        txt_bio.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txt_bio.setTextSize(11f);
        txt_bio.setTextColor(COL_VER);
        txt_bio.setGravity(Gravity.CENTER);
        txt_bio.setPadding(0, 6, 0, 8);
        col_bio.addView(txt_bio);

        LinearLayout fil_bio_top = new LinearLayout(this);
        fil_bio_top.setOrientation(LinearLayout.HORIZONTAL);
        fil_bio_top.setGravity(Gravity.CENTER);

        Button btn_bio_ok = new Button(this);
        btn_bio_ok.setText("✓ Start / Dial");
        btn_bio_ok.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            if (mod_sel != MOD_AIM) mod_sel = MOD_BIO;
            regCar(false);
            if (mod_sel == MOD_BIO) synBioCoord(aho);
            else actEstAim(aho);
            grdCfg();
            cerPan();
        });
        fil_bio_top.addView(btn_bio_ok);

        Button btn_bio_stp = new Button(this);
        btn_bio_stp.setText("⏹ Stop");
        btn_bio_stp.setOnClickListener(v -> {
            boolean era_aim = (mod_sel == MOD_AIM);
            mod_sel = MOD_CLA;
            alm_rmp_ini = 0L;
            aim_err_ant = -1.0;
            chr_sig_up = 0.0;
            ult_utc_tic = -1L;
            grdCfg();
            cerPan();
            Toast.makeText(this, era_aim ? "AIM stopped" : "Biofeedback stopped", Toast.LENGTH_SHORT).show();
        });
        fil_bio_top.addView(btn_bio_stp);
        col_bio.addView(fil_bio_top);

        lyt_bio_rmp = new LinearLayout(this);
        lyt_bio_rmp.setOrientation(LinearLayout.VERTICAL);
        lyt_bio_rmp.setGravity(Gravity.CENTER_HORIZONTAL);
        btn_dir = new Button(this);
        btn_dir.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            dir_act = !dir_act;
            mod_sel = MOD_BIO;
            if (flg_bpm_cap) bpm_ini = bpm_car;
            chr_bio_ini = aho;
            synBioCoord(aho);
            grdCfg();
            refUi(aho);
        });
        lyt_bio_rmp.addView(btn_dir);

        LinearLayout fil_pct = new LinearLayout(this);
        fil_pct.setOrientation(LinearLayout.HORIZONTAL);
        fil_pct.setGravity(Gravity.CENTER);
        addBioBtn(fil_pct, "5%", () -> { bio_pct = 5; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "10%", () -> { bio_pct = 10; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "15%", () -> { bio_pct = 15; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_pct, "20%", () -> { bio_pct = 20; chr_bio_ini = System.currentTimeMillis(); });
        lyt_bio_rmp.addView(fil_pct);

        LinearLayout fil_dur = new LinearLayout(this);
        fil_dur.setOrientation(LinearLayout.HORIZONTAL);
        fil_dur.setGravity(Gravity.CENTER);
        addBioBtn(fil_dur, "-1m", () -> { bio_min = Math.max(1, bio_min - 1); });
        addBioBtn(fil_dur, "5m", () -> { bio_min = 5; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_dur, "10m", () -> { bio_min = 10; chr_bio_ini = System.currentTimeMillis(); });
        addBioBtn(fil_dur, "+1m", () -> { bio_min = Math.min(60, bio_min + 1); });
        lyt_bio_rmp.addView(fil_dur);

        Button btn_anc_bpm = new Button(this);
        btn_anc_bpm.setText("♥ Lock Real BPM");
        btn_anc_bpm.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            mod_sel = MOD_BIO;
            regCar(true);
            bpm_ini = bpm_car;
            chr_bio_ini = aho;
            synBioCoord(aho);
            grdCfg();
            refUi(aho);
            Toast.makeText(this, String.format(Locale.US, "Anchored at %.0f BPM", bpm_ini), Toast.LENGTH_SHORT).show();
        });
        lyt_bio_rmp.addView(btn_anc_bpm);
        col_bio.addView(lyt_bio_rmp);

        // Unlimited AIM mode controls: presets, +-BPM tolerance & both scales
        lyt_aim = new LinearLayout(this);
        lyt_aim.setOrientation(LinearLayout.VERTICAL);
        lyt_aim.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout fil_aim_pre = new LinearLayout(this);
        fil_aim_pre.setOrientation(LinearLayout.HORIZONTAL);
        fil_aim_pre.setGravity(Gravity.CENTER);
        addAimBtn(fil_aim_pre, "1s (60)", () -> {
            aim_esc_pan = false;
            frq_mhz = 1000;
            convClaAPan();
        });
        addAimBtn(fil_aim_pre, "Pan 16×23", () -> {
            aim_esc_pan = true;
            pan_f3 = 0;
            pan_f4 = 1;
            pan_f5 = 0;
            pan_f6 = 0;
            convPanACla();
        });
        addAimBtn(fil_aim_pre, "Pan 365", () -> {
            aim_esc_pan = false;
            frq_mhz = 1555;
            convClaAPan();
        });
        lyt_aim.addView(fil_aim_pre);

        LinearLayout fil_aim_tol = new LinearLayout(this);
        fil_aim_tol.setOrientation(LinearLayout.HORIZONTAL);
        fil_aim_tol.setGravity(Gravity.CENTER);
        addAimBtn(fil_aim_tol, "±3", () -> aim_tol = 3);
        addAimBtn(fil_aim_tol, "±5", () -> aim_tol = 5);
        addAimBtn(fil_aim_tol, "±8", () -> aim_tol = 8);
        addAimBtn(fil_aim_tol, "±10", () -> aim_tol = 10);
        lyt_aim.addView(fil_aim_tol);

        LinearLayout fil_aim_key = new LinearLayout(this);
        fil_aim_key.setOrientation(LinearLayout.HORIZONTAL);
        fil_aim_key.setGravity(Gravity.CENTER);
        Button btn_aim_hz = new Button(this);
        btn_aim_hz.setText("⌨ Hz (0.000)");
        btn_aim_hz.setOnClickListener(v -> abrTecHz());
        Button btn_aim_pan = new Button(this);
        btn_aim_pan.setText("⌨ 16/23/16/23");
        btn_aim_pan.setOnClickListener(v -> abrTecPan());
        fil_aim_key.addView(btn_aim_hz);
        fil_aim_key.addView(btn_aim_pan);
        lyt_aim.addView(fil_aim_key);

        btn_aim_esc = new Button(this);
        btn_aim_esc.setTag("AIM");
        btn_aim_esc.setOnClickListener(v -> {
            aim_esc_pan = !aim_esc_pan;
            grdCfg();
            refUi(System.currentTimeMillis());
        });
        lyt_aim.addView(btn_aim_esc);

        lyt_aim_cla = new LinearLayout(this);
        lyt_aim_cla.setOrientation(LinearLayout.VERTICAL);
        lyt_aim_cla.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout fil_aim_bpm = new LinearLayout(this);
        fil_aim_bpm.setOrientation(LinearLayout.HORIZONTAL);
        fil_aim_bpm.setGravity(Gravity.CENTER);
        addAimBpmBtn(fil_aim_bpm, "-5", -5);
        addAimBpmBtn(fil_aim_bpm, "-1", -1);
        addAimBpmBtn(fil_aim_bpm, "+1", 1);
        addAimBpmBtn(fil_aim_bpm, "+5", 5);
        lyt_aim_cla.addView(fil_aim_bpm);
        LinearLayout fil_aim_hzs = new LinearLayout(this);
        fil_aim_hzs.setOrientation(LinearLayout.HORIZONTAL);
        fil_aim_hzs.setGravity(Gravity.CENTER);
        addHzBtn(fil_aim_hzs, "-.1", -100);
        addHzBtn(fil_aim_hzs, "-.01", -10);
        addHzBtn(fil_aim_hzs, "+.01", 10);
        addHzBtn(fil_aim_hzs, "+.1", 100);
        lyt_aim_cla.addView(fil_aim_hzs);
        lyt_aim.addView(lyt_aim_cla);

        lyt_aim_pan = new LinearLayout(this);
        lyt_aim_pan.setOrientation(LinearLayout.VERTICAL);
        lyt_aim_pan.setGravity(Gravity.CENTER_HORIZONTAL);
        addPanRow(lyt_aim_pan, "f3(16)", 15, () -> pan_f3, v -> pan_f3 = v);
        addPanRow(lyt_aim_pan, "f4(23)", 22, () -> pan_f4, v -> pan_f4 = v);
        addPanRow(lyt_aim_pan, "f5(16)", 15, () -> pan_f5, v -> pan_f5 = v);
        addPanRow(lyt_aim_pan, "f6(23)", 22, () -> pan_f6, v -> pan_f6 = v);
        lyt_aim.addView(lyt_aim_pan);

        col_bio.addView(lyt_aim);

        // Red Countdown Haptic Activation Alarm section
        TextView tit_alm = new TextView(this);
        tit_alm.setText("⏰ ACTIVATION ALARM");
        tit_alm.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tit_alm.setTextSize(12.5f);
        tit_alm.setTextColor(COL_ALM);
        tit_alm.setGravity(Gravity.CENTER);
        tit_alm.setPadding(0, 14, 0, 4);
        col_bio.addView(tit_alm);

        txt_alm = new TextView(this);
        txt_alm.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txt_alm.setTextSize(11f);
        txt_alm.setTextColor(COL_ALM);
        txt_alm.setGravity(Gravity.CENTER);
        txt_alm.setPadding(0, 0, 0, 6);
        col_bio.addView(txt_alm);

        LinearLayout fil_alm_q = new LinearLayout(this);
        fil_alm_q.setOrientation(LinearLayout.HORIZONTAL);
        fil_alm_q.setGravity(Gravity.CENTER);
        addAlmBtn(fil_alm_q, "+1m", () -> prgAlm(60_000L));
        addAlmBtn(fil_alm_q, "+5m", () -> prgAlm(300_000L));
        addAlmBtn(fil_alm_q, "+15m", () -> prgAlm(900_000L));
        addAlmBtn(fil_alm_q, "+30m", () -> prgAlm(1_800_000L));
        col_bio.addView(fil_alm_q);

        LinearLayout fil_alm_c = new LinearLayout(this);
        fil_alm_c.setOrientation(LinearLayout.HORIZONTAL);
        fil_alm_c.setGravity(Gravity.CENTER);
        addAlmBtn(fil_alm_c, "⌨ HH:MM", this::abrTecAlm);
        addAlmBtn(fil_alm_c, "✕ Cancel", this::canAlm);
        col_bio.addView(fil_alm_c);

        chk_snd_bio = addChk(col_bio, "🔊 Sound (PCM Click)", sal_snd, v -> { sal_snd = v; refChk(); });
        chk_vib_bio = addChk(col_bio, "📳 Haptic (Vibration)", sal_vib, v -> { sal_vib = v; refChk(); });

        raiz.addView(pan_bio, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Full Settings overlay (hold upper half 3s)
        pan_cfg = new ScrollView(this);
        pan_cfg.setBackgroundColor(COL_MEN);
        pan_cfg.setFillViewport(true);
        pan_cfg.setVisibility(View.GONE);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(24, 34, 24, 68);
        pan_cfg.addView(col);

        LinearLayout fil_cfg_top = new LinearLayout(this);
        fil_cfg_top.setOrientation(LinearLayout.HORIZONTAL);
        fil_cfg_top.setGravity(Gravity.CENTER);

        Button btn_cer = new Button(this);
        btn_cer.setText("✓ Dial");
        btn_cer.setOnClickListener(v -> cerPan());
        fil_cfg_top.addView(btn_cer);

        Button btn_bio_rap = new Button(this);
        btn_bio_rap.setText("♥ Bio");
        btn_bio_rap.setOnClickListener(v -> abrPanBioForz());
        fil_cfg_top.addView(btn_bio_rap);

        Button btn_aim_top = new Button(this);
        btn_aim_top.setText("◎ Aim");
        btn_aim_top.setTag("AIM");
        btn_aim_top.setOnClickListener(v -> abrPanAim());
        fil_cfg_top.addView(btn_aim_top);
        col.addView(fil_cfg_top);

        TextView tit = new TextView(this);
        tit.setText("1 WATCH · DISALTER.COM\n1WISE.ES HID DIVISION");
        tit.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tit.setTextSize(9.5f);
        tit.setTextColor(COL_VIO);
        tit.setGravity(Gravity.CENTER);
        col.addView(tit);

        txt_est = new TextView(this);
        txt_est.setTypeface(Typeface.MONOSPACE);
        txt_est.setTextSize(10.5f);
        txt_est.setTextColor(COL_BLA);
        txt_est.setGravity(Gravity.CENTER);
        col.addView(txt_est);

        LinearLayout fil_key = new LinearLayout(this);
        fil_key.setOrientation(LinearLayout.HORIZONTAL);
        fil_key.setGravity(Gravity.CENTER);
        Button btn_key_hz = new Button(this);
        btn_key_hz.setText("⌨ Hz (0.000)");
        btn_key_hz.setOnClickListener(v -> abrTecHz());
        fil_key.addView(btn_key_hz);

        Button btn_key_pan = new Button(this);
        btn_key_pan.setText("⌨ 16/23/16/23");
        btn_key_pan.setOnClickListener(v -> abrTecPan());
        fil_key.addView(btn_key_pan);
        col.addView(fil_key);

        chk_snd_cfg = addChk(col, "🔊 Sound (PCM Click)", sal_snd, v -> { sal_snd = v; refChk(); });
        chk_vib_cfg = addChk(col, "📳 Haptic (Vibration)", sal_vib, v -> { sal_vib = v; refChk(); });
        addChk(col, "🔵 Pulse Dot (23)", sal_vis, v -> sal_vis = v);
        addChk(col, "⚡ Strobe Flash", sal_str, v -> sal_str = v);

        btn_mod = new Button(this);
        btn_mod.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            int mod_ant = mod_sel;
            int mod_nvo = (mod_sel + 1) % 5;
            if (mod_ant == MOD_PAN) convPanACla();
            else if (mod_ant == MOD_CLA) convClaAPan();
            else if (mod_ant == MOD_BIO) synBioCoord(aho);

            mod_sel = mod_nvo;
            chr_sig_up = 0.0;
            ult_utc_tic = -1L;

            if (mod_sel == MOD_BIO) {
                abrPanBioForz();
                return;
            } else if (mod_sel == MOD_AIM) {
                abrPanAim();
                return;
            } else if (mod_sel == MOD_BPM) {
                regCar(false);
            }
            grdCfg();
            refUi(aho);
        });
        col.addView(btn_mod);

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

        lyt_pan = new LinearLayout(this);
        lyt_pan.setOrientation(LinearLayout.VERTICAL);
        lyt_pan.setGravity(Gravity.CENTER_HORIZONTAL);
        txt_pan = new TextView(this);
        txt_pan.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        txt_pan.setTextSize(11.5f);
        txt_pan.setTextColor(COL_VER);
        txt_pan.setGravity(Gravity.CENTER);
        lyt_pan.addView(txt_pan);
        addPanRow(lyt_pan, "f3(16)", 15, () -> pan_f3, v -> pan_f3 = v);
        addPanRow(lyt_pan, "f4(23)", 22, () -> pan_f4, v -> pan_f4 = v);
        addPanRow(lyt_pan, "f5(16)", 15, () -> pan_f5, v -> pan_f5 = v);
        addPanRow(lyt_pan, "f6(23)", 22, () -> pan_f6, v -> pan_f6 = v);
        col.addView(lyt_pan);

        final int[] tzs = new int[]{0, 1, 2, -5, -8};
        btn_tz = new Button(this);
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
        btn_rm.setOnClickListener(v -> { cnt_ros = Math.max(0, cnt_ros - 1); grdCfg(); refUi(System.currentTimeMillis()); });
        Button btn_rp = new Button(this);
        btn_rp.setText("Ros +1");
        btn_rp.setOnClickListener(v -> { cnt_ros = Math.min(999, cnt_ros + 1); grdCfg(); refUi(System.currentTimeMillis()); });
        fil_ros.addView(btn_rm);
        fil_ros.addView(btn_rp);
        col.addView(fil_ros);

        addChk(col, "🟢 Cla Ana", cla_ana, v -> cla_ana = v);
        addChk(col, "🟢 Cla Dig", cla_dig, v -> cla_dig = v);
        addChk(col, "🟢 Cla Grd", cla_grd, v -> cla_grd = v);
        addChk(col, "🟢 Pan Ana", pan_ana, v -> pan_ana = v);
        addChk(col, "🟢 Pan Dig", pan_dig, v -> pan_dig = v);
        addChk(col, "🟢 Pan Grd", pan_grd, v -> pan_grd = v);
        addChk(col, "🟢 BPM Dig", bpm_dig, v -> bpm_dig = v);

        Button btn_sal_app = new Button(this);
        btn_sal_app.setText("✕ Exit App");
        btn_sal_app.setOnClickListener(v -> finish());
        col.addView(btn_sal_app);

        raiz.addView(pan_cfg, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        estArb(pan_bio);
        estArb(pan_cfg);
        setContentView(raiz);
    }

    private void abrPanCfg() {
        try {
            pan_bio.setVisibility(View.GONE);
            refChk();
            refUi(System.currentTimeMillis());
            pan_cfg.setVisibility(View.VISIBLE);
            pan_cfg.bringToFront();
            pan_cfg.scrollTo(0, 0);
        } catch (Throwable err) {
            regErr("abrPanCfg", err);
        }
    }

    private void abrPanBio() {
        if (mod_sel == MOD_AIM) {
            abrPanAim();
            return;
        }
        abrPanBioForz();
    }

    private void abrPanBioForz() {
        try {
            long aho = System.currentTimeMillis();
            if (mod_sel != MOD_BIO) {
                mod_sel = MOD_BIO;
                if (flg_bpm_cap) bpm_ini = bpm_car;
                chr_bio_ini = aho;
                chr_sig_up = 0.0;
                ult_utc_tic = -1L;
            }
            regCar(false);
            synBioCoord(aho);
            grdCfg();
            refChk();
            refUi(aho);
            pan_cfg.setVisibility(View.GONE);
            pan_bio.setVisibility(View.VISIBLE);
            pan_bio.bringToFront();
            pan_bio.scrollTo(0, 0);
        } catch (Throwable err) {
            regErr("abrPanBioForz", err);
        }
    }

    private void abrPanAim() {
        try {
            long aho = System.currentTimeMillis();
            mod_sel = MOD_AIM;
            alm_rmp_ini = 0L; // Immediate clean 3-tier AIM haptics (no wake ramp carry-over)
            aim_err_ant = -1.0;
            chr_sig_up = 0.0;
            ult_utc_tic = -1L;
            if (aim_esc_pan) convPanACla();
            else convClaAPan();
            regCar(false);
            actEstAim(aho);
            grdCfg();
            refChk();
            refUi(aho);
            pan_cfg.setVisibility(View.GONE);
            pan_bio.setVisibility(View.VISIBLE);
            pan_bio.bringToFront();
            pan_bio.scrollTo(0, 0);
        } catch (Throwable err) {
            regErr("abrPanAim", err);
        }
    }

    private void cerPan() {
        pan_bio.setVisibility(View.GONE);
        pan_cfg.setVisibility(View.GONE);
        if (vis_esf != null) vis_esf.invalidate();
    }

    private void refChk() {
        if (chk_snd_cfg != null && chk_snd_cfg.isChecked() != sal_snd) chk_snd_cfg.setChecked(sal_snd);
        if (chk_snd_bio != null && chk_snd_bio.isChecked() != sal_snd) chk_snd_bio.setChecked(sal_snd);
        if (chk_vib_cfg != null && chk_vib_cfg.isChecked() != sal_vib) chk_vib_cfg.setChecked(sal_vib);
        if (chk_vib_bio != null && chk_vib_bio.isChecked() != sal_vib) chk_vib_bio.setChecked(sal_vib);
    }

    private void abrTecAlm() {
        long aho = System.currentTimeMillis();
        Calendar cal_sug = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal_sug.setTimeInMillis(aho + (long) tz_off * 3_600_000L + 900_000L);
        EditText inp = new EditText(this);
        inp.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
        estInp(inp);
        inp.setHint("HH:MM");
        inp.setText(DIG_2[cal_sug.get(Calendar.HOUR_OF_DAY)] + ":" + DIG_2[cal_sug.get(Calendar.MINUTE)]);
        inp.selectAll();

        AlertDialog dlg = new AlertDialog.Builder(this)
            .setTitle("Alarm Time (UTC " + (tz_off >= 0 ? "+" : "") + tz_off + ")")
            .setView(inp)
            .setPositiveButton("Set", (d, w) -> {
                String[] prt = inp.getText().toString().trim().split("[^0-9]+");
                try {
                    int[] v = new int[]{0, 0};
                    int cnt = 0;
                    for (String s : prt) if (!s.isEmpty() && cnt < 2) v[cnt++] = Integer.parseInt(s);
                    if (cnt < 2 || v[0] < 0 || v[0] > 23 || v[1] < 0 || v[1] > 59) throw new IllegalArgumentException();

                    long aho_n = System.currentTimeMillis();
                    long off_ms = (long) tz_off * 3_600_000L;
                    Calendar cal_tgt = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                    cal_tgt.setTimeInMillis(aho_n + off_ms);
                    cal_tgt.set(Calendar.HOUR_OF_DAY, v[0]);
                    cal_tgt.set(Calendar.MINUTE, v[1]);
                    cal_tgt.set(Calendar.SECOND, 0);
                    cal_tgt.set(Calendar.MILLISECOND, 0);
                    long tgt_utc = cal_tgt.getTimeInMillis() - off_ms;
                    if (tgt_utc <= aho_n + 5000L) tgt_utc += DIA_MS_LNG;
                    prgAlm(tgt_utc - aho_n);
                } catch (Exception ignored) {
                    Toast.makeText(this, "Use HH:MM (00-23:00-59)", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void abrTecHz() {
        EditText inp = new EditText(this);
        inp.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        estInp(inp);
        inp.setText(String.format(Locale.US, "%.3f", frq_mhz / 1000.0));
        inp.selectAll();

        AlertDialog dlg = new AlertDialog.Builder(this)
            .setTitle("Hertz (0.001 - 40.000)")
            .setView(inp)
            .setPositiveButton("OK", (d, w) -> {
                String txt = inp.getText().toString().trim().replace(',', '.');
                try {
                    double val_hz = Double.parseDouble(txt);
                    frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, (int) Math.round(val_hz * 1000.0)));
                    convClaAPan();
                    if (mod_sel == MOD_AIM) {
                        aim_esc_pan = false;
                        aim_err_ant = -1.0;
                        actEstAim(System.currentTimeMillis());
                    } else if (mod_sel == MOD_BPM || mod_sel == MOD_BIO) {
                        mod_sel = MOD_CLA;
                    }
                    chr_sig_up = 0.0;
                    ult_utc_tic = -1L;
                    grdCfg();
                    refUi(System.currentTimeMillis());
                } catch (Exception ignored) {
                    Toast.makeText(this, "Invalid Hz", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void abrTecPan() {
        EditText inp = new EditText(this);
        inp.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        estInp(inp);
        inp.setHint("00/01/00/00");
        inp.setText(String.format(Locale.US, "%02d/%02d/%02d/%02d", pan_f3, pan_f4, pan_f5, pan_f6));
        inp.selectAll();

        AlertDialog dlg = new AlertDialog.Builder(this)
            .setTitle("PanIpSys 16/23/16/23")
            .setView(inp)
            .setPositiveButton("OK", (d, w) -> {
                String[] prt = inp.getText().toString().trim().split("[^0-9]+");
                try {
                    int[] v = new int[]{0, 0, 0, 0};
                    int cnt = 0;
                    for (String s : prt) if (!s.isEmpty() && cnt < 4) v[cnt++] = Integer.parseInt(s);
                    if (cnt == 0) throw new IllegalArgumentException();
                    pan_f3 = Math.max(0, Math.min(15, v[0]));
                    pan_f4 = Math.max(0, Math.min(22, v[1]));
                    pan_f5 = Math.max(0, Math.min(15, v[2]));
                    pan_f6 = Math.max(0, Math.min(22, v[3]));
                    if (pan_f3 == 0 && pan_f4 == 0 && pan_f5 == 0 && pan_f6 == 0) pan_f6 = 1;
                    convPanACla();
                    if (mod_sel == MOD_AIM) {
                        aim_esc_pan = true;
                        aim_err_ant = -1.0;
                        actEstAim(System.currentTimeMillis());
                    } else {
                        mod_sel = MOD_PAN;
                    }
                    ult_utc_tic = -1L;
                    chr_sig_up = 0.0;
                    grdCfg();
                    refUi(System.currentTimeMillis());
                } catch (Exception ignored) {
                    Toast.makeText(this, "Format: 16/23/16/23", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .create();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void estInp(EditText inp) {
        inp.setGravity(Gravity.CENTER);
        inp.setTextColor(Color.WHITE);
        inp.setHintTextColor(0xFF9AA8B2);
        inp.setBackgroundColor(0xFF182733);
        inp.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        inp.setTextSize(18f);
        inp.setPadding(16, 14, 16, 14);
    }

    private interface IntGet { int get(); }
    private interface IntSet { void set(int v); }
    private interface BoolSet { void set(boolean v); }

    private void addAlmBtn(LinearLayout par, String lbl, Runnable act) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setTag("ALM");
        b.setOnClickListener(v -> act.run());
        par.addView(b);
    }

    private void addBioBtn(LinearLayout par, String lbl, Runnable act) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            mod_sel = MOD_BIO;
            act.run();
            synBioCoord(aho);
            grdCfg();
            refUi(aho);
        });
        par.addView(b);
    }

    private void addAimBtn(LinearLayout par, String lbl, Runnable act) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setTag("AIM");
        b.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            mod_sel = MOD_AIM;
            alm_rmp_ini = 0L;
            act.run();
            aim_err_ant = -1.0;
            chr_sig_up = 0.0;
            ult_utc_tic = -1L;
            actEstAim(aho);
            grdCfg();
            refUi(aho);
        });
        par.addView(b);
    }

    private void addAimBpmBtn(LinearLayout par, String lbl, int dlt_bpm) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            double bpm_act = 60_000.0 / calcPerActMs(aho);
            double bpm_nvo = Math.max(20.0, Math.min(300.0, Math.round(bpm_act) + dlt_bpm));
            frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, (int) Math.round((bpm_nvo * 1000.0) / 60.0)));
            aim_esc_pan = false;
            aim_err_ant = -1.0;
            convClaAPan();
            chr_sig_up = 0.0;
            ult_utc_tic = -1L;
            actEstAim(aho);
            grdCfg();
            refUi(aho);
        });
        par.addView(b);
    }

    private void addHzBtn(LinearLayout par, String lbl, int dlt) {
        Button b = new Button(this);
        b.setText(lbl);
        b.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            frq_mhz = Math.max(MIN_MHZ, Math.min(MAX_MHZ, frq_mhz + dlt));
            if (mod_sel == MOD_AIM) {
                aim_esc_pan = false;
                aim_err_ant = -1.0;
                actEstAim(aho);
            }
            convClaAPan();
            chr_sig_up = 0.0;
            ult_utc_tic = -1L;
            grdCfg();
            refUi(aho);
        });
        par.addView(b);
    }

    private void addPanRow(LinearLayout par, String lbl, int max_v, IntGet g, IntSet s) {
        LinearLayout fil = new LinearLayout(this);
        fil.setOrientation(LinearLayout.HORIZONTAL);
        fil.setGravity(Gravity.CENTER);
        TextView tv = new TextView(this);
        tv.setText(lbl + " ");
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(11f);
        tv.setTextColor(Color.WHITE);
        fil.addView(tv);

        Button bm = new Button(this);
        bm.setText("-1");
        bm.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            s.set(g.get() <= 0 ? max_v : g.get() - 1);
            convPanACla();
            if (mod_sel == MOD_AIM) { aim_esc_pan = true; aim_err_ant = -1.0; actEstAim(aho); }
            ult_utc_tic = -1L;
            chr_sig_up = 0.0;
            grdCfg();
            refUi(aho);
        });

        Button bp = new Button(this);
        bp.setText("+1");
        bp.setOnClickListener(v -> {
            long aho = System.currentTimeMillis();
            s.set(g.get() >= max_v ? 0 : g.get() + 1);
            convPanACla();
            if (mod_sel == MOD_AIM) { aim_esc_pan = true; aim_err_ant = -1.0; actEstAim(aho); }
            ult_utc_tic = -1L;
            chr_sig_up = 0.0;
            grdCfg();
            refUi(aho);
        });

        fil.addView(bm);
        fil.addView(bp);
        par.addView(fil);
    }

    private CheckBox addChk(LinearLayout par, String lbl, boolean ini, BoolSet onChg) {
        CheckBox cb = new CheckBox(this);
        cb.setText(lbl);
        cb.setChecked(ini);
        cb.setOnCheckedChangeListener((btn, val) -> { onChg.set(val); grdCfg(); });
        par.addView(cb);
        return cb;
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
        else if (mod_sel == MOD_AIM) {
            if (aim_esc_pan) convPanACla();
            else convClaAPan();
        } else if (mod_sel == MOD_BPM) {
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
        else if (mod_sel == MOD_AIM) btn_mod.setText("Mode: AIM (±" + aim_tol + " BPM ∞)");
        else btn_mod.setText("Mode: BIOFEEDBACK");

        btn_dir.setText(dir_act ? ("Activate +" + bio_pct + "% (Fast)") : ("Relax -" + bio_pct + "% (Slow)"));
        btn_tz.setText("Classic TZ: UTC " + (tz_off >= 0 ? "+" : "") + tz_off);

        String str_pan = DIG_2[pan_f3] + "/" + DIG_2[pan_f4] + "/" + DIG_2[pan_f5] + "/" + DIG_2[pan_f6];
        txt_pan.setText("16/23: " + str_pan);

        long dur_s = (long) bio_min * 60L;
        long elp_s = Math.min(dur_s, Math.max(0L, (aho - chr_bio_ini) / 1000L));
        double tgt_b = bpm_ini * (1.0 + (dir_act ? 1.0 : -1.0) * (bio_pct / 100.0));
        int dir_bio = calcEstBio();
        String mrk_bio = (dir_bio > 0) ? "✓" : (dir_bio < 0 ? "!" : "=");
        if (mod_sel == MOD_AIM) {
            if (tit_bio != null) {
                tit_bio.setText("◎ AIM · ±" + aim_tol + " BPM (∞)");
                tit_bio.setTextColor(COL_AIM);
            }
            String mrk_aim = (est_bio > 0) ? "✓"
                : (est_bio < 0 ? "!" : (bpm_car > bpm_eq + aim_tol ? "↓" : "↑"));
            txt_bio.setTextColor(est_bio > 0 ? COL_VER : (est_bio < 0 ? COL_ROS : COL_AIM));
            txt_bio.setText(String.format(
                Locale.US,
                "♥ %.0f%s → %.1f BPM (±%d) [%s]\n%.3f Hz · %s · ∞",
                bpm_car, flg_bpm_cap ? "" : "?", bpm_eq, aim_tol, mrk_aim,
                hz_val, str_pan
            ));
            if (btn_aim_esc != null) {
                btn_aim_esc.setText(aim_esc_pan ? "Scale: PanIpSys (16/23)" : "Scale: Classic (Hz/BPM)");
            }
        } else {
            if (tit_bio != null) {
                tit_bio.setText("♥ BIOFEEDBACK");
                tit_bio.setTextColor(COL_ROS);
            }
            txt_bio.setTextColor(COL_VER);
            txt_bio.setText(String.format(
                Locale.US,
                "♥ %.0f%s → %.1f BPM (%s%d%%) [%s]\n%02d:%02d / %02d:00 · %.3f Hz",
                bpm_ini, flg_bpm_cap ? "" : "?", tgt_b,
                dir_act ? "+" : "-", bio_pct, mrk_bio,
                elp_s / 60L, elp_s % 60L, bio_min, hz_val
            ));
        }

        if (txt_alm != null) {
            if (alm_act && chr_alm_fin > aho) {
                long rem_s = (chr_alm_fin - aho + 999L) / 1000L;
                Calendar cal_fin = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                cal_fin.setTimeInMillis(chr_alm_fin + (long) tz_off * 3_600_000L);
                String hr_fin = DIG_2[cal_fin.get(Calendar.HOUR_OF_DAY)] + ":" + DIG_2[cal_fin.get(Calendar.MINUTE)];
                txt_alm.setText(String.format(Locale.US, "RED COUNTDOWN %02d:%02d (at %s)", rem_s / 60L, rem_s % 60L, hr_fin));
            } else {
                txt_alm.setText("OFF · Tap preset or HH:MM");
            }
        }

        txt_est.setText(String.format(Locale.US, "%.1f BPM · %.3f Hz\n%.1f ms · %s · Ros /%s",
            bpm_eq, hz_val, per_ms, str_pan, cnt_ros == 0 ? "OFF" : String.valueOf(cnt_ros)));

        lyt_cla.setVisibility((mod_sel == MOD_CLA || (mod_sel == MOD_AIM && !aim_esc_pan)) ? View.VISIBLE : View.GONE);
        lyt_pan.setVisibility((mod_sel == MOD_PAN || (mod_sel == MOD_AIM && aim_esc_pan)) ? View.VISIBLE : View.GONE);
        if (lyt_bio_rmp != null) lyt_bio_rmp.setVisibility(mod_sel == MOD_AIM ? View.GONE : View.VISIBLE);
        if (lyt_aim != null) lyt_aim.setVisibility(mod_sel == MOD_AIM ? View.VISIBLE : View.GONE);
        if (lyt_aim_cla != null) lyt_aim_cla.setVisibility((mod_sel == MOD_AIM && !aim_esc_pan) ? View.VISIBLE : View.GONE);
        if (lyt_aim_pan != null) lyt_aim_pan.setVisibility((mod_sel == MOD_AIM && aim_esc_pan) ? View.VISIBLE : View.GONE);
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
        else if (mod_sel == MOD_PAN || (mod_sel == MOD_AIM && aim_esc_pan)) per_teo = ((double) ticPanF6() * DIA_MS_DBL) / TOT_F6_DIA;
        else per_teo = 1_000_000.0 / (double) Math.max(MIN_MHZ, Math.min(MAX_MHZ, frq_mhz));
        return Math.max(MIN_PER_MS, per_teo);
    }

    // Evaluates real HR delta vs anchored bpm_ini (+1 positive, 0 neutral, -1 opposite)
    private int calcEstBio() {
        if (!flg_bpm_cap) return 0;
        double dlt_ini = dir_act ? (bpm_car - bpm_ini) : (bpm_ini - bpm_car);
        if (dlt_ini >= UMB_BIO_BPM) return 1;
        if (dlt_ini <= -UMB_BIO_BPM) return -1;
        return 0;
    }

    // Evaluates HR relative to target +-aim_tol BPM (+1 in-band, 0 steady/approaching, -1 drifting away)
    private void actEstAim(long aho) {
        if (!flg_bpm_cap) {
            est_bio = 0;
            return;
        }
        double tgt_aim = 60_000.0 / calcPerActMs(aho);
        double err_act = Math.abs((double) bpm_car - tgt_aim);
        if (err_act <= (double) aim_tol) {
            est_bio = 1;
            aim_err_ant = err_act;
        } else if (aim_err_ant < 0.0) {
            est_bio = 0;
            aim_err_ant = err_act;
        } else if (err_act >= aim_err_ant + 1.0) {
            est_bio = -1;
            aim_err_ant = err_act;
        } else if (err_act <= aim_err_ant - 1.0) {
            est_bio = 0;
            aim_err_ant = err_act;
        } else {
            est_bio = 0;
        }
    }

    private void dspPul(long aho, boolean inc_sec) {
        idx_pul++;
        if (inc_sec) idx_sec = (idx_sec + 1) % 23;

        if (mod_sel == MOD_BIO) {
            flg_acc = false;
            est_bio = calcEstBio();
            if (sal_vib) vibBio(est_bio);
            if (sal_snd) tocTrk(trk_nor);
        } else if (mod_sel == MOD_AIM) {
            // Unlimited AIM mode: calm 3-tier haptics around target +-aim_tol, no Rosary jolt
            flg_acc = false;
            if (sal_vib) vibBio(est_bio);
            if (sal_snd) tocTrk(trk_nor);
        } else {
            est_bio = 0;
            flg_acc = (cnt_ros > 0) && ((idx_pul % (long) cnt_ros) == 0L);
            if (sal_vib) vibPul(flg_acc);
            if (sal_snd) tocTrk(flg_acc ? trk_acc : trk_nor);
        }

        if (sal_str) {
            chr_str_fin = aho + 42L;
            if (id_led != null) {
                setLed(true);
                sys_pul_hnd.postDelayed(() -> setLed(false), 25L);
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

    private void tocTrk(AudioTrack trk) {
        if (trk == null) return;
        try {
            if (trk.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) trk.pause();
            trk.stop();
            trk.reloadStaticData();
            trk.play();
        } catch (Throwable ignored) {}
    }

    private void vibCon() {
        if (sys_vib == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                sys_vib.vibrate(VibrationEffect.createOneShot(45L, 200));
            } else {
                @SuppressWarnings("deprecation")
                long d = 45L;
                sys_vib.vibrate(d);
            }
        } catch (Exception ignored) {}
    }

    // Gentle double-pulse wake signature when the Red Countdown Alarm fires
    private void vibDob() {
        if (sys_vib == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                sys_vib.vibrate(VibrationEffect.createWaveform(
                    new long[]{0L, 35L, 80L, 35L},
                    new int[]{0, 185, 0, 210},
                    -1
                ));
            } else {
                @SuppressWarnings("deprecation")
                long[] pat = new long[]{0L, 35L, 80L, 35L};
                sys_vib.vibrate(pat, -1);
            }
        } catch (Exception ignored) {}
    }

    // 3-tier Biofeedback haptics + smooth 60s progressive wake ramp right after alarm
    private void vibBio(int est_dir) {
        if (sys_vib == null) return;
        long dur_vib = (est_dir > 0) ? 12L : (est_dir < 0 ? 45L : 22L);
        int amp_vib = (est_dir > 0) ? 85 : (est_dir < 0 ? 235 : 145);

        if (alm_rmp_ini > 0L) {
            long elp_r = System.currentTimeMillis() - alm_rmp_ini;
            if (elp_r < ALM_RMP_MS) {
                double prg_r = Math.max(0.0, Math.min(1.0, (double) elp_r / (double) ALM_RMP_MS));
                dur_vib = Math.round(16.0 + 18.0 * prg_r);
                amp_vib = (int) Math.round(60.0 + 160.0 * prg_r);
            } else {
                alm_rmp_ini = 0L;
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                sys_vib.vibrate(VibrationEffect.createOneShot(dur_vib, amp_vib));
            } else {
                @SuppressWarnings("deprecation")
                long d = dur_vib;
                sys_vib.vibrate(d);
            }
        } catch (Exception ignored) {}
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

    private void estArb(ViewGroup grp_vis) {
        boolean es_hor = (grp_vis instanceof LinearLayout)
            && (((LinearLayout) grp_vis).getOrientation() == LinearLayout.HORIZONTAL);
        int num_hij = grp_vis.getChildCount();

        for (int i = 0; i < num_hij; i++) {
            View vis_hij = grp_vis.getChildAt(i);
            if (vis_hij instanceof CheckBox) {
                CheckBox cas_chk = (CheckBox) vis_hij;
                cas_chk.setTextColor(Color.WHITE);
                cas_chk.setTextSize(12.5f);
                cas_chk.setTypeface(Typeface.DEFAULT_BOLD);
                cas_chk.setButtonTintList(ColorStateList.valueOf(COL_VER));
                cas_chk.setPadding(8, 6, 8, 6);
            } else if (vis_hij instanceof Button) {
                Button btn_act = (Button) vis_hij;
                String txt_btn = btn_act.getText() == null ? "" : btn_act.getText().toString();
                boolean es_alm = "ALM".equals(btn_act.getTag());
                boolean es_aim = "AIM".equals(btn_act.getTag());

                int col_fnd = 0xFF182733;
                int col_brd = COL_CIA;
                if (es_alm) {
                    col_fnd = 0xFF331119;
                    col_brd = COL_ALM;
                } else if (es_aim) {
                    col_fnd = 0xFF102E2C;
                    col_brd = COL_AIM;
                } else if (txt_btn.contains("Dial") || txt_btn.contains("Start")) {
                    col_fnd = 0xFF123626;
                    col_brd = COL_VER;
                } else if (btn_act == btn_dir || txt_btn.contains("Bio")
                        || txt_btn.contains("Lock") || txt_btn.contains("Stop")
                        || txt_btn.contains("Exit")) {
                    col_fnd = 0xFF2F1423;
                    col_brd = COL_ROS;
                } else if (btn_act == btn_mod || txt_btn.contains("16/23")) {
                    col_fnd = 0xFF20183B;
                    col_brd = COL_VIO;
                } else if (txt_btn.contains("Hz")) {
                    col_fnd = 0xFF2B2110;
                    col_brd = COL_AMB;
                }

                float tam_sp = es_hor ? (num_hij >= 4 ? 11.2f : 12.0f) : 13.0f;
                int pad_h = es_hor ? (num_hij >= 4 ? 7 : 12) : 18;
                int pad_v = es_hor ? 10 : 12;
                int mrg_px = es_hor ? 3 : 5;
                estBot(btn_act, col_fnd, col_brd, Color.WHITE, tam_sp, pad_h, pad_v, mrg_px);
            } else if (vis_hij instanceof ViewGroup) {
                estArb((ViewGroup) vis_hij);
            }
        }
    }

    private void estBot(Button btn_act, int col_fnd, int col_brd, int col_txt,
                        float tam_sp, int pad_h, int pad_v, int mrg_px) {
        GradientDrawable fnd_btn = new GradientDrawable();
        fnd_btn.setShape(GradientDrawable.RECTANGLE);
        fnd_btn.setCornerRadius(18f);
        fnd_btn.setColor(col_fnd);
        fnd_btn.setStroke(2, col_brd);

        btn_act.setBackground(fnd_btn);
        btn_act.setTextColor(col_txt);
        btn_act.setAllCaps(false);
        btn_act.setIncludeFontPadding(false);
        btn_act.setTypeface(Typeface.DEFAULT_BOLD);
        btn_act.setTextSize(tam_sp);
        btn_act.setMinWidth(0);
        btn_act.setMinimumWidth(0);
        btn_act.setMinHeight(0);
        btn_act.setMinimumHeight(0);
        btn_act.setPadding(pad_h, pad_v, pad_h, pad_v);

        ViewGroup.LayoutParams lp_raw = btn_act.getLayoutParams();
        if (lp_raw instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp_raw).setMargins(mrg_px, mrg_px, mrg_px, mrg_px);
        }
    }

    private void carCfg() {
        SharedPreferences p = getSharedPreferences(PREF_NOM, Context.MODE_PRIVATE);
        mod_sel = Math.max(0, Math.min(4, p.getInt("mod_sel", MOD_CLA)));
        tz_off = p.getInt("tz_off", 1);
        dir_act = p.getBoolean("dir_act", false);
        bio_pct = p.getInt("bio_pct", 10);
        if (bio_pct != 5 && bio_pct != 10 && bio_pct != 15 && bio_pct != 20) bio_pct = 10;
        bio_min = Math.max(1, Math.min(60, p.getInt("bio_min", 5)));
        aim_tol = Math.max(1, Math.min(30, p.getInt("aim_tol", 5)));
        aim_esc_pan = p.getBoolean("aim_esc_pan", false);
        alm_act = p.getBoolean("alm_act", false);
        chr_alm_ini = p.getLong("chr_alm_ini", 0L);
        chr_alm_fin = p.getLong("chr_alm_fin", 0L);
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
            .putInt("aim_tol", aim_tol)
            .putBoolean("aim_esc_pan", aim_esc_pan)
            .putBoolean("alm_act", alm_act)
            .putLong("chr_alm_ini", chr_alm_ini)
            .putLong("chr_alm_fin", chr_alm_fin)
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

    // Zero-allocation VSYNC circular dial with green Biofeedback arc + red Alarm countdown arc
    private class EsferaRelojView extends View {
        private final Paint pnt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc_bnd = new RectF();
        private final Path pth_glf = new Path();
        private final Calendar cal_utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        private final int[] col_orb = new int[]{ COL_CIA, COL_VER, COL_AMB, COL_ROS };

        private long ult_ano_c = -1L;
        private String cad_ano = "A07";
        private int ult_bpm_c = -1;
        private boolean ult_cap_c = false;
        private String cad_bpm = "♥ 75?";
        private int ult_hz_c = -1;
        private int ult_mod_c = -1;
        private boolean ult_dir_c = false;
        private int ult_pct_c = -1;
        private int ult_tol_c = -1;
        private String cad_sub = "1.000 Hz";
        private long ult_alm_s = -1L;
        private String cad_alm = "";

        EsferaRelojView(Context ctx) {
            super(ctx);
            pnt.setTypeface(Typeface.SANS_SERIF);
            pnt.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onDraw(Canvas cnv) {
            super.onDraw(cnv);
            long aho = System.currentTimeMillis();
            long aho_up = SystemClock.uptimeMillis();
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float esc = Math.min(w, h) / 450f;

            cnv.drawColor(COL_FND);

            if (pan_grd) {
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setColor(COL_GRD);
                pnt.setStrokeWidth(1.2f * esc);
                for (int r = 0; r < 4; r++) cnv.drawCircle(cx, cy, (150f - r * 24f) * esc, pnt);
                pnt.setColor(COL_IND);
                pnt.setStrokeWidth(2.0f * esc);
                for (int i = 0; i < 23; i++) {
                    double ang = Math.toRadians(i * (360.0 / 23.0) - 90.0);
                    float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                    cnv.drawLine(cx + 200f * esc * c, cy + 200f * esc * s,
                                 cx + 212f * esc * c, cy + 212f * esc * s, pnt);
                }
            }

            if (cla_grd) {
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 12; i++) {
                    boolean crd = (i % 3 == 0);
                    pnt.setColor(crd ? COL_BLA : COL_GRI);
                    pnt.setStrokeWidth((crd ? 2.4f : 1.6f) * esc);
                    double ang = Math.toRadians(i * 30.0 - 90.0);
                    float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                    cnv.drawLine(cx + 209f * esc * c, cy + 209f * esc * s,
                                 cx + 221f * esc * c, cy + 221f * esc * s, pnt);
                }
            }

            dibTxt(cnv, "⚙", cx, cy - 154f * esc, 28f * esc, COL_VIO);

            // Live 3-second hold progress rim
            if (flg_prs && zon_prs != 0) {
                float prg_prs = Math.min(1f, Math.max(0f, (float) (aho - tap_t0) / (float) DUR_PRS_MS));
                float r_prs = 216f * esc;
                arc_bnd.set(cx - r_prs, cy - r_prs, cx + r_prs, cy + r_prs);
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setStrokeCap(Paint.Cap.ROUND);
                pnt.setStrokeWidth(6.5f * esc);
                pnt.setColor(zon_prs == 1 ? COL_VIO : COL_ROS);
                float ang_ini = (zon_prs == 1) ? -90f : 90f;
                cnv.drawArc(arc_bnd, ang_ini - 90f * prg_prs, 180f * prg_prs, false, pnt);
            }

            // Biofeedback progress arc (green Relax / amber Activate, growing 0 -> 360)
            if (mod_sel == MOD_BIO) {
                double prg = calcBioPrg(aho);
                if (prg > 0.0) {
                    float r_bio = 188f * esc;
                    arc_bnd.set(cx - r_bio, cy - r_bio, cx + r_bio, cy + r_bio);
                    pnt.setStyle(Paint.Style.STROKE);
                    pnt.setStrokeCap(Paint.Cap.ROUND);
                    pnt.setColor(dir_act ? COL_BIO_A : COL_BIO_R);
                    pnt.setStrokeWidth(3.5f * esc);
                    cnv.drawArc(arc_bnd, -90f, (float) (360.0 * prg), false, pnt);
                }
            }

            // Unlimited AIM mode: steady full 360 ring tinted by +-BPM zone feedback
            if (mod_sel == MOD_AIM) {
                float r_aim = 188f * esc;
                arc_bnd.set(cx - r_aim, cy - r_aim, cx + r_aim, cy + r_aim);
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setStrokeCap(Paint.Cap.ROUND);
                pnt.setColor(est_bio > 0 ? COL_VER : (est_bio < 0 ? COL_ROS : COL_AIM));
                pnt.setStrokeWidth(3.2f * esc);
                cnv.drawCircle(cx, cy, r_aim, pnt);
            }

            // Activation Alarm countdown arc in RED (shrinking 360 -> 0 back toward 12 o'clock)
            if (alm_act && chr_alm_fin > chr_alm_ini) {
                long rem_alm = chr_alm_fin - aho;
                if (rem_alm > 0L) {
                    double tot_alm = (double) Math.max(1000L, chr_alm_fin - chr_alm_ini);
                    float frc_alm = (float) Math.max(0.0, Math.min(1.0, (double) rem_alm / tot_alm));
                    float r_alm = (mod_sel == MOD_BIO || mod_sel == MOD_AIM) ? (180f * esc) : (188f * esc);
                    arc_bnd.set(cx - r_alm, cy - r_alm, cx + r_alm, cy + r_alm);
                    pnt.setStyle(Paint.Style.STROKE);
                    pnt.setStrokeCap(Paint.Cap.ROUND);
                    pnt.setColor(COL_ALM);
                    pnt.setStrokeWidth(4.0f * esc);
                    cnv.drawArc(arc_bnd, -90f, 360f * frc_alm, false, pnt);

                    long rem_s = (rem_alm + 999L) / 1000L;
                    if (rem_s != ult_alm_s) {
                        ult_alm_s = rem_s;
                        long hh = rem_s / 3600L;
                        long mm = (rem_s % 3600L) / 60L;
                        long ss = rem_s % 60L;
                        cad_alm = (hh > 0L)
                            ? ("⏰ " + DIG_2[(int) Math.min(99L, hh)] + ":" + DIG_2[(int) mm])
                            : ("⏰ " + DIG_2[(int) mm] + ":" + DIG_2[(int) ss]);
                    }
                    dibTxt(cnv, cad_alm, cx, cy - 126f * esc, 13.5f * esc, COL_ALM);
                }
            }

            long d_epc = Math.floorDiv(aho - EPC_PAN_MS, DIA_MS_LNG);
            long d_cyc = Math.floorMod(d_epc, 1461L);
            long ano_n = (Math.floorDiv(d_epc, 1461L) * 4L) + (d_cyc >= 1095L ? 3L : d_cyc / 365L) + 1L;
            long d_ano = d_cyc >= 1095L ? (d_cyc - 1095L) : (d_cyc % 365L);
            long est_n = d_ano >= 273L ? 3L : (d_ano / 91L);
            long d_crt = d_ano >= 273L ? (d_ano - 273L) : (d_ano % 91L);
            int mes_n = (int) (est_n * 4L + (d_crt >= 69L ? 3L : (d_crt / 23L)) + 1L);
            int dia_n = (int) (d_crt >= 69L ? (d_crt - 69L + 1L) : ((d_crt % 23L) + 1L));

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

            if (pan_ana) {
                int ano_0 = (int) Math.floorMod(ano_n - 1L, 16L);
                dibPnt(cnv, cx, cy, esc, (float) ((dia_n - 1) % 23) * (360f / 23f), 150f - (ano_0 / 4) * 24f, col_orb[ano_0 % 4]);
                dibCua(cnv, cx, cy, esc, f2_v * (360f / 23f), 150f - (f1_v / 4) * 24f, col_orb[f1_v % 4]);
                dibTri(cnv, cx, cy, esc, f4_v * (360f / 23f), 150f - (f3_v / 4) * 24f, col_orb[f3_v % 4]);
            }

            if (sal_vis) {
                double ang_p = Math.toRadians(idx_sec * (360.0 / 23.0) - 90.0);
                float r_p = 206f * esc;
                float px = cx + r_p * (float) Math.cos(ang_p);
                float py = cy + r_p * (float) Math.sin(ang_p);
                double fas_cur = Math.min(1.0, Math.max(0.0, (double) (aho_up - ult_pul_up) / Math.max(25.0, ult_per_ms)));
                float rad_d = (float) (7.0 * (1.18 - 0.28 * fas_cur)) * esc;
                int col_pun = (mod_sel == MOD_BIO || mod_sel == MOD_AIM)
                    ? (est_bio > 0 ? COL_VER : (est_bio < 0 ? COL_ROS : COL_CIA))
                    : (flg_acc ? COL_ROS : COL_CIA);
                pnt.setStyle(Paint.Style.FILL);
                pnt.setColor(col_pun);
                cnv.drawCircle(px, py, rad_d, pnt);
            }

            if (sal_str && aho < chr_str_fin) {
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setColor(flg_acc ? COL_STR_A : COL_STR_N);
                pnt.setStrokeWidth(6.5f * esc);
                cnv.drawCircle(cx, cy, 214f * esc, pnt);
            }

            if (cla_dig) {
                cal_utc.setTimeInMillis(aho + (long) tz_off * 3_600_000L);
                dibTxt(cnv, DIG_2[cal_utc.get(Calendar.HOUR_OF_DAY)], cx - 149f * esc, cy - 41f * esc, 42f * esc, COL_BLA);
                dibTxt(cnv, DIG_2[cal_utc.get(Calendar.MINUTE)], cx - 149f * esc, cy + 13f * esc, 42f * esc, COL_BLA);
                dibTxt(cnv, DIG_2[cal_utc.get(Calendar.SECOND)], cx - 149f * esc, cy + 67f * esc, 42f * esc, COL_VER);
                dibTxt(cnv, DIG_2[cal_utc.get(Calendar.YEAR) % 100], cx - 73f * esc, cy - 41f * esc, 24f * esc, COL_GRI);
                dibTxt(cnv, DIG_2[cal_utc.get(Calendar.MONTH) + 1], cx - 73f * esc, cy - 5f * esc, 24f * esc, COL_GRI);
                dibTxt(cnv, DIG_2[cal_utc.get(Calendar.DAY_OF_MONTH)], cx - 73f * esc, cy + 31f * esc, 24f * esc, COL_CIA);
            }

            if (pan_dig) {
                if (ano_n != ult_ano_c) {
                    ult_ano_c = ano_n;
                    cad_ano = (ano_n < 10 ? "A0" : "A") + ano_n;
                }
                dibTxt(cnv, cad_ano, cx + 72f * esc, cy - 41f * esc, 24f * esc, COL_VIO);
                dibTxt(cnv, DIG_2[Math.max(0, Math.min(99, mes_n))], cx + 72f * esc, cy - 5f * esc, 24f * esc, COL_VIO);
                dibTxt(cnv, DIG_2[Math.max(0, Math.min(99, dia_n))], cx + 72f * esc, cy + 31f * esc, 24f * esc, COL_AMB);
                dibTxt(cnv, DIG_2[Math.max(0, Math.min(99, f1_v))], cx + 150f * esc, cy - 57f * esc, 36f * esc, COL_VIO);
                dibTxt(cnv, DIG_2[Math.max(0, Math.min(99, f2_v))], cx + 150f * esc, cy - 11f * esc, 36f * esc, COL_VIO);
                dibTxt(cnv, DIG_2[Math.max(0, Math.min(99, f3_v))], cx + 150f * esc, cy + 35f * esc, 36f * esc, COL_VCL);
                dibTxt(cnv, DIG_2[Math.max(0, Math.min(99, f4_v))], cx + 150f * esc, cy + 81f * esc, 36f * esc, COL_VER);
            }

            if (bpm_dig) {
                int bpm_ent = Math.round(bpm_car);
                if (bpm_ent != ult_bpm_c || flg_bpm_cap != ult_cap_c) {
                    ult_bpm_c = bpm_ent;
                    ult_cap_c = flg_bpm_cap;
                    cad_bpm = "♥ " + bpm_ent + (flg_bpm_cap ? "" : "?");
                }
                dibTxt(cnv, cad_bpm, cx, cy + 97f * esc, 27f * esc, COL_ROS);

                int mhz_act = (int) Math.round(1_000_000.0 / Math.max(25.0, ult_per_ms));
                if (mhz_act != ult_hz_c || mod_sel != ult_mod_c || dir_act != ult_dir_c
                        || bio_pct != ult_pct_c || aim_tol != ult_tol_c) {
                    ult_hz_c = mhz_act;
                    ult_mod_c = mod_sel;
                    ult_dir_c = dir_act;
                    ult_pct_c = bio_pct;
                    ult_tol_c = aim_tol;
                    double hz_d = mhz_act / 1000.0;
                    if (mod_sel == MOD_BIO) {
                        cad_sub = String.format(Locale.US, "BIO %s%d%% · %.2f Hz", dir_act ? "+" : "-", bio_pct, hz_d);
                    } else if (mod_sel == MOD_AIM) {
                        cad_sub = String.format(Locale.US, "AIM ±%d · %.3f Hz", aim_tol, hz_d);
                    } else {
                        cad_sub = String.format(Locale.US, "%.3f Hz", hz_d);
                    }
                }
                int col_sub = (mod_sel == MOD_BIO)
                    ? (dir_act ? COL_BIO_A : COL_VER)
                    : (mod_sel == MOD_AIM
                        ? (est_bio > 0 ? COL_VER : (est_bio < 0 ? COL_ROS : COL_AIM))
                        : COL_GRI);
                dibTxt(cnv, cad_sub, cx, cy + 122f * esc, 13.5f * esc, col_sub);
            }

            if (cla_ana) {
                float ang_h = (float) (((aho % 43_200_000L) / 43_200_000.0) * 360.0);
                float ang_m = (float) (((aho % 3_600_000L) / 3_600_000.0) * 360.0);
                float ang_s = (float) (((aho / 1000L) % 60L) * 6L);
                dibMan(cnv, cx, cy, ang_h, 126f * esc, 16f * esc, 6f * esc, COL_MAN);
                dibMan(cnv, cx, cy, ang_m, 171f * esc, 18f * esc, 4f * esc, COL_MAN);
                dibMan(cnv, cx, cy, ang_s, 189f * esc, 26f * esc, 2.2f * esc, COL_SEG);
                pnt.setStyle(Paint.Style.FILL);
                pnt.setColor(COL_SEG);
                cnv.drawCircle(cx, cy, 8f * esc, pnt);
                pnt.setStyle(Paint.Style.STROKE);
                pnt.setColor(COL_PIV);
                pnt.setStrokeWidth(3.5f * esc);
                cnv.drawCircle(cx, cy, 8f * esc, pnt);
            }
        }

        private void dibTxt(Canvas cnv, String txt, float x, float y, float sz, int col) {
            pnt.setStyle(Paint.Style.FILL);
            pnt.setColor(col);
            pnt.setTextSize(sz);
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
            float s = 6f * esc, y = cy - rad * esc;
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
