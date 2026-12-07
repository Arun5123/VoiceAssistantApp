package com.example.voiceassistant.features.device;

import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;

/** Ringer, Do Not Disturb and brightness. Every write is guarded: these need special access. */
final class DeviceControls {
    private DeviceControls() {}

    private static final String TAG = "DeviceControls";

    static boolean launch(Context context, Intent intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't open " + intent.getAction(), e);
            return false;
        }
    }

    // ------------------------------------------------------------------ ringer & DND

    static boolean hasPolicyAccess(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    static Intent policyAccessIntent() {
        return new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
    }

    static int ringerMode(Context context) {
        AudioManager am = context.getSystemService(AudioManager.class);
        return am == null ? AudioManager.RINGER_MODE_NORMAL : am.getRingerMode();
    }

    /** Android only lets apps with Do Not Disturb access switch into or out of silent. */
    static boolean ringerNeedsPolicyAccess(Context context, int target) {
        boolean touchesSilent = target == AudioManager.RINGER_MODE_SILENT
                || ringerMode(context) == AudioManager.RINGER_MODE_SILENT || isDndOn(context);
        return touchesSilent && !hasPolicyAccess(context);
    }

    static boolean setRinger(Context context, int mode) {
        AudioManager am = context.getSystemService(AudioManager.class);
        if (am == null) return false;
        try {
            // Leaving silent: Samsung keeps DND on underneath, which would still mute the ringer.
            if (mode != AudioManager.RINGER_MODE_SILENT && isDndOn(context) && hasPolicyAccess(context)) {
                setDnd(context, false);
            }
            am.setRingerMode(mode);
            return am.getRingerMode() == mode || mode == AudioManager.RINGER_MODE_SILENT;
        } catch (SecurityException e) {
            Log.w(TAG, "Ringer change refused", e);
            return false;
        }
    }

    static boolean isDndOn(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        int f = nm.getCurrentInterruptionFilter();
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    }

    static boolean setDnd(Context context, boolean on) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        try {
            // Priority mode (not total silence) so alarms and starred contacts still come through.
            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    : NotificationManager.INTERRUPTION_FILTER_ALL);
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "DND change refused", e);
            return false;
        }
    }

    // ------------------------------------------------------------------ brightness

    static boolean canWriteSettings(Context context) {
        return Settings.System.canWrite(context);
    }

    static Intent writeSettingsIntent(Context context) {
        return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.getPackageName()));
    }

    static boolean isAutoBrightness(Context context) {
        return Settings.System.getInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
    }

    static int brightnessPercent(Context context) {
        int level = Settings.System.getInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return BrightnessMath.percentForLevel(level);
    }

    /** Sets the slider to {@code percent}; switches auto brightness off, or it would override us. */
    static boolean setBrightnessPercent(Context context, int percent) {
        ContentResolver cr = context.getContentResolver();
        try {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            return Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, BrightnessMath.levelForPercent(percent));
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Brightness change refused", e);
            return false;
        }
    }

    static boolean setAutoBrightness(Context context, boolean on) {
        try {
            return Settings.System.putInt(context.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                    on ? Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC : Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Auto-brightness change refused", e);
            return false;
        }
    }
}
