package com.example.voiceassistant.features.places;

import com.example.voiceassistant.utils.OutboundGuard;
import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.util.Log;

import com.example.voiceassistant.BuildConfig;
import com.example.voiceassistant.answers.Http;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Free keyless map services. Every method blocks: call from a background thread only.
 * Geocoding: Open-Meteo for plain towns, Nominatim (OpenStreetMap) for everything else.
 * Routing: the public OSRM demo server. Nearby places: Overpass, with Nominatim as fallback.
 */
final class PlacesClient {
    private static final String TAG = "PlacesClient";
    private static final String NOMINATIM = "https://nominatim.openstreetmap.org";
    private static final String[] OVERPASS = {
            "https://overpass-api.de/api/interpreter",
            "https://overpass.private.coffee/api/interpreter"};
    private static final String USER_AGENT = "VoiceAssistantApp/" + BuildConfig.VERSION_NAME
            + " (Android personal voice assistant)";
    /** Nominatim usage policy: at most one request per second. */
    private static final RateGate NOMINATIM_GATE = new RateGate(1100);
    /** Overpass is often overloaded; after a failure skip it for a while instead of making the user wait. */
    private static final long OVERPASS_BACKOFF_MS = 10 * 60_000;
    private static volatile long overpassFailedAt;
    /** Nominatim asks clients to cache repeated lookups. */
    private static final Map<String, Place> GEOCODE_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, Place>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Place> eldest) {
                    return size() > 50;
                }
            });

    static final int NEARBY_RADIUS_M = 5000;

    private final Context context;

    PlacesClient(Context context) {
        this.context = context.getApplicationContext();
    }

    // ------------------------------------------------------------------ geocoding

    /**
     * The place the user named, biased towards the user's position when known.
     *
     * @return null when nothing matched or the network failed
     */
    Place geocode(String query, double[] near) {
        String key = query.toLowerCase(Locale.ROOT).trim();
        Place cached = GEOCODE_CACHE.get(key);
        if (cached != null) return cached;
        Place found = null;
        JSONArray towns = null;
        if (GeocodeRules.looksLikeTown(query)) {
            towns = openMeteo(query);
            found = pickTown(query, towns, true);
        }
        if (found == null) found = nominatimSearch(query, near);
        if (found == null) {
            if (towns == null) towns = openMeteo(query);
            found = pickTown(query, towns, false);
        }
        if (found != null) GEOCODE_CACHE.put(key, found);
        return found;
    }

    private static JSONArray openMeteo(String query) {
        String json = Http.get("https://geocoding-api.open-meteo.com/v1/search?count=5&language=en&name=" + Http.enc(query));
        if (json == null) return null;
        try {
            return new JSONObject(json).optJSONArray("results");
        } catch (JSONException e) {
            return null;
        }
    }

    /** strict: only an exact, trusted town; otherwise the first populated place. */
    private static Place pickTown(String query, JSONArray results, boolean strict) {
        if (results == null) return null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.optJSONObject(i);
            if (r == null) continue;
            String code = r.optString("feature_code", "");
            boolean ok = strict
                    ? GeocodeRules.acceptOpenMeteo(query, r.optString("name"), code, r.optString("country_code"),
                    r.optLong("population", 0))
                    : code.startsWith("PPL");
            if (ok) return new Place(r.optString("name", query), r.optDouble("latitude"), r.optDouble("longitude"));
        }
        return null;
    }

    private Place nominatimSearch(String query, double[] near) {
        StringBuilder url = new StringBuilder(NOMINATIM).append("/search?format=jsonv2&limit=1&accept-language=en&q=")
                .append(Http.enc(query));
        // A soft bias (not bounded): "central station" means the one in the user's city.
        if (near != null) url.append("&viewbox=").append(GeoMath.viewboxParam(near[0], near[1], 120_000));
        JSONArray results = nominatimArray(url.toString());
        if (results == null || results.length() == 0) return null;
        JSONObject r = results.optJSONObject(0);
        if (r == null) return null;
        try {
            return new Place(r.optString("name", query), Double.parseDouble(r.getString("lat")),
                    Double.parseDouble(r.getString("lon")));
        } catch (JSONException | NumberFormatException e) {
            return null;
        }
    }

    private static JSONArray nominatimArray(String url) {
        if (!NOMINATIM_GATE.acquire()) return null;
        String json = Http.get(url);
        if (json == null) return null;
        try {
            return new JSONArray(json);
        } catch (JSONException e) {
            Log.w(TAG, "Bad Nominatim reply: " + e.getMessage());
            return null;
        }
    }

    // ------------------------------------------------------------------ reverse geocoding

    /** "T. Nagar, Chennai" for a position, or null. The phone's own geocoder first, then OSM. */
    @SuppressWarnings("deprecation") // the synchronous API is fine: we're on a background thread
    String areaName(double lat, double lon, boolean tamil) {
        if (Geocoder.isPresent()) {
            try {
                List<Address> list = new Geocoder(context, tamil ? new Locale("ta", "IN") : Locale.ENGLISH)
                        .getFromLocation(lat, lon, 1);
                if (list != null && !list.isEmpty()) {
                    Address a = list.get(0);
                    String name = AreaName.describe(a.getSubLocality(), a.getLocality(), a.getThoroughfare(),
                            a.getSubAdminArea(), a.getAdminArea());
                    if (name != null) return name;
                }
            } catch (IOException | IllegalArgumentException e) {
                Log.w(TAG, "Geocoder failed: " + e.getMessage());
            }
        }
        if (!NOMINATIM_GATE.acquire()) return null;
        String json = Http.get(String.format(Locale.ROOT, NOMINATIM + "/reverse?format=jsonv2&zoom=16&lat=%.6f&lon=%.6f"
                + "&accept-language=%s", lat, lon, tamil ? "ta,en" : "en"));
        if (json == null) return null;
        try {
            JSONObject a = new JSONObject(json).optJSONObject("address");
            if (a == null) return null;
            return AreaName.describe(a.optString("neighbourhood", null), a.optString("suburb", null),
                    a.optString("village", null), a.optString("town", null), a.optString("city", null),
                    a.optString("road", null), a.optString("county", null), a.optString("state_district", null));
        } catch (JSONException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ routing

    /** {metres, seconds} by road, or null when there's no route (e.g. across the sea) or no network. */
    double[] route(double fromLat, double fromLon, double toLat, double toLon) {
        String json = Http.get(String.format(Locale.ROOT,
                "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=false",
                fromLon, fromLat, toLon, toLat));
        if (json == null) return null;
        try {
            JSONObject o = new JSONObject(json);
            if (!"Ok".equals(o.optString("code"))) return null;
            JSONArray routes = o.optJSONArray("routes");
            if (routes == null || routes.length() == 0) return null;
            JSONObject r = routes.getJSONObject(0);
            return new double[]{r.getDouble("distance"), r.getDouble("duration")};
        } catch (JSONException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ nearby

    /** Up to {@code limit} places of the category within 5 km, nearest first; null on network failure. */
    List<Place> nearby(PlaceCategory category, double lat, double lon, boolean tamil, int limit) {
        List<Place> raw = null;
        if (System.currentTimeMillis() - overpassFailedAt > OVERPASS_BACKOFF_MS) {
            raw = overpass(category, lat, lon, tamil);
            if (raw == null) overpassFailedAt = System.currentTimeMillis();
        }
        if (raw == null || raw.isEmpty()) {
            List<Place> fromNominatim = nominatimNearby(category, lat, lon, tamil);
            if (fromNominatim != null) raw = fromNominatim;
        }
        if (raw == null) return null;
        return PlaceRanker.nearest(raw, lat, lon, NEARBY_RADIUS_M * 1.2, limit);
    }

    private List<Place> overpass(PlaceCategory category, double lat, double lon, boolean tamil) {
        String query = category.overpassQuery(lat, lon, NEARBY_RADIUS_M, 400);
        long start = System.currentTimeMillis();
        for (String endpoint : OVERPASS) {
            // The mirror is only worth trying when the main server refused quickly (busy), not after a timeout.
            if (System.currentTimeMillis() - start > 5000) break;
            String json = quickGet(endpoint + "?data=" + Http.enc(query));
            if (json == null) continue;
            try {
                JSONArray elements = new JSONObject(json).optJSONArray("elements");
                if (elements == null) continue;
                List<Place> out = new ArrayList<>();
                for (int i = 0; i < elements.length(); i++) {
                    JSONObject e = elements.optJSONObject(i);
                    if (e == null) continue;
                    JSONObject center = e.optJSONObject("center");
                    double pLat = center != null ? center.optDouble("lat") : e.optDouble("lat");
                    double pLon = center != null ? center.optDouble("lon") : e.optDouble("lon");
                    if (Double.isNaN(pLat) || Double.isNaN(pLon)) continue;
                    out.add(new Place(osmName(e.optJSONObject("tags"), tamil), pLat, pLon));
                }
                return out;
            } catch (JSONException e) {
                Log.w(TAG, "Bad Overpass reply: " + e.getMessage());
            }
        }
        return null;
    }

    /** The name in the reply language, else the local name, else the brand ("Indian Oil"). */
    private static String osmName(JSONObject tags, boolean tamil) {
        if (tags == null) return "";
        String[] keys = tamil ? new String[]{"name:ta", "name", "name:en", "brand", "operator"}
                : new String[]{"name:en", "name", "brand", "operator"};
        for (String k : keys) {
            String v = tags.optString(k, "").trim();
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static List<Place> nominatimNearby(PlaceCategory category, double lat, double lon, boolean tamil) {
        String url = NOMINATIM + "/search?format=jsonv2&limit=30&bounded=1&accept-language=" + (tamil ? "ta,en" : "en")
                + "&q=" + Http.enc(category.nominatimPhrase)
                + "&viewbox=" + GeoMath.viewboxParam(lat, lon, NEARBY_RADIUS_M);
        JSONArray results = nominatimArray(url);
        if (results == null) return null;
        List<Place> out = new ArrayList<>();
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.optJSONObject(i);
            if (r == null || !category.acceptsType(r.optString("type"))) continue;
            try {
                out.add(new Place(r.optString("name", ""), Double.parseDouble(r.getString("lat")),
                        Double.parseDouble(r.getString("lon"))));
            } catch (JSONException | NumberFormatException ignored) {
            }
        }
        return out;
    }

    /** One short attempt (no retry): Overpass is either quick or overloaded, and Nominatim is the backup. */
    private static String quickGet(String url) {
        HttpURLConnection conn = null;
        try {
            conn = OutboundGuard.open(url);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(9000);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[8192];
                int n;
                while ((n = reader.read(buf)) > 0 && sb.length() < 600_000) sb.append(buf, 0, n);
                return sb.toString();
            }
        } catch (IOException e) {
            Log.w(TAG, "Overpass request failed: " + e.getMessage());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
