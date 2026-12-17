// =============================================================================
// Timestamp: 2026-12-17
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Persistent layer settings and multifunctional metronome/strobe engine with
// lossless conversion across BPM, Classic Hz (3 dec, up to 40 Hz), PanIpSys
// 16/23/16/23 UTC, Biofeedback Ramp, unlimited AIM (+-5 BPM), Camera PPG torch
// preference, Red Countdown Activation Alarm, and 3-tier calm haptics.
// =============================================================================
package es.panipsys.widget

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

data class CfgCap(
    var tz_off: Int = 1,
    var cla_ana: Boolean = true,
    var cla_dig: Boolean = true,
    var cla_grd: Boolean = true,
    var pan_ana: Boolean = true,
    var pan_dig: Boolean = true,
    var pan_grd: Boolean = true,
    var bpm_dot: Boolean = true,
    var bpm_snd: Boolean = false,
    var bpm_vib: Boolean = false,
    var bpm_str: Boolean = false,
    var bpm_met: Int = 60,
    var cnt_ros: Int = 23,
    var met_act: Boolean = true,
    var mod_sel: Int = 1,             // 0=BPM, 1=Classic Hz, 2=PanIpSys, 3=Biofeedback, 4=AIM
    var frq_mhz: Int = 1000,          // Classic frequency in mHz (1..40,000)
    var pan_f3: Int = 0,
    var pan_f4: Int = 1,
    var pan_f5: Int = 0,
    var pan_f6: Int = 0,
    var bio_act_dir: Boolean = false, // false=Relax (-%), true=Activate (+%)
    var bio_pct: Int = 10,            // 5, 10, 15, 20
    var bio_min: Int = 5,             // Ramp duration X in minutes (1..60)
    var bpm_ini: Int = 75,            // Base BPM for Biofeedback ramp
    var aim_tol: Int = 5,             // Unlimited AIM tolerance window (+-BPM)
    var aim_esc_pan: Boolean = false, // AIM active scale: false=Classic, true=PanIpSys
    var ppg_lin_mod: Int = PpgCamSensor.LIN_AUT, // 0=OFF, 1=AUTO, 2=ON
    var alm_act: Boolean = false,     // Red Countdown Activation Alarm armed flag
    var chr_alm_ini: Long = 0L,
    var chr_alm_fin: Long = 0L
)

object MetronomoCalc {
    const val MOD_BPM = 0
    const val MOD_CLA = 1
    const val MOD_PAN = 2
    const val MOD_BIO = 3
    const val MOD_AIM = 4

    const val DIA_MS_DBL = 86_400_000.0
    const val DIA_MS_LNG = 86_400_000L
    const val TOT_F6_DIA = 49_836_032.0
    const val MAX_TIC_F6 = 49_836_031L
    const val MIN_MHZ = 1
    const val MAX_MHZ = 40_000
    const val MIN_PER_MS = 25.0
    const val ALM_RMP_MS = 60_000L

    fun ticPanF6(cfg: CfgCap): Long {
        val f3 = cfg.pan_f3.coerceIn(0, 15).toLong()
        val f4 = cfg.pan_f4.coerceIn(0, 22).toLong()
        val f5 = cfg.pan_f5.coerceIn(0, 15).toLong()
        val f6 = cfg.pan_f6.coerceIn(0, 22).toLong()
        val tot_tic = ((f3 * 23L + f4) * 16L + f5) * 23L + f6
        return if (tot_tic <= 0L) 1L else tot_tic
    }

    fun convClaAPan(cfg: CfgCap) {
        val mhz_cln = cfg.frq_mhz.coerceIn(MIN_MHZ, MAX_MHZ)
        val per_ms = 1_000_000.0 / mhz_cln.toDouble()
        val tic_tot = ((per_ms * TOT_F6_DIA) / DIA_MS_DBL)
            .roundToLong()
            .coerceIn(1L, MAX_TIC_F6)
        var rem_tic = tic_tot
        cfg.pan_f6 = (rem_tic % 23L).toInt(); rem_tic /= 23L
        cfg.pan_f5 = (rem_tic % 16L).toInt(); rem_tic /= 16L
        cfg.pan_f4 = (rem_tic % 23L).toInt(); rem_tic /= 23L
        cfg.pan_f3 = (rem_tic % 16L).toInt()
        cfg.bpm_met = ((mhz_cln * 60.0) / 1000.0).roundToInt().coerceIn(1, 2400)
    }

    fun convPanACla(cfg: CfgCap) {
        val per_ms = (ticPanF6(cfg).toDouble() * DIA_MS_DBL) / TOT_F6_DIA
        val mhz_eqv = if (per_ms > 0.0) {
            (1_000_000.0 / per_ms).roundToInt().coerceIn(MIN_MHZ, MAX_MHZ)
        } else {
            MAX_MHZ
        }
        cfg.frq_mhz = mhz_eqv
        cfg.bpm_met = ((mhz_eqv * 60.0) / 1000.0).roundToInt().coerceIn(1, 2400)
    }

    fun perTeoMs(cfg: CfgCap): Double {
        return if (cfg.mod_sel == MOD_PAN || (cfg.mod_sel == MOD_AIM && cfg.aim_esc_pan)) {
            (ticPanF6(cfg).toDouble() * DIA_MS_DBL) / TOT_F6_DIA
        } else {
            1_000_000.0 / cfg.frq_mhz.coerceIn(MIN_MHZ, MAX_MHZ).toDouble()
        }
    }

    fun perActMs(cfg: CfgCap): Double = perTeoMs(cfg).coerceAtLeast(MIN_PER_MS)

    fun frqTeoHz(cfg: CfgCap): Double {
        val per_ms = perTeoMs(cfg)
        return if (per_ms > 0.0) 1000.0 / per_ms else 0.0
    }

    fun fmtPan(cfg: CfgCap): String = String.format(
        Locale.US, "%02d/%02d/%02d/%02d",
        cfg.pan_f3.coerceIn(0, 15), cfg.pan_f4.coerceIn(0, 22),
        cfg.pan_f5.coerceIn(0, 15), cfg.pan_f6.coerceIn(0, 22)
    )

    fun fmtHz(cfg: CfgCap): String = String.format(Locale.US, "%.3f Hz", frqTeoHz(cfg))
}

object CfgStore {
    private const val PREF_NOM = "panipsys_v172_cfg"

    fun carCfg(ctx: Context): CfgCap {
        val prf = ctx.getSharedPreferences(PREF_NOM, Context.MODE_PRIVATE)
        val bpm_leg = prf.getInt("bpm_met", 60).coerceIn(1, 2400)
        val mhz_def = ((bpm_leg * 1000.0) / 60.0).roundToInt().coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
        val pct_raw = prf.getInt("bio_pct", 10)
        val pct_ok = if (pct_raw in intArrayOf(5, 10, 15, 20)) pct_raw else 10
        val cfg_car = CfgCap(
            tz_off = prf.getInt("tz_off", 1),
            cla_ana = prf.getBoolean("cla_ana", true),
            cla_dig = prf.getBoolean("cla_dig", true),
            cla_grd = prf.getBoolean("cla_grd", true),
            pan_ana = prf.getBoolean("pan_ana", true),
            pan_dig = prf.getBoolean("pan_dig", true),
            pan_grd = prf.getBoolean("pan_grd", true),
            bpm_dot = prf.getBoolean("bpm_dot", true),
            bpm_snd = prf.getBoolean("bpm_snd", false),
            bpm_vib = prf.getBoolean("bpm_vib", false),
            bpm_str = prf.getBoolean("bpm_str", false),
            bpm_met = bpm_leg,
            cnt_ros = prf.getInt("cnt_ros", 23).coerceIn(0, 999),
            met_act = prf.getBoolean("met_act", true),
            mod_sel = prf.getInt("mod_sel", MetronomoCalc.MOD_CLA).coerceIn(0, 4),
            frq_mhz = prf.getInt("frq_mhz", mhz_def).coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ),
            pan_f3 = prf.getInt("pan_f3", 0).coerceIn(0, 15),
            pan_f4 = prf.getInt("pan_f4", 1).coerceIn(0, 22),
            pan_f5 = prf.getInt("pan_f5", 0).coerceIn(0, 15),
            pan_f6 = prf.getInt("pan_f6", 0).coerceIn(0, 22),
            bio_act_dir = prf.getBoolean("bio_act_dir", false),
            bio_pct = pct_ok,
            bio_min = prf.getInt("bio_min", 5).coerceIn(1, 60),
            bpm_ini = prf.getInt("bpm_ini", 75).coerceIn(30, 220),
            aim_tol = prf.getInt("aim_tol", 5).coerceIn(1, 30),
            aim_esc_pan = prf.getBoolean("aim_esc_pan", false),
            ppg_lin_mod = prf.getInt("ppg_lin_mod", PpgCamSensor.LIN_AUT).coerceIn(0, 2),
            alm_act = prf.getBoolean("alm_act", false),
            chr_alm_ini = prf.getLong("chr_alm_ini", 0L),
            chr_alm_fin = prf.getLong("chr_alm_fin", 0L)
        )
        if (cfg_car.mod_sel == MetronomoCalc.MOD_PAN || (cfg_car.mod_sel == MetronomoCalc.MOD_AIM && cfg_car.aim_esc_pan)) {
            MetronomoCalc.convPanACla(cfg_car)
        } else {
            MetronomoCalc.convClaAPan(cfg_car)
        }
        return cfg_car
    }

    fun grdCfg(ctx: Context, cfg: CfgCap) {
        cfg.mod_sel = cfg.mod_sel.coerceIn(0, 4)
        if (cfg.mod_sel == MetronomoCalc.MOD_PAN || (cfg.mod_sel == MetronomoCalc.MOD_AIM && cfg.aim_esc_pan)) {
            MetronomoCalc.convPanACla(cfg)
        } else {
            MetronomoCalc.convClaAPan(cfg)
        }
        val mhz_cln = cfg.frq_mhz.coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
        val bpm_syn = ((mhz_cln * 60.0) / 1000.0).roundToInt().coerceIn(1, 2400)
        cfg.frq_mhz = mhz_cln
        cfg.bpm_met = bpm_syn
        ctx.getSharedPreferences(PREF_NOM, Context.MODE_PRIVATE).edit()
            .putInt("tz_off", cfg.tz_off)
            .putBoolean("cla_ana", cfg.cla_ana)
            .putBoolean("cla_dig", cfg.cla_dig)
            .putBoolean("cla_grd", cfg.cla_grd)
            .putBoolean("pan_ana", cfg.pan_ana)
            .putBoolean("pan_dig", cfg.pan_dig)
            .putBoolean("pan_grd", cfg.pan_grd)
            .putBoolean("bpm_dot", cfg.bpm_dot)
            .putBoolean("bpm_snd", cfg.bpm_snd)
            .putBoolean("bpm_vib", cfg.bpm_vib)
            .putBoolean("bpm_str", cfg.bpm_str)
            .putInt("bpm_met", bpm_syn)
            .putInt("cnt_ros", cfg.cnt_ros.coerceIn(0, 999))
            .putBoolean("met_act", cfg.met_act)
            .putInt("mod_sel", cfg.mod_sel)
            .putInt("frq_mhz", mhz_cln)
            .putInt("pan_f3", cfg.pan_f3.coerceIn(0, 15))
            .putInt("pan_f4", cfg.pan_f4.coerceIn(0, 22))
            .putInt("pan_f5", cfg.pan_f5.coerceIn(0, 15))
            .putInt("pan_f6", cfg.pan_f6.coerceIn(0, 22))
            .putBoolean("bio_act_dir", cfg.bio_act_dir)
            .putInt("bio_pct", cfg.bio_pct)
            .putInt("bio_min", cfg.bio_min.coerceIn(1, 60))
            .putInt("bpm_ini", cfg.bpm_ini.coerceIn(30, 220))
            .putInt("aim_tol", cfg.aim_tol.coerceIn(1, 30))
            .putBoolean("aim_esc_pan", cfg.aim_esc_pan)
            .putInt("ppg_lin_mod", cfg.ppg_lin_mod.coerceIn(0, 2))
            .putBoolean("alm_act", cfg.alm_act)
            .putLong("chr_alm_ini", cfg.chr_alm_ini)
            .putLong("chr_alm_fin", cfg.chr_alm_fin)
            .apply()
    }
}

class MetronomoEng(ctx: Context) {
    private val sys_vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    // Lazy reusable static AudioTracks so AppWidget broadcasts never leak audio handles
    private var trk_nor: AudioTrack? = null
    private var trk_acc: AudioTrack? = null

    var idx_sec: Int = 0; private set
    var idx_pul: Long = 0L; private set
    var flg_acc: Boolean = false; private set
    var chr_ult: Long = 0L; private set
    var est_bio: Int = 0           // +1 positive/in-band, 0 neutral, -1 opposite/drifting
    var alm_rmp_ini: Long = 0L     // 60s progressive haptic wake ramp start timestamp
    private var ult_utc_tic: Long = -1L

    fun rstFas() { ult_utc_tic = -1L }

    fun libAud() {
        libTrk(trk_nor); trk_nor = null
        libTrk(trk_acc); trk_acc = null
    }

    private fun libTrk(trk: AudioTrack?) {
        if (trk == null) return
        try { trk.stop() } catch (_: Throwable) {}
        try { trk.release() } catch (_: Throwable) {}
    }

    private fun genClk(frq_hz: Double, dur_seg: Double, amp: Double): ShortArray {
        val sr = 22050
        val len = (sr * dur_seg).toInt()
        val buf = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sr
            buf[i] = (sin(2.0 * PI * frq_hz * t) * exp(-t * 95.0) * amp * Short.MAX_VALUE).toInt().toShort()
        }
        return buf
    }

    private fun creTrk(buf: ShortArray): AudioTrack? {
        return try {
            val min_b = AudioTrack.getMinBufferSize(
                22050, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val tam_sht = maxOf(buf.size, maxOf(min_b / 2, 1024))
            val buf_pad = ShortArray(tam_sht)
            System.arraycopy(buf, 0, buf_pad, 0, buf.size)
            val trk = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(22050)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buf_pad.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            trk.write(buf_pad, 0, buf_pad.size)
            trk
        } catch (_: Throwable) {
            null
        }
    }

    fun dspPul(cfg: CfgCap, chr_aho: Long) {
        idx_pul++
        idx_sec = (idx_sec + 1) % 23
        emuSen(cfg, chr_aho)
    }

    fun synPanUtc(cfg: CfgCap, chr_aho: Long) {
        val per_ms = MetronomoCalc.perActMs(cfg)
        val ms_dia = Math.floorMod(chr_aho, MetronomoCalc.DIA_MS_LNG).toDouble()
        val tic_act = floor(ms_dia / per_ms).toLong()
        if (ult_utc_tic < 0L) {
            ult_utc_tic = tic_act
            idx_sec = Math.floorMod(tic_act, 23L).toInt()
            return
        }
        if (tic_act != ult_utc_tic) {
            ult_utc_tic = tic_act
            idx_pul++
            idx_sec = Math.floorMod(tic_act, 23L).toInt()
            emuSen(cfg, chr_aho)
        }
    }

    private fun emuSen(cfg: CfgCap, chr_aho: Long) {
        chr_ult = chr_aho
        val es_cnd = (cfg.mod_sel == MetronomoCalc.MOD_BIO || cfg.mod_sel == MetronomoCalc.MOD_AIM)
        if (es_cnd) {
            // Keep Biofeedback & AIM calm: disable Rosary /23 jolt, use 3-tier directional haptics
            flg_acc = false
            if (cfg.bpm_snd) tocTrk(false)
            if (cfg.bpm_vib) vibBio(est_bio, chr_aho)
        } else {
            flg_acc = (cfg.cnt_ros > 0) && ((idx_pul % cfg.cnt_ros.toLong()) == 0L)
            if (cfg.bpm_snd) tocTrk(flg_acc)
            if (cfg.bpm_vib) vibPul(flg_acc)
        }
    }

    private fun tocTrk(acc: Boolean) {
        val trk = if (acc) {
            if (trk_acc == null) trk_acc = creTrk(genClk(1560.0, 0.040, 0.85))
            trk_acc
        } else {
            if (trk_nor == null) trk_nor = creTrk(genClk(880.0, 0.022, 0.45))
            trk_nor
        } ?: return
        try {
            if (trk.playState == AudioTrack.PLAYSTATE_PLAYING) trk.pause()
            trk.stop()
            trk.reloadStaticData()
            trk.play()
        } catch (_: Throwable) {}
    }

    // Gentle double-pulse wake signature when the Red Countdown Alarm fires
    fun vibDob() {
        val vib = sys_vib ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 35L, 80L, 35L),
                        intArrayOf(0, 185, 0, 210),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(longArrayOf(0L, 35L, 80L, 35L), -1)
            }
        } catch (_: Exception) {}
    }

    // 3-tier Biofeedback/AIM haptics + 60s progressive wake ramp right after Red Alarm
    private fun vibBio(est_dir: Int, chr_aho: Long) {
        val vib = sys_vib ?: return
        var dur_vib = when {
            est_dir > 0 -> 12L
            est_dir < 0 -> 45L
            else -> 22L
        }
        var amp_vib = when {
            est_dir > 0 -> 85
            est_dir < 0 -> 235
            else -> 145
        }
        if (alm_rmp_ini > 0L) {
            val elp_r = chr_aho - alm_rmp_ini
            if (elp_r in 0L until MetronomoCalc.ALM_RMP_MS) {
                val prg_r = (elp_r.toDouble() / MetronomoCalc.ALM_RMP_MS.toDouble()).coerceIn(0.0, 1.0)
                dur_vib = (16.0 + 18.0 * prg_r).roundToLong()
                amp_vib = (60.0 + 160.0 * prg_r).roundToInt()
            } else if (elp_r >= MetronomoCalc.ALM_RMP_MS) {
                alm_rmp_ini = 0L
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(dur_vib, amp_vib))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(dur_vib)
            }
        } catch (_: Exception) {}
    }

    private fun vibPul(acc: Boolean) {
        val vib = sys_vib ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(if (acc) 65L else 20L, if (acc) 255 else 110))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(if (acc) 65L else 20L)
            }
        } catch (_: Exception) {}
    }
}
