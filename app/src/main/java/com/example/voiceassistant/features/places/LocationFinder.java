package com.example.voiceassistant.features.places;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.concurrent.atomic.AtomicBoolean;

/** Gets the phone's position: a fresh last-known fix, else a single new fix with a timeout. */
public final class LocationFinder {
    private static final String TAG = "LocationFinder";
    /** A cached fix younger than this is used straight away. */
    private static final long FRESH_MS = 2 * 60_000;
    /** After a failed fresh fix, an older cached one is still good enough for "near X". */
    private static final long STALE_OK_MS = 2 * 60 * 60_000;
    private static final long FIX_TIMEOUT_MS = 10_000;

    public enum Status { OK, NO_PERMISSION, DISABLED }

    public interface Callback {
        /** Main thread; null when no position could be found. */
        void onLocation(Location location);
    }

    private LocationFinder() {}

    public static boolean hasCoarse(Context context) {
        return granted(context, Manifest.permission.ACCESS_COARSE_LOCATION) || hasFine(context);
    }

    public static boolean hasFine(Context context) {
        return granted(context, Manifest.permission.ACCESS_FINE_LOCATION);
    }

    private static boolean granted(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    public static Status status(Context context) {
        if (!hasCoarse(context)) return Status.NO_PERMISSION;
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return Status.DISABLED;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !lm.isLocationEnabled()) return Status.DISABLED;
        return Status.OK;
    }

    /** Finds the position and calls back once on the main thread (within about 10 seconds). */
    public static void find(Context context, Callback target) {
        Context app = context.getApplicationContext();
        // Every fix also refreshes the location the SOS and "who am I" fall back on when Location is off.
        Callback callback = location -> {
            if (location != null) {
                com.example.voiceassistant.features.safety.LocationCache.save(app,
                        new com.example.voiceassistant.features.safety.LocationFix(location.getLatitude(),
                                location.getLongitude(), location.getAccuracy(), location.getTime()));
            }
            target.onLocation(location);
        };
        Handler main = new Handler(Looper.getMainLooper());
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !hasCoarse(context)) {
            main.post(() -> callback.onLocation(null));
            return;
        }
        Location cached = lastKnown(lm);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.getTime() < FRESH_MS) {
            main.post(() -> callback.onLocation(cached));
            return;
        }
        Location fallback = cached != null && now - cached.getTime() < STALE_OK_MS ? cached : null;
        String provider = provider(context, lm);
        if (provider == null) {
            main.post(() -> callback.onLocation(fallback));
            return;
        }

        AtomicBoolean done = new AtomicBoolean();
        CancellationSignal cancel = new CancellationSignal();
        LocationListener[] legacy = new LocationListener[1];
        Runnable finishWithFallback = () -> {
            if (done.compareAndSet(false, true)) {
                cancel.cancel();
                if (legacy[0] != null) lm.removeUpdates(legacy[0]);
                callback.onLocation(fallback);
            }
        };
        main.postDelayed(finishWithFallback, FIX_TIMEOUT_MS);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(provider, cancel, context.getMainExecutor(), location -> {
                    if (done.compareAndSet(false, true)) {
                        main.removeCallbacks(finishWithFallback);
                        callback.onLocation(location != null ? location : fallback);
                    }
                });
            } else {
                legacy[0] = new LocationListener() {
                    @Override
                    public void onLocationChanged(Location location) {
                        lm.removeUpdates(this);
                        if (done.compareAndSet(false, true)) {
                            main.removeCallbacks(finishWithFallback);
                            callback.onLocation(location);
                        }
                    }

                    @Override
                    public void onStatusChanged(String p, int status, Bundle extras) {
                    }

                    @Override
                    public void onProviderEnabled(String p) {
                    }

                    @Override
                    public void onProviderDisabled(String p) {
                    }
                };
                lm.requestLocationUpdates(provider, 0, 0, legacy[0], Looper.getMainLooper());
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Location request failed: " + e.getMessage());
            main.removeCallbacks(finishWithFallback);
            main.post(finishWithFallback);
        }
    }

    /** Fused (Android 12+) combines Wi-Fi, cell and GPS; otherwise network is quickest indoors. */
    private static String provider(Context context, LocationManager lm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && lm.hasProvider(LocationManager.FUSED_PROVIDER)
                && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
            return LocationManager.FUSED_PROVIDER;
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER;
        if (hasFine(context) && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER;
        return null;
    }

    private static Location lastKnown(LocationManager lm) {
        Location best = null;
        for (String provider : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        return best;
    }
}
