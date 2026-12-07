package com.example.voiceassistant.features.tamil;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.utils.ConfigManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.ZoneId;

/**
 * Where to compute sunrise for: a place the user named, else the phone's last known location, else
 * the home city from Settings (geocoded once with Open-Meteo and cached), else Chennai.
 * Blocking: call off the main thread.
 */
final class TamilPlace {
    private static final String TAG = "TamilPlace";
    private static final String PREFS = "feature_tamil";
    private static final String HOME_KEY = "home_geo";

    final String name;      // null for "here"
    final double lat;
    final double lon;
    final ZoneId zone;

    private TamilPlace(String name, double lat, double lon, ZoneId zone) {
        this.name = name;
        this.lat = lat;
        this.lon = lon;
        this.zone = zone;
    }

    static final TamilPlace CHENNAI = new TamilPlace(null, 13.0827, 80.2707, ZoneId.of("Asia/Kolkata"));

    /** The place for these calculations; {@code named} is the user's place or null. Null when a named place isn't found. */
    static TamilPlace resolve(Context ctx, String named) {
        if (named != null && !named.isEmpty()) return geocode(named);
        Location l = lastKnown(ctx);
        if (l != null) return new TamilPlace(null, l.getLatitude(), l.getLongitude(), ZoneId.systemDefault());
        String home = ConfigManager.getHomeCity(ctx).trim();
        if (!home.isEmpty()) {
            TamilPlace cached = cachedHome(ctx, home);
            if (cached != null) return cached;
            TamilPlace p = geocode(home);
            if (p != null) {
                prefs(ctx).edit().putString(HOME_KEY, home + "|" + p.lat + "|" + p.lon + "|" + p.zone.getId()).apply();
                return new TamilPlace(null, p.lat, p.lon, p.zone);
            }
        }
        return CHENNAI;
    }

    private static TamilPlace cachedHome(Context ctx, String home) {
        String v = prefs(ctx).getString(HOME_KEY, "");
        String[] f = v.split("\\|");
        if (f.length != 4 || !f[0].equalsIgnoreCase(home)) return null;
        try {
            return new TamilPlace(null, Double.parseDouble(f[1]), Double.parseDouble(f[2]), ZoneId.of(f[3]));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Open-Meteo geocoding (free, keyless): https://geocoding-api.open-meteo.com/v1/search?name=... */
    static TamilPlace geocode(String city) {
        String body = Http.get("https://geocoding-api.open-meteo.com/v1/search?count=5&language=en&format=json&name="
                + Http.enc(city));
        if (body == null) return null;
        try {
            JSONArray results = new JSONObject(body).optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            // Prefer a place in India when the name is ambiguous (e.g. "Salem").
            JSONObject best = results.getJSONObject(0);
            for (int i = 0; i < results.length(); i++) {
                JSONObject r = results.getJSONObject(i);
                if ("IN".equals(r.optString("country_code"))) {
                    best = r;
                    break;
                }
            }
            ZoneId zone;
            try {
                zone = ZoneId.of(best.optString("timezone", "Asia/Kolkata"));
            } catch (RuntimeException e) {
                zone = ZoneId.systemDefault();
            }
            String name = best.optString("name", city);
            return new TamilPlace(name, best.getDouble("latitude"), best.getDouble("longitude"), zone);
        } catch (Exception e) {
            Log.w(TAG, "Geocoding failed: " + e.getMessage());
            return null;
        }
    }

    private static Location lastKnown(Context ctx) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        Location best = null;
        for (String provider : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
                // Permission revoked between the check and the call.
            }
        }
        return best;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
