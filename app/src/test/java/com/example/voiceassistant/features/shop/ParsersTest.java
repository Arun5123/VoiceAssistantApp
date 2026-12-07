package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

/** The parsers on real screens captured from the phone on 2026-11-14 (personal data scrubbed). */
public class ParsersTest {
    private static List<Offer> rows(Platform p, String f) {
        return Fixtures.parse(p, f);
    }

    @Test public void flipkartPhone() {
        List<Offer> r = rows(Platform.FLIPKART, "fk_poco");
        assertEquals(3, r.size());
        Offer a = r.get(0);
        assertEquals("POCO M8 (Glacial Blue, 128 GB), 8 GB RAM", a.title);
        assertEquals(26999, a.price, 0);
        assertEquals(27999, a.mrp, 0);
        assertEquals(25638, a.priceWithOffer, 0);
        assertEquals(4.3, a.rating, 0);
        assertEquals("with Bank offer", a.offerText);
        assertNotNull(a.node);
        assertEquals(28999, r.get(1).price, 0);
    }

    @Test public void flipkartGroceryAndMinutes() {
        List<Offer> r = rows(Platform.FLIPKART, "fk_agar");
        assertEquals(4, r.size());
        assertEquals(120, r.get(0).price, 0);
        assertEquals(135, r.get(0).mrp, 0);
        assertEquals(4.5, r.get(0).rating, 0);
        assertEquals("18 mins", r.get(0).delivery);
        assertEquals(0.3, r.get(0).deliveryHours, 0.001);
        assertTrue(r.get(0).title.startsWith("MANGALDEEP Scent 3in1"));
    }

    @Test public void shopsyReadsPricedCardsOnly() {
        assertTrue("grouped variant cards show no price: nothing, not a guess", rows(Platform.SHOPSY, "sh_poco").isEmpty());
        List<Offer> r = rows(Platform.SHOPSY, "sh_agar");
        assertEquals(4, r.size());
        assertTrue(r.get(0).sponsored);
        assertEquals(133, r.get(0).price, 0);
        assertEquals(200, r.get(0).mrp, 0);
        assertEquals(3.9, r.get(0).rating, 0);
        assertFalse("a Min 10 items bulk price is not the price of one", r.stream().anyMatch(o -> o.title.startsWith("Rajtilak")));
        assertEquals(130, r.get(3).price, 0);
    }

    @Test public void meesho() {
        List<Offer> r = rows(Platform.MEESHO, "me_agar");
        assertEquals(4, r.size());
        assertEquals("Attractive Incense Sticks", r.get(0).title);
        assertTrue(r.get(0).sponsored);
        assertEquals(96, r.get(0).price, 0);
        assertEquals(112, r.get(0).mrp, 0);
        assertEquals(4.1, r.get(0).rating, 0);
        assertEquals(449, r.get(0).ratingCount);
        assertEquals(59469, r.get(1).ratingCount);
        assertFalse(r.get(1).sponsored);
        assertEquals(4, rows(Platform.MEESHO, "me_poco").size());
    }

    @Test public void blinkit() {
        List<Offer> r = rows(Platform.BLINKIT, "bl_rice");
        Offer a = r.get(0);
        assertEquals("India Gate Everyday Basmati Rice (Medium Grain)", a.title);
        assertEquals(411, a.price, 0);
        assertEquals(530, a.mrp, 0);
        assertEquals("5 kg", a.size);
        assertEquals(46399, a.ratingCount);
        assertTrue(a.sponsored);
        assertNotNull(Parsers.blinkitAddButton(a));
        assertEquals(22, rows(Platform.BLINKIT, "bl_milk").get(1).price, 0);
        assertEquals("500 ml", rows(Platform.BLINKIT, "bl_milk").get(1).size);
    }

    @Test public void swiggy() {
        List<Offer> r = rows(Platform.SWIGGY, "sw_burger");
        assertEquals(2, r.size());
        assertEquals("BurgerMan", r.get(0).title);
        assertEquals(4.3, r.get(0).rating, 0);
        assertEquals(929, r.get(0).ratingCount);
        assertEquals("25-30 mins", r.get(0).delivery);
        assertEquals(27.5 / 60, r.get(0).deliveryHours, 0.001);
        assertTrue(r.get(0).offerText.contains("50% OFF"));
        assertEquals(21000, r.get(1).ratingCount);
        List<Offer> b = rows(Platform.SWIGGY, "sw_biryani");
        assertEquals(2, b.size());
        assertTrue(b.get(0).extra.contains("Biryani"));
    }

    @Test public void zomatoAndDominos() {
        List<Offer> r = rows(Platform.ZOMATO, "zo_burger");
        assertEquals(1, r.size());
        assertEquals("BurgerMan", r.get(0).title);
        assertEquals(3.1, r.get(0).rating, 0);
        assertEquals("1.6 km", r.get(0).seller);
        assertTrue("Domino's opens on a system dialog: nothing to read", rows(Platform.DOMINOS, "dm_open").isEmpty());
    }

    @Test public void unknownScreenGivesNothing() {
        assertTrue(rows(Platform.FLIPKART, "me_agar").isEmpty());
        assertTrue(rows(Platform.MEESHO, "fk_poco").isEmpty());
        assertTrue(rows(Platform.SWIGGY, "bl_milk").isEmpty());
        assertTrue(Parsers.parse(Platform.FLIPKART, new Node(), Fixtures.NOW, Fixtures.IST).isEmpty());
    }

    @Test public void deliveryDates() {
        assertEquals(6 * 24 + 0, Delivery.hours("20th Nov", Fixtures.NOW, Fixtures.IST), 1);
        assertEquals(24, Delivery.hours("Tomorrow", Fixtures.NOW, Fixtures.IST), 0);
        assertEquals(3 * 24, Delivery.hours("by Tue 17 Nov", Fixtures.NOW, Fixtures.IST), 1);
        assertTrue(Double.isNaN(Delivery.hours("", Fixtures.NOW, Fixtures.IST)));
        assertEquals("in 18 minutes", Delivery.say("18 mins", false));
        assertEquals("by 20th Nov", Delivery.say("20th Nov", false));
    }

    @Test public void money() {
        assertEquals(27999, Money.first("₹27,999"), 0);
        assertEquals(1299.5, Money.first("Rs. 1,299.50 off"), 0);
        assertEquals(46232, Money.count("46,232"));
        assertEquals(150000, Money.count("1.5 lac"));
        assertEquals(21000, Money.count("21K+"));
        assertEquals(59469, Money.count("(59,469)"));
        assertEquals(-1, Money.count("Toned"));
        assertEquals("27,999 rupees", Money.say(27999));
    }
}
