package com.example.voiceassistant.features.geo;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Saved places and place reminders in the feature's own store ("feature_geo", included in backups). */
final class GeoStore {
    private GeoStore() {}

    private static final String REMINDERS = "reminders";
    private static final String PLACES = "places";
    private static final String REGISTERED = "registered";
    private static final String INSIDE = "inside";
    private static final String SNOOZES = "snoozes";

    private static JsonStore store(Context context) {
        return JsonStore.of(context, "geo");
    }

    // ------------------------------------------------------------------ reminders

    static synchronized List<PlaceReminder> reminders(Context context) {
        JSONArray a = store(context).array(REMINDERS);
        List<PlaceReminder> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optString("id").isEmpty()) continue;
            out.add(new PlaceReminder(o.optString("id"), o.optString("task"), o.optString("place"), o.optString("label"),
                    o.optBoolean("arrive", true), o.optLong("created"), o.optLong("fired")));
        }
        cache(out);
        return out;
    }

    static synchronized void saveReminders(Context context, List<PlaceReminder> list) {
        JSONArray a = new JSONArray();
        try {
            for (PlaceReminder r : list) {
                a.put(new JSONObject().put("id", r.id).put("task", r.task).put("place", r.placeKey).put("label", r.placeLabel)
                        .put("arrive", r.arrive).put("created", r.created).put("fired", r.lastFired));
            }
        } catch (JSONException ignored) {
            // values are plain strings and numbers
        }
        store(context).put(REMINDERS, a);
        cache(list);
    }

    private static void cache(List<PlaceReminder> list) {
        List<String[]> pairs = new ArrayList<>();
        for (PlaceReminder r : list) pairs.add(new String[]{r.task, r.placeKey});
        TaskCache.setReminders(pairs);
    }

    // ------------------------------------------------------------------ places

    static synchronized SavedPlace place(Context context, String key) {
        JSONObject o = store(context).object(PLACES).optJSONObject(key);
        if (o == null) return null;
        return new SavedPlace(key, o.optString("label", PlaceNames.label(key)), o.optDouble("lat"), o.optDouble("lon"),
                (float) o.optDouble("acc", 0), (float) o.optDouble("area", 0));
    }

    static synchronized List<SavedPlace> places(Context context) {
        JSONObject all = store(context).object(PLACES);
        List<SavedPlace> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (Iterator<String> it = all.keys(); it.hasNext(); ) {
            String key = it.next();
            keys.add(key);
            SavedPlace p = place(context, key);
            if (p != null) out.add(p);
        }
        TaskCache.setPlaces(keys);
        return out;
    }

    static synchronized void savePlace(Context context, SavedPlace p) {
        JSONObject all = store(context).object(PLACES);
        try {
            all.put(p.key, new JSONObject().put("label", p.label).put("lat", p.lat).put("lon", p.lon).put("acc", p.accuracy)
                    .put("area", p.area));
        } catch (JSONException ignored) {
            return; // NaN position
        }
        store(context).put(PLACES, all);
        places(context);
    }

    // ------------------------------------------------------------------ alert registration times

    static synchronized long registeredAt(Context context, String key) {
        return store(context).object(REGISTERED).optLong(key, 0);
    }

    static synchronized void setRegisteredAt(Context context, String key, long when) {
        JSONObject o = store(context).object(REGISTERED);
        try {
            if (when <= 0) o.remove(key);
            else o.put(key, when);
        } catch (JSONException ignored) {
            return;
        }
        store(context).put(REGISTERED, o);
    }

    // ------------------------------------------------------------------ inside or outside each circle

    /** Where the phone was at the last event or registration: TRUE inside, FALSE outside, null unknown. */
    static synchronized Boolean inside(Context context, String key) {
        JSONObject o = store(context).object(INSIDE);
        return o.has(key) ? o.optBoolean(key) : null;
    }

    static synchronized void setInside(Context context, String key, Boolean inside) {
        JSONObject o = store(context).object(INSIDE);
        try {
            if (inside == null) o.remove(key);
            else o.put(key, inside.booleanValue());
        } catch (JSONException ignored) {
            return;
        }
        store(context).put(INSIDE, o);
    }

    // ------------------------------------------------------------------ snoozes (kept so a reboot doesn't lose them)

    /** Reminder id → when the snooze is due. */
    static synchronized Map<String, Long> snoozes(Context context) {
        JSONObject o = store(context).object(SNOOZES);
        Map<String, Long> out = new HashMap<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String id = it.next();
            out.put(id, o.optLong(id));
        }
        return out;
    }

    static synchronized void setSnooze(Context context, String id, long at) {
        JSONObject o = store(context).object(SNOOZES);
        try {
            if (at <= 0) o.remove(id);
            else o.put(id, at);
        } catch (JSONException ignored) {
            return;
        }
        store(context).put(SNOOZES, o);
    }
}
