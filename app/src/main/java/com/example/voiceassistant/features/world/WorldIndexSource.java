package com.example.voiceassistant.features.world;

import android.content.Context;

import com.example.voiceassistant.features.trader.Tick;
import com.example.voiceassistant.features.trader.TraderData;

import java.util.Arrays;
import java.util.Map;

/** Nifty, Sensex, S&P 500 and Nasdaq from the trader's Yahoo read (its own 90-second cache and freshness rules). */
final class WorldIndexSource implements WorldMarkets.Source {
    private static final String[][] LIST = {{"^NSEI", "Nifty"}, {"^BSESN", "Sensex"}, {"^GSPC", "S&P 500"}, {"^IXIC", "Nasdaq"}};

    @Override
    public WorldMarkets.Data load(Context ctx) {
        WorldMarkets.Data d = new WorldMarkets.Data();
        try {
            Map<String, Tick> ticks = TraderData.ticks(Arrays.asList(LIST[0][0], LIST[1][0], LIST[2][0], LIST[3][0]), false);
            for (String[] row : LIST) {
                Tick t = ticks.get(row[0]);
                if (t == null || Double.isNaN(t.price)) continue;
                double pct = t.dayPct();
                d.indices.add(new WorldMarkets.Idx(row[1], t.price, Double.isNaN(pct) ? 0 : pct));
                d.indicesAsOf = t.time > 0 ? Math.max(d.indicesAsOf, t.time * 1000L) : System.currentTimeMillis();
            }
        } catch (RuntimeException ignored) {
            // indices stay unknown
        }
        return d;
    }
}
