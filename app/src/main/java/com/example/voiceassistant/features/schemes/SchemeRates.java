package com.example.voiceassistant.features.schemes;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What the user told Jarvis about interest rates (JsonStore "schemes", part of the app's backup):
 * corrections to the bundled table ("update the PPF rate to 7.2 percent") and the rate of their own FD.
 */
public final class SchemeRates {
    private SchemeRates() {}

    private static final String STORE = "schemes";
    private static final String KEY_CORRECTIONS = "corrections";
    private static final String KEY_MY_FD = "my_fd_rate";

    /** The bundled table with the user's corrections applied, highest rate first. */
    public static List<Schemes.Scheme> table(Context c) {
        Map<String, String> fixes = new HashMap<>();
        JSONObject o = JsonStore.of(c, STORE).object(KEY_CORRECTIONS);
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String id = it.next();
            fixes.put(id, o.optString(id));
        }
        return Schemes.all(fixes);
    }

    static void correct(Context c, String id, double rate, LocalDate today) {
        JsonStore store = JsonStore.of(c, STORE);
        JSONObject o = store.object(KEY_CORRECTIONS);
        try {
            o.put(id, rate + "|" + today);
        } catch (JSONException ignored) {
            return;
        }
        store.put(KEY_CORRECTIONS, o);
    }

    /** The user's own FD rate in percent, or NaN when they never said. */
    public static double myFdRate(Context c) {
        try {
            return Double.parseDouble(JsonStore.of(c, STORE).string(KEY_MY_FD, ""));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    static void setMyFdRate(Context c, double rate) {
        JsonStore.of(c, STORE).put(KEY_MY_FD, Double.toString(rate));
    }
}
