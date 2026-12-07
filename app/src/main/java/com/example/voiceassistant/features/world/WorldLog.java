package com.example.voiceassistant.features.world;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The 30-day record of headlines: merge new reads in, keep the window, pick what to show. Pure Java (org.json only). */
public final class WorldLog {
    private WorldLog() {}

    public static final long KEEP_MS = 30L * 24 * 3_600_000L;
    public static final int MAX_ITEMS = 3000;

    /**
     * Existing plus fresh, duplicates (same normalised title or same link) dropped, older than 30 days dropped, capped, then
     * analysed again. Returns a new list, newest first.
     */
    public static List<WorldItem> merge(List<WorldItem> existing, List<WorldItem> fresh, long now) {
        Map<String, WorldItem> byKey = new LinkedHashMap<>();
        Set<String> links = new HashSet<>();
        List<WorldItem> all = new ArrayList<>();
        if (existing != null) all.addAll(existing);
        if (fresh != null) all.addAll(fresh);
        for (WorldItem it : all) {
            if (it == null || it.title.isEmpty()) continue;
            if (now - it.when() > KEEP_MS) continue;
            String key = WorldAnalyzer.normalise(it.title);
            WorldItem old = byKey.get(key);
            if (old != null) {
                // the same headline read from another feed: keep the first, remember the Tamil Nadu / India reading
                if (WorldItem.TN.equals(it.feed) && WorldItem.WORLD.equals(old.feed)) old.feed = it.feed;
                continue;
            }
            if (!it.link.isEmpty() && !links.add(it.link)) continue;
            byKey.put(key, it);
        }
        List<WorldItem> out = new ArrayList<>(byKey.values());
        Collections.sort(out, (a, b) -> Long.compare(b.when(), a.when()));
        while (out.size() > MAX_ITEMS) out.remove(out.size() - 1);
        WorldAnalyzer.rescore(out, now);
        return out;
    }

    /** One story per group: the best scored (then newest) member. */
    public static List<WorldItem> topStories(List<WorldItem> all, String section, long now, long maxAgeMs, int n) {
        Map<String, WorldItem> best = new LinkedHashMap<>();
        for (WorldItem it : all) {
            if (section != null && !section.equals(it.section())) continue;
            if (now - it.when() > maxAgeMs) continue;
            WorldItem b = best.get(it.clusterId);
            if (b == null || it.importance > b.importance || (it.importance == b.importance && it.when() > b.when())) {
                best.put(it.clusterId, it);
            }
        }
        List<WorldItem> out = new ArrayList<>(best.values());
        Collections.sort(out, (a, b) -> a.importance != b.importance ? b.importance - a.importance : Long.compare(b.when(), a.when()));
        return out.size() > n ? new ArrayList<>(out.subList(0, n)) : out;
    }

    /** Breaking stories right now, one per group, strongest first. */
    public static List<WorldItem> breaking(List<WorldItem> all, long now, int n) {
        List<WorldItem> hits = new ArrayList<>();
        for (WorldItem it : all) if (WorldAnalyzer.isBreaking(it, now)) hits.add(it);
        return topStories(hits, null, now, WorldAnalyzer.BREAKING_AGE_MS + WorldAnalyzer.HOUR, n);
    }

    /** The newest time a section was read (0 when none). */
    public static long newestFetch(List<WorldItem> all, String feed) {
        long t = 0;
        for (WorldItem it : all) if (feed == null || feed.equals(it.feed)) t = Math.max(t, it.fetchedMillis);
        return t;
    }

    // ------------------------------------------------------------------ storage text

    public static String encode(List<WorldItem> items) {
        JSONArray a = new JSONArray();
        for (WorldItem it : items) {
            try {
                JSONObject o = new JSONObject();
                o.put("i", it.id).put("t", it.title).put("l", it.link).put("s", it.source).put("p", it.pubMillis)
                        .put("f", it.fetchedMillis).put("d", it.feed).put("c", it.clusterId);
                a.put(o);
            } catch (JSONException ignored) {
                // skip an item that cannot be written
            }
        }
        return a.toString();
    }

    /** Reads what {@link #encode} wrote; analysis fields are recomputed by the next merge. */
    public static List<WorldItem> decode(String text) {
        List<WorldItem> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(text);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                WorldItem it = new WorldItem(o.optString("t"), o.optString("l"), o.optString("s"), o.optLong("p"), o.optString("d", WorldItem.WORLD));
                it.fetchedMillis = o.optLong("f");
                String c = o.optString("c");
                if (!c.isEmpty()) it.clusterId = c;
                out.add(it);
            }
        } catch (JSONException ignored) {
            // a damaged record reads as empty; the next refresh fills it again
        }
        return out;
    }
}
