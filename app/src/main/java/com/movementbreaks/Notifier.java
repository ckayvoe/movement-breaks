package com.movementbreaks;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

import java.util.List;

/** Owns the notification channel and posts the movement-break nudge. */
final class Notifier {

    /**
     * Channel ids are versioned. Sound and vibration are immutable once a channel
     * exists, so changing them means deleting the old channel and creating a new
     * one under a new id - see Prefs.channelGeneration.
     */
    private static final String CHANNEL_PREFIX = "movement_breaks_v";

    static final int NOTIFICATION_ID = 1;

    /** Buzz - pause - buzz, so it is distinguishable from an ordinary message. */
    private static final long[] VIBRATION_PATTERN = {0, 400, 200, 400};

    private Notifier() {
    }

    static String channelId(Context context) {
        return CHANNEL_PREFIX + Prefs.channelGeneration(context);
    }

    /** Creates the current channel if it is not there yet. Cheap to call often. */
    static void ensureChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        String id = channelId(context);
        if (manager.getNotificationChannel(id) == null) {
            createChannel(context, manager, id);
        }
    }

    /**
     * Applies a changed sound / vibration / volume setting by discarding every
     * channel this app owns and creating a fresh one.
     */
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

        Uri sound = Prefs.soundUri(context);
        if (sound == null) {
            // Explicitly silent.
            channel.setSound(null, null);
        } else {
            int usage = Prefs.useAlarmStream(context)
                    ? AudioAttributes.USAGE_ALARM
                    : AudioAttributes.USAGE_NOTIFICATION;
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(usage)
                    .build();
            channel.setSound(sound, attributes);
        }

        boolean vibrate = Prefs.vibrate(context);
        channel.enableVibration(vibrate);
        if (vibrate) {
            channel.setVibrationPattern(VIBRATION_PATTERN);
        }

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
            // A picked file may have become unreadable; fall through to the default label.
        }
        return context.getString(R.string.sound_unknown);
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

        Notification notification = new Notification.Builder(context, channelId(context))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(move)
                .setStyle(new Notification.BigTextStyle().bigText(move))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setOnlyAlertOnce(false)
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
