package com.movementbreaks;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Owns all alarm scheduling. One exact alarm is pending at a time; each time it
 * fires the receiver asks for the next one. Boot, time change and app launch all
 * re-arm, so a missed window self-heals.
 */
final class Scheduler {

    static final int REQUEST_MAIN = 1001;
    static final int REQUEST_SNOOZE_ALARM = 1002;
    static final int REQUEST_SNOOZE_ACTION = 1003;
    static final int REQUEST_DISMISS_ACTION = 1004;

    static final long SNOOZE_MILLIS = 10 * 60 * 1000L;

    private Scheduler() {
    }

    private static PendingIntent mainPendingIntent(Context context, boolean mutableLookupOnly) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(AlarmReceiver.ACTION_FIRE);
        int flags = PendingIntent.FLAG_IMMUTABLE
                | (mutableLookupOnly ? PendingIntent.FLAG_NO_CREATE : PendingIntent.FLAG_UPDATE_CURRENT);
        return PendingIntent.getBroadcast(context, REQUEST_MAIN, intent, flags);
    }

    /** Next top-of-the-hour that falls inside the configured window. */
    static long nextTriggerAt(Context context, long now) {
        int start = Prefs.startHour(context);
        int end = Prefs.endHour(context);
        if (end < start) {
            end = start;
        }

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.HOUR_OF_DAY, 1);

        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour < start) {
            cal.set(Calendar.HOUR_OF_DAY, start);
        } else if (hour > end) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
            cal.set(Calendar.HOUR_OF_DAY, start);
        }
        return cal.getTimeInMillis();
    }

    static void schedule(Context context) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return;
        }

        if (!Prefs.isEnabled(context)) {
            cancel(context);
            return;
        }

        long triggerAt = nextTriggerAt(context, System.currentTimeMillis());
        PendingIntent pending = mainPendingIntent(context, false);

        if (canScheduleExact(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        } else {
            // Inexact fallback: still fires, just not to the second.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        }
    }

    static void scheduleSnooze(Context context) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return;
        }
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(AlarmReceiver.ACTION_FIRE_SNOOZED);
        PendingIntent pending = PendingIntent.getBroadcast(
                context, REQUEST_SNOOZE_ALARM, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long triggerAt = System.currentTimeMillis() + SNOOZE_MILLIS;
        if (canScheduleExact(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        }
    }

    static void cancel(Context context) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return;
        }
        PendingIntent existing = mainPendingIntent(context, true);
        if (existing != null) {
            alarmManager.cancel(existing);
            existing.cancel();
        }
    }

    static boolean canScheduleExact(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        return alarmManager != null && alarmManager.canScheduleExactAlarms();
    }

    static String describeNext(Context context) {
        if (!Prefs.isEnabled(context)) {
            return context.getString(R.string.status_off);
        }
        long next = nextTriggerAt(context, System.currentTimeMillis());
        SimpleDateFormat format = new SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault());
        return context.getString(R.string.status_next, format.format(new Date(next)));
    }
}
