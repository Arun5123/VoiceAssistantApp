package com.example.voiceassistant.features.followups;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** The follow-up book on the phone (store "feature_followups", included in backups). */
final class FollowUpStore {
    private FollowUpStore() {}

    private static final String TAG = "FollowUpStore";
    static final String STORE = "followups";
    private static final String KEY_ITEMS = "items";
    private static final String KEY_ON = "tracking_on";

    static boolean isOn(Context context) {
        return JsonStore.of(context, STORE).flag(KEY_ON, true);
    }

    static void setOn(Context context, boolean on) {
        JsonStore.of(context, STORE).put(KEY_ON, on);
    }

    static synchronized FollowUpBook load(Context context) {
        JSONArray a = JsonStore.of(context, STORE).array(KEY_ITEMS);
        List<Promise> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            try {
                Promise p = fromJson(o);
                if (p.dueAt != null) out.add(p);
            } catch (RuntimeException e) {
                Log.w(TAG, "Skipping a bad follow-up", e);
            }
        }
        FollowUpBook book = new FollowUpBook(out);
        Recent.names(book.open(null));
        return book;
    }

    static synchronized void save(Context context, FollowUpBook book) {
        book.tidy(LocalDateTime.now());
        JSONArray a = new JSONArray();
        for (Promise p : book.items) {
            try {
                a.put(toJson(p));
            } catch (JSONException e) {
                Log.w(TAG, "Couldn't save a follow-up", e);
            }
        }
        JsonStore.of(context, STORE).put(KEY_ITEMS, a);
        Recent.names(book.open(null));
    }

    private static JSONObject toJson(Promise p) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", p.id).put("who", p.who).put("group", p.group).put("app", p.app)
                .put("kind", p.kind.name()).put("side", p.side.name()).put("status", p.status.name())
                .put("what", p.what).put("thing", p.thing).put("quote", p.quote)
                .put("ta", p.tamilScript).put("tg", p.tanglish).put("timed", p.timed).put("vague", p.vague)
                .put("alerts", p.alerts).put("heardText", p.heardText)
                .put("madeAt", str(p.madeAt)).put("dueAt", str(p.dueAt)).put("alertedAt", str(p.alertedAt))
                .put("nudgedAt", str(p.nudgedAt)).put("heardAt", str(p.heardAt)).put("closedAt", str(p.closedAt))
                .put("recheckAt", str(p.recheckAt));
        return o;
    }

    private static Promise fromJson(JSONObject o) {
        Promise p = new Promise();
        p.id = o.optString("id", FollowUpBook.newId());
        p.who = o.optString("who");
        p.group = o.optString("group");
        p.app = o.optString("app");
        p.kind = Promise.Kind.valueOf(o.optString("kind", "DO"));
        p.side = Promise.Side.valueOf(o.optString("side", "THEIRS"));
        p.status = Promise.Status.valueOf(o.optString("status", "OPEN"));
        p.what = o.optString("what");
        p.thing = o.optString("thing");
        p.quote = o.optString("quote");
        p.tamilScript = o.optBoolean("ta");
        p.tanglish = o.optBoolean("tg");
        p.timed = o.optBoolean("timed");
        p.vague = o.optBoolean("vague");
        p.alerts = o.optInt("alerts");
        p.heardText = o.optString("heardText");
        p.madeAt = time(o.optString("madeAt"));
        p.dueAt = time(o.optString("dueAt"));
        p.alertedAt = time(o.optString("alertedAt"));
        p.nudgedAt = time(o.optString("nudgedAt"));
        p.heardAt = time(o.optString("heardAt"));
        p.closedAt = time(o.optString("closedAt"));
        p.recheckAt = time(o.optString("recheckAt"));
        return p;
    }

    private static String str(LocalDateTime t) {
        return t == null ? "" : t.toString();
    }

    private static LocalDateTime time(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            return LocalDateTime.parse(s);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
