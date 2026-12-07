package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.dayplan.DayPlanData;

import java.util.ArrayList;
import java.util.List;

/** Day plan: the vehicle mileage and fuel price used for "how much petrol for 120 km". */
public final class MileageStore implements DataStore {
    @Override public String id() { return "mileage"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "வாகன மைலேஜ்" : "vehicle mileage";
    }

    @Override
    public boolean timed() {
        return false;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (DayPlanData.Entry e : DayPlanData.vehicle(c)) out.add(new DataItem(id(), e.key, e.text, e.at));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        return DayPlanData.forgetVehicle(c, Stores.keys(id(), items));
    }

    @Override
    public int forgetAll(Context c) {
        return forget(c, list(c));
    }
}
