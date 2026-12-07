package com.example.voiceassistant.features.shortcuts;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The user's saved voice shortcuts ("good night" -> steps), kept on the phone in "feature_shortcuts".
 * A copy is cached in memory so {@link #isTrigger} works without a Context (filled by the app-start
 * hook {@link #init} and on every load/save).
 */
public final class Shortcuts {
    private Shortcuts() {}

    private static final String KEY = "shortcuts";
    private static volatile Map<String, Shortcut> cache = Collections.emptyMap();

    static final class Shortcut {
        final String trigger;
        final List<String> steps;
        /** The user agreed that this phrase takes over something Jarvis already did. */
        final boolean overrides;

        Shortcut(String trigger, List<String> steps, boolean overrides) {
            this.trigger = trigger;
            this.steps = steps;
            this.overrides = overrides;
        }
    }

    /** App start: fills the cache so saved phrases are recognised at once. */
    public static void init(Context context) {
        load(context);
    }

    /**
     * Whether these words (English, lower-case, as routed) are one of the user's shortcut phrases.
     * For SpeechProcessor: a saved phrase like "good night" must reach the shortcut before small talk.
     */
    public static boolean isTrigger(String command) {
        return command != null && cache.containsKey(ShortcutParser.normalize(command));
    }

    static Shortcut get(String trigger) {
        return cache.get(ShortcutParser.normalize(trigger));
    }

    static synchronized Map<String, Shortcut> load(Context context) {
        Map<String, Shortcut> out = new LinkedHashMap<>();
        JSONArray a = JsonStore.of(context, "shortcuts").array(KEY);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            List<String> steps = new ArrayList<>();
            JSONArray s = o.optJSONArray("steps");
            for (int j = 0; s != null && j < s.length(); j++) steps.add(s.optString(j));
            String trigger = o.optString("trigger");
            if (!trigger.isEmpty() && !steps.isEmpty()) out.put(trigger, new Shortcut(trigger, steps, o.optBoolean("overrides")));
        }
        cache = Collections.unmodifiableMap(new LinkedHashMap<>(out));
        return out;
    }

    static synchronized void put(Context context, Shortcut sc) {
        Map<String, Shortcut> all = load(context);
        all.put(sc.trigger, sc);
        save(context, all);
    }

    static synchronized boolean remove(Context context, String trigger) {
        Map<String, Shortcut> all = load(context);
        boolean had = all.remove(ShortcutParser.normalize(trigger)) != null;
        if (had) save(context, all);
        return had;
    }

    static synchronized void clear(Context context) {
        save(context, new LinkedHashMap<>());
    }

    static List<Shortcut> all(Context context) {
        return new ArrayList<>(load(context).values());
    }

    private static void save(Context context, Map<String, Shortcut> all) {
        JSONArray a = new JSONArray();
        try {
            for (Shortcut sc : all.values()) {
                a.put(new JSONObject().put("trigger", sc.trigger).put("steps", new JSONArray(sc.steps)).put("overrides", sc.overrides));
            }
        } catch (JSONException e) {
            return;
        }
        JsonStore.of(context, "shortcuts").put(KEY, a);
        cache = Collections.unmodifiableMap(new LinkedHashMap<>(all));
    }
}
