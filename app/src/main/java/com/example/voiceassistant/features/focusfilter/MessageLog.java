package com.example.voiceassistant.features.focusfilter;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The last day and a half of incoming messages, emails and missed calls, already sorted, so "what
 * did I miss" can answer for any stretch (a nap, a drive, a meeting). Kept on the phone in the
 * feature's own store; texts are cut short and one-time codes are never stored.
 */
public final class MessageLog {
    private MessageLog() {}

    static final String STORE = "focusfilter";
    private static final String KEY = "log";
    static final int MAX = 300;
    static final long KEEP_MS = 36 * 3_600_000L;
    private static final int MAX_TEXT = 160;

    private static List<Entry> cache;

    /** Adds one entry (call off the main thread: it writes the store). */
    static synchronized void add(Context context, Entry e) {
        List<Entry> all = load(context);
        if (repeat(all, e)) return; // chat apps re-post the same notification when it updates
        String text = e.kind == Importance.Kind.OTP ? "" : e.text.length() > MAX_TEXT ? e.text.substring(0, MAX_TEXT) : e.text;
        all.add(new Entry(e.app, e.sender, text, e.group, e.at, e.kind, e.level));
        prune(all, System.currentTimeMillis());
        save(context, all);
    }

    /** Everything from {@code from} on, oldest first. */
    public static synchronized List<Entry> since(Context context, long from) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : load(context)) if (e.at >= from) out.add(e);
        return out;
    }

    /** The same message from the same sender within two minutes (calls always count). */
    static boolean repeat(List<Entry> all, Entry e) {
        if (e.isCall()) return false;
        String text = e.kind == Importance.Kind.OTP ? "" : e.text.length() > MAX_TEXT ? e.text.substring(0, MAX_TEXT) : e.text;
        for (int i = all.size() - 1; i >= 0 && i >= all.size() - 20; i--) {
            Entry x = all.get(i);
            if (Math.abs(x.at - e.at) <= 120_000L && x.app.equals(e.app) && x.sender.equals(e.sender) && x.text.equals(text)) return true;
        }
        return false;
    }

    static void prune(List<Entry> all, long now) {
        all.removeIf(x -> x.at < now - KEEP_MS);
        while (all.size() > MAX) all.remove(0);
    }

    private static List<Entry> load(Context context) {
        if (cache != null) return cache;
        List<Entry> out = new ArrayList<>();
        JSONArray a = JsonStore.of(context, STORE).array(KEY);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            try {
                out.add(new Entry(o.optString("a"), o.optString("s"), o.optString("t"), o.optBoolean("g"), o.optLong("at"),
                        Importance.Kind.valueOf(o.optString("k", "OTHER")), Importance.Level.valueOf(o.optString("l", "HOLD"))));
            } catch (IllegalArgumentException ignored) {
                // an entry from a newer/older version: skipped
            }
        }
        cache = out;
        return out;
    }

    private static void save(Context context, List<Entry> all) {
        JSONArray a = new JSONArray();
        for (Entry e : all) {
            try {
                a.put(new JSONObject().put("a", e.app).put("s", e.sender).put("t", e.text).put("g", e.group)
                        .put("at", e.at).put("k", e.kind.name()).put("l", e.level.name()));
            } catch (JSONException ignored) {
                // only fails for non-finite numbers
            }
        }
        JsonStore.of(context, STORE).put(KEY, a);
    }
}
