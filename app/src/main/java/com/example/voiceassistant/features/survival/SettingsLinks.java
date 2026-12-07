package com.example.voiceassistant.features.survival;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

/**
 * Deep links for the setup wizard. Every one is tried inside try/catch and followed by a standard
 * fallback, because Samsung's Device Care activities are not a public API and move between One UI versions.
 */
final class SettingsLinks {
    private static final String TAG = "SettingsLinks";
    static final String DEVICE_CARE = "com.samsung.android.lool";

    private SettingsLinks() {}

    /** Component names of Device Care's battery screens (where "Never sleeping apps" lives), newest layout first. */
    static final String[][] SAMSUNG_BATTERY = {
            {DEVICE_CARE, "com.samsung.android.sm.battery.ui.BatteryActivity"},
            {DEVICE_CARE, "com.samsung.android.sm.ui.battery.BatteryActivity"},
            {DEVICE_CARE, "com.samsung.android.sm.battery.ui.usage.CheckableAppListActivity"},
            {DEVICE_CARE, "com.samsung.android.sm.ui.battery.AppSleepActivity"},
            {"com.samsung.android.sm_cn", "com.samsung.android.sm.ui.battery.BatteryActivity"},
    };

    /** The standard system dialog "Let Jarvis always run in the background?". Returns false when it can't open. */
    static boolean ignoreBatteryDialog(Activity a) {
        return tryStart(a, new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + a.getPackageName())));
    }

    /** The list of apps and their battery optimisation state. */
    static boolean batteryOptimisationList(Activity a) {
        return tryStart(a, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    /** Jarvis's own App info page (Battery, then Unrestricted, is two taps from here). */
    static boolean appInfo(Activity a) {
        return tryStart(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", a.getPackageName(), null)));
    }

    /** "Pause app activity if unused" lives on the permissions page of App info (Android 11+). */
    static boolean autoRevoke(Activity a) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return appInfo(a);
        Intent i = new Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, Uri.fromParts("package", a.getPackageName(), null));
        return tryStart(a, i) || appInfo(a);
    }

    /**
     * Samsung's "Never sleeping apps". Tries Device Care's battery screens, then the system battery list,
     * then App info. Returns the number of the link that opened: 0 Samsung screen, 1 system list, 2 App info, -1 none.
     */
    static int neverSleepingApps(Activity a) {
        if ("samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
            for (String[] c : SAMSUNG_BATTERY) {
                Intent i = new Intent().setComponent(new ComponentName(c[0], c[1]));
                if (tryStart(a, i)) return 0;
            }
        }
        if (batteryOptimisationList(a)) return 1;
        return appInfo(a) ? 2 : -1;
    }

    /** This app's notification settings (where the "Jarvis stopped listening" channel can be turned back on). */
    static boolean appNotifications(Activity a) {
        Intent i = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName());
        return tryStart(a, i) || appInfo(a);
    }

    static boolean tryStart(Context c, Intent i) {
        try {
            if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Can't open " + (i.getAction() != null ? i.getAction() : i.getComponent()) + ": " + e.getMessage());
            return false;
        } catch (RuntimeException e) {
            Log.w(TAG, "Failed to open a settings page", e);
            return false;
        }
    }
}
