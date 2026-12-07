package com.example.voiceassistant.features.profile;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

/**
 * The phone's own number as the SIM reports it. Only read when READ_PHONE_NUMBERS is already
 * granted; this class never asks for it. Many Indian SIMs don't store their number, so null is
 * normal.
 */
final class OwnNumber {
    private static final String TAG = "OwnNumber";

    private OwnNumber() {}

    /** "98765 43210", or null when unknown or not allowed. Cheap; safe on the main thread. */
    static String fromSim(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                SubscriptionManager sm = context.getSystemService(SubscriptionManager.class);
                if (sm != null) {
                    int sub = SubscriptionManager.getDefaultVoiceSubscriptionId();
                    if (sub == SubscriptionManager.INVALID_SUBSCRIPTION_ID) sub = SubscriptionManager.getDefaultSubscriptionId();
                    if (sub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                        String n = ProfileValues.simNumber(sm.getPhoneNumber(sub));
                        if (n != null) return n;
                    }
                }
            }
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                @SuppressWarnings("deprecation") String line1 = tm.getLine1Number();
                return ProfileValues.simNumber(line1);
            }
        } catch (SecurityException | IllegalStateException | UnsupportedOperationException e) {
            Log.w(TAG, "Couldn't read the SIM number: " + e.getMessage());
        }
        return null;
    }
}
