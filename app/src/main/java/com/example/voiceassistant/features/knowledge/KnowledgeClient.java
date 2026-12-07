package com.example.voiceassistant.features.knowledge;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.utils.TextMatcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Keyless public endpoints: Wikipedia extracts and "on this day" feed, Open-Meteo geocoding and air quality. Blocking: call off the main thread. */
final class KnowledgeClient {
    private KnowledgeClient() {}

    static final class Article {
        final String host;
        final String title;
        final String text;

        Article(String host, String title, String text) {
            this.host = host;
            this.title = title;
            this.text = text;
        }
    }

    static final class Place {
        final String name;
        final double lat;
        final double lon;

        Place(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    static final class Air {
        final int aqi;
        final double pm25;

        Air(int aqi, double pm25) {
            this.aqi = aqi;
            this.pm25 = pm25;
        }
    }

    /**
     * The plain-text article for a subject: the exact title first (redirects followed), else the top
     * search hit. Tamil-script subjects (from Tamil Wikipedia answers) are looked up on ta.wikipedia.
     */
    static Article article(String topic) {
        if (topic == null || topic.trim().isEmpty()) return null;
        String host = TextMatcher.isMostlyTamil(topic) ? "ta.wikipedia.org" : "en.wikipedia.org";
        Article a = extract(host, topic.trim());
        if (a != null) return a;
        String hit = searchTitle(host, topic.trim());
        return hit == null ? null : extract(host, hit);
    }

    private static Article extract(String host, String title) {
        String base = "https://" + host + "/w/api.php?action=query&prop=extracts&explaintext=1&redirects=1"
                + "&format=json&formatversion=2&utf8=1&titles=" + Http.enc(title);
        Article a = parseExtract(host, Http.get(base));
        // Http caps the body; a huge article's JSON gets cut off, so fall back to its introduction.
        return a != null ? a : parseExtract(host, Http.get(base + "&exintro=1"));
    }

    private static Article parseExtract(String host, String json) {
        if (json == null) return null;
        try {
            JSONArray pages = new JSONObject(json).getJSONObject("query").optJSONArray("pages");
            if (pages == null || pages.length() == 0) return null;
            JSONObject page = pages.getJSONObject(0);
            if (page.optBoolean("missing") || page.optBoolean("invalid")) return null;
            String text = page.optString("extract", "").trim();
            if (text.length() < 40) return null;
            // A disambiguation page has nothing worth reading aloud.
            String head = text.substring(0, Math.min(300, text.length())).toLowerCase(Locale.ROOT);
            if (head.contains("may refer to") || head.contains("may also refer to")) return null;
            return new Article(host, page.optString("title"), text);
        } catch (JSONException e) {
            return null;
        }
    }

    private static String searchTitle(String host, String query) {
        String json = Http.get("https://" + host + "/w/api.php?action=query&list=search&srlimit=1&srprop="
                + "&format=json&srsearch=" + Http.enc(query));
        if (json == null) return null;
        try {
            JSONArray hits = new JSONObject(json).getJSONObject("query").optJSONArray("search");
            return hits == null || hits.length() == 0 ? null : hits.getJSONObject(0).optString("title", null);
        } catch (JSONException e) {
            return null;
        }
    }

    /** Wikipedia's curated "selected" anniversaries for a date, falling back to the full events list. */
    static List<HistoryEvents.Event> onThisDay(int month, int day) {
        String date = String.format(Locale.ROOT, "%02d/%02d", month, day);
        List<HistoryEvents.Event> events = parseEvents(
                Http.get("https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/" + date), "selected");
        if (events.isEmpty()) {
            events = parseEvents(Http.get("https://en.wikipedia.org/api/rest_v1/feed/onthisday/events/" + date), "events");
        }
        return events;
    }

    private static List<HistoryEvents.Event> parseEvents(String json, String key) {
        List<HistoryEvents.Event> out = new ArrayList<>();
        if (json == null) return out;
        try {
            JSONArray arr = new JSONObject(json).optJSONArray(key);
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject e = arr.optJSONObject(i);
                if (e == null) continue;
                String text = e.optString("text", "").trim();
                if (!text.isEmpty()) out.add(new HistoryEvents.Event(e.optInt("year", 0), text));
            }
        } catch (JSONException ignored) {
            // Return what was parsed.
        }
        return out;
    }

    static Place geocode(String name) {
        String query = name.split(",")[0].trim();
        String json = Http.get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name="
                + Http.enc(query));
        if (json == null) return null;
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            JSONObject r = results.getJSONObject(0);
            return new Place(r.optString("name", name), r.getDouble("latitude"), r.getDouble("longitude"));
        } catch (JSONException e) {
            return null;
        }
    }

    static Air airQuality(double lat, double lon) {
        String json = Http.get(String.format(Locale.ROOT,
                "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=us_aqi,pm2_5,pm10",
                lat, lon));
        if (json == null) return null;
        try {
            JSONObject current = new JSONObject(json).optJSONObject("current");
            if (current == null || current.isNull("us_aqi")) return null;
            int aqi = (int) Math.round(current.getDouble("us_aqi"));
            double pm25 = current.isNull("pm2_5") ? -1 : current.optDouble("pm2_5", -1);
            return new Air(aqi, pm25);
        } catch (JSONException e) {
            return null;
        }
    }
}
