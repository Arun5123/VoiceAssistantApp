package com.example.voiceassistant.features.world;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * What the world screen, widget and brief need from the markets side, behind a small seam. The index prices come from the
 * trader's own Yahoo reads ({@link WorldIndexSource}); gold, silver, rupee and breakouts come from features.markets.MarketsStore
 * once that exists: its adapter ({@code MarketsBinding}, see NEEDS-world.md) registers itself with {@link #setExtra}. Until then
 * those fields stay NaN / -1 and every text leaves them out.
 */
public final class WorldMarkets {
    private WorldMarkets() {}

    public static final class Idx {
        public final String name;
        public final double last;
        public final double pct;

        public Idx(String name, double last, double pct) {
            this.name = name;
            this.last = last;
            this.pct = pct;
        }
    }

    /** One look at the markets. NaN / -1 / 0 mean "not known". */
    public static final class Data {
        public final List<Idx> indices = new ArrayList<>();
        public long indicesAsOf;
        public double usdInr = Double.NaN;
        /** Today against yesterday, in percent (positive: the dollar costs more rupees). */
        public double usdInrPct = Double.NaN;
        public long fxAsOf;
        public double goldInrPer10g = Double.NaN;
        public double goldUsdPerOz = Double.NaN;
        /** Yesterday's COMEX settle, dollars an ounce (for the overnight direction). */
        public double goldUsdPrevPerOz = Double.NaN;
        public double goldAedPerGram = Double.NaN;
        public double silverInrPerKg = Double.NaN;
        public long goldAsOf;
        /** Gold selling price in India (city jewellers' rate, rupees per 10 g), its change in rupees, the city and read time. */
        public double sell24Per10g = Double.NaN, sell22Per10g = Double.NaN, sellChange24 = Double.NaN;
        public String sellCity = "";
        public long sellAsOf;
        public int breakoutsIndia = -1;
        public int breakoutsUs = -1;
        public final List<String> topBreakoutsIndia = new ArrayList<>();
        public final List<String> topBreakoutsUs = new ArrayList<>();
        public long breakoutsAsOf;
        public boolean stale;

        public boolean isEmpty() {
            return indices.isEmpty() && Double.isNaN(usdInr) && Double.isNaN(goldInrPer10g) && breakoutsIndia < 0 && breakoutsUs < 0
                    && Double.isNaN(silverInrPerKg) && Double.isNaN(sell24Per10g);
        }

        /** Takes from {@code o} whatever this one does not know yet. */
        public void fill(Data o) {
            if (o == null) return;
            if (indices.isEmpty() && !o.indices.isEmpty()) {
                indices.addAll(o.indices);
                indicesAsOf = o.indicesAsOf;
            }
            if (Double.isNaN(usdInr) && !Double.isNaN(o.usdInr)) {
                usdInr = o.usdInr;
                usdInrPct = o.usdInrPct;
                fxAsOf = o.fxAsOf;
            }
            if (Double.isNaN(goldInrPer10g) && !Double.isNaN(o.goldInrPer10g)) goldInrPer10g = o.goldInrPer10g;
            if (Double.isNaN(goldUsdPerOz) && !Double.isNaN(o.goldUsdPerOz)) {
                goldUsdPerOz = o.goldUsdPerOz;
                goldUsdPrevPerOz = o.goldUsdPrevPerOz;
            }
            if (Double.isNaN(goldAedPerGram) && !Double.isNaN(o.goldAedPerGram)) goldAedPerGram = o.goldAedPerGram;
            if (Double.isNaN(silverInrPerKg) && !Double.isNaN(o.silverInrPerKg)) silverInrPerKg = o.silverInrPerKg;
            if (goldAsOf == 0) goldAsOf = o.goldAsOf;
            if (Double.isNaN(sell24Per10g) && !Double.isNaN(o.sell24Per10g)) {
                sell24Per10g = o.sell24Per10g;
                sell22Per10g = o.sell22Per10g;
                sellChange24 = o.sellChange24;
                sellCity = o.sellCity;
                sellAsOf = o.sellAsOf;
            }
            if (breakoutsIndia < 0 && o.breakoutsIndia >= 0) {
                breakoutsIndia = o.breakoutsIndia;
                topBreakoutsIndia.addAll(o.topBreakoutsIndia);
            }
            if (breakoutsUs < 0 && o.breakoutsUs >= 0) {
                breakoutsUs = o.breakoutsUs;
                topBreakoutsUs.addAll(o.topBreakoutsUs);
            }
            if (breakoutsAsOf == 0) breakoutsAsOf = o.breakoutsAsOf;
            stale |= o.stale;
        }
    }

    /** Something that can read markets data (background thread; may return null). */
    public interface Source {
        Data load(Context ctx);
    }

    private static volatile Source extra;
    private static volatile Source indices = new WorldIndexSource();

    /** The markets-agent binding registers here (NEEDS-world.md). */
    public static void setExtra(Source s) {
        extra = s;
    }

    static void setIndicesForTests(Source s) {
        indices = s;
    }

    /** Everything known now, from the sources' own caches or a short read. Background thread. Never null, never throws. */
    public static Data load(Context ctx) {
        Data d = new Data();
        try {
            Source e = extra;
            if (e != null) d.fill(e.load(ctx));
        } catch (RuntimeException ignored) {
            // that part stays unknown
        }
        try {
            Source i = indices;
            if (i != null) d.fill(i.load(ctx));
        } catch (RuntimeException ignored) {
            // that part stays unknown
        }
        return d;
    }

    // ------------------------------------------------------------------ cache text (so the screen and widget open at once)

    public static String encode(Data d) {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            org.json.JSONArray ix = new org.json.JSONArray();
            for (Idx i : d.indices) ix.put(new org.json.JSONObject().put("n", i.name).put("l", i.last).put("p", i.pct));
            o.put("ix", ix).put("ixAt", d.indicesAsOf);
            put(o, "usd", d.usdInr);
            put(o, "usdPct", d.usdInrPct);
            o.put("fxAt", d.fxAsOf);
            put(o, "gold", d.goldInrPer10g);
            put(o, "goldUsd", d.goldUsdPerOz);
            put(o, "goldUsdPrev", d.goldUsdPrevPerOz);
            put(o, "goldAed", d.goldAedPerGram);
            put(o, "silver", d.silverInrPerKg);
            put(o, "sell24", d.sell24Per10g);
            put(o, "sell22", d.sell22Per10g);
            put(o, "sellCh", d.sellChange24);
            o.put("sellCity", d.sellCity).put("sellAt", d.sellAsOf);
            o.put("goldAt", d.goldAsOf).put("boIn", d.breakoutsIndia).put("boUs", d.breakoutsUs).put("boAt", d.breakoutsAsOf)
                    .put("stale", d.stale);
            o.put("boInTop", new org.json.JSONArray(d.topBreakoutsIndia)).put("boUsTop", new org.json.JSONArray(d.topBreakoutsUs));
        } catch (org.json.JSONException ignored) {
            // what could not be written is left out
        }
        return o.toString();
    }

    private static void put(org.json.JSONObject o, String k, double v) throws org.json.JSONException {
        if (!Double.isNaN(v)) o.put(k, v);
    }

    public static Data decode(String text) {
        Data d = new Data();
        if (text == null || text.isEmpty()) return d;
        try {
            org.json.JSONObject o = new org.json.JSONObject(text);
            org.json.JSONArray ix = o.optJSONArray("ix");
            if (ix != null) {
                for (int i = 0; i < ix.length(); i++) {
                    org.json.JSONObject x = ix.getJSONObject(i);
                    d.indices.add(new Idx(x.optString("n"), x.optDouble("l"), x.optDouble("p")));
                }
            }
            d.indicesAsOf = o.optLong("ixAt");
            d.usdInr = o.optDouble("usd", Double.NaN);
            d.usdInrPct = o.optDouble("usdPct", Double.NaN);
            d.fxAsOf = o.optLong("fxAt");
            d.goldInrPer10g = o.optDouble("gold", Double.NaN);
            d.goldUsdPerOz = o.optDouble("goldUsd", Double.NaN);
            d.goldUsdPrevPerOz = o.optDouble("goldUsdPrev", Double.NaN);
            d.goldAedPerGram = o.optDouble("goldAed", Double.NaN);
            d.silverInrPerKg = o.optDouble("silver", Double.NaN);
            d.sell24Per10g = o.optDouble("sell24", Double.NaN);
            d.sell22Per10g = o.optDouble("sell22", Double.NaN);
            d.sellChange24 = o.optDouble("sellCh", Double.NaN);
            d.sellCity = o.optString("sellCity", "");
            d.sellAsOf = o.optLong("sellAt");
            d.goldAsOf = o.optLong("goldAt");
            d.breakoutsIndia = o.optInt("boIn", -1);
            d.breakoutsUs = o.optInt("boUs", -1);
            d.breakoutsAsOf = o.optLong("boAt");
            d.stale = o.optBoolean("stale");
            strings(o.optJSONArray("boInTop"), d.topBreakoutsIndia);
            strings(o.optJSONArray("boUsTop"), d.topBreakoutsUs);
        } catch (org.json.JSONException ignored) {
            // an unreadable cache reads as unknown
        }
        return d;
    }

    private static void strings(org.json.JSONArray a, List<String> into) {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) into.add(a.optString(i));
    }
}
