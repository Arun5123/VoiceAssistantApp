package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Real Flipkart / Shopsy / Meesho screens captured 2026-12-01 (search "poco m7", scrolled): scroll merge, labels, grouping. */
public class CompareScrollTest {
    private static List<Offer> flipkart() {
        List<Offer> all = new ArrayList<>();
        for (String f : new String[]{"fk_scroll1", "fk_scroll2", "fk_scroll3", "fk_scroll4"}) ScrollRead.merge(all, Fixtures.parse(Platform.FLIPKART, f));
        return all;
    }

    private static List<Offer> meesho() {
        List<Offer> all = new ArrayList<>();
        for (String f : new String[]{"me_scroll1", "me_scroll2", "me_scroll3"}) ScrollRead.merge(all, Fixtures.parse(Platform.MEESHO, f));
        return all;
    }

    @Test public void flipkartScrollMergesWithoutRepeats() {
        List<Offer> all = flipkart();
        // 2 + 3 + 3 + 4 cards on the four screens, one card (Elite Black 64 GB) seen on two screens
        assertEquals(11, all.size());
        int blackSeen = 0;
        for (Offer o : all) if (o.title.contains("C85x") && o.title.contains("Elite Black") && o.title.contains("64 GB")) blackSeen++;
        assertEquals(1, blackSeen);
        // the rating that the second sighting lacked is kept from the first
        for (Offer o : all) if (o.title.contains("Elite Black, 64 GB")) assertEquals(4.0, o.rating, 0.01);
    }

    @Test public void notDeliverableIsFlaggedAndCleaned() {
        List<Offer> rows = Fixtures.parse(Platform.FLIPKART, "fk_scroll1");
        assertEquals(2, rows.size());
        Offer first = rows.get(0);
        assertTrue(first.unavailable);
        assertFalse(first.title.toLowerCase().contains("not deliverable"));
        assertTrue(first.title.startsWith("POCO M7 5G"));
        assertEquals(77_400, first.ratingCount);
        assertFalse(rows.get(1).unavailable);
        assertEquals(22990, rows.get(1).price, 0.01);
    }

    @Test public void shopsyFamilyCardsAreNotProductsAndLaterScreensAre() {
        assertTrue(Fixtures.parse(Platform.SHOPSY, "sh_family1").isEmpty());
        List<Offer> rows = Fixtures.parse(Platform.SHOPSY, "sh_scroll4");
        assertEquals(6, rows.size());
        assertTrue(rows.get(0).unavailable);
        assertEquals(3191, rows.get(0).ratingCount);
        assertFalse(rows.get(0).title.contains("(3,191)"));
        assertFalse(rows.get(5).unavailable);
        // an empty first screen must not stop the scroll
        assertTrue(ScrollRead.more(1, 0, 0));
        assertTrue(ScrollRead.more(3, 0, 0));
    }

    @Test public void scrollStopsOnRepeatsLimitsAndFullLists() {
        assertTrue(ScrollRead.more(1, 3, 3));
        assertFalse("a screen with nothing new ends the list", ScrollRead.more(2, 6, 0));
        assertFalse("four screens of a healthy list", ScrollRead.more(ScrollRead.MAX_SCREENS, 12, 3));
        assertTrue("a thin list gets two more screens", ScrollRead.more(ScrollRead.MAX_SCREENS, 8, 2));
        assertFalse(ScrollRead.more(ScrollRead.MAX_SCREENS_THIN, 8, 2));
        assertFalse("about 30 items is enough", ScrollRead.more(3, ScrollRead.MAX_ITEMS, 5));
        assertTrue(ScrollRead.deep(Platform.FLIPKART));
        assertFalse(ScrollRead.deep(Platform.SWIGGY));
        assertFalse(ScrollRead.deep(Platform.AMAZON));
    }

    @Test public void exactSimilarAndCompatibleAreLabelled() {
        List<Offer> rows = new ArrayList<>(flipkart());
        rows.addAll(meesho());
        Ranker.Result r = Ranker.rank("poco m7", rows, Ranker.Sort.BEST);
        // the two "Not Deliverable" cards are never offered; the deliverable exact M7 is the pick
        assertEquals(2, r.unavailable.size());
        Offer pick = r.pick();
        assertTrue(pick.title.startsWith("POCO M7 5G (Ocean Blue"));
        assertEquals("", pick.relation);
        boolean plusSimilar = false, c85Similar = false;
        for (Offer o : r.rows) {
            if (o.title.contains("M7 Plus")) plusSimilar = o.relation.equals("similar");
            if (o.title.contains("C85x")) c85Similar = o.relation.equals("similar");
        }
        assertTrue(plusSimilar);
        assertTrue(c85Similar);
        // a case for exactly "Poco M7 5G" fits; a case for the "M7 Pro" does not
        boolean fits = false, proCaseListed = false;
        for (Offer o : r.dropped) {
            if (o.title.contains("Poco M7 5G Cases") && o.relation.equals("compatible")) fits = true;
            if (o.title.contains("M7 Pro 5G Cases") && o.relation.equals("compatible")) proCaseListed = true;
        }
        assertTrue(fits);
        assertFalse(proCaseListed);
    }

    @Test public void numberedListKeepsOrderAndLabels() {
        List<Offer> rows = new ArrayList<>(flipkart());
        rows.addAll(meesho());
        List<Compare.Row> list = Compare.build(Ranker.rank("poco m7", rows, Ranker.Sort.BEST));
        assertFalse(list.isEmpty());
        for (int k = 0; k < list.size(); k++) assertEquals(k + 1, list.get(k).number);
        assertEquals("", list.get(0).label);
        int similar = 0, compatible = 0;
        boolean seenSimilar = false;
        for (Compare.Row row : list) {
            if (row.label.equals("similar")) { similar++; seenSimilar = true; }
            if (row.label.equals("compatible")) { compatible++; assertTrue("compatible rows come last", seenSimilar || similar == 0); }
            assertFalse("no unavailable row in the list", row.offer.unavailable);
        }
        assertTrue(similar <= Compare.MAX_SIMILAR);
        assertTrue(compatible >= 1 && compatible <= Compare.MAX_COMPATIBLE);
        String say = Compare.sayRow(list.get(0), false);
        assertTrue(say, say.startsWith("Number 1, Flipkart, POCO M7 5G"));
    }

    private static Offer offer(Platform p, String title, double price) {
        Offer o = new Offer(p);
        o.title = title;
        o.price = price;
        return o;
    }

    @Test public void sameProductInTwoAppsIsGroupedCheapestFirst() {
        List<Offer> rows = new ArrayList<>();
        rows.add(offer(Platform.FLIPKART, "POCO M7 5G (Ocean Blue, 128 GB), 8 GB RAM", 22990));
        rows.add(offer(Platform.FLIPKART, "POCO M7 5G (Mint Green, 128 GB), 6 GB RAM", 15990));
        rows.add(offer(Platform.SHOPSY, "POCO M7 5G (Ocean Blue, 128 GB)", 21500));
        Ranker.Result r = Ranker.rank("poco m7", rows, Ranker.Sort.BEST);
        List<Compare.Row> list = Compare.build(r);
        assertEquals(3, list.size());
        // find the two Ocean Blue rows: adjacent, Shopsy (cheaper) first, the second marked as the same item
        int a = -1;
        for (int k = 0; k < list.size(); k++) if (list.get(k).offer.platform == Platform.SHOPSY) a = k;
        assertTrue(a >= 0);
        assertFalse(list.get(a).sameAsAbove);
        assertTrue(list.get(a + 1).sameAsAbove);
        assertEquals(Platform.FLIPKART, list.get(a + 1).offer.platform);
        assertTrue(list.get(a + 1).offer.title.contains("Ocean Blue"));
        assertFalse(Compare.sameProduct(rows.get(0), rows.get(1)));
        assertFalse(Compare.sameProduct(rows.get(1), rows.get(2)));
        assertTrue(Compare.sameProduct(rows.get(0), rows.get(2)));
        assertFalse("two rows of one app are variants, not the same listing", Compare.sameProduct(rows.get(0), rows.get(0)));
    }

    @Test public void groceriesAlsoAskBlinkit() {
        assertTrue(GroceryWords.looksGrocery("milk"));
        assertTrue(GroceryWords.looksGrocery("mangaldeep agarbatti"));
        assertFalse(GroceryWords.looksGrocery("poco m7"));
        assertFalse(GroceryWords.looksGrocery(null));
    }

    @Test public void shopeeIsNotInIndia() {
        assertEquals("shopee", Platform.missingName("compare prices for shirt on shopee "));
        assertNotNull(ShopIntent.parse("compare prices for a shirt on shopee"));
        assertEquals("shopee", ShopIntent.parse("compare prices for a shirt on shopee").missing);
    }
}
