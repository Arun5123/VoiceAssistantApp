package com.example.voiceassistant.features.profile;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.places.AreaName;
import com.example.voiceassistant.features.places.GeoMath;
import com.example.voiceassistant.features.places.LocationFinder;
import com.example.voiceassistant.features.safety.LocationCache;
import com.example.voiceassistant.features.safety.LocationFix;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Where the owner is, for "who am I": a fresh fix when Location is on (saved to the shared
 * {@link LocationCache} so an SOS can use it later), else the last fix Jarvis saw, named with
 * the phone's geocoder ("Anna Nagar, Chennai"). Answers once on the main thread within
 * {@link #DEADLINE_MS}, whatever happens.
 */
public final class WhereNow {
    private static final String TAG = "WhereNow";
    /** The longest "who am I" waits before answering with what it has. */
    static final long DEADLINE_MS = 7_000;
    /** A saved area name is reused for fixes this close to it (no network needed). */
    private static final double SAME_AREA_M = 400;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public interface Callback {
        /** Main thread, exactly once. */
        void onWhereabouts(ProfileText.Whereabouts where);
    }

    private WhereNow() {}

    /** Finds the owner's whereabouts. Call on the main thread; never blocks it. */
    public static void find(Context context, boolean tamil, Callback callback) {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        AtomicBoolean done = new AtomicBoolean();
        LocationFix[] got = new LocationFix[1];
        LocationFinder.Status status = LocationFinder.status(app);
        LocationFix cached = LocationCache.last(app);
        Runnable deadline = () -> {
            if (!done.compareAndSet(false, true)) return;
            // Too slow: a fix without a name, else what we saw before, else why there's nothing.
            LocationFix fix = got[0] != null ? got[0] : cached;
            String known = fix == null ? null : knownArea(app, fix, tamil);
            if (known != null) callback.onWhereabouts(new ProfileText.Whereabouts(ProfileText.Whereabouts.State.AREA, known, fix.timeMs));
            else if (fix != null) callback.onWhereabouts(new ProfileText.Whereabouts(ProfileText.Whereabouts.State.NO_AREA_NAME, null, fix.timeMs));
            else callback.onWhereabouts(nothing(status));
        };
        MainThread.get().postDelayed(deadline, DEADLINE_MS);
        Namer namer = (fix, reason) -> name(app, fix, reason, tamil, done, deadline, callback);
        if (status != LocationFinder.Status.OK) {
            namer.name(cached, nothing(status));
            return;
        }
        try {
            LocationFinder.find(app, location -> {
                LocationFix fix = location == null ? null : toFix(location);
                // A late fix still helps the next "who am I" or SOS, so it is saved even after the deadline.
                if (fix != null) LocationCache.save(app, fix);
                if (done.get()) return;
                if (fix == null) {
                    namer.name(cached, nothing(status));
                    return;
                }
                got[0] = fix;
                namer.name(fix, null);
            });
        } catch (RuntimeException e) {
            Log.w(TAG, "Location lookup failed: " + e.getMessage());
            namer.name(cached, nothing(status));
        }
    }

    private interface Namer {
        void name(LocationFix fix, ProfileText.Whereabouts ifNone);
    }

    /** Names {@code fix} (reusing a nearby saved name, else the geocoder off the main thread) and answers. */
    private static void name(Context app, LocationFix fix, ProfileText.Whereabouts ifNone, boolean tamil,
                             AtomicBoolean done, Runnable deadline, Callback callback) {
        if (fix == null) {
            finish(done, deadline, callback, ifNone != null ? ifNone : nothing(LocationFinder.Status.OK));
            return;
        }
        String known = knownArea(app, fix, tamil);
        if (known != null) {
            finish(done, deadline, callback, new ProfileText.Whereabouts(ProfileText.Whereabouts.State.AREA, known, fix.timeMs));
            return;
        }
        EXECUTOR.execute(() -> {
            String area = geocode(app, fix, tamil);
            if (area != null) rememberArea(app, fix, area, tamil);
            MainThread.get().post(() -> finish(done, deadline, callback, area != null
                    ? new ProfileText.Whereabouts(ProfileText.Whereabouts.State.AREA, area, fix.timeMs)
                    : new ProfileText.Whereabouts(ProfileText.Whereabouts.State.NO_AREA_NAME, null, fix.timeMs)));
        });
    }

    private static void finish(AtomicBoolean done, Runnable deadline, Callback callback, ProfileText.Whereabouts w) {
        if (!done.compareAndSet(false, true)) return;
        MainThread.get().removeCallbacks(deadline);
        callback.onWhereabouts(w);
    }

    private static ProfileText.Whereabouts nothing(LocationFinder.Status status) {
        ProfileText.Whereabouts.State s = status == LocationFinder.Status.NO_PERMISSION ? ProfileText.Whereabouts.State.NO_PERMISSION
                : status == LocationFinder.Status.DISABLED ? ProfileText.Whereabouts.State.LOCATION_OFF
                : ProfileText.Whereabouts.State.NO_FIX;
        return new ProfileText.Whereabouts(s, null, 0);
    }

    private static LocationFix toFix(Location l) {
        long time = l.getTime() > 0 ? l.getTime() : System.currentTimeMillis();
        return new LocationFix(l.getLatitude(), l.getLongitude(), l.hasAccuracy() ? l.getAccuracy() : 0f, time);
    }

    /** "Anna Nagar, Chennai" from the phone's geocoder, or null (no network, no geocoder). Background thread. */
    @SuppressWarnings("deprecation") // the synchronous API is fine off the main thread
    private static String geocode(Context app, LocationFix fix, boolean tamil) {
        if (!Geocoder.isPresent()) return null;
        try {
            List<Address> list = new Geocoder(app, tamil ? new Locale("ta", "IN") : Locale.ENGLISH)
                    .getFromLocation(fix.lat, fix.lon, 1);
            if (list == null || list.isEmpty()) return null;
            Address a = list.get(0);
            return AreaName.describe(a.getSubLocality(), a.getLocality(), a.getThoroughfare(), a.getSubAdminArea(),
                    a.getAdminArea());
        } catch (Exception e) {
            Log.w(TAG, "Geocoder failed: " + e.getMessage());
            return null;
        }
    }

    // ------------------------------------------------------------------ last named area

    private static JsonStore store(Context app) {
        return JsonStore.of(app, "profile");
    }

    /** The saved name of the last area, if {@code fix} is within {@link #SAME_AREA_M} of it. */
    private static String knownArea(Context app, LocationFix fix, boolean tamil) {
        JSONObject o = store(app).object(tamil ? "last_area_ta" : "last_area");
        String area = o.optString("area", "");
        if (area.isEmpty()) return null;
        double d = GeoMath.distanceMeters(o.optDouble("lat", 0), o.optDouble("lon", 0), fix.lat, fix.lon);
        return d <= SAME_AREA_M ? area : null;
    }

    private static void rememberArea(Context app, LocationFix fix, String area, boolean tamil) {
        try {
            store(app).put(tamil ? "last_area_ta" : "last_area",
                    new JSONObject().put("lat", fix.lat).put("lon", fix.lon).put("area", area).put("time", fix.timeMs));
        } catch (JSONException ignored) {
            // plain numbers and text
        }
    }
}
