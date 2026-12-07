package com.example.voiceassistant.features.diary;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Voice diary entries (kept on the phone) and a simple mood read of each one. */
public final class Diary {
    private Diary() {}

    private static final String PREFS = "feature_diary";
    private static final String KEY = "entries";

    enum Mood { GOOD, OKAY, LOW }

    static final class Entry {
        final long at;
        final String text;
        final Mood mood;
        /** 1 (very low) .. 5 (very good), from {@link MoodWords}. */
        final int score;

        Entry(long at, String text, Mood mood) {
            this(at, text, mood, mood == Mood.GOOD ? 4 : mood == Mood.LOW ? 2 : 3);
        }

        Entry(long at, String text, Mood mood, int score) {
            this.at = at;
            this.text = text;
            this.mood = mood;
            this.score = score;
        }
    }

    /** More happy words than unhappy ones is a good day; "not good" / "நல்லா இல்லை" counts as unhappy. */
    static Mood mood(String text) {
        return MoodWords.mood(MoodWords.score(text));
    }

    static Entry add(Context context, String text, long at) {
        int score = MoodWords.score(text);
        Entry e = new Entry(at, text, MoodWords.mood(score), score);
        List<Entry> all = all(context);
        all.add(e);
        JSONArray a = new JSONArray();
        try {
            for (Entry x : all) a.put(new JSONObject().put("at", x.at).put("text", x.text).put("mood", x.mood.name()).put("score", x.score));
        } catch (JSONException ignored) {
            return e;
        }
        prefs(context).edit().putString(KEY, a.toString()).apply();
        return e;
    }

    static List<Entry> all(Context context) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(context).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String text = o.getString("text");
                // Entries from before mood scores: read again (Tamil ones were all "okay" then).
                int score = o.has("score") ? o.getInt("score") : MoodWords.score(text);
                out.add(new Entry(o.getLong("at"), text, MoodWords.mood(score), score));
            }
        } catch (JSONException | IllegalArgumentException ignored) {
            // unreadable: start over
        }
        return out;
    }

    /** The diary's texts with their dates, oldest first: "2026-11-03: had a long day...". */
    public static List<String> texts(Context context) {
        List<String> out = new ArrayList<>();
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH);
        for (Entry e : all(context)) out.add("On " + day.format(new java.util.Date(e.at)) + " you wrote: " + e.text);
        return out;
    }

    /** Entries written in [from, to), as spoken (for "on this day"; check the screen lock first: it's private). */
    public static List<String> textsBetween(Context context, long from, long to) {
        List<String> out = new ArrayList<>();
        for (Entry e : between(context, from, to)) out.add(e.text);
        return out;
    }

    static List<Entry> between(Context context, long from, long to) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all(context)) if (e.at >= from && e.at < to) out.add(e);
        return out;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
