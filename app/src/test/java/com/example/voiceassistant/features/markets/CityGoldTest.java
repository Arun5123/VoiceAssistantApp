package com.example.voiceassistant.features.markets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Gold selling price in India: Groww's city page cards (a real slice saved on 3 December 2026). */
public class CityGoldTest {

    private static String fixture() {
        try (InputStream in = CityGoldTest.class.getClassLoader().getResourceAsStream("markets/groww_coimbatore_cards.html")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void readsTheCards() {
        CityGold g = CityGold.parse(fixture(), "Coimbatore", 5L);
        assertNotNull(g);
        assertEquals(126700, g.per10g24, 0.01);
        assertEquals(116140, g.per10g22, 0.01);
        assertEquals(-10, g.change24, 0.01);
        assertEquals(-0.0079, g.changePct(), 0.001);
        assertEquals("Coimbatore", g.city);
    }

    @Test
    public void refusesJunk() {
        assertNull(CityGold.parse(null, "Coimbatore", 1));
        assertNull(CityGold.parse("<html>no prices</html>", "Coimbatore", 1));
        // 22K above 24K is not a real page
        assertNull(CityGold.parse("<span>24K Gold</span> / 10gm ₹1,00,000.00 <span>22K Gold</span> / 10gm ₹1,20,000.00", "X", 1));
    }

    @Test
    public void premiumAndCache() {
        CityGold g = new CityGold("Coimbatore", 126700, 116140, -10, -10, 99);
        // COMEX 110,285 per 10 g, plus 6% duty = 116,902: shop is about 8.4% above
        assertEquals(8.38, g.premiumOver(110285), 0.05);
        assertTrue(Double.isNaN(g.premiumOver(Double.NaN)));
        CityGold back = CityGold.decode(g.encode());
        assertEquals(116140, back.per10g22, 0.01);
        assertEquals(99, back.asOf);
        assertNull(CityGold.decode("bad"));
        assertEquals("https://groww.in/gold-rates/gold-rate-today-in-coimbatore", CityGold.url("Coimbatore"));
    }
}
