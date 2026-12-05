package com.movementbreaks;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Creates the notification channel and posts the movement-break nudge. */
final class Notifier {

    static final String CHANNEL_ID = "movement_breaks";
    static final int NOTIFICATION_ID = 1;

    private Notifier() {
    }

    static void ensureChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.channel_description));
        channel.enableVibration(true);
        channel.setVibrationPattern(new long[]{0, 250, 150, 250});
        channel.setShowBadge(true);
        manager.createNotificationChannel(channel);
    }

    static void showBreak(Context context) {
        ensureChannel(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        String move = Moves.random();

        Intent openApp = new Intent(context, MainActivity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, 0, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent snooze = new Intent(context, AlarmReceiver.class);
        snooze.setAction(AlarmReceiver.ACTION_SNOOZE);
        PendingIntent snoozePending = PendingIntent.getBroadcast(
                context, Scheduler.REQUEST_SNOOZE_ACTION, snooze,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent done = new Intent(context, AlarmReceiver.class);
        done.setAction(AlarmReceiver.ACTION_DISMISS);
        PendingIntent donePending = PendingIntent.getBroadcast(
                context, Scheduler.REQUEST_DISMISS_ACTION, done,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(move)
                .setStyle(new Notification.BigTextStyle().bigText(move))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .addAction(new Notification.Action.Builder(
                        null, context.getString(R.string.action_done), donePending).build())
                .addAction(new Notification.Action.Builder(
                        null, context.getString(R.string.action_snooze), snoozePending).build())
                .build();

        manager.notify(NOTIFICATION_ID, notification);
    }

    static void cancel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
    }
}
