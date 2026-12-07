package com.example.voiceassistant.features.learning;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Learning mode's settings and word book, in its own {@link JsonStore}. */
final class LearningStore {
    private LearningStore() {}

    static final String STORE = "learning";
    private static final String KEY_ON = "on";
    private static final String KEY_HOUR = "hour";
    private static final String KEY_MINUTE = "minute";
    private static final String KEY_LANG = "lang";
    private static final String KEY_WORDS = "words";

    static boolean isOn(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_ON, false);
    }

    static int hour(Context c) {
        return (int) JsonStore.of(c, STORE).number(KEY_HOUR, 8);
    }

    static int minute(Context c) {
        return (int) JsonStore.of(c, STORE).number(KEY_MINUTE, 0);
    }

    /** EN, TA or BOTH (alternating days). */
    static LearningCommands.Lang lang(Context c) {
        try {
            LearningCommands.Lang l = LearningCommands.Lang.valueOf(JsonStore.of(c, STORE).string(KEY_LANG, "BOTH"));
            return l == LearningCommands.Lang.ANY ? LearningCommands.Lang.BOTH : l;
        } catch (IllegalArgumentException e) {
            return LearningCommands.Lang.BOTH;
        }
    }

    static void set(Context c, int hour, int minute, LearningCommands.Lang lang) {
        JsonStore s = JsonStore.of(c, STORE);
        s.put(KEY_HOUR, (long) hour);
        s.put(KEY_MINUTE, (long) minute);
        if (lang != null && lang != LearningCommands.Lang.ANY) s.put(KEY_LANG, lang.name());
        s.put(KEY_ON, true);
    }

    static void off(Context c) {
        JsonStore.of(c, STORE).put(KEY_ON, false);
    }

    static synchronized LearningBook book(Context c) {
        LearningBook b = new LearningBook();
        JSONArray a = JsonStore.of(c, STORE).array(KEY_WORDS);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            b.entries.add(new LearningBook.Entry(o.optString("lang"), o.optString("word"), o.optString("meaning"), o.optLong("day")));
        }
        return b;
    }

    static synchronized void save(Context c, LearningBook b) {
        JSONArray a = new JSONArray();
        try {
            for (LearningBook.Entry e : b.entries) {
                a.put(new JSONObject().put("lang", e.lang).put("word", e.word).put("meaning", e.meaning).put("day", e.day));
            }
        } catch (JSONException ignored) {
            // plain strings and numbers never fail
        }
        JsonStore.of(c, STORE).put(KEY_WORDS, a);
    }
}
