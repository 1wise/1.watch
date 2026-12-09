// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.4.2
// Author & Credits: https://www.alawise.es/1-s
// Low-power AppWidgetProvider: native UTC clocks animate autonomously, ViewFlipper
// advances f4_seg every 639ms, bitmap refreshes politely on subsection changes,
// and onDisabled() clears alarms when the last widget is removed.
// =============================================================================
package es.panipsys.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

class RelojUnoReceiver : AppWidgetProvider() {

    override fun onUpdate(sys_ctx: Context, sys_mgr: AppWidgetManager, lst_ids: IntArray) {
        val chr_ts = System.currentTimeMillis()
        val est_pan = PanIpSysCore.calcEst(chr_ts)
        for (wgt_id in lst_ids) {
            actWgt(sys_ctx, sys_mgr, wgt_id, est_pan)
        }
        if (lst_ids.isNotEmpty()) {
            prgAlm(sys_ctx, chr_ts + est_pan.ms_nxt)
        }
    }

    override fun onAppWidgetOptionsChanged(
        sys_ctx: Context,
        sys_mgr: AppWidgetManager,
        wgt_id: Int,
        new_opt: Bundle
    ) {
        val est_pan = PanIpSysCore.calcEst(System.currentTimeMillis())
        actWgt(sys_ctx, sys_mgr, wgt_id, est_pan)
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

        fun actWgt(sys_ctx: Context, sys_mgr: AppWidgetManager, wgt_id: Int, est_pan: EstPan) {
            val opt_bnd = sys_mgr.getAppWidgetOptions(wgt_id)
            val min_w = opt_bnd.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
            val min_h = opt_bnd.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)

            val ver_dat = (min_w >= 210 || min_h >= 210)
            val dim_bmp = if (ver_dat) 512 else 384

            val rmt_vw = RemoteViews(sys_ctx.packageName, R.layout.reloj_uno_widget)
            rmt_vw.setImageViewBitmap(
                R.id.img_esfera,
                EsferaCanvas.rndEsf(est_pan, dim_bmp, ver_dat, dib_agu = false)
            )
            rmt_vw.setViewVisibility(R.id.lyt_utc_int, if (ver_dat) View.VISIBLE else View.GONE)
            rmt_vw.setDisplayedChild(R.id.flp_f4_seg, est_pan.f4_seg.coerceIn(0, 22))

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
            sys_alm.set(AlarmManager.RTC, chr_nxt, obtPndAlm(sys_ctx))
        }

        private fun cnlAlm(sys_ctx: Context) {
            val sys_alm = sys_ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pnd_alm = obtPndAlm(sys_ctx)
            sys_alm.cancel(pnd_alm)
            pnd_alm.cancel()
        }
    }
}
