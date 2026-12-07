package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The last location Jarvis saw, kept on the phone so an SOS (or "where am I") still has a place to
 * send when Location is switched off. Contract: {@link #save} and {@link #last}. Fixes are saved by
 * {@link Locator}, the SOS follow-up watch and {@link LocationKeeper} (passive provider + a
 * half-hourly network refresh while the assistant service runs).
 */
public final class LocationCache {
    private LocationCache() {}

    private static final String PREFS = "location_cache";

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * Remembers a fix if it is newer than the saved one. Called for every reading the SOS, find my
     * phone and {@link LocationKeeper} get, so it is cheap (an async SharedPreferences write).
     */
    public static synchronized void save(Context context, LocationFix fix) {
        if (!LocationPlan.plausible(fix)) return;
        LocationFix old = last(context);
        if (old != null && old.timeMs > fix.timeMs) return;
        prefs(context).edit()
                .putLong("lat", Double.doubleToRawLongBits(fix.lat))
                .putLong("lon", Double.doubleToRawLongBits(fix.lon))
                .putFloat("acc", fix.accuracyM)
                .putLong("time", fix.timeMs)
                .apply();
    }

    /** The newest saved fix, or null if Jarvis has never seen one. */
    public static synchronized LocationFix last(Context context) {
        SharedPreferences p = prefs(context);
        if (!p.contains("time")) return null;
        return new LocationFix(Double.longBitsToDouble(p.getLong("lat", 0)), Double.longBitsToDouble(p.getLong("lon", 0)),
                p.getFloat("acc", 0f), p.getLong("time", 0));
    }
}
