package com.example.voiceassistant.features.geo;

import com.example.voiceassistant.utils.OutboundGuard;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Free, keyless place lookup on OpenStreetMap's Nominatim (with a User-Agent, at most one request a
 * second, as its usage policy asks). Blocking: background thread only.
 */
final class Nominatim {
    private Nominatim() {}

    private static final String TAG = "GeoNominatim";
    private static final String URL_BASE = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=";
    private static final String USER_AGENT = "VoiceAssistantApp-Jarvis/1.0 (personal Android voice assistant)";
    private static long lastRequestAt;

    /**
     * @param near {lat, lon} to prefer nearby matches, or null
     * @return the best match with key "" and a short spoken label, or null (nothing found / offline)
     */
    static SavedPlace search(String query, double[] near) {
        HttpURLConnection conn = null;
        try {
            pace();
            String url = URL_BASE + URLEncoder.encode(query, "UTF-8");
            if (near != null) {
                double d = 0.5; // about 50 km box: a preference, not a limit (bounded=0)
                url += String.format(Locale.ROOT, "&viewbox=%.4f,%.4f,%.4f,%.4f&bounded=0",
                        near[1] - d, near[0] + d, near[1] + d, near[0] - d);
            }
            conn = OutboundGuard.open(url);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept-Language", "en");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            if (conn.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) sb.append(line);
            }
            JSONArray a = new JSONArray(sb.toString());
            if (a.length() == 0) return null;
            JSONObject o = a.getJSONObject(0);
            double lat = Double.parseDouble(o.getString("lat"));
            double lon = Double.parseDouble(o.getString("lon"));
            String label = GeoText.shortName(o.optString("display_name", query));
            float area = 0f;
            JSONArray box = o.optJSONArray("boundingbox"); // [south, north, west, east] as strings
            if (box != null && box.length() == 4) {
                area = SavedPlace.areaRadius(box.optDouble(0), box.optDouble(1), box.optDouble(2), box.optDouble(3));
            }
            return new SavedPlace("", label.isEmpty() ? query : label, lat, lon, 0f, area);
        } catch (Exception e) {
            Log.w(TAG, "lookup failed: " + e.getMessage());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static synchronized void pace() throws InterruptedException {
        long wait = lastRequestAt + 1100 - System.currentTimeMillis();
        if (wait > 0) Thread.sleep(wait);
        lastRequestAt = System.currentTimeMillis();
    }
}
