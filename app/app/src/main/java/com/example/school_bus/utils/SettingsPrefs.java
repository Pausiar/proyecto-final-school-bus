package com.example.school_bus.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Preferencias de usuario de la app (notificaciones y frecuencia de GPS).
 * Se centralizan aquí para que los servicios y las pantallas usen los mismos valores.
 */
public final class SettingsPrefs {

    private static final String PREFS_NAME = "settings";
    private static final String KEY_NOTIFICATIONS = "notifications_enabled";
    private static final String KEY_INTERVAL = "location_interval";

    public static final int INTERVAL_MIN_SECONDS = 5;
    public static final int INTERVAL_MAX_SECONDS = 120;
    public static final int INTERVAL_DEFAULT_SECONDS = 15;

    private SettingsPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean notificationsEnabled(Context context) {
        return prefs(context).getBoolean(KEY_NOTIFICATIONS, true);
    }

    public static void setNotificationsEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply();
    }

    public static int locationIntervalSeconds(Context context) {
        int stored = prefs(context).getInt(KEY_INTERVAL, INTERVAL_DEFAULT_SECONDS);
        return clampInterval(stored);
    }

    public static void setLocationIntervalSeconds(Context context, int seconds) {
        prefs(context).edit().putInt(KEY_INTERVAL, clampInterval(seconds)).apply();
    }

    public static int clampInterval(int seconds) {
        if (seconds < INTERVAL_MIN_SECONDS) return INTERVAL_MIN_SECONDS;
        if (seconds > INTERVAL_MAX_SECONDS) return INTERVAL_MAX_SECONDS;
        return seconds;
    }
}
