// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Persistent layer settings and dual-timebase pro metronome engine with
// bidirectional value preservation between Classic (Hz, 3 decimals) and
// PanIpSys fractal intervals (16 / 23 pseudo-sec / 16 / 23).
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
import java.util.concurrent.atomic.AtomicBoolean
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
    var bpm_met: Int = 60,
    var cnt_ros: Int = 23,
    var met_act: Boolean = true,
    var mod_pan: Boolean = false, // false = Classic (Hz), true = PanIpSys (16/23/16/23)
    var frq_mhz: Int = 1000,      // Classic frequency in millihertz (1000 = 1.000 Hz)
    var pan_f3: Int = 0,          // PanIpSys pseudo-minute (0..15)
    var pan_f4: Int = 1,          // PanIpSys pseudo-second (0..22)
    var pan_f5: Int = 0,          // PanIpSys sub-scale 16 (0..15)
    var pan_f6: Int = 0           // PanIpSys sub-scale 23 (0..22)
)

object MetronomoCalc {
    const val DIA_MS_DBL = 86_400_000.0
    const val DIA_MS_LNG = 86_400_000L
    // Total f6 base ticks per UTC day: 16 * 23 * 16 * 23 = 49,836,032
    const val TOT_F6_DIA = 49_836_032.0
    const val MAX_TIC_F6 = 49_836_031L
    const val MIN_MHZ = 1         // 0.001 Hz (1000 s period)
    const val MAX_MHZ = 20_000    // 20.000 Hz (50 ms visual/audio ceiling)
    const val MIN_PER_MS = 50.0

    fun ticPanF6(cfg: CfgCap): Long {
        val f3 = cfg.pan_f3.coerceIn(0, 15).toLong()
        val f4 = cfg.pan_f4.coerceIn(0, 22).toLong()
        val f5 = cfg.pan_f5.coerceIn(0, 15).toLong()
        val f6 = cfg.pan_f6.coerceIn(0, 22).toLong()
        val tot_tic = ((f3 * 23L + f4) * 16L + f5) * 23L + f6
        return if (tot_tic <= 0L) 1L else tot_tic
    }

    // Translates Classic mHz into the closest PanIpSys 16/23/16/23 tuple
    fun convClaAPan(cfg: CfgCap) {
        val mhz_cln = cfg.frq_mhz.coerceIn(MIN_MHZ, MAX_MHZ)
        val per_ms = 1_000_000.0 / mhz_cln.toDouble()
        val tic_tot = ((per_ms * TOT_F6_DIA) / DIA_MS_DBL)
            .roundToLong()
            .coerceIn(1L, MAX_TIC_F6)

        var rem_tic = tic_tot
        cfg.pan_f6 = (rem_tic % 23L).toInt()
        rem_tic /= 23L
        cfg.pan_f5 = (rem_tic % 16L).toInt()
        rem_tic /= 16L
        cfg.pan_f4 = (rem_tic % 23L).toInt()
        rem_tic /= 23L
        cfg.pan_f3 = (rem_tic % 16L).toInt()
    }

    // Translates PanIpSys 16/23/16/23 tuple into the closest Classic mHz value
    fun convPanACla(cfg: CfgCap) {
        val per_ms = (ticPanF6(cfg).toDouble() * DIA_MS_DBL) / TOT_F6_DIA
        val mhz_eqv = if (per_ms > 0.0) {
            (1_000_000.0 / per_ms).roundToInt().coerceIn(MIN_MHZ, MAX_MHZ)
        } else {
            MAX_MHZ
        }
        cfg.frq_mhz = mhz_eqv
        cfg.bpm_met = ((mhz_eqv * 60.0) / 1000.0).roundToInt().coerceIn(1, 1200)
    }

    // Exact theoretical period in ms before visual floor clamp
    fun perTeoMs(cfg: CfgCap): Double {
        return if (cfg.mod_pan) {
            (ticPanF6(cfg).toDouble() * DIA_MS_DBL) / TOT_F6_DIA
        } else {
            val mhz_cln = cfg.frq_mhz.coerceIn(MIN_MHZ, MAX_MHZ)
            1_000_000.0 / mhz_cln.toDouble()
        }
    }

    // Active period in ms clamped to safe 50 ms floor (max 20.000 Hz)
    fun perActMs(cfg: CfgCap): Double {
        return perTeoMs(cfg).coerceAtLeast(MIN_PER_MS)
    }

    fun frqTeoHz(cfg: CfgCap): Double {
        val per_ms = perTeoMs(cfg)
        return if (per_ms > 0.0) 1000.0 / per_ms else 0.0
    }

    fun fmtPan(cfg: CfgCap): String {
        return String.format(
            Locale.US,
            "%02d/%02d/%02d/%02d",
            cfg.pan_f3.coerceIn(0, 15),
            cfg.pan_f4.coerceIn(0, 22),
            cfg.pan_f5.coerceIn(0, 15),
            cfg.pan_f6.coerceIn(0, 22)
        )
    }

    fun fmtHz(cfg: CfgCap): String {
        return String.format(Locale.US, "%.3f Hz", frqTeoHz(cfg))
    }
}

object CfgStore {
    private const val PREF_NOM = "panipsys_v172_cfg"

    fun carCfg(ctx: Context): CfgCap {
        val prf = ctx.getSharedPreferences(PREF_NOM, Context.MODE_PRIVATE)
        val bpm_leg = prf.getInt("bpm_met", 60).coerceIn(1, 1200)
        val mhz_def = ((bpm_leg * 1000.0) / 60.0)
            .roundToInt()
            .coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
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
            bpm_met = bpm_leg,
            cnt_ros = prf.getInt("cnt_ros", 23).coerceIn(0, 999),
            met_act = prf.getBoolean("met_act", true),
            mod_pan = prf.getBoolean("mod_pan", false),
            frq_mhz = prf.getInt("frq_mhz", mhz_def).coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ),
            pan_f3 = prf.getInt("pan_f3", 0).coerceIn(0, 15),
            pan_f4 = prf.getInt("pan_f4", 1).coerceIn(0, 22),
            pan_f5 = prf.getInt("pan_f5", 0).coerceIn(0, 15),
            pan_f6 = prf.getInt("pan_f6", 0).coerceIn(0, 22)
        )
        // Keep both representations consistent on load
        if (cfg_car.mod_pan) {
            MetronomoCalc.convPanACla(cfg_car)
        } else {
            MetronomoCalc.convClaAPan(cfg_car)
        }
        return cfg_car
    }

    fun grdCfg(ctx: Context, cfg: CfgCap) {
        if (cfg.mod_pan) {
            MetronomoCalc.convPanACla(cfg)
        } else {
            MetronomoCalc.convClaAPan(cfg)
        }
        val mhz_cln = cfg.frq_mhz.coerceIn(MetronomoCalc.MIN_MHZ, MetronomoCalc.MAX_MHZ)
        val bpm_syn = ((mhz_cln * 60.0) / 1000.0).roundToInt().coerceIn(1, 1200)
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
            .putInt("bpm_met", bpm_syn)
            .putInt("cnt_ros", cfg.cnt_ros.coerceIn(0, 999))
            .putBoolean("met_act", cfg.met_act)
            .putBoolean("mod_pan", cfg.mod_pan)
            .putInt("frq_mhz", mhz_cln)
            .putInt("pan_f3", cfg.pan_f3.coerceIn(0, 15))
            .putInt("pan_f4", cfg.pan_f4.coerceIn(0, 22))
            .putInt("pan_f5", cfg.pan_f5.coerceIn(0, 15))
            .putInt("pan_f6", cfg.pan_f6.coerceIn(0, 22))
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

    private val pcm_nor: ShortArray = genClk(880.0, 0.022, 0.45)
    private val pcm_acc: ShortArray = genClk(1560.0, 0.040, 0.85)
    private val flg_aud = AtomicBoolean(false)

    var idx_sec: Int = 0
        private set
    var idx_pul: Long = 0L
        private set
    var flg_acc: Boolean = false
        private set
    var chr_ult: Long = 0L
        private set

    private var ult_utc_tic: Long = -1L

    fun rstFas() {
        ult_utc_tic = -1L
    }

    private fun genClk(frq_hz: Double, dur_seg: Double, amp: Double): ShortArray {
        val sr = 22050
        val len = (sr * dur_seg).toInt()
        val buf = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sr
            val env = exp(-t * 95.0)
            buf[i] = (sin(2.0 * PI * frq_hz * t) * env * amp * Short.MAX_VALUE).toInt().toShort()
        }
        return buf
    }

    fun dspPul(cfg: CfgCap, chr_aho: Long) {
        idx_pul++
        idx_sec = ((idx_sec + 1) % 23)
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
        flg_acc = (cfg.cnt_ros > 0) && ((idx_pul % cfg.cnt_ros.toLong()) == 0L)
        chr_ult = chr_aho

        if (cfg.bpm_snd) {
            tocPcm(if (flg_acc) pcm_acc else pcm_nor)
        }
        if (cfg.bpm_vib) {
            vibPul(flg_acc)
        }
    }

    private fun tocPcm(buf: ShortArray) {
        if (!flg_aud.compareAndSet(false, true)) return
        Thread {
            try {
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
                    .setBufferSizeInBytes(buf.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                trk.write(buf, 0, buf.size)
                trk.play()
                Thread.sleep(45)
                trk.release()
            } catch (_: Exception) {
            } finally {
                flg_aud.set(false)
            }
        }.start()
    }

    private fun vibPul(acc: Boolean) {
        val vib = sys_vib ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val dur = if (acc) 65L else 20L
                val amp = if (acc) 255 else 110
                vib.vibrate(VibrationEffect.createOneShot(dur, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(if (acc) 65L else 20L)
            }
        } catch (_: Exception) {
        }
    }
}
