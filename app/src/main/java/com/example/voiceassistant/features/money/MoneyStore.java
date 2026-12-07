package com.example.voiceassistant.features.money;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Expenses, income and the monthly budget, kept only on this phone (SharedPreferences "feature_money"). */
public final class MoneyStore {
    private static final String TAG = "MoneyStore";
    private static final String PREFS = "feature_money";
    private static final String KEY_ENTRIES = "entries";
    private static final String KEY_BUDGET = "budget";
    private static final String KEY_WARNED = "budget_warned";       // 0, 80 or 100
    private static final String KEY_WARNED_MONTH = "budget_warned_month";
    // Plenty for years of daily entries while keeping the JSON small enough to parse quickly.
    private static final int MAX_ENTRIES = 3000;

    private MoneyStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized List<Entry> all(Context context) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(context).getString(KEY_ENTRIES, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                out.add(new Entry(o.optLong("id"), o.optDouble("amt", 0), o.optBoolean("inc"),
                        o.optString("cat", Categories.OTHER), o.optString("note"), o.optLong("at")));
            }
        } catch (JSONException e) {
            Log.e(TAG, "Corrupt money data", e);
        }
        return out;
    }

    private static void save(Context context, List<Entry> entries) {
        JSONArray a = new JSONArray();
        int from = Math.max(0, entries.size() - MAX_ENTRIES);
        try {
            for (int i = from; i < entries.size(); i++) {
                Entry e = entries.get(i);
                a.put(new JSONObject().put("id", e.id).put("amt", e.amount).put("inc", e.income)
                        .put("cat", e.category).put("note", e.note).put("at", e.at));
            }
        } catch (JSONException ex) {
            Log.e(TAG, "Failed to save money data", ex);
            return;
        }
        prefs(context).edit().putString(KEY_ENTRIES, a.toString()).apply();
    }

    public static synchronized Entry add(Context context, double amount, boolean income, String category,
                                         String note, long at) {
        List<Entry> entries = all(context);
        long id = System.currentTimeMillis();
        Entry last = Ledger.last(entries, null);
        if (last != null && last.id >= id) id = last.id + 1;
        Entry e = new Entry(id, amount, income, category, note, at);
        entries.add(e);
        save(context, entries);
        return e;
    }

    public static synchronized void remove(Context context, long id) {
        save(context, Ledger.without(all(context), id));
    }

    public static synchronized void clear(Context context) {
        prefs(context).edit().remove(KEY_ENTRIES).remove(KEY_WARNED).remove(KEY_WARNED_MONTH).apply();
    }

    public static double budget(Context context) {
        return Double.longBitsToDouble(prefs(context).getLong(KEY_BUDGET, Double.doubleToLongBits(0)));
    }

    public static void setBudget(Context context, double amount) {
        // A new budget deserves fresh 80% / 100% warnings.
        prefs(context).edit().putLong(KEY_BUDGET, Double.doubleToLongBits(amount))
                .remove(KEY_WARNED).remove(KEY_WARNED_MONTH).apply();
    }

    /** Highest budget warning already given in {@code month} ("2026-10"). */
    public static int warned(Context context, String month) {
        SharedPreferences p = prefs(context);
        return month.equals(p.getString(KEY_WARNED_MONTH, "")) ? p.getInt(KEY_WARNED, 0) : 0;
    }

    public static void setWarned(Context context, String month, int level) {
        prefs(context).edit().putString(KEY_WARNED_MONTH, month).putInt(KEY_WARNED, level).apply();
    }
}
