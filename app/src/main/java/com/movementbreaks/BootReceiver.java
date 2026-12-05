package com.movementbreaks;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Alarms do not survive a reboot, an app update or a clock change, so re-arm on
 * all three. Without this the reminders silently stop after the phone restarts.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Notifier.ensureChannel(context);
        Scheduler.schedule(context);
    }
}
