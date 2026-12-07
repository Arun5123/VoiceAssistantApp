package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;

/**
 * Keeps {@link LocationCache} fresh for the SOS at almost no battery cost, while the assistant
 * service runs: listens to the PASSIVE provider (fixes other apps already asked for, so Jarvis
 * turns no radio on) and, at most every 30 minutes, when Location is on and nothing newer came in,
 * asks the network provider (cell/Wi-Fi, no GPS) once. Hooked from FeatureHooks.onServiceStart/Stop.
 */
public final class LocationKeeper {
    private static final String TAG = "LocationKeeper";
    static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final long PASSIVE_MIN_MS = 60_000;
    private static final float PASSIVE_MIN_M = 25f;
    private static final long NETWORK_TIMEOUT_MS = 30_000;

    private static Context app;
    private static LocationListener passive;
    private static final Runnable REFRESH = LocationKeeper::refresh;

    private LocationKeeper() {}

    /** Whether a refresh is due: the saved fix is missing or older than {@link #REFRESH_MS}. */
    static boolean refreshDue(LocationFix saved, long now) {
        return saved == null || now - saved.timeMs >= REFRESH_MS;
    }

    /** Main thread (service onCreate). Quietly does nothing without location permission. */
    @SuppressWarnings("MissingPermission")
    public static void start(Context context) {
        stop(context);
        app = context.getApplicationContext();
        if (!Locator.hasPermission(app)) return;
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return;
        try {
            for (String p : lm.getProviders(true)) LocationCache.save(app, Locator.toFix(lm.getLastKnownLocation(p)));
        } catch (RuntimeException e) {
            Log.w(TAG, "Last known: " + e.getMessage());
        }
        LocationListener l = new LocationListener() {
            @Override public void onLocationChanged(Location loc) {
                if (app != null) LocationCache.save(app, Locator.toFix(loc));
            }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {}
        };
        try {
            lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, PASSIVE_MIN_MS, PASSIVE_MIN_M, l, Looper.getMainLooper());
            passive = l;
        } catch (RuntimeException e) {
            // Background location not allowed for a microphone-type service: the refresh still runs while in use.
            Log.w(TAG, "Passive provider: " + e.getMessage());
        }
        MainThread.get().postDelayed(REFRESH, 60_000);
    }

    /** Main thread (service onDestroy). */
    public static void stop(Context context) {
        MainThread.get().removeCallbacks(REFRESH);
        if (passive != null) {
            try {
                LocationManager lm = (LocationManager) context.getApplicationContext().getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) lm.removeUpdates(passive);
            } catch (RuntimeException ignored) {
            }
            passive = null;
        }
        app = null;
    }

    private static void refresh() {
        Context ctx = app;
        if (ctx == null) return;
        MainThread.get().postDelayed(REFRESH, REFRESH_MS);
        try {
            if (!Locator.hasPermission(ctx) || !Locator.locationOn(ctx)) return;
            if (!refreshDue(LocationCache.last(ctx), System.currentTimeMillis())) return;
            new Locator(ctx).start(NETWORK_TIMEOUT_MS, true); // saves what it gets to the cache
        } catch (RuntimeException e) {
            Log.w(TAG, "Refresh: " + e.getMessage());
        }
    }
}
