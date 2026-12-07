package com.example.voiceassistant.features.geo;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The circles Android watches for us: one {@link LocationManager#addProximityAlert} (150 m for a
 * spot, the area's size for a town; see {@link SavedPlace#radius}) per place that has reminders, delivering enter/exit to {@link GeoReceiver}. Alerts are lost on
 * reboot and force-stop, so they are booked again from the boot and app-start hooks.
 */
final class Fences {
    private Fences() {}

    private static final String TAG = "GeoFences";
    static final String ACTION_FENCE = "com.example.voiceassistant.geo.FENCE";
    static final String EXTRA_PLACE = "geo_place";
    private static final int CODE_BASE = 0x6E000000;

    static boolean hasFine(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Starts (or restarts) watching a place. False without permission or location service. */
    static boolean register(Context context, SavedPlace p) {
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null || !hasFine(context) || Double.isNaN(p.lat) || Double.isNaN(p.lon)) return false;
        try {
            // Mutable: LocationManager adds KEY_PROXIMITY_ENTERING to the intent (explicit, so allowed on Android 14+).
            PendingIntent pi = pending(context, p.key, PendingIntent.FLAG_UPDATE_CURRENT);
            // Android 12+ keys an alert by intent AND circle: without this a moved place keeps its old circle too.
            try {
                lm.removeProximityAlert(pi);
            } catch (RuntimeException ignored) {
                // nothing was registered
            }
            lm.addProximityAlert(p.lat, p.lon, p.radius(), -1, pi);
            long now = System.currentTimeMillis();
            GeoStore.setRegisteredAt(context, p.key, now);
            // Already inside? Then Android's first "enter" is not an arrival.
            Location last = CurrentLocation.lastKnown(context);
            GeoStore.setInside(context, p.key, last == null ? null : TriggerRules.insideAt(last.getLatitude(), last.getLongitude(),
                    last.hasAccuracy() ? last.getAccuracy() : 0f, now - last.getTime(), p.lat, p.lon, p.radius()));
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "proximity alert failed: " + e.getMessage());
            return false;
        }
    }

    static void unregister(Context context, String key) {
        PendingIntent pi = pending(context, key, PendingIntent.FLAG_NO_CREATE);
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (pi == null) return;
        try {
            if (lm != null) lm.removeProximityAlert(pi);
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "remove alert failed: " + e.getMessage());
        }
        pi.cancel();
        GeoStore.setRegisteredAt(context, key, 0);
        GeoStore.setInside(context, key, null);
    }

    static boolean isRegistered(Context context, String key) {
        return pending(context, key, PendingIntent.FLAG_NO_CREATE) != null;
    }

    /**
     * Watches every place that has reminders and drops the rest.
     *
     * @param force true after a reboot or update (alerts are gone); false at app start, where an
     *              alert that still exists must not be reset (its enter event may be on its way)
     */
    static void rescheduleAll(Context context, boolean force) {
        Context app = context.getApplicationContext();
        List<PlaceReminder> reminders = GeoStore.reminders(app);
        Set<String> wanted = new HashSet<>();
        for (PlaceReminder r : reminders) wanted.add(r.placeKey);
        for (SavedPlace p : GeoStore.places(app)) {
            if (!wanted.contains(p.key)) {
                unregister(app, p.key);
            } else if (force || !isRegistered(app, p.key)) {
                register(app, p);
            }
        }
    }

    private static PendingIntent pending(Context context, String key, int flags) {
        Intent i = new Intent(context, GeoReceiver.class)
                .setAction(ACTION_FENCE)
                .setData(Uri.parse("jarvis-geo://fence/" + Uri.encode(key)))
                .putExtra(EXTRA_PLACE, key);
        return PendingIntent.getBroadcast(context, CODE_BASE | (key.hashCode() & 0xFFFF), i, flags | PendingIntent.FLAG_MUTABLE);
    }
}
