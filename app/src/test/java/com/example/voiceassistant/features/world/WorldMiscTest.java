package com.example.voiceassistant.features.world;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class WorldMiscTest {
    private static final long NOW = 1_800_000_000_000L;

    @Test
    public void indianGrouping() {
        assertEquals("999", WorldFmt.indian(999));
        assertEquals("1,000", WorldFmt.indian(1000));
        assertEquals("76,543", WorldFmt.indian(76543));
        assertEquals("1,23,456", WorldFmt.indian(123456));
        assertEquals("12,34,567", WorldFmt.indian(1234567));
        assertEquals("-1,500", WorldFmt.indian(-1500));
    }

    @Test
    public void arrows() {
        assertEquals("▲", WorldFmt.arrow(0.3));
        assertEquals("▼", WorldFmt.arrow(-0.3));
        assertEquals("-", WorldFmt.arrow(0));
        assertEquals("-", WorldFmt.arrow(Double.NaN));
    }

    @Test
    public void quietHours() {
        assertTrue(WorldNotifier.quiet(23));
        assertTrue(WorldNotifier.quiet(3));
        assertTrue(WorldNotifier.quiet(6));
        assertFalse(WorldNotifier.quiet(7));
        assertFalse(WorldNotifier.quiet(21));
    }

    @Test
    public void marketsCacheRoundTrip() {
        WorldMarkets.Data d = new WorldMarkets.Data();
        d.indices.add(new WorldMarkets.Idx("Nifty", 24100.5, 0.4));
        d.usdInr = 84.2;
        d.usdInrPct = -0.1;
        d.goldInrPer10g = 76543;
        d.goldUsdPerOz = 2650;
        d.goldUsdPrevPerOz = 2600;
        d.sell24Per10g = 126700;
        d.sellCity = "Coimbatore";
        d.breakoutsIndia = 5;
        d.topBreakoutsIndia.add("TCS");
        d.stale = true;
        WorldMarkets.Data back = WorldMarkets.decode(WorldMarkets.encode(d));
        assertEquals(1, back.indices.size());
        assertEquals(84.2, back.usdInr, 0.0001);
        assertTrue(Double.isNaN(back.silverInrPerKg));
        assertEquals(2600, back.goldUsdPrevPerOz, 0.0001);
        assertEquals(126700, back.sell24Per10g, 0.0001);
        assertEquals("Coimbatore", back.sellCity);
        assertEquals(5, back.breakoutsIndia);
        assertEquals(-1, back.breakoutsUs);
        assertEquals("TCS", back.topBreakoutsIndia.get(0));
        assertTrue(back.stale);
        assertTrue(WorldMarkets.decode("garbage").isEmpty());
    }

    @Test
    public void fillTakesOnlyWhatIsMissing() {
        WorldMarkets.Data a = new WorldMarkets.Data();
        a.usdInr = 84;
        WorldMarkets.Data b = new WorldMarkets.Data();
        b.usdInr = 99;
        b.goldInrPer10g = 70000;
        a.fill(b);
        assertEquals(84, a.usdInr, 0);
        assertEquals(70000, a.goldInrPer10g, 0);
    }

    @Test
    public void widgetModelWithAndWithoutMarkets() {
        List<WorldItem> l = new ArrayList<>();
        l.add(new WorldItem("Floods hit southern Spain, thousands evacuated", "u1", "BBC", NOW - 3_600_000L, WorldItem.WORLD));
        l.add(new WorldItem("RBI keeps repo rate unchanged for fifth time", "u2", "Mint", NOW - 3_600_000L, WorldItem.INDIA));
        l.add(new WorldItem("Heavy rain lashes Chennai, schools shut for day", "u3", "Hindu", NOW - 3_600_000L, WorldItem.TN));
        l.add(new WorldItem("Another world story about trade talks resuming soon", "u4", "AP", NOW - 3_600_000L, WorldItem.WORLD));
        for (WorldItem it : l) it.fetchedMillis = NOW;
        List<WorldItem> all = WorldLog.merge(null, l, NOW);
        WorldWidgetModel w = WorldWidgetModel.build(all, null, NOW, false);
        assertEquals(3, w.headlines.size());
        assertEquals("Gold 24K --", w.gold);
        assertEquals("USD/INR --", w.fx);
        assertEquals("Breakouts --", w.breakouts);

        WorldMarkets.Data m = new WorldMarkets.Data();
        m.goldInrPer10g = 76543;
        m.usdInr = 84.2;
        m.usdInrPct = 0.3;
        m.breakoutsIndia = 4;
        m.breakoutsUs = 2;
        WorldWidgetModel w2 = WorldWidgetModel.build(all, m, NOW, false);
        assertEquals("Gold 24K ₹76,543/10g", w2.gold);
        assertEquals("USD/INR 84.20 ▲", w2.fx);
        assertEquals("Breakouts 6", w2.breakouts);
        assertFalse(w2.asOf.isEmpty());
    }

    @Test
    public void feedsCoverFourRegions() {
        String[][] f = WorldRefresh.feeds();
        assertEquals(4, f.length);
        for (String[] x : f) assertTrue(x[1].startsWith("https://news.google.com/rss/"));
    }
}
