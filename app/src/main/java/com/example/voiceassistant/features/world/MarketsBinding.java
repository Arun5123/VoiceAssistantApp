package com.example.voiceassistant.features.world;

import android.content.Context;

/** Adapter: features.markets.MarketsStore.latest(ctx) -> WorldMarkets.Data. Registered once at app start. */
public final class MarketsBinding {
    private MarketsBinding() {}

    public static void register() {
        WorldMarkets.setExtra(MarketsBinding::load);
    }

    static WorldMarkets.Data load(Context ctx) {
        WorldMarkets.Data d = new WorldMarkets.Data();
        com.example.voiceassistant.features.markets.CityGold cg = com.example.voiceassistant.features.markets.MarketsStore.cityGold(ctx);
        if (cg != null) {
            d.sell24Per10g = cg.per10g24;
            d.sell22Per10g = cg.per10g22;
            d.sellChange24 = cg.change24;
            d.sellCity = cg.city;
            d.sellAsOf = cg.asOf;
        }
        com.example.voiceassistant.features.markets.MarketsSnapshot s = com.example.voiceassistant.features.markets.MarketsStore.latest(ctx);
        if (s == null) return d;
        com.example.voiceassistant.features.markets.FxRate usd = s.dollar();
        if (usd != null) {
            d.usdInr = usd.rate;
            d.usdInrPct = usd.changePct();
            d.fxAsOf = s.fxAsOf;
        }
        com.example.voiceassistant.features.markets.MetalRow gi = s.metal("GOLD", "INDIA"), gu = s.metal("GOLD", "USA"), gd = s.metal("GOLD", "DUBAI"), si = s.metal("SILVER", "INDIA");
        if (gi != null) d.goldInrPer10g = gi.price24;
        if (gu != null) {
            d.goldUsdPerOz = gu.price24;
            d.goldUsdPrevPerOz = gu.prev24;
        }
        if (gd != null) d.goldAedPerGram = gd.price24;
        if (si != null) d.silverInrPerKg = si.price24;
        d.goldAsOf = s.metalsAsOf;
        if (s.indiaAsOf > 0) {
            d.breakoutsIndia = s.breakoutsIndia.size();
            for (com.example.voiceassistant.features.markets.Breakout b : s.breakoutsIndia) if (d.topBreakoutsIndia.size() < 3) d.topBreakoutsIndia.add(com.example.voiceassistant.features.markets.MarketsText.spoken(b.name, b.ticker()));
        }
        if (s.usAsOf > 0) {
            d.breakoutsUs = s.breakoutsUs.size();
            for (com.example.voiceassistant.features.markets.Breakout b : s.breakoutsUs) if (d.topBreakoutsUs.size() < 3) d.topBreakoutsUs.add(com.example.voiceassistant.features.markets.MarketsText.spoken(b.name, b.ticker()));
        }
        d.breakoutsAsOf = Math.max(s.indiaAsOf, s.usAsOf);
        d.stale = s.fxStale || s.metalsStale || s.indiaStale || s.usStale;
        return d;
    }
}
