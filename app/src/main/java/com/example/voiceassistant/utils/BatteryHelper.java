package com.example.voiceassistant.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * Battery optimisation. When Samsung's battery saver puts Jarvis to sleep, the service is killed
 * and Android won't let it restart with the microphone (or internet) from the background, so Jarvis
 * asks once to be left out of it. Personal use only: Play would restrict this permission.
 */
public final class BatteryHelper {
    private BatteryHelper() {}

    private static final String PREFS = "Battery";

    public static boolean isUnrestricted(Context context) {
        PowerManager pm = context.getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    /** The system's "Let Jarvis always run in background?" dialog. */
    @SuppressLint("BatteryLife")
    public static Intent requestIntent(Context context) {
        return new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + context.getPackageName()));
    }

    /** True the first time it's called while Jarvis is still optimised: ask then, never nag again. */
    public static boolean shouldAskOnce(Context context) {
        if (isUnrestricted(context)) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean("asked", false)) return false;
        prefs.edit().putBoolean("asked", true).apply();
        return true;
    }
}
