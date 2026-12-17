// =============================================================================
// Timestamp: 2026-12-17
// Version: 1.7.2
// Author & Credits: https://www.alawise.es/1-s
// BroadcastReceiver for 1 Watch Pulse haptic activation alarm: acquires a brief
// wake lock and brings StudioActivity to the front to start the gentle ramp.
// =============================================================================
package es.panipsys.watchstudio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.util.Log;

public class AlarmReceiver extends BroadcastReceiver {

    private static final String LOG_TAG = "PAN_PULSE";

    @Override
    public void onReceive(Context ctx, Intent int_rec) {
        Log.i(LOG_TAG, "AlarmReceiver fired -> waking StudioActivity for haptic activation");
        try {
            PowerManager sys_pwr = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (sys_pwr != null) {
                @SuppressWarnings("deprecation")
                int flg_wkl = PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP;
                PowerManager.WakeLock wkl_tmp = sys_pwr.newWakeLock(flg_wkl, "panipsys:alarm_wake");
                wkl_tmp.setReferenceCounted(false);
                wkl_tmp.acquire(10_000L);
            }
        } catch (Throwable err) {
            Log.e(LOG_TAG, "WakeLock warning in AlarmReceiver", err);
        }

        Intent int_act = new Intent(ctx, StudioActivity.class);
        int_act.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK
            | Intent.FLAG_ACTIVITY_SINGLE_TOP
            | Intent.FLAG_ACTIVITY_CLEAR_TOP
        );
        int_act.putExtra(StudioActivity.EXT_ALM_DIS, true);
        try {
            ctx.startActivity(int_act);
        } catch (Throwable err) {
            Log.e(LOG_TAG, "Could not launch StudioActivity from AlarmReceiver", err);
        }
    }
}
