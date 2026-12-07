package com.example.voiceassistant.features.perms;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.util.Log;

import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;

/**
 * Turns on Jarvis's OWN accessibility service and notification listener by writing Settings.Secure, which needs the
 * WRITE_SECURE_SETTINGS permission (the owner grants it once from a computer; Android never shows a dialog for it). Other apps'
 * entries are never changed or removed. Every call is guarded and returns false instead of throwing.
 */
public final class SecureGrant {
    private static final String TAG = "SecureGrant";
    private static final String LISTENERS = "enabled_notification_listeners";

    private SecureGrant() {}

    public static boolean hasWriteSecure(Context c) {
        try {
            return c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Adds Jarvis's accessibility service to the enabled list (and switches accessibility on). True when it is enabled afterwards. */
    public static boolean enableAccessibility(Context c) {
        try {
            if (!hasWriteSecure(c)) return false;
            String me = new ComponentName(c, AssistantAccessibilityService.class).flattenToString();
            String now = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (!SecureList.contains(now, me)) {
                Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, SecureList.merge(now, me));
            }
            Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return AssistantAccessibilityService.isEnabled(c);
        } catch (RuntimeException e) {
            Log.w(TAG, "accessibility: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Adds Jarvis's notification listener to the enabled list. True when it is enabled afterwards. */
    public static boolean enableListener(Context c) {
        try {
            if (!hasWriteSecure(c)) return false;
            String me = new ComponentName(c, NotificationReaderService.class).flattenToString();
            String now = Settings.Secure.getString(c.getContentResolver(), LISTENERS);
            if (!SecureList.contains(now, me)) {
                Settings.Secure.putString(c.getContentResolver(), LISTENERS, SecureList.merge(now, me));
            }
            return NotificationReaderService.isEnabled(c);
        } catch (RuntimeException e) {
            Log.w(TAG, "listener: " + e.getClass().getSimpleName());
            return false;
        }
    }
}
