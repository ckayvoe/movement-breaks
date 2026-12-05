package com.movementbreaks;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/**
 * Plays the nudge as an alarm rather than as a notification.
 *
 * A notification channel's sound goes through the notification stream, which the
 * ringer silences in Silent and Vibrate modes, and its vibration is limited to a
 * single short channel pattern. To ring through those modes and to keep buzzing
 * for a minute, the alert has to own the audio and the vibrator itself: the sound
 * is played on USAGE_ALARM (the alarm stream ignores ringer mode) and the
 * vibrator runs a repeating waveform until this service stops it.
 */
public class AlertService extends Service {

    static final String ACTION_ALERT = "com.movementbreaks.ALERT";

    /** How long the alert rings and buzzes before giving up. */
    static final long ALERT_DURATION_MS = 60_000L;

    private static final long[] VIBRATION_PATTERN = {0, 700, 500};

    /** Set while running, so other components can stop it without a background start. */
    private static AlertService running;

    private MediaPlayer player;
    private Vibrator vibrator;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private PowerManager.WakeLock wakeLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stopRunnable = this::stopSelf;

    static void stopIfRunning() {
        AlertService service = running;
        if (service != null) {
            service.stopSelf();
        }
    }

    static boolean isRunning() {
        return running != null;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Must happen within a few seconds of the service starting.
        String move = Moves.random();
        startForeground(Notifier.NOTIFICATION_ID, Notifier.buildBreak(this, move));

        acquireWakeLock();
        startSound();
        startVibration();

        handler.removeCallbacks(stopRunnable);
        handler.postDelayed(stopRunnable, ALERT_DURATION_MS);

        return START_NOT_STICKY;
    }

    private void acquireWakeLock() {
        if (wakeLock != null) {
            return;
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null) {
            return;
        }
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "movementbreaks:alert");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire(ALERT_DURATION_MS + 10_000L);
    }

    private AudioAttributes alertAttributes() {
        // USAGE_ALARM routes to the alarm stream, which Silent and Vibrate modes
        // do not mute. Falls back to the notification stream when the user has
        // turned the override off.
        int usage = Prefs.overrideSilent(this)
                ? AudioAttributes.USAGE_ALARM
                : AudioAttributes.USAGE_NOTIFICATION;
        return new AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(usage)
                .build();
    }

    private void startSound() {
        Uri sound = Prefs.soundUri(this);
        if (sound == null) {
            return; // user chose Silent
        }
        AudioAttributes attributes = alertAttributes();
        audioManager = getSystemService(AudioManager.class);
        if (audioManager != null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attributes)
                    .build();
            audioManager.requestAudioFocus(focusRequest);
        }
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(attributes);
            player.setDataSource(this, sound);
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch (Exception e) {
            // An unreadable or revoked sound Uri must not take the nudge down;
            // the notification and the vibration still do their job.
            releasePlayer();
        }
    }

    private void startVibration() {
        if (!Prefs.vibrate(this)) {
            return;
        }
        vibrator = resolveVibrator();
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        // repeat = 0 loops the whole pattern until it is cancelled.
        VibrationEffect effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, 0);
        try {
            vibrator.vibrate(effect, alertAttributes());
        } catch (Exception e) {
            try {
                vibrator.vibrate(effect);
            } catch (Exception ignored) {
                // Some OEM builds refuse repeating waveforms; not fatal.
            }
        }
    }

    private Vibrator resolveVibrator() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager = getSystemService(VibratorManager.class);
            return manager == null ? null : manager.getDefaultVibrator();
        }
        return (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
            } catch (Exception ignored) {
                // already torn down
            }
            player.release();
            player = null;
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(stopRunnable);
        releasePlayer();

        if (vibrator != null) {
            vibrator.cancel();
            vibrator = null;
        }
        if (audioManager != null && focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
            focusRequest = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        wakeLock = null;
        running = null;

        // Leave the notification on screen after the ringing stops, so a missed
        // nudge is still visible; detach it from the foreground service first.
        stopForeground(STOP_FOREGROUND_DETACH);
        super.onDestroy();
    }
}
