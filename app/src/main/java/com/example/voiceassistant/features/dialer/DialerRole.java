package com.example.voiceassistant.features.dialer;

import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.util.Log;

/** Whether Jarvis is the phone app, how to ask for it and how to go back. The platform's own confirmation screen always makes the final choice. */
public final class DialerRole {
    private DialerRole() {}

    public static boolean held(Context c) {
        try {
            TelecomManager tm = c.getSystemService(TelecomManager.class);
            return tm != null && c.getPackageName().equals(tm.getDefaultDialerPackage());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The request screen intent, or null when this phone does not offer the role (or the app does not qualify). */
    public static Intent request(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager rm = c.getSystemService(RoleManager.class);
                if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_DIALER)) return null;
                return rm.createRequestRoleIntent(RoleManager.ROLE_DIALER);
            }
            return new Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, c.getPackageName());
        } catch (RuntimeException e) {
            Log.w("Dialer", "role request: " + e.getClass().getSimpleName());
            return null;
        }
    }

    /** Where the owner picks the phone app again (Settings, Apps, Default apps). */
    public static Intent switchBack() {
        return new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
