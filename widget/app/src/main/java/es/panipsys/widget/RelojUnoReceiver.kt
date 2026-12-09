// =============================================================================
// Timestamp: 2026-12-09
// Version: 1.2.0
// Author & Credits: https://www.alawise.es/1-s
// AppWidgetProvider driving live UTC AnalogClock + transparent PanIpSys dial.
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
import android.os.PowerManager
import android.widget.RemoteViews

class RelojUnoReceiver : AppWidgetProvider() {

    override fun onUpdate(sys_ctx: Context, sys_mgr: AppWidgetManager, lst_ids: IntArray) {
        for (wgt_id in lst_ids) {
            actWgt(sys_ctx, sys_mgr, wgt_id)
        }
        if (lst_ids.isNotEmpty()) {
            prgAlm(sys_ctx)
        }
    }

    override fun onAppWidgetOptionsChanged(
        sys_ctx: Context,
        sys_mgr: AppWidgetManager,
        wgt_id: Int,
        new_opt: Bundle
    ) {
        actWgt(sys_ctx, sys_mgr, wgt_id)
    }

    override fun onReceive(sys_ctx: Context, sys_int: Intent) {
        super.onReceive(sys_ctx, sys_int)
        val act_str = sys_int.action ?: return
        if (act_str == "es.panipsys.widget.ACT_SYNC" ||
            act_str == Intent.ACTION_TIME_CHANGED ||
            act_str == Intent.ACTION_TIMEZONE_CHANGED ||
            act_str == Intent.ACTION_SCREEN_ON
        ) {
            val sys_mgr = AppWidgetManager.getInstance(sys_ctx)
            val cmp_nom = ComponentName(sys_ctx, RelojUnoReceiver::class.java)
            onUpdate(sys_ctx, sys_mgr, sys_mgr.getAppWidgetIds(cmp_nom))
        }
    }

    companion object {
        fun actWgt(sys_ctx: Context, sys_mgr: AppWidgetManager, wgt_id: Int) {
            val chr_ts = System.currentTimeMillis()
            val est_pan = PanIpSysCore.calcEst(chr_ts)
            val opt_bnd = sys_mgr.getAppWidgetOptions(wgt_id)
            val min_w = opt_bnd.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
            val min_h = opt_bnd.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)

            // 2x2 shows strictly the watch dial; larger grids draw telemetry INSIDE the dial
            val ver_dat = (min_w >= 210 && min_h >= 210)
            val dim_bmp = if (ver_dat) 640 else 512

            val rmt_vw = RemoteViews(sys_ctx.packageName, R.layout.reloj_uno_widget)
            rmt_vw.setImageViewBitmap(
                R.id.img_esfera,
                EsferaCanvas.rndEsf(est_pan, dim_bmp, ver_dat)
            )

            // Tap anywhere on the watch to force immediate glyph synchronization
            val int_syn = Intent(sys_ctx, RelojUnoReceiver::class.java).apply {
                action = "es.panipsys.widget.ACT_SYNC"
            }
            val pnd_syn = PendingIntent.getBroadcast(
                sys_ctx, wgt_id, int_syn,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rmt_vw.setOnClickPendingIntent(R.id.raiz_widget, pnd_syn)

            sys_mgr.updateAppWidget(wgt_id, rmt_vw)
        }

        private fun prgAlm(sys_ctx: Context) {
            val sys_alm = sys_ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val sys_pwr = sys_ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            val int_syn = Intent(sys_ctx, RelojUnoReceiver::class.java).apply {
                action = "es.panipsys.widget.ACT_SYNC"
            }
            val pnd_alm = PendingIntent.getBroadcast(
                sys_ctx, 1001, int_syn,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // Refresh glyphs every 15s while screen is awake (1 pseudo-minute), every 60s when idle
            val chr_act = System.currentTimeMillis()
            val pas_ms = if (sys_pwr.isInteractive) 15_000L else 60_000L
            val nxt_ms = ((chr_act / pas_ms) + 1L) * pas_ms
            sys_alm.setAndAllowWhileIdle(AlarmManager.RTC, nxt_ms, pnd_alm)
        }
    }
}
