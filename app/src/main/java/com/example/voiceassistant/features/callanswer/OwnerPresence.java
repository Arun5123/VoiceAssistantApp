package com.example.voiceassistant.features.callanswer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.PowerManager;
import android.util.Log;

/**
 * Remembers when the owner last used the phone (screen on, unlock, screen off) and whether they silenced a ringing call themselves
 * (volume key or side key while it rang), so call answering can tell "the owner is right here". Registered once at app start.
 */
public final class OwnerPresence {
    private OwnerPresence() {}

    private static final String TAG = "CallAnswer";
    /** A screen-on this soon after the ring began was the call waking the phone, not the owner. */
    static final long CALL_WAKE_MS = 1_500L;

    private static boolean registered;
    private static volatile long lastScreenOn;
    private static volatile long lastScreenOff;
    private static volatile long lastUnlock;
    private static volatile long ringStart;
    private static volatile boolean ringing;
    private static volatile boolean silenced;
    private static volatile boolean screenOnAtRing;

    public static synchronized void init(Context context) {
        if (registered) return;
        try {
            Context app = context.getApplicationContext();
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_USER_PRESENT);
            f.addAction("android.media.VOLUME_CHANGED_ACTION");
            app.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) {
                    onEvent(i == null ? "" : i.getAction(), i, System.currentTimeMillis());
                }
            }, f);
            registered = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "presence: " + e.getClass().getSimpleName());
        }
    }

    static void onEvent(String action, Intent i, long now) {
        if (Intent.ACTION_SCREEN_ON.equals(action)) {
            lastScreenOn = now;
        } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            lastScreenOff = now;
            if (ringing) silenced = true; // the side key during the ring
        } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
            lastUnlock = now;
        } else if ("android.media.VOLUME_CHANGED_ACTION".equals(action)) {
            if (ringing && i != null && i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) == AudioManager.STREAM_RING) silenced = true;
        }
    }

    /** The phone started to ring. Samples the screen before anything of ours can light it. */
    public static void onRingStart(Context c, long now) {
        try {
            PowerManager pm = c.getSystemService(PowerManager.class);
            boolean on = pm != null && pm.isInteractive();
            // A screen kept on by "Stay awake while charging" (developer option) says nothing about the owner being near (owner's phone, 2026-12-01).
            screenOnAtRing = on && !keptAwakeByCharger(c) && (lastScreenOn == 0 || now - lastScreenOn > CALL_WAKE_MS);
        } catch (RuntimeException e) {
            screenOnAtRing = false;
        }
        ringStart = now;
        ringing = true;
        silenced = false;
    }

    /** True when the developer option "Stay awake" keeps the screen on because the phone is plugged in. */
    static boolean keptAwakeByCharger(Context c) {
        try {
            int stay = android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0);
            if (stay == 0) return false;
            Intent battery = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int plugged = battery == null ? 0 : battery.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0);
            return (stay & plugged) != 0 || (plugged != 0 && stay != 0);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Answered, declined or ended. */
    public static void onRingEnd() {
        ringing = false;
    }

    static boolean screenOnAtRing() {
        return screenOnAtRing;
    }

    static boolean silencedByOwner() {
        return silenced;
    }

    /** Milliseconds between the owner's last use (unlock, or screen off after use) and the ring start; -1 when never seen. */
    static long sinceUseMs() {
        long use = lastUnlock;
        if (lastScreenOff > 0 && lastScreenOff <= ringStart) use = Math.max(use, lastScreenOff);
        if (use <= 0 || ringStart <= 0 || use > ringStart) return -1;
        return ringStart - use;
    }
}
