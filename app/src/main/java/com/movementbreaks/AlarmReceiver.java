package com.movementbreaks;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires the nudge, then immediately arms the following hour. */
public class AlarmReceiver extends BroadcastReceiver {

    static final String ACTION_FIRE = "com.movementbreaks.FIRE";
    static final String ACTION_FIRE_SNOOZED = "com.movementbreaks.FIRE_SNOOZED";
    static final String ACTION_SNOOZE = "com.movementbreaks.SNOOZE";
    static final String ACTION_DISMISS = "com.movementbreaks.DISMISS";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) {
            action = ACTION_FIRE;
        }

        switch (action) {
            case ACTION_SNOOZE:
                Notifier.cancel(context);
                Scheduler.scheduleSnooze(context);
                break;

            case ACTION_DISMISS:
                Notifier.cancel(context);
                break;

            case ACTION_FIRE_SNOOZED:
                // The regular hourly alarm is still pending separately, so do not re-arm here.
                if (Prefs.isEnabled(context)) {
                    Notifier.showBreak(context);
                }
                break;

            case ACTION_FIRE:
            default:
                if (Prefs.isEnabled(context)) {
                    Notifier.showBreak(context);
                }
                Scheduler.schedule(context);
                break;
        }
    }
}
