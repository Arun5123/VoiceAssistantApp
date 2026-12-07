package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class RankerTest {
    private static Offer o(Platform p, String title, double price, double rating, long n, String delivery) {
        Offer x = new Offer(p);
        x.title = title;
        x.price = price;
        x.rating = rating;
        x.ratingCount = n;
        x.delivery = delivery;
        x.deliveryHours = Delivery.hours(delivery, Fixtures.NOW, Fixtures.IST);
        return x;
    }

    @Test public void caseIsNotThePhoneAndProIsNotTheBase() {
        List<Offer> rows = new ArrayList<>();
        rows.add(o(Platform.MEESHO, "Others Cases & Covers POCO M8 back cover", 96, 5, 4, ""));
        rows.add(o(Platform.FLIPKART, "POCO M8 Pro (Glacial Blue, 128 GB), 8 GB RAM", 21999, 4.4, 8000, "Tomorrow"));
        rows.add(o(Platform.FLIPKART, "POCO M8 (Glacial Blue, 128 GB), 8 GB RAM", 26999, 4.3, 12000, "20th Nov"));
        rows.add(o(Platform.SHOPSY, "POCO M8 5G (Frost Silver, 256 GB)", 28999, 4.1, 300, ""));
        Ranker.Result r = Ranker.rank("poco m8 phone", rows, Ranker.Sort.BEST);
        assertTrue(r.exactFound);
        assertEquals(1, r.dropped.size());
        assertTrue(r.dropped.get(0).title.contains("Cases"));
        assertEquals("26999.0", "" + r.pick().price);
        assertTrue("Pro ranks below the exact model", r.rows.indexOf(rows.get(1)) > r.rows.indexOf(rows.get(2)));
        assertTrue(rows.get(1).relevanceNote.contains("pro"));
    }

    @Test public void saysWhenExactModelMissing() {
        List<Offer> rows = new ArrayList<>();
        rows.add(o(Platform.FLIPKART, "POCO M8 Pro (Glacial Blue, 128 GB)", 21999, 4.4, 8000, "Tomorrow"));
        Ranker.Result r = Ranker.rank("poco m8", rows, Ranker.Sort.BEST);
        assertFalse(r.exactFound);
        assertTrue(Ranker.explain(r, false).startsWith("I did not find that exact one"));
        assertTrue(Ranker.explain(r, false).contains("different model (pro)"));
    }

    @Test public void fewRatingsDoNotWin() {
        List<Offer> rows = new ArrayList<>();
        rows.add(o(Platform.MEESHO, "Mangaldeep agarbatti 100 sticks", 100, 5.0, 2, ""));
        rows.add(o(Platform.FLIPKART, "Mangaldeep agarbatti 100 sticks", 100, 4.4, 20000, ""));
        Ranker.Result r = Ranker.rank("mangaldeep agarbatti", rows, Ranker.Sort.RATING);
        assertEquals(Platform.FLIPKART, r.pick().platform);
    }

    @Test public void sortsAndExplains() {
        List<Offer> rows = new ArrayList<>();
        rows.add(o(Platform.FLIPKART, "POCO M8 (Glacial Blue)", 11499, 4.3, 12000, "Tomorrow"));
        rows.add(o(Platform.MEESHO, "POCO M8 (Glacial Blue)", 11299, 4.2, 900, "Thu"));
        rows.add(o(Platform.SHOPSY, "POCO M8 (Glacial Blue)", 11999, 4.0, 100, "18 mins"));
        Ranker.Result best = Ranker.rank("poco m8", rows, Ranker.Sort.BEST);
        assertEquals(Platform.FLIPKART, best.pick().platform);
        String why = Ranker.explain(best, false);
        assertTrue(why, why.startsWith("Flipkart: POCO M8 (Glacial Blue), 11,499 rupees, 4.3 stars from 12,000 ratings, by Tomorrow".replace("by Tomorrow", "tomorrow")));
        assertTrue(why, why.contains("Meesho is 200 rupees cheaper"));
        assertEquals(Platform.MEESHO, Ranker.rank("poco m8", rows, Ranker.Sort.PRICE).pick().platform);
        assertEquals(Platform.SHOPSY, Ranker.rank("poco m8", rows, Ranker.Sort.FAST).pick().platform);
        assertEquals(Platform.FLIPKART, Ranker.rank("poco m8", rows, Ranker.Sort.RATING).pick().platform);
    }

    @Test public void sponsoredGetsNoBoost() {
        Offer ad = o(Platform.SHOPSY, "Mangaldeep agarbatti", 130, 4.0, 100, "");
        ad.sponsored = true;
        Offer plain = o(Platform.FLIPKART, "Mangaldeep agarbatti", 130, 4.0, 100, "");
        List<Offer> rows = new ArrayList<>();
        rows.add(ad);
        rows.add(plain);
        Ranker.Result r = Ranker.rank("mangaldeep agarbatti", rows, Ranker.Sort.BEST);
        assertEquals("equal rows keep the screen order, no boost either way", ad, r.pick());
        plain.price = 120;
        assertEquals(plain, Ranker.rank("mangaldeep agarbatti", rows, Ranker.Sort.BEST).pick());
    }

    @Test public void realScreensOnTheRealParsers() {
        List<Offer> rows = new ArrayList<>();
        rows.addAll(Fixtures.parse(Platform.FLIPKART, "fk_poco"));
        rows.addAll(Fixtures.parse(Platform.MEESHO, "me_poco"));
        rows.addAll(Fixtures.parse(Platform.SHOPSY, "sh_poco"));
        Ranker.Result r = Ranker.rank("poco m8", rows, Ranker.Sort.BEST);
        assertTrue(r.exactFound);
        assertEquals(Platform.FLIPKART, r.pick().platform);
        assertEquals("the Carbon Black one arrives 4 days sooner, so it can win on BEST", 28899, r.pick().price, 0);
        assertEquals(26999, Ranker.rank("poco m8", rows, Ranker.Sort.PRICE).pick().price, 0);
        assertEquals("Meesho's phone-case rows are not the phone", 4, r.dropped.size());
        List<Offer> milk = Fixtures.parse(Platform.BLINKIT, "bl_milk");
        Ranker.Result m = Ranker.rank("milk", milk, Ranker.Sort.PRICE);
        assertEquals("Aavin Premium Cow Milk", m.pick().title);
        assertFalse("chocolate is not milk", m.rows.stream().anyMatch(x -> x.title.contains("Chocolate")));
        List<Offer> rice = Fixtures.parse(Platform.BLINKIT, "bl_rice");
        assertFalse(Ranker.rank("rice", rice, Ranker.Sort.PRICE).rows.stream().anyMatch(x -> x.title.contains("Chips")));
    }

    @Test public void food() {
        List<Offer> rows = Fixtures.parse(Platform.SWIGGY, "sw_burger");
        rows.addAll(Fixtures.parse(Platform.ZOMATO, "zo_burger"));
        Ranker.Result r = Ranker.rank("burger", rows, Ranker.Sort.RATING);
        assertTrue(r.food);
        assertEquals("Vijayan Temptation", r.pick().title);
        String s = Ranker.explain(r, false);
        assertTrue(s, s.startsWith("Vijayan Temptation on Swiggy, 4.5 stars from 21,000 ratings, in 30 to 35 minutes"));
    }

    @Test public void wordsDropFillers() {
        assertEquals("[poco, m8, phone]", Ranker.words("I need to purchase a Poco M8 phone").toString());
        assertEquals("[mangaldeep, agarbatti]", Ranker.words("the cheapest Mangaldeep agarbatti").toString());
    }
}
