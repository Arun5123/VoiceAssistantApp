package com.example.voiceassistant.receivers;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CallLog;
import android.telephony.TelephonyManager;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.PhoneEvents;

/**
 * Turns phone-state broadcasts into one {@link PhoneEvents#callEnded} per call. The state is kept
 * in preferences (the app may be restarted between broadcasts); when the call log can be read,
 * its newest entry gives the exact number, name, direction and talk time.
 */
final class CallEnd {
    private CallEnd() {}

    private static final String PREFS = "call_end";

    static void onState(Context context, String state, String number) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            p.edit().putBoolean("active", true).putBoolean("incoming", true).putLong("talk", 0)
                    .putString("number", number == null ? p.getString("number", "") : number).apply();
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            SharedPreferences.Editor e = p.edit();
            if (!p.getBoolean("active", false)) e.putBoolean("active", true).putBoolean("incoming", false).putString("number", "");
            e.putLong("talk", now).apply();
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            if (!p.getBoolean("active", false)) return;
            boolean incoming = p.getBoolean("incoming", false);
            long talk = p.getLong("talk", 0);
            String saved = p.getString("number", "");
            p.edit().clear().apply();
            long seconds = talk > 0 ? Math.max(0, (now - talk) / 1000) : 0;
            Context app = context.getApplicationContext();
            new Thread(() -> {
                String[] fromLog = newestCall(app, now);
                String num = fromLog != null ? fromLog[0] : saved;
                String name = fromLog != null ? fromLog[1] : "";
                boolean in = fromLog != null ? !"out".equals(fromLog[2]) : incoming;
                long secs = fromLog != null ? Long.parseLong(fromLog[3]) : seconds;
                MainThread.get().post(() -> PhoneEvents.callEnded(app, num, name, in, secs));
            }, "call-end").start();
        }
    }

    /** {number, name, "in"/"out", seconds} of the call that just ended, or null. */
    private static String[] newestCall(Context context, long endedAt) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        try {
            Thread.sleep(1500); // the call log is written just after the call ends
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        String[] cols = {CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DURATION, CallLog.Calls.DATE};
        try (Cursor c = context.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols, null, null,
                CallLog.Calls.DATE + " DESC")) {
            if (c == null || !c.moveToFirst()) return null;
            long started = c.getLong(4);
            long duration = c.getLong(3);
            if (endedAt - (started + duration * 1000) > 60_000) return null; // not this call
            int type = c.getInt(2);
            String dir = type == CallLog.Calls.OUTGOING_TYPE ? "out" : "in";
            long secs = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE ? 0 : duration;
            return new String[]{c.getString(0) == null ? "" : c.getString(0), c.getString(1) == null ? "" : c.getString(1),
                    dir, String.valueOf(secs)};
        } catch (RuntimeException e) {
            return null;
        }
    }
}
