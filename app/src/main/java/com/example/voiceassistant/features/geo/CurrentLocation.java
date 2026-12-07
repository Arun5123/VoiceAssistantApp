package com.example.voiceassistant.features.geo;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** "Save this place": a recent last-known fix, else one fresh fix (10 s), else an older one. */
final class CurrentLocation {
    private CurrentLocation() {}

    private static final long FRESH_MS = 3 * 60_000;
    /** "Here" must mean here: an older fix may be from somewhere else (an hour-old fix could save the office as home). */
    private static final long STALE_OK_MS = 10 * 60_000;
    private static final long TIMEOUT_MS = 10_000;

    /** Calls back once on the main thread with {lat, lon, accuracy}, or null. */
    static void find(Context context, Consumer<double[]> callback) {
        Handler main = new Handler(Looper.getMainLooper());
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null || !Fences.hasFine(context)) {
            main.post(() -> callback.accept(null));
            return;
        }
        Location cached = lastKnown(lm);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.getTime() < FRESH_MS && cached.getAccuracy() <= 100) {
            main.post(() -> callback.accept(of(cached)));
            return;
        }
        Location fallback = cached != null && now - cached.getTime() < STALE_OK_MS ? cached : null;
        String provider = provider(lm);
        if (provider == null) {
            main.post(() -> callback.accept(of(fallback)));
            return;
        }
        AtomicBoolean done = new AtomicBoolean();
        CancellationSignal cancel = new CancellationSignal();
        LocationListener[] legacy = new LocationListener[1];
        Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) {
                cancel.cancel();
                if (legacy[0] != null) lm.removeUpdates(legacy[0]);
                callback.accept(of(fallback));
            }
        };
        main.postDelayed(timeout, TIMEOUT_MS);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(provider, cancel, context.getMainExecutor(), loc -> {
                    if (done.compareAndSet(false, true)) {
                        main.removeCallbacks(timeout);
                        callback.accept(of(loc != null ? loc : fallback));
                    }
                });
            } else {
                legacy[0] = new LocationListener() {
                    @Override
                    public void onLocationChanged(Location loc) {
                        lm.removeUpdates(this);
                        if (done.compareAndSet(false, true)) {
                            main.removeCallbacks(timeout);
                            callback.accept(of(loc));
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
            main.removeCallbacks(timeout);
            main.post(timeout);
        }
    }

    /** The newest cached fix, or null (no waiting). */
    static Location lastKnown(Context context) {
        LocationManager lm = context.getSystemService(LocationManager.class);
        return lm == null || !Fences.hasFine(context) ? null : lastKnown(lm);
    }

    private static Location lastKnown(LocationManager lm) {
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        return best;
    }

    /** Fused (Android 12+) when available, else GPS, else network. */
    private static String provider(LocationManager lm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.hasProvider(LocationManager.FUSED_PROVIDER)
                && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
            return LocationManager.FUSED_PROVIDER;
        }
        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER;
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER;
        return null;
    }

    private static double[] of(Location l) {
        return l == null ? null : new double[]{l.getLatitude(), l.getLongitude(), l.hasAccuracy() ? l.getAccuracy() : 0};
    }
}
