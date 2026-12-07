package com.example.voiceassistant.features.meds;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * The medicine book in the feature's {@link JsonStore} ("feature_meds": doses, taken marks, next id),
 * plus a cache of the names so {@code matches()} can recognise "did I take my thyronorm".
 */
final class MedsStore implements MedsRepo {
    private static final String KEY_DOSES = "doses";
    private static final String KEY_MARKS = "marks";
    private static final String KEY_NEXT = "next_id";

    private static volatile List<String> cachedNames = Collections.emptyList();

    private final Context context;

    MedsStore(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Saved medicine names (empty until the book was first loaded this process). */
    static List<String> cachedNames() {
        return cachedNames;
    }

    private JsonStore store() {
        return JsonStore.of(context, "meds");
    }

    @Override
    public synchronized MedsBook load() {
        JsonStore s = store();
        MedsBook b = new MedsBook();
        JSONArray doses = s.array(KEY_DOSES);
        for (int i = 0; i < doses.length(); i++) {
            JSONObject o = doses.optJSONObject(i);
            if (o == null || o.optString("name").isEmpty()) continue;
            b.doses.add(new Dose(o.optInt("id"), o.optString("name"), o.optInt("h"), o.optInt("m"), o.optLong("since")));
        }
        b.doses.sort((x, y) -> Integer.compare(x.clock(), y.clock()));
        JSONObject marks = s.object(KEY_MARKS);
        for (Iterator<String> it = marks.keys(); it.hasNext(); ) {
            String k = it.next();
            b.marks.put(k, "S".equals(marks.optString(k)) ? MedsBook.Mark.SKIPPED : MedsBook.Mark.TAKEN);
        }
        b.nextId = (int) Math.max(1, s.number(KEY_NEXT, 1));
        cachedNames = Collections.unmodifiableList(new ArrayList<>(b.names()));
        return b;
    }

    @Override
    public synchronized void save(MedsBook b) {
        b.prune(System.currentTimeMillis());
        JSONArray doses = new JSONArray();
        JSONObject marks = new JSONObject();
        try {
            for (Dose d : b.doses) {
                doses.put(new JSONObject().put("id", d.id).put("name", d.name).put("h", d.hour).put("m", d.minute).put("since", d.since));
            }
            for (java.util.Map.Entry<String, MedsBook.Mark> e : b.marks.entrySet()) {
                marks.put(e.getKey(), e.getValue() == MedsBook.Mark.SKIPPED ? "S" : "T");
            }
        } catch (JSONException e) {
            return;
        }
        JsonStore s = store();
        s.put(KEY_DOSES, doses);
        s.put(KEY_MARKS, marks);
        s.put(KEY_NEXT, (long) b.nextId);
        cachedNames = Collections.unmodifiableList(new ArrayList<>(b.names()));
    }

    @Override
    public void booked(Dose dose) {
        MedsAlarms.schedule(context, dose);
    }

    @Override
    public void cancelled(Dose dose) {
        MedsAlarms.cancel(context, dose);
    }

    @Override
    public void settled(Dose dose) {
        MedsAlarms.cancelFollowUp(context, dose);
    }
}
