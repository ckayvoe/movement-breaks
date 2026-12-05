package com.movementbreaks;

import android.content.Context;
import android.content.SharedPreferences;

/** Tiny wrapper around SharedPreferences so defaults live in one place. */
final class Prefs {

    private static final String NAME = "movement_breaks";
    private static final String K_ENABLED = "enabled";
    private static final String K_START = "start_hour";
    private static final String K_END = "end_hour";

    static final int DEFAULT_START = 8;
    static final int DEFAULT_END = 22;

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
}
