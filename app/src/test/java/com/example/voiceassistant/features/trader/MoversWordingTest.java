package com.example.voiceassistant.features.trader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

/** QA round 3 wording: singular and zero forms of the up/down counts. */
public class MoversWordingTest {
    @Test
    public void countsReadNaturally() {
        assertEquals("none of its shares are up", Movers.upCount(0, "its shares", "up"));
        assertEquals("1 of its shares is up", Movers.upCount(1, "its shares", "up"));
        assertEquals("7 of its shares are up", Movers.upCount(7, "its shares", "up"));
        assertEquals("none are down", Movers.downCount(0));
        assertEquals("1 is down", Movers.downCount(1));
        assertEquals("4 are down", Movers.downCount(4));
    }

    @Test
    public void sectorAndSectorsSentences() {
        Map<String, Movers.Index> m = new LinkedHashMap<>();
        m.put("NIFTY IT", new Movers.Index("NIFTY IT", true, 35000, -0.2, 1, 9));
        String s = Movers.sector(m, "NIFTY IT", false);
        assertTrue(s, s.contains("1 of its shares is up and 9 are down."));
        m.put("NIFTY IT", new Movers.Index("NIFTY IT", true, 35000, -0.2, 0, 10));
        s = Movers.sector(m, "NIFTY IT", false);
        assertTrue(s, s.contains("None of its shares are up and 10 are down."));
        Map<String, Movers.Index> all = new LinkedHashMap<>();
        for (int i = 0; i < 5; i++) all.put("S" + i, new Movers.Index("S" + i, true, 100, -0.5 - i * 0.1, -1, -1));
        s = Movers.sectors(all, false);
        assertTrue(s, s.contains("None of the 5 sector indices are clearly up."));
        all.put("S0", new Movers.Index("S0", true, 100, 0.8, -1, -1));
        s = Movers.sectors(all, false);
        assertTrue(s, s.contains("1 of the 5 sector indices is up."));
    }
}
