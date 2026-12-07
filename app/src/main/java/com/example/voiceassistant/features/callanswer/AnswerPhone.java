package com.example.voiceassistant.features.callanswer;

import android.Manifest;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.ContactsContract;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.payguard.PayGuard;

/** The Android facts the answer decision needs. Background thread. Every call is safe: a failure answers "no / unknown". */
final class AnswerPhone {
    private AnswerPhone() {}

    private static final String TAG = "CallAnswer";

    static boolean has(Context c, String permission) {
        return ContextCompat.checkSelfPermission(c, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** {name, starred "1"/"0"} for a saved contact, or null when the number is not saved or contacts cannot be read. */
    static String[] contact(Context c, String number) {
        if (number == null || number.replaceAll("[^0-9]", "").length() < 6) return null;
        if (!has(c, Manifest.permission.READ_CONTACTS)) return null;
        try (Cursor cur = c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME, "starred"}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String name = cur.getString(0) == null ? "" : cur.getString(0);
                return new String[]{name, cur.getInt(1) == 1 ? "1" : "0"};
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "contact lookup: " + e.getClass().getSimpleName());
        }
        return null;
    }

    static boolean autoDeclineOn(Context c) {
        try {
            return !JsonStore.of(c, "callguard").string("session", "").isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean focusOn(Context c) {
        try {
            JsonStore s = JsonStore.of(c, "focusfilter");
            return s.flag("focus_on", false) && System.currentTimeMillis() < s.number("focus_until", 0);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean locked(Context c) {
        try {
            KeyguardManager km = c.getSystemService(KeyguardManager.class);
            return km != null && km.isKeyguardLocked();
        } catch (RuntimeException e) {
            return true;
        }
    }

    static boolean inActiveUse(Context c) {
        try {
            PowerManager pm = c.getSystemService(PowerManager.class);
            boolean on = pm != null && pm.isInteractive();
            String launcher = "";
            ResolveInfo ri = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) launcher = ri.activityInfo.packageName;
            return AnswerPolicy.inActiveUse(on, locked(c), PayGuard.lastPackage(), c.getPackageName(), launcher);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Another call is already connected: the audio mode is "in call" while a second one rings. */
    static boolean onAnotherCall(Context c) {
        try {
            AudioManager am = c.getSystemService(AudioManager.class);
            if (am == null) return false;
            int m = am.getMode();
            return m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** AudioManager ringer mode (0 silent, 1 vibrate, 2 normal); normal when unknown. */
    static int ringerMode(Context c) {
        try {
            AudioManager am = c.getSystemService(AudioManager.class);
            return am == null ? AnswerRoute.RINGER_NORMAL : am.getRingerMode();
        } catch (RuntimeException e) {
            return AnswerRoute.RINGER_NORMAL;
        }
    }

    /** Do Not Disturb (any filter other than "allow all") is on. */
    static boolean dnd(Context c) {
        try {
            android.app.NotificationManager nm = c.getSystemService(android.app.NotificationManager.class);
            if (nm == null) return false;
            int f = nm.getCurrentInterruptionFilter();
            return f > android.app.NotificationManager.INTERRUPTION_FILTER_ALL;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A Bluetooth or wired headset / headphones are connected for output. */
    static boolean headset(Context c) {
        try {
            AudioManager am = c.getSystemService(AudioManager.class);
            if (am == null) return false;
            for (android.media.AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (isHeadsetType(d.getType())) return true;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "headset check: " + e.getClass().getSimpleName());
        }
        return false;
    }

    static boolean isHeadsetType(int t) {
        return t == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET || t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                || t == android.media.AudioDeviceInfo.TYPE_USB_HEADSET || (android.os.Build.VERSION.SDK_INT >= 31 && t == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET);
    }

    /** TelephonyManager call state, or -1 when it cannot be read. */
    @SuppressWarnings("deprecation")
    static int callState(Context c) {
        try {
            TelephonyManager tm = c.getSystemService(TelephonyManager.class);
            if (tm == null) return -1;
            return tm.getCallState();
        } catch (RuntimeException e) {
            return -1;
        }
    }
}
