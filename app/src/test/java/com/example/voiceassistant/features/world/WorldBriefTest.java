package com.example.voiceassistant.features.world;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class WorldBriefTest {
    private static WorldBrief.Parts parts() {
        WorldBrief.Parts p = new WorldBrief.Parts();
        p.world.add("Floods hit southern Spain");
        p.world.add("Kim Jong Un visits China.");
        p.india.add("RBI keeps repo rate unchanged");
        p.tn.add("Heavy rain lashes Chennai");
        return p;
    }

    private static WorldMarkets.Data market() {
        WorldMarkets.Data m = new WorldMarkets.Data();
        m.indices.add(new WorldMarkets.Idx("Nifty", 24100, 0.4));
        m.indices.add(new WorldMarkets.Idx("S&P 500", 6050.5, -0.2));
        m.usdInr = 84.2;
        m.usdInrPct = 0.3;
        m.goldInrPer10g = 76543;
        m.breakoutsIndia = 7;
        m.breakoutsUs = 3;
        return m;
    }

    @Test
    public void withMarketData() {
        String s = WorldBrief.compose(parts(), market(), false);
        assertTrue(s.startsWith("Today in the world: Floods hit southern Spain. Kim Jong Un visits China. "));
        assertTrue(s.contains("In India: RBI keeps repo rate unchanged. "));
        assertTrue(s.contains("In Tamil Nadu: Heavy rain lashes Chennai. "));
        assertTrue(s.contains("Markets: Nifty up 0.4 percent at 24,100. S&P 500 down 0.2 percent at 6,051. "));
        assertTrue(s.contains("The dollar is 84.20 rupees, the rupee weaker by 0.3 percent."));
        assertTrue(s.contains("about 76,543 rupees per 10 grams"));
        assertTrue(s.contains("7 in India and 3 in the US. For information, not trading advice."));
        assertFalse(s.contains(".."));
    }

    @Test
    public void withoutMarketData() {
        String s = WorldBrief.compose(parts(), new WorldMarkets.Data(), false);
        assertTrue(s.endsWith("Market numbers are not available right now."));
        assertEquals(s, WorldBrief.compose(parts(), null, false));
    }

    @Test
    public void emptySectionsSayNothingBig() {
        String s = WorldBrief.compose(new WorldBrief.Parts(), null, false);
        assertTrue(s.contains("Nothing big in the world."));
        assertTrue(s.contains("Nothing big in India."));
        assertTrue(s.contains("Nothing big in Tamil Nadu."));
    }

    @Test
    public void partialMarketDataLeavesOutUnknownParts() {
        WorldMarkets.Data m = new WorldMarkets.Data();
        m.usdInr = 83.0;
        String s = WorldBrief.marketLine(m, false);
        assertTrue(s.startsWith("The dollar is 83.00 rupees."));
        assertFalse(s.contains("Gold"));
        assertFalse(s.contains("Breakout"));
    }

    @Test
    public void tamilVariantHasTamilFramingAndNoTemplateTokens() {
        String s = WorldBrief.compose(parts(), market(), true);
        assertTrue(s.contains("இன்று உலகில்:"));
        assertTrue(s.contains("தமிழ்நாட்டில்:"));
        assertTrue(s.contains("சந்தைகள்:"));
        assertFalse(s.contains("%"));
        assertFalse(s.contains("{"));
        assertFalse(s.contains("null"));
        assertFalse(s.contains("NaN"));
    }

    @Test
    public void pickUsesLastDayAndTwoPerSection() {
        long now = 1_800_000_000_000L;
        List<WorldItem> l = new ArrayList<>();
        String[] titles = {"Floods hit southern Spain, thousands evacuated", "Nobel committee announces surprise peace prize winner",
                "Tech giant unveils foldable phone at Barcelona show", "Wildfire smoke blankets Canadian prairies for third day"};
        for (int i = 0; i < 4; i++) {
            WorldItem it = new WorldItem(titles[i], "http://w" + i, "S" + i, now - (i + 1) * 3_600_000L, WorldItem.WORLD);
            it.fetchedMillis = now;
            l.add(it);
        }
        WorldItem stale = new WorldItem("Ancient headline about rivers and lakes of the north", "http://old", "S", now - 40 * 3_600_000L, WorldItem.INDIA);
        stale.fetchedMillis = now;
        l.add(stale);
        List<WorldItem> all = WorldLog.merge(null, l, now);
        WorldBrief.Parts p = WorldBrief.pick(all, now, 2);
        assertEquals(2, p.world.size());
        assertTrue(p.india.isEmpty());
        assertTrue(Arrays.asList("x").size() == 1);
    }
}
