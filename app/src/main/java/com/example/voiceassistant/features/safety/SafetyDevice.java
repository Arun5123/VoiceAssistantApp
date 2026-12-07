package com.example.voiceassistant.features.safety;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/** Battery, SMS and call helpers for the safety features. */
final class SafetyDevice {
    private static final String TAG = "SafetyDevice";

    private SafetyDevice() {}

    static boolean granted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean canSendSms(Context ctx) {
        return granted(ctx, Manifest.permission.SEND_SMS)
                && ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    static int batteryPercent(Context ctx) {
        BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
        if (bm == null) return -1;
        int p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return p >= 0 && p <= 100 ? p : -1;
    }

    /**
     * The SIMs to send from, best first: the default SMS SIM, then every other active SIM. Dual-SIM
     * phones (like the SM-E066B) may have no default SMS SIM ("ask every time"), where
     * SmsManager.getDefault() fails; then the first active SIM leads. Never empty unless the phone
     * has no SMS at all.
     */
    @SuppressWarnings("deprecation")
    static List<SmsManager> smsManagers(Context ctx) {
        List<Integer> subIds = new ArrayList<>();
        int preferred = SubscriptionManager.getDefaultSmsSubscriptionId();
        if (preferred != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(preferred);
        try {
            SubscriptionManager sm = ctx.getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> subs = sm == null ? null : sm.getActiveSubscriptionInfoList();
            if (subs != null) for (SubscriptionInfo s : subs) {
                if (!subIds.contains(s.getSubscriptionId())) subIds.add(s.getSubscriptionId());
            }
        } catch (SecurityException e) {
            Log.w(TAG, "No phone-state permission to list SIMs");
        }
        List<SmsManager> out = new ArrayList<>();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SmsManager base = ctx.getSystemService(SmsManager.class);
                if (base == null) return out;
                for (int id : subIds) out.add(base.createForSubscriptionId(id));
                if (out.isEmpty()) out.add(base);
            } else {
                for (int id : subIds) out.add(SmsManager.getSmsManagerForSubscriptionId(id));
                if (out.isEmpty()) out.add(SmsManager.getDefault());
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "No SMS manager: " + e.getMessage());
        }
        return out;
    }

    private static SmsManager smsManager(Context ctx) {
        List<SmsManager> all = smsManagers(ctx);
        return all.isEmpty() ? null : all.get(0);
    }

    /**
     * Sends a (multipart) SMS without waiting for the result (find my phone). The SOS uses
     * {@link SmsDelivery}, which confirms each text and retries on the other SIM. Call off the main thread.
     */
    static boolean sendSms(Context ctx, String number, String text) {
        if (!canSendSms(ctx)) return false;
        try {
            SmsManager sms = smsManager(ctx);
            if (sms == null) return false;
            ArrayList<String> parts = sms.divideMessage(text);
            sms.sendMultipartTextMessage(number, null, parts, null, null);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "SMS failed: " + e.getMessage());
            return false;
        }
    }

    /** Opens the SMS app with the text ready for the user to press send. */
    static boolean openSmsApp(Context ctx, List<String> numbers, String text) {
        String to = String.join(SafetyText.smsRecipientSeparator(Build.MANUFACTURER), numbers);
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(to)));
        i.putExtra("sms_body", text);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Places the call when CALL_PHONE is granted, else opens the dialer with the number. */
    static boolean call(Context ctx, String number) {
        boolean direct = granted(ctx, Manifest.permission.CALL_PHONE);
        Intent i = new Intent(direct ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean dial(Context ctx, String number) {
        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
