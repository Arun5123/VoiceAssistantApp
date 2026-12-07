package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * Listens to every location provider for a few minutes during an SOS, including providers that are
 * switched off right now, so fixes start arriving as soon as Location is turned on (by Jarvis from
 * quick settings or by the owner). Each reading is saved to {@link LocationCache} and handed to the
 * listener on the main thread. Stops by itself at the deadline.
 */
final class LocationWatch {
    interface Listener {
        void onFix(LocationFix fix);
    }

    private static final String TAG = "SafetyWatch";
    private static final long MIN_INTERVAL_MS = 2_000;

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<LocationFix> fixes = new ArrayList<>();
    private LocationManager lm;
    private boolean running;

    private final LocationListener callback = new LocationListener() {
        @Override public void onLocationChanged(Location loc) {
            LocationFix f = Locator.toFix(loc);
            if (f == null || !running) return;
            fixes.add(f);
            LocationCache.save(ctx, f);
            listener.onFix(f);
        }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
    };

    LocationWatch(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    /** Main thread. Listens for at most {@code maxMs}; returns false without permission. */
    @SuppressWarnings("MissingPermission")
    boolean start(long maxMs) {
        if (running) return true;
        lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !Locator.hasPermission(ctx)) return false;
        int registered = 0;
        List<String> all;
        try {
            all = lm.getAllProviders();
        } catch (RuntimeException e) {
            return false;
        }
        running = true;
        for (String p : all) {
            if (LocationManager.PASSIVE_PROVIDER.equals(p)) continue;
            try {
                // Registering on a disabled provider is allowed: updates begin once it is enabled.
                lm.requestLocationUpdates(p, MIN_INTERVAL_MS, 0f, callback, Looper.getMainLooper());
                registered++;
            } catch (RuntimeException e) {
                Log.w(TAG, "Provider " + p + ": " + e.getMessage());
            }
        }
        if (registered == 0) {
            running = false;
            return false;
        }
        main.postDelayed(this::stop, maxMs);
        return true;
    }

    /** Readings so far (live list, main thread). */
    List<LocationFix> fixes() {
        return fixes;
    }

    boolean running() {
        return running;
    }

    /** Main thread; safe to call twice. */
    void stop() {
        if (!running) return;
        running = false;
        main.removeCallbacksAndMessages(null);
        try {
            if (lm != null) lm.removeUpdates(callback);
        } catch (RuntimeException ignored) {
        }
    }
}
