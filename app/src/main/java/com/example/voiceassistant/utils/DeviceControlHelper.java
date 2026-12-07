package com.example.voiceassistant.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.util.Log;

public class DeviceControlHelper {
    private static final String TAG = "DeviceControlHelper";

    private static boolean start(Context context, Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "Cannot start " + intent.getAction() + ": " + e.getMessage());
            return false;
        }
    }

    /** Apps can't toggle Wi-Fi since Android 10, so show the quick-settings panel instead. */
    public static boolean openWifiSettings(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && start(context, new Intent(Settings.Panel.ACTION_WIFI))) {
            return true;
        }
        return start(context, new Intent(Settings.ACTION_WIFI_SETTINGS));
    }

    public static boolean openBluetoothSettings(Context context) {
        return start(context, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    public static boolean openMobileDataSettings(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && start(context, new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))) {
            return true;
        }
        return start(context, new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS));
    }

    /** Sets an alarm in the clock app; without a time, opens the clock app's alarm screen. */
    public static boolean setAlarm(Context context, int[] hourMinute, String label) {
        Intent intent;
        if (hourMinute != null) {
            intent = new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, hourMinute[0])
                    .putExtra(AlarmClock.EXTRA_MINUTES, hourMinute[1])
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        } else {
            intent = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        }
        return start(context, intent);
    }

    /**
     * Asks the clock app to turn off the alarm at this time (null: the one ringing, or the clock asks
     * which). The clock app decides; there is no answer to read back.
     */
    public static boolean dismissAlarm(Context context, int[] hourMinute) {
        Intent intent = new Intent(AlarmClock.ACTION_DISMISS_ALARM);
        if (hourMinute != null) {
            intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                    .putExtra(AlarmClock.EXTRA_HOUR, hourMinute[0] % 12)
                    .putExtra(AlarmClock.EXTRA_MINUTES, hourMinute[1])
                    .putExtra(AlarmClock.EXTRA_IS_PM, hourMinute[0] >= 12);
        }
        return start(context, intent);
    }

    /** Stops a timer that is ringing (Android 9+). Running timers can't be stopped by other apps. */
    public static boolean dismissTimer(Context context) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return false;
        return start(context, new Intent(AlarmClock.ACTION_DISMISS_TIMER));
    }

    public static boolean openAlarmApp(Context context) {
        return setAlarm(context, null, null);
    }

    /** The clock app's running timers (apps can start timers but not stop or read them). */
    public static boolean showTimers(Context context) {
        return start(context, new Intent(AlarmClock.ACTION_SHOW_TIMERS)) || openAlarmApp(context);
    }

    public static boolean setTimer(Context context, long seconds, String label) {
        Intent intent = new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, (int) Math.min(seconds, 86400))
                .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        return start(context, intent);
    }

    public static void setVolume(Context context, int direction) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
        } catch (SecurityException e) {
            // Muting can be blocked by Do Not Disturb policy.
            Log.e(TAG, "Error adjusting volume: " + e.getMessage());
        }
    }

    public static boolean browseUrl(Context context, String url) {
        String formattedUrl = url.startsWith("http://") || url.startsWith("https://") ? url : "https://" + url;
        return start(context, new Intent(Intent.ACTION_VIEW, Uri.parse(formattedUrl)));
    }

    public static boolean webSearch(Context context, String query) {
        // Defence in depth (the browser does not pass through OutboundGuard): private words never go into a Google address.
        // Callers check first and say the "kept on the phone" line; this only stops a caller that forgot.
        if (OutboundGuard.verdictForText(query) != null) return false;
        return browseUrl(context, "https://www.google.com/search?q=" + Uri.encode(query));
    }

    /** Opens the given mail app, or the default email app when the package is null/missing. */
    public static boolean openEmail(Context context, String packageName) {
        if (packageName != null && AppHelper.isInstalled(context, packageName)) {
            Intent launch = context.getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch != null && start(context, launch)) return true;
        }
        return start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL));
    }

    /** Ringing, not yet answered: the microphone is still free. */
    public static boolean isRinging(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.getMode() == AudioManager.MODE_RINGTONE;
    }

    public static boolean isInCall(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return false;
        int mode = am.getMode();
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
                || mode == AudioManager.MODE_RINGTONE;
    }
}
