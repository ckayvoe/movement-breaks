package com.movementbreaks;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;

import java.util.List;

/**
 * Owns the notification channel and builds the nudge notification.
 *
 * The channel is deliberately silent and non-vibrating: AlertService plays the
 * ringtone on the alarm stream and drives the vibrator itself, so letting the
 * channel also alert would double up. The one channel property that still
 * matters here is Do Not Disturb bypass, and that is immutable once a channel
 * exists, so granting policy access rebuilds the channel under a new id.
 */
final class Notifier {

    private static final String CHANNEL_PREFIX = "movement_breaks_v";

    static final int NOTIFICATION_ID = 1;

    private Notifier() {
    }

    static String channelId(Context context) {
        return CHANNEL_PREFIX + Prefs.channelGeneration(context);
    }

    /** True when the user has granted Do Not Disturb policy access. */
    static boolean hasDndAccess(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        return manager != null && manager.isNotificationPolicyAccessGranted();
    }

    /**
     * Creates the channel if missing, and rebuilds it if the Do Not Disturb
     * bypass it was created with no longer matches what we can now ask for.
     */
    static void ensureChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel existing = manager.getNotificationChannel(channelId(context));
        if (existing == null) {
            createChannel(context, manager, channelId(context));
        } else if (existing.canBypassDnd() != hasDndAccess(context)) {
            rebuildChannel(context);
        }
    }

    static void rebuildChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        List<NotificationChannel> existing = manager.getNotificationChannels();
        if (existing != null) {
            for (NotificationChannel channel : existing) {
                if (channel.getId().startsWith(CHANNEL_PREFIX)) {
                    manager.deleteNotificationChannel(channel.getId());
                }
            }
        }
        Prefs.bumpChannelGeneration(context);
        createChannel(context, manager, channelId(context));
    }

    private static void createChannel(Context context, NotificationManager manager, String id) {
        NotificationChannel channel = new NotificationChannel(
                id,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.channel_description));
        channel.setShowBadge(true);

        // AlertService owns sound and vibration.
        channel.setSound(null, null);
        channel.enableVibration(false);

        // Ignored by the system unless policy access has been granted.
        channel.setBypassDnd(hasDndAccess(context));

        manager.createNotificationChannel(channel);
    }

    /** Human-readable name of the current sound, for the settings screen. */
    static String currentSoundLabel(Context context) {
        if (Prefs.isSilent(context)) {
            return context.getString(R.string.sound_silent);
        }
        Uri uri = Prefs.soundUri(context);
        if (uri == null) {
            return context.getString(R.string.sound_silent);
        }
        try {
            android.media.Ringtone ringtone = RingtoneManager.getRingtone(context, uri);
            if (ringtone != null) {
                String title = ringtone.getTitle(context);
                if (title != null && !title.isEmpty()) {
                    return title;
                }
            }
        } catch (Exception ignored) {
            // A picked file may have become unreadable.
        }
        return context.getString(R.string.sound_unknown);
    }

    static Notification buildBreak(Context context, String move) {
        ensureChannel(context);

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

        return new Notification.Builder(context, channelId(context))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(move)
                .setStyle(new Notification.BigTextStyle().bigText(move))
                .setContentIntent(openPending)
                .setDeleteIntent(donePending)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setOnlyAlertOnce(false)
                .addAction(new Notification.Action.Builder(
                        null, context.getString(R.string.action_done), donePending).build())
                .addAction(new Notification.Action.Builder(
                        null, context.getString(R.string.action_snooze), snoozePending).build())
                .build();
    }

    /** Fallback when the alert service cannot be started. */
    static void postBreakDirect(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildBreak(context, Moves.random()));
        }
    }

    static void cancel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
    }
}
