package com.example.voiceassistant.features.safety;

import android.Manifest;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.location.LocationManagerCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Asks every enabled location provider for a fresh fix at once and keeps Android's last-known
 * fixes as a fallback; when both are missing (Location switched off) {@link #choice} falls back to
 * {@link LocationCache}. Every reading is saved to the cache. All callbacks run on the main
 * thread. Without location permission only the cache is used.
 */
final class Locator {
    interface Callback {
        void onChoice(LocationPlan.Choice choice);
    }

    private static final String TAG = "SafetyLocator";

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<LocationFix> fresh = new ArrayList<>();
    private final List<LocationFix> lastKnown = new ArrayList<>();
    private final List<Runnable> waiters = new ArrayList<>();
    private final CancellationSignal cancel = new CancellationSignal();
    private final List<LocationListener> legacyListeners = new ArrayList<>();
    private LocationManager lm;
    private int outstanding;
    private boolean done;

    Locator(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    static boolean hasPermission(Context ctx) {
        return SafetyDevice.granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
                || SafetyDevice.granted(ctx, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    /** The phone's main Location switch. */
    static boolean locationOn(Context ctx) {
        LocationManager m = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        try {
            return m != null && LocationManagerCompat.isLocationEnabled(m);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Main thread. Gives up waiting for fresh fixes after {@code timeoutMs}. */
    void start(long timeoutMs) {
        start(timeoutMs, false);
    }

    /**
     * Main thread. {@code lowPower} asks only the network provider (cell/Wi-Fi, no GPS), for the
     * background cache refresh.
     */
    @SuppressWarnings({"MissingPermission", "deprecation"})
    void start(long timeoutMs, boolean lowPower) {
        lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !hasPermission(ctx)) {
            finish();
            return;
        }
        List<String> providers = new ArrayList<>();
        try {
            for (String p : lm.getProviders(true)) {
                addLastKnown(lm.getLastKnownLocation(p));
                if (LocationManager.PASSIVE_PROVIDER.equals(p)) continue;
                if (lowPower && !LocationManager.NETWORK_PROVIDER.equals(p)) continue;
                providers.add(p);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Location denied: " + e.getMessage());
        }
        for (String p : providers) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    outstanding++;
                    lm.getCurrentLocation(p, cancel, ctx.getMainExecutor(), loc -> {
                        addFresh(loc);
                        providerDone();
                    });
                } else {
                    LocationListener l = new LocationListener() {
                        @Override public void onLocationChanged(Location loc) {
                            addFresh(loc);
                            providerDone();
                        }
                        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
                        @Override public void onProviderEnabled(String provider) {}
                        @Override public void onProviderDisabled(String provider) {}
                    };
                    legacyListeners.add(l);
                    outstanding++;
                    lm.requestSingleUpdate(p, l, Looper.getMainLooper());
                }
            } catch (RuntimeException e) {
                outstanding = Math.max(0, outstanding - 1);
                Log.w(TAG, "Provider " + p + " failed: " + e.getMessage());
            }
        }
        if (outstanding == 0) finish();
        else main.postDelayed(this::finish, timeoutMs);
    }

    static LocationFix toFix(Location loc) {
        if (loc == null) return null;
        LocationFix f = new LocationFix(loc.getLatitude(), loc.getLongitude(),
                loc.hasAccuracy() ? loc.getAccuracy() : 0f, loc.getTime());
        return LocationPlan.plausible(f) ? f : null;
    }

    private void addFresh(Location loc) {
        LocationFix f = toFix(loc);
        if (f == null || done) return;
        fresh.add(f);
        LocationCache.save(ctx, f);
    }

    private void addLastKnown(Location loc) {
        LocationFix f = toFix(loc);
        if (f == null) return;
        lastKnown.add(f);
        LocationCache.save(ctx, f);
    }

    private void providerDone() {
        outstanding--;
        if (outstanding <= 0) finish();
    }

    /** Stops asking the providers (e.g. the SOS was cancelled); pending waiters get what is known. */
    void cancel() {
        finish();
    }

    private void finish() {
        if (done) return;
        done = true;
        main.removeCallbacksAndMessages(null);
        cancel.cancel();
        if (lm != null) for (LocationListener l : legacyListeners) {
            try {
                lm.removeUpdates(l);
            } catch (Exception ignored) {
            }
        }
        List<Runnable> w = new ArrayList<>(waiters);
        waiters.clear();
        for (Runnable r : w) r.run();
    }

    /** The fallback chain over what this locator got plus {@code extraFresh} and the saved cache. */
    LocationPlan.Choice choice(List<LocationFix> extraFresh) {
        List<LocationFix> f = new ArrayList<>(fresh);
        if (extraFresh != null) f.addAll(extraFresh);
        return LocationPlan.choose(f, lastKnown, LocationCache.last(ctx), System.currentTimeMillis());
    }

    /** Calls back once: when all providers answered, or after {@code maxWaitMs} with the best so far. */
    void whenDone(long maxWaitMs, Callback cb) {
        whenDone(maxWaitMs, null, cb);
    }

    /** As above, also weighing fixes another listener collected meanwhile ({@code extraFresh}, read at delivery). */
    void whenDone(long maxWaitMs, List<LocationFix> extraFresh, Callback cb) {
        boolean[] called = {false};
        Runnable deliver = () -> {
            if (called[0]) return;
            called[0] = true;
            cb.onChoice(choice(extraFresh));
        };
        if (done) {
            deliver.run();
            return;
        }
        waiters.add(deliver);
        // Separate handler token: finish() clears only its own callbacks via removeCallbacksAndMessages.
        new Handler(Looper.getMainLooper()).postDelayed(deliver, maxWaitMs);
    }
}
