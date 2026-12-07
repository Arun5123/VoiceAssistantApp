package com.example.voiceassistant.features.delivery;

import android.content.Context;
import android.content.SharedPreferences;

/** The heads-up setting: on or off (off until asked), the time, and the day it was last said. Never throws. */
public final class DeliveryStore {
    private DeliveryStore() {}

    private static final String PREFS = "delivery_prefs";
    private static final int DEFAULT_HOUR = 8;

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isOn(Context c) {
        try {
            return prefs(c).getBoolean("on", true) /* owner 2026-12-01: heads-up on by default */;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static int hour(Context c) {
        try {
            return prefs(c).getInt("hour", DEFAULT_HOUR);
        } catch (RuntimeException e) {
            return DEFAULT_HOUR;
        }
    }

    public static int minute(Context c) {
        try {
            return prefs(c).getInt("minute", 0);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    public static void set(Context c, boolean on, int hour, int minute) {
        try {
            prefs(c).edit().putBoolean("on", on).putInt("hour", hour).putInt("minute", minute).apply();
        } catch (RuntimeException e) {
            // no storage: the setting is simply not kept
        }
    }

    /** The day (yyyymmdd) the heads-up was last said or posted; 0 when never. */
    public static int lastDay(Context c) {
        try {
            return prefs(c).getInt("last_day", 0);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    public static void setLastDay(Context c, int day) {
        try {
            prefs(c).edit().putInt("last_day", day).apply();
        } catch (RuntimeException e) {
            // try again tomorrow
        }
    }
}
