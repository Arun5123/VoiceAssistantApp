package com.example.voiceassistant.features.markets;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.utils.JarvisClock;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the markets feature remembers on the phone (JsonStore "markets"): the last snapshot, a month of daily currency and metal
 * closes (for "since yesterday" when the source gives no previous close), the Nifty 200 list and the per-task run times.
 * Public prices only: nothing personal is kept.
 */
public final class MarketsStore {
    private MarketsStore() {}

    static final String STORE = "markets";
    private static final String KEY_SNAP = "snapshot", KEY_FXHIST = "fx_history", KEY_METALHIST = "metal_history", KEY_NIFTY = "nifty200",
            KEY_NIFTY_AT = "nifty200_at", KEY_AUTO = "auto_on", KEY_RUN = "run_",
            KEY_CITY_GOLD = "city_gold";
    static final int KEEP_DAYS = 30;

    private static JsonStore store(Context c) {
        return JsonStore.of(c, STORE);
    }

    /**
     * The latest snapshot with the stale flags worked out for now. Instant: no network, safe on the main thread.
     * Never null; {@code isEmpty()} until the first refresh. This is the contract the world-news screen, widget and brief read.
     */
    public static MarketsSnapshot latest(Context c) {
        try {
            return raw(c).staleAt(JarvisClock.millis());
        } catch (RuntimeException e) {
            return MarketsSnapshot.empty();
        }
    }

    static synchronized MarketsSnapshot raw(Context c) {
        return MarketsSnapshot.decode(store(c).string(KEY_SNAP, ""));
    }

    static synchronized void putBreakouts(Context c, String market, List<Breakout> list, long asOf, String kind, String day) {
        store(c).put(KEY_SNAP, raw(c).withBreakouts(market, list, asOf, kind, day).encode());
    }

    static synchronized void putFx(Context c, List<FxRate> rates, long asOf) {
        store(c).put(KEY_SNAP, raw(c).withFx(rates, asOf).encode());
    }

    static synchronized void putMetals(Context c, List<MetalRow> rows, long asOf) {
        store(c).put(KEY_SNAP, raw(c).withMetals(rows, asOf).encode());
    }

    /** The last gold selling price read for the city (Groww), or null. Instant, no network. */
    public static CityGold cityGold(Context c) {
        try {
            return CityGold.decode(store(c).string(KEY_CITY_GOLD, ""));
        } catch (RuntimeException e) {
            return null;
        }
    }

    static synchronized void putCityGold(Context c, CityGold g) {
        store(c).put(KEY_CITY_GOLD, g.encode());
    }

    // ------------------------------------------------------------------ daily history ("date<TAB>values" lines)

    /** Date to the day's values, oldest first. */
    static Map<String, String> history(String text) {
        Map<String, String> out = new TreeMap<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1));
        }
        return out;
    }

    static String encodeHistory(Map<String, String> h) {
        Map<String, String> sorted = new TreeMap<>(h);
        while (sorted.size() > KEEP_DAYS) sorted.remove(sorted.keySet().iterator().next());
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        return sb.toString();
    }

    /** Today's rates are kept under today's date (overwritten through the day, so the last read of a day is its close). */
    static synchronized void noteFxDay(Context c, LocalDate day, Map<String, Double> rates) {
        Map<String, String> h = history(store(c).string(KEY_FXHIST, ""));
        h.put(day.toString(), FxMath.encodeDay(rates));
        store(c).put(KEY_FXHIST, encodeHistory(h));
    }

    /** The newest stored day before {@code today}; empty when there is none. */
    static synchronized Map<String, Double> fxBefore(Context c, LocalDate today) {
        Map<String, String> h = history(store(c).string(KEY_FXHIST, ""));
        String best = null;
        for (String d : h.keySet()) if (d.compareTo(today.toString()) < 0 && (best == null || d.compareTo(best) > 0)) best = d;
        return best == null ? new LinkedHashMap<>() : FxMath.decodeDay(h.get(best));
    }

    // ------------------------------------------------------------------ Nifty 200

    static synchronized String nifty200(Context c) {
        return store(c).string(KEY_NIFTY, "");
    }

    static synchronized long nifty200At(Context c) {
        return store(c).number(KEY_NIFTY_AT, 0);
    }

    static synchronized void setNifty200(Context c, String encoded, long at) {
        store(c).put(KEY_NIFTY, encoded);
        store(c).put(KEY_NIFTY_AT, at);
    }

    // ------------------------------------------------------------------ switches and run times

    /** The background scans (default on). */
    public static boolean autoOn(Context c) {
        return store(c).flag(KEY_AUTO, true);
    }

    public static void setAuto(Context c, boolean on) {
        store(c).put(KEY_AUTO, on);
    }

    static long lastRun(Context c, MarketsSchedule.Task t) {
        return store(c).number(KEY_RUN + t.name(), 0);
    }

    static void setLastRun(Context c, MarketsSchedule.Task t, long at) {
        store(c).put(KEY_RUN + t.name(), at);
    }
}
