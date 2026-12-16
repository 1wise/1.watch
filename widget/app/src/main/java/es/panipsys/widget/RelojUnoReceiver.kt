// =============================================================================
// Timestamp: 2026-12-16
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// Drives the live circular transparent widget: EsferaV172 base bitmap, dynamic
// 4-orbit/4-color f4_seg ViewFlipper tinted to f3_min, native AnalogClock with
// classic TZ support (PanIpSys strictly UTC), and exact f3_min rollover alarms.
// =============================================================================
package es.panipsys.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

class RelojUnoReceiver : AppWidgetProvider() {

    override fun onUpdate(sys_ctx: Context, sys_mgr: AppWidgetManager, lst_ids: IntArray) {
        val chr_ts = System.currentTimeMillis()
        val est_pan = PanIpSysCore.calcEst(chr_ts)
        for (wgt_id in lst_ids) {
            actWgt(sys_ctx, sys_mgr, wgt_id, est_pan, chr_ts)
        }
        if (lst_ids.isNotEmpty()) {
            // Wake up right when f3_min rolls over (~14.812s cycle) to switch orbit & color
            val ms_esp = est_pan.ms_nxt.coerceIn(1_000L, 15_500L)
            prgAlm(sys_ctx, chr_ts + ms_esp)
        }
    }

    override fun onAppWidgetOptionsChanged(
        sys_ctx: Context,
        sys_mgr: AppWidgetManager,
        wgt_id: Int,
        new_opt: Bundle
    ) {
        val chr_ts = System.currentTimeMillis()
        val est_pan = PanIpSysCore.calcEst(chr_ts)
        actWgt(sys_ctx, sys_mgr, wgt_id, est_pan, chr_ts)
    }

    override fun onDisabled(sys_ctx: Context) {
        super.onDisabled(sys_ctx)
        cnlAlm(sys_ctx)
    }

    override fun onReceive(sys_ctx: Context, sys_int: Intent) {
        super.onReceive(sys_ctx, sys_int)
        val act_str = sys_int.action ?: return
        if (act_str == ACT_SUB ||
            act_str == Intent.ACTION_TIME_CHANGED ||
            act_str == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val sys_mgr = AppWidgetManager.getInstance(sys_ctx)
            val cmp_nom = ComponentName(sys_ctx, RelojUnoReceiver::class.java)
            val lst_ids = sys_mgr.getAppWidgetIds(cmp_nom)
            if (lst_ids.isEmpty()) {
                cnlAlm(sys_ctx)
            } else {
                onUpdate(sys_ctx, sys_mgr, lst_ids)
            }
        }
    }

    companion object {
        private const val ACT_SUB = "es.panipsys.widget.ACT_SUB"
        private const val COD_ALM = 1001

        // 4-quarter PanIpSys orbit color cycle (matches EsferaV172)
        private val col_orb = intArrayOf(
            Color.parseColor("#5b57e6"), // Indigo-Blue
            Color.parseColor("#3dbb78"), // Green
            Color.parseColor("#eac445"), // Yellow
            Color.parseColor("#e45c67")  // Red
        )

        private val ids_tri = intArrayOf(
            R.id.tri_00, R.id.tri_01, R.id.tri_02, R.id.tri_03, R.id.tri_04,
            R.id.tri_05, R.id.tri_06, R.id.tri_07, R.id.tri_08, R.id.tri_09,
            R.id.tri_10, R.id.tri_11, R.id.tri_12, R.id.tri_13, R.id.tri_14,
            R.id.tri_15, R.id.tri_16, R.id.tri_17, R.id.tri_18, R.id.tri_19,
            R.id.tri_20, R.id.tri_21, R.id.tri_22
        )

        private val res_tri = arrayOf(
            intArrayOf(
                R.drawable.ic_tri_o0_00, R.drawable.ic_tri_o0_01, R.drawable.ic_tri_o0_02, R.drawable.ic_tri_o0_03, R.drawable.ic_tri_o0_04,
                R.drawable.ic_tri_o0_05, R.drawable.ic_tri_o0_06, R.drawable.ic_tri_o0_07, R.drawable.ic_tri_o0_08, R.drawable.ic_tri_o0_09,
                R.drawable.ic_tri_o0_10, R.drawable.ic_tri_o0_11, R.drawable.ic_tri_o0_12, R.drawable.ic_tri_o0_13, R.drawable.ic_tri_o0_14,
                R.drawable.ic_tri_o0_15, R.drawable.ic_tri_o0_16, R.drawable.ic_tri_o0_17, R.drawable.ic_tri_o0_18, R.drawable.ic_tri_o0_19,
                R.drawable.ic_tri_o0_20, R.drawable.ic_tri_o0_21, R.drawable.ic_tri_o0_22
            ),
            intArrayOf(
                R.drawable.ic_tri_o1_00, R.drawable.ic_tri_o1_01, R.drawable.ic_tri_o1_02, R.drawable.ic_tri_o1_03, R.drawable.ic_tri_o1_04,
                R.drawable.ic_tri_o1_05, R.drawable.ic_tri_o1_06, R.drawable.ic_tri_o1_07, R.drawable.ic_tri_o1_08, R.drawable.ic_tri_o1_09,
                R.drawable.ic_tri_o1_10, R.drawable.ic_tri_o1_11, R.drawable.ic_tri_o1_12, R.drawable.ic_tri_o1_13, R.drawable.ic_tri_o1_14,
                R.drawable.ic_tri_o1_15, R.drawable.ic_tri_o1_16, R.drawable.ic_tri_o1_17, R.drawable.ic_tri_o1_18, R.drawable.ic_tri_o1_19,
                R.drawable.ic_tri_o1_20, R.drawable.ic_tri_o1_21, R.drawable.ic_tri_o1_22
            ),
            intArrayOf(
                R.drawable.ic_tri_o2_00, R.drawable.ic_tri_o2_01, R.drawable.ic_tri_o2_02, R.drawable.ic_tri_o2_03, R.drawable.ic_tri_o2_04,
                R.drawable.ic_tri_o2_05, R.drawable.ic_tri_o2_06, R.drawable.ic_tri_o2_07, R.drawable.ic_tri_o2_08, R.drawable.ic_tri_o2_09,
                R.drawable.ic_tri_o2_10, R.drawable.ic_tri_o2_11, R.drawable.ic_tri_o2_12, R.drawable.ic_tri_o2_13, R.drawable.ic_tri_o2_14,
                R.drawable.ic_tri_o2_15, R.drawable.ic_tri_o2_16, R.drawable.ic_tri_o2_17, R.drawable.ic_tri_o2_18, R.drawable.ic_tri_o2_19,
                R.drawable.ic_tri_o2_20, R.drawable.ic_tri_o2_21, R.drawable.ic_tri_o2_22
            ),
            intArrayOf(
                R.drawable.ic_tri_o3_00, R.drawable.ic_tri_o3_01, R.drawable.ic_tri_o3_02, R.drawable.ic_tri_o3_03, R.drawable.ic_tri_o3_04,
                R.drawable.ic_tri_o3_05, R.drawable.ic_tri_o3_06, R.drawable.ic_tri_o3_07, R.drawable.ic_tri_o3_08, R.drawable.ic_tri_o3_09,
                R.drawable.ic_tri_o3_10, R.drawable.ic_tri_o3_11, R.drawable.ic_tri_o3_12, R.drawable.ic_tri_o3_13, R.drawable.ic_tri_o3_14,
                R.drawable.ic_tri_o3_15, R.drawable.ic_tri_o3_16, R.drawable.ic_tri_o3_17, R.drawable.ic_tri_o3_18, R.drawable.ic_tri_o3_19,
                R.drawable.ic_tri_o3_20, R.drawable.ic_tri_o3_21, R.drawable.ic_tri_o3_22
            )
        )

        fun actWgt(
            sys_ctx: Context,
            sys_mgr: AppWidgetManager,
            wgt_id: Int,
            est_pan: EstPan,
            chr_ts: Long = System.currentTimeMillis()
        ) {
            val cfg_act = CfgStore.carCfg(sys_ctx)
            val met_eng = MetronomoEng(sys_ctx)
            val dim_bmp = 512

            val rmt_vw = RemoteViews(sys_ctx.packageName, R.layout.reloj_uno_widget)

            // Render base dial without static classic hands or static f4_seg triangle
            rmt_vw.setImageViewBitmap(
                R.id.img_esfera,
                EsferaV172.rndBmp(chr_ts, dim_bmp, cfg_act, met_eng, es_wgt = true)
            )

            // Sync PanIpSys f4_seg ViewFlipper to current f3_min orbit (0..3) and color (0..3)
            rmt_vw.setViewVisibility(R.id.flp_f4_seg, if (cfg_act.pan_ana) View.VISIBLE else View.GONE)
            if (cfg_act.pan_ana) {
                val orb_idx = (est_pan.f3_min / 4).coerceIn(0, 3)
                val col_tri = col_orb[est_pan.f3_min % 4]
                for (idx_f in 0 until 23) {
                    rmt_vw.setImageViewResource(ids_tri[idx_f], res_tri[orb_idx][idx_f])
                    rmt_vw.setInt(ids_tri[idx_f], "setColorFilter", col_tri)
                }
                rmt_vw.setDisplayedChild(R.id.flp_f4_seg, est_pan.f4_seg.coerceIn(0, 22))
            }

            // Native AnalogClock handles live classic hands; timezone applies only to classic clock
            rmt_vw.setViewVisibility(R.id.clk_utc, if (cfg_act.cla_ana) View.VISIBLE else View.GONE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val tz_str = when {
                    cfg_act.tz_off == 0 -> "UTC"
                    cfg_act.tz_off > 0 -> "GMT+${cfg_act.tz_off}"
                    else -> "GMT${cfg_act.tz_off}"
                }
                rmt_vw.setString(R.id.clk_utc, "setTimeZone", tz_str)
            }

            val int_act = Intent(sys_ctx, ObservatorioActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pnd_act = PendingIntent.getActivity(
                sys_ctx, wgt_id, int_act,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rmt_vw.setOnClickPendingIntent(R.id.raiz_widget, pnd_act)

            sys_mgr.updateAppWidget(wgt_id, rmt_vw)
        }

        private fun obtPndAlm(sys_ctx: Context): PendingIntent {
            val int_sub = Intent(sys_ctx, RelojUnoReceiver::class.java).apply {
                action = ACT_SUB
            }
            return PendingIntent.getBroadcast(
                sys_ctx, COD_ALM, int_sub,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun prgAlm(sys_ctx: Context, chr_nxt: Long) {
            val sys_alm = sys_ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pnd_alm = obtPndAlm(sys_ctx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sys_alm.canScheduleExactAlarms()) {
                sys_alm.setExactAndAllowWhileIdle(AlarmManager.RTC, chr_nxt, pnd_alm)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                sys_alm.setAndAllowWhileIdle(AlarmManager.RTC, chr_nxt, pnd_alm)
            } else {
                sys_alm.set(AlarmManager.RTC, chr_nxt, pnd_alm)
            }
        }

        private fun cnlAlm(sys_ctx: Context) {
            val sys_alm = sys_ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pnd_alm = obtPndAlm(sys_ctx)
            sys_alm.cancel(pnd_alm)
            pnd_alm.cancel()
        }
    }
}
