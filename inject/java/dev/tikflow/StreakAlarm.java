package dev.tikflow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Build;

/**
 * Inert BroadcastReceiver stub kept for manifest compatibility.
 *
 * Streaks now run strictly while TikTok is open in the foreground; any leftover
 * alarms or network callbacks from earlier builds are cancelled here.
 */
public final class StreakAlarm extends BroadcastReceiver {

    private static final String FIRE = "dev.tikflow.STREAK_FIRE";
    private static final String NET = "dev.tikflow.STREAK_NET";
    private static final int REQUEST = 0x5712;

    @Override
    public void onReceive(Context context, Intent intent) {
        cancelLegacy(context);
    }

    /** Cancels any leftover background alarm or network callback from previous versions. */
    static void cancelLegacy(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        try {
            AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            int immFlag = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            PendingIntent pi = PendingIntent.getBroadcast(app, REQUEST,
                    new Intent(app, StreakAlarm.class).setAction(FIRE),
                    PendingIntent.FLAG_NO_CREATE | immFlag);
            if (pi != null) {
                if (alarms != null) alarms.cancel(pi);
                pi.cancel();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                int mutFlag = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
                PendingIntent netPi = PendingIntent.getBroadcast(app, REQUEST + 2,
                        new Intent(app, StreakAlarm.class).setAction(NET),
                        PendingIntent.FLAG_NO_CREATE | mutFlag);
                if (netPi != null) {
                    ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
                    if (cm != null) cm.unregisterNetworkCallback(netPi);
                    netPi.cancel();
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
