package com.example.voiceassistant.features.dialer;

import android.content.Context;
import android.os.PowerManager;
import android.util.Log;

/** Blanks the screen near the face during an earpiece call (the proximity wake lock), and only then. */
final class Proximity {
    private Proximity() {}

    private static final String TAG = "Dialer";
    private static PowerManager.WakeLock lock;
    private static boolean listening;

    static synchronized void init(Context c) {
        try {
            if (lock == null) {
                PowerManager pm = (PowerManager) c.getApplicationContext().getSystemService(Context.POWER_SERVICE);
                if (pm != null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                    lock = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "jarvis:proximity");
                    lock.setReferenceCounted(false);
                }
            }
            if (!listening) {
                listening = true;
                CallHub.get().addListener(Proximity::refresh);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "proximity init: " + e.getClass().getSimpleName());
        }
    }

    /** Held when a call is connected or dialing and the sound goes to the earpiece; released otherwise. */
    static synchronized void refresh() {
        try {
            if (lock == null) return;
            CallInfo p = CallHub.get().book().primary();
            boolean want = p != null && (p.kind == CallKind.ACTIVE || p.kind == CallKind.DIALING) && AudioRoutes.proximityApplies(CallHub.get().route());
            if (want && !lock.isHeld()) lock.acquire(2 * 60 * 60 * 1000L);
            else if (!want && lock.isHeld()) lock.release();
        } catch (RuntimeException e) {
            Log.w(TAG, "proximity: " + e.getClass().getSimpleName());
        }
    }

    static synchronized void release() {
        try {
            if (lock != null && lock.isHeld()) lock.release();
        } catch (RuntimeException e) {
            Log.w(TAG, "proximity release: " + e.getClass().getSimpleName());
        }
    }
}
