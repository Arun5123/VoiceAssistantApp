package com.example.voiceassistant.assist;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The app's inbox: calls the assistant handled (with the caller's replies) and Jarvis's own
 * check-in messages. Stored on the device only.
 */
public final class InboxStore {
    private static final String TAG = "InboxStore";
    private static final String PREFS = "JarvisInbox";
    private static final String KEY = "entries";
    private static final int MAX_ENTRIES = 100;

    public static final String TYPE_CALL = "call";
    public static final String TYPE_JARVIS = "jarvis";

    public static final class Entry {
        public final long id;
        public final String type;
        public final String number;
        public final String name;
        public final long time;
        public final String status;
        public final List<Reply> replies;
        public final boolean read;

        Entry(long id, String type, String number, String name, long time, String status, List<Reply> replies, boolean read) {
            this.id = id;
            this.type = type;
            this.number = number;
            this.name = name;
            this.time = time;
            this.status = status;
            this.replies = replies;
            this.read = read;
        }

        public String displayName() {
            return name != null && !name.isEmpty() ? name : number;
        }
    }

    public static final class Reply {
        public final String text;
        public final long time;
        public final String source;

        Reply(String text, long time, String source) {
            this.text = text;
            this.time = time;
            this.source = source;
        }
    }

    private InboxStore() {}

    /** A call the assistant answered by text; returns its id. */
    public static synchronized long addCall(Context context, String number, String name, String status) {
        long id = System.currentTimeMillis();
        try {
            JSONObject o = new JSONObject().put("id", id).put("type", TYPE_CALL).put("number", number)
                    .put("name", name == null ? "" : name).put("time", id).put("status", status)
                    .put("replies", new JSONArray()).put("read", false);
            add(context, o);
        } catch (JSONException e) {
            Log.e(TAG, "addCall", e);
        }
        return id;
    }

    /** A friendly message from Jarvis (e.g. the 24-hour check-in). */
    public static synchronized void addJarvisMessage(Context context, String text) {
        long now = System.currentTimeMillis();
        try {
            JSONObject o = new JSONObject().put("id", now).put("type", TYPE_JARVIS).put("number", "").put("name", "Jarvis")
                    .put("time", now).put("status", "")
                    .put("replies", new JSONArray().put(new JSONObject().put("text", text).put("time", now).put("source", "Jarvis")))
                    .put("read", false);
            add(context, o);
        } catch (JSONException e) {
            Log.e(TAG, "addJarvisMessage", e);
        }
    }

    /**
     * Attaches a reply to the most recent call from this caller in the last 24 hours.
     * Returns the call entry, or null when the sender didn't recently call.
     */
    public static synchronized Entry addReply(Context context, String number, String name, String text, String source) {
        JSONArray all = load(context);
        long cutoff = System.currentTimeMillis() - 24 * 3600_000L;
        for (int i = all.length() - 1; i >= 0; i--) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || !TYPE_CALL.equals(o.optString("type")) || o.optLong("time") < cutoff) continue;
            boolean sameNumber = sameNumber(o.optString("number"), number);
            boolean sameName = name != null && !name.isEmpty() && name.equalsIgnoreCase(o.optString("name"));
            if (!sameNumber && !sameName) continue;
            try {
                o.getJSONArray("replies").put(new JSONObject().put("text", text).put("time", System.currentTimeMillis())
                        .put("source", source));
                o.put("read", false);
            } catch (JSONException e) {
                return null;
            }
            save(context, all);
            return parse(o);
        }
        return null;
    }

    public static synchronized List<Entry> all(Context context) {
        JSONArray arr = load(context);
        List<Entry> out = new ArrayList<>();
        for (int i = arr.length() - 1; i >= 0; i--) {
            Entry e = parse(arr.optJSONObject(i));
            if (e != null) out.add(e);
        }
        return out;
    }

    public static synchronized int unreadCount(Context context) {
        int n = 0;
        for (Entry e : all(context)) if (!e.read) n++;
        return n;
    }

    public static synchronized void markAllRead(Context context) {
        JSONArray arr = load(context);
        for (int i = 0; i < arr.length(); i++) {
            try {
                arr.getJSONObject(i).put("read", true);
            } catch (JSONException ignored) {
            }
        }
        save(context, arr);
    }

    public static synchronized void delete(Context context, long id) {
        JSONArray arr = load(context);
        JSONArray kept = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && o.optLong("id") != id) kept.put(o);
        }
        save(context, kept);
    }

    /** True when this number was texted in the last 30 minutes (don't text repeat callers twice). */
    public static synchronized boolean recentlyTexted(Context context, String number) {
        long cutoff = System.currentTimeMillis() - 30 * 60_000L;
        for (Entry e : all(context)) {
            if (e.time < cutoff) break;
            if (TYPE_CALL.equals(e.type) && sameNumber(e.number, number)) return true;
        }
        return false;
    }

    /** Compares the last 10 digits, so "+91 98765 43210" matches "098765 43210". */
    static boolean sameNumber(String a, String b) {
        String x = last10(digits(a)), y = last10(digits(b));
        return x.length() >= 6 && x.equals(y);
    }

    static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    static String last10(String d) {
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    private static void add(Context context, JSONObject o) {
        JSONArray arr = load(context);
        arr.put(o);
        while (arr.length() > MAX_ENTRIES) arr.remove(0);
        save(context, arr);
    }

    private static Entry parse(JSONObject o) {
        if (o == null) return null;
        List<Reply> replies = new ArrayList<>();
        JSONArray r = o.optJSONArray("replies");
        for (int i = 0; r != null && i < r.length(); i++) {
            JSONObject x = r.optJSONObject(i);
            if (x != null) replies.add(new Reply(x.optString("text"), x.optLong("time"), x.optString("source")));
        }
        return new Entry(o.optLong("id"), o.optString("type"), o.optString("number"), o.optString("name"),
                o.optLong("time"), o.optString("status"), replies, o.optBoolean("read"));
    }

    private static JSONArray load(Context context) {
        try {
            return new JSONArray(prefs(context).getString(KEY, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static void save(Context context, JSONArray arr) {
        prefs(context).edit().putString(KEY, arr.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
