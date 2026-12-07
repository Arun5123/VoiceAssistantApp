package com.example.voiceassistant.features.habits;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Habits and the days each was done (kept on the phone), with streaks. */
final class Habits {
    private Habits() {}

    private static final String PREFS = "feature_habits";
    private static final String KEY = "habits";

    /** Habit name -> days done ("2026-10-31"). */
    static Map<String, TreeSet<String>> all(Context context) {
        Map<String, TreeSet<String>> out = new LinkedHashMap<>();
        try {
            JSONObject o = new JSONObject(prefs(context).getString(KEY, "{}"));
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String name = it.next();
                TreeSet<String> days = new TreeSet<>();
                JSONArray a = o.getJSONArray(name);
                for (int i = 0; i < a.length(); i++) days.add(a.getString(i));
                out.put(name, days);
            }
        } catch (JSONException ignored) {
            // unreadable: start over
        }
        return out;
    }

    static void save(Context context, Map<String, TreeSet<String>> habits) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, TreeSet<String>> e : habits.entrySet()) o.put(e.getKey(), new JSONArray(e.getValue()));
        } catch (JSONException ignored) {
            return;
        }
        prefs(context).edit().putString(KEY, o.toString()).apply();
    }

    /** The habit named in the text ("walk" finds "walking"), or null. */
    static String find(Map<String, TreeSet<String>> habits, String text) {
        String t = " " + text.toLowerCase(Locale.ROOT) + " ";
        String best = null;
        for (String name : habits.keySet()) {
            String stem = name.length() > 4 ? name.substring(0, name.length() - (name.endsWith("ing") ? 3 : 0)) : name;
            if ((t.contains(" " + name + " ") || t.contains(" " + stem)) && (best == null || name.length() > best.length())) best = name;
        }
        return best;
    }

    /** Days in a row up to today (or up to yesterday, while today isn't done yet). */
    static int streak(TreeSet<String> days, LocalDate today) {
        LocalDate d = days.contains(today.toString()) ? today : today.minusDays(1);
        int n = 0;
        while (days.contains(d.toString())) {
            n++;
            d = d.minusDays(1);
        }
        return n;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
