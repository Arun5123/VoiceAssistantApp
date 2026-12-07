package com.example.voiceassistant.features.dayplan;

import android.content.Context;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Batch 12 (decision 17): the public read and delete view of the day plan's notes (price notes, mileage, fuel price) for the
 * owner data review. A NEW file: DayStore and PriceBook are not changed, only called.
 */
public final class DayPlanData {
    private DayPlanData() {}

    public static final class Entry {
        public final String key;
        public final String text;
        public final long at;

        Entry(String key, String text, long at) {
            this.key = key;
            this.text = text;
            this.at = at;
        }
    }

    private static String key(PriceBook.Entry e) {
        return "price:" + e.item + ":" + e.price + ":" + e.day + ":" + e.shop;
    }

    private static String money(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v);
    }

    /** Price notes, oldest first ({@code day} is an epoch day). */
    public static synchronized List<Entry> prices(Context c) {
        List<Entry> out = new ArrayList<>();
        for (PriceBook.Entry e : DayStore.prices(c)) {
            String text = e.item + ": " + money(e.price) + " rupees" + (e.unit.isEmpty() ? "" : " a " + e.unit)
                    + (e.shop.isEmpty() ? "" : " at " + e.shop);
            long at = LocalDate.ofEpochDay(e.day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            out.add(new Entry(key(e), text, at));
        }
        return out;
    }

    public static synchronized int forgetPrices(Context c, Collection<String> keys) {
        List<PriceBook.Entry> all = DayStore.prices(c);
        List<PriceBook.Entry> kept = new ArrayList<>();
        for (PriceBook.Entry e : all) if (!keys.contains(key(e))) kept.add(e);
        int n = all.size() - kept.size();
        if (n > 0) DayStore.savePrices(c, kept);
        return n;
    }

    /** Mileage and fuel price when saved. */
    public static synchronized List<Entry> vehicle(Context c) {
        List<Entry> out = new ArrayList<>();
        double m = DayStore.mileage(c);
        if (m > 0) out.add(new Entry("mileage", "Your vehicle mileage: " + money(m) + " km a litre", 0));
        double p = DayStore.fuelPrice(c);
        if (p > 0) out.add(new Entry("fuel_price", "Your fuel price: " + money(p) + " rupees a litre", 0));
        return out;
    }

    public static synchronized int forgetVehicle(Context c, Collection<String> keys) {
        int n = 0;
        if (keys.contains("mileage") && DayStore.mileage(c) > 0) {
            DayStore.clearMileage(c);
            n++;
        }
        if (keys.contains("fuel_price") && DayStore.fuelPrice(c) > 0) {
            DayStore.clearFuelPrice(c);
            n++;
        }
        return n;
    }
}
