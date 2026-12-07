package com.example.voiceassistant.features.meds;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Tablet counts ("stock") and the pharmacy ("pharmacy") in the medicine tracker's {@link JsonStore}. */
final class RefillStore implements RefillRepo {
    private static final String KEY_STOCK = "stock";
    private static final String KEY_PHARMACY = "pharmacy";

    private final Context context;

    RefillStore(Context context) {
        this.context = context.getApplicationContext();
    }

    private JsonStore store() {
        return JsonStore.of(context, "meds");
    }

    @Override
    public synchronized MedsStock load() {
        JsonStore s = store();
        MedsStock stock = new MedsStock();
        JSONArray list = s.array(KEY_STOCK);
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null || o.optString("name").isEmpty()) continue;
            MedsStock.Entry e = new MedsStock.Entry(o.optString("name"));
            e.count = o.optInt("count");
            e.since = o.optLong("since");
            e.perDose = Math.max(1, o.optInt("per", 1));
            e.warned = o.optInt("warned");
            e.lastRefill = o.optInt("last");
            JSONArray skip = o.optJSONArray("skip");
            for (int j = 0; skip != null && j < skip.length(); j++) e.skip.add(skip.optString(j));
            stock.entries.put(e.name, e);
        }
        JSONObject p = s.object(KEY_PHARMACY);
        String name = p.optString("name", "");
        stock.pharmacyName = name.isEmpty() ? null : name;
        stock.pharmacyNumber = p.optString("number", "");
        stock.pharmacyWhatsapp = p.optBoolean("whatsapp", false);
        return stock;
    }

    @Override
    public synchronized void save(MedsStock stock) {
        JSONArray list = new JSONArray();
        JSONObject p = new JSONObject();
        try {
            for (MedsStock.Entry e : stock.entries.values()) {
                JSONArray skip = new JSONArray();
                for (String k : e.skip) skip.put(k);
                list.put(new JSONObject().put("name", e.name).put("count", e.count).put("since", e.since).put("per", e.perDose)
                        .put("warned", e.warned).put("last", e.lastRefill).put("skip", skip));
            }
            p.put("name", stock.pharmacyName == null ? "" : stock.pharmacyName)
                    .put("number", stock.pharmacyNumber == null ? "" : stock.pharmacyNumber)
                    .put("whatsapp", stock.pharmacyWhatsapp);
        } catch (JSONException e) {
            return;
        }
        JsonStore s = store();
        s.put(KEY_STOCK, list);
        s.put(KEY_PHARMACY, p);
        if (!stock.entries.isEmpty()) MedsAlarms.scheduleStock(context, System.currentTimeMillis());
    }
}
