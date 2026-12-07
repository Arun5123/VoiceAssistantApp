package com.example.voiceassistant.features.dayplan;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import java.util.List;

/** What the day-plan package remembers (JsonStore "dayplan", so it is in the backup): price notes, mileage, fuel price. */
final class DayStore {
    private DayStore() {}

    private static final String STORE = "dayplan";

    static List<PriceBook.Entry> prices(Context c) {
        return PriceBook.decode(JsonStore.of(c, STORE).string("prices", ""));
    }

    static void savePrices(Context c, List<PriceBook.Entry> es) {
        JsonStore.of(c, STORE).put("prices", PriceBook.encode(es));
    }

    static double mileage(Context c) {
        return parse(JsonStore.of(c, STORE).string("mileage", ""));
    }

    static void setMileage(Context c, double v) {
        JsonStore.of(c, STORE).put("mileage", Double.toString(v));
    }

    static double fuelPrice(Context c) {
        return parse(JsonStore.of(c, STORE).string("fuel_price", ""));
    }

    static void setFuelPrice(Context c, double v) {
        JsonStore.of(c, STORE).put("fuel_price", Double.toString(v));
    }

    static void clearMileage(Context c) {
        JsonStore.of(c, STORE).put("mileage", "");
    }

    static void clearFuelPrice(Context c) {
        JsonStore.of(c, STORE).put("fuel_price", "");
    }

    private static double parse(String s) {
        try {
            return s == null || s.isEmpty() ? 0 : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
