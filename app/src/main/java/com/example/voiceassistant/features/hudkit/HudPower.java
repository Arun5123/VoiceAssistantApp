package com.example.voiceassistant.features.hudkit;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one power listener for every animated HUD view (main HUD, floating bubbles, rings, wave). It holds the frame policy from
 * {@link HudKit#frameMs}: still in battery saver, below 20% on battery, with the screen off or with system animations off; 15 fps on
 * battery; 30 fps (views may go to 60) while charging. One receiver on the application context is registered while at least one
 * view listens (battery, charger, battery saver, screen on/off) and dropped with the last one; listeners hear only real changes.
 * Main thread only (views call it from attach/detach, broadcasts arrive on the main thread).
 */
public final class HudPower {
    private static final String TAG = "HudPower";

    /** Told when the frame policy changes; {@code frameMs} is {@link HudKit#STILL} or an interval in ms. */
    public interface Listener {
        void onHudPowerChanged(int frameMs);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static Context app;
    private static boolean registered;
    private static int policy = HudKit.MS_BATTERY;

    private static final BroadcastReceiver RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            update(i);
        }
    };

    private HudPower() {}

    /** Current policy. Measured on the spot when no view is listening. */
    public static int frameMs(Context c) {
        if (!registered && c != null) policy = measure(c.getApplicationContext() == null ? c : c.getApplicationContext(), null);
        return policy;
    }

    public static void add(Context c, Listener l) {
        if (c == null || l == null) return;
        if (!LISTENERS.contains(l)) LISTENERS.add(l);
        if (registered) return;
        try {
            app = c.getApplicationContext() == null ? c : c.getApplicationContext();
            IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            f.addAction(Intent.ACTION_POWER_CONNECTED);
            f.addAction(Intent.ACTION_POWER_DISCONNECTED);
            f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            Intent sticky = ContextCompat.registerReceiver(app, RECEIVER, f, ContextCompat.RECEIVER_NOT_EXPORTED);
            registered = true;
            policy = measure(app, sticky);
        } catch (RuntimeException e) {
            Log.w(TAG, "power listener not registered: " + e.getMessage());
            policy = measure(c, null);
        }
    }

    public static void remove(Listener l) {
        LISTENERS.remove(l);
        if (!LISTENERS.isEmpty() || !registered) return;
        try {
            app.unregisterReceiver(RECEIVER);
        } catch (RuntimeException ignored) {
        }
        registered = false;
    }

    /** Re-reads the policy (the animator scale has no broadcast, so views call this when they are shown again). */
    public static void recheck(Context c) {
        if (!registered) {
            frameMs(c);
            return;
        }
        update(null);
    }

    private static void update(Intent battery) {
        Context c = app;
        if (c == null) return;
        int now = measure(c, battery != null && Intent.ACTION_BATTERY_CHANGED.equals(battery.getAction()) ? battery : null);
        if (now == policy) return;
        policy = now;
        Log.d(TAG, "HUD frames: " + (now == HudKit.STILL ? "still" : (1000 / now) + " fps max"));
        for (Listener l : LISTENERS) {
            try {
                l.onHudPowerChanged(now);
            } catch (RuntimeException e) {
                Log.w(TAG, "listener failed: " + e.getMessage());
            }
        }
    }

    private static int measure(Context c, Intent battery) {
        boolean reduced;
        boolean saver = false;
        boolean screenOn = true;
        boolean charging = false;
        int pct = -1;
        try {
            reduced = Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (RuntimeException e) {
            reduced = false;
        }
        try {
            PowerManager pm = c.getSystemService(PowerManager.class);
            if (pm != null) {
                saver = pm.isPowerSaveMode();
                screenOn = pm.isInteractive();
            }
        } catch (RuntimeException e) {
            saver = false;
        }
        try {
            Intent b = battery != null ? battery : c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                pct = HudKit.batteryPct(b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), b.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
            }
        } catch (RuntimeException e) {
            pct = -1;
        }
        return HudKit.frameMs(reduced, saver, screenOn, charging, pct);
    }
}
