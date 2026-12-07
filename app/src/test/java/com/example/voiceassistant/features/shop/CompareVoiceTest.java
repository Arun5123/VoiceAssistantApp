package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import com.example.voiceassistant.features.ConversationRig;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The voice side: the numbered answer after the list, out of range numbers, and nothing pressed when it cannot be. */
public class CompareVoiceTest {
    private ConversationRig rig;

    @Before public void seed() {
        List<Offer> rows = new ArrayList<>();
        ScrollRead.merge(rows, Fixtures.parse(Platform.FLIPKART, "fk_scroll2"));
        ScrollRead.merge(rows, Fixtures.parse(Platform.FLIPKART, "fk_scroll1"));
        ScrollRead.merge(rows, Fixtures.parse(Platform.MEESHO, "me_scroll1"));
        ShopSession.store("poco m7", rows, new ArrayList<>(), Platform.Kind.SHOPPING, Ranker.Sort.BEST);
        rig = new ConversationRig(null);
        CartGate.testOverride = true; // batch 15: add to cart is off by default; these tests are about the add itself
    }

    @After public void reset() {
        CartGate.testOverride = null;
    }

    @Test public void cartOffByDefaultSaysSoAndPressesNothing() {
        CartGate.testOverride = null; // no Context: reads as off, like a fresh install
        ShopFeature f = new ShopFeature();
        f.handle(rig, "add number 1 to the cart");
        assertEquals("Adding to the cart is off until it passes a phone test; say \"turn on add to cart\" to switch it on.", rig.last());
        f.handle(rig, "add it to my cart");
        assertTrue(rig.last(), rig.last().contains("turn on add to cart"));
        ShopCart.add(null, 1, false, (r, say) -> {
            assertNull(r);
            assertTrue(say.contains("turn on add to cart"));
        });
    }

    @Test public void summaryNamesAppsCountsAndLabelsAndAsksNothingItCannotDo() {
        Ranker.Result r = ShopSession.result();
        String s = ShopFeature.compareSummary(rig, r, ShopSession.numbered());
        assertTrue(s, s.contains("I read " + ShopSession.rowCount() + " items across Flipkart"));
        assertTrue(s, s.contains("similar") && s.contains("compatible"));
        assertTrue(s, s.contains("Number 1, "));
        assertFalse(s, s.contains("%s") || s.contains("null"));
    }

    @Test public void numberOutOfRangeAsksAgain() {
        ShopFeature f = new ShopFeature();
        f.handle(rig, "add number 99 to the cart");
        assertTrue(rig.last(), rig.last().contains("Say a number from 1 to " + ShopSession.numbered().size()));
        assertTrue(rig.waiting());
        ShopCart.add(null, 99, false, (r, say) -> {
            assertNull(r);
            assertTrue(say.contains("1 to"));
        });
    }

    @Test public void staleOrEmptySessionDoesNotAdd() {
        ShopSession.clear();
        ShopFeature f = new ShopFeature();
        f.handle(rig, "add number 1 to the cart");
        assertTrue(rig.last(), rig.last().contains("look something up first"));
        assertFalse(f.matches("add number 1 to the cart"));
    }

    /** P5 (review E5): the follow-ups the docs list route to shop right after a search, and not out of the blue. */
    @Test public void docFollowUpsRouteOnlyAfterASearch() {
        ShopFeature f = new ShopFeature();
        String[] followUps = {"sort by price", "search another one", "add it to my cart", "add number 2 to the cart"};
        for (String p : followUps) assertTrue("after a search: " + p, f.matches(p));
        ShopSession.clear();
        for (String p : followUps) assertFalse("no list: " + p, f.matches(p));
    }

    @Test public void matchesOnlyWithAFreshList() {
        ShopFeature f = new ShopFeature();
        assertTrue(f.matches("add number 2 to the cart"));
    }
}
