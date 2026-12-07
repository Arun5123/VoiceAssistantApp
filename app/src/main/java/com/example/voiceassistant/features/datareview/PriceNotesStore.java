package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.dayplan.DayPlanData;

import java.util.ArrayList;
import java.util.List;

/** Day plan: price notes ("note the price of rice 62 rupees a kilo"). */
public final class PriceNotesStore implements DataStore {
    @Override public String id() { return "price_notes"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "விலைக் குறிப்புகள்" : "price notes";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (DayPlanData.Entry e : DayPlanData.prices(c)) out.add(new DataItem(id(), e.key, e.text, e.at));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        return DayPlanData.forgetPrices(c, Stores.keys(id(), items));
    }

    @Override
    public int forgetAll(Context c) {
        return forget(c, list(c));
    }
}
