package com.movementbreaks;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.RingtoneManager;
import android.net.Uri;

/** Tiny wrapper around SharedPreferences so defaults live in one place. */
final class Prefs {

    private static final String NAME = "movement_breaks";
    private static final String K_ENABLED = "enabled";
    private static final String K_START = "start_hour";
    private static final String K_END = "end_hour";
    private static final String K_SOUND = "sound_uri";
    private static final String K_VIBRATE = "vibrate";
    // Key kept from the old "use alarm volume" switch so a value already set survives.
    private static final String K_OVERRIDE = "alarm_stream";
    private static final String K_CHANNEL_GEN = "channel_generation";

    static final int DEFAULT_START = 8;
    static final int DEFAULT_END = 22;

    /** Stored in place of a Uri when the user picks "Silent". */
    private static final String SILENT = "silent";

    private Prefs() {
    }

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context c) {
        return get(c).getBoolean(K_ENABLED, true);
    }

    static void setEnabled(Context c, boolean enabled) {
        get(c).edit().putBoolean(K_ENABLED, enabled).apply();
    }

    static int startHour(Context c) {
        return get(c).getInt(K_START, DEFAULT_START);
    }

    static int endHour(Context c) {
        return get(c).getInt(K_END, DEFAULT_END);
    }

    static void setWindow(Context c, int startHour, int endHour) {
        get(c).edit().putInt(K_START, startHour).putInt(K_END, endHour).apply();
    }

    // ---- sound ----------------------------------------------------------

    /** True when the user has explicitly chosen silence. */
    static boolean isSilent(Context c) {
        return SILENT.equals(get(c).getString(K_SOUND, null));
    }

    /** The chosen sound, or null for silent. Falls back to the system notification sound. */
    static Uri soundUri(Context c) {
        String stored = get(c).getString(K_SOUND, null);
        if (stored == null) {
            return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        if (SILENT.equals(stored)) {
            return null;
        }
        return Uri.parse(stored);
    }

    /** Pass null to mean silent. */
    static void setSoundUri(Context c, Uri uri) {
        get(c).edit().putString(K_SOUND, uri == null ? SILENT : uri.toString()).apply();
    }

    // ---- vibration / volume --------------------------------------------

    static boolean vibrate(Context c) {
        return get(c).getBoolean(K_VIBRATE, true);
    }

    static void setVibrate(Context c, boolean vibrate) {
        get(c).edit().putBoolean(K_VIBRATE, vibrate).apply();
    }

    /** Ring on the alarm stream so Silent and Vibrate modes do not mute the nudge. */
    static boolean overrideSilent(Context c) {
        return get(c).getBoolean(K_OVERRIDE, true);
    }

    static void setOverrideSilent(Context c, boolean override) {
        get(c).edit().putBoolean(K_OVERRIDE, override).apply();
    }

    // ---- channel generation --------------------------------------------

    /**
     * A notification channel's sound and vibration are fixed at creation; later
     * setSound/enableVibration calls are ignored. Recreating a channel under the
     * SAME id also restores the old settings, because Android remembers deleted
     * channels. So every sound change moves us to a brand new channel id.
     */
    static int channelGeneration(Context c) {
        return get(c).getInt(K_CHANNEL_GEN, 0);
    }

    static void bumpChannelGeneration(Context c) {
        get(c).edit().putInt(K_CHANNEL_GEN, channelGeneration(c) + 1).apply();
    }
}
