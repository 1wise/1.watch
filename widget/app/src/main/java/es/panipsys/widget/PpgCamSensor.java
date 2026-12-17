// =============================================================================
// Timestamp: 2026-12-17
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Upgraded Camera2 fingertip PPG engine for Mobile & Tablet:
// - Locks White Balance (DAYLIGHT) so ISP AWB never strips away fingertip red
// - Auto-Torch turns ON when the lens is covered & dim (even if AE boosts ISO),
//   applies slight negative EV to avoid flash clipping, and backs off in bright light
// - Locks Auto-Exposure (CONTROL_AE_LOCK) after ~1.2s of steady finger contact
//   so AE stops canceling the pulsatile blood-volume waveform
// - Fuses Green + Red channels for high-SNR reflection PPG beats in ~2.5s
// =============================================================================
package es.panipsys.widget;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.Range;
import android.util.Size;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

public class PpgCamSensor {

    private static final String LOG_TAG = "PAN_PPG";

    // Torch modes (abbreviated Spanish per 1wise standard)
    public static final int LIN_OFF = 0;
    public static final int LIN_AUT = 1;
    public static final int LIN_ON = 2;

    // Tuned PPG bounds for phones (with flash) and tablets (ambient light)
    private static final double UMB_LUM_OSC = 82.0;   // Turn auto-torch ON if dim
    private static final double UMB_LUM_SAT = 248.0;  // Turn auto-torch OFF if clipped white
    private static final long MIN_IBI_MS = 315L;      // ~190 BPM upper cadence guard
    private static final long MAX_IBI_MS = 1600L;     // ~37.5 BPM lower cadence guard
    private static final int TAM_OND = 96;

    public interface EscPpg {
        void alBpmPpg(float bpm_val, boolean ded_ok, boolean lin_enc, float ond_nor);
        void alErrPpg(String msj_err);
    }

    // System handles (Latin/Greek abbreviated per 1wise standard)
    private final Context sys_ctx;
    private final EscPpg esc_ppg;
    private final Handler hnd_ui = new Handler(Looper.getMainLooper());
    private CameraManager sys_cam;
    private CameraDevice sys_dev;
    private CameraCaptureSession sys_ses;
    private CaptureRequest.Builder bld_req;
    private ImageReader sys_img;
    private HandlerThread sys_thr;
    private Handler sys_hnd;
    private String id_cam = null;
    private Range<Integer> rng_fps = null;
    private boolean flg_led_disp = false;
    private int mod_awb_fij = CaptureRequest.CONTROL_AWB_MODE_AUTO;
    private int ae_cmp_lin = 0;

    // Application PPG state (Spanish abbreviated per 1wise standard)
    private volatile boolean est_act = false;
    private volatile int mod_lin = LIN_AUT;
    private volatile boolean lin_enc = false;
    private volatile boolean ded_ok = false;
    private volatile boolean flg_ae_blq = false;
    private volatile float bpm_act = 0f;
    private volatile String inf_dbg = "";

    private int cnt_ded = 0;
    private int cnt_est_ded = 0;
    private int cnt_osc = 0;
    private int cnt_sat = 0;
    private int cnt_abi = 0;
    private double med_dc = 0.0;
    private boolean flg_dc_ini = false;
    private double val_sua = 0.0;
    private double val_ant = 0.0;
    private boolean sub_ant = false;
    private double amp_env = 0.8;
    private long chr_ult_pic = 0L;
    private final long[] buf_ibi = new long[6];
    private final long[] ord_ibi = new long[6];
    private int idx_ibi = 0;
    private int cnt_ibi = 0;
    private final float[] buf_ond = new float[TAM_OND];
    private int idx_ond = 0;

    public PpgCamSensor(Context ctx, EscPpg esc) {
        this.sys_ctx = ctx.getApplicationContext();
        this.esc_ppg = esc;
    }

    public boolean estaAct() { return est_act; }
    public boolean tieneLed() { return flg_led_disp; }
    public boolean linternaEnc() { return lin_enc; }
    public boolean dedoDet() { return ded_ok; }
    public int obtModLin() { return mod_lin; }
    public float obtBpm() { return bpm_act; }
    public String obtInfoDbg() { return inf_dbg; }

    public int copOnd(float[] dst_arr) {
        int lim = Math.min(dst_arr.length, TAM_OND);
        int ini = (idx_ond - lim + TAM_OND) % TAM_OND;
        for (int i = 0; i < lim; i++) {
            dst_arr[i] = buf_ond[(ini + i) % TAM_OND];
        }
        return lim;
    }

    public void fijModLin(int mod_nvo) {
        mod_lin = Math.max(LIN_OFF, Math.min(LIN_ON, mod_nvo));
        if (est_act && sys_hnd != null) {
            sys_hnd.post(() -> {
                if (mod_lin == LIN_OFF) aplCamCfg(false, false);
                else if (mod_lin == LIN_ON) aplCamCfg(true, false);
            });
        }
    }

    public synchronized void iniPpg() {
        if (est_act) return;
        if (sys_ctx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            notErr("CAMERA permission required");
            return;
        }
        sys_cam = (CameraManager) sys_ctx.getSystemService(Context.CAMERA_SERVICE);
        if (sys_cam == null) {
            notErr("CameraManager unavailable");
            return;
        }
        if (!selCam()) {
            notErr("No compatible camera found");
            return;
        }

        reiFilt();
        est_act = true;
        sys_thr = new HandlerThread("pan_ppg_cam");
        sys_thr.start();
        sys_hnd = new Handler(sys_thr.getLooper());
        sys_hnd.post(this::abrCam);
    }

    public synchronized void detPpg() {
        est_act = false;
        lin_enc = false;
        ded_ok = false;
        flg_ae_blq = false;
        inf_dbg = "";

        try { if (sys_ses != null) sys_ses.close(); } catch (Throwable ignored) {}
        try { if (sys_dev != null) sys_dev.close(); } catch (Throwable ignored) {}
        try { if (sys_img != null) sys_img.close(); } catch (Throwable ignored) {}
        sys_ses = null;
        sys_dev = null;
        sys_img = null;
        bld_req = null;

        if (sys_thr != null) {
            sys_thr.quitSafely();
            sys_thr = null;
            sys_hnd = null;
        }
    }

    private void reiFilt() {
        cnt_ded = 0;
        cnt_est_ded = 0;
        cnt_osc = 0;
        cnt_sat = 0;
        cnt_abi = 0;
        med_dc = 0.0;
        flg_dc_ini = false;
        val_sua = 0.0;
        val_ant = 0.0;
        sub_ant = false;
        amp_env = 0.8;
        chr_ult_pic = 0L;
        idx_ibi = 0;
        cnt_ibi = 0;
        ded_ok = false;
        flg_ae_blq = false;
        bpm_act = 0f;
        Arrays.fill(buf_ond, 0f);
    }

    // Selects primary rear wide camera with flash (falls back cleanly on tablets without LED)
    private boolean selCam() {
        id_cam = null;
        flg_led_disp = false;
        String id_tra = null;
        String id_alt = null;
        try {
            for (String cid : sys_cam.getCameraIdList()) {
                CameraCharacteristics chr = sys_cam.getCameraCharacteristics(cid);
                Integer fac = chr.get(CameraCharacteristics.LENS_FACING);
                Boolean fls = chr.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                boolean es_tra = (fac != null && fac == CameraCharacteristics.LENS_FACING_BACK);
                boolean hay_led = Boolean.TRUE.equals(fls);
                if (es_tra && hay_led) {
                    id_cam = cid;
                    flg_led_disp = true;
                    break;
                }
                if (es_tra && id_tra == null) id_tra = cid;
                if (id_alt == null) id_alt = cid;
            }
            if (id_cam == null) {
                id_cam = (id_tra != null) ? id_tra : id_alt;
                if (id_cam != null) {
                    Boolean fls = sys_cam.getCameraCharacteristics(id_cam)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    flg_led_disp = Boolean.TRUE.equals(fls);
                }
            }
            if (id_cam != null) {
                CameraCharacteristics chr = sys_cam.getCameraCharacteristics(id_cam);
                rng_fps = selRngFps(chr.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES));

                // Prefer fixed DAYLIGHT white balance so AWB never neutralizes blood redness
                mod_awb_fij = CaptureRequest.CONTROL_AWB_MODE_AUTO;
                int[] awbs = chr.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
                if (awbs != null) {
                    for (int m : awbs) {
                        if (m == CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT) {
                            mod_awb_fij = m;
                            break;
                        }
                        if (m == CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT) {
                            mod_awb_fij = m;
                        }
                    }
                }

                // Slight negative EV compensation when LED torch is ON prevents Pixel flash clipping
                ae_cmp_lin = 0;
                Range<Integer> rng_ev = chr.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
                if (rng_ev != null && rng_ev.getLower() < 0) {
                    ae_cmp_lin = Math.max(rng_ev.getLower(), Math.min(-2, rng_ev.getLower() / 3));
                }
            }
            return id_cam != null;
        } catch (Throwable err) {
            Log.e(LOG_TAG, "selCam failed", err);
            return false;
        }
    }

    private Range<Integer> selRngFps(Range<Integer>[] rngs) {
        if (rngs == null || rngs.length == 0) return null;
        Range<Integer> mej = null;
        for (Range<Integer> r : rngs) {
            int lo = r.getLower();
            int hi = r.getUpper();
            if (lo == 30 && hi == 30) return r;
            if (lo == hi && hi >= 24 && hi <= 30) mej = r;
        }
        return mej;
    }

    // Chooses a reliable compact YUV size (320x240..640x480 works cleanly on all Tensor/Snapdragon ISPs)
    private Size selTamOpt() throws CameraAccessException {
        CameraCharacteristics chr = sys_cam.getCameraCharacteristics(id_cam);
        StreamConfigurationMap map = chr.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null) return new Size(320, 240);
        Size[] lst = map.getOutputSizes(ImageFormat.YUV_420_888);
        if (lst == null || lst.length == 0) return new Size(320, 240);

        Size mej = lst[0];
        long err_mej = Long.MAX_VALUE;
        long obj_area = 320L * 240L;
        for (Size sz : lst) {
            if (sz.getWidth() < 160 || sz.getHeight() < 120) continue;
            long area = (long) sz.getWidth() * sz.getHeight();
            long err = Math.abs(area - obj_area);
            if (err < err_mej) {
                mej = sz;
                err_mej = err;
            }
        }
        return mej;
    }

    private void abrCam() {
        if (!est_act || id_cam == null) return;
        try {
            Size sz_cam = selTamOpt();
            sys_img = ImageReader.newInstance(sz_cam.getWidth(), sz_cam.getHeight(), ImageFormat.YUV_420_888, 3);
            sys_img.setOnImageAvailableListener(this::prcImg, sys_hnd);

            sys_cam.openCamera(id_cam, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice dev) {
                    if (!est_act) { dev.close(); return; }
                    sys_dev = dev;
                    creSes();
                }

                @Override
                public void onDisconnected(CameraDevice dev) {
                    dev.close();
                    detPpg();
                }

                @Override
                public void onError(CameraDevice dev, int err) {
                    dev.close();
                    detPpg();
                    notErr("Camera error " + err);
                }
            }, sys_hnd);
        } catch (SecurityException err) {
            detPpg();
            notErr("CAMERA permission denied");
        } catch (Throwable err) {
            detPpg();
            notErr("Camera open failed: " + err.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    private void creSes() {
        if (!est_act || sys_dev == null || sys_img == null) return;
        try {
            bld_req = sys_dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            bld_req.addTarget(sys_img.getSurface());
            bld_req.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
            bld_req.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            bld_req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
            bld_req.set(CaptureRequest.CONTROL_AWB_MODE, mod_awb_fij);
            bld_req.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF);
            bld_req.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF);
            if (rng_fps != null) {
                bld_req.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, rng_fps);
            }

            lin_enc = (mod_lin == LIN_ON && flg_led_disp);
            flg_ae_blq = false;
            bld_req.set(CaptureRequest.FLASH_MODE, lin_enc ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            bld_req.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, lin_enc ? ae_cmp_lin : 0);
            bld_req.set(CaptureRequest.CONTROL_AE_LOCK, false);

            sys_dev.createCaptureSession(
                Collections.singletonList(sys_img.getSurface()),
                new CameraCaptureSession.StateCallback() {
                    @Override
                    public void onConfigured(CameraCaptureSession ses) {
                        if (!est_act || sys_dev == null) { ses.close(); return; }
                        sys_ses = ses;
                        try {
                            sys_ses.setRepeatingRequest(bld_req.build(), null, sys_hnd);
                        } catch (Throwable err) {
                            notErr("Preview start failed");
                        }
                    }

                    @Override
                    public void onConfigureFailed(CameraCaptureSession ses) {
                        notErr("Camera session configure failed");
                    }
                },
                sys_hnd
            );
        } catch (Throwable err) {
            detPpg();
            notErr("Session error: " + err.getMessage());
        }
    }

    // Updates torch + AE lock live inside the active Camera2 repeating request
    private void aplCamCfg(boolean enc_nvo, boolean blq_ae) {
        boolean obj_lin = enc_nvo && flg_led_disp;
        if (obj_lin == lin_enc && blq_ae == flg_ae_blq) return;
        if (sys_ses == null || bld_req == null || !est_act) return;
        try {
            bld_req.set(CaptureRequest.FLASH_MODE, obj_lin ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            bld_req.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, obj_lin ? ae_cmp_lin : 0);
            bld_req.set(CaptureRequest.CONTROL_AE_LOCK, blq_ae);
            sys_ses.setRepeatingRequest(bld_req.build(), null, sys_hnd);
            lin_enc = obj_lin;
            flg_ae_blq = blq_ae;
        } catch (Throwable err) {
            Log.w(LOG_TAG, "Camera config update warning", err);
        }
    }

    private void prcImg(ImageReader rdr) {
        Image img = null;
        try {
            img = rdr.acquireLatestImage();
            if (img == null || !est_act) return;

            int w = img.getWidth();
            int h = img.getHeight();
            Image.Plane[] plns = img.getPlanes();
            if (plns.length < 3) return;

            ByteBuffer buf_y = plns[0].getBuffer();
            ByteBuffer buf_u = plns[1].getBuffer();
            ByteBuffer buf_v = plns[2].getBuffer();
            int row_y = plns[0].getRowStride();
            int pix_y = plns[0].getPixelStride();
            int row_u = plns[1].getRowStride();
            int pix_u = plns[1].getPixelStride();
            int row_v = plns[2].getRowStride();
            int pix_v = plns[2].getPixelStride();
            int lim_y = buf_y.limit();
            int lim_u = buf_u.limit();
            int lim_v = buf_v.limit();

            int x0 = w / 4, x1 = (w * 3) / 4;
            int y0 = h / 4, y1 = (h * 3) / 4;
            long sum_y = 0L, sum_y2 = 0L, sum_u = 0L, sum_v = 0L;
            int cnt_px = 0;
            int stp = Math.max(2, Math.min(w, h) / 48);

            for (int y = y0; y < y1; y += stp) {
                int cy = y >> 1;
                int base_y = y * row_y;
                int base_u = cy * row_u;
                int base_v = cy * row_v;
                for (int x = x0; x < x1; x += stp) {
                    int cx = x >> 1;
                    int iy = base_y + x * pix_y;
                    int iu = base_u + cx * pix_u;
                    int iv = base_v + cx * pix_v;
                    if (iy < lim_y && iu < lim_u && iv < lim_v) {
                        int yv = buf_y.get(iy) & 0xFF;
                        sum_y += yv;
                        sum_y2 += (long) yv * yv;
                        sum_u += (buf_u.get(iu) & 0xFF);
                        sum_v += (buf_v.get(iv) & 0xFF);
                        cnt_px++;
                    }
                }
            }
            if (cnt_px <= 0) return;

            double val_lum = (double) sum_y / cnt_px;
            double var_lum = Math.max(0.0, ((double) sum_y2 / cnt_px) - (val_lum * val_lum));
            double val_cb = (double) sum_u / cnt_px;
            double val_cr = (double) sum_v / cnt_px;
            double dv = val_cr - 128.0;
            double du = val_cb - 128.0;
            double val_roj = Math.max(0.0, Math.min(255.0, val_lum + 1.402 * dv));
            double val_ver = Math.max(0.0, Math.min(255.0, val_lum - 0.344136 * du - 0.714136 * dv));

            // Fingertip detection: red chroma dominance OR uniform red-tinted frame covering lens
            boolean hay_ded = (val_lum >= 14.0 && val_lum <= 253.0) && (
                (val_cr >= 136.0 && val_cr > val_cb + 8.0) ||
                (val_roj > val_ver + 12.0 && var_lum < 420.0)
            );

            // Auto-Torch: turns ON when covered lens is dark OR AE-noisy gray; turns OFF if clipped or uncovered
            if (mod_lin == LIN_AUT && flg_led_disp) {
                boolean nec_luz = (val_lum < UMB_LUM_OSC) || (var_lum < 220.0 && val_cr < 150.0);
                if (!lin_enc && nec_luz) {
                    cnt_osc++;
                    cnt_sat = 0;
                    cnt_abi = 0;
                    if (cnt_osc >= 12) {
                        cnt_osc = 0;
                        aplCamCfg(true, false);
                    }
                } else if (lin_enc && val_lum > UMB_LUM_SAT) {
                    cnt_sat++;
                    cnt_osc = 0;
                    if (cnt_sat >= 20) {
                        cnt_sat = 0;
                        aplCamCfg(false, false);
                    }
                } else if (lin_enc && !hay_ded && var_lum > 550.0 && val_lum > 90.0) {
                    cnt_abi++;
                    if (cnt_abi >= 30) {
                        cnt_abi = 0;
                        aplCamCfg(false, false);
                    }
                } else {
                    cnt_osc = 0;
                    cnt_sat = 0;
                    cnt_abi = 0;
                }
            } else if (mod_lin == LIN_ON && flg_led_disp && !lin_enc) {
                aplCamCfg(true, false);
            } else if (mod_lin == LIN_OFF && lin_enc) {
                aplCamCfg(false, false);
            }

            if (hay_ded) {
                cnt_ded = Math.min(24, cnt_ded + 1);
                if (cnt_ded >= 8) ded_ok = true;
            } else {
                cnt_ded = Math.max(0, cnt_ded - 2);
                if (cnt_ded == 0) {
                    ded_ok = false;
                    cnt_est_ded = 0;
                    flg_dc_ini = false;
                    chr_ult_pic = 0L;
                    cnt_ibi = 0;
                    if (flg_ae_blq) aplCamCfg(lin_enc, false);
                }
            }

            // Lock Auto-Exposure once fingertip luminance is stable so AE stops canceling heartbeat waves
            if (ded_ok) {
                if (val_lum >= 26.0 && val_lum <= 240.0) {
                    cnt_est_ded++;
                    if (!flg_ae_blq && cnt_est_ded >= 32) {
                        aplCamCfg(lin_enc, true);
                    }
                } else {
                    cnt_est_ded = 0;
                    if (flg_ae_blq) aplCamCfg(lin_enc, false);
                }
            }

            float ond_nor = 0f;
            if (ded_ok) {
                // Reflection PPG under white LED peaks strongest in Green; blend toward Red when dark
                double val_sen = (val_ver >= 14.0)
                    ? -(0.65 * val_ver + 0.35 * val_roj)
                    : -(0.60 * val_roj + 0.40 * val_lum);

                if (!flg_dc_ini) {
                    med_dc = val_sen;
                    val_sua = 0.0;
                    val_ant = 0.0;
                    sub_ant = false;
                    flg_dc_ini = true;
                }
                med_dc += 0.06 * (val_sen - med_dc);
                double val_ac = val_sen - med_dc;
                val_sua += 0.32 * (val_ac - val_sua);
                amp_env = Math.max(0.18, amp_env * 0.96 + Math.abs(val_sua) * 0.04);

                ond_nor = (float) Math.max(-1.0, Math.min(1.0, val_sua / (amp_env * 2.2)));
                buf_ond[idx_ond] = ond_nor;
                idx_ond = (idx_ond + 1) % TAM_OND;

                // Refractory local-maximum peak detector
                boolean sub_act = (val_sua > val_ant);
                if (sub_ant && !sub_act && val_ant > (amp_env * 0.28)) {
                    long aho_up = SystemClock.uptimeMillis();
                    if (chr_ult_pic > 0L) {
                        long dlt_ms = aho_up - chr_ult_pic;
                        if (dlt_ms >= MIN_IBI_MS && dlt_ms <= MAX_IBI_MS) {
                            regIbi(dlt_ms);
                            chr_ult_pic = aho_up;
                        } else if (dlt_ms > MAX_IBI_MS) {
                            chr_ult_pic = aho_up;
                        }
                    } else {
                        chr_ult_pic = aho_up;
                    }
                }
                sub_ant = sub_act;
                val_ant = val_sua;
            } else {
                buf_ond[idx_ond] = 0f;
                idx_ond = (idx_ond + 1) % TAM_OND;
            }

            inf_dbg = String.format(
                Locale.US, "cam%s Y:%d Cr:%d G:%d %s",
                id_cam, (int) val_lum, (int) val_cr, (int) val_ver,
                flg_ae_blq ? "AE:L" : "AE:A"
            );

            final float bpm_env = bpm_act;
            final boolean ded_env = ded_ok;
            final boolean lin_env = lin_enc;
            final float ond_env = ond_nor;
            if (esc_ppg != null) {
                hnd_ui.post(() -> esc_ppg.alBpmPpg(bpm_env, ded_env, lin_env, ond_env));
            }
        } catch (Throwable err) {
            Log.e(LOG_TAG, "prcImg warning", err);
        } finally {
            if (img != null) img.close();
        }
    }

    private void regIbi(long dlt_ms) {
        if (cnt_ibi >= 3) {
            long med_cur = calcMedIbi();
            if (Math.abs(dlt_ms - med_cur) > (med_cur * 0.32)) return;
        }
        buf_ibi[idx_ibi] = dlt_ms;
        idx_ibi = (idx_ibi + 1) % buf_ibi.length;
        if (cnt_ibi < buf_ibi.length) cnt_ibi++;

        if (cnt_ibi >= 2) {
            double bpm_nvo = 60_000.0 / (double) calcMedIbi();
            if (bpm_nvo >= 38.0 && bpm_nvo <= 195.0) {
                bpm_act = (bpm_act <= 0f)
                    ? (float) bpm_nvo
                    : (float) (bpm_act + 0.35 * (bpm_nvo - bpm_act));
            }
        }
    }

    private long calcMedIbi() {
        for (int i = 0; i < cnt_ibi; i++) ord_ibi[i] = buf_ibi[i];
        Arrays.sort(ord_ibi, 0, cnt_ibi);
        return ord_ibi[cnt_ibi / 2];
    }

    private void notErr(String msj) {
        Log.e(LOG_TAG, msj);
        if (esc_ppg != null) {
            hnd_ui.post(() -> esc_ppg.alErrPpg(msj));
        }
    }
}
