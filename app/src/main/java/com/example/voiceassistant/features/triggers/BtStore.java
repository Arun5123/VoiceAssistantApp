package com.example.voiceassistant.features.triggers;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Bluetooth reminders and car-mode settings, on the phone only (SharedPreferences via {@link JsonStore}). */
final class BtStore {
    private BtStore() {}

    private static final String NAME = "triggers";
    private static final String KEY_REMINDERS = "bt_reminders";
    private static final String KEY_CAR = "car_device";
    private static final String KEY_AUTO = "auto_driving";
    private static final String KEY_STARTED = "started_driving";
    private static final String KEY_PREV_ANNOUNCE = "prev_announce";
    private static final String KEY_CONNECTED = "connected_now";
    private static final String KEY_PAIRED = "paired_names";

    /** {task, label} per reminder, for matches() (no Context there). */
    private static volatile List<String[]> cache = Collections.emptyList();

    static Collection<String[]> cached() {
        return cache;
    }

    private static JsonStore store(Context c) {
        return JsonStore.of(c, NAME);
    }

    // ------------------------------------------------------------------ reminders

    static synchronized List<BtReminder> reminders(Context c) {
        JSONArray a = store(c).array(KEY_REMINDERS);
        List<BtReminder> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            out.add(new BtReminder(o.optString("id"), o.optString("task"), o.optString("target"), o.optBoolean("connect", true),
                    o.optLong("created"), o.optLong("fired")));
        }
        refreshCache(out);
        return out;
    }

    static synchronized void save(Context c, List<BtReminder> list) {
        JSONArray a = new JSONArray();
        try {
            for (BtReminder r : list) {
                a.put(new JSONObject().put("id", r.id).put("task", r.task).put("target", r.target).put("connect", r.connect)
                        .put("created", r.created).put("fired", r.lastFired));
            }
        } catch (JSONException ignored) {
            // put() with plain values doesn't throw
        }
        store(c).put(KEY_REMINDERS, a);
        refreshCache(list);
    }

    static synchronized void add(Context c, BtReminder r) {
        List<BtReminder> all = reminders(c);
        all.add(r);
        save(c, all);
    }

    static synchronized void remove(Context c, Collection<String> ids) {
        List<BtReminder> all = reminders(c);
        List<BtReminder> keep = new ArrayList<>();
        for (BtReminder r : all) if (!ids.contains(r.id)) keep.add(r);
        save(c, keep);
    }

    static synchronized void markFired(Context c, Collection<String> ids, long when) {
        List<BtReminder> all = reminders(c);
        List<BtReminder> out = new ArrayList<>();
        for (BtReminder r : all) out.add(ids.contains(r.id) ? r.fired(when) : r);
        save(c, out);
    }

    static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static void refreshCache(List<BtReminder> list) {
        List<String[]> c = new ArrayList<>();
        for (BtReminder r : list) c.add(new String[]{r.task, r.label(false)});
        cache = Collections.unmodifiableList(c);
    }

    // ------------------------------------------------------------------ car

    /** The device the user called the car, or "". */
    static String carName(Context c) {
        return store(c).string(KEY_CAR, "");
    }

    static void setCarName(Context c, String name) {
        store(c).put(KEY_CAR, name == null ? "" : name);
    }

    static boolean autoDriving(Context c) {
        return store(c).flag(KEY_AUTO, false);
    }

    static void setAutoDriving(Context c, boolean on) {
        store(c).put(KEY_AUTO, on);
    }

    /** True while driving mode is on because the car connected (so the disconnect turns it off). */
    static boolean startedDriving(Context c) {
        return store(c).flag(KEY_STARTED, false);
    }

    static void setStartedDriving(Context c, boolean on) {
        store(c).put(KEY_STARTED, on);
    }

    static boolean prevAnnounce(Context c) {
        return store(c).flag(KEY_PREV_ANNOUNCE, true);
    }

    static void setPrevAnnounce(Context c, boolean on) {
        store(c).put(KEY_PREV_ANNOUNCE, on);
    }

    // ------------------------------------------------------------------ links seen by the receiver

    static synchronized Set<String> connected(Context c) {
        JSONArray a = store(c).array(KEY_CONNECTED);
        Set<String> out = new HashSet<>();
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        out.remove("");
        return out;
    }

    static synchronized void setConnected(Context c, String name, boolean on) {
        Set<String> now = connected(c);
        if (on) now.add(name);
        else now.remove(name);
        store(c).put(KEY_CONNECTED, new JSONArray(now));
    }

    /** Remembers the paired names (lower case) so the parser knows "Swift" or "Nord Buds" is a device. */
    static void rememberPaired(Context c, List<String> names) {
        Set<String> lower = new HashSet<>();
        for (String n : names) lower.add(n.toLowerCase(Locale.ROOT));
        store(c).put(KEY_PAIRED, new JSONArray(lower));
        TriggerCommand.knownDevices = Collections.unmodifiableSet(lower);
    }

    /** App start: fills the parser caches. */
    static void warmUp(Context c) {
        reminders(c);
        JSONArray a = store(c).array(KEY_PAIRED);
        Set<String> names = new HashSet<>();
        for (int i = 0; i < a.length(); i++) names.add(a.optString(i));
        names.remove("");
        TriggerCommand.knownDevices = Collections.unmodifiableSet(names);
    }
}
